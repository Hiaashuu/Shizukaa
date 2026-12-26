package af.shizuku.manager.utils

import af.shizuku.manager.ShizukuApplication
import af.shizuku.manager.ShizukuSettings
import android.content.Context
import android.os.Build
import android.os.SystemProperties
import android.provider.Settings
import rikka.shizuku.Shizuku

private val appContext: Context
    get() =
        try {
            ShizukuApplication.appContext
        } catch (e: UninitializedPropertyAccessException) {

            throw IllegalStateException("EnvironmentUtils.appContext accessed before ShizukuApplication.appContext was initialized", e)
        }

object EnvironmentUtils {
    @JvmStatic
    fun isDropIn(context: Context? = null): Boolean {
        val target =
            context ?: try {
                appContext
            } catch (_: Exception) {
                null
            }
        return target?.packageName == "moe.shizuku.privileged.api"
    }

    @JvmStatic
    fun isWatch(): Boolean =
        af.shizuku.common.util.EnvironmentUtils
            .isWatch(appContext)

    @JvmStatic
    fun isTelevision(): Boolean =
        af.shizuku.common.util.EnvironmentUtils
            .isTelevision(appContext)

    fun isTlsSupported(): Boolean =
        af.shizuku.common.util.EnvironmentUtils
            .isTlsSupported(appContext)

    @JvmStatic
    fun isUsbConnected(context: Context? = null): Boolean =
        try {
            val ctx = context ?: appContext
            val filter = android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED)
            val batteryStatus = ctx.registerReceiver(null, filter)
            val plugged = batteryStatus?.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, -1) ?: -1
            plugged == android.os.BatteryManager.BATTERY_PLUGGED_USB
        } catch (_: Exception) {
            val state = SystemProperties.get("sys.usb.state", "")
            state.contains("adb")
        }

    fun isWifiRequired(allowNetworkProbe: Boolean = true): Boolean {
        if (ShizukuSettings.getTcpMode()) return false
        if (getLiveAdbTcpPort() > 0) return false
        if (!allowNetworkProbe || android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            return true
        }
        if (af.shizuku.manager.adb.AdbPortProber
                .isPortOpen(5555, 50)
        ) {
            return false
        }
        val lastPort = ShizukuSettings.getLastPort()
        if (lastPort in 1..65535 &&
            af.shizuku.manager.adb.AdbPortProber
                .isPortOpen(lastPort, 50)
        ) {
            return false
        }
        return true
    }

    @Volatile
    private var isRootedCached: Boolean? = null

    @Volatile
    private var rootCheckedAtMs = 0L

    @Volatile
    private var rootRefreshRunning = false

    @Volatile
    private var serverIsRoot = false

    private const val ROOT_RECHECK_MS = 30_000L

    init {

        startRootCheck()
        runCatching {
            Shizuku.addBinderReceivedListenerSticky {
                Thread({
                    serverIsRoot = runCatching { Shizuku.getUid() == 0 }.getOrDefault(false)
                    refreshRootNow()
                }, "root-uid-check").apply { isDaemon = true }.start()
            }
            Shizuku.addBinderDeadListener {
                serverIsRoot = false
                refreshRootNow()
            }
        }
    }

    fun prewarmAsync() {
        if (isRootedCached == null) startRootCheck()
    }

    private fun refreshRootNow() {
        startRootCheck()
    }

    private fun startRootCheck() {
        if (rootRefreshRunning) return
        rootRefreshRunning = true
        val t =
            Thread({
                try {
                    isRootedCached =
                        try {
                            checkSuExists()
                        } catch (_: Exception) {
                            false
                        }
                    rootCheckedAtMs = android.os.SystemClock.elapsedRealtime()
                } finally {
                    rootRefreshRunning = false
                }
            }, "root-check")
        t.isDaemon = true
        t.start()
    }

    fun isRooted(): Boolean {
        var result = isRootedCached
        if (result == null) {
            result =
                try {
                    checkSuExists()
                } catch (_: Exception) {
                    false
                }
            isRootedCached = result
            rootCheckedAtMs = android.os.SystemClock.elapsedRealtime()
        } else if (android.os.SystemClock.elapsedRealtime() - rootCheckedAtMs > ROOT_RECHECK_MS) {
            startRootCheck()
        }
        return result
    }

    fun isRootAvailableNow(): Boolean = serverIsRoot || isRooted()

    @JvmStatic
    fun findSuBinary(): String? = findSuBinaries().firstOrNull()

    fun findSuBinaries(): List<String> {
        val custom =
            runCatching {
                ShizukuSettings
                    .getPreferences()
                    .getString("custom_su_path", null)
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() && java.io.File(it).exists() }
                    ?.let { java.io.File(it).absolutePath }
            }.getOrNull()
        return (listOfNotNull(custom) + findStandardSuBinaries()).distinct()
    }

    private fun findStandardSuBinaries(): List<String> {
        val dirs = mutableListOf<String>()
        dirs.addAll(
            listOf(
                "/data/adb/ksu/bin",
                "/data/adb/ap/bin",
                "/data/adb/magisk",
                "/debug_ramdisk",
                "/sbin",
                "/system/bin",
                "/system/xbin",
            ),
        )
        System.getenv("PATH")?.split(":")?.let { dirs.addAll(it) }
        dirs.addAll(
            listOf(
                "/data/local/xbin",
                "/data/local/bin",
                "/system/sd/xbin",
                "/system/bin/failsafe",
                "/data/local",
            ),
        )
        val found =
            dirs
                .filter { it.isNotBlank() }
                .map { java.io.File(it, "su") }
                .filter { runCatching { it.exists() }.getOrDefault(false) }
                .map { it.absolutePath }
                .distinct()
        val (runnable, rest) = found.partition { runCatching { java.io.File(it).canExecute() }.getOrDefault(false) }
        return runnable + rest
    }

    private fun checkSuExists(): Boolean = findSuBinary() != null

    @JvmStatic
    fun runWithSuBinary(
        suPath: String,
        command: String,
        timeoutSeconds: Long = 15,
    ): Boolean {
        var proc: Process? = null
        var finished = false
        return try {
            proc = ProcessBuilder(suPath, "-c", command).redirectErrorStream(true).start()
            val p = proc
            Thread {
                runCatching {
                    p.inputStream.use { input ->
                        val buf = ByteArray(4096)
                        while (input.read(buf) >= 0) Unit
                    }
                }
            }.apply { isDaemon = true }.start()

            val deadline = android.os.SystemClock.uptimeMillis() + timeoutSeconds * 1000
            var exit: Int? = null
            while (exit == null && android.os.SystemClock.uptimeMillis() < deadline) {
                exit =
                    try {
                        p.exitValue()
                    } catch (_: IllegalThreadStateException) {
                        Thread.sleep(100)
                        null
                    }
            }
            finished = exit != null
            exit == 0
        } catch (e: Exception) {
            timber.log.Timber.w(e, "Direct su ($suPath) failed")
            false
        } finally {
            if (!finished) runCatching { proc?.destroy() }
        }
    }

    @JvmStatic
    fun isSamsung(): Boolean =
        af.shizuku.common.util.EnvironmentUtils
            .isSamsung()

    @JvmStatic
    fun getOneUiVersion(): Int =
        af.shizuku.common.util.EnvironmentUtils
            .getOneUiVersion()

    @JvmStatic
    fun isOneUi8(): Boolean =
        af.shizuku.common.util.EnvironmentUtils
            .isOneUi8()

    @JvmStatic
    fun isOppo(): Boolean =
        af.shizuku.common.util.EnvironmentUtils
            .isOppo()

    @JvmStatic
    fun isOnePlus(): Boolean =
        af.shizuku.common.util.EnvironmentUtils
            .isOnePlus()

    @JvmStatic
    fun getColorOsVersion(): String = SystemProperties.get("ro.build.version.opporom", "unknown")

    @JvmStatic
    fun isXiaomi(): Boolean =
        af.shizuku.common.util.EnvironmentUtils
            .isXiaomi()

    @JvmStatic
    fun getHyperOsVersion(): String = SystemProperties.get("ro.miui.ui.version.name", "unknown")

    @JvmStatic
    fun isTCL(): Boolean =
        af.shizuku.common.util.EnvironmentUtils
            .isTCL()

    @JvmStatic
    fun isDeX(context: Context): Boolean =
        af.shizuku.common.util.EnvironmentUtils
            .isDeX(context)

    @JvmStatic
    fun isSecondaryUser(): Boolean =
        af.shizuku.common.util.EnvironmentUtils
            .isSecondaryUser()

    fun isAdbEnabled(): Boolean {
        if (Settings.Global.getInt(appContext.contentResolver, Settings.Global.ADB_ENABLED, 0) > 0) return true
        return Build.VERSION.SDK_INT >= 37
    }

    fun getLiveAdbTcpPort(): Int {
        var port = SystemProperties.getInt("service.adb.tcp.port", -1)
        if (port == -1 && isTelevision() && !isTlsSupported()) port = ShizukuSettings.getTcpPort()
        return port
    }

    fun getAdbTcpPort(): Int {
        var port =
            af.shizuku.common.util.EnvironmentUtils
                .getAdbTcpPort()
        if (port == -1 && isTelevision() && !isTlsSupported()) port = ShizukuSettings.getTcpPort()
        return port
    }

    @JvmStatic
    fun resolveExportedPath(filename: String): String? {
        val uriStr = ShizukuSettings.getExportDirUri() ?: return null
        return try {
            val uri = android.net.Uri.parse(uriStr)
            var docId = android.provider.DocumentsContract.getTreeDocumentId(uri)
            if (docId.startsWith("raw:")) {
                docId = docId.removePrefix("raw:")
            }

            val basePath =
                when {
                    docId.startsWith("primary:") -> {
                        val relative = docId.removePrefix("primary:")
                        if (relative.isEmpty()) {
                            "/storage/emulated/0"
                        } else {
                            "/storage/emulated/0/$relative"
                        }
                    }
                    docId.contains(":") -> {
                        val parts = docId.split(":")
                        val volumeId = parts[0]
                        val relative = parts[1]
                        "/storage/$volumeId/$relative"
                    }
                    docId.startsWith("Download") || docId.startsWith("Documents") || docId.startsWith("Movies") -> {
                        "/storage/emulated/0/$docId"
                    }
                    else -> {
                        if (!docId.startsWith("/")) {
                            "/storage/emulated/0/$docId"
                        } else {
                            docId
                        }
                    }
                }

            val path = basePath.replace("//", "/") + "/" + filename
            path.replace("//", "/")
        } catch (_: Exception) {
            null
        }
    }
}
