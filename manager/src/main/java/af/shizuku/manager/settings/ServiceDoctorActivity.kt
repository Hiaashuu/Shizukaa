package af.shizuku.manager.settings

import af.shizuku.core.ui.AppActivity
import af.shizuku.core.ui.compose.AppTheme
import af.shizuku.manager.R
import af.shizuku.manager.ShizukuSettings
import af.shizuku.manager.adb.LocalNetworkPermission
import af.shizuku.manager.app.ThemeHelper
import af.shizuku.manager.database.RootCompatHelper
import af.shizuku.manager.doctor.ServiceDoctor
import af.shizuku.manager.doctor.WalletRepair
import af.shizuku.manager.home.tryEnableAccessibilityAutomatically
import af.shizuku.manager.knowledgebase.KnowledgebaseBottomSheet
import af.shizuku.manager.knowledgebase.KnowledgebaseRegistry
import af.shizuku.manager.ktx.overrideAppCloseTransition
import af.shizuku.manager.utils.DeviceOptimizer
import af.shizuku.manager.utils.EnvironmentUtils
import af.shizuku.manager.utils.HapticUtils
import af.shizuku.manager.utils.SettingsHelper
import af.shizuku.manager.utils.SettingsPage
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalContext
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import timber.log.Timber

class ServiceDoctorActivity : AppActivity() {
    private val uiState = mutableStateOf(ServiceDoctorUiState())

    // A fix that throws (a dead or foreign server mid-call) logs and leaves the screen up.
    private val serviceScope =
        CoroutineScope(
            SupervisorJob() + Dispatchers.Main +
                kotlinx.coroutines.CoroutineExceptionHandler { _, t -> timber.log.Timber.w(t, "Service Doctor fix failed") },
        )

    private val batteryOptimizationListener =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            runDiagnostics()
        }

    private val localNetworkPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            runDiagnostics()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        uiState.value = uiState.value.copy(
            adaptiveAutoHeal = ShizukuSettings.isAdaptiveDoctorAutoHealEnabled(),
            healPairingHelper = ShizukuSettings.isDoctorHealPairingHelperEnabled(),
            reportFailedFixes = ShizukuSettings.isDoctorReportFailedFixesEnabled(),
        )
        showHelperNotificationsLevel()

        setContent {
            val context = LocalContext.current
            AppTheme(
                isExpressiveMotion = ShizukuSettings.isExpressiveMotionScheme(),
                darkTheme = isSystemInDarkTheme(),
                isBlackNightTheme = ThemeHelper.isBlackNightTheme(context),
                isAmoledPlus = ShizukuSettings.isAmoledPlusEnabled(),
                isOneUi = ShizukuSettings.isOneUiThemeEnabled(),
                isBoldTypography = ShizukuSettings.isBoldTypographyEnabled(),
                isRoundedEdges = ShizukuSettings.isRoundedEdgesEnabled(),
            ) {
                ServiceDoctorScreen(
                    state = uiState.value,
                    onBackClick = { finish() },
                    onRerunClick = { runDiagnostics() },
                    onAutoHealClick = { chooseFixes() },
                    onToggleAdaptiveAutoHeal = { isChecked ->
                        ShizukuSettings.setAdaptiveDoctorAutoHealEnabled(isChecked)
                        uiState.value = uiState.value.copy(adaptiveAutoHeal = isChecked)
                        if (!isChecked) {
                            af.shizuku.manager.utils.ShizukuIssues
                                .clear(applicationContext, af.shizuku.manager.utils.ShizukuIssues.KEY_DOCTOR)
                        }
                    },
                    onToggleHealPairingHelper = { isChecked ->
                        ShizukuSettings.setDoctorHealPairingHelperEnabled(isChecked)
                        uiState.value = uiState.value.copy(healPairingHelper = isChecked)
                    },
                    onToggleReportFailedFixes = { isChecked ->
                        ShizukuSettings.setDoctorReportFailedFixesEnabled(isChecked)
                        uiState.value = uiState.value.copy(reportFailedFixes = isChecked)
                        if (!isChecked) {
                            af.shizuku.manager.utils.ShizukuIssues
                                .clear(applicationContext, af.shizuku.manager.utils.ShizukuIssues.KEY_DOCTOR)
                        }
                    },
                    onPickHelperNotifications = { pickHelperNotifications() },
                )
            }
        }

        runDiagnostics()
    }

    override fun onResume() {
        super.onResume()
        // Also settable from Behavior › Notifications.
        showHelperNotificationsLevel()
        // A reported failed fix is what brought the user here; the list below now shows it.
        af.shizuku.manager.utils.ShizukuIssues
            .clear(applicationContext, af.shizuku.manager.utils.ShizukuIssues.KEY_DOCTOR)
    }

    private fun showHelperNotificationsLevel() {
        val values = resources.getStringArray(R.array.helper_notifications_values)
        val index = values.indexOf(ShizukuSettings.getHelperNotificationLevel()).coerceAtLeast(0)
        uiState.value = uiState.value.copy(
            helperNotifLevelText = resources.getStringArray(R.array.helper_notifications)[index],
        )
    }

    private fun pickHelperNotifications() {
        val entries = resources.getStringArray(R.array.helper_notifications)
        val values = resources.getStringArray(R.array.helper_notifications_values)
        val currentValue = ShizukuSettings.getHelperNotificationLevel()
        ComposeListBottomSheet
            .newInstance(
                title = getString(R.string.settings_helper_notifications),
                entries = entries,
                values = values,
                currentValue = currentValue,
            ) { value ->
                ShizukuSettings.setHelperNotificationLevel(value)
                af.shizuku.manager.utils.ShizukuIssues.render(applicationContext)
                showHelperNotificationsLevel()
            }.show(supportFragmentManager, "HelperNotifBottomSheet")
    }

    override fun finish() {
        super.finish()
        overrideAppCloseTransition()
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    /** Sets a secure setting to 0 (needs WRITE_SECURE_SETTINGS) and confirms it stuck. */
    private fun trySecureSettingOff(key: String): Boolean {
        if (!SettingsHelper.hasWriteSecureSettings(this)) return false
        return runCatching {
            android.provider.Settings.Secure
                .putInt(contentResolver, key, 0)
            android.provider.Settings.Secure
                .getInt(contentResolver, key, 1) == 0
        }.getOrDefault(false)
    }

    private fun createFixAction(item: ServiceDoctor.CheckItem): (() -> Unit)? {
        // The Wallet & Messages repair can also be run by hand when nothing is detected.
        if (item.ok && item.id != "wallet_integrity") return null
        return when (item.id) {
            "battery_optimization" -> {
                {
                    serviceScope.launch {
                        if (DeviceOptimizer.protectSelf(this@ServiceDoctorActivity)) {
                            Toast.makeText(this@ServiceDoctorActivity, R.string.doctor_fix_applied, Toast.LENGTH_SHORT).show()
                            runDiagnostics()
                        } else if (EnvironmentUtils.isSamsung()) {
                            DeviceOptimizer.snoozeNag(7)
                            SettingsPage.Samsung.BackgroundUsageLimits.launch(this@ServiceDoctorActivity)
                        } else {
                            SettingsHelper.requestIgnoreBatteryOptimizations(this@ServiceDoctorActivity, batteryOptimizationListener)
                        }
                    }
                }
            }
            "wireless_adb" -> {
                {
                    if (SettingsHelper.hasWriteSecureSettings(this)) {
                        serviceScope.launch {
                            withContext(Dispatchers.IO) {
                                SettingsHelper.putGlobalSafely(this@ServiceDoctorActivity, android.provider.Settings.Global.ADB_ENABLED, 1)
                                SettingsHelper.putGlobalSafely(this@ServiceDoctorActivity, "adb_wifi_enabled", 1)
                            }
                            Toast.makeText(this@ServiceDoctorActivity, R.string.doctor_fix_applied, Toast.LENGTH_SHORT).show()
                            runDiagnostics()
                        }
                    } else {
                        SettingsPage.Developer.WirelessDebugging.launch(this)
                    }
                }
            }
            "local_network" -> {
                {
                    val perm = LocalNetworkPermission.required()
                    if (perm != null) {
                        serviceScope.launch {
                            if (DeviceOptimizer.grantSelf(this@ServiceDoctorActivity, perm)) {
                                Toast.makeText(this@ServiceDoctorActivity, R.string.doctor_fix_applied, Toast.LENGTH_SHORT).show()
                                runDiagnostics()
                            } else {
                                localNetworkPermissionLauncher.launch(perm)
                            }
                        }
                    }
                }
            }
            "shizuku_server" -> {
                {
                    Toast.makeText(this, R.string.doctor_fix_starting, Toast.LENGTH_SHORT).show()
                    af.shizuku.manager.receiver.ShizukuReceiverStarter
                        .start(this, forceStart = true)
                    serviceScope.launch {
                        delay(4000)
                        runDiagnostics()
                    }
                }
            }
            "secure_settings" -> {
                {
                    SettingsHelper.promptWriteSecureSettings(this)
                    runDiagnostics()
                }
            }
            "accessibility_service" -> {
                {
                    serviceScope.launch {
                        val ok = withContext(Dispatchers.IO) { tryEnableAccessibilityAutomatically() }
                        if (ok) {
                            Toast.makeText(this@ServiceDoctorActivity, R.string.doctor_fix_applied, Toast.LENGTH_SHORT).show()
                            runDiagnostics()
                        } else {
                            SettingsPage.Accessibility.launch(this@ServiceDoctorActivity)
                        }
                    }
                }
            }
            "device_hardening" -> {
                {
                    serviceScope.launch {
                        DeviceOptimizer.applyFixes(this@ServiceDoctorActivity)
                        runDiagnostics()
                    }
                }
            }
            "wallet_integrity" -> {
                { showWalletFixDialog() }
            }
            "xiaomi_adb" -> {
                { SettingsPage.Developer.Options.launch(this) }
            }
            "xiaomi_autostart" -> {
                { SettingsPage.Xiaomi.BatterySettings.launch(this) }
            }
            "oppo_permission" -> {
                { SettingsPage.Developer.Options.launch(this) }
            }
            "oppo_battery" -> {
                { SettingsPage.Oppo.BatterySettings.launch(this) }
            }
            "tcl_autostart" -> {
                { SettingsPage.TCL.AutoStart.launch(this) }
            }
            // Samsung's own switch: writing its settings key doesn't turn the feature off.
            "samsung_autoblocker", "samsung_max_restrictions" -> {
                { SettingsPage.Samsung.AutoBlocker.launch(this) }
            }
            "background_limits" -> {
                {
                    SettingsHelper.requestIgnoreBatteryOptimizations(this, batteryOptimizationListener)
                }
            }
            "phantom_process" -> {
                {
                    serviceScope.launch {
                        try {
                            if (Shizuku.pingBinder()) {
                                val p =
                                    Shizuku.newProcess(
                                        arrayOf("device_config", "put", "activity_manager", "max_phantom_processes", "2147483647"),
                                        null,
                                        null,
                                    )
                                val exitCode = withContext(Dispatchers.IO) { p?.waitFor() }
                                p?.destroy()
                                if (exitCode == 0) {
                                    Timber.i("Phantom process limit increased")
                                }
                                withContext(Dispatchers.Main) {
                                    Toast.makeText(this@ServiceDoctorActivity, R.string.service_doctor_fix_phantom_attempted, Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                withContext(Dispatchers.Main) {
                                    Toast.makeText(this@ServiceDoctorActivity, R.string.service_doctor_fix_requires_service, Toast.LENGTH_SHORT).show()
                                }
                            }
                        } catch (e: Exception) {
                            val isNullProcess = e is IllegalStateException && e.message?.contains("null remote process") == true
                            Timber.w(e, "Phantom process fix failed")
                            withContext(Dispatchers.Main) {
                                val msg =
                                    if (isNullProcess && EnvironmentUtils.isSamsung()) {
                                        getString(R.string.service_doctor_fix_blocked_samsung)
                                    } else if (isNullProcess) {
                                        getString(R.string.service_doctor_fix_blocked_generic)
                                    } else {
                                        getString(R.string.service_doctor_fix_failed, e.message)
                                    }
                                Toast.makeText(this@ServiceDoctorActivity, msg, Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                }
            }
            else -> null
        }
    }

    private fun showWalletFixDialog() {
        serviceScope.launch {
            val options = WalletRepair.options(withContext(Dispatchers.IO) { WalletRepair.scan() })
            val checked = options.map { it.checked }.toBooleanArray()
            val labels = options.map { getString(it.step.labelRes) }.toTypedArray()
            MaterialAlertDialogBuilder(this@ServiceDoctorActivity)
                .setTitle(R.string.wallet_repair_title)
                .setMultiChoiceItems(labels, checked) { _, which, isChecked -> checked[which] = isChecked }
                .setPositiveButton(R.string.doctor_button_run) { _, _ ->
                    val steps = options.filterIndexed { i, _ -> checked[i] }.map { it.step }.toSet()
                    if (steps.isNotEmpty()) runWalletRepair(steps)
                }.setNeutralButton(R.string.wallet_repair_learn_more) { _, _ ->
                    af.shizuku.manager.knowledgebase.KnowledgebaseHelper
                        .show(this@ServiceDoctorActivity, af.shizuku.manager.knowledgebase.KnowledgebaseRegistry.TOPIC_ROOT_COMPAT)
                }.setNegativeButton(android.R.string.cancel, null)
                .show()
        }
    }

    /** The split button's main half: the steps the checklist would start with, without asking. */
    private fun quickWalletRepair() {
        serviceScope.launch {
            val options = WalletRepair.options(withContext(Dispatchers.IO) { WalletRepair.scan() })
            // Clearing Wallet signs the user out, so it only ever runs from the checklist.
            val steps = options.filter { it.checked && it.step != WalletRepair.Step.CLEAR_WALLET }.map { it.step }.toSet()
            if (steps.isEmpty()) showWalletFixDialog() else runWalletRepair(steps)
        }
    }

    private fun runWalletRepair(steps: Set<WalletRepair.Step>) {
        setBusy(true)
        serviceScope.launch {
            val result =
                try {
                    WalletRepair.run(this@ServiceDoctorActivity, steps)
                } finally {
                    setBusy(false)
                }
            val lines =
                buildList {
                    when (result.suFilesRemoved) {
                        true -> add(getString(R.string.wallet_result_su_removed))
                        false -> add(getString(R.string.doctor_fix_wallet_failed) + "\n" + RootCompatHelper.ADB_CLEANUP_COMMAND)
                        null -> {}
                    }
                    when (result.integrity) {
                        RootCompatHelper.WalletRefreshResult.CACHE_CLEARED_ROOT -> add(getString(R.string.doctor_fix_wallet_success))
                        RootCompatHelper.WalletRefreshResult.WALLET_CLEARED_PROCESSES_KILLED -> add(getString(R.string.doctor_fix_wallet_success_adb_mode))
                        RootCompatHelper.WalletRefreshResult.FORCE_STOPPED_ONLY -> add(getString(R.string.doctor_fix_wallet_success_no_shizuku))
                        null -> {}
                    }
                    when (result.rcsRestarted) {
                        true -> add(getString(R.string.wallet_result_rcs_restarted))
                        false -> add(getString(R.string.wallet_result_rcs_needs_service))
                        null -> {}
                    }
                    if (isEmpty()) add(getString(R.string.doctor_fix_applied))
                }
            MaterialAlertDialogBuilder(this@ServiceDoctorActivity)
                .setTitle(R.string.wallet_repair_title)
                .setMessage(lines.joinToString("\n\n"))
                .setPositiveButton(R.string.doctor_action_open_wallet) { _, _ ->
                    runCatching {
                        packageManager.getLaunchIntentForPackage("com.google.android.apps.walletnfcrel")?.let(::startActivity)
                    }
                }.apply {
                    if (result.suFilesRemoved == false) {
                        setNeutralButton(R.string.doctor_action_copy_adb_cmd) { _, _ ->
                            val cm = getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                            cm?.setPrimaryClip(android.content.ClipData.newPlainText("ADB Cleanup", RootCompatHelper.ADB_CLEANUP_COMMAND))
                            Toast.makeText(this@ServiceDoctorActivity, R.string.doctor_adb_cmd_copied, Toast.LENGTH_SHORT).show()
                        }
                    } else if (result.integrity != null && result.integrity != RootCompatHelper.WalletRefreshResult.CACHE_CLEARED_ROOT) {
                        setNeutralButton(R.string.doctor_action_clear_gms_cache) { _, _ ->
                            runCatching {
                                startActivity(
                                    Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                        .setData(android.net.Uri.parse("package:com.google.android.gms")),
                                )
                            }.onFailure { Timber.w(it, "Could not open GMS settings") }
                        }
                    }
                }.setNegativeButton(android.R.string.ok, null)
                .setOnDismissListener { runDiagnostics() }
                .show()
        }
    }

    private fun setBusy(busy: Boolean) {
        uiState.value = uiState.value.copy(isScanning = busy)
    }

    private fun runDiagnostics() {
        setBusy(true)
        serviceScope.launch {
            val diag =
                try {
                    withContext(Dispatchers.IO) { ServiceDoctor.runFullDiagnostics(this@ServiceDoctorActivity) }
                } finally {
                    setBusy(false)
                }
            lastDiagnostics = diag
            val checks =
                diag.checks.map { item ->
                    val onFix = createFixAction(item)
                    val guide = KnowledgebaseRegistry.guideForCheck(item.id)
                    val lead = listOfNotNull("**${item.title}** — ${item.status}", item.tip?.takeIf { it.isNotBlank() }).joinToString("\n\n")
                    DoctorCheckUi(
                        id = item.id,
                        title = item.title,
                        status = item.status,
                        ok = item.ok,
                        actionLabel = getString(item.actionLabelRes ?: R.string.doctor_button_fix),
                        isOptional = item.optional,
                        hasFix = onFix != null,
                        hasQuickFix = item.id == "wallet_integrity",
                        hasGuide = guide != null,
                        onFix = onFix,
                        onQuickFix = if (item.id == "wallet_integrity") ({ quickWalletRepair() }) else null,
                        onGuide = if (guide != null) {
                            {
                                KnowledgebaseBottomSheet.show(
                                    supportFragmentManager,
                                    guide.topicId,
                                    guide.wikiUrl,
                                    lead,
                                )
                            }
                        } else {
                            null
                        },
                    )
                }

            val issueCount = diag.issuesCount
            val fixableCount = checks.count { !it.ok && !it.isOptional && it.hasFix }
            val summaryTitle =
                if (issueCount == 0) {
                    getString(R.string.doctor_summary_healthy_title)
                } else {
                    getString(R.string.doctor_summary_issues_title, issueCount)
                }
            val summarySubtitle =
                if (issueCount == 0) {
                    getString(R.string.doctor_summary_healthy_subtitle)
                } else {
                    getString(R.string.doctor_summary_issues_subtitle)
                }
            val tips =
                if (diag.tips.isEmpty()) {
                    getString(R.string.doctor_system_well_configured)
                } else {
                    diag.tips.joinToString("\n\n")
                }

            uiState.value = uiState.value.copy(
                issuesCount = issueCount,
                fixableCount = fixableCount,
                summaryTitle = summaryTitle,
                summarySubtitle = summarySubtitle,
                checks = checks,
                tipsText = tips,
            )
        }
    }

    private var lastDiagnostics: ServiceDoctor.DiagnosticResult? = null

    /**
     * "Fix all" lists the repairs it would run, each with a checkbox, so the user decides. What
     * they uncheck is remembered here and by background self-healing.
     */
    private fun chooseFixes() {
        val fixable = lastDiagnostics?.let { ServiceDoctor.fixableChecks(it) }.orEmpty()
        if (fixable.isEmpty()) {
            performAutoHeal(null)
            return
        }
        val excluded = ServiceDoctor.excludedFixes()
        val pad = (20 * resources.displayMetrics.density).toInt()
        val boxes =
            fixable.map { check ->
                com.google.android.material.checkbox.MaterialCheckBox(this).apply {
                    text = check.title
                    isChecked = check.id !in excluded
                }
            }
        val content =
            android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                setPadding(pad, pad / 2, pad, 0)
                addView(
                    android.widget.TextView(context).apply {
                        setText(R.string.doctor_fix_choose_message)
                        setPadding(0, 0, 0, pad / 2)
                    },
                )
                boxes.forEach { addView(it) }
            }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.doctor_fix_choose_title)
            .setView(android.widget.ScrollView(this).apply { addView(content) })
            .setPositiveButton(R.string.doctor_fix_choose_positive) { _, _ ->
                val picked =
                    fixable
                        .zip(boxes)
                        .filter { (_, box) -> box.isChecked }
                        .map { it.first.id }
                        .toSet()
                // Keep earlier choices for repairs not on screen now; update the ones shown.
                ServiceDoctor.setExcludedFixes(excluded - fixable.map { it.id }.toSet() + (fixable.map { it.id }.toSet() - picked))
                if (picked.isNotEmpty()) performAutoHeal(picked)
            }.setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun performAutoHeal(only: Set<String>?) {
        uiState.value = uiState.value.copy(isAutoHealing = true)

        serviceScope.launch {
            val report = ServiceDoctor.autoHeal(this@ServiceDoctorActivity, tapped = true, only = only)
            withContext(Dispatchers.Main) {
                uiState.value = uiState.value.copy(isAutoHealing = false)
                val msg =
                    if (report.resolvedCount > 0) {
                        getString(R.string.doctor_auto_heal_complete, report.resolvedCount)
                    } else {
                        getString(R.string.doctor_auto_heal_no_issues)
                    }
                Toast.makeText(this@ServiceDoctorActivity, msg, Toast.LENGTH_SHORT).show()
                runDiagnostics()
            }
        }
    }

}
