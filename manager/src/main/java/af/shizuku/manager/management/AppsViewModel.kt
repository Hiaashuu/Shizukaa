package af.shizuku.manager.management

import af.shizuku.manager.authorization.AuthorizationManager
import af.shizuku.manager.utils.ShizukuStateMachine
import android.app.Application
import android.content.Context
import android.content.pm.PackageInfo
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import rikka.lifecycle.Resource
import java.util.concurrent.atomic.AtomicInteger

enum class SortOrder { NAME_ASC, LAST_INSTALLED, LAST_UPDATED, GRANTED_FIRST }

enum class FilterState { ALL, GRANTED, DENIED, HIDDEN }

class GroupedApps(
    apps: List<PackageInfo>,
    val allowedCount: Int,
) : ArrayList<PackageInfo>(apps)

class AppsViewModel(
    application: Application,
) : AndroidViewModel(application) {
    private val appContext = getApplication<Application>().applicationContext
    private val prefs = appContext.getSharedPreferences("app_management_prefs", Context.MODE_PRIVATE)

    private var rawPackages: List<PackageInfo> = emptyList()

    private val loadGeneration = AtomicInteger(0)
    val hiddenPackages: MutableSet<String> =
        (prefs.getStringSet(KEY_HIDDEN, emptySet()) ?: emptySet()).toMutableSet()

    var sortOrder: SortOrder =
        runCatching { SortOrder.valueOf(prefs.getString(KEY_SORT, null) ?: SortOrder.NAME_ASC.name) }
            .getOrDefault(SortOrder.NAME_ASC)
        private set

    var sortReversed: Boolean = prefs.getBoolean(KEY_SORT_REVERSED, false)
        private set

    var groupByAccess: Boolean = prefs.getBoolean(KEY_GROUP_BY_ACCESS, false)
        private set

    fun setGroupByAccess(grouped: Boolean) {
        if (grouped == groupByAccess) return
        groupByAccess = grouped
        prefs.edit().putBoolean(KEY_GROUP_BY_ACCESS, grouped).apply()
        applyFiltersAndSort()
    }

    var filterState: FilterState = FilterState.ALL
        private set

    var searchQuery: String = ""
        private set

    private val _packages = MutableLiveData<Resource<List<PackageInfo>>>()
    val packages = _packages as LiveData<Resource<List<PackageInfo>>>

    private val _grantedCount =
        MutableLiveData<Resource<Int>>().apply {
            val cached =
                af.shizuku.manager.ShizukuSettings
                    .getLastGrantedAppCount()
            if (cached >= 0) {
                value = Resource.success(cached)
            }
        }
    val grantedCount = _grantedCount as LiveData<Resource<Int>>

    private val _hiddenCount = MutableLiveData<Int>(hiddenPackages.size)

    fun setSortOrder(order: SortOrder) {
        if (order == sortOrder) {
            sortReversed = !sortReversed
        } else {
            sortOrder = order
            sortReversed = false
        }
        prefs
            .edit()
            .putString(KEY_SORT, sortOrder.name)
            .putBoolean(KEY_SORT_REVERSED, sortReversed)
            .apply()
        applyFiltersAndSort()
    }

    fun setSortReversed(reversed: Boolean) {
        if (reversed == sortReversed) return
        sortReversed = reversed
        prefs.edit().putBoolean(KEY_SORT_REVERSED, reversed).apply()
        applyFiltersAndSort()
    }

    fun setFilter(state: FilterState) {
        filterState = state
        applyFiltersAndSort()
    }

    fun setSearch(query: String) {
        searchQuery = query
        applyFiltersAndSort()
    }

    fun hidePackage(packageName: String) {
        hiddenPackages.add(packageName)
        prefs.edit().putStringSet(KEY_HIDDEN, hiddenPackages.toSet()).apply()
        _hiddenCount.value = hiddenPackages.size
        applyFiltersAndSort()
    }

    fun unhidePackage(packageName: String) {
        hiddenPackages.remove(packageName)
        prefs.edit().putStringSet(KEY_HIDDEN, hiddenPackages.toSet()).apply()
        _hiddenCount.value = hiddenPackages.size
        applyFiltersAndSort()
    }

    fun refresh() {
        load()
    }

    private val waitingForBinder =
        java.util.concurrent.atomic
            .AtomicBoolean(false)

    @Volatile
    private var parkedOnlyCount = true

    private val binderArrived: rikka.shizuku.Shizuku.OnBinderReceivedListener =
        object : rikka.shizuku.Shizuku.OnBinderReceivedListener {
            override fun onBinderReceived() {
                rikka.shizuku.Shizuku.removeBinderReceivedListener(this)
                waitingForBinder.set(false)
                load(parkedOnlyCount)
            }
        }

    override fun onCleared() {
        rikka.shizuku.Shizuku.removeBinderReceivedListener(binderArrived)
        super.onCleared()
    }

    fun load(onlyCount: Boolean = false) {
        val myGeneration = loadGeneration.incrementAndGet()
        viewModelScope.launch(Dispatchers.IO) {
            try {

                if (!rikka.shizuku.Shizuku.pingBinder()) {
                    parkedOnlyCount = parkedOnlyCount && onlyCount
                    if (waitingForBinder.compareAndSet(false, true)) {
                        rikka.shizuku.Shizuku.addBinderReceivedListenerSticky(binderArrived)
                    }
                    return@launch
                }
                parkedOnlyCount = true
                val allPackages = AuthorizationManager.getPackages()

                if (allPackages.isEmpty() &&
                    ShizukuStateMachine.isRunning() &&
                    (_grantedCount.value?.data ?: 0) > 0
                ) {
                    return@launch
                }

                var granted = 0
                for (pi in allPackages) {
                    val appInfo = pi.applicationInfo ?: continue
                    if (AuthorizationManager.granted(pi.packageName, appInfo.uid)) granted++
                }

                if (myGeneration != loadGeneration.get()) return@launch

                if (!rikka.shizuku.Shizuku.pingBinder()) return@launch

                rawPackages = allPackages
                if (!onlyCount || filterState != FilterState.ALL) {
                    applyFiltersAndSort()
                }
                af.shizuku.manager.ShizukuSettings
                    .setLastGrantedAppCount(granted)
                _grantedCount.postValue(Resource.success(granted))
                _hiddenCount.postValue(hiddenPackages.size)
            } catch (_: CancellationException) {

            } catch (e: Throwable) {
                _packages.postValue(Resource.error(e, null))
                _grantedCount.postValue(Resource.error(e, _grantedCount.value?.data))
            }
        }
    }

    fun regroup() {
        if (filterState == FilterState.ALL && groupByAccess) applyFiltersAndSort()
    }

    private fun applyFiltersAndSort() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val pm = appContext.packageManager

                val labels = HashMap<String, String>(rawPackages.size)

                fun label(pi: PackageInfo): String =
                    labels.getOrPut(pi.packageName) {
                        pi.applicationInfo?.loadLabel(pm)?.toString() ?: pi.packageName
                    }
                val grants = HashMap<String, Boolean>()

                fun granted(pi: PackageInfo): Boolean =
                    grants.getOrPut(pi.packageName) {
                        val appInfo = pi.applicationInfo ?: return@getOrPut false
                        runCatching { AuthorizationManager.granted(pi.packageName, appInfo.uid) }.getOrDefault(false)
                    }
                val filtered =
                    rawPackages.filter { pi ->
                        if (filterState == FilterState.HIDDEN) {
                            if (pi.packageName !in hiddenPackages) return@filter false
                        } else {
                            if (pi.packageName in hiddenPackages) return@filter false
                        }
                        val matchesSearch =
                            searchQuery.isBlank() ||
                                label(pi).contains(searchQuery, ignoreCase = true) ||
                                pi.packageName.contains(searchQuery, ignoreCase = true)
                        val matchesFilter =
                            when (filterState) {
                                FilterState.ALL, FilterState.HIDDEN -> true
                                FilterState.GRANTED -> granted(pi)

                                FilterState.DENIED -> !granted(pi)
                            }
                        matchesSearch && matchesFilter
                    }
                val byName = compareBy<PackageInfo> { label(it).lowercase() }
                val comparator =
                    when (sortOrder) {
                        SortOrder.NAME_ASC -> byName
                        SortOrder.LAST_INSTALLED -> compareByDescending<PackageInfo> { it.firstInstallTime }
                        SortOrder.LAST_UPDATED -> compareByDescending<PackageInfo> { it.lastUpdateTime }

                        SortOrder.GRANTED_FIRST -> compareByDescending<PackageInfo> { granted(it) }.then(byName)
                    }
                val order = if (sortReversed) comparator.reversed() else comparator

                val list =
                    if (filterState == FilterState.ALL && groupByAccess) {
                        val (allowed, others) = filtered.partition { granted(it) }
                        GroupedApps(allowed.sortedWith(order) + others.sortedWith(order), allowed.size)
                    } else {
                        filtered.sortedWith(order)
                    }
                _packages.postValue(Resource.success(list))
            } catch (e: Throwable) {
                _packages.postValue(Resource.error(e, null))
            }
        }
    }

    companion object {
        private const val KEY_HIDDEN = "hidden_packages"
        private const val KEY_SORT = "app_list_sort_order"
        private const val KEY_SORT_REVERSED = "app_list_sort_reversed"
        private const val KEY_GROUP_BY_ACCESS = "app_list_group_by_access"
    }
}
