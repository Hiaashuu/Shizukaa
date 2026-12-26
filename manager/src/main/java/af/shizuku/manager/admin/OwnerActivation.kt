package af.shizuku.manager.admin

import af.shizuku.manager.ShizukuSettings
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import rikka.shizuku.Shizuku
import timber.log.Timber

object OwnerActivation {

    private const val KEY_SETUP_FLIP_USER = "owner_activation_setup_flip_user"

    private const val KEY_BASELINE = "owner_activation_baseline"

    private val PROFILE_RESTRICTIONS = listOf("no_add_managed_profile", "no_add_clone_profile", "no_add_private_profile", "no_add_user")
    private const val KNOX_FLAG = "persist.sys.knox.device_owner"

    class Result(
        val output: String,

        val backupOn: Boolean?,
    )

    enum class Mode { DEVICE_OWNER, PROFILE_OWNER }

    fun component(context: Context) = ComponentName(context, DhizukuAdminReceiver::class.java)

    fun serverCanActivate(): Boolean = runCatching { Shizuku.pingBinder() && Shizuku.getUid().let { it == 0 || it == 2000 } }.getOrDefault(false)

    fun otherUsers(): List<String>? {
        val (code, out) = runServerShell("pm list users")
        if (code != 0) return null
        return parseOtherUsers(out, android.os.Process.myUid() / 100000)
    }

    internal fun parseOtherUsers(
        out: String,
        me: Int,
    ): List<String>? {
        val users =
            Regex("""UserInfo\{(\d+):([^:}]*)""").findAll(out).map { it.groupValues[1].toInt() to it.groupValues[2] }.toList()
        if (users.isEmpty()) return null
        return users.filter { it.first != me }.map { (id, name) -> "${name.ifBlank { "User" }} ($id)" }
    }

    fun activate(
        context: Context,
        mode: Mode,
    ): Result {
        val flat = component(context).flattenToShortString()
        val user = android.os.Process.myUid() / 100000
        val command =
            when (mode) {
                Mode.DEVICE_OWNER -> "dpm set-device-owner $flat"
                Mode.PROFILE_OWNER -> "dpm set-profile-owner --user $user $flat"
            }
        val before = currentLimits(context)
        val output = withSetupIncomplete(context) { runServerShell(command).second }
        if (!isOwner(context)) return Result(output, null)
        ShizukuSettings
            .getPreferences()
            ?.edit()
            ?.putStringSet(KEY_BASELINE, before.toSet())
            ?.apply()
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        runCatching { dpm.setBackupServiceEnabled(component(context), true) }
            .onFailure { Timber.w(it, "setBackupServiceEnabled after activation failed") }

        val backupOn = runCatching { dpm.isBackupServiceEnabled(component(context)) }.getOrDefault(true)
        return Result(output, backupOn)
    }

    fun leftoverLimits(context: Context): List<String> {
        val baseline = ShizukuSettings.getPreferences()?.getStringSet(KEY_BASELINE, null) ?: emptySet()
        return currentLimits(context).filter { it !in baseline }
    }

    fun clearBaseline() {
        ShizukuSettings
            .getPreferences()
            ?.edit()
            ?.remove(KEY_BASELINE)
            ?.apply()
    }

    private fun currentLimits(context: Context): List<String> {
        val um = context.getSystemService(Context.USER_SERVICE) as android.os.UserManager
        val restrictions = PROFILE_RESTRICTIONS.filter { runCatching { um.hasUserRestriction(it) }.getOrDefault(false) }
        val knox = runServerShell("getprop $KNOX_FLAG").second.trim() == "true"
        return restrictions + listOfNotNull(KNOX_FLAG.takeIf { knox })
    }

    fun isOwner(context: Context): Boolean =
        runCatching {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            dpm.isDeviceOwnerApp(context.packageName) || dpm.isProfileOwnerApp(context.packageName)
        }.getOrDefault(false)

    fun recoverStuckSetup(context: Context) {
        val prefs = ShizukuSettings.getPreferences() ?: return
        val user = prefs.getInt(KEY_SETUP_FLIP_USER, -1)
        if (user < 0) return
        val (code, _) = runServerShell("settings --user $user put secure user_setup_complete 1")
        if (code != 0) return
        forceUpdateUserSetupComplete(user)
        prefs.edit().remove(KEY_SETUP_FLIP_USER).apply()
        Timber.w("Restored user_setup_complete for user %d after an interrupted owner activation", user)
    }

    private fun <T> withSetupIncomplete(
        context: Context,
        block: () -> T,
    ): T {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return block()
        val user = android.os.Process.myUid() / 100000
        val (_, current) = runServerShell("settings --user $user get secure user_setup_complete")
        if (current.trim() != "1") return block()
        val prefs = ShizukuSettings.getPreferences()

        prefs?.edit()?.putInt(KEY_SETUP_FLIP_USER, user)?.commit()
        if (runServerShell("settings --user $user put secure user_setup_complete 0").first != 0) {
            prefs?.edit()?.remove(KEY_SETUP_FLIP_USER)?.apply()
            return block()
        }
        forceUpdateUserSetupComplete(user)
        try {
            return block()
        } finally {
            if (runServerShell("settings --user $user put secure user_setup_complete 1").first == 0) {
                prefs?.edit()?.remove(KEY_SETUP_FLIP_USER)?.apply()
            }
            forceUpdateUserSetupComplete(user)
        }
    }

    private fun forceUpdateUserSetupComplete(user: Int) {
        runCatching {
            val binder = rikka.shizuku.SystemServiceHelper.getSystemService(Context.DEVICE_POLICY_SERVICE) ?: return
            val service =
                Class
                    .forName("android.app.admin.IDevicePolicyManager\$Stub")
                    .getMethod("asInterface", android.os.IBinder::class.java)
                    .invoke(null, rikka.shizuku.ShizukuBinderWrapper(binder))
            val iface = Class.forName("android.app.admin.IDevicePolicyManager")
            runCatching { iface.getMethod("forceUpdateUserSetupComplete", Int::class.javaPrimitiveType).invoke(service, user) }
                .getOrElse { iface.getMethod("forceUpdateUserSetupComplete").invoke(service) }
        }.onFailure { Timber.w(it, "forceUpdateUserSetupComplete failed") }
    }

    @Suppress("DEPRECATION")
    private fun runServerShell(command: String): Pair<Int, String> =
        try {
            val proc = Shizuku.newProcess(arrayOf("sh", "-c", "$command 2>&1"), null, null)
            val out = StringBuilder()
            val reader =
                Thread {
                    runCatching { out.append(proc.inputStream.bufferedReader().use { it.readText() }) }
                }.apply {
                    isDaemon = true
                    start()
                }
            val finished = proc.waitForTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
            if (!finished) proc.destroy()
            reader.join(2_000)
            (if (finished) proc.exitValue() else -1) to out.toString().trim()
        } catch (e: Exception) {
            -1 to (e.message ?: e.javaClass.simpleName)
        }
}
