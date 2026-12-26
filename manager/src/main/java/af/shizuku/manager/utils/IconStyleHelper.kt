package af.shizuku.manager.utils

import af.shizuku.manager.R
import af.shizuku.manager.ShizukuSettings
import af.shizuku.manager.ktx.themeColor
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.widget.ImageView
import androidx.preference.PreferenceGroup
import com.google.android.material.color.MaterialColors
import com.google.android.material.color.utilities.Hct
import kotlin.math.abs
import kotlin.math.min

object IconStyleHelper {
    enum class Style(
        val key: String,
    ) {
        STANDARD("standard"),
        OUTLINED("outlined"),
        TWO_TONE("twotone"),
        ;

        companion object {
            fun fromKey(key: String?): Style = values().firstOrNull { it.key == key } ?: TWO_TONE
        }
    }

    enum class ColorMode(
        val key: String,
    ) {
        NONE("none"),
        UNIFORM("uniform"),
        PER_ICON("per_icon"),
        ;

        companion object {
            fun fromKey(key: String?): ColorMode = values().firstOrNull { it.key == key } ?: UNIFORM
        }
    }

    private const val HUE_SLOTS = 12

    fun current(): Style = Style.fromKey(ShizukuSettings.getIconStyle())

    fun currentColorMode(): ColorMode = ColorMode.fromKey(ShizukuSettings.getIconColorMode())

    fun applyToTree(
        context: Context,
        group: PreferenceGroup,
        style: Style = current(),
        colorMode: ColorMode = currentColorMode(),
    ) {
        var styledCount = 0
        for (i in 0 until group.preferenceCount) {
            val pref = group.getPreference(i)
            if (pref is PreferenceGroup) {
                applyToTree(context, pref, style, colorMode)

                if (pref is androidx.preference.PreferenceCategory) continue
            }
            pref.icon?.let { original ->
                pref.icon = stylize(context, original, style, colorMode, seedKey = pref.key)
                styledCount++
            }
        }
        timber.log.Timber.tag("IconStyleHelper").d(
            "applyToTree: styled %d icons in group '%s' (style=%s, mode=%s)",
            styledCount,
            group.key ?: group.title ?: "root",
            style,
            colorMode,
        )
    }

    fun stylize(
        context: Context,
        original: Drawable,
        style: Style = current(),
        colorMode: ColorMode = currentColorMode(),
        seedKey: String? = null,

        insetDp: Int = 8,
    ): Drawable {
        val mutable = original.mutate()
        return when (style) {
            Style.STANDARD -> tinted(mutable, resolveColor(context, R.attr.colorPrimary))
            Style.OUTLINED -> tinted(mutable, resolveColor(context, R.attr.colorOnSurfaceVariant))
            Style.TWO_TONE -> {
                val (bgColor, fgColor) = twoToneColors(context, colorMode, seedKey)
                val bg = pillBackground(context, bgColor)
                val fg = tinted(mutable, fgColor)
                val density = context.resources.displayMetrics.density
                if (bg is MorphShapeDrawable) {
                    morphLayers(bg, fg, insetDp, density)
                } else {
                    LayerDrawable(arrayOf(bg, InsetDrawable(fg, (insetDp * density).toInt())))
                }
            }
        }
    }

    private const val CARD_ICON_PADDING_DP = 12

    private const val MORPH_CONTAINER_DP = 40
    private const val ICON_DP = 24

    private fun morphLayers(
        bg: MorphShapeDrawable,
        fg: Drawable,
        insetDp: Int,
        density: Float,
    ): Drawable {
        val containerDp = if (insetDp >= CARD_ICON_PADDING_DP) ICON_DP + 2 * CARD_ICON_PADDING_DP else MORPH_CONTAINER_DP
        val iconDp = containerDp * ExpressiveShapes.iconFraction(bg.shapeKey, max = ICON_DP.toFloat() / containerDp)
        val container = (containerDp * density).toInt()
        val icon = (iconDp * density).toInt()
        return LayerDrawable(arrayOf(bg, fg)).apply {
            setLayerSize(0, container, container)
            setLayerGravity(0, android.view.Gravity.CENTER)
            setLayerSize(1, icon, icon)
            setLayerGravity(1, android.view.Gravity.CENTER)
        }
    }

    fun applyToCardIcon(
        imageView: ImageView,
        original: Drawable,
        seedKey: String,
        style: Style = current(),
        colorMode: ColorMode = currentColorMode(),
    ) {
        val context = imageView.context
        imageView.background = null
        imageView.imageTintList = null
        val padding = if (style == Style.TWO_TONE) 0 else (CARD_ICON_PADDING_DP * context.resources.displayMetrics.density).toInt()
        imageView.setPadding(padding, padding, padding, padding)
        imageView.setImageDrawable(stylize(context, original, style, colorMode, seedKey, insetDp = CARD_ICON_PADDING_DP))
    }

    private var cachedPrimary: Int = 0
    private val perIconColorCache = arrayOfNulls<Pair<Int, Int>>(HUE_SLOTS)

    fun twoToneColors(
        context: Context,
        colorMode: ColorMode,
        seedKey: String?,
    ): Pair<Int, Int> =
        when (colorMode) {
            ColorMode.NONE ->
                resolveColor(context, R.attr.colorSurfaceVariant) to resolveColor(context, R.attr.colorOnSurfaceVariant)
            ColorMode.UNIFORM ->
                resolveColor(context, R.attr.colorPrimaryContainer) to resolveColor(context, R.attr.colorOnPrimaryContainer)
            ColorMode.PER_ICON -> {
                val primary = resolveColor(context, R.attr.colorPrimary)
                if (primary != cachedPrimary) {
                    cachedPrimary = primary
                    java.util.Arrays.fill(perIconColorCache, null)
                }
                val slot = if (seedKey.isNullOrEmpty()) 0 else abs(seedKey.hashCode()) % HUE_SLOTS
                perIconColorCache[slot] ?: run {
                    val baseHct = Hct.fromInt(primary)
                    val hue = (baseHct.hue + slot * (360.0 / HUE_SLOTS)) % 360.0
                    val seedColor = Hct.from(hue, baseHct.chroma, baseHct.tone).toInt()
                    val harmonized = MaterialColors.harmonize(seedColor, primary)
                    val roles = MaterialColors.getColorRoles(context, harmonized)
                    val pair = roles.accentContainer to roles.onAccentContainer
                    perIconColorCache[slot] = pair
                    pair
                }
            }
        }

    fun pillBackground(
        context: Context,
        color: Int,
    ): Drawable {
        if (!ShizukuSettings.isRoundedEdgesEnabled()) {
            return GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 0f
                setColor(color)
            }
        }
        if (!ShizukuSettings.isExpressiveShapesEnabled()) {
            return GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(color)
            }
        }
        val morphShape = ShizukuSettings.getIconMorphShape()
        val offShape = ShizukuSettings.getIconMorphOffShape()
        if (morphShape != ExpressiveShapes.OFF) return MorphShapeDrawable(color, morphShape, offShape)
        val density = context.resources.displayMetrics.density

        val roundedCorner =
            when (ShizukuSettings.getShapeStyle()) {
                "zen", "cut" -> null
                "classic" -> 2f * density
                "squircle" -> 14f * density
                else ->

                    (
                        af.shizuku.manager.utils.CornerScale
                            .dp(ShizukuSettings.getCornerRoundingOverride()) * 0.375f
                    ).coerceIn(2f, 20f) * density
            }
        if (roundedCorner != null) {

            return MorphShapeDrawable(color, ExpressiveShapes.rectKey(roundedCorner / (20f * density)), offShape, roundedCorner)
        }
        return if (ShizukuSettings.getShapeStyle() == "cut") {
            cutDrawable(context, color)
        } else {
            GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(color)
            }
        }
    }

    private fun cutDrawable(
        context: Context,
        color: Int,
    ): Drawable {
        val cutFraction = 0.28f
        val paint =
            android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                style = android.graphics.Paint.Style.FILL
                this.color = color
            }
        return object : Drawable() {
            private val path = android.graphics.Path()

            override fun onBoundsChange(bounds: android.graphics.Rect) {
                super.onBoundsChange(bounds)
                val w = bounds.width().toFloat()
                val h = bounds.height().toFloat()
                val cut = min(w, h) * cutFraction
                path.reset()
                path.moveTo(cut, 0f)
                path.lineTo(w - cut, 0f)
                path.lineTo(w, cut)
                path.lineTo(w, h - cut)
                path.lineTo(w - cut, h)
                path.lineTo(cut, h)
                path.lineTo(0f, h - cut)
                path.lineTo(0f, cut)
                path.close()
            }

            override fun draw(canvas: android.graphics.Canvas) {
                canvas.drawPath(path, paint)
            }

            override fun setAlpha(alpha: Int) {
                paint.alpha = alpha
            }

            override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {
                paint.colorFilter = colorFilter
            }

            @Deprecated("Deprecated in Java", ReplaceWith("PixelFormat.TRANSLUCENT"))
            override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
        }
    }

    private fun leafDrawable(
        context: Context,
        color: Int,
    ): Drawable {
        val density = context.resources.displayMetrics.density
        val tight = 4f * density
        val wide = 20f * density
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadii =
                floatArrayOf(
                    tight,
                    tight,
                    wide,
                    wide,
                    tight,
                    tight,
                    tight,
                    tight,
                )
            setColor(color)
        }
    }

    fun applyToStatusCardIcon(
        imageView: ImageView,
        pillColor: Int,
        tintColor: Int,
    ) {
        val context = imageView.context
        val pill = pillBackground(context, pillColor)

        imageView.backgroundTintList = null
        imageView.background = pill
        imageView.imageTintList = ColorStateList.valueOf(tintColor)
        val slotDp = ICON_DP + 2 * CARD_ICON_PADDING_DP
        val iconDp =
            if (pill is MorphShapeDrawable) {
                slotDp * ExpressiveShapes.iconFraction(pill.shapeKey, max = ICON_DP.toFloat() / slotDp)
            } else {
                ICON_DP.toFloat()
            }
        val padding = ((slotDp - iconDp) / 2 * context.resources.displayMetrics.density).toInt()
        imageView.setPadding(padding, padding, padding, padding)
    }

    private fun tinted(
        drawable: Drawable,
        color: Int,
    ): Drawable {
        drawable.setTintList(ColorStateList.valueOf(color))
        return drawable
    }

    private fun resolveColor(
        context: Context,
        attr: Int,
    ): Int = context.themeColor(attr)
}
