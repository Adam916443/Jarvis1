package app.shilex.android.telegram

import app.shilex.android.Branding

import android.content.Context
import app.shilex.android.Diag
import app.shilex.android.agent.AgentException
import app.shilex.android.agent.GeminiAgent
import okhttp3.OkHttpClient
import org.json.JSONObject
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import android.util.Base64

/** Answers Telegram texts and voice notes with [GeminiAgent] in its harmless-tools-only mode. */
class TelegramAgent(context: Context, http: OkHttpClient) {
    private val agent = GeminiAgent(context, http, GeminiAgent.Mode.Remote, ::system)

    fun clear() = agent.clear()

    /** The answer, or a short "⚠️ why" the user can read in the chat. */
    suspend fun reply(text: String): String = guard { agent.reply(text) }

    suspend fun replyToVoice(audio: ByteArray, mime: String, caption: String): String = guard {
        val data = JSONObject().put("mimeType", mime).put("data", Base64.encodeToString(audio, Base64.NO_WRAP))
        val ask = caption.ifBlank { "This is a voice message from me. Understand it in my language and do what I ask." }
        agent.reply(listOf(JSONObject().put("text", ask), JSONObject().put("inlineData", data)), "[voice message]")
    }

    private suspend fun guard(block: suspend () -> String): String = try {
        block()
    } catch (e: AgentException) {
        "⚠️ ${e.message}"
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        Diag.w("telegram: agent failed (${e.javaClass.simpleName})")
        "⚠️ That didn't work (${e.javaClass.simpleName}). Try again in a moment."
    }

    private fun system() = "You are ${Branding.ASSISTANT_NAME}, the user's phone assistant, answering in a Telegram chat. Reply in the user's language, in one to three short " +
        "plain sentences, no markdown. Use the tools to act on the phone. You cannot open apps, call or send messages from here: say they must do that on the " +
        "phone. Never invent results; if a tool fails, say so. Now: " + ZonedDateTime.now().format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy, HH:mm z")) + "."
}
