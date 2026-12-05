package app.shilex.android.tools

import app.shilex.android.automation.Automation
import app.shilex.android.automation.AutomationRules
import app.shilex.android.automation.AutomationScheduler
import app.shilex.android.automation.AutomationStore
import org.json.JSONObject
import java.time.ZonedDateTime

/** Scheduled tasks by voice: "every Thursday at 9 open YouTube and tell me my subscribers". */
object AutomationTools {
    fun all(): List<PhoneTool> = listOf(Add, ListAll, Delete)

    private object Add : PhoneTool {
        override val name = "automation_add"

        override fun declaration() = Schema.function(
            name,
            "Schedules a task for ${app.shilex.android.Branding.ASSISTANT_NAME} to do by itself later, with phone control: open apps, read what's on screen and report. " +
                "It waits if the phone is offline or locked. It never sends, calls or pays unattended.",
            Schema.string("task", "What to do, in the user's words, complete enough to do alone (e.g. \"Open YouTube and tell me how many subscribers my channel has\").", required = true),
            Schema.string("time", "24-hour time like 21:00.", required = true),
            Schema.string("days", "daily, weekdays, weekend, or day names like thursday or mon,fri. Use \"once\" for a single time (the next time it is that clock time).", required = true),
            Schema.string("title", "A few words naming it."),
        )

        override suspend fun run(args: JSONObject, host: ToolHost): JSONObject {
            val task = args.text("task")
            if (task.isEmpty()) return Results.failed("no_task", "Ask what the task should do.")
            val (hour, minute) = AutomationRules.parseTime(args.text("time")) ?: return Results.failed("bad_time", "Ask for the time again, like 9 pm.")
            val days = AutomationRules.parseDays(args.text("days")) ?: return Results.failed("bad_days", "Ask which days: every day, weekdays, or day names.")
            val now = ZonedDateTime.now()
            val once = if (days.isEmpty()) AutomationRules.nextClock(hour, minute, now).toInstant().toEpochMilli() else 0L
            val a = Automation(System.currentTimeMillis(), args.text("title").ifEmpty { task.take(40) }, task, days, hour, minute, onceAt = once)
            AutomationScheduler.add(host.context, a)
            val next = AutomationRules.next(a, now)
            return Results.done(
                "Scheduled \"${a.title}\" ${AutomationRules.describeDays(days)} at ${AutomationRules.clock(hour, minute)}" +
                    (next?.let { " (${AutomationRules.humanIn(now, it)})" } ?: "") +
                    ". Remind the user that phone control must be on and the phone unlocked; if it is offline it waits.",
            )
        }
    }

    private object ListAll : PhoneTool {
        override val name = "automation_list"

        override fun declaration() = Schema.function(name, "Lists the scheduled tasks and how the last run went.")

        override suspend fun run(args: JSONObject, host: ToolHost): JSONObject {
            val all = AutomationStore(host.context).all()
            if (all.isEmpty()) return Results.done("No scheduled tasks.")
            return Results.done(
                all.joinToString("\n") {
                    "${it.title}: ${AutomationRules.describeDays(it.days)} ${AutomationRules.clock(it.hour, it.minute)}" +
                        (if (it.enabled) "" else " (off)") + (if (it.lastResult.isNotEmpty()) ". Last: ${it.lastResult}" else "")
                },
            )
        }
    }

    private object Delete : PhoneTool {
        override val name = "automation_delete"

        override fun declaration() = Schema.function(
            name,
            "Deletes a scheduled task by its title (or part of it).",
            Schema.string("title", "Words from the task's title.", required = true),
        )

        override suspend fun run(args: JSONObject, host: ToolHost): JSONObject {
            val words = args.text("title").lowercase()
            val matches = AutomationStore(host.context).all().filter { words.isNotEmpty() && (words in it.title.lowercase() || words in it.task.lowercase()) }
            return when {
                matches.isEmpty() -> Results.failed("not_found", "No scheduled task matches that.")
                matches.size > 1 -> Results.ask("Several match. Ask which.", matches.map { it.title })
                else -> {
                    AutomationScheduler.delete(host.context, matches.single().id)
                    Results.done("Deleted \"${matches.single().title}\".")
                }
            }
        }
    }
}
