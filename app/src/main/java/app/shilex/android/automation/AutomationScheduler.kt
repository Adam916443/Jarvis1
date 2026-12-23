package app.shilex.android.automation

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import app.shilex.android.Branding
import app.shilex.android.Diag
import app.shilex.android.MainActivity
import app.shilex.android.R
import java.time.ZoneId
import java.time.ZonedDateTime

/** Sets the alarm for each task's next run, and starts [AutomationService] when one is due. */
object AutomationScheduler {
    fun add(context: Context, a: Automation) {
        AutomationStore(context).put(a)
        schedule(context, a)
    }

    fun delete(context: Context, id: Long) {
        context.getSystemService(AlarmManager::class.java).cancel(pending(context, id))
        AutomationStore(context).delete(id)
    }

    fun setEnabled(context: Context, id: Long, on: Boolean) {
        val store = AutomationStore(context)
        store.update(id) { it.copy(enabled = on) }
        store.get(id)?.let { if (on) schedule(context, it) else context.getSystemService(AlarmManager::class.java).cancel(pending(context, id)) }
    }

    /** Alarms are gone after a reboot or an update: set them again, and run what came due meanwhile. */
    fun rescheduleAll(context: Context) {
        val store = AutomationStore(context)
        val now = ZonedDateTime.now()
        for (a in store.all()) {
            if (!a.enabled) continue
            // A run that was due while the phone was off or the app was not running.
            if (a.duePending == 0L && missed(a, now)) store.update(a.id) { it.copy(duePending = System.currentTimeMillis()) }
            schedule(context, store.get(a.id) ?: a)
        }
        runDue(context)
    }

    fun runNow(context: Context, id: Long) {
        AutomationStore(context).update(id) { it.copy(duePending = System.currentTimeMillis()) }
        runDue(context)
    }

    /** Starts the service if any task is waiting to run. From the background Android may refuse; then a tap does it. */
    fun runDue(context: Context) {
        val waiting = AutomationStore(context).all().filter { it.duePending != 0L }
        if (waiting.isEmpty() || AutomationService.running) return
        val started = runCatching {
            ContextCompat.startForegroundService(context, Intent(context, AutomationService::class.java))
        }.isSuccess
        if (!started) {
            Diag.w("automation: couldn't start from the background, asking for a tap")
            tapNotification(context, waiting.first().title)
        }
    }

    internal fun onAlarm(context: Context, id: Long) {
        val store = AutomationStore(context)
        val a = store.get(id) ?: return
        if (!a.enabled) return
        store.update(id) { it.copy(duePending = it.duePending.takeIf { d -> d != 0L } ?: System.currentTimeMillis()) }
        val after = AutomationRules.next(a, ZonedDateTime.now().plusSeconds(1))
        if (after == null && a.days.isEmpty()) store.update(id) { it.copy(enabled = false) } else schedule(context, a)
        Diag.i("automation: due")
        runDue(context)
    }

    private fun missed(a: Automation, now: ZonedDateTime): Boolean {
        if (a.days.isEmpty()) return a.onceAt in 1 until now.toInstant().toEpochMilli() && a.lastRunAt < a.onceAt && now.toInstant().toEpochMilli() - a.onceAt < DAY_MS
        // The last scheduled time before now (within a day) that hasn't run.
        for (back in 0..1) {
            val day = now.toLocalDate().minusDays(back.toLong())
            if (day.dayOfWeek.value !in a.days) continue
            val at = day.atTime(a.hour, a.minute).atZone(now.zone)
            if (at.isBefore(now) && at.toInstant().toEpochMilli() > a.lastRunAt && now.toInstant().toEpochMilli() - at.toInstant().toEpochMilli() < DAY_MS) return true
        }
        return false
    }

    private fun schedule(context: Context, a: Automation) {
        val at = AutomationRules.next(a, ZonedDateTime.now(ZoneId.systemDefault())) ?: return
        val alarms = context.getSystemService(AlarmManager::class.java)
        val millis = at.toInstant().toEpochMilli()
        // setAlarmClock needs no special permission, fires on the minute even in Doze, and lets the
        // app start its service from the background (plain inexact alarms don't).
        val show = PendingIntent.getActivity(context, 6, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        alarms.setAlarmClock(AlarmManager.AlarmClockInfo(millis, show), pending(context, a.id))
    }

    private fun pending(context: Context, id: Long): PendingIntent = PendingIntent.getBroadcast(
        context,
        (id % Int.MAX_VALUE).toInt() xor 0x5A5A,
        Intent(context, AutomationReceiver::class.java).putExtra(EXTRA_ID, id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Tells the user a task is waiting and one tap on this notification lets it run. */
    fun askForTap(context: Context) {
        val waiting = AutomationStore(context).all().firstOrNull { it.duePending != 0L } ?: return
        tapNotification(context, waiting.title)
    }

    /** A task is mid-run and needs the phone unlocked. */
    fun askToUnlock(context: Context, title: String) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Scheduled tasks", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(context, 7, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("${Branding.ASSISTANT_NAME}: unlock your phone")
            .setContentText("\"$title\" is waiting for the screen. Unlock and it carries on by itself.")
            .setContentIntent(open)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setFullScreenIntent(open, true)
            .setAutoCancel(true)
            .build()
        runCatching { manager.notify(7001, n) }
    }

    fun clearTap(context: Context) {
        runCatching { context.getSystemService(NotificationManager::class.java).cancel(7001) }
    }

    private fun tapNotification(context: Context, title: String) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Scheduled tasks", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(context, 7, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("${Branding.ASSISTANT_NAME}: time for \"$title\"")
            .setContentText("Tap to let it run now.")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { manager.notify(7001, n) }
    }

    const val CHANNEL = "automations"
    private const val EXTRA_ID = "id"
    private const val DAY_MS = 24 * 60 * 60 * 1000L

    class AutomationReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            onAlarm(context, intent.getLongExtra(EXTRA_ID, -1))
        }
    }

    class BootReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) rescheduleAll(context)
        }
    }
}
