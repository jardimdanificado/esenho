package app.esenho.desktop

import app.esenho.desktop.graphics.*
import app.esenho.nativeengine.*
import java.io.ByteArrayOutputStream

internal fun guideSelectionAppearanceTest(engine: EsenhoEngine) {
    engine.createDocument(400, 300, Color.TRANSPARENT)
    engine.selectPreset(BrushPresetModel.fromJson(org.json.JSONObject().put("name", "Batch").put("id", "guide-batch")), false)
    val style = checkNotNull(GuideAppearance.capture(engine))
    val guides = (0..2).map { i -> engine.addVectorGuide(VectorGuideObject(closed = false,
        appearance = style.copy(color = listOf(0xff19568b, 0xffd65345, 0xff619a42)[i].toInt(),
            params = style.params.toMutableList().apply { set(1, 10 + i * 10); set(2, 40 + i * 10) }),
        nodes = mutableListOf(VectorGuideNode(50f, 70f + i * 70f), VectorGuideNode(340f, 70f + i * 70f)))) }
    engine.selectVectorGuide(guides[0].id)
    engine.selectVectorGuide(guides[1].id, additive = true)
    engine.selectVectorGuide(guides[2].id, additive = true)
    val before = guides.map { it.toJson().toString() }
    val params = checkNotNull(GuideAppearance.capture(engine))
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    check(engine.updateSelectedGuideAppearance(GuideAppearanceChange(size = 42)) == 3)
    check(engine.selectedVectorGuides().size == 3 && EsenhoNativeBridge.nativePeekUndoToken() != token)
    engine.vectorGuides.forEachIndexed { i, g ->
        val original = VectorGuideObject.fromJson(org.json.JSONObject(before[i]))
        check(g.nodes == original.nodes && g.appearance == original.appearance!!.copy(
            params = original.appearance!!.params.toMutableList().apply { set(1, 42) }))
    }
    check(engine.undo() && engine.vectorGuides.map { it.toJson().toString() } == before && engine.selectedVectorGuides().size == 3)
    check(engine.redo())
    val changedToken = EsenhoNativeBridge.nativePeekUndoToken()
    check(engine.updateSelectedGuideAppearance(GuideAppearanceChange(size = 42)) == 0 && EsenhoNativeBridge.nativePeekUndoToken() == changedToken)
    engine.vectorGuides[0].locked = true
    engine.vectorGuides[1].geometryLocked = true
    val locked = engine.vectorGuides[0].toJson().toString()
    val color = 0xffaa33cc.toInt()
    check(engine.updateSelectedGuideAppearance(GuideAppearanceChange(opacity = 17, color = color)) == 2)
    check(engine.vectorGuides[0].toJson().toString() == locked)
    check(engine.vectorGuides.drop(1).all { it.appearance!!.color == color && it.appearance!!.params[2] == 17 })
    check(engine.undo() && engine.selectedVectorGuides().size == 3)
    check(GuideAppearance.capture(engine)!!.copy(seed = params.seed) == params)

    val solid = engine.addVectorGuide(VectorGuideObject.rectangle(100f, 100f, 60f, 50f).apply {
        applyMode = VectorGuideApplyMode.SOLID_FILL
        appearance = GuideAppearance.solid(engine)
    })
    val plain = engine.addVectorGuide(VectorGuideObject(closed = false, nodes = mutableListOf(VectorGuideNode(20f, 30f), VectorGuideNode(90f, 30f))))
    val eraser = engine.addVectorGuide(plain.copy(id = java.util.UUID.randomUUID().toString(), applyMode = VectorGuideApplyMode.ERASER_STROKE))
    engine.selectVectorGuide(solid.id)
    engine.selectVectorGuide(plain.id, additive = true)
    engine.selectVectorGuide(eraser.id, additive = true)
    val solidBefore = solid.appearance
    check(engine.updateSelectedGuideAppearance(GuideAppearanceChange(size = 55, flow = 23, reversed = true)) == 0)
    check(solid.appearance == solidBefore && plain.appearance == null && eraser.appearance == null)
    check(engine.updateSelectedGuideAppearance(GuideAppearanceChange(enabled = true)) == 1 && plain.rendersAppearance)
    check(engine.updateSelectedGuideAppearance(GuideAppearanceChange(opacity = 22)) == 2)
    check(solid.appearance!!.params == listOf(0, 0, 22) && plain.appearance!!.params[2] == 22 && eraser.appearance == null)
    check(engine.updateSelectedGuideAppearance(GuideAppearanceChange(enabled = false)) == 2)
    check(!solid.rendersAppearance && !plain.rendersAppearance)
    check(engine.undo() && engine.selectedVectorGuides().size == 3)
    val archive = ByteArrayOutputStream().also { EsenhoProjectIO.save(engine, it) }
    val expected = engine.vectorGuides.map { it.toJson().toString() }
    EsenhoProjectIO.load(engine, archive.toByteArray().inputStream())
    check(engine.vectorGuides.map { it.toJson().toString() } == expected)
    println("Desktop guide selection appearance: one undo, mixed values, field isolation, locks, solid/brush compatibility and project passed")
}
