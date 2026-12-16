package app.esenho.nativeengine

import org.json.JSONObject

/** Drawing behavior only: brush appearance and document objects stay independent. */
data class GuideBehaviorPreset(
    val id: String,
    val name: String,
    val settings: GuideStrokeSettings,
    val continueStroke: Boolean,
    val joinRadius: Float,
) {
    fun toJson() = JSONObject().put("id", id).put("name", name).put("settings", settings.toJson())
        .put("continueStroke", continueStroke).put("joinRadius", joinRadius)

    companion object {
        fun fromJson(json: JSONObject): GuideBehaviorPreset {
            val id = json.getString("id")
            val name = json.getString("name").trim().take(60)
            require(id.isNotBlank() && name.isNotEmpty())
            val radius = json.optDouble("joinRadius", HandleMetrics.NODE_HIT_DP.toDouble()).toFloat()
                .takeIf { it.isFinite() }?.coerceIn(2f, 48f) ?: HandleMetrics.NODE_HIT_DP
            return GuideBehaviorPreset(id, name, GuideStrokeSettings.fromJson(json.getJSONObject("settings")),
                json.optBoolean("continueStroke", true), radius)
        }
    }
}
