package af.shizuku.manager.utils

import af.shizuku.manager.ShizukuSettings

enum class SurfaceStyle { AUTO, MATERIAL, AMOLED, GLASS }

enum class Surface(
    val key: String,
) {
    STATUS_BUTTONS("style_status_buttons"),
    NAV_BAR("style_nav_bar"),
    ;

    val cornerKey: String get() = key.replace("style_", "corners_")
}

enum class SurfaceCorners { FOLLOW, SHARP, SOFT, ROUND, PILL }

object CornerScale {
    fun dp(value: String?): Float =
        when (value) {
            "sharp" -> 0f
            "compact" -> 8f
            "subtle" -> 14f
            "gentle" -> 20f
            "moderate" -> 24f
            "standard" -> 28f
            "large" -> 36f
            "expanded" -> 40f
            "maximum" -> 44f
            "ultra" -> 52f
            else -> 32f
        }

    fun scaled(baseDp: Float): Float = baseDp * globalDp() / 32f

    fun globalDp(): Float = if (!ShizukuSettings.isRoundedEdgesEnabled()) 0f else dp(ShizukuSettings.getCornerRoundingOverride())
}

object SurfaceStyles {
    fun get(surface: Surface): SurfaceStyle {
        val value = runCatching { ShizukuSettings.getPreferences()?.getString(surface.key, null) }.getOrNull()
        return SurfaceStyle.entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: SurfaceStyle.AUTO
    }

    fun navBarBlur(): Boolean =
        when (get(Surface.NAV_BAR)) {
            SurfaceStyle.GLASS -> true
            SurfaceStyle.MATERIAL, SurfaceStyle.AMOLED -> false
            SurfaceStyle.AUTO -> ShizukuSettings.isBlurUiEnabled()
        }

    fun navBarAmoled(isNight: Boolean): Boolean =
        isNight &&
            when (get(Surface.NAV_BAR)) {
                SurfaceStyle.AMOLED -> true
                SurfaceStyle.MATERIAL, SurfaceStyle.GLASS -> false
                SurfaceStyle.AUTO -> false
            }

    fun corners(surface: Surface): SurfaceCorners {
        val value = runCatching { ShizukuSettings.getPreferences()?.getString(surface.cornerKey, null) }.getOrNull()
        return SurfaceCorners.entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: SurfaceCorners.FOLLOW
    }

    fun cornerDp(
        surface: Surface,
        globalDp: Float,
    ): Float =
        when (corners(surface)) {
            SurfaceCorners.FOLLOW -> globalDp
            SurfaceCorners.SHARP -> 0f
            SurfaceCorners.SOFT -> 12f
            SurfaceCorners.ROUND -> 24f
            SurfaceCorners.PILL -> 999f
        }
}
