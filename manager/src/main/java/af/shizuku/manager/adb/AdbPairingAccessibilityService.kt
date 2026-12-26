package af.shizuku.manager.adb
import af.shizuku.manager.MainActivity
import af.shizuku.manager.R
import af.shizuku.manager.ShizukuSettings
import af.shizuku.manager.home.HomeActivity
import af.shizuku.manager.utils.AppToast
import af.shizuku.manager.utils.EnvironmentUtils
import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import io.sentry.Breadcrumb
import io.sentry.Sentry
import io.sentry.SentryLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.net.ConnectException

class AdbPairingAccessibilityService : AccessibilityService() {
    companion object {
        private const val TAG = "AdbAccessibility"

        private const val IDLE_TIMEOUT_MS = 60_000L
        private const val MAX_LIFETIME_MS = 5 * 60_000L

        private val ipPortRegex = Regex("""(?:\d{1,3}\.){3}\d{1,3}:(\d{2,5})""")

        private val codeRegex = Regex("""^\d{3}\s?\d{3}$""")

        @Volatile
        var isPairing: Boolean = false
            private set
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var pairingStarted = false
    private var connectedAt = 0L

    @Volatile
    private var lastEventAt = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()

        Sentry.addBreadcrumb(
            Breadcrumb("ADB Pairing Accessibility Service connected").apply {
                category = "adb.pairing"
            },
        )

        val isTv = EnvironmentUtils.isTelevision()

        if (!EnvironmentUtils.isTlsSupported()) {
            if (!AppToast.show(this, getString(R.string.toast_accessibility_tv_only))) {
                AdbPairingService.notifyResult(this, getString(R.string.toast_accessibility_tv_only))
            }
            disableSelf()
            return
        }

        if (isTv) {
            val intent =
                Intent(this, MainActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP,
                    )
                    putExtra(HomeActivity.EXTRA_SHOW_PAIRING_DIALOG, true)
                }
            startActivity(intent)
        }

        connectedAt = SystemClock.elapsedRealtime()
        lastEventAt = connectedAt

        serviceScope.launch(Dispatchers.Main) {
            while (true) {
                delay(5_000)
                if (pairingStarted) return@launch

                if (AdbPairingService.discoveredPairingPort > 0) {
                    rootInActiveWindow?.let { scan(it) }
                    if (pairingStarted) return@launch
                }
                val now = SystemClock.elapsedRealtime()
                val idleTimeout = if (isTv) 180_000L else IDLE_TIMEOUT_MS
                if (now - lastEventAt > idleTimeout || now - connectedAt > MAX_LIFETIME_MS) {
                    Timber.tag(TAG).w("Pairing discovery timed out")
                    Sentry.addBreadcrumb(
                        Breadcrumb("Pairing discovery timed out").apply {
                            level = SentryLevel.WARNING
                        },
                    )

                    disableSelf()
                    return@launch
                }
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || pairingStarted) return
        lastEventAt = SystemClock.elapsedRealtime()

        val root = event.source?.let { rootOf(it) } ?: rootInActiveWindow ?: return
        scan(root)
    }

    private fun scan(root: AccessibilityNodeInfo) {
        if (pairingStarted) return
        var port: Int? = null
        var code: String? = null
        walk(root, 0) { text ->
            if (code == null) {
                val compact = text.trim()
                if (codeRegex.matches(compact)) code = compact.replace(" ", "")
            }
            if (port == null) {
                ipPortRegex
                    .find(text)
                    ?.groupValues
                    ?.get(1)
                    ?.toIntOrNull()
                    ?.let { port = it }
            }
            code != null && port != null
        }

        val foundCode = code ?: return

        val pairingPort =
            AdbPairingService.discoveredPairingPort.takeIf { it > 0 } ?: port ?: return
        pairingStarted = true
        isPairing = true
        AdbPairingService.setState(AdbPairingService.Phase.PAIRING)
        Sentry.addBreadcrumb(
            Breadcrumb("Pairing code found on screen").apply {
                category = "adb.pairing"
            },
        )
        pair(pairingPort, foundCode)
    }

    private fun pair(
        port: Int,
        code: String,
    ) {
        serviceScope.launch {
            var toastMsg = getString(R.string.notification_adb_pairing_failed_title)
            var succeeded = false
            var reason = AdbPairingService.Reason.UNKNOWN
            try {
                val key =
                    try {
                        AdbKey(PreferenceAdbKeyStore(ShizukuSettings.getPreferences()), "shizuku+")
                    } catch (e: Throwable) {
                        Timber.tag(TAG).e(e, "Failed to load AdbKey")
                        Sentry.captureException(e)
                        toastMsg = getString(R.string.adb_error_key_store)
                        reason = AdbPairingService.Reason.KEY_STORE
                        return@launch
                    }

                AdbPairingClient("127.0.0.1", port, code, key)
                    .runCatching {
                        start()
                    }.onFailure {
                        Timber.tag(TAG).e(it, "Pairing client failed")
                        reason = AdbPairingService.reasonFor(it)
                        when (it) {
                            is ConnectException -> toastMsg = getString(R.string.cannot_connect_port)
                            is AdbInvalidPairingCodeException -> toastMsg = getString(R.string.paring_code_is_wrong)
                            is AdbKeyException -> toastMsg = getString(R.string.adb_error_key_store)
                            else -> Sentry.captureException(it)
                        }
                    }.onSuccess { paired ->
                        if (paired) {
                            Sentry.addBreadcrumb(
                                Breadcrumb("Pairing client succeeded").apply {
                                    category = "adb.pairing"
                                },
                            )
                            toastMsg = getString(R.string.notification_adb_pairing_succeed_title)

                            AdbPairingService.dismiss(this@AdbPairingAccessibilityService)
                            val queued = AdbPairingService.onPaired(this@AdbPairingAccessibilityService)
                            succeeded = true
                            AdbPairingService.setState(
                                if (queued) AdbPairingService.Phase.STARTING else AdbPairingService.Phase.PAIRED,
                            )
                            if (!queued) {

                                val intent =
                                    Intent(this@AdbPairingAccessibilityService, MainActivity::class.java).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                                        putExtra(HomeActivity.EXTRA_START_SERVICE_VIA_WADB, true)
                                    }
                                try {
                                    startActivity(intent)
                                } catch (e: Throwable) {
                                    Timber.tag(TAG).w(e, "Could not open Home after pairing")
                                }
                            }
                        } else {
                            Sentry.addBreadcrumb(
                                Breadcrumb("Pairing client returned false").apply {
                                    category = "adb.pairing"
                                    level = SentryLevel.WARNING
                                },
                            )
                        }
                    }
            } finally {
                if (!succeeded) {
                    AdbPairingService.setState(
                        AdbPairingService.Phase.FAILED,
                        toastMsg.takeIf { it != getString(R.string.notification_adb_pairing_failed_title) },
                        reason,
                    )
                }
                isPairing = false
                withContext(Dispatchers.Main) {
                    if (!AppToast.show(this@AdbPairingAccessibilityService, toastMsg, long = true)) {
                        AdbPairingService.notifyResult(this@AdbPairingAccessibilityService, toastMsg)
                    }
                    disableSelf()
                }
            }
        }
    }

    private fun rootOf(node: AccessibilityNodeInfo): AccessibilityNodeInfo {
        var current = node
        var depth = 0
        while (depth < 50) {
            current = current.parent ?: break
            depth++
        }
        return current
    }

    private fun walk(
        node: AccessibilityNodeInfo?,
        depth: Int,
        visit: (String) -> Boolean,
    ): Boolean {
        if (node == null || depth > 15) return false
        val text = node.text?.toString()
        if (!text.isNullOrEmpty() && visit(text)) return true
        for (i in 0 until node.childCount) {
            if (walk(node.getChild(i), depth + 1, visit)) return true
        }
        return false
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        isPairing = false
        serviceScope.cancel()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        super.onDestroy()
        isPairing = false
        serviceScope.cancel()
    }
}
