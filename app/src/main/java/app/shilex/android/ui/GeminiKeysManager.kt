package app.shilex.android.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.shilex.android.assistant.AssistantViewModel
import app.shilex.android.data.GeminiKeys

/**
 * All Gemini keys: add one from each Google account, remove or reorder them. The first is used
 * until Gemini says it is at its limit; then the next takes over for a while.
 */
@Composable
fun ColumnScope.GeminiKeysManager(assistant: AssistantViewModel) {
    val context = LocalContext.current
    var keys by remember { mutableStateOf(GeminiKeys.all(context)) }
    var adding by remember { mutableStateOf(false) }
    val refresh = { keys = GeminiKeys.all(context) }
    LifecycleResumeEffect(Unit) {
        refresh()
        onPauseOrDispose { }
    }
    InfoRow(
        "API keys (${keys.size})",
        "Add a key from each Google account. The first is used until Gemini says it hit its limit, then the next one takes over. Keys are encrypted with Android Keystore on this phone.",
    ) {
        TextButton(onClick = { adding = !adding }) { Text(if (adding) "Close" else "+ Add") }
    }
    keys.forEachIndexed { i, key ->
        Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(GeminiKeys.mask(key), style = MaterialTheme.typography.titleMedium)
                Text(
                    when {
                        GeminiKeys.isResting(key) -> "at its limit, resting"
                        i == 0 -> "used first"
                        else -> "backup"
                    },
                    style = MaterialTheme.typography.bodySmall, color = if (GeminiKeys.isResting(key)) Warning else Muted,
                )
            }
            if (i > 0) TextButton(onClick = { GeminiKeys.makeFirst(context, key); refresh() }) { Text("Use first") }
            TextButton(onClick = { assistant.removeKey(key); refresh() }) { Text("Remove") }
        }
    }
    if (adding) {
        KeyForm(onSave = { key ->
            assistant.saveKey(key).also {
                if (it == null) {
                    adding = false
                    refresh()
                }
            }
        })
    }
}
