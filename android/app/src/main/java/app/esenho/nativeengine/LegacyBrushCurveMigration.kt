package app.esenho.nativeengine

/** Normalize persisted input IDs before they enter the current curve model. */
internal object LegacyBrushCurveMigration {
    fun inputId(input: String): String {
        val migrated = when {
            input.startsWith("guide_") -> "stroke_" + input.removePrefix("guide_")
            input.startsWith("trajectory_") -> "stroke_" + input.removePrefix("trajectory_")
            else -> input
        }
        return if (migrated in BRUSH_CURVE_INPUT_IDS) migrated else input
    }
}
