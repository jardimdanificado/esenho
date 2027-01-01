package app.esenho.nativeengine

import android.graphics.RectF
import java.util.UUID
import kotlin.math.*
import org.json.JSONObject

enum class CanvasGridType(val label: String) {
    SQUARE("Quadrado"),
    ISOMETRIC("Isométrico"),
}

enum class RulerTrajectoryAxis {
    HORIZONTAL,
    VERTICAL,
}

data class RulerTrajectory(
    val id: String = UUID.randomUUID().toString(),
    val axis: RulerTrajectoryAxis,
    var position: Float,
    var locked: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("axis", axis.name)
        .put("position", position.toDouble())
        .put("locked", locked)

    companion object {
        fun fromJson(json: JSONObject): RulerTrajectory {
            val axis = runCatching { RulerTrajectoryAxis.valueOf(json.optString("axis", "HORIZONTAL")) }
                .getOrDefault(RulerTrajectoryAxis.HORIZONTAL)
            return RulerTrajectory(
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
    RULER_TRAJECTORY,
    CANVAS_BOUNDS,
    SMART_TRAJECTORY,
}

data class SnapTrajectoryLine(
    val axis: RulerTrajectoryAxis,
    val position: Float,
    val kind: SnapKind,
)

data class TrajectorySnapConfig(
    var showGrid: Boolean = false,
    var gridType: CanvasGridType = CanvasGridType.SQUARE,
    var gridStep: Float = 32f,
    var gridSubdivisions: Int = 2,
    var showRulers: Boolean = false,
    var snapEnabled: Boolean = false,
    var snapToGrid: Boolean = false,
    var snapToRulerTrajectories: Boolean = true,
    var snapToCanvasBounds: Boolean = true,
    var snapToSmartTrajectories: Boolean = true,
    var snapAngle: Boolean = false,
    var snapAngleStepDeg: Float = 15f,
    var snapToleranceDp: Float = 10f,
) {
    fun anyPointSnapActive(): Boolean =
        snapEnabled && (snapToGrid || snapToRulerTrajectories || snapToCanvasBounds || snapToSmartTrajectories)

    fun gridSpacing(viewScale: Float): Float {
        val minor = gridStep / gridSubdivisions.coerceIn(1, 8)
        return if (minor * viewScale >= 6f) minor else gridStep
    }

    fun toJson(): JSONObject = JSONObject()
        .put("showGrid", showGrid)
        .put("gridType", gridType.name)
        .put("gridStep", gridStep.toDouble())
        .put("gridSubdivisions", gridSubdivisions)
        .put("showRulers", showRulers)
        .put("snapEnabled", snapEnabled)
        .put("snapToGrid", snapToGrid)
        .put("snapToRulerTrajectories", snapToRulerTrajectories)
        .put("snapToCanvasBounds", snapToCanvasBounds)
        .put("snapToSmartTrajectories", snapToSmartTrajectories)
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
        snapToRulerTrajectories = json.optBoolean("snapToRulerTrajectories", snapToRulerTrajectories)
        snapToCanvasBounds = json.optBoolean("snapToCanvasBounds", snapToCanvasBounds)
        snapToSmartTrajectories = json.optBoolean("snapToSmartTrajectories", snapToSmartTrajectories)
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
        snapEnabled = false
        snapToGrid = false
        snapToRulerTrajectories = true
        snapToCanvasBounds = true
        snapToSmartTrajectories = true
        snapAngle = false
        snapAngleStepDeg = 15f
        snapToleranceDp = 10f
    }
}

data class SnapResult(
    val x: Float,
    val y: Float,
    val lines: List<SnapTrajectoryLine>,
)

object VectorTrajectorySnapSolver {
    const val ISO_COS30 = 0.8660254f

    private inline fun withGridPoint(
        x: Float, y: Float, cfg: TrajectorySnapConfig, viewScale: Float, accept: (Float, Float) -> Unit,
    ) {
        val step = cfg.gridSpacing(viewScale)
        if (cfg.gridType == CanvasGridType.SQUARE) {
            accept((x / step).roundToInt() * step, (y / step).roundToInt() * step)
            return
        }
        // Both staggered columns can contain the closest intersection.
        val pitch = step * ISO_COS30
        val left = floor(x / pitch).toInt()
        var bestX = 0f
        var bestY = 0f
        var bestDistance = Float.POSITIVE_INFINITY
        for (col in left..left + 1) {
            val gx = col * pitch
            val offset = (col and 1) * step * 0.5f
            val gy = ((y - offset) / step).roundToInt() * step + offset
            val distance = hypot(x - gx, y - gy)
            if (distance < bestDistance) {
                bestDistance = distance
                bestX = gx
                bestY = gy
            }
        }
        accept(bestX, bestY)
    }

    // Historical stylus samples share this buffer. Avoid allocating a SnapResult per dab.
    fun snapStrokeToGrid(point: FloatArray, cfg: TrajectorySnapConfig, viewScale: Float) {
        if (!cfg.snapEnabled || !cfg.snapToGrid || cfg.gridStep < 4f) return
        val tol = HandleMetrics.dp(cfg.snapToleranceDp, viewScale)
        withGridPoint(point[0], point[1], cfg, viewScale) { gx, gy ->
            val dx = abs(point[0] - gx)
            val dy = abs(point[1] - gy)
            if (cfg.gridType == CanvasGridType.ISOMETRIC && hypot(dx, dy) > tol) return
            if (dx <= tol) point[0] = gx
            if (dy <= tol) point[1] = gy
        }
    }

    fun snapAngle(angleDeg: Float, stepDeg: Float): Float {
        if (stepDeg <= 0f) return angleDeg
        return (angleDeg / stepDeg).roundToInt() * stepDeg
    }

    fun snapPoint(
        x: Float,
        y: Float,
        engine: EsenhoEngine,
        viewScale: Float,
        excludeTrajectoryId: String? = null,
        originX: Float? = null,
        originY: Float? = null,
        excludeRuler: RulerTrajectory? = null,
        excludeTrajectoryIds: Set<String> = emptySet(),
    ): SnapResult {
        val cfg = engine.trajectorySnapConfig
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

        val tol = HandleMetrics.dp(cfg.snapToleranceDp, viewScale)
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

        if (cfg.snapToRulerTrajectories) {
            for (rg in engine.rulerTrajectories) {
                if (rg === excludeRuler) continue
                if (rg.axis == RulerTrajectoryAxis.VERTICAL) {
                    considerX(rg.position, SnapKind.RULER_TRAJECTORY, bias = -0.2f)
                } else {
                    considerY(rg.position, SnapKind.RULER_TRAJECTORY, bias = -0.2f)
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

        if (cfg.snapToSmartTrajectories) {
            for (g in engine.vectorTrajectories) {
                if (g.id == excludeTrajectoryId || g.id in excludeTrajectoryIds || !engine.isVectorTrajectoryVisible(g)) continue
                val b = g.bounds()
                if (b.width() > 0f || b.height() > 0f) {
                    considerX(b.left, SnapKind.SMART_TRAJECTORY)
                    considerX(b.centerX(), SnapKind.SMART_TRAJECTORY)
                    considerX(b.right, SnapKind.SMART_TRAJECTORY)
                    considerY(b.top, SnapKind.SMART_TRAJECTORY)
                    considerY(b.centerY(), SnapKind.SMART_TRAJECTORY)
                    considerY(b.bottom, SnapKind.SMART_TRAJECTORY)
                }
                if (g.nodes.size + g.subPaths.sumOf { it.nodes.size } <= 64) {
                    for (ci in 0..g.subPaths.size) {
                        val nodes = if (ci == 0) g.nodes else g.subPaths[ci - 1].nodes
                        for (i in nodes.indices) {
                            val n = nodes[i]
                            considerX(n.x, SnapKind.SMART_TRAJECTORY, bias = 0.05f)
                            considerY(n.y, SnapKind.SMART_TRAJECTORY, bias = 0.05f)
                        }
                    }
                }
            }
        }

        if (cfg.snapToGrid && cfg.gridStep >= 4f) {
            withGridPoint(curX, curY, cfg, viewScale) { gx, gy ->
                if (cfg.gridType == CanvasGridType.SQUARE ||
                    (hypot(curX - gx, curY - gy) <= tol &&
                        (gx == bestX || abs(curX - gx) + 0.15f < bestDx) &&
                        (gy == bestY || abs(curY - gy) + 0.15f < bestDy))) {
                    considerX(gx, SnapKind.GRID, bias = 0.15f)
                    considerY(gy, SnapKind.GRID, bias = 0.15f)
                }
            }
        }

        // A positional target must not pull an angle-constrained endpoint off its ray.
        if (cfg.snapAngle && originX != null && originY != null) {
            val vx = curX - originX
            val vy = curY - originY
            val length = hypot(vx, vy)
            if (length > 0.5f && abs((bestX - curX) * vy - (bestY - curY) * vx) > length * 0.001f) {
                val tx = if (bestXKind != null && abs(vx) > 0.001f) (bestX - curX) / vx else Float.POSITIVE_INFINITY
                val ty = if (bestYKind != null && abs(vy) > 0.001f) (bestY - curY) / vy else Float.POSITIVE_INFINITY
                val t = if (abs(tx) < abs(ty)) tx else ty
                if (t <= -1f || abs(t) * length > tol ||
                    (cfg.gridType == CanvasGridType.ISOMETRIC && (bestXKind == SnapKind.GRID || bestYKind == SnapKind.GRID))) {
                    return SnapResult(curX, curY, emptyList())
                }
                if (t == tx) {
                    bestY = curY + t * vy
                    bestYKind = null
                } else {
                    bestX = curX + t * vx
                    bestXKind = null
                }
            }
        }

        val lines = mutableListOf<SnapTrajectoryLine>()
        bestXKind?.let { lines += SnapTrajectoryLine(RulerTrajectoryAxis.VERTICAL, bestX, it) }
        bestYKind?.let { lines += SnapTrajectoryLine(RulerTrajectoryAxis.HORIZONTAL, bestY, it) }
        return SnapResult(bestX, bestY, lines)
    }

    fun snapBoundsDelta(
        bounds: RectF,
        dx: Float,
        dy: Float,
        engine: EsenhoEngine,
        viewScale: Float,
        excludeTrajectoryIds: Set<String> = emptySet(),
    ): SnapResult {
        val cfg = engine.trajectorySnapConfig
        if (!cfg.anyPointSnapActive()) {
            return SnapResult(dx, dy, emptyList())
        }

        val tol = HandleMetrics.dp(cfg.snapToleranceDp, viewScale)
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

        val refsX = floatArrayOf(candLeft, candCenterX, candRight)
        val refsY = floatArrayOf(candTop, candCenterY, candBottom)
        fun testX(target: Float, kind: SnapKind, bias: Float = 0f) {
            for (r in refsX) {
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
            for (r in refsY) {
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

        if (cfg.snapToRulerTrajectories) {
            for (rg in engine.rulerTrajectories) {
                if (rg.axis == RulerTrajectoryAxis.VERTICAL) testX(rg.position, SnapKind.RULER_TRAJECTORY, bias = -0.2f)
                else testY(rg.position, SnapKind.RULER_TRAJECTORY, bias = -0.2f)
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

        if (cfg.snapToSmartTrajectories) {
            for (g in engine.vectorTrajectories) {
                if (g.id in excludeTrajectoryIds || !engine.isVectorTrajectoryVisible(g)) continue
                val b = g.bounds()
                if (b.width() == 0f && b.height() == 0f) continue
                testX(b.left, SnapKind.SMART_TRAJECTORY)
                testX(b.centerX(), SnapKind.SMART_TRAJECTORY)
                testX(b.right, SnapKind.SMART_TRAJECTORY)
                testY(b.top, SnapKind.SMART_TRAJECTORY)
                testY(b.centerY(), SnapKind.SMART_TRAJECTORY)
                testY(b.bottom, SnapKind.SMART_TRAJECTORY)
            }
        }

        if (cfg.snapToGrid && cfg.gridStep >= 4f) withGridPoint(candLeft, candTop, cfg, viewScale) { gx, gy ->
            val dxGrid = gx - candLeft
            val dyGrid = gy - candTop
            val useX = abs(dxGrid) <= tol && (abs(dxGrid) + 0.15f) < bestScoreX
            val useY = abs(dyGrid) <= tol && (abs(dyGrid) + 0.15f) < bestScoreY
            val compatible = cfg.gridType == CanvasGridType.SQUARE ||
                (hypot(dxGrid, dyGrid) <= tol && (useX || adjustDx == dxGrid) && (useY || adjustDy == dyGrid))
            if (compatible && useX) {
                adjustDx = dxGrid
                snapPosX = gx
                snapKindX = SnapKind.GRID
            }
            if (compatible && useY) {
                adjustDy = dyGrid
                snapPosY = gy
                snapKindY = SnapKind.GRID
            }
        }

        val lines = mutableListOf<SnapTrajectoryLine>()
        if (snapPosX != null && snapKindX != null) {
            lines += SnapTrajectoryLine(RulerTrajectoryAxis.VERTICAL, snapPosX!!, snapKindX!!)
        }
        if (snapPosY != null && snapKindY != null) {
            lines += SnapTrajectoryLine(RulerTrajectoryAxis.HORIZONTAL, snapPosY!!, snapKindY!!)
        }
        return SnapResult(dx + adjustDx, dy + adjustDy, lines)
    }
}
