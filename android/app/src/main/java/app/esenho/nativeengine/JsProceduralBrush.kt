package app.esenho.nativeengine

import java.util.UUID
import org.json.JSONObject

data class JsProceduralBrushDef(
    val id: String = "js_${UUID.randomUUID().toString().take(8)}",
    var title: String = "Pincel JS",
    var code: String = DEFAULT_JS_BRUSH_CODE,
    var spacing: Float = 0.12f,
    val params: JSONObject = JSONObject(),
) {
    fun model(): BrushModel {
        val declaration = params.optJSONObject("\$brush") ?: JSONObject()
        val model = BrushModel.fromJson(declaration, "js:$id", title, spacing = spacing)
        require(!model.editor.curated) { "Fonte de presets reservada" }
        return model
    }

    fun valuesFor(model: BrushModel): JSONObject {
        val values = JSONObject(params.toString())
        values.remove("\$brush")
        model.params.forEach { values.put(it.id, it.currentVal) }
        return values
    }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("title", title)
        .put("code", code)
        .put("spacing", spacing.toDouble())
        .put("params", params)

    companion object {
        fun fromJson(json: JSONObject): JsProceduralBrushDef = JsProceduralBrushDef(
            id = json.optString("id", "js_${UUID.randomUUID().toString().take(8)}"),
            title = json.optString("title", "Pincel JS"),
            code = json.optString("code", DEFAULT_JS_BRUSH_CODE),
            spacing = json.optDouble("spacing", 0.12).toFloat().coerceIn(0.02f, 1.0f),
            params = json.optJSONObject("params") ?: JSONObject(),
        )
    }
}

const val DEFAULT_JS_BRUSH_CODE = """// Retorne { renderDab(surface, cx, cy, radius, pressure, angle, speed, color, isEraser) }
({
  renderDab(surface, cx, cy, radius, pressure, angle, speed, color, isEraser) {
    const r = Math.max(1, radius * (0.3 + 0.7 * pressure));
    const count = surface.params.count ?? 6;
    for (let i = 0; i < count; i++) {
      const a = (i / count) * Math.PI * 2 + angle * 0.05;
      const dist = r * 0.45;
      surface.fillCircle(cx + Math.cos(a) * dist, cy + Math.sin(a) * dist, r * 0.35, color, 0.55 * pressure);
    }
  }
})"""

val JS_BRUSH_PRESETS = listOf(
    "Partículas Orgânicas" to DEFAULT_JS_BRUSH_CODE,
    "Caligrafia Angular" to """({
  renderDab(surface, cx, cy, radius, pressure, angle, speed, color) {
    const rad = (angle + 35) * Math.PI / 180;
    const len = radius * (0.4 + 0.8 * pressure);
    const dx = Math.cos(rad) * len;
    const dy = Math.sin(rad) * len;
    surface.strokeLine(cx - dx, cy - dy, cx + dx, cy + dy, Math.max(1.5, radius * 0.25), color, 0.85);
  }
})""",
    "Spray Pontilhista" to """({
  renderDab(surface, cx, cy, radius, pressure, angle, speed, color) {
    const dots = Math.max(4, Math.round(radius * 0.9));
    for (let i = 0; i < dots; i++) {
      const a = surface.random() * Math.PI * 2;
      const d = Math.sqrt(surface.random()) * radius;
      surface.fillCircle(cx + Math.cos(a) * d, cy + Math.sin(a) * d, 1.4, color, 0.7 * pressure);
    }
  }
})""",
)

/**
 * QuickJS-powered procedural brush runner for Android and Desktop.
 */
class JsProceduralBrushRuntime(private val engine: EsenhoEngine) {
    private fun JsProceduralBrushDef.source() = "(\n$code\n)".toByteArray()
    private fun JsProceduralBrushDef.values() = if (params.has("\$brush")) valuesFor(model()).toString().toByteArray()
        else params.toString().toByteArray()
    var error: String? = null
        private set

    fun beginStroke(brush: JsProceduralBrushDef) {
        val mode = when (engine.currentTool) {
            ToolMode.SMUDGE -> 1
            ToolMode.BLEND -> 2
            else -> 0
        }
        EsenhoNativeBridge.nativeBrushSetType(mode)
        error = EsenhoNativeBridge.nativeJsBrushBegin(brush.source(), brush.values(), brush.spacing)?.decodeToString()
    }

    fun segment(phase: Int, x: Float, y: Float, pressure: Float, tx: Int, ty: Int) {
        if (error != null) return
        error = EsenhoNativeBridge.nativeJsBrushSegment(phase, x, y, pressure, tx, ty,
            engine.currentColor, engine.currentTool == ToolMode.ERASER)?.decodeToString()
    }

    fun evaluatePreview(brush: JsProceduralBrushDef): Pair<IntArray, String?> {
        val pixels = IntArray(200 * 140)
        val error = EsenhoNativeBridge.nativeJsBrushPreview(brush.source(), brush.values(), pixels)
        return pixels to error?.decodeToString()
    }
}
