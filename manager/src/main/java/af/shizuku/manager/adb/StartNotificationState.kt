package af.shizuku.manager.adb

internal object StartNotificationState {
    enum class Phase { ENQUEUED, BLOCKED, RUNNING, SUCCEEDED, FAILED, CANCELLED }

    enum class Step {

        STARTING,

        FOREGROUND,
    }

    data class Work(
        val phase: Phase,
        val runAttemptCount: Int = 0,
        val needsUnmetered: Boolean = false,
        val step: Step? = null,
    )

    enum class PendingReason { WIFI_REQUIRED, WILL_RETRY, QUEUED }

    sealed interface AskAgain {

        data class From(
            val atMs: Long,
        ) : AskAgain

        object Ready : AskAgain

        object Used : AskAgain
    }

    sealed interface Display {

        data class Prompt(
            val askAgain: AskAgain? = null,
            val endsAtMs: Long? = null,
        ) : Display

        object Progress : Display

        data class Pending(
            val reason: PendingReason,
        ) : Display

        object Unanswered : Display

        object None : Display

        object Unknown : Display
    }

    fun display(
        works: List<Work>?,
        prompt: Display.Prompt?,
        waitHeld: Boolean,
        unmeteredAvailable: Boolean,
        unanswered: Boolean,
        serverRunning: Boolean = false,
    ): Display {
        if (prompt != null) return prompt
        if (works == null) return Display.Unknown
        val running = works.firstOrNull { it.phase == Phase.RUNNING }
        if (running != null) {
            when (running.step) {
                Step.STARTING -> return Display.Progress

                Step.FOREGROUND -> return Display.None

                null -> if (!waitHeld) return Display.Progress
            }
        }
        val pending = works.firstOrNull { it.phase == Phase.ENQUEUED || it.phase == Phase.BLOCKED }
        if (pending != null) {
            val reason =
                when {
                    pending.needsUnmetered && !unmeteredAvailable -> PendingReason.WIFI_REQUIRED
                    pending.runAttemptCount > 0 -> PendingReason.WILL_RETRY
                    else -> PendingReason.QUEUED
                }
            return Display.Pending(reason)
        }

        return if (unanswered && !waitHeld && !serverRunning) Display.Unanswered else Display.None
    }

    enum class Enqueue {

        REPLACE,

        ALREADY_RUNNING,

        WAIT_HELD,
    }

    fun enqueue(
        works: List<Work>,
        waitHeld: Boolean,
    ): Enqueue =
        when {
            waitHeld -> Enqueue.WAIT_HELD
            works.any { it.phase == Phase.RUNNING } -> Enqueue.ALREADY_RUNNING
            else -> Enqueue.REPLACE
        }
}
