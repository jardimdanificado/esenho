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
            var allUnit = true
            for (i in points.indices) {
                val p = points[i]
                require(p.at.isFinite() && p.at in 0f..1f && p.scale.isFinite() && p.scale in 0f..4f)
                if (i > 0) require(points[i - 1].at < p.at)
                if (abs(p.scale - 1f) >= .000001f) allUnit = false
            }
            if (allUnit) return null
            val compact = ArrayList<GuideWidthPoint>(points.size)
            for (p in points) {
                while (compact.size >= 2) {
                    val a = compact[compact.lastIndex - 1]; val b = compact.last()
                    val interpolated = a.scale + (p.scale - a.scale) * (b.at - a.at) / (p.at - a.at)
                    if (abs(b.scale - interpolated) > .000001f) break
                    compact.removeAt(compact.lastIndex)
                }
                compact.add(p)
            }
            return GuideWidthProfile(compact)
        }

        internal fun fromArrays(pos: FloatArray, vals: FloatArray, count: Int): GuideWidthProfile? {
            if (count < 2) return null
            var allUnit = true
            for (i in 0 until count) {
                if (abs(vals[i] - 1f) >= .000001f) { allUnit = false; break }
            }
            if (allUnit) return null
            val compact = ArrayList<GuideWidthPoint>(min(count, 256))
            for (i in 0 until count) {
                val at = pos[i]
                val scale = vals[i]
                while (compact.size >= 2) {
                    val a = compact[compact.lastIndex - 1]; val b = compact.last()
                    val interpolated = a.scale + (scale - a.scale) * (b.at - a.at) / (at - a.at)
                    if (abs(b.scale - interpolated) > .000001f) break
                    compact.removeAt(compact.lastIndex)
                }
                compact.add(GuideWidthPoint(at, scale))
            }
            return GuideWidthProfile(compact)
        }

        fun fromJson(array: JSONArray): GuideWidthProfile? = fromPoints(List(array.length()) { i ->
            val row = array.getJSONArray(i)
            GuideWidthPoint(row.getDouble(0).toFloat(), row.getDouble(1).toFloat())
        })
    }
}

// Keep narrow width corrections between regular geometry samples visible at high zoom.
internal fun VectorGuideObject.samplePaintContours(dynamicsOverride: GuideDynamics? = null): List<List<VectorGuideApplicator.StrokePoint>> =
    sampleContours(dynamicsOverride = dynamicsOverride).mapIndexed { i, line ->
        val points = line.map { VectorGuideApplicator.StrokePoint(it.first, it.second, it.third) }
        if (i == 0) widthProfile?.sample(points) ?: points else points
    }

internal fun VectorGuideObject.contourLength(): Float {
    val line = sampleContours(includePressure = false).firstOrNull() ?: return 0f
    var sum = 0.0
    for (i in 1 until line.size) {
        val a = line[i - 1]; val b = line[i]
        sum += hypot(b.first - a.first, b.second - a.second).toDouble()
    }
    return sum.toFloat()
}

/** One pass uses the maximum influence at each position, so event frequency doesn't accumulate ink. */
internal class GuideWidthBrush(private val guide: VectorGuideObject, private val settings: GuideRefineSettings, scale: Float) {
    private val radius = HandleMetrics.dp(settings.radius, scale)
    private val radius2 = radius * radius
    private val line = guide.sampleContours(stepPx = min(2f, radius / 6f), includePressure = false).first()
    private val lengths = FloatArray(line.size).also { values ->
        for (i in 1..line.lastIndex) values[i] = values[i - 1] + hypot(line[i].first - line[i - 1].first, line[i].second - line[i - 1].second)
    }
    private val total = lengths.last()
    private var size = 0
    private var pos = FloatArray(0)
    private var vals = FloatArray(0)
    private var initials = FloatArray(0)
    private var xs = FloatArray(0)
    private var ys = FloatArray(0)
    private var weights = FloatArray(0)
    private var dirty = false
    private var result = guide

    init {
        val merged = TreeMap<Float, Float>()
        if (total > 0f) {
            val count = ceil(total / min(2f, radius / 6f)).toInt().coerceIn(1, 32768)
            for (i in 0..count) {
                val at = i.toFloat() / count
                merged[at] = guide.widthProfile?.at(at) ?: 1f
            }
            for (distance in lengths) {
                val at = distance / total
                merged[at] = guide.widthProfile?.at(at) ?: 1f
            }
        }
        guide.widthProfile?.points?.forEach { merged[it.at] = it.scale }
        size = merged.size
        pos = FloatArray(size)
        vals = FloatArray(size)
        initials = FloatArray(size)
        xs = FloatArray(size)
        ys = FloatArray(size)
        weights = FloatArray(size)
        var idx = 0
        for ((k, v) in merged) {
            pos[idx] = k
            vals[idx] = v
            initials[idx] = v
            fillPosition(k, idx)
            idx++
        }
    }

    private fun posX(t: Float): Float {
        val distance = total * t
        val found = lengths.binarySearch(distance)
        if (found >= 0) return line[found].first
        val i = (-found - 1).coerceIn(1, line.lastIndex)
        val f = (distance - lengths[i - 1]) / (lengths[i] - lengths[i - 1]).coerceAtLeast(.000001f)
        return line[i - 1].first + (line[i].first - line[i - 1].first) * f
    }

    private fun posY(t: Float): Float {
        val distance = total * t
        val found = lengths.binarySearch(distance)
        if (found >= 0) return line[found].second
        val i = (-found - 1).coerceIn(1, line.lastIndex)
        val f = (distance - lengths[i - 1]) / (lengths[i] - lengths[i - 1]).coerceAtLeast(.000001f)
        return line[i - 1].second + (line[i].second - line[i - 1].second) * f
    }

    private fun fillPosition(t: Float, outIdx: Int) {
        val distance = total * t
        val found = lengths.binarySearch(distance)
        if (found >= 0) {
            xs[outIdx] = line[found].first
            ys[outIdx] = line[found].second
            return
        }
        val i = (-found - 1).coerceIn(1, line.lastIndex)
        val a = line[i - 1]; val b = line[i]
        val f = (distance - lengths[i - 1]) / (lengths[i] - lengths[i - 1]).coerceAtLeast(.000001f)
        xs[outIdx] = a.first + (b.first - a.first) * f
        ys[outIdx] = a.second + (b.second - a.second) * f
    }

    private fun influenceAt(px: Float, py: Float, x0: Float, y0: Float, dx: Float, dy: Float, length2: Float,
        pressure0: Float, pressure: Float): Float {
        val t = if (length2 == 0f) 1f else (((px - x0) * dx + (py - y0) * dy) / length2).coerceIn(0f, 1f)
        val ex = px - x0 - dx * t
        val ey = py - y0 - dy * t
        val d2 = ex * ex + ey * ey
        if (d2 >= radius2) return 0f
        val force = (pressure0 + (pressure - pressure0) * t).coerceIn(0f, 1f)
        return settings.strength * (1f - settings.pressureInfluence * (1f - force)) * (1f - d2 / radius2)
    }

    private fun insertBoundaries(bPos: FloatArray, bVal: FloatArray, bInit: FloatArray, bX: FloatArray, bY: FloatArray, bCount: Int) {
        val newSize = size + bCount
        val nPos = FloatArray(newSize)
        val nVals = FloatArray(newSize)
        val nInit = FloatArray(newSize)
        val nX = FloatArray(newSize)
        val nY = FloatArray(newSize)
        var i = 0; var j = 0; var k = 0
        while (i < size || j < bCount) {
            val takeB = i >= size || (j < bCount && bPos[j] < pos[i])
            if (takeB) {
                if (k > 0 && bPos[j] == nPos[k - 1]) {
                    nVals[k - 1] = bVal[j]
                } else {
                    nPos[k] = bPos[j]; nVals[k] = bVal[j]; nInit[k] = bInit[j]; nX[k] = bX[j]; nY[k] = bY[j]
                    k++
                }
                j++
            } else {
                if (k > 0 && pos[i] == nPos[k - 1]) {
                    nVals[k - 1] = vals[i]
                } else {
                    nPos[k] = pos[i]; nVals[k] = vals[i]; nInit[k] = initials[i]; nX[k] = xs[i]; nY[k] = ys[i]
                    k++
                }
                i++
            }
        }
        size = k; pos = nPos; vals = nVals; initials = nInit; xs = nX; ys = nY
        if (weights.size < size) weights = FloatArray(size)
    }

    fun paint(x0: Float, y0: Float, x: Float, y: Float, pressure0: Float, pressure: Float) {
        if (total <= 0f || settings.strength <= 0f || size == 0) return
        val dx = x - x0; val dy = y - y0
        val length2 = dx * dx + dy * dy
        val minX = min(x0, x) - radius
        val maxX = max(x0, x) + radius
        val minY = min(y0, y) - radius
        val maxY = max(y0, y) + radius
        var anyHit = false
        for (i in 0 until size) {
            val px = xs[i]; val py = ys[i]
            if (px < minX || px > maxX || py < minY || py > maxY) {
                weights[i] = 0f
                continue
            }
            val w = influenceAt(px, py, x0, y0, dx, dy, length2, pressure0, pressure)
            weights[i] = w
            if (w > 0f) anyHit = true
        }
        if (!anyHit) return
        val thicken = settings.mode == GuideRefineMode.THICKEN
        // Collect zero-influence boundaries before changing the interior, preserving the exterior profile.
        var bCount = 0
        var bPos = FloatArray(0); var bVal = FloatArray(0); var bInit = FloatArray(0)
        var bX = FloatArray(0); var bY = FloatArray(0)
        for (i in 1 until size) {
            val prevPos = weights[i - 1] > 0f
            val curPos = weights[i] > 0f
            if (prevPos == curPos) continue
            var low = pos[i - 1]; var high = pos[i]
            repeat(20) {
                val mid = (low + high) * .5f
                val mw = influenceAt(posX(mid), posY(mid), x0, y0, dx, dy, length2, pressure0, pressure)
                if ((mw > 0f) == prevPos) low = mid else high = mid
            }
            val boundary = if (prevPos) high else low
            val span = pos[i] - pos[i - 1]
            val valAtBoundary = if (span == 0f) vals[i - 1] else vals[i - 1] + (vals[i] - vals[i - 1]) * ((boundary - pos[i - 1]) / span)
            if (bCount == bPos.size) {
                val grow = if (bPos.isEmpty()) 8 else bPos.size * 2
                bPos = bPos.copyOf(grow); bVal = bVal.copyOf(grow); bInit = bInit.copyOf(grow)
                bX = bX.copyOf(grow); bY = bY.copyOf(grow)
            }
            bPos[bCount] = boundary
            bVal[bCount] = valAtBoundary
            bInit[bCount] = guide.widthProfile?.at(boundary) ?: 1f
            bX[bCount] = posX(boundary)
            bY[bCount] = posY(boundary)
            bCount++
        }
        for (i in 0 until size) {
            val w = weights[i]
            if (w <= 0f) continue
            val proposed = (initials[i] * 2f.pow(if (thicken) w else -w)).coerceIn(.1f, 4f)
            val previous = vals[i]
            val next = if (thicken) max(previous, proposed) else min(previous, proposed)
            if (abs(next - previous) > .000001f) {
                vals[i] = next
                dirty = true
            }
        }
        if (bCount > 0) insertBoundaries(bPos, bVal, bInit, bX, bY, bCount)
    }

    fun preview(): VectorGuideObject {
        if (dirty) {
            result = guide.copy(widthProfile = GuideWidthProfile.fromArrays(pos, vals, size))
            dirty = false
        }
        return result
    }
}
