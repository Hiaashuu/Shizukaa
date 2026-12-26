package af.shizuku.manager.utils

import af.shizuku.common.util.BootCriticalPackages
import af.shizuku.manager.admin.DhizukuAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import timber.log.Timber

object DpmAppHider {
    private fun dpm(context: Context): DevicePolicyManager? = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager

    private fun admin(context: Context) = ComponentName(context, DhizukuAdminReceiver::class.java)

    @JvmStatic
    fun isAvailable(context: Context): Boolean =
        runCatching {
            val dpm = dpm(context) ?: return false
            dpm.isDeviceOwnerApp(context.packageName) || dpm.isProfileOwnerApp(context.packageName)
        }.getOrDefault(false)

    @JvmStatic
    fun isFrozen(
        context: Context,
        packageName: String,
    ): Boolean =
        runCatching {
            dpm(context)?.isPackageSuspended(admin(context), packageName) == true
        }.getOrDefault(false)

    @JvmStatic
    fun setFrozen(
        context: Context,
        packageName: String,
        frozen: Boolean,
    ): Boolean {
        if (frozen && isBootCritical(context, packageName)) {
            Timber.w("DPM freeze refused for %s: boot-critical system package", packageName)
            return false
        }
        return try {

            dpm(context)?.setPackagesSuspended(admin(context), arrayOf(packageName), frozen)?.isEmpty() == true
        } catch (e: Exception) {
            Timber.w(e, "DPM setPackagesSuspended(%s, %b) failed", packageName, frozen)
            false
        }
    }

    private fun isBootCritical(
        context: Context,
        packageName: String,
    ): Boolean {
        val info = runCatching { context.packageManager.getApplicationInfo(packageName, 0) }.getOrNull()
        return BootCriticalPackages.isBootCritical(packageName, info)
    }
}
