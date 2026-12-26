package af.shizuku.manager.adb

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class StartsInFlight {
    data class Snapshot(
        val running: Int,
        val generation: Long,
    )

    private val lock = Any()
    private val _state = MutableStateFlow(Snapshot(0, 0))
    val state: StateFlow<Snapshot> get() = _state

    fun begin() =
        synchronized(lock) {
            val s = _state.value
            _state.value = Snapshot(s.running + 1, s.generation + 1)
        }

    fun end() =
        synchronized(lock) {
            val s = _state.value
            _state.value = Snapshot(s.running - 1, s.generation + 1)
        }

    internal fun resetForTesting() = synchronized(lock) { _state.value = Snapshot(0, 0) }

    inline fun <T> track(block: () -> T): T {
        begin()
        try {
            return block()
        } finally {
            end()
        }
    }

    suspend fun awaitStalled(
        starting: Flow<Boolean>,
        graceMs: Long,
    ): Long? =
        coroutineScope {
            val result = CompletableDeferred<Long?>()
            val watcher =
                launch {
                    combine(state, starting) { snapshot, isStarting -> snapshot to isStarting }
                        .collectLatest { (snapshot, isStarting) ->
                            if (!isStarting) {
                                result.complete(null)
                            } else if (snapshot.running == 0) {
                                delay(graceMs)
                                result.complete(snapshot.generation)
                            }
                        }
                }
            result.await().also { watcher.cancel() }
        }

    fun settleIfIdleSince(
        generation: Long,
        settle: () -> Unit,
    ): Boolean =
        synchronized(lock) {
            if (_state.value.generation != generation) return false
            settle()
            true
        }

    suspend fun settleWhenStalled(
        starting: Flow<Boolean>,
        graceMs: Long,
        settle: () -> Unit,
    ): Boolean {
        while (true) {
            val idleAt = awaitStalled(starting, graceMs) ?: return false
            if (settleIfIdleSince(idleAt, settle)) return true
        }
    }
}
