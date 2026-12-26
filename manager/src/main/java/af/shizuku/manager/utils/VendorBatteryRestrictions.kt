package af.shizuku.manager.utils

import af.shizuku.manager.R
import af.shizuku.manager.ShizukuSettings
import af.shizuku.manager.database.ActivityLogManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber

object VendorBatteryRestrictions {
    private const val CHANNEL_ID = "battery_optimization"
    const val NOTIFICATION_ID = 1455

    private const val KEY_BACKGROUND_ACTIVITY = "background_activity"
    private const val KEY_STANDBY_BUCKET = "standby_bucket"
    private const val KEY_SAMSUNG_DEEP_SLEEP = "samsung_deep_sleep"
    private const val KEY_XIAOMI_AUTOSTART = "xiaomi_autostart"
    private const val KEY_XIAOMI_NO_RESTRICT = "xiaomi_no_restrict"

    const val LOG_ACTION_UNDID_BACKGROUND_ACTIVITY =
        "Watchdog: re-enabled background activity that a battery restriction had blocked"
    const val LOG_ACTION_UNDID_STANDBY_BUCKET =
        "Watchdog: moved the app out of the battery standby bucket that held back background work"
    const val LOG_ACTION_UNDID_SAMSUNG_DEEP_SLEEP =
        "Watchdog: re-enabled the app that Samsung put in Deep sleeping apps"
    const val LOG_ACTION_UNDID_XIAOMI_AUTOSTART =
        "Watchdog: re-enabled Xiaomi autostart for the app"
    const val LOG_ACTION_REPORTED_BACKGROUND_ACTIVITY =
        "Watchdog: background activity is restricted and may stop the Watchdog"
    const val LOG_ACTION_REPORTED_STANDBY_BUCKET =
        "Watchdog: the battery standby bucket restricts the app and may stop the Watchdog"
    const val LOG_ACTION_REPORTED_SAMSUNG_DEEP_SLEEP =
        "Watchdog: Samsung Deep sleeping apps restricts the app and may stop the Watchdog"
    const val LOG_ACTION_REPORTED_XIAOMI_AUTOSTART =
        "Watchdog: Xiaomi autostart is off and may stop the Watchdog"
    const val LOG_ACTION_REPORTED_XIAOMI_NO_RESTRICT =
        "Watchdog: the app is missing from the Xiaomi battery saver whitelist"

    @androidx.annotation.VisibleForTesting
    internal var applicationEnabledSettingForTesting: ((String) -> Int)? = null

    @androidx.annotation.VisibleForTesting
    internal var resolveActivityForTesting: ((Context, Intent) -> Boolean)? = null

    @Volatile private var lastLogged: Set<String>? = null

    private val passRunning =
        java.util.concurrent.atomic
            .AtomicBoolean(false)

    @androidx.annotation.VisibleForTesting
    internal fun resetForTesting() {
        lastLogged = null
        passRunning.set(false)
    }

    private class Finding(
        val key: String,
        val nameRes: Int,
        val undone: Boolean,
        val vendorScreens: List<Intent> = emptyList(),
    )

    suspend fun check(context: Context) {
        if (!ShizukuSettings.getWatchdog()) return
        if (!passRunning.compareAndSet(false, true)) return
        try {
            runPass(context)
        } finally {
            passRunning.set(false)
        }
    }

    private suspend fun runPass(context: Context) {
        val pkg = context.packageName
        val hardening = ShizukuSettings.isDeviceHardeningEnabled()

        val findings = mutableListOf<Finding>()
        checkBackgroundActivity(pkg, hardening)?.let { findings += it }
        checkStandbyBucket(pkg, hardening)?.let { findings += it }
        if (isXiaomi()) {
            checkXiaomiAutostart(pkg, hardening)?.let { findings += it }
            checkXiaomiNoRestrict(context, pkg)?.let { findings += it }
        }
        if (isSamsung()) {
            checkSamsungDeepSleep(context, pkg, hardening)?.let { findings += it }
        }

        withContext(Dispatchers.Main) {
            try {
                report(context, findings)
            } catch (e: Exception) {
                Timber.tag("VendorBatteryRestrictions").w(e, "Failed to report vendor battery restrictions")
            }
        }
    }

    private fun checkBackgroundActivity(
        pkg: String,
        hardening: Boolean,
    ): Finding? {
        val read = DeviceOptimizer.runCommandOutput("cmd appops get --user $USER $pkg RUN_ANY_IN_BACKGROUND") ?: return null
        if (!read.contains("RUN_ANY_IN_BACKGROUND: ignore")) return null
        val fixed = hardening && DeviceOptimizer.runCommandOutput("cmd appops set --user $USER $pkg RUN_ANY_IN_BACKGROUND allow") != null
        val stillRestricted =
            if (fixed) {
                DeviceOptimizer
                    .runCommandOutput("cmd appops get --user $USER $pkg RUN_ANY_IN_BACKGROUND")
                    ?.contains("RUN_ANY_IN_BACKGROUND: ignore") != false
            } else {
                true
            }
        return Finding(KEY_BACKGROUND_ACTIVITY, R.string.vendor_battery_restriction_background_activity, undone = fixed && !stillRestricted)
    }

    private fun checkStandbyBucket(
        pkg: String,
        hardening: Boolean,
    ): Finding? {
        val read = DeviceOptimizer.runCommandOutput("am get-standby-bucket --user $USER $pkg") ?: return null
        if (read.trim() != "45") return null
        val fixed = hardening && DeviceOptimizer.runCommandOutput("am set-standby-bucket --user $USER $pkg active") != null
        val stillRestricted =
            if (fixed) {
                DeviceOptimizer.runCommandOutput("am get-standby-bucket --user $USER $pkg")?.trim() == "45"
            } else {
                true
            }
        return Finding(KEY_STANDBY_BUCKET, R.string.vendor_battery_restriction_standby_bucket, undone = fixed && !stillRestricted)
    }

    private fun checkSamsungDeepSleep(
        context: Context,
        pkg: String,
        hardening: Boolean,
    ): Finding? {
        if (applicationEnabledSetting(context, pkg) != PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED) return null
        val fixed = hardening && DeviceOptimizer.runCommandOutput("pm enable --user $USER $pkg") != null
        val stillDisabled =
            if (fixed) {
                applicationEnabledSetting(context, pkg) == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED
            } else {
                true
            }
        return Finding(
            KEY_SAMSUNG_DEEP_SLEEP,
            R.string.vendor_battery_restriction_samsung_deep_sleep,
            undone = fixed && !stillDisabled,
            samsungNeverSleepingScreens(),
        )
    }

    private fun checkXiaomiAutostart(
        pkg: String,
        hardening: Boolean,
    ): Finding? {
        val read = DeviceOptimizer.runCommandOutput("cmd appops get --user $USER $pkg 10008") ?: return null

        if (!AUTOSTART_DENIED.containsMatchIn(read)) return null
        val fixed = hardening && DeviceOptimizer.runCommandOutput("cmd appops set --user $USER $pkg 10008 allow") != null
        val stillRestricted =
            if (fixed) {
                DeviceOptimizer.runCommandOutput("cmd appops get --user $USER $pkg 10008")?.let { AUTOSTART_DENIED.containsMatchIn(it) } != false
            } else {
                true
            }
        return Finding(
            KEY_XIAOMI_AUTOSTART,
            R.string.vendor_battery_restriction_xiaomi_autostart,
            undone = fixed && !stillRestricted,
            xiaomiAutostartScreens(),
        )
    }

    private fun checkXiaomiNoRestrict(
        context: Context,
        pkg: String,
    ): Finding? {
        val read = DeviceOptimizer.runCommandOutput("settings get system MILLET_NO_RESTRICT_APP")?.trim() ?: return null

        if (read.isEmpty() || read == "null") return null
        val listed = read.split(',').any { it.trim() == pkg }
        if (listed) return null

        return Finding(
            KEY_XIAOMI_NO_RESTRICT,
            R.string.vendor_battery_restriction_xiaomi_no_restrict,
            undone = false,
            xiaomiNoRestrictScreens(context),
        )
    }

    private fun report(
        context: Context,
        findings: List<Finding>,
    ) {
        val reported = findings.filterNot { it.undone }
        val reportSet = reported.map { it.key }.toSet()
        val lastReported = lastReported()
        for (finding in findings) {

            if (!finding.undone && (reportSet == lastReported || reportSet == lastLogged)) continue
            val action =
                if (finding.undone) {
                    when (finding.key) {
                        KEY_BACKGROUND_ACTIVITY -> LOG_ACTION_UNDID_BACKGROUND_ACTIVITY
                        KEY_STANDBY_BUCKET -> LOG_ACTION_UNDID_STANDBY_BUCKET
                        KEY_SAMSUNG_DEEP_SLEEP -> LOG_ACTION_UNDID_SAMSUNG_DEEP_SLEEP
                        KEY_XIAOMI_AUTOSTART -> LOG_ACTION_UNDID_XIAOMI_AUTOSTART
                        else -> continue
                    }
                } else {
                    when (finding.key) {
                        KEY_BACKGROUND_ACTIVITY -> LOG_ACTION_REPORTED_BACKGROUND_ACTIVITY
                        KEY_STANDBY_BUCKET -> LOG_ACTION_REPORTED_STANDBY_BUCKET
                        KEY_SAMSUNG_DEEP_SLEEP -> LOG_ACTION_REPORTED_SAMSUNG_DEEP_SLEEP
                        KEY_XIAOMI_AUTOSTART -> LOG_ACTION_REPORTED_XIAOMI_AUTOSTART
                        KEY_XIAOMI_NO_RESTRICT -> LOG_ACTION_REPORTED_XIAOMI_NO_RESTRICT
                        else -> continue
                    }
                }
            ActivityLogManager.log("Shizuku", context.packageName, action)
        }
        lastLogged = reportSet

        if (reportSet.isEmpty()) {

            if (lastReported.isNotEmpty()) persistReported(emptySet())
            return
        }
        if (reportSet == lastReported) return

        if (EnvironmentUtils.isTelevision() || !canPostNotification(context)) {

            return
        }
        postNotification(context, reported)
        persistReported(reportSet)
    }

    private fun postNotification(
        context: Context,
        reported: List<Finding>,
    ) {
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

        val contentIntent = contentIntent(context, reported)
        val pendingIntent =
            PendingIntent.getActivity(
                context,
                NOTIFICATION_ID,
                contentIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        val names = reported.joinToString(", ") { context.getString(it.nameRes) }
        val notification =
            NotificationCompat
                .Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_icon)
                .setContentTitle(context.getString(R.string.vendor_battery_notification_title))
                .setContentText(context.getString(R.string.vendor_battery_notification_text, names))
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .build()

        nm.notify(NOTIFICATION_ID, notification)
    }

    private fun contentIntent(
        context: Context,
        reported: List<Finding>,
    ): Intent {
        for (finding in reported) {
            for (screen in finding.vendorScreens) {
                if (resolves(context, screen)) return screen
            }
        }
        return appDetailsIntent(context)
    }

    private fun resolves(
        context: Context,
        intent: Intent,
    ): Boolean =
        resolveActivityForTesting?.invoke(context, intent)
            ?: context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo.let { info ->

                info != null &&
                    info.exported &&

                    (info.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0 &&
                    (info.permission == null || context.checkSelfPermission(info.permission) == PackageManager.PERMISSION_GRANTED)
            }

    private fun appDetailsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:" + context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    private fun applicationEnabledSetting(
        context: Context,
        pkg: String,
    ): Int =
        applicationEnabledSettingForTesting?.invoke(pkg)
            ?: context.packageManager.getApplicationEnabledSetting(pkg)

    private fun canPostNotification(context: Context): Boolean {
        if (!ShizukuSettings.isNotificationSystemEnabled()) return false
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = nm.getNotificationChannel(CHANNEL_ID)
            if (channel != null && channel.importance == NotificationManager.IMPORTANCE_NONE) return false
        }
        return true
    }

    private fun lastReported(): Set<String> {
        val prefs = ShizukuSettings.getPreferences() ?: return emptySet()
        val value = prefs.getString(ShizukuSettings.Keys.KEY_WATCHDOG_VENDOR_BATTERY_REPORTED, null) ?: return emptySet()
        return value.split(',').filter { it.isNotEmpty() }.toSet()
    }

    private fun persistReported(keys: Set<String>) {
        ShizukuSettings
            .getPreferences()
            ?.edit()
            ?.putString(ShizukuSettings.Keys.KEY_WATCHDOG_VENDOR_BATTERY_REPORTED, keys.sorted().joinToString(","))
            ?.apply()
    }

    private fun isSamsung(): Boolean = Build.MANUFACTURER.equals("samsung", ignoreCase = true)

    private fun isXiaomi(): Boolean {
        val manufacturer = Build.MANUFACTURER.orEmpty().lowercase()
        val brand = Build.BRAND.orEmpty().lowercase()
        return manufacturer in XIAOMI_NAMES || brand in XIAOMI_NAMES
    }

    private val USER: Int
        get() = android.os.Process.myUid() / 100000

    private val XIAOMI_NAMES = setOf("xiaomi", "redmi", "poco")

    private val AUTOSTART_DENIED = Regex(":\\s*(ignore|deny|errored)\\b")

    private fun samsungNeverSleepingScreens(): List<Intent> =
        listOf(
            Intent("com.samsung.android.sm.ACTION_OPEN_CHECKABLE_LISTACTIVITY").apply {
                setPackage("com.samsung.android.lool")
                putExtra("activity_type", 2)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
            Intent().apply {
                setComponent(ComponentName("com.samsung.android.lool", "com.samsung.android.sm.ui.battery.BatteryActivity"))
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )

    private fun xiaomiAutostartScreens(): List<Intent> =
        listOf(
            Intent().apply {
                setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"))
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )

    private fun xiaomiNoRestrictScreens(context: Context): List<Intent> =
        listOf(
            Intent().apply {
                setComponent(ComponentName("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"))
                putExtra("package_name", context.packageName)
                putExtra("package_label", context.getString(R.string.app_name))
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )
}
