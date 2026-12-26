package af.shizuku.manager.adb

import af.shizuku.manager.ShizukuSettings
import af.shizuku.manager.utils.EnvironmentUtils
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket

object AdbPortProber {

    fun getCandidateHosts(preferredHost: String = "127.0.0.1"): List<String> {
        val ipv4Hosts = LinkedHashSet<String>()
        val ipv6Hosts = LinkedHashSet<String>()

        val cleanPreferred = preferredHost.substringBefore('%').trim()
        if (cleanPreferred.isNotBlank()) {
            if (cleanPreferred.contains(':')) {
                ipv6Hosts.add(cleanPreferred)
            } else {
                ipv4Hosts.add(cleanPreferred)
            }
        }
        ipv4Hosts.add("127.0.0.1")
        ipv6Hosts.add("::1")

        runCatching {
            val interfaces = java.net.NetworkInterface.getNetworkInterfaces() ?: return@runCatching
            for (iface in interfaces) {
                if (!iface.isUp || iface.isLoopback) continue
                for (addr in iface.inetAddresses) {
                    val raw = addr.hostAddress ?: continue
                    val clean = raw.substringBefore('%')
                    if (clean.isNotBlank()) {
                        if (clean.contains(':')) {
                            ipv6Hosts.add(clean)
                        } else {
                            ipv4Hosts.add(clean)
                        }
                    }
                }
            }
        }
        return (ipv4Hosts + ipv6Hosts).toList()
    }

    fun isPortOpen(
        port: Int,
        timeoutMs: Int = 150,
        host: String = "127.0.0.1",
    ): Boolean {
        if (port !in 1..65535) return false
        val cleanHost = host.substringBefore('%')
        if (probeAddress(cleanHost, port, timeoutMs)) return true
        if (cleanHost == "127.0.0.1") {
            return probeAddress("::1", port, timeoutMs)
        }
        return false
    }

    private fun probeAddress(
        host: String,
        port: Int,
        timeoutMs: Int,
    ): Boolean =
        try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                true
            }
        } catch (_: IOException) {
            false
        } catch (_: Exception) {
            false
        }

    suspend fun findActiveLoopbackPort(context: Context? = null): Int =
        withContext(Dispatchers.IO) {
            if (!ShizukuSettings.isAdbLoopbackProbeEnabled()) return@withContext -1
            val candidates = LinkedHashSet<Int>()

            val sysPropPort = EnvironmentUtils.getAdbTcpPort()
            if (sysPropPort in 1..65535) {
                candidates.add(sysPropPort)
            }
            candidates.add(5555)
            val tcpPort = ShizukuSettings.getTcpPort()
            if (tcpPort in 1..65535) {
                candidates.add(tcpPort)
            }
            val lastPort = ShizukuSettings.getLastPort()
            if (lastPort in 1..65535) {
                candidates.add(lastPort)
            }

            coroutineScope {
                candidates
                    .map { port ->
                        async { port to isPortOpen(port, 150) }
                    }.awaitAll()
            }.firstOrNull { it.second }?.first ?: -1
        }
}
