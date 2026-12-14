package app.shilex.android.speaker

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max

/**
 * Kaldi-style log-mel filterbank features (80 bins, 25 ms frames every 10 ms, Hamming window,
 * pre-emphasis 0.97, 20 Hz to Nyquist) with the mean removed, which is what the speaker model
 * (WeSpeaker ResNet34) was trained on. Checked against kaldi-native-fbank in FbankTest.
 */
object Fbank {
    const val BINS = 80
    private const val RATE = 16_000
    private const val FRAME = 400
    private const val SHIFT = 160
    private const val FFT = 512
    private const val HALF = FFT / 2
    private const val EPS = 1.1920929e-07

    private val window = DoubleArray(FRAME) { 0.54 - 0.46 * cos(2 * PI * it / (FRAME - 1)) }
    private val cosTable = DoubleArray(HALF) { cos(2 * PI * it / FFT) }
    private val sinTable = DoubleArray(HALF) { -kotlin.math.sin(2 * PI * it / FFT) }
    private val bank: Array<DoubleArray> = buildBank()

    /** Number of frames for [samples] samples (Kaldi "snip edges"). */
    fun frames(samples: Int): Int = if (samples < FRAME) 0 else 1 + (samples - FRAME) / SHIFT

    /** Raw log-mel frames (no mean removal), one array of [BINS] per frame. */
    fun compute(pcm: ShortArray): Array<FloatArray> {
        val count = frames(pcm.size)
        val re = DoubleArray(FFT)
        val im = DoubleArray(FFT)
        val frame = DoubleArray(FRAME)
        return Array(count) { t ->
            val start = t * SHIFT
            var mean = 0.0
            for (i in 0 until FRAME) {
                frame[i] = pcm[start + i].toDouble()
                mean += frame[i]
            }
            mean /= FRAME
            for (i in 0 until FRAME) frame[i] -= mean
            for (i in FRAME - 1 downTo 1) frame[i] -= 0.97 * frame[i - 1]
            frame[0] -= 0.97 * frame[0]
            for (i in 0 until FFT) {
                re[i] = if (i < FRAME) frame[i] * window[i] else 0.0
                im[i] = 0.0
            }
            fft(re, im)
            val power = DoubleArray(HALF) { re[it] * re[it] + im[it] * im[it] }
            FloatArray(BINS) { b ->
                var sum = 0.0
                val weights = bank[b]
                for (k in 0 until HALF) sum += weights[k] * power[k]
                ln(max(sum, EPS)).toFloat()
            }
        }
    }

    /** [compute] with each bin's mean over time removed: the model's input. */
    fun features(pcm: ShortArray): Array<FloatArray> {
        val raw = compute(pcm)
        if (raw.isEmpty()) return raw
        val mean = FloatArray(BINS) { b -> raw.sumOf { it[b].toDouble() }.toFloat() / raw.size }
        return Array(raw.size) { t -> FloatArray(BINS) { b -> raw[t][b] - mean[b] } }
    }

    private fun mel(hz: Double) = 1127.0 * ln(1.0 + hz / 700.0)

    private fun buildBank(): Array<DoubleArray> {
        val low = mel(20.0)
        val high = mel(RATE / 2.0)
        val delta = (high - low) / (BINS + 1)
        val binHz = RATE.toDouble() / FFT
        return Array(BINS) { i ->
            val left = low + i * delta
            val center = left + delta
            val right = center + delta
            DoubleArray(HALF) { k ->
                val m = mel(k * binHz)
                when {
                    m <= left || m >= right -> 0.0
                    m <= center -> (m - left) / (center - left)
                    else -> (right - m) / (right - center)
                }
            }
        }
    }

    /** In-place radix-2 FFT of [FFT] points. */
    private fun fft(re: DoubleArray, im: DoubleArray) {
        var j = 0
        for (i in 1 until FFT) {
            var bit = FFT shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        while (len <= FFT) {
            val step = FFT / len
            var start = 0
            while (start < FFT) {
                for (k in 0 until len / 2) {
                    val wr = cosTable[k * step]
                    val wi = sinTable[k * step]
                    val a = start + k
                    val b = a + len / 2
                    val xr = re[b] * wr - im[b] * wi
                    val xi = re[b] * wi + im[b] * wr
                    re[b] = re[a] - xr
                    im[b] = im[a] - xi
                    re[a] += xr
                    im[a] += xi
                }
                start += len
            }
            len = len shl 1
        }
    }
}
