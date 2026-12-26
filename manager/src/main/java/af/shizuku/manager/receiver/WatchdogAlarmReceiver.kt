package af.shizuku.manager.receiver

import af.shizuku.manager.ShizukuSettings
import af.shizuku.manager.service.WatchdogService
import af.shizuku.manager.utils.ShizukuStateMachine
import af.shizuku.manager.utils.TcpNetworkGuard
import af.shizuku.manager.worker.WatchdogWorker
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import timber.log.Timber

class WatchdogAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent?,
    ) {
        if (!ShizukuSettings.getWatchdog()) {
            Timber.tag(TAG).d("Watchdog disabled in settings, not rescheduling alarm")
            return
        }

        if (!WatchdogService.isRunning()) {
            Timber.tag(TAG).w("WatchdogService found dead by alarm re-arm; restarting")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                WatchdogWorker.scheduleOneTimeHeal(context.applicationContext)
            } else {
                WatchdogService.start(context)
            }
        }
        ShizukuStateMachine.update()
        TcpNetworkGuard.sync(context)
        TcpNetworkGuard.enforce(context)

        schedule(context.applicationContext)
    }

    companion object {
        private const val TAG = "WatchdogAlarmReceiver"
        private const val REQUEST_CODE = 9001
        private val INTERVAL_MS = 15 * 60 * 1000L

        private fun pendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, WatchdogAlarmReceiver::class.java)
            return PendingIntent.getBroadcast(
                context,
                REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        @JvmStatic
        fun schedule(context: Context) {
            if (!ShizukuSettings.getWatchdog()) return
            try {
                val alarmManager =
                    context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
                        ?: return
                val triggerAt = System.currentTimeMillis() + INTERVAL_MS
                val pi = pendingIntent(context)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {

                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                } else {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                }
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "Failed to schedule watchdog re-arm alarm")
            }
        }

        @JvmStatic
        fun cancel(context: Context) {
            try {
                val alarmManager =
                    context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
                        ?: return
                alarmManager.cancel(pendingIntent(context))
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "Failed to cancel watchdog re-arm alarm")
            }
        }
    }
}
