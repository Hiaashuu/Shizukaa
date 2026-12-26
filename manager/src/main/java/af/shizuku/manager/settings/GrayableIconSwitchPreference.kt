package af.shizuku.manager.settings

import af.shizuku.manager.R
import af.shizuku.manager.ShizukuSettings
import af.shizuku.manager.utils.MorphMode
import af.shizuku.manager.utils.MorphShapeDrawable
import af.shizuku.manager.utils.MotionUtils.applySpringTouch
import af.shizuku.manager.utils.MotionUtils.springTo
import af.shizuku.manager.utils.springTo
import android.animation.ValueAnimator
import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.preference.PreferenceViewHolder
import androidx.preference.SwitchPreferenceCompat
import com.google.android.material.color.MaterialColors
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.R as MaterialR

open class GrayableIconSwitchPreference
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
    ) : SwitchPreferenceCompat(context, attrs) {
        private var lastItemView: java.lang.ref.WeakReference<View>? = null

        override fun onBindViewHolder(holder: PreferenceViewHolder) {
            super.onBindViewHolder(holder)
            lastItemView = java.lang.ref.WeakReference(holder.itemView)

            holder.itemView.setTag(R.id.tag_switch_row_owner, this)
            holder.itemView.applySpringTouch(scale = 0.985f)

            val icon = holder.itemView.findViewById<ImageView>(android.R.id.icon)
            val morph = icon?.let { morphShapeOf(it) }

            val design = ShizukuSettings.getSwitchRowDesign()
            val iconSwitch = design == DESIGN_ICON_SWITCH && morph != null
            bindSwitch(holder, if (iconSwitch) DESIGN_ICON_SWITCH else design, morph)

            if (icon != null) {
                val morphShape = ShizukuSettings.getIconMorphShape()
                val isMorphShapeActive = morphShape != af.shizuku.manager.utils.ExpressiveShapes.OFF
                val showShape = !ShizukuSettings.isIconMorphOnToggle() || !isMorphShapeActive || isChecked
                morph?.mode = MorphMode.of(ShizukuSettings.getIconMorphMode())
                morph?.progress = if (showShape) 1f else 0f
                if (iconSwitch) {

                    morph!!.strokeColor = MaterialColors.getColor(icon, MaterialR.attr.colorOutline)
                    morph.strokeWidthPx = 2f * icon.resources.displayMetrics.density
                    morph.fillFraction = if (isChecked) 1f else 0f
                    tintGlyph(icon, glyphColor(icon, key), morph.fillFraction)
                    icon.alpha = 1f
                    icon.scaleX = 1f
                    icon.scaleY = 1f
                } else {
                    morph?.fillFraction = 1f

                    if (morph != null && icon.getTag(R.id.tag_icon_glyph_tinted) == true) tintGlyph(icon, glyphColor(icon, key), 1f)

                    af.shizuku.manager.utils.OffStateIcon
                        .apply(icon, on = isChecked && isEnabled, animate = false)
                }
            }
        }

        private fun bindSwitch(
            holder: PreferenceViewHolder,
            design: String,
            morph: MorphShapeDrawable?,
        ) {
            val switchView = holder.findViewById(R.id.switchWidget) as? MaterialSwitch ?: return
            val frame = switchView.parent as? ViewGroup
            var label = frame?.findViewWithTag<TextView>(STATE_LABEL_TAG)
            when (design) {
                DESIGN_ICON_SWITCH -> {
                    switchView.visibility = View.GONE
                    if (label == null && frame != null) {
                        label =
                            TextView(frame.context).apply {
                                tag = STATE_LABEL_TAG
                                setTextAppearance(MaterialR.style.TextAppearance_Material3_LabelMedium)
                            }
                        frame.addView(label)
                    }
                    label?.visibility = View.VISIBLE
                    label?.let { updateStateLabel(it, isChecked) }

                    ViewCompat.setAccessibilityDelegate(
                        holder.itemView,
                        object : AccessibilityDelegateCompat() {
                            override fun onInitializeAccessibilityNodeInfo(
                                host: View,
                                info: AccessibilityNodeInfoCompat,
                            ) {
                                super.onInitializeAccessibilityNodeInfo(host, info)
                                info.className = android.widget.Switch::class.java.name
                                info.isCheckable = true
                                info.isChecked = isChecked
                            }
                        },
                    )
                }
                else -> {
                    switchView.visibility = View.VISIBLE
                    label?.visibility = View.GONE
                    ViewCompat.setAccessibilityDelegate(holder.itemView, null)
                }
            }
            af.shizuku.manager.utils.SwitchDesign
                .applyThumb(switchView, morph?.shapeKey, morph?.offKey, key)
        }

        override fun onClick() {
            val willBeChecked = !isChecked
            super.onClick()
            if (isChecked == willBeChecked) {
                val row = lastItemView?.get()
                if (row == null || row.getTag(R.id.tag_switch_row_owner) !== this) {

                    notifyChanged()
                    return
                }
                if (isChecked) {
                    af.shizuku.manager.utils.HapticUtils
                        .toggleOn(row)
                } else {
                    af.shizuku.manager.utils.HapticUtils
                        .toggleOff(row)
                }
                row.findViewWithTag<TextView>(STATE_LABEL_TAG)?.let { updateStateLabel(it, isChecked) }
                val icon = row.findViewById<ImageView>(android.R.id.icon) ?: return
                val morph = morphShapeOf(icon)
                val morphShape = ShizukuSettings.getIconMorphShape()
                val isMorphShapeActive = morphShape != af.shizuku.manager.utils.ExpressiveShapes.OFF

                if (morph != null && ShizukuSettings.isIconMorphOnToggle() && isMorphShapeActive) {
                    morph.mode = MorphMode.of(ShizukuSettings.getIconMorphMode())
                    morph.springTo(if (isChecked) 1f else 0f)
                }
                if (morph != null && ShizukuSettings.getSwitchRowDesign() == DESIGN_ICON_SWITCH) {
                    val on = glyphColor(icon, key)
                    val off = MaterialColors.getColor(icon, MaterialR.attr.colorOnSurfaceVariant)
                    animateFill(morph, if (isChecked) 1f else 0f) { tintGlyph(icon, on, it, off) }
                } else {

                    af.shizuku.manager.utils.OffStateIcon
                        .apply(icon, on = isChecked, animate = true)
                }
            }
        }
    }

private const val DESIGN_ICON_SWITCH = "icon_switch"
private const val STATE_LABEL_TAG = "switch_state_label"

private fun updateStateLabel(
    label: TextView,
    checked: Boolean,
) {
    label.setText(if (checked) R.string.switch_state_on else R.string.switch_state_off)
    label.setTextColor(
        MaterialColors.getColor(label, if (checked) androidx.appcompat.R.attr.colorPrimary else MaterialR.attr.colorOnSurfaceVariant),
    )
}

private fun animateFill(
    morph: MorphShapeDrawable,
    target: Float,
    onFill: (Float) -> Unit = {},
) {
    val duration = ShizukuSettings.scaledAnimationDuration(200)
    if (duration <= 0L) {
        morph.fillFraction = target
        onFill(target)
        return
    }
    ValueAnimator.ofFloat(morph.fillFraction, target).apply {
        this.duration = duration
        interpolator = af.shizuku.manager.utils.MotionUtils.EMPHASIZED_DECELERATE
        addUpdateListener {
            val f = it.animatedValue as Float
            morph.fillFraction = f
            onFill(f)
        }
        start()
    }
}

private fun tintGlyph(
    icon: ImageView,
    on: Int,
    fill: Float,
    off: Int = MaterialColors.getColor(icon, MaterialR.attr.colorOnSurfaceVariant),
) {
    val glyph = (icon.drawable as? android.graphics.drawable.LayerDrawable)?.takeIf { it.numberOfLayers > 1 }?.getDrawable(1) ?: return
    glyph.setTint(
        androidx.core.graphics.ColorUtils
            .blendARGB(off, on, fill.coerceIn(0f, 1f)),
    )
    icon.setTag(R.id.tag_icon_glyph_tinted, fill < 1f)
}

private fun morphShapeOf(iv: ImageView): MorphShapeDrawable? = ((iv.drawable as? android.graphics.drawable.LayerDrawable)?.getDrawable(0)) as? MorphShapeDrawable

private fun glyphColor(
    icon: ImageView,
    key: String?,
) = af.shizuku.manager.utils.IconStyleHelper
    .twoToneColors(
        icon.context,
        af.shizuku.manager.utils.IconStyleHelper
            .currentColorMode(),
        key,
    ).second
