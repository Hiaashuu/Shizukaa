package af.shizuku.manager.utils

import af.shizuku.manager.R
import android.content.Context
import android.view.MotionEvent
import android.view.View
import android.view.animation.PathInterpolator
import androidx.annotation.AttrRes
import androidx.dynamicanimation.animation.FloatPropertyCompat
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import com.google.android.material.R as MaterialR
import com.google.android.material.motion.MotionUtils as MaterialMotion

object MotionUtils {

    val EMPHASIZED_DECELERATE = PathInterpolator(0.05f, 0.7f, 0.1f, 1f)

    val EMPHASIZED_ACCELERATE = PathInterpolator(0.3f, 0f, 0.8f, 0.15f)

    val STANDARD = PathInterpolator(0.2f, 0f, 0f, 1f)

    val STANDARD_ACCELERATE = PathInterpolator(0.3f, 0f, 1f, 1f)

    fun spring(
        context: Context,
        @AttrRes attr: Int,
    ): SpringForce =
        try {
            MaterialMotion.resolveThemeSpringForce(context, attr, 0)
        } catch (e: IllegalArgumentException) {
            SpringForce()
                .setStiffness(SpringForce.STIFFNESS_MEDIUM)
                .setDampingRatio(SpringForce.DAMPING_RATIO_NO_BOUNCY)
        }

    private class RunningSpring(
        val animation: SpringAnimation,
    ) {
        var endAction: (() -> Unit)? = null
    }

    fun View.springTo(
        property: FloatPropertyCompat<View>,
        target: Float,
        @AttrRes attr: Int,
        endAction: (() -> Unit)? = null,
    ) {
        @Suppress("UNCHECKED_CAST")
        val springs =
            (getTag(R.id.tag_motion_springs) as? HashMap<FloatPropertyCompat<View>, RunningSpring>)
                ?: HashMap<FloatPropertyCompat<View>, RunningSpring>().also { setTag(R.id.tag_motion_springs, it) }
        val scale =
            af.shizuku.manager.ShizukuSettings
                .getAnimationDurationScale()
        if (scale <= 0f) {
            springs[property]?.let {
                it.endAction = null
                it.animation.cancel()
            }
            property.setValue(this, target)
            endAction?.invoke()
            return
        }
        val running =
            springs.getOrPut(property) {
                val animation = SpringAnimation(this, property).setSpring(SpringForce())
                RunningSpring(animation).also { entry ->
                    animation.addEndListener { _, canceled, _, _ ->
                        val action = entry.endAction
                        entry.endAction = null
                        if (!canceled) action?.invoke()
                    }
                }
            }
        val force = spring(context, attr)
        running.animation.spring
            .setStiffness(force.stiffness / (scale * scale))
            .setDampingRatio(force.dampingRatio)
        running.endAction = endAction
        running.animation.animateToFinalPosition(target)
    }

    @Suppress("UNCHECKED_CAST")
    private fun View.springs(): HashMap<FloatPropertyCompat<View>, RunningSpring>? =
        getTag(R.id.tag_motion_springs) as? HashMap<FloatPropertyCompat<View>, RunningSpring>

    fun View.isSpringing(): Boolean = springs()?.values?.any { it.animation.isRunning } == true

    fun View.cancelSpring(property: FloatPropertyCompat<View>) {
        springs()?.get(property)?.let {
            it.endAction = null
            it.animation.cancel()
        }
    }

    fun View.hasRunningSprings(): Boolean = springs()?.values?.any { it.animation.isRunning } == true

    fun View.cancelAllSprings() {
        springs()?.values?.forEach {
            it.endAction = null
            it.animation.cancel()
        }
    }

    fun View.applySpringTouch(scale: Float = 0.97f) {

        val press: (Float) -> Unit = { target ->
            springTo(SpringAnimation.SCALE_X, target, MaterialR.attr.motionSpringFastSpatial)
            springTo(SpringAnimation.SCALE_Y, target, MaterialR.attr.motionSpringFastSpatial)
        }
        setOnTouchListener { v, event ->

            if (!af.shizuku.manager.ShizukuSettings
                    .isExpressiveAnimationsEnabled() ||
                v.getTag(R.id.tag_drag_lifted) == true
            ) {
                return@setOnTouchListener false
            }
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> press(scale)
                MotionEvent.ACTION_MOVE -> {
                    val isInside = event.x in 0f..v.width.toFloat() && event.y in 0f..v.height.toFloat()
                    if (!isInside) press(1.0f)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> press(1.0f)
            }
            false
        }
    }
}
