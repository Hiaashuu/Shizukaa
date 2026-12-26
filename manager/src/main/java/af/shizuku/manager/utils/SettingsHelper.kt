package af.shizuku.manager.utils

import af.shizuku.manager.R
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.result.ActivityResultLauncher

object SettingsHelper {
    fun launchOrHighlightWirelessDebugging(context: Context) {
        if (EnvironmentUtils.isAdbEnabled()) {
            SettingsPage.Developer.WirelessDebugging.launch(context)
        } else {
            SettingsPage.Developer.HighlightWirelessDebugging.launch(context)
        }
    }

    @Volatile
    @androidx.annotation.VisibleForTesting
    var isIgnoringBatteryOptimizationsForTesting: Boolean? = null

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        isIgnoringBatteryOptimizationsForTesting?.let { return it }
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    private val lastInternalWifiOffElapsedMs =
        java.util.concurrent.atomic
            .AtomicLong(-1L)

    @androidx.annotation.VisibleForTesting
    internal fun resetInternalWifiOffForTesting() {
        lastInternalWifiOffElapsedMs.set(-1L)
    }

    fun wasRecentInternalWifiOff(windowMs: Long = 5_000L): Boolean {
        val at = lastInternalWifiOffElapsedMs.get()
        if (at < 0L) return false
        val age = android.os.SystemClock.elapsedRealtime() - at
        return age in 0L..windowMs
    }

    fun putGlobalSafely(
        context: Context,
        key: String,
        value: Long,
    ): Boolean {
        if (key == "adb_wifi_enabled" && value == 0L) {
            lastInternalWifiOffElapsedMs.set(android.os.SystemClock.elapsedRealtime())
        }
        try {
            if (Settings.Global.putLong(context.contentResolver, key, value)) return true
        } catch (e: SecurityException) {
            timber.log.Timber.w("Direct write of %s refused: %s", key, e.message)
        }
        if (putGlobalAsDeviceOwner(context, key, value)) return true
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            Thread { putGlobalViaShell(key, value) }.start()
            return false
        }
        return putGlobalViaShell(key, value)
    }

    private fun putGlobalAsDeviceOwner(
        context: Context,
        key: String,
        value: Long,
    ): Boolean {
        if (key != Settings.Global.ADB_ENABLED && key != "adb_wifi_enabled") return false
        if (!isDeviceOwner(context)) return false
        return runCatching {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as android.app.admin.DevicePolicyManager
            dpm.setGlobalSetting(ComponentName(context, af.shizuku.manager.admin.DhizukuAdminReceiver::class.java), key, value.toString())
            true
        }.getOrElse {
            timber.log.Timber.w(it, "Device Owner write of %s refused", key)
            false
        }
    }

    fun isDeviceOwner(context: Context): Boolean =
        runCatching {
            (context.getSystemService(Context.DEVICE_POLICY_SERVICE) as android.app.admin.DevicePolicyManager)
                .isDeviceOwnerApp(context.packageName)
        }.getOrDefault(false)

    fun canToggleAdb(context: Context): Boolean = hasWriteSecureSettings(context) || isDeviceOwner(context)

    private fun putGlobalViaShell(
        key: String,
        value: Long,
    ): Boolean {
        if (key == "adb_wifi_enabled" && value == 0L) {
            lastInternalWifiOffElapsedMs.set(android.os.SystemClock.elapsedRealtime())
        }
        return try {
            if (!rikka.shizuku.Shizuku.pingBinder()) return false
            val p = rikka.shizuku.Shizuku.newProcess(arrayOf("settings", "put", "global", key, value.toString()), null, null)
            val ok = p.waitFor() == 0
            runCatching { p.destroy() }
            if (key == "adb_wifi_enabled" && value == 0L) {
                lastInternalWifiOffElapsedMs.set(android.os.SystemClock.elapsedRealtime())
            }
            ok
        } catch (e: Exception) {
            timber.log.Timber.w(e, "Shell write of %s failed", key)
            false
        }
    }

    fun hasWriteSecureSettings(context: Context): Boolean = context.checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS) == android.content.pm.PackageManager.PERMISSION_GRANTED

    fun autoGrantPrivileges(context: Context) {
        if (rikka.shizuku.Shizuku.pingBinder()) {
            try {
                val p1 =
                    rikka.shizuku.Shizuku.newProcess(
                        arrayOf("cmd", "appops", "set", context.packageName, "ACCESS_RESTRICTED_SETTINGS", "allow"),
                        null,
                        null,
                    )
                p1?.waitFor()
                p1?.destroy()

                val p2 =
                    rikka.shizuku.Shizuku.newProcess(
                        arrayOf("pm", "grant", context.packageName, "android.permission.WRITE_SECURE_SETTINGS"),
                        null,
                        null,
                    )
                p2?.waitFor()
                p2?.destroy()
            } catch (e: Exception) {
                timber.log.Timber.w(e, "Auto-grant privileges via Shizuku failed")
            }
        } else if (EnvironmentUtils.isRooted()) {
            try {
                com.topjohnwu.superuser.Shell
                    .cmd(
                        "cmd appops set ${context.packageName} ACCESS_RESTRICTED_SETTINGS allow",
                        "pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS",
                    ).exec()
            } catch (e: Exception) {
                timber.log.Timber.w(e, "Auto-grant privileges via Root failed")
            }
        }
    }

    fun promptWriteSecureSettings(context: Context) {
        if (hasWriteSecureSettings(context)) {
            android.widget.Toast
                .makeText(context, R.string.accessibility_permission_granted, android.widget.Toast.LENGTH_SHORT)
                .show()
            return
        }

        autoGrantPrivileges(context)
        if (hasWriteSecureSettings(context)) {
            android.widget.Toast
                .makeText(context, R.string.accessibility_permission_granted, android.widget.Toast.LENGTH_SHORT)
                .show()
            return
        }

        val command = "adb shell pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS"
        com.google.android.material.dialog
            .MaterialAlertDialogBuilder(context)
            .setTitle(R.string.wadb_permission_error_notification_title)
            .setMessage(context.getString(R.string.wss_permission_manual_command, command))
            .setPositiveButton(R.string.home_adb_dialog_view_command_copy_button) { _, _ ->
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("adb command", command))
                android.widget.Toast
                    .makeText(context, R.string.toast_copied_to_clipboard, android.widget.Toast.LENGTH_SHORT)
                    .show()
            }.setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    fun isAccessibilityServiceEnabled(
        context: Context,
        serviceClass: Class<*>,
    ): Boolean {
        val expectedComponent = ComponentName(context, serviceClass).flattenToString()
        val enabled =
            Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ) ?: return false
        return enabled.split(':').any { it.equals(expectedComponent, ignoreCase = true) }
    }

    fun requestIgnoreBatteryOptimizations(
        context: Context,
        launcher: ActivityResultLauncher<Intent>? = null,
    ) {
        val intent =
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                setData(Uri.parse("package:" + context.packageName))
            }
        try {
            launcher?.launch(intent) ?: context.startActivity(intent)
        } catch (_: IllegalStateException) {

            context.startActivity(intent)
        }
    }

    fun batteryExemptionIntent(context: Context): Intent =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            setData(Uri.parse("package:" + context.packageName))
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
}
