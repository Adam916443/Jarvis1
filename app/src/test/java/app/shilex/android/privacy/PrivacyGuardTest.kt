package app.shilex.android.privacy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Guards the promises made to customers: nothing is backed up, sent in clear, exposed to other apps, or tracked. */
class PrivacyGuardTest {
    private val manifest = File("src/main/AndroidManifest.xml").readText()

    @Test
    fun noBackupNoCleartextNotDebuggableInTheManifest() {
        assertTrue(manifest.contains("""android:allowBackup="false""""))
        assertTrue(manifest.contains("""android:usesCleartextTraffic="false""""))
        assertFalse(manifest.contains("android:debuggable"))
    }

    @Test
    fun onlyTheLauncherActivityIsExported() {
        assertEquals(1, Regex("""android:exported="true"""").findAll(manifest).count())
    }

    @Test
    fun noAnalyticsOrAdsLibraries() {
        val gradle = File("build.gradle.kts").readText() + File("../gradle/libs.versions.toml").readText()
        listOf("firebase", "crashlytics", "analytics", "admob", "play-services-ads", "sentry", "appsflyer", "mixpanel", "facebook").forEach {
            assertFalse("found $it", gradle.contains(it, ignoreCase = true))
        }
    }

    @Test
    fun noKeysOrTokensInTheSource() {
        val key = Regex("""AIza[0-9A-Za-z_-]{30,}|\b\d{8,10}:AA[0-9A-Za-z_-]{30,}""")
        File("src").walkTopDown().filter { it.isFile && it.extension in setOf("kt", "xml", "json", "md", "kts") }.forEach {
            assertFalse("secret-looking text in ${it.path}", key.containsMatchIn(it.readText()))
        }
    }
}
