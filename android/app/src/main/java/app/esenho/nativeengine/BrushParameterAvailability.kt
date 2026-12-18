package app.esenho.nativeengine

/** Effective native inputs, after resolving missing tip and texture images. */
internal data class ParametricBrushParameterState(
    val shapeId: Int = 0,
    val hasTexture: Boolean = false,
    val granulation: Int = 0,
    val mode: Int = 0,
    val paperResponse: Int = 0,
)

/**
 * Controls available for editing the current parametric settings. Saved values
 * remain intact, including curves that can change these dependencies in a stroke.
 */
internal fun isParametricBrushParameterAvailable(id: Int, state: ParametricBrushParameterState): Boolean =
    when (id) {
        25 -> false // The native parametric renderer has no taper-out implementation.
        3 -> state.shapeId == 0
        16, 17, 21 -> state.hasTexture
        57 -> state.hasTexture || state.granulation > 0
        55 -> state.mode == 0
        11 -> state.mode == 2 || state.paperResponse > 0
        else -> true
    }

/** Preserve ABI positions: a hidden parameter still owns its original slot. */
internal fun BrushModel.editableParameters(): List<IndexedValue<BrushParamModel>> =
    params.withIndex().filter { !it.value.hidden }
