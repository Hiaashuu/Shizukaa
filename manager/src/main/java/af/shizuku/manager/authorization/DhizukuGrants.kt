package af.shizuku.manager.authorization

import af.shizuku.manager.ShizukuApplication
import android.content.SharedPreferences
import rikka.shizuku.Shizuku

object DhizukuGrants {
    private const val FILE = "dhizuku_grants"
    private const val KEY = "granted"

    private val prefs: SharedPreferences
        get() =
            ShizukuApplication.appContext
                .createDeviceProtectedStorageContext()
                .getSharedPreferences(FILE, android.content.Context.MODE_PRIVATE)

    private fun entry(
        packageName: String,
        uid: Int,
    ): String {
        val installed =
            try {
                ShizukuApplication.appContext.packageManager
                    .getPackageInfo(packageName, 0)
                    .firstInstallTime
            } catch (_: Exception) {
                -1L
            }
        return "$uid:$packageName:$installed"
    }

    private fun stored(
        packageName: String,
        uid: Int,
    ) = entry(packageName, uid) in prefs.getStringSet(KEY, emptySet()).orEmpty()

    fun isGranted(
        packageName: String,
        uid: Int,
    ): Boolean {
        if (packageName.isEmpty()) return false
        if (stored(packageName, uid)) return true
        val viaShizuku =
            try {
                Shizuku.pingBinder() && AuthorizationManager.granted(packageName, uid)
            } catch (_: Throwable) {
                false
            }
        if (viaShizuku) grant(packageName, uid)
        return viaShizuku
    }

    @Synchronized
    fun grant(
        packageName: String,
        uid: Int,
    ) {
        val set = prefs.getStringSet(KEY, emptySet()).orEmpty().toMutableSet()
        if (set.add(entry(packageName, uid))) prefs.edit().putStringSet(KEY, set).commit()
    }

    fun all(): List<Pair<String, Int>> =
        prefs
            .getStringSet(KEY, emptySet())
            .orEmpty()
            .mapNotNull { e ->
                val parts = e.split(':', limit = 3)
                val uid = parts.getOrNull(0)?.toIntOrNull() ?: return@mapNotNull null
                val pkg = parts.getOrNull(1) ?: return@mapNotNull null
                (pkg to uid).takeIf { entry(pkg, uid) == e }
            }.distinct()

    @Synchronized
    fun revoke(
        packageName: String,
        uid: Int,
    ) {

        val prefix = "$uid:$packageName:"
        val set = prefs.getStringSet(KEY, emptySet()).orEmpty().toMutableSet()
        if (set.removeAll { it.startsWith(prefix) }) prefs.edit().putStringSet(KEY, set).commit()
    }
}
