package af.shizuku.manager.home

import af.shizuku.manager.R
import af.shizuku.manager.databinding.HomeItemContainerBinding
import af.shizuku.manager.databinding.HomeShizukuCompanionBinding
import af.shizuku.manager.migration.MigrationHelper
import af.shizuku.manager.utils.IconStyleHelper
import af.shizuku.manager.utils.StockShizukuCompat
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.content.FileProvider
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.recyclerview.BaseViewHolder
import rikka.recyclerview.BaseViewHolder.Creator
import rikka.shizuku.Shizuku
import timber.log.Timber

class ShizukuCompanionViewHolder(
    private val binding: HomeShizukuCompanionBinding,
    private val containerBinding: HomeItemContainerBinding,
    private val scope: CoroutineScope,
    private val homeModel: HomeViewModel,
) : BaseViewHolder<Pair<Boolean, Boolean>>(containerBinding.root) {
    companion object {
        fun creator(
            scope: CoroutineScope,
            homeModel: HomeViewModel,
        ): Creator<Pair<Boolean, Boolean>> =
            Creator { inflater: LayoutInflater, parent: ViewGroup? ->
                val outer = HomeItemContainerBinding.inflate(inflater, parent, false)
                val inner = HomeShizukuCompanionBinding.inflate(inflater, outer.cardContent, true)
                ShizukuCompanionViewHolder(inner, outer, scope, homeModel)
            }
    }

    private suspend fun runPrivilegedCommand(cmd: String): Boolean =
        withContext(Dispatchers.IO) {

            if (Shizuku.pingBinder()) {
                var process: Process? = null
                try {
                    process = Shizuku.newProcess(arrayOf("sh", "-c", cmd), null, null)
                    process.waitFor() == 0
                } catch (_: Exception) {
                    false
                } finally {

                    try {
                        process?.destroy()
                    } catch (_: Exception) {
                    }
                }
            } else if (MigrationHelper.isRootAvailable()) {
                try {
                    Shell.cmd(cmd).exec().isSuccess
                } catch (_: Exception) {
                    false
                }
            } else {
                false
            }
        }

    private fun showAddonMenu(anchor: View) {
        val ctx = anchor.context
        af.shizuku.manager.utils.HapticUtils
            .tap(anchor)
        val hubAvailable =
            data?.first != true &&
                ctx.packageName != StockShizukuCompat.PACKAGE &&
                !StockShizukuCompat.isPackageOccupiedByDifferentSigner(ctx)
        val dpm = ctx.getSystemService(android.app.admin.DevicePolicyManager::class.java)
        val isOwner = runCatching { dpm?.isDeviceOwnerApp(ctx.packageName) == true }.getOrDefault(false)
        val dhizukuAvailable =
            isOwner &&
                af.shizuku.manager.utils.BundledApkInstaller
                    .isBundled(ctx, DHIZUKU_COMPAT_ASSET) &&
                !af.shizuku.manager.utils.BundledApkInstaller
                    .isInstalled(ctx, "com.rosan.dhizuku") &&
                !af.shizuku.manager.utils.BundledApkInstaller
                    .isInstalled(ctx, DHIZUKU_COMPAT_PACKAGE)
        androidx.appcompat.widget.PopupMenu(ctx, anchor).apply {
            menu.add(0, 1, 0, R.string.addon_menu_compat_hub).isEnabled = hubAvailable
            menu.add(0, 2, 1, R.string.addon_menu_dhizuku_compat).isEnabled = dhizukuAvailable
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    1 -> binding.button1.performClick()
                    2 -> installDhizukuCompat(ctx)
                }
                true
            }
            show()
        }
    }

    private fun installDhizukuCompat(ctx: Context) {
        showProgress(ctx.getString(R.string.dhizuku_compat_installing), 50)
        scope.launch {
            val error =
                af.shizuku.manager.utils.BundledApkInstaller
                    .install(ctx.applicationContext, DHIZUKU_COMPAT_ASSET)
            withContext(Dispatchers.Main) {
                hideProgress()
                if (error == null) {
                    Toast.makeText(ctx, R.string.dhizuku_compat_installed, Toast.LENGTH_SHORT).show()
                } else {
                    MaterialAlertDialogBuilder(ctx)
                        .setTitle(R.string.dhizuku_compat_install_failed)
                        .setMessage(error)
                        .setPositiveButton(android.R.string.ok, null)
                        .show()
                }
            }
        }
    }

    private val originalIcon = binding.icon.drawable

    init {
        HomeEditMode.bindCardGestures(containerBinding, this)

        binding.button1.setOnLongClickListener { v ->
            showAddonMenu(v)
            true
        }

        binding.button1.setOnClickListener { v ->
            af.shizuku.manager.utils.HapticUtils
                .tap(v)
            val companionInstalled = data?.first ?: false
            if (companionInstalled) {
                setBusy(v.context, R.string.companion_action_disabling)
                scope.launch {
                    val success = runPrivilegedCommand("pm disable-user --user 0 ${StockShizukuCompat.PACKAGE}")
                    withContext(Dispatchers.Main) {

                        binding.button1.isEnabled = true
                        Toast
                            .makeText(
                                v.context,
                                if (success) R.string.companion_disable_success else R.string.companion_disable_failure,
                                Toast.LENGTH_SHORT,
                            ).show()
                        homeModel.reload()
                    }
                }
            } else if (v.context.packageName == StockShizukuCompat.PACKAGE) {

                Toast.makeText(v.context, R.string.compat_hub_install_fail, Toast.LENGTH_SHORT).show()
            } else if (StockShizukuCompat.isPackageOccupiedByDifferentSigner(v.context)) {

                Toast.makeText(v.context, R.string.compat_hub_install_signature_conflict, Toast.LENGTH_LONG).show()
            } else {
                showProgress(v.context.getString(R.string.compat_hub_installing), 20)
                scope.launch {
                    withContext(Dispatchers.Main) {
                        updateProgress(v.context.getString(R.string.compat_hub_progress_preparing), 35)
                    }

                    val apkBytes =
                        withContext(Dispatchers.IO) {
                            try {
                                v.context.assets
                                    .open("compat.apk")
                                    .use { it.readBytes() }
                            } catch (e: Exception) {
                                Timber.tag("ShizukuCompanion").e(e, "compat.apk asset read failed")
                                null
                            }
                        }
                    if (apkBytes == null) {
                        withContext(Dispatchers.Main) {
                            hideProgress()
                            Toast.makeText(v.context, R.string.compat_hub_install_fail, Toast.LENGTH_SHORT).show()
                            homeModel.reload()
                        }
                        return@launch
                    }

                    withContext(Dispatchers.Main) {
                        updateProgress(v.context.getString(R.string.compat_hub_progress_preparing), 60)
                    }

                    val installScript = "rm -f /data/local/tmp/compat.apk; cat > /data/local/tmp/compat.apk && chmod 644 /data/local/tmp/compat.apk && pm install -r /data/local/tmp/compat.apk 2>&1; echo EXIT:\$?; rm -f /data/local/tmp/compat.apk"
                    val installOutput =
                        withContext(Dispatchers.IO) {
                            if (Shizuku.pingBinder()) {
                                withContext(Dispatchers.Main) {
                                    updateProgress(v.context.getString(R.string.compat_hub_installing), 85)
                                }

                                val process =
                                    try {
                                        Shizuku.newProcess(arrayOf("sh", "-c", installScript), null, null)
                                    } catch (e: Exception) {
                                        Timber.tag("ShizukuCompanion").w(e, "Shizuku.newProcess() threw")
                                        null
                                    }
                                if (process != null) {
                                    try {
                                        process.outputStream.use { it.write(apkBytes) }
                                        process.inputStream
                                            .bufferedReader()
                                            .readText()
                                            .also { process.waitFor() }
                                    } catch (e: Exception) {
                                        e.message ?: "unknown error"
                                    } finally {
                                        try {
                                            process.destroy()
                                        } catch (_: Exception) {
                                        }
                                    }
                                } else {

                                    "NEWPROCESS_NULL"
                                }
                            } else if (MigrationHelper.isRootAvailable()) {
                                withContext(Dispatchers.Main) {
                                    updateProgress(v.context.getString(R.string.compat_hub_installing), 85)
                                }

                                val tmpApk = java.io.File(v.context.cacheDir, "compat.apk")
                                try {
                                    tmpApk.writeBytes(apkBytes)
                                    Shell
                                        .cmd("pm install -r '${tmpApk.absolutePath}' 2>&1; echo EXIT:\$?")
                                        .exec()
                                        .out
                                        .joinToString("\n")
                                } catch (e: Exception) {
                                    e.message ?: "unknown error"
                                } finally {
                                    try {
                                        tmpApk.delete()
                                    } catch (_: Exception) {
                                    }
                                }
                            } else {
                                "no privileged access available"
                            }
                        }

                    val systemInstallerUri =
                        if (installOutput == "NEWPROCESS_NULL") {
                            withContext(Dispatchers.IO) {
                                try {
                                    val tmpApk = java.io.File(v.context.cacheDir, "compat_install.apk")
                                    tmpApk.writeBytes(apkBytes)
                                    FileProvider.getUriForFile(
                                        v.context,
                                        "${v.context.packageName}.fileprovider",
                                        tmpApk,
                                    )
                                } catch (e: Exception) {
                                    Timber.tag("ShizukuCompanion").e(e, "system installer fallback prep failed")
                                    null
                                }
                            }
                        } else {
                            null
                        }

                    val success = installOutput.contains("EXIT:0")
                    if (!success && installOutput != "NEWPROCESS_NULL") {

                        val expected =
                            installOutput.isBlank() ||
                                installOutput.contains("no privileged access") ||
                                listOf(
                                    "INSTALL_FAILED_USER_RESTRICTED",
                                    "INSTALL_FAILED_ABORTED",
                                    "INSTALL_FAILED_VERIFICATION_FAILURE",
                                    "INSTALL_FAILED_BLOCKED",
                                    "INSTALL_FAILED_POLICY_ERROR",
                                    "INSTALL_FAILED_INSUFFICIENT_STORAGE",
                                    "INSTALL_FAILED_NO_MATCHING_ABIS",
                                ).any { installOutput.contains(it) }
                        if (expected) {
                            Timber.tag("ShizukuCompanion").w("compat hub install failed: %s", installOutput.take(1000))
                        } else {
                            Timber.tag("ShizukuCompanion").e("compat hub install failed: %s", installOutput.take(1000))
                        }
                    }
                    withContext(Dispatchers.Main) {
                        updateProgress(v.context.getString(if (success) R.string.compat_hub_install_success else R.string.compat_hub_progress_finishing), 100)
                        kotlinx.coroutines.delay(350)
                        hideProgress()
                        when {
                            success ->
                                Toast.makeText(v.context, R.string.compat_hub_install_success, Toast.LENGTH_SHORT).show()
                            systemInstallerUri != null -> {

                                Toast.makeText(v.context, R.string.compat_hub_install_fail_newprocess, Toast.LENGTH_LONG).show()
                                try {
                                    val intent =
                                        Intent(Intent.ACTION_VIEW).apply {
                                            setDataAndType(systemInstallerUri, "application/vnd.android.package-archive")
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                    v.context.startActivity(intent)
                                } catch (e: Exception) {
                                    Timber.tag("ShizukuCompanion").e(e, "system installer launch failed")
                                }
                            }
                            installOutput.contains("INSTALL_FAILED_INSUFFICIENT_STORAGE") ->
                                Toast.makeText(v.context, R.string.compat_hub_install_fail_storage, Toast.LENGTH_SHORT).show()
                            installOutput.contains("INSTALL_FAILED_NO_MATCHING_ABIS") ->
                                Toast.makeText(v.context, R.string.compat_hub_install_fail_abi, Toast.LENGTH_SHORT).show()
                            installOutput.contains("INSTALL_FAILED_USER_RESTRICTED") ||
                                installOutput.contains("INSTALL_FAILED_VERIFICATION_FAILURE") ||
                                installOutput.contains("INSTALL_FAILED_BLOCKED") ||
                                installOutput.contains("INSTALL_FAILED_POLICY_ERROR") ->
                                Toast.makeText(v.context, R.string.compat_hub_install_fail_restricted, Toast.LENGTH_LONG).show()
                            else -> {
                                val errorSnippet =
                                    installOutput
                                        .lines()
                                        .firstOrNull { it.contains("INSTALL_FAILED") || it.contains("Failure") }
                                        ?.trim()
                                        ?.take(80)
                                if (errorSnippet != null) {
                                    Toast
                                        .makeText(
                                            v.context,
                                            v.context.getString(R.string.compat_hub_install_fail_detail, errorSnippet),
                                            Toast.LENGTH_LONG,
                                        ).show()
                                } else {
                                    Toast.makeText(v.context, R.string.compat_hub_install_fail, Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                        homeModel.reload()
                    }
                }
            }
        }
        binding.button2.setOnClickListener { v ->
            af.shizuku.manager.utils.HapticUtils
                .tap(v)

            MaterialAlertDialogBuilder(v.context)
                .setTitle(R.string.companion_uninstall_confirm_title)
                .setMessage(v.context.getString(R.string.companion_uninstall_confirm_message, StockShizukuCompat.PACKAGE))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(binding.button2.text) { _, _ -> uninstallStockPackage(v) }
                .show()
        }
    }

    private fun uninstallStockPackage(v: View) {
        showProgress(v.context.getString(R.string.compat_hub_progress_uninstalling), 30)
        scope.launch {
            withContext(Dispatchers.Main) {
                updateProgress(v.context.getString(R.string.compat_hub_progress_uninstalling), 70)
            }
            val privilegedSuccess = runPrivilegedCommand("pm uninstall ${StockShizukuCompat.PACKAGE}")
            withContext(Dispatchers.Main) {
                updateProgress(v.context.getString(if (privilegedSuccess) R.string.compat_hub_uninstall_success else R.string.compat_hub_progress_finishing), 100)
                kotlinx.coroutines.delay(350)
                hideProgress()
                if (privilegedSuccess) {
                    Toast.makeText(v.context, R.string.compat_hub_uninstall_success, Toast.LENGTH_SHORT).show()
                    homeModel.reload()
                } else {
                    try {
                        val intent =
                            Intent(Intent.ACTION_DELETE).apply {
                                data = Uri.parse("package:${StockShizukuCompat.PACKAGE}")
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        v.context.startActivity(intent)
                    } catch (e: Exception) {
                        Timber.tag("ShizukuCompanion").e(e, "failed to start uninstall intent")
                    }
                }
            }
        }
    }

    private fun showProgress(
        status: String,
        progress: Int? = null,
    ) {
        binding.buttonContainer.visibility = View.GONE
        binding.progressContainer.visibility = View.VISIBLE
        binding.progressContainer.alpha = 0f
        binding.progressContainer
            .animate()
            .alpha(1f)
            .setDuration(200)
            .start()
        binding.progressStatusText.text = status
        if (progress != null) {
            binding.progressIndicator.isIndeterminate = false
            binding.progressIndicator.setProgressCompat(progress, true)
        } else {
            binding.progressIndicator.isIndeterminate = true
        }
    }

    private fun updateProgress(
        status: String,
        progress: Int? = null,
    ) {
        binding.progressStatusText.text = status
        if (progress != null) {
            binding.progressIndicator.isIndeterminate = false
            binding.progressIndicator.setProgressCompat(progress, true)
        } else {
            binding.progressIndicator.isIndeterminate = true
        }
    }

    private fun hideProgress() {
        binding.progressContainer
            .animate()
            .alpha(0f)
            .setDuration(200)
            .withEndAction {
                binding.progressContainer.visibility = View.GONE
                binding.buttonContainer.visibility = View.VISIBLE
                binding.buttonContainer.alpha = 0f
                binding.buttonContainer
                    .animate()
                    .alpha(1f)
                    .setDuration(200)
                    .start()
            }.start()
    }

    private fun setBusy(
        context: Context,
        labelRes: Int,
    ) {
        binding.button1.isEnabled = false
        binding.button1.text = context.getString(labelRes)
    }

    override fun onBind() {
        binding.progressContainer.visibility = View.GONE
        binding.buttonContainer.visibility = View.VISIBLE
        binding.buttonContainer.alpha = 1f
        val companionInstalled = data?.first ?: false
        val compatHubInstalled = data?.second ?: false

        if (compatHubInstalled && !companionInstalled) {
            binding.title.setText(R.string.compat_hub_installed_title)
            binding.text1.setText(R.string.compat_hub_installed_desc)
            binding.button1.visibility = View.GONE
            binding.button2.setText(R.string.compat_hub_uninstall_btn)
            binding.button2.visibility = View.VISIBLE
        } else if (companionInstalled) {
            binding.title.setText(R.string.companion_conflict_title)
            binding.text1.setText(R.string.companion_conflict_description)
            binding.button1.setText(R.string.companion_action_disable)
            binding.button1.isEnabled = true
            binding.button1.visibility = View.VISIBLE
            binding.button2.visibility = View.VISIBLE
        } else {
            binding.title.setText(R.string.compat_hub_missing_title)
            binding.text1.setText(R.string.compat_hub_missing_desc)
            binding.button1.setText(R.string.compat_hub_install_btn)
            binding.button1.isEnabled = true
            binding.button1.visibility = View.VISIBLE
            binding.button2.visibility = View.GONE
        }
        HomeEditMode.applyOverlay(containerBinding)
        IconStyleHelper.applyToCardIcon(binding.icon, originalIcon, "home_shizuku_companion")
    }
}

private const val DHIZUKU_COMPAT_ASSET = "dhizuku_compat.apk"
private const val DHIZUKU_COMPAT_PACKAGE = "af.shizuku.plus.dhizuku"
