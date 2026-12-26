package af.shizuku.manager.adb

import af.shizuku.manager.ShizukuSettings
import android.content.Context
import android.net.ConnectivityManager
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.lifecycle.Observer
import kotlinx.coroutines.*
import timber.log.Timber
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket

@RequiresApi(Build.VERSION_CODES.R)
class AdbMdns(
    context: Context,
    private val serviceType: String,
    private val observer: Observer<Int>,
) {
    private val context: Context = context.applicationContext
    private var registered = false
    private var running = false
    private var serviceName: String? = null

    @Volatile
    var resolvedHost: String = "127.0.0.1"
        private set
    private val listener = DiscoveryListener(this)
    private val nsdManager: NsdManager = context.getSystemService(NsdManager::class.java)
    private val mdnsScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var restartJob: Job? = null
    private var restartScheduled = false
    private var attempts = 0
    private val resolveQueue = java.util.ArrayDeque<NsdServiceInfo>()
    private var isResolving = false

    private var resolveToken = 0
    private var resolveTimeoutJob: Job? = null

    fun start() {
        if (running) return
        running = true
        if (!registered) {
            nsdManager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
        }
    }

    fun stop() {
        if (!running) return
        running = false
        restartJob?.cancel()
        mdnsScope.cancel()
        synchronized(resolveQueue) {
            resolveQueue.clear()
            isResolving = false
        }
        if (registered) {
            try {
                nsdManager.stopServiceDiscovery(listener)
            } catch (e: IllegalArgumentException) {
                Timber.tag(TAG).e(e, "listener not registered when stopping service discovery")
            }
            registered = false
        }
    }

    private fun onDiscoveryStart() {
        registered = true
    }

    private fun onDiscoveryStop() {
        registered = false
    }

    private fun resolveNext() {
        synchronized(resolveQueue) {
            if (!running || isResolving || resolveQueue.isEmpty()) return
            val next = resolveQueue.poll() ?: return
            isResolving = true
            val token = ++resolveToken
            val resolveListener = ResolveListener(this, token)
            try {
                nsdManager.resolveService(next, resolveListener)
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "resolveService failed to launch for ${next.serviceName}")
                isResolving = false
                resolveNext()
                return
            }

            resolveTimeoutJob?.cancel()
            resolveTimeoutJob =
                mdnsScope.launch {
                    delay(RESOLVE_TIMEOUT_MS)
                    Timber.tag(TAG).w("resolve of ${next.serviceName} timed out")

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        runCatching { nsdManager.stopServiceResolution(resolveListener) }
                    }
                    onResolveFinished(token)
                }
        }
    }

    internal fun onResolveFinished(token: Int): Boolean {
        synchronized(resolveQueue) {
            if (token != resolveToken || !isResolving) return false
            resolveTimeoutJob?.cancel()
            isResolving = false
            resolveNext()
            return true
        }
    }

    internal fun requeueResolve(info: NsdServiceInfo) {
        mdnsScope.launch {
            delay(150L)
            if (running) {
                synchronized(resolveQueue) {
                    resolveQueue.add(info)
                    resolveNext()
                }
            }
        }
    }

    private fun onServiceFound(info: NsdServiceInfo) {
        synchronized(resolveQueue) {
            resolveQueue.add(info)
            resolveNext()
        }
    }

    private fun onServiceLost(info: NsdServiceInfo) {
        if (info.serviceName == serviceName) observer.onChanged(-1)
    }

    private fun isDeviceAddress(
        hosts: List<InetAddress>,
        cleanHostAddress: String?,
    ): Boolean {

        val cmMatched =
            runCatching {
                val cm = context.getSystemService(ConnectivityManager::class.java)
                val activeNetwork = cm?.activeNetwork
                val linkProps = activeNetwork?.let { cm.getLinkProperties(it) }
                linkProps?.linkAddresses?.any { linkAddr ->
                    val addr = linkAddr.address
                    val cleanAddr = addr.hostAddress?.substringBefore('%')
                    hosts.any { it == addr } || (cleanHostAddress != null && cleanHostAddress == cleanAddr)
                } == true
            }.getOrDefault(false)

        if (cmMatched) return true

        val netInterfaceMatched =
            runCatching {
                NetworkInterface
                    .getNetworkInterfaces()
                    ?.asSequence()
                    ?.any { networkInterface ->
                        networkInterface.inetAddresses
                            .asSequence()
                            .any { addr ->
                                hosts.any { it == addr } || (cleanHostAddress != null && cleanHostAddress == addr.hostAddress?.substringBefore('%'))
                            }
                    } == true
            }.getOrDefault(false)

        if (netInterfaceMatched) return true

        if (serviceType == TLS_PAIRING && hosts.any { it.isSiteLocalAddress || it.isLinkLocalAddress }) {
            return true
        }

        return false
    }

    private fun onServiceResolved(resolvedService: NsdServiceInfo) {
        val allHosts: List<InetAddress> =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                resolvedService.hostAddresses.ifEmpty { listOfNotNull(resolvedService.host) }
            } else {
                listOfNotNull(resolvedService.host)
            }
        val rawHost = allHosts.firstOrNull() ?: resolvedService.host
        val hostAddress = rawHost?.hostAddress
        val cleanHostAddress = hostAddress?.substringBefore('%')
        val isLocal =
            cleanHostAddress == "127.0.0.1" ||
                cleanHostAddress == "::1" ||
                rawHost?.isLoopbackAddress == true ||
                allHosts.any { it.isLoopbackAddress || it.hostAddress?.substringBefore('%') == "127.0.0.1" }

        val isKnownInterface = isLocal || isDeviceAddress(allHosts, cleanHostAddress)

        if (running &&
            isKnownInterface &&
            (serviceType == TLS_PAIRING || isPortAvailable(rawHost, resolvedService.port))
        ) {
            serviceName = resolvedService.serviceName
            resolvedHost = if (isLocal || cleanHostAddress == null) "127.0.0.1" else cleanHostAddress
            observer.onChanged(resolvedService.port)
        } else if (running &&
            isKnownInterface &&
            ShizukuSettings.isAutoReconnectMdnsEnabled() &&
            attempts < 5 &&
            !restartScheduled
        ) {

            attempts++
            restartScheduled = true
            val delayMs = attempts * 1000L
            restartJob =
                mdnsScope.launch {
                    delay(delayMs)
                    if (registered) {
                        try {
                            nsdManager.stopServiceDiscovery(listener)
                        } catch (e: IllegalArgumentException) {
                            Timber.tag(TAG).e(e, "listener not registered when restarting service discovery")
                        }
                    }
                    delay(100L)
                    if (!registered) nsdManager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
                    restartScheduled = false
                }
        }
    }

    private fun isPortAvailable(
        host: InetAddress?,
        port: Int,
    ): Boolean {

        try {
            ServerSocket().use {
                it.bind(InetSocketAddress("127.0.0.1", port), 1)
            }
        } catch (_: IOException) {
            return true
        }

        try {
            ServerSocket().use {
                it.bind(InetSocketAddress("::1", port), 1)
            }
        } catch (_: IOException) {
            return true
        }

        if (host != null && !host.isLoopbackAddress) {
            try {
                ServerSocket().use {
                    it.bind(InetSocketAddress(host, port), 1)
                }
            } catch (_: IOException) {
                return true
            }
        }

        val boundOnAnyInterface =
            runCatching {
                val ifaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching false
                for (iface in ifaces) {
                    if (!iface.isUp || iface.isLoopback) continue
                    for (addr in iface.inetAddresses) {
                        if (addr == host) continue
                        try {
                            ServerSocket().use {
                                it.bind(InetSocketAddress(addr, port), 1)
                            }
                        } catch (_: IOException) {
                            return@runCatching true
                        }
                    }
                }
                false
            }.getOrDefault(false)

        if (boundOnAnyInterface) return true

        if (serviceType == TLS_CONNECT) {
            val targetHost = host?.hostAddress?.substringBefore('%') ?: "127.0.0.1"
            if (AdbPortProber.isPortOpen(port, 150, targetHost)) {
                return true
            }
        }

        return false
    }

    internal class DiscoveryListener(
        private val adbMdns: AdbMdns,
    ) : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(serviceType: String) {
            Timber.tag(TAG).v("onDiscoveryStarted: $serviceType")

            adbMdns.onDiscoveryStart()
        }

        override fun onStartDiscoveryFailed(
            serviceType: String,
            errorCode: Int,
        ) {
            Timber.tag(TAG).v("onStartDiscoveryFailed: $serviceType, $errorCode")
        }

        override fun onDiscoveryStopped(serviceType: String) {
            Timber.tag(TAG).v("onDiscoveryStopped: $serviceType")

            adbMdns.onDiscoveryStop()
        }

        override fun onStopDiscoveryFailed(
            serviceType: String,
            errorCode: Int,
        ) {
            Timber.tag(TAG).v("onStopDiscoveryFailed: $serviceType, $errorCode")
        }

        override fun onServiceFound(serviceInfo: NsdServiceInfo) {
            Timber.tag(TAG).v("onServiceFound: ${serviceInfo.serviceName}")

            adbMdns.onServiceFound(serviceInfo)
        }

        override fun onServiceLost(serviceInfo: NsdServiceInfo) {
            Timber.tag(TAG).v("onServiceLost: ${serviceInfo.serviceName}")

            adbMdns.onServiceLost(serviceInfo)
        }
    }

    internal class ResolveListener(
        private val adbMdns: AdbMdns,
        private val token: Int,
    ) : NsdManager.ResolveListener {
        override fun onResolveFailed(
            nsdServiceInfo: NsdServiceInfo,
            i: Int,
        ) {
            Timber.tag(TAG).w("onResolveFailed: ${nsdServiceInfo.serviceName}, code $i")
            if (!adbMdns.onResolveFinished(token)) return
            if (i == NsdManager.FAILURE_ALREADY_ACTIVE) {
                adbMdns.requeueResolve(nsdServiceInfo)
            }
        }

        override fun onServiceResolved(nsdServiceInfo: NsdServiceInfo) {

            if (!adbMdns.onResolveFinished(token) && !adbMdns.running) return
            adbMdns.onServiceResolved(nsdServiceInfo)
        }
    }

    companion object {
        const val TLS_CONNECT = "_adb-tls-connect._tcp"
        const val TLS_PAIRING = "_adb-tls-pairing._tcp"
        const val TAG = "AdbMdns"
        private const val RESOLVE_TIMEOUT_MS = 10_000L
    }
}
