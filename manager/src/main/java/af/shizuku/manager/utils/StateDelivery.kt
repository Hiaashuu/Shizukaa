package af.shizuku.manager.utils

internal class StateDelivery<T>(
    private val listeners: Iterable<(T) -> Unit>,
    private val current: () -> T,
    private val onError: (Exception, T) -> Unit,
) {
    private var lastDelivered: T? = null

    fun deliver(newState: T) {
        notifyAll(newState)
        notifyAll(current())
    }

    private fun notifyAll(s: T) {
        if (s == lastDelivered) return
        lastDelivered = s
        for (listener in listeners) {

            if (lastDelivered != s) return
            try {
                listener(s)
            } catch (e: Exception) {
                onError(e, s)
            }
        }
    }
}
