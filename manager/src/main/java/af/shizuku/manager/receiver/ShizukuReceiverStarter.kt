package af.shizuku.manager.receiver

import af.shizuku.common.util.UserHandleCompat
import af.shizuku.manager.AppConstants
import af.shizuku.manager.R
import af.shizuku.manager.ShizukuApplication
import af.shizuku.manager.ShizukuSettings
import af.shizuku.manager.ShizukuSettings.LaunchMethod
import af.shizuku.manager.adb.AdbAuthWait
import af.shizuku.manager.adb.StartNotificationState
import af.shizuku.manager.adb.StartNotificationState.AskAgain
import af.shizuku.manager.adb.StartNotificationState.Display
import af.shizuku.manager.adb.StartNotificationState.PendingReason
import af.shizuku.manager.starter.Starter
import af.shizuku.manager.utils.SettingsPage
import af.shizuku.manager.utils.ShizukuStateMachine
import af.shizuku.manager.worker.AdbStartWorker
import android.Manifest.permission.WRITE_SECURE_SETTINGS
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.text.format.DateFormat
import androidx.core.app.NotificationCompat
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.topjohnwu.superuser.Shell
import io.sentry.Breadcrumb
import io.sentry.Sentry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku
import timber.log.Timber
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

object ShizukuReceiverStarter {
    private const val TAG = "AdbStartNotification"
    const val NOTIFICATION_ID = 1447

    const val FOREGROUND_NOTIFICATION_ID = 1451

    private const val PERMISSION_NOTIFICATION_ID = 1452
    private const val CHANNEL_ID = "AdbStartWorker"

    internal const val EXTRA_SWIPED_NOTICE = "af.shizuku.manager.extra.SWIPED_NOTICE"
    internal const val EXTRA_NOTICE_STAMP = "af.shizuku.manager.extra.NOTICE_STAMP"

    private const val WORK_TIMEOUT_S = 10L
    private const val RECEIVER_DEADLINE_MS = 8_000L

    fun start(
        context: Context,
        forceStart: Boolean = false,
    ) {
        if (!forceStart &&
            (
                UserHandleCompat.myUserId() > 0 ||
                    ShizukuStateMachine.isRunning() ||
                    ShizukuStateMachine.get() == ShizukuStateMachine.State.STARTING
            )
        ) {
            return
        }

        if (ShizukuSettings.getLastLaunchMode() != LaunchMethod.ROOT && AdbAuthWait.isWaiting()) {
            Timber.tag(AppConstants.TAG).i("Start skipped: waiting for the adbd authorisation dialog to be answered")
            return
        }

        if (!forceStart && ShizukuSettings.getLastLaunchMode() != LaunchMethod.ROOT && AdbAuthWait.isUnanswered()) {
            Timber.tag(AppConstants.TAG).i("Start skipped: adbd authorisation dialog went unanswered; waiting for an explicit start")
            refreshNotification(context)
            return
        }

        if (ShizukuSettings.getLastLaunchMode() == LaunchMethod.ROOT) {

            val app = context.applicationContext
            rootStarts.execute { rootStart(app, forceStart) }
        } else if (ShizukuSettings.getLastLaunchMode() == LaunchMethod.ADB) {
            if (af.shizuku.manager.utils.SettingsHelper
                    .canToggleAdb(context)
            ) {
                AdbStartWorker.enqueue(context, explicit = forceStart)
            } else {

                if (ShizukuSettings.getTcpMode() ||
                    ShizukuSettings.isForceStartWadbEnabled() ||
                    ShizukuSettings.getLastPort() > 0 ||
                    af.shizuku.manager.utils.EnvironmentUtils
                        .getAdbTcpPort() > 0
                ) {
                    AdbStartWorker.enqueue(context, explicit = forceStart)
                } else {
                    showPermissionErrorNotification(context)
                }
            }
        } else {
            val app = context.applicationContext
            if (af.shizuku.manager.utils.EnvironmentUtils
                    .isRooted()
            ) {
                Timber.tag(AppConstants.TAG).i("Unknown launch mode, falling back to Root start")
                rootStarts.execute { rootStart(app, forceStart) }
            } else if (ShizukuSettings.getTcpMode() ||
                af.shizuku.manager.utils.EnvironmentUtils
                    .getAdbTcpPort() > 0 ||
                af.shizuku.manager.utils.SettingsHelper
                    .hasWriteSecureSettings(context)
            ) {
                Timber.tag(AppConstants.TAG).i("Unknown launch mode, falling back to ADB start")
                AdbStartWorker.enqueue(context, explicit = forceStart)
            } else {
                Timber.tag(AppConstants.TAG).w("Background start not supported")
            }
        }
    }

    fun stop() {
        if (!ShizukuStateMachine.isRunning()) return

        af.shizuku.manager.utils.UserStopFlag
            .mark()
        ShizukuStateMachine.set(ShizukuStateMachine.State.STOPPING)
        runCatching { Shizuku.exit() }
            .onFailure { Timber.tag(AppConstants.TAG).w(it, "Shizuku.exit failed") }
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel =
                NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.wadb_notification_title),
                    NotificationManager.IMPORTANCE_LOW,
                )
            nm.createNotificationChannel(channel)
        }
    }

    private fun cancelPendingIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, NotifCancelReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun buildForegroundNotification(context: Context): Notification {
        ensureChannel(context)
        return NotificationCompat
            .Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_icon)
            .setContentTitle(context.getString(R.string.wadb_notification_title))
            .setOngoing(true)
            .setSilent(true)
            .addAction(R.drawable.ic_notification_close_24, context.getString(android.R.string.cancel), cancelPendingIntent(context))
            .build()
    }

    private fun buildNotification(
        context: Context,
        msg: String? = null,
        notice: Boolean = false,
        noticeStamp: Long = 0L,
        attemptLabel: Int = R.string.wadb_notification_attempt_now,
    ): Notification {
        ensureChannel(context)
        val cancelPendingIntent = cancelPendingIntent(context)

        val attemptNowIntent =
            Intent(context, NotifAttemptActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        val attemptNowPendingIntent =
            PendingIntent.getActivity(
                context,
                0,
                attemptNowIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        val restoreIntent = Intent(context, NotifRestoreReceiver::class.java).putExtra(EXTRA_SWIPED_NOTICE, notice)
        if (notice) {
            restoreIntent.setData(android.net.Uri.parse("shizuku-start-notice:$noticeStamp")).putExtra(EXTRA_NOTICE_STAMP, noticeStamp)
        }
        val restorePendingIntent =
            PendingIntent.getBroadcast(
                context,
                if (notice) 1 else 0,
                restoreIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        val wifiIntent = SettingsPage.InternetPanel.buildIntent(context)
        val wifiPendingIntent =
            PendingIntent.getActivity(
                context,
                0,
                wifiIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        val nb = NotificationCompat.Builder(context, CHANNEL_ID)

        if (msg != null) nb.setContentText(msg).setStyle(NotificationCompat.BigTextStyle().bigText(msg))

        return nb
            .setSmallIcon(R.drawable.ic_notification_icon)
            .setContentTitle(context.getString(R.string.wadb_notification_title))
            .setOngoing(true)
            .setSilent(true)

            .setOnlyAlertOnce(true)
            .addAction(R.drawable.ic_notification_server_restart, context.getString(attemptLabel), attemptNowPendingIntent)
            .addAction(R.drawable.ic_notification_close_24, context.getString(android.R.string.cancel), cancelPendingIntent)
            .setDeleteIntent(restorePendingIntent)
            .setContentIntent(wifiPendingIntent)
            .build()
    }

    private val serial =
        Executors.newSingleThreadExecutor { r -> Thread(r, "adb-start-notification").apply { isDaemon = true } }
    private val rootStarts =
        Executors.newSingleThreadExecutor { r -> Thread(r, "root-start").apply { isDaemon = true } }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val observing = AtomicBoolean(false)

    private val refreshQueued = AtomicBoolean(false)
    private val awaitingUnlock = AtomicBoolean(false)
    private val mainHandler by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }

    private fun unlocked(app: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return true
        val um = app.getSystemService(android.os.UserManager::class.java)
        if (um == null || um.isUserUnlocked) return true
        if (awaitingUnlock.compareAndSet(false, true)) {
            runCatching {
                val receiver =
                    object : android.content.BroadcastReceiver() {
                        override fun onReceive(
                            context: Context,
                            intent: android.content.Intent,
                        ) {
                            runCatching { app.unregisterReceiver(this) }
                            awaitingUnlock.set(false)
                            refreshNotification(app)
                        }
                    }
                androidx.core.content.ContextCompat.registerReceiver(
                    app,
                    receiver,
                    android.content.IntentFilter(android.content.Intent.ACTION_USER_UNLOCKED),
                    androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
                )
            }.onFailure { awaitingUnlock.set(false) }
        }
        return false
    }

    private fun bounded(then: (() -> Unit)?): (() -> Unit)? {
        if (then == null) return null
        val done = AtomicBoolean(false)
        val once = { if (done.compareAndSet(false, true)) then() }
        mainHandler.postDelayed(once, RECEIVER_DEADLINE_MS)
        return once
    }

    @Volatile
    private var knownContext: Context? = null

    private var rendered: Display? = null

    private var renderedStamp = 0L

    internal fun resetForTesting() {
        serial
            .submit {
                rendered = null
                renderedStamp = 0L
            }.get()
        refreshQueued.set(false)
        awaitingUnlock.set(false)
        observing.set(false)
        knownContext = null
    }

    internal fun awaitIdleForTesting(timeoutMs: Long): Boolean =
        runCatching { serial.submit {}.get(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS) }.isSuccess

    private fun appContext(context: Context?): Context? =
        context?.applicationContext?.also { knownContext = it }
            ?: knownContext
            ?: runCatching { ShizukuApplication.appContext }.getOrNull()

    fun refreshNotification(
        context: Context? = null,
        force: Boolean = false,
        then: (() -> Unit)? = null,
    ) {
        val app = appContext(context)
        if (app == null) {
            then?.invoke()
            return
        }
        val plain = !force && then == null
        if (plain && !refreshQueued.compareAndSet(false, true)) return
        val finish = bounded(then)
        serial.execute {
            try {
                if (plain) refreshQueued.set(false)
                render(app, force)
            } finally {
                finish?.invoke()
            }
        }
    }

    internal fun enqueueStart(
        context: Context,
        request: OneTimeWorkRequest,
        explicit: Boolean = false,
    ) {
        val app = appContext(context) ?: return
        serial.execute {
            if (!unlocked(app)) return@execute

            if (!explicit && AdbAuthWait.isUnanswered()) {
                Timber.tag(TAG).i("enqueue skipped: adbd authorisation dialog went unanswered")
                render(app, force = false)
                return@execute
            }
            runCatching {
                val wm = WorkManager.getInstance(app)
                val works = wm.getWorkInfosForUniqueWork(AdbStartWorker.UNIQUE_WORK_NAME).get(WORK_TIMEOUT_S, TimeUnit.SECONDS).map { it.toWork() }
                when (val decision = StartNotificationState.enqueue(works, AdbAuthWait.isWaiting())) {
                    StartNotificationState.Enqueue.REPLACE ->

                        runCatching {
                            wm
                                .enqueueUniqueWork(AdbStartWorker.UNIQUE_WORK_NAME, ExistingWorkPolicy.REPLACE, request)
                                .result
                                .get(WORK_TIMEOUT_S, TimeUnit.SECONDS)
                        }.onFailure { Timber.tag(TAG).w(it, "enqueue reported failure") }
                    else -> Timber.tag(TAG).i("enqueue skipped: %s", decision)
                }
            }.onFailure { Timber.tag(TAG).w(it, "enqueue skipped: the start work's state could not be read") }
            render(app, force = false)
        }
    }

    internal fun cancelStarts(
        context: Context,
        then: (() -> Unit)? = null,
    ) {
        val app = appContext(context)
        if (app == null) {
            then?.invoke()
            return
        }
        val finish = bounded(then)
        serial.execute {
            try {
                AdbAuthWait.dismissUnansweredNotice()
                if (!unlocked(app)) return@execute
                runCatching {
                    WorkManager
                        .getInstance(app)
                        .cancelUniqueWork(AdbStartWorker.UNIQUE_WORK_NAME)
                        .result
                        .get(WORK_TIMEOUT_S, TimeUnit.SECONDS)
                }.onFailure { Timber.tag(TAG).w(it, "cancel: WorkManager unavailable") }
                runCatching { app.getSystemService(NotificationManager::class.java)?.cancel(PERMISSION_NOTIFICATION_ID) }
                render(app, force = false)
            } finally {
                finish?.invoke()
            }
        }
    }

    fun restoreNotification(
        context: Context,
        swipedNotice: Boolean,
        noticeStamp: Long = 0L,
        then: (() -> Unit)? = null,
    ) {
        if (swipedNotice) AdbAuthWait.dismissUnansweredNotice(noticeStamp)
        refreshNotification(context, force = true, then = then)
    }

    @Suppress("UNUSED_PARAMETER")
    fun postAuthPrompt(
        context: Context,
        attempt: Long,
    ) {
        appContext(context)
        AdbAuthWait.postAuthPrompt()
    }

    private fun observe(app: Context) {
        if (!observing.compareAndSet(false, true)) return
        val flow =
            runCatching { WorkManager.getInstance(app).getWorkInfosForUniqueWorkFlow(AdbStartWorker.UNIQUE_WORK_NAME) }
                .getOrElse {
                    observing.set(false)
                    Timber.tag(TAG).w(it, "cannot follow the start work yet")
                    return
                }

        scope.launch {
            runCatching { ShizukuStateMachine.asFlow().collect { refreshNotification(app) } }
                .onFailure { Timber.tag(TAG).w(it, "stopped following the service state") }
        }
        scope.launch {
            flow
                .catch { Timber.tag(TAG).w(it, "stopped following the start work") }
                .onCompletion { observing.set(false) }
                .collect { refreshNotification(app) }
        }
    }

    private fun render(
        app: Context,
        force: Boolean,
    ) {
        if (!unlocked(app)) return
        observe(app)
        val serverRunning = ShizukuStateMachine.isRunning()

        if (serverRunning && AdbAuthWait.isUnansweredNoticeDue()) {
            AdbAuthWait.dismissUnansweredNotice(AdbAuthWait.unansweredStamp())
        }
        val display =
            StartNotificationState.display(
                works = queryWork(app),
                prompt = AdbAuthWait.prompt(),
                waitHeld = AdbAuthWait.isWaiting(),
                unmeteredAvailable = unmeteredAvailable(app),
                unanswered = AdbAuthWait.isUnansweredNoticeDue(),
                serverRunning = serverRunning,
            )
        if (display == Display.Unknown) return
        runCatching {
            val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (!af.shizuku.manager.ShizukuSettings
                    .isNotificationSystemEnabled()
            ) {
                nm.cancel(NOTIFICATION_ID)
                nm.cancel(PERMISSION_NOTIFICATION_ID)
                rendered = Display.None
                return@runCatching
            }

            if (app.checkSelfPermission(WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED) {
                nm.cancel(PERMISSION_NOTIFICATION_ID)
            }

            val showing = runCatching { nm.activeNotifications.any { it.id == NOTIFICATION_ID } }.getOrNull()
            val wanted = display != Display.None
            val stamp = if (display == Display.Unanswered) AdbAuthWait.unansweredStamp() else 0L
            if (!force && display == rendered && stamp == renderedStamp && (showing == null || showing == wanted)) return@runCatching
            when (display) {
                is Display.Prompt ->

                    nm.notify(
                        NOTIFICATION_ID,
                        buildNotification(app, promptText(app, display), attemptLabel = R.string.wadb_notification_ask_again),
                    )
                Display.Progress -> nm.notify(NOTIFICATION_ID, buildNotification(app))
                is Display.Pending -> {
                    val msg =
                        when (display.reason) {
                            PendingReason.WIFI_REQUIRED -> app.getString(R.string.wadb_notification_wifi_required)
                            PendingReason.WILL_RETRY -> app.getString(R.string.wadb_notification_retry)
                            PendingReason.QUEUED -> null
                        }
                    nm.notify(NOTIFICATION_ID, buildNotification(app, msg))
                }
                Display.Unanswered ->
                    nm.notify(
                        NOTIFICATION_ID,
                        buildNotification(
                            app,
                            app.getString(R.string.wadb_notification_auth_timed_out),
                            notice = true,
                            noticeStamp = stamp,
                        ),
                    )
                Display.None, Display.Unknown -> nm.cancel(NOTIFICATION_ID)
            }
            rendered = display
            renderedStamp = stamp
        }.onFailure { Timber.tag(TAG).w(it, "could not render the start notification") }
    }

    private fun promptText(
        app: Context,
        prompt: Display.Prompt,
    ): String {
        val ends = prompt.endsAtMs?.let { clockText(app, it) }
        val askAgain =
            when (val a = prompt.askAgain) {
                is AskAgain.From -> app.getString(R.string.wadb_notification_ask_again_from, clockText(app, a.atMs))
                AskAgain.Ready -> app.getString(R.string.wadb_notification_ask_again_ready)
                AskAgain.Used ->
                    ends?.let { app.getString(R.string.wadb_notification_ask_again_used, it) }
                        ?: app.getString(R.string.wadb_notification_ask_again_used_untimed)
                null -> null
            }

        val endsSentence = if (prompt.askAgain == AskAgain.Used) null else ends?.let { app.getString(R.string.wadb_notification_wait_ends, it) }
        return listOfNotNull(app.getString(R.string.wadb_notification_awaiting_auth), askAgain, endsSentence)
            .joinToString(". ")
    }

    private fun clockText(
        context: Context,
        wallMs: Long,
    ): String {
        val skeleton = if (DateFormat.is24HourFormat(context)) "Hms" else "hms"
        return DateFormat.format(DateFormat.getBestDateTimePattern(Locale.getDefault(), skeleton), wallMs).toString()
    }

    private fun queryWork(app: Context): List<StartNotificationState.Work>? =
        runCatching {
            WorkManager
                .getInstance(app)
                .getWorkInfosForUniqueWork(AdbStartWorker.UNIQUE_WORK_NAME)
                .get(WORK_TIMEOUT_S, TimeUnit.SECONDS)
                .map { it.toWork() }
        }.onFailure { Timber.tag(TAG).w(it, "could not read the start work's state") }
            .getOrNull()

    private fun WorkInfo.toWork(): StartNotificationState.Work {
        val step = progress.getString(AdbStartWorker.KEY_STEP)
        return StartNotificationState.Work(
            phase = StartNotificationState.Phase.valueOf(state.name),
            runAttemptCount = runAttemptCount,
            needsUnmetered = constraints.requiredNetworkType == NetworkType.UNMETERED,
            step = StartNotificationState.Step.values().firstOrNull { it.name == step },
        )
    }

    private fun unmeteredAvailable(app: Context): Boolean =
        runCatching {
            val cm = app.getSystemService(ConnectivityManager::class.java)
            cm != null && cm.activeNetwork != null && !cm.isActiveNetworkMetered
        }.getOrDefault(false)

    private fun rootStart(
        context: Context,
        forceStart: Boolean = false,
    ) {
        Sentry.addBreadcrumb(Breadcrumb("Background Root start initiated").apply { category = "shizuku.starter" })
        if (!Shell.getShell().isRoot) {
            Shell.getCachedShell()?.close()

            val suCandidates =
                af.shizuku.manager.utils.EnvironmentUtils
                    .findSuBinaries()
            if (suCandidates.isNotEmpty()) {

                ShizukuStateMachine.set(ShizukuStateMachine.State.STARTING)
                scope.launch(Dispatchers.IO) {

                    if (suCandidates.any {
                            af.shizuku.manager.utils.EnvironmentUtils
                                .runWithSuBinary(it, Starter.internalCommand)
                        }
                    ) {
                        ShizukuStateMachine.update()
                        return@launch
                    }
                    Timber.tag(AppConstants.TAG).w("Direct su fallback failed for %s", suCandidates)
                    recoverFromFailedStart()
                    Sentry.addBreadcrumb(
                        Breadcrumb("Background Root start failed - direct su failed").apply {
                            category = "shizuku.starter"
                            level = io.sentry.SentryLevel.WARNING
                        },
                    )
                    tryFallbackToAdbFromRoot(context, forceStart)
                }
                return
            }
            Sentry.addBreadcrumb(
                Breadcrumb("Background Root start failed - no root").apply {
                    category = "shizuku.starter"
                    level = io.sentry.SentryLevel.WARNING
                },
            )
            tryFallbackToAdbFromRoot(context, forceStart)
            return
        }

        try {
            ShizukuStateMachine.set(ShizukuStateMachine.State.STARTING)
            val result = Shell.cmd(Starter.internalCommand).exec()
            if (!result.isSuccess) {

                Sentry.addBreadcrumb(
                    Breadcrumb("Background Root start failed: starter exited ${result.code}").apply {
                        category = "shizuku.starter"
                        level = io.sentry.SentryLevel.ERROR
                    },
                )
                Timber.tag(AppConstants.TAG).e("Root starter exited with code ${result.code}")
                recoverFromFailedStart()
                tryFallbackToAdbFromRoot(context, forceStart)
            }
        } catch (e: Exception) {
            Sentry.addBreadcrumb(
                Breadcrumb("Background Root start failed: ${e.message}").apply {
                    category = "shizuku.starter"
                    level = io.sentry.SentryLevel.ERROR
                },
            )
            Timber.tag(AppConstants.TAG).e(e, "Failed to start Shizuku with root")
            recoverFromFailedStart()
            tryFallbackToAdbFromRoot(context, forceStart)
        }
    }

    private fun tryFallbackToAdbFromRoot(
        context: Context,
        forceStart: Boolean,
    ) {
        if (ShizukuStateMachine.isRunning()) return
        if (!ShizukuSettings.isRootToAdbFallbackEnabled()) return
        val canTryAdb =
            af.shizuku.manager.utils.SettingsHelper
                .canToggleAdb(context) ||
                ShizukuSettings.getTcpMode() ||
                af.shizuku.manager.utils.EnvironmentUtils
                    .getAdbTcpPort() > 0
        if (canTryAdb && (forceStart || !AdbAuthWait.isUnanswered()) && !AdbAuthWait.isWaiting()) {
            Timber.tag(AppConstants.TAG).i("Root start failed; falling back to Wireless ADB")
            runCatching {
                af.shizuku.manager.database.ActivityLogManager.log(
                    "Shizuku",
                    context.packageName,
                    "Connection: Root start failed; falling back to Wireless ADB",
                )
            }
            AdbStartWorker.enqueue(context, explicit = forceStart)
        }
    }

    private fun recoverFromFailedStart() {
        ShizukuStateMachine.set(ShizukuStateMachine.State.STOPPED)
        ShizukuStateMachine.update()
    }

    private fun showPermissionErrorNotification(context: Context) {
        if (!af.shizuku.manager.ShizukuSettings
                .isNotificationSystemEnabled()
        ) {
            return
        }
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureChannel(context)

        val webpageIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Hiaashuu/Shizukaa/wiki/ShizukuPlus-Knowledgebase#shizuku-isnt-starting-on-boot-for-me"))
        val pendingWebpageIntent =
            PendingIntent.getActivity(
                context,
                0,
                webpageIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )

        val msg = context.getString(R.string.wadb_permission_error_notification_content)

        val notification =
            NotificationCompat
                .Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_icon)
                .setContentTitle(context.getString(R.string.wadb_permission_error_notification_title))
                .setContentText(msg)
                .setSilent(true)
                .setContentIntent(pendingWebpageIntent)
                .setStyle(NotificationCompat.BigTextStyle().bigText(msg))
                .build()

        nm.notify(PERMISSION_NOTIFICATION_ID, notification)
    }
}
