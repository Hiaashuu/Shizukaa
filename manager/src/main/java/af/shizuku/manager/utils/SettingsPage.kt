package af.shizuku.manager.utils

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.TileService
import timber.log.Timber

sealed class SettingsPage(
    private val action: String,
    private val fragmentArg: String? = null,
) {
    sealed class Developer(
        action: String = Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS,
        fragmentArg: String? = null,
    ) : SettingsPage(action, fragmentArg) {
        object Options : Developer()

        object HighlightUsbDebugging : Developer(fragmentArg = "enable_adb")

        object HighlightWirelessDebugging : Developer(fragmentArg = "toggle_adb_wireless")

        object WirelessDebugging : Developer() {

            private val MIUI_BRANDS = setOf("xiaomi", "redmi", "poco")

            override fun buildIntent(context: Context): Intent {
                if (Build.BRAND.lowercase() in MIUI_BRANDS) {

                    return HighlightWirelessDebugging.buildIntent(context)
                }

                return Intent(TileService.ACTION_QS_TILE_PREFERENCES).apply {
                    val packageName = "com.android.settings"
                    setPackage(packageName)
                    putExtra(
                        Intent.EXTRA_COMPONENT_NAME,
                        ComponentName(
                            packageName,
                            "com.android.settings.development.qstile.DevelopmentTiles\$WirelessDebugging",
                        ),
                    )
                    addFlags(defaultFlags)
                }
            }

            override fun launch(context: Context) {
                runCatching {
                    context.startActivity(buildIntent(context))
                }.recoverCatching {

                    HighlightWirelessDebugging.launch(context)
                }.recoverCatching {

                    Options.launch(context)
                }.onFailure { e ->
                    Timber.tag("SettingsUtils").w("Failed to start Settings activity (${e.javaClass.simpleName}): ${e.message}")
                }
            }
        }
    }

    sealed class Notifications(
        action: String = Settings.ACTION_APP_NOTIFICATION_SETTINGS,
        fragmentArg: String? = null,
    ) : SettingsPage(action, fragmentArg) {
        override fun buildIntent(context: Context): Intent =
            super.buildIntent(context).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }

        object NotificationSettings : Notifications()
    }

    object InternetPanel : SettingsPage(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)

    object Accessibility : SettingsPage(Settings.ACTION_ACCESSIBILITY_SETTINGS)

    object ThemedIcons : SettingsPage(Settings.ACTION_HOME_SETTINGS) {
        override fun launch(context: Context) {
            runCatching {
                super.launch(context)
            }.recoverCatching {
                val intent = Intent(Settings.ACTION_SETTINGS).apply { flags = defaultFlags }
                context.startActivity(intent)
            }.onFailure { Timber.w(it, "Unable to open any Settings page for themed icons") }
        }
    }

    object Samsung {
        object AutoBlocker : SettingsPage("android.settings.SECURITY_ADVANCED_SETTINGS") {
            override fun launch(context: Context) {
                runCatching {

                    val intent =
                        Intent().apply {
                            setComponent(ComponentName("com.samsung.android.rampart", "com.samsung.android.rampart.ui.MainSettingActivity"))
                            flags = defaultFlags
                        }
                    context.startActivity(intent)
                }.recoverCatching {
                    val intent =
                        Intent("com.samsung.android.settings.AUTO_BLOCKER").apply {
                            flags = defaultFlags
                        }
                    context.startActivity(intent)
                }.recoverCatching {
                    val intent =
                        Intent().apply {
                            setComponent(ComponentName("com.android.settings", "com.samsung.android.settings.autoblocker.AutoBlockerSettingsActivity"))
                            flags = defaultFlags
                        }
                    context.startActivity(intent)
                }.recoverCatching {
                    val intent =
                        Intent("android.settings.SECURITY_ADVANCED_SETTINGS").apply {
                            flags = defaultFlags
                        }
                    context.startActivity(intent)
                }.recoverCatching {
                    val intent =
                        Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                            flags = defaultFlags
                        }
                    context.startActivity(intent)
                }.onFailure { e ->
                    Timber.tag("SettingsUtils").w("Failed to start AutoBlocker Settings activity: ${e.message}")
                }
            }
        }

        object DeviceCareBattery : SettingsPage("com.samsung.android.sm.ACTION_BATTERY") {
            override fun launch(context: Context) {
                runCatching {

                    val intent =
                        Intent("com.samsung.android.sm.ACTION_BATTERY").apply {
                            setComponent(ComponentName("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity"))
                            flags = defaultFlags
                        }
                    context.startActivity(intent)
                }.recoverCatching {

                    val intent =
                        Intent("com.samsung.android.sm.ACTION_BATTERY").apply {
                            setComponent(ComponentName("com.samsung.android.lool", "com.samsung.android.sm.ui.battery.BatteryActivity"))
                            flags = defaultFlags
                        }
                    context.startActivity(intent)
                }.onFailure {
                    super.launch(context)
                }
            }
        }

        object BackgroundUsageLimits : SettingsPage("com.samsung.android.sm.ACTION_OPEN_CHECKABLE_LISTACTIVITY") {
            override fun launch(context: Context) {
                runCatching {

                    val intent =
                        Intent("com.samsung.android.sm.ACTION_OPEN_CHECKABLE_LISTACTIVITY").apply {
                            setComponent(ComponentName("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.usage.CheckableAppListActivity"))
                            putExtra("activity_type", 2)
                            flags = defaultFlags
                        }
                    context.startActivity(intent)
                }.recoverCatching {

                    val intent =
                        Intent("com.samsung.android.sm.ACTION_BACKGROUND_USAGE_LIMITS").apply {
                            setComponent(ComponentName("com.samsung.android.lool", "com.samsung.android.sm.ui.battery.BackgroundUsageLimitsActivity"))
                            flags = defaultFlags
                        }
                    context.startActivity(intent)
                }.onFailure {

                    DeviceCareBattery.launch(context)
                }
            }
        }
    }

    object Oppo {

        object BatterySettings : SettingsPage(Settings.ACTION_APPLICATION_DETAILS_SETTINGS) {
            override fun buildIntent(context: Context): Intent =
                super.buildIntent(context).apply {
                    data = android.net.Uri.parse("package:${context.packageName}")
                }

            override fun launch(context: Context) {
                runCatching {

                    val intent =
                        Intent().apply {
                            setClassName("com.oplus.battery", "com.oplus.battery.ui.app_manage.AppPowerManagerActivity")
                            putExtra("package_name", context.packageName)
                            flags = defaultFlags
                        }
                    context.startActivity(intent)
                }.recoverCatching {

                    val intent =
                        Intent().apply {
                            setClassName("com.coloros.phonemanager", "com.coloros.phonemanager.feature.battery.PerAppBatteryPowerActivity")
                            putExtra("package_name", context.packageName)
                            flags = defaultFlags
                        }
                    context.startActivity(intent)
                }.recoverCatching {

                    val intent =
                        Intent("com.coloros.powermanager.action.APP_POWER_MANAGER").apply {
                            flags = defaultFlags
                        }
                    context.startActivity(intent)
                }.recoverCatching {

                    super.launch(context)
                }.onFailure { e ->
                    Timber.tag("SettingsUtils").w("Failed to open Oppo/OnePlus battery settings: ${e.message}")
                }
            }
        }
    }

    object TCL {

        object AutoStart : SettingsPage(Settings.ACTION_APPLICATION_DETAILS_SETTINGS) {
            override fun buildIntent(context: Context): Intent =
                super.buildIntent(context).apply {
                    data = android.net.Uri.parse("package:${context.packageName}")
                }

            override fun launch(context: Context) {
                runCatching {

                    val intent =
                        Intent().apply {
                            setClassName("com.tcl.systemmanager", "com.tcl.systemmanager.ui.autorun.AutoRunActivity")
                            flags = defaultFlags
                        }
                    context.startActivity(intent)
                }.recoverCatching {

                    val intent =
                        Intent().apply {
                            setClassName("com.tcl.systemmanager", "com.tcl.systemmanager.MainActivity")
                            flags = defaultFlags
                        }
                    context.startActivity(intent)
                }.recoverCatching {

                    super.launch(context)
                }.onFailure { e ->
                    Timber.tag("SettingsUtils").w("Failed to open TCL auto-start settings: ${e.message}")
                }
            }
        }
    }

    object Xiaomi {

        object BatterySettings : SettingsPage(Settings.ACTION_APPLICATION_DETAILS_SETTINGS) {
            override fun buildIntent(context: Context): Intent =
                super.buildIntent(context).apply {
                    data = android.net.Uri.parse("package:${context.packageName}")
                }

            override fun launch(context: Context) {
                runCatching {

                    val intent =
                        Intent().apply {
                            setClassName("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HoldApplicationsDetailActivity")
                            putExtra("package_name", context.packageName)
                            putExtra("package_label", context.getString(af.shizuku.manager.R.string.app_name))
                            flags = defaultFlags
                        }
                    context.startActivity(intent)
                }.recoverCatching {

                    val intent =
                        Intent("miui.intent.action.APP_PERM_EDITOR").apply {
                            setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.AppPermissionsEditorActivity")
                            putExtra("extra_pkgname", context.packageName)
                            flags = defaultFlags
                        }
                    context.startActivity(intent)
                }.recoverCatching {

                    super.launch(context)
                }.onFailure { e ->
                    Timber.tag("SettingsUtils").w("Failed to open Xiaomi battery settings: ${e.message}")
                }
            }
        }
    }

    protected val defaultFlags =
        Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_NO_HISTORY or
            Intent.FLAG_ACTIVITY_CLEAR_TASK or
            Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS

    open fun buildIntent(context: Context): Intent =
        Intent(action).apply {
            fragmentArg?.let {
                val fragmentArgKey = ":settings:fragment_args_key"
                putExtra(fragmentArgKey, it)
            }
            flags = defaultFlags
        }

    open fun launch(context: Context) {
        runCatching {
            context.startActivity(buildIntent(context))
        }.onFailure { e ->

            Timber.tag("SettingsUtils").w("Failed to start Settings activity (${e.javaClass.simpleName}): ${e.message}")
        }
    }
}
