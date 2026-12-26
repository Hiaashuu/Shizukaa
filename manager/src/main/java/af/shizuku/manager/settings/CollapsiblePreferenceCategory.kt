package af.shizuku.manager.settings

import af.shizuku.manager.R
import af.shizuku.manager.ShizukuSettings
import af.shizuku.manager.utils.MotionUtils.cancelSpring
import af.shizuku.manager.utils.MotionUtils.springTo
import android.content.Context
import android.content.SharedPreferences
import android.util.AttributeSet
import androidx.core.view.ViewCompat
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceManager
import androidx.preference.PreferenceViewHolder
import androidx.preference.TwoStatePreference

class CollapsiblePreferenceCategory
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
    ) : PreferenceCategory(context, attrs) {
        private var expanded = false
        var onExpansionChanged: ((Boolean) -> Unit)? = null

        private var defaultExpanded = false
        private var collapsible = true
        val isCollapsible: Boolean get() = collapsible

        private val unavailableChildKeys = mutableSetOf<String>()

        private val childChangeListener =
            SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (!expanded && key != null) {
                    val childKeys = (0 until preferenceCount).mapNotNull { getPreference(it).key }.toSet()
                    if (key in childKeys) notifyChanged()
                }
            }
        private var prefListenerRegistered = false

        init {
            layoutResource = R.layout.collapsible_preference_category_card

            val a = context.obtainStyledAttributes(attrs, intArrayOf(android.R.attr.defaultValue, R.attr.collapsible))
            defaultExpanded = a.getBoolean(0, false)
            collapsible = a.getBoolean(1, true)
            a.recycle()

            expanded = if (collapsible) defaultExpanded else true
            isSelectable = collapsible
            if (!collapsible) layoutResource = R.layout.preference_section_label
        }

        override fun onBindViewHolder(holder: PreferenceViewHolder) {
            super.onBindViewHolder(holder)

            if (!collapsible) {

                holder.itemView.tag = "section_label"
                holder.isDividerAllowedAbove = false
                holder.isDividerAllowedBelow = false
                return
            }
            holder.itemView.tag = "category_header"

            val cornerStyle = ShizukuSettings.getPreferences().getString("settings_card_corner_style", "global") ?: "global"
            if (cornerStyle != "global") {
                val card = holder.itemView as? com.google.android.material.card.MaterialCardView
                if (card != null) {
                    val density = card.context.resources.displayMetrics.density
                    card.radius =
                        when (cornerStyle) {
                            "sharp" -> 0f
                            "rounded" -> 16f * density
                            "large" -> 20f * density
                            "squircle" -> 28f * density
                            "xlarge" -> 32f * density
                            else -> card.radius
                        }
                }
            }

            val (activeCount, totalSwitches) = countActiveSwitches()
            val ctx = holder.itemView.context
            val density = ctx.resources.displayMetrics.density

            val iconView = holder.findViewById(android.R.id.icon) as? android.widget.ImageView
            if (iconView != null) {
                val catIcon = icon
                if (catIcon != null) {
                    iconView.setImageDrawable(catIcon)
                    iconView.visibility = android.view.View.VISIBLE
                    val style =
                        af.shizuku.manager.utils.IconStyleHelper
                            .current()
                    if (style == af.shizuku.manager.utils.IconStyleHelper.Style.TWO_TONE) {

                        val (accentBg, accentFg) =
                            af.shizuku.manager.utils.IconStyleHelper.twoToneColors(
                                ctx,
                                af.shizuku.manager.utils.IconStyleHelper
                                    .currentColorMode(),
                                key,
                            )
                        val bgColor =
                            if (activeCount > 0 && collapsible) {
                                accentBg
                            } else {

                                val onSurface =
                                    com.google.android.material.color.MaterialColors.getColor(
                                        ctx,
                                        com.google.android.material.R.attr.colorOnSurface,
                                        android.graphics.Color.WHITE,
                                    )
                                val cardBg =
                                    com.google.android.material.color.MaterialColors.getColor(
                                        ctx,
                                        com.google.android.material.R.attr.colorSurfaceContainerHigh,
                                        0xFF2A2D34.toInt(),
                                    )
                                androidx.core.graphics.ColorUtils.compositeColors(
                                    androidx.core.graphics.ColorUtils
                                        .setAlphaComponent(onSurface, 0x24),
                                    cardBg,
                                )
                            }
                        val fgColor =
                            if (activeCount > 0 && collapsible) {
                                accentFg
                            } else {
                                com.google.android.material.color.MaterialColors.getColor(
                                    ctx,
                                    com.google.android.material.R.attr.colorOnSurfaceVariant,
                                    android.graphics.Color.GRAY,
                                )
                            }
                        val pill =
                            af.shizuku.manager.utils.IconStyleHelper
                                .pillBackground(ctx, bgColor)
                        val pad = (6 * density).toInt()
                        iconView.setPadding(pad, pad, pad, pad)
                        iconView.background = pill
                        iconView.imageTintList =
                            android.content.res.ColorStateList
                                .valueOf(fgColor)
                    } else {
                        iconView.setPadding(0, 0, 0, 0)
                        iconView.background = null
                        val iconColor =
                            if (style == af.shizuku.manager.utils.IconStyleHelper.Style.OUTLINED) {
                                com.google.android.material.color.MaterialColors.getColor(
                                    ctx,
                                    com.google.android.material.R.attr.colorOnSurfaceVariant,
                                    android.graphics.Color.GRAY,
                                )
                            } else {
                                com.google.android.material.color.MaterialColors.getColor(
                                    ctx,
                                    androidx.appcompat.R.attr.colorPrimary,
                                    android.graphics.Color.BLUE,
                                )
                            }
                        iconView.imageTintList =
                            android.content.res.ColorStateList
                                .valueOf(iconColor)
                    }
                } else {
                    iconView.visibility = android.view.View.GONE
                }
            }

            val summaryView = holder.findViewById(android.R.id.summary) as? android.widget.TextView
            if (summaryView != null) {
                if (!collapsible || expanded || activeCount == 0) {
                    summaryView.visibility = android.view.View.GONE
                    summaryView.background = null
                    summaryView.setPadding(0, 0, 0, 0)
                } else {
                    val chipBgColor =
                        com.google.android.material.color.MaterialColors.getColor(
                            ctx,
                            com.google.android.material.R.attr.colorSecondaryContainer,
                            0xFFE8DEF8.toInt(),
                        )
                    val chipTextColor =
                        com.google.android.material.color.MaterialColors.getColor(
                            ctx,
                            com.google.android.material.R.attr.colorOnSecondaryContainer,
                            0xFF1D192B.toInt(),
                        )
                    val chipBg =
                        android.graphics.drawable.GradientDrawable().apply {
                            shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                            cornerRadius = 100f * density
                            setColor(chipBgColor)
                        }
                    val padH = (7 * density).toInt()
                    val padV = (2 * density).toInt()
                    summaryView.background = chipBg
                    summaryView.setPadding(padH, padV, padH, padV)
                    summaryView.setTextColor(chipTextColor)

                    summaryView.text =
                        ctx.getString(R.string.settings_category_active_count, activeCount, totalSwitches)
                    summaryView.visibility = android.view.View.VISIBLE
                }
            }

            val arrow = holder.findViewById(R.id.category_arrow)
            val arrowContainer = holder.findViewById(R.id.category_arrow_container)
            if (!collapsible) {
                arrow?.visibility = android.view.View.GONE
                arrowContainer?.visibility = android.view.View.GONE
                holder.itemView.setOnClickListener(null)
                holder.itemView.isClickable = false
                return
            } else {
                arrow?.visibility = android.view.View.VISIBLE
                arrowContainer?.visibility = android.view.View.VISIBLE
            }

            arrow?.cancelSpring(SpringAnimation.ROTATION)
            arrow?.rotation = if (expanded) 180f else 0f
            updateExpandedStateDescription(holder.itemView)

            holder.itemView.setOnClickListener {
                expanded = !expanded
                if (expanded) {
                    af.shizuku.manager.utils.HapticUtils
                        .toggleOn(holder.itemView)
                } else {
                    af.shizuku.manager.utils.HapticUtils
                        .toggleOff(holder.itemView)
                }
                if (shouldPersist()) persistBoolean(expanded)

                arrow?.springTo(
                    SpringAnimation.ROTATION,
                    if (expanded) 180f else 0f,
                    com.google.android.material.R.attr.motionSpringDefaultSpatial,
                )

                updateChildren()
                updateExpandedStateDescription(holder.itemView)
                onExpansionChanged?.invoke(expanded)
                if (expanded) {
                    val rv = holder.itemView.parent as? androidx.recyclerview.widget.RecyclerView
                    rv?.postDelayed({
                        val visibleChildren = (0 until preferenceCount).count { getPreference(it).isVisible }
                        if (visibleChildren > 0 && holder.itemView.isAttachedToWindow) {
                            val rvVisibleBottom = rv.height - rv.paddingBottom
                            val itemTop = holder.itemView.top
                            if (itemTop > rvVisibleBottom * 0.55f) {
                                val density = rv.resources.displayMetrics.density
                                val scrollPx = (160 * density).toInt()
                                rv.smoothScrollBy(0, scrollPx)
                            }
                        }
                    }, 150)
                }
            }
        }

        private fun countActiveSwitches(): Pair<Int, Int> {
            var active = 0
            var total = 0
            for (i in 0 until preferenceCount) {
                val child = getPreference(i)
                if (child is TwoStatePreference && !unavailableChildKeys.contains(child.key)) {
                    total++
                    if (child.isChecked) active++
                }
            }
            return active to total
        }

        private fun updateExpandedStateDescription(itemView: android.view.View) {
            ViewCompat.setStateDescription(
                itemView,
                itemView.context.getString(
                    if (expanded) R.string.accessibility_state_expanded else R.string.accessibility_state_collapsed,
                ),
            )
        }

        fun setChildAvailable(
            key: String,
            available: Boolean,
        ) {
            val changed = if (available) unavailableChildKeys.remove(key) else unavailableChildKeys.add(key)
            if (changed) updateChildren()
        }

        fun isChildUnavailable(key: String): Boolean = unavailableChildKeys.contains(key)

        private fun updateChildren() {
            for (i in 0 until preferenceCount) applyAvailability(getPreference(i))
        }

        private val greyedKeys = mutableSetOf<String>()

        private fun applyAvailability(child: Preference) {
            val unavailable = unavailableChildKeys.contains(child.key)
            val keepGreyed = unavailable && ShizukuSettings.isShowUnavailableSettings()
            child.isVisible = expanded && (!unavailable || keepGreyed)
            val k = child.key ?: return
            if (keepGreyed) {
                if (child.isEnabled) {
                    child.isEnabled = false
                    greyedKeys.add(k)
                }
            } else if (greyedKeys.remove(k)) {
                child.isEnabled = true
            }
        }

        override fun onAttachedToHierarchy(preferenceManager: PreferenceManager) {
            super.onAttachedToHierarchy(preferenceManager)

            if (collapsible && shouldPersist()) {
                expanded = getPersistedBoolean(defaultExpanded)
            }
            updateChildren()
            if (collapsible && !prefListenerRegistered) {
                preferenceManager.sharedPreferences?.registerOnSharedPreferenceChangeListener(childChangeListener)
                prefListenerRegistered = true
            }
        }

        override fun onPrepareForRemoval() {
            super.onPrepareForRemoval()
            if (prefListenerRegistered) {
                preferenceManager?.sharedPreferences?.unregisterOnSharedPreferenceChangeListener(childChangeListener)
                prefListenerRegistered = false
            }
        }

        override fun onDetached() {
            super.onDetached()
            if (prefListenerRegistered) {
                preferenceManager?.sharedPreferences?.unregisterOnSharedPreferenceChangeListener(childChangeListener)
                prefListenerRegistered = false
            }
        }

        fun expandForEditing() {
            if (!expanded) {
                expanded = true
                updateChildren()
                notifyChanged()
            }
        }

        fun applyDefaultExpanded(open: Boolean) {
            if (!collapsible || expanded == open) return
            if (shouldPersist() && preferenceManager?.sharedPreferences?.contains(key) == true) return
            expanded = open
            updateChildren()
            notifyChanged()
        }

        fun expand() {
            if (!expanded) {
                expanded = true
                if (shouldPersist()) persistBoolean(true)
                updateChildren()
                notifyChanged()
            }
        }

        override fun addPreference(preference: Preference): Boolean {
            val result = super.addPreference(preference)
            if (result) {
                applyAvailability(preference)
            }
            return result
        }
    }

fun androidx.preference.Preference.setAvailable(available: Boolean) {
    val category = parent as? CollapsiblePreferenceCategory
    val k = key
    if (category != null && k != null) {
        category.setChildAvailable(k, available)
    } else {

        isVisible = available || ShizukuSettings.isShowUnavailableSettings()
        if (!available) isEnabled = !ShizukuSettings.isShowUnavailableSettings() && isEnabled
    }
}
