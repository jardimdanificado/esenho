package app.esenho.desktop

import app.esenho.desktop.graphics.*
import app.esenho.nativeengine.*
import java.io.ByteArrayOutputStream
import org.json.JSONObject

internal fun strokeSelectionAppearanceTest(engine: EsenhoEngine) {
    engine.createDocument(400, 300, Color.TRANSPARENT)
    engine.selectStroke(null)
    engine.selectPreset(BrushPresetModel.fromJson(JSONObject().put("name", "Batch").put("id", "stroke-batch")), false)
    engine.currentColor = 0xff19568b.toInt()
    engine.brushSize = 23f
    engine.brushOpacity = .64f
    val strokes = (0..2).map { i ->
        engine.addStroke(EditableStroke(
            closed = false,
            nodes = mutableListOf(StrokeNode(50f, 70f + i * 70f), StrokeNode(340f, 70f + i * 70f)),
        ))
    }
    val appearances = strokes.map { checkNotNull(it.appearance) }
    check(appearances.all { it.color == 0xff19568b.toInt() })
    check(engine.recordedStrokes().size == 3)

    // Selecting strokes never replaces the user's brush, color, opacity or tool.
    engine.currentColor = 0xffaa33cc.toInt()
    engine.brushSize = 61f
    engine.brushOpacity = .22f
    engine.currentTool = ToolMode.BRUSH
    engine.selectStroke(strokes[0].id)
    engine.selectStroke(strokes[1].id, additive = true)
    check(engine.currentColor == 0xffaa33cc.toInt() && engine.brushSize.toInt() == 61 && engine.brushOpacity == .22f)
    engine.selectStroke(strokes[2].id)
    check(engine.currentColor == 0xffaa33cc.toInt() && engine.brushSize.toInt() == 61 && engine.brushOpacity == .22f)

    // Changing the editor brush leaves recorded appearances untouched.
    engine.currentColor = 0xffaa33cc.toInt()
    engine.brushSize = 42f
    engine.brushOpacity = .5f
    engine.currentTool = ToolMode.BRUSH
    check(engine.editableStrokeObjects.map { it.appearance } == appearances)
    val before = engine.editableStrokeObjects.map { it.toJson().toString() }
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    check(EsenhoNativeBridge.nativePeekUndoToken() == token)
    check(engine.editableStrokeObjects.map { it.toJson().toString() } == before)
    engine.currentColor = 0xff3311aa.toInt()
    engine.brushSize = 12f
    engine.currentTool = ToolMode.ERASER
    check(engine.currentColor == 0xff3311aa.toInt())
    engine.currentTool = ToolMode.BRUSH

    // Exiting stroke mode clears selection and keeps the editor brush intact.
    engine.exitStrokeMode()
    check(engine.selectedStrokeId == null && engine.selectedEditableStrokes().isEmpty())
    check(engine.currentColor == 0xff3311aa.toInt() && engine.brushSize.toInt() == 12)

    val archive = ByteArrayOutputStream().also { EsenhoProjectIO.save(engine, it) }
    val expected = engine.editableStrokeObjects.map { it.toJson().toString() }
    EsenhoProjectIO.load(engine, archive.toByteArray().inputStream())
    check(engine.editableStrokeObjects.map { it.toJson().toString() } == expected)
    check(engine.editableStrokeObjects.map { it.appearance } == appearances)
    check(engine.currentColor == 0xff3311aa.toInt() && engine.brushSize.toInt() == 12) {
        "Project load replaced the editor brush with a stroke brush"
    }
    println("Desktop stroke selection: selection never syncs brush/color/tool, live editor edits stay isolated, exit and project passed")
}
