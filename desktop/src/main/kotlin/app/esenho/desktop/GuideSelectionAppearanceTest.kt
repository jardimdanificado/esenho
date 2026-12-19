package app.esenho.desktop

import app.esenho.desktop.graphics.*
import app.esenho.nativeengine.*
import java.io.ByteArrayOutputStream
import org.json.JSONObject

internal fun guideSelectionAppearanceTest(engine: EsenhoEngine) {
    engine.createDocument(400, 300, Color.TRANSPARENT)
    engine.selectVectorGuide(null)
    engine.selectPreset(BrushPresetModel.fromJson(JSONObject().put("name", "Batch").put("id", "guide-batch")), false)
    val style = checkNotNull(GuideAppearance.capture(engine))
    val guides = (0..2).map { i ->
        engine.addVectorGuide(VectorGuideObject(
            closed = false,
            appearance = style.copy(
                color = listOf(0xff19568b, 0xffd65345, 0xff619a42)[i].toInt(),
                seed = 100 + i,
                reversed = i == 1,
                scaleWidth = i == 2,
                params = style.params.toMutableList().apply { set(1, 10 + i * 10); set(2, 40 + i * 10) },
            ),
            nodes = mutableListOf(VectorGuideNode(50f, 70f + i * 70f), VectorGuideNode(340f, 70f + i * 70f)),
        ))
    }

    // Selecting 1 guide loads its tool into editor; selecting 2+ keeps editor untouched.
    engine.selectVectorGuide(guides[0].id)
    check(engine.currentColor == 0xff19568b.toInt() && engine.brushSize.toInt() == 10)
    engine.selectVectorGuide(guides[1].id, additive = true)
    engine.selectVectorGuide(guides[2].id, additive = true)
    check(engine.currentColor == 0xff19568b.toInt() && engine.brushSize.toInt() == 10)

    // Manual updateSelectedGuideAppearance isolates fields, respects locks, ignores no-ops.
    val before = guides.map { it.toJson().toString() }
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    check(engine.updateSelectedGuideAppearance(GuideAppearanceChange(size = 42)) == 3)
    check(engine.selectedVectorGuides().size == 3 && EsenhoNativeBridge.nativePeekUndoToken() != token)
    engine.vectorGuides.forEachIndexed { i, g ->
        val original = VectorGuideObject.fromJson(JSONObject(before[i]))
        check(g.nodes == original.nodes && g.appearance == original.appearance!!.copy(
            params = original.appearance!!.params.toMutableList().apply { set(1, 42) }))
    }
    check(engine.undo() && engine.vectorGuides.map { it.toJson().toString() } == before && engine.selectedVectorGuides().size == 3)
    check(engine.redo())
    val changedToken = EsenhoNativeBridge.nativePeekUndoToken()
    check(engine.updateSelectedGuideAppearance(GuideAppearanceChange(size = 42)) == 0 && EsenhoNativeBridge.nativePeekUndoToken() == changedToken)

    // Live bidirectional sync: changing 1 property patches ONLY that field across unlocked selected guides.
    engine.vectorGuides[0].locked = true
    engine.vectorGuides[1].geometryLocked = true
    val locked = engine.vectorGuides[0].toJson().toString()
    val g1Before = engine.vectorGuides[1].appearance!!
    val g2Before = engine.vectorGuides[2].appearance!!
    val sizeToken = EsenhoNativeBridge.nativePeekUndoToken()
    engine.brushSize = 20f
    engine.brushSize = 31f
    engine.brushSize = 55f
    check(engine.vectorGuides[0].toJson().toString() == locked)
    check(engine.vectorGuides[1].appearance == g1Before.copy(params = g1Before.params.toMutableList().apply { set(1, 55) }))
    check(engine.vectorGuides[2].appearance == g2Before.copy(params = g2Before.params.toMutableList().apply { set(1, 55) }))
    // Coalescing collapses rapid drag into 1 Undo token!
    check(engine.undo() && EsenhoNativeBridge.nativePeekUndoToken() == sizeToken)
    check(engine.vectorGuides[1].appearance == g1Before && engine.vectorGuides[2].appearance == g2Before)

    // FullBrush bulk swap preserves per-guide color, seed, reversed, scaleWidth silently!
    engine.endGuideToolGesture()
    val swapColors = engine.vectorGuides.map { it.appearance!!.color }
    val swapSeeds = engine.vectorGuides.map { it.appearance!!.seed }
    val swapReversed = engine.vectorGuides.map { it.appearance!!.reversed }
    val swapScale = engine.vectorGuides.map { it.appearance!!.scaleWidth }
    check(engine.selectBrushById("pixel_dither"))
    check(engine.vectorGuides[0].toJson().toString() == locked)
    for (i in 1..2) {
        val a = engine.vectorGuides[i].appearance!!
        check(a.engineId == "pixel_dither")
        check(a.color == swapColors[i]) { "Bulk brush swap overwrote color of guide $i" }
        check(a.seed == swapSeeds[i]) { "Bulk brush swap overwrote seed of guide $i" }
        check(a.reversed == swapReversed[i]) { "Bulk brush swap overwrote reversed of guide $i" }
        check(a.scaleWidth == swapScale[i]) { "Bulk brush swap overwrote scaleWidth of guide $i" }
    }
    // Engine-specific param targets only compatible guides!
    engine.vectorGuides[0].locked = false
    engine.selectVectorGuide(guides[0].id)
    engine.selectVectorGuide(guides[1].id, additive = true) // parametric + pixel_dither mixed
    check(engine.vectorGuides[0].appearance!!.engineId == "parametric" &&
        engine.vectorGuides[1].appearance!!.engineId == "pixel_dither")
    engine.onRasterToolChanged(GuideToolPatch.Param(58, 77))
    check(engine.vectorGuides[0].appearance!!.params[58] == 77)
    check(engine.vectorGuides[1].appearance!!.params[58] != 77)

    // SOLID_FILL accepts only color and opacity; LENS_FILTER ignores raster tool sync.
    engine.selectVectorGuide(null)
    val solid = engine.addVectorGuide(VectorGuideObject.rectangle(100f, 100f, 60f, 50f).apply {
        applyMode = VectorGuideApplyMode.SOLID_FILL
        appearance = GuideAppearance.solid(engine)
    })
    val lens = engine.addVectorGuide(VectorGuideObject.rectangle(220f, 100f, 60f, 50f).apply {
        applyMode = VectorGuideApplyMode.LENS_FILTER
    })
    val brushGuide = engine.addVectorGuide(VectorGuideObject(closed = false, appearance = style,
        nodes = mutableListOf(VectorGuideNode(20f, 30f), VectorGuideNode(90f, 30f))))
    engine.selectVectorGuide(solid.id)
    engine.selectVectorGuide(lens.id, additive = true)
    engine.selectVectorGuide(brushGuide.id, additive = true)
    val solidBefore = solid.appearance!!
    engine.brushSize = 61f
    check(solid.appearance == solidBefore && lens.appearance == null && brushGuide.appearance!!.params[1] == 61)
    engine.brushOpacity = 0.22f
    engine.currentColor = 0xffaa33cc.toInt()
    check(solid.appearance!!.params == listOf(0, 0, 22) && solid.appearance!!.color == 0xffaa33cc.toInt())
    check(brushGuide.appearance!!.params[2] == 22 && brushGuide.appearance!!.color == 0xffaa33cc.toInt())
    check(lens.appearance == null)

    // Exiting guide mode clears selection and keeps last guide brush in editor.
    engine.exitGuideMode()
    check(engine.selectedVectorGuideId == null && engine.selectedVectorGuides().isEmpty())
    check(engine.currentColor == 0xffaa33cc.toInt() && engine.brushSize.toInt() == 61)

    val archive = ByteArrayOutputStream().also { EsenhoProjectIO.save(engine, it) }
    val expected = engine.vectorGuides.map { it.toJson().toString() }
    EsenhoProjectIO.load(engine, archive.toByteArray().inputStream())
    check(engine.vectorGuides.map { it.toJson().toString() } == expected)
    println("Desktop guide selection appearance: bidirectional sync, coalesced undo, surgical bulk modify, FullBrush preservation, locks, exit mode and project passed")
}
