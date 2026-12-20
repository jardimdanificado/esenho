package app.esenho.nativeengine

import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/** Loaded WebAssembly brush module metadata and bytes. */
class WasmBrushDef(
    val id: String,
    val title: String,
    val category: String,
    val spacing: Float,
    val minRadius: Float,
    val maxRadius: Float,
    val params: List<BrushParamModel>,
    val bytes: ByteArray,
    val infoJson: JSONObject,
    val sourcePath: String = "",
) {
    fun paramValues(): IntArray = IntArray(params.size) { i -> params[i].currentVal }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("title", title)
        .put("category", category)
        .put("spacing", spacing.toDouble())
        .put("minRadius", minRadius.toDouble())
        .put("maxRadius", maxRadius.toDouble())
        .put("sourcePath", sourcePath)
        .put("contextVersion", infoJson.optInt("contextVersion", 1))
        .put(
            "params",
            JSONArray().also { arr ->
                params.forEach { p ->
                    arr.put(
                        JSONObject()
                            .put("id", p.id)
                            .put("name", p.name)
                            .put("label", p.label)
                            .put("type", p.type)
                            .put("min", p.min)
                            .put("max", p.max)
                            .put("default", p.defaultVal)
                            .put("value", p.currentVal)
                            .put("unit", p.unit)
                    )
                }
            }
        )

    companion object {
        fun fromBytes(bytes: ByteArray, sourcePath: String = "", fallbackId: String? = null, manifestJson: JSONObject? = null): WasmBrushDef {
            val raw = EsenhoNativeBridge.nativeWasmBrushInspect(bytes).toString(Charsets.UTF_8)
            val parsed = JSONObject(raw)
            if (parsed.has("error")) throw IllegalArgumentException(parsed.getString("error"))
            val info = JSONObject(parsed.toString())
            if (manifestJson != null) {
                val keys = manifestJson.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    info.put(key, manifestJson.get(key))
                }
            }
            val rawName = info.optString("id").takeIf { it.isNotBlank() }
                ?: info.optString("name").takeIf { it.isNotBlank() }
                ?: fallbackId
                ?: sourcePath.takeIf { it.isNotBlank() }?.let { File(it).nameWithoutExtension }
                ?: "wasm_brush"
            val title = info.optString("title", rawName)
            val category = info.optString("category", "WASM")
            val spacing = info.optDouble("spacing", 0.08).toFloat().coerceIn(0.02f, 1.0f)
            val minRadius = info.optDouble("minRadius", 1.0).toFloat()
            val maxRadius = info.optDouble("maxRadius", 120.0).toFloat()
            val arr = info.optJSONArray("params") ?: JSONArray()
            val params = List(arr.length()) { BrushParamModel.fromJson(arr.getJSONObject(it)) }
            return WasmBrushDef(
                id = rawName,
                title = title,
                category = category,
                spacing = spacing,
                minRadius = minRadius,
                maxRadius = maxRadius,
                params = params,
                bytes = bytes.copyOf(),
                infoJson = info,
                sourcePath = sourcePath,
            )
        }
    }
}

/** Embedded wasm3 runtime bridge for live WASM brush strokes and previews. */
class WasmBrushRuntime(private val engine: EsenhoEngine) {
    var error: String? = null
        private set

    fun beginStroke(brush: WasmBrushDef) {
        val mode = when (engine.currentTool) {
            ToolMode.SMUDGE -> 1
            ToolMode.BLEND -> 2
            else -> 0
        }
        EsenhoNativeBridge.nativeBrushSetType(mode)
        error = EsenhoNativeBridge.nativeWasmBrushBegin(brush.bytes, brush.spacing, brush.paramValues())
            ?.decodeToString()
    }

    fun segment(phase: Int, x: Float, y: Float, pressure: Float, tx: Int, ty: Int) {
        if (error != null) return
        error = EsenhoNativeBridge.nativeWasmBrushSegment(
            phase, x, y, pressure, tx, ty,
            engine.currentColor, engine.currentTool == ToolMode.ERASER
        )?.decodeToString()
    }

    fun setParam(index: Int, value: Int) {
        EsenhoNativeBridge.nativeWasmBrushSetParam(index, value)
    }

    fun cancel() {
        EsenhoNativeBridge.nativeWasmBrushCancel()
    }

    fun evaluatePreview(brush: WasmBrushDef, color: Int = engine.currentColor): Pair<IntArray?, String?> {
        val pixels = EsenhoNativeBridge.nativeWasmBrushPreview(brush.bytes, color, brush.spacing, brush.paramValues())
        return pixels to if (pixels == null) "Falha ao gerar preview do brush WASM" else null
    }
}
