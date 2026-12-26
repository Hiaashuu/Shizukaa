package af.shizuku.manager.adb

import af.shizuku.core.ui.AppActivity
import af.shizuku.core.ui.compose.AppTheme
import af.shizuku.manager.AppConstants
import af.shizuku.manager.R
import af.shizuku.manager.ShizukuApplication
import af.shizuku.manager.ShizukuSettings
import af.shizuku.manager.app.ThemeHelper
import af.shizuku.manager.home.AdbPairDialogFragment
import af.shizuku.manager.home.StartWirelessAdbViewHolder
import af.shizuku.manager.home.showAccessibilityDialog
import af.shizuku.manager.home.tryEnableAccessibilityAutomatically
import af.shizuku.manager.utils.SettingsHelper
import af.shizuku.manager.utils.SettingsPage
import af.shizuku.manager.utils.ShizukuStateMachine
import android.Manifest
import android.app.AppOpsManager
import android.app.ForegroundServiceStartNotAllowedException
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.compatibility.DeviceCompatibility
import timber.log.Timber

@RequiresApi(Build.VERSION_CODES.R)
class AdbPairingTutorialActivity : AppActivity() {

    private var notificationEnabled by mutableStateOf(false)
    private var legacyPairingState by mutableStateOf(false)
    private var currentSpec by mutableStateOf<PairingStateSpec?>(null)

    private var lastBlocker: PairingBlocker? = null

    private var localNetworkAsked = false

    private val settingsObserver =
        object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                if (!isFinishing) renderState()
            }
        }

    private var notifRequestFromUser = false

    private val notifPermissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { granted ->
            notificationEnabled = PairingPreflight.notificationsEnabled(this)
            renderState()
            val fromUser = notifRequestFromUser
            notifRequestFromUser = false
            if (notificationEnabled || granted) {
                startPairingService()
            } else if (
                fromUser &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
            ) {

                Toast.makeText(this, R.string.dialog_notif_permission_denied, Toast.LENGTH_LONG).show()
                SettingsPage.Notifications.NotificationSettings.launch(this)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (!ShizukuApplication.isAdbNativeAvailable) {
            Toast.makeText(this, R.string.adb_native_unavailable, Toast.LENGTH_LONG).show()
            finish()
            return
        }

        if (savedInstanceState == null) {
            val phase = AdbPairingService.state.value.phase
            if (phase == AdbPairingService.Phase.FAILED || phase == AdbPairingService.Phase.PAIRED) {
                AdbPairingService.setState(AdbPairingService.Phase.IDLE)
            }
        }

        notificationEnabled = PairingPreflight.notificationsEnabled(this)
        legacyPairingState = ShizukuSettings.getLegacyPairing()
        currentSpec = specFor(AdbPairingService.state.value)

        if (notificationEnabled) {
            startPairingService()
        } else if (savedInstanceState == null &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {

            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        val isMiui = DeviceCompatibility.isMiui()

        setContent {
            AppTheme(
                isExpressiveMotion = ShizukuSettings.isExpressiveMotionScheme(),
                darkTheme = isSystemInDarkTheme(),
                isBlackNightTheme = ThemeHelper.isBlackNightTheme(this),
                isAmoledPlus = ShizukuSettings.isAmoledPlusEnabled(),
                isOneUi = ShizukuSettings.isOneUiThemeEnabled(),
                isBoldTypography = ShizukuSettings.isBoldTypographyEnabled(),
                isRoundedEdges = ShizukuSettings.isRoundedEdgesEnabled(),
            ) {
                val activeSpec = currentSpec ?: specFor(AdbPairingService.state.value)
                AdbPairingScreen(
                    spec = activeSpec,
                    notificationEnabled = notificationEnabled,
                    isMiui = isMiui,
                    legacyPairing = legacyPairingState,
                    onBack = { finish() },
                    onRetry = { retryPairing() },
                    onToggleLegacyPairing = { checked -> setLegacyPairing(checked) },
                    onOpenDeveloperOptions = {
                        SettingsHelper.launchOrHighlightWirelessDebugging(this)
                    },
                    onOpenManualPairing = { openCodeDialog() },
                    onEnableAutoFill = { enableCodeAutoFill() },
                    onStartNow = { StartWirelessAdbViewHolder.start(this, lifecycleScope) },
                )
            }
        }

        observePairingState()
    }

    private fun observePairingState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                AdbPairingService.state.collect { renderPairingState(it) }
            }
        }
    }

    private fun renderPairingState(state: AdbPairingService.State) {
        currentSpec = specFor(state)
    }

    private fun renderState() {
        renderPairingState(AdbPairingService.state.value)
    }

    private fun specFor(state: AdbPairingService.State): PairingStateSpec {
        val phase = state.phase
        val waiting =
            phase == AdbPairingService.Phase.IDLE ||
                phase == AdbPairingService.Phase.SEARCHING ||
                (phase == AdbPairingService.Phase.FAILED && state.reason == AdbPairingService.Reason.TIMED_OUT)
        val blocker = if (waiting) PairingPreflight.check(this) else null
        if (lastBlocker != null && blocker == null && waiting && phase != AdbPairingService.Phase.SEARCHING) {

            window?.decorView?.post { if (!isFinishing) startPairingService() }
        }
        lastBlocker = blocker
        if (blocker != null) return blockerSpec(blocker)
        return when (phase) {
            AdbPairingService.Phase.IDLE, AdbPairingService.Phase.SEARCHING ->
                if (state.reason == AdbPairingService.Reason.CODE_EXPIRED) {
                    spec(
                        "expired",
                        R.drawable.ic_warning_24,
                        PairingTone.NEEDS_YOU,
                        R.string.pairing_v2_expired_title,
                        R.string.pairing_v2_expired_text,
                        primary = PairingAction(R.string.pairing_v2_action_new_code) { openWirelessDebugging() },
                    )
                } else {
                    spec(
                        "searching",
                        R.drawable.ic_wadb_24,
                        PairingTone.WORKING,
                        R.string.pairing_v2_searching_title,
                        R.string.pairing_v2_searching_text,
                        primary = PairingAction(R.string.pairing_v2_action_open_wd) { openWirelessDebugging() },
                    )
                }
            AdbPairingService.Phase.FOUND -> {
                val legacy = ShizukuSettings.getLegacyPairing()
                spec(
                    "found:$legacy",
                    R.drawable.ic_outline_notifications_active_24,
                    PairingTone.NEEDS_YOU,
                    R.string.pairing_v2_found_title,
                    if (legacy) R.string.pairing_v2_found_text_legacy else R.string.pairing_v2_found_text,

                    primary =
                        if (isInMultiWindowMode) PairingAction(R.string.pairing_v2_action_enter_here) { openCodeDialog() } else null,
                    secondary =
                        if (!legacy) PairingAction(R.string.pairing_v2_action_use_dialog) { setLegacyPairing(true) } else null,
                )
            }
            AdbPairingService.Phase.PAIRING ->
                spec(
                    "pairing",
                    R.drawable.ic_wadb_24,
                    PairingTone.WORKING,
                    R.string.pairing_v2_pairing_title,
                    R.string.pairing_v2_pairing_text,
                )
            AdbPairingService.Phase.PAIRED ->
                spec(
                    "paired",
                    R.drawable.ic_check_24,
                    PairingTone.DONE,
                    R.string.pairing_v2_paired_title,
                    R.string.pairing_v2_paired_text,
                    primary =
                        PairingAction(R.string.pairing_v2_action_start_now) {
                            StartWirelessAdbViewHolder.start(this, lifecycleScope)
                        },
                )
            AdbPairingService.Phase.STARTING ->
                spec(
                    "starting",
                    R.drawable.ic_check_24,
                    PairingTone.DONE,
                    R.string.pairing_v2_starting_title,
                    R.string.pairing_v2_starting_text,
                )
            AdbPairingService.Phase.FAILED -> failureSpec(state.reason)
        }
    }

    private fun failureSpec(reason: AdbPairingService.Reason): PairingStateSpec {
        val tryAgain = PairingAction(R.string.pairing_v2_action_try_again) { retryPairing() }
        val doctor = PairingAction(R.string.pairing_v2_action_service_doctor) { PairingPreflight.openServiceDoctor(this) }
        return when (reason) {
            AdbPairingService.Reason.WRONG_CODE ->
                spec(
                    "failed:wrong",
                    R.drawable.ic_code_24,
                    PairingTone.PROBLEM,
                    R.string.pairing_v2_wrong_code_title,
                    R.string.pairing_v2_wrong_code_text,
                    primary = tryAgain,
                )
            AdbPairingService.Reason.CANT_CONNECT, AdbPairingService.Reason.CODE_EXPIRED ->
                spec(
                    "failed:connect",
                    R.drawable.ic_priority_high_24,
                    PairingTone.PROBLEM,
                    R.string.pairing_v2_cant_connect_title,
                    R.string.pairing_v2_cant_connect_text,
                    primary = PairingAction(R.string.pairing_v2_action_new_code) { retryPairing() },
                )
            AdbPairingService.Reason.KEY_STORE ->
                spec(
                    "failed:key",
                    R.drawable.ic_priority_high_24,
                    PairingTone.PROBLEM,
                    R.string.pairing_v2_key_title,
                    R.string.pairing_v2_key_text,
                    primary = doctor,
                    secondary = tryAgain,
                )
            AdbPairingService.Reason.TIMED_OUT ->
                spec(
                    "failed:timeout",
                    R.drawable.ic_wadb_24,
                    PairingTone.NEEDS_YOU,
                    R.string.pairing_v2_timed_out_title,
                    R.string.pairing_v2_timed_out_text,
                    primary = PairingAction(R.string.pairing_v2_action_look_again) { startPairingService() },
                )
            else ->
                spec(
                    "failed:unknown",
                    R.drawable.ic_priority_high_24,
                    PairingTone.PROBLEM,
                    R.string.pairing_v2_failed_title,
                    R.string.pairing_v2_failed_text,
                    primary = tryAgain,
                    secondary = doctor,
                )
        }
    }

    private fun blockerSpec(blocker: PairingBlocker): PairingStateSpec =
        when (blocker) {
            PairingBlocker.DEVELOPER_OPTIONS_OFF ->
                spec(
                    "blocker:devopts",
                    R.drawable.ic_settings_outline_24,
                    PairingTone.NEEDS_YOU,
                    R.string.pairing_v2_devopts_off_title,
                    R.string.pairing_v2_devopts_off_text,
                    primary = PairingAction(R.string.pairing_v2_action_open_about) { PairingPreflight.openAboutPhone(this) },
                )
            PairingBlocker.NO_WIFI -> {
                val hotspot = PairingPreflight.hotspotHelps
                spec(
                    "blocker:wifi",
                    R.drawable.ic_wifi_24,
                    PairingTone.NEEDS_YOU,
                    R.string.pairing_v2_no_wifi_title,
                    if (hotspot) R.string.pairing_v2_no_wifi_text_hotspot else R.string.pairing_v2_no_wifi_text,
                    primary = PairingAction(R.string.pairing_v2_action_wifi) { PairingPreflight.openWifi(this) },
                    secondary =
                        if (hotspot) PairingAction(R.string.pairing_v2_action_hotspot) { PairingPreflight.openHotspot(this) } else null,
                )
            }
            PairingBlocker.WIRELESS_DEBUGGING_OFF ->
                spec(
                    "blocker:wd",
                    R.drawable.ic_wadb_24,
                    PairingTone.NEEDS_YOU,
                    R.string.pairing_v2_wd_off_title,
                    R.string.pairing_v2_wd_off_text,
                    primary = PairingAction(R.string.pairing_v2_action_open_wd) { openWirelessDebugging() },
                )
            PairingBlocker.LOCAL_NETWORK_DENIED -> {
                val permission = LocalNetworkPermission.required()
                val askAgain = !localNetworkAsked || (permission != null && shouldShowRequestPermissionRationale(permission))
                spec(
                    "blocker:localnet",
                    R.drawable.ic_wifi_24,
                    PairingTone.NEEDS_YOU,
                    R.string.pairing_v2_local_net_title,
                    R.string.pairing_v2_local_net_text,
                    primary =
                        if (askAgain) {
                            PairingAction(R.string.pairing_v2_action_allow) { startPairingService() }
                        } else {
                            PairingAction(R.string.pairing_v2_action_app_info) { PairingPreflight.openAppInfo(this) }
                        },
                )
            }
            PairingBlocker.NOTIFICATIONS_BLOCKED ->
                spec(
                    "blocker:notifications",
                    R.drawable.ic_outline_notifications_active_24,
                    PairingTone.NEEDS_YOU,
                    R.string.pairing_v2_notif_blocked_title,
                    R.string.pairing_v2_notif_blocked_text,
                    primary = PairingAction(R.string.pairing_v2_action_allow_notifications) { requestOrOpenNotificationSettings() },
                    secondary = PairingAction(R.string.pairing_v2_action_enter_here) { openCodeDialog() },
                )
        }

    private fun spec(
        key: String,
        icon: Int,
        tone: PairingTone,
        title: Int,
        text: Int,
        primary: PairingAction? = null,
        secondary: PairingAction? = null,
    ) = PairingStateSpec(key, icon, tone, getText(title), getText(text), primary, secondary)

    private fun openWirelessDebugging() = SettingsHelper.launchOrHighlightWirelessDebugging(this)

    private fun openCodeDialog() {
        if (supportFragmentManager.isStateSaved) return
        AdbPairDialogFragment().show(supportFragmentManager, null)
    }

    private fun retryPairing() {
        AdbPairingService.setState(AdbPairingService.Phase.IDLE)
        startPairingService()
        openWirelessDebugging()
    }

    private fun setLegacyPairing(enabled: Boolean) {
        if (ShizukuSettings.getLegacyPairing() == enabled) return
        ShizukuSettings
            .getPreferences()
            .edit()
            .putBoolean(ShizukuSettings.Keys.KEY_LEGACY_PAIRING, enabled)
            .apply()
        legacyPairingState = enabled
        val phase = AdbPairingService.state.value.phase
        if (phase == AdbPairingService.Phase.SEARCHING || phase == AdbPairingService.Phase.FOUND) {
            runCatching { startService(AdbPairingService.refreshIntent(this)) }
                .onFailure { Timber.tag(AppConstants.TAG).w(it, "refresh pairing notification") }
        }
        if (enabled) Toast.makeText(this, R.string.pairing_v2_legacy_enabled, Toast.LENGTH_SHORT).show()
        renderState()
    }

    private fun enableCodeAutoFill() {
        lifecycleScope.launch {
            val enabled = withContext(Dispatchers.IO) { tryEnableAccessibilityAutomatically() }
            if (isFinishing) return@launch
            if (enabled) {
                Toast.makeText(this@AdbPairingTutorialActivity, R.string.adb_pairing_tutorial_autofill_ready, Toast.LENGTH_LONG).show()
                SettingsHelper.launchOrHighlightWirelessDebugging(this@AdbPairingTutorialActivity)
            } else {
                showAccessibilityDialog()
            }
        }
    }

    private fun requestOrOpenNotificationSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted =
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
            if (!granted) {

                notifRequestFromUser = true
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }

        }

        SettingsPage.Notifications.NotificationSettings.launch(this)
    }

    private val runningListener: (ShizukuStateMachine.State) -> Unit = { state ->
        if (state == ShizukuStateMachine.State.RUNNING && !isFinishing) {
            window?.decorView?.post { if (!isFinishing) finish() }
        }
    }

    override fun onStart() {
        super.onStart()
        ShizukuStateMachine.addListener(runningListener)
        runCatching {
            contentResolver.registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.DEVELOPMENT_SETTINGS_ENABLED),
                false,
                settingsObserver,
            )
            contentResolver.registerContentObserver(
                Settings.Global.getUriFor(PairingPreflight.ADB_WIFI_ENABLED),
                false,
                settingsObserver,
            )
        }
    }

    override fun onStop() {
        super.onStop()
        ShizukuStateMachine.removeListener(runningListener)
        runCatching { contentResolver.unregisterContentObserver(settingsObserver) }
    }

    override fun onResume() {
        super.onResume()

        val state = ShizukuStateMachine.get()
        if (AdbPairingService.consumeRecentPairingNeedingStart() &&
            state != ShizukuStateMachine.State.RUNNING &&
            state != ShizukuStateMachine.State.STARTING
        ) {
            StartWirelessAdbViewHolder.start(this, lifecycleScope)
        }

        val newNotificationEnabled = PairingPreflight.notificationsEnabled(this)
        if (newNotificationEnabled != notificationEnabled) {
            notificationEnabled = newNotificationEnabled

            if (newNotificationEnabled) {
                startPairingService()
            }
        }

        renderState()
    }

    override fun onMultiWindowModeChanged(
        isInMultiWindowMode: Boolean,
        newConfig: android.content.res.Configuration,
    ) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig)
        renderState()
    }

    private val localNetworkPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            renderState()

            doStartPairingService()
        }

    private fun startPairingService() {
        val permission = LocalNetworkPermission.required()
        if (permission != null && checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
            localNetworkAsked = true
            localNetworkPermissionLauncher.launch(permission)
        } else {
            doStartPairingService()
        }
    }

    private fun doStartPairingService() {
        val intent = AdbPairingService.startIntent(this)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
        } catch (e: Throwable) {
            Timber.tag(AppConstants.TAG).e(e, "startForegroundService")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                e is ForegroundServiceStartNotAllowedException
            ) {
                val appOps = getSystemService(AppOpsManager::class.java)
                val mode =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        appOps.unsafeCheckOpNoThrow("android:start_foreground", android.os.Process.myUid(), packageName)
                    } else {
                        @Suppress("DEPRECATION")
                        appOps.noteOpNoThrow("android:start_foreground", android.os.Process.myUid(), packageName, null, null)
                    }

                if (mode == AppOpsManager.MODE_ERRORED) {
                    Toast.makeText(this, R.string.adb_foreground_op_denied, Toast.LENGTH_LONG).show()
                }
                startService(intent)
            }
        }
    }
}
