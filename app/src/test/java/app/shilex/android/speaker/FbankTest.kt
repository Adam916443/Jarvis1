package app.shilex.android.speaker

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/** The features must match kaldi-native-fbank (the reference the golden numbers came from). */
class FbankTest {
    /** The same deterministic signal the golden file was made from. */
    private fun signal(): ShortArray {
        var state = 12345L
        return ShortArray(24_000) { n ->
            state = (state * 1103515245L + 12345L) and 0x7fffffffL
            val noise = (state / 2147483648.0 - 0.5) * 2000.0
            val v = 6000 * sin(2 * PI * 220 * n / 16000) + 3000 * sin(2 * PI * 1330 * n / 16000) * sin(2 * PI * 3 * n / 16000) + noise
            v.roundToInt().toShort()
        }
    }

    private fun golden(): JSONObject =
        JSONObject(javaClass.classLoader!!.getResourceAsStream("speaker_golden.json")!!.bufferedReader().readText())

    private fun floats(a: JSONArray) = FloatArray(a.length()) { a.getDouble(it).toFloat() }

    @Test fun matchesKaldiNativeFbank() {
        val g = golden()
        val frames = Fbank.compute(signal())
        assertEquals(g.getInt("frames"), frames.size)
        for ((key, index) in listOf("fb0" to 0, "fb50" to 50, "fblast" to frames.size - 1)) {
            val want = floats(g.getJSONArray(key))
            val worst = want.indices.maxOf { abs(frames[index][it] - want[it]) }
            assertEquals("frame $key differs by $worst", 0f, worst, 0.01f)
        }
    }

    @Test fun meanIsRemoved() {
        val feats = Fbank.features(signal())
        for (b in 0 until Fbank.BINS) assertEquals(0.0, feats.sumOf { it[b].toDouble() } / feats.size, 1e-3)
    }

    @Test fun tooShortGivesNoFrames() {
        assertEquals(0, Fbank.frames(399))
        assertEquals(1, Fbank.frames(400))
    }

    @Test fun thresholdStaysInRange() {
        val a = FloatArray(256) { 1f }
        val similar = List(5) { a }
        assertEquals(0.55f, SpeakerLock.thresholdFor(similar), 1e-6f)
        val odd = List(5) { i -> FloatArray(256) { j -> if (j % 5 == i) 1f else 0f } }
        assertEquals(0.30f, SpeakerLock.thresholdFor(odd), 1e-6f)
    }
}
