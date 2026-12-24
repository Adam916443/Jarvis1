package app.shilex.android.ui

import app.shilex.android.Branding

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.shilex.android.memory.MemoryRules
import app.shilex.android.memory.MemoryStore
import app.shilex.android.wake.WakeWordModel

private class Command(val title: String, val examples: String)

private val LOCAL = listOf(
    Command("Volume", "\"Volume 30 percent kar do\" · \"volume badhao\" · \"phone mute karo\""),
    Command("Music", "\"Music pause kar do\" · \"agla gaana\" · \"resume\""),
    Command("Flashlight", "\"Flashlight on karo\" · \"torch band karo\""),
    Command("Open apps", "\"YouTube kholo\" · \"open Calendar\" · \"Camera chalu karo\""),
    Command("Time, date, battery", "\"Kitne baje hai?\" · \"aaj ki date\" · \"kitni battery hai\""),
    Command("Timers and alarms", "\"5 minute ka timer\" · \"subah 6:30 ka alarm\""),
    Command("Stop", "\"Bas\" · \"stop\" · \"never mind\""),
)

private val TASKS = listOf(
    Command(
        "WhatsApp message",
        "\"WhatsApp Rahul ko bolo main 7 baje aaunga\". Asks if several Rahuls match, opens the chat with the message; " +
            "you check it and tap Send. With phone control on, it only says \"sent\" once the message shows in the chat.",
    ),
    Command(
        "Movie tickets",
        "\"Book 4 tickets for Pushpa tomorrow evening\". Opens your ticket app (BookMyShow, District or Paytm) or a web " +
            "search; you pick the show and seats and pay there. It never pays or books for you.",
    ),
    Command("Calls", "\"Call Mom\". Opens the dialer with the number; you tap Call."),
)

private val CLOUD = listOf(
    Command("Songs", "\"Play Kesariya on YouTube Music\""),
    Command("Your screen", "\"What's on my screen?\" · \"reply to this\" (needs phone control)"),
    Command("Questions", "Weather, facts, explanations, anything else"),
    Command("Reminders", "\"Remind me to call the bank at 5\""),
)

/** What can be done: on the phone, with the user's OK, or with Gemini. */
@Composable
fun AutomationsScreen() {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Column(Modifier.padding(top = 12.dp)) {
            Text("Automations", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Say \"${WakeWordModel.PHRASE}\", then the command. English, Hindi and Hinglish.",
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        Scheduled()
        Routines()
        Group("On this phone", "Works without internet and doesn't use your Gemini key.", Accent, "Local", LOCAL)
        Group("Tasks with your OK", "Gemini plans them; you finish anything that sends, calls or pays.", Warning, "Needs you", TASKS)
        Group("With Gemini", "Needs internet; uses your Gemini key.", Warning, "Gemini", CLOUD)
        Spacer(Modifier.height(8.dp))
    }
}

/** The user's routines: say the name to run them; made by voice ("make a routine called …"). */
@Composable
private fun Routines() {
    val context = LocalContext.current
    val store = remember { MemoryStore(context) }
    var routines by remember { mutableStateOf(store.routines()) }
    LifecycleResumeEffect(Unit) {
        routines = store.routines()
        onPauseOrDispose { }
    }
    Section(null) {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Routines", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        }
        Text(
            "Say a routine's name to run its steps. Make one by voice: \"make a routine called good night: alarm at 6:30, what's on tomorrow\".",
            style = MaterialTheme.typography.bodySmall,
            color = Muted,
            modifier = Modifier.padding(top = 2.dp, bottom = 6.dp),
        )
        routines.forEach { r ->
            InfoRow(r.name, r.steps.joinToString(" · ")) {
                if (r !== MemoryRules.GOOD_MORNING) {
                    TextButton(onClick = { store.deleteRoutine(r.name).also { routines = store.routines() } }) { Text("Delete") }
                }
            }
        }
    }
}

@Composable
private fun Group(title: String, detail: String, color: Color, badge: String, commands: List<Command>) {
    Section(null) {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Pill(badge, color)
        }
        Text(detail, style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 2.dp, bottom = 6.dp))
        commands.forEach { InfoRow(it.title, it.examples) }
    }
}

private val DAY_NAMES = listOf("M", "T", "W", "T", "F", "S", "S")

/** Tasks JARVIS does by itself at a time. Added here or by voice ("every Thursday at 9 …"). */
@Composable
private fun Scheduled() {
    val context = LocalContext.current
    val store = remember { app.shilex.android.automation.AutomationStore(context) }
    var list by remember { mutableStateOf(store.all()) }
    var adding by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        list = store.all()
        onPauseOrDispose { }
    }
    val refresh = { list = store.all() }
    // Live status while a task runs ("Waiting for internet…", "Running…").
    androidx.compose.runtime.LaunchedEffect(Unit) {
        while (true) { kotlinx.coroutines.delay(2_000L); list = store.all() }
    }
    Section(null) {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Scheduled tasks", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = { adding = true }) { Text("+ Add") }
        }
        Text(
            "${Branding.ASSISTANT_NAME} does these by itself with phone control: opens the app, reads the screen and tells you the result here and on Telegram. " +
                "If the internet is off it waits. If a task needs the screen and the phone is locked, you get a notification: unlock and it carries on. It never sends, calls or pays alone.",
            style = MaterialTheme.typography.bodySmall,
            color = Muted,
            modifier = Modifier.padding(top = 2.dp, bottom = 6.dp),
        )
        ReadyCheck()
        if (list.isEmpty()) Text("None yet. Try \"every Thursday at 9 open YouTube and tell me how many subscribers I have\".", style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(bottom = 8.dp))
        list.forEach { a ->
            val next = app.shilex.android.automation.AutomationRules.next(a, java.time.ZonedDateTime.now())
            val when_ = app.shilex.android.automation.AutomationRules.describeDays(a.days) + " " + app.shilex.android.automation.AutomationRules.clock(a.hour, a.minute)
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(a.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            when_ + (if (a.duePending != 0L) " · waiting to run" else next?.let { " · next ${app.shilex.android.automation.AutomationRules.humanIn(java.time.ZonedDateTime.now(), it)}" } ?: " · done"),
                            style = MaterialTheme.typography.bodySmall, color = Muted,
                        )
                    }
                    androidx.compose.material3.Switch(a.enabled, { on ->
                        app.shilex.android.automation.AutomationScheduler.setEnabled(context, a.id, on)
                        refresh()
                    })
                }
                if (a.lastResult.isNotEmpty()) Text("Last: ${a.lastResult}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 2.dp))
                Row {
                    TextButton(onClick = {
                        val msg = if (app.shilex.android.control.ControlService.instance == null) "Phone control is off, so screen tasks can't run. Turn it on first."
                        else "Started. The result appears here and in a notification."
                        android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_LONG).show()
                        app.shilex.android.automation.AutomationScheduler.runNow(context, a.id); refresh()
                    }) { Text("Run now") }
                    TextButton(onClick = { app.shilex.android.automation.AutomationScheduler.delete(context, a.id); refresh() }) { Text("Delete") }
                }
            }
        }
    }
    if (adding) AddScheduled(onDismiss = { adding = false }) {
        app.shilex.android.automation.AutomationScheduler.add(context, it)
        adding = false
        refresh()
    }
}

@Composable
private fun AddScheduled(onDismiss: () -> Unit, onAdd: (app.shilex.android.automation.Automation) -> Unit) {
    val context = LocalContext.current
    var task by remember { mutableStateOf("") }
    var days by remember { mutableStateOf(setOf<Int>()) }
    var hour by remember { mutableStateOf(21) }
    var minute by remember { mutableStateOf(0) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New scheduled task") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                androidx.compose.material3.OutlinedTextField(
                    task, { task = it }, label = { Text("What should ${Branding.ASSISTANT_NAME} do?") },
                    placeholder = { Text("Open YouTube and tell me how many subscribers I have") },
                    minLines = 2, modifier = Modifier.fillMaxWidth(),
                )
                Text("Days (none = once)", style = MaterialTheme.typography.labelMedium, color = Muted)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    DAY_NAMES.forEachIndexed { i, label ->
                        val day = i + 1
                        val on = day in days
                        androidx.compose.foundation.layout.Box(
                            Modifier.weight(1f)
                                .background(if (on) Accent.copy(alpha = 0.25f) else Color.Transparent, MaterialTheme.shapes.small)
                                .border(1.dp, if (on) Accent else MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small)
                                .clickable { days = if (on) days - day else days + day }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(label, color = if (on) Accent else Muted) }
                    }
                }
                TextButton(onClick = {
                    android.app.TimePickerDialog(context, { _, h, m -> hour = h; minute = m }, hour, minute, true).show()
                }) { Text("Time: ${app.shilex.android.automation.AutomationRules.clock(hour, minute)}") }
            }
        },
        confirmButton = {
            TextButton(
                enabled = task.isNotBlank(),
                onClick = {
                    val once = if (days.isEmpty()) app.shilex.android.automation.AutomationRules.nextClock(hour, minute, java.time.ZonedDateTime.now()).toInstant().toEpochMilli() else 0L
                    onAdd(app.shilex.android.automation.Automation(System.currentTimeMillis(), task.trim().take(40), task.trim(), days, hour, minute, onceAt = once))
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** What a task needs to run on its own, each with a button to fix it. Android blocks hidden phone use otherwise. */
@Composable
private fun ReadyCheck() {
    val context = LocalContext.current
    var tick by remember { mutableStateOf(0) }
    LifecycleResumeEffect(Unit) {
        tick++
        onPauseOrDispose { }
    }
    val alarms = context.getSystemService(android.app.AlarmManager::class.java)
    val power = context.getSystemService(android.os.PowerManager::class.java)
    val rows = listOf(
        Triple("Phone control (accessibility)", app.shilex.android.control.ControlService.instance != null) {
            context.startActivity(android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        },
        Triple("Exact alarms (runs on time)", android.os.Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
            context.startActivity(
                android.content.Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, android.net.Uri.parse("package:${context.packageName}"))
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        },
        Triple("Display over other apps (opens apps by itself)", android.provider.Settings.canDrawOverlays(context)) {
            context.startActivity(
                android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:${context.packageName}"))
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        },
        Triple("Battery: unrestricted", power.isIgnoringBatteryOptimizations(context.packageName)) {
            context.startActivity(android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        },
    )
    if (tick >= 0 && rows.any { !it.second }) {
        Text("Before tasks can run by themselves:", style = MaterialTheme.typography.labelMedium, color = Warning, modifier = Modifier.padding(bottom = 2.dp))
    }
    rows.forEach { (label, ok, fix) ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(if (ok) "✓" else "✗", color = if (ok) Accent else Warning, modifier = Modifier.padding(end = 8.dp))
            Text(label, style = MaterialTheme.typography.bodySmall, color = if (ok) Muted else MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            if (!ok) TextButton(onClick = fix) { Text("Fix") }
        }
    }
}
