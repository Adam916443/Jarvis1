package app.shilex.android.automation

import android.content.Context
import app.shilex.android.data.KeyVault

/** The user's scheduled tasks, encrypted on the phone like the notes. */
class AutomationStore(context: Context) {
    private val prefs = context.getSharedPreferences("automations", Context.MODE_PRIVATE)
    private val vault = KeyVault(context)

    @Synchronized
    fun all(): List<Automation> {
        val stored = prefs.getString(KEY, null) ?: return emptyList()
        val json = vault.unseal(stored) ?: return emptyList()
        return AutomationRules.decode(json)
    }

    @Synchronized
    fun get(id: Long): Automation? = all().firstOrNull { it.id == id }

    @Synchronized
    fun put(a: Automation) = save(all().filterNot { it.id == a.id } + a)

    @Synchronized
    fun delete(id: Long) = save(all().filterNot { it.id == id })

    @Synchronized
    fun update(id: Long, change: (Automation) -> Automation) {
        val current = get(id) ?: return
        put(change(current))
    }

    private fun save(list: List<Automation>) {
        val sealed = runCatching { vault.seal(AutomationRules.encode(list)) }.getOrNull() ?: return
        prefs.edit().putString(KEY, sealed).apply()
    }

    private companion object {
        const val KEY = "list"
    }
}
