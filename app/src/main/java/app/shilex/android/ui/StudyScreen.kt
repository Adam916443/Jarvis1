package app.shilex.android.ui

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.shilex.android.study.StudyLibrary
import app.shilex.android.study.StudyLock
import app.shilex.android.study.StudyPdf
import app.shilex.android.study.StudySession
import kotlinx.coroutines.launch

@Composable
fun StudyScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var subjects by remember { mutableStateOf(StudyLibrary.subjects(context)) }
    var draft by remember { mutableStateOf("") }
    var selectedName by remember { mutableStateOf(subjects.firstOrNull()?.name.orEmpty()) }
    var selectedPdfUri by remember {
        mutableStateOf(subjects.firstOrNull()?.let { StudyLibrary.selectedPdf(context, it.name)?.uri })
    }
    var minutes by remember { mutableStateOf("30") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var pickerSubject by remember { mutableStateOf<String?>(null) }
    val active by StudySession.active.collectAsState()
    val remaining by StudySession.remainingSeconds.collectAsState()
    val subject = subjects.firstOrNull { it.name == selectedName }
    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val target = pickerSubject
        if (uri != null && target != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                val name = runCatching {
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
                }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Study PDF"
                subjects = StudyLibrary.addPdf(context, target, name, uri)
                StudyLibrary.selectPdf(context, target, uri.toString())
                selectedName = target
                selectedPdfUri = uri.toString()
                error = null
            }.onFailure { error = it.message ?: "Couldn't add that PDF." }
        }
    }

    LaunchedEffect(subjects) {
        if (subjects.none { it.name == selectedName }) {
            val first = subjects.firstOrNull()
            selectedName = first?.name.orEmpty()
            selectedPdfUri = first?.let { StudyLibrary.selectedPdf(context, it.name)?.uri }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Study", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Add subjects and PDFs. Only the PDF selected for a timed session is sent to Gemini; the rest of your library stays private.",
            style = MaterialTheme.typography.bodyMedium,
            color = Muted,
        )

        active?.let { session ->
            HudCard {
                Text("STUDY SESSION", style = MaterialTheme.typography.titleSmall, color = Accent)
                Text(session.subject, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 6.dp))
                Text(
                    "${remaining / 60}:${(remaining % 60).toString().padStart(2, '0')} remaining · ${session.minutes} minutes",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Muted,
                    modifier = Modifier.padding(top = 4.dp),
                )
                TextButton(onClick = { StudySession.cancel(context) }) { Text("End session and unlock") }
            }
        }

        HudCard {
            Text("YOUR SUBJECTS", style = MaterialTheme.typography.titleSmall, color = Accent)
            subjects.forEach { item ->
                Row(
                    Modifier.fillMaxWidth().clickable {
                        selectedName = item.name
                        selectedPdfUri = StudyLibrary.selectedPdf(context, item.name)?.uri
                    }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(item.name, style = MaterialTheme.typography.titleMedium)
                        Text("${item.pdfs.size} PDF${if (item.pdfs.size == 1) "" else "s"}", style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                    TextButton(onClick = {
                        runCatching {
                            item.pdfs.forEach { pdf ->
                                runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(pdf.uri), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                            }
                            subjects = StudyLibrary.removeSubject(context, item.name)
                        }.onFailure { error = it.message ?: "Couldn't remove the subject." }
                    }) {
                        androidx.compose.material3.Icon(Icons.Filled.Delete, contentDescription = "Remove ${item.name}")
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    draft,
                    { draft = it.take(80) },
                    label = { Text("New subject") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    runCatching {
                        subjects = StudyLibrary.addSubject(context, draft)
                        selectedName = subjects.last().name
                        selectedPdfUri = null
                        draft = ""
                        error = null
                    }.onFailure { error = it.message ?: "Couldn't save the subject." }
                }) { Text("Add") }
            }
        }

        if (subject != null) {
            HudCard {
                Text("MATERIALS · ${subject.name}", style = MaterialTheme.typography.titleSmall, color = Accent)
                subject.pdfs.forEach { pdf ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(
                            pdf.name,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f).clickable { openPdf(context, pdf, { error = it }) },
                        )
                        TextButton(onClick = {
                            runCatching {
                                StudyLibrary.selectPdf(context, subject.name, pdf.uri)
                                selectedPdfUri = pdf.uri
                                error = null
                            }.onFailure { error = it.message ?: "Couldn't select that PDF." }
                        }) {
                            Text(if (selectedPdfUri == pdf.uri) "Selected" else "Use")
                        }
                        TextButton(onClick = {
                            runCatching {
                                subjects = StudyLibrary.removePdf(context, subject.name, pdf.uri)
                                runCatching {
                                    context.contentResolver.releasePersistableUriPermission(Uri.parse(pdf.uri), Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                if (selectedPdfUri == pdf.uri) selectedPdfUri = null
                            }.onFailure { error = it.message ?: "Couldn't remove the PDF." }
                        }) { Text("Remove") }
                    }
                }
                OutlinedButton(
                    onClick = {
                        pickerSubject = subject.name
                        pdfPicker.launch(arrayOf("application/pdf"))
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Add PDF") }
            }
        }

        HudCard {
            Text("FOCUS SESSION", style = MaterialTheme.typography.titleSmall, color = Accent)
            if (subject == null) {
                Text("Add a subject before starting a session.", color = Muted, modifier = Modifier.padding(top = 8.dp))
            } else {
                Text("Subject: ${subject.name}", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp))
                subject.pdfs.firstOrNull { it.uri == selectedPdfUri }?.let {
                    Text("PDF for this session: ${it.name}", style = MaterialTheme.typography.bodySmall, color = Muted)
                }
                OutlinedTextField(
                    minutes,
                    { minutes = it.filter(Char::isDigit).take(3) },
                    label = { Text("Duration in minutes (1-300)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                )
                Button(
                    enabled = !busy && active == null && (minutes.toIntOrNull() ?: 0) in 1..300,
                    onClick = {
                        val pdf = subject.pdfs.firstOrNull { it.uri == selectedPdfUri }
                        scope.launch {
                            busy = true
                            error = null
                            runCatching {
                                StudySession.start(context, okhttp3.OkHttpClient(), subject.name, minutes.toInt(), pdf)
                                StudyLock.announce("Study session started. ${subject.name}, ${minutes.toInt()} minutes.")
                            }.onFailure { error = it.message ?: "Couldn't start the study session." }
                            busy = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                ) { Text(if (busy) "Preparing selected PDF…" else "Start study session and lock") }
                Text(
                    "The student lock keeps ${app.shilex.android.Branding.ASSISTANT_NAME} quiet until you ask it to talk. The timer unlocks automatically when time is up.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        error?.let { Text(it, color = Warning, style = MaterialTheme.typography.bodyMedium) }
    }
}

private fun openPdf(context: android.content.Context, pdf: StudyPdf, onError: (String) -> Unit) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(pdf.uri), "application/pdf")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
    }.onFailure { onError("Couldn't open ${pdf.name}. Install a PDF reader and try again.") }
}
