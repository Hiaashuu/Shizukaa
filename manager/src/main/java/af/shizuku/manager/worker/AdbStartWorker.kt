package af.shizuku.manager.worker

import af.shizuku.manager.AppConstants.TAG
import af.shizuku.manager.R
import af.shizuku.manager.ShizukuSettings
import af.shizuku.manager.adb.AdbAuthPendingException
import af.shizuku.manager.adb.AdbAuthTimeoutException
import af.shizuku.manager.adb.AdbAuthWait
import af.shizuku.manager.adb.AdbMdns
import af.shizuku.manager.adb.AdbPortProber
import af.shizuku.manager.adb.AdbStarter
import af.shizuku.manager.adb.LocalNetworkConsent
import af.shizuku.manager.adb.LocalNetworkConsentNeededException
import af.shizuku.manager.adb.StartNotificationState
import af.shizuku.manager.receiver.ShizukuReceiverStarter
import af.shizuku.manager.settings.BugReportDialogActivity
import af.shizuku.manager.starter.Starter
import af.shizuku.manager.utils.EnvironmentUtils
import af.shizuku.manager.utils.NetworkTrust
import af.shizuku.manager.utils.ShizukuIssues
import af.shizuku.manager.utils.ShizukuStateMachine
import android.app.KeyguardManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.work.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import timber.log.Timber
import java.io.EOFException
import java.util.concurrent.TimeoutException

class AdbStartWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = AdbAuthWait.starts.track { attemptStart() }

    private suspend fun attemptStart(): Result {
        try {

            if (AdbAuthWait.isWaiting()) {
                throw AdbAuthPendingException("another start is waiting for the adbd authorisation dialog to be answered")
            }

            val unansweredAt = AdbAuthWait.unansweredStamp()
            if (unansweredAt != 0L &&
                (!inputData.getBoolean(KEY_EXPLICIT, false) || unansweredAt > inputData.getLong(KEY_REQUESTED_AT, 0L))
            ) {
                throw AdbAuthPendingException("the adbd authorisation dialog went unanswered; waiting for an explicit start")
            }
            timber.log.Timber.tag("AdbStartWorker").i(
                "doWork: runAttempt=%d, isAdbEnabled=%s, tcpMode=%s",
                runAttemptCount,
                EnvironmentUtils.isAdbEnabled(),
                ShizukuSettings.getTcpMode(),
            )

            setProgress(workDataOf(KEY_STEP to StartNotificationState.Step.STARTING.name))
            ShizukuReceiverStarter.refreshNotification(applicationContext)

            val cr = applicationContext.contentResolver

            if (runAttemptCount == 0) {
                if (!EnvironmentUtils.isAdbEnabled()) {
                    val baseDelay =
                        if (
                            Build.MANUFACTURER.equals("samsung", ignoreCase = true)
                        ) {
                            3000L
                        } else {
                            1500L
                        }
                    delay(baseDelay)
                }
            }

            if (NetworkTrust.mode() != NetworkTrust.MODE_OFF) {
                val assessment = NetworkTrust.assess(applicationContext)
                if (assessment.verdict == NetworkTrust.Verdict.UNTRUSTED) {

                    if (!ShizukuStateMachine.isRunning() &&
                        assessment.reason == NetworkTrust.Reason.NOT_TRUSTED &&
                        assessment.ssid == null
                    ) {
                        Timber.tag(TAG).i("NetworkTrust: SSID unresolvable while Shizuku is down; proceeding with local startup")
                    } else {
                        throw SecurityException("Wireless debugging start blocked: current network is untrusted (${assessment.reason})")
                    }
                }
            }

            runCatching {

                Settings.Global.putLong(cr, "adb_allowed_connection_time", 0L)
            }

            if (ShizukuSettings.getTcpMode()) {
                val desiredPort = ShizukuSettings.getTcpPort().takeIf { it in 1..65535 } ?: 5555
                var portReady = false
                val timeouts = if (runAttemptCount == 0) intArrayOf(600, 1000, 1500) else intArrayOf(600)
                for (timeout in timeouts) {
                    if (AdbPortProber.isPortOpen(desiredPort, timeout)) {
                        portReady = true
                        break
                    }
                    delay(300)
                }
                if (portReady) {
                    AdbStarter.startAdb(
                        applicationContext,
                        desiredPort,
                        activityLogMessage = "Service started via direct TCP port $desiredPort (no Wi-Fi required)",
                    )
                    Starter.waitForBinder()
                    return Result.success()
                }
            }

            val tcpPort = EnvironmentUtils.getAdbTcpPort()
            val savedPort = ShizukuSettings.getLastPort()
            val isWifiOk = !EnvironmentUtils.isWifiRequired() || ShizukuSettings.isForceStartWadbEnabled()

            if (ShizukuSettings.isForceStartWadbEnabled() && tcpPort <= 0 && savedPort <= 0) {
                val probePort = ShizukuSettings.getTcpPort().takeIf { it in 1..65535 } ?: 5555
                if (AdbPortProber.isPortOpen(probePort, 400)) {
                    AdbStarter.startAdb(
                        applicationContext,
                        probePort,
                        activityLogMessage = "Service started via force_start_wadb TCP probe on port $probePort",
                    )
                    Starter.waitForBinder()
                    return Result.success()
                }
            }

            val verifiedSavedPort =
                if (savedPort in 1..65535 && isWifiOk && runAttemptCount == 0 && AdbPortProber.isPortOpen(savedPort, 400)) {
                    savedPort
                } else {
                    -1
                }

            val port =
                when {
                    tcpPort > 0 && isWifiOk && AdbPortProber.isPortOpen(tcpPort, 400) -> tcpPort
                    verifiedSavedPort > 0 -> verifiedSavedPort
                    else ->
                        callbackFlow {

                            LocalNetworkConsent.requireOrThrow(applicationContext)
                            val adbMdns =
                                AdbMdns(applicationContext, AdbMdns.TLS_CONNECT) { p ->
                                    if (p > 0) trySend(p)
                                }

                            var awaitingAuth = false
                            var timeoutJob: Job? = null

                            var unlockReceiver: BroadcastReceiver? = null

                            var samsungResetCount = 0
                            val maxSamsungResets =
                                if (
                                    Build.MANUFACTURER.equals("samsung", ignoreCase = true)
                                ) {
                                    4
                                } else {
                                    0
                                }

                            fun startDiscoveryWithTimeout() {
                                adbMdns.start()
                                timeoutJob?.cancel()
                                timeoutJob =
                                    launch {
                                        delay(15_000)
                                        val fallbackLoopbackPort =
                                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                AdbPortProber.findActiveLoopbackPort(applicationContext)
                                            }
                                        if (fallbackLoopbackPort in 1..65535) {
                                            timber.log.Timber
                                                .tag("AdbStartWorker")
                                                .i("mDNS timed out, falling back to active loopback port %d", fallbackLoopbackPort)
                                            trySend(fallbackLoopbackPort)
                                        } else {
                                            close(TimeoutException("Timed out during mDNS port discovery"))
                                        }
                                    }
                            }

                            fun handleAuth() {

                                if (!ShizukuSettings.isForceStartWadbEnabled() &&
                                    !af.shizuku.manager.utils.NetworkStateHelper
                                        .isWifiConnected(applicationContext) &&
                                    !af.shizuku.manager.utils.NetworkStateHelper
                                        .isHotspotEnabled(applicationContext)
                                ) {
                                    timber.log.Timber
                                        .tag("AdbStartWorker")
                                        .i("Wireless debugging turned off with no Wi-Fi; not waiting for authorization")
                                    return
                                }
                                val km = applicationContext.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
                                if (km.isKeyguardLocked) {
                                    val notification = ShizukuReceiverStarter.buildForegroundNotification(applicationContext)

                                    val foregroundInfo =
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                            ForegroundInfo(
                                                ShizukuReceiverStarter.FOREGROUND_NOTIFICATION_ID,
                                                notification,
                                                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
                                            )
                                        } else {
                                            ForegroundInfo(ShizukuReceiverStarter.FOREGROUND_NOTIFICATION_ID, notification)
                                        }

                                    launch {
                                        try {
                                            setForeground(foregroundInfo)
                                            setProgress(workDataOf(KEY_STEP to StartNotificationState.Step.FOREGROUND.name))
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (e: Exception) {
                                            timber.log.Timber
                                                .tag("AdbStartWorker")
                                                .w(e, "doWork: foreground promotion failed")
                                        }
                                    }

                                    val filter = IntentFilter(Intent.ACTION_USER_PRESENT)
                                    unlockReceiver =
                                        object : BroadcastReceiver() {
                                            override fun onReceive(
                                                context: Context,
                                                intent: Intent,
                                            ) {
                                                if (intent.action == Intent.ACTION_USER_PRESENT) {
                                                    runCatching { context.unregisterReceiver(this) }
                                                    unlockReceiver = null

                                                    if (NetworkTrust.shouldBlockTcp(context)) {
                                                        close(SecurityException("Wireless debugging suppressed on unlock: network is not trusted"))
                                                    } else {
                                                        af.shizuku.manager.utils.SettingsHelper
                                                            .putGlobalSafely(applicationContext, "adb_wifi_enabled", 1)
                                                    }
                                                }
                                            }
                                        }
                                    ContextCompat.registerReceiver(
                                        applicationContext,
                                        unlockReceiver,
                                        filter,
                                        ContextCompat.RECEIVER_NOT_EXPORTED,
                                    )
                                } else {
                                    awaitingAuth = true
                                }
                                timeoutJob?.cancel()
                                adbMdns.stop()
                            }

                            val observer =
                                object : ContentObserver(null) {
                                    override fun onChange(selfChange: Boolean) {
                                        when (Settings.Global.getInt(cr, "adb_wifi_enabled", 0)) {
                                            0 ->
                                                if (awaitingAuth) {
                                                    close(SecurityException("Network is not authorized for wireless debugging"))
                                                } else if (samsungResetCount < maxSamsungResets) {

                                                    samsungResetCount++
                                                    launch {
                                                        delay(300L * samsungResetCount)
                                                        af.shizuku.manager.utils.SettingsHelper
                                                            .putGlobalSafely(applicationContext, "adb_wifi_enabled", 1)
                                                    }
                                                } else {
                                                    handleAuth()
                                                }
                                            1 -> startDiscoveryWithTimeout()
                                        }
                                    }
                                }

                            af.shizuku.manager.utils.SettingsHelper
                                .putGlobalSafely(applicationContext, "adb_wifi_enabled", 1)
                            cr.registerContentObserver(Settings.Global.getUriFor("adb_wifi_enabled"), false, observer)
                            startDiscoveryWithTimeout()

                            awaitClose {
                                adbMdns.stop()
                                timeoutJob?.cancel()
                                cr.unregisterContentObserver(observer)

                                unlockReceiver?.let { runCatching { applicationContext.unregisterReceiver(it) } }
                            }
                        }.first()
                }

            timber.log.Timber
                .tag("AdbStartWorker")
                .i("doWork: resolved port %d, starting ADB client", port)
            AdbStarter.startAdb(applicationContext, port)
            Starter.waitForBinder()
            timber.log.Timber
                .tag("AdbStartWorker")
                .i("doWork: Shizuku service successfully started and binder ready on port %d", port)
            dismissNotifications(applicationContext)

            return Result.success()
        } catch (e: CancellationException) {

            val reason = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) stopReason else -1
            timber.log.Timber
                .tag("AdbStartWorker")
                .w("doWork: job cancelled (stopReason=%d)", reason)
            throw e
        } catch (e: AdbAuthPendingException) {

            timber.log.Timber
                .tag("AdbStartWorker")
                .i("doWork: stood down: %s", e.message)
            return Result.failure()
        } catch (e: LocalNetworkConsentNeededException) {

            timber.log.Timber
                .tag("AdbStartWorker")
                .w("doWork: waiting for the user to allow local network access")
            LocalNetworkConsent.reportPending(applicationContext)
            if (ShizukuStateMachine.get() == ShizukuStateMachine.State.STARTING) {
                ShizukuStateMachine.set(ShizukuStateMachine.State.STOPPED)
            }
            return Result.failure()
        } catch (e: AdbAuthTimeoutException) {

            timber.log.Timber
                .tag("AdbStartWorker")
                .w(e, "doWork: authorisation dialog not answered, not retrying")
            af.shizuku.manager.doctor.StartFailureLog
                .record(af.shizuku.manager.doctor.StartFailureLog.Kind.AUTH_TIMEOUT)
            if (ShizukuStateMachine.get() == ShizukuStateMachine.State.STARTING) {
                ShizukuStateMachine.set(ShizukuStateMachine.State.STOPPED)
            }

            return Result.failure()
        } catch (e: Exception) {
            val ignored =
                listOf(
                    EOFException::class,
                    SecurityException::class,
                    TimeoutException::class,
                    java.net.ConnectException::class,
                    java.net.SocketException::class,
                    java.net.SocketTimeoutException::class,
                )

            val transient = ignored.any { it.isInstance(e) }

            when {
                e is TimeoutException && e.message?.contains("mDNS") == true ->
                    af.shizuku.manager.doctor.StartFailureLog
                        .record(af.shizuku.manager.doctor.StartFailureLog.Kind.MDNS_TIMEOUT)
                af.shizuku.manager.doctor.StartFailureLog
                    .isAdbKeyFailure(e) ->
                    af.shizuku.manager.doctor.StartFailureLog
                        .record(af.shizuku.manager.doctor.StartFailureLog.Kind.ADB_KEY)
            }
            timber.log.Timber
                .tag("AdbStartWorker")
                .log(if (transient) android.util.Log.WARN else android.util.Log.ERROR, e, "doWork: failed on runAttempt %d: %s", runAttemptCount, e.message)

            if (ignored.none { it.isInstance(e) } || runAttemptCount >= 5) {
                if (e !is SecurityException && e !is TimeoutException) {
                    showErrorNotification(applicationContext, e)
                }
            }

            if (ShizukuStateMachine.get() == ShizukuStateMachine.State.STARTING) {
                ShizukuStateMachine.set(ShizukuStateMachine.State.STOPPED)
            }
            if (ShizukuStateMachine.update() == ShizukuStateMachine.State.RUNNING) {

                return Result.success()
            } else {

                if (e is TimeoutException && runAttemptCount >= 2) {
                    showMdnsBlockedSuggestion(applicationContext)
                }
                return Result.retry()
            }
        }
    }

    private fun Throwable.toUserMessage(context: Context): String =
        when {
            this is java.net.ConnectException || this is java.net.SocketTimeoutException ->
                context.getString(R.string.wadb_error_cannot_connect)
            this is java.util.concurrent.TimeoutException ->
                context.getString(R.string.wadb_error_discovery_timeout)
            this is javax.net.ssl.SSLException ->
                context.getString(R.string.wadb_error_ssl_mismatch)
            this is SecurityException ->
                context.getString(R.string.wadb_error_not_authorized)
            else -> context.getString(R.string.wadb_error_generic_short)
        }

    private fun showMdnsBlockedSuggestion(context: Context) {
        if (ShizukuSettings.getTcpMode() || ShizukuStateMachine.isRunning()) return
        val enableTcp =
            PendingIntent.getBroadcast(
                context,
                20,
                Intent(context, af.shizuku.manager.receiver.TcpGuardReceiver::class.java)
                    .setAction(af.shizuku.manager.receiver.TcpGuardReceiver.ACTION_ENABLE_TCP_MODE),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        ShizukuIssues.report(
            context,
            ShizukuIssues.Issue(
                ShizukuIssues.KEY_PORT_DISCOVERY,
                ShizukuIssues.Severity.URGENT,
                context.getString(R.string.wadb_mdns_blocked_title),
                context.getString(R.string.wadb_mdns_blocked_text),
                listOf(ShizukuIssues.Action(context.getString(R.string.issue_turn_on_tcp_mode), enableTcp)),
            ),
        )
    }

    private fun showErrorNotification(
        context: Context,
        e: Exception,
    ) {
        val shortMsg = e.toUserMessage(context)
        val bugReport =
            PendingIntent.getActivity(
                context,
                0,
                Intent(context, BugReportDialogActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        ShizukuIssues.report(
            context,

            ShizukuIssues.Issue(
                ShizukuIssues.KEY_START_FAILED,
                ShizukuIssues.Severity.URGENT,
                context.getString(R.string.issue_start_failed_title),
                e.message?.take(120)?.let { "$shortMsg\n\n$it" } ?: shortMsg,
                listOf(ShizukuIssues.retryAction(context), ShizukuIssues.openDoctorAction(context)),
                bugReport,
            ),
        )
    }

    companion object {

        fun enqueue(
            context: Context,
            explicit: Boolean = false,
        ) {

            if (AdbAuthWait.isWaiting()) {
                timber.log.Timber
                    .tag("AdbStartWorker")
                    .i("enqueue skipped: waiting for the adbd authorisation dialog")
                return
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                val um = context.getSystemService(android.os.UserManager::class.java)
                if (um != null && !um.isUserUnlocked) return
            }

            val waitsForWifi = EnvironmentUtils.isWifiRequired() && !ShizukuSettings.isForceStartWadbEnabled()
            val cb = Constraints.Builder()
            if (waitsForWifi) {
                cb.setRequiredNetworkType(NetworkType.CONNECTED)
            }
            val request =
                OneTimeWorkRequestBuilder<AdbStartWorker>()
                    .setConstraints(cb.build())
                    .setInputData(workDataOf(KEY_EXPLICIT to explicit, KEY_REQUESTED_AT to AdbAuthWait.clockMs()))
                    .build()
            ShizukuReceiverStarter.enqueueStart(context, request, explicit)
        }

        fun cancel(
            context: Context,
            then: (() -> Unit)? = null,
        ) = ShizukuReceiverStarter.cancelStarts(context, then)

        @JvmStatic
        fun dismissNotifications(context: Context) {
            ShizukuIssues.clearStartProblems(context)
            try {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                nm.cancel(NOTIFICATION_ID)
                nm.cancel(NOTIFICATION_ID_MDNS_BLOCKED)
            } catch (_: Exception) {
            }
        }

        const val UNIQUE_WORK_NAME = "adb_start_worker"

        internal const val KEY_STEP = "step"

        private const val KEY_EXPLICIT = "explicit"
        private const val KEY_REQUESTED_AT = "requested_at"
        const val CHANNEL_ID = "AdbStartWorker"
        const val NOTIFICATION_ID = 1448
        const val NOTIFICATION_ID_MDNS_BLOCKED = 1449
    }
}
