package app.shilex.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shilex.android.Branding
import app.shilex.android.assistant.Phase
import app.shilex.android.assistant.UiState
import app.shilex.android.data.Settings as AppSettings
import app.shilex.android.local.LocalCommand
import app.shilex.android.local.MediaKey
import app.shilex.android.local.NowPlaying
import app.shilex.android.task.Task
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The phone Home, in the same look as Screen mode: night sky, ringed orb, greeting, tiles, mic bar. */
@Composable
internal fun PhoneHome(
    state: UiState,
    now: Status,
    level: Float,
    task: Task?,
    problem: Boolean,
    onMic: () -> Unit,
    onOrb: () -> Unit,
    onQuick: (LocalCommand) -> String,
    onSendText: (String) -> Unit,
) {
    val context = LocalContext.current
    val name = remember { AppSettings(context).userName }
    var time by remember { mutableStateOf(LocalDateTime.now()) }
    var track by remember { mutableStateOf<NowPlaying.Track?>(null) }
    var answer by remember { mutableStateOf<String?>(null) }
    var typing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { while (true) { time = LocalDateTime.now(); track = NowPlaying.read(context); delay(5_000L) } }
    val quick = { c: LocalCommand -> answer = onQuick(c) }
    val ask = { text: String -> onSendText(text) }
    val tiles = remember { quickTiles({ c -> answer = onQuick(c) }, { t -> onSendText(t) }) }
    val reply = state.lines.lastOrNull { !it.fromUser }?.text?.takeIf { state.phase != Phase.Off }

    Box(Modifier.fillMaxSize()) {
        NightBackdrop(Modifier.fillMaxSize())
        NightHorizon(Modifier.fillMaxSize(), moonX = 0.82f, moonY = 0.075f, moonR = 0.075f, ridgeTop = 0.80f)
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp)) {
            // Header
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                LogoRing(Modifier.size(52.dp))
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(Branding.ASSISTANT_NAME.uppercase(Locale.ROOT), fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, fontStyle = FontStyle.Italic, color = Ice, maxLines = 1)
                    Text("Your Personal AI Assistant", fontSize = 12.sp, color = Color(0xFFD6E6FF), maxLines = 1)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(time.format(DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH)), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text(time.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH)), fontSize = 12.sp, color = Color(0xFFD6E6FF))
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    now.badge, fontSize = 12.sp, color = if (now.live) Accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.border(1.dp, Accent.copy(alpha = 0.4f), RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 5.dp),
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "▭ Screen mode · وضع الشاشة", fontSize = 12.sp, color = Accent, maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Accent.copy(alpha = 0.12f))
                        .border(1.dp, Accent.copy(alpha = 0.6f), RoundedCornerShape(50))
                        .clickable { ScreenMode.set(context, true) }.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }

            // Orb and what it says
            Box(Modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.Center) {
                OrbWithRings(now.orb, level, onOrb, Modifier.size(214.dp))
            }
            Text(now.title.uppercase(), Modifier.fillMaxWidth(), fontSize = 16.sp, letterSpacing = 4.sp, color = Accent, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Text(now.hint, Modifier.fillMaxWidth().padding(top = 2.dp), fontSize = 12.sp, color = if (problem) Warning else MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2)
            task?.let { TaskCard(it, Modifier.padding(top = 8.dp)) }

            // Middle: the conversation if there is one, otherwise greeting, tiles and what's playing
            if (state.lines.isNotEmpty()) {
                Feed(state.lines, Modifier.weight(1f).fillMaxWidth().padding(top = 10.dp))
            } else {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.fillMaxWidth().glass(24.dp).padding(horizontal = 18.dp, vertical = 12.dp)) {
                        Row {
                            Text("Hello", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            Text(if (name.isNotBlank()) ", $name!" else "!", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Accent)
                        }
                        Text("How can I help you today?", fontSize = 15.sp, color = Color.White)
                    }
                    tiles.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            pair.forEach { spec -> IconTile(spec, { spec.action(context) }, Modifier.weight(1f).height(66.dp)) }
                        }
                    }
                    answer?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    if (track != null) {
                        NowPlayingCard(
                            track,
                            { quick(LocalCommand.Media(MediaKey.Previous)) },
                            { quick(LocalCommand.Media(if (track?.playing == true) MediaKey.Pause else MediaKey.Play)) },
                            { quick(LocalCommand.Media(MediaKey.Next)) },
                            Modifier.fillMaxWidth().height(150.dp),
                        )
                    }
                }
            }

            // Bottom: type a message, and the mic bar
            if (typing) InputBar(now.live, onMic, onSendText, Modifier.padding(top = 8.dp))
            MicPill(
                level, now.live, if (now.live) "${now.title}…" else "Tap to talk", onMic,
                Modifier.fillMaxWidth().padding(vertical = 10.dp).height(76.dp),
                onKeyboard = { typing = !typing },
            )
        }
    }
}
