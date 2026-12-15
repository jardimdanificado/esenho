package app.esenho.nativeengine

import java.util.TreeMap
import kotlin.math.*
import org.json.JSONArray

data class GuideWidthPoint(val at: Float, val scale: Float)

/** Width follows normalized arc length, independently of geometry and recorded pressure. */
class GuideWidthProfile private constructor(val points: List<GuideWidthPoint>) {
    fun at(position: Float): Float {
        val t = position.coerceIn(0f, 1f)
        val found = points.binarySearchBy(t) { it.at }
        if (found >= 0) return points[found].scale
        val end = (-found - 1).coerceIn(1, points.lastIndex)
        val a = points[end - 1]; val b = points[end]
        return a.scale + (b.scale - a.scale) * ((t - a.at) / (b.at - a.at))
    }

    internal fun extended(oldLength: Float, addedLength: Float, prepend: Boolean): GuideWidthProfile? {
        if (oldLength <= .0001f) return null
        val total = oldLength + addedLength
        if (total <= .0001f || addedLength <= 0f) return this
        val fraction = oldLength / total
        val offset = if (prepend) 1f - fraction else 0f
        val mapped = points.map { it.copy(at = offset + it.at * fraction) }
        return fromPoints(if (prepend) listOf(GuideWidthPoint(0f, 1f)) + mapped
            else mapped + GuideWidthPoint(1f, 1f))
    }

    fun toJson() = JSONArray().also { array ->
        points.forEach { array.put(JSONArray().put(it.at).put(it.scale)) }
    }

    internal fun sample(line: List<VectorGuideApplicator.StrokePoint>): List<VectorGuideApplicator.StrokePoint> {
        if (line.size < 2) return line
        val lengths = FloatArray(line.size).also { values ->
            for (i in 1..line.lastIndex) values[i] = values[i - 1] + hypot(line[i].x - line[i - 1].x, line[i].y - line[i - 1].y)
        }
        val total = lengths.last()
        if (total <= 0f) return line
        val result = ArrayList<VectorGuideApplicator.StrokePoint>(line.size + points.size)
        var knot = 1
        result.add(line.first())
        for (i in 1..line.lastIndex) {
            val a = line[i - 1]; val b = line[i]
            while (knot < points.lastIndex && points[knot].at * total < lengths[i]) {
                val distance = points[knot++].at * total
                if (distance <= lengths[i - 1]) continue
                val t = (distance - lengths[i - 1]) / (lengths[i] - lengths[i - 1])
                result.add(VectorGuideApplicator.StrokePoint(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t,
                    a.pressure + (b.pressure - a.pressure) * t))
            }
            result.add(b)
        }
        return result
    }

    companion object {
        internal fun fromPoints(points: List<GuideWidthPoint>): GuideWidthProfile? {
            require(points.size >= 2 && points.first().at == 0f && points.last().at == 1f)
            require(points.all { it.at.isFinite() && it.at in 0f..1f && it.scale.isFinite() && it.scale in .1f..4f })
            require(points.zipWithNext().all { (a, b) -> a.at < b.at })
            if (points.all { abs(it.scale - 1f) < .000001f }) return null
            val compact = mutableListOf<GuideWidthPoint>()
            for (p in points) {
                while (compact.size >= 2) {
                    val a = compact[compact.lastIndex - 1]; val b = compact.last()
                    val interpolated = a.scale + (p.scale - a.scale) * (b.at - a.at) / (p.at - a.at)
                    if (abs(b.scale - interpolated) > .000001f) break
                    compact.removeAt(compact.lastIndex)
                }
                compact.add(p)
            }
            return GuideWidthProfile(compact.toList())
        }

        fun fromJson(array: JSONArray): GuideWidthProfile? = fromPoints(List(array.length()) { i ->
            val row = array.getJSONArray(i)
            GuideWidthPoint(row.getDouble(0).toFloat(), row.getDouble(1).toFloat())
        })
    }
}

// Keep narrow width corrections between regular geometry samples visible at high zoom.
internal fun VectorGuideObject.samplePaintContours(): List<List<VectorGuideApplicator.StrokePoint>> =
    sampleContours().mapIndexed { i, line ->
        val points = line.map { VectorGuideApplicator.StrokePoint(it.first, it.second, it.third) }
        if (i == 0) widthProfile?.sample(points) ?: points else points
    }

internal fun VectorGuideObject.contourLength(): Float = sampleContours(includePressure = false).firstOrNull()
    ?.zipWithNext()?.sumOf { (a, b) -> hypot(b.first - a.first, b.second - a.second).toDouble() }?.toFloat() ?: 0f

/** One pass uses the maximum influence at each position, so event frequency doesn't accumulate ink. */
internal class GuideWidthBrush(private val guide: VectorGuideObject, private val settings: GuideRefineSettings, scale: Float) {
    private val radius = HandleMetrics.dp(settings.radius, scale)
    private val line = guide.sampleContours(stepPx = min(2f, radius / 6f), includePressure = false).first()
    private val lengths = FloatArray(line.size).also { values ->
        for (i in 1..line.lastIndex) values[i] = values[i - 1] + hypot(line[i].first - line[i - 1].first, line[i].second - line[i - 1].second)
    }
    private val total = lengths.last()
    private val values = TreeMap<Float, Float>().apply {
        if (total > 0f) {
            val count = ceil(total / min(2f, radius / 6f)).toInt().coerceIn(1, 32768)
            for (i in 0..count) {
                val at = i.toFloat() / count
                put(at, guide.widthProfile?.at(at) ?: 1f)
            }
            lengths.forEach { distance ->
                val at = distance / total
                put(at, guide.widthProfile?.at(at) ?: 1f)
            }
        }
        guide.widthProfile?.points?.forEach { put(it.at, it.scale) }
    }
    private var dirty = false
    private var result = guide

    private fun position(t: Float): Pair<Float, Float> {
        val distance = total * t
        val found = lengths.binarySearch(distance)
        if (found >= 0) return line[found].first to line[found].second
        val i = (-found - 1).coerceIn(1, line.lastIndex)
        val a = line[i - 1]; val b = line[i]
        val f = (distance - lengths[i - 1]) / (lengths[i] - lengths[i - 1]).coerceAtLeast(.000001f)
        return a.first + (b.first - a.first) * f to a.second + (b.second - a.second) * f
    }

    private fun current(t: Float): Float {
        val a = values.floorEntry(t) ?: values.firstEntry()
        val b = values.ceilingEntry(t) ?: values.lastEntry()
        if (a.key == b.key) return a.value
        return a.value + (b.value - a.value) * (t - a.key) / (b.key - a.key)
    }

    fun paint(x0: Float, y0: Float, x: Float, y: Float, pressure0: Float, pressure: Float) {
        if (total <= 0f || settings.strength <= 0f) return
        val dx = x - x0; val dy = y - y0
        val length2 = dx * dx + dy * dy
        fun influence(at: Float): Float {
            val (px, py) = position(at)
            val t = if (length2 == 0f) 1f else (((px - x0) * dx + (py - y0) * dy) / length2).coerceIn(0f, 1f)
            val d = hypot(px - x0 - dx * t, py - y0 - dy * t) / radius
            if (d >= 1f) return 0f
            val force = (pressure0 + (pressure - pressure0) * t).coerceIn(0f, 1f)
            return settings.strength * (1f - settings.pressureInfluence * (1f - force)) * (1f - d * d)
        }
        val positions = values.keys.toList()
        val weights = positions.map(::influence)
        // Insert zero-influence boundaries before changing the interior, preserving the exterior profile.
        for (i in 1..positions.lastIndex) {
            if ((weights[i - 1] > 0f) == (weights[i] > 0f)) continue
            var low = positions[i - 1]; var high = positions[i]
            repeat(20) {
                val mid = (low + high) * .5f
                if ((influence(mid) > 0f) == (weights[i - 1] > 0f)) low = mid else high = mid
            }
            val boundary = if (weights[i - 1] > 0f) high else low
            values[boundary] = current(boundary)
        }
        for (i in positions.indices) {
            if (weights[i] <= 0f) continue
            val at = positions[i]
            val initial = guide.widthProfile?.at(at) ?: 1f
            val proposed = (initial * 2f.pow(if (settings.mode == GuideRefineMode.THICKEN) weights[i] else -weights[i])).coerceIn(.1f, 4f)
            val previous = values.getValue(at)
            val next = if (settings.mode == GuideRefineMode.THICKEN) max(previous, proposed) else min(previous, proposed)
            if (abs(next - previous) > .000001f) {
                values[at] = next
                dirty = true
            }
        }
    }

    fun preview(): VectorGuideObject {
        if (dirty) {
            result = guide.copy(widthProfile = GuideWidthProfile.fromPoints(values.map { GuideWidthPoint(it.key, it.value) }))
            dirty = false
        }
        return result
    }
}
