package app.shilex.android.memory

import app.shilex.android.Branding

import android.content.Context
import app.shilex.android.assistant.Line
import app.shilex.android.data.KeyVault
import org.json.JSONArray
import java.io.File

/**
 * The last part of the conversation, kept encrypted on the phone so the next chat carries on
 * where this one stopped. [recap] goes to Gemini as background, and the Home chat shows it again.
 */
class ConversationStore(
    private val file: File,
    private val seal: (String) -> String? = { it },
    private val unseal: (String) -> String? = { it },
) {
    @Synchronized
    fun load(): List<Pair<Boolean, String>> = runCatching {
        val text = file.takeIf { it.exists() }?.readText() ?: return emptyList()
        val arr = JSONArray(unseal(text) ?: return emptyList())
        (0 until arr.length()).map { i -> arr.getJSONArray(i).let { it.getBoolean(0) to it.getString(1) } }
    }.getOrDefault(emptyList())

    @Synchronized
    fun save(lines: List<Line>) {
        val keep = lines.filter { it.text.isNotBlank() }.takeLast(MAX_LINES)
        val arr = JSONArray()
        keep.forEach { arr.put(JSONArray().put(it.fromUser).put(it.text.take(MAX_LINE_CHARS))) }
        runCatching { seal(arr.toString())?.let { file.writeText(it) } }
    }

    @Synchronized
    fun clear() {
        runCatching { file.delete() }
    }

    /** Background text for the assistant: the recent lines, newest last, within a size budget. */
    fun recap(name: String = Branding.ASSISTANT_NAME): String {
        val out = ArrayDeque<String>()
        var size = 0
        for ((fromUser, text) in load().asReversed()) {
            val line = (if (fromUser) "User: " else "$name: ") + text.take(MAX_LINE_CHARS)
            if (size + line.length > RECAP_CHARS) break
            out.addFirst(line)
            size += line.length + 1
        }
        return out.joinToString("\n")
    }

    companion object {
        const val MAX_LINES = 40
        const val MAX_LINE_CHARS = 400
        const val RECAP_CHARS = 3_500

        @Volatile private var instance: ConversationStore? = null

        fun get(context: Context): ConversationStore = instance ?: synchronized(this) {
            instance ?: run {
                val vault = KeyVault(context.applicationContext)
                ConversationStore(
                    File(context.applicationContext.filesDir, "conversation.sealed"),
                    seal = { v -> runCatching { vault.seal(v) }.getOrNull() },
                    unseal = { v -> vault.unseal(v) },
                ).also { instance = it }
            }
        }
    }
}
