package app.esenho.nativeengine

import kotlin.math.*
import org.json.JSONObject

enum class StrokePressure(val label: String) { REAL("Real"), FIXED("Fixa"), SPEED("Velocidade") }
enum class StrokeProfile(val label: String) {
    NATURAL("Natural"), UNIFORM("Uniforme"), GROW("Crescente"), SHRINK("Decrescente"),
    TIPS("Duas pontas"), CENTER("Centro fino")
}

data class StrokeDynamics(
    val pressure: StrokePressure = StrokePressure.REAL,
    val fixed: Float = 1f,
    val minimum: Float = 0f,
    val maximum: Float = 1f,
    val influence: Float = 1f,
    val inverted: Boolean = false,
    val smoothing: Float = 0f,
    val profile: StrokeProfile = StrokeProfile.NATURAL,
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
        fun fromJson(json: JSONObject): StrokeDynamics {
            fun value(key: String, fallback: Float) = json.optDouble(key, fallback.toDouble()).toFloat()
                .takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: fallback
            val low = value("minimum", 0f)
            return StrokeDynamics(StrokePressure.entries.find { it.name == json.optString("pressure") } ?: StrokePressure.REAL,
                value("fixed", 1f), low, max(low, value("maximum", 1f)), value("influence", 1f),
                json.optBoolean("inverted"), value("smoothing", 0f),
                StrokeProfile.entries.find { it.name == json.optString("profile") } ?: StrokeProfile.NATURAL,
                value("startLength", 0f), value("startAmount", 1f), value("endLength", 0f), value("endAmount", 1f))
        }
    }

    internal fun pressures(points: List<StrokePathSample>, distances: FloatArray): FloatArray {
        val values = FloatArray(points.size) { i ->
            when (pressure) {
                StrokePressure.REAL -> points[i].pressure
                StrokePressure.FIXED -> fixed
                StrokePressure.SPEED -> {
                    val a = max(0, i - 1)
                    val b = min(points.lastIndex, i + 1)
                    val speed = (distances[b] - distances[a]) / (points[b].ms - points[a].ms).coerceAtLeast(1)
                    1f / (1f + speed)
                }
            }
        }
        // Filter both ways so smoothing does not shift pressure peaks towards the end.
        if (smoothing > 0f && pressure != StrokePressure.FIXED) {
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

    val shapesWidth get() = startLength > 0f || endLength > 0f || profile != StrokeProfile.NATURAL

    // Width is applied after the brush's size curve, independently of flow and opacity.
    fun widthAt(t: Float): Float {
        val shape = when (profile) {
            StrokeProfile.GROW -> t
            StrokeProfile.SHRINK -> 1f - t
            StrokeProfile.TIPS -> 4f * t * (1f - t)
            StrokeProfile.CENTER -> .15f + .85f * abs(2f * t - 1f)
            else -> 1f
        }
        fun tip(distance: Float, length: Float, amount: Float) =
            if (distance >= length || length <= 0f) 1f else 1f - amount * (1f - distance / length)
        return shape * tip(t, startLength, startAmount) * tip(1f - t, endLength, endAmount)
    }

    /** Relative stroke widths computed with the same pressure and taper math used when rendering. */
    fun previewWidths(points: List<StrokePathSample>, closed: Boolean): FloatArray {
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


data class StrokePathSample(val x: Float, val y: Float, val pressure: Float, val ms: Long)

/** xy/pressure/time input becomes xy/pressure/width, ready for native brush baking. */
fun StrokeDynamics.bake(samples: FloatArray): FloatArray {
    require(samples.size >= 8 && samples.size % 4 == 0)
    val points = List(samples.size / 4) { i -> StrokePathSample(samples[i*4], samples[i*4+1], samples[i*4+2], samples[i*4+3].toLong()) }
    val distances = FloatArray(points.size)
    for (i in 1..points.lastIndex) distances[i] = distances[i-1] + hypot(points[i].x-points[i-1].x, points[i].y-points[i-1].y)
    val pressure = pressures(points, distances)
    val total = distances.last().coerceAtLeast(.0001f)
    return FloatArray(samples.size) { j -> val i=j/4; when(j%4) {
        0 -> points[i].x; 1 -> points[i].y; 2 -> pressure[i].coerceIn(0f,1f)
        else -> widthAt(distances[i]/total).coerceIn(0f,4f)
    } }
}
