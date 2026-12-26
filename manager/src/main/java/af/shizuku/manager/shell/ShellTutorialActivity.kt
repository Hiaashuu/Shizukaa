package af.shizuku.manager.shell

import af.shizuku.core.ui.AppActivity
import af.shizuku.core.ui.compose.AppTheme
import af.shizuku.manager.R
import af.shizuku.manager.ShizukuSettings
import af.shizuku.manager.app.ThemeHelper
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalContext
import rikka.compatibility.DeviceCompatibility
import timber.log.Timber

class ShellTutorialActivity : AppActivity() {
    companion object {
        private val TAG = ShellTutorialActivity::class.java.simpleName

        private const val SH_NAME = "rish"
        private const val DEX_NAME = "rish_shizuku.dex"
        private const val PLUS_NAME = "plus"
        private const val SU_NAME = "su"
    }

    private val exportSuState = mutableStateOf(false)
    private val copyCommandState = mutableStateOf("")
    private val rishCommandState = mutableStateOf("")
    private val plusCommandState = mutableStateOf("")

    private val openDocumentsTree =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree: Uri? ->
            if (tree == null) return@registerForActivityResult

            runCatching {
                contentResolver.takePersistableUriPermission(
                    tree,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }.onFailure { e ->
                Timber.tag(TAG).w(e, "takePersistableUriPermission not supported for $tree")
            }

            val cr = contentResolver
            val doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val child =
                DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))

            runCatching {
                cr
                    .query(
                        child,
                        arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                        null,
                        null,
                        null,
                    )?.use {
                        while (it.moveToNext()) {
                            val id = it.getString(0)
                            val name = it.getString(1)
                            if (name == SH_NAME || name == DEX_NAME || name == PLUS_NAME || name == SU_NAME) {
                                runCatching {
                                    DocumentsContract.deleteDocument(cr, DocumentsContract.buildDocumentUriUsingTree(tree, id))
                                }
                            }
                        }
                    }
            }

            fun writeToDocument(name: String): Boolean {
                val documentUri =
                    runCatching {
                        DocumentsContract.createDocument(cr, doc, "application/octet-stream", name)
                    }.getOrNull()

                if (documentUri != null) {
                    val written =
                        runCatching {
                            cr.openOutputStream(documentUri, "wt")?.use { outputStream ->
                                assets.open(name).use { inputStream ->
                                    inputStream.copyTo(outputStream)
                                }
                            } ?: -1L
                        }.getOrDefault(-1L)

                    if (written >= 0) {
                        return true
                    } else {
                        runCatching { DocumentsContract.deleteDocument(cr, documentUri) }
                    }
                }

                return runCatching {
                    val fallbackPath =
                        af.shizuku.manager.utils.EnvironmentUtils
                            .resolveExportedPath(name)
                    if (fallbackPath != null) {
                        val f = java.io.File(fallbackPath)
                        f.parentFile?.mkdirs()
                        assets.open(name).use { input ->
                            java.io.FileOutputStream(f).use { output ->
                                input.copyTo(output)
                            }
                        }
                        f.exists() && f.length() > 0
                    } else {
                        false
                    }
                }.getOrDefault(false)
            }

            val names = listOfNotNull(SH_NAME, DEX_NAME, PLUS_NAME, SU_NAME.takeIf { ShizukuSettings.isTerminalExportSuEnabled() })
            val results = names.map { writeToDocument(it) }
            val successCount = results.count { it }
            val totalCount = results.size

            ShizukuSettings.setExportDirUri(tree.toString())
            updateCommandTexts()

            val toastMsg =
                if (successCount == totalCount) {
                    getString(R.string.shell_export_success)
                } else if (successCount == 0) {
                    getString(R.string.shell_export_failed)
                } else {
                    getString(R.string.shell_export_partial, successCount, totalCount)
                }
            android.widget.Toast
                .makeText(
                    this@ShellTutorialActivity,
                    toastMsg,
                    if (successCount == totalCount) android.widget.Toast.LENGTH_SHORT else android.widget.Toast.LENGTH_LONG,
                ).show()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        exportSuState.value = ShizukuSettings.isTerminalExportSuEnabled()
        updateCommandTexts()

        val showBack = !af.shizuku.manager.widget.FloatingNavBar.isTopLevel(this)
        val isMiui = DeviceCompatibility.isMiui()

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
                ShellTutorialScreen(
                    showBack = showBack,
                    isMiui = isMiui,
                    exportSu = exportSuState.value,
                    copyCommand = copyCommandState.value,
                    rishCommand = rishCommandState.value,
                    plusCommand = plusCommandState.value,
                    onBackClick = { finishAfterTransition() },
                    onGuideClick = {
                        af.shizuku.manager.knowledgebase.KnowledgebaseHelper.show(
                            this,
                            af.shizuku.manager.knowledgebase.KnowledgebaseRegistry.TOPIC_TERMINAL_RISH,
                        )
                    },
                    onExportClick = {
                        try {
                            openDocumentsTree.launch(null)
                        } catch (e: android.content.ActivityNotFoundException) {
                            Timber.tag(TAG).w("No file picker available on this device: ${e.message}")
                            android.widget.Toast
                                .makeText(this@ShellTutorialActivity, R.string.no_file_picker, android.widget.Toast.LENGTH_LONG)
                                .show()
                        }
                    },
                    onToggleExportSu = { checked ->
                        ShizukuSettings.setTerminalExportSuEnabled(checked)
                        exportSuState.value = checked
                    },
                )
            }
        }
    }

    private fun updateCommandTexts() {
        val folderPath =
            af.shizuku.manager.utils.EnvironmentUtils
                .resolveExportedPath("") ?: "/sdcard/chosen-folder"
        val rishPath =
            af.shizuku.manager.utils.EnvironmentUtils
                .resolveExportedPath(SH_NAME) ?: "$folderPath/$SH_NAME"
        val plusPath =
            af.shizuku.manager.utils.EnvironmentUtils
                .resolveExportedPath(PLUS_NAME) ?: "$folderPath/$PLUS_NAME"

        val isTermuxInstalled =
            try {
                packageManager.getPackageInfo("com.termux", 0) != null
            } catch (_: Exception) {
                false
            }

        copyCommandState.value =
            if (isTermuxInstalled) {
                "cp $folderPath/* /data/data/com.termux/files/usr/bin/ 2>/dev/null || cp $folderPath/* /data/data/com.termux/files/home/"
            } else {
                "cp $folderPath/* /data/data/terminal.package.name/files"
            }

        rishCommandState.value = getString(R.string.terminal_tutorial_run_command, rishPath)
        plusCommandState.value = getString(R.string.terminal_tutorial_run_plus_command) + " (sh $plusPath)"
    }
}
