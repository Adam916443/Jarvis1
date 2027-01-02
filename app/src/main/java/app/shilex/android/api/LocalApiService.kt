package app.shilex.android.api

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.shilex.android.Branding
import app.shilex.android.R
import app.shilex.android.data.KeyVault
import app.shilex.android.data.Settings

class LocalApiService : Service() {
    private var server: LocalApiServer? = null

    override fun onCreate() {
        super.onCreate()
        val type = if (android.os.Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(), type)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!wanted(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (server == null) server = LocalApiServer(this).also { it.start() }
        return START_STICKY
    }

    override fun onDestroy() {
        server?.stop()
        server = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun notification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Local API", NotificationManager.IMPORTANCE_LOW)
                .apply { description = "Shown while the local JARVIS API is enabled." },
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("${Branding.ASSISTANT_NAME} local API is on")
            .setContentText("Available on this phone's Wi-Fi network; bearer token required.")
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    companion object {
        private const val CHANNEL = "local_api"
        private const val NOTIFICATION_ID = 4

        fun wanted(context: Context): Boolean =
            Settings(context).localApiOn && KeyVault(context).read(KeyVault.LOCAL_API_TOKEN) != null

        fun start(context: Context) {
            if (!wanted(context)) return
            ContextCompat.startForegroundService(context, Intent(context, LocalApiService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, LocalApiService::class.java))
        }
    }
}
