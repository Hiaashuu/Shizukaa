package af.shizuku.manager.home

import kotlin.math.abs

internal object HomeDragTarget {

    fun choose(
        heldTop: Int,
        slotTop: Int,
        heldHeight: Int,
        targetTops: IntArray,
        targetBottoms: IntArray,
        band: Int,
    ): Int {
        var best = -1
        var bestDistance = abs(heldTop - slotTop) - band
        for (i in targetTops.indices) {
            val landing = if (targetTops[i] < slotTop) targetTops[i] else targetBottoms[i] - heldHeight
            val distance = abs(heldTop - landing)
            if (distance < bestDistance) {
                bestDistance = distance
                best = i
            }
        }
        return best
    }
}
