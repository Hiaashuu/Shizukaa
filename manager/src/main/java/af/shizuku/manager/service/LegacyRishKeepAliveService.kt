package af.shizuku.manager.service

import af.shizuku.manager.MainActivity
import af.shizuku.manager.R
import af.shizuku.manager.ShizukuSettings
import af.shizuku.manager.utils.ShizukuStateMachine
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import timber.log.Timber
import java.util.concurrent.atomic.AtomicBoolean

class LegacyRishKeepAliveService : Service() {
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var stateJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        if (!startForegroundSafely(buildNotification())) {
            stopSelf()
            return
        }
        foregrounded.set(true)

        if (!shouldBeRunning ||
            !ShizukuSettings.isLegacyRishKeepaliveEnabled() ||
            ShizukuStateMachine.get() != ShizukuStateMachine.State.RUNNING
        ) {
            stopSelf()
            return
        }
        stateJob =
            scope.launch {
                ShizukuStateMachine
                    .asFlow()
                    .distinctUntilChanged()
                    .collectLatest { state ->
                        if (state != ShizukuStateMachine.State.RUNNING) {
                            stopSelf()
                        }
                    }
            }
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {

        if (!startForegroundSafely(buildNotification())) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stateJob?.cancel()
        scope.cancel()
        foregrounded.set(false)
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.cancel(NOTIFICATION_ID)
        super.onDestroy()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.legacy_rish_keepalive_channel_name),
                    NotificationManager.IMPORTANCE_MIN,
                ).apply {
                    setShowBadge(false)
                    setSound(null, null)
                    enableVibration(false)
                },
            )
        } catch (e: Throwable) {
            Timber.tag(TAG).w(e, "Could not create keep-alive notification channel")
        }
    }

    private fun buildNotification(): Notification {
        val pi =
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        return NotificationCompat
            .Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_icon)
            .setContentTitle(getString(R.string.legacy_rish_keepalive_title))
            .setContentText(getString(R.string.legacy_rish_keepalive_text))
            .setContentIntent(pi)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    private fun startForegroundSafely(notif: Notification): Boolean =
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
                )
            } else {
                startForeground(NOTIFICATION_ID, notif)
            }
            true
        } catch (e: Throwable) {
            Timber.tag(TAG).w(e, "startForeground refused; stopping legacy rish keep-alive service")
            false
        }

    companion object {
        private const val TAG = "LegacyRishKeepAlive"
        private const val CHANNEL_ID = "legacy_rish_keepalive"
        private const val NOTIFICATION_ID = 1466

        private val foregrounded = AtomicBoolean(false)

        @Volatile private var shouldBeRunning = false

        fun isRunning(): Boolean = foregrounded.get()

        fun sync(context: Context) {
            if (ShizukuSettings.isLegacyRishKeepaliveEnabled() &&
                ShizukuStateMachine.get() == ShizukuStateMachine.State.RUNNING
            ) {
                start(context)
            } else {
                stop(context)
            }
        }

        fun start(context: Context) {
            if (!ShizukuSettings.isLegacyRishKeepaliveEnabled()) return
            shouldBeRunning = true
            if (foregrounded.get()) return
            try {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, LegacyRishKeepAliveService::class.java),
                )
            } catch (e: Throwable) {

                Timber.tag(TAG).w(e, "Could not start legacy rish keep-alive service")
            }
        }

        fun stop(context: Context) {
            shouldBeRunning = false

            if (!foregrounded.get()) return
            try {
                context.stopService(Intent(context, LegacyRishKeepAliveService::class.java))
            } catch (e: Throwable) {
                Timber.tag(TAG).w(e, "Could not stop legacy rish keep-alive service")
            }
        }
    }
}
