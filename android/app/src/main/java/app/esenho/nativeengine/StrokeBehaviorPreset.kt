package app.esenho.nativeengine

import org.json.JSONObject

/** Drawing behavior only: brush appearance and document objects stay independent. */
data class StrokeBehaviorPreset(
    val id: String,
    val name: String,
    val settings: StrokeSourceSettings,
    val continueStroke: Boolean,
    val joinRadius: Float,
    val description: String = "",
) {
    val isBuiltIn get() = id.startsWith("stroke:builtin:")

    fun toJson() = JSONObject().put("id", id).put("name", name).put("settings", settings.toJson())
        .put("continueStroke", continueStroke).put("joinRadius", joinRadius)
        .also { if (description.isNotBlank()) it.put("description", description) }

    companion object {
        val builtIns = listOf(
            StrokeBehaviorPreset("stroke:builtin:sketch", "Esboço livre",
                StrokeSourceSettings(stabilization = .1f, smoothing = .05f, simplification = .02f,
                    adaptive = true, preserveCorners = true,
                    dynamics = StrokeInputDynamics(minimum = .1f, smoothing = .08f)),
                false, 18f, "Resposta leve, com cantos e variações da pressão da caneta."),
            StrokeBehaviorPreset("stroke:builtin:outline", "Contorno suave",
                StrokeSourceSettings(stabilization = .5f, smoothing = .3f, simplification = .12f,
                    adaptive = true, preserveCorners = true,
                    dynamics = StrokeInputDynamics(minimum = .12f, smoothing = .25f,
                        startLength = .06f, startAmount = .7f, endLength = .12f)),
                true, 18f, "Curvas estáveis, pontas suaves e continuação pelas extremidades."),
            StrokeBehaviorPreset("stroke:builtin:uniform", "Linha uniforme",
                StrokeSourceSettings(stabilization = .35f, smoothing = .15f, simplification = .08f,
                    adaptive = true, preserveCorners = true,
                    dynamics = StrokeInputDynamics(pressure = StrokeInputPressure.FIXED, profile = StrokeWidthCurve.UNIFORM)),
                true, 18f, "Espessura constante, sem afinamento nas pontas."),
            StrokeBehaviorPreset("stroke:builtin:tips", "Duas pontas",
                StrokeSourceSettings(stabilization = .3f, smoothing = .2f, simplification = .1f,
                    adaptive = true, dynamics = StrokeInputDynamics(minimum = .2f, smoothing = .2f, profile = StrokeWidthCurve.TIPS)),
                false, 18f, "Traços independentes, finos nas pontas e largos no centro."),
            StrokeBehaviorPreset("stroke:builtin:speed", "Pressão por velocidade",
                StrokeSourceSettings(stabilization = .25f, smoothing = .15f, simplification = .08f,
                    adaptive = true, dynamics = StrokeInputDynamics(pressure = StrokeInputPressure.SPEED,
                        minimum = .15f, smoothing = .3f, endLength = .08f)),
                false, 18f, "O traço afina ao acelerar; útil com mouse ou dedo."),
            StrokeBehaviorPreset("stroke:builtin:closed", "Contorno fechado",
                StrokeSourceSettings(stabilization = .3f, smoothing = .2f, simplification = .1f,
                    adaptive = true, preserveCorners = true, closed = true,
                    dynamics = StrokeInputDynamics(pressure = StrokeInputPressure.FIXED, profile = StrokeWidthCurve.UNIFORM)),
                false, 18f, "Fecha cada caminho com pressão constante e cantos preservados."),
        )

        fun fromJson(json: JSONObject): StrokeBehaviorPreset {
            val id = json.getString("id")
            val name = json.getString("name").trim().take(60)
            require(id.isNotBlank() && name.isNotEmpty())
            val radius = json.optDouble("joinRadius", HandleMetrics.NODE_HIT_DP.toDouble()).toFloat()
                .takeIf { it.isFinite() }?.coerceIn(2f, 48f) ?: HandleMetrics.NODE_HIT_DP
            return StrokeBehaviorPreset(id, name, StrokeSourceSettings.fromJson(json.getJSONObject("settings")),
                json.optBoolean("continueStroke", true), radius, json.optString("description"))
        }
    }
}
