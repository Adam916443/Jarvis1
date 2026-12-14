package app.shilex.android.data

import android.content.Context

/**
 * The user's Gemini keys (one per Google account is common: each has its own free limit). The
 * newest saved key is tried first; when Gemini says one has hit its limit it rests for a while and
 * the next key is used, so a busy account doesn't stop the assistant.
 */
object GeminiKeys {
    private const val MORE = "gemini_api_keys"
    private const val REST_MS = 90_000L
    private val resting = HashMap<String, Long>()

    fun all(context: Context): List<String> {
        val vault = KeyVault(context)
        val extra = vault.read(MORE)?.split('\n')?.filter { it.isNotBlank() }.orEmpty()
        return (listOfNotNull(vault.read(KeyVault.GEMINI_KEY)) + extra).distinct()
    }

    /** Saves [key] as the one to use first and keeps the others as backups. */
    fun add(context: Context, key: String) {
        val vault = KeyVault(context)
        val others = all(context).filter { it != key }
        vault.write(KeyVault.GEMINI_KEY, key)
        if (others.isEmpty()) vault.remove(MORE) else vault.write(MORE, others.joinToString("\n"))
    }

    fun clear(context: Context) {
        KeyVault(context).remove(KeyVault.GEMINI_KEY)
        KeyVault(context).remove(MORE)
        synchronized(resting) { resting.clear() }
    }

    /** The key to use now: the first that isn't resting, else the one that rests the shortest. */
    fun pick(context: Context): String? {
        val keys = all(context)
        if (keys.isEmpty()) return null
        val now = System.currentTimeMillis()
        synchronized(resting) {
            return keys.firstOrNull { (resting[it] ?: 0L) <= now } ?: keys.minByOrNull { resting[it] ?: 0L }
        }
    }

    /** [key] hit its limit: use another one for a while. True if there is another key to try. */
    fun limited(context: Context, key: String): Boolean {
        synchronized(resting) { resting[key] = System.currentTimeMillis() + REST_MS }
        val now = System.currentTimeMillis()
        return synchronized(resting) { all(context).any { (resting[it] ?: 0L) <= now } }
    }

    fun count(context: Context): Int = all(context).size

    fun isResting(key: String): Boolean = synchronized(resting) { (resting[key] ?: 0L) > System.currentTimeMillis() }

    /** Removes one key; the next one (if any) becomes the first. */
    fun remove(context: Context, key: String) {
        val rest = all(context).filter { it != key }
        val vault = KeyVault(context)
        if (rest.isEmpty()) {
            clear(context)
            return
        }
        vault.write(KeyVault.GEMINI_KEY, rest.first())
        if (rest.size == 1) vault.remove(MORE) else vault.write(MORE, rest.drop(1).joinToString("\n"))
        synchronized(resting) { resting.remove(key) }
    }

    /** Makes [key] the one tried first. */
    fun makeFirst(context: Context, key: String) {
        if (key in all(context)) add(context, key)
    }

    /** "AIza…x9Kq": enough to tell the keys apart, never the whole secret. */
    fun mask(key: String): String = if (key.length <= 10) "••••" else key.take(4) + "…" + key.takeLast(4)
}
