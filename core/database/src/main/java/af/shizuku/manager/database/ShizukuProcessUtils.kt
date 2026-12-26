package af.shizuku.manager.database

import java.io.OutputStream
import rikka.shizuku.Shizuku
import timber.log.Timber

data class ShizukuCaptureResult(val exitCode: Int, val stdout: String, val stderr: String)

object ShizukuProcessUtils {

    fun runPrivilegedCapture(
        cmd: Array<String>,
        joinTimeoutMs: Long = 1500,
        writeStdin: ((OutputStream) -> Unit)? = null
    ): ShizukuCaptureResult {
        if (!Shizuku.pingBinder()) {
            return ShizukuCaptureResult(-1, "", "Shizuku binder not available")
        }
        return try {
            val process = Shizuku.newProcess(cmd, null, null)

            val out = StringBuffer()
            val err = StringBuffer()
            val outT = Thread {
                try {
                    process.inputStream.bufferedReader().use { out.append(it.readText()) }
                } catch (e: Exception) {
                    Timber.v(e, "runPrivilegedCapture: stdout drain failed")
                }
            }.also { it.isDaemon = true }
            val errT = Thread {
                try {
                    process.errorStream.bufferedReader().use { err.append(it.readText()) }
                } catch (e: Exception) {
                    Timber.v(e, "runPrivilegedCapture: stderr drain failed")
                }
            }.also { it.isDaemon = true }
            outT.start(); errT.start()
            if (writeStdin != null) {
                writeStdin(process.outputStream)
            } else {
                try { process.outputStream.close() } catch (_: Exception) {}
            }
            val exitCode = process.waitFor()
            outT.join(joinTimeoutMs); errT.join(joinTimeoutMs)
            if (outT.isAlive || errT.isAlive) {
                Timber.w("runPrivilegedCapture: drain thread still running after ${joinTimeoutMs}ms join timeout; output may be truncated")
            }
            ShizukuCaptureResult(exitCode, out.toString(), err.toString())
        } catch (e: Exception) {
            Timber.w(e, "runPrivilegedCapture failed")
            ShizukuCaptureResult(-1, "", e.message ?: e.javaClass.simpleName)
        }
    }

    fun runDetached(command: String): Int {
        if (!Shizuku.pingBinder() || command.isBlank()) return -1
        return try {
            val escaped = "'" + command.replace("'", "'\\''") + "'"
            val wrapper = "setsid sh -c $escaped </dev/null >/dev/null 2>&1 & echo \$!"
            val process =
                Shizuku.newProcess(
                    arrayOf("sh", "-c", wrapper),

                    null,
                    null,
                )
            try {
                process.outputStream.close()
            } catch (_: Exception) {
            }
            val pidLine =
                process.inputStream
                    .bufferedReader()
                    .use { it.readLine()?.trim() }
            process.waitFor()
            pidLine?.toIntOrNull()?.takeIf { it > 0 } ?: -1
        } catch (e: Exception) {
            Timber.w(e, "runDetached failed")
            -1
        }
    }

    fun isProcessAlive(pid: Int): Boolean {
        if (pid <= 0 || !Shizuku.pingBinder()) return false
        return runPrivilegedCapture(arrayOf("sh", "-c", "kill -0 $pid 2>/dev/null")).exitCode == 0
    }

    fun killProcess(
        pid: Int,
        signal: String = "TERM",
    ): Boolean {
        if (pid <= 0 || !Shizuku.pingBinder()) return false
        val safeSig = signal.filter { it.isLetterOrDigit() }.ifEmpty { "TERM" }
        return runPrivilegedCapture(arrayOf("sh", "-c", "kill -s $safeSig $pid 2>/dev/null")).exitCode == 0
    }
}
