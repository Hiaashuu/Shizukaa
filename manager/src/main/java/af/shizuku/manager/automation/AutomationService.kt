package af.shizuku.manager.automation

import af.shizuku.manager.R
import af.shizuku.manager.ShizukuSettings
import af.shizuku.manager.utils.NetworkTrust
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.*
import timber.log.Timber

class AutomationService : Service() {
    private val job = SupervisorJob()
    private val scope = CoroutineScope(Dispatchers.IO + job)

    private var connectivityManager: ConnectivityManager? = null
    private var callbackRegistered = false
    private var isForeground = false

    private val networkCallback =
        object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                super.onAvailable(network)
                checkNetworkState()
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities,
            ) {
                super.onCapabilitiesChanged(network, networkCapabilities)
                checkNetworkState(networkCapabilities)
            }

            override fun onLost(network: Network) {
                super.onLost(network)
                checkNetworkState()
            }
        }

    companion object {
        private const val NOTIFICATION_CHANNEL_ID = "automation_service"

        private const val NOTIFICATION_ID = 1004

        @JvmStatic
        fun startIfNeeded(context: Context) {
            try {
                val intent = Intent(context, AutomationService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Exception) {
                Timber.tag("AutomationService").w(e, "Failed to start AutomationService")
            }
        }

        @JvmStatic
        fun stopIfRunning(context: Context) {
            try {
                context.stopService(Intent(context, AutomationService::class.java))
            } catch (e: Exception) {
                Timber.tag("AutomationService").w(e, "Failed to stop AutomationService")
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        Timber.tag("AutomationService").d("Service created")

        if (!ShizukuSettings.hasAnyAutomationRulesConfigured()) {
            Timber.tag("AutomationService").d("No automation rules configured; stopping")
            stopSelf()
            return
        }

        if (!ensureForeground()) {
            stopSelf()
            return
        }

        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        connectivityManager = cm
        if (cm != null) {
            try {

                val request =
                    NetworkRequest
                        .Builder()
                        .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                        .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
                        .build()
                cm.registerNetworkCallback(request, networkCallback)
                callbackRegistered = true
            } catch (e: Exception) {
                Timber.tag("AutomationService").w(e, "Failed to register network callback")
            }
        }

        val appProfilesJson = ShizukuSettings.getAutomationAppProfilesJson()
        val hasAppProfiles = appProfilesJson != "{}" && appProfilesJson.length > 2
        val hasAutoHide = ShizukuSettings.getAutoHidePackagesSet().isNotEmpty()
        if (hasAppProfiles || hasAutoHide) {
            startForegroundAppMonitor()
        }
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {

        if (!isForeground && !ensureForeground()) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    private fun ensureForeground(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel =
                NotificationChannel(
                    NOTIFICATION_CHANNEL_ID,
                    getString(R.string.notification_channel_automation),
                    NotificationManager.IMPORTANCE_MIN,
                ).apply { setShowBadge(false) }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
        val notification =
            NotificationCompat
                .Builder(this, NOTIFICATION_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_icon)
                .setContentTitle(getString(R.string.notification_automation_title))
                .setPriority(NotificationCompat.PRIORITY_MIN)
                .setSilent(true)
                .build()
        return try {

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            isForeground = true
            true
        } catch (e: Throwable) {

            Timber.tag("AutomationService").w(e, "startForeground refused; stopping service")
            false
        }
    }

    private fun checkNetworkState() {
        val cm = connectivityManager ?: return
        try {
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            checkNetworkState(caps)
        } catch (e: Exception) {
            Timber.tag("AutomationService").w(e, "Failed to check network state")
        }
    }

    private val networkLookups =
        java.util.concurrent.Executors
            .newSingleThreadExecutor { r -> Thread(r, "AutomationNetwork") }

    private fun checkNetworkState(caps: NetworkCapabilities?) {
        try {
            val isWifi =
                caps != null &&
                    (
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                    )

            val transportSsid: String? =
                if (Build.VERSION.SDK_INT >= 29 && isWifi && caps != null) {
                    (caps.transportInfo as? WifiInfo)?.ssid?.let { raw ->

                        if (raw.startsWith("\"") && raw.endsWith("\"") && raw.length >= 2) {
                            raw.substring(1, raw.length - 1)
                        } else if (raw == "<unknown ssid>") {
                            null
                        } else {
                            raw
                        }
                    }
                } else {
                    null
                }

            networkLookups.execute {
                val ssid = transportSsid ?: if (isWifi) NetworkTrust.resolveSsid(applicationContext) else null
                AutomationEngine.dispatchEvent(NetworkEvent(isWifi, ssid), applicationContext)
            }
        } catch (e: Exception) {
            Timber.tag("AutomationService").w(e, "Failed to check network state")
        }
    }

    private var lastForegroundApp: String? = null

    private fun startForegroundAppMonitor() {
        scope.launch {
            while (isActive) {
                try {

                    val usageStatsManager = getSystemService(Context.USAGE_STATS_SERVICE) as? android.app.usage.UsageStatsManager
                    if (usageStatsManager == null) {

                        delay(2000)
                        continue
                    }
                    val endTime = System.currentTimeMillis()
                    val startTime = endTime - 10000
                    val events = usageStatsManager.queryEvents(startTime, endTime)
                    var currentApp: String? = null

                    val event =
                        android.app.usage.UsageEvents
                            .Event()
                    while (events.hasNextEvent()) {
                        events.getNextEvent(event)
                        if (event.eventType == android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED) {
                            currentApp = event.packageName
                        }
                    }

                    if (currentApp != null && currentApp != lastForegroundApp) {
                        lastForegroundApp = currentApp
                        AutomationEngine.dispatchEvent(ForegroundAppEvent(currentApp), applicationContext)
                    }
                } catch (_: Exception) {

                }
                delay(2000)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        networkLookups.shutdownNow()
        if (callbackRegistered) {
            try {
                connectivityManager?.unregisterNetworkCallback(networkCallback)
            } catch (e: Exception) {
                Timber.tag("AutomationService").w(e, "Failed to unregister network callback")
            }
        }
        job.cancel()
        ShizukuSettings.clearAutomationFirewallState()
    }
}
