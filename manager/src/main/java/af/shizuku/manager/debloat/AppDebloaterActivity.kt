package af.shizuku.manager.debloat

import af.shizuku.core.ui.AppActivity
import af.shizuku.core.ui.compose.AppTheme
import af.shizuku.manager.ShizukuSettings
import af.shizuku.manager.app.ThemeHelper
import af.shizuku.manager.ktx.overrideAppCloseTransition
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AppDebloaterActivity : AppActivity() {
    private val appsState = mutableStateOf<List<AppDebloaterEngine.DebloatApp>>(emptyList())
    private val isLoadingState = mutableStateOf(true)
    private val isBusyState = mutableStateOf(false)
    private val serviceReadyState = mutableStateOf(false)
    private val searchQueryState = mutableStateOf("")
    private val showCriticalState = mutableStateOf(false)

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
                AppDebloaterScreen(
                    apps = appsState.value,
                    isLoading = isLoadingState.value,
                    isBusy = isBusyState.value,
                    serviceReady = serviceReadyState.value,
                    searchQuery = searchQueryState.value,
                    showCritical = showCriticalState.value,
                    onBackClick = { finish() },
                    onRefreshClick = { reloadApps() },
                    onSearchChange = { searchQueryState.value = it },
                    onToggleShowCritical = { showCriticalState.value = it },
                    onDisableApp = { app -> runAction { AppDebloaterEngine.disableApp(this, app) } },
                    onEnableApp = { app -> runAction { AppDebloaterEngine.enableApp(this, app) } },
                    onUninstallApp = { app -> runAction { AppDebloaterEngine.uninstallForUser(this, app) } },
                    onReinstallApp = { app -> runAction { AppDebloaterEngine.reinstallSystemApp(this, app) } },
                    onRestoreAll = { removed ->
                        isBusyState.value = true
                        lifecycleScope.launch {
                            val count = withContext(Dispatchers.IO) {
                                AppDebloaterEngine.restoreAll(this@AppDebloaterActivity, removed)
                            }
                            Toast.makeText(
                                this@AppDebloaterActivity,
                                "Restored $count app(s)",
                                Toast.LENGTH_SHORT,
                            ).show()
                            reloadApps(showSpinner = false)
                        }
                    },
                )
            }
        }

        reloadApps()
    }

    override fun onResume() {
        super.onResume()
        serviceReadyState.value = AppDebloaterEngine.isServiceReady()
    }

    private fun reloadApps(showSpinner: Boolean = true) {
        if (showSpinner) isLoadingState.value = true
        serviceReadyState.value = AppDebloaterEngine.isServiceReady()
        lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) { AppDebloaterEngine.loadApps(this@AppDebloaterActivity) }
            appsState.value = loaded
            isLoadingState.value = false
            isBusyState.value = false
        }
    }

    private fun runAction(block: () -> AppDebloaterEngine.CommandResult) {
        isBusyState.value = true
        lifecycleScope.launch {
            val res = withContext(Dispatchers.IO) { block() }
            Toast.makeText(this@AppDebloaterActivity, res.message, Toast.LENGTH_SHORT).show()
            reloadApps(showSpinner = false)
        }
    }
}
