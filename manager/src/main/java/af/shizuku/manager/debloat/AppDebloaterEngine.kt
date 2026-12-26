package af.shizuku.manager.debloat

import af.shizuku.manager.ShizukuSettings
import af.shizuku.manager.utils.DeviceOptimizer
import af.shizuku.manager.utils.ShizukuStateMachine
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import org.json.JSONObject

object AppDebloaterEngine {
    enum class RiskTier { SAFE, CAUTION, CRITICAL }

    enum class DebloatAction { DISABLED, UNINSTALLED }

    data class DebloatApp(
        val packageName: String,
        val label: String,
        val isSystemApp: Boolean,
        val isEnabled: Boolean,
        val isInstalled: Boolean,
        val riskTier: RiskTier,
        val riskReason: String,
        val appInfo: ApplicationInfo?,
        val recordedAction: DebloatAction?,
    )

    data class CommandResult(
        val success: Boolean,
        val message: String,
    )

    private const val PREF_HISTORY_KEY = "app_debloat_history_json"

    private val CRITICAL_PACKAGES = setOf(
        "android",
        "com.android.systemui",
        "com.android.settings",
        "com.android.phone",
        "com.android.providers.settings",
        "com.android.providers.telephony",
        "com.android.providers.contacts",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.webview",
        "com.google.android.webview",
        "com.android.networkstack",
        "com.google.android.networkstack",
        "com.android.keychain",
        "com.android.shell",
        "com.android.inputmethod.latin",
        "com.google.android.inputmethod.latin",
        "com.android.launcher3",
    )

    private val CAUTION_PACKAGES = setOf(
        "com.google.android.gms",
        "com.android.vending",
        "com.google.android.gsf",
        "com.google.android.dialer",
        "com.google.android.apps.messaging",
        "com.google.android.contacts",
        "com.android.camera",
        "com.android.camera2",
    )

    private val SAFE_BLOAT_KEYWORDS = listOf(
        "facebook",
        "meta.appmanager",
        "meta.services",
        "meta.system",
        "netflix.partner",
        "spotify.music",
        "microsoft.appmanager",
        "linkedin",
        "tiktok",
        "ironsource",
        "aura.oobe",
        "dti.ignite",
        "carrier",
        "verizon",
        "att.",
        "tmobile",
        "sprint",
        "demo",
        "analytics",
        "telemetry",
        "feedback",
        "partnerbookmarks",
        "preinstall",
        "bloat",
        "gamehub",
        "gamespace",
        "heytap.browser",
        "coloros.browser",
        "miui.analytics",
        "miui.msa",
        "samsung.android.game",
        "samsung.android.bixby",
        "samsung.android.app.spage",
    )

    fun isServiceReady(): Boolean = ShizukuStateMachine.isRunning()

    fun loadApps(context: Context): List<DebloatApp> {
        val pm = context.packageManager
        val selfPkg = context.packageName

        val launcherPkg = runCatching {
            val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            pm.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        }.getOrNull()

        val flags = PackageManager.MATCH_UNINSTALLED_PACKAGES or PackageManager.MATCH_DISABLED_COMPONENTS
        val installedInfos = runCatching {
            pm.getInstalledApplications(flags)
        }.getOrDefault(emptyList())

        val history = loadHistory(context)
        val infoMap = installedInfos.associateBy { it.packageName }
        val allPackages = (infoMap.keys + history.keys).distinct()

        return allPackages.mapNotNull { pkg ->
            if (pkg == selfPkg) return@mapNotNull null
            val info = infoMap[pkg]
            val hist = history[pkg]

            val isInstalled = info != null && (info.flags and ApplicationInfo.FLAG_INSTALLED) != 0
            val isSystem = info?.let {
                (it.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
                    (it.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
            } ?: (hist != null)
            val isEnabled = info?.enabled ?: false
            val label = info?.let {
                runCatching { pm.getApplicationLabel(it).toString() }.getOrNull()
            } ?: hist?.first ?: pkg

            val (tier, reason) = classifyRisk(
                pkg = pkg,
                isSystem = isSystem,
                isLauncher = pkg == launcherPkg,
            )

            DebloatApp(
                packageName = pkg,
                label = label,
                isSystemApp = isSystem,
                isEnabled = isEnabled,
                isInstalled = isInstalled,
                riskTier = tier,
                riskReason = reason,
                appInfo = info,
                recordedAction = hist?.second,
            )
        }.sortedWith(
            compareBy<DebloatApp> { it.isInstalled && it.isEnabled }
                .thenBy { it.riskTier.ordinal }
                .thenBy { it.label.lowercase() },
        )
    }

    private fun classifyRisk(
        pkg: String,
        isSystem: Boolean,
        isLauncher: Boolean,
    ): Pair<RiskTier, String> {
        if (pkg in CRITICAL_PACKAGES || isLauncher) {
            return RiskTier.CRITICAL to if (isLauncher) {
                "Active home launcher — protected to prevent losing your home screen."
            } else {
                "Core Android component — protected to prevent boot-loops or system crashes."
            }
        }
        val lower = pkg.lowercase()
        if (SAFE_BLOAT_KEYWORDS.any { lower.contains(it) }) {
            return RiskTier.SAFE to "Common OEM, carrier, or promotional bloatware."
        }
        if (pkg in CAUTION_PACKAGES || lower.startsWith("com.android.providers.") || lower.contains("account")) {
            return RiskTier.CAUTION to "System service or provider — removing may affect sync, store, or device features."
        }
        return if (isSystem) {
            RiskTier.CAUTION to "Preinstalled system app — disable first to test before uninstalling."
        } else {
            RiskTier.SAFE to "User-installed application."
        }
    }

    private fun runShellOutput(cmd: String): String? {
        if (ShizukuStateMachine.isRunning()) {
            val out = runCatching {
                val proc = rikka.shizuku.Shizuku.newProcess(arrayOf("sh", "-c", "$cmd 2>&1"), null, null)
                    ?: return@runCatching null
                val text = proc.inputStream.bufferedReader().use { it.readText() }
                proc.waitFor()
                text
            }.getOrNull()
            if (out != null) return out
        }
        return runCatching {
            val res = com.topjohnwu.superuser.Shell.cmd(cmd).exec()
            (res.out + res.err).joinToString("\n")
        }.getOrNull()
    }

    fun disableApp(context: Context, app: DebloatApp): CommandResult {
        if (app.riskTier == RiskTier.CRITICAL) {
            return CommandResult(false, "Protected core package cannot be disabled.")
        }
        val out = runShellOutput("pm disable-user --user 0 ${app.packageName}")
        val ok = out != null &&
            (out.contains("new state: disabled", ignoreCase = true) ||
                (out.contains("disabled", ignoreCase = true) && !out.contains("Exception", ignoreCase = true)) ||
                out.isBlank())
        if (ok) {
            recordHistory(context, app.packageName, app.label, DebloatAction.DISABLED)
            return CommandResult(true, "Disabled ${app.label}")
        }

        val hideOut = runShellOutput("pm hide ${app.packageName}")
        if (hideOut != null &&
            ((hideOut.contains("true", ignoreCase = true) && !hideOut.contains("Exception", ignoreCase = true)) ||
                hideOut.contains("hidden", ignoreCase = true))
        ) {
            recordHistory(context, app.packageName, app.label, DebloatAction.DISABLED)
            return CommandResult(true, "Hid ${app.label}")
        }

        val suspendOut = runShellOutput("pm suspend --user 0 ${app.packageName}")
        if (suspendOut != null &&
            (suspendOut.contains("suspended", ignoreCase = true) && !suspendOut.contains("Exception", ignoreCase = true))
        ) {
            recordHistory(context, app.packageName, app.label, DebloatAction.DISABLED)
            return CommandResult(true, "Suspended ${app.label}")
        }

        return CommandResult(false, out?.trim()?.ifBlank { "Failed to disable ${app.label}" } ?: "Shizukaa service unavailable")
    }

    fun enableApp(context: Context, app: DebloatApp): CommandResult {
        val out = runShellOutput("pm enable ${app.packageName}")
        val unhideOut = runShellOutput("pm unhide ${app.packageName}")
        val unsuspendOut = runShellOutput("pm unsuspend --user 0 ${app.packageName}")
        val ok = (out != null && (out.contains("enabled", ignoreCase = true) || out.isBlank())) ||
            (unhideOut != null && unhideOut.contains("false", ignoreCase = true)) ||
            (unsuspendOut != null && unsuspendOut.contains("unsuspended", ignoreCase = true))
        if (ok) {
            removeHistory(context, app.packageName)
            return CommandResult(true, "Restored ${app.label}")
        }
        return CommandResult(false, out?.trim()?.ifBlank { "Failed to enable ${app.label}" } ?: "Shizukaa service unavailable")
    }

    fun uninstallForUser(context: Context, app: DebloatApp): CommandResult {
        if (app.riskTier == RiskTier.CRITICAL) {
            return CommandResult(false, "Protected core package cannot be uninstalled.")
        }
        var out = runShellOutput("pm uninstall --user 0 ${app.packageName}")
        var ok = out != null && out.contains("Success", ignoreCase = true)

        if (!ok && !app.isSystemApp) {
            out = runShellOutput("pm uninstall ${app.packageName}")
            ok = out != null && out.contains("Success", ignoreCase = true)
        }

        if (!ok && app.isSystemApp) {
            out = runShellOutput("pm uninstall -k --user 0 ${app.packageName}")
            ok = out != null && out.contains("Success", ignoreCase = true)
        }

        if (ok) {
            if (app.isSystemApp) {
                recordHistory(context, app.packageName, app.label, DebloatAction.UNINSTALLED)
            } else {
                removeHistory(context, app.packageName)
            }
            return CommandResult(true, "Uninstalled ${app.label} for user 0")
        }

        if (app.isSystemApp && out != null &&
            (out.contains("only root", ignoreCase = true) ||
                out.contains("not allowed", ignoreCase = true) ||
                out.contains("SecurityException", ignoreCase = true) ||
                out.contains("DELETE_FAILED", ignoreCase = true))
        ) {
            if (!app.isEnabled || app.recordedAction == DebloatAction.DISABLED) {
                return CommandResult(false, "Already disabled — Root required to permanently uninstall ${app.label}")
            }

            val disableOut = runShellOutput("pm disable-user --user 0 ${app.packageName}")
            if (disableOut != null &&
                (disableOut.contains("new state: disabled", ignoreCase = true) ||
                    (disableOut.contains("disabled", ignoreCase = true) && !disableOut.contains("Exception", ignoreCase = true)) ||
                    disableOut.isBlank())
            ) {
                recordHistory(context, app.packageName, app.label, DebloatAction.DISABLED)
                return CommandResult(true, "Protected from uninstall — disabled ${app.label} instead")
            }

            val hideOut = runShellOutput("pm hide ${app.packageName}")
            if (hideOut != null &&
                !hideOut.contains("Exception", ignoreCase = true) &&
                !hideOut.contains("Error", ignoreCase = true) &&
                !hideOut.contains("Failure", ignoreCase = true) &&
                (hideOut.contains("true", ignoreCase = true) || hideOut.contains("hidden", ignoreCase = true))
            ) {
                recordHistory(context, app.packageName, app.label, DebloatAction.DISABLED)
                return CommandResult(true, "Protected from uninstall — hid ${app.label} instead")
            }

            val suspendOut = runShellOutput("pm suspend --user 0 ${app.packageName}")
            if (suspendOut != null &&
                (suspendOut.contains("suspended", ignoreCase = true) && !suspendOut.contains("Exception", ignoreCase = true))
            ) {
                recordHistory(context, app.packageName, app.label, DebloatAction.DISABLED)
                return CommandResult(true, "Protected from uninstall — suspended ${app.label} instead")
            }

            return CommandResult(false, "Protected by OEM/Android — Root required to remove ${app.label}")
        }

        return CommandResult(false, out?.trim()?.ifBlank { "Failed to uninstall ${app.label}" } ?: "Shizukaa service unavailable")
    }

    fun reinstallSystemApp(context: Context, app: DebloatApp): CommandResult {
        var out = runShellOutput("cmd package install-existing ${app.packageName}")
        if (out == null || (!out.contains("installed", ignoreCase = true) && !out.contains("Success", ignoreCase = true))) {
            out = runShellOutput("pm install-existing --user 0 ${app.packageName}")
        }
        val ok = out != null && (out.contains("installed", ignoreCase = true) || out.contains("Success", ignoreCase = true))
        if (ok) {
            removeHistory(context, app.packageName)
            return CommandResult(true, "Reinstalled ${app.label}")
        }
        return CommandResult(false, out?.ifBlank { "Could not reinstall ${app.label}" } ?: "Shizukaa service unavailable")
    }

    fun restoreAll(context: Context, apps: List<DebloatApp>): Int {
        var restored = 0
        for (app in apps) {
            val res = if (!app.isInstalled && app.isSystemApp) {
                reinstallSystemApp(context, app)
            } else if (!app.isEnabled) {
                enableApp(context, app)
            } else {
                CommandResult(false, "")
            }
            if (res.success) restored++
        }
        return restored
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences("shizukaa_debloater", Context.MODE_PRIVATE)

    private fun loadHistory(context: Context): Map<String, Pair<String, DebloatAction>> {
        val raw = prefs(context).getString(PREF_HISTORY_KEY, null) ?: return emptyMap()
        return runCatching {
            val json = JSONObject(raw)
            val map = mutableMapOf<String, Pair<String, DebloatAction>>()
            json.keys().forEach { pkg ->
                val obj = json.optJSONObject(pkg) ?: return@forEach
                val label = obj.optString("label", pkg)
                val action = runCatching {
                    DebloatAction.valueOf(obj.optString("action", DebloatAction.DISABLED.name))
                }.getOrDefault(DebloatAction.DISABLED)
                map[pkg] = label to action
            }
            map
        }.getOrDefault(emptyMap())
    }

    private fun recordHistory(
        context: Context,
        pkg: String,
        label: String,
        action: DebloatAction,
    ) {
        val json = runCatching {
            JSONObject(prefs(context).getString(PREF_HISTORY_KEY, "{}") ?: "{}")
        }.getOrDefault(JSONObject())
        json.put(
            pkg,
            JSONObject().apply {
                put("label", label)
                put("action", action.name)
                put("ts", System.currentTimeMillis())
            },
        )
        prefs(context).edit().putString(PREF_HISTORY_KEY, json.toString()).apply()
    }

    private fun removeHistory(context: Context, pkg: String) {
        val json = runCatching {
            JSONObject(prefs(context).getString(PREF_HISTORY_KEY, "{}") ?: "{}")
        }.getOrDefault(JSONObject())
        if (json.has(pkg)) {
            json.remove(pkg)
            prefs(context).edit().putString(PREF_HISTORY_KEY, json.toString()).apply()
        }
    }
}
