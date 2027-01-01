package app.esenho.nativeengine

import android.graphics.Path
import android.graphics.RectF
import android.graphics.Matrix
import java.util.UUID
import kotlin.math.*
import org.json.JSONArray
import org.json.JSONObject

enum class StrokeNodeType(val label: String) {
    CORNER("Angular"),
    SMOOTH("Suave"),
    SYMMETRIC("Simétrico"),
    LINEAR("Sem alças"),
}

enum class StrokeTool(val label: String) {
    NONE("Desativado"),
    TRANSFORM("Mover/Escalar"),
    PEN("Caneta Bézier"),
    NODES("Editar Nós"),
    DRAW("Traço Vetorial"),
    REFINE("Refinar"),
    LINE("Linha"),
    RECT("Retângulo"),
    ELLIPSE("Elipse"),
    POLYGON("Polígono"),
    STAR("Estrela"),
}

/**
 * Vector Stroke data model: lives in the project's object/layer list and renders
 * as an editable overlay, optionally with its own painted appearance.
 */
data class StrokeNode(
    var x: Float,
    var y: Float,
    var pressure: Float = 1f,
    var inX: Float = x,
    var inY: Float = y,
    var outX: Float = x,
    var outY: Float = y,
    var type: StrokeNodeType = StrokeNodeType.CORNER,
) {
    fun move(dx: Float, dy: Float) {
        x += dx; y += dy
        inX += dx; inY += dy
        outX += dx; outY += dy
    }

    fun balanceHandles(moved: Int = 0) {
        if (type == StrokeNodeType.LINEAR) {
            clearHandles()
            return
        }
        if (type == StrokeNodeType.CORNER) return
        val li = hypot(inX - x, inY - y)
        val lo = hypot(outX - x, outY - y)
        if (li < 0.0001f && lo < 0.0001f) return
        val fromIn = moved == 1 || (moved == 0 && li > lo)
        val useIn = (fromIn && li >= 0.0001f) || (!fromIn && lo < 0.0001f)
        val ux: Float
        val uy: Float
        if (useIn) {
            ux = -(inX - x) / li
            uy = -(inY - y) / li
        } else {
            ux = (outX - x) / lo
            uy = (outY - y) / lo
        }
        if (type == StrokeNodeType.SYMMETRIC) {
            val length = when (moved) {
                1 -> li
                2 -> lo
                else -> max(li, lo)
            }
            outX = x + ux * length; outY = y + uy * length
            inX = x - ux * length; inY = y - uy * length
        } else {
            outX = x + ux * lo; outY = y + uy * lo
            inX = x - ux * li; inY = y - uy * li
        }
    }

    fun clearHandles() {
        inX = x; inY = y
        outX = x; outY = y
    }

    fun toJson(): JSONObject = JSONObject()
        .put("x", x.toDouble())
        .put("y", y.toDouble())
        .put("pressure", pressure.toDouble())
        .put("inX", inX.toDouble())
        .put("inY", inY.toDouble())
        .put("outX", outX.toDouble())
        .put("outY", outY.toDouble())
        .put("type", type.name)

    companion object {
        fun fromJson(json: JSONObject): StrokeNode {
            val x = json.getDouble("x").toFloat()
            val y = json.getDouble("y").toFloat()
            val t = runCatching { StrokeNodeType.valueOf(json.optString("type", "CORNER")) }
                .getOrDefault(StrokeNodeType.CORNER)
            return StrokeNode(
                x = x,
                y = y,
                pressure = json.optDouble("pressure", 1.0).toFloat(),
                inX = json.optDouble("inX", x.toDouble()).toFloat(),
                inY = json.optDouble("inY", y.toDouble()).toFloat(),
                outX = json.optDouble("outX", x.toDouble()).toFloat(),
                outY = json.optDouble("outY", y.toDouble()).toFloat(),
                type = t,
            ).also { node ->
                require(listOf(node.x,node.y,node.inX,node.inY,node.outX,node.outY).all { it.isFinite() && abs(it) <= 1_000_000f })
                require(node.pressure.isFinite() && node.pressure in 0f..1f)
            }
        }
    }
}

data class StrokeContour(
    val nodes: MutableList<StrokeNode>,
    var closed: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("closed", closed)
        .put("nodes", JSONArray().also { arr -> nodes.forEach { arr.put(it.toJson()) } })

    companion object {
        fun fromJson(json: JSONObject): StrokeContour {
            val arr = json.optJSONArray("nodes") ?: JSONArray()
            val nodes = MutableList(arr.length()) { i -> StrokeNode.fromJson(arr.getJSONObject(i)) }
            return StrokeContour(nodes, json.optBoolean("closed", false))
        }
    }
}

enum class StrokeOperation(val label: String) {
    STROKE("Traço"),
    BRUSH_FILL("Hachura"),
    SOLID_FILL("Sólido"),
    LENS_FILTER("Lente"),
}

enum class BrushFillPattern(val label: String) {
    PARALLEL("Linhas Paralelas"),
    CROSSHATCH("Hachura Cruzada"),
    TRIPLE_HATCH("Hachura Tripla"),
    DIAMOND_HATCH("Losangos"),
    CONTOUR_INSET("Contorno Interno"),
    CONTOUR_OUTLINE("Contorno Duplo"),
    CONCENTRIC_CIRCLES("Círculos Concêntricos"),
    RADIAL_RAYS("Raios Radiais"),
    BRICK_GRID("Tijolos"),
    DOT_GRID("Grade de Pontos"),
    CROSS_STIPPLE("Cruzinhas"),
    ORGANIC_WEAVE("Trama Orgânica"),
    STIPPLING("Pontilhismo"),
    SCRIBBLE("Rabisco"),
    ZIGZAG("Zigue-zague"),
    WAVY_FLOW("Ondulado"),
    SPIRAL("Espiral"),
    CUSTOM_JS("Cálculo JS"),
    CUSTOM_WASM("Cálculo WASM"),
}

const val DEFAULT_CUSTOM_PATTERN_JS = """const lines = [];
const step = Math.max(4, params.spacing);
for (let y = bounds.top; y <= bounds.bottom; y += step) {
  const pts = [];
  for (let x = bounds.left; x <= bounds.right; x += 6) {
    pts.push([x, y + Math.sin(x * 0.08) * (step * 0.4)]);
  }
  lines.push(pts);
}
return lines;"""

data class StrokeFillConfig(
    val pattern: BrushFillPattern = BrushFillPattern.PARALLEL,
    val spacing: Float = 12f,
    val angleDeg: Float = 45f,
    val overshoot: Float = 0f,
    val jitter: Float = 0f,
    val seed: Int = 1337,
    val customScript: String = DEFAULT_CUSTOM_PATTERN_JS,
    val customWasmBase64: String = "",
    val customWasmName: String = "",
    val autoClip: Boolean = true,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("pattern", pattern.name)
        .put("spacing", spacing.toDouble())
        .put("angleDeg", angleDeg.toDouble())
        .put("overshoot", overshoot.toDouble())
        .put("jitter", jitter.toDouble())
        .put("seed", seed)
        .put("customScript", customScript)
        .put("autoClip", autoClip)
        .also {
            if (customWasmBase64.isNotEmpty()) it.put("customWasmBase64", customWasmBase64)
            if (customWasmName.isNotEmpty()) it.put("customWasmName", customWasmName)
        }

    companion object {
        fun fromJson(json: JSONObject?): StrokeFillConfig {
            if (json == null) return StrokeFillConfig()
            val pat = runCatching { BrushFillPattern.valueOf(json.optString("pattern", "PARALLEL")) }
                .getOrDefault(BrushFillPattern.PARALLEL)
            return StrokeFillConfig(
                pattern = pat,
                spacing = json.optDouble("spacing", 12.0).toFloat().coerceIn(2f, 200f),
                angleDeg = json.optDouble("angleDeg", 45.0).toFloat(),
                overshoot = json.optDouble("overshoot", 0.0).toFloat().coerceIn(-20f, 100f),
                jitter = json.optDouble("jitter", 0.0).toFloat().coerceIn(0f, 1f),
                seed = json.optInt("seed", 1337),
                customScript = json.optString("customScript", DEFAULT_CUSTOM_PATTERN_JS),
                customWasmBase64 = json.optString("customWasmBase64", ""),
                customWasmName = json.optString("customWasmName", ""),
                autoClip = json.optBoolean("autoClip", true),
            )
        }
    }
}

data class StrokeLensConfig(
    val filterId: String = "gaussian_blur",
    val param1: Int = 40,
    val param2: Int = 0,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("filterId", filterId)
        .put("param1", param1)
        .put("param2", param2)

    companion object {
        fun fromJson(json: JSONObject?): StrokeLensConfig {
            if (json == null) return StrokeLensConfig()
            return StrokeLensConfig(
                filterId = json.optString("filterId", "gaussian_blur"),
                param1 = json.optInt("param1", 40),
                param2 = json.optInt("param2", 0),
            )
        }
    }
}

enum class StrokeBooleanOp(val label: String, val pathOp: Path.Op) {
    UNION("Unir", Path.Op.UNION),
    SUBTRACT("Subtrair", Path.Op.DIFFERENCE),
    INTERSECT("Interseção", Path.Op.INTERSECT),
    EXCLUDE("Excluir", Path.Op.XOR),
}

/** Retained geometric source. Editing an anchor detaches it into a free stroke. */
enum class StrokeShapeKind { LINE, RECTANGLE, ELLIPSE, POLYGON, STAR }

data class StrokeShapeConfig(
    val kind: StrokeShapeKind,
    val centerX: Float,
    val centerY: Float,
    val width: Float,
    val height: Float,
    val sides: Int = 6,
    val innerRatio: Float = .45f,
) {
    init {
        require(listOf(centerX, centerY, width, height, innerRatio).all { it.isFinite() && abs(it) <= 1_000_000f })
        require((kind == StrokeShapeKind.LINE || width >= 0f && height >= 0f) && innerRatio in 0f..1f && sides in 3..32)
    }
    fun toJson(): JSONObject = JSONObject().put("kind", kind.name)
        .put("centerX", centerX).put("centerY", centerY).put("width", width).put("height", height)
        .put("sides", sides).put("innerRatio", innerRatio)

    internal fun nodes(): MutableList<StrokeNode> {
        val rx = width / 2f; val ry = height / 2f
        return when (kind) {
            StrokeShapeKind.LINE -> mutableListOf(StrokeNode(centerX-rx, centerY-ry), StrokeNode(centerX+rx, centerY+ry))
            StrokeShapeKind.RECTANGLE -> mutableListOf(StrokeNode(centerX-rx, centerY-ry), StrokeNode(centerX+rx, centerY-ry),
                StrokeNode(centerX+rx, centerY+ry), StrokeNode(centerX-rx, centerY+ry))
            StrokeShapeKind.ELLIPSE -> {
                // Four cubic arcs, using the original ellipse approximation.
                val kx = rx * .55228475f; val ky = ry * .55228475f
                mutableListOf(StrokeNode(centerX, centerY-ry, 1f, centerX-kx, centerY-ry, centerX+kx, centerY-ry),
                    StrokeNode(centerX+rx, centerY, 1f, centerX+rx, centerY-ky, centerX+rx, centerY+ky),
                    StrokeNode(centerX, centerY+ry, 1f, centerX+kx, centerY+ry, centerX-kx, centerY+ry),
                    StrokeNode(centerX-rx, centerY, 1f, centerX-rx, centerY+ky, centerX-rx, centerY-ky))
            }
            StrokeShapeKind.POLYGON, StrokeShapeKind.STAR -> {
                val count = if (kind == StrokeShapeKind.STAR) sides.coerceAtMost(24) * 2 else sides
                MutableList(count) { i ->
                    val a = (-PI / 2 + 2 * PI * i / count).toFloat()
                    val scale = if (kind == StrokeShapeKind.STAR && i % 2 == 1) innerRatio else 1f
                    StrokeNode(centerX + rx * scale * cos(a), centerY + ry * scale * sin(a))
                }
            }
        }
    }
    companion object {
        fun fromJson(json: JSONObject): StrokeShapeConfig = StrokeShapeConfig(
            StrokeShapeKind.valueOf(json.getString("kind")), json.getDouble("centerX").toFloat(), json.getDouble("centerY").toFloat(),
            json.getDouble("width").toFloat(), json.getDouble("height").toFloat(), json.optInt("sides", 6).coerceIn(3,32),
            json.optDouble("innerRatio", .45).toFloat())
    }
}

internal class StrokeSnapshot(
    val strokes: List<EditableStroke>,
    val selectedId: String?,
    val selectedIds: List<String>,
)

data class EditableStroke(
    val id: String = UUID.randomUUID().toString(),
    var name: String = "Pincelada",
    var visible: Boolean = true,
    var locked: Boolean = false,
    var closed: Boolean = true,
    var evenOdd: Boolean = false,
    val nodes: MutableList<StrokeNode> = mutableListOf(),
    val subPaths: MutableList<StrokeContour> = mutableListOf(),
    var applyMode: StrokeOperation = StrokeOperation.STROKE,
    var fillConfig: StrokeFillConfig = StrokeFillConfig(),
    var lensConfig: StrokeLensConfig = StrokeLensConfig(),
    var appearance: StrokeAppearance? = null,
    var stroke: StrokeSource? = null,
    var widthProfile: StrokeWidthProfile? = null,
    var geometryLocked: Boolean = false,
    var shapeConfig: StrokeShapeConfig? = null,
) {
    val geometryEditable get() = !locked && !geometryLocked
    val usesBrushAppearance get() = applyMode == StrokeOperation.STROKE || applyMode == StrokeOperation.BRUSH_FILL
    val supportsAppearance get() = usesBrushAppearance || applyMode == StrokeOperation.SOLID_FILL
    @Transient internal var pendingLegacyToolMode: ToolMode? = null
    @Transient internal var geometryVersion: Long = 0L
    @Transient private var cachedPath: Path? = null
    @Transient private var cachedDragPath: Path? = null
    @Transient private var cachedDragPathVersion: Long = -1L
    @Transient private var cachedBounds: RectF? = null
    @Transient private var cachedFillLines: List<List<StrokeRenderer.StrokePoint>>? = null
    @Transient private var cachedFillConfig: StrokeFillConfig? = null
    @Transient private var cachedFillEvenOdd: Boolean = false
    @Transient private var cachedSnapContours: List<List<Pair<Float, Float>>>? = null
    @Transient private var cachedSampledContours: List<List<Triple<Float, Float, Float>>>? = null
    @Transient private var cachedSampleStep: Float = -1f
    @Transient private var cachedSampleIncludePressure: Boolean = false
    @Transient private var cachedSampleRawPressure: Boolean = false
    @Transient private var cachedSampleStroke: StrokeSource? = null

    fun deepCopy(): EditableStroke {
        val nodesCopy = ArrayList<StrokeNode>(nodes.size)
        for (i in nodes.indices) nodesCopy.add(nodes[i].copy())
        val subCopy = ArrayList<StrokeContour>(subPaths.size)
        for (i in subPaths.indices) {
            val c = subPaths[i]
            val cn = ArrayList<StrokeNode>(c.nodes.size)
            for (j in c.nodes.indices) cn.add(c.nodes[j].copy())
            subCopy.add(StrokeContour(cn, c.closed))
        }
        return EditableStroke(
            id = id,
            name = name,
            visible = visible,
            locked = locked,
            closed = closed,
            evenOdd = evenOdd,
            nodes = nodesCopy,
            subPaths = subCopy,
            applyMode = applyMode,
            fillConfig = fillConfig,
            lensConfig = lensConfig,
            appearance = appearance,
            stroke = stroke,
            widthProfile = widthProfile,
            geometryLocked = geometryLocked,
            shapeConfig = shapeConfig,
        ).also {
            it.geometryVersion = geometryVersion
            it.pendingLegacyToolMode = pendingLegacyToolMode
        }
    }

    // Only a live instance owns this pointer. History entries are detached and
    // restored via deepCopy, so undo branches and reused ids cannot alias live nodes.
    @Transient private var lastSnapshot: EditableStroke? = null

    internal fun historySnapshot(): EditableStroke =
        lastSnapshot?.takeIf { matchesSnapshot(it) } ?: deepCopy().also { lastSnapshot = it }

    private fun matchesSnapshot(snap: EditableStroke): Boolean =
        id == snap.id &&
            geometryVersion == snap.geometryVersion &&
            name == snap.name &&
            visible == snap.visible &&
            locked == snap.locked &&
            geometryLocked == snap.geometryLocked &&
            closed == snap.closed &&
            evenOdd == snap.evenOdd &&
            applyMode == snap.applyMode &&
            fillConfig === snap.fillConfig &&
            lensConfig === snap.lensConfig &&
            appearance === snap.appearance &&
            stroke === snap.stroke &&
            widthProfile === snap.widthProfile &&
            shapeConfig == snap.shapeConfig

    /** Rebuild from retained parameters without losing object identity, style, or recording order. */
    fun updateShape(config: StrokeShapeConfig) {
        nodes.clear(); nodes.addAll(config.nodes()); subPaths.clear()
        closed = config.kind != StrokeShapeKind.LINE
        shapeConfig = config
        invalidateGeometry(edited = false)
    }

    fun invalidateGeometry(edited: Boolean = true) {
        if (edited) shapeConfig = null
        clearGeometryCaches(edited)
        cachedPath = null
        cachedBounds = null
    }

    /** Keeps the cached wireframe path and bounds current after a uniform translation. */
    fun translateGeometry(dx: Float, dy: Float, edited: Boolean = true) {
        shapeConfig = shapeConfig?.let { it.copy(centerX = it.centerX + dx, centerY = it.centerY + dy) }
        clearGeometryCaches(edited)
        cachedPath?.transform(Matrix().apply { postTranslate(dx, dy) })
        cachedBounds?.let {
            it.left += dx
            it.right += dx
            it.top += dy
            it.bottom += dy
        }
    }

    private fun clearGeometryCaches(edited: Boolean) {
        if (edited && stroke?.edited == false) stroke = stroke?.copy(edited = true)
        geometryVersion++
        lastSnapshot = null
        cachedPaint = null
        paintStroke = null
        paintWidth = null
        paintDynamics = null
        cachedDragPath = null
        cachedDragPathVersion = -1L
        cachedFillLines = null
        cachedFillConfig = null
        cachedSnapContours = null
        cachedSampledContours = null
        cachedSampleStep = -1f
        cachedSampleStroke = null
    }

    fun snapContours(): List<List<Pair<Float, Float>>> {
        cachedSnapContours?.let { return it }
        val sampled = sampleContours(3f, includePressure = false).map { poly -> poly.map { it.first to it.second } }
        cachedSnapContours = sampled
        return sampled
    }

    @Transient private var cachedPaint: List<List<StrokeRenderer.StrokePoint>>? = null
    @Transient private var paintStroke: StrokeSource? = null
    @Transient private var paintWidth: StrokeWidthProfile? = null
    @Transient private var paintDynamics: StrokeInputDynamics? = null

    internal fun samplePaintContours(dynamicsOverride: StrokeInputDynamics? = null): List<List<StrokeRenderer.StrokePoint>> {
        val cached = cachedPaint
        if (cached != null && paintStroke === stroke && paintWidth === widthProfile &&
            paintDynamics == dynamicsOverride) return cached
        val result = sampleContours(dynamicsOverride = dynamicsOverride).mapIndexed { i, line ->
            val points = line.map { StrokeRenderer.StrokePoint(it.first, it.second, it.third) }
            if (i == 0) widthProfile?.sample(points) ?: points else points
        }
        paintStroke = stroke
        paintWidth = widthProfile
        paintDynamics = dynamicsOverride
        cachedPaint = result
        return result
    }

    fun previewFillLines(): List<List<StrokeRenderer.StrokePoint>> {
        val existing = cachedFillLines
        if (existing != null && cachedFillConfig == fillConfig && cachedFillEvenOdd == evenOdd) return existing
        val computed = StrokeRenderer.generateFillPolylines(this)
        cachedFillLines = computed
        cachedFillConfig = fillConfig
        cachedFillEvenOdd = evenOdd
        return computed
    }

    fun contours(): List<StrokeContour> =
        if (subPaths.isEmpty()) listOf(StrokeContour(nodes, closed))
        else listOf(StrokeContour(nodes, closed)) + subPaths

    fun allNodes(): List<StrokeNode> {
        if (subPaths.isEmpty()) return nodes
        var total = nodes.size
        for (i in subPaths.indices) total += subPaths[i].nodes.size
        val out = ArrayList<StrokeNode>(total)
        out.addAll(nodes)
        for (i in subPaths.indices) out.addAll(subPaths[i].nodes)
        return out
    }

    internal fun nodeAt(flatIndex: Int): StrokeNode? {
        var index = flatIndex
        if (index < nodes.size) return nodes.getOrNull(index)
        index -= nodes.size
        for (i in subPaths.indices) {
            val points = subPaths[i].nodes
            if (index < points.size) return points[index]
            index -= points.size
        }
        return null
    }

    // Freehand drafts contain straight segments until the release fit. Closed
    // drafts must rebuild because the closing edge moves with every append.
    internal fun appendDraftNode(node: StrokeNode) {
        val path = if (closed) null else cachedPath
        nodes.add(node)
        invalidateGeometry()
        if (path != null) {
            path.lineTo(node.x, node.y)
            cachedPath = path
        }
    }

    fun toPath(): Path {
        cachedPath?.let { return it }
        val path = Path()
        path.fillType = if (evenOdd) Path.FillType.EVEN_ODD else Path.FillType.WINDING
        for (ci in 0..subPaths.size) {
            val pts = if (ci == 0) nodes else subPaths[ci - 1].nodes
            val isClosed = if (ci == 0) closed else subPaths[ci - 1].closed
            if (pts.isEmpty()) continue
            path.moveTo(pts[0].x, pts[0].y)
            for (i in 1 until pts.size) {
                val a = pts[i - 1]
                val b = pts[i]
                if (a.outX == a.x && a.outY == a.y && b.inX == b.x && b.inY == b.y) {
                    path.lineTo(b.x, b.y)
                } else {
                    path.cubicTo(a.outX, a.outY, b.inX, b.inY, b.x, b.y)
                }
            }
            if (isClosed && pts.size >= 2) {
                val a = pts.last()
                val b = pts.first()
                if (a.outX != a.x || a.outY != a.y || b.inX != b.x || b.inY != b.y) {
                    path.cubicTo(a.outX, a.outY, b.inX, b.inY, b.x, b.y)
                }
                path.close()
            }
        }
        cachedPath = path
        return path
    }

    /** Lower point-count wireframe for interactive transforms; full geometry returns at release. */
    fun dragPath(maxPoints: Int = 4096): Path {
        cachedDragPath?.takeIf { cachedDragPathVersion == geometryVersion }?.let { return it }
        val totalNodes = nodes.size + subPaths.sumOf { it.nodes.size }
        val stride = ceil(totalNodes / maxPoints.coerceAtLeast(1).toFloat()).toInt().coerceAtLeast(1)
        val path = Path()
        path.fillType = if (evenOdd) Path.FillType.EVEN_ODD else Path.FillType.WINDING
        for (contour in contours()) {
            val points = contour.nodes
            if (points.isEmpty()) continue
            path.moveTo(points.first().x, points.first().y)
            var lastAdded = 0
            var index = stride
            while (index < points.size) {
                path.lineTo(points[index].x, points[index].y)
                lastAdded = index
                index += stride
            }
            if (lastAdded != points.lastIndex) path.lineTo(points.last().x, points.last().y)
            if (contour.closed && points.size >= 2) path.close()
        }
        cachedDragPath = path
        cachedDragPathVersion = geometryVersion
        return path
    }

    fun bounds(): RectF {
        cachedBounds?.let { return it }
        val rect = RectF()
        toPath().computeBounds(rect, true)
        cachedBounds = rect
        return rect
    }

    /** Samples each contour into dense points (with interpolated pressure) for brush stroking. */
    fun sampleContours(stepPx: Float = 2f, includePressure: Boolean = true, rawPressure: Boolean = false,
        dynamicsOverride: StrokeInputDynamics? = null): List<List<Triple<Float, Float, Float>>> {
        val step = stepPx.coerceAtLeast(0.5f)
        if (dynamicsOverride == null) {
            val cached = cachedSampledContours
            if (cached != null && cachedSampleStep == step && cachedSampleIncludePressure == includePressure &&
                cachedSampleRawPressure == rawPressure && cachedSampleStroke === stroke) return cached
        }
        val result = mutableListOf<List<Triple<Float, Float, Float>>>()
        val contourList = contours()
        for (ci in contourList.indices) {
            val contour = contourList[ci]
            val pts = contour.nodes
            if (pts.isEmpty()) continue
            val out = mutableListOf<Triple<Float, Float, Float>>()
            val segCount = if (contour.closed && pts.size >= 2) pts.size else pts.size - 1
            if (segCount <= 0) {
                out.add(Triple(pts[0].x, pts[0].y, pts[0].pressure))
                result.add(out)
                continue
            }
            val pressure = if (includePressure && pts === nodes) stroke?.source else null
            val dynamics = if (rawPressure) StrokeInputDynamics()
                else dynamicsOverride ?: stroke?.settings?.dynamics ?: StrokeInputDynamics()
            var closingPressure: Pair<Float, Float>? = null
            for (i in 0 until segCount) {
                val a = pts[i]
                val b = pts[(i + 1) % pts.size]
                if (i == pts.lastIndex && pressure != null) {
                    // The automatic closing segment was never drawn with the pen.
                    out.add(Triple(a.x, a.y, a.pressure))
                    pressure.applyPressure(out, dynamics)
                    closingPressure = out.last().third to out.first().third
                    out.removeAt(out.lastIndex)
                }
                val approxLen = hypot(b.x - a.x, b.y - a.y) +
                    hypot(a.outX - a.x, a.outY - a.y) +
                    hypot(b.inX - b.x, b.inY - b.y)
                val steps = ceil(approxLen / step).toInt().coerceIn(if (pressure != null && dynamics.shapesWidth) 2 else 1, 512)
                for (s in 0 until steps) {
                    val t = s.toFloat() / steps
                    val u = 1f - t
                    val px = u * u * u * a.x + 3f * u * u * t * a.outX + 3f * u * t * t * b.inX + t * t * t * b.x
                    val py = u * u * u * a.y + 3f * u * u * t * a.outY + 3f * u * t * t * b.inY + t * t * t * b.y
                    val pr = closingPressure?.let { it.first + (it.second - it.first) * t }
                        ?: (a.pressure + (b.pressure - a.pressure) * t)
                    out.add(Triple(px, py, pr))
                }
            }
            val endNode = if (contour.closed) pts.first() else pts.last()
            out.add(Triple(endNode.x, endNode.y, closingPressure?.second ?: endNode.pressure))
            if (!contour.closed) pressure?.applyPressure(out, dynamics)
            if (pressure == null && includePressure && !rawPressure && out.size >= 2 && dynamics != StrokeInputDynamics()) {
                // Geometric paths have no captured event clock: retain the documented 8 ms/sample clock.
                StrokeSamples(out.mapIndexed { index, p -> StrokeSample(p.first,p.second,p.third,index*8L) })
                    .applyPressure(out,dynamics)
            }
            result.add(out)
        }
        if (dynamicsOverride == null) {
            cachedSampledContours = result
            cachedSampleStep = step
            cachedSampleIncludePressure = includePressure
            cachedSampleRawPressure = rawPressure
            cachedSampleStroke = stroke
        }
        return result
    }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("visible", visible)
        .put("locked", locked)
        .put("geometryLocked", geometryLocked)
        .put("closed", closed)
        .put("evenOdd", evenOdd)
        .put("nodes", JSONArray().also { arr -> nodes.forEach { arr.put(it.toJson()) } })
        .put("subPaths", JSONArray().also { arr -> subPaths.forEach { arr.put(it.toJson()) } })
        .put("applyMode", applyMode.name)
        .put("fillConfig", fillConfig.toJson())
        .put("lensConfig", lensConfig.toJson())
        .put("appearance", appearance?.toJson())
        .put("stroke", stroke?.toJson())
        .put("widthProfile", widthProfile?.toJson())
        .put("shapeConfig", shapeConfig?.toJson())

    companion object {
        fun fromJson(json: JSONObject): EditableStroke {
            val nodesArr = json.optJSONArray("nodes") ?: JSONArray()
            val nodes = MutableList(nodesArr.length()) { i -> StrokeNode.fromJson(nodesArr.getJSONObject(i)) }
            val subArr = json.optJSONArray("subPaths") ?: JSONArray()
            val subPaths = MutableList(subArr.length()) { i -> StrokeContour.fromJson(subArr.getJSONObject(i)) }
            val rawMode = json.optString("applyMode", "STROKE")
            val legacyTool = when (rawMode) {
                "ERASER_STROKE" -> ToolMode.ERASER
                "SMUDGE_STROKE" -> ToolMode.SMUDGE
                else -> null
            }
            val mode = when (rawMode) {
                "ERASER_STROKE", "SMUDGE_STROKE" -> StrokeOperation.STROKE
                else -> runCatching { StrokeOperation.valueOf(rawMode) }
                    .getOrDefault(StrokeOperation.STROKE)
            }
            val parsedAppearance = json.optJSONObject("appearance")
                ?.let { StrokeAppearance.fromJson(it) }
                ?.let { if (legacyTool != null) it.withToolMode(legacyTool) else it }
            return EditableStroke(
                id = json.optString("id", UUID.randomUUID().toString()),
                name = json.optString("name", "Pincelada"),
                visible = json.optBoolean("visible", true),
                locked = json.optBoolean("locked", false),
                geometryLocked = json.optBoolean("geometryLocked", false),
                closed = json.optBoolean("closed", true),
                evenOdd = json.optBoolean("evenOdd", false),
                nodes = nodes,
                subPaths = subPaths,
                applyMode = mode,
                fillConfig = StrokeFillConfig.fromJson(json.optJSONObject("fillConfig")),
                lensConfig = StrokeLensConfig.fromJson(json.optJSONObject("lensConfig")),
                appearance = parsedAppearance,
                stroke = json.optJSONObject("stroke")?.let { StrokeSource.fromJson(it) },
                widthProfile = json.optJSONArray("widthProfile")?.let { StrokeWidthProfile.fromJson(it) },
                shapeConfig = json.optJSONObject("shapeConfig")?.let { StrokeShapeConfig.fromJson(it) },
            ).also {
                if (parsedAppearance == null && legacyTool != null) {
                    it.pendingLegacyToolMode = legacyTool
                }
            }
        }

        fun rectangle(cx: Float, cy: Float, w: Float, h: Float, name: String = "Retângulo"): EditableStroke {
            val hw = w / 2f
            val hh = h / 2f
            return EditableStroke(
                name = name,
                closed = true,
                shapeConfig = StrokeShapeConfig(StrokeShapeKind.RECTANGLE, cx, cy, w, h),
                nodes = mutableListOf(
                    StrokeNode(cx - hw, cy - hh),
                    StrokeNode(cx + hw, cy - hh),
                    StrokeNode(cx + hw, cy + hh),
                    StrokeNode(cx - hw, cy + hh),
                ),
            )
        }

        fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float, name: String = "Elipse"): EditableStroke {
            val k = 0.55228475f
            val kx = rx * k
            val ky = ry * k
            return EditableStroke(
                name = name,
                closed = true,
                shapeConfig = StrokeShapeConfig(StrokeShapeKind.ELLIPSE, cx, cy, rx*2, ry*2),
                nodes = mutableListOf(
                    StrokeNode(cx, cy - ry, 1f, cx - kx, cy - ry, cx + kx, cy - ry),
                    StrokeNode(cx + rx, cy, 1f, cx + rx, cy - ky, cx + rx, cy + ky),
                    StrokeNode(cx, cy + ry, 1f, cx + kx, cy + ry, cx - kx, cy + ry),
                    StrokeNode(cx - rx, cy, 1f, cx - rx, cy + ky, cx - rx, cy - ky),
                ),
            )
        }

        fun polygon(cx: Float, cy: Float, radius: Float, sides: Int = 6, name: String = "Polígono"): EditableStroke {
            val count = sides.coerceIn(3, 32)
            val nodes = MutableList(count) { i ->
                val a = (-PI / 2 + 2 * PI * i / count).toFloat()
                StrokeNode(cx + radius * cos(a), cy + radius * sin(a))
            }
            return EditableStroke(name = name, closed = true, nodes = nodes,
                shapeConfig = StrokeShapeConfig(StrokeShapeKind.POLYGON, cx, cy, radius*2, radius*2, count))
        }

        fun star(cx: Float, cy: Float, outerR: Float, innerR: Float, points: Int = 5, name: String = "Estrela"): EditableStroke {
            val count = points.coerceIn(3, 24) * 2
            val nodes = MutableList(count) { i ->
                val a = (-PI / 2 + PI * i / (count / 2)).toFloat()
                val r = if (i % 2 == 0) outerR else innerR
                StrokeNode(cx + r * cos(a), cy + r * sin(a))
            }
            return EditableStroke(name = name, closed = true, nodes = nodes,
                shapeConfig = StrokeShapeConfig(StrokeShapeKind.STAR, cx, cy, outerR*2, outerR*2, count/2,
                    if (outerR > 0f) (innerR/outerR).coerceIn(0f,1f) else 0f))
        }

        fun combineBoolean(strokes: List<EditableStroke>, op: StrokeBooleanOp): EditableStroke? {
            if (strokes.size < 2 || strokes.any { g -> g.contours().any { !it.closed || it.nodes.size < 3 } }) return null
            val path = Path(strokes.first().toPath())
            for (other in strokes.drop(1)) {
                if (!path.op(other.toPath(), op.pathOp)) return null
            }
            if (path.isEmpty) return null
            val approx = path.approximate(0.25f)
            val contours = mutableListOf<StrokeContour>()
            var current = mutableListOf<StrokeNode>()
            fun finish() {
                if (current.size > 1 && hypot(current.first().x - current.last().x, current.first().y - current.last().y) < 0.05f) {
                    current.removeAt(current.lastIndex)
                }
                if (current.size >= 3) contours.add(StrokeContour(current, true))
                current = mutableListOf()
            }
            var lastFrac = -1f
            for (i in approx.indices step 3) {
                val frac = approx[i]
                val x = approx[i + 1]
                val y = approx[i + 2]
                if (!x.isFinite() || !y.isFinite()) continue
                val prev = current.lastOrNull()
                if (frac == lastFrac && prev != null && (prev.x != x || prev.y != y)) finish()
                if (current.lastOrNull()?.let { it.x == x && it.y == y } != true) {
                    current.add(StrokeNode(x, y))
                }
                if (current.size >= 4 && current.first().x == x && current.first().y == y) finish()
                lastFrac = frac
            }
            finish()
            if (contours.isEmpty()) return null
            return EditableStroke(
                name = op.label,
                closed = true,
                evenOdd = path.fillType == Path.FillType.EVEN_ODD,
                nodes = contours.first().nodes,
                subPaths = contours.drop(1).toMutableList(),
            )
        }
    }
}
