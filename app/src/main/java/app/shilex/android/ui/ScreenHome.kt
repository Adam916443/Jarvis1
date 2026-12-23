package app.shilex.android.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import app.shilex.android.Branding
import app.shilex.android.assistant.AssistantViewModel
import app.shilex.android.assistant.Phase
import app.shilex.android.assistant.UiState
import app.shilex.android.data.GeminiKeys
import app.shilex.android.data.Settings as AppSettings
import app.shilex.android.local.ActivityLog
import app.shilex.android.local.LocalCommand
import app.shilex.android.local.LocalPhase
import app.shilex.android.local.MediaKey
import app.shilex.android.local.NowPlaying
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private val SIDE = listOf("Home" to "⌂", "Remember" to "♥", "Tasks" to "⏱", "Activity" to "≡", "Settings" to "⚙", "About" to "ⓘ")

/**
 * Screen mode: the landscape layout for a TV or monitor. Sidebar on the left, the assistant in
 * the middle, quick actions on the right, and status, a mic bar and "now playing" along the bottom.
 */
@Composable
fun ScreenShell(
    assistant: AssistantViewModel,
    state: UiState,
    localPhase: LocalPhase,
    level: Float,
    activity: List<ActivityLog.Entry>,
    wakeOn: Boolean,
) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val now = status(state, localPhase, wakeOn)

    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) assistant.start() else assistant.micUnavailable()
    }
    val askForTool = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), assistant::permissionAnswered)
    LaunchedEffect(state.permissionNeeded) { state.permissionNeeded?.let(askForTool::launch) }
    val toggleMic = {
        if (now.live) assistant.stop()
        else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) assistant.start()
        else askMic.launch(Manifest.permission.RECORD_AUDIO)
    }

    Column(Modifier.fillMaxSize().hudFrame(Accent).padding(horizontal = 20.dp, vertical = 12.dp)) {
        TopBar(onSettings = { tab = 4 })
        Row(Modifier.weight(1f).padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.width(230.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Sidebar(tab, { tab = it }, Modifier.weight(1f))
                SystemStatus(now.title, now.live)
            }
            Box(Modifier.weight(1f).fillMaxHeight()) {
                when (tab) {
                    0 -> ScreenHome(assistant, state, level, now.title, now.orb, now.live, toggleMic)
                    1 -> MemoryScreen()
                    2 -> AutomationsScreen()
                    3 -> ActivityScreen(activity, assistant::clearActivity)
                    4 -> SettingsScreen(assistant)
                    else -> Column(Modifier.fillMaxSize()) { TermsText(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun TopBar(onSettings: () -> Unit) {
    val context = LocalContext.current
    var time by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { time = LocalDateTime.now(); delay(15_000L) } }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        LogoBadge()
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(Branding.ASSISTANT_NAME, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 6.sp), color = Ice)
            Text("Your Personal AI Assistant", style = MaterialTheme.typography.labelMedium, color = Muted)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(time.format(DateTimeFormatter.ofPattern("hh:mm a")), style = MaterialTheme.typography.titleLarge.copy(letterSpacing = 1.sp), color = Ice)
            Text(time.format(DateTimeFormatter.ofPattern("EEE, MMM d, yyyy")), style = MaterialTheme.typography.labelMedium, color = Muted)
        }
        Spacer(Modifier.width(16.dp))
        Box(
            Modifier
                .background(Accent.copy(alpha = 0.12f), MaterialTheme.shapes.small)
                .border(1.dp, Accent.copy(alpha = 0.6f), MaterialTheme.shapes.small)
                .clickable { ScreenMode.set(context, false) }
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) { Text("▯ Phone mode · وضع الهاتف", style = MaterialTheme.typography.labelMedium, color = Accent) }
        Spacer(Modifier.width(10.dp))
        Text("⚙", fontSize = 26.sp, color = Ice, modifier = Modifier.clickable(onClick = onSettings).padding(6.dp).semantics { contentDescription = "Settings" })
    }
}

@Composable
private fun Sidebar(selected: Int, onSelect: (Int) -> Unit, modifier: Modifier) {
    HudCard(modifier) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SIDE.forEachIndexed { i, (label, glyph) ->
                val on = i == selected
                val shape = RoundedCornerShape(14.dp)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(if (on) Brush.horizontalGradient(listOf(ElectricBlue, Accent.copy(alpha = 0.75f))) else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent)), shape)
                        .clickable { onSelect(i) }
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(glyph, fontSize = 20.sp, color = if (on) Color.White else Accent, modifier = Modifier.width(34.dp))
                    Text(label, style = MaterialTheme.typography.titleMedium, color = if (on) Color.White else MaterialTheme.colorScheme.onBackground)
                }
            }
        }
    }
}

@Composable
private fun SystemStatus(title: String, live: Boolean) {
    val context = LocalContext.current
    var online by remember { mutableStateOf(true) }
    var battery by remember { mutableIntStateOf(-1) }
    val keys = remember { GeminiKeys.count(context) }
    LaunchedEffect(Unit) {
        while (true) {
            online = isOnline(context)
            battery = context.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            delay(5_000L)
        }
    }
    HudCard {
        Text("System status", style = MaterialTheme.typography.titleSmall, color = Ice)
        StatusLine(if (online) "●" else "○", if (online) "Online" else "Offline", if (online) Color(0xFF4CE08A) else Warning)
        StatusLine("▮", if (battery >= 0) "Battery: $battery%" else "Battery", if (battery in 0..15) Warning else Color(0xFF4CE08A))
        StatusLine("◉", "Voice: $title", if (live) Accent else Muted)
        StatusLine("⚿", "Gemini keys: $keys", if (keys > 0) Color(0xFF4CE08A) else Warning)
    }
}

@Composable
private fun StatusLine(glyph: String, text: String, color: Color) {
    Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(glyph, color = color, modifier = Modifier.width(24.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, maxLines = 1)
    }
}

private fun isOnline(context: Context): Boolean {
    val cm = context.getSystemService(ConnectivityManager::class.java)
    val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

@Composable
private fun ScreenHome(
    assistant: AssistantViewModel,
    state: UiState,
    level: Float,
    title: String,
    orbPhase: Phase,
    live: Boolean,
    toggleMic: () -> Unit,
) {
    val context = LocalContext.current
    val name = remember { AppSettings(context).userName }
    var answer by remember { mutableStateOf<String?>(null) }
    val quick = { c: LocalCommand -> answer = assistant.quick(c) }
    val ask = { text: String -> assistant.startWithText(text) }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            BoxWithConstraints(Modifier.weight(1.3f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                val size = minOf(maxHeight, maxWidth * 0.55f)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(size).holoBeam(), contentAlignment = Alignment.Center) {
                        Orb(
                            phase = orbPhase,
                            level = level,
                            modifier = Modifier
                                .size(size)
                                .clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) {
                                    if (state.phase == Phase.Speaking) assistant.interrupt() else if (!live) toggleMic()
                                },
                        )
                    }
                    Bubble(name, state, Modifier.weight(1f).padding(start = 10.dp))
                }
            }
            QuickActions(quick, ask, answer, Modifier.weight(1f).fillMaxHeight())
        }
        Row(Modifier.fillMaxWidth().height(96.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            MicBar(level, title, live, toggleMic, Modifier.weight(1f).fillMaxHeight())
            NowPlayingCard(quick, Modifier.width(330.dp).fillMaxHeight())
        }
    }
}

@Composable
private fun Bubble(name: String, state: UiState, modifier: Modifier) {
    val shape = RoundedCornerShape(26.dp)
    // The last thing said, or the greeting when the chat is empty.
    val last = state.lines.lastOrNull { !it.fromUser }?.text
    Column(
        modifier
            .background(Brush.verticalGradient(listOf(ElectricBlue.copy(alpha = 0.18f), Surface.copy(alpha = 0.6f))), shape)
            .border(1.5.dp, Accent.copy(alpha = 0.75f), shape)
            .padding(horizontal = 22.dp, vertical = 16.dp),
    ) {
        if (last == null || state.phase == Phase.Off) {
            Row {
                Text("Hello", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.sp), color = Ice)
                if (name.isNotBlank()) Text(", $name!", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.sp), color = Accent)
                else Text("!", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = Accent)
            }
            Text("How can I help you today?", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 4.dp))
        } else {
            Text(last, style = MaterialTheme.typography.bodyLarge, maxLines = 5)
        }
    }
}

private class Tile(val glyph: String, val color: Color, val label: String, val action: () -> Unit)

@Composable
private fun QuickActions(quick: (LocalCommand) -> Unit, ask: (String) -> Unit, answer: String?, modifier: Modifier) {
    val tiles = listOf(
        Tile("▶", Color(0xFFFF3B30), "Open YouTube") { quick(LocalCommand.OpenApp("youtube")) },
        Tile("◍", Color(0xFF4C8BF5), "Open Chrome") { quick(LocalCommand.OpenApp("chrome")) },
        Tile("⌕", Color(0xFFFF5A5F), "Search on YouTube") { ask("Open YouTube search and ask me what to search for.") },
        Tile("▤", Color(0xFFFFC53D), "Open Files") { quick(LocalCommand.OpenApp("files")) },
        Tile("♫", Color(0xFFD65DB1), "Play Music") { quick(LocalCommand.Media(MediaKey.Play)) },
        Tile("⚙", Color(0xFF9AA7B4), "Open Settings") { quick(LocalCommand.OpenApp("settings")) },
    )
    HudCard(modifier) {
        Text("⚡ Quick Actions", style = MaterialTheme.typography.titleMedium, color = Ice)
        Column(Modifier.weight(1f).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            tiles.chunked(2).forEach { pair ->
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { tile ->
                        Row(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(Surface.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                                .clickable(onClick = tile.action)
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(tile.glyph, fontSize = 24.sp, color = tile.color, modifier = Modifier.width(36.dp))
                            Text(tile.label, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                        }
                    }
                }
            }
        }
        answer?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 2, modifier = Modifier.padding(top = 6.dp)) }
    }
}

@Composable
private fun MicBar(level: Float, title: String, live: Boolean, onMic: () -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier
            .background(Brush.horizontalGradient(listOf(ElectricBlue.copy(alpha = 0.16f), Surface.copy(alpha = 0.55f))), shape)
            .border(1.5.dp, Accent.copy(alpha = 0.75f), shape)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(64.dp)
                .border(2.dp, Accent, CircleShape)
                .clickable(onClick = onMic)
                .semantics { contentDescription = if (live) "Stop" else "Talk" },
            contentAlignment = Alignment.Center,
        ) { Text(if (live) "■" else "🎤", fontSize = 26.sp, color = Accent) }
        WaveBars(level, Modifier.weight(1f).height(54.dp).padding(horizontal = 14.dp))
        Text(if (live) "$title…" else "Tap to talk", style = MaterialTheme.typography.titleMedium, color = Accent, modifier = Modifier.padding(end = 14.dp))
    }
}

@Composable
private fun NowPlayingCard(quick: (LocalCommand) -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    var track by remember { mutableStateOf<NowPlaying.Track?>(null) }
    LaunchedEffect(Unit) { while (true) { track = NowPlaying.read(context); delay(3_000L) } }
    HudCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("♫ Now Playing", style = MaterialTheme.typography.labelLarge, color = Accent)
                Text(track?.title ?: "Nothing playing", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                Text(track?.artist?.ifBlank { null } ?: if (track == null) "Allow notification access to see titles" else "", style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 1)
            }
            Text("⏮", fontSize = 24.sp, color = Ice, modifier = Modifier.clickable { quick(LocalCommand.Media(MediaKey.Previous)) }.padding(8.dp))
            Text(if (track?.playing == true) "⏸" else "▶", fontSize = 28.sp, color = Ice, modifier = Modifier.clickable { quick(LocalCommand.Media(if (track?.playing == true) MediaKey.Pause else MediaKey.Play)) }.padding(8.dp))
            Text("⏭", fontSize = 24.sp, color = Ice, modifier = Modifier.clickable { quick(LocalCommand.Media(MediaKey.Next)) }.padding(8.dp))
        }
    }
}
