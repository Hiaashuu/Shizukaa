package af.shizuku.manager.automation

import af.shizuku.manager.ShizukuSettings
import android.content.Context
import timber.log.Timber

class NetworkFirewallRule : AutomationRule {
    override val name: String = "Network Firewall Rule"
    private var trusted: Boolean = false

    override fun evaluate(
        event: AutomationEvent,
        context: Context,
    ): Boolean {
        if (event !is NetworkEvent) return false

        trusted = event.isWifiConnected && event.ssid != null && event.ssid in ShizukuSettings.getTrustedNetworksSet()
        return trusted != ShizukuSettings.isOnTrustedNetwork()
    }

    override fun execute(context: Context) {
        Timber.i(if (trusted) "Trusted network detected, relaxing Binder Firewall" else "Untrusted (or no) network detected")
        ShizukuSettings.setOnTrustedNetwork(trusted)
        ShizukuSettings.syncAllPlusFeaturesToServer()
    }
}

class AppAutoHideRule : AutomationRule {
    override val name: String = "App Auto-Hide Rule"
    private var currentApp: String? = null

    override fun evaluate(
        event: AutomationEvent,
        context: Context,
    ): Boolean {
        if (event is ForegroundAppEvent && currentApp != event.packageName) {
            currentApp = event.packageName
            return true
        }
        return false
    }

    override fun execute(context: Context) {
        val app = currentApp ?: return
        Timber.i("Foreground app changed to %s, recomputing effective ShadowBinder hidden packages", app)
        ShizukuSettings.pushShadowHiddenPackagesToServer(app)
    }
}

class AppSpecificProfileRule : AutomationRule {
    override val name: String = "App Specific Profile Rule"
    private var override: Boolean? = null

    override fun evaluate(
        event: AutomationEvent,
        context: Context,
    ): Boolean {
        if (event !is ForegroundAppEvent) return false
        override =
            runCatching {
                org.json
                    .JSONObject(ShizukuSettings.getAutomationAppProfilesJson())
                    .optJSONObject(event.packageName)
                    ?.optBoolean("binder_firewall", false)
            }.getOrNull()
        return override != ShizukuSettings.getAppFirewallOverride()
    }

    override fun execute(context: Context) {
        Timber.i("AppSpecificProfileRule: binder_firewall override=%s", override)
        ShizukuSettings.setAppFirewallOverride(override)
        ShizukuSettings.syncAllPlusFeaturesToServer()
    }
}

fun registerDefaultRules() {
    AutomationEngine.registerRule(NetworkFirewallRule())
    AutomationEngine.registerRule(AppAutoHideRule())
    AutomationEngine.registerRule(AppSpecificProfileRule())
}
