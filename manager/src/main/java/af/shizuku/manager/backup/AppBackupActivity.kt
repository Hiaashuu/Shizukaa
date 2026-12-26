package af.shizuku.manager.backup

import af.shizuku.core.ui.AppActivity
import af.shizuku.core.ui.compose.AppTheme
import af.shizuku.manager.R
import af.shizuku.manager.ShizukuSettings
import af.shizuku.manager.app.ThemeHelper
import af.shizuku.manager.ktx.overrideAppCloseTransition
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch

class AppBackupActivity : AppActivity() {
    enum class BackupFilter { ALL, USER, SYSTEM, FROZEN }

    enum class BackupSortOrder { NAME, PACKAGE, FROZEN_FIRST }

    private val viewModel: BackupViewModel by viewModels()

    private val filteredAppsState = mutableStateOf<List<BackupViewModel.AppEntry>>(emptyList())
    private val busyPackagesState = mutableStateOf<Set<String>>(emptySet())
    private val isLoadingState = mutableStateOf(true)
    private val errorState = mutableStateOf<String?>(null)
    private val searchQueryState = mutableStateOf("")
    private val currentFilterState = mutableStateOf(BackupFilter.ALL)
    private val sortOrderState = mutableStateOf(BackupSortOrder.NAME)
    private val sortReversedState = mutableStateOf(false)
    private val snackbarHostState = SnackbarHostState()

    private var rawApps: List<BackupViewModel.AppEntry> = emptyList()
    private var pendingRestoreEntry: BackupViewModel.AppEntry? = null

    private val restoreFilePicker =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            val entry = pendingRestoreEntry ?: return@registerForActivityResult
            pendingRestoreEntry = null
            if (uri != null) viewModel.restoreExternalData(entry, uri)
        }

    override fun finish() {
        super.finish()
        overrideAppCloseTransition()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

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
                AppBackupScreen(
                    apps = filteredAppsState.value,
                    busyPackages = busyPackagesState.value,
                    isLoading = isLoadingState.value,
                    errorMessage = errorState.value,
                    searchQuery = searchQueryState.value,
                    currentFilter = currentFilterState.value,
                    sortOrder = sortOrderState.value,
                    sortReversed = sortReversedState.value,
                    snackbarHostState = snackbarHostState,
                    onBackClick = { finish() },
                    onBackupAllClick = {
                        val safUri = getSafUri()
                        if (safUri != null) {
                            viewModel.backupAll(safTreeUri = safUri)
                        } else {
                            viewModel.backupAll(outputDir = getExternalFilesDir(null) ?: filesDir)
                        }
                    },
                    onSearchChange = { q ->
                        searchQueryState.value = q
                        applyFilterAndSort()
                    },
                    onFilterChange = { f ->
                        currentFilterState.value = f
                        applyFilterAndSort()
                    },
                    onSortOrderChange = { o ->
                        sortOrderState.value = o
                        applyFilterAndSort()
                    },
                    onSortReversedToggle = {
                        sortReversedState.value = !sortReversedState.value
                        applyFilterAndSort()
                    },
                    onBackupClick = { entry ->
                        val safUri = getSafUri()
                        if (safUri != null) {
                            viewModel.backupAppData(entry, safTreeUri = safUri)
                        } else {
                            viewModel.backupAppData(entry, outputDir = getExternalFilesDir(null) ?: filesDir)
                        }
                    },
                    onRestoreClick = { entry ->
                        pendingRestoreEntry = entry
                        restoreFilePicker.launch(arrayOf("application/octet-stream", "*/*"))
                    },
                    onFreezeClick = { entry ->
                        viewModel.toggleFreeze(entry)
                    },
                )
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { state ->
                    when (state) {
                        is BackupViewModel.UiState.Loading -> {
                            isLoadingState.value = true
                            errorState.value = null
                        }
                        is BackupViewModel.UiState.Loaded -> {
                            isLoadingState.value = false
                            errorState.value = null
                            rawApps = state.apps
                            applyFilterAndSort()
                        }
                        is BackupViewModel.UiState.Error -> {
                            isLoadingState.value = false
                            errorState.value = state.msg
                        }
                        is BackupViewModel.UiState.ServiceNotRunning -> {
                            isLoadingState.value = false
                            errorState.value = getString(R.string.home_status_service_not_running, getString(R.string.app_name))
                        }
                    }
                }
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.busyPackages.collect { busy ->
                    busyPackagesState.value = busy
                }
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.events.collect { event ->
                    val msg =
                        when (event) {
                            is BackupViewModel.BackupEvent.BackupComplete ->
                                getString(R.string.backup_app_complete, event.pkg, event.path)
                            is BackupViewModel.BackupEvent.BatchComplete ->
                                getString(R.string.backup_batch_complete, event.succeeded, event.failed, event.path)
                            is BackupViewModel.BackupEvent.RestoreComplete ->
                                getString(R.string.backup_restore_complete, event.pkg)
                            is BackupViewModel.BackupEvent.FreezeChanged ->
                                getString(if (event.nowFrozen) R.string.backup_freeze_success else R.string.backup_unfreeze_success)
                            is BackupViewModel.BackupEvent.Failure ->
                                event.msg
                        }
                    snackbarHostState.showSnackbar(msg)
                }
            }
        }

        viewModel.loadApps(includeSystem = true)
    }

    private fun getSafUri(): Uri? =
        ShizukuSettings.getExportDirUri()?.let { uriStr ->
            val uri = Uri.parse(uriStr)
            val hasWritePermission =
                contentResolver.persistedUriPermissions.any {
                    it.uri == uri && it.isWritePermission
                }
            if (hasWritePermission) uri else null
        }

    private fun applyFilterAndSort() {
        val query = searchQueryState.value.trim()
        var list = rawApps
        if (query.isNotEmpty()) {
            list =
                list.filter {
                    it.label.contains(query, ignoreCase = true) ||
                        it.packageName.contains(query, ignoreCase = true)
                }
        }
        list =
            when (currentFilterState.value) {
                BackupFilter.ALL -> list
                BackupFilter.USER -> list.filter { !it.isSystem }
                BackupFilter.SYSTEM -> list.filter { it.isSystem }
                BackupFilter.FROZEN -> list.filter { it.isFrozen }
            }
        val comparator =
            when (sortOrderState.value) {
                BackupSortOrder.NAME -> compareBy<BackupViewModel.AppEntry> { it.label.lowercase() }
                BackupSortOrder.PACKAGE -> compareBy { it.packageName.lowercase() }
                BackupSortOrder.FROZEN_FIRST -> compareBy<BackupViewModel.AppEntry> { !it.isFrozen }.thenBy { it.label.lowercase() }
            }
        filteredAppsState.value =
            if (sortReversedState.value) list.sortedWith(comparator.reversed()) else list.sortedWith(comparator)
    }
}
