package af.shizuku.manager.utils

import af.shizuku.manager.R
import af.shizuku.manager.ShizukuSettings
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import com.google.android.material.color.MaterialColors
import com.google.android.material.materialswitch.MaterialSwitch

object SwitchDesign {
    const val STANDARD = "standard"
    const val ICON_SWITCH = "icon_switch"
    const val SHAPE_THUMB = "shape_thumb"

    private object NoDrawable

    fun applyThumb(
        switch: MaterialSwitch,
        onKey: String? = null,
        offKey: String? = null,
        colorKey: String? = null,
    ) {
        applyIconColors(switch, colorKey)
        if (ShizukuSettings.getSwitchRowDesign() == SHAPE_THUMB) {
            if (switch.getTag(R.id.tag_switch_default_thumb) == null) {
                switch.setTag(R.id.tag_switch_default_thumb, switch.thumbDrawable ?: NoDrawable)
            }

            val key = thumbKey(switch, onKey, offKey)
            if (switch.getTag(R.id.tag_switch_shape_thumb_key) != key || switch.thumbDrawable !is MorphShapeDrawable) {
                switch.thumbDrawable = shapeThumb(switch, onKey, offKey)
                switch.setTag(R.id.tag_switch_shape_thumb_key, key)
            }
        } else {
            switch.setTag(R.id.tag_switch_shape_thumb_key, null)
            val defaultThumb = switch.getTag(R.id.tag_switch_default_thumb)
            if (defaultThumb != null && defaultThumb !== NoDrawable) {
                switch.thumbDrawable = defaultThumb as? Drawable
            }
        }

        switch.setThumbIconResource(R.drawable.m3_switch_thumb_icon)
    }

    private fun applyIconColors(
        switch: MaterialSwitch,
        colorKey: String?,
    ) {
        if (switch.getTag(R.id.tag_switch_default_track_tint) == null) {
            switch.setTag(R.id.tag_switch_default_track_tint, switch.trackTintList ?: NoDrawable)
            switch.setTag(R.id.tag_switch_default_thumb_tint, switch.thumbTintList ?: NoDrawable)
        }
        if (ShizukuSettings.isSwitchMatchIconColorEnabled()) {
            val (container, glyph) =
                IconStyleHelper.twoToneColors(switch.context, IconStyleHelper.currentColorMode(), colorKey)
            val defaultTrack = switch.getTag(R.id.tag_switch_default_track_tint) as? ColorStateList
            val defaultThumb = switch.getTag(R.id.tag_switch_default_thumb_tint) as? ColorStateList
            switch.trackTintList = defaultTrack?.let { mergeChecked(it, container) }
            switch.thumbTintList = defaultThumb?.let { mergeChecked(it, glyph) }
        } else {
            (switch.getTag(R.id.tag_switch_default_track_tint) as? ColorStateList)?.let { switch.trackTintList = it }
            (switch.getTag(R.id.tag_switch_default_thumb_tint) as? ColorStateList)?.let { switch.thumbTintList = it }
        }
    }

    private fun mergeChecked(
        base: ColorStateList,
        color: Int,
    ): ColorStateList {
        val enabledChecked = intArrayOf(android.R.attr.state_enabled, android.R.attr.state_checked)
        val checked = intArrayOf(android.R.attr.state_checked)
        val fallback = intArrayOf()
        val offColor = base.getColorForState(intArrayOf(android.R.attr.state_enabled), base.defaultColor)
        val disabled = base.getColorForState(intArrayOf(-android.R.attr.state_enabled), base.defaultColor)
        return ColorStateList(
            arrayOf(intArrayOf(-android.R.attr.state_enabled), enabledChecked, checked, fallback),
            intArrayOf(disabled, color, color, offColor),
        )
    }

    private fun thumbKey(
        switch: MaterialSwitch,
        onKey: String?,
        offKey: String?,
    ) = listOf(
        onKey ?: ShizukuSettings.getIconMorphShape(),
        offKey ?: ShizukuSettings.getIconMorphOffShape(),
        ShizukuSettings.getIconMorphMode(),
        MaterialColors.getColor(switch, com.google.android.material.R.attr.colorOnPrimary),
    ).joinToString("|")

    private fun shapeThumb(
        switch: MaterialSwitch,
        onKey: String?,
        offKey: String?,
    ): Drawable {
        val density = switch.resources.displayMetrics.density
        val picked = ShizukuSettings.getIconMorphShape().takeIf { it != ExpressiveShapes.OFF }
        return MorphShapeDrawable(
            MaterialColors.getColor(switch, com.google.android.material.R.attr.colorOnPrimary),
            onKey ?: picked ?: ExpressiveShapes.rectKey(0.5f),
            offKey ?: ShizukuSettings.getIconMorphOffShape(),
        ).apply {
            mode = MorphMode.of(ShizukuSettings.getIconMorphMode())
            intrinsicSizePx = (24 * density).toInt()

            shrinkWhenOff = false
            followsCheckedState = true
            growWhenPressed = true
        }
    }
}
