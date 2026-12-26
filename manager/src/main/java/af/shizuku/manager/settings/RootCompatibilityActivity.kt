package af.shizuku.manager.settings

import af.shizuku.core.ui.AppActivity
import af.shizuku.core.ui.compose.AppTheme
import af.shizuku.manager.R
import af.shizuku.manager.ShizukuSettings
import af.shizuku.manager.app.ThemeHelper
import af.shizuku.manager.database.AppContextManager
import af.shizuku.manager.database.RootCompatHelper
import af.shizuku.manager.ktx.overrideAppCloseTransition
import af.shizuku.manager.shell.ShellTutorialActivity
import af.shizuku.manager.starter.StarterActivity
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import timber.log.Timber

class RootCompatibilityActivity : AppActivity() {
    private val suPathState = mutableStateOf<String?>(null)
    private val itemsState = mutableStateOf<List<RootCompatListItem>>(emptyList())

    private var isRoot = false
    private var isAdbMode = false

    private val packageReceiver =
        object : BroadcastReceiver() {
            override fun onReceive(
                context: Context?,
                intent: Intent?,
            ) {
                refreshList()
            }
        }

    override fun finish() {
        super.finish()
        overrideAppCloseTransition()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        isRoot =
            try {
                Shizuku.pingBinder() && Shizuku.getUid() == 0
            } catch (_: Exception) {
                false
            }
        isAdbMode =
            try {
                Shizuku.pingBinder() && Shizuku.getUid() == 2000
            } catch (_: Exception) {
                false
            }

        suPathState.value = resolveSuPath()

        val showApi36Warning = isAdbMode && Build.VERSION.SDK_INT >= 36
        val showKernelSuUpgrade = RootCompatHelper.isKernelSuInstalled(this) && isAdbMode

        val realDevice = getString(
            R.string.su_bridge_device_identity_real,
            "${Build.MANUFACTURER} ${Build.MODEL}",
        )
        val isSpoofActive = ShizukuSettings.isSpoofDeviceEnabled()
        val spoofedDevice =
            if (isSpoofActive) {
                var target = ShizukuSettings.getSpoofTarget()
                if (target == "auto") {
                    target = "${Build.MANUFACTURER} ${Build.MODEL}"
                }
                val friendly =
                    when (target) {
                        "pixel_9_pro_xl" -> "Pixel 9 Pro XL"
                        "pixel_8_pro" -> "Pixel 8 Pro"
                        "s24_ultra" -> "Galaxy S24 Ultra"
                        "s23_ultra" -> "Galaxy S23 Ultra"
                        "s22_ultra" -> "Galaxy S22 Ultra"
                        "oneplus_12" -> "OnePlus 12"
                        "nothing_phone_2" -> "Nothing Phone (2)"
                        else -> target
                    }
                getString(R.string.su_bridge_device_identity_spoofed, friendly)
            } else {
                getString(R.string.su_bridge_device_identity_spoofed, getString(R.string.su_bridge_device_identity_none))
            }

        setContent {
            val context = LocalContext.current
            val suPath = suPathState.value
            val termuxCmd = "export PATH=\"${suPath?.substringBeforeLast('/') ?: "/data/local/tmp"}:\$PATH\""

            AppTheme(
                isExpressiveMotion = ShizukuSettings.isExpressiveMotionScheme(),
                darkTheme = isSystemInDarkTheme(),
                isBlackNightTheme = ThemeHelper.isBlackNightTheme(context),
                isAmoledPlus = ShizukuSettings.isAmoledPlusEnabled(),
                isOneUi = ShizukuSettings.isOneUiThemeEnabled(),
                isBoldTypography = ShizukuSettings.isBoldTypographyEnabled(),
                isRoundedEdges = ShizukuSettings.isRoundedEdgesEnabled(),
            ) {
                RootCompatibilityScreen(
                    suPath = suPath,
                    termuxCommand = termuxCmd,
                    realDevice = realDevice,
                    spoofedDevice = spoofedDevice,
                    isSpoofActive = isSpoofActive,
                    showApi36Warning = showApi36Warning,
                    showKernelSuUpgrade = showKernelSuUpgrade,
                    items = itemsState.value,
                    onBackClick = { finish() },
                    onSelfTestClick = { runSelfTest() },
                    onGuideClick = {
                        af.shizuku.manager.knowledgebase.KnowledgebaseHelper
                            .show(this, af.shizuku.manager.knowledgebase.KnowledgebaseRegistry.TOPIC_ROOT_COMPAT)
                    },
                    onExportFilesClick = {
                        startActivity(Intent(this, ShellTutorialActivity::class.java))
                    },
                    onKernelSuRestartClick = {
                        startActivity(
                            Intent(this, StarterActivity::class.java)
                                .putExtra(StarterActivity.EXTRA_IS_ROOT, true),
                        )
                    },
                    onCopySuPathClick = {
                        val path = suPathState.value ?: return@RootCompatibilityScreen
                        copyToClipboard(path)
                    },
                    onSetupAllClick = {
                        val path =
                            suPathState.value ?: run {
                                Toast.makeText(this, R.string.su_bridge_no_export, Toast.LENGTH_SHORT).show()
                                return@RootCompatibilityScreen
                            }
                        lifecycleScope.launch {
                            val count = RootCompatHelper.autoSetupAll(this@RootCompatibilityActivity, path)
                            if (!isFinishing && !isDestroyed) {
                                if (count > 0) {
                                    Toast.makeText(
                                        this@RootCompatibilityActivity,
                                        getString(R.string.su_bridge_magic_setup_all_summary, count),
                                        Toast.LENGTH_LONG,
                                    ).show()
                                } else {
                                    Toast.makeText(
                                        this@RootCompatibilityActivity,
                                        R.string.su_bridge_magic_setup_all_no_apps,
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            }
                        }
                    },
                    onDeployBridgeClick = {
                        lifecycleScope.launch {
                            Toast.makeText(this@RootCompatibilityActivity, R.string.su_bridge_deploy_to_tmp, Toast.LENGTH_SHORT).show()
                            val path = RootCompatHelper.deployBridgeToTmp(this@RootCompatibilityActivity)
                            if (path != null && !isFinishing) {
                                ShizukuSettings.setSuBridgeEnabled(true)
                                ShizukuSettings.syncAllPlusFeaturesToServer()
                                suPathState.value = path
                                Toast.makeText(this@RootCompatibilityActivity, R.string.su_bridge_deploy_success, Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    onCleanupBridgeClick = {
                        lifecycleScope.launch {
                            val success = RootCompatHelper.cleanupBridgeFromTmp(this@RootCompatibilityActivity)
                            if (success && !isFinishing) {
                                ShizukuSettings.setSuBridgeEnabled(false)
                                ShizukuSettings.syncAllPlusFeaturesToServer()
                                suPathState.value = resolveSuPath()
                                Toast.makeText(this@RootCompatibilityActivity, R.string.su_bridge_cleanup_success, Toast.LENGTH_LONG).show()
                            } else if (!isFinishing) {
                                Toast.makeText(this@RootCompatibilityActivity, R.string.su_bridge_cleanup_failed, Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    onCopyTermuxClick = {
                        copyToClipboard(termuxCmd)
                        Toast.makeText(this, R.string.su_bridge_termux_setup_copied, Toast.LENGTH_SHORT).show()
                    },
                    onAppClick = { pkg -> launchOrStore(pkg) },
                )
            }
        }

        lifecycleScope.launch {
            if (ShizukuSettings.isSuBridgeEnabled()) {
                val tmpPath = RootCompatHelper.deployBridgeToTmp(this@RootCompatibilityActivity)
                if (tmpPath != null && !isFinishing) {
                    suPathState.value = tmpPath
                }
            } else if (RootCompatHelper.isBridgePresentInTmp()) {
                RootCompatHelper.cleanupBridgeFromTmp(this@RootCompatibilityActivity)
                suPathState.value = resolveSuPath()
            }
        }

        refreshList()

        val filter =
            IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addAction(Intent.ACTION_PACKAGE_CHANGED)
                addDataScheme("package")
            }
        ContextCompat.registerReceiver(this, packageReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onResume() {
        super.onResume()
        suPathState.value = resolveSuPath()
    }

    override fun onDestroy() {
        super.onDestroy()
        runCatching { unregisterReceiver(packageReceiver) }
    }

    private fun buildItems(): List<RootCompatListItem> {
        val items = mutableListOf<RootCompatListItem>()
        val pm = packageManager

        fun makeAppItem(pkg: String): RootCompatListItem.App {
            val installed = isPackageInstalled(pkg)
            val label =
                if (installed) {
                    runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
                } else {
                    pkg.substringAfterLast('.')
                }
            return RootCompatListItem.App(pkg, label, installed)
        }

        AppContextManager.getRootLegacyPackages().forEach { (category, packages) ->
            items.add(RootCompatListItem.Header(category))
            packages.forEach { items.add(makeAppItem(it)) }
        }

        val knownPkgs = AppContextManager.getRootLegacyPackages().values.flatten().toSet()
        val installed =
            try {
                pm.getInstalledPackages(0)
            } catch (e: Exception) {
                Timber.w(e, "Could not list installed packages")
                emptyList()
            }
        val detected =
            installed
                .asSequence()
                .map { it.packageName }
                .filter { it != packageName && !knownPkgs.contains(it) }
                .filter { pkg ->
                    try {
                        pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS).requestedPermissions?.any {
                            it.contains("ROOT", true) || it.contains("SUPERUSER", true)
                        } == true
                    } catch (_: Exception) {
                        false
                    }
                }.toList()

        if (detected.isNotEmpty()) {
            items.add(RootCompatListItem.Header(getString(R.string.su_bridge_other_detected_apps)))
            detected.forEach { items.add(makeAppItem(it)) }
        }

        return items
    }

    private fun refreshList() {
        lifecycleScope.launch {
            val items =
                try {
                    withContext(Dispatchers.IO) { buildItems() }
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    Timber.w(e, "Root compatibility list failed")
                    return@launch
                }
            if (isFinishing || isDestroyed) return@launch
            itemsState.value = items
        }
    }

    private fun resolveSuPath(): String? =
        af.shizuku.manager.utils.EnvironmentUtils
            .resolveExportedPath("su")

    private fun isPackageInstalled(pkg: String): Boolean =
        try {
            packageManager.getPackageInfo(pkg, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }

    private fun copyToClipboard(text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("su path", text))
        Toast.makeText(this, R.string.su_bridge_path_copied, Toast.LENGTH_SHORT).show()
    }

    private fun launchOrStore(pkg: String) {
        val intent = packageManager.getLaunchIntentForPackage(pkg)
        if (intent != null) startActivity(intent)
    }

    private fun runSelfTest() {
        Toast.makeText(this, R.string.su_bridge_self_test_running, Toast.LENGTH_SHORT).show()
        lifecycleScope.launch {
            val result = RootCompatHelper.selfTest(this@RootCompatibilityActivity)
            if (isFinishing) return@launch
            val report = selfTestReport(result)
            val heading =
                if (result.ok) {
                    getString(R.string.su_bridge_self_test_ok)
                } else {
                    getString(R.string.su_bridge_self_test_fail)
                }
            MaterialAlertDialogBuilder(this@RootCompatibilityActivity)
                .setTitle(getString(R.string.su_bridge_self_test_title))
                .setMessage("$heading\n\n$report")
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton(R.string.su_bridge_self_test_copy) { _, _ ->
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("SU Bridge self-test", report))
                    Toast.makeText(this@RootCompatibilityActivity, R.string.su_bridge_self_test_copied, Toast.LENGTH_SHORT).show()
                }.show()
        }
    }

    private fun selfTestReport(result: RootCompatHelper.BridgeSelfTest): String {
        when (result.failure) {
            RootCompatHelper.BridgeSelfTest.Failure.NOT_CONNECTED ->
                return getString(R.string.su_bridge_report_not_connected)
            RootCompatHelper.BridgeSelfTest.Failure.DEPLOY_FAILED -> {
                val reason = result.deployFailureDetail?.let { getString(R.string.su_bridge_report_deploy_reason, it) + "\n\n" }.orEmpty()
                val hint =
                    getString(
                        if (result.shellMode) R.string.su_bridge_report_deploy_hint_shell else R.string.su_bridge_report_deploy_hint_retry,
                    )
                return getString(R.string.su_bridge_report_deploy_failed) + "\n\n" + reason + hint
            }
            null -> Unit
        }
        val dir = result.tmpDir.orEmpty()
        val privilege =
            when (result.uid) {
                0 -> getString(R.string.su_bridge_report_privilege_root)
                2000 -> getString(R.string.su_bridge_report_privilege_shell)
                null -> getString(R.string.su_bridge_report_privilege_unknown)
                else -> getString(R.string.su_bridge_report_privilege_uid, result.uid)
            }
        val appExec =
            when (val e = result.appExec) {
                is RootCompatHelper.BridgeSelfTest.AppExec.Ok ->
                    getString(R.string.su_bridge_report_app_exec_ok, e.uid?.toString() ?: "?")
                is RootCompatHelper.BridgeSelfTest.AppExec.NoRoundTrip ->
                    getString(R.string.su_bridge_report_app_exec_no_round_trip, e.output)
                is RootCompatHelper.BridgeSelfTest.AppExec.Blocked ->
                    getString(R.string.su_bridge_report_app_exec_blocked, e.message)
                null -> "?"
            }
        return buildString {
            appendLine(getString(if (result.deployed) R.string.su_bridge_report_deployed else R.string.su_bridge_report_missing, dir))
            appendLine(getString(R.string.su_bridge_report_privilege, privilege))
            append(getString(R.string.su_bridge_report_app_exec, appExec)).append("\n\n")
            append(getString(if (result.uid == 0) R.string.su_bridge_report_root_level else R.string.su_bridge_report_shell_level))
            append("\n\n").append(getString(R.string.su_bridge_report_authorize_reminder))
        }
    }
}
