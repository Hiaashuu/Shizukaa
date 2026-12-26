package af.shizuku.manager.automation

import af.shizuku.manager.ShizukuSettings
import android.Manifest.permission.WRITE_SECURE_SETTINGS
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import timber.log.Timber

object AICoreAccessibilityHealer {
    fun reenableIfNeeded(context: Context) {
        try {

            if (!ShizukuSettings.isAICorePlusEnabled()) return
            if (!ShizukuSettings.isAICoreAccessibilityUserEnabled()) return

            if (context.checkSelfPermission(WRITE_SECURE_SETTINGS) != PackageManager.PERMISSION_GRANTED) return

            val target = ComponentName(context, AICorePlusService::class.java)
            if (isServiceEnabled(context, target)) return

            val current =
                Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                )
            val flattened = target.flattenToString()
            val updated = if (current.isNullOrEmpty()) flattened else "$current:$flattened"

            Settings.Secure.putString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                updated,
            )

            Settings.Secure.putString(context.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, "1")

            Timber.i("Re-enabled AICore+ accessibility service after OEM disabled it (#320)")
        } catch (e: Exception) {

            Timber.w(e, "AICore+ accessibility self-heal failed")
        }
    }

    fun recordBaseline(context: Context) {
        try {
            ShizukuSettings.recordAICoreAccessibilityBaselineIfNeeded(
                isServiceEnabled(context, ComponentName(context, AICorePlusService::class.java)),
            )
        } catch (e: Exception) {
            Timber.w(e, "AICore+ accessibility baseline failed")
        }
    }

    private fun isServiceEnabled(
        context: Context,
        target: ComponentName,
    ): Boolean {
        val enabled =
            Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ) ?: return false

        return enabled.split(':').any { ComponentName.unflattenFromString(it) == target }
    }
}
