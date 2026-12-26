package af.shizuku.manager.automation

import af.shizuku.core.ui.AppActivity
import af.shizuku.core.ui.compose.AppTheme
import af.shizuku.manager.ShizukuSettings
import af.shizuku.manager.app.ThemeHelper
import af.shizuku.manager.ktx.overrideAppCloseTransition
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Per-app Binder Firewall automation profiles.
 *
 * Each app can be set to one of three states:
 *  - DEFAULT: no override — the user's global Binder Firewall setting applies
 *  - BLOCK:   binder_firewall=true when this app is in the foreground (restricts Shizukaa access)
 *  - ALLOW:   binder_firewall=false when this app is in the foreground (permits Shizukaa access)
 */
class AppProfilesActivity : AppActivity() {
    enum class ProfileState { DEFAULT, BLOCK, ALLOW }

    enum class ProfileFilter { ALL, CONFIGURED, BLOCKED, ALLOWED }

    enum class ProfileSortOrder { CONFIGURED_FIRST, NAME, PACKAGE }

    data class AppEntry(
        val label: String,
        val packageName: String,
        val appInfo: android.content.pm.ApplicationInfo,
        var state: ProfileState,
    )

    private val profiles = mutableMapOf<String, ProfileState>()
    private var allApps: List<AppEntry> = emptyList()

    private val filteredAppsState = mutableStateOf<List<AppEntry>>(emptyList())
    private val configuredCountState = mutableStateOf(0)
    private val isLoadingState = mutableStateOf(true)
    private val searchQueryState = mutableStateOf("")
    private val currentFilterState = mutableStateOf(ProfileFilter.ALL)
    private val sortOrderState = mutableStateOf(ProfileSortOrder.CONFIGURED_FIRST)
    private val sortReversedState = mutableStateOf(false)

    override fun finish() {
        super.finish()
        overrideAppCloseTransition()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        profiles.putAll(loadProfilesFromJson())
        configuredCountState.value = profiles.values.count { it != ProfileState.DEFAULT }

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
                AppProfilesScreen(
                    apps = filteredAppsState.value,
                    configuredCount = configuredCountState.value,
                    isLoading = isLoadingState.value,
                    searchQuery = searchQueryState.value,
                    currentFilter = currentFilterState.value,
                    sortOrder = sortOrderState.value,
                    sortReversed = sortReversedState.value,
                    onBackClick = { finish() },
                    onSearchChange = { query ->
                        searchQueryState.value = query
                        applyFilterAndSort()
                    },
                    onFilterChange = { filter ->
                        currentFilterState.value = filter
                        applyFilterAndSort()
                    },
                    onSortOrderChange = { order ->
                        sortOrderState.value = order
                        applyFilterAndSort()
                    },
                    onSortReversedToggle = {
                        sortReversedState.value = !sortReversedState.value
                        applyFilterAndSort()
                    },
                    onStateChange = { entry, newState ->
                        entry.state = newState
                        if (newState == ProfileState.DEFAULT) {
                            profiles.remove(entry.packageName)
                        } else {
                            profiles[entry.packageName] = newState
                        }
                        configuredCountState.value = profiles.values.count { it != ProfileState.DEFAULT }
                        saveProfilesToJson()
                        applyFilterAndSort()
                    },
                )
            }
        }

        lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) { loadApps() }
            allApps = loaded
            isLoadingState.value = false
            applyFilterAndSort()
        }
    }

    override fun onStop() {
        super.onStop()
        saveProfilesToJson()
        if (ShizukuSettings.hasAnyAutomationRulesConfigured()) {
            AutomationService.startIfNeeded(this)
        } else {
            AutomationService.stopIfRunning(this)
        }
    }

    private fun loadApps(): List<AppEntry> {
        val pm = packageManager
        val self = packageName
        return pm
            .getInstalledApplications(PackageManager.GET_META_DATA)
            .asSequence()
            .filter { it.packageName != self }
            .map { info ->
                val label = pm.getApplicationLabel(info).toString()
                val state = profiles[info.packageName] ?: ProfileState.DEFAULT
                AppEntry(label, info.packageName, info, state)
            }.sortedWith(
                compareBy(
                    { it.state == ProfileState.DEFAULT },
                    { it.label.lowercase() },
                ),
            ).toList()
    }

    private fun applyFilterAndSort() {
        var list = allApps
        val query = searchQueryState.value
        if (query.isNotEmpty()) {
            list =
                list.filter {
                    it.label.contains(query, ignoreCase = true) ||
                        it.packageName.contains(query, ignoreCase = true)
                }
        }

        list =
            when (currentFilterState.value) {
                ProfileFilter.ALL -> list
                ProfileFilter.CONFIGURED -> list.filter { it.state != ProfileState.DEFAULT }
                ProfileFilter.BLOCKED -> list.filter { it.state == ProfileState.BLOCK }
                ProfileFilter.ALLOWED -> list.filter { it.state == ProfileState.ALLOW }
            }

        val comparator =
            when (sortOrderState.value) {
                ProfileSortOrder.CONFIGURED_FIRST ->
                    compareBy<AppEntry>(
                        { it.state == ProfileState.DEFAULT },
                        { it.label.lowercase() },
                    )
                ProfileSortOrder.NAME ->
                    compareBy { it.label.lowercase() }
                ProfileSortOrder.PACKAGE ->
                    compareBy { it.packageName.lowercase() }
            }

        filteredAppsState.value =
            if (sortReversedState.value) {
                list.sortedWith(comparator.reversed())
            } else {
                list.sortedWith(comparator)
            }
    }

    private fun loadProfilesFromJson(): Map<String, ProfileState> {
        val result = mutableMapOf<String, ProfileState>()
        try {
            val json = JSONObject(ShizukuSettings.getAutomationAppProfilesJson())
            json.keys().forEach { pkg ->
                val obj = json.optJSONObject(pkg) ?: return@forEach
                val fw = obj.optBoolean("binder_firewall", false)
                result[pkg] = if (fw) ProfileState.BLOCK else ProfileState.ALLOW
            }
        } catch (_: Exception) {
        }
        return result
    }

    private fun saveProfilesToJson() {
        val json = JSONObject()
        profiles.forEach { (pkg, state) ->
            if (state != ProfileState.DEFAULT) {
                json.put(
                    pkg,
                    JSONObject().apply {
                        put("binder_firewall", state == ProfileState.BLOCK)
                    },
                )
            }
        }
        ShizukuSettings.setAutomationAppProfilesJson(json.toString())
    }
}
