package af.shizuku.manager.starter

import af.shizuku.manager.R
import af.shizuku.manager.ShizukuSettings
import af.shizuku.manager.utils.ShizukuStateMachine
import android.content.Context
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

object Starter {
    private var context: Context? = null

    private fun getContext(): Context =
        context
            ?: runCatching {
                af.shizuku.manager.ShizukuApplication.appContext
                    .let { it.applicationContext ?: it }
            }.getOrNull()
            ?: throw IllegalStateException("Context not initialized")

    fun initialize(context: Context) {
        this.context = context.applicationContext
    }

    private val starterFile: File
        get() = File(getContext().applicationInfo.nativeLibraryDir, "libshizuku.so")

    val userCommand: String
        get() {
            val nativeLibDir = getContext().applicationInfo.nativeLibraryDir
            val tcpFlag = if (ShizukuSettings.getTcpMode()) " --tcp" else ""
            return "LD_LIBRARY_PATH=$nativeLibDir ${starterFile.absolutePath}$tcpFlag"
        }

    val adbCommand: String
        get() {
            val baseCmd = "adb shell $userCommand"
            return if (ShizukuSettings.getTcpMode()) "adb tcpip 5555 && $baseCmd" else baseCmd
        }

    val internalCommand: String
        get() = "$userCommand --apk=${getContext().applicationInfo.sourceDir}"

    val serviceStartedMessage: String
        get() = getContext().getString(R.string.starter_service_started)

    suspend fun waitForBinder(log: ((String) -> Unit)? = null) {
        if (ShizukuStateMachine.isRunning()) {
            log?.invoke(serviceStartedMessage)
            return
        }
        log?.invoke("\n" + getContext().getString(R.string.starter_waiting))
        val t0 = System.currentTimeMillis()

        val connected =
            withTimeoutOrNull(20_000) {
                while (ShizukuStateMachine.update() != ShizukuStateMachine.State.RUNNING) {
                    delay(250)
                }
                true
            }
        if (connected == null) {

            val held = runCatching { rikka.shizuku.Shizuku.getBinder() != null }.getOrDefault(false)
            val alive = runCatching { rikka.shizuku.Shizuku.pingBinder() }.getOrDefault(false)
            io.sentry.Sentry.addBreadcrumb(
                io.sentry.Breadcrumb("waitForBinder timeout: binderHeld=$held alive=$alive state=${ShizukuStateMachine.get()}").apply {
                    category = "shizuku.start"
                },
            )
            throw java.util.concurrent.TimeoutException("The service did not connect within 20 s")
        }

        val elapsed = (System.currentTimeMillis() - t0) / 1000.0
        log?.invoke("Connected in ${String.format("%.1f", elapsed)}s")
        log?.invoke(serviceStartedMessage)
    }
}
