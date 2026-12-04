package app.esenho.nativeengine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import androidx.annotation.Keep
import app.esenho.scripting.NativeScriptRuntime
import java.util.UUID
import kotlin.math.*
import org.json.JSONArray
import org.json.JSONObject

data class JsProceduralBrushDef(
    val id: String = "js_${UUID.randomUUID().toString().take(8)}",
    var title: String = "Pincel JS",
    var code: String = DEFAULT_JS_BRUSH_CODE,
    var spacing: Float = 0.12f,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("title", title)
        .put("code", code)
        .put("spacing", spacing.toDouble())

    companion object {
        fun fromJson(json: JSONObject): JsProceduralBrushDef = JsProceduralBrushDef(
            id = json.optString("id", "js_${UUID.randomUUID().toString().take(8)}"),
            title = json.optString("title", "Pincel JS"),
            code = json.optString("code", DEFAULT_JS_BRUSH_CODE),
            spacing = json.optDouble("spacing", 0.12).toFloat().coerceIn(0.02f, 1.0f),
        )
    }
}

const val DEFAULT_JS_BRUSH_CODE = """// Retorne { renderDab(surface, cx, cy, radius, pressure, angle, speed, color, isEraser) }
({
  renderDab(surface, cx, cy, radius, pressure, angle, speed, color, isEraser) {
    const r = Math.max(1, radius * (0.3 + 0.7 * pressure));
    const count = 6;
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
      const a = Math.random() * Math.PI * 2;
      const d = Math.sqrt(Math.random()) * radius;
      surface.fillCircle(cx + Math.cos(a) * d, cy + Math.sin(a) * d, 1.4, color, 0.7 * pressure);
    }
  }
})""",
)

/**
 * QuickJS-powered procedural brush runner for Android and Desktop.
 */
class JsProceduralBrushRuntime(private val engine: EsenhoEngine) {
    private var activeBmp: Bitmap? = null
    private var activeCanvas: Canvas? = null
    private var activeLayerId: Int = -1
    private var lastX = 0f
    private var lastY = 0f
    private var spacingAccum = 0f

    private val BOOTSTRAP = """
        function __makeSurface(w, h, cmds) {
          return {
            width: w,
            height: h,
            fillCircle: function(cx, cy, r, color, alpha) {
              cmds.push(["c", cx, cy, r, color >>> 0, alpha === undefined ? 1 : alpha]);
            },
            strokeLine: function(x0, y0, x1, y1, width, color, alpha) {
              cmds.push(["l", x0, y0, x1, y1, width, color >>> 0, alpha === undefined ? 1 : alpha]);
            },
            blendPixel: function(x, y, color, alpha) {
              cmds.push(["p", x, y, color >>> 0, alpha === undefined ? 1 : alpha]);
            },
            setPixel: function(x, y, color) {
              cmds.push(["p", x, y, color >>> 0, 1]);
            }
          };
        }
    """.trimIndent().toByteArray(Charsets.UTF_8)

    @Keep
    private class BrushHost(private val deadlineNs: Long) {
        var resultJson: String? = null

        @Keep
        fun shouldStop(): Boolean = System.nanoTime() > deadlineNs

        @Keep
        fun invoke(operation: String, input: ByteArray): ByteArray {
            if (operation == "emit") resultJson = input.toString(Charsets.UTF_8)
            return "null".toByteArray(Charsets.UTF_8)
        }
    }

    fun beginStroke(brush: JsProceduralBrushDef, x: Float, y: Float, pressure: Float) {
        endStroke()
        val layer = engine.layers.firstOrNull { it.id == engine.activeLayerIndex } ?: return
        engine.pushUndoSnapshot()
        val bmp = Bitmap.createBitmap(engine.width, engine.height, Bitmap.Config.ARGB_8888)
        if (!EsenhoNativeBridge.nativeLayerGetBitmap(layer.id, bmp)) {
            bmp.recycle()
            return
        }
        activeBmp = bmp
        activeCanvas = Canvas(bmp)
        activeLayerId = layer.id
        lastX = x
        lastY = y
        spacingAccum = 0f
        renderDab(brush, x, y, pressure, 0f, 0f)
    }

    fun moveStroke(brush: JsProceduralBrushDef, x: Float, y: Float, pressure: Float) {
        if (activeBmp == null) return
        val dx = x - lastX
        val dy = y - lastY
        val dist = hypot(dx, dy)
        if (dist < 0.5f) return
        val step = (engine.brushSize * brush.spacing).coerceAtLeast(1.5f)
        val ang = (atan2(dy, dx) * 180.0 / PI).toFloat()
        var d = step - spacingAccum
        while (d <= dist) {
            val t = d / dist
            renderDab(brush, lastX + dx * t, lastY + dy * t, pressure, ang, dist)
            d += step
        }
        spacingAccum = (dist - (d - step)).coerceAtLeast(0f)
        lastX = x
        lastY = y
    }

    fun endStroke() {
        val bmp = activeBmp ?: return
        activeBmp = null
        activeCanvas = null
        activeLayerId = -1
        bmp.recycle()
        engine.captureCurrentFrame()
        engine.getRenderBitmap()
    }

    fun evaluatePreview(brush: JsProceduralBrushDef, w: Int, h: Int): Pair<List<JSONArray>, String?> {
        val cx = w * 0.5f
        val cy = h * 0.5f
        return evalDabCommands(brush.code, w, h, cx, cy, min(w, h) * 0.25f, 0.85f, 25f, 10f, engine.currentColor, false)
    }

    private fun renderDab(
        brush: JsProceduralBrushDef,
        cx: Float,
        cy: Float,
        pressure: Float,
        angleDeg: Float,
        speed: Float,
    ) {
        val canvas = activeCanvas ?: return
        val bmp = activeBmp ?: return
        val isEraser = engine.currentTool == ToolMode.ERASER
        val (cmds, _) = evalDabCommands(
            brush.code,
            bmp.width,
            bmp.height,
            cx,
            cy,
            engine.brushSize * 0.5f,
            pressure,
            angleDeg,
            speed,
            engine.currentColor,
            isEraser,
        )
        if (cmds.isEmpty()) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            if (isEraser) xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        }
        for (cmd in cmds) {
            val op = cmd.optString(0)
            when (op) {
                "c" -> {
                    val px = cmd.optDouble(1, 0.0).toFloat()
                    val py = cmd.optDouble(2, 0.0).toFloat()
                    val r = cmd.optDouble(3, 1.0).toFloat().coerceAtLeast(0.5f)
                    val col = cmd.optLong(4, 0xFF000000).toInt()
                    val alpha = (cmd.optDouble(5, 1.0).coerceIn(0.0, 1.0) * 255).toInt()
                    paint.style = Paint.Style.FILL
                    paint.color = (col and 0x00FFFFFF) or (alpha shl 24)
                    canvas.drawCircle(px, py, r, paint)
                }
                "l" -> {
                    val x0 = cmd.optDouble(1, 0.0).toFloat()
                    val y0 = cmd.optDouble(2, 0.0).toFloat()
                    val x1 = cmd.optDouble(3, 0.0).toFloat()
                    val y1 = cmd.optDouble(4, 0.0).toFloat()
                    val sw = cmd.optDouble(5, 1.0).toFloat().coerceAtLeast(0.5f)
                    val col = cmd.optLong(6, 0xFF000000).toInt()
                    val alpha = (cmd.optDouble(7, 1.0).coerceIn(0.0, 1.0) * 255).toInt()
                    paint.style = Paint.Style.STROKE
                    paint.strokeCap = Paint.Cap.ROUND
                    paint.strokeWidth = sw
                    paint.color = (col and 0x00FFFFFF) or (alpha shl 24)
                    canvas.drawLine(x0, y0, x1, y1, paint)
                }
                "p" -> {
                    val px = cmd.optDouble(1, 0.0).toFloat()
                    val py = cmd.optDouble(2, 0.0).toFloat()
                    val col = cmd.optLong(3, 0xFF000000).toInt()
                    val alpha = (cmd.optDouble(4, 1.0).coerceIn(0.0, 1.0) * 255).toInt()
                    paint.style = Paint.Style.FILL
                    paint.color = (col and 0x00FFFFFF) or (alpha shl 24)
                    canvas.drawRect(px, py, px + 1f, py + 1f, paint)
                }
            }
        }
        if (activeLayerId >= 0) {
            EsenhoNativeBridge.nativeLayerClear(activeLayerId)
            EsenhoNativeBridge.nativeLayerDrawBitmap(activeLayerId, bmp, 0, 0, bmp.width, bmp.height)
            engine.getRenderBitmap()
        }
    }

    private fun evalDabCommands(
        code: String,
        w: Int,
        h: Int,
        cx: Float,
        cy: Float,
        radius: Float,
        pressure: Float,
        angleDeg: Float,
        speed: Float,
        color: Int,
        isEraser: Boolean,
    ): Pair<List<JSONArray>, String?> {
        val wrapped = """
            (function() {
              const __cmds = [];
              const __s = __makeSurface($w, $h, __cmds);
              const __b = ($code);
              if (__b && typeof __b.renderDab === 'function') {
                __b.renderDab(__s, $cx, $cy, $radius, $pressure, $angleDeg, $speed, ${color.toLong() and 0xFFFFFFFFL}, $isEraser);
              }
              __esenhoHost('emit', JSON.stringify(__cmds));
            })();
        """.trimIndent()
        val host = BrushHost(System.nanoTime() + 180_000_000L)
        val err = NativeScriptRuntime.execute(BOOTSTRAP, wrapped.toByteArray(Charsets.UTF_8), host)
        if (err != null) return emptyList<JSONArray>() to err.toString(Charsets.UTF_8)
        val raw = host.resultJson ?: return emptyList<JSONArray>() to null
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList<JSONArray>() to null
        val list = List(min(arr.length(), 400)) { i -> arr.optJSONArray(i) }.filterNotNull()
        return list to null
    }
}
