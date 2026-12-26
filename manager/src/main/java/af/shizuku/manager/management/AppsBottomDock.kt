package af.shizuku.manager.management

import af.shizuku.manager.R
import af.shizuku.manager.ShizukuSettings
import af.shizuku.manager.utils.HapticUtils
import af.shizuku.manager.utils.MotionUtils
import android.app.Activity
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsAnimationCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.RecyclerView
import androidx.transition.AutoTransition
import androidx.transition.TransitionManager
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import com.google.android.material.dockedtoolbar.DockedToolbarLayout
import com.google.android.material.floatingtoolbar.FloatingToolbarLayout

class AppsBottomDock(
    private val activity: Activity,
    coordinator: CoordinatorLayout,
    private val controls: View,
    private val list: RecyclerView,

    private val onSelectionAction: (Int) -> Unit,
) {
    private val density = activity.resources.displayMetrics.density

    private fun dp(v: Int) = (v * density).toInt()

    private val style = ShizukuSettings.getAppsDockStyle()
    private val docked = style == "docked"

    val dock: ViewGroup =
        if (style == "floating" || docked) {
            FrameLayout(activity).apply {
                clipChildren = false
                clipToPadding = false
            }
        } else {
            MaterialCardView(activity)
        }
    private val card = dock as? MaterialCardView

    private val surface: ViewGroup =
        when {
            docked -> DockedToolbarLayout(activity, null, 0, R.style.Widget_App_DockedToolbar)
            style == "floating" -> FloatingToolbarLayout(activity, null, 0, R.style.Widget_App_FloatingToolbar)
            else -> dock
        }

    private var dockInset = 0
    private val selectionRow: LinearLayout
    private val selectionCount: TextView
    private val hideButton: MaterialButton

    private var baseBottom = 0
    private var hidden = false
    private var imeLift = 0
    private var inSelection = false

    val reach: Int get() = baseBottom + dock.height

    init {
        (controls.parent as? ViewGroup)?.removeView(controls)
        arrangeForDock()
        selectionCount =
            TextView(activity).apply {
                setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_LabelLarge)
                setPadding(dp(20), dp(10), dp(20), 0)
            }
        hideButton = actionButton(R.string.app_management_bulk_hide, 13)
        selectionRow =
            LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                visibility = View.GONE
                addView(selectionCount)
                addView(
                    LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        setPadding(dp(8), dp(2), dp(8), dp(6))
                        for (b in listOf(
                            actionButton(R.string.app_management_bulk_select_all, 10),
                            actionButton(R.string.app_management_bulk_grant, 11),
                            actionButton(R.string.app_management_bulk_revoke, 12),
                            hideButton,
                        )) {
                            addView(b, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                        }
                    },
                )
            }
        card?.apply {
            radius = dp(28).toFloat()
            cardElevation = dp(3).toFloat()
            strokeWidth = 0
            setCardBackgroundColor(
                MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurfaceContainerHigh),
            )
        }
        surface.addView(
            LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(4), 0, dp(4))
                addView(controls)
                addView(selectionRow)
            },
        )
        if (surface !== dock) {
            dock.addView(surface, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        coordinator.addView(
            dock,
            CoordinatorLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.BOTTOM
                if (!docked) {
                    marginStart = dp(12)
                    marginEnd = dp(12)
                }
            },
        )
        dock.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->

            if (bottom - top != oldBottom - oldTop) ViewCompat.requestApplyInsets(list)
        }
        watchKeyboard()
        watchScrolling()
    }

    private fun arrangeForDock() {
        val column = controls as? LinearLayout ?: return
        val search = column.findViewById<View>(R.id.search_layout) ?: return
        val pills = (0 until column.childCount).map { column.getChildAt(it) }.firstOrNull { it !== search } ?: return
        column.removeView(pills)
        column.addView(pills, 0)
        pills.setPadding(pills.paddingLeft, dp(6), pills.paddingRight, dp(2))
        (search.layoutParams as? ViewGroup.MarginLayoutParams)?.let {
            it.topMargin = dp(2)
            it.bottomMargin = dp(6)
            search.layoutParams = it
        }
    }

    private fun actionButton(
        label: Int,
        id: Int,
    ) = MaterialButton(activity, null, androidx.appcompat.R.attr.borderlessButtonStyle).apply {
        setText(label)
        maxLines = 1
        setOnClickListener {
            HapticUtils.tap(it)
            onSelectionAction(id)
        }
    }

    fun place(systemBottom: Int) {
        val content = activity.findViewById<ViewGroup>(android.R.id.content)
        val nav = content?.findViewById<View>(R.id.floating_nav_root)
        val navShown = nav != null && nav.visibility == View.VISIBLE && nav.height > 0
        val navReach = if (navShown) content!!.height - nav!!.top else 0

        val newBase = if (docked) navReach else maxOf(systemBottom, navReach) + dp(8)
        val newInset = if (docked && !navShown) systemBottom else 0
        if (newInset != dockInset) {
            dockInset = newInset
            surface.setPadding(surface.paddingLeft, surface.paddingTop, surface.paddingRight, newInset)
        }
        val lp = dock.layoutParams as CoordinatorLayout.LayoutParams
        var changed = newBase != baseBottom
        baseBottom = newBase
        lp.bottomMargin = baseBottom

        val navCard = nav as? MaterialCardView
        if (navShown && navCard != null && !docked) {
            if (lp.width != navCard.width) {
                lp.width = navCard.width
                lp.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                lp.marginStart = 0
                lp.marginEnd = 0
                changed = true
            }
            card?.apply {
                radius = navCard.radius
                setCardBackgroundColor(navCard.cardBackgroundColor)
                strokeColor = navCard.strokeColor
                strokeWidth = navCard.strokeWidth
            }
        }
        if (changed) dock.requestLayout()

        if (nav != null && nav.height == 0) nav.post { place(systemBottom) }
    }

    fun showSelection(
        selecting: Boolean,
        count: Int,
        hiddenFilter: Boolean,
    ) {
        selectionCount.text = activity.getString(R.string.app_management_selected_count, count)
        if (selecting == inSelection) return
        inSelection = selecting
        hideButton.setText(if (hiddenFilter) R.string.app_management_undo else R.string.app_management_bulk_hide)
        hideButton.setOnClickListener {
            HapticUtils.tap(it)
            onSelectionAction(if (hiddenFilter) 14 else 13)
        }
        val duration = ShizukuSettings.scaledAnimationDuration(250)
        if (duration > 0) {
            TransitionManager.beginDelayedTransition(
                dock,
                AutoTransition().setDuration(duration).setInterpolator(MotionUtils.EMPHASIZED_DECELERATE),
            )
        }
        controls.visibility = if (selecting) View.GONE else View.VISIBLE
        selectionRow.visibility = if (selecting) View.VISIBLE else View.GONE
        if (selecting) slide(hide = false)
    }

    private fun applyTranslation() {
        val hideBy = if (hidden) (baseBottom + dock.height).toFloat() else 0f
        dock.translationY = hideBy - imeLift
    }

    private fun watchKeyboard() {
        fun lift(insets: WindowInsetsCompat) {
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom

            imeLift = maxOf(0, ime + (if (docked) 0 else dp(8)) - baseBottom - dockInset)
            applyTranslation()
        }
        ViewCompat.setOnApplyWindowInsetsListener(dock) { _, insets ->
            lift(insets)
            insets
        }
        ViewCompat.setWindowInsetsAnimationCallback(
            dock,
            object : WindowInsetsAnimationCompat.Callback(DISPATCH_MODE_STOP) {
                override fun onProgress(
                    insets: WindowInsetsCompat,
                    running: List<WindowInsetsAnimationCompat>,
                ): WindowInsetsCompat {
                    lift(insets)
                    return insets
                }
            },
        )
    }

    private fun watchScrolling() {
        val autohide =
            ShizukuSettings.isFloatingNavAutohideEnabled() &&
                activity.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled != true
        if (!autohide) return
        list.addOnScrollListener(
            object : RecyclerView.OnScrollListener() {
                override fun onScrolled(
                    rv: RecyclerView,
                    dx: Int,
                    dy: Int,
                ) {
                    val canScrollDown = rv.canScrollVertically(1)
                    when {
                        !canScrollDown -> slide(hide = false)
                        dy > 12 && !inSelection && !controls.hasFocus() -> slide(hide = true)
                        dy < -12 -> slide(hide = false)
                    }
                }
            },
        )
    }

    private fun slide(hide: Boolean) {
        if (hide == hidden) return
        hidden = hide
        val hideBy = if (hide) (baseBottom + dock.height).toFloat() else 0f
        dock
            .animate()
            .translationY(hideBy - imeLift)
            .alpha(if (hide) 0f else 1f)
            .setDuration(ShizukuSettings.scaledAnimationDuration(if (hide) 200L else 280L))
            .setInterpolator(if (hide) MotionUtils.EMPHASIZED_ACCELERATE else MotionUtils.EMPHASIZED_DECELERATE)
            .start()
    }
}
