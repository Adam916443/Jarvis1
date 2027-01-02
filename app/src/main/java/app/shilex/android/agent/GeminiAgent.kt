package app.shilex.android.agent

import app.shilex.android.Branding

import android.content.Context
import app.shilex.android.Diag
import app.shilex.android.assistant.ToolRunner
import app.shilex.android.data.KeyVault
import app.shilex.android.live.FunctionCall
import app.shilex.android.live.FunctionResult
import app.shilex.android.telegram.await
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/** Gemini said no (or the answer was unusable); [message] is short and safe to show the user. */
class AgentException(message: String, val retryable: Boolean = false) : Exception(message)

/**
 * Text-API Gemini with the phone's tools, for work that runs without a voice chat: Telegram
 * messages/API requests ([Mode.Remote], harmless tools only) and scheduled tasks ([Mode.Headless],
 * every phone tool that doesn't need the user). Keeps a short history so a chat can carry on.
 */
class GeminiAgent(
    private val context: Context,
    private val http: OkHttpClient,
    private val mode: Mode,
    private val system: () -> String,
    private val maxRounds: Int = 8,
    private val toolsTimeoutMs: Long = 40_000L,
    /** Headless only: called before a tool that needs the screen; waits there until the phone is unlocked. */
    private val beforeScreenTool: (suspend () -> Unit)? = null,
) {
    enum class Mode { Remote, Headless }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val history = mutableListOf<JSONObject>()
    private var lastAt = 0L

    fun clear() {
        history.clear()
    }

    /**
     * One user turn made of [parts] (text and/or inline data). [kept] is what stays in the history
     * afterwards in place of any bulky data (a voice message is not stored).
     */
    suspend fun reply(parts: List<JSONObject>, kept: String): String {
        val key = app.shilex.android.data.GeminiKeys.pick(context) ?: throw AgentException("Add your Gemini key in the ${Branding.ASSISTANT_NAME} app first.")
        val now = System.currentTimeMillis()
        if (now - lastAt > IDLE_MS) history.clear()
        lastAt = now
        val turn = JSONObject().put("role", "user").put("parts", JSONArray(parts))
        history += turn
        trim()
        return try {
            talk(key)
        } finally {
            turn.put("parts", JSONArray().put(JSONObject().put("text", kept)))
        }
    }

    suspend fun reply(text: String): String = reply(listOf(JSONObject().put("text", text)), text)

    private suspend fun talk(key: String): String {
        val declarations = declarations()
        repeat(maxRounds) {
            val content = generate(key, declarations)
            history += content
            val parts = content.optJSONArray("parts") ?: JSONArray()
            val calls = (0 until parts.length()).mapNotNull { i -> parts.getJSONObject(i).optJSONObject("functionCall") }
            if (calls.isEmpty()) {
                val answer = (0 until parts.length()).joinToString("") { parts.getJSONObject(it).optString("text") }.trim()
                return answer.ifEmpty { "Done." }
            }
            val results = runTools(calls.mapIndexed { i, c -> FunctionCall("t$i", c.optString("name"), c.optJSONObject("args") ?: JSONObject()) })
            val responses = JSONArray()
            results.forEach { responses.put(JSONObject().put("functionResponse", JSONObject().put("name", it.name).put("response", it.response))) }
            history += JSONObject().put("role", "user").put("parts", responses)
        }
        return "That took too many steps. Try asking in a simpler way."
    }

    private fun declarations(): JSONArray {
        val raw = if (mode == Mode.Remote) ToolRunner.remoteDeclarations(context, http, scope) else ToolRunner.headless(context, http, scope) { }.declarations()
        // The text API refuses an object schema with no properties; tools without arguments get none.
        for (i in 0 until raw.length()) {
            val declaration = raw.getJSONObject(i)
            if (declaration.optJSONObject("parameters")?.optJSONObject("properties")?.length() == 0) declaration.remove("parameters")
        }
        return raw
    }

    private suspend fun runTools(calls: List<FunctionCall>): List<FunctionResult> {
        if (mode == Mode.Headless && calls.any { it.name in SCREEN_TOOLS }) beforeScreenTool?.invoke()
        val done = CompletableDeferred<List<FunctionResult>>()
        val runner = if (mode == Mode.Remote) {
            ToolRunner.remote(context, http, scope) { done.complete(it) }
        } else {
            ToolRunner.headless(context, http, scope) { done.complete(it) }
        }
        runner.userSpoke()
        runner.handle(calls)
        return try {
            withTimeout(toolsTimeoutMs) { done.await() }.also {
                runner.openPending()
                // An app opened for the task needs a moment before the next screen read.
                if (mode == Mode.Headless) kotlinx.coroutines.delay(2_500L)
            }
        } catch (_: TimeoutCancellationException) {
            calls.map { FunctionResult(it.id, it.name, JSONObject().put("status", "failed").put("message", "That took too long.")) }
        }
    }

    private suspend fun generate(key: String, declarations: JSONArray): JSONObject {
        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system()))))
            .put("contents", JSONArray(history))
            .put("generationConfig", JSONObject().put("temperature", 0.4))
        if (declarations.length() > 0) body.put("tools", JSONArray().put(JSONObject().put("functionDeclarations", declarations)))
        val request = Request.Builder()
            .url("$ENDPOINT/$MODEL:generateContent")
            .header("x-goog-api-key", key)
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()
        val text = try {
            http.newCall(request).await().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val why = runCatching { JSONObject(raw).getJSONObject("error").optString("message") }.getOrDefault("").take(180)
                    Diag.w("agent: gemini http ${response.code}")
                    if (response.code == 429) app.shilex.android.data.GeminiKeys.limited(context, key)
                    throw AgentException("Gemini error ${response.code}${if (why.isNotEmpty()) ": $why" else ""}", retryable = response.code == 429 || response.code >= 500)
                }
                raw
            }
        } catch (e: IOException) {
            throw AgentException("No connection to Gemini (${e.javaClass.simpleName}).", retryable = true)
        }
        val candidate = JSONObject(text).optJSONArray("candidates")?.optJSONObject(0)
        // The whole content is kept as received (it may carry thought signatures the next call needs).
        return candidate?.optJSONObject("content")?.put("role", "model")
            ?: throw AgentException("Gemini sent no answer${candidate?.optString("finishReason")?.let { " ($it)" }.orEmpty()}.")
    }

    /** Keeps the last turns, starting at a plain user message so tool calls and answers stay paired. */
    private fun trim() {
        while (history.size > MAX_TURNS) history.removeAt(0)
        while (history.isNotEmpty() && !startsWithUser(history[0])) history.removeAt(0)
    }

    private fun startsWithUser(turn: JSONObject): Boolean {
        val first = turn.optJSONArray("parts")?.optJSONObject(0) ?: return false
        return turn.optString("role") == "user" && (first.has("text") || first.has("inlineData"))
    }

    private companion object {
        const val ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/models"
        const val MODEL = "gemini-flash-latest"
        const val MAX_TURNS = 24
        const val IDLE_MS = 30 * 60_000L
        /** Tools that need the screen on and unlocked. */
        val SCREEN_TOOLS = setOf("open_app", "youtube_search", "open_web_search", "ui_read", "ui_scroll", "ui_key", "ui_click", "ui_type", "ui_tap_seen")
    }
}
