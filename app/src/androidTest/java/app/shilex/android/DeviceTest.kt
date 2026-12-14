package app.shilex.android

import android.content.Context
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.shilex.android.automation.Automation
import app.shilex.android.automation.AutomationStore
import app.shilex.android.data.KeyVault
import app.shilex.android.learn.Habits
import app.shilex.android.memory.MemoryStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Runs on a real (emulated) Android: the Keystore, the encrypted files and the app starting. */
@RunWith(AndroidJUnit4::class)
class DeviceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test fun keystoreSealsAndOpens() {
        val vault = KeyVault(context)
        val sealed = vault.seal("secret note")
        assertFalse(sealed.contains("secret"))
        assertEquals("secret note", vault.unseal(sealed))
        assertNull(vault.unseal("not sealed at all"))
    }

    @Test fun notesAreEncryptedOnDisk() {
        val store = MemoryStore(context)
        store.clearNotes()
        store.addNote("mom's name → Heba")
        assertTrue(store.notes().any { "Heba" in it.text })
        val raw = context.getSharedPreferences("memory", Context.MODE_PRIVATE).getString("notes", "") ?: ""
        assertFalse("notes must not be stored as plain text", raw.contains("Heba"))
        store.clearNotes()
    }

    @Test fun scheduledTasksAreEncryptedOnDisk() {
        val store = AutomationStore(context)
        val a = Automation(4242L, "subs", "open YouTube and read my subscribers", setOf(4), 9, 0)
        store.put(a)
        assertEquals(a, store.get(4242L))
        val raw = context.getSharedPreferences("automations", Context.MODE_PRIVATE).getString("list", "") ?: ""
        assertFalse(raw.contains("YouTube"))
        store.delete(4242L)
        assertNull(store.get(4242L))
    }

    @Test fun habitsAreEncryptedOnDisk() {
        val file = File(context.cacheDir, "habits-test.json").also { it.delete() }
        val vault = KeyVault(context)
        val habits = Habits(file, seal = { vault.seal(it) }, unseal = { vault.unseal(it) })
        habits.learn(app.shilex.android.local.LocalCommand.Battery)
        habits.record(app.shilex.android.local.LocalCommand.Battery, 9)
        assertTrue(file.exists())
        assertFalse(file.readText().startsWith("{"))
        file.delete()
    }

    /** The whole voiceprint pipeline on Android (features + ONNX model) must agree with the Python reference. */
    @Test fun voiceprintMatchesReference() {
        assertTrue("speaker model must be in the debug assets", app.shilex.android.speaker.SpeakerModel.available(context))
        val golden = org.json.JSONObject(InstrumentationRegistry.getInstrumentation().context.assets.open("speaker_golden.json").bufferedReader().readText())
        var state = 12345L
        val pcm = ShortArray(24_000) { n ->
            state = (state * 1103515245L + 12345L) and 0x7fffffffL
            val noise = (state / 2147483648.0 - 0.5) * 2000.0
            val v = 6000 * Math.sin(2 * Math.PI * 220 * n / 16000) + 3000 * Math.sin(2 * Math.PI * 1330 * n / 16000) * Math.sin(2 * Math.PI * 3 * n / 16000) + noise
            Math.round(v).toShort()
        }
        val print = app.shilex.android.speaker.SpeakerModel(context).embed(pcm)!!
        val want = golden.getJSONArray("emb").let { a -> FloatArray(a.length()) { a.getDouble(it).toFloat() } }
        val cos = app.shilex.android.speaker.SpeakerModel.cosine(print, want)
        assertTrue("voiceprint differs from the reference (cosine $cos)", cos > 0.99f)
    }

    @Test fun appStartsWithoutCrashing() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
            scenario.onActivity { assertNotNull(it) }
        }
    }
}
