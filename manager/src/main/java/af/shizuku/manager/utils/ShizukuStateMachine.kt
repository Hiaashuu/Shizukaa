package af.shizuku.manager.utils

import af.shizuku.manager.BuildConfig
import af.shizuku.manager.ShizukuApplication
import af.shizuku.manager.ShizukuSettings
import af.shizuku.manager.database.ActivityLogManager
import android.Manifest.permission.WRITE_SECURE_SETTINGS
import android.content.pm.PackageManager
import android.provider.Settings
import io.sentry.Breadcrumb
import io.sentry.Sentry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import timber.log.Timber
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

object ShizukuStateMachine {
    enum class State { STARTING, RUNNING, STOPPING, STOPPED, CRASHED }

    private var state = AtomicReference<State>(loadPersistedSettledState())
    private val listeners = CopyOnWriteArrayList<(State) -> Unit>()

    private val delivery =
        StateDelivery(listeners, { state.get() }) { e, s ->
            Timber.tag("ShizukuStateMachine").e(e, "State listener failed on %s", s)
        }

    private val startingTimestamp =
        java.util.concurrent.atomic
            .AtomicLong(0L)
    private const val STARTING_TIMEOUT_MS = 90_000L
    private val stoppingTimestamp =
        java.util.concurrent.atomic
            .AtomicLong(0L)

    private const val STOPPING_TIMEOUT_MS = 15_000L
    private const val COLD_START_GRACE_MS = 2_500L

    @Volatile
    private var processStartElapsedMs = android.os.SystemClock.elapsedRealtime()
    private val binderReceivedThisProcess = AtomicBoolean(false)
    private val coldStartRecheckScheduled = AtomicBoolean(false)

    private val exemptionCheckRunning = AtomicBoolean(false)

    @Volatile
    @androidx.annotation.VisibleForTesting
    var postRunningLatchForTesting: CountDownLatch? = null

    internal fun resetForTesting() {
        state.set(loadPersistedSettledState())
        startingTimestamp.set(0L)
        processStartElapsedMs = -COLD_START_GRACE_MS * 2
        binderReceivedThisProcess.set(false)
        coldStartRecheckScheduled.set(false)
        postRunningLatchForTesting = null
        exemptionCheckRunning.set(false)
        BatteryOptimizationGuard.resetForTesting()
        VendorBatteryRestrictions.resetForTesting()
    }

    private fun loadPersistedSettledState(): State =
        try {
            when (ShizukuSettings.getLastSettledState()) {
                State.RUNNING.name -> State.RUNNING
                State.CRASHED.name -> State.CRASHED
                else -> State.STOPPED
            }
        } catch (_: Exception) {
            State.STOPPED
        }

    init {
        Shizuku.addBinderReceivedListenerSticky(
            Shizuku.OnBinderReceivedListener {
                Sentry.addBreadcrumb(
                    Breadcrumb("Binder received - service is now RUNNING").apply {
                        category = "shizuku.service"
                    },
                )
                binderReceivedThisProcess.set(true)
                serverRejectsManager = false
                set(State.RUNNING)

                af.shizuku.manager.ShizukuSettings
                    .syncAllPlusFeaturesToServer()

                runCatching { ShizukuApplication.appContext }.getOrNull()?.let { ctx ->
                    Thread {
                        af.shizuku.manager.admin.OwnerActivation
                            .recoverStuckSetup(ctx)
                    }.start()
                }
            },
        )
        Shizuku.addBinderDeadListener(
            Shizuku.OnBinderDeadListener {
                Sentry.addBreadcrumb(
                    Breadcrumb("Binder dead - service connection lost").apply {
                        category = "shizuku.service"
                        level = io.sentry.SentryLevel.WARNING
                    },
                )
                setDead()
            },
        )
    }

    fun get(): State = state.get()

    private fun transition(transform: (State) -> State) {
        transitionAndGet(transform)
    }

    private fun transitionAndGet(transform: (State) -> State): State {

        var computed: State? = null
        val oldState = state.getAndUpdate { current -> transform(current).also { computed = it } }
        val newState = computed ?: error("getAndUpdate lambda must always execute synchronously")
        if (oldState != newState) {
            if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
                deliver(newState)
            } else {
                android.os.Handler(android.os.Looper.getMainLooper()).post { deliver(newState) }
            }
            Timber.tag("ShizukuStateMachine").d(newState.toString())
            logConnectionTransition(oldState, newState)

            if (newState == State.STOPPING) stoppingTimestamp.set(System.currentTimeMillis())

            if (newState == State.RUNNING) {
                runCatching { UserStopFlag.clear() }
                runCatching {
                    af.shizuku.manager.doctor.StartFailureLog
                        .clear()
                }
            }
            if (newState == State.STARTING) {
                startingTimestamp.set(System.currentTimeMillis())
                try {
                    ShizukuSettings.setServerStartedBuild(BuildConfig.VERSION_CODE)
                } catch (e: Exception) {
                    Timber.tag("ShizukuStateMachine").w(e, "Failed to record server start build")
                }
            }

            if (newState == State.RUNNING || newState == State.STOPPED || newState == State.CRASHED) {
                try {
                    val context = ShizukuApplication.appContext
                    af.shizuku.manager.automation.AutomationEngine.dispatchEvent(
                        af.shizuku.manager.automation
                            .ShizukuStateEvent(newState == State.RUNNING),
                        context,
                    )
                } catch (e: Exception) {
                    Timber.tag("ShizukuStateMachine").w(e, "Failed to dispatch automation event")
                }

                if (newState == State.RUNNING) {
                    applyWatchdogDefault()
                    try {
                        val context = ShizukuApplication.appContext
                        af.shizuku.manager.service.WatchdogService
                            .dismissCrashNotification(context)
                        af.shizuku.manager.worker.AdbStartWorker
                            .dismissNotifications(context)
                        ShizukuIssues.clearStartProblems(context)
                        val nm = context.getSystemService(android.app.NotificationManager::class.java)
                        nm?.cancel(af.shizuku.manager.receiver.ShizukuReceiverStarter.NOTIFICATION_ID)
                        nm?.cancel(af.shizuku.manager.receiver.ShizukuReceiverStarter.FOREGROUND_NOTIFICATION_ID)
                        nm?.cancel(BackgroundNudge.NOTIFICATION_ID)
                        nm?.cancel(af.shizuku.manager.adb.AdbPairingService.NOTIFICATION_ID)
                    } catch (e: Exception) {
                        Timber.tag("ShizukuStateMachine").w(e, "Failed to cancel lingering notifications on RUNNING")
                    }
                    try {
                        val context = ShizukuApplication.appContext
                        CoroutineScope(Dispatchers.IO).launch {
                            try {
                                try {
                                    if (ShizukuSettings.isDeviceHardeningEnabled()) {
                                        DeviceOptimizer.applyFixes(context)
                                    }
                                    SettingsHelper.autoGrantPrivileges(context)
                                    val trigger =
                                        if (oldState == State.CRASHED ||
                                            af.shizuku.manager.service.WatchdogService
                                                .isRunning()
                                        ) {
                                            "Watchdog / service start"
                                        } else {
                                            "service start"
                                        }
                                    af.shizuku.manager.database.ScriptSnippetManager
                                        .runAutoRunSnippets(trigger)
                                } catch (e: Exception) {
                                    Timber.tag("ShizukuStateMachine").e(e, "Failed to apply optimizations and privileges on RUNNING")
                                }
                                if (ShizukuSettings.isWatchdogExemptionPending() && exemptionCheckRunning.compareAndSet(false, true)) {
                                    try {
                                        if (!ShizukuSettings.getWatchdog()) {

                                            ShizukuSettings.clearWatchdogExemptionPending()
                                        } else {

                                            val settled =
                                                withContext(Dispatchers.Main) {
                                                    BatteryOptimizationGuard.ensureExemption(context)
                                                }
                                            if (settled) ShizukuSettings.clearWatchdogExemptionPending()
                                        }
                                    } catch (e: Exception) {
                                        Timber.tag("ShizukuStateMachine").e(e, "Failed to check the battery exemption for the new-install Watchdog")
                                    } finally {
                                        exemptionCheckRunning.set(false)
                                    }
                                }
                                if (ShizukuSettings.getWatchdog()) {
                                    try {

                                        VendorBatteryRestrictions.check(context)
                                    } catch (e: Exception) {
                                        Timber.tag("ShizukuStateMachine").e(e, "Failed to check vendor battery restrictions")
                                    }
                                }
                            } catch (e: Exception) {
                                Timber.tag("ShizukuStateMachine").e(e, "Failed to run the post-RUNNING work")
                            } finally {
                                postRunningLatchForTesting?.countDown()
                            }
                        }
                    } catch (e: Exception) {
                        Timber.tag("ShizukuStateMachine").w(e, "Failed to apply optimizations and privileges on RUNNING")
                    }
                }

                if (newState == State.CRASHED && oldState == State.RUNNING) {
                    runCatching { ShizukuIssues.onServerLost(ShizukuApplication.appContext) }
                }

                if ((newState == State.STOPPED || newState == State.CRASHED) && (oldState == State.RUNNING || oldState == State.STARTING)) {
                    try {
                        val context = ShizukuApplication.appContext
                        af.shizuku.manager.doctor.ServiceDoctor
                            .triggerAdaptiveAutoHealAsync(context)
                    } catch (e: Exception) {
                        Timber.tag("ShizukuStateMachine").w(e, "Failed to trigger adaptive auto-heal")
                    }
                }

                val shouldAutoClose =
                    ShizukuSettings.isAutoCloseTcpPortEnabled() &&
                        (
                            newState == State.STOPPED ||
                                (newState == State.CRASHED && !ShizukuSettings.isWatchdogAutoRestartEnabled())
                        )
                if (shouldAutoClose) {
                    try {
                        val context = ShizukuApplication.appContext
                        if (context.checkSelfPermission(WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED) {

                            CoroutineScope(Dispatchers.IO).launch {
                                try {
                                    SettingsHelper.putGlobalSafely(context, "adb_wifi_enabled", 0)
                                    Timber.tag("ShizukuStateMachine").i("auto-closed TCP port (disabled wireless debugging)")
                                } catch (e: Exception) {
                                    Timber.tag("ShizukuStateMachine").w(e, "Failed to auto-close TCP port")
                                }
                            }
                        }
                    } catch (e: Exception) {
                        Timber.tag("ShizukuStateMachine").w(e, "Failed to initiate TCP auto-close on $newState")
                    }
                }

                try {
                    ShizukuSettings.setLastSettledState(newState.name)
                } catch (e: Exception) {
                    Timber.tag("ShizukuStateMachine").w(e, "Failed to persist settled state")
                }
            }

            try {
                val context = ShizukuApplication.appContext
                val intent =
                    android.content.Intent("af.shizuku.manager.action.STATE_CHANGED").apply {
                        setPackage(context.packageName)
                    }
                context.sendBroadcast(intent)
            } catch (_: UninitializedPropertyAccessException) {
                Timber.tag("ShizukuStateMachine").w("Skipping broadcast: appContext not initialized yet")
            }
        }
        return newState
    }

    fun set(newState: State) = transition { newState }

    fun setDead() =
        transition {
            when (it) {
                State.RUNNING -> State.CRASHED
                State.STOPPING -> {
                    try {
                        val context = ShizukuApplication.appContext
                        val permissionGranted = context.checkSelfPermission(WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED
                        val shouldDisableUsbDebugging = permissionGranted && ShizukuSettings.getAutoDisableUsbDebugging()
                        if (shouldDisableUsbDebugging) {
                            SettingsHelper.putGlobalSafely(context, Settings.Global.ADB_ENABLED, 0)
                        }
                    } catch (_: UninitializedPropertyAccessException) {
                        Timber.tag("ShizukuStateMachine").w("Skipping USB debugging disable: appContext not initialized yet")
                    } catch (e: Exception) {
                        Timber.tag("ShizukuStateMachine").w(e, "Failed to disable USB debugging")
                    }
                    State.STOPPED
                }
                else -> it
            }
        }

    fun update(): State {
        val span = Sentry.getSpan()?.startChild("ipc.shizuku", "pingBinder")
        val isAlive =
            try {
                Shizuku.pingBinder()
            } catch (_: Exception) {
                false
            } finally {
                span?.finish()
            }

        val verifiedAlive =
            !isAlive &&
                get() == State.RUNNING &&
                try {
                    Shizuku.pingBinder()
                } catch (_: Exception) {
                    false
                }
        val sinceProcessStart = android.os.SystemClock.elapsedRealtime() - processStartElapsedMs
        val inColdStartGrace = !binderReceivedThisProcess.get() && sinceProcessStart in 0L until COLD_START_GRACE_MS
        var needsColdStartRecheck = false

        val result =
            transitionAndGet { current ->
                needsColdStartRecheck = false
                when {

                    isAlive && current == State.STOPPING -> State.STOPPING
                    isAlive -> State.RUNNING
                    current == State.STARTING -> {

                        val elapsed = System.currentTimeMillis() - startingTimestamp.get()

                        if (elapsed > STARTING_TIMEOUT_MS &&
                            !af.shizuku.manager.adb.AdbAuthWait
                                .isWaiting()
                        ) {
                            State.STOPPED
                        } else {
                            State.STARTING
                        }
                    }
                    current == State.STOPPING -> {
                        val elapsed = System.currentTimeMillis() - stoppingTimestamp.get()
                        if (elapsed > STOPPING_TIMEOUT_MS) State.STOPPED else State.STOPPING
                    }
                    current == State.CRASHED -> State.CRASHED

                    current == State.RUNNING ->
                        when {
                            verifiedAlive -> State.RUNNING
                            inColdStartGrace -> {
                                needsColdStartRecheck = true
                                State.RUNNING
                            }
                            else -> State.CRASHED
                        }
                    else -> State.STOPPED
                }
            }
        if (verifiedAlive) binderReceivedThisProcess.set(true)
        if (needsColdStartRecheck) scheduleColdStartRecheck(COLD_START_GRACE_MS - sinceProcessStart + 50L)
        return result
    }

    private fun scheduleColdStartRecheck(delayMs: Long) {
        if (coldStartRecheckScheduled.compareAndSet(false, true)) {
            runCatching {
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                    coldStartRecheckScheduled.set(false)
                    update()
                }, delayMs)
            }.onFailure {
                coldStartRecheckScheduled.set(false)
            }
        }
    }

    private val lastDropAtMs =
        java.util.concurrent.atomic
            .AtomicLong(0L)

    private fun logConnectionTransition(
        old: State,
        new: State,
    ) {
        val message =
            when {
                old == State.RUNNING && new == State.CRASHED -> {
                    lastDropAtMs.set(System.currentTimeMillis())
                    DeactivationAdvisor.recordUnexpectedDrop()
                    "Connection: Shizuku service dropped unexpectedly (process or binder died)"
                }
                old == State.RUNNING && new == State.STOPPING -> {
                    lastDropAtMs.set(System.currentTimeMillis())
                    if (!UserStopFlag.isSet()) DeactivationAdvisor.recordUnexpectedDrop()
                    if (UserStopFlag.isSet()) "Connection: Shizuku service stopped by you" else "Connection: Shizuku service stopping"
                }
                old == State.RUNNING && new == State.STOPPED -> {
                    lastDropAtMs.set(System.currentTimeMillis())
                    if (!UserStopFlag.isSet()) DeactivationAdvisor.recordUnexpectedDrop()
                    "Connection: Shizuku service stopped"
                }
                old == State.STARTING && (new == State.STOPPED || new == State.CRASHED) ->
                    "Connection: start did not complete (${new.name.lowercase()})"
                new == State.RUNNING && lastDropAtMs.get() > 0L -> {
                    val seconds = (System.currentTimeMillis() - lastDropAtMs.getAndSet(0L)) / 1000
                    "Connection: restored after ${seconds}s"
                }
                else -> null
            } ?: return
        runCatching {
            af.shizuku.manager.database.ActivityLogManager
                .log("Shizuku", ShizukuApplication.appContext.packageName, message)
        }
    }

    fun isRunning(): Boolean = get() == State.RUNNING

    @Volatile
    var serverRejectsManager = false
        set(value) {
            val raised = value && !field
            field = value
            if (raised) android.os.Handler(android.os.Looper.getMainLooper()).post { onServerRejectsManager?.invoke() }
        }

    @Volatile
    var onServerRejectsManager: (() -> Unit)? = null

    fun isServerVersionSkewed(): Boolean {
        if (!isRunning()) return false
        if (serverRejectsManager) return true
        val startedBuild = ShizukuSettings.getServerStartedBuild()
        return startedBuild in 1 until BuildConfig.VERSION_CODE
    }

    private fun applyWatchdogDefault() {
        try {
            val context = ShizukuApplication.appContext
            if (ShizukuSettings.applyWatchdogDefaultOnFirstRun(context)) {
                ActivityLogManager.log("Shizuku", context.packageName, "Watchdog: turned on with the first server start (the default for a new install)")
            }
        } catch (e: Exception) {
            Timber.tag("ShizukuStateMachine").w(e, "Failed to apply the new-install Watchdog default")
        }
    }

    private fun deliver(newState: State) = delivery.deliver(newState)

    fun isDead(): Boolean = (get() == State.STOPPED || get() == State.CRASHED)

    fun addListener(listener: (State) -> Unit) {
        listeners.add(listener)
        listener(state.get())
    }

    fun removeListener(listener: (State) -> Unit) {
        listeners.remove(listener)
    }

    fun asFlow(): Flow<State> =
        callbackFlow {
            val listener: (State) -> Unit = { trySend(it).isSuccess }
            addListener(listener)
            awaitClose { removeListener(listener) }
        }
}
