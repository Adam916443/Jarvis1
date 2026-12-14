package app.shilex.android.speaker

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import java.nio.FloatBuffer
import kotlin.math.sqrt

/**
 * Turns a second or two of speech into a 256-number voiceprint with the WeSpeaker ResNet34
 * model (ONNX, runs on the phone; the audio is never stored or sent). The model lives in the
 * debug build's assets only, like the wake word models.
 */
class SpeakerModel(context: Context) {
    private val env = OrtEnvironment.getEnvironment()
    private val session: OrtSession = env.createSession(context.assets.open(ASSET).use { it.readBytes() })

    /** The voiceprint of [pcm] (16 kHz mono), length 1; null when there is too little speech. */
    fun embed(pcm: ShortArray): FloatArray? {
        val feats = Fbank.features(pcm)
        if (feats.size < MIN_FRAMES) return null
        val flat = FloatArray(feats.size * Fbank.BINS)
        feats.forEachIndexed { t, row -> row.copyInto(flat, t * Fbank.BINS) }
        OnnxTensor.createTensor(env, FloatBuffer.wrap(flat), longArrayOf(1, feats.size.toLong(), Fbank.BINS.toLong())).use { input ->
            session.run(mapOf("feats" to input)).use { out ->
                @Suppress("UNCHECKED_CAST")
                val values = (out[0].value as Array<FloatArray>)[0]
                return values.copyOf()
            }
        }
    }

    fun close() = session.close()

    companion object {
        const val ASSET = "speaker/wespeaker.onnx"
        private const val MIN_FRAMES = 40

        fun available(context: Context): Boolean =
            runCatching { context.assets.list("speaker")?.contains("wespeaker.onnx") == true }.getOrDefault(false)

        fun cosine(a: FloatArray, b: FloatArray): Float {
            var dot = 0.0
            var na = 0.0
            var nb = 0.0
            for (i in a.indices) {
                dot += a[i] * b[i]
                na += a[i] * a[i]
                nb += b[i] * b[i]
            }
            return if (na == 0.0 || nb == 0.0) 0f else (dot / (sqrt(na) * sqrt(nb))).toFloat()
        }
    }
}
