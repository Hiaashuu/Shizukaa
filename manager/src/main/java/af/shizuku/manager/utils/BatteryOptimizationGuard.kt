package af.shizuku.manager.utils

import af.shizuku.manager.R
import af.shizuku.manager.database.ActivityLogManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

object BatteryOptimizationGuard {
    private val gapLoggedWhileBlocked =
        java.util.concurrent.atomic
            .AtomicBoolean(false)

    @androidx.annotation.VisibleForTesting
    internal fun resetForTesting() = gapLoggedWhileBlocked.set(false)

    private const val CHANNEL_ID = "battery_optimization"
    const val NOTIFICATION_ID = 1454

    const val GAP_LOG_ACTION =
        "Watchdog: battery optimization still restricts the app — exempt it to keep the Watchdog running"

    fun ensureExemption(context: Context): Boolean {
        if (EnvironmentUtils.isTelevision()) return true
        if (SettingsHelper.isIgnoringBatteryOptimizations(context)) return true

        if (!canPostNotification(context)) {

            if (gapLoggedWhileBlocked.compareAndSet(false, true)) ActivityLogManager.log("Shizuku", context.packageName, GAP_LOG_ACTION)
            return false
        }
        ActivityLogManager.log("Shizuku", context.packageName, GAP_LOG_ACTION)
        postNotification(context)
        return true
    }

    private fun canPostNotification(context: Context): Boolean {
        if (!af.shizuku.manager.ShizukuSettings
                .isNotificationSystemEnabled()
        ) {
            return false
        }
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {

            val channel = nm.getNotificationChannel(CHANNEL_ID)
            if (channel != null && channel.importance == NotificationManager.IMPORTANCE_NONE) return false
        }
        return true
    }

    private fun postNotification(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.battery_exemption_channel_name),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ),
            )
        }

        val contentIntent =
            PendingIntent.getActivity(
                context,
                0,
                SettingsHelper.batteryExemptionIntent(context),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        val notification =
            NotificationCompat
                .Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_icon)
                .setContentTitle(context.getString(R.string.battery_exemption_notification_title))
                .setContentText(context.getString(R.string.battery_exemption_notification_text))
                .setContentIntent(contentIntent)
                .setAutoCancel(true)
                .build()

        nm.notify(NOTIFICATION_ID, notification)
    }
}
