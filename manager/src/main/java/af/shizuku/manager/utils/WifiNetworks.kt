package af.shizuku.manager.utils

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import timber.log.Timber

object WifiNetworks {
    data class Snapshot(

        val current: String?,

        val saved: List<String>,

        val viaShell: Boolean,
    )

    suspend fun load(context: Context): Snapshot =
        withContext(Dispatchers.IO) {
            val shell = shellAvailable()
            val saved = if (shell) shell("cmd wifi list-networks")?.let(::parseSavedNetworks).orEmpty() else emptyList()
            Snapshot(current(context), saved, shell)
        }

    suspend fun current(context: Context): String? =
        withContext(Dispatchers.IO) {
            NetworkTrust.currentSsid(context) ?: if (shellAvailable()) shell("cmd wifi status")?.let(::parseStatus) else null
        }

    @androidx.annotation.WorkerThread
    fun currentViaShellBlocking(): String? =
        if (shellAvailable()) kotlinx.coroutines.runBlocking { shell("cmd wifi status")?.let(::parseStatus) } else null

    private fun shellAvailable() = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    internal fun parseStatus(output: String): String? {
        val match =
            Regex("""connected to "(.*)"""").find(output)                ?: Regex("""SSID: "(.*?)",""").find(output)
        return match
            ?.groupValues
            ?.get(1)
            ?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }
    }

    internal fun parseSavedNetworks(output: String): List<String> =
        output
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && it.first().isDigit() }
            .mapNotNull { line ->
                val parts = line.split(Regex("\\s+"))
                if (parts.size < 3) return@mapNotNull null
                line
                    .substringAfter(parts.first())
                    .substringBeforeLast(parts.last())
                    .trim()
                    .removeSurrounding("\"")
                    .takeIf { it.isNotEmpty() }
            }.distinct()
            .sortedWith(String.CASE_INSENSITIVE_ORDER)
            .toList()

    private suspend fun shell(command: String): String? {
        @Suppress("DEPRECATION")
        val process =
            runCatching { Shizuku.newProcess(arrayOf("sh", "-c", command), null, null) }
                .onFailure { Timber.w(it, "WifiNetworks: %s failed to start", command) }
                .getOrNull() ?: return null
        return coroutineScope {

            val output = async(Dispatchers.IO) { runCatching { process.inputStream.bufferedReader().use { it.readText() } }.getOrNull() }
            try {
                withTimeoutOrNull(SHELL_TIMEOUT_MS) { output.await() }
            } finally {

                runCatching { process.destroy() }
            }
        }
    }

    private const val SHELL_TIMEOUT_MS = 5_000L
}
