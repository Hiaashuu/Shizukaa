package af.shizuku.manager.settings

import af.shizuku.manager.R
import af.shizuku.manager.ShizukuLocales
import af.shizuku.manager.ShizukuSettings
import af.shizuku.manager.ShizukuSettings.Keys.*
import af.shizuku.manager.app.ThemeHelper
import af.shizuku.manager.ktx.toHtml
import af.shizuku.manager.utils.CustomTabsHelper
import af.shizuku.manager.utils.TranslationCoverage
import android.os.Build
import android.os.Bundle
import android.text.TextUtils
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.TwoStatePreference
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import rikka.core.util.ResourceUtils
import rikka.material.app.LocaleDelegate
import java.util.Locale

class PersonalizationSettingsFragment : BaseSettingsFragment() {
    private val iconPickerLauncher =
        registerForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts
                .GetContent(),
        ) { uri ->
            if (uri != null) {
                CustomIconStudioBottomSheet
                    .newInstance(uri)
                    .show(childFragmentManager, "CustomIconStudio")
            }
        }

    private fun applyTheme(requiresRecreate: Boolean = false) {
        val v = view
        val apply = {
            if (requiresRecreate) {
                (activity as? af.shizuku.core.ui.AppActivity)?.recreateWithoutTransition()
            } else {
                (activity as? SettingsActivity)?.onThemeChanged()
            }
        }
        if (v != null) v.post { apply() } else apply()
    }

    private fun postRefreshIconStyles() {
        view?.post { refreshIconStyles() } ?: refreshIconStyles()
    }

    override fun getTitle(): CharSequence? = getString(R.string.settings_category_appearance)

    private lateinit var nightModePreference: IntegerConnectedButtonGroupPreference
    private lateinit var darkStylePreference: ConnectedButtonGroupPreference
    private lateinit var useSystemColorPreference: TwoStatePreference
    private lateinit var customAccentPreference: Preference
    private lateinit var paletteStylePreference: Preference
    private lateinit var languagePreference: ListPreference
    private lateinit var expressiveShapesPreference: TwoStatePreference
    private lateinit var iconStylePreference: ConnectedButtonGroupPreference
    private lateinit var iconColorModePreference: ConnectedButtonGroupPreference
    private lateinit var shapeStylePreference: Preference
    private var animationIntensityPreference: ConnectedButtonGroupPreference? = null
    private var animationsModePreference: ConnectedButtonGroupPreference? = null
    private var edgeToEdgePreference: TwoStatePreference? = null
    private var blurUiPreference: TwoStatePreference? = null
    private lateinit var oneUiThemePreference: TwoStatePreference

    override fun onCreateSettingsPreferences(
        savedInstanceState: Bundle?,
        rootKey: String?,
    ) {
        setPreferencesFromResource(R.xml.settings_personalization, rootKey)
        val context = requireContext()

        findPreference<ConnectedButtonGroupPreference>("app_details_mode")?.apply {
            value =
                when {
                    !ShizukuSettings.isShowAppDescriptionsEnabled() -> "off"
                    ShizukuSettings.isShowPlusFeatureHintsEnabled() -> "hints"
                    else -> "on"
                }
            setOnPreferenceChangeListener { _, newValue ->
                ShizukuSettings.setShowAppDescriptionsEnabled(newValue != "off")
                ShizukuSettings.setShowPlusFeatureHintsEnabled(newValue == "hints")
                true
            }
        }

        nightModePreference = requireNotNull(findPreference(KEY_NIGHT_MODE))
        darkStylePreference = requireNotNull(findPreference("dark_style"))
        useSystemColorPreference = requireNotNull(findPreference(KEY_USE_SYSTEM_COLOR))
        customAccentPreference = requireNotNull(findPreference("custom_accent"))
        paletteStylePreference = requireNotNull(findPreference(ShizukuSettings.Keys.KEY_PALETTE_STYLE))

        nightModePreference.apply {
            value = ShizukuSettings.getNightMode()
            setOnPreferenceChangeListener { _, value ->
                if (value is Int) {
                    if (ShizukuSettings.getNightMode() != value) {
                        AppCompatDelegate.setDefaultNightMode(value)
                        syncDependentVisibility()
                        applyTheme(requiresRecreate = true)
                    }
                }
                true
            }
        }

        setChildAvailable(darkStylePreference, ShizukuSettings.getNightMode() != AppCompatDelegate.MODE_NIGHT_NO)
        darkStylePreference.value = currentDarkStyle()
        darkStylePreference.setOnPreferenceChangeListener { _, newValue ->
            val style = newValue as? String ?: return@setOnPreferenceChangeListener false
            ShizukuSettings
                .getPreferences()
                .edit()
                .putBoolean(KEY_BLACK_NIGHT_THEME, style != DARK_STYLE_STANDARD)
                .putBoolean(KEY_AMOLED_PLUS, style == DARK_STYLE_AMOLED)
                .apply()
            if (ResourceUtils.isNightMode(context.resources.configuration)) {
                applyTheme(requiresRecreate = false)
            }
            true
        }

        val systemColorAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        setChildAvailable(useSystemColorPreference, systemColorAvailable)
        useSystemColorPreference.apply {
            if (systemColorAvailable) {
                isChecked = ThemeHelper.isUsingSystemColor()
                setOnPreferenceChangeListener { _, value ->
                    if (value is Boolean) {
                        if (ThemeHelper.isUsingSystemColor() != value) {

                            setChildAvailable(customAccentPreference, !value)
                            paletteStylePreference.isEnabled = !value
                            applyTheme(requiresRecreate = false)
                        }
                    }
                    true
                }
            }
        }

        customAccentPreference.apply {
            setChildAvailable(this, !ThemeHelper.isUsingSystemColor())
            setCustomSummary(getCustomAccentSummary())
            setOnPreferenceChangeListener { _, newValue ->
                if (newValue is String) {
                    val prefs = ShizukuSettings.getPreferences()
                    if (prefs.getString("custom_accent", "DEFAULT") != newValue) {
                        prefs.edit().putString("custom_accent", newValue).apply()
                        setCustomSummary(getCustomAccentSummary(newValue))

                        view?.post { applyTheme(requiresRecreate = true) }
                    }
                }
                true
            }
        }

        paletteStylePreference.apply {
            isEnabled = !ThemeHelper.isUsingSystemColor()
            setOnPreferenceChangeListener { _, newValue ->

                if (newValue is String && ShizukuSettings.getPaletteStyle() != newValue) {
                    view?.post { applyTheme(requiresRecreate = true) }
                }
                true
            }
        }

        findPreference<Preference>(ShizukuSettings.Keys.KEY_HIGH_CONTRAST)?.apply {

            if (ShizukuSettings.isExperimentalColorSchemesEnabled() && !ThemeHelper.isUsingSystemColor()) {
                setCustomSummary(getString(R.string.settings_high_contrast_summary_full))
            }
            setOnPreferenceChangeListener { _, _ ->
                view?.post { applyTheme(requiresRecreate = true) }
                true
            }
        }

        expressiveShapesPreference = requireNotNull(findPreference(KEY_EXPRESSIVE_SHAPES))
        iconStylePreference = requireNotNull(findPreference(KEY_ICON_STYLE))
        iconColorModePreference = requireNotNull(findPreference(KEY_ICON_COLOR_MODE))
        shapeStylePreference = requireNotNull(findPreference(KEY_SHAPE_STYLE))
        animationIntensityPreference = findPreference(KEY_ANIMATION_INTENSITY)

        setChildAvailable(iconColorModePreference, iconStylePreference.value == "twotone")
        setChildAvailable(shapeStylePreference, expressiveShapesPreference.isChecked)

        val morphShapePreference = findPreference<Preference>("icon_morph_shape")
        val morphTogglePreference = findPreference<androidx.preference.TwoStatePreference>("icon_morph_on_toggle")
        val morphOffShapePreference = findPreference<Preference>("icon_morph_off_shape")
        val morphModePreference = findPreference<Preference>("icon_morph_mode")

        fun syncMorphAvailability(
            shapesOn: Boolean = expressiveShapesPreference.isChecked,
            shape: String = ShizukuSettings.getIconMorphShape(),
            morphOn: Boolean = morphTogglePreference?.isChecked ?: ShizukuSettings.isIconMorphOnToggle(),
        ) {
            val morphable =
                shapesOn &&
                    (shape != af.shizuku.manager.utils.ExpressiveShapes.OFF || ShizukuSettings.getShapeStyle() !in setOf("zen", "cut"))
            morphShapePreference?.setAvailable(shapesOn)
            morphTogglePreference?.setAvailable(morphable)
            morphOffShapePreference?.setAvailable(morphable && morphOn)
            morphModePreference?.setAvailable(morphable && morphOn)
        }
        syncMorphAvailability()

        expressiveShapesPreference.setOnPreferenceChangeListener { _, newValue ->
            if (newValue is Boolean) {
                setChildAvailable(shapeStylePreference, newValue)
                syncMorphAvailability(shapesOn = newValue)
            }
            postRefreshIconStyles()
            true
        }
        morphShapePreference?.setOnPreferenceChangeListener { _, newValue ->
            val shape = newValue as? String ?: return@setOnPreferenceChangeListener false
            syncMorphAvailability(shape = shape)

            view?.post {
                postRefreshIconStyles()
            }
            true
        }
        morphTogglePreference?.setOnPreferenceChangeListener { _, newValue ->
            syncMorphAvailability(morphOn = newValue as? Boolean ?: true)
            view?.post { refreshIconStyles() }
            true
        }
        morphOffShapePreference?.setOnPreferenceChangeListener { _, _ ->

            view?.post {
                postRefreshIconStyles()
            }
            true
        }
        morphModePreference?.setOnPreferenceChangeListener { _, _ ->
            view?.post { refreshIconStyles() }
            true
        }

        shapeStylePreference.setOnPreferenceChangeListener { _, _ ->

            view?.post { applyTheme(requiresRecreate = true) }
            true
        }

        iconStylePreference.setOnPreferenceChangeListener { _, newValue ->

            setChildAvailable(iconColorModePreference, newValue == "twotone")
            postRefreshIconStyles()
            true
        }

        iconColorModePreference.setOnPreferenceChangeListener { _, _ ->
            applyTheme(requiresRecreate = false)
            postRefreshIconStyles()
            true
        }

        val cornerPref = findPreference<SliderPreference>("corner_rounding_override")
        val homeCornerPref = findPreference<androidx.preference.TwoStatePreference>("apply_corner_rounding_to_home")

        fun syncCornerAvailability(value: String?) {
            val isCustom = value != null && value != "default"
            homeCornerPref?.isEnabled = isCustom
            if (!isCustom) {
                homeCornerPref?.summary = getString(R.string.settings_apply_corner_rounding_to_home_disabled_hint)
            } else {
                homeCornerPref?.setSummary(R.string.settings_apply_corner_rounding_to_home_summary)
            }
        }
        syncCornerAvailability(cornerPref?.value ?: ShizukuSettings.getCornerRoundingOverride())

        cornerPref?.setOnPreferenceChangeListener { _, newValue ->
            syncCornerAvailability(newValue as? String)
            view?.post { applyTheme(requiresRecreate = true) }
            true
        }

        homeCornerPref?.setOnPreferenceChangeListener { _, _ ->
            true
        }

        listOf(KEY_BOLD_TYPOGRAPHY, KEY_EXPANDED_HEADERS).forEach { key ->
            findPreference<Preference>(key)?.setOnPreferenceChangeListener { _, _ ->
                applyTheme(requiresRecreate = true)
                true
            }
        }

        animationsModePreference =
            findPreference<ConnectedButtonGroupPreference>("animations_mode")?.apply {
                value =
                    when {
                        !ShizukuSettings.isExpressiveAnimationsEnabled() -> "off"
                        ShizukuSettings.isFollowSystemAnimations() -> "system"
                        else -> "custom"
                    }
                setOnPreferenceChangeListener { _, newValue ->
                    val mode = newValue as? String ?: return@setOnPreferenceChangeListener false
                    ShizukuSettings
                        .getPreferences()
                        .edit()
                        .putBoolean(KEY_EXPRESSIVE_ANIMATIONS, mode != "off")
                        .putBoolean(KEY_FOLLOW_SYSTEM_ANIMATIONS, mode == "system")
                        .apply()
                    syncIntensityAvailability(mode)
                    applyTheme(requiresRecreate = false)
                    true
                }
            }

        animationIntensityPreference?.apply {
            value = ShizukuSettings.getAnimationIntensity().coerceIn(0, 3).toString()
            setOnPreferenceChangeListener { _, newValue ->
                val intensity = newValue as? String ?: return@setOnPreferenceChangeListener false
                ShizukuSettings
                    .getPreferences()
                    .edit()
                    .putString(KEY_ANIMATION_INTENSITY, intensity)
                    .apply()
                applyTheme(requiresRecreate = false)
                true
            }
        }

        findPreference<Preference>(ShizukuSettings.Keys.KEY_WAVY_PROGRESS)?.setOnPreferenceChangeListener { _, _ ->
            applyTheme(requiresRecreate = true)
            true
        }

        findPreference<Preference>(ShizukuSettings.Keys.KEY_EXPRESSIVE_MOTION_SCHEME)?.setOnPreferenceChangeListener { _, _ ->
            applyTheme(requiresRecreate = false)
            true
        }
        syncIntensityAvailability()

        findPreference<ConnectedButtonGroupPreference>("status_outline_mode")?.apply {

            optionColors = { mode ->
                if (mode == "off") {
                    null
                } else {
                    val ctx = requireContext()

                    fun c(running: Boolean) =
                        androidx.compose.ui.graphics.Color(
                            af.shizuku.manager.home.StatusOutlineColors
                                .color(ctx, running, mode),
                        )
                    val running =
                        af.shizuku.manager.utils.ShizukuStateMachine
                            .isRunning()
                    OptionColors(current = c(running), showcase = listOf(c(true), c(false)))
                }
            }
            value = if (ShizukuSettings.isShowStatusCardOutlineEnabled()) ShizukuSettings.getStatusCardOutlineStyle() else "off"
            setOnPreferenceChangeListener { _, newValue ->
                val mode = newValue as? String ?: return@setOnPreferenceChangeListener false
                val edit = ShizukuSettings.getPreferences().edit().putBoolean(KEY_SHOW_STATUS_CARD_OUTLINE, mode != "off")
                if (mode != "off") edit.putString(KEY_STATUS_CARD_OUTLINE_STYLE, mode)
                edit.apply()
                applyTheme(requiresRecreate = false)
                true
            }
        }

        findPreference<ConnectedButtonGroupPreference>("haptics_mode")?.apply {
            val prefs = ShizukuSettings.getPreferences()
            value =
                when {
                    !prefs.getBoolean(ShizukuSettings.Keys.KEY_HAPTIC_FEEDBACK, true) -> "off"
                    prefs.getBoolean(ShizukuSettings.Keys.KEY_FOLLOW_SYSTEM_HAPTICS, false) -> "system"
                    else -> "always"
                }
            setOnPreferenceChangeListener { _, newValue ->
                val mode = newValue as? String ?: return@setOnPreferenceChangeListener false
                prefs
                    .edit()
                    .putBoolean(ShizukuSettings.Keys.KEY_HAPTIC_FEEDBACK, mode != "off")
                    .putBoolean(ShizukuSettings.Keys.KEY_FOLLOW_SYSTEM_HAPTICS, mode == "system")
                    .apply()
                true
            }
        }

        findPreference<Preference>("expanded_headers_enabled")?.let {
            setChildAvailable(it, !ShizukuSettings.isOneUiThemeEnabled() && !ShizukuSettings.isOneHandedModeEnabled())
        }

        findPreference<Preference>("rearrange_home_cards")?.setOnPreferenceClickListener {
            af.shizuku.manager.home.HomeEditMode
                .enter(force = true)
            startActivity(
                android.content
                    .Intent(requireContext(), af.shizuku.manager.home.HomeActivity::class.java)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP),
            )
            true
        }

        findPreference<Preference>("category_app_identity")?.isVisible =
            ShizukuSettings.isExperimentalAppIdentityEnabled()

        findPreference<TwoStatePreference>("hide_launcher_icon")?.apply {
            isChecked = ShizukuSettings.isHideLauncherIconEnabled()
            setOnPreferenceChangeListener { pref, newValue ->
                val enable = newValue as? Boolean ?: return@setOnPreferenceChangeListener false
                if (enable) {
                    MaterialAlertDialogBuilder(context)
                        .setTitle(R.string.stealth_mode_enable_title)
                        .setMessage(getString(R.string.stealth_mode_enable_message, context.packageName))
                        .setPositiveButton(R.string.stealth_mode_enable_button) { _, _ ->
                            ShizukuSettings.setHideLauncherIconEnabled(true)
                            af.shizuku.manager.utils.AppAliasManager
                                .applyAlias(context, "")
                            (pref as? TwoStatePreference)?.isChecked = true
                        }.setNegativeButton(android.R.string.cancel) { _, _ ->
                            (pref as? TwoStatePreference)?.isChecked = false
                        }.show()
                    false
                } else {
                    ShizukuSettings.setHideLauncherIconEnabled(false)
                    af.shizuku.manager.utils.AppAliasManager
                        .applyAlias(context, ShizukuSettings.getAppIconAlias())
                    true
                }
            }
        }

        findPreference<EditTextPreference>("custom_app_name")?.apply {

            summaryProvider =
                Preference.SummaryProvider<EditTextPreference> {
                    ShizukuSettings.getCustomAppName(requireContext())
                }
            setOnBindEditTextListener { editText ->
                editText.setText(ShizukuSettings.getCustomAppName(requireContext()))
                editText.setSelection(editText.text.length)
            }
            setOnPreferenceChangeListener { pref, newValue ->
                if (newValue is String) {

                    val name = newValue.trim()
                    ShizukuSettings.setCustomAppName(if (name == getString(R.string.app_name)) "" else name)

                    pref.summaryProvider = pref.summaryProvider
                }

                false
            }
        }

        findPreference<Preference>("custom_icon_studio")?.setOnPreferenceClickListener {
            try {
                CustomIconStudioBottomSheet
                    .newInstance(null)
                    .show(childFragmentManager, "custom_icon_studio")
            } catch (e: Exception) {
                timber.log.Timber.w(e, "Failed to launch custom icon studio")
            }
            true
        }

        findPreference<TwoStatePreference>(KEY_COMPANION_MODE)?.apply {
            isChecked = ShizukuSettings.isCompanionModeEnabled()
            setOnPreferenceChangeListener { _, newValue ->
                if (newValue is Boolean) ShizukuSettings.setCompanionModeEnabled(newValue)
                true
            }
        }

        edgeToEdgePreference = findPreference(KEY_EDGE_TO_EDGE)
        edgeToEdgePreference?.let { pref ->
            pref.isChecked = ShizukuSettings.isEdgeToEdgeEnabled()

            setChildAvailable(pref, Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM)
            pref.setOnPreferenceChangeListener { _, _ ->
                applyTheme(requiresRecreate = false)
                true
            }
        }

        blurUiPreference = findPreference(KEY_BLUR_UI)
        blurUiPreference?.let { pref ->
            pref.isChecked = ShizukuSettings.isBlurUiEnabled()
            setChildAvailable(pref, Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
            pref.setOnPreferenceChangeListener { _, _ ->

                view?.post { applyTheme(requiresRecreate = true) }
                true
            }
        }

        findPreference<TwoStatePreference>(ShizukuSettings.Keys.KEY_EXPRESSIVE_DIALOGS)?.let { pref ->
            pref.isChecked = ShizukuSettings.isExpressiveDialogsEnabled()

            pref.setOnPreferenceChangeListener { _, _ ->
                view?.post { applyTheme(requiresRecreate = true) }
                true
            }
        }
        findPreference<Preference>("expressive_dialogs_preview")?.setOnPreferenceClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.settings_expressive_dialogs_preview_title)
                .setMessage(R.string.settings_expressive_dialogs_preview_message)
                .setPositiveButton(android.R.string.ok, null)
                .setNegativeButton(android.R.string.cancel, null)
                .show()
            true
        }

        oneUiThemePreference = requireNotNull(findPreference(KEY_ONEUI_THEME))
        oneUiThemePreference.isChecked = ShizukuSettings.isOneUiThemeEnabled()
        oneUiThemePreference.setOnPreferenceChangeListener { _, newValue ->
            if (newValue is Boolean) {
                ShizukuSettings
                    .getPreferences()
                    .edit()
                    .putBoolean(KEY_ONEUI_THEME, newValue)
                    .apply()
                view?.post { applyTheme(requiresRecreate = true) }
            }
            true
        }

        findPreference<TwoStatePreference>(KEY_ONE_HANDED_MODE)?.setOnPreferenceChangeListener { _, newValue ->
            if (newValue is Boolean) {
                ShizukuSettings
                    .getPreferences()
                    .edit()
                    .putBoolean(KEY_ONE_HANDED_MODE, newValue)
                    .apply()
                view?.post { applyTheme(requiresRecreate = true) }
            }
            true
        }

        findPreference<androidx.preference.Preference>(af.shizuku.manager.widget.FloatingNavBar.KEY_TABS)?.apply {
            updateNavTabsSummary()
            setOnPreferenceClickListener {
                NavCustomizerSheet.show(parentFragmentManager)
                true
            }
        }

        languagePreference = requireNotNull(findPreference(KEY_LANGUAGE))

        languagePreference.setOnPreferenceChangeListener { _, newValue ->
            if (newValue is String) {
                val locale: Locale =
                    if ("SYSTEM" == newValue) {
                        LocaleDelegate.systemLocale
                    } else {
                        Locale.forLanguageTag(newValue)
                    }

                LocaleDelegate.defaultLocale = locale

                val requested =
                    if ("SYSTEM" == newValue) {
                        LocaleListCompat.getEmptyLocaleList()
                    } else {
                        LocaleListCompat.forLanguageTags(newValue)
                    }
                if (AppCompatDelegate.getApplicationLocales() != requested) {
                    AppCompatDelegate.setApplicationLocales(requested)
                } else {

                    applyTheme(requiresRecreate = false)
                }
            }
            true
        }

        setupLocalePreference(languagePreference)
    }

    private fun syncIntensityAvailability(mode: String? = animationsModePreference?.value) {
        animationIntensityPreference?.let { setChildAvailable(it, mode == "custom") }
    }

    private fun currentDarkStyle(): String =
        when {
            ShizukuSettings.isAmoledPlusEnabled() -> DARK_STYLE_AMOLED
            ThemeHelper.isBlackNightTheme(requireContext()) -> DARK_STYLE_BLACK
            else -> DARK_STYLE_STANDARD
        }

    private val groupVisibilityListener =
        android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "floating_nav_enabled" || key == ShizukuSettings.Keys.KEY_SWIPE_GESTURES_ENABLED) syncGroupVisibility()
        }

    private fun syncGroupVisibility() {
        val navOn =
            af.shizuku.manager.widget.FloatingNavBar
                .isEnabled()
        for (key in listOf("floating_nav_style", "floating_nav_tabs", "floating_nav_label_mode", "floating_nav_autohide")) {
            findPreference<Preference>(key)?.setAvailable(navOn)
        }
        val swipeOn = ShizukuSettings.isSwipeGesturesEnabled()
        for (key in listOf("swipe_preview", "swipe_right_row", "swipe_left_row")) {
            findPreference<Preference>(key)?.setAvailable(swipeOn)
        }
    }

    override fun onStart() {
        super.onStart()
        syncGroupVisibility()
        runCatching { ShizukuSettings.getPreferences().registerOnSharedPreferenceChangeListener(groupVisibilityListener) }
    }

    override fun onStop() {
        runCatching { ShizukuSettings.getPreferences().unregisterOnSharedPreferenceChangeListener(groupVisibilityListener) }
        super.onStop()
    }

    private fun syncDependentVisibility() {
        val nightOn = ShizukuSettings.getNightMode() != AppCompatDelegate.MODE_NIGHT_NO
        setChildAvailable(darkStylePreference, nightOn)
    }

    private fun setChildAvailable(
        pref: Preference,
        available: Boolean,
    ) {
        val key = pref.key
        val category = pref.parent as? CollapsiblePreferenceCategory
        if (key != null && category != null) {
            category.setChildAvailable(key, available)
        } else {
            pref.isVisible = available
        }
    }

    private fun setupLocalePreference(languagePreference: ListPreference) {
        val localeTags = ShizukuLocales.LOCALES
        val displayLocaleTags = ShizukuLocales.DISPLAY_LOCALES

        languagePreference.entryValues = localeTags

        val currentLocaleTag = languagePreference.value
        val currentLocaleIndex = localeTags.indexOf(currentLocaleTag)
        val currentLocale = ShizukuSettings.getLocale()
        val localizedLocales = mutableListOf<CharSequence>()

        for ((index, displayLocale) in displayLocaleTags.withIndex()) {
            if (index == 0) {
                localizedLocales.add(getString(R.string.follow_system))
                continue
            }

            val locale = Locale.forLanguageTag(displayLocale.toString())
            val rawLocaleName =
                if (!TextUtils.isEmpty(locale.script)) {
                    locale.getDisplayScript(locale)
                } else {
                    locale.getDisplayName(locale)
                }
            val localeName =
                if (displayLocale == "az" || displayLocale == "az-AZ") {
                    "Azərbaycan dili"
                } else {
                    rawLocaleName.replaceFirstChar { if (it.isLowerCase()) it.uppercase(locale) else it.toString() }
                }

            val rawLocalizedLocaleName =
                if (!TextUtils.isEmpty(locale.script)) {
                    locale.getDisplayScript(currentLocale)
                } else {
                    locale.getDisplayName(currentLocale)
                }
            val localizedLocaleName = rawLocalizedLocaleName.replaceFirstChar { if (it.isLowerCase()) it.uppercase(currentLocale) else it.toString() }

            val coverage =
                TranslationCoverage
                    .of(locale)
                    ?.takeIf { it[0] < 100 }
                    ?.let { getString(R.string.translation_coverage_line, it[0], it[1]) }
            val coverageHtml = coverage?.let { "<br><small>$it</small>" }.orEmpty()
            localizedLocales.add(
                if (index != currentLocaleIndex) {
                    "$localeName<br><small>$localizedLocaleName</small>$coverageHtml".toHtml()
                } else {
                    localizedLocaleName
                },
            )
        }

        languagePreference.entries = localizedLocales.toTypedArray()

        languagePreference.setCustomSummary(
            when {
                TextUtils.isEmpty(currentLocaleTag) || "SYSTEM" == currentLocaleTag -> {
                    getString(R.string.follow_system)
                }
                currentLocaleIndex != -1 -> {
                    val localizedLocale = localizedLocales[currentLocaleIndex]
                    val newLineIndex = localizedLocale.indexOf('\n')
                    if (newLineIndex == -1) {
                        localizedLocale.toString()
                    } else {
                        localizedLocale.subSequence(0, newLineIndex).toString()
                    }
                }
                else -> {
                    ""
                }
            },
        )
    }

    private fun getCustomAccentSummary(value: String? = null): String {
        val currentValue = value ?: ShizukuSettings.getPreferences().getString("custom_accent", "DEFAULT")
        return when (currentValue) {
            "VIOLET" -> getString(R.string.settings_accent_violet_applied)
            "GREEN" -> getString(R.string.settings_accent_green_applied)
            "CRIMSON" -> getString(R.string.settings_accent_crimson_applied)
            "OCEAN" -> getString(R.string.settings_accent_ocean_applied)
            "AMBER" -> getString(R.string.settings_accent_amber_applied)
            "ROSE" -> getString(R.string.settings_accent_rose_applied)
            "SLATE" -> getString(R.string.settings_accent_slate_applied)
            "DEFAULT", null -> getString(R.string.settings_accent_default_applied)

            else -> {
                val values = resources.getStringArray(R.array.custom_accents_values)
                resources.getStringArray(R.array.custom_accents).getOrNull(values.indexOf(currentValue))
                    ?: getString(R.string.settings_accent_default_applied)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        updateNavTabsSummary()
    }

    private fun updateNavTabsSummary() {
        findPreference<androidx.preference.Preference>(af.shizuku.manager.widget.FloatingNavBar.KEY_TABS)?.let { pref ->
            val context = context ?: return
            val names =
                af.shizuku.manager.widget.FloatingNavBar
                    .getActiveTabOrderNames(context)
            pref.summary = getString(R.string.settings_floating_nav_tabs_summary, names.joinToString(" • "))
        }
    }
}

private const val DARK_STYLE_STANDARD = "standard"
private const val DARK_STYLE_BLACK = "black"
private const val DARK_STYLE_AMOLED = "amoled"
