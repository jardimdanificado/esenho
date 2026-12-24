package app.esenho.desktop

import app.esenho.desktop.graphics.*
import app.esenho.nativeengine.*
import java.io.ByteArrayOutputStream
import org.json.JSONObject

internal fun guideSelectionAppearanceTest(engine: EsenhoEngine) {
    engine.createDocument(400, 300, Color.TRANSPARENT)
    engine.selectVectorGuide(null)
    engine.selectPreset(BrushPresetModel.fromJson(JSONObject().put("name", "Batch").put("id", "guide-batch")), false)
    engine.currentColor = 0xff19568b.toInt()
    engine.brushSize = 23f
    engine.brushOpacity = .64f
    val guides = (0..2).map { i ->
        engine.addVectorGuide(VectorGuideObject(
            closed = false,
            nodes = mutableListOf(VectorGuideNode(50f, 70f + i * 70f), VectorGuideNode(340f, 70f + i * 70f)),
        ))
    }
    check(guides.all { it.appearance == null })

    // Selecting guides never replaces the user's brush, color, opacity or tool.
    engine.currentColor = 0xffaa33cc.toInt()
    engine.brushSize = 61f
    engine.brushOpacity = .22f
    engine.currentTool = ToolMode.BRUSH
    engine.selectVectorGuide(guides[0].id)
    engine.selectVectorGuide(guides[1].id, additive = true)
    check(engine.currentColor == 0xffaa33cc.toInt() && engine.brushSize.toInt() == 61 && engine.brushOpacity == .22f)
    engine.selectVectorGuide(guides[2].id)
    check(engine.currentColor == 0xffaa33cc.toInt() && engine.brushSize.toInt() == 61 && engine.brushOpacity == .22f)

    // Changing the editor brush never writes a private appearance into selected guides.
    engine.currentColor = 0xffaa33cc.toInt()
    engine.brushSize = 42f
    engine.brushOpacity = .5f
    engine.currentTool = ToolMode.BRUSH
    check(engine.vectorGuides.all { it.appearance == null })
    val before = engine.vectorGuides.map { it.toJson().toString() }
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    check(EsenhoNativeBridge.nativePeekUndoToken() == token)
    check(engine.vectorGuides.map { it.toJson().toString() } == before)
    engine.currentColor = 0xff3311aa.toInt()
    engine.brushSize = 12f
    engine.currentTool = ToolMode.ERASER
    check(engine.currentColor == 0xff3311aa.toInt())
    engine.currentTool = ToolMode.BRUSH

    // Exiting guide mode clears selection and keeps the editor brush intact.
    engine.exitGuideMode()
    check(engine.selectedVectorGuideId == null && engine.selectedVectorGuides().isEmpty())
    check(engine.currentColor == 0xff3311aa.toInt() && engine.brushSize.toInt() == 12)

    val archive = ByteArrayOutputStream().also { EsenhoProjectIO.save(engine, it) }
    val expected = engine.vectorGuides.map { it.toJson().toString() }
    EsenhoProjectIO.load(engine, archive.toByteArray().inputStream())
    check(engine.vectorGuides.map { it.toJson().toString() } == expected)
    check(engine.vectorGuides.all { it.appearance == null })
    check(engine.currentColor == 0xff3311aa.toInt() && engine.brushSize.toInt() == 12) {
        "Project load replaced the editor brush with a guide brush"
    }
    println("Desktop guide selection: selection never syncs brush/color/tool, live editor edits stay isolated, exit and project passed")
}
