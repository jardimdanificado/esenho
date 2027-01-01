package app.esenho.nativeengine

import androidx.annotation.Keep
import app.esenho.scripting.NativeScriptRuntime
import org.json.JSONArray
import org.json.JSONObject

data class JsPatternPreset(val name: String, val code: String)

val JS_PATTERN_PRESETS = listOf(
    JsPatternPreset(
        "Ondas Senoidais",
        DEFAULT_CUSTOM_PATTERN_JS,
    ),
    JsPatternPreset(
        "Rosa Polar",
        """const pts = [];
const rMax = Math.min(bounds.width, bounds.height) * 0.48;
const petals = Math.max(3, Math.round(params.spacing / 3));
for (let i = 0; i <= 360; i++) {
  const t = (i * Math.PI) / 180;
  const r = rMax * Math.cos(petals * t);
  pts.push([bounds.cx + r * Math.cos(t), bounds.cy + r * Math.sin(t)]);
}
return [pts];""",
    ),
    JsPatternPreset(
        "Curva de Lissajous",
        """const pts = [];
const rx = bounds.width * 0.45;
const ry = bounds.height * 0.45;
const a = 3, b = 4, delta = (params.angle * Math.PI) / 180;
for (let i = 0; i <= 500; i++) {
  const t = (i / 500) * Math.PI * 2;
  pts.push([bounds.cx + rx * Math.sin(a * t + delta), bounds.cy + ry * Math.sin(b * t)]);
}
return [pts];""",
    ),
    JsPatternPreset(
        "Espiral de Fermat",
        """const pts = [];
const rMax = Math.hypot(bounds.width, bounds.height) * 0.5;
const k = Math.max(2, params.spacing * 0.6);
for (let i = 0; i <= 480; i++) {
  const t = i * 0.15;
  const r = k * Math.sqrt(t);
  if (r > rMax) break;
  pts.push([bounds.cx + r * Math.cos(t), bounds.cy + r * Math.sin(t)]);
}
return [pts];""",
    ),
    JsPatternPreset(
        "Interferência / Moiré",
        """const lines = [];
const step = Math.max(4, params.spacing);
const rad = (params.angle * Math.PI) / 180;
for (let i = -bounds.width; i <= bounds.width; i += step) {
  const pts = [];
  for (let y = bounds.top; y <= bounds.bottom; y += 6) {
    const x = bounds.cx + i + Math.sin(y * 0.05 + rad) * 14;
    pts.push([x, y]);
  }
  lines.push(pts);
}
return lines;""",
    ),
)

/**
 * Evaluates a user-supplied mathematical JavaScript pattern inside an isolated
 * QuickJS VM with a strict execution timeout and point-count cap.
 */
object VectorTrajectoryJsPattern {
    private const val MAX_TOTAL_POINTS = 12000
    private val BOOTSTRAP =
        "function __emit(v){ __esenhoHost('emit', JSON.stringify(v)); }".toByteArray(Charsets.UTF_8)

    data class EvalResult(
        val polylines: List<List<VectorTrajectoryApplicator.StrokePoint>>,
        val error: String? = null,
    )

    @Keep
    private class PatternHost(private val deadlineNs: Long) {
        var emittedJson: String? = null

        @Keep
        fun shouldStop(): Boolean = System.nanoTime() > deadlineNs

        @Keep
        fun invoke(operation: String, input: ByteArray): ByteArray {
            if (operation == "emit") {
                emittedJson = input.toString(Charsets.UTF_8)
            }
            return "null".toByteArray(Charsets.UTF_8)
        }
    }

    fun evaluate(
        trajectory: VectorTrajectoryObject,
        scriptOverride: String? = null,
        autoClipOverride: Boolean? = null,
        timeoutMs: Long = 350L,
    ): EvalResult {
        val bounds = trajectory.bounds()
        if (bounds.width() < 1f || bounds.height() < 1f) return EvalResult(emptyList())
        val cfg = trajectory.fillConfig
        val code = scriptOverride ?: cfg.customScript
        val autoClip = autoClipOverride ?: cfg.autoClip

        val boundsJson = JSONObject()
            .put("left", bounds.left.toDouble())
            .put("top", bounds.top.toDouble())
            .put("right", bounds.right.toDouble())
            .put("bottom", bounds.bottom.toDouble())
            .put("width", bounds.width().toDouble())
            .put("height", bounds.height().toDouble())
            .put("cx", bounds.centerX().toDouble())
            .put("cy", bounds.centerY().toDouble())

        val paramsJson = JSONObject()
            .put("spacing", cfg.spacing.toDouble())
            .put("angle", cfg.angleDeg.toDouble())
            .put("jitter", cfg.jitter.toDouble())
            .put("seed", cfg.seed)

        val wrapped = """
            (function() {
              const bounds = $boundsJson;
              const params = $paramsJson;
              let randomState = params.seed >>> 0;
              Math.random = function() {
                randomState = (1664525 * randomState + 1013904223) >>> 0;
                return randomState / 4294967296;
              };
              const result = (function(bounds, params) {
                $code
              })(bounds, params);
              if (Array.isArray(result)) __emit(result);
            })();
        """.trimIndent()

        val host = PatternHost(System.nanoTime() + timeoutMs * 1_000_000L)
        val errBytes = NativeScriptRuntime.execute(BOOTSTRAP, wrapped.toByteArray(Charsets.UTF_8), host)
        if (errBytes != null) {
            return EvalResult(emptyList(), errBytes.toString(Charsets.UTF_8))
        }
        val raw = host.emittedJson ?: return EvalResult(emptyList(), null)
        val parsed = parsePolylines(raw)
        val finalLines = if (autoClip) VectorTrajectoryApplicator.clipPolylinesToTrajectory(trajectory, parsed) else parsed
        return EvalResult(finalLines, null)
    }

    private fun parsePolylines(jsonText: String): List<List<VectorTrajectoryApplicator.StrokePoint>> {
        val arr = runCatching { JSONArray(jsonText) }.getOrNull() ?: return emptyList()
        val result = mutableListOf<List<VectorTrajectoryApplicator.StrokePoint>>()
        var total = 0
        for (i in 0 until arr.length()) {
            val polyArr = arr.optJSONArray(i) ?: continue
            val poly = mutableListOf<VectorTrajectoryApplicator.StrokePoint>()
            for (j in 0 until polyArr.length()) {
                if (total >= MAX_TOTAL_POINTS) break
                val pt = polyArr.opt(j)
                val sp = when (pt) {
                    is JSONArray -> if (pt.length() >= 2) {
                        val x = pt.optDouble(0, Double.NaN).toFloat()
                        val y = pt.optDouble(1, Double.NaN).toFloat()
                        val p = pt.optDouble(2, 1.0).toFloat().coerceIn(0.05f, 1f)
                        if (x.isFinite() && y.isFinite()) VectorTrajectoryApplicator.StrokePoint(x, y, p) else null
                    } else null
                    is JSONObject -> {
                        val x = pt.optDouble("x", Double.NaN).toFloat()
                        val y = pt.optDouble("y", Double.NaN).toFloat()
                        val p = pt.optDouble("pressure", 1.0).toFloat().coerceIn(0.05f, 1f)
                        if (x.isFinite() && y.isFinite()) VectorTrajectoryApplicator.StrokePoint(x, y, p) else null
                    }
                    else -> null
                }
                if (sp != null) {
                    poly += sp
                    total++
                }
            }
            if (poly.isNotEmpty()) result += poly
            if (total >= MAX_TOTAL_POINTS) break
        }
        return result
    }
}
