package app.esenho.nativeengine

import org.json.JSONArray
import org.json.JSONObject

data class BrushParamModel(
    val name: String,
    val min: Int,
    val max: Int,
    val defaultVal: Int,
    val unit: String,
    var currentVal: Int,
    val id: String = name,
)

private fun presetEngine(id: String) = when (id.lowercase()) {
    "", "default", "classic", "dynamic", "mypaint" -> "parametric"
    else -> id
}

data class BrushPresetModel(
    val id: String,
    var name: String,
    var desc: String,
    var category: String,
    var isCustom: Boolean = false,
    var shape: String = "circle",
    var shapeId: Int = 0,
    var customShapeAsset: String = "",
    var customTextureAsset: String = "",
    var size: Int = 16,
    var opacity: Int = 100,
    var hardness: Int = 100,
    var flow: Int = 100,
    var spacing: Int = 5,
    var tolerance: Int = 32,
    var roundness: Int = 100,
    var angle: Int = 0,
    var smoothing: Int = 15,
    var midpoint: Int = 50,
    var scatter: Int = 0,
    var grain: Int = 0,
    var texMode: Int = 0,
    var texture: String = "",
    var textureScale: Int = 100,
    var textureContrast: Int = 100,
    var texScaleWithSize: Int = 0,
    var texAngle: Int = 0,
    var autoRotate: Int = 0,
    var velocity: Int = 0,
    var taperIn: Int = 0,
    var taperOut: Int = 0,
    var fade: Int = 0,
    var sizeJitter: Int = 0,
    var angleJitter: Int = 0,
    var opacityJitter: Int = 0,
    var colorJitter: Int = 0,
    var dabBlend: Int = 0,
    var subpixel: Int = 1,
    var smudge: Int = 0,
    var wetness: Int = 0,
    var depletion: Int = 0,
    var colorPickup: Int = 0,
    var pressureSize: Int = 1,
    var pressureFlow: Int = 1,
    var tiltAngle: Int = 0,
    var buildup: Int = 0,
    var water: Int = 0,
    var bleed: Int = 0,
    var granulation: Int = 0,
    var fringe: Int = 0,
    var pigmentMode: Int = 0,
    var impasto: Int = 0,
    var dryingRate: Int = 0,
    var mode: Int = 0,
    var eraser: Int = 0,
    var color: String = "",
    var engine: String = "parametric",
    var pluginState: JSONObject? = null,
    var dynamicConfig: JSONObject = JSONObject(),
    var realismConfig: JSONObject = JSONObject(),
    var curveBindings: List<BrushParameterCurve> = emptyList()
) {
    fun toJson(): JSONObject {
        val obj = JSONObject()
        obj.put("id", id)
        obj.put("name", name)
        obj.put("desc", desc)
        obj.put("category", category)
        obj.put("isCustom", isCustom)
        obj.put("shape", shape)
        obj.put("shape_id", shapeId)
        obj.put("custom_shape_asset", customShapeAsset)
        obj.put("custom_texture_asset", customTextureAsset)
        obj.put("size", size)
        obj.put("opacity", opacity)
        obj.put("hardness", hardness)
        obj.put("flow", flow)
        obj.put("spacing", spacing)
        obj.put("tolerance", tolerance)
        obj.put("roundness", roundness)
        obj.put("angle", angle)
        obj.put("smoothing", smoothing)
        obj.put("midpoint", midpoint)
        obj.put("scatter", scatter)
        obj.put("grain", grain)
        obj.put("tex_mode", texMode)
        obj.put("texture", texture)
        obj.put("texture_scale", textureScale)
        obj.put("texture_contrast", textureContrast)
        obj.put("tex_scale_with_size", texScaleWithSize)
        obj.put("tex_angle", texAngle)
        obj.put("auto_rotate", autoRotate)
        obj.put("velocity", velocity)
        obj.put("taper_in", taperIn)
        obj.put("taper_out", taperOut)
        obj.put("fade", fade)
        obj.put("size_jitter", sizeJitter)
        obj.put("angle_jitter", angleJitter)
        obj.put("opacity_jitter", opacityJitter)
        obj.put("color_jitter", colorJitter)
        obj.put("dab_blend", dabBlend)
        obj.put("subpixel", subpixel)
        obj.put("smudge", smudge)
        obj.put("wetness", wetness)
        obj.put("depletion", depletion)
        obj.put("color_pickup", colorPickup)
        obj.put("pressure_size", pressureSize)
        obj.put("pressure_flow", pressureFlow)
        obj.put("tilt_angle", tiltAngle)
        obj.put("buildup", buildup)
        obj.put("water", water)
        obj.put("bleed", bleed)
        obj.put("granulation", granulation)
        obj.put("fringe", fringe)
        obj.put("pigment_mode", pigmentMode)
        obj.put("impasto", impasto)
        obj.put("drying_rate", dryingRate)
        obj.put("mode", mode)
        obj.put("eraser", eraser)
        obj.put("color", color)
        obj.put("engine", engine)
        pluginState?.let { obj.put("plugin_state", JSONObject(it.toString())) }
        obj.put("curve_bindings", JSONArray().also { arr -> curveBindings.forEach { arr.put(it.toJson()) } })
        val realismKeys = realismConfig.keys()
        while (realismKeys.hasNext()) {
            val key = realismKeys.next()
            obj.put(key, realismConfig.opt(key))
        }
        val dynKeys = dynamicConfig.keys()
        while (dynKeys.hasNext()) {
            val key = dynKeys.next()
            if (!obj.has(key)) obj.put(key, dynamicConfig.opt(key))
        }
        return obj
    }

    companion object {
        fun fromJson(obj: JSONObject): BrushPresetModel {
            return BrushPresetModel(
                id = obj.optString("id", "custom_${System.currentTimeMillis()}"),
                name = obj.optString("name", "Custom Preset"),
                desc = obj.optString("desc", ""),
                category = obj.optString("category", "Personalizado"),
                isCustom = obj.optBoolean("isCustom", true),
                shape = obj.optString("shape", "circle"),
                shapeId = obj.optInt("shape_id", 0),
                customShapeAsset = obj.optString("custom_shape_asset", ""),
                customTextureAsset = obj.optString("custom_texture_asset", ""),
                size = obj.optInt("size", 16),
                opacity = obj.optInt("opacity", 100),
                hardness = obj.optInt("hardness", 100),
                flow = obj.optInt("flow", 100),
                spacing = obj.optInt("spacing", 5),
                tolerance = obj.optInt("tolerance", 32),
                roundness = obj.optInt("roundness", 100),
                angle = obj.optInt("angle", 0),
                smoothing = obj.optInt("smoothing", 15),
                midpoint = obj.optInt("midpoint", 50),
                scatter = obj.optInt("scatter", 0),
                grain = obj.optInt("grain", 0),
                texMode = obj.optInt("tex_mode", 0),
                texture = obj.optString("texture", ""),
                textureScale = obj.optInt("texture_scale", 100),
                textureContrast = obj.optInt("texture_contrast", 100),
                texScaleWithSize = obj.optInt("tex_scale_with_size", 0),
                texAngle = obj.optInt("tex_angle", 0),
                autoRotate = obj.optInt("auto_rotate", 0),
                velocity = obj.optInt("velocity", 0),
                taperIn = obj.optInt("taper_in", 0),
                taperOut = obj.optInt("taper_out", 0),
                fade = obj.optInt("fade", 0),
                sizeJitter = obj.optInt("size_jitter", 0),
                angleJitter = obj.optInt("angle_jitter", 0),
                opacityJitter = obj.optInt("opacity_jitter", 0),
                colorJitter = obj.optInt("color_jitter", 0),
                dabBlend = obj.optInt("dab_blend", 0),
                subpixel = obj.optInt("subpixel", 1),
                smudge = obj.optInt("smudge", 0),
                wetness = obj.optInt("wetness", 0),
                depletion = obj.optInt("depletion", 0),
                colorPickup = obj.optInt("color_pickup", 0),
                pressureSize = obj.optInt("pressure_size", 1),
                pressureFlow = obj.optInt("pressure_flow", 1),
                tiltAngle = obj.optInt("tilt_angle", 0),
                buildup = obj.optInt("buildup", 0),
                water = obj.optInt("water", 0),
                bleed = obj.optInt("bleed", 0),
                granulation = obj.optInt("granulation", 0),
                fringe = obj.optInt("fringe", 0),
                pigmentMode = obj.optInt("pigment_mode", 0),
                impasto = obj.optInt("impasto", 0),
                dryingRate = obj.optInt("drying_rate", 0),
                mode = obj.optInt("mode", 0),
                eraser = obj.optInt("eraser", 0),
                color = obj.optString("color", ""),
                engine = presetEngine(obj.optString("engine")),
                pluginState = obj.optJSONObject("plugin_state")?.let { JSONObject(it.toString()) },
                realismConfig = brushRealismConfig(obj),
                curveBindings = readBrushParameterCurves(obj.optJSONArray("curve_bindings")),
                dynamicConfig = JSONObject().also { config ->
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        if (key.startsWith("pressure_")) config.put(key, obj.opt(key))
                    }
                }
            )
        }
    }
}

data class BrushModel(
    val id: String,
    val title: String,
    val category: String,
    val spacing: Float,
    val minRadius: Float,
    val maxRadius: Float,
    val params: List<BrushParamModel>,
    val curveBindings: List<BrushParameterCurve> = emptyList()
) {
    fun withSettings(saved: JSONObject?): BrushModel {
        val values = saved?.optJSONArray("params")
        val named = saved?.optJSONObject("parameters")
        return copy(params = params.mapIndexed { index, param ->
            val value = named?.optInt(param.id, param.defaultVal)
                ?: values?.optInt(index, param.defaultVal) ?: param.defaultVal
            param.copy(currentVal = value.coerceIn(param.min, param.max))
        })
    }
}
