package app.esenho.nativeengine

import org.json.JSONObject

/** Drawing behavior only: brush appearance and document objects stay independent. */
data class TrajectoryBehaviorPreset(
    val id: String,
    val name: String,
    val settings: TrajectoryStrokeSettings,
    val continueStroke: Boolean,
    val joinRadius: Float,
    val description: String = "",
) {
    val isBuiltIn get() = id.startsWith("trajectory:builtin:")

    fun toJson() = JSONObject().put("id", id).put("name", name).put("settings", settings.toJson())
        .put("continueStroke", continueStroke).put("joinRadius", joinRadius)
        .also { if (description.isNotBlank()) it.put("description", description) }

    companion object {
        val builtIns = listOf(
            TrajectoryBehaviorPreset("trajectory:builtin:sketch", "Esboço livre",
                TrajectoryStrokeSettings(stabilization = .1f, smoothing = .05f, simplification = .02f,
                    adaptive = true, preserveCorners = true,
                    dynamics = TrajectoryDynamics(minimum = .1f, smoothing = .08f)),
                false, 18f, "Resposta leve, com cantos e variações da pressão da caneta."),
            TrajectoryBehaviorPreset("trajectory:builtin:outline", "Contorno suave",
                TrajectoryStrokeSettings(stabilization = .5f, smoothing = .3f, simplification = .12f,
                    adaptive = true, preserveCorners = true,
                    dynamics = TrajectoryDynamics(minimum = .12f, smoothing = .25f,
                        startLength = .06f, startAmount = .7f, endLength = .12f)),
                true, 18f, "Curvas estáveis, pontas suaves e continuação pelas extremidades."),
            TrajectoryBehaviorPreset("trajectory:builtin:uniform", "Linha uniforme",
                TrajectoryStrokeSettings(stabilization = .35f, smoothing = .15f, simplification = .08f,
                    adaptive = true, preserveCorners = true,
                    dynamics = TrajectoryDynamics(pressure = TrajectoryPressure.FIXED, profile = TrajectoryProfile.UNIFORM)),
                true, 18f, "Espessura constante, sem afinamento nas pontas."),
            TrajectoryBehaviorPreset("trajectory:builtin:tips", "Duas pontas",
                TrajectoryStrokeSettings(stabilization = .3f, smoothing = .2f, simplification = .1f,
                    adaptive = true, dynamics = TrajectoryDynamics(minimum = .2f, smoothing = .2f, profile = TrajectoryProfile.TIPS)),
                false, 18f, "Traços independentes, finos nas pontas e largos no centro."),
            TrajectoryBehaviorPreset("trajectory:builtin:speed", "Pressão por velocidade",
                TrajectoryStrokeSettings(stabilization = .25f, smoothing = .15f, simplification = .08f,
                    adaptive = true, dynamics = TrajectoryDynamics(pressure = TrajectoryPressure.SPEED,
                        minimum = .15f, smoothing = .3f, endLength = .08f)),
                false, 18f, "O traço afina ao acelerar; útil com mouse ou dedo."),
            TrajectoryBehaviorPreset("trajectory:builtin:closed", "Contorno fechado",
                TrajectoryStrokeSettings(stabilization = .3f, smoothing = .2f, simplification = .1f,
                    adaptive = true, preserveCorners = true, closed = true,
                    dynamics = TrajectoryDynamics(pressure = TrajectoryPressure.FIXED, profile = TrajectoryProfile.UNIFORM)),
                false, 18f, "Fecha cada caminho com pressão constante e cantos preservados."),
        )

        fun fromJson(json: JSONObject): TrajectoryBehaviorPreset {
            val id = json.getString("id")
            val name = json.getString("name").trim().take(60)
            require(id.isNotBlank() && name.isNotEmpty())
            val radius = json.optDouble("joinRadius", HandleMetrics.NODE_HIT_DP.toDouble()).toFloat()
                .takeIf { it.isFinite() }?.coerceIn(2f, 48f) ?: HandleMetrics.NODE_HIT_DP
            return TrajectoryBehaviorPreset(id, name, TrajectoryStrokeSettings.fromJson(json.getJSONObject("settings")),
                json.optBoolean("continueStroke", true), radius, json.optString("description"))
        }
    }
}
