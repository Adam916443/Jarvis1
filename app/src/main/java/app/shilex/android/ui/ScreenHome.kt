package app.shilex.android.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private class NavItem(val label: String, val icon: Ic, val centerY: Float)

// Row centres measured on the mock-up (design units, origin at the screen's top-left corner).
private val NAV = listOf(
    NavItem("Home", Ic.Home, 218f), NavItem("Apps", Ic.Apps, 305f), NavItem("Media", Ic.Media, 368f),
    NavItem("Browser", Ic.Browser, 428f), NavItem("Settings", Ic.Settings, 487f), NavItem("About", Ic.About, 546f),
)

/** The quick actions, in the order of the mock-up (row by row). */
fun quickTiles(quick: (LocalCommand) -> Unit, ask: (String) -> Unit): List<QuickTileSpec> = listOf(
    QuickTileSpec("Open YouTube", YOUTUBE, Ic.Play, Color(0xFFFF3B30)) { if (!launchApp(it, YOUTUBE)) quick(LocalCommand.OpenApp("youtube")) },
    QuickTileSpec("Open Chrome", CHROME, Ic.Browser, Color(0xFF4C8BF5)) { if (!launchApp(it, CHROME)) quick(LocalCommand.OpenApp("chrome")) },
    QuickTileSpec("Search on YouTube", emptyList(), Ic.Search, Color(0xFF7FB6FF)) { ask("Open YouTube search and ask me what to search for.") },
    QuickTileSpec("Open Files", FILES, Ic.Folder, Color(0xFFFFC53D)) { if (!launchApp(it, FILES)) quick(LocalCommand.OpenApp("files")) },
    QuickTileSpec("Play Music", emptyList(), Ic.Music, Color(0xFFE05DD0)) { quick(LocalCommand.Media(MediaKey.Play)) },
    QuickTileSpec("Open Settings", SETTINGS_APP, Ic.Settings, Color(0xFF9AA7B4)) { if (!launchApp(it, SETTINGS_APP)) quick(LocalCommand.OpenApp("settings")) },
)

fun isOnline(context: Context): Boolean {
    val cm = context.getSystemService(ConnectivityManager::class.java)
    val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

/**
 * Screen mode: the landscape layout for a TV or monitor, laid out to the millimetre on the
 * mock-up (1540 x 796 design units, scaled to fit any screen).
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
    val name = remember { AppSettings(context).userName }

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
    var answer by remember { mutableStateOf<String?>(null) }
    val quick = { c: LocalCommand -> answer = assistant.quick(c) }
    val ask = { text: String -> assistant.startWithText(text) }

    var track by remember { mutableStateOf<NowPlaying.Track?>(null) }
    LaunchedEffect(Unit) { while (true) { track = NowPlaying.read(context); delay(3_000L) } }

    Box(Modifier.fillMaxSize()) {
        NightBackdrop(Modifier.fillMaxSize())
        DesignCanvas(1540f, 796f, Modifier.fillMaxSize()) {
            NightHorizon(Modifier.fillMaxSize())
            Header(onSettings = { tab = 4 })
            Sidebar(tab) { tab = it }
            StatusCard(now.title, now.live)

            if (tab == 0) {
                OrbWithRings(now.orb, level, { if (state.phase == Phase.Speaking) assistant.interrupt() else if (!now.live) toggleMic() },
                    Modifier.offset(357.dp, 158.dp).size(365.dp))
                val reply = state.lines.lastOrNull { !it.fromUser }?.text?.takeIf { state.phase != Phase.Off }
                GreetingBubble(name, reply, Modifier.offset(717.dp, 211.dp).size(345.dp, 210.dp))
                QuickPanel(quickTiles(quick, ask), context, answer)
            } else {
                Box(Modifier.offset(314.dp, 163.dp).size(1205.dp, 423.dp).glass(26.dp, strong = true).padding(18.dp)) {
                    when (tab) {
                        1 -> AppsPanel(assistant, activity)
                        2 -> MediaPanel(track, quick)
                        3 -> BrowserPanel(quick)
                        4 -> SettingsScreen(assistant)
                        else -> TermsPanel()
                    }
                }
            }

            MicPill(level, now.live, if (now.live) "${now.title}…" else "Tap to talk", toggleMic, Modifier.offset(362.dp, 603.dp).size(770.dp, 158.dp))
            NowPlayingCard(
                track,
                { quick(LocalCommand.Media(MediaKey.Previous)) },
                { quick(LocalCommand.Media(if (track?.playing == true) MediaKey.Pause else MediaKey.Play)) },
                { quick(LocalCommand.Media(MediaKey.Next)) },
                Modifier.offset(1169.dp, 586.dp).size(350.dp, 188.dp),
            )
        }
    }
}

@Composable
private fun BoxScope.Header(onSettings: () -> Unit) {
    val context = LocalContext.current
    var time by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { time = LocalDateTime.now(); delay(15_000L) } }
    val online = remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { while (true) { online.value = isOnline(context); delay(5_000L) } }

    LogoRing(Modifier.offset(37.dp, 30.dp).size(110.dp))
    Text(
        Branding.ASSISTANT_NAME.uppercase(Locale.ROOT), Modifier.offset(172.dp, 14.dp),
        fontSize = 64.sp, lineHeight = 74.sp, fontWeight = FontWeight.ExtraBold, fontStyle = FontStyle.Italic,
        color = Ice, letterSpacing = 1.sp, maxLines = 1,
    )
    Text("Your Personal AI Assistant", Modifier.offset(173.dp, 96.dp), fontSize = 26.sp, color = Color(0xFFD6E6FF), maxLines = 1)

    Box(Modifier.offset(1000.dp, 22.dp).width(292.dp), contentAlignment = Alignment.CenterEnd) {
        Text(time.format(DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH)), fontSize = 38.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
    }
    Box(Modifier.offset(1000.dp, 66.dp).width(292.dp), contentAlignment = Alignment.CenterEnd) {
        Text(time.format(DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.ENGLISH)), fontSize = 20.sp, color = Color(0xFFD6E6FF), maxLines = 1)
    }
    Box(Modifier.offset(1318.dp, 34.dp).size(2.dp, 56.dp).background(Color.White.copy(alpha = 0.3f)))
    HudIcon(Ic.Wifi, if (online.value) Color.White else Warning, 44.dp, Modifier.offset(1347.dp, 38.dp))
    Box(Modifier.offset(1424.dp, 34.dp).size(2.dp, 56.dp).background(Color.White.copy(alpha = 0.3f)))
    Box(Modifier.offset(1448.dp, 31.dp).size(58.dp).clip(CircleShape).clickable(onClick = onSettings), contentAlignment = Alignment.Center) {
        HudIcon(Ic.Settings, Color.White, 46.dp)
    }
    Box(
        Modifier.offset(640.dp, 44.dp).clip(RoundedCornerShape(14.dp)).background(Accent.copy(alpha = 0.12f))
            .border(1.dp, Accent.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
            .clickable { ScreenMode.set(context, false) }.padding(horizontal = 16.dp, vertical = 10.dp),
    ) { Text("Phone mode · وضع الهاتف", fontSize = 18.sp, color = Accent, maxLines = 1) }
}

@Composable
fun LogoRing(modifier: Modifier = Modifier) {
    val a = Accent
    val b = ElectricBlue
    Canvas(modifier) {
        val c = center
        val r = size.minDimension / 2f
        drawCircle(Brush.radialGradient(listOf(b.copy(alpha = 0.35f), Color.Transparent), c, r), r, c)
        val w = r * 0.13f
        drawArc(Brush.sweepGradient(listOf(a, b, Color.Transparent, a), c), 200f, 250f, false, Offset(c.x - r * 0.82f, c.y - r * 0.82f), androidx.compose.ui.geometry.Size(r * 1.64f, r * 1.64f), style = Stroke(w, cap = androidx.compose.ui.graphics.StrokeCap.Round))
        drawArc(a.copy(alpha = 0.85f), 20f, 170f, false, Offset(c.x - r * 0.58f, c.y - r * 0.58f), androidx.compose.ui.geometry.Size(r * 1.16f, r * 1.16f), style = Stroke(w * 0.8f, cap = androidx.compose.ui.graphics.StrokeCap.Round))
        drawArc(Color.White.copy(alpha = 0.9f), 230f, 100f, false, Offset(c.x - r * 0.36f, c.y - r * 0.36f), androidx.compose.ui.geometry.Size(r * 0.72f, r * 0.72f), style = Stroke(w * 0.55f, cap = androidx.compose.ui.graphics.StrokeCap.Round))
    }
}

@Composable
private fun BoxScope.Sidebar(selected: Int, onSelect: (Int) -> Unit) {
    Box(Modifier.offset(22.dp, 163.dp).size(272.dp, 423.dp).glass(26.dp, strong = true))
    NAV.forEachIndexed { i, item ->
        val on = i == selected
        val h = if (i == 0) 81f else 58f
        val rowMod = Modifier.offset(25.dp, (item.centerY - h / 2f).dp).size(259.dp, h.dp)
        Box(
            rowMod
                .clip(RoundedCornerShape(20.dp))
                .then(
                    if (on) Modifier
                        .background(Brush.horizontalGradient(listOf(Color(0xFF1B58E0), Color(0xFF2F86FF))), RoundedCornerShape(20.dp))
                        .border(1.5.dp, Color(0xFF7DB4FF), RoundedCornerShape(20.dp))
                    else Modifier,
                )
                .clickable { onSelect(i) },
        ) {
            Row(Modifier.fillMaxSize().padding(start = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                HudIcon(item.icon, Color.White, 40.dp)
                Spacer(Modifier.width(34.dp))
                Text(item.label, fontSize = 26.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, color = Color.White)
            }
        }
    }
}

@Composable
private fun BoxScope.StatusCard(voice: String, live: Boolean) {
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
    val green = Color(0xFF3CE06F)
    Box(Modifier.offset(22.dp, 605.dp).size(300.dp, 169.dp).glass(22.dp, strong = true))
    Box(Modifier.offset(44.dp, 628.dp).size(15.dp).background(green, CircleShape))
    Text("System Status", Modifier.offset(64.dp, 619.dp), fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
    val rows = listOf(
        Triple(Ic.Wifi, if (online) "Online" else "Offline", if (online) green else Warning),
        Triple(Ic.Battery, if (battery >= 0) "Battery: $battery%" else "Battery", if (battery in 0..15) Warning else green),
        Triple(Ic.Check, if (keys > 0) "Voice: $voice" else "Add a Gemini key", if (keys > 0) green else Warning),
    )
    rows.forEachIndexed { i, (icon, text, color) ->
        val cy = 674f + 36f * i
        HudIcon(icon, color, 26.dp, Modifier.offset(49.dp, (cy - 13f).dp))
        Text(text, Modifier.offset(94.dp, (cy - 15f).dp), fontSize = 22.sp, color = Color.White, maxLines = 1)
    }
}

@Composable
private fun BoxScope.QuickPanel(tiles: List<QuickTileSpec>, context: Context, answer: String?) {
    Box(Modifier.offset(1090.dp, 149.dp).size(429.dp, 389.dp).glass(26.dp, strong = true))
    HudIcon(Ic.Bolt, Color(0xFF39A0FF), 36.dp, Modifier.offset(1128.dp, 163.dp))
    Text("Quick Actions", Modifier.offset(1174.dp, 160.dp), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
    tiles.forEachIndexed { i, spec ->
        val col = i % 2
        val row = i / 2
        IconTile(spec, { spec.action(context) }, Modifier.offset((1104 + col * 210).dp, (216 + row * 109.5f).dp).size(194.dp, 94.dp))
    }
    answer?.let { Text(it, Modifier.offset(1110.dp, 520.dp).width(400.dp), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
}

// ---- panels for the other sidebar entries -----------------------------------------------------

private class AppEntry(val label: String, val pkg: String, val icon: ImageBitmap)

@Composable
private fun AppsPanel(assistant: AssistantViewModel, activity: List<ActivityLog.Entry>) {
    val context = LocalContext.current
    var sub by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("Apps", "Remember", "Tasks", "Activity").forEachIndexed { i, label ->
                val on = i == sub
                Text(
                    label, fontSize = 20.sp, fontWeight = FontWeight.Medium, color = if (on) Color.White else Accent,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) Accent.copy(alpha = 0.6f) else Accent.copy(alpha = 0.12f))
                        .clickable { sub = i }.padding(horizontal = 22.dp, vertical = 8.dp),
                )
            }
        }
        Box(Modifier.fillMaxSize().padding(top = 12.dp)) {
            when (sub) {
                0 -> {
                    val apps by produceState(emptyList<AppEntry>()) {
                        value = withContext(Dispatchers.Default) {
                            val pm = context.packageManager
                            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                            pm.queryIntentActivities(intent, 0)
                                .filter { it.activityInfo.packageName != context.packageName }
                                .sortedBy { it.loadLabel(pm).toString().lowercase() }
                                .mapNotNull { r ->
                                    runCatching { AppEntry(r.loadLabel(pm).toString(), r.activityInfo.packageName, r.loadIcon(pm).toBitmap(120, 120).asImageBitmap()) }.getOrNull()
                                }
                        }
                    }
                    LazyVerticalGrid(GridCells.Fixed(7), Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(apps) { app ->
                            Column(Modifier.clip(RoundedCornerShape(14.dp)).clickable { launchApp(context, listOf(app.pkg)) }.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Image(app.icon, app.label, Modifier.size(64.dp))
                                Text(app.label, fontSize = 15.sp, color = Color.White, maxLines = 1, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
                1 -> MemoryScreen()
                2 -> AutomationsScreen()
                else -> ActivityScreen(activity, assistant::clearActivity)
            }
        }
    }
}

@Composable
private fun MediaPanel(track: NowPlaying.Track?, quick: (LocalCommand) -> Unit) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        HudIcon(Ic.Music, Color(0xFFB65CFF), 72.dp)
        Text(track?.title ?: "Nothing playing", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(top = 14.dp))
        Text(track?.artist.orEmpty().ifBlank { if (track == null) "Allow notification access in Settings to see titles" else "" }, fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.padding(top = 26.dp), horizontalArrangement = Arrangement.spacedBy(34.dp), verticalAlignment = Alignment.CenterVertically) {
            for ((kind, key) in listOf(Ic.Prev to MediaKey.Previous, (if (track?.playing == true) Ic.Pause else Ic.Play) to (if (track?.playing == true) MediaKey.Pause else MediaKey.Play), Ic.Next to MediaKey.Next)) {
                Box(Modifier.size(84.dp).clip(CircleShape).border(2.dp, Accent, CircleShape).clickable { quick(LocalCommand.Media(key)) }, contentAlignment = Alignment.Center) {
                    HudIcon(kind, Color.White, 44.dp)
                }
            }
        }
    }
}

@Composable
private fun BrowserPanel(quick: (LocalCommand) -> Unit) {
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        HudIcon(Ic.Browser, Accent, 72.dp)
        val go = {
            if (text.isNotBlank()) runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(text.trim()))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
        androidx.compose.material3.OutlinedTextField(
            text, { text = it }, Modifier.padding(top = 16.dp).width(640.dp), singleLine = true,
            placeholder = { Text("Search Google") },
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { go() }),
        )
        Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            androidx.compose.material3.Button(onClick = { go() }) { Text("Search") }
            androidx.compose.material3.OutlinedButton(onClick = { if (!launchApp(context, CHROME)) quick(LocalCommand.OpenApp("chrome")) }) { Text("Open Chrome") }
        }
    }
}

@Composable
private fun TermsPanel() {
    Column(Modifier.fillMaxSize()) {
        Text("${Branding.ASSISTANT_NAME} · ${app.shilex.android.BuildConfig.VERSION_NAME}", fontSize = 20.sp, color = Accent)
        TermsText(Modifier.weight(1f).padding(top = 6.dp))
    }
}
