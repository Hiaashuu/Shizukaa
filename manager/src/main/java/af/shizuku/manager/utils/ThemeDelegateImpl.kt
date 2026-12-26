package af.shizuku.manager.utils

import af.shizuku.core.ui.ThemeDelegate
import af.shizuku.manager.R
import af.shizuku.manager.ShizukuSettings
import af.shizuku.manager.app.ThemeHelper
import android.app.UiModeManager
import android.content.Context
import android.content.res.Resources.Theme
import android.os.Build
import rikka.core.res.isNight

class ThemeDelegateImpl : ThemeDelegate {
    override fun getThemeKey(context: Context): String {
        val customAccent = ShizukuSettings.getPreferences().getString("custom_accent", "DEFAULT")
        val palette = ShizukuSettings.getPaletteStyle()
        return ThemeHelper.getTheme(context) + ThemeHelper.isUsingSystemColor() + customAccent + palette +
            ShizukuSettings.isRoundedEdgesEnabled() +
            ShizukuSettings.isExpressiveShapesEnabled() + ShizukuSettings.getShapeStyle() +
            ShizukuSettings.getIconStyle() + ShizukuSettings.getIconColorMode() +
            ShizukuSettings.isOneUiThemeEnabled() + ShizukuSettings.isOneHandedModeEnabled() +
            ShizukuSettings.isBoldTypographyEnabled() + ShizukuSettings.isExpandedHeadersEnabled() +
            ShizukuSettings.getCornerRoundingOverride() + ShizukuSettings.isAmoledPlusEnabled() +
            ShizukuSettings.isHighContrastEnabled() + ShizukuSettings.isExpressiveAnimationsEnabled() +
            ShizukuSettings.isExperimentalColorSchemesEnabled() + contrastLevel(context) +
            ShizukuSettings.isExpressiveDialogsEnabled() +
            (ShizukuSettings.getPreferences()?.let { listOf("style_status_buttons", "style_nav_bar", "corners_nav_bar").joinToString { k -> it.getString(k, "") ?: "" } } ?: "")
    }

    override fun isUsingSystemColor(): Boolean = ThemeHelper.isUsingSystemColor()

    override fun onApplyUserThemeResource(
        context: Context,
        theme: Theme,
        isDecorView: Boolean,
    ) {
        if (ThemeHelper.isUsingSystemColor()) {
            if (context.resources.configuration.isNight()) {
                theme.applyStyle(R.style.ThemeOverlay_DynamicColors_Dark, true)
            } else {
                theme.applyStyle(R.style.ThemeOverlay_DynamicColors_Light, true)
            }
        } else {
            val accent = ShizukuSettings.getPreferences().getString("custom_accent", "DEFAULT")
            val dark = context.resources.configuration.isNight()
            if (applyPalette(context, theme, accent, dark)) {

            } else if (ShizukuSettings.isExperimentalColorSchemesEnabled()) {
                applyGeneratedAccent(context, theme, accent, dark)
            } else {
                applyClassicAccent(context, theme, accent, dark)
            }
        }

        val roundedEdges = ShizukuSettings.isRoundedEdgesEnabled()
        if (roundedEdges && !ShizukuSettings.isExpressiveShapesEnabled()) {

            theme.applyStyle(R.style.ThemeOverlay_Shapes_Standard, true)
        } else if (roundedEdges) {
            val shapeStyleRes =
                when (ShizukuSettings.getShapeStyle()) {
                    "zen" -> 0
                    "classic" -> R.style.ThemeOverlay_Shape_Classic
                    "squircle" -> R.style.ThemeOverlay_Shape_Squircle
                    "cut" -> R.style.ThemeOverlay_Shape_Cut
                    else -> R.style.ThemeOverlay_Shape_Modern
                }
            if (shapeStyleRes != 0) {
                theme.applyStyle(shapeStyleRes, true)
            }
        }

        if (ShizukuSettings.isBoldTypographyEnabled()) {
            theme.applyStyle(R.style.ThemeOverlay_Typography_Bold, true)
        }

        if (ShizukuSettings.isOneUiThemeEnabled()) {
            theme.applyStyle(R.style.ThemeOverlay_OneUI, true)
        }

        val cornerOverlayRes =
            when (ShizukuSettings.getCornerRoundingOverride()) {
                "compact" -> R.style.ThemeOverlay_CornerRounding_Compact
                "subtle" -> R.style.ThemeOverlay_CornerRounding_Subtle
                "gentle" -> R.style.ThemeOverlay_CornerRounding_Gentle
                "moderate" -> R.style.ThemeOverlay_CornerRounding_Moderate
                "standard" -> R.style.ThemeOverlay_CornerRounding_Standard
                "large" -> R.style.ThemeOverlay_CornerRounding_Large
                "expanded" -> R.style.ThemeOverlay_CornerRounding_Expanded
                "maximum" -> R.style.ThemeOverlay_CornerRounding_Maximum
                "ultra" -> R.style.ThemeOverlay_CornerRounding_Ultra
                else -> 0
            }
        if (cornerOverlayRes != 0) {
            theme.applyStyle(cornerOverlayRes, true)
        }

        if (!roundedEdges) {
            theme.applyStyle(R.style.ThemeOverlay_Shape_Sharp, true)
        }

        if (ShizukuSettings.isHighContrastEnabled() &&
            (ThemeHelper.isUsingSystemColor() || (!ShizukuSettings.isExperimentalColorSchemesEnabled() && !usesPalette()))
        ) {
            val dark = context.resources.configuration.isNight()
            theme.applyStyle(if (dark) R.style.ThemeOverlay_HighContrast_Dark else R.style.ThemeOverlay_HighContrast, true)
        }

        if (ShizukuSettings.isWavyProgressEnabled()) {
            theme.applyStyle(R.style.ThemeOverlay_Expressive_Progress, true)
        }

        if (!ShizukuSettings.isExpressiveMotionScheme()) {
            theme.applyStyle(R.style.ThemeOverlay_Motion_Standard, true)
        }

        if (!ShizukuSettings.isExpressiveDialogsEnabled()) {
            theme.applyStyle(R.style.ThemeOverlay_Dialogs_Classic, true)
        }

        val blackStyle = ThemeHelper.getThemeStyleRes(context)
        theme.applyStyle(blackStyle, true)

        if (!ShizukuSettings.isHighContrastEnabled() && contrastLevel(context) == 0) {
            when (blackStyle) {
                R.style.ThemeOverlay_Black -> theme.applyStyle(R.style.ThemeOverlay_Black_Outlines, true)
                R.style.ThemeOverlay_Black_Plus -> theme.applyStyle(R.style.ThemeOverlay_Black_Plus_Outlines, true)
            }
        }
    }

    private fun usesPalette(): Boolean = ShizukuSettings.getPaletteStyle() != "classic"

    private fun applyPalette(
        context: Context,
        theme: Theme,
        accent: String?,
        dark: Boolean,
    ): Boolean {
        if (!usesPalette()) return false
        val style =
            when (val s = ShizukuSettings.getPaletteStyle()) {
                "shizuku" -> "content"
                else -> s
            }
        val name = "theme_overlay_palette_${style}_${(accent ?: "DEFAULT").lowercase()}"
        val array = PALETTE_ARRAYS[name] ?: return false
        applyFromArray(context, theme, array, (if (dark) 3 else 0) + contrastLevel(context))
        return true
    }

    private fun applyGeneratedAccent(
        context: Context,
        theme: Theme,
        accent: String?,
        dark: Boolean,
    ) {

        val array =
            when (accent) {
                "VIOLET" -> R.array.theme_overlay_accent_violet
                "GREEN" -> R.array.theme_overlay_accent_green
                "CRIMSON" -> R.array.theme_overlay_accent_crimson
                "OCEAN" -> R.array.theme_overlay_accent_ocean
                "AMBER" -> R.array.theme_overlay_accent_amber
                "ROSE" -> R.array.theme_overlay_accent_rose
                "SLATE" -> R.array.theme_overlay_accent_slate
                "CYAN" -> R.array.theme_overlay_accent_cyan
                "NEON" -> R.array.theme_overlay_accent_neon
                else -> R.array.theme_overlay_accent_default
            }
        applyFromArray(context, theme, array, (if (dark) 3 else 0) + contrastLevel(context))
    }

    private fun applyClassicAccent(
        context: Context,
        theme: Theme,
        accent: String?,
        dark: Boolean,
    ) {
        val array =
            when (accent) {
                "VIOLET" -> R.array.theme_overlay_accent_classic_violet
                "GREEN" -> R.array.theme_overlay_accent_classic_green
                "CRIMSON" -> R.array.theme_overlay_accent_classic_crimson
                "OCEAN" -> R.array.theme_overlay_accent_classic_ocean
                "AMBER" -> R.array.theme_overlay_accent_classic_amber
                "ROSE" -> R.array.theme_overlay_accent_classic_rose
                "SLATE" -> R.array.theme_overlay_accent_classic_slate
                "CYAN" -> R.array.theme_overlay_accent_classic_cyan
                "NEON" -> R.array.theme_overlay_accent_classic_neon
                else -> return
            }
        applyFromArray(context, theme, array, if (dark) 1 else 0)
    }

    private fun applyFromArray(
        context: Context,
        theme: Theme,
        array: Int,
        index: Int,
    ) {
        val styles = context.resources.obtainTypedArray(array)
        val styleRes = styles.getResourceId(index, 0)
        styles.recycle()
        if (styleRes != 0) theme.applyStyle(styleRes, true)
    }

    private fun contrastLevel(context: Context): Int {
        if (!ShizukuSettings.isExperimentalColorSchemesEnabled() && !usesPalette()) return 0
        if (ShizukuSettings.isHighContrastEnabled()) return 2
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return 0
        val contrast = context.getSystemService(UiModeManager::class.java)?.contrast ?: 0f
        return when {
            contrast >= 2f / 3f -> 2
            contrast >= 1f / 3f -> 1
            else -> 0
        }
    }
}
