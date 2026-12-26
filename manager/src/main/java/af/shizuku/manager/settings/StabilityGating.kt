package af.shizuku.manager.settings

import af.shizuku.manager.ShizukuSettings
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.TwoStatePreference

internal fun PreferenceFragmentCompat.hideUnlessUsed(keys: List<String>) {
    val unlocked = ShizukuSettings.isDevOptionsUnlocked()
    for (key in keys) {
        val pref = findPreference<Preference>(key) ?: continue
        val show = unlocked || (pref as? TwoStatePreference)?.isChecked == true
        val parent = pref.parent as? CollapsiblePreferenceCategory
        if (parent != null) parent.setChildAvailable(key, show) else pref.isVisible = show
    }
}
