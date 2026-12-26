package af.shizuku.manager.service

import af.shizuku.manager.ShizukuSettings
import af.shizuku.manager.utils.EnvironmentUtils
import android.app.Service
import android.content.Intent
import android.os.IBinder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku
import timber.log.Timber
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException

class AdbProxyService : Service() {
    companion object {
        private const val TAG = "AdbProxyService"
        const val PROXY_PORT = 15555

        private fun execShellCommand(cmd: Array<String>): Boolean {

            return try {
                if (Shizuku.pingBinder()) {

                    val p =
                        Shizuku.newProcess(cmd, null, null)
                            ?: return false
                    try {
                        p.waitFor() == 0
                    } finally {

                        try {
                            p.destroy()
                        } catch (_: Exception) {
                        }
                    }
                } else if (com.topjohnwu.superuser.Shell
                        .getShell()
                        .isRoot
                ) {
                    com.topjohnwu.superuser.Shell
                        .cmd(*cmd)
                        .exec()
                        .isSuccess
                } else {
                    false
                }
            } catch (_: Exception) {
                false
            }
        }

        fun enableAdbTcp(port: Int = 5555): Boolean {
            if (!Shizuku.pingBinder() &&
                !com.topjohnwu.superuser.Shell
                    .getShell()
                    .isRoot
            ) {
                Timber.tag(TAG).w("Shizuku service is not running and no root - cannot enable adbd TCP mode")
                return false
            }

            if (android.os.Build.VERSION.SDK_INT < 37) {
                val bothOff =
                    runCatching {
                        val cr = af.shizuku.manager.ShizukuApplication.appContext.contentResolver
                        android.provider.Settings.Global
                            .getInt(cr, android.provider.Settings.Global.ADB_ENABLED, 0) == 0 &&
                            android.provider.Settings.Global
                                .getInt(cr, "adb_wifi_enabled", 0) == 0
                    }.getOrDefault(false)
                if (bothOff) {
                    Timber.tag(TAG).i("USB and wireless debugging are off - not restarting adbd for TCP mode")
                    return false
                }
            }
            return try {
                val currentPort = EnvironmentUtils.getAdbTcpPort()
                if (currentPort == port ||
                    af.shizuku.manager.adb.AdbPortProber
                        .isPortOpen(port, 300)
                ) {

                    execShellCommand(arrayOf("setprop", "persist.adb.tcp.port", port.toString()))
                    return true
                }

                execShellCommand(arrayOf("setprop", "service.adb.tcp.port", port.toString()))

                execShellCommand(arrayOf("setprop", "persist.adb.tcp.port", port.toString()))

                val restartViaCtl = execShellCommand(arrayOf("setprop", "ctl.restart", "adbd"))

                if (!restartViaCtl || EnvironmentUtils.isSamsung()) {

                    execShellCommand(arrayOf("setprop", "adb.network.port", port.toString()))

                    val stopped = execShellCommand(arrayOf("stop", "adbd"))
                    if (stopped) {
                        execShellCommand(arrayOf("start", "adbd"))
                    } else {

                        execShellCommand(arrayOf("pkill", "adbd"))
                    }
                }

                Timber.tag(TAG).i("adbd TCP mode enabled on port $port")
                true
            } catch (e: Exception) {
                Timber.tag(TAG).e(e, "Failed to enable adbd TCP mode")
                false
            }
        }

        fun disableAdbTcp(): Boolean {
            if (!Shizuku.pingBinder() &&
                !com.topjohnwu.superuser.Shell
                    .getShell()
                    .isRoot
            ) {
                Timber.tag(TAG).w("Shizuku service is not running and no root - cannot disable adbd TCP mode")
                return false
            }
            return try {

                execShellCommand(arrayOf("setprop", "service.adb.tcp.port", "-1"))

                execShellCommand(arrayOf("setprop", "persist.adb.tcp.port", ""))

                val restarted = execShellCommand(arrayOf("setprop", "ctl.restart", "adbd"))
                if (!restarted) {
                    execShellCommand(arrayOf("stop", "adbd"))
                    execShellCommand(arrayOf("start", "adbd"))
                }
                Timber.tag(TAG).i("adbd TCP mode disabled")
                true
            } catch (e: Exception) {
                Timber.tag(TAG).e(e, "Failed to disable adbd TCP mode")
                false
            }
        }

        fun reapplyPersistedTcpSettings(context: android.content.Context) {
            try {
                val tcpMode =
                    ShizukuSettings.getTcpMode() &&
                        !af.shizuku.manager.utils.NetworkTrust
                            .shouldBlockTcp(context)
                val onDeviceAdbTcp = ShizukuSettings.isOnDeviceAdbTcpEnabled()
                if (tcpMode || onDeviceAdbTcp) {
                    val desiredPort = if (tcpMode) ShizukuSettings.getTcpPort().takeIf { it in 1..65535 } ?: 5555 else 5555
                    enableAdbTcp(desiredPort)
                }
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "TCP mode auto-apply failed")
            }

            try {
                if (ShizukuSettings.isAdbProxyEnabled()) {
                    context.startService(Intent(context, AdbProxyService::class.java))
                }
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "ADB Proxy Service start failed")
            }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private val clients: MutableSet<Socket> =
        java.util.concurrent.ConcurrentHashMap
            .newKeySet()
    private var serverJob: Job? = null
    private var isProxyRunning = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        if (ShizukuSettings.isAdbProxyEnabled() && !isProxyRunning) {
            startAdbProxy()
        } else if (!ShizukuSettings.isAdbProxyEnabled() && isProxyRunning) {
            stopAdbProxy()
            stopSelf()
        }
        return START_STICKY
    }

    private fun startAdbProxy() {
        Timber.tag(TAG).i("Starting Local Command Proxy on 127.0.0.1:$PROXY_PORT")
        isProxyRunning = true
        serverJob =
            serviceScope.launch {
                var socket: ServerSocket? = null
                runCatching {

                    val bound = ServerSocket(PROXY_PORT, 8, InetAddress.getByName("127.0.0.1"))
                    socket = bound
                    bound.soTimeout = 0
                    serverSocket = bound
                    Timber.tag(TAG).i("Proxy listening on 127.0.0.1:$PROXY_PORT")
                    while (isActive) {
                        try {
                            val client = bound.accept()
                            launch { handleClient(client) }
                        } catch (e: SocketException) {
                            if (isActive) Timber.tag(TAG).e(e, "Server socket error")
                            break
                        }
                    }
                }.onFailure { e ->
                    Timber.tag(TAG).e(e, "Proxy failed to start")
                    isProxyRunning = false
                }

                runCatching { socket?.close() }
            }
    }

    private suspend fun handleClient(socket: Socket) {
        clients.add(socket)
        socket.use {
            socket.soTimeout = 0
            try {
                val handler =
                    af.shizuku.manager.adb
                        .FakeAdbClientHandler(this@AdbProxyService, socket)
                handler.loop()
            } catch (_: SocketException) {

            } catch (e: java.io.IOException) {

                Timber.tag(TAG).w("Client dropped: %s", e.message)
            } catch (e: Exception) {
                Timber.tag(TAG).e(e, "Client error")
            } finally {
                clients.remove(socket)
            }
        }
    }

    private fun stopAdbProxy() {
        Timber.tag(TAG).i("Stopping Local Command Proxy")
        isProxyRunning = false
        serverJob?.cancel()
        runCatching { serverSocket?.close() }
        serverSocket = null

        clients.toList().forEach { runCatching { it.close() } }
        clients.clear()
    }

    override fun onDestroy() {
        stopAdbProxy()
        serviceScope.cancel()
        super.onDestroy()
    }
}
