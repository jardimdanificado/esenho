package app.esenho.nativeengine

import kotlin.math.*
import org.json.JSONObject

enum class GuidePressure(val label: String) { REAL("Real"), FIXED("Fixa"), SPEED("Velocidade") }
enum class GuideProfile(val label: String) {
    NATURAL("Natural"), UNIFORM("Uniforme"), GROW("Crescente"), SHRINK("Decrescente"),
    TIPS("Duas pontas"), CENTER("Centro fino")
}

data class GuideDynamics(
    val pressure: GuidePressure = GuidePressure.REAL,
    val fixed: Float = 1f,
    val minimum: Float = 0f,
    val maximum: Float = 1f,
    val influence: Float = 1f,
    val inverted: Boolean = false,
    val smoothing: Float = 0f,
    val profile: GuideProfile = GuideProfile.NATURAL,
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
        fun fromJson(json: JSONObject): GuideDynamics {
            fun value(key: String, fallback: Float) = json.optDouble(key, fallback.toDouble()).toFloat()
                .takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: fallback
            val low = value("minimum", 0f)
            return GuideDynamics(GuidePressure.entries.find { it.name == json.optString("pressure") } ?: GuidePressure.REAL,
                value("fixed", 1f), low, max(low, value("maximum", 1f)), value("influence", 1f),
                json.optBoolean("inverted"), value("smoothing", 0f),
                GuideProfile.entries.find { it.name == json.optString("profile") } ?: GuideProfile.NATURAL,
                value("startLength", 0f), value("startAmount", 1f), value("endLength", 0f), value("endAmount", 1f))
        }
    }

    internal fun pressures(points: List<GuideSample>, distances: FloatArray): FloatArray {
        val values = FloatArray(points.size) { i ->
            when (pressure) {
                GuidePressure.REAL -> points[i].pressure
                GuidePressure.FIXED -> fixed
                GuidePressure.SPEED -> {
                    val a = max(0, i - 1)
                    val b = min(points.lastIndex, i + 1)
                    val speed = (distances[b] - distances[a]) / (points[b].ms - points[a].ms).coerceAtLeast(1)
                    1f / (1f + speed)
                }
            }
        }
        // Filter both ways so smoothing does not shift pressure peaks towards the end.
        if (smoothing > 0f && pressure != GuidePressure.FIXED) {
            val k = .9f * smoothing
            for (i in 1..values.lastIndex) values[i] += (values[i - 1] - values[i]) * k
            for (i in values.lastIndex - 1 downTo 0) values[i] += (values[i + 1] - values[i]) * k
        }
        for (i in values.indices) {
            val input = if (inverted) 1f - values[i] else values[i]
            values[i] = if (profile == GuideProfile.UNIFORM) 1f else
                minimum + (maximum - minimum) * ((1f - influence) + influence * input)
        }
        return values
    }

    val shapesWidth get() = startLength > 0f || endLength > 0f ||
        (profile != GuideProfile.NATURAL && profile != GuideProfile.UNIFORM)

    // Width is applied after the brush's size curve, independently of flow and opacity.
    fun widthAt(t: Float): Float {
        val shape = when (profile) {
            GuideProfile.GROW -> t
            GuideProfile.SHRINK -> 1f - t
            GuideProfile.TIPS -> 4f * t * (1f - t)
            GuideProfile.CENTER -> .15f + .85f * abs(2f * t - 1f)
            else -> 1f
        }
        fun tip(distance: Float, length: Float, amount: Float) =
            if (distance >= length || length <= 0f) 1f else 1f - amount * (1f - distance / length)
        val scale = max(1f, startLength + endLength)
        return shape * tip(t * scale, startLength, startAmount) * tip((1f - t) * scale, endLength, endAmount)
    }
}
