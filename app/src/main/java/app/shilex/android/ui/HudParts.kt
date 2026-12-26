package app.shilex.android.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import app.shilex.android.assistant.Phase
import app.shilex.android.local.NowPlaying

/** Dark translucent panel with a glowing blue edge, the look of every card in the mock-up. */
@Composable
fun Modifier.glass(radius: Dp = 24.dp, strong: Boolean = false): Modifier {
    val shape = RoundedCornerShape(radius)
    val fill = lerp(MaterialTheme.colorScheme.background, ElectricBlue, 0.14f).copy(alpha = if (strong) 0.9f else 0.78f)
    return this
        .background(fill, shape)
        .border(1.6.dp, Brush.linearGradient(listOf(Accent.copy(alpha = 0.75f), ElectricBlue.copy(alpha = 0.25f), Accent.copy(alpha = 0.55f))), shape)
}

// ---- real app icons --------------------------------------------------------------------------

/** The icon of the first of these apps that is installed, loaded from the phone itself. */
@Composable
fun rememberAppIcon(candidates: List<String>): ImageBitmap? {
    val context = LocalContext.current
    return remember(candidates) {
        candidates.firstNotNullOfOrNull { pkg ->
            runCatching { context.packageManager.getApplicationIcon(pkg).toBitmap(160, 160).asImageBitmap() }.getOrNull()
        }
    }
}

fun launchApp(context: Context, candidates: List<String>): Boolean {
    for (pkg in candidates) {
        val intent = context.packageManager.getLaunchIntentForPackage(pkg) ?: continue
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onSuccess { return true }
    }
    return false
}

class QuickTileSpec(val label: String, val packages: List<String>, val fallback: Ic, val tint: Color, val action: (Context) -> Unit)

val YOUTUBE = listOf("com.google.android.youtube", "app.revanced.android.youtube")
val CHROME = listOf("com.android.chrome", "com.chrome.beta")
val FILES = listOf("com.google.android.apps.nbu.files", "com.google.android.documentsui", "com.android.documentsui", "com.sec.android.app.myfiles", "com.mi.android.globalFileexplorer")
val MUSIC = listOf("com.google.android.apps.youtube.music", "com.spotify.music", "com.sec.android.app.music", "com.miui.player", "com.google.android.music")
val SETTINGS_APP = listOf("com.android.settings")

/** A tile: the app's real icon (or a drawn glyph) and a two-line label. Sizes follow the tile's height. */
@Composable
fun IconTile(spec: QuickTileSpec, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val icon = rememberAppIcon(spec.packages)
    BoxWithConstraints(
        modifier
            .background(lerp(MaterialTheme.colorScheme.background, ElectricBlue, 0.2f).copy(alpha = 0.85f), RoundedCornerShape(16.dp))
            .border(1.dp, Accent.copy(alpha = 0.28f), RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
    ) {
        val h = maxHeight
        Row(Modifier.fillMaxSize().padding(start = h * 0.24f), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(h * 0.53f), contentAlignment = Alignment.Center) {
                if (icon != null) Image(icon, spec.label, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                else HudIcon(spec.fallback, spec.tint, h * 0.5f)
            }
            Spacer(Modifier.width(h * 0.17f))
            val words = spec.label.split(" ", limit = 2)
            Text(
                if (words.size == 2) words[0] + "\n" + words[1] else spec.label,
                fontSize = (h.value * 0.235f).sp,
                lineHeight = (h.value * 0.30f).sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
            )
        }
    }
}

// ---- orb with rings, bubble, mic bar, now playing -----------------------------------------------

@Composable
fun OrbWithRings(phase: Phase, level: Float, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val a = Accent
    val b = ElectricBlue
    val bg = MaterialTheme.colorScheme.background
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val r = size.minDimension / 2f
            drawCircle(Brush.radialGradient(listOf(b.copy(alpha = 0.55f), Color.Transparent), c, r * 1.12f), r * 1.12f, c)
            drawCircle(Brush.radialGradient(listOf(lerp(bg, b, 0.35f), bg), c, r), r * 0.9f, c)
            drawCircle(a.copy(alpha = 0.28f), r * 0.965f, c, style = Stroke(r * 0.07f))
            drawCircle(Brush.sweepGradient(listOf(a, b, a.copy(alpha = 0.5f), a), c), r * 0.965f, c, style = Stroke(r * 0.022f))
            drawCircle(a.copy(alpha = 0.55f), r * 0.86f, c, style = Stroke(r * 0.006f))
        }
        Orb(
            phase, Modifier.fillMaxSize(0.78f).clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick), level,
        )
    }
}

/** "Hello, Adam!" in a speech bubble whose tail points at the orb. Sizes follow the width (design: 345 wide). */
@Composable
fun GreetingBubble(name: String, lastReply: String?, modifier: Modifier = Modifier) {
    val a = Accent
    val b = ElectricBlue
    val bg = MaterialTheme.colorScheme.background
    BoxWithConstraints(modifier) {
        val s = maxWidth.value / 345f
        Canvas(Modifier.fillMaxSize()) {
            val u = size.width / 345f
            val body = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(androidx.compose.ui.geometry.Rect(0f, 0f, 345f * u, 167f * u), CornerRadius(34f * u))) }
            val tail = Path().apply { moveTo(56f * u, 166f * u); lineTo(23f * u, 204f * u); lineTo(100f * u, 166f * u); close() }
            val shape = Path.combine(androidx.compose.ui.graphics.PathOperation.Union, body, tail)
            drawPath(shape, Brush.verticalGradient(listOf(lerp(bg, b, 0.3f).copy(alpha = 0.9f), lerp(bg, b, 0.12f).copy(alpha = 0.92f))))
            drawPath(shape, Brush.linearGradient(listOf(a, b, a)), style = Stroke(3f * u))
        }
        Column(Modifier.padding(start = (37 * s).dp, top = (34 * s).dp, end = (24 * s).dp)) {
            if (lastReply == null) {
                Row {
                    Text("Hello", fontSize = (44 * s).sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                    Text(if (name.isNotBlank()) ", $name!" else "!", fontSize = (44 * s).sp, fontWeight = FontWeight.Bold, color = a, maxLines = 1)
                }
                Text("How can I help you today?", fontSize = (26 * s).sp, color = Color.White, modifier = Modifier.padding(top = (8 * s).dp), maxLines = 2)
            } else {
                Text(lastReply, fontSize = (26 * s).sp, lineHeight = (32 * s).sp, color = Color.White, maxLines = 4)
            }
        }
    }
}

/** The pill with the mic button, the waveform and the status word. Sizes follow its height (design: 158). */
@Composable
fun MicPill(level: Float, live: Boolean, status: String, onMic: () -> Unit, modifier: Modifier = Modifier, onKeyboard: (() -> Unit)? = null) {
    val a = Accent
    BoxWithConstraints(modifier.glass(radius = 200.dp, strong = true)) {
        val h = maxHeight
        val w = maxWidth
        Row(Modifier.fillMaxSize().padding(start = h * 0.108f, end = h * 0.1f), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(h * 0.78f)
                    .border(h * 0.02f, a, CircleShape)
                    .background(Brush.radialGradient(listOf(ElectricBlue.copy(alpha = 0.35f), Color.Transparent)), CircleShape)
                    .clip(CircleShape)
                    .clickable(onClick = onMic)
                    .semantics { contentDescription = if (live) "Stop" else "Talk" },
                contentAlignment = Alignment.Center,
            ) { HudIcon(if (live) Ic.Stop else Ic.Mic, a, h * 0.38f) }
            Spacer(Modifier.width(w * 0.05f))
            WaveBars(level, Modifier.weight(1f).height(h * 0.63f))
            Spacer(Modifier.width(w * 0.045f))
            Text(status, fontSize = (h.value * 0.215f).sp, fontWeight = FontWeight.Bold, color = a, maxLines = 1)
            if (onKeyboard != null) {
                Spacer(Modifier.width(w * 0.02f))
                Box(Modifier.size(h * 0.5f).clip(CircleShape).clickable(onClick = onKeyboard), contentAlignment = Alignment.Center) { HudIcon(Ic.Keyboard, a, h * 0.3f) }
            }
        }
    }
}

/** Now Playing: art, title, artist and the three controls. Design: 350 x 188. */
@Composable
fun NowPlayingCard(track: NowPlaying.Track?, onPrev: () -> Unit, onToggle: () -> Unit, onNext: () -> Unit, modifier: Modifier = Modifier) {
    val a = Accent
    val art = remember(track?.art) { track?.art?.asImageBitmap() }
    BoxWithConstraints(modifier.glass(radius = 22.dp)) {
        val s = maxWidth.value / 350f
        fun d(v: Float) = (v * s).dp
        Row(Modifier.offset(d(21f), d(16f)), verticalAlignment = Alignment.CenterVertically) {
            HudIcon(Ic.Music, Color(0xFFB65CFF), d(28f))
            Spacer(Modifier.width(d(14f)))
            Text("Now Playing", fontSize = (24 * s).sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
        Box(
            Modifier.offset(d(21f), d(63f)).size(d(107f)).clip(RoundedCornerShape(d(12f)))
                .background(Brush.linearGradient(listOf(ElectricBlue.copy(alpha = 0.6f), Color(0xFF1A0F33)))),
            contentAlignment = Alignment.Center,
        ) {
            if (art != null) Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else HudIcon(Ic.Music, Color.White.copy(alpha = 0.7f), d(44f))
        }
        Column(Modifier.offset(d(148f), d(56f)).width(d(185f))) {
            Text(track?.title ?: "Nothing playing", fontSize = (26 * s).sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
            Text(
                track?.artist?.ifBlank { null } ?: if (track == null) "Allow notification access" else "",
                fontSize = (21 * s).sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
            )
        }
        for ((cx, kind, click) in listOf(Triple(173f, Ic.Prev, onPrev), Triple(240f, if (track?.playing == true) Ic.Pause else Ic.Play, onToggle), Triple(309f, Ic.Next, onNext))) {
            Box(Modifier.offset(d(cx - 22f), d(152f - 22f)).size(d(44f)).clip(CircleShape).clickable(onClick = click), contentAlignment = Alignment.Center) {
                HudIcon(kind, Color.White, d(32f))
            }
        }
    }
}
