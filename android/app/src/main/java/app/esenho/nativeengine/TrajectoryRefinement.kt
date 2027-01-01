package app.esenho.nativeengine

import kotlin.math.hypot

enum class TrajectoryRefineMode(val label: String) {
    SMOOTH("Suavizar"), SIMPLIFY("Simplificar"), THICKEN("Engrossar"), THIN("Afinar"), PUSH("Empurrar"), REDRAW("Redesenhar"),
    CUT("Cortar"), JOIN("Unir pontas");
    val editsWidth get() = this == THICKEN || this == THIN
    val editsTopology get() = this == CUT || this == JOIN
}

data class TrajectoryRefineSettings(
    val mode: TrajectoryRefineMode = TrajectoryRefineMode.SMOOTH,
    val radius: Float = 48f,
    val strength: Float = .65f,
    val pressureInfluence: Float = 0f,
    val protectCorners: Boolean = true,
)

/** Smoothing uses the original nodes; pushing advances at fixed spatial intervals. */
internal class TrajectoryRefinement(val trajectory: VectorTrajectoryObject, private val settings: TrajectoryRefineSettings, scale: Float) {
    val mode get() = settings.mode
    private val widthBrush = if (mode.editsWidth) TrajectoryWidthBrush(trajectory, settings, scale) else null
    private val nodes = if (widthBrush == null) trajectory.nodes.map { it.copy() } else emptyList()
    private val smoothed = nodes.toMutableList()
    private val radius = HandleMetrics.dp(settings.radius, scale)
    private val tolerance = HandleMetrics.dp(4f, scale)
    private val weights = FloatArray(nodes.size)
    private var dirty = false
    private var result = trajectory
    private var pushSample: TrajectorySample? = null
    private var pushEnd: TrajectorySample? = null
    private var pushRemainder = 0f
    private val pushStep = radius / 16f
    private val pushCorners by lazy {
        BooleanArray(nodes.size) { i ->
            settings.protectCorners && (trajectory.closed || i in 1 until nodes.lastIndex) &&
                isCorner(nodes[(i + nodes.lastIndex) % nodes.size], nodes[i], nodes[(i + 1) % nodes.size])
        }
    }
    private val stroke by lazy {
        trajectory.stroke?.copy(edited = true) ?: if (nodes.any { it.pressure != nodes.first().pressure }) {
            TrajectoryStroke(null, TrajectoryStrokeSettings(closed = trajectory.closed), trajectory.editedSamples(), edited = true)
        } else null
    }

    private fun isCorner(a: VectorTrajectoryNode, p: VectorTrajectoryNode, b: VectorTrajectoryNode): Boolean {
        fun sharp(x: Float, y: Float, u: Float, v: Float) = x * u + y * v < .6f * hypot(x, y) * hypot(u, v)
        if (sharp(p.x - a.x, p.y - a.y, b.x - p.x, b.y - p.y)) return true
        val hasIn = p.inX != p.x || p.inY != p.y
        val hasOut = p.outX != p.x || p.outY != p.y
        return sharp(p.x - (if (hasIn) p.inX else a.x), p.y - (if (hasIn) p.inY else a.y),
            (if (hasOut) p.outX else b.x) - p.x, (if (hasOut) p.outY else b.y) - p.y)
    }

    fun paint(x0: Float, y0: Float, x: Float, y: Float, pressure0: Float, pressure: Float) {
        widthBrush?.let { it.paint(x0, y0, x, y, pressure0, pressure); return }
        if (mode == TrajectoryRefineMode.PUSH) {
            appendPushPath(x0, y0, x, y, pressure0, pressure)
            return
        }
        if (settings.strength <= 0f) return
        val dx = x - x0; val dy = y - y0
        val length2 = dx * dx + dy * dy
        val left = minOf(x0, x0 + dx) - radius
        val right = maxOf(x0, x0 + dx) + radius
        val top = minOf(y0, y0 + dy) - radius
        val bottom = maxOf(y0, y0 + dy) + radius
        for (i in nodes.indices) {
            // Keep the pressure seam of a closed stroke when removing anchors.
            if ((!trajectory.closed || settings.mode == TrajectoryRefineMode.SIMPLIFY) && (i == 0 || i == nodes.lastIndex)) continue
            val p = nodes[i]
            if (p.x < left || p.x > right || p.y < top || p.y > bottom) continue
            val t = if (length2 == 0f) 1f else (((p.x - x0) * dx + (p.y - y0) * dy) / length2).coerceIn(0f, 1f)
            val cx = x0 + dx * t; val cy = y0 + dy * t
            val d = hypot(p.x - cx, p.y - cy) / radius
            if (d >= 1f) continue
            val force = (pressure0 + (pressure - pressure0) * t).coerceIn(0f, 1f)
            val weight = settings.strength * (1f - settings.pressureInfluence * (1f - force)) * (1f - d * d)
            if (weight <= weights[i]) continue
            val a = nodes[(i + nodes.lastIndex) % nodes.size]; val b = nodes[(i + 1) % nodes.size]
            if (settings.protectCorners && isCorner(a, p, b)) continue
            // A cubic stays inside the convex hull of its four control points.
            fun inside(px: Float, py: Float) = hypot(px - cx, py - cy) <= radius
            if (!inside(a.x, a.y) || !inside(a.outX, a.outY) || !inside(p.inX, p.inY) ||
                !inside(p.outX, p.outY) || !inside(b.inX, b.inY) || !inside(b.x, b.y)) continue
            if (settings.mode == TrajectoryRefineMode.SMOOTH) {
                val mx = ((a.x + b.x) * .5f - p.x) * weight * .5f
                val my = ((a.y + b.y) * .5f - p.y) * weight * .5f
                if ((mx == 0f && my == 0f) || !inside(p.inX + mx, p.inY + my) || !inside(p.outX + mx, p.outY + my)) continue
                val prev = smoothed[(i + nodes.lastIndex) % nodes.size]; val next = smoothed[(i + 1) % nodes.size]
                if (!inside(prev.x, prev.y) || !inside(prev.outX, prev.outY) ||
                    !inside(next.x, next.y) || !inside(next.inX, next.inY)) continue
                smoothed[i] = p.copy().apply { move(mx, my) }
            } else if (!canRemove(a, p, b, tolerance * weight)) continue
            weights[i] = weight
            dirty = true
        }
    }

    private fun appendPushPath(x0: Float, y0: Float, x: Float, y: Float, pressure0: Float, pressure: Float) {
        if (settings.strength <= 0f) return
        if (pushSample == null) pushSample = TrajectorySample(x0, y0, pressure0, 0)
        val length = hypot(x - x0, y - y0)
        if (length == 0f) return
        // Carry the unconsumed distance across input events. Displaying the tail must
        // never commit it, otherwise the result depends on event or frame frequency.
        var consumed = 0f
        while (length - consumed >= pushStep - pushRemainder) {
            consumed += pushStep - pushRemainder
            val t = (consumed / length).coerceIn(0f, 1f)
            val next = TrajectorySample(x0 + (x - x0) * t, y0 + (y - y0) * t,
                pressure0 + (pressure - pressure0) * t, 0)
            pushNodes(smoothed, pushSample!!, next)
            pushSample = next
            pushRemainder = 0f
        }
        pushRemainder += length - consumed
        pushEnd = TrajectorySample(x, y, pressure, 0)
        dirty = true
    }

    private fun pushNodes(target: MutableList<VectorTrajectoryNode>, a: TrajectorySample, b: TrajectorySample) {
        val dx = b.x - a.x; val dy = b.y - a.y
        if (dx == 0f && dy == 0f) return
        val pressure = ((a.pressure + b.pressure) * .5f).coerceIn(0f, 1f)
        val strength = settings.strength * (1f - settings.pressureInfluence * (1f - pressure))
        if (strength <= 0f) return
        // Each edit's old and new cubic hulls stay in one visited brush disk.
        // Membership in the union of swept disks alone would not bound a cubic.
        fun inside(x: Float, y: Float) = hypot(x - b.x, y - b.y) <= radius
        for (i in target.indices) {
            if (pushCorners[i]) continue
            val node = target[i]
            if (kotlin.math.abs(node.x - b.x) > radius || kotlin.math.abs(node.y - b.y) > radius) continue
            val d = hypot(node.x - (a.x + b.x) * .5f, node.y - (a.y + b.y) * .5f) / radius
            if (d >= 1f || !inside(node.x, node.y) || !inside(node.inX, node.inY) ||
                !inside(node.outX, node.outY)) continue
            if (trajectory.closed || i > 0) {
                val previous = target[(i + target.lastIndex) % target.size]
                if (!inside(previous.x, previous.y) || !inside(previous.outX, previous.outY)) continue
            }
            if (trajectory.closed || i < target.lastIndex) {
                val next = target[(i + 1) % target.size]
                if (!inside(next.x, next.y) || !inside(next.inX, next.inY)) continue
            }
            val weight = strength * (1f - d * d) * (1f - d * d)
            val mx = dx * weight; val my = dy * weight
            fun staysInside(factor: Float) = inside(node.x + mx * factor, node.y + my * factor) &&
                inside(node.inX + mx * factor, node.inY + my * factor) &&
                inside(node.outX + mx * factor, node.outY + my * factor)
            var factor = 1f
            if (!staysInside(factor)) {
                var low = 0f; var high = 1f
                repeat(12) {
                    val mid = (low + high) * .5f
                    if (staysInside(mid)) low = mid else high = mid
                }
                factor = low
            }
            target[i] = node.copy().apply { move(mx * factor, my * factor) }
        }
    }

    private fun pushPreview(): VectorTrajectoryObject {
        if (!dirty) return result
        val moved = smoothed.toMutableList()
        pushSample?.let { a -> pushEnd?.let { b -> pushNodes(moved, a, b) } }
        result = if (moved == nodes) trajectory else trajectory.copy(nodes = moved, stroke = stroke)
        dirty = false
        return result
    }

    // Both old cubics and the merged cubic must advance along the chord within the same thin strip.
    private fun canRemove(a: VectorTrajectoryNode, p: VectorTrajectoryNode, b: VectorTrajectoryNode, error: Float): Boolean {
        val dx = b.x - a.x; val dy = b.y - a.y
        val length = hypot(dx, dy)
        if (length < .001f) return false
        var last = 0f
        fun near(x: Float, y: Float): Boolean {
            val along = (x - a.x) * dx + (y - a.y) * dy
            if (along < last || along > dx * dx + dy * dy) return false
            last = along
            return kotlin.math.abs((x - a.x) * dy - (y - a.y) * dx) <= error * length * .5f
        }
        return near(a.outX, a.outY) && near(p.inX, p.inY) && near(p.x, p.y) && near(p.outX, p.outY) && near(b.inX, b.inY)
    }

    // Rebuild at most once per displayed frame, including batched stylus input.
    fun preview(): VectorTrajectoryObject {
        widthBrush?.let { return it.preview() }
        if (mode == TrajectoryRefineMode.PUSH) return pushPreview()
        if (!dirty) return result
        dirty = false
        if (settings.mode == TrajectoryRefineMode.SMOOTH) {
            result = trajectory.copy(nodes = smoothed.toMutableList(), stroke = stroke)
            return result
        }
        val next = mutableListOf<VectorTrajectoryNode>()
        var lastRemoved = -2
        var remaining = nodes.size
        for ((i, p) in nodes.withIndex()) {
            // Never merge two adjacent pairs in a pass: their combined error wasn't tested.
            if (weights[i] > 0f && i > lastRemoved + 1 && remaining > (if (trajectory.closed) 3 else 2)) {
                lastRemoved = i
                remaining--
                continue
            }
            next.add(p)
        }
        result = if (next == nodes) trajectory else trajectory.copy(nodes = next, stroke = stroke)
        return result
    }
}
