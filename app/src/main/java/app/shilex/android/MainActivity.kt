package app.shilex.android

import android.Manifest
import android.app.ActivityManager
import android.app.KeyguardManager
import android.content.Intent
import android.graphics.Color
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.shilex.android.assistant.AssistantViewModel
import app.shilex.android.assistant.VoiceService
import app.shilex.android.assistant.VoiceSession
import app.shilex.android.api.LocalApiService
import app.shilex.android.orb.FloatingOrb
import app.shilex.android.study.StudyLock
import app.shilex.android.ui.ShilexApp
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val assistant: AssistantViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // No screenshots, screen recording or recent-apps thumbnail of notes and chats.
        window.setFlags(
            android.view.WindowManager.LayoutParams.FLAG_SECURE,
            android.view.WindowManager.LayoutParams.FLAG_SECURE,
        )
        // The HUD is always dark: light icons on transparent system bars.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent { app.shilex.android.ui.ProvideTilt { ShilexApp(assistant) } }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                var studyLockWasOn = StudyLock.active
                StudyLock.on.collect { enabled ->
                    if (enabled && !isInLockTaskMode()) {
                        runCatching { startLockTask() }
                            .onFailure { Diag.w("study: screen pinning failed (${it.javaClass.simpleName})") }
                    } else if (!enabled && studyLockWasOn && isInLockTaskMode()) {
                        runCatching { stopLockTask() }
                            .onFailure { Diag.w("study: screen unpin failed (${it.javaClass.simpleName})") }
                    }
                    studyLockWasOn = enabled
                }
            }
        }
        if (savedInstanceState == null) listenIfAsked(intent)
    }

    private fun isInLockTaskMode(): Boolean =
        getSystemService(ActivityManager::class.java)?.lockTaskModeState
            ?.let { it != ActivityManager.LOCK_TASK_MODE_NONE } ?: false

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        listenIfAsked(intent)
    }

    override fun onStart() {
        super.onStart()
        VoiceSession.get(this).screenVisible = true
        FloatingOrb.appVisible = true
        FloatingOrb.sync(this)
        // After a reboot or a kill, the wake-word listener comes back when the app is opened.
        if (VoiceService.keepAlive(this)) VoiceService.start(this)
        if (LocalApiService.wanted(this)) LocalApiService.start(this)
        app.shilex.android.automation.AutomationScheduler.runDue(this)
    }

    // Leaving the screen no longer stops listening: VoiceService keeps the session going.
    override fun onStop() {
        super.onStop()
        VoiceSession.get(this).screenVisible = false
        FloatingOrb.appVisible = false
        FloatingOrb.sync(this)
    }

    /**
     * Opened as the phone's digital assistant (long-press / corner swipe): start listening
     * straight away, as long as the mic is already allowed and a key is saved.
     */
    private fun listenIfAsked(intent: Intent?) {
        if (intent?.action != Intent.ACTION_ASSIST) return
        val micAllowed = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        Diag.i("session: opened as assistant (mic allowed=$micAllowed)")
        if (!micAllowed || !assistant.state.value.hasKey) return
        // Never listen on a locked phone: whoever holds it could use the assistant.
        val keyguard = getSystemService(KeyguardManager::class.java)
        if (!keyguard.isKeyguardLocked) {
            assistant.start()
            return
        }
        Diag.i("session: phone locked, asking to unlock first")
        keyguard.requestDismissKeyguard(
            this,
            object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() = assistant.start()
            },
        )
    }
}
