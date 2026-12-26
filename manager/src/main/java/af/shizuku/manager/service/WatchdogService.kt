package af.shizuku.manager.service

import af.shizuku.manager.MainActivity
import af.shizuku.manager.R
import af.shizuku.manager.ShizukuSettings
import af.shizuku.manager.database.ActivityLogManager
import af.shizuku.manager.receiver.ShizukuReceiverStarter
import af.shizuku.manager.utils.LiveActivityNotificationManager
import af.shizuku.manager.utils.SettingsHelper
import af.shizuku.manager.utils.ShizukuIssues
import af.shizuku.manager.utils.ShizukuStateMachine
import af.shizuku.manager.utils.StockShizukuCompat
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import timber.log.Timber
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean

class WatchdogService : Service() {
    private var lastRestartMs = 0L
    private var consecutiveCrashes = 0
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var job: Job? = null
    private var pendingRecoveryJob: Job? = null
    private var stabilityJob: Job? = null
    private var cooldownRetryJob: Job? = null
    private var graceRestartJob: Job? = null
    private var wakeLock: android.os.PowerManager.WakeLock? = null

    private fun acquireTemporaryWakeLock(durationMs: Long = 10_000L) {
        try {
            if (wakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
                wakeLock = pm?.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "ShizukuPlus:WatchdogRecovery")
                wakeLock?.setReferenceCounted(false)
            }
            wakeLock?.acquire(durationMs)
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Failed to acquire temporary wake lock")
        }
    }

    private val powerReceiver =
        object : android.content.BroadcastReceiver() {
            override fun onReceive(
                context: Context,
                intent: Intent?,
            ) {
                when (intent?.action) {
                    Intent.ACTION_POWER_DISCONNECTED -> {
                        Timber.tag(TAG).i("Power disconnected (USB unplugged)")
                        acquireTemporaryWakeLock(5_000L)
                        scope.launch(Dispatchers.IO) {
                            if (ShizukuSettings.getTcpMode() || ShizukuSettings.isOnDeviceAdbTcpEnabled()) {
                                val port = if (ShizukuSettings.getTcpMode()) ShizukuSettings.getTcpPort().takeIf { it in 1..65535 } ?: 5555 else 5555
                                if (ShizukuStateMachine.isRunning() &&
                                    af.shizuku.manager.adb.AdbPortProber
                                        .isPortOpen(port, 300)
                                ) {
                                    Timber.tag(TAG).d("TCP port $port already listening and Shizuku is running; keeping session intact")
                                } else {
                                    AdbProxyService.enableAdbTcp(port)
                                }
                            }
                            ShizukuStateMachine.update()
                        }
                    }
                    android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> {
                        Timber.tag(TAG).i("Power save mode changed")
                        val pm = context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
                        if (pm?.isPowerSaveMode == true) {
                            scope.launch(Dispatchers.IO) {
                                af.shizuku.manager.utils.DeviceOptimizer
                                    .applyFixes(context)
                            }
                        }
                    }
                }
            }
        }

    private var intentionalStop = false

    private fun startForegroundSafely(): Boolean =
        try {
            val notif = buildNotification(this, currentLiveStatus)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID_WATCHDOG,
                    notif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
                )
            } else {
                startForeground(
                    NOTIFICATION_ID_WATCHDOG,
                    notif,
                )
            }
            true
        } catch (e: Throwable) {
            Timber.tag(TAG).w(e, "startForeground refused; stopping watchdog service")
            false
        }

    override fun onCreate() {
        super.onCreate()
        setRunning(true)

        try {
            stopService(Intent(this, ShizukuLiveService::class.java))
            LiveActivityNotificationManager.dismiss(this)
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Failed to stop legacy live service on watchdog start")
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                nm?.createNotificationChannel(
                    NotificationChannel(WATCHDOG_CHANNEL_ID, "Watchdog", NotificationManager.IMPORTANCE_LOW),
                )
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "Failed to create watchdog notification channel")
            }
        }

        if (!startForegroundSafely()) {
            setRunning(false)
            stopSelf()
            return
        }

        ShizukuIssues.render(applicationContext)

        val powerFilter =
            android.content.IntentFilter().apply {
                addAction(Intent.ACTION_POWER_DISCONNECTED)
                addAction(android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(powerReceiver, powerFilter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(powerReceiver, powerFilter)
        }

        job =
            scope.launch {
                ShizukuStateMachine.asFlow().collectLatest { state ->

                    refreshNotification(applicationContext)
                    if (state == ShizukuStateMachine.State.CRASHED) {
                        acquireTemporaryWakeLock(15_000L)

                        if (ShizukuIssues.droppedWithNetwork(applicationContext)) {
                            Timber.tag(TAG).d("Watchdog: server dropped because Wi-Fi/network is disconnected; suppressing crash alert")
                            stabilityJob?.cancel()
                            pendingRecoveryJob?.cancel()
                            return@collectLatest
                        }

                        if (af.shizuku.manager.utils.UserStopFlag
                                .isSet()
                        ) {
                            stabilityJob?.cancel()
                            pendingRecoveryJob?.cancel()
                            graceRestartJob?.cancel()
                            cooldownRetryJob?.cancel()
                            return@collectLatest
                        }

                        if (!ShizukuSettings.isWatchdogAutoRestartEnabled()) {
                            stabilityJob?.cancel()
                            pendingRecoveryJob?.cancel()
                            graceRestartJob?.cancel()
                            cooldownRetryJob?.cancel()
                            return@collectLatest
                        }

                        stabilityJob?.cancel()

                        pendingRecoveryJob?.cancel()
                        graceRestartJob?.cancel()
                        val now = System.currentTimeMillis()
                        val cooldown = backoffMs(consecutiveCrashes)
                        if (now - lastRestartMs > cooldown) {
                            val wasFirstRestart = (consecutiveCrashes == 0)
                            consecutiveCrashes++
                            lastRestartMs = now
                            if (!wasFirstRestart) {
                                reportCrash(stopped = false)
                            }

                            if (consecutiveCrashes >= 2) {
                                af.shizuku.manager.utils.BackgroundNudge
                                    .maybePost(applicationContext)
                            }
                            ActivityLogManager.log("Shizuku", applicationContext.packageName, "Watchdog: restarting after crash #$consecutiveCrashes")
                            verifyRestart(consecutiveCrashes)

                            graceRestartJob?.cancel()
                            graceRestartJob =
                                scope.launch {
                                    delay(RESTART_GRACE_MS)
                                    if (!af.shizuku.manager.utils.UserStopFlag
                                            .isSet() &&
                                        ShizukuSettings.isWatchdogAutoRestartEnabled() &&
                                        ShizukuStateMachine.update() != ShizukuStateMachine.State.RUNNING
                                    ) {
                                        ShizukuReceiverStarter.start(applicationContext)
                                    } else {
                                        Timber.tag(TAG).d("Watchdog: server running or restart suppressed; restart skipped")
                                    }
                                }
                            Timber.tag(TAG).d("Watchdog: restart #$consecutiveCrashes (cooldown was ${cooldown}ms)")
                        } else {
                            Timber.tag(TAG).d("Watchdog: restart suppressed (cooldown active, ${now - lastRestartMs}ms / ${cooldown}ms)")

                            reportCrash(stopped = true)
                            cooldownRetryJob?.cancel()
                            cooldownRetryJob =
                                scope.launch {
                                    delay(cooldown - (now - lastRestartMs) + RESTART_GRACE_MS)
                                    if (ShizukuStateMachine.update() != ShizukuStateMachine.State.RUNNING &&
                                        !af.shizuku.manager.utils.UserStopFlag
                                            .isSet() &&
                                        ShizukuSettings.isWatchdogAutoRestartEnabled()
                                    ) {
                                        lastRestartMs = System.currentTimeMillis()
                                        consecutiveCrashes++
                                        ShizukuReceiverStarter.start(applicationContext)
                                        verifyRestart(consecutiveCrashes)
                                    }
                                }
                        }
                    } else if (state == ShizukuStateMachine.State.RUNNING) {

                        stabilityJob?.cancel()
                        stabilityJob =
                            scope.launch {
                                delay(STABILITY_WINDOW_MS)
                                consecutiveCrashes = 0

                                ShizukuIssues.clear(applicationContext, KEY_CRASHED)
                            }
                        dismissCrashNotification(applicationContext)
                    }
                }
            }
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        if (!startForegroundSafely()) {
            setRunning(false)
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_STOP_SERVICE) {
            intentionalStop = true
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(powerReceiver)
        } catch (_: Exception) {
        }
        wakeLock?.let {
            if (it.isHeld) it.release()
        }
        wakeLock = null

        stabilityJob?.cancel()
        cooldownRetryJob?.cancel()
        pendingRecoveryJob?.cancel()
        job?.cancel()
        scope.cancel()
        setRunning(false)
        currentLiveStatus = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.cancel(NOTIFICATION_ID_WATCHDOG)

        ShizukuIssues.render(applicationContext)

        if (intentionalStop) {
            ShizukuSettings.setWatchdog(applicationContext, false)
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun buildNotification(): Notification = buildNotification(this, currentLiveStatus)

    private fun verifyRestart(restartNo: Int) {
        pendingRecoveryJob?.cancel()
        pendingRecoveryJob =
            scope.launch {
                for (attempt in 0..1) {
                    val cameBack =
                        withTimeoutOrNull(RECOVERY_WAIT_MS) {
                            if (ShizukuStateMachine.get() != ShizukuStateMachine.State.RUNNING) {
                                ShizukuStateMachine.asFlow().first { it == ShizukuStateMachine.State.RUNNING }
                            }
                            true
                        } ?: false

                    if (cameBack || ShizukuStateMachine.update() == ShizukuStateMachine.State.RUNNING) {

                        val how = if (attempt == 0) "restart" else "a second try at restart"
                        ActivityLogManager.log("Shizuku", applicationContext.packageName, "Watchdog: the server came back after $how #$restartNo")
                        return@launch
                    }

                    if (af.shizuku.manager.utils.UserStopFlag
                            .isSet()
                    ) {
                        return@launch
                    }
                    if (attempt == 1 || !ShizukuSettings.isWatchdogAutoRestartEnabled()) break
                    ActivityLogManager.log("Shizuku", applicationContext.packageName, "Watchdog: restart #$restartNo never came back, trying once more")
                    lastRestartMs = System.currentTimeMillis()
                    ShizukuReceiverStarter.start(applicationContext)
                }
                reportCrash(stopped = true)
            }
    }

    private fun likelyCause(): String? {
        val ctx = applicationContext
        val power = ctx.getSystemService(POWER_SERVICE) as? android.os.PowerManager
        return when {
            power?.isPowerSaveMode == true -> getString(R.string.watchdog_cause_battery_saver)
            !SettingsHelper.isIgnoringBatteryOptimizations(ctx) -> getString(R.string.watchdog_cause_battery_optimization)
            else -> null
        }
    }

    private fun reportCrash(stopped: Boolean) {
        val ctx = applicationContext
        val actions = mutableListOf(ShizukuIssues.retryAction(ctx))
        if (consecutiveCrashes >= 3 &&
            ShizukuSettings.isCompanionFallbackEnabled() &&
            StockShizukuCompat.isInstalled(ctx)
        ) {
            ctx.packageManager
                .getLaunchIntentForPackage(StockShizukuCompat.PACKAGE)
                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ?.let {
                    val pi = PendingIntent.getActivity(this, 3, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                    actions += ShizukuIssues.Action(getString(R.string.watchdog_open_stock_shizuku), pi)
                }
        }

        actions += ShizukuIssues.openDoctorAction(ctx)
        val learnMore =
            PendingIntent.getActivity(
                this,
                10,
                Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Hiaashuu/Shizukaa/wiki/ShizukuPlus-Knowledgebase#shizuku-keeps-stopping-randomly"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        val cause = likelyCause()
        if (cause != null) ActivityLogManager.log("Shizuku", ctx.packageName, "Watchdog: possible cause - $cause")
        ShizukuIssues.report(
            ctx,
            if (stopped) {
                ShizukuIssues.stoppedIssue(ctx, actions, learnMore)
            } else {
                ShizukuIssues.Issue(
                    KEY_CRASHED,
                    ShizukuIssues.Severity.PROBLEM,
                    getString(R.string.watchdog_shizuku_crashed_title),
                    getString(R.string.watchdog_shizuku_crashed_text) + (cause?.let { " " + getString(R.string.watchdog_possible_cause, it) } ?: ""),
                    actions,
                    learnMore,
                    helpCheckId = "watchdog_crash",
                )
            },
        )
    }

    companion object {
        private const val TAG = "ShizukuWatchdog"
        private const val NOTIFICATION_ID_WATCHDOG = 1001
        const val NOTIFICATION_ID_CRASH = 1002
        private const val ACTION_STOP_SERVICE = "action.stop_service"
        const val WATCHDOG_CHANNEL_ID = "shizuku_watchdog"
        private const val KEY_CRASHED = "crashed"

        const val RECOVERY_WAIT_MS = 60_000L
        private const val RESTART_GRACE_MS = 1_500L

        const val STABILITY_WINDOW_MS = 60_000L

        private const val BASE_COOLDOWN_MS = 5_000L
        private const val MAX_COOLDOWN_MS = 300_000L

        @JvmStatic
        fun dismissCrashNotification(context: Context) {
            try {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                nm.cancel(NOTIFICATION_ID_CRASH)
            } catch (_: Exception) {
            }
        }

        private val isRunning = AtomicBoolean(false)
        private val runningListeners = CopyOnWriteArrayList<(Boolean) -> Unit>()

        @Volatile private var currentLiveStatus: String? = null

        fun backoffMs(crashes: Int): Long =
            minOf(BASE_COOLDOWN_MS * (1L shl crashes.coerceAtMost(10)), MAX_COOLDOWN_MS)

        @JvmStatic
        fun addRunningListener(listener: (Boolean) -> Unit) {
            runningListeners.add(listener)
        }

        @JvmStatic
        fun removeRunningListener(listener: (Boolean) -> Unit) {
            runningListeners.remove(listener)
        }

        private fun setRunning(running: Boolean) {
            if (isRunning.getAndSet(running) != running) {
                if (Looper.myLooper() == Looper.getMainLooper()) {
                    runningListeners.forEach { it(running) }
                } else {
                    Handler(Looper.getMainLooper()).post {
                        runningListeners.forEach { it(running) }
                    }
                }
            }
        }

        @JvmStatic
        fun updateLiveStatus(
            context: Context,
            status: String?,
        ) {
            currentLiveStatus = status
            refreshNotification(context)
        }

        @JvmStatic
        fun refreshNotification(context: Context) {
            if (!isRunning()) return
            runCatching {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                nm?.notify(NOTIFICATION_ID_WATCHDOG, buildNotification(context))
            }.onFailure { Timber.tag(TAG).w(it, "could not refresh the watchdog notification") }
        }

        @JvmStatic
        fun buildNotification(
            context: Context,
            status: String? = currentLiveStatus,
        ): Notification {
            val launchIntent =
                Intent(context, MainActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP,
                    )
                }
            val launchPendingIntent =
                PendingIntent.getActivity(
                    context,
                    0,
                    launchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )

            val stopIntent =
                Intent(context, WatchdogService::class.java).apply {
                    action = ACTION_STOP_SERVICE
                }
            val stopPendingIntent =
                PendingIntent.getService(
                    context,
                    1,
                    stopIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )

            val issue = ShizukuIssues.top()
            val title =
                issue?.title ?: context.getString(
                    if (ShizukuStateMachine.isRunning()) R.string.watchdog_status_running else R.string.watchdog_status_stopped,
                )
            val text = issue?.text ?: status
            val builder =
                NotificationCompat
                    .Builder(context, WATCHDOG_CHANNEL_ID)
                    .setContentTitle(title)
                    .setSmallIcon(R.drawable.ic_notification_icon)

                    .setContentIntent(launchPendingIntent)
                    .setOnlyAlertOnce(true)
                    .setOngoing(true)
            issue?.actions?.take(2)?.forEach { builder.addAction(0, it.label, it.intent) }
            builder.addAction(0, context.getString(R.string.watchdog_turn_off), stopPendingIntent)
            if (!text.isNullOrEmpty()) {
                builder.setContentText(text)
                if (issue != null) builder.setStyle(NotificationCompat.BigTextStyle().bigText(text))
            }
            return builder.build()
        }

        @JvmStatic
        fun start(context: Context) {
            try {
                val intent = Intent(context, WatchdogService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Exception) {
                Timber.tag("ShizukuApplication").w(e, "Failed to start WatchdogService: ${e.message}")
            }
        }

        @JvmStatic
        fun stop(context: Context) {
            context.stopService(Intent(context, WatchdogService::class.java))
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(NOTIFICATION_ID_WATCHDOG)
        }

        @JvmStatic
        fun isRunning(): Boolean = isRunning.get()

        fun isRestarting(): Boolean = isRunning() && ShizukuSettings.isWatchdogAutoRestartEnabled()
    }
}
