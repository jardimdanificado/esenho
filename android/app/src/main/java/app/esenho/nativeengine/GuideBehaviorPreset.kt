package app.esenho.nativeengine

import org.json.JSONObject

/** Drawing behavior only: brush appearance and document objects stay independent. */
data class GuideBehaviorPreset(
    val id: String,
    val name: String,
    val settings: GuideStrokeSettings,
    val continueStroke: Boolean,
    val joinRadius: Float,
    val description: String = "",
) {
    val isBuiltIn get() = id.startsWith("guide:builtin:")

    fun toJson() = JSONObject().put("id", id).put("name", name).put("settings", settings.toJson())
        .put("continueStroke", continueStroke).put("joinRadius", joinRadius)
        .also { if (description.isNotBlank()) it.put("description", description) }

    companion object {
        val builtIns = listOf(
            GuideBehaviorPreset("guide:builtin:sketch", "Esboço livre",
                GuideStrokeSettings(stabilization = .1f, smoothing = .05f, simplification = .02f,
                    adaptive = true, preserveCorners = true,
                    dynamics = GuideDynamics(minimum = .1f, smoothing = .08f)),
                false, 18f, "Resposta leve, com cantos e variações da pressão da caneta."),
            GuideBehaviorPreset("guide:builtin:outline", "Contorno suave",
                GuideStrokeSettings(stabilization = .5f, smoothing = .3f, simplification = .12f,
                    adaptive = true, preserveCorners = true,
                    dynamics = GuideDynamics(minimum = .12f, smoothing = .25f,
                        startLength = .06f, startAmount = .7f, endLength = .12f)),
                true, 18f, "Curvas estáveis, pontas suaves e continuação pelas extremidades."),
            GuideBehaviorPreset("guide:builtin:uniform", "Linha uniforme",
                GuideStrokeSettings(stabilization = .35f, smoothing = .15f, simplification = .08f,
                    adaptive = true, preserveCorners = true,
                    dynamics = GuideDynamics(pressure = GuidePressure.FIXED, profile = GuideProfile.UNIFORM)),
                true, 18f, "Espessura constante, sem afinamento nas pontas."),
            GuideBehaviorPreset("guide:builtin:tips", "Duas pontas",
                GuideStrokeSettings(stabilization = .3f, smoothing = .2f, simplification = .1f,
                    adaptive = true, dynamics = GuideDynamics(minimum = .2f, smoothing = .2f, profile = GuideProfile.TIPS)),
                false, 18f, "Traços independentes, finos nas pontas e largos no centro."),
            GuideBehaviorPreset("guide:builtin:speed", "Pressão por velocidade",
                GuideStrokeSettings(stabilization = .25f, smoothing = .15f, simplification = .08f,
                    adaptive = true, dynamics = GuideDynamics(pressure = GuidePressure.SPEED,
                        minimum = .15f, smoothing = .3f, endLength = .08f)),
                false, 18f, "O traço afina ao acelerar; útil com mouse ou dedo."),
            GuideBehaviorPreset("guide:builtin:closed", "Contorno fechado",
                GuideStrokeSettings(stabilization = .3f, smoothing = .2f, simplification = .1f,
                    adaptive = true, preserveCorners = true, closed = true,
                    dynamics = GuideDynamics(pressure = GuidePressure.FIXED, profile = GuideProfile.UNIFORM)),
                false, 18f, "Fecha cada caminho com pressão constante e cantos preservados."),
        )

        fun fromJson(json: JSONObject): GuideBehaviorPreset {
            val id = json.getString("id")
            val name = json.getString("name").trim().take(60)
            require(id.isNotBlank() && name.isNotEmpty())
            val radius = json.optDouble("joinRadius", HandleMetrics.NODE_HIT_DP.toDouble()).toFloat()
                .takeIf { it.isFinite() }?.coerceIn(2f, 48f) ?: HandleMetrics.NODE_HIT_DP
            return GuideBehaviorPreset(id, name, GuideStrokeSettings.fromJson(json.getJSONObject("settings")),
                json.optBoolean("continueStroke", true), radius, json.optString("description"))
        }
    }
}
