package app.shilex.android.ui

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Slider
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
import app.shilex.android.assistant.VoiceService
import app.shilex.android.data.Settings
import app.shilex.android.speaker.SpeakerLock

/** "Only wake for my voice": teach it five "Hey Jarvis", then strangers don't wake it. */
@Composable
fun ColumnScope.SpeakerSettings() {
    val context = LocalContext.current
    val settings = remember { Settings(context) }
    if (!SpeakerLock.available(context)) {
        InfoRow("Voice lock", "Not in this build.") {}
        return
    }
    val enrolling by SpeakerLock.enrolling.collectAsStateWithLifecycle()
    val enrolled by SpeakerLock.enrolled.collectAsStateWithLifecycle()
    val hint by SpeakerLock.hint.collectAsStateWithLifecycle()
    var hasProfile by remember { mutableStateOf(SpeakerLock.hasProfile(context)) }
    var on by remember { mutableStateOf(settings.speakerLock) }
    var bias by remember { mutableStateOf(settings.speakerBias) }
    LifecycleResumeEffect(enrolling) {
        hasProfile = SpeakerLock.hasProfile(context)
        on = settings.speakerLock
        onPauseOrDispose { }
    }

    if (enrolling) {
        InfoRow(
            "Teaching your voice  ($enrolled of ${SpeakerLock.SAMPLES})",
            hint.ifEmpty { "Say \"Hey ${Branding.ASSISTANT_NAME}\"." } + " Do it where you normally talk to it.",
        ) {
            TextButton(onClick = { SpeakerLock.cancelEnroll() }) { Text("Cancel") }
        }
        return
    }
    if (hasProfile) {
        SwitchRow(
            "Only wake for my voice",
            "If someone else says \"Hey ${Branding.ASSISTANT_NAME}\" it stays asleep. Tapping the mic always works. " +
                "This keeps out strangers and the TV; it is not a security lock (a recording of you could still wake it).",
            on,
        ) { value ->
            on = value
            settings.speakerLock = value
        }
        Text("Stricter  ↔  Looser", style = androidx.compose.material3.MaterialTheme.typography.labelMedium, color = Muted, modifier = Modifier.padding(top = 4.dp))
        Slider(
            value = -bias,
            onValueChange = { bias = -it; settings.speakerBias = -it },
            valueRange = -0.12f..0.12f,
        )
        Text(
            "If it ignores you, slide towards Looser. If others wake it, slide towards Stricter.",
            style = androidx.compose.material3.MaterialTheme.typography.bodySmall, color = Muted,
        )
        InfoRow("My voice", "Saved encrypted on this phone only.") {
            TextButton(onClick = { startTeaching(context, settings) }) { Text("Teach again") }
            TextButton(onClick = { SpeakerLock.forget(context); hasProfile = false; on = false }) { Text("Forget") }
        }
    } else {
        InfoRow(
            "Voice lock",
            "Teach ${Branding.ASSISTANT_NAME} your voice: say \"Hey ${Branding.ASSISTANT_NAME}\" five times. After that only you wake it. The voiceprint stays on this phone, encrypted.",
        ) {
            TextButton(onClick = { startTeaching(context, settings) }) { Text("Teach") }
        }
    }
}

private fun startTeaching(context: android.content.Context, settings: Settings) {
    settings.wakeWord = true // the samples are taken when the wake phrase is heard
    SpeakerLock.startEnroll()
    VoiceService.start(context)
}
