package app.esenho.nativeengine

import kotlin.math.*
import org.json.JSONObject

enum class StrokeInputPressure(val label: String) { REAL("Real"), FIXED("Fixa"), SPEED("Velocidade") }
enum class StrokeWidthCurve(val label: String) {
    NATURAL("Natural"), UNIFORM("Uniforme"), GROW("Crescente"), SHRINK("Decrescente"),
    TIPS("Duas pontas"), CENTER("Centro fino")
}

data class StrokeInputDynamics(
    val pressure: StrokeInputPressure = StrokeInputPressure.REAL,
    val fixed: Float = 1f,
    val minimum: Float = 0f,
    val maximum: Float = 1f,
    val influence: Float = 1f,
    val inverted: Boolean = false,
    val smoothing: Float = 0f,
    val profile: StrokeWidthCurve = StrokeWidthCurve.NATURAL,
    val startLength: Float = 0f,
    val startAmount: Float = 1f,
    val endLength: Float = 0f,
    val endAmount: Float = 1f,
) {
    fun toJson() = JSONObject().put("pressure", pressure.name).put("fixed", fixed)
        .put("minimum", minimum).put("maximum", maximum).put("influence", influence)
        .put("inverted", inverted).put("smoothing", smoothing).put("profile", profile.name)
        .put("startLength", startLength).put("startAmount", startAmount)
        .put("endLength", endLength).put("endAmount", endAmount)

    companion object {
        fun fromJson(json: JSONObject): StrokeInputDynamics {
            fun value(key: String, fallback: Float) = json.optDouble(key, fallback.toDouble()).toFloat()
                .takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: fallback
            val low = value("minimum", 0f)
            return StrokeInputDynamics(StrokeInputPressure.entries.find { it.name == json.optString("pressure") } ?: StrokeInputPressure.REAL,
                value("fixed", 1f), low, max(low, value("maximum", 1f)), value("influence", 1f),
                json.optBoolean("inverted"), value("smoothing", 0f),
                StrokeWidthCurve.entries.find { it.name == json.optString("profile") } ?: StrokeWidthCurve.NATURAL,
                value("startLength", 0f), value("startAmount", 1f), value("endLength", 0f), value("endAmount", 1f))
        }
    }

    internal fun pressures(points: List<StrokeSample>, distances: FloatArray): FloatArray {
        val values = FloatArray(points.size) { i ->
            when (pressure) {
                StrokeInputPressure.REAL -> points[i].pressure
                StrokeInputPressure.FIXED -> fixed
                StrokeInputPressure.SPEED -> {
                    val a = max(0, i - 1)
                    val b = min(points.lastIndex, i + 1)
                    val speed = (distances[b] - distances[a]) / (points[b].ms - points[a].ms).coerceAtLeast(1)
                    1f / (1f + speed)
                }
            }
        }
        // Filter both ways so smoothing does not shift pressure peaks towards the end.
        if (smoothing > 0f && pressure != StrokeInputPressure.FIXED) {
            val k = .9f * smoothing
            for (i in 1..values.lastIndex) values[i] += (values[i - 1] - values[i]) * k
            for (i in values.lastIndex - 1 downTo 0) values[i] += (values[i + 1] - values[i]) * k
        }
        for (i in values.indices) {
            val input = if (inverted) 1f - values[i] else values[i]
            values[i] = minimum + (maximum - minimum) * ((1f - influence) + influence * input)
        }
        return values
    }

    val shapesWidth get() = startLength > 0f || endLength > 0f || profile != StrokeWidthCurve.NATURAL

    // Width is applied after the brush's size curve, independently of flow and opacity.
    fun widthAt(t: Float): Float {
        val shape = when (profile) {
            StrokeWidthCurve.GROW -> t
            StrokeWidthCurve.SHRINK -> 1f - t
            StrokeWidthCurve.TIPS -> 4f * t * (1f - t)
            StrokeWidthCurve.CENTER -> .15f + .85f * abs(2f * t - 1f)
            else -> 1f
        }
        fun tip(distance: Float, length: Float, amount: Float) =
            if (distance >= length || length <= 0f) 1f else 1f - amount * (1f - distance / length)
        return shape * tip(t, startLength, startAmount) * tip(1f - t, endLength, endAmount)
    }

    /** Relative stroke widths computed with the same pressure and taper math used when rendering. */
    fun previewWidths(points: List<StrokeSample>, closed: Boolean): FloatArray {
        if (points.isEmpty()) return FloatArray(0)
        val distances = FloatArray(points.size)
        for (i in 1..points.lastIndex) {
            distances[i] = distances[i - 1] + hypot(points[i].x - points[i - 1].x, points[i].y - points[i - 1].y)
        }
        val total = distances.last().coerceAtLeast(.0001f)
        val dynamic = pressures(points, distances)
        return FloatArray(points.size) { i ->
            val t = if (points.size == 1) 0f else (distances[i] / total).coerceIn(0f, 1f)
            dynamic[i] * if (closed || !shapesWidth) 1f else widthAt(t)
        }
    }
}
