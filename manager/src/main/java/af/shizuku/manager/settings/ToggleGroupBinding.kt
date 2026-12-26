package af.shizuku.manager.settings

import af.shizuku.manager.ShizukuSettings
import android.content.SharedPreferences
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.preference.TwoStatePreference

fun BaseSettingsFragment.bindToggleGroup(
    groupKey: String,
    categoryKey: String,
    rowKeys: List<String>,
    labels: List<String>,
) {
    val group = findPreference<ConnectedToggleGroupPreference>(groupKey) ?: return

    val category = findPreference<CollapsiblePreferenceCategory>(categoryKey)
    val rows = rowKeys.mapNotNull { findPreference<TwoStatePreference>(it) }
    val preview = ShizukuSettings.isExpressiveControlsPreviewEnabled() && rows.size == rowKeys.size && category != null
    category?.setChildAvailable(groupKey, preview)
    if (!preview) {
        group.isVisible = false
        return
    }
    group.labels = labels
    group.isChecked = { rows[it].isChecked }
    group.onToggle = { index, checked ->
        val row = rows[index]
        if (row.callChangeListener(checked)) row.isChecked = checked
        group.refresh()
    }
    rows.forEach { category?.setChildAvailable(it.key, false) }
    val keys = rowKeys.toSet()
    val prefs = preferenceManager.sharedPreferences ?: return
    val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key -> if (key in keys) group.refresh() }
    prefs.registerOnSharedPreferenceChangeListener(listener)
    lifecycle.addObserver(
        object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                prefs.unregisterOnSharedPreferenceChangeListener(listener)
            }
        },
    )
}
