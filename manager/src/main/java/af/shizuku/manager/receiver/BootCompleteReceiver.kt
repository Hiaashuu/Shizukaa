package af.shizuku.manager.receiver

import af.shizuku.manager.ShizukuSettings
import af.shizuku.manager.database.RootCompatHelper
import af.shizuku.manager.service.WatchdogService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import timber.log.Timber

class BootCompleteReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val action = intent.action ?: return
        val handled =
            when (action) {
                Intent.ACTION_BOOT_COMPLETED,
                Intent.ACTION_LOCKED_BOOT_COMPLETED,
                Intent.ACTION_MY_PACKAGE_REPLACED,
                Intent.ACTION_USER_PRESENT,
                "android.intent.action.QUICKBOOT_POWERON",
                "com.htc.intent.action.QUICKBOOT_POWERON",
                -> true
                else -> false
            }
        if (!handled) return

        Timber.tag("BootCompleteReceiver").i("Triggered by: $action")

        if (action == Intent.ACTION_USER_PRESENT) {
            val um = context.getSystemService(android.os.UserManager::class.java)
            if (um != null && !um.isUserUnlocked) return

            if (ShizukuSettings.getWatchdog()) {
                try {
                    if (!WatchdogService.isRunning()) {
                        WatchdogService.start(context)
                    }
                    WatchdogAlarmReceiver.schedule(context)
                } catch (e: Exception) {
                    Timber.tag("BootCompleteReceiver").w(e, "Watchdog start on USER_PRESENT skipped")
                }
            }

            if (ShizukuSettings.getWatchdog() &&
                ShizukuSettings.isWatchdogAutoRestartEnabled() &&
                !af.shizuku.manager.utils.UserStopFlag
                    .isSet()
            ) {
                if (!af.shizuku.manager.utils.ShizukuStateMachine
                        .isRunning() &&
                    af.shizuku.manager.utils.ShizukuStateMachine
                        .get() != af.shizuku.manager.utils.ShizukuStateMachine.State.STARTING
                ) {
                    Timber.tag("BootCompleteReceiver").i("User unlocked device while server stopped — triggering Watchdog revival")
                    try {
                        ShizukuReceiverStarter.start(context)
                    } catch (e: Exception) {
                        Timber.tag("BootCompleteReceiver").w(e, "Watchdog revival on USER_PRESENT failed")
                    }
                    return
                }
            }

            if (!ShizukuSettings.getStartOnBoot(context) ||
                af.shizuku.manager.utils.UserStopFlag
                    .isSet()
            ) {
                return
            }
            if (af.shizuku.manager.utils.ShizukuStateMachine
                    .isRunning() ||
                af.shizuku.manager.utils.ShizukuStateMachine
                    .get() == af.shizuku.manager.utils.ShizukuStateMachine.State.STARTING
            ) {
                return
            }
            Timber.tag("BootCompleteReceiver").i("User unlocked device while Shizuku is stopped — triggering start on boot")
            try {
                ShizukuReceiverStarter.start(context)
            } catch (e: Exception) {
                Timber.tag("BootCompleteReceiver").w(e, "USER_PRESENT auto-start failed")
            }
            return
        }

        if (action != Intent.ACTION_LOCKED_BOOT_COMPLETED) {
            val shouldStartOnBoot =
                ShizukuSettings.getStartOnBoot(context) ||
                    (ShizukuSettings.getWatchdog() && ShizukuSettings.isWatchdogAutoRestartEnabled())
            if (shouldStartOnBoot &&
                !af.shizuku.manager.utils.UserStopFlag
                    .isSet()
            ) {
                try {

                    if (action == Intent.ACTION_BOOT_COMPLETED) {
                        af.shizuku.manager.adb.AdbAuthWait
                            .clearUnanswered()
                    }
                    ShizukuReceiverStarter.start(context)
                } catch (e: Exception) {
                    Timber.tag("BootCompleteReceiver").w(e, "Auto-start skipped (service not ready, e.g. direct boot)")
                }
            } else {
                Timber.tag("BootCompleteReceiver").d("Start on boot disabled or user stopped; skipping boot start")

                if (action == Intent.ACTION_BOOT_COMPLETED) disableUsbDebuggingIfRequested(context)
            }
        } else {
            Timber.tag("BootCompleteReceiver").d("LOCKED_BOOT_COMPLETED — deferring start to BOOT_COMPLETED")
        }
        try {
            if (ShizukuSettings.getWatchdog()) {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                    af.shizuku.manager.worker.WatchdogWorker
                        .scheduleOneTimeHeal(context.applicationContext)
                } else {
                    WatchdogService.start(context)
                }

                WatchdogAlarmReceiver.schedule(context)
            }
        } catch (e: Exception) {

            Timber.tag("BootCompleteReceiver").w(e, "Watchdog start skipped")
        }

        if (ShizukuSettings.hasAnyAutomationRulesConfigured()) {
            try {
                af.shizuku.manager.automation.AutomationService
                    .startIfNeeded(context)
            } catch (e: Exception) {
                Timber.tag("BootCompleteReceiver").w(e, "AutomationService start skipped")
            }
        }

        af.shizuku.manager.service.AdbProxyService
            .reapplyPersistedTcpSettings(context)
        if (action == Intent.ACTION_MY_PACKAGE_REPLACED && ShizukuSettings.isSuBridgeEnabled()) {

            val appContext = context.applicationContext
            val pending = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    RootCompatHelper.deployBridgeToTmp(appContext)
                } catch (e: Exception) {
                    Timber.tag("BootCompleteReceiver").w(e, "SU bridge redeploy skipped")
                } finally {
                    pending.finish()
                }
            }
        }
    }

    private fun disableUsbDebuggingIfRequested(context: Context) {
        if (!ShizukuSettings.getAutoDisableUsbDebugging()) return
        if (context.checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        try {
            af.shizuku.manager.utils.SettingsHelper
                .putGlobalSafely(context, android.provider.Settings.Global.ADB_ENABLED, 0)
        } catch (e: Exception) {
            Timber.tag("BootCompleteReceiver").w(e, "Boot-time USB debugging disable failed")
        }
    }
}
