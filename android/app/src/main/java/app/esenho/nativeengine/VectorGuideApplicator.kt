package app.esenho.nativeengine

import android.graphics.Path
import kotlin.math.*
import kotlin.random.Random

/**
 * Generates brush-fill / hatching trajectories and applies vector guides
 * (Stroke, Brush Fill, or Lens Filter) onto the active raster layer.
 */
internal class GuideMetrics(private val lines: List<List<VectorGuideApplicator.StrokePoint>>) {
    var minX = Float.POSITIVE_INFINITY; private set
    var minY = Float.POSITIVE_INFINITY; private set
    var maxX = Float.NEGATIVE_INFINITY; private set
    var maxY = Float.NEGATIVE_INFINITY; private set
    init {
        for (line in lines) for (pt in line) {
            minX = min(minX, pt.x); minY = min(minY, pt.y)
            maxX = max(maxX, pt.x); maxY = max(maxY, pt.y)
        }
    }
    private val spanX = (maxX - minX).coerceAtLeast(1f)
    private val spanY = (maxY - minY).coerceAtLeast(1f)
    inner class PathMetrics(index: Int) {
        private val line = lines[index]
        private val lineIndex = index.toFloat() / max(1, lines.lastIndex)
        val lengths = FloatArray(line.size).also { lengths ->
            for (i in 1 until line.size) {
                lengths[i] = lengths[i - 1] + hypot(line[i].x - line[i - 1].x, line[i].y - line[i - 1].y)
            }
        }
        inline fun at(i: Int, send: (Float, Float, Float, Float, Float, Float) -> Unit) {
            val pt = line[i]
            val total = lengths.last()
            val curvature = if (i in 1 until line.lastIndex) {
                val a = atan2(pt.y - line[i-1].y, pt.x - line[i-1].x)
                val b = atan2(line[i+1].y - pt.y, line[i+1].x - pt.x)
                val diff = abs(b - a) / PI.toFloat()
                min(diff, 2f - diff).coerceIn(0f, 1f)
            } else 0f
            send(if (total > .001f) lengths[i] / total else 0f, lineIndex, total, curvature,
                (pt.x - minX) / spanX, (pt.y - minY) / spanY)
        }
    }
    fun path(index: Int) = PathMetrics(index)
}

object VectorGuideApplicator {

    data class StrokePoint(val x: Float, val y: Float, val pressure: Float = 1f)

    private class GuidePolygonIndex(val polys: Array<FloatArray>, val evenOdd: Boolean) {
        private val count = polys.size
        private val minX = FloatArray(count)
        private val minY = FloatArray(count)
        private val maxX = FloatArray(count)
        private val maxY = FloatArray(count)
        var allMinX = Float.POSITIVE_INFINITY
        var allMinY = Float.POSITIVE_INFINITY
        var allMaxX = Float.NEGATIVE_INFINITY
        var allMaxY = Float.NEGATIVE_INFINITY
        private var lookupMask: ByteArray? = null
        private var maskX0 = 0
        private var maskY0 = 0
        private var maskW = 0
        private var maskH = 0

        init {
            for (p in 0 until count) {
                val poly = polys[p]
                var pMinX = Float.POSITIVE_INFINITY
                var pMinY = Float.POSITIVE_INFINITY
                var pMaxX = Float.NEGATIVE_INFINITY
                var pMaxY = Float.NEGATIVE_INFINITY
                var i = 0
                while (i + 1 < poly.size) {
                    val x = poly[i]; val y = poly[i + 1]
                    if (x < pMinX) pMinX = x
                    if (x > pMaxX) pMaxX = x
                    if (y < pMinY) pMinY = y
                    if (y > pMaxY) pMaxY = y
                    i += 2
                }
                minX[p] = pMinX; minY[p] = pMinY; maxX[p] = pMaxX; maxY[p] = pMaxY
                if (pMinX < allMinX) allMinX = pMinX
                if (pMinY < allMinY) allMinY = pMinY
                if (pMaxX > allMaxX) allMaxX = pMaxX
                if (pMaxY > allMaxY) allMaxY = pMaxY
            }
        }

        val isEmpty get() = count == 0

        fun contains(x: Float, y: Float): Boolean {
            if (x < allMinX || x > allMaxX || y < allMinY || y > allMaxY) return false
            val mask = lookupMask
            if (mask != null) {
                val ix = floor(x).toInt() - maskX0
                val iy = floor(y).toInt() - maskY0
                if (ix !in 0 until maskW || iy !in 0 until maskH) return false
                return mask[iy * maskW + ix].toInt() != 0
            }
            return containsExact(x, y)
        }

        fun containsExact(x: Float, y: Float): Boolean {
            var insideCount = 0
            for (p in 0 until count) {
                val poly = polys[p]
                val n = poly.size
                if (n < 6 || y < minY[p] || y > maxY[p] || x < minX[p] || x > maxX[p]) continue
                var inside = false
                var j = n - 2
                var i = 0
                while (i < n) {
                    val xi = poly[i]; val yi = poly[i + 1]
                    val xj = poly[j]; val yj = poly[j + 1]
                    if ((yi > y) != (yj > y)) {
                        val dy = yj - yi
                        val denom = if (abs(dy) < 1e-6f) 1e-6f else dy
                        if (x < (xj - xi) * (y - yi) / denom + xi) inside = !inside
                    }
                    j = i
                    i += 2
                }
                if (inside) {
                    insideCount++
                    if (!evenOdd) return true
                }
            }
            return if (evenOdd) (insideCount and 1) == 1 else insideCount > 0
        }

        fun prepareLookup() {
            if (lookupMask != null || count == 0) return
            val x0 = floor(allMinX).toInt() - 1
            val y0 = floor(allMinY).toInt() - 1
            val x1 = ceil(allMaxX).toInt() + 1
            val y1 = ceil(allMaxY).toInt() + 1
            val w = (x1 - x0 + 1).coerceAtLeast(1)
            val h = (y1 - y0 + 1).coerceAtLeast(1)
            if (w.toLong() * h.toLong() > 4_000_000L) return
            val mask = ByteArray(w * h)
            rasterizeTo(mask, w, 0, 0, w - 1, h - 1, x0, y0)
            maskX0 = x0; maskY0 = y0; maskW = w; maskH = h
            lookupMask = mask
        }

        fun rasterizeTo(mask: ByteArray, stride: Int, x0: Int, y0: Int, x1: Int, y1: Int, originX: Int = 0, originY: Int = 0) {
            if (count == 0 || x0 > x1 || y0 > y1) return
            val width = x1 - x0 + 1
            var crossings = FloatArray(16)
            val multi = count > 1
            val rowCounts = if (multi) IntArray(width) else null
            for (py in y0..y1) {
                val y = originY + py + 0.5f
                if (y < allMinY || y > allMaxY) continue
                val row = py * stride
                if (rowCounts != null) java.util.Arrays.fill(rowCounts, 0)
                for (p in 0 until count) {
                    val poly = polys[p]
                    val n = poly.size
                    if (n < 6 || y < minY[p] || y > maxY[p]) continue
                    var c = 0
                    var j = n - 2
                    var i = 0
                    while (i < n) {
                        val xi = poly[i]; val yi = poly[i + 1]
                        val xj = poly[j]; val yj = poly[j + 1]
                        if ((yi > y) != (yj > y)) {
                            val dy = yj - yi
                            val denom = if (abs(dy) < 1e-6f) 1e-6f else dy
                            val ix = (xj - xi) * (y - yi) / denom + xi
                            if (c == crossings.size) crossings = crossings.copyOf(c * 2)
                            crossings[c++] = ix
                        }
                        j = i
                        i += 2
                    }
                    // Insertion sort (tiny crossing counts per scanline).
                    for (a in 1 until c) {
                        val key = crossings[a]
                        var b = a - 1
                        while (b >= 0 && crossings[b] > key) {
                            crossings[b + 1] = crossings[b]
                            b--
                        }
                        crossings[b + 1] = key
                    }
                    var k = 0
                    while (k + 1 < c) {
                        val xa = crossings[k]
                        val xb = crossings[k + 1]
                        // Pixel center px + 0.5 lies in [xa, xb) (matches x < ix crossing rule).
                        var startPx = ceil(xa - 0.5f).toInt() - originX
                        var endPx = ceil(xb - 0.5f).toInt() - 1 - originX
                        if (startPx < x0) startPx = x0
                        if (endPx > x1) endPx = x1
                        if (startPx <= endPx) {
                            if (rowCounts != null) {
                                for (px in startPx..endPx) rowCounts[px - x0]++
                            } else {
                                for (px in startPx..endPx) mask[row + px] = 0xFF.toByte()
                            }
                        }
                        k += 2
                    }
                }
                if (rowCounts != null) {
                    for (dx in 0 until width) {
                        val cnt = rowCounts[dx]
                        if (if (evenOdd) (cnt and 1) == 1 else cnt > 0) {
                            mask[row + x0 + dx] = 0xFF.toByte()
                        }
                    }
                }
            }
        }
    }

    /** Flattens a guide's contours into primitive FloatArrays [x0, y0, ...] for fast clipping. */
    private fun flattenPolygons(guide: VectorGuideObject, stepPx: Float = 3f): GuidePolygonIndex {
        val sampled = guide.sampleContours(stepPx, includePressure = false)
        val polys = ArrayList<FloatArray>(sampled.size)
        for (ci in sampled.indices) {
            val pts = sampled[ci]
            if (pts.isEmpty()) continue
            val arr = FloatArray(pts.size * 2)
            for (i in pts.indices) {
                arr[i * 2] = pts[i].first
                arr[i * 2 + 1] = pts[i].second
            }
            polys.add(arr)
        }
        return GuidePolygonIndex(polys.toTypedArray(), guide.evenOdd)
    }

    private fun sortFloats(arr: FloatArray, count: Int) {
        for (a in 1 until count) {
            val key = arr[a]
            var b = a - 1
            while (b >= 0 && arr[b] > key) {
                arr[b + 1] = arr[b]
                b--
            }
            arr[b + 1] = key
        }
    }

    /** Generates clipped hatch scanlines analytically by rotating polygons into hatch-aligned space. */
    private fun hatchLinesAtAngle(
        index: GuidePolygonIndex,
        cx: Float,
        cy: Float,
        radius: Float,
        angleDeg: Float,
        spacing: Float,
        overshoot: Float,
        jitter: Float,
        rng: Random,
        wavy: Boolean = false,
    ): List<List<StrokePoint>> {
        val rad = Math.toRadians(angleDeg.toDouble())
        val cosA = cos(rad).toFloat()
        val sinA = sin(rad).toFloat()
        val nx = -sinA
        val ny = cosA
        val step = spacing.coerceAtLeast(2f)
        val lines = mutableListOf<List<StrokePoint>>()
        val pCount = index.polys.size
        val rotPolys = Array(pCount) { p ->
            val src = index.polys[p]
            FloatArray(src.size).also { dst ->
                var i = 0
                while (i + 1 < src.size) {
                    val dx = src[i] - cx
                    val dy = src[i + 1] - cy
                    dst[i] = dx * cosA + dy * sinA
                    dst[i + 1] = dx * nx + dy * ny
                    i += 2
                }
            }
        }
        val vMin = FloatArray(pCount)
        val vMax = FloatArray(pCount)
        for (p in 0 until pCount) {
            val rp = rotPolys[p]
            var mn = Float.POSITIVE_INFINITY
            var mx = Float.NEGATIVE_INFINITY
            var i = 1
            while (i < rp.size) {
                val v = rp[i]
                if (v < mn) mn = v
                if (v > mx) mx = v
                i += 2
            }
            vMin[p] = mn; vMax[p] = mx
        }
        var crossings = FloatArray(16)
        var eventU = FloatArray(16)
        var eventD = IntArray(16)

        var offset = -radius
        while (offset <= radius) {
            val jOff = if (jitter > 0f) (rng.nextFloat() - 0.5f) * step * jitter else 0f
            val vLine = offset + jOff
            val ox = cx + nx * vLine
            val oy = cy + ny * vLine

            if (pCount == 1) {
                val rp = rotPolys[0]
                if (rp.size >= 6 && vLine >= vMin[0] && vLine <= vMax[0]) {
                    var c = 0
                    var j = rp.size - 2
                    var i = 0
                    while (i < rp.size) {
                        val ui = rp[i]; val vi = rp[i + 1]
                        val uj = rp[j]; val vj = rp[j + 1]
                        if ((vi > vLine) != (vj > vLine)) {
                            val dv = vj - vi
                            val denom = if (abs(dv) < 1e-6f) 1e-6f else dv
                            val iu = (uj - ui) * (vLine - vi) / denom + ui
                            if (c == crossings.size) crossings = crossings.copyOf(c * 2)
                            crossings[c++] = iu
                        }
                        j = i
                        i += 2
                    }
                    sortFloats(crossings, c)
                    var k = 0
                    while (k + 1 < c) {
                        val u0 = crossings[k].coerceAtLeast(-radius)
                        val u1 = crossings[k + 1].coerceAtMost(radius)
                        if (u1 > u0) {
                            lines += buildLinePoints(ox, oy, cosA, sinA, nx, ny, u0 - overshoot, u1 + overshoot, wavy)
                        }
                        k += 2
                    }
                }
            } else {
                var eCount = 0
                for (p in 0 until pCount) {
                    val rp = rotPolys[p]
                    if (rp.size < 6 || vLine < vMin[p] || vLine > vMax[p]) continue
                    var c = 0
                    var j = rp.size - 2
                    var i = 0
                    while (i < rp.size) {
                        val ui = rp[i]; val vi = rp[i + 1]
                        val uj = rp[j]; val vj = rp[j + 1]
                        if ((vi > vLine) != (vj > vLine)) {
                            val dv = vj - vi
                            val denom = if (abs(dv) < 1e-6f) 1e-6f else dv
                            val iu = (uj - ui) * (vLine - vi) / denom + ui
                            if (c == crossings.size) crossings = crossings.copyOf(c * 2)
                            crossings[c++] = iu
                        }
                        j = i
                        i += 2
                    }
                    sortFloats(crossings, c)
                    var k = 0
                    while (k + 1 < c) {
                        if (eCount + 2 > eventU.size) {
                            eventU = eventU.copyOf((eCount + 2) * 2)
                            eventD = eventD.copyOf((eCount + 2) * 2)
                        }
                        eventU[eCount] = crossings[k]; eventD[eCount] = 1; eCount++
                        eventU[eCount] = crossings[k + 1]; eventD[eCount] = -1; eCount++
                        k += 2
                    }
                }
                if (eCount >= 2) {
                    for (a in 1 until eCount) {
                        val ku = eventU[a]; val kd = eventD[a]
                        var b = a - 1
                        while (b >= 0 && eventU[b] > ku) {
                            eventU[b + 1] = eventU[b]
                            eventD[b + 1] = eventD[b]
                            b--
                        }
                        eventU[b + 1] = ku; eventD[b + 1] = kd
                    }
                    var depth = 0
                    var inSpan = false
                    var spanStart = 0f
                    for (e in 0 until eCount) {
                        depth += eventD[e]
                        val inside = if (index.evenOdd) (depth and 1) == 1 else depth > 0
                        if (inside && !inSpan) {
                            inSpan = true
                            spanStart = eventU[e]
                        } else if (!inside && inSpan) {
                            inSpan = false
                            val u0 = spanStart.coerceAtLeast(-radius)
                            val u1 = eventU[e].coerceAtMost(radius)
                            if (u1 > u0) {
                                lines += buildLinePoints(ox, oy, cosA, sinA, nx, ny, u0 - overshoot, u1 + overshoot, wavy)
                            }
                        }
                    }
                }
            }
            offset += step
        }
        return lines
    }

    private fun buildLinePoints(
        ox: Float,
        oy: Float,
        cosA: Float,
        sinA: Float,
        nx: Float,
        ny: Float,
        t0: Float,
        t1: Float,
        wavy: Boolean,
    ): List<StrokePoint> {
        val len = abs(t1 - t0)
        val count = ceil(len / 4f).toInt().coerceIn(2, 256)
        return List(count + 1) { i ->
            val f = i.toFloat() / count
            val t = t0 + (t1 - t0) * f
            val wave = if (wavy) sin(t * 0.12f) * 3.5f else 0f
            StrokePoint(ox + cosA * t + nx * wave, oy + sinA * t + ny * wave, 1f)
        }
    }

    /** Generates polylines for the guide's current BrushFillPattern. */
    fun generateFillPolylines(guide: VectorGuideObject): List<List<StrokePoint>> {
        val polygons = flattenPolygons(guide)
        if (polygons.isEmpty) return emptyList()
        val bounds = guide.bounds()
        if (bounds.width() < 1f || bounds.height() < 1f) return emptyList()
        val cx = bounds.centerX()
        val cy = bounds.centerY()
        val radius = hypot(bounds.width(), bounds.height()) * 0.55f
        val cfg = guide.fillConfig
        val rng = Random(cfg.seed)

        return when (cfg.pattern) {
            BrushFillPattern.PARALLEL -> hatchLinesAtAngle(
                polygons, cx, cy, radius, cfg.angleDeg, cfg.spacing, cfg.overshoot, cfg.jitter, rng
            )
            BrushFillPattern.CROSSHATCH -> ArrayList<List<StrokePoint>>().apply {
                addAll(hatchLinesAtAngle(polygons, cx, cy, radius, cfg.angleDeg, cfg.spacing, cfg.overshoot, cfg.jitter, rng))
                addAll(hatchLinesAtAngle(polygons, cx, cy, radius, cfg.angleDeg + 90f, cfg.spacing, cfg.overshoot, cfg.jitter, rng))
            }
            BrushFillPattern.TRIPLE_HATCH -> ArrayList<List<StrokePoint>>().apply {
                addAll(hatchLinesAtAngle(polygons, cx, cy, radius, cfg.angleDeg, cfg.spacing, cfg.overshoot, cfg.jitter, rng))
                addAll(hatchLinesAtAngle(polygons, cx, cy, radius, cfg.angleDeg + 60f, cfg.spacing, cfg.overshoot, cfg.jitter, rng))
                addAll(hatchLinesAtAngle(polygons, cx, cy, radius, cfg.angleDeg + 120f, cfg.spacing, cfg.overshoot, cfg.jitter, rng))
            }
            BrushFillPattern.DIAMOND_HATCH -> ArrayList<List<StrokePoint>>().apply {
                addAll(hatchLinesAtAngle(polygons, cx, cy, radius, cfg.angleDeg + 30f, cfg.spacing, cfg.overshoot, cfg.jitter, rng))
                addAll(hatchLinesAtAngle(polygons, cx, cy, radius, cfg.angleDeg - 30f, cfg.spacing, cfg.overshoot, cfg.jitter, rng))
            }
            BrushFillPattern.CONTOUR_OUTLINE -> {
                val out = mutableListOf<List<StrokePoint>>()
                for (poly in polygons.polys) {
                    if (poly.size >= 4) out += List(poly.size / 2) { i -> StrokePoint(poly[i * 2], poly[i * 2 + 1], 1f) }
                }
                val scale = (1f - (cfg.spacing / max(bounds.width(), bounds.height()).coerceAtLeast(10f)) * 2f).coerceIn(0.4f, 0.96f)
                for (poly in polygons.polys) {
                    if (poly.size >= 4) out += List(poly.size / 2) { i ->
                        StrokePoint(cx + (poly[i * 2] - cx) * scale, cy + (poly[i * 2 + 1] - cy) * scale, 1f)
                    }
                }
                out
            }
            BrushFillPattern.CONCENTRIC_CIRCLES -> {
                polygons.prepareLookup()
                val out = mutableListOf<List<StrokePoint>>()
                val stepR = cfg.spacing.coerceAtLeast(3f)
                var r = stepR
                while (r <= radius) {
                    val segs = ceil((2f * PI.toFloat() * r) / 5f).toInt().coerceIn(12, 180)
                    var cur = mutableListOf<StrokePoint>()
                    for (i in 0..segs) {
                        val a = (2f * PI.toFloat() * i) / segs
                        val px = cx + r * cos(a)
                        val py = cy + r * sin(a)
                        if (polygons.contains(px, py)) {
                            cur += StrokePoint(px, py, 1f)
                        } else if (cur.size >= 2) {
                            out += cur; cur = mutableListOf()
                        } else {
                            cur.clear()
                        }
                    }
                    if (cur.size >= 2) out += cur
                    r += stepR
                }
                out
            }
            BrushFillPattern.RADIAL_RAYS -> {
                polygons.prepareLookup()
                val out = mutableListOf<List<StrokePoint>>()
                val rayCount = ((2f * PI.toFloat() * radius) / cfg.spacing.coerceAtLeast(4f)).toInt().coerceIn(8, 120)
                val baseRad = Math.toRadians(cfg.angleDeg.toDouble()).toFloat()
                for (i in 0 until rayCount) {
                    val a = baseRad + (2f * PI.toFloat() * i) / rayCount
                    val ca = cos(a); val sa = sin(a)
                    var cur = mutableListOf<StrokePoint>()
                    var t = 0f
                    while (t <= radius) {
                        val px = cx + ca * t
                        val py = cy + sa * t
                        if (polygons.contains(px, py)) {
                            cur += StrokePoint(px, py, 1f)
                        } else if (cur.size >= 2) {
                            out += cur; cur = mutableListOf()
                        } else {
                            cur.clear()
                        }
                        t += 3f
                    }
                    if (cur.size >= 2) out += cur
                }
                out
            }
            BrushFillPattern.BRICK_GRID -> {
                polygons.prepareLookup()
                val out = mutableListOf<List<StrokePoint>>()
                val step = cfg.spacing.coerceAtLeast(4f)
                val horiz = hatchLinesAtAngle(polygons, cx, cy, radius, cfg.angleDeg, step, cfg.overshoot, cfg.jitter, rng)
                out.addAll(horiz)
                val rad = Math.toRadians((cfg.angleDeg + 90f).toDouble()).toFloat()
                val cosA = cos(rad); val sinA = sin(rad)
                val nx = -sinA; val ny = cosA
                val brickW = step * 1.8f
                var rowIdx = 0
                var yOff = -radius
                while (yOff <= radius) {
                    val stagger = if (rowIdx % 2 == 1) brickW * 0.5f else 0f
                    var xOff = -radius + stagger
                    while (xOff <= radius) {
                        val p0x = cx + nx * xOff + cosA * yOff
                        val p0y = cy + ny * xOff + sinA * yOff
                        val p1x = p0x + cosA * step
                        val p1y = p0y + sinA * step
                        if (polygons.contains((p0x + p1x) * 0.5f, (p0y + p1y) * 0.5f)) {
                            out += listOf(StrokePoint(p0x, p0y, 1f), StrokePoint(p1x, p1y, 1f))
                        }
                        xOff += brickW
                    }
                    rowIdx++
                    yOff += step
                }
                out
            }
            BrushFillPattern.DOT_GRID -> {
                polygons.prepareLookup()
                val out = mutableListOf<List<StrokePoint>>()
                val step = cfg.spacing.coerceAtLeast(3f)
                val rad = Math.toRadians(cfg.angleDeg.toDouble()).toFloat()
                val ca = cos(rad); val sa = sin(rad)
                var u = -radius
                while (u <= radius) {
                    var v = -radius
                    while (v <= radius) {
                        val px = cx + ca * u - sa * v
                        val py = cy + sa * u + ca * v
                        if (polygons.contains(px, py)) {
                            out += listOf(StrokePoint(px, py, 1f))
                        }
                        v += step
                    }
                    u += step
                }
                out
            }
            BrushFillPattern.CROSS_STIPPLE -> {
                polygons.prepareLookup()
                val out = mutableListOf<List<StrokePoint>>()
                val step = cfg.spacing.coerceAtLeast(5f)
                val arm = step * 0.28f
                val area = bounds.width() * bounds.height()
                val count = (area / (step * step)).toInt().coerceIn(8, 900)
                repeat(count) {
                    val px = bounds.left + rng.nextFloat() * bounds.width()
                    val py = bounds.top + rng.nextFloat() * bounds.height()
                    if (polygons.contains(px, py)) {
                        val a = rng.nextFloat() * PI.toFloat()
                        val ca = cos(a) * arm; val sa = sin(a) * arm
                        out += listOf(StrokePoint(px - ca, py - sa, 0.9f), StrokePoint(px + ca, py + sa, 0.9f))
                        out += listOf(StrokePoint(px + sa, py - ca, 0.9f), StrokePoint(px - sa, py + ca, 0.9f))
                    }
                }
                out
            }
            BrushFillPattern.ORGANIC_WEAVE -> ArrayList<List<StrokePoint>>().apply {
                addAll(hatchLinesAtAngle(polygons, cx, cy, radius, cfg.angleDeg, cfg.spacing, cfg.overshoot, cfg.jitter.coerceAtLeast(0.25f), rng, wavy = true))
                addAll(hatchLinesAtAngle(polygons, cx, cy, radius, cfg.angleDeg + 90f, cfg.spacing, cfg.overshoot, cfg.jitter.coerceAtLeast(0.25f), rng, wavy = true))
            }
            BrushFillPattern.CUSTOM_JS -> {
                VectorGuideJsPattern.evaluate(guide).polylines
            }
            BrushFillPattern.WAVY_FLOW -> hatchLinesAtAngle(
                polygons, cx, cy, radius, cfg.angleDeg, cfg.spacing, cfg.overshoot, cfg.jitter, rng, wavy = true
            )
            BrushFillPattern.ZIGZAG -> {
                val base = hatchLinesAtAngle(
                    polygons, cx, cy, radius, cfg.angleDeg, cfg.spacing, cfg.overshoot, cfg.jitter, rng
                )
                if (base.size < 2) base else listOf(buildList {
                    base.forEachIndexed { idx, seg ->
                        addAll(if (idx % 2 == 0) seg else seg.asReversed())
                    }
                })
            }
            BrushFillPattern.CONTOUR_INSET -> {
                val rings = mutableListOf<List<StrokePoint>>()
                val maxSteps = (min(bounds.width(), bounds.height()) / (2f * cfg.spacing.coerceAtLeast(2f))).toInt().coerceIn(1, 32)
                for (s in 0 until maxSteps) {
                    val scale = 1f - (s.toFloat() / maxSteps) * 0.9f
                    for (poly in polygons.polys) {
                        if (poly.size < 4) continue
                        rings += List(poly.size / 2) { i ->
                            StrokePoint(cx + (poly[i * 2] - cx) * scale, cy + (poly[i * 2 + 1] - cy) * scale, 1f)
                        }
                    }
                }
                rings
            }
            BrushFillPattern.SPIRAL -> {
                polygons.prepareLookup()
                val spiral = mutableListOf<StrokePoint>()
                val stepAngle = 0.2f
                val maxTheta = (radius / cfg.spacing.coerceAtLeast(2f)) * (2f * PI.toFloat())
                var theta = 0f
                val out = mutableListOf<List<StrokePoint>>()
                while (theta <= maxTheta) {
                    val r = (cfg.spacing / (2f * PI.toFloat())) * theta
                    val px = cx + r * cos(theta)
                    val py = cy + r * sin(theta)
                    if (polygons.contains(px, py)) {
                        spiral += StrokePoint(px, py, 1f)
                    } else if (spiral.size >= 2) {
                        out += spiral.toList()
                        spiral.clear()
                    } else {
                        spiral.clear()
                    }
                    theta += stepAngle
                }
                if (spiral.size >= 2) out += spiral
                out
            }
            BrushFillPattern.STIPPLING -> {
                polygons.prepareLookup()
                val dots = mutableListOf<List<StrokePoint>>()
                val area = bounds.width() * bounds.height()
                val count = (area / (cfg.spacing * cfg.spacing)).toInt().coerceIn(10, 1500)
                repeat(count) {
                    val px = bounds.left + rng.nextFloat() * bounds.width()
                    val py = bounds.top + rng.nextFloat() * bounds.height()
                    if (polygons.contains(px, py)) {
                        dots += listOf(StrokePoint(px, py, 0.7f + rng.nextFloat() * 0.3f))
                    }
                }
                dots
            }
            BrushFillPattern.SCRIBBLE -> {
                polygons.prepareLookup()
                val scribble = mutableListOf<StrokePoint>()
                val count = ((bounds.width() * bounds.height()) / (cfg.spacing * cfg.spacing)).toInt().coerceIn(12, 600)
                var px = cx
                var py = cy
                val out = mutableListOf<List<StrokePoint>>()
                repeat(count) {
                    val nx = bounds.left + rng.nextFloat() * bounds.width()
                    val ny = bounds.top + rng.nextFloat() * bounds.height()
                    if (polygons.contains(nx, ny)) {
                        px = nx; py = ny
                        scribble += StrokePoint(px, py, 0.6f + rng.nextFloat() * 0.4f)
                    } else if (scribble.size >= 2) {
                        out += scribble.toList()
                        scribble.clear()
                    }
                }
                if (scribble.size >= 2) out += scribble
                out
            }
        }
    }

    /** Clips arbitrary polylines (e.g. from JS formulas) against the guide's closed contour. */
    fun clipPolylinesToGuide(
        guide: VectorGuideObject,
        polylines: List<List<StrokePoint>>,
    ): List<List<StrokePoint>> {
        val polygons = flattenPolygons(guide)
        if (polygons.isEmpty) return polylines
        polygons.prepareLookup()
        val out = mutableListOf<List<StrokePoint>>()
        for (poly in polylines) {
            if (poly.isEmpty()) continue
            if (poly.size == 1) {
                val p = poly[0]
                if (polygons.contains(p.x, p.y)) out += poly
                continue
            }
            var current = mutableListOf<StrokePoint>()
            for (i in 0 until poly.size - 1) {
                val a = poly[i]
                val b = poly[i + 1]
                val dist = hypot(b.x - a.x, b.y - a.y)
                val steps = ceil(dist / 3f).toInt().coerceIn(1, 64)
                for (s in 0 until steps) {
                    val t = s.toFloat() / steps
                    val px = a.x + (b.x - a.x) * t
                    val py = a.y + (b.y - a.y) * t
                    val pr = a.pressure + (b.pressure - a.pressure) * t
                    if (polygons.contains(px, py)) {
                        current += StrokePoint(px, py, pr)
                    } else if (current.size >= 2) {
                        out += current
                        current = mutableListOf()
                    } else {
                        current.clear()
                    }
                }
            }
            val last = poly.last()
            if (polygons.contains(last.x, last.y)) {
                current += last
            }
            if (current.size >= 2) out += current
        }
        return out
    }

    /** Applies the guide's closed area as a raster selection (Replace, Add, Subtract, or Intersect). */
    fun selectGuideArea(engine: EsenhoEngine, guide: VectorGuideObject, op: SelectionOp): Boolean {
        if (!guide.closed || guide.nodes.size < 3) return false
        val mask = rasterizeMask(guide, engine.width, engine.height)
        EsenhoNativeBridge.nativeSelectApplyMask(mask, 0, 0, engine.width, engine.height, op.id)
        engine.updateSelectionInfo()
        engine.rasterBitmap()
        return true
    }

    /** Rasterizes a closed guide path into an 8-bit selection mask (0 or 255) for Lens Filters. */
    fun rasterizeMask(guide: VectorGuideObject, width: Int, height: Int): ByteArray {
        val polygons = flattenPolygons(guide, stepPx = 2f)
        val mask = ByteArray(width * height)
        if (polygons.isEmpty) return mask
        val bounds = guide.bounds()
        val x0 = bounds.left.toInt().coerceIn(0, width - 1)
        val y0 = bounds.top.toInt().coerceIn(0, height - 1)
        val x1 = ceil(bounds.right).toInt().coerceIn(0, width - 1)
        val y1 = ceil(bounds.bottom).toInt().coerceIn(0, height - 1)
        polygons.rasterizeTo(mask, width, x0, y0, x1, y1)
        return mask
    }

    /** Applies the guide onto the engine's active raster layer as a single undoable step. */
    fun applyToActiveLayer(engine: EsenhoEngine, guide: VectorGuideObject): Boolean {
        engine.layers.firstOrNull { it.id == engine.activeLayerIndex } ?: return false
        return when (guide.applyMode) {
            VectorGuideApplyMode.STROKE -> {
                val polylines = guide.samplePaintContours()
                strokePolylines(engine, polylines, width = guide.stroke?.settings?.dynamics?.takeIf { !guide.closed && it.shapesWidth },
                    localWidth = guide.widthProfile)
            }
            VectorGuideApplyMode.ERASER_STROKE -> {
                val polylines = guide.sampleContours(2f).map { pts ->
                    pts.map { StrokePoint(it.first, it.second, it.third) }
                }
                strokePolylines(engine, polylines, forceBrushType = 0, forceEraser = true)
            }
            VectorGuideApplyMode.SMUDGE_STROKE -> {
                val polylines = guide.sampleContours(2f).map { pts ->
                    pts.map { StrokePoint(it.first, it.second, it.third) }
                }
                strokePolylines(engine, polylines, forceBrushType = 1, forceEraser = false)
            }
            VectorGuideApplyMode.BRUSH_FILL -> {
                val polylines = generateFillPolylines(guide)
                strokePolylines(engine, polylines)
            }
            VectorGuideApplyMode.SOLID_FILL -> {
                applySolidFill(engine, guide)
            }
            VectorGuideApplyMode.LENS_FILTER -> {
                applyLensFilter(engine, guide)
            }
        }
    }

    private fun strokePolylines(
        engine: EsenhoEngine,
        polylines: List<List<StrokePoint>>,
        forceBrushType: Int? = null,
        forceEraser: Boolean? = null,
        width: GuideDynamics? = null,
        localWidth: GuideWidthProfile? = null,
    ): Boolean {
        if (polylines.isEmpty()) return false
        val brushType = forceBrushType ?: when (engine.currentTool) {
            ToolMode.SMUDGE -> 1
            ToolMode.BLEND -> 2
            else -> 0
        }
        val eraser = if (forceEraser != null) {
            if (forceEraser) 1 else 0
        } else {
            if (engine.currentTool == ToolMode.ERASER) 1 else 0
        }
        engine.pushUndoSnapshot()
        EsenhoNativeBridge.nativeBeginLayerUpdate()
        EsenhoNativeBridge.nativeBrushSetType(brushType)
        val metrics = GuideMetrics(polylines)
        try {
            for (polyIdx in polylines.indices) {
                val poly = polylines[polyIdx]
                if (poly.isEmpty()) continue
                val path = metrics.path(polyIdx)
                fun pushMetrics(idx: Int) = path.at(idx, engine::setGuideCurveMetrics)
                fun scale(idx: Int): Float? {
                    if ((width == null && localWidth == null) || polyIdx != 0) return null
                    val t = path.lengths[idx] / path.lengths.last().coerceAtLeast(.001f)
                    return (width?.widthAt(t) ?: 1f) * (localWidth?.at(t) ?: 1f)
                }
                val first = poly.first()
                pushMetrics(0)
                engine.beginCurveStroke(first.x, first.y, first.pressure)
                engine.emitGuideCurveStroke(
                    0, first.x, first.y, first.x, first.y, eraser,
                    (first.pressure * 1000).roundToInt().coerceIn(1, 1000),
                    widthScale = scale(0),
                    uniformWidth = width?.profile == GuideProfile.UNIFORM,
                )
                var prev = first
                for (i in 1 until poly.size) {
                    val cur = poly[i]
                    pushMetrics(i)
                    engine.eventCurveStroke(cur.x, cur.y, cur.pressure)
                    engine.emitGuideCurveStroke(
                        1, cur.x, cur.y, prev.x, prev.y, eraser,
                        (cur.pressure * 1000).roundToInt().coerceIn(1, 1000),
                        widthScale = scale(i),
                        uniformWidth = width?.profile == GuideProfile.UNIFORM,
                    )
                    prev = cur
                }
                val last = poly.last()
                pushMetrics(poly.lastIndex)
                engine.emitGuideCurveStroke(
                    2, last.x, last.y, last.x, last.y, eraser,
                    (last.pressure * 1000).roundToInt().coerceIn(1, 1000),
                    widthScale = scale(poly.lastIndex),
                    uniformWidth = width?.profile == GuideProfile.UNIFORM,
                )
                engine.endCurveStroke()
            }
        } finally {
            engine.clearGuideCurveMetrics()
            engine.endCurveStroke()
            if (width != null || localWidth != null) EsenhoNativeBridge.nativeBrushSetSize(engine.brushSize)
            if (width?.profile == GuideProfile.UNIFORM) EsenhoNativeBridge.nativeBrushSetParam(39, engine.getPresetParam(39))
            EsenhoNativeBridge.nativeEndLayerUpdate()
            val restoreType = when (engine.currentTool) {
                ToolMode.SMUDGE -> 1
                ToolMode.BLEND -> 2
                else -> 0
            }
            EsenhoNativeBridge.nativeBrushSetType(restoreType)
        }
        engine.captureCurrentFrame()
        engine.updateSelectionInfo()
        engine.rasterBitmap()
        return true
    }

    private fun applySolidFill(engine: EsenhoEngine, guide: VectorGuideObject): Boolean {
        if (guide.nodes.size < 3 && guide.subPaths.isEmpty()) return false
        val layer = engine.layers.firstOrNull { it.id == engine.activeLayerIndex } ?: return false
        val w = engine.width
        val h = engine.height

        var userSelMask: ByteArray? = null
        var selX = 0; var selY = 0; var selW = 0; var selH = 0
        if (engine.selectionActive) {
            val info = IntArray(6)
            if (EsenhoNativeBridge.nativeSelectGetInfo(info) && info[3] > 0 && info[4] > 0) {
                selX = info[1]; selY = info[2]; selW = info[3]; selH = info[4]
                userSelMask = ByteArray(selW * selH)
                if (!EsenhoNativeBridge.nativeSelectGetMask(userSelMask)) userSelMask = null
            }
        }

        val beforeBmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        val afterBmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        try {
            if (!EsenhoNativeBridge.nativeLayerGetBitmap(layer.id, beforeBmp)) return false
            afterBmp.eraseColor(0)
            val canvas = android.graphics.Canvas(afterBmp)
            canvas.drawBitmap(beforeBmp, 0f, 0f, null)
            val fillPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                style = android.graphics.Paint.Style.FILL
                color = engine.currentColor
            }
            canvas.drawPath(guide.toPath(), fillPaint)

            if (userSelMask != null || layer.alphaLock) {
                val b = guide.bounds()
                val bx0 = (floor(b.left).toInt() - 2).coerceIn(0, w)
                val by0 = (floor(b.top).toInt() - 2).coerceIn(0, h)
                val bx1 = (ceil(b.right).toInt() + 2).coerceIn(0, w)
                val by1 = (ceil(b.bottom).toInt() + 2).coerceIn(0, h)
                val bw = bx1 - bx0
                val bh = by1 - by0
                if (bw > 0 && bh > 0) {
                    val beforePx = IntArray(bw * bh)
                    val afterPx = IntArray(bw * bh)
                    beforeBmp.getPixels(beforePx, 0, bw, bx0, by0, bw, bh)
                    afterBmp.getPixels(afterPx, 0, bw, bx0, by0, bw, bh)
                    for (ry in 0 until bh) {
                        val y = by0 + ry
                        val row = ry * bw
                        for (rx in 0 until bw) {
                            val x = bx0 + rx
                            val idx = row + rx
                            if (userSelMask != null) {
                                val insideSel = x in selX until (selX + selW) &&
                                    y in selY until (selY + selH) &&
                                    userSelMask[(y - selY) * selW + (x - selX)].toInt() != 0
                                if (!insideSel) {
                                    afterPx[idx] = beforePx[idx]
                                    continue
                                }
                            }
                            if (layer.alphaLock) {
                                afterPx[idx] = (beforePx[idx] and 0xFF000000.toInt()) or (afterPx[idx] and 0x00FFFFFF)
                            }
                        }
                    }
                    afterBmp.setPixels(afterPx, 0, bw, bx0, by0, bw, bh)
                }
            }

            engine.pushUndoSnapshot()
            EsenhoNativeBridge.nativeLayerClear(layer.id)
            EsenhoNativeBridge.nativeLayerDrawBitmap(layer.id, afterBmp, 0, 0, w, h)
            engine.captureCurrentFrame()
            engine.rasterBitmap()
            return true
        } finally {
            beforeBmp.recycle()
            afterBmp.recycle()
        }
    }

    private fun applyLensFilter(engine: EsenhoEngine, guide: VectorGuideObject): Boolean {
        if (guide.nodes.size < 3 && guide.subPaths.isEmpty()) return false
        val layer = engine.layers.firstOrNull { it.id == engine.activeLayerIndex } ?: return false
        val w = engine.width
        val h = engine.height
        val mask = rasterizeMask(guide, w, h)
        val filter = engine.filterCatalog.firstOrNull { it.id == guide.lensConfig.filterId }
            ?: engine.filterCatalog.firstOrNull()
            ?: return false

        // Optional user selection mask to intersect with
        var userSelMask: ByteArray? = null
        var selX = 0; var selY = 0; var selW = 0; var selH = 0
        if (engine.selectionActive) {
            val info = IntArray(6)
            if (EsenhoNativeBridge.nativeSelectGetInfo(info) && info[3] > 0 && info[4] > 0) {
                selX = info[1]; selY = info[2]; selW = info[3]; selH = info[4]
                userSelMask = ByteArray(selW * selH)
                if (!EsenhoNativeBridge.nativeSelectGetMask(userSelMask)) userSelMask = null
            }
        }

        val beforeBmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        val afterBmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        try {
            if (!EsenhoNativeBridge.nativeLayerGetBitmap(layer.id, beforeBmp)) return false
            // applyFilter pushes 1 Undo snapshot and writes filtered pixels to the active layer
            if (!engine.applyFilter(filter, guide.lensConfig.param1, guide.lensConfig.param2)) return false
            if (!EsenhoNativeBridge.nativeLayerGetBitmap(layer.id, afterBmp)) return false

            val beforePx = IntArray(w * h)
            val afterPx = IntArray(w * h)
            beforeBmp.getPixels(beforePx, 0, w, 0, 0, w, h)
            afterBmp.getPixels(afterPx, 0, w, 0, 0, w, h)

            for (y in 0 until h) {
                val row = y * w
                for (x in 0 until w) {
                    val idx = row + x
                    var inside = mask[idx].toInt() != 0
                    if (inside && userSelMask != null) {
                        inside = x in selX until (selX + selW) &&
                            y in selY until (selY + selH) &&
                            userSelMask[(y - selY) * selW + (x - selX)].toInt() != 0
                    }
                    if (!inside) {
                        afterPx[idx] = beforePx[idx]
                    } else if (layer.alphaLock) {
                        afterPx[idx] = (beforePx[idx] and 0xFF000000.toInt()) or (afterPx[idx] and 0x00FFFFFF)
                    }
                }
            }
            afterBmp.setPixels(afterPx, 0, w, 0, 0, w, h)
            EsenhoNativeBridge.nativeLayerClear(layer.id)
            EsenhoNativeBridge.nativeLayerDrawBitmap(layer.id, afterBmp, 0, 0, w, h)
            engine.captureCurrentFrame()
            engine.rasterBitmap()
            return true
        } finally {
            beforeBmp.recycle()
            afterBmp.recycle()
        }
    }
}
