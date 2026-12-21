package app.esenho.nativeengine

import android.graphics.PointF
import kotlin.math.hypot

/** Cycles through nearby handles when one pointer position hits multiple handles. */
class OverlappingHandlePicker<T> {
    private var lastHandle: T? = null
    private var lastX = 0f
    private var lastY = 0f
    private var hasLast = false

    fun choose(x: Float, y: Float, radius: Float, handles: List<Pair<T, PointF>>): T? {
        val hits = handles.filter { (_, point) -> hypot(x - point.x, y - point.y) <= radius }
        if (hits.isEmpty()) {
            reset()
            return null
        }

        val samePosition = hasLast && hypot(x - lastX, y - lastY) <= 2f
        val previousIndex = hits.indexOfFirst { it.first == lastHandle }
        val chosen = if (samePosition && previousIndex >= 0 && hits.size > 1) {
            hits[(previousIndex + 1) % hits.size]
        } else {
            hits.minBy { (_, point) -> hypot(x - point.x, y - point.y) }
        }

        lastHandle = chosen.first
        lastX = x
        lastY = y
        hasLast = true
        return chosen.first
    }

    fun reset() {
        lastHandle = null
        hasLast = false
    }
}
