package app.esenho.nativeengine

import android.graphics.Path
import kotlin.math.*

internal data class GuidePreviewRibbonKey(
    val geometryVersion: Long,
    val style: GuideAppearance?,
    val stroke: GuideStroke?,
    val widthProfile: GuideWidthProfile?,
    val closed: Boolean,
    val docWidth: Int,
    val docHeight: Int,
)

internal class GuidePreviewRibbon(
    val path: Path,
    val lines: List<List<VectorGuideApplicator.StrokePoint>>,
    val halfWidths: List<FloatArray>,
    val maxHalfWidth: Float,
)

private fun appendArcPoints(path: Path, cx: Float, cy: Float, r: Float, startAngle: Float, sweep: Float, steps: Int = 6) {
    for (s in 1..steps) {
        val a = startAngle + sweep * (s.toFloat() / steps)
        path.lineTo(cx + cos(a) * r, cy + sin(a) * r)
    }
}

private fun appendCirclePoly(path: Path, cx: Float, cy: Float, r: Float, steps: Int = 12) {
    val radius = r.coerceAtLeast(0.5f)
    path.moveTo(cx + radius, cy)
    appendArcPoints(path, cx, cy, radius, 0f, (2.0 * PI).toFloat(), steps)
    path.close()
}

/** Builds a cached variable-width ribbon Path for lightweight Canvas preview & picking, or null if constant width. */
internal fun VectorGuideObject.previewRibbon(docWidth: Int, docHeight: Int, styleOverride: GuideAppearance? = null): GuidePreviewRibbon? {
    val style = styleOverride ?: appearance ?: return null
    if (!style.hasBrush || applyMode != VectorGuideApplyMode.STROKE) return null
    val key = GuidePreviewRibbonKey(geometryVersion, style, stroke, widthProfile, closed, docWidth, docHeight)
    if (cachedPreviewRibbonKey == key) return cachedPreviewRibbon

    val widthDyn = stroke?.settings?.dynamics?.takeIf { !closed && it.shapesWidth }
    val uniform = widthDyn?.profile == GuideProfile.UNIFORM
    val hasSizeCurve = style.curves.any { it.first.enabled && it.first.target.id == 1 }
    val pressureScalesSize = !uniform && (style.params.getOrNull(39) ?: 0) != 0
    val widthTapers = widthDyn != null && (
        (widthDyn.startLength > 0f && widthDyn.startAmount > 0f) ||
        (widthDyn.endLength > 0f && widthDyn.endAmount > 0f) ||
        (widthDyn.profile != GuideProfile.UNIFORM && widthDyn.profile != GuideProfile.NATURAL)
    )
    val hasWidthAdjust = widthTapers || widthProfile != null
    val lines = samplePaintContours()
        .filter { it.isNotEmpty() }
        .map { if (style.reversed) it.asReversed() else it }
    if (lines.isEmpty()) {
        cachedPreviewRibbonKey = key
        cachedPreviewRibbon = null
        return null
    }
    var varies = hasWidthAdjust || hasSizeCurve
    if (!varies && pressureScalesSize) {
        val p0 = lines.first().first().pressure
        outer@ for (line in lines) {
            for (pt in line) {
                if (abs(pt.pressure - p0) > 0.005f) {
                    varies = true
                    break@outer
                }
            }
        }
    }
    if (!varies) {
        cachedPreviewRibbonKey = key
        cachedPreviewRibbon = null
        return null
    }

    val inputs = BrushCurveInputs().apply { setCanvasAndColor(docWidth.toFloat(), docHeight.toFloat(), style.color) }
    val metrics = GuideMetrics(lines)
    val baseSize = (style.params.getOrNull(1) ?: 14).coerceIn(1, 100).toFloat()
    val halfWidthsList = ArrayList<FloatArray>(lines.size)
    var maxHalf = 0.5f

    var low = style.pressureMin
    var high = style.pressureMax
    var pressureCurve = style.pressureCurve
    var pressureExp = if (pressureCurve == "linear" || pressureCurve == "soft" || pressureCurve == "hard" ||
        pressureCurve == "s-curve" || pressureCurve == "sigmoid") 1f else parsePressureExponent(pressureCurve)
    var pFlag = (style.params.getOrNull(39) ?: 0) != 0
    if (style.curves.any { it.first.enabled && it.first.target.id == 1 } && style.curves.none { it.first.enabled && it.first.target.id == 39 }) {
        pFlag = false
    }
    if (uniform) pFlag = false

    for (lineIndex in lines.indices) {
        val line = lines[lineIndex]
        val pathMetrics = metrics.path(lineIndex)
        val totalLen = pathMetrics.lengths.last().coerceAtLeast(0.001f)
        val hw = FloatArray(line.size)
        for (i in line.indices) {
            val pt = line[i]
            var size = baseSize
            if (style.curves.isNotEmpty()) {
                pathMetrics.at(i, inputs::setGuideMetrics)
                if (i == 0) inputs.begin(pt.x, pt.y, pt.pressure, 0f, 0f, 0.0)
                else inputs.event(pt.x, pt.y, pt.pressure, 0f, 0f, pathMetrics.lengths[i] / 240.0)
                inputs.dab(pt.x, pt.y)
                for ((binding, curve) in style.curves) {
                    if (!binding.enabled) continue
                    val target = binding.target
                    val id = target.id
                    val base = when (id) {
                        -2001 -> style.pressureMin
                        -2002 -> style.pressureMax
                        in 10000..Int.MAX_VALUE -> style.pluginParams.getOrNull(id - 10000)?.second ?: 0
                        else -> style.params.getOrNull(id) ?: 0
                    }
                    val value = binding.evaluate(inputs, curve, base.toFloat())
                    when (id) {
                        -2001 -> low = value.roundToInt()
                        -2002 -> high = value.roundToInt()
                        -2003 -> {
                            val nextCurve = target.options.getOrNull(value.roundToInt()) ?: style.pressureCurve
                            if (nextCurve != pressureCurve) {
                                pressureCurve = nextCurve
                                pressureExp = if (nextCurve == "linear" || nextCurve == "soft" || nextCurve == "hard" ||
                                    nextCurve == "s-curve" || nextCurve == "sigmoid") 1f else parsePressureExponent(nextCurve)
                            }
                        }
                        1 -> size = value.coerceIn(1f, 100f)
                        39 -> if (!uniform) pFlag = value.roundToInt() != 0
                    }
                }
            }
            if (lineIndex == 0 && hasWidthAdjust) {
                val t = pathMetrics.lengths[i] / totalLen
                val local = widthProfile?.at(if (style.reversed) 1f - t else t) ?: 1f
                size *= (widthDyn?.widthAt(t) ?: 1f) * local
            }
            if (pFlag) {
                val mp = mappedPressure(pt.pressure, low, high, pressureCurve, pressureExp) / 1000f
                size *= mp.coerceIn(0.05f, 1f)
            }
            val r = (size * 0.5f).coerceAtLeast(0.25f)
            hw[i] = r
            if (r > maxHalf) maxHalf = r
        }
        halfWidthsList.add(hw)
    }

    val ribbonPath = Path()
    ribbonPath.fillType = Path.FillType.WINDING
    for (lineIndex in lines.indices) {
        val pts = lines[lineIndex]
        val hw = halfWidthsList[lineIndex]
        if (pts.size == 1) {
            appendCirclePoly(ribbonPath, pts[0].x, pts[0].y, hw[0])
            continue
        }
        val n = pts.size
        val nx = FloatArray(n)
        val ny = FloatArray(n)
        var lastNx = 0f
        var lastNy = -1f
        for (i in 0 until n) {
            val prev = if (i > 0) pts[i - 1] else pts[i]
            val next = if (i < n - 1) pts[i + 1] else pts[i]
            val dx = next.x - prev.x
            val dy = next.y - prev.y
            val len = hypot(dx, dy)
            if (len > 0.0001f) {
                lastNx = -dy / len
                lastNy = dx / len
            }
            nx[i] = lastNx
            ny[i] = lastNy
        }
        ribbonPath.moveTo(pts[0].x + nx[0] * hw[0], pts[0].y + ny[0] * hw[0])
        for (i in 1 until n) {
            ribbonPath.lineTo(pts[i].x + nx[i] * hw[i], pts[i].y + ny[i] * hw[i])
        }
        val endAngle = atan2(ny[n - 1], nx[n - 1])
        appendArcPoints(ribbonPath, pts[n - 1].x, pts[n - 1].y, hw[n - 1], endAngle, -PI.toFloat(), 6)
        for (i in n - 1 downTo 0) {
            ribbonPath.lineTo(pts[i].x - nx[i] * hw[i], pts[i].y - ny[i] * hw[i])
        }
        val startAngle = atan2(-ny[0], -nx[0])
        appendArcPoints(ribbonPath, pts[0].x, pts[0].y, hw[0], startAngle, -PI.toFloat(), 6)
        ribbonPath.close()
    }

    return GuidePreviewRibbon(ribbonPath, lines, halfWidthsList, maxHalf).also {
        cachedPreviewRibbonKey = key
        cachedPreviewRibbon = it
    }
}

/** Builds a cached single Path for all 18 hatch/fill patterns, including single-point dots. */
internal fun VectorGuideObject.previewFillPath(): Path {
    val existing = cachedFillPreviewPath
    if (existing != null && cachedFillPreviewVersion == geometryVersion &&
        cachedFillPreviewConfig == fillConfig && cachedFillPreviewEvenOdd == evenOdd) return existing
    val path = Path()
    val lines = previewFillLines()
    for (i in lines.indices) {
        val poly = lines[i]
        if (poly.isEmpty()) continue
        if (poly.size == 1) {
            val p = poly[0]
            path.moveTo(p.x, p.y)
            path.lineTo(p.x + 0.01f, p.y)
            continue
        }
        path.moveTo(poly[0].x, poly[0].y)
        for (j in 1 until poly.size) {
            path.lineTo(poly[j].x, poly[j].y)
        }
    }
    cachedFillPreviewPath = path
    cachedFillPreviewVersion = geometryVersion
    cachedFillPreviewConfig = fillConfig
    cachedFillPreviewEvenOdd = evenOdd
    return path
}

internal fun GuidePreviewRibbon.hitsPoint(x: Float, y: Float, margin: Float): Boolean {
    for (li in lines.indices) {
        val poly = lines[li]
        val hw = halfWidths[li]
        if (poly.size == 1) {
            if (hypot(poly[0].x - x, poly[0].y - y) <= max(margin, hw[0])) return true
            continue
        }
        for (i in 1 until poly.size) {
            val a = poly[i - 1]
            val b = poly[i]
            val dx = b.x - a.x
            val dy = b.y - a.y
            val t = (((x - a.x) * dx + (y - a.y) * dy) / (dx * dx + dy * dy).coerceAtLeast(0.000001f)).coerceIn(0f, 1f)
            val r = hw[i - 1] + (hw[i] - hw[i - 1]) * t
            if (hypot(a.x + dx * t - x, a.y + dy * t - y) <= max(margin, r)) return true
        }
    }
    return false
}
