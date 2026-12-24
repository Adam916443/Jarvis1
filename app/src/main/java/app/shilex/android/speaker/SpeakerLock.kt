package app.shilex.android.speaker

import app.shilex.android.Branding

import android.content.Context
import app.shilex.android.Diag
import app.shilex.android.data.KeyVault
import app.shilex.android.data.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.abs

/**
 * "Only wake for my voice". The user says "Hey Jarvis" five times; each is turned into a
 * voiceprint and kept (encrypted, on the phone). After that a wake phrase whose voiceprint is
 * too far from theirs is ignored. This stops a stranger or a TV, but it isn't a security lock:
 * a recording of the owner could pass, and a very similar voice might.
 */
object SpeakerLock {
    sealed interface Verdict {
        /** Wake as usual. */
        data object Allow : Verdict

        /** Not the owner: stay asleep. */
        data class Reject(val score: Float) : Verdict

        /** Used as a teaching sample: don't wake. */
        data class Captured(val count: Int) : Verdict
    }

    class Profile(val prints: List<FloatArray>, val threshold: Float) {
        val centroid: FloatArray by lazy { average(prints) }
        fun score(print: FloatArray): Float = SpeakerModel.cosine(print, centroid)
    }

    private val _enrolled = MutableStateFlow(0)
    val enrolled: StateFlow<Int> = _enrolled.asStateFlow()
    private val _enrolling = MutableStateFlow(false)
    val enrolling: StateFlow<Boolean> = _enrolling.asStateFlow()
    private val _hint = MutableStateFlow("")
    val hint: StateFlow<String> = _hint.asStateFlow()

    private val samples = mutableListOf<FloatArray>()
    private var model: SpeakerModel? = null
    @Volatile private var cached: Profile? = null
    @Volatile private var cachedLoaded = false

    fun available(context: Context) = SpeakerModel.available(context)

    fun hasProfile(context: Context) = profile(context) != null

    fun active(context: Context): Boolean = Settings(context).speakerLock && hasProfile(context)

    fun startEnroll() {
        synchronized(samples) { samples.clear() }
        _enrolled.value = 0
        _hint.value = "Say \"${Branding.WAKE_PHRASE}\" in your normal voice."
        _enrolling.value = true
    }

    fun cancelEnroll() {
        _enrolling.value = false
        _hint.value = ""
    }

    fun forget(context: Context) {
        file(context).delete()
        cached = null
        cachedLoaded = true
        Settings(context).speakerLock = false
        _enrolled.value = 0
        _enrolling.value = false
    }

    /**
     * Decides what to do with a wake phrase just heard. [recent] is the last couple of seconds of
     * audio, oldest first. Runs on the listener's thread, only when the wake word has fired.
     */
    fun judge(context: Context, recent: ShortArray): Verdict {
        val enrolling = _enrolling.value
        if (!enrolling && !active(context)) return Verdict.Allow
        val print = runCatching { embed(context, speech(recent)) }
            .onFailure { Diag.w("speaker: model failed (${it.javaClass.simpleName})") }.getOrNull()
        if (print == null) {
            if (enrolling) _hint.value = "Too quiet or too short. Say \"${Branding.WAKE_PHRASE}\" a little louder."
            // Can't tell who it is: don't lock the owner out.
            return if (enrolling) Verdict.Captured(samples.size) else Verdict.Allow
        }
        if (enrolling) return capture(context, print)
        val profile = profile(context) ?: return Verdict.Allow
        val score = profile.score(print)
        val limit = (profile.threshold + Settings(context).speakerBias).coerceIn(0.2f, 0.75f)
        Diag.i("speaker: score %.2f, needs %.2f".format(score, limit))
        return if (score >= limit) Verdict.Allow else Verdict.Reject(score)
    }

    private fun capture(context: Context, print: FloatArray): Verdict {
        val count = synchronized(samples) {
            samples += print
            samples.size
        }
        _enrolled.value = count
        if (count < SAMPLES) {
            _hint.value = "Got $count of $SAMPLES. Say it again."
            return Verdict.Captured(count)
        }
        val prints = synchronized(samples) { samples.toList() }
        val profile = Profile(prints, thresholdFor(prints))
        save(context, profile)
        cached = profile
        cachedLoaded = true
        Settings(context).speakerLock = true
        _enrolling.value = false
        _hint.value = "Done. Only your voice wakes me now."
        return Verdict.Captured(count)
    }

    /** 80% of how well each sample matches the others, kept between 0.30 and 0.55. */
    fun thresholdFor(prints: List<FloatArray>): Float {
        val own = prints.indices.map { i ->
            SpeakerModel.cosine(prints[i], average(prints.filterIndexed { j, _ -> j != i }))
        }
        return (0.8f * own.average().toFloat()).coerceIn(0.30f, 0.55f)
    }

    /** Only the speaking part: drops the quiet start of the buffer. */
    fun speech(recent: ShortArray): ShortArray {
        val chunk = 1280
        val rms = (0 until recent.size / chunk).map { c ->
            var sum = 0.0
            for (i in c * chunk until (c + 1) * chunk) sum += recent[i].toDouble() * recent[i]
            kotlin.math.sqrt(sum / chunk)
        }
        val peak = rms.maxOrNull() ?: return recent
        val first = rms.indexOfFirst { it > maxOf(200.0, 0.2 * peak) }.coerceAtLeast(0)
        val kept = recent.copyOfRange(first * chunk, recent.size)
        // Too short to judge a voice: use the last second instead.
        return if (kept.size < 9_600) recent.copyOfRange(maxOf(0, recent.size - 16_000), recent.size) else kept
    }

    private fun embed(context: Context, pcm: ShortArray): FloatArray? {
        val m = model ?: SpeakerModel(context.applicationContext).also { model = it }
        return m.embed(pcm)
    }

    private fun profile(context: Context): Profile? {
        if (cachedLoaded) return cached
        cached = load(context)
        cachedLoaded = true
        return cached
    }

    private fun average(list: List<FloatArray>): FloatArray {
        val out = FloatArray(list.first().size)
        for (v in list) {
            val norm = kotlin.math.sqrt(v.sumOf { (it * it).toDouble() }).toFloat().takeIf { it > 0f } ?: 1f
            for (i in out.indices) out[i] += v[i] / norm
        }
        return out
    }

    private fun file(context: Context) = File(context.filesDir, "speaker_profile.bin")

    private fun save(context: Context, profile: Profile) {
        val json = JSONObject().put("t", profile.threshold.toDouble())
            .put("e", JSONArray(profile.prints.map { p -> JSONArray(p.map { it.toDouble() }) }))
        val sealed = runCatching { KeyVault(context).seal(json.toString()) }.getOrNull() ?: return
        file(context).writeText(sealed)
    }

    private fun load(context: Context): Profile? = runCatching {
        val json = JSONObject(KeyVault(context).unseal(file(context).readText()) ?: return null)
        val e = json.getJSONArray("e")
        Profile(List(e.length()) { i -> e.getJSONArray(i).let { a -> FloatArray(a.length()) { a.getDouble(it).toFloat() } } }, json.getDouble("t").toFloat())
    }.getOrNull()

    const val SAMPLES = 5
}
