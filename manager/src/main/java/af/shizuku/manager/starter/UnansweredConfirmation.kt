package af.shizuku.manager.starter

internal class UnansweredConfirmation {
    private var confirmed = false

    fun confirm() {
        confirmed = true
    }

    fun mayStart(
        adb: Boolean,
        unanswered: Boolean,
    ): Boolean = !adb || confirmed || !unanswered
}
