package app.esenho.desktop

import app.esenho.nativeengine.EsenhoEngine
import app.esenho.ui.components.availableSliderParameters

/** Exercise the shared parameter catalog against the actual native selections. */
internal fun testBrushParameterControls(engine: EsenhoEngine) {
    val original = checkNotNull(engine.selectedPreset).editableCopy()
    fun ids() = availableSliderParameters(engine).map { it.paramId }.toSet()
    try {
        for (id in listOf("fountain", "oil_impasto", "palette_knife", "marker", "highlighter")) {
            check(engine.selectPresetById(id))
            check(engine.selectedPreset?.shapeId == 2) { "$id lost its chisel tip" }
            check(3 !in ids() && 25 !in ids())
        }
        check(engine.selectPresetById("pencil"))
        check(3 in ids() && 17 !in ids())
        engine.setPresetTexture("paper")
        check(setOf(16, 17, 21, 57).all { it in ids() })
        // A loaded image still supplies texture even when the procedural mode is off.
        engine.setPresetParam(13, 0)
        check(17 in ids())
        engine.setPresetTexture("none")
        check(setOf(16, 17, 21, 57).none { it in ids() })
        engine.setPresetParam(52, 25)
        check(57 in ids() && 17 !in ids())
        engine.setPresetParam(15, 2)
        check(55 !in ids() && 11 in ids())
        engine.setPresetParam(15, 0)
        check(55 in ids() && 11 !in ids())
        engine.setPresetParam(67, 30)
        check(11 in ids())

        val dragon = engine.brushCatalog.first { it.id == "dragon_scale_armor" }
        engine.selectBrush(dragon)
        check(10000 in ids() && setOf(10001, 10002, 10003).none { it in ids() })
        check(engine.selectedBrush!!.params.size == 4)
        // Hidden slot 0 must not shift the following active controls.
        engine.selectBrush(engine.brushCatalog.first { it.id == "supernova_shockwave" })
        check(10000 !in ids() && setOf(10001, 10002, 10003).all { it in ids() })
        println("Native brush controls: hidden slots, context changes and chisel selection passed.")
    } finally {
        engine.selectPreset(original, restoreFavoriteState = false)
    }
}
