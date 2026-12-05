package app.shilex.android.assistant

import android.Manifest
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import app.shilex.android.study.StudyLock
import app.shilex.android.telegram.TelegramBot
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.shilex.android.Branding
import app.shilex.android.Diag
import app.shilex.android.MainActivity
import app.shilex.android.R
import app.shilex.android.data.Settings
import app.shilex.android.local.LocalTurn
import app.shilex.android.wake.WakeListener
import app.shilex.android.wake.WakeWordModel

/**
 * Keeps JARVIS running while the user is in other apps, with the notification Android
 * requires. Two modes: a voice session (Gemini hears everything), or, between sessions,
 * the on-phone wake-word listener (nothing leaves the phone until the wake phrase).
 */
class VoiceService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var wake: WakeListener
    private var foreground = false
    private var cpuLock: PowerManager.WakeLock? = null

    // Voice setup records with its own mic; the wake listener waits meanwhile.
    @Volatile private var setupActive = false

    override fun onCreate() {
        super.onCreate()
        wake = WakeListener(this, ::onWake)
        instance = this
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                VoiceSession.get(this).stop("notification Stop")
            }
            ACTION_WAKE_OFF -> {
                Settings(this).wakeWord = false
                Diag.i("wake: turned off from the notification")
            }
        }
        update()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        wake.stop()
        releaseCpu()
        if (instance === this) instance = null
        super.onDestroy()
    }

    /** Session running → session mode; else wake word if it's on; else stop. */
    fun update() {
        TelegramBot.sync(this)
        if (setupActive) {
            wake.stop()
            return
        }
        if (VoiceSession.get(this).active || LocalTurn.get(this).active) {
            wake.stop()
            show(sessionNotification())
            return
        }
        if (wakeWordWanted(this)) {
            show(wakeNotification())
            // Let the session's mic close before the wake listener opens its own.
            main.postDelayed({
                if (!VoiceSession.get(this).active && !setupActive && !wake.start()) Diag.w("wake: couldn't start")
            }, MIC_HANDOVER_MS)
            return
        }
        if (TelegramBot.wanted(this)) {
            wake.stop()
            holdCpu()
            show(telegramNotification())
            return
        }
        wake.stop()
        releaseCpu()
        stopSelf()
    }

    // With the screen off the CPU may sleep between mic reads and "Hey Jarvis" would be missed.
    private fun holdCpu() {
        if (cpuLock?.isHeld == true) return
        cpuLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "jarvis:listening")
            .apply { setReferenceCounted(false) }
            .also { runCatching { it.acquire() } }
    }

    private fun releaseCpu() {
        cpuLock?.takeIf { it.isHeld }?.let { runCatching { it.release() } }
        cpuLock = null
    }

    private fun onWake() {
        val locked = getSystemService(KeyguardManager::class.java).isKeyguardLocked
        if (locked && !Settings(this).wakeWhenLocked) {
            Diag.i("wake: phone locked, ignored (turned off in Settings)")
            return
        }
        if (locked) Diag.i("wake: phone locked, answering with harmless tools only")
        if (StudyLock.active) {
            // No beep, no voice: a short buzz says it heard you, then it waits for "talk".
            runCatching { getSystemService(Vibrator::class.java).vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE)) }
            if (!LocalTurn.get(this).start(silent = true)) Diag.i("study: no offline speech, staying silent")
            return
        }
        runCatching { ToneGenerator(AudioManager.STREAM_SYSTEM, 70).startTone(ToneGenerator.TONE_PROP_BEEP, 150) }
        if (Settings(this).localCommands && LocalTurn.get(this).start()) return
        VoiceSession.get(this).start()
    }

    private fun show(notification: Notification) {
        holdCpu()
        if (!foreground) {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
            foreground = true
        } else {
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification)
        }
    }

    private fun sessionNotification() = builder(CHANNEL)
        .setContentTitle("${Branding.ASSISTANT_NAME} is listening")
        .setContentText("Talk any time. It stops after 3 quiet minutes.")
        .addAction(0, "Stop", action(ACTION_STOP, 1))
        .build()

    // Standby: Android requires a notification while the mic is on; this one stays silent,
    // folded at the bottom of the shade and out of the status bar.
    private fun telegramNotification() = builder(STANDBY_CHANNEL)
        .setContentTitle("${Branding.ASSISTANT_NAME} is listening on Telegram")
        .setContentText("Only your paired chat can give it tasks.")
        .build()

    private fun wakeNotification() = builder(STANDBY_CHANNEL)
        .setContentTitle("Say \"${WakeWordModel.PHRASE}\" to talk")
        .setContentText("Heard on this phone only; nothing is sent until you say it.")
        .addAction(0, "Turn off", action(ACTION_WAKE_OFF, 2))
        .build()

    private fun builder(channel: String): NotificationCompat.Builder {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Listening", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shown while ${Branding.ASSISTANT_NAME} can hear you."
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(STANDBY_CHANNEL, "Waiting for the wake word", NotificationManager.IMPORTANCE_MIN).apply {
                description = "Required by Android while the wake word is on. Silent and minimized."
            },
        )
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(open)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
    }

    private fun action(name: String, code: Int) = PendingIntent.getService(
        this, code, Intent(this, VoiceService::class.java).setAction(name), PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        private const val CHANNEL = "listening"
        private const val STANDBY_CHANNEL = "wake_standby"
        private const val NOTIFICATION_ID = 1
        private const val BOOT_CHANNEL = "wake_boot"
        private const val BOOT_ID = 3
        private const val ACTION_STOP = "app.shilex.android.STOP"
        private const val ACTION_WAKE_OFF = "app.shilex.android.WAKE_OFF"
        private const val MIC_HANDOVER_MS = 400L

        @Volatile private var instance: VoiceService? = null

        /** Something needs the service running in the background: the wake word or Telegram control. */
        fun keepAlive(context: Context): Boolean = wakeWordWanted(context) || TelegramBot.wanted(context)

        fun wakeWordWanted(context: Context): Boolean =
            Settings(context).wakeWord &&
                WakeWordModel.available(context) &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

        /**
         * Starts the service, or updates it if it's already running. A fresh start must
         * happen while the app is on screen (Android blocks starting a mic service from the
         * background); a running service can switch modes at any time.
         */
        fun start(context: Context) {
            instance?.let {
                it.update()
                return
            }
            // Nothing to run; starting would oblige a notification Android then crashes without.
            if (!VoiceSession.get(context).active && !LocalTurn.get(context).active && !keepAlive(context)) return
            runCatching { ContextCompat.startForegroundService(context, Intent(context, VoiceService::class.java)) }
                .onFailure { Diag.w("service: could not start (${it.javaClass.simpleName})") }
        }

        /**
         * After a reboot Android won't let a microphone service start by itself, so the user
         * gets a tap-to-resume notification; opening the app brings the listener back.
         */
        fun promptAfterBoot(context: Context) {
            if (!wakeWordWanted(context)) return
            runCatching {
                val manager = context.getSystemService(NotificationManager::class.java)
                manager.createNotificationChannel(
                    NotificationChannel(BOOT_CHANNEL, "Resume wake word", NotificationManager.IMPORTANCE_DEFAULT),
                )
                val open = PendingIntent.getActivity(
                    context, 3, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
                )
                manager.notify(
                    BOOT_ID,
                    NotificationCompat.Builder(context, BOOT_CHANNEL)
                        .setSmallIcon(R.drawable.ic_notification)
                        .setContentTitle("${Branding.ASSISTANT_NAME} is asleep")
                        .setContentText("Tap once to start listening for \"${WakeWordModel.PHRASE}\" again.")
                        .setContentIntent(open)
                        .setAutoCancel(true)
                        .build(),
                )
            }
        }

        /** Pauses (or resumes) the wake listener while voice setup uses the mic. */
        fun voiceSetup(active: Boolean) {
            instance?.let {
                it.setupActive = active
                it.update()
            }
        }

        /** The session ended: go back to waiting for the wake word, or stop. */
        fun stop(context: Context) {
            instance?.update()
        }
    }
}
