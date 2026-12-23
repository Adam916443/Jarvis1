package app.shilex.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import app.shilex.android.legal.Legal
import java.util.Locale

/** The full Terms, with an Arabic / English switch. Used by the first-run gate and About. */
@Composable
fun TermsText(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var arabic by remember { mutableStateOf(Locale.getDefault().language == "ar") }
    val blocks = remember(arabic) { Legal.load(context, arabic) }
    Column(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton({ arabic = true }) { Text("العربية", fontWeight = if (arabic) FontWeight.Bold else FontWeight.Normal) }
            TextButton({ arabic = false }) { Text("English", fontWeight = if (!arabic) FontWeight.Bold else FontWeight.Normal) }
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(blocks) { b ->
                val dir = TextDirection.Content
                when (b.kind) {
                    Legal.Kind.Title -> Text(b.text, style = MaterialTheme.typography.headlineSmall.copy(textDirection = dir), color = Accent)
                    Legal.Kind.Heading -> Text(b.text, style = MaterialTheme.typography.titleMedium.copy(textDirection = dir), color = Accent, modifier = Modifier.padding(top = 8.dp))
                    Legal.Kind.Paragraph -> Text(b.text, style = MaterialTheme.typography.bodyMedium.copy(textDirection = dir))
                }
            }
        }
    }
}

/** First run (and after a new Terms version): read, tick, accept. Declining closes the app. */
@Composable
fun TermsGate(onAccept: () -> Unit, onDecline: () -> Unit) {
    var agreed by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp)) {
        TermsText(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(agreed, { agreed = it })
            Text("I have read and agree · قرأت الشروط وأوافق عليها", style = MaterialTheme.typography.bodyMedium)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(onDecline, Modifier.weight(1f)) { Text("Decline · أرفض") }
            Button(onAccept, Modifier.weight(1f), enabled = agreed) { Text("I agree · أوافق") }
        }
    }
}
