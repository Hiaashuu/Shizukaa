package af.shizuku.manager.worker

import af.shizuku.manager.R
import af.shizuku.manager.ShizukuSettings
import af.shizuku.manager.service.WatchdogService
import af.shizuku.manager.utils.ShizukuStateMachine
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.*
import timber.log.Timber
import java.util.concurrent.TimeUnit

class WatchdogWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun getForegroundInfo(): ForegroundInfo {
        val channelId = "shizuku_watchdog_heal"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.createNotificationChannel(
                NotificationChannel(channelId, "Watchdog Heal", NotificationManager.IMPORTANCE_LOW),
            )
        }
        val notification =
            NotificationCompat
                .Builder(applicationContext, channelId)
                .setContentTitle(applicationContext.getString(R.string.watchdog_running))
                .setSmallIcon(R.drawable.ic_notification_icon)
                .setOngoing(true)
                .setSilent(true)
                .setOnlyAlertOnce(true)
                .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ForegroundInfo(HEAL_NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            ForegroundInfo(HEAL_NOTIFICATION_ID, notification)
        }
    }

    companion object {
        private const val WORK_NAME = "shizuku_watchdog_healer"
        private const val HEAL_WORK_NAME = "shizuku_watchdog_heal_once"
        private const val HEAL_NOTIFICATION_ID = 1003

        private fun unlocked(context: Context): Boolean =
            runCatching { context.getSystemService(android.os.UserManager::class.java)?.isUserUnlocked != false }
                .getOrDefault(true)

        fun schedule(context: Context) {
            if (!unlocked(context)) {
                Timber.tag("WatchdogWorker").i("Locked after boot; periodic watchdog is scheduled after unlock")
                return
            }
            val constraints =
                Constraints
                    .Builder()
                    .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
                    .build()

            val request =
                PeriodicWorkRequestBuilder<WatchdogWorker>(2, TimeUnit.HOURS)
                    .setConstraints(constraints)
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                    .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }

        fun scheduleOneTimeHeal(context: Context) {
            if (!unlocked(context)) {

                Timber.tag("WatchdogWorker").i("Locked after boot; starting the watchdog directly")
                runCatching { WatchdogService.start(context) }
                    .onFailure { Timber.tag("WatchdogWorker").w(it, "Watchdog start before unlock refused") }
                return
            }
            val request =
                OneTimeWorkRequestBuilder<WatchdogWorker>()
                    .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                    .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                HEAL_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }
    }

    override suspend fun doWork(): Result {
        if (!ShizukuSettings.getWatchdog()) {
            Timber.tag("WatchdogWorker").d("Watchdog is disabled in settings, skipping healing.")
            return Result.success()
        }

        if (!WatchdogService.isRunning()) {
            Timber.tag("WatchdogWorker").w("WatchdogService was DEAD! Restarting...")
            try {
                setForeground(getForegroundInfo())
            } catch (e: Exception) {
                Timber.tag("WatchdogWorker").w(e, "Could not elevate to foreground before service start")
            }
            WatchdogService.start(applicationContext)
        } else {
            Timber.tag("WatchdogWorker").d("WatchdogService is healthy.")
        }

        ShizukuStateMachine.update()

        return Result.success()
    }
}
