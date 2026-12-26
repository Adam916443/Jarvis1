package app.shilex.android.ui

import app.shilex.android.Branding

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.shilex.android.assistant.Line
import app.shilex.android.local.LocalCommand
import app.shilex.android.local.MediaKey
import app.shilex.android.task.Task
import app.shilex.android.vision.VisionActivity

/**
 * The "Chat" Home: a small living orb with the status beside it, a row of one-tap chips, and the
 * conversation, which stays on screen (and comes back after a restart) so you carry on where you stopped.
 */
@Composable
fun ChatBody(
    orb: @Composable (Dp) -> Unit,
    title: String,
    hint: String,
    problem: Boolean,
    lines: List<Line>,
    task: Task?,
    onQuick: (LocalCommand) -> String,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            orb(112.dp)
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                Text(title.uppercase(), style = MaterialTheme.typography.titleMedium, color = Accent)
                Text(hint, style = MaterialTheme.typography.bodySmall, color = if (problem) Warning else Muted)
            }
        }
        Chips(onQuick)
        task?.let { TaskCard(it, Modifier.padding(top = 10.dp)) }
        Feed(lines, Modifier.weight(1f).fillMaxWidth().padding(top = 10.dp))
    }
}

@Composable
private fun Chips(onQuick: (LocalCommand) -> String) {
    val context = LocalContext.current
    var torch by remember { mutableStateOf(false) }
    var answer by remember { mutableStateOf<String?>(null) }
    Column {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("◉ Vision") { context.startActivity(Intent(context, VisionActivity::class.java)) }
            Chip(if (torch) "Torch off" else "Torch") { torch = !torch; answer = onQuick(LocalCommand.Torch(torch)) }
            Chip("Battery") { answer = onQuick(LocalCommand.Battery) }
            Chip("Time") { answer = onQuick(LocalCommand.Time) }
            Chip("Pause") { answer = onQuick(LocalCommand.Media(MediaKey.Pause)) }
        }
        answer?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 6.dp, start = 4.dp)) }
    }
}

@Composable
private fun Chip(label: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Text(
        label,
        style = MaterialTheme.typography.labelLarge,
        color = Accent,
        maxLines = 1,
        modifier = Modifier
            .background(Brush.horizontalGradient(listOf(Accent.copy(alpha = 0.16f), ElectricBlue.copy(alpha = 0.10f))), shape)
            .border(1.dp, Accent.copy(alpha = 0.5f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
    )
}

@Composable
internal fun Feed(lines: List<Line>, modifier: Modifier) {
    if (lines.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text(
                "Say \"${Branding.WAKE_PHRASE}\" or type below.\nYour conversation stays here, and ${Branding.ASSISTANT_NAME} remembers it next time.",
                style = MaterialTheme.typography.bodyMedium,
                color = Muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(24.dp),
            )
        }
        return
    }
    val list = rememberLazyListState()
    LaunchedEffect(lines.size, lines.lastOrNull()?.text) { list.animateScrollToItem(lines.lastIndex) }
    LazyColumn(modifier, state = list, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(lines, key = { it.id }) { line ->
            val mine = line.fromUser
            val shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = if (mine) 20.dp else 4.dp, bottomEnd = if (mine) 4.dp else 20.dp)
            Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
                Text(
                    line.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (mine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .widthIn(max = 300.dp)
                        .background(
                            if (mine) Brush.linearGradient(listOf(Accent, ElectricBlue)) else Brush.linearGradient(listOf(Surface, Surface)),
                            shape,
                        )
                        .border(1.dp, if (mine) Accent else MaterialTheme.colorScheme.outlineVariant, shape)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
    }
}
