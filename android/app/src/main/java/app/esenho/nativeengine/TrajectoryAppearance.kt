package app.esenho.nativeengine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import kotlin.math.*
import org.json.JSONArray
import org.json.JSONObject

internal data class TrajectoryPaintStyle(
    val mode: VectorTrajectoryApplyMode,
    val fill: VectorTrajectoryFillConfig,
    val appearance: TrajectoryAppearance,
)

internal fun normalizeTrajectoryToolMode(mode: ToolMode): ToolMode = when (mode) {
    ToolMode.ERASER, ToolMode.SMUDGE, ToolMode.BLEND -> mode
    else -> ToolMode.BRUSH
}

sealed interface TrajectoryToolPatch {
    val coalesceKey: String? get() = null

    data class FullBrush(val snapshot: TrajectoryAppearance, val applyColor: Boolean) : TrajectoryToolPatch
    data class Tool(val mode: ToolMode) : TrajectoryToolPatch
    data class Color(val argb: Int) : TrajectoryToolPatch {
        override val coalesceKey: String = "color"
    }
    data class Surface(val index: Int) : TrajectoryToolPatch
    data class Param(val id: Int, val value: Int) : TrajectoryToolPatch {
        override val coalesceKey: String = "param:$id"
    }
    data class PluginParam(val engineId: String, val paramId: String, val value: Int) : TrajectoryToolPatch {
        override val coalesceKey: String = "plugin:$engineId:$paramId"
    }
    data class Pressure(val curve: String, val min: Int, val max: Int) : TrajectoryToolPatch {
        override val coalesceKey: String = "pressure"
    }
    data class BindCurve(
        val binding: BrushParameterCurve,
        val curve: SavedBrushCurve,
        val ownerEngineId: String?,
    ) : TrajectoryToolPatch
    data class UnbindCurve(val targetId: Int, val ownerEngineId: String?) : TrajectoryToolPatch
}

data class TrajectoryAppearanceChange(
    val size: Int? = null,
    val opacity: Int? = null,
    val flow: Int? = null,
    val color: Int? = null,
    val reversed: Boolean? = null,
    val scaleWidth: Boolean? = null,
    val toolMode: ToolMode? = null,
) {
    internal fun apply(style: TrajectoryAppearance, brush: Boolean): TrajectoryAppearance {
        val params = style.params.toMutableList()
        if (brush) size?.let { params[1] = it.coerceIn(1, 100) }
        opacity?.let { params[2] = it.coerceIn(0, 100) }
        if (brush) flow?.let { params[4] = it.coerceIn(0, 100) }
        val nextTool = if (brush && toolMode != null) normalizeTrajectoryToolMode(toolMode) else style.toolMode
        return style.copy(
            params = params,
            color = color ?: style.color,
            reversed = if (brush) reversed ?: style.reversed else style.reversed,
            scaleWidth = if (brush) scaleWidth ?: style.scaleWidth else style.scaleWidth,
            toolMode = nextTool,
            eraser = nextTool == ToolMode.ERASER,
        )
    }
}

// Persist parameter IDs and asset names, never native slots or live preset references.
data class TrajectoryAppearance(
    val name: String,
    val color: Int,
    val params: List<Int>,
    val surface: Int,
    val seed: Int,
    val shape: String,
    val texture: String,
    val customShape: String,
    val customTexture: String,
    val pressureMin: Int,
    val pressureMax: Int,
    val pressureCurve: String,
    val curves: List<Pair<BrushParameterCurve, SavedBrushCurve>>,
    val reversed: Boolean = false,
    val scaleWidth: Boolean = false,
    val hasBrush: Boolean = true,
    val engineId: String = "parametric",
    val pluginParams: List<Pair<String, Int>> = emptyList(),
    val jsCode: String = "",
    val jsParams: String = "{}",
    val jsSpacing: Float = .12f,
    val eraser: Boolean = false,
    val jsDefinition: String = "",
    val toolMode: ToolMode = if (eraser) ToolMode.ERASER else ToolMode.BRUSH,
) {
    val isEraser: Boolean get() = eraser || toolMode == ToolMode.ERASER

    val nativeBrushType: Int
        get() = when (toolMode) {
            ToolMode.SMUDGE -> 1
            ToolMode.BLEND -> 2
            else -> 0
        }

    val needsBackdrop: Boolean
        get() = hasBrush && (isEraser || toolMode == ToolMode.SMUDGE || toolMode == ToolMode.BLEND ||
            engineId != "parametric" || hasParamOrCurve(10) || hasParamOrCurve(11) || hasParamOrCurve(34))

    private fun hasParamOrCurve(id: Int): Boolean {
        if ((params.getOrNull(id) ?: 0) > 0) return true
        for (i in curves.indices) if (curves[i].first.target.id == id) return true
        return false
    }

    fun withToolMode(mode: ToolMode): TrajectoryAppearance {
        val normalized = normalizeTrajectoryToolMode(mode)
        return copy(toolMode = normalized, eraser = normalized == ToolMode.ERASER)
    }

    fun scaled(factor: Float): TrajectoryAppearance {
        if (!hasBrush || !scaleWidth) return this
        val size = (params[1] * factor).roundToInt().coerceIn(1, 100)
        return if (size == params[1]) this else copy(params = params.toMutableList().apply { set(1, size) })
    }

    fun applyPatch(patch: TrajectoryToolPatch, solid: Boolean): TrajectoryAppearance? = when (patch) {
        is TrajectoryToolPatch.Color -> if (color == patch.argb) this else copy(color = patch.argb)
        is TrajectoryToolPatch.Param -> {
            if (solid) {
                if (patch.id != 2) null
                else {
                    val v = patch.value.coerceIn(0, 100)
                    if (params.getOrNull(2) == v) this else copy(params = params.toMutableList().apply { set(2, v) })
                }
            } else {
                if (!hasBrush) null
                else if (!BrushParameterScope.isCommon(patch.id) && engineId != "parametric") null
                else if (patch.id !in 1..77 || patch.id == 14 || patch.id == 18) null
                else {
                    val v = when (patch.id) {
                        1 -> patch.value.coerceIn(1, 100)
                        2, 4, 19, 20 -> patch.value.coerceIn(0, 100)
                        5 -> if (engineId.startsWith("js:")) patch.value.coerceIn(2, 100) else patch.value.coerceIn(1, 500)
                        8 -> patch.value.coerceIn(0, 200)
                        17 -> patch.value.coerceIn(1, 500)
                        else -> patch.value
                    }
                    val nextSpacing = if (patch.id == 5 && engineId.startsWith("js:")) v / 100f else jsSpacing
                    if (params.getOrNull(patch.id) == v && nextSpacing == jsSpacing) this
                    else copy(
                        params = params.toMutableList().apply { set(patch.id, v) },
                        jsSpacing = nextSpacing,
                    )
                }
            }
        }
        is TrajectoryToolPatch.PluginParam -> {
            if (solid || !hasBrush || engineId != patch.engineId) null
            else {
                val idx = pluginParams.indexOfFirst { it.first == patch.paramId }
                if (idx < 0) null
                else if (pluginParams[idx].second == patch.value) this
                else {
                    val nextPluginParams = pluginParams.toMutableList().apply { set(idx, patch.paramId to patch.value) }
                    val nextJsParams = if (engineId.startsWith("js:")) {
                        runCatching { JSONObject(jsParams).put(patch.paramId, patch.value).toString() }.getOrDefault(jsParams)
                    } else jsParams
                    copy(pluginParams = nextPluginParams, jsParams = nextJsParams)
                }
            }
        }
        is TrajectoryToolPatch.Tool -> {
            if (solid || !hasBrush) null
            else {
                val normalized = normalizeTrajectoryToolMode(patch.mode)
                if (toolMode == normalized && eraser == (normalized == ToolMode.ERASER)) this
                else copy(toolMode = normalized, eraser = normalized == ToolMode.ERASER)
            }
        }
        is TrajectoryToolPatch.Surface -> {
            if (solid || !hasBrush) null
            else {
                val v = patch.index.coerceIn(0, 9)
                if (surface == v) this else copy(surface = v)
            }
        }
        is TrajectoryToolPatch.Pressure -> {
            if (solid || !hasBrush) null
            else {
                val low = patch.min.coerceIn(0, 99)
                val high = patch.max.coerceIn(low + 1, 100)
                if (pressureCurve == patch.curve && pressureMin == low && pressureMax == high) this
                else copy(pressureCurve = patch.curve, pressureMin = low, pressureMax = high)
            }
        }
        is TrajectoryToolPatch.BindCurve -> {
            if (solid || !hasBrush) null
            else if (patch.ownerEngineId != null && engineId != patch.ownerEngineId) null
            else {
                val nextCurves = curves.filterNot { it.first.target.id == patch.binding.target.id } +
                    (patch.binding to patch.curve)
                if (nextCurves == curves) this else copy(curves = nextCurves)
            }
        }
        is TrajectoryToolPatch.UnbindCurve -> {
            if (solid || !hasBrush) null
            else if (patch.ownerEngineId != null && engineId != patch.ownerEngineId) null
            else {
                val nextCurves = curves.filterNot { it.first.target.id == patch.targetId }
                if (nextCurves.size == curves.size) this else copy(curves = nextCurves)
            }
        }
        is TrajectoryToolPatch.FullBrush -> {
            if (solid || !patch.snapshot.hasBrush) null
            else patch.snapshot.copy(
                color = if (patch.applyColor) patch.snapshot.color else color,
                seed = seed,
                reversed = reversed,
                scaleWidth = scaleWidth,
            )
        }
    }

    fun toJson() = JSONObject().put("name", name).put("color", color).put("params", JSONArray(params))
        .put("surface", surface).put("seed", seed)
        .put("reversed", reversed).put("scaleWidth", scaleWidth).put("hasBrush", hasBrush)
        .put("engine", engineId).put("parameters", JSONArray().also { array -> pluginParams.forEach { (id, value) ->
            array.put(JSONObject().put("id", id).put("value", value))
        } }).put("jsCode", jsCode).put("jsParams", jsParams).put("jsSpacing", jsSpacing.toDouble())
        .put("eraser", isEraser).put("toolMode", toolMode.name)
        .put("jsDefinition", jsDefinition)
        .put("shape", shape).put("texture", texture).put("customShape", customShape).put("customTexture", customTexture)
        .put("pressureMin", pressureMin).put("pressureMax", pressureMax).put("pressureCurve", pressureCurve)
        .put("curves", JSONArray().also { array -> curves.forEach { (binding, curve) ->
            array.put(binding.toJson().put("curve", curve.toJson()))
        } })

    companion object {
        fun supported(engine: EsenhoEngine) = engine.activeModel != null

        fun solid(engine: EsenhoEngine) = TrajectoryAppearance(
            name = "Sólido",
            color = engine.currentColor,
            params = listOf(0, 0, (engine.brushOpacity * 100).roundToInt().coerceIn(0, 100)),
            surface = 0,
            seed = 0,
            shape = "",
            texture = "",
            customShape = "",
            customTexture = "",
            pressureMin = 0,
            pressureMax = 100,
            pressureCurve = "linear",
            curves = emptyList(),
            hasBrush = false,
            toolMode = ToolMode.BRUSH,
        )

        fun capture(engine: EsenhoEngine): TrajectoryAppearance? {
            if (!supported(engine)) return null
            val model = engine.activeModel ?: return null
            val preset = engine.brushSettings ?: return null
            val config = preset.dynamicConfig
            val curves = engine.brushCurves.bindings.filter { it.enabled && engine.supportsCurveTarget(it.target) }
                .mapNotNull { b -> engine.brushCurves.curves.find { it.id == b.curveId }?.let { b to it } }
            val params = List(78) {
                when {
                    it == 14 || it == 18 -> 0
                    model.id == "parametric" || BrushParameterScope.isCommon(it) -> engine.getPresetParam(it)
                    // Procedural controls must not inherit settings from the previous brush.
                    it == 3 || it == 7 || it == 17 || it == 21 -> 100
                    else -> 0
                }
            }
            val script = engine.selectedJsBrush
            val toolMode = normalizeTrajectoryToolMode(engine.currentTool)
            return TrajectoryAppearance(
                name = engine.activeBrushDisplayName,
                color = engine.currentColor,
                params = params,
                surface = engine.drawingSurface,
                seed = kotlin.random.Random.nextInt(),
                shape = preset.shape,
                texture = preset.texture,
                customShape = preset.customShapeAsset,
                customTexture = preset.customTextureAsset,
                pressureMin = config.optInt("pressure_min", 0),
                pressureMax = config.optInt("pressure_max", 100),
                pressureCurve = config.optString("pressure_curve", "linear"),
                curves = curves,
                engineId = model.id,
                pluginParams = model.params.map { it.id to it.currentVal },
                jsCode = script?.code.orEmpty(),
                jsParams = script?.valuesFor(model)?.toString() ?: "{}",
                jsSpacing = script?.spacing ?: model.spacing,
                eraser = toolMode == ToolMode.ERASER,
                jsDefinition = if (script != null) model.trajectoryJsDefinition() else "",
                toolMode = toolMode,
            )
        }

        fun fromJson(json: JSONObject): TrajectoryAppearance {
            val params = json.getJSONArray("params")
            val curves = json.optJSONArray("curves") ?: JSONArray()
            val hasBrush = json.optBoolean("hasBrush", true)
            val parameters = json.optJSONArray("parameters") ?: JSONArray()
            val legacyEraser = json.optBoolean("eraser")
            val rawTool = json.optString("toolMode", "")
            val parsedTool = if (rawTool.isNotEmpty()) {
                normalizeTrajectoryToolMode(
                    runCatching { ToolMode.valueOf(rawTool) }
                        .getOrDefault(if (legacyEraser) ToolMode.ERASER else ToolMode.BRUSH)
                )
            } else if (legacyEraser) ToolMode.ERASER else ToolMode.BRUSH
            return TrajectoryAppearance(
                name = json.getString("name"),
                color = json.getInt("color"),
                params = List(if (hasBrush) 78 else 3) { params.optInt(it) },
                surface = json.optInt("surface").coerceIn(0, 9),
                seed = json.optInt("seed"),
                shape = json.optString("shape", "circle"),
                texture = json.optString("texture", "none"),
                customShape = json.optString("customShape"),
                customTexture = json.optString("customTexture"),
                pressureMin = json.optInt("pressureMin"),
                pressureMax = json.optInt("pressureMax", 100),
                pressureCurve = json.optString("pressureCurve", "linear"),
                curves = List(curves.length()) {
                    curves.getJSONObject(it).let { entry ->
                        BrushParameterCurve.fromJson(entry) to SavedBrushCurve.fromJson(entry.getJSONObject("curve"))
                    }
                },
                reversed = json.optBoolean("reversed"),
                scaleWidth = json.optBoolean("scaleWidth"),
                hasBrush = hasBrush,
                engineId = json.optString("engine", "parametric"),
                pluginParams = List(parameters.length()) {
                    parameters.getJSONObject(it).let { p -> p.getString("id") to p.getInt("value") }
                },
                jsCode = json.optString("jsCode"),
                jsParams = json.optString("jsParams", "{}"),
                jsSpacing = json.optDouble("jsSpacing", .12).toFloat().coerceIn(.02f, 1f),
                eraser = parsedTool == ToolMode.ERASER,
                jsDefinition = json.optString("jsDefinition"),
                toolMode = parsedTool,
            )
        }
    }
}

private val EMPTY_STRING_ARRAY = emptyArray<String>()
internal val TRAJECTORY_CURVE_FLAG_PAIRS = intArrayOf(1, 39, 4, 40, 2, 77)

internal fun parsePressureExponent(curve: String): Float =
    curve.toFloatOrNull()?.takeIf { it.isFinite() }?.coerceIn(.05f, 8f) ?: 1f

internal fun mappedPressure(pressure: Float, min: Int, max: Int, curve: String, parsedExp: Float): Float {
    val low = min.coerceIn(0, 99) / 100f
    val high = max.coerceIn(min.coerceIn(0, 99) + 1, 100) / 100f
    val p = (((pressure * 1000).roundToInt().coerceIn(1, 1000) / 1000f - low) / (high - low)).coerceIn(0f, 1f)
    val mapped = when (curve) {
        "linear" -> p
        "soft" -> p.pow(.6f)
        "hard" -> p.pow(1.8f)
        "s-curve", "sigmoid" -> p * p * (3 - 2 * p)
        else -> if (parsedExp == 1f) p else p.pow(parsedExp)
    }
    return (mapped * 1000).roundToInt().toFloat()
}

internal data class TrajectoryPreparedPaint(
    val points: FloatArray,
    val changes: IntArray,
    val minX: Float, val minY: Float, val maxX: Float, val maxY: Float,
    val maxSize: Int, val maxScatter: Int,
)

/** Shared effective sample preparation for ordered recording and transient previews. */
internal fun VectorTrajectoryObject.prepareRecordedPaint(
    engine: EsenhoEngine,
    style: TrajectoryAppearance,
    dynamicsOverride: TrajectoryDynamics? = null,
): TrajectoryPreparedPaint? {
    if (!style.hasBrush || !usesBrushAppearance) return null
    val hatch = applyMode == VectorTrajectoryApplyMode.BRUSH_FILL
    val dynamics = dynamicsOverride ?: stroke?.settings?.dynamics ?: TrajectoryDynamics()
    val paths = if (hatch) previewFillLines() else samplePaintContours(dynamics)
    val lines = paths.filter { it.isNotEmpty() }.map { if (style.reversed) it.asReversed() else it }
    if (lines.isEmpty()) return null
    val params = style.params.toIntArray()
    val pluginValues = style.pluginParams.map { it.second }.toMutableList()
    val inputs = BrushCurveInputs().apply { setCanvasAndColor(engine.width.toFloat(), engine.height.toFloat(), style.color) }
    val points = FloatArray(lines.sumOf { it.size + 1 } * 4)
    val changes = ArrayList<Int>()
    var index = 0
    var maxSize = 1
    var maxScatter = 0
    fun change(id: Int, value: Int) {
        if (id >= 10000) {
            val slot = id - 10000
            if (slot !in pluginValues.indices || (index != 0 && pluginValues[slot] == value)) return
            pluginValues[slot] = value
            changes.add(index); changes.add(id); changes.add(value)
            return
        }
        val v = when (id) {
            1 -> value.coerceIn(1, 100).also { maxSize = max(maxSize, it) }
            8 -> value.coerceIn(0, 200).also { maxScatter = max(maxScatter, it) }
            5, 17 -> value.coerceIn(1, 500)
            else -> value
        }
        if (index != 0 && params[id] == v) return
        params[id] = v
        changes.add(index); changes.add(id); changes.add(v)
    }
    change(18, engine.trajectoryAsset(style.texture, style.customTexture, true))
    change(14, engine.trajectoryAsset(style.shape, style.customShape, false))
    for (id in 1..77) if (id !in 14..15 && id != 18 && id !in 35..38 && id !in 43..49) change(id, params[id])
    pluginValues.toList().forEachIndexed { slot, value -> change(10000 + slot, value) }
    var hasSizeCurve = false
    for (ci in style.curves.indices) {
        if (style.curves[ci].first.enabled && style.curves[ci].first.target.id == 1) { hasSizeCurve = true; break }
    }
    for (fi in TRAJECTORY_CURVE_FLAG_PAIRS.indices step 2) {
        val targetId = TRAJECTORY_CURVE_FLAG_PAIRS[fi]
        val flagId = TRAJECTORY_CURVE_FLAG_PAIRS[fi + 1]
        var hasTarget = false
        var hasFlag = false
        for (ci in style.curves.indices) {
            if (!style.curves[ci].first.enabled) continue
            val cid = style.curves[ci].first.target.id
            if (cid == targetId) hasTarget = true
            else if (cid == flagId) hasFlag = true
        }
        if (hasTarget && !hasFlag) change(flagId, 0)
    }
    var low = style.pressureMin
    var high = style.pressureMax
    var pressureCurve = style.pressureCurve
    var pressureExp = if (pressureCurve == "linear" || pressureCurve == "soft" || pressureCurve == "hard" ||
        pressureCurve == "s-curve" || pressureCurve == "sigmoid") 1f else parsePressureExponent(pressureCurve)
    val metrics = TrajectoryMetrics(lines)
    val width = dynamics.takeIf { !hatch && !closed && it.shapesWidth }
    val uniform = width?.profile == TrajectoryProfile.UNIFORM
    val hasWidthAdjust = width != null || (!hatch && widthProfile != null)
    lines.forEachIndexed { lineIndex, line ->
        val path = if (style.curves.isNotEmpty() || (lineIndex == 0 && hasWidthAdjust)) metrics.path(lineIndex) else null
        line.forEachIndexed { i, pt ->
            var size = style.params[1]
            if (style.curves.isNotEmpty()) {
                checkNotNull(path).at(i, inputs::setTrajectoryMetrics)
                if (i == 0) inputs.begin(pt.x, pt.y, pt.pressure, 0f, 0f, 0.0)
                else inputs.event(pt.x, pt.y, pt.pressure, 0f, 0f, path.lengths[i] / 240.0)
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
                    val value = binding.evaluate(inputs, curve, base.toFloat()).roundToInt()
                    val option = target.options.getOrNull(value)
                    when (id) {
                        -2001 -> low = value
                        -2002 -> high = value
                        -2003 -> {
                            val nextCurve = option ?: style.pressureCurve
                            if (nextCurve != pressureCurve) {
                                pressureCurve = nextCurve
                                pressureExp = if (nextCurve == "linear" || nextCurve == "soft" || nextCurve == "hard" ||
                                    nextCurve == "s-curve" || nextCurve == "sigmoid") 1f else parsePressureExponent(nextCurve)
                            }
                        }
                        1 -> size = value
                        -3001 -> if (option != null) change(14, engine.trajectoryAsset(option, "", false))
                        -3002 -> if (option != null) {
                            change(18, engine.trajectoryAsset(option, "", true)); change(13, if (option == "none") 0 else 1)
                        }
                        in 1..13, 16, 17, in 19..34, in 39..42, in 50..77 -> change(id, value)
                        in 10000..Int.MAX_VALUE -> change(id, value)
                    }
                }
            }
            if (uniform) {
                change(39, 0)
            }
            if (lineIndex == 0 && hasWidthAdjust) {
                val t = checkNotNull(path).lengths[i] / path.lengths.last().coerceAtLeast(.001f)
                val local = if (hatch) 1f else widthProfile?.at(if (style.reversed) 1f - t else t) ?: 1f
                size = (size * (width?.widthAt(t) ?: 1f) * local).roundToInt()
            }
            if (hasWidthAdjust || hasSizeCurve) change(1, size)
            points[index * 4] = pt.x; points[index * 4 + 1] = pt.y
            points[index * 4 + 2] = mappedPressure(pt.pressure, low, high, pressureCurve, pressureExp)
            points[index * 4 + 3] = if (i == 0) 0f else 1f
            index++
        }
        points.copyInto(points, index * 4, (index - 1) * 4, index * 4)
        points[index++ * 4 + 3] = 2f
    }
    return TrajectoryPreparedPaint(points, changes.toIntArray(), metrics.minX, metrics.minY, metrics.maxX, metrics.maxY, maxSize, maxScatter)
}

/** Materialize this object at its position in the recorded layer log. */
internal fun VectorTrajectoryObject.applyAppearanceToLayer(
    engine: EsenhoEngine,
    styleOverride: TrajectoryAppearance? = null,
    dynamicsOverride: TrajectoryDynamics? = null,
): Boolean = engine.recordTrajectoryApplication(this, styleOverride ?: appearance ?: engine.currentTrajectoryAppearance(this), dynamicsOverride)

internal fun VectorTrajectoryObject.renderAppearancePreviewToLayer(
    engine: EsenhoEngine,
    styleOverride: TrajectoryAppearance? = null,
    dynamicsOverride: TrajectoryDynamics? = null,
): Boolean {
    val style = styleOverride ?: appearance ?: engine.currentTrajectoryAppearance(this) ?: return false
    fun drawFill(bitmap: Bitmap, x: Int, y: Int, argb: Int) {
        val canvas = Canvas(bitmap)
        canvas.concat(Matrix().apply { postTranslate(-x.toFloat(), -y.toFloat()) })
        canvas.drawPath(toPath(), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = argb })
    }
    if (applyMode == VectorTrajectoryApplyMode.SOLID_FILL) {
        val b = bounds()
        val x = floor(b.left).toInt().coerceAtLeast(0)
        val y = floor(b.top).toInt().coerceAtLeast(0)
        val w = ceil(b.right).toInt().coerceAtMost(engine.width) - x
        val h = ceil(b.bottom).toInt().coerceAtMost(engine.height) - y
        if (w <= 0 || h <= 0) return false
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        return try {
            val alpha = ((style.color ushr 24) * style.params.getOrElse(2) { 100 }.coerceIn(0, 100) + 50) / 100
            drawFill(bitmap, x, y, (style.color and 0xffffff) or (alpha shl 24))
            EsenhoNativeBridge.nativeApplyTrajectoryFill(bitmap, engine.toNativeColor(style.color), x, y)
        } finally {
            bitmap.recycle()
        }
    }
    val prepared = prepareRecordedPaint(engine, style, dynamicsOverride) ?: return false
    val points = prepared.points.copyOf()
    val hatch = applyMode == VectorTrajectoryApplyMode.BRUSH_FILL
    // Plugin kernels can draw beyond the nominal tip radius and use canvas coordinates.
    val fullCanvas = style.engineId != "parametric" || style.needsBackdrop
    val padding = prepared.maxSize * (2f + prepared.maxScatter / 100f) + 4f
    val x = if (fullCanvas) 0 else floor(prepared.minX - padding).toInt().coerceAtLeast(0)
    val y = if (fullCanvas) 0 else floor(prepared.minY - padding).toInt().coerceAtLeast(0)
    val w = if (fullCanvas) engine.width else ceil(prepared.maxX + padding).toInt().coerceAtMost(engine.width) - x
    val h = if (fullCanvas) engine.height else ceil(prepared.maxY + padding).toInt().coerceAtMost(engine.height) - y
    if (w <= 0 || h <= 0) return false
    for (i in points.indices step 4) {
        points[i] = points[i] - x; points[i + 1] = points[i + 1] - y
    }
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val clip = hatch && fillConfig.autoClip
    val clipMask = if (clip && style.needsBackdrop) Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
        drawFill(it, x, y, -1)
    } else null
    if (clip && !style.needsBackdrop) drawFill(bitmap, x, y, -1)
    val pluginNames = if (style.pluginParams.isEmpty()) EMPTY_STRING_ARRAY else Array(style.pluginParams.size) { style.pluginParams[it].first }
    return try {
        EsenhoNativeBridge.nativeTrajectoryStroke(
            bitmap, engine.toNativeColor(style.color), style.seed, style.surface,
            style.engineId, style.jsCode.takeIf { it.isNotEmpty() }?.let { "(\n$it\n)" },
            style.jsParams, style.jsSpacing, pluginNames, points, prepared.changes,
            x, y, clip, style.needsBackdrop, clipMask, style.isEraser, style.nativeBrushType,
        )
    } finally {
        clipMask?.recycle()
        bitmap.recycle()
    }
}
