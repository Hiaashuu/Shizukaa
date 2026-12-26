package af.shizuku.manager.database

import android.content.Context
import android.content.pm.PackageManager
import com.google.android.gms.tasks.Tasks
import com.google.android.play.core.integrity.IntegrityManagerFactory
import com.google.android.play.core.integrity.IntegrityTokenRequest
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import timber.log.Timber

object RootCompatHelper {

    fun canAutoSetup(packageName: String, privilegeAvailable: Boolean): Boolean =
        packageName in GLOBAL_SETTINGS_APPS || (privilegeAvailable && packageName in ROOT_PREFS_APPS)

    private fun escapeSed(s: String) = s
        .replace("\\", "\\\\")
        .replace("|", "\\|")
        .replace("&", "\\&")

    private fun escapeShellSingleQuote(s: String) = s.replace("'", "'\\''")

    private val GLOBAL_SETTINGS_APPS = mapOf(
        "org.adaway"           to "adaway_su_path",
        "dev.ukanth.ufirewall" to "afwall_su_path",
        "com.ramdaas.ramexe"   to "ramexe_su_path",
        "me.piebridge.prevent"  to "prevent_su_path"
    )

    private val ROOT_PREFS_APPS = mapOf(
        "com.keramidas.TitaniumBackup"    to Pair("TitaniumBackup-preferences", "suCommand"),
        "com.speedsoftware.rootexplorer" to Pair("RootExplorer", "SuCommandLine"),
        "pl.solidexplorer2"              to Pair("SolidExplorer2", "su_binary_path"),
        "com.ghisler.android.TotalCommander" to Pair("tcandroid3", "supath"),
        "com.jrummy.root.browserfree"    to Pair("es_preferences", "su_path"),
        "com.estrongs.android.pop"       to Pair("es_preferences", "su_path"),
        "com.github.machiav3lli.backup"  to Pair("com.github.machiav3lli.backup_preferences", "custom_su_path"),
        "com.machiav3lli.backup"         to Pair("com.machiav3lli.backup_preferences", "custom_su_path")
    )

    suspend fun autoSetup(context: Context, packageName: String, suPath: String): Boolean = withContext(Dispatchers.IO) {
        if (!isShizukuAvailable()) return@withContext false

        var success = false
        try {
            val globalKey = GLOBAL_SETTINGS_APPS[packageName]
            val prefsEntry = ROOT_PREFS_APPS[packageName]

            when {
                globalKey != null -> {
                    success = executePrivileged(arrayOf("settings", "put", "global", globalKey, suPath))
                }
                prefsEntry != null -> {

                    val (prefsFile, prefsKey) = prefsEntry

                    executePrivileged(arrayOf("am", "force-stop", packageName))
                    val escapedPath = escapeShellSingleQuote(escapeSed(suPath))
                    val escapedKey  = escapeSed(prefsKey)
                    val target = "/data/data/$packageName/shared_prefs/$prefsFile.xml"

                    val cmd = """
                        if [ -f '$target' ]; then
                            if grep -q 'name="$escapedKey"' '$target'; then
                                sed -i 's|<string name="$escapedKey">.*</string>|<string name="$escapedKey">$escapedPath</string>|' '$target'
                            else
                                sed -i 's|</map>|    <string name="$escapedKey">$escapedPath</string>\n</map>|' '$target'
                            fi
                        elif [ -d '/data/data/$packageName' ]; then
                            mkdir -p '/data/data/$packageName/shared_prefs' 2>/dev/null
                            if [ ! -f '$target' ]; then
                                echo '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><string name="$escapedKey">$escapedPath</string></map>' > '$target'
                                chmod 660 '$target' 2>/dev/null
                            fi
                        else
                            run-as $packageName sh -c "mkdir -p shared_prefs 2>/dev/null; if [ -f shared_prefs/$prefsFile.xml ]; then if grep -q 'name=\"$escapedKey\"' shared_prefs/$prefsFile.xml; then sed -i 's|<string name=\"$escapedKey\">.*</string>|<string name=\"$escapedKey\">$escapedPath</string>|' shared_prefs/$prefsFile.xml; else sed -i 's|</map>|    <string name=\"$escapedKey\">$escapedPath</string>\n</map>|' shared_prefs/$prefsFile.xml; fi; else echo '<?xml version=\"1.0\" encoding=\"utf-8\" standalone=\"yes\" ?><map><string name=\"$escapedKey\">$escapedPath</string></map>' > shared_prefs/$prefsFile.xml; fi" 2>/dev/null
                        fi
                        grep -q 'name="$escapedKey"' '$target' 2>/dev/null || run-as $packageName grep -q 'name="$escapedKey"' shared_prefs/$prefsFile.xml 2>/dev/null
                    """.trimIndent()
                    success = executePrivileged(arrayOf("sh", "-c", cmd))
                }
                else -> {

                    success = false
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "autoSetup failed for package $packageName")
            false
        }
        success
    }

    private fun isShizukuTrueRoot(): Boolean {
        return try {
            Shizuku.pingBinder() && Shizuku.getUid() == 0
        } catch (_: Exception) {
            false
        }
    }

    private fun isShizukuAvailable(): Boolean {
        return try {
            Shizuku.pingBinder()
        } catch (_: Exception) {
            false
        }
    }

    fun isKernelSuInstalled(context: Context): Boolean = try {
        context.packageManager.getPackageInfo("me.weishu.kernelsu", 0)
        true
    } catch (_: PackageManager.NameNotFoundException) { false }

    fun isKernelSuActive(context: Context): Boolean =
        isKernelSuInstalled(context) && isShizukuTrueRoot()

    suspend fun autoSetupAll(context: Context, suPath: String): Int = withContext(Dispatchers.IO) {
        if (!isShizukuAvailable()) return@withContext 0

        val effectiveSuPath = deployBridgeToTmp(context) ?: suPath

        val pm = context.packageManager
        val installedPackages = pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)
        var processedCount = 0

        val automatable = GLOBAL_SETTINGS_APPS.keys + ROOT_PREFS_APPS.keys

        for (pkgInfo in installedPackages) {
            val pkg = pkgInfo.packageName
            if (pkg == context.packageName) continue

            if (pkg in automatable && autoSetup(context, pkg, effectiveSuPath)) {
                processedCount++
            }
        }
        processedCount
    }

    data class DeployResult(val suPath: String?, val failureDetail: String? = null)

    suspend fun deployBridgeToTmp(context: Context): String? =
        deployBridgeToTmpDetailed(context).suPath

    suspend fun deployBridgeToTmpDetailed(context: Context): DeployResult = withContext(Dispatchers.IO) {
        if (!isShizukuAvailable()) return@withContext DeployResult(null, "Shizuku binder not available")

        val dir = "/data/local/tmp"

        val files = listOf(
            "su" to "755",
            "rish" to "755",
            "plus" to "755",
            "rish_shizuku.dex" to "444"
        )
        try {
            for ((name, mode) in files) {
                val bytes = context.assets.open(name).use { it.readBytes() }
                val result = streamToPrivilegedFile(bytes, "$dir/$name", mode)
                if (result.exitCode != 0) {

                    val detail = "failed to write $dir/$name (exit=${result.exitCode}, stderr=${result.stderr.take(500)})"
                    Timber.w("deployBridgeToTmp: $detail")
                    return@withContext DeployResult(null, detail)
                }
            }
            DeployResult("$dir/su")
        } catch (e: Exception) {
            Timber.e(e, "deployBridgeToTmp failed")
            DeployResult(null, e.message ?: e.javaClass.simpleName)
        }
    }

    const val ADB_CLEANUP_COMMAND =
        "adb shell rm -f /data/local/tmp/su /data/local/tmp/rish /data/local/tmp/plus /data/local/tmp/rish_shizuku.dex /data/local/su /data/local/bin/su /data/local/xbin/su"

    suspend fun isBridgePresentInTmp(): Boolean = withContext(Dispatchers.IO) {
        val targets = listOf(
            "/data/local/tmp/su",
            "/data/local/su",
            "/data/local/bin/su",
            "/data/local/xbin/su"
        )
        if (targets.any { File(it).exists() }) return@withContext true
        if (isShizukuAvailable()) {
            try {
                val result = ShizukuProcessUtils.runPrivilegedCapture(
                    arrayOf("sh", "-c", "for f in ${targets.joinToString(" ")}; do [ -e \"\$f\" ] && echo EXISTS && break; done"),
                    joinTimeoutMs = 500
                )
                return@withContext result.stdout.contains("EXISTS")
            } catch (_: Exception) {}
        }
        false
    }

    suspend fun cleanupBridgeFromTmp(context: Context? = null): Boolean = withContext(Dispatchers.IO) {
        val targets = listOf(
            "/data/local/tmp/su",
            "/data/local/tmp/rish",
            "/data/local/tmp/plus",
            "/data/local/tmp/rish_shizuku.dex",
            "/data/local/su",
            "/data/local/bin/su",
            "/data/local/xbin/su"
        )

        for (path in targets) {
            try {
                File(path).delete()
            } catch (_: Exception) {}
        }

        if (isShizukuAvailable()) {
            try {
                val cmd = arrayOf(
                    "sh", "-c",
                    "rm -f ${targets.joinToString(" ")}"
                )
                ShizukuProcessUtils.runPrivilegedCapture(cmd, joinTimeoutMs = 1000)
            } catch (e: Exception) {
                Timber.w(e, "cleanupBridgeFromTmp Shizuku rm failed")
            }
        }

        if (File("/data/local/tmp/su").exists()) {
            try {
                val p = Runtime.getRuntime().exec(arrayOf("su", "-c", "rm -f ${targets.joinToString(" ")}"))
                try { p.waitFor() } finally { p.destroy() }
            } catch (_: Exception) {}
        }

        if (File("/data/local/tmp/su").exists() && isShizukuAvailable()) {
            try {
                val truncateCmd = arrayOf(
                    "sh", "-c",
                    "> /data/local/tmp/su 2>/dev/null; chmod 000 /data/local/tmp/su 2>/dev/null"
                )
                ShizukuProcessUtils.runPrivilegedCapture(truncateCmd, joinTimeoutMs = 500)
            } catch (_: Exception) {}
        }

        val stillExists = File("/data/local/tmp/su").exists()
        val success = !stillExists
        Timber.i("cleanupBridgeFromTmp finished, su exists=$stillExists, success=$success")
        success
    }

    suspend fun removeSuResidue(bridgeTools: Boolean): Boolean = withContext(Dispatchers.IO) {
        val su = listOf("/data/local/tmp/su", "/data/local/su", "/data/local/bin/su", "/data/local/xbin/su")
        val targets = if (bridgeTools) {
            su + listOf("/data/local/tmp/rish", "/data/local/tmp/plus", "/data/local/tmp/rish_shizuku.dex")
        } else su
        targets.forEach { runCatching { File(it).delete() } }
        if (isShizukuAvailable()) {
            try {
                ShizukuProcessUtils.runPrivilegedCapture(arrayOf("sh", "-c", "rm -f ${targets.joinToString(" ")}"), joinTimeoutMs = 1500)

                ShizukuProcessUtils.runPrivilegedCapture(
                    arrayOf("sh", "-c", su.joinToString("; ") { "[ -e $it ] && { : > $it; chmod 000 $it; }" } + "; true"),
                    joinTimeoutMs = 1000
                )
            } catch (e: Exception) {
                Timber.w(e, "removeSuResidue: Shizuku rm failed")
            }
        }
        !isBridgePresentInTmp()
    }

    enum class WalletRefreshResult {

        CACHE_CLEARED_ROOT,

        WALLET_CLEARED_PROCESSES_KILLED,

        FORCE_STOPPED_ONLY,
    }

    suspend fun refreshGoogleWalletAttestation(
        context: Context? = null,
        clearWallet: Boolean = true,
    ): WalletRefreshResult = withContext(Dispatchers.IO) {
        if (!isShizukuAvailable()) {
            try { Runtime.getRuntime().exec(arrayOf("am", "force-stop", "com.google.android.apps.walletnfcrel")).waitFor() } catch (_: Exception) {}
            return@withContext WalletRefreshResult.FORCE_STOPPED_ONLY
        }

        val shizukuUid = try { Shizuku.getUid() } catch (_: Exception) { -1 }
        val isRoot = shizukuUid == 0

        val cacheCleared = if (isRoot) clearPlayIntegrityCacheAsRoot() else false

        try {
            ShizukuProcessUtils.runPrivilegedCapture(
                arrayOf("am", "force-stop", "com.google.android.gms.unstable"),
                joinTimeoutMs = 1500
            )
        } catch (_: Exception) {}
        try {
            ShizukuProcessUtils.runPrivilegedCapture(
                arrayOf("am", "force-stop", "com.google.android.gms"),
                joinTimeoutMs = 1500
            )
        } catch (_: Exception) {}

        if (!isRoot) {

            attemptGservicesTtlOverride()

            delay(800)
            if (context != null) attemptPlayIntegrityWarmup(context)

            if (clearWallet) try {
                ShizukuProcessUtils.runPrivilegedCapture(
                    arrayOf("pm", "clear", "com.google.android.apps.walletnfcrel"),
                    joinTimeoutMs = 3000
                )
            } catch (_: Exception) {}
            if (clearWallet) try {
                ShizukuProcessUtils.runPrivilegedCapture(
                    arrayOf("settings", "put", "secure", "nfc_payment_default_component",
                        "com.google.android.gms/com.google.android.gms.tapandpay.hce.service.TpHceService"),
                    joinTimeoutMs = 1000
                )
            } catch (_: Exception) {}
        } else {

            try {
                ShizukuProcessUtils.runPrivilegedCapture(
                    arrayOf("am", "force-stop", "com.google.android.apps.walletnfcrel"),
                    joinTimeoutMs = 1000
                )
            } catch (_: Exception) {}
        }

        if (!clearWallet) {
            try {
                ShizukuProcessUtils.runPrivilegedCapture(
                    arrayOf("am", "force-stop", "com.google.android.apps.walletnfcrel"),
                    joinTimeoutMs = 1000
                )
            } catch (_: Exception) {}
        }

        when {
            cacheCleared -> WalletRefreshResult.CACHE_CLEARED_ROOT
            else -> WalletRefreshResult.WALLET_CLEARED_PROCESSES_KILLED
        }
    }

    suspend fun restartMessagingRcs(): Boolean = withContext(Dispatchers.IO) {
        if (!isShizukuAvailable()) return@withContext false
        for (pkg in listOf("com.google.android.apps.messaging", "com.google.android.ims")) {
            try {
                ShizukuProcessUtils.runPrivilegedCapture(arrayOf("am", "force-stop", pkg), joinTimeoutMs = 1500)
            } catch (_: Exception) {}
        }
        true
    }

    private suspend fun clearPlayIntegrityCacheAsRoot(): Boolean = withContext(Dispatchers.IO) {
        try {

            ShizukuProcessUtils.runPrivilegedCapture(
                arrayOf("am", "force-stop", "com.google.android.gms"),
                joinTimeoutMs = 2000
            )
            val gms = "/data/data/com.google.android.gms"

            val probe = ShizukuProcessUtils.runPrivilegedCapture(
                arrayOf("sh", "-c", "ls $gms/databases/ > /dev/null 2>&1 && echo READABLE"),
                joinTimeoutMs = 1000
            )
            if (!probe.stdout.contains("READABLE")) {
                Timber.w("clearPlayIntegrityCacheAsRoot: GMS databases dir not readable — uid may not be 0")
                return@withContext false
            }
            val cmd = """
                deleted=0
                for target in \
                    "$gms/databases/droidguard" \
                    "$gms/databases/droidguard-journal" \
                    "$gms/databases/droidguard-shm" \
                    "$gms/databases/droidguard-wal" \
                    "$gms/files/dg_cache" \
                    "$gms/files/play_integrity"; do
                    if [ -e "${'$'}target" ]; then
                        rm -rf "${'$'}target" && deleted=$((deleted+1))
                    fi
                done
                echo "DELETED:${'$'}deleted"
            """.trimIndent()
            val result = ShizukuProcessUtils.runPrivilegedCapture(
                arrayOf("sh", "-c", cmd),
                joinTimeoutMs = 4000
            )
            val deleted = Regex("DELETED:(\\d+)").find(result.stdout)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            Timber.i("clearPlayIntegrityCacheAsRoot: deleted $deleted integrity cache entries")
            deleted > 0
        } catch (e: Exception) {
            Timber.w(e, "clearPlayIntegrityCacheAsRoot failed")
            false
        }
    }

    private suspend fun attemptGservicesTtlOverride() {
        try {
            val cmd = """
                am broadcast -a com.google.gservices.intent.action.GSERVICES_OVERRIDE \
                    --es play_integrity_verdict_ttl_ms 1 2>/dev/null
                am broadcast -a com.google.gservices.intent.action.GSERVICES_OVERRIDE \
                    --es play_integrity_token_ttl_ms 1 2>/dev/null
                am broadcast -a com.google.gservices.intent.action.GSERVICES_OVERRIDE \
                    --es droidguard_token_ttl_secs 1 2>/dev/null
            """.trimIndent()
            ShizukuProcessUtils.runPrivilegedCapture(arrayOf("sh", "-c", cmd), joinTimeoutMs = 1500)
        } catch (_: Exception) {}
    }

    private fun attemptPlayIntegrityWarmup(context: Context): Boolean {
        return try {
            val manager = IntegrityManagerFactory.create(context)
            val request = IntegrityTokenRequest.builder()
                .setNonce(UUID.randomUUID().toString())
                .build()
            Tasks.await(manager.requestIntegrityToken(request), 5, TimeUnit.SECONDS)
            Timber.i("refreshGoogleWalletAttestation: Play Integrity warmup call succeeded")
            true
        } catch (e: Exception) {

            Timber.i("refreshGoogleWalletAttestation: Play Integrity warmup: ${e.javaClass.simpleName}")
            false
        }
    }

    private fun streamToPrivilegedFile(bytes: ByteArray, path: String, mode: String): ShizukuCaptureResult {
        if (!Shizuku.pingBinder()) return ShizukuCaptureResult(-1, "", "Shizuku binder not available")
        val escaped = escapeShellSingleQuote(path)

        return ShizukuProcessUtils.runPrivilegedCapture(
            arrayOf("sh", "-c", "rm -f '$escaped' && cat > '$escaped' && chmod $mode '$escaped'"),
            joinTimeoutMs = 500,
            writeStdin = { it.use { stream -> stream.write(bytes) } }
        )
    }

    data class BridgeSelfTest(
        val ok: Boolean,
        val failure: Failure? = null,

        val deployFailureDetail: String? = null,

        val shellMode: Boolean = false,
        val tmpDir: String? = null,
        val deployed: Boolean = false,

        val uid: Int? = null,
        val appExec: AppExec? = null,
    ) {
        enum class Failure { NOT_CONNECTED, DEPLOY_FAILED }

        sealed class AppExec {
            data class Ok(val uid: Int?) : AppExec()

            data class NoRoundTrip(val output: String) : AppExec()

            data class Blocked(val message: String) : AppExec()
        }
    }

    suspend fun selfTest(context: Context): BridgeSelfTest = withContext(Dispatchers.IO) {
        if (!isShizukuAvailable()) {
            return@withContext BridgeSelfTest(false, BridgeSelfTest.Failure.NOT_CONNECTED)
        }
        val deployResult = deployBridgeToTmpDetailed(context)
        val tmpSu = deployResult.suPath
            ?: run {
                val serverUid = try { Shizuku.getUid() } catch (_: Exception) { -1 }
                return@withContext BridgeSelfTest(
                    false,
                    BridgeSelfTest.Failure.DEPLOY_FAILED,
                    deployFailureDetail = deployResult.failureDetail,
                    shellMode = serverUid == 2000,
                )
            }
        val tmpDir = tmpSu.substringBeforeLast('/')

        val (_, lsOut, _) = runPrivilegedCapture(arrayOf("sh", "-c",
            "ls -l '$tmpDir'/su '$tmpDir'/rish '$tmpDir'/plus '$tmpDir'/rish_shizuku.dex 2>&1; " +
                "echo '---'; grep -m1 '^Uid:' /proc/self/status"))
        val deployed = lsOut.isNotBlank() && !lsOut.contains("No such file")
        val uid = Regex("Uid:\\s+(\\d+)").find(lsOut)?.groupValues?.get(1)?.toIntOrNull()

        val appExec = try {
            val p = Runtime.getRuntime().exec(arrayOf("sh", "$tmpDir/su", "-c",
                "echo APP_OK; grep -m1 '^Uid:' /proc/self/status"))
            try {
                val out = p.inputStream.bufferedReader().readText()
                val err = p.errorStream.bufferedReader().readText()
                p.waitFor()
                if (out.contains("APP_OK")) {
                    val auid = Regex("Uid:\\s+(\\d+)").find(out)?.groupValues?.get(1)?.toIntOrNull()
                    BridgeSelfTest.AppExec.Ok(auid)
                } else {
                    BridgeSelfTest.AppExec.NoRoundTrip((out + err).trim().take(220))
                }
            } finally {
                p.destroy()
            }
        } catch (e: Exception) {
            BridgeSelfTest.AppExec.Blocked(e.message?.take(160).orEmpty())
        }

        BridgeSelfTest(deployed && uid != null, tmpDir = tmpDir, deployed = deployed, uid = uid, appExec = appExec)
    }

    private fun runPrivilegedCapture(cmd: Array<String>): Triple<Int, String, String> {
        val result = ShizukuProcessUtils.runPrivilegedCapture(cmd, joinTimeoutMs = 1500)
        return Triple(result.exitCode, result.stdout, result.stderr)
    }

    private fun executePrivileged(cmd: Array<String>): Boolean {
        if (!Shizuku.pingBinder()) {
            Timber.w("RootCompatHelper: Shizuku binder not available, skipping command")
            return false
        }
        return ShizukuProcessUtils.runPrivilegedCapture(cmd, joinTimeoutMs = 500).exitCode == 0
    }
}
