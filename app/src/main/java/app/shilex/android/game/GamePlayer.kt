package app.shilex.android.game

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import android.speech.tts.TextToSpeech
import android.util.Base64
import androidx.core.app.NotificationCompat
import app.shilex.android.Branding
import app.shilex.android.Diag
import app.shilex.android.R
import app.shilex.android.control.ControlRules
import app.shilex.android.control.ControlService
import app.shilex.android.data.GeminiKeys
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.Locale
import kotlin.math.abs

/**
 * Plays a game (or drives a program) by looking at the screen and touching it: screenshot, ask
 * Gemini for one move, tap or swipe, repeat. About one move every three seconds, so it suits
 * turn-based and slow games (chess, 2048, puzzles, cards, quizzes, idle games), not fast action.
 * Stops on the Stop button, "stop", the time limit, when the game leaves the screen, or when the
 * screen can't be read (some games block screenshots). Never buys, signs in or opens payments.
 */
object GamePlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    @Volatile var stopReason: String? = null
        private set

    val active: Boolean get() = job?.isActive == true

    /** Why it can't start now, or null after starting. */
    fun start(context: Context, http: OkHttpClient, goal: String, minutes: Int): String? {
        val app = context.applicationContext
        if (active) return "Already playing. Say stop first."
        val control = ControlService.instance ?: return "Phone control is off. Turn it on in ${Branding.ASSISTANT_NAME} settings."
        val pkg = control.foregroundPackage()
        if (pkg.isEmpty() || pkg == app.packageName) return "Open the game first, then ask me to play it."
        if (ControlRules.blocked(pkg)) return "I won't use that app: it handles money or passwords."
        if (GeminiKeys.pick(app) == null) return "Add a Gemini key first."
        stopReason = null
        control.overlay.stopped = false
        val deadline = System.currentTimeMillis() + minutes.coerceIn(1, 30) * 60_000L
        job = scope.launch {
            val result = try {
                play(app, http, control, pkg, goal, deadline)
            } catch (e: CancellationException) {
                stopReason ?: "Stopped."
            } catch (e: Exception) {
                Diag.w("game: failed (${e.javaClass.simpleName})")
                "It stopped because of an error."
            }
            Diag.i("game: ended")
            report(app, result)
        }
        return null
    }

    fun stop(reason: String = "Stopped.") {
        stopReason = reason
        job?.cancel()
    }

    private suspend fun play(app: Context, http: OkHttpClient, control: ControlService, pkg: String, goal: String, deadline: Long): String {
        val history = ArrayDeque<String>()
        var lastLook: IntArray? = null
        var unchanged = 0
        var failures = 0
        var moves = 0
        while (true) {
            if (control.overlay.stopped) return "You stopped it."
            if (System.currentTimeMillis() > deadline) return "Time's up after $moves moves."
            if (control.foregroundPackage() != pkg) {
                // A pop-up or ad from another app, or the user left: give it a moment, then end.
                delay(1500)
                if (control.foregroundPackage() != pkg) return "The game left the screen, so I stopped after $moves moves."
            }
            val started = System.currentTimeMillis()
            val shot = control.screenshot()
            if (shot == null) {
                if (++failures >= 3) return "This game blocks screenshots, so I can't see it."
                delay(1000)
                continue
            }
            val look = fingerprint(shot)
            val changed = lastLook == null || difference(look, lastLook) > 2
            unchanged = if (changed) 0 else unchanged + 1
            lastLook = look
            if (unchanged >= STUCK) return "Nothing changed on the screen after $STUCK tries, so I stopped."

            val answer = decide(app, http, shot, GameMove.prompt(goal, history.toList(), changed || moves == 0))
            if (answer == null) {
                if (++failures >= 4) return "Gemini isn't answering right now (busy or offline)."
                delay(RETRY_MS * failures)
                continue
            }
            failures = 0
            val move = GameMove.parse(answer)
            control.overlay.showActive()
            when (move) {
                is GameMove.Finish -> return (if (move.won) "Done: " else "Stopped: ") + move.why + " ($moves moves)."
                is GameMove.Wait -> delay(move.ms)
                is GameMove.Tap -> {
                    val x = move.x / 1000f * shot.width
                    val y = move.y / 1000f * shot.height
                    val refusal = refuse(app, control, x, y)
                    if (refusal != null) history += "refused tap: $refusal" else {
                        control.tapAt(x, y)
                        moves++
                        history += "tap ${move.x.toInt()},${move.y.toInt()} (${move.why})"
                    }
                }
                is GameMove.Swipe -> {
                    control.swipeBy(
                        move.x / 1000f * shot.width, move.y / 1000f * shot.height,
                        move.x2 / 1000f * shot.width, move.y2 / 1000f * shot.height, move.ms,
                    )
                    moves++
                    history += "swipe (${move.why})"
                }
            }
            while (history.size > HISTORY) history.removeFirst()
            // About one move per MIN_STEP_MS keeps within Gemini's free limits.
            val spent = System.currentTimeMillis() - started
            if (spent < MIN_STEP_MS) delay(MIN_STEP_MS - spent)
        }
    }

    /** Taps on money, permissions or JARVIS's own overlay are skipped; the model is told why. */
    private fun refuse(app: Context, control: ControlService, x: Float, y: Float): String? {
        val node = control.nodeAt(x, y) ?: return null
        if (node.packageName?.toString() == app.packageName) return "that is the ${Branding.ASSISTANT_NAME} strip"
        val label = control.labelOf(node)
        if (label.isNotEmpty() && ControlRules.clickRisk(label, node.viewIdResourceName.orEmpty()) != ControlRules.Risk.Safe) return "\"${label.take(30)}\" looks like buying or sending"
        return null
    }

    private suspend fun decide(app: Context, http: OkHttpClient, shot: Bitmap, prompt: String): String? = withContext(Dispatchers.IO) {
        val key = GeminiKeys.pick(app) ?: return@withContext null
        val scale = minOf(1f, MAX_SIDE / maxOf(shot.width, shot.height))
        val small = Bitmap.createScaledBitmap(shot, (shot.width * scale).toInt(), (shot.height * scale).toInt(), true)
        val jpeg = ByteArrayOutputStream().also { small.compress(Bitmap.CompressFormat.JPEG, 70, it) }.toByteArray()
        val parts = JSONArray()
            .put(JSONObject().put("text", prompt))
            .put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", Base64.encodeToString(jpeg, Base64.NO_WRAP))))
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            .put("generationConfig", JSONObject().put("responseMimeType", "application/json").put("temperature", 0.2))
        for (model in MODELS) {
            val request = Request.Builder()
                .url("$ENDPOINT/$model:generateContent")
                .header("x-goog-api-key", key)
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .build()
            val outcome = runCatching {
                http.newCall(request).execute().use { response ->
                    when {
                        response.isSuccessful -> JSONObject(response.body!!.string()).getJSONArray("candidates").getJSONObject(0)
                            .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
                        response.code == 429 -> { GeminiKeys.limited(app, key); "" }
                        response.code == 404 || response.code == 400 -> null // try the next model
                        else -> ""
                    }
                }
            }.onFailure { Diag.w("game: ${it.javaClass.simpleName}") }.getOrDefault("")
            if (outcome == null) continue
            return@withContext outcome.ifEmpty { null }
        }
        null
    }

    /** 12x12 grey thumbnail, to tell whether the screen changed. */
    private fun fingerprint(shot: Bitmap): IntArray {
        val t = Bitmap.createScaledBitmap(shot, 12, 12, true)
        return IntArray(144) { i ->
            val c = t.getPixel(i % 12, i / 12)
            ((c shr 16 and 0xFF) + (c shr 8 and 0xFF) + (c and 0xFF)) / 3
        }
    }

    private fun difference(a: IntArray, b: IntArray): Int = a.indices.sumOf { abs(a[it] - b[it]) } / a.size

    private fun report(app: Context, text: String) {
        val manager = app.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("game", "Game play", NotificationManager.IMPORTANCE_HIGH))
        runCatching {
            manager.notify(
                7003,
                NotificationCompat.Builder(app, "game")
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle("${Branding.ASSISTANT_NAME} finished playing")
                    .setContentText(text)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                    .setAutoCancel(true)
                    .build(),
            )
        }
        lateinit var tts: TextToSpeech
        tts = TextToSpeech(app) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts.language = Locale.getDefault()
                tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "game")
            }
        }
    }

    private const val ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/models"
    private val MODELS = listOf("gemini-flash-lite-latest", "gemini-flash-latest")
    private const val MAX_SIDE = 768f
    private const val MIN_STEP_MS = 2_500L
    private const val RETRY_MS = 8_000L
    private const val STUCK = 8
    private const val HISTORY = 8
}
