package af.shizuku.manager.home

import af.shizuku.manager.R
import af.shizuku.manager.ShizukuSettings
import android.view.animation.PathInterpolator
import androidx.recyclerview.widget.DefaultItemAnimator
import androidx.recyclerview.widget.RecyclerView

class FluidMoveAnimator : DefaultItemAnimator() {
    private val glide = PathInterpolator(0.05f, 0.7f, 0.1f, 1f)

    override fun animateMove(
        holder: RecyclerView.ViewHolder,
        fromX: Int,
        fromY: Int,
        toX: Int,
        toY: Int,
    ): Boolean {

        if (holder.itemView.getTag(R.id.tag_drag_lifted) == true) {
            dispatchMoveFinished(holder)
            return false
        }
        val fluid = ShizukuSettings.isHomeDragFluid()
        moveDuration = if (fluid) ShizukuSettings.scaledAnimationDuration(300) else DEFAULT_MOVE_DURATION
        val queued = super.animateMove(holder, fromX, fromY, toX, toY)

        if (queued && fluid) holder.itemView.animate().setInterpolator(glide)
        return queued
    }

    private companion object {
        const val DEFAULT_MOVE_DURATION = 250L
    }
}
