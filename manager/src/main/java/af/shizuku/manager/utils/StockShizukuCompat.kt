package af.shizuku.manager.utils

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

object StockShizukuCompat {
    const val PACKAGE = "moe.shizuku.privileged.api"

    fun isPackageOccupiedByDifferentSigner(context: Context): Boolean {
        if (context.packageName == PACKAGE) return false
        return try {
            val ownSignatures = getSigningCertificates(context, context.packageName) ?: return false
            val targetSignatures = getSigningCertificates(context, PACKAGE) ?: return false
            ownSignatures.intersect(targetSignatures).isEmpty()
        } catch (_: Exception) {
            false
        }
    }

    private fun getSigningCertificates(
        context: Context,
        packageName: String,
    ): Set<String>? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = context.packageManager.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                val signingInfo = info.signingInfo ?: return null
                val sigs = if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners else signingInfo.signingCertificateHistory
                sigs.map { it.toByteArray().toHexString() }.toSet()
            } else {
                @Suppress("DEPRECATION")
                val info = context.packageManager.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
                @Suppress("DEPRECATION")
                info.signatures?.map { it.toByteArray().toHexString() }?.toSet()
            }
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }

    private fun ByteArray.toHexString(): String = joinToString("") { "%02x".format(it) }

    fun isInstalled(context: Context): Boolean {

        if (context.packageName == PACKAGE) return false
        return try {
            context.packageManager.getPackageInfo(PACKAGE, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    fun isCompatAppInstalled(context: Context): Boolean {

        if (context.packageName == PACKAGE) return true

        if (!isInstalled(context)) return false
        return !isPackageOccupiedByDifferentSigner(context)
    }

    fun isStockShizukuInstalled(context: Context): Boolean = isInstalled(context) && !isCompatAppInstalled(context)

    fun launch(context: Context): Boolean {
        return try {
            val intent = context.packageManager.getLaunchIntentForPackage(PACKAGE) ?: return false
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun isOriginalRunning(): Boolean {

        if (af.shizuku.manager.BuildConfig.APPLICATION_ID == PACKAGE) return false
        if (!rikka.shizuku.Shizuku.pingBinder()) return false
        var process: Process? = null
        return try {

            process = rikka.shizuku.Shizuku.newProcess(arrayOf("sh", "-c", "ps -A | grep shizuku_server"), null, null)
                ?: return false
            java.io.BufferedReader(java.io.InputStreamReader(process.inputStream)).use { reader ->
                var line: String?
                var isOriginal = false
                while (reader.readLine().also { line = it } != null) {
                    if (line?.contains("moe.shizuku.privileged.api") == true) {
                        isOriginal = true
                        break
                    }
                }
                isOriginal
            }
        } catch (e: Exception) {

            if (e is IllegalArgumentException && e.message?.contains("moe.shizuku.manager.permission.API_V23") == true) {
                return true
            }
            false
        } finally {

            try {
                process?.destroy()
            } catch (_: Exception) {
            }
        }
    }
}
