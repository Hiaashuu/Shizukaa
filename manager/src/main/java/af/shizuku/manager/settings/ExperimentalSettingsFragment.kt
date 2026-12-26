package af.shizuku.manager.settings

import af.shizuku.manager.R
import af.shizuku.manager.ShizukuSettings
import android.os.Bundle
import androidx.preference.TwoStatePreference

class ExperimentalSettingsFragment : BaseSettingsFragment() {
    override fun getTitle(): CharSequence? = getString(R.string.settings_experimental_title)

    override fun onCreateSettingsPreferences(
        savedInstanceState: Bundle?,
        rootKey: String?,
    ) {
        setPreferencesFromResource(R.xml.settings_experimental, rootKey)

        findPreference<TwoStatePreference>(ShizukuSettings.Keys.KEY_EXPERIMENTAL_APP_IDENTITY)?.apply {
            isChecked = ShizukuSettings.isExperimentalAppIdentityEnabled()
            setOnPreferenceChangeListener { _, v ->
                val enabled = v as? Boolean ?: return@setOnPreferenceChangeListener false
                ShizukuSettings.setExperimentalAppIdentityEnabled(enabled)
                if (!enabled) {
                    ShizukuSettings.setAppIconAlias("default")
                    ShizukuSettings.setCustomAppName("")
                    af.shizuku.manager.utils.AppAliasManager
                        .applyAlias(requireContext(), "default")
                }
                true
            }
        }

        findPreference<TwoStatePreference>(ShizukuSettings.Keys.KEY_EXPERIMENTAL_COLOR_SCHEMES)?.setOnPreferenceChangeListener { _, _ ->
            view?.post { (activity as? af.shizuku.core.ui.AppActivity)?.recreateWithoutTransition() }
            true
        }

        findPreference<androidx.preference.Preference>("switch_row_design")?.setOnPreferenceChangeListener { _, _ ->
            view?.post { (activity as? af.shizuku.core.ui.AppActivity)?.recreateWithoutTransition() }
            true
        }

        for (key in listOf("switch_match_icon_color", "settings_layout_editor", "style_status_buttons", "style_nav_bar", "corners_nav_bar")) {
            findPreference<androidx.preference.Preference>(key)?.setOnPreferenceChangeListener { _, _ ->
                view?.post { (activity as? af.shizuku.core.ui.AppActivity)?.recreateWithoutTransition() }
                true
            }
        }

        findPreference<androidx.preference.Preference>("category_experimental")?.isVisible =
            ShizukuSettings.isDevOptionsUnlocked()

        hideUnlessUsed(
            listOf("avf_manager_enabled", "continuity_bridge_enabled", "usb_phone_switch_notify", "software_keystore_fallback_enabled"),
        )

        findPreference<androidx.preference.ListPreference>(ShizukuSettings.Keys.KEY_SPOOF_TARGET)?.setOnPreferenceChangeListener { _, v ->
            val target = v as? String ?: return@setOnPreferenceChangeListener false
            ShizukuSettings.setSpoofTarget(target)
            ShizukuSettings.syncAllPlusFeaturesToServer()
            true
        }
    }
}
