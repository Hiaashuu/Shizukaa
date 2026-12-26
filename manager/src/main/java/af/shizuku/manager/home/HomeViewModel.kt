package af.shizuku.manager.home

import af.shizuku.manager.BuildConfig
import af.shizuku.manager.Manifest
import af.shizuku.manager.ShizukuApplication
import af.shizuku.manager.ShizukuSettings
import af.shizuku.manager.adb.AdbMdns
import af.shizuku.manager.model.ServiceStatus
import af.shizuku.manager.utils.EnvironmentUtils
import af.shizuku.manager.utils.Logger.LOGGER
import af.shizuku.manager.utils.ShizukuSystemApis
import af.shizuku.manager.utils.StockShizukuCompat
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Parcel
import androidx.annotation.Keep
import androidx.annotation.RequiresApi
import androidx.lifecycle.Observer
import com.airbnb.mvrx.Fail
import com.airbnb.mvrx.Loading
import com.airbnb.mvrx.MavericksViewModel
import com.airbnb.mvrx.MavericksViewModelFactory
import com.airbnb.mvrx.Success
import com.airbnb.mvrx.ViewModelContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku
import rikka.shizuku.server.ServerConstants

@Keep
class HomeViewModel(
    initialState: HomeState,
) : MavericksViewModel<HomeState>(initialState) {

    private val appContext: Context = ShizukuApplication.appContext

    private var adbMdns: AdbMdns? = null

    init {
        reload()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && EnvironmentUtils.isTlsSupported()) {
            startAdbPortDiscovery()
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun startAdbPortDiscovery() {
        val observer =
            Observer<Int> { port ->
                setState { copy(discoveredAdbPort = port) }
            }
        adbMdns = AdbMdns(appContext, AdbMdns.TLS_CONNECT, observer).also { it.start() }

        viewModelScope.launch(Dispatchers.IO) {
            val loopbackPort =
                af.shizuku.manager.adb.AdbPortProber
                    .findActiveLoopbackPort(appContext)
            if (loopbackPort in 1..65535) {
                setState { copy(discoveredAdbPort = loopbackPort) }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        adbMdns?.stop()
    }

    fun reload() {
        setState { copy(serviceStatus = Loading()) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val status = loadStatus()
                val companionInstalled = StockShizukuCompat.isStockShizukuInstalled(appContext)
                val compatHubInstalled = StockShizukuCompat.isCompatAppInstalled(appContext)
                val isOriginalRunning = StockShizukuCompat.isOriginalRunning()
                setState {
                    copy(
                        serviceStatus = Success(status),
                        companionInstalled = companionInstalled,
                        compatHubInstalled = compatHubInstalled,
                        isOriginalShizukuRunning = isOriginalRunning,
                    )
                }
            } catch (e: Exception) {
                LOGGER.w(e, "Failed to load Shizuku status")
                setState { copy(serviceStatus = Fail(e)) }
            }
        }
    }

    private fun loadStatus(): ServiceStatus {
        if (!Shizuku.pingBinder()) {
            LOGGER.d("Shizuku binder not available")
            return ServiceStatus()
        }

        val uid = Shizuku.getUid()
        val apiVersion = Shizuku.getVersion()

        val cachedPatch = Shizuku.getServerPatchVersion()
        val patchVersion = if (cachedPatch >= 0) cachedPatch else queryServerPatchVersion()
        val seContext =
            if (apiVersion >= 6) {
                try {
                    Shizuku.getSELinuxContext()
                } catch (tr: Throwable) {
                    LOGGER.w(tr, "getSELinuxContext")
                    null
                }
            } else {
                null
            }

        val permissionTest =
            try {
                Shizuku.checkRemotePermission("android.permission.GRANT_RUNTIME_PERMISSIONS") == PackageManager.PERMISSION_GRANTED
            } catch (e: Throwable) {
                LOGGER.w(e, "checkRemotePermission")
                false
            }

        try {
            ShizukuSystemApis.checkPermission(Manifest.permission.API_V23, BuildConfig.APPLICATION_ID, 0)
        } catch (e: Exception) {
            LOGGER.w(e, "Permission check failed")
        }

        val startMethod = detectStartMethod(uid)
        return ServiceStatus(uid, apiVersion, patchVersion, seContext, permissionTest, running = true, startMethod = startMethod)
    }

    private fun detectStartMethod(uid: Int): String {
        if (uid == 0) return "root"
        if (uid != 2000) return "adb"

        var tcpPort = ""
        var tlsPort = ""
        var usbState = ""

        try {
            tcpPort = android.os.SystemProperties.get("service.adb.tcp.port", "")
            tlsPort = android.os.SystemProperties.get("service.adb.tls.port", "")
            usbState = android.os.SystemProperties.get("sys.usb.state", "")
        } catch (_: Throwable) {
        }

        if (tcpPort.isEmpty() || tcpPort == "0" || tcpPort == "-1") {
            try {
                tcpPort = rikka.shizuku.ShizukuSystemProperties.get("service.adb.tcp.port", "")
            } catch (_: Throwable) {
            }
        }
        if (tlsPort.isEmpty() || tlsPort == "0" || tlsPort == "-1") {
            try {
                tlsPort = rikka.shizuku.ShizukuSystemProperties.get("service.adb.tls.port", "")
            } catch (_: Throwable) {
            }
        }
        if (usbState.isEmpty()) {
            try {
                usbState = rikka.shizuku.ShizukuSystemProperties.get("sys.usb.state", "")
            } catch (_: Throwable) {
            }
        }

        return when {
            tcpPort.isNotEmpty() && tcpPort != "0" && tcpPort != "-1" -> "adb over TCP ($tcpPort)"
            tlsPort.isNotEmpty() && tlsPort != "0" && tlsPort != "-1" -> "wireless adb ($tlsPort)"
            usbState.contains("adb") -> "adb (USB)"
            else -> "adb"
        }
    }

    private fun queryServerPatchVersion(): Int {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken("moe.shizuku.server.IShizukuService")
            val binder = Shizuku.getBinder() ?: return -1

            if (!binder.transact(ServerConstants.BINDER_TRANSACTION_getServerPatchVersion, data, reply, 0)) {
                return -1
            }
            reply.readException()
            reply.readInt()
        } catch (e: Throwable) {
            LOGGER.w(e, "queryServerPatchVersion failed")
            -1
        } finally {
            reply.recycle()
            data.recycle()
        }
    }

    fun checkBatteryOptimization() {
        if (EnvironmentUtils.isTelevision()) return
        if (!ShizukuSettings.getStartOnBoot(appContext) && !ShizukuSettings.getWatchdog()) return

        val protected =
            af.shizuku.manager.utils.DeviceOptimizer
                .backgroundState(appContext) ==
                af.shizuku.manager.utils.DeviceOptimizer.BackgroundState.PROTECTED
        val show =
            !protected &&
                !af.shizuku.manager.utils.DeviceOptimizer
                    .isNagSnoozed()
        setState { copy(shouldShowBatteryOptimizationSnackbar = show) }
    }

    fun setEditMode(active: Boolean) {
        setState { copy(isEditMode = active) }
    }

    fun updateGrantedAppCount(count: Int) {
        ShizukuSettings.setLastGrantedAppCount(count)
        setState { copy(grantedAppCount = count) }
    }

    @Keep
    companion object : com.airbnb.mvrx.MavericksViewModelFactory<HomeViewModel, HomeState> {
        override fun create(
            viewModelContext: com.airbnb.mvrx.ViewModelContext,
            state: HomeState,
        ): HomeViewModel {
            val cached = ShizukuSettings.getLastGrantedAppCount()
            val initial =
                if (state.grantedAppCount == null && cached >= 0) {
                    state.copy(grantedAppCount = cached)
                } else {
                    state
                }
            return HomeViewModel(initial)
        }
    }
}
