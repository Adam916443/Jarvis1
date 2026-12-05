package app.shilex.android.automation

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.Duration
import java.time.ZonedDateTime

/**
 * A task JARVIS does by itself at a time: [task] is what the user would have said ("open YouTube
 * and tell me how many subscribers I have"). [days] are ISO days (1 = Monday … 7 = Sunday); empty
 * means once, at [onceAt]. [duePending] is when a run was due but hasn't finished (phone off,
 * offline or locked): it still runs as soon as it can.
 */
data class Automation(
    val id: Long,
    val title: String,
    val task: String,
    val days: Set<Int>,
    val hour: Int,
    val minute: Int,
    val enabled: Boolean = true,
    val onceAt: Long = 0L,
    val lastRunAt: Long = 0L,
    val lastResult: String = "",
    val duePending: Long = 0L,
)

object AutomationRules {
    /** The next time this should run after [from], or null when it never will again. */
    fun next(a: Automation, from: ZonedDateTime): ZonedDateTime? {
        if (!a.enabled) return null
        if (a.days.isEmpty()) {
            val at = java.time.Instant.ofEpochMilli(a.onceAt).atZone(from.zone)
            return at.takeIf { a.onceAt > 0 && it.isAfter(from) }
        }
        for (offset in 0..7) {
            val day = from.toLocalDate().plusDays(offset.toLong())
            if (day.dayOfWeek.value !in a.days) continue
            val at = day.atTime(a.hour, a.minute).atZone(from.zone)
            if (at.isAfter(from)) return at
        }
        return null
    }

    /** The first time on [from]'s day or the next at [hour]:[minute] (used for one-off tasks). */
    fun nextClock(hour: Int, minute: Int, from: ZonedDateTime): ZonedDateTime {
        val today = from.toLocalDate().atTime(hour, minute).atZone(from.zone)
        return if (today.isAfter(from)) today else today.plusDays(1)
    }

    /** "weekdays", "daily", "thu", "Monday, Friday", "الخميس"… to ISO days; empty for once; null if not understood. */
    fun parseDays(text: String): Set<Int>? {
        val words = text.lowercase().split(Regex("[,\\s/+&]+|\\band\\b")).filter { it.isNotBlank() }
        if (words.isEmpty() || words.all { it in ONCE }) return emptySet()
        val out = mutableSetOf<Int>()
        for (w in words) {
            when {
                w in ONCE -> Unit
                w in DAILY -> out += 1..7
                w in WEEKDAYS -> out += 1..5
                w in WEEKEND -> out += listOf(6, 7)
                else -> out += DAY_WORDS[w.take(3).takeIf { it.length == 3 } ?: w] ?: DAY_WORDS[w] ?: return null
            }
        }
        return out
    }

    fun describeDays(days: Set<Int>): String = when {
        days.isEmpty() -> "once"
        days.size == 7 -> "every day"
        days == setOf(1, 2, 3, 4, 5) -> "weekdays"
        else -> days.sorted().joinToString(", ") { DayOfWeek.of(it).name.take(3).lowercase().replaceFirstChar(Char::uppercase) }
    }

    fun clock(hour: Int, minute: Int) = "%02d:%02d".format(hour, minute)

    /** "21:00", "9:30", "9pm", "9:30 pm", "٢١:٠٠" to (hour, minute); null if not a time. */
    fun parseTime(text: String): Pair<Int, Int>? {
        val t = text.trim().lowercase().map { if (it in '٠'..'٩') ('0' + (it - '٠')) else it }.joinToString("")
        val m = Regex("^(\\d{1,2})(?::|\\.)?(\\d{2})?\\s*(am|pm|ص|م)?$").find(t) ?: return null
        var hour = m.groupValues[1].toInt()
        val minute = m.groupValues[2].ifEmpty { "0" }.toInt()
        when (m.groupValues[3]) {
            "pm", "م" -> if (hour in 1..11) hour += 12
            "am", "ص" -> if (hour == 12) hour = 0
        }
        return if (hour in 0..23 && minute in 0..59) hour to minute else null
    }

    fun humanIn(from: ZonedDateTime, to: ZonedDateTime): String {
        val d = Duration.between(from, to)
        return when {
            d.toMinutes() < 60 -> "in ${d.toMinutes().coerceAtLeast(1)} min"
            d.toHours() < 24 -> "in ${d.toHours()} h"
            else -> "in ${d.toDays()} d"
        }
    }

    fun encode(list: List<Automation>): String = JSONArray(
        list.map {
            JSONObject().put("id", it.id).put("title", it.title).put("task", it.task).put("days", JSONArray(it.days.toList()))
                .put("h", it.hour).put("m", it.minute).put("on", it.enabled).put("once", it.onceAt)
                .put("last", it.lastRunAt).put("res", it.lastResult).put("due", it.duePending)
        },
    ).toString()

    fun decode(json: String?): List<Automation> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val a = JSONArray(json)
            (0 until a.length()).mapNotNull { i ->
                val o = a.optJSONObject(i) ?: return@mapNotNull null
                val days = o.optJSONArray("days")?.let { d -> (0 until d.length()).map { d.getInt(it) }.toSet() } ?: emptySet()
                Automation(
                    o.getLong("id"), o.optString("title"), o.getString("task"), days, o.optInt("h"), o.optInt("m"),
                    o.optBoolean("on", true), o.optLong("once"), o.optLong("last"), o.optString("res"), o.optLong("due"),
                )
            }
        }.getOrDefault(emptyList())
    }

    private val ONCE = setOf("once", "today", "tomorrow", "one-off", "مرة")
    private val DAILY = setOf("daily", "everyday", "every", "يوميا", "يوميًا", "كل")
    private val WEEKDAYS = setOf("weekdays", "weekday")
    private val WEEKEND = setOf("weekend", "weekends")
    private val DAY_WORDS = mapOf(
        "mon" to 1, "tue" to 2, "wed" to 3, "thu" to 4, "fri" to 5, "sat" to 6, "sun" to 7,
        "الاثنين" to 1, "الإثنين" to 1, "الثلاثاء" to 2, "الاربعاء" to 3, "الأربعاء" to 3, "الخميس" to 4, "الجمعة" to 5, "السبت" to 6, "الأحد" to 7, "الاحد" to 7,
    )
}
