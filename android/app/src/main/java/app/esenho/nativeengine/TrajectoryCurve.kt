package app.esenho.nativeengine

import kotlin.math.*

/** Exact cubic sections and their arc-length positions, including the closing segment. */
internal class TrajectoryCurve(source: List<VectorTrajectoryNode>, private val closed: Boolean) {
    constructor(trajectory: VectorTrajectoryObject) : this(trajectory.nodes, trajectory.closed)

    private val nodes = source.map { it.copy() }.let { if (closed) it + it.first().copy() else it }
    val end get() = nodes.lastIndex.toFloat()
    private val steps = IntArray(nodes.size - 1) { i -> segmentSteps(nodes[i], nodes[i + 1]) }
    private val lengths = steps.indices.map { i -> FloatArray(steps[i] + 1).also { d ->
        var previous = point(i.toFloat())
        for (s in 1..steps[i]) {
            val p = point(i + s.toFloat() / steps[i])
            d[s] = d[s - 1] + hypot(p.first - previous.first, p.second - previous.second)
            previous = p
        }
    } }
    private val offsets = FloatArray(nodes.size).also { d -> for (i in lengths.indices) d[i + 1] = d[i] + lengths[i].last() }
    val length get() = offsets.last()

    fun distance(position: Float): Float {
        if (position > end) return length + distance(position - end)
        if (position >= end) return length
        val i = floor(position).toInt()
        val sample = (position - i) * steps[i]
        val index = floor(sample).toInt().coerceAtMost(steps[i] - 1)
        return offsets[i] + lengths[i][index] + (lengths[i][index + 1] - lengths[i][index]) * (sample - index)
    }

    fun point(position: Float): Pair<Float, Float> {
        val i = floor(position).toInt().coerceAtMost(nodes.lastIndex - 1)
        return cubicPoint(nodes[i], nodes[i + 1], position - i)
    }

    fun nearest(x: Float, y: Float, radius: Float): Float? =
        nearestSegment(nodes, false, x, y, radius, steps)

    fun slice(from: Float, to: Float): MutableList<VectorTrajectoryNode> {
        if (to > end && closed) {
            val left = slice(from, end); val right = slice(0f, to - end)
            left.last().apply { outX = right.first().outX; outY = right.first().outY }
            left.addAll(right.drop(1))
            return left
        }
        val split = nodes.mapTo(mutableListOf()) { it.copy() }
        var last = splitAt(split, to)
        val count = split.size
        val same = floor(from) == floor(to) && to % 1f != 0f
        val first = splitAt(split, if (same) floor(from) + (from % 1f) / (to % 1f) else from)
        last += split.size - count
        return split.subList(first, last + 1).toMutableList()
    }

    private fun splitAt(nodes: MutableList<VectorTrajectoryNode>, position: Float): Int {
        val i = floor(position).toInt(); val t = position - i
        if (t == 0f) return i
        val a = nodes[i]; val b = nodes[i + 1]; val u = 1f - t
        val p = u*a.x + t*a.outX to u*a.y + t*a.outY
        val q = u*a.outX + t*b.inX to u*a.outY + t*b.inY
        val r = u*b.inX + t*b.x to u*b.inY + t*b.y
        val left = u*p.first + t*q.first to u*p.second + t*q.second
        val right = u*q.first + t*r.first to u*q.second + t*r.second
        val middle = VectorTrajectoryNode(u*left.first + t*right.first, u*left.second + t*right.second,
            u*a.pressure + t*b.pressure, left.first, left.second, right.first, right.second)
        a.outX = p.first; a.outY = p.second; b.inX = r.first; b.inY = r.second
        nodes.add(i + 1, middle)
        return i + 1
    }
}

private fun segmentSteps(a: VectorTrajectoryNode, b: VectorTrajectoryNode) =
    ceil((hypot(b.x - a.x, b.y - a.y) + hypot(a.outX - a.x, a.outY - a.y) +
        hypot(b.inX - b.x, b.inY - b.y)) / 2f).toInt().coerceIn(1, 512)

private fun cubicCoordinate(a: Float, out: Float, incoming: Float, b: Float, t: Float): Float {
    val u = 1f - t
    return u*u*u*a + 3f*u*u*t*out + 3f*u*t*t*incoming + t*t*t*b
}

internal fun cubicPoint(a: VectorTrajectoryNode, b: VectorTrajectoryNode, t: Float): Pair<Float, Float> =
    cubicCoordinate(a.x, a.outX, b.inX, b.x, t) to cubicCoordinate(a.y, a.outY, b.inY, b.y, t)

/** Insertion only needs the closest parameter, not a copy of the curve or its arc lengths. */
internal fun nearestSegment(nodes: List<VectorTrajectoryNode>, closed: Boolean, x: Float, y: Float,
    radius: Float, steps: IntArray? = null, localParameter: Boolean = false): Float? {
    var best = radius * radius
    var position: Float? = null
    val end = if (closed) nodes.size else nodes.lastIndex
    for (i in 0 until end) {
        val a = nodes[i]
        val b = nodes[if (i == nodes.lastIndex) 0 else i + 1]
        // Reject outside the cubic control hull, allowing for float evaluation error.
        val padX = radius + 16f * Math.ulp(max(max(abs(a.x), abs(a.outX)), max(abs(b.inX), abs(b.x))))
        if (x + padX < min(min(a.x, a.outX), min(b.inX, b.x)) ||
            x - padX > max(max(a.x, a.outX), max(b.inX, b.x))) continue
        val padY = radius + 16f * Math.ulp(max(max(abs(a.y), abs(a.outY)), max(abs(b.inY), abs(b.y))))
        if (y + padY < min(min(a.y, a.outY), min(b.inY, b.y)) ||
            y - padY > max(max(a.y, a.outY), max(b.inY, b.y))) continue

        val count = steps?.get(i) ?: segmentSteps(a, b)
        var localBest = Float.MAX_VALUE
        var candidate = 0f
        var px = a.x
        var py = a.y
        for (s in 0 until count) {
            // Redraw evaluates local t. Insertion and topology historically
            // round through a global curve position before evaluating.
            val next = (s + 1f) / count
            val at = if (localParameter) next else (i + next) - i
            val qx = cubicCoordinate(a.x, a.outX, b.inX, b.x, at)
            val qy = cubicCoordinate(a.y, a.outY, b.inY, b.y, at)
            val dx = qx - px
            val dy = qy - py
            val t = (((x - px)*dx + (y - py)*dy) / (dx*dx + dy*dy).coerceAtLeast(.0000001f)).coerceIn(0f, 1f)
            val d = (px + dx*t - x).pow(2) + (py + dy*t - y).pow(2)
            if (d < localBest) { localBest = d; candidate = (s + t) / count }
            px = qx
            py = qy
        }
        var lo = max(0f, candidate - 1f / count)
        var hi = min(1f, candidate + 1f / count)
        fun error(t: Float): Float {
            val at = if (localParameter) t else (i + t) - i
            val ex = cubicCoordinate(a.x, a.outX, b.inX, b.x, at) - x
            val ey = cubicCoordinate(a.y, a.outY, b.inY, b.y, at) - y
            return ex.pow(2) + ey.pow(2)
        }
        repeat(24) {
            val left = lo + (hi - lo) / 3f; val right = hi - (hi - lo) / 3f
            if (error(left) < error(right)) hi = right else lo = left
        }
        val t = ((lo + hi) * .5f).let { if (it < .0001f) 0f else if (it > .9999f) 1f else it }
        val distance = error(t)
        if (distance <= best) { best = distance; position = i + t }
    }
    return position
}
