package af.shizuku.manager.utils

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import timber.log.Timber
import java.io.File

object DeviceOptimizer {

    @androidx.annotation.VisibleForTesting
    var onAppWhitelistedForTesting: ((String) -> Unit)? = null

    @androidx.annotation.VisibleForTesting
    internal var runCommandOutputForTesting: ((String) -> String?)? = null

    private fun runCommand(cmd: String): Boolean {
        if (Shizuku.pingBinder()) {
            try {
                val p = Shizuku.newProcess(arrayOf("sh", "-c", cmd), null, null)
                if (p != null) {
                    val code = p.waitFor()
                    p.destroy()
                    return code == 0
                }
            } catch (e: Exception) {
                Timber.tag("DeviceOptimizer").w(e, "Command failed via Shizuku: $cmd")
            }
        }
        if (EnvironmentUtils.isRooted()) {
            try {
                return com.topjohnwu.superuser.Shell
                    .cmd(cmd)
                    .exec()
                    .isSuccess
            } catch (e: Exception) {
                Timber.tag("DeviceOptimizer").w(e, "Command failed via Root: $cmd")
            }
        }
        return false
    }

    fun hasPrivilegedShell(): Boolean = Shizuku.pingBinder() || EnvironmentUtils.isRooted()

    enum class BackgroundState {

        PROTECTED,

        RESTRICTED,

        UNPROTECTED,
    }

    fun backgroundState(context: Context): BackgroundState {
        val restricted =
            runCatching {
                val am = context.getSystemService(android.app.ActivityManager::class.java)
                val usm = context.getSystemService(android.app.usage.UsageStatsManager::class.java)
                val bucketRestricted = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && usm != null && usm.appStandbyBucket >= android.app.usage.UsageStatsManager.STANDBY_BUCKET_RESTRICTED
                val bgRestricted = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && am?.isBackgroundRestricted == true
                bucketRestricted || bgRestricted
            }.getOrDefault(false)
        return when {
            restricted -> BackgroundState.RESTRICTED
            SettingsHelper.isIgnoringBatteryOptimizations(context) -> BackgroundState.PROTECTED
            else -> BackgroundState.UNPROTECTED
        }
    }

    suspend fun protectSelf(context: Context): Boolean =
        withContext(Dispatchers.IO) {
            if (!hasPrivilegedShell()) return@withContext false
            val pkg = context.packageName
            runCommand("dumpsys deviceidle whitelist +$pkg")
            runCommand("cmd appops set $pkg RUN_ANY_IN_BACKGROUND allow")
            runCommand("cmd appops set $pkg RUN_IN_BACKGROUND allow")
            runCommand("am set-standby-bucket $pkg active")
            backgroundState(context) == BackgroundState.PROTECTED
        }

    private const val KEY_NAG_SNOOZE_UNTIL = "battery_nag_snooze_until"

    fun isNagSnoozed(): Boolean =
        runCatching {
            System.currentTimeMillis() <
                af.shizuku.manager.ShizukuSettings
                    .getPreferences()
                    .getLong(KEY_NAG_SNOOZE_UNTIL, 0L)
        }.getOrDefault(false)

    fun snoozeNag(days: Int) {
        runCatching {
            af.shizuku.manager.ShizukuSettings
                .getPreferences()
                .edit()
                .putLong(KEY_NAG_SNOOZE_UNTIL, System.currentTimeMillis() + days * 24L * 60 * 60 * 1000)
                .apply()
        }
    }

    suspend fun grantSelf(
        context: Context,
        permission: String,
    ): Boolean =
        withContext(Dispatchers.IO) {
            if (!hasPrivilegedShell()) return@withContext false
            runCommand("pm grant ${context.packageName} $permission")
            context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
        }

    private const val COMMAND_OUTPUT_TIMEOUT_SECONDS = 10L

    internal fun runCommandOutput(cmd: String): String? {
        runCommandOutputForTesting?.let { return it(cmd) }
        if (Shizuku.pingBinder()) {
            var p: rikka.shizuku.ShizukuRemoteProcess? = null
            try {
                val proc = Shizuku.newProcess(arrayOf("sh", "-c", "$cmd 2>/dev/null"), null, null) ?: return null
                p = proc
                val output =
                    java.util.concurrent.atomic
                        .AtomicReference<String?>(null)

                val reader =
                    Thread {
                        try {
                            output.set(proc.inputStream.bufferedReader().use { it.readText() })
                        } catch (_: Exception) {
                        }
                    }.apply {
                        isDaemon = true
                        start()
                    }
                if (!proc.waitForTimeout(COMMAND_OUTPUT_TIMEOUT_SECONDS, java.util.concurrent.TimeUnit.SECONDS)) {
                    Timber.tag("DeviceOptimizer").w("Command timed out via Shizuku: $cmd")
                    return null
                }
                reader.join(
                    java.util.concurrent.TimeUnit.SECONDS
                        .toMillis(COMMAND_OUTPUT_TIMEOUT_SECONDS),
                )
                return if (proc.exitValue() == 0) output.get() else null
            } catch (e: Exception) {
                Timber.tag("DeviceOptimizer").w(e, "Command failed via Shizuku: $cmd")
                return null
            } finally {
                try {
                    p?.destroy()
                } catch (_: Exception) {
                }
            }
        }
        if (com.topjohnwu.superuser.Shell
                .isAppGrantedRoot() == true
        ) {
            try {
                val result =
                    com.topjohnwu.superuser.Shell
                        .cmd(cmd)
                        .exec()
                if (result.isSuccess) return result.out.joinToString("\n")
            } catch (e: Exception) {
                Timber.tag("DeviceOptimizer").w(e, "Command failed via Root: $cmd")
            }
        }
        return null
    }

    suspend fun applyFixes(context: Context): Boolean =
        withContext(Dispatchers.IO) {
            if (!Shizuku.pingBinder() && !EnvironmentUtils.isRooted()) {
                return@withContext false
            }

            val pkgName = context.packageName

            runCommand("dumpsys deviceidle whitelist +$pkgName")
            onAppWhitelistedForTesting?.invoke(pkgName)

            runCommand("cmd appops set $pkgName RUN_ANY_IN_BACKGROUND allow")
            runCommand("cmd appops set $pkgName RUN_IN_BACKGROUND allow")
            runCommand("am set-standby-bucket $pkgName active")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCommand("device_config put activity_manager max_phantom_processes 2147483647")
                runCommand("device_config set_sync_disabled_for_tests persistent")
            }

            val clientPackages =
                listOf(
                    "com.termux",
                    "com.termux.api",
                    "in.hridayan.ashell",
                    "com.rubex.nfile",
                )
            val pm = context.packageManager
            for (client in clientPackages) {
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        pm.getPackageInfo(client, PackageManager.PackageInfoFlags.of(0))
                    } else {
                        @Suppress("DEPRECATION")
                        pm.getPackageInfo(client, 0)
                    }
                    runCommand("dumpsys deviceidle whitelist +$client")
                } catch (_: PackageManager.NameNotFoundException) {

                }
            }

            if (!SettingsHelper.hasWriteSecureSettings(context)) {
                runCommand("pm grant $pkgName android.permission.WRITE_SECURE_SETTINGS")
            }

            runCommand("appops set $pkgName SYSTEM_ALERT_WINDOW allow")
            runCommand("appops set $pkgName GET_USAGE_STATS allow")
            runCommand("appops set $pkgName SCHEDULE_EXACT_ALARM allow")

            try {
                val starterFile = File(context.applicationInfo.nativeLibraryDir, "libshizuku.so")
                if (starterFile.exists()) {
                    val tmpPath = "/data/local/tmp/shizuku"
                    runCommand("cp ${starterFile.absolutePath} $tmpPath")
                    runCommand("chmod 755 $tmpPath")
                }
            } catch (e: Exception) {
                Timber.tag("DeviceOptimizer").w(e, "Failed to sync starter binary")
            }

            true
        }
}
