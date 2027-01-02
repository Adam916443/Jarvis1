package app.shilex.android.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.shilex.android.Branding
import app.shilex.android.assistant.AssistantViewModel
import app.shilex.android.api.LocalApiServer
import app.shilex.android.api.LocalApiService
import app.shilex.android.data.Settings as AppSettings
import app.shilex.android.data.KeyVault
import app.shilex.android.memory.MemoryStore
import app.shilex.android.notify.NotificationWatch
import app.shilex.android.orb.FloatingOrb
import app.shilex.android.study.StudyLock
import app.shilex.android.wake.WakeWordModel

@Composable
fun SettingsScreen(assistant: AssistantViewModel) {
    val context = LocalContext.current
    val wakeOn by assistant.wakeWord.collectAsStateWithLifecycle()
    var localOn by remember { mutableStateOf(assistant.localCommands) }
    var networkOn by remember { mutableStateOf(assistant.networkSpeech) }
    var engine by remember { mutableStateOf(assistant.speechEngine) }
    var batteryExempt by remember { mutableStateOf(assistant.batteryExempt) }
    LifecycleResumeEffect(Unit) {
        batteryExempt = assistant.batteryExempt
        engine = assistant.speechEngine
        onPauseOrDispose { }
    }
    val open = { action: String -> context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 12.dp))

        Section("You") {
            var name by remember { mutableStateOf(AppSettings(context).userName) }
            androidx.compose.material3.OutlinedTextField(
                name,
                { name = it.take(30); AppSettings(context).userName = name },
                label = { Text("Your name (for the greeting)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            )
        }

        Section("Theme") {
            ThemeSection()
        }

        Section("Gemini") {
            GeminiKeysManager(assistant)
            InfoRow("Default assistant", "Long-press Home or swipe from a corner to talk.") {
                TextButton(onClick = { open(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS) }) { Text("Open") }
            }
        }

        Section("Google Search") {
            var searchOn by remember { mutableStateOf(AppSettings(context).googleSearch) }
            SwitchRow(
                "Search Google while answering",
                "${Branding.ASSISTANT_NAME} looks things up (news, scores, prices) when you ask. Only the words of the question go to Google. Applies from the next conversation.",
                searchOn,
            ) { on ->
                searchOn = on
                AppSettings(context).googleSearch = on
            }
        }

        Section("Conversation") {
            var talkOn by remember { mutableStateOf(assistant.talkOver) }
            SwitchRow(
                "Talk over ${Branding.ASSISTANT_NAME}",
                "Speak while it answers to cut it off, also on the loudspeaker. An echo canceller on this phone removes its own voice first. Turn off if it cuts itself off.",
                talkOn,
            ) {
                talkOn = it
                assistant.talkOver = it
            }
            var waveOn by remember { mutableStateOf(assistant.waveToStop) }
            SwitchRow(
                "Wave to interrupt",
                "Wave a hand over the top of the phone while ${Branding.ASSISTANT_NAME} speaks to cut it off. With headphones you can also just talk over it.",
                waveOn,
            ) {
                waveOn = it
                assistant.waveToStop = it
            }
        }

        Section("Floating orb") {
            val prefs = remember { AppSettings(context) }
            var orbOn by remember { mutableStateOf(prefs.floatingOrb && FloatingOrb.allowed(context)) }
            LifecycleResumeEffect(Unit) {
                orbOn = prefs.floatingOrb && FloatingOrb.allowed(context)
                onPauseOrDispose { }
            }
            SwitchRow(
                "Use ${Branding.ASSISTANT_NAME} over any app",
                "A small orb floats over your apps. Tap to talk, double-tap to type, drag to move. " +
                    "Needs \"Display over other apps\"; it hides while ${Branding.ASSISTANT_NAME} is open.",
                orbOn,
            ) { on ->
                prefs.floatingOrb = on
                orbOn = on && FloatingOrb.allowed(context)
                if (on && !FloatingOrb.allowed(context)) {
                    context.startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
                FloatingOrb.sync(context)
            }
        }

        Section("Student lock") {
            val studyOn by StudyLock.on.collectAsStateWithLifecycle()
            var usageOk by remember { mutableStateOf(StudyLock.usageAllowed(context)) }
            LifecycleResumeEffect(Unit) {
                usageOk = StudyLock.usageAllowed(context)
                onPauseOrDispose { }
            }
            SwitchRow(
                "Student lock",
                "Say \"${Branding.WAKE_PHRASE}, student lock\" (or switch it on here). ${Branding.ASSISTANT_NAME} then stays completely silent, even if you ask it " +
                    "something, and asks Android to pin ${Branding.ASSISTANT_NAME} so Home and app switching are blocked. Say \"${Branding.WAKE_PHRASE}\" and then \"talk\", or tap the mic, to turn it off. " +
                    "Android's screen-pinning exit gesture is still available.",
                studyOn,
            ) { on -> if (on) StudyLock.start(context) else StudyLock.stop(context) }
            InfoRow(
                "Keep me in my app",
                "Android screen pinning keeps ${Branding.ASSISTANT_NAME} in front while Student lock is on. " +
                    (if (usageOk) "Usage access also watches which app was open when you enabled it. " else "Usage access is needed to watch which app was open. ") +
                    "If you leave the app you were in when you turned student lock on, ${Branding.ASSISTANT_NAME} says \"Go back to …\" until you return.",
            ) {
                TextButton(onClick = { open(Settings.ACTION_USAGE_ACCESS_SETTINGS) }) { Text(if (usageOk) "Change" else "Allow") }
            }
        }

        Section("My voice") {
            SpeakerSettings()
        }

        Section("Telegram") {
            TelegramSettings()
        }

        Section("Local API") {
            LocalApiSettings()
        }

        Section("Notifications") {
            var notifyOn by remember { mutableStateOf(NotificationWatch.allowed(context)) }
            LifecycleResumeEffect(Unit) {
                notifyOn = NotificationWatch.allowed(context)
                onPauseOrDispose { }
            }
            InfoRow(
                "What did I miss?",
                (if (notifyOn) "On. " else "Off. ") +
                    "Ask \"what did I miss?\" and hear messages from people first. Notifications stay in memory on this " +
                    "phone; Gemini gets a short summary only when you ask, with codes hidden.",
            ) {
                TextButton(onClick = { open(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }) { Text(if (notifyOn) "Change" else "Turn on") }
            }
        }

        Section("Wake word") {
            if (assistant.wakeWordAvailable) {
                SwitchRow(
                    "Say \"${WakeWordModel.PHRASE}\"",
                    "Heard on this phone only. Test model: not for release builds.",
                    wakeOn,
                ) { assistant.setWakeWord(it) }
                var lockedOn by remember { mutableStateOf(assistant.wakeWhenLocked) }
                SwitchRow(
                    "Answer while the phone is locked",
                    "Say \"${WakeWordModel.PHRASE}\" with the screen off and ${Branding.ASSISTANT_NAME} talks back. Only harmless things work " +
                        "until you unlock: time, weather, alarms, timers, reminders, music and volume. Calls, messages, apps and notes wait for you.",
                    lockedOn,
                    enabled = wakeOn,
                ) {
                    lockedOn = it
                    assistant.wakeWhenLocked = it
                }
                VoiceSetupRow(
                    saved = assistant.voiceSaved,
                    record = assistant::recordVoiceSample,
                    onSave = assistant::saveVoice,
                    onForget = assistant::forgetVoice,
                )
            } else {
                InfoRow("Not in this build", "The wake word ships once ${Branding.ASSISTANT_NAME} has its own model.")
            }
        }

        Section("Local commands") {
            SwitchRow(
                "Handle simple commands on the phone",
                "Volume, music, flashlight, apps, time, timers and alarms run here, without Gemini.",
                localOn,
            ) {
                localOn = it
                assistant.localCommands = it
            }
            SwitchRow(
                "Use the phone's speech service",
                "Better Hinglish, but sends what you say after the wake word to that service (usually Google) and needs internet. Off: speech stays on this phone.",
                networkOn,
                enabled = localOn,
            ) {
                networkOn = it
                assistant.networkSpeech = it
                engine = assistant.speechEngine
            }
            InfoRow("Speech heard by", engineText(engine))
        }

        Section("Learning") {
            var learnOn by remember { mutableStateOf(assistant.learning) }
            var learned by remember { mutableStateOf(assistant.learnedSummary()) }
            SwitchRow(
                "Learn from how I use ${Branding.ASSISTANT_NAME}",
                "Kept only on this phone: which commands you use and when, and your own phrases once Gemini has understood them. Never contacts.",
                learnOn,
            ) {
                learnOn = it
                assistant.learning = it
            }
            InfoRow("What it knows", learned) {
                TextButton(onClick = {
                    assistant.forgetLearned()
                    learned = assistant.learnedSummary()
                }) { Text("Forget") }
            }
        }

        Section("Permissions") {
            ControlCard(Modifier.padding(vertical = 8.dp), showWhenOn = true)
            InfoRow("Background running", if (batteryExempt) "Allowed. The phone won't stop the wake word." else "The phone may stop the wake word to save battery. Allow ${Branding.ASSISTANT_NAME} under Battery → Unrestricted.") {
                TextButton(onClick = {
                    if (batteryExempt) {
                        open(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                    } else {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }.onFailure { open(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS) }
                    }
                }) { Text(if (batteryExempt) "Open" else "Allow") }
            }
        }

        Section("Privacy") {
            InfoRow(
                "What leaves the phone",
                "The wake word and local commands stay on this phone. Gemini gets only requests the phone can't handle. " +
                    "No audio is recorded. The diagnostic log keeps timings and states, never your words.",
            )
            InfoRow(
                "Conversation memory",
                "The last part of your chat is kept encrypted on this phone so the next chat carries on from it. Gemini sees it as background when you talk.",
            ) {
                var cleared by remember { mutableStateOf(false) }
                TextButton(onClick = {
                    app.shilex.android.memory.ConversationStore.get(context).clear()
                    cleared = true
                }) { Text(if (cleared) "Cleared" else "Forget chat") }
            }
            InfoRow(
                "Erase all my data",
                "Deletes everything this app keeps on the phone: Gemini keys, Telegram link, notes, habits, scheduled tasks, voice profile and chat memory. The app then restarts empty.",
            ) {
                var confirm by remember { mutableStateOf(false) }
                TextButton(onClick = { confirm = true }) { Text("Erase") }
                if (confirm) androidx.compose.material3.AlertDialog(
                    onDismissRequest = { confirm = false },
                    title = { Text("Erase everything?") },
                    text = { Text("This cannot be undone. You will have to add your Gemini key again.") },
                    confirmButton = {
                        TextButton(onClick = {
                            confirm = false
                            context.getSystemService(android.app.ActivityManager::class.java).clearApplicationUserData()
                        }) { Text("Erase all") }
                    },
                    dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
                )
            }
            InfoRow("Standby", "Between requests only the wake word runs; Gemini is disconnected.")
            InfoRow(
                "Problem report",
                "Shares the last lines of the diagnostic log (timings, states and error codes; never your words or keys) so you can send them to whoever is fixing the app.",
            ) {
                TextButton(onClick = {
                    val text = runCatching {
                        java.io.File(context.filesDir, app.shilex.android.DiagFile.NAME).readLines().takeLast(120).joinToString("\n")
                    }.getOrDefault("").ifBlank { "The log is empty." }
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                    context.startActivity(Intent.createChooser(send, "Share log").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }) { Text("Share") }
            }
            val memory = remember { MemoryStore(context) }
            var notes by remember { mutableStateOf(memory.notes().size) }
            LifecycleResumeEffect(Unit) {
                notes = memory.notes().size
                onPauseOrDispose { }
            }
            InfoRow(
                "What ${Branding.ASSISTANT_NAME} remembers",
                "$notes memory node(s) you added or ${Branding.ASSISTANT_NAME} saved for you (see the Remember tab), kept on this phone only. Gemini sees one only when you ask about it.",
            ) {
                if (notes > 0) TextButton(onClick = { memory.clearNotes().also { notes = 0 } }) { Text("Forget all") }
            }
        }

        Section("Terms and Conditions · الشروط والأحكام") {
            var open by remember { mutableStateOf(false) }
            InfoRow("Read the full Terms", "Licence (GPL), data and privacy, your responsibilities, refunds, governing law.") {
                TextButton(onClick = { open = true }) { Text("Open") }
            }
            if (open) androidx.compose.material3.AlertDialog(
                onDismissRequest = { open = false },
                confirmButton = { TextButton(onClick = { open = false }) { Text("Close") } },
                text = { TermsText(Modifier.height(480.dp)) },
            )
        }

        Section("About") {
            InfoRow(Branding.ASSISTANT_NAME, "Version ${versionName(context)}")
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun LocalApiSettings() {
    val context = LocalContext.current
    val settings = remember { AppSettings(context) }
    val vault = remember { KeyVault(context) }
    val status by LocalApiServer.status.collectAsStateWithLifecycle()
    var enabled by remember { mutableStateOf(settings.localApiOn) }
    var token by remember { mutableStateOf(vault.read(KeyVault.LOCAL_API_TOKEN).orEmpty()) }
    var revealToken by remember { mutableStateOf(false) }
    var rotateConfirm by remember { mutableStateOf(false) }
    SwitchRow(
        "Enable API on this Wi-Fi",
        "Accept authenticated requests from devices on the same Wi-Fi. The app must stay running; Android shows a persistent notification.",
        enabled,
    ) { value ->
        enabled = value
        settings.localApiOn = value
        if (value) {
            if (token.isBlank()) {
                token = LocalApiServer.newToken()
                vault.write(KeyVault.LOCAL_API_TOKEN, token)
            }
            LocalApiService.start(context)
        } else {
            LocalApiService.stop(context)
        }
    }
    if (!token.isBlank()) {
        androidx.compose.material3.OutlinedTextField(
            value = token,
            onValueChange = {},
            label = { Text("Bearer token") },
            readOnly = true,
            singleLine = true,
            visualTransformation = if (revealToken) androidx.compose.ui.text.input.VisualTransformation.None
                else androidx.compose.ui.text.input.PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        )
        androidx.compose.foundation.layout.Row {
            TextButton(onClick = { revealToken = !revealToken }) { Text(if (revealToken) "Hide" else "Show") }
            TextButton(onClick = {
                context.getSystemService(android.content.ClipboardManager::class.java)
                    .setPrimaryClip(android.content.ClipData.newPlainText("JARVIS API token", token))
            }) { Text("Copy token") }
            TextButton(onClick = { rotateConfirm = true }) { Text("New token") }
        }
    }
    InfoRow("API status", status)
    InfoRow(
        "Base URL",
        LocalApiServer.baseUrl(context) ?: "Connect the phone to Wi-Fi; the address appears here.",
    )
    InfoRow(
        "Endpoints",
        "POST /v1/chat with {\"message\":\"...\"}; POST /v1/voice with {\"audio_base64\":\"...\",\"mime_type\":\"audio/ogg\"}. " +
            "Both return {\"reply\":\"...\"}. GET /v1/health checks the connection.",
    )
    InfoRow(
        "Remote actions and safety",
        "Only JARVIS's safe remote tools are available. Sending messages, calls, screen control and other personal or sensitive actions still need you on the phone.",
    )
    InfoRow(
        "Network security",
        "This local API uses HTTP, not HTTPS. Use it only on a trusted private Wi-Fi network; never expose or port-forward it to the internet.",
    )
    if (rotateConfirm) androidx.compose.material3.AlertDialog(
        onDismissRequest = { rotateConfirm = false },
        title = { Text("Replace API token?") },
        text = { Text("Clients using the current token will immediately lose access.") },
        confirmButton = {
            TextButton(onClick = {
                token = LocalApiServer.newToken()
                vault.write(KeyVault.LOCAL_API_TOKEN, token)
                rotateConfirm = false
            }) { Text("Replace") }
        },
        dismissButton = { TextButton(onClick = { rotateConfirm = false }) { Text("Cancel") } },
    )
}

private fun engineText(engine: String?) = when (engine) {
    "on-device" -> "The phone's on-device recogniser. No internet needed."
    "offline" -> "Offline model on this phone (Vosk). No internet needed; best with English words."
    "network" -> "The phone's speech service (usually Google). Needs internet."
    else -> "Nothing local is available, so Gemini hears every request."
}

private fun versionName(context: android.content.Context): String =
    runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
