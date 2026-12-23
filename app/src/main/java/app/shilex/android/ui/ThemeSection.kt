package app.shilex.android.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Settings → Theme: five looks, each with its own colours, corners, type and Home order. */
@Composable
fun ThemeSection() {
    val context = LocalContext.current
    val selected = HudPalette.current
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        var chat by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(app.shilex.android.data.Settings(context).chatLayout) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Screen mode · وضع الشاشة", style = MaterialTheme.typography.titleMedium)
                Text("Landscape layout for a TV or monitor. Off = normal phone layout.", style = MaterialTheme.typography.bodySmall, color = Muted)
            }
            androidx.compose.material3.Switch(ScreenMode.on, { ScreenMode.set(context, it) })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Chat home", style = MaterialTheme.typography.titleMedium)
                Text("Conversation always on screen. Off = the card dashboard.", style = MaterialTheme.typography.bodySmall, color = Muted)
            }
            androidx.compose.material3.Switch(chat, { chat = it; app.shilex.android.data.Settings(context).chatLayout = it })
        }
        HudTheme.entries.forEach { theme ->
            val on = theme == selected
            val shape = theme.corners[1]
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(theme.background, shape)
                    .border(BorderStroke(if (on) 2.dp else 1.dp, if (on) theme.primary else theme.primary.copy(alpha = 0.3f)), shape)
                    .clickable { HudPalette.choose(context, theme) }
                    .semantics { contentDescription = "${theme.label}${if (on) ", selected" else ""}" }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                    for (c in listOf(theme.primary, theme.second, theme.ice)) {
                        Box(Modifier.size(22.dp).background(c, CircleShape).border(1.dp, theme.background, CircleShape))
                    }
                }
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(
                        theme.label,
                        color = theme.primary,
                        fontFamily = theme.font,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(theme.blurb, color = theme.muted, style = MaterialTheme.typography.bodySmall)
                }
                if (on) Text("✓", color = theme.primary, style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}
