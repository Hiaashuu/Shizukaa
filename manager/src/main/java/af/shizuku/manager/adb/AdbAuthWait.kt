package af.shizuku.manager.adb

import af.shizuku.manager.ShizukuSettings
import af.shizuku.manager.receiver.ShizukuReceiverStarter
import android.os.SystemClock
import timber.log.Timber
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

object AdbAuthWait {

    const val TIMEOUT_MS = 300_000

    @Volatile
    internal var timeoutMs: Int = TIMEOUT_MS

    const val REOFFER_MIN_AGE_MS = 20_000

    @Volatile
    internal var elapsedMs: () -> Long = { SystemClock.elapsedRealtime() }

    @Volatile
    private var reofferHook: (() -> Unit)? = null

    private var offeredAtMs: Long? = null

    private var offeredWallMs = 0L

    private var cancelReadyRefresh: (() -> Unit)? = null

    @Volatile
    private var deadlineWallMs: Long? = null

    private val reofferExecutor =
        Executors.newSingleThreadExecutor { Thread(it, "adb-auth-reoffer").apply { isDaemon = true } }

    private val refreshTimer by lazy {
        Executors.newSingleThreadScheduledExecutor { Thread(it, "adb-auth-prompt-refresh").apply { isDaemon = true } }
    }

    internal val realSchedule: (Long, () -> Unit) -> (() -> Unit) = { delayMs, task ->
        val future = refreshTimer.schedule(Runnable { task() }, delayMs, TimeUnit.MILLISECONDS)
        val cancel: () -> Unit = { future.cancel(false) }
        cancel
    }

    @Volatile
    internal var schedule: (delayMs: Long, task: () -> Unit) -> (() -> Unit) = realSchedule

    internal fun holdReoffer(hook: (() -> Unit)?) {
        val previous =
            synchronized(this) {
                reofferHook = hook
                offeredAtMs = hook?.let { elapsedMs() }
                offeredWallMs = if (hook != null) clockMs() else 0L
                val previous = cancelReadyRefresh

                cancelReadyRefresh =
                    hook?.let {
                        schedule(REOFFER_MIN_AGE_MS.toLong()) { ShizukuReceiverStarter.refreshNotification() }
                    }
                previous
            }
        previous?.invoke()

        if (hook != null) ShizukuReceiverStarter.refreshNotification()
    }

    internal fun askAgain(): StartNotificationState.AskAgain? =
        synchronized(this) {
            if (reofferHook == null) return null
            val offeredAt = offeredAtMs ?: return StartNotificationState.AskAgain.Used
            if (elapsedMs() - offeredAt >= REOFFER_MIN_AGE_MS) {
                StartNotificationState.AskAgain.Ready
            } else {
                StartNotificationState.AskAgain.From(offeredWallMs + REOFFER_MIN_AGE_MS)
            }
        }

    internal fun deadlineArmed(timeoutMs: Int) {
        deadlineWallMs = clockMs() + timeoutMs
    }

    internal fun reofferHeld(): Boolean = reofferHook != null

    fun reoffer(): Boolean {
        val hook =
            synchronized(this) {
                val hook = reofferHook ?: return false
                val offeredAt = offeredAtMs ?: return false
                if (elapsedMs() - offeredAt < REOFFER_MIN_AGE_MS) return false
                offeredAtMs = null
                hook
            }

        reofferExecutor.execute {
            runCatching { hook() }.onFailure { Timber.tag("AdbAuthWait").w(it, "re-offer failed") }
        }
        return true
    }

    private val waiting = AtomicInteger(0)

    fun isWaiting(): Boolean = waiting.get() > 0

    internal fun tryBegin(): Boolean =
        waiting.compareAndSet(0, 1).also { if (it) starts.begin() }

    internal fun end() {

        heldPrompt = null
        holdReoffer(null)
        deadlineWallMs = null
        if (waiting.compareAndSet(1, 0)) starts.end()
        ShizukuReceiverStarter.refreshNotification()
    }

    val starts = StartsInFlight()

    const val NO_ATTEMPT = 0L

    @Volatile
    private var heldPrompt: StartNotificationState.Display.Prompt? = null

    internal fun prompt(): StartNotificationState.Display.Prompt? = heldPrompt?.copy(askAgain = askAgain(), endsAtMs = deadlineWallMs)

    internal fun postAuthPrompt() {
        if (!isWaiting()) return
        heldPrompt = StartNotificationState.Display.Prompt()
        ShizukuReceiverStarter.refreshNotification()
    }

    private const val PREF_UNANSWERED_AT = "adb_auth_unanswered_at"

    @Volatile
    internal var clockMs: () -> Long = System::currentTimeMillis

    private const val PREF_UNANSWERED_DISMISSED = "adb_auth_unanswered_dismissed"

    fun isUnanswered(): Boolean = runCatching { ShizukuSettings.getPreferences().contains(PREF_UNANSWERED_AT) }.getOrDefault(true)

    internal fun isUnansweredNoticeDue(): Boolean =
        runCatching {
            val prefs = ShizukuSettings.getPreferences()
            prefs.contains(PREF_UNANSWERED_AT) &&
                prefs.getLong(PREF_UNANSWERED_AT, 0L) != prefs.getLong(PREF_UNANSWERED_DISMISSED, Long.MIN_VALUE)
        }.getOrDefault(false)

    @Synchronized
    fun markUnanswered(): Boolean {
        val written =
            runCatching {
                val prefs = ShizukuSettings.getPreferences()

                val existing = runCatching { prefs.getLong(PREF_UNANSWERED_AT, 0L) }.getOrDefault(0L)
                prefs.edit().putLong(PREF_UNANSWERED_AT, maxOf(existing, clockMs())).commit()
            }.getOrDefault(false)
        ShizukuReceiverStarter.refreshNotification()
        return written
    }

    internal fun unansweredStamp(): Long =
        runCatching { ShizukuSettings.getPreferences().getLong(PREF_UNANSWERED_AT, 0L) }.getOrDefault(Long.MAX_VALUE)

    @Synchronized
    fun clearUnanswered() {
        runCatching {
            ShizukuSettings
                .getPreferences()
                .edit()
                .remove(PREF_UNANSWERED_AT)
                .remove(PREF_UNANSWERED_DISMISSED)

                .commit()
        }
        ShizukuReceiverStarter.refreshNotification()
    }

    internal fun resetForTesting() {
        waiting.set(0)
        heldPrompt = null
        holdReoffer(null)
        deadlineWallMs = null
        starts.resetForTesting()
    }

    @Synchronized
    internal fun dismissUnansweredNotice(stamp: Long? = null) {
        runCatching {
            val prefs = ShizukuSettings.getPreferences()
            if (prefs.contains(PREF_UNANSWERED_AT) && (stamp == null || stamp == prefs.getLong(PREF_UNANSWERED_AT, 0L))) {
                prefs.edit().putLong(PREF_UNANSWERED_DISMISSED, prefs.getLong(PREF_UNANSWERED_AT, 0L)).apply()
            }
        }
    }
}

class AdbAuthTimeoutException(
    message: String,
) : SocketTimeoutException(message)

class AdbAuthPendingException(
    message: String,
) : IOException(message)
