package app.esenho.nativeengine

import kotlin.math.*

/** Exact cubic sections and their arc-length positions, including the closing segment. */
internal class GuideCurve(source: List<VectorGuideNode>, private val closed: Boolean) {
    constructor(guide: VectorGuideObject) : this(guide.nodes, guide.closed)

    private val nodes = source.map { it.copy() }.let { if (closed) it + it.first().copy() else it }
    val end get() = nodes.lastIndex.toFloat()
    private val steps = IntArray(nodes.size - 1) { i ->
        val a = nodes[i]; val b = nodes[i + 1]
        ceil((hypot(b.x - a.x, b.y - a.y) + hypot(a.outX - a.x, a.outY - a.y) +
            hypot(b.inX - b.x, b.inY - b.y)) / 2f).toInt().coerceIn(1, 512)
    }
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
        val t = position - i; val u = 1f - t
        val a = nodes[i]; val b = nodes[i + 1]
        return u*u*u*a.x + 3f*u*u*t*a.outX + 3f*u*t*t*b.inX + t*t*t*b.x to
            u*u*u*a.y + 3f*u*u*t*a.outY + 3f*u*t*t*b.inY + t*t*t*b.y
    }

    fun nearest(x: Float, y: Float, radius: Float): Float? {
        var best = radius * radius
        var position: Float? = null
        for (i in steps.indices) {
            val count = steps[i]
            var localBest = Float.MAX_VALUE; var candidate = 0f
            for (s in 0 until count) {
                val p = point(i + s.toFloat() / count); val q = point(i + (s + 1f) / count)
                val dx = q.first - p.first; val dy = q.second - p.second
                val t = (((x - p.first)*dx + (y - p.second)*dy) / (dx*dx + dy*dy).coerceAtLeast(.0000001f)).coerceIn(0f, 1f)
                val d = (p.first + dx*t - x).pow(2) + (p.second + dy*t - y).pow(2)
                if (d < localBest) { localBest = d; candidate = (s + t) / count }
            }
            var lo = max(0f, candidate - 1f / count); var hi = min(1f, candidate + 1f / count)
            fun error(t: Float): Float {
                val p = point(i + t)
                return (p.first - x).pow(2) + (p.second - y).pow(2)
            }
            repeat(24) {
                val left = lo + (hi - lo) / 3f; val right = hi - (hi - lo) / 3f
                if (error(left) < error(right)) hi = right else lo = left
            }
            val t = ((lo + hi) * .5f).let { if (it < .0001f) 0f else if (it > .9999f) 1f else it }
            if (error(t) <= best) { best = error(t); position = i + t }
        }
        return position
    }

    fun slice(from: Float, to: Float): MutableList<VectorGuideNode> {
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

    private fun splitAt(nodes: MutableList<VectorGuideNode>, position: Float): Int {
        val i = floor(position).toInt(); val t = position - i
        if (t == 0f) return i
        val a = nodes[i]; val b = nodes[i + 1]; val u = 1f - t
        val p = u*a.x + t*a.outX to u*a.y + t*a.outY
        val q = u*a.outX + t*b.inX to u*a.outY + t*b.inY
        val r = u*b.inX + t*b.x to u*b.inY + t*b.y
        val left = u*p.first + t*q.first to u*p.second + t*q.second
        val right = u*q.first + t*r.first to u*q.second + t*r.second
        val middle = VectorGuideNode(u*left.first + t*right.first, u*left.second + t*right.second,
            u*a.pressure + t*b.pressure, left.first, left.second, right.first, right.second)
        a.outX = p.first; a.outY = p.second; b.inX = r.first; b.inY = r.second
        nodes.add(i + 1, middle)
        return i + 1
    }
}
