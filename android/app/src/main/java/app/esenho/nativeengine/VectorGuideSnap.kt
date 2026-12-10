package app.esenho.nativeengine

import android.graphics.RectF
import java.util.UUID
import kotlin.math.*
import org.json.JSONArray
import org.json.JSONObject

enum class CanvasGridType(val label: String) {
    SQUARE("Quadrado"),
    ISOMETRIC("Isométrico"),
}

enum class RulerGuideAxis {
    HORIZONTAL,
    VERTICAL,
}

data class RulerGuide(
    val id: String = UUID.randomUUID().toString(),
    val axis: RulerGuideAxis,
    var position: Float,
    var locked: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("axis", axis.name)
        .put("position", position.toDouble())
        .put("locked", locked)

    companion object {
        fun fromJson(json: JSONObject): RulerGuide {
            val axis = runCatching { RulerGuideAxis.valueOf(json.optString("axis", "HORIZONTAL")) }
                .getOrDefault(RulerGuideAxis.HORIZONTAL)
            return RulerGuide(
                id = json.optString("id").ifEmpty { UUID.randomUUID().toString() },
                axis = axis,
                position = json.optDouble("position", 0.0).toFloat(),
                locked = json.optBoolean("locked", false),
            )
        }
    }
}

enum class SnapKind {
    GRID,
    RULER_GUIDE,
    CANVAS_BOUNDS,
    SMART_GUIDE,
}

data class SnapGuideLine(
    val axis: RulerGuideAxis,
    val position: Float,
    val kind: SnapKind,
)

data class GuideSnapConfig(
    var showGrid: Boolean = false,
    var gridType: CanvasGridType = CanvasGridType.SQUARE,
    var gridStep: Float = 32f,
    var gridSubdivisions: Int = 2,
    var showRulers: Boolean = false,
    var snapEnabled: Boolean = true,
    var snapToGrid: Boolean = false,
    var snapToRulerGuides: Boolean = true,
    var snapToCanvasBounds: Boolean = true,
    var snapToSmartGuides: Boolean = true,
    var snapAngle: Boolean = false,
    var snapAngleStepDeg: Float = 15f,
    var snapToleranceDp: Float = 10f,
) {
    fun anyPointSnapActive(): Boolean =
        snapEnabled && (snapToGrid || snapToRulerGuides || snapToCanvasBounds || snapToSmartGuides)

    fun toJson(): JSONObject = JSONObject()
        .put("showGrid", showGrid)
        .put("gridType", gridType.name)
        .put("gridStep", gridStep.toDouble())
        .put("gridSubdivisions", gridSubdivisions)
        .put("showRulers", showRulers)
        .put("snapEnabled", snapEnabled)
        .put("snapToGrid", snapToGrid)
        .put("snapToRulerGuides", snapToRulerGuides)
        .put("snapToCanvasBounds", snapToCanvasBounds)
        .put("snapToSmartGuides", snapToSmartGuides)
        .put("snapAngle", snapAngle)
        .put("snapAngleStepDeg", snapAngleStepDeg.toDouble())
        .put("snapToleranceDp", snapToleranceDp.toDouble())

    fun applyFromJson(json: JSONObject?) {
        if (json == null) return
        showGrid = json.optBoolean("showGrid", showGrid)
        gridType = runCatching { CanvasGridType.valueOf(json.optString("gridType", gridType.name)) }
            .getOrDefault(gridType)
        gridStep = json.optDouble("gridStep", gridStep.toDouble()).toFloat().coerceIn(4f, 512f)
        gridSubdivisions = json.optInt("gridSubdivisions", gridSubdivisions).coerceIn(1, 8)
        showRulers = json.optBoolean("showRulers", showRulers)
        snapEnabled = json.optBoolean("snapEnabled", snapEnabled)
        snapToGrid = json.optBoolean("snapToGrid", snapToGrid)
        snapToRulerGuides = json.optBoolean("snapToRulerGuides", snapToRulerGuides)
        snapToCanvasBounds = json.optBoolean("snapToCanvasBounds", snapToCanvasBounds)
        snapToSmartGuides = json.optBoolean("snapToSmartGuides", snapToSmartGuides)
        snapAngle = json.optBoolean("snapAngle", snapAngle)
        snapAngleStepDeg = json.optDouble("snapAngleStepDeg", snapAngleStepDeg.toDouble()).toFloat().coerceIn(5f, 90f)
        snapToleranceDp = json.optDouble("snapToleranceDp", snapToleranceDp.toDouble()).toFloat().coerceIn(2f, 32f)
    }

    fun reset() {
        showGrid = false
        gridType = CanvasGridType.SQUARE
        gridStep = 32f
        gridSubdivisions = 2
        showRulers = false
        snapEnabled = true
        snapToGrid = false
        snapToRulerGuides = true
        snapToCanvasBounds = true
        snapToSmartGuides = true
        snapAngle = false
        snapAngleStepDeg = 15f
        snapToleranceDp = 10f
    }
}

data class SnapResult(
    val x: Float,
    val y: Float,
    val lines: List<SnapGuideLine>,
)

object VectorGuideSnapSolver {
    private const val ISO_COS30 = 0.8660254f

    fun snapAngle(angleDeg: Float, stepDeg: Float): Float {
        if (stepDeg <= 0f) return angleDeg
        return (angleDeg / stepDeg).roundToInt() * stepDeg
    }

    fun snapPoint(
        x: Float,
        y: Float,
        engine: EsenhoEngine,
        viewScale: Float,
        excludeGuideId: String? = null,
        originX: Float? = null,
        originY: Float? = null,
    ): SnapResult {
        val cfg = engine.guideSnapConfig
        var curX = x
        var curY = y

        if (cfg.snapEnabled && cfg.snapAngle && originX != null && originY != null) {
            val dx = curX - originX
            val dy = curY - originY
            val dist = hypot(dx, dy)
            if (dist > 0.5f) {
                val rawDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                val snappedDeg = snapAngle(rawDeg, cfg.snapAngleStepDeg)
                val rad = Math.toRadians(snappedDeg.toDouble())
                curX = originX + (cos(rad) * dist).toFloat()
                curY = originY + (sin(rad) * dist).toFloat()
            }
        }

        if (!cfg.anyPointSnapActive()) {
            return SnapResult(curX, curY, emptyList())
        }

        val tol = (cfg.snapToleranceDp * HandleMetrics.density) / viewScale.coerceAtLeast(0.1f)
        var bestDx = Float.POSITIVE_INFINITY
        var bestX = curX
        var bestXKind: SnapKind? = null

        var bestDy = Float.POSITIVE_INFINITY
        var bestY = curY
        var bestYKind: SnapKind? = null

        fun considerX(target: Float, kind: SnapKind, bias: Float = 0f) {
            val d = abs(curX - target)
            if (d <= tol && (d + bias) < bestDx) {
                bestDx = d + bias
                bestX = target
                bestXKind = kind
            }
        }

        fun considerY(target: Float, kind: SnapKind, bias: Float = 0f) {
            val d = abs(curY - target)
            if (d <= tol && (d + bias) < bestDy) {
                bestDy = d + bias
                bestY = target
                bestYKind = kind
            }
        }

        if (cfg.snapToRulerGuides) {
            for (rg in engine.rulerGuides) {
                if (rg.axis == RulerGuideAxis.VERTICAL) {
                    considerX(rg.position, SnapKind.RULER_GUIDE, bias = -0.2f)
                } else {
                    considerY(rg.position, SnapKind.RULER_GUIDE, bias = -0.2f)
                }
            }
        }

        if (cfg.snapToCanvasBounds) {
            val w = engine.width.toFloat()
            val h = engine.height.toFloat()
            considerX(0f, SnapKind.CANVAS_BOUNDS)
            considerX(w * 0.5f, SnapKind.CANVAS_BOUNDS)
            considerX(w, SnapKind.CANVAS_BOUNDS)
            considerY(0f, SnapKind.CANVAS_BOUNDS)
            considerY(h * 0.5f, SnapKind.CANVAS_BOUNDS)
            considerY(h, SnapKind.CANVAS_BOUNDS)
        }

        if (cfg.snapToSmartGuides) {
            for (g in engine.vectorGuides) {
                if (g.id == excludeGuideId || !engine.isVectorGuideVisible(g.id)) continue
                val b = g.bounds()
                if (!b.isEmpty) {
                    considerX(b.left, SnapKind.SMART_GUIDE)
                    considerX(b.centerX(), SnapKind.SMART_GUIDE)
                    considerX(b.right, SnapKind.SMART_GUIDE)
                    considerY(b.top, SnapKind.SMART_GUIDE)
                    considerY(b.centerY(), SnapKind.SMART_GUIDE)
                    considerY(b.bottom, SnapKind.SMART_GUIDE)
                }
                val nodes = g.allNodes()
                if (nodes.size <= 64) {
                    for (n in nodes) {
                        considerX(n.x, SnapKind.SMART_GUIDE, bias = 0.05f)
                        considerY(n.y, SnapKind.SMART_GUIDE, bias = 0.05f)
                    }
                }
            }
        }

        if (cfg.snapToGrid && cfg.gridStep >= 4f) {
            val step = cfg.gridStep / cfg.gridSubdivisions.coerceIn(1, 8)
            if (cfg.gridType == CanvasGridType.SQUARE) {
                considerX((curX / step).roundToInt() * step, SnapKind.GRID, bias = 0.15f)
                considerY((curY / step).roundToInt() * step, SnapKind.GRID, bias = 0.15f)
            } else {
                // Isometric lattice: x step = step * cos(30°), y step = step * 0.5
                val ixStep = step * ISO_COS30
                val col = (curX / ixStep).roundToInt()
                val snappedIsoX = col * ixStep
                val yOffset = if ((col and 1) != 0) step * 0.5f else 0f
                val snappedIsoY = ((curY - yOffset) / step).roundToInt() * step + yOffset
                considerX(snappedIsoX, SnapKind.GRID, bias = 0.15f)
                considerY(snappedIsoY, SnapKind.GRID, bias = 0.15f)
            }
        }

        val lines = mutableListOf<SnapGuideLine>()
        bestXKind?.let { lines += SnapGuideLine(RulerGuideAxis.VERTICAL, bestX, it) }
        bestYKind?.let { lines += SnapGuideLine(RulerGuideAxis.HORIZONTAL, bestY, it) }
        return SnapResult(bestX, bestY, lines)
    }

    fun snapBoundsDelta(
        bounds: RectF,
        dx: Float,
        dy: Float,
        engine: EsenhoEngine,
        viewScale: Float,
        excludeGuideIds: Set<String> = emptySet(),
    ): SnapResult {
        val cfg = engine.guideSnapConfig
        if (!cfg.anyPointSnapActive() || bounds.isEmpty) {
            return SnapResult(dx, dy, emptyList())
        }

        val tol = (cfg.snapToleranceDp * HandleMetrics.density) / viewScale.coerceAtLeast(0.1f)
        val candLeft = bounds.left + dx
        val candCenterX = bounds.centerX() + dx
        val candRight = bounds.right + dx
        val candTop = bounds.top + dy
        val candCenterY = bounds.centerY() + dy
        val candBottom = bounds.bottom + dy

        var bestScoreX = Float.POSITIVE_INFINITY
        var adjustDx = 0f
        var snapPosX: Float? = null
        var snapKindX: SnapKind? = null

        var bestScoreY = Float.POSITIVE_INFINITY
        var adjustDy = 0f
        var snapPosY: Float? = null
        var snapKindY: SnapKind? = null

        fun testX(target: Float, kind: SnapKind, bias: Float = 0f) {
            val refs = floatArrayOf(candLeft, candCenterX, candRight)
            for (r in refs) {
                val delta = target - r
                val dist = abs(delta)
                if (dist <= tol && (dist + bias) < bestScoreX) {
                    bestScoreX = dist + bias
                    adjustDx = delta
                    snapPosX = target
                    snapKindX = kind
                }
            }
        }

        fun testY(target: Float, kind: SnapKind, bias: Float = 0f) {
            val refs = floatArrayOf(candTop, candCenterY, candBottom)
            for (r in refs) {
                val delta = target - r
                val dist = abs(delta)
                if (dist <= tol && (dist + bias) < bestScoreY) {
                    bestScoreY = dist + bias
                    adjustDy = delta
                    snapPosY = target
                    snapKindY = kind
                }
            }
        }

        if (cfg.snapToRulerGuides) {
            for (rg in engine.rulerGuides) {
                if (rg.axis == RulerGuideAxis.VERTICAL) testX(rg.position, SnapKind.RULER_GUIDE, bias = -0.2f)
                else testY(rg.position, SnapKind.RULER_GUIDE, bias = -0.2f)
            }
        }

        if (cfg.snapToCanvasBounds) {
            val w = engine.width.toFloat()
            val h = engine.height.toFloat()
            testX(0f, SnapKind.CANVAS_BOUNDS)
            testX(w * 0.5f, SnapKind.CANVAS_BOUNDS)
            testX(w, SnapKind.CANVAS_BOUNDS)
            testY(0f, SnapKind.CANVAS_BOUNDS)
            testY(h * 0.5f, SnapKind.CANVAS_BOUNDS)
            testY(h, SnapKind.CANVAS_BOUNDS)
        }

        if (cfg.snapToSmartGuides) {
            for (g in engine.vectorGuides) {
                if (g.id in excludeGuideIds || !engine.isVectorGuideVisible(g.id)) continue
                val b = g.bounds()
                if (b.isEmpty) continue
                testX(b.left, SnapKind.SMART_GUIDE)
                testX(b.centerX(), SnapKind.SMART_GUIDE)
                testX(b.right, SnapKind.SMART_GUIDE)
                testY(b.top, SnapKind.SMART_GUIDE)
                testY(b.centerY(), SnapKind.SMART_GUIDE)
                testY(b.bottom, SnapKind.SMART_GUIDE)
            }
        }

        if (cfg.snapToGrid && cfg.gridStep >= 4f) {
            val step = cfg.gridStep / cfg.gridSubdivisions.coerceIn(1, 8)
            val gx = (candLeft / step).roundToInt() * step
            val gy = (candTop / step).roundToInt() * step
            val dxGrid = gx - candLeft
            val dyGrid = gy - candTop
            if (abs(dxGrid) <= tol && (abs(dxGrid) + 0.15f) < bestScoreX) {
                bestScoreX = abs(dxGrid) + 0.15f
                adjustDx = dxGrid
                snapPosX = gx
                snapKindX = SnapKind.GRID
            }
            if (abs(dyGrid) <= tol && (abs(dyGrid) + 0.15f) < bestScoreY) {
                bestScoreY = abs(dyGrid) + 0.15f
                adjustDy = dyGrid
                snapPosY = gy
                snapKindY = SnapKind.GRID
            }
        }

        val lines = mutableListOf<SnapGuideLine>()
        if (snapPosX != null && snapKindX != null) {
            lines += SnapGuideLine(RulerGuideAxis.VERTICAL, snapPosX!!, snapKindX!!)
        }
        if (snapPosY != null && snapKindY != null) {
            lines += SnapGuideLine(RulerGuideAxis.HORIZONTAL, snapPosY!!, snapKindY!!)
        }
        return SnapResult(dx + adjustDx, dy + adjustDy, lines)
    }
}
