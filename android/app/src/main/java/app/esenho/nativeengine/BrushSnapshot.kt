package app.esenho.nativeengine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import kotlin.math.*
import org.json.JSONArray
import org.json.JSONObject

internal fun normalizeBrushToolMode(mode: ToolMode): ToolMode = when (mode) {
    ToolMode.ERASER, ToolMode.SMUDGE, ToolMode.BLEND -> mode
    else -> ToolMode.BRUSH
}

// Persist parameter IDs and asset names, never native slots or live preset references.
data class BrushSnapshot(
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

    fun withToolMode(mode: ToolMode): BrushSnapshot {
        val normalized = normalizeBrushToolMode(mode)
        return copy(toolMode = normalized, eraser = normalized == ToolMode.ERASER)
    }

    fun scaled(factor: Float): BrushSnapshot {
        if (!hasBrush || !scaleWidth) return this
        val size = (params[1] * factor).roundToInt().coerceIn(1, 100)
        return if (size == params[1]) this else copy(params = params.toMutableList().apply { set(1, size) })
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

        fun solid(engine: EsenhoEngine) = BrushSnapshot(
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

        fun capture(engine: EsenhoEngine): BrushSnapshot? {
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
            val toolMode = normalizeBrushToolMode(engine.currentTool)
            return BrushSnapshot(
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
                jsDefinition = if (script != null) model.snapshotJsDefinition() else "",
                toolMode = toolMode,
            )
        }

        fun fromJson(json: JSONObject): BrushSnapshot {
            val params = json.getJSONArray("params")
            val curves = json.optJSONArray("curves") ?: JSONArray()
            val hasBrush = json.optBoolean("hasBrush", true)
            val parameters = json.optJSONArray("parameters") ?: JSONArray()
            val legacyEraser = json.optBoolean("eraser")
            val rawTool = json.optString("toolMode", "")
            val parsedTool = if (rawTool.isNotEmpty()) {
                normalizeBrushToolMode(
                    runCatching { ToolMode.valueOf(rawTool) }
                        .getOrDefault(if (legacyEraser) ToolMode.ERASER else ToolMode.BRUSH)
                )
            } else if (legacyEraser) ToolMode.ERASER else ToolMode.BRUSH
            return BrushSnapshot(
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

