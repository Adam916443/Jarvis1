package app.shilex.android.ui

import app.shilex.android.Branding

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shilex.android.control.ControlService
import app.shilex.android.data.Settings
import app.shilex.android.tools.Weather
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sin

/** A glass panel with cut corners and a cyan-to-blue edge, like the cards of a holographic dashboard. */
@Composable
fun HudCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = CutCornerShape(14.dp)
    Column(
        modifier
            .fillMaxWidth()
            .holoTilt(2f)
            .background(Brush.verticalGradient(listOf(ElectricBlue.copy(alpha = 0.16f), Surface.copy(alpha = 0.55f))), shape)
            .border(1.dp, Brush.linearGradient(listOf(Accent.copy(alpha = 0.9f), ElectricBlue.copy(alpha = 0.35f))), shape)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        content = content,
    )
}

/** The round "J" mark of the header. Our own shape: a ring with a mono letter. */
@Composable
fun LogoBadge(modifier: Modifier = Modifier) {
    val accent = Accent
    Box(modifier.size(44.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(44.dp)) {
            drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = 0.25f), Color.Transparent)), radius = size.minDimension)
            drawCircle(accent, size.minDimension / 2 - 2.dp.toPx(), style = Stroke(2.dp.toPx()))
            drawArc(
                ElectricBlue, startAngle = 200f, sweepAngle = 70f, useCenter = false,
                style = Stroke(3.dp.toPx(), cap = StrokeCap.Round),
            )
        }
        Text(Branding.ASSISTANT_NAME.take(1).uppercase(), style = TextStyle(fontFamily = MaterialTheme.typography.titleLarge.fontFamily, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Accent))
    }
}

/** "JARVIS" in big spaced letters with a glow, and the line under it. */
@Composable
fun Wordmark(name: String, tagline: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            name,
            style = TextStyle(
                fontFamily = MaterialTheme.typography.titleLarge.fontFamily,
                fontSize = 38.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 10.sp,
                color = Ice,
                shadow = Shadow(Accent, Offset.Zero, 28f),
            ),
        )
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            Box(Modifier.width(36.dp).height(1.dp).background(Accent.copy(alpha = 0.7f)))
            Text(tagline, style = MaterialTheme.typography.labelLarge, color = Accent, modifier = Modifier.padding(horizontal = 10.dp))
            Box(Modifier.width(36.dp).height(1.dp).background(Accent.copy(alpha = 0.7f)))
        }
    }
}

/** Time, date and (when a home city is known) the weather. */
@Composable
fun ClockCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            delay(60_000L - now.second * 1000L)
        }
    }
    val city = remember { Settings(context).homeCity }
    var weather by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(city) {
        if (city.isBlank()) return@LaunchedEffect
        val http = OkHttpClient()
        while (true) {
            weather = withContext(Dispatchers.IO) { runCatching { Weather.fetch(http, city) }.getOrNull() } ?: weather
            delay(30 * 60_000L)
        }
    }
    HudCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        now.format(DateTimeFormatter.ofPattern("hh:mm", Locale.ENGLISH)),
                        style = TextStyle(fontFamily = MaterialTheme.typography.titleLarge.fontFamily, fontSize = 34.sp, fontWeight = FontWeight.Light, color = Ice, shadow = Shadow(Accent, Offset.Zero, 14f)),
                    )
                    Text(
                        now.format(DateTimeFormatter.ofPattern("a", Locale.ENGLISH)),
                        style = MaterialTheme.typography.labelLarge, color = Accent, modifier = Modifier.padding(start = 6.dp, bottom = 6.dp),
                    )
                }
                Text(now.format(DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.ENGLISH)), style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
            weather?.let { line ->
                val temp = Regex("(-?\\d+(?:\\.\\d+)?)°C").find(line)?.groupValues?.get(1)?.toDoubleOrNull()?.let { "${Math.round(it)}°C" }
                Column(horizontalAlignment = Alignment.End) {
                    Text(skyEmoji(line), fontSize = 26.sp)
                    if (temp != null) Text(temp, style = MaterialTheme.typography.titleLarge, color = Accent)
                    Text(city, style = MaterialTheme.typography.labelMedium, color = Muted, maxLines = 1)
                }
            }
        }
    }
}

private fun skyEmoji(line: String): String {
    val l = line.lowercase()
    return when {
        "thunder" in l -> "⛈"
        "snow" in l -> "❄"
        "rain" in l || "drizzle" in l || "shower" in l -> "🌧"
        "fog" in l -> "🌫"
        "cloud" in l -> "☁"
        else -> if (LocalDateTime.now().hour in 6..18) "☀" else "🌙"
    }
}

/** A row of bars that move with the voice [level] (and idle in a gentle wave). */
@Composable
fun WaveBars(level: Float, modifier: Modifier = Modifier) {
    val accent = Accent
    val phase by rememberInfiniteTransition(label = "wave").animateFloat(
        0f, 6.2832f, infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart), label = "p",
    )
    Canvas(modifier.fillMaxWidth().height(34.dp)) {
        val bars = 34
        val gap = size.width / bars
        val v = level.coerceIn(0f, 1f)
        for (i in 0 until bars) {
            val edge = 1f - abs(i - bars / 2f) / (bars / 2f) * 0.75f
            val wave = 0.5f + 0.5f * sin(i * 0.55f + phase)
            val h = (3.dp.toPx() + size.height * (0.14f + 0.7f * v) * wave * edge).coerceAtMost(size.height)
            val x = gap * (i + 0.5f)
            drawLine(
                Brush.verticalGradient(listOf(accent, ElectricBlue), startY = size.height / 2 - h / 2, endY = size.height / 2 + h / 2),
                Offset(x, size.height / 2 - h / 2), Offset(x, size.height / 2 + h / 2), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round,
            )
        }
    }
}

/** The greeting, with a waveform under it. */
@Composable
fun GreetingCard(level: Float, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val name = remember { Settings(context).userName }
    val hello = when (LocalDateTime.now().hour) {
        in 5..11 -> "Good morning"
        in 12..17 -> "Good afternoon"
        else -> "Good evening"
    }
    HudCard(modifier) {
        Text(
            if (name.isBlank()) "$hello!" else "$hello, $name!",
            style = MaterialTheme.typography.headlineSmall.copy(letterSpacing = 0.5.sp), color = Accent,
        )
        Text("I'm ${Branding.ASSISTANT_NAME}. How can I help you today?", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 2.dp))
        Spacer(Modifier.height(10.dp))
        WaveBars(level)
    }
}

/** What is switched on, as a checklist. Honest: a tick only where the feature is really active. */
@Composable
fun FeaturesCard(telegramOn: Boolean, scheduled: Int, wakeOn: Boolean, modifier: Modifier = Modifier) {
    val items = listOf(
        "Ask anything" to true,
        "Phone control" to (ControlService.instance != null),
        "Wake word \"${Branding.WAKE_PHRASE}\"" to wakeOn,
        "Telegram control" to telegramOn,
        "Scheduled tasks" to (scheduled > 0),
        "Camera vision" to true,
    )
    HudCard(modifier) {
        Text("QUICK FEATURES", style = MaterialTheme.typography.titleSmall, color = Accent, modifier = Modifier.padding(bottom = 6.dp))
        items.forEach { (label, on) ->
            Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(18.dp).border(1.dp, if (on) Accent else Muted.copy(alpha = 0.5f), CutCornerShape(4.dp))
                        .background(if (on) Accent.copy(alpha = 0.18f) else Color.Transparent, CutCornerShape(4.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (on) Text("✓", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Text(label, style = MaterialTheme.typography.bodyMedium, color = if (on) MaterialTheme.colorScheme.onSurface else Muted, modifier = Modifier.padding(start = 12.dp))
            }
        }
    }
}

/** "Type or speak…": a mic on the left, a send button on the right. */
@Composable
fun InputBar(live: Boolean, onMic: () -> Unit, onSend: (String) -> Unit, modifier: Modifier = Modifier) {
    var text by remember { mutableStateOf("") }
    val send = {
        if (text.isNotBlank()) {
            onSend(text.trim())
            text = ""
        }
    }
    Row(
        modifier
            .fillMaxWidth()
            .background(Brush.horizontalGradient(listOf(ElectricBlue.copy(alpha = 0.14f), Surface.copy(alpha = 0.7f))), CircleShape)
            .border(1.dp, Brush.linearGradient(listOf(Accent, ElectricBlue.copy(alpha = 0.4f))), CircleShape)
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onMic, modifier = Modifier.size(46.dp).border(1.dp, Accent.copy(alpha = 0.7f), CircleShape)) {
            Icon(if (live) Icons.Filled.Close else MicIcon, contentDescription = if (live) "Stop" else "Talk", tint = Accent, modifier = Modifier.size(24.dp))
        }
        Box(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            if (text.isEmpty()) Text("Type or speak…", style = MaterialTheme.typography.bodyLarge, color = Muted)
            BasicTextField(
                text, { text = it },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(Accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        FilledIconButton(
            onClick = send,
            modifier = Modifier.size(46.dp),
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = ElectricBlue, contentColor = Color.White),
        ) {
            Icon(Icons.Filled.Send, contentDescription = "Send", modifier = Modifier.size(20.dp))
        }
    }
}

/** A faint beam of light rising from the projector base through the orb. */
@Composable
fun Modifier.holoBeam(): Modifier {
    val accent = Accent
    return this.drawBehind {
    val w = size.width
    val h = size.height
    val top = h * 0.05f
    val path = Path().apply {
        moveTo(w * 0.36f, top)
        lineTo(w * 0.64f, top)
        lineTo(w * 0.82f, h * 0.9f)
        lineTo(w * 0.18f, h * 0.9f)
        close()
    }
    drawPath(path, Brush.verticalGradient(listOf(Color.Transparent, accent.copy(alpha = 0.10f), ElectricBlue.copy(alpha = 0.22f)), startY = top, endY = h * 0.9f))
    }
}
