package app.esenho.nativeengine

import kotlin.math.*

/** A replacement stays transient until the artist accepts the highlighted interval. */
internal class GuideRedraw(val guide: VectorGuideObject, private val radius: Float, private val unit: Float,
    private val settings: GuideStrokeSettings, x: Float, y: Float) {
    private val original = guide.nodes.map { it.copy() }
    private val originalStroke = guide.stroke
    private val originalWidth = guide.widthProfile
    private val originalAppearance = guide.appearance
    private val measure = Measure(original)
    private val start = nearest(x, y)
    private val gesture = mutableListOf<Pair<Float, Float>>()
    private var dirty = true
    var released = false
    var preview = guide
        private set
    var removed: VectorGuideObject? = null
        private set
    var sketch: VectorGuideObject? = null
        private set
    val unchanged get() = guide.nodes == original && guide.stroke === originalStroke &&
        guide.widthProfile === originalWidth && guide.appearance === originalAppearance
    val ready get() = released && preview !== guide

    fun paint(x: Float, y: Float) {
        if (released || start == null) return
        val last = gesture.lastOrNull()
        if (last != null && hypot(x - last.first, y - last.second) < .001f * unit) return
        gesture.add(x to y)
        dirty = true
    }

    private fun nearest(x: Float, y: Float) =
        nearestSegment(original, false, x, y, radius, measure.steps, localParameter = true)

    fun update() {
        if (!dirty) return
        dirty = false
        preview = guide; removed = null; sketch = null
        val from = start ?: return
        if (gesture.size < 2 || measure.total <= .001f) return
        val last = gesture.last()
        val to = nearest(last.first, last.second)
        val a = min(from, to ?: from); val b = max(from, to ?: from)
        val path = gesture.toMutableList()
        path[0] = position(from)
        if (to != null) path[path.lastIndex] = position(to)
        if (to != null && from > to) path.reverse()
        val samples = uniform(path)
        if (samples.size < 2) return
        val fitted = GuideSamples(samples).fit(settings.copy(stabilization = 0f, closed = false, adaptive = true,
            manualSpacing = false)).onEach { n ->
            n.x *= unit; n.y *= unit; n.inX *= unit; n.inY *= unit; n.outX *= unit; n.outY *= unit
        }
        if (fitted.size < 2) return
        sketch = VectorGuideObject(closed = false, nodes = fitted)
        if (to == null || measure.at(b) - measure.at(a) < 4f * unit) return
        val split = original.mapTo(mutableListOf()) { it.copy() }
        var endIndex = splitAt(split, b)
        val oldCount = split.size
        val sameSegment = floor(a) == floor(b) && b % 1f != 0f
        val startIndex = splitAt(split, if (sameSegment) floor(a) + (a % 1f) / (b % 1f) else a)
        endIndex += split.size - oldCount
        removed = VectorGuideObject(closed = false, nodes = split.subList(startIndex, endIndex + 1).mapTo(mutableListOf()) { it.copy() })
        // Only the handles facing the replaced interval change at the two joins.
        fitted.first().apply { inX = split[startIndex].inX; inY = split[startIndex].inY; type = VectorGuideNodeType.CORNER }
        fitted.last().apply { outX = split[endIndex].outX; outY = split[endIndex].outY; type = VectorGuideNodeType.CORNER }
        val next = (split.take(startIndex) + fitted + split.drop(endIndex + 1)).toMutableList()
        val after = Measure(next)
        val oldStart = measure.at(a) / measure.total; val oldEnd = measure.at(b) / measure.total
        val newStart = after.at(startIndex.toFloat()) / after.total
        val newEnd = after.at((startIndex + fitted.lastIndex).toFloat()) / after.total
        fun remap(t: Float): Float = when {
            t <= 0f -> 0f
            t >= 1f -> 1f
            t < oldStart -> t / oldStart * newStart
            t > oldEnd -> newEnd + (t - oldEnd) / (1f - oldEnd) * (1f - newEnd)
            else -> newStart + (t - oldStart) / (oldEnd - oldStart) * (newEnd - newStart)
        }
        val source = guide.stroke?.source ?: guide.editedSamples()
        val pressure = remapPressure(source, oldStart, oldEnd, after.total / measure.total, ::remap)
        val previous = guide.stroke
        val stroke = previous?.copy(editedSource = pressure, edited = true)
            ?: GuideStroke(null, GuideStrokeSettings(), pressure, edited = true)
        val width = guide.widthProfile?.let { profile ->
            val knots = (profile.points.map { it.at } + listOf(oldStart, oldEnd)).distinct().sorted()
            GuideWidthProfile.fromPoints(knots.map { GuideWidthPoint(remap(it), profile.at(it)) }.distinctBy { it.at })
        }
        val result = guide.copy(nodes = next, stroke = stroke, widthProfile = width)
        // Keep useful node pressure for later manual edits as well as the dense source.
        val raw = result.sampleContours(rawPressure = true).single()
        for (n in fitted) n.pressure = raw.minBy { hypot(it.first - n.x, it.second - n.y) }.third
        preview = result
    }

    private fun position(t: Float): Pair<Float, Float> {
        val i = floor(t).toInt().coerceAtMost(original.lastIndex - 1)
        return point(original[i], original[i + 1], t - i)
    }

    // Resample the gesture in dp before using the existing fitter.
    private fun uniform(path: List<Pair<Float, Float>>): List<GuideSample> {
        val out = mutableListOf(GuideSample(path.first().first / unit, path.first().second / unit, 1f, 0))
        var remainder = 0f
        for (i in 1..path.lastIndex) {
            val a = path[i - 1]; val b = path[i]
            val length = hypot(b.first - a.first, b.second - a.second) / unit
            var consumed = 0f
            while (length - consumed >= 2f - remainder) {
                consumed += 2f - remainder
                val t = consumed / length
                out.add(GuideSample((a.first + (b.first - a.first) * t) / unit,
                    (a.second + (b.second - a.second) * t) / unit, 1f, out.size.toLong()))
                remainder = 0f
            }
            remainder += length - consumed
        }
        val end = path.last()
        if (hypot(out.last().x - end.first / unit, out.last().y - end.second / unit) > .001f)
            out.add(GuideSample(end.first / unit, end.second / unit, 1f, out.size.toLong()))
        return out
    }

    private fun remapPressure(source: GuideSamples, start: Float, end: Float, lengthScale: Float,
        remap: (Float) -> Float): GuideSamples {
        val points = source.points
        val d = FloatArray(points.size)
        for (i in 1..points.lastIndex) d[i] = d[i - 1] + hypot((points[i].snapX ?: points[i].x) - (points[i - 1].snapX ?: points[i - 1].x),
            (points[i].snapY ?: points[i].y) - (points[i - 1].snapY ?: points[i - 1].y))
        if (d.last() <= .0001f) return source
        val knots = points.indices.mapTo(mutableListOf()) { i -> d[i] / d.last() to points[i] }
        for (at in listOf(start, end)) {
            val distance = at * d.last()
            val found = d.binarySearch(distance)
            if (found >= 0) continue
            val i = (-found - 1).coerceIn(1, d.lastIndex)
            val t = (distance - d[i - 1]) / (d[i] - d[i - 1]).coerceAtLeast(.0001f)
            val a = points[i - 1]; val b = points[i]
            knots.add(at to GuideSample(0f, 0f, a.pressure + (b.pressure - a.pressure) * t,
                a.ms + ((b.ms - a.ms) * t).toLong()))
        }
        return GuideSamples(knots.sortedBy { it.first }.map { (at, p) ->
            p.copy(x = remap(at) * d.last() * lengthScale, y = 0f, snapX = null, snapY = null)
        })
    }

    private class Measure(val nodes: List<VectorGuideNode>) {
        val steps = IntArray(nodes.size - 1) { i ->
            val a = nodes[i]; val b = nodes[i + 1]
            ceil((hypot(b.x - a.x, b.y - a.y) + hypot(a.outX - a.x, a.outY - a.y) +
                hypot(b.inX - b.x, b.inY - b.y)) / 2f).toInt().coerceIn(1, 512)
        }
        val lengths = steps.indices.map { i -> FloatArray(steps[i] + 1).also { d ->
            var previous = nodes[i].x to nodes[i].y
            for (s in 1..steps[i]) {
                val p = point(nodes[i], nodes[i + 1], s.toFloat() / steps[i])
                d[s] = d[s - 1] + hypot(p.first - previous.first, p.second - previous.second)
                previous = p
            }
        } }
        val offsets = FloatArray(nodes.size).also { d -> for (i in lengths.indices) d[i + 1] = d[i] + lengths[i].last() }
        val total get() = offsets.last()
        fun at(position: Float): Float {
            if (position >= nodes.lastIndex) return total
            val i = floor(position).toInt()
            val sample = (position - i) * steps[i]
            val index = floor(sample).toInt().coerceAtMost(steps[i] - 1)
            return offsets[i] + lengths[i][index] + (lengths[i][index + 1] - lengths[i][index]) * (sample - index)
        }
    }

    companion object {
        private fun point(a: VectorGuideNode, b: VectorGuideNode, t: Float): Pair<Float, Float> {
            val u = 1f - t
            return u*u*u*a.x + 3f*u*u*t*a.outX + 3f*u*t*t*b.inX + t*t*t*b.x to
                u*u*u*a.y + 3f*u*u*t*a.outY + 3f*u*t*t*b.inY + t*t*t*b.y
        }

        private fun splitAt(nodes: MutableList<VectorGuideNode>, position: Float): Int {
            val i = floor(position).toInt()
            val t = position - i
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
}
