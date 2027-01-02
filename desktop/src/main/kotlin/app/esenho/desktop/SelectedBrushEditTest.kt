package app.esenho.desktop

import app.esenho.desktop.platform.Context
import app.esenho.desktop.graphics.Color
import app.esenho.nativeengine.*
import java.io.ByteArrayOutputStream
import org.json.JSONObject

/** Integration coverage through the same setters used by brush/preset/parameter controls. */
object SelectedBrushEditTestRunner {
@JvmStatic fun main(args: Array<String>) {
    val engine = EsenhoEngine(Context(), 320, 240)
    engine.initEngine(320, 240)
    selectedBrushEditTest(engine)
    kotlin.system.exitProcess(0)
}
}

internal fun selectedBrushEditTest(engine: EsenhoEngine) {
    engine.createDocument(320, 240, Color.TRANSPARENT)
    engine.selectPreset(BrushPresetModel.fromJson(JSONObject().put("name", "Edit").put("id", "selected-edit")), false)
    engine.currentColor = 0xff19568b.toInt()
    engine.brushSize = 12f
    engine.brushOpacity = .8f
    val strokes = (0..3).map { i -> engine.addStroke(EditableStroke(closed = false,
        nodes = mutableListOf(StrokeNode(40f, 35f + i * 50f), StrokeNode(270f, 35f + i * 50f)))) }
    val ids = strokes.map { it.id }
    fun objects() = ids.map { id -> engine.editableStrokeObjects.single { it.id == id } }
    fun styles() = objects().map { checkNotNull(it.appearance) }
    fun pixels(): IntArray = engine.getRenderBitmap()!!.toImage().getRGB(0, 0, 320, 240, null, 0, 320)
    val original = styles()
    val geometry = objects().map { it.nodes.toList() }
    val before = pixels()
    // Drawing defaults remain independent, even though the last created object is selected.
    engine.brushSize = 43f
    check(styles() == original && pixels().contentEquals(before))
    engine.strokeController.tool = StrokeTool.TRANSFORM
    engine.selectStroke(ids[0])
    check(engine.selectedStrokeIndex == null && engine.selectedStrokeBounds == null && engine.selectedStrokeSamples == null)
    check(engine.brushSize.toInt() == 12 && engine.currentColor == original[0].color)
    check(styles() == original && pixels().contentEquals(before))
    val selectedToken = EsenhoNativeBridge.nativePeekUndoToken()
    engine.brushSize = 25f
    engine.brushSize = 29f
    check(styles()[0].params[1] == 29 && styles().drop(1) == original.drop(1))
    val changed = pixels()
    check(!changed.contentEquals(before)) { "Setter did not replay existing stroke" }
    check(engine.undo())
    check(styles() == original && pixels().contentEquals(before)) { "Coalesced undo did not restore exact pixels" }
    check(EsenhoNativeBridge.nativePeekUndoToken() == selectedToken)
    check(engine.redo() && pixels().contentEquals(changed) && styles()[0].params[1] == 29)
    check(engine.selectedStrokeId == ids[0] && engine.brushSize.toInt() == 29)

    engine.selectEditableStrokes(ids.take(3))
    check(engine.selectedStrokeBounds == null)
    objects()[2].locked = true
    val beforeBatch = styles()
    engine.currentColor = 0xffcc3355.toInt()
    check(styles().take(2).all { it.color == 0xffcc3355.toInt() })
    check(styles().drop(2) == beforeBatch.drop(2)) { "Locked/unselected stroke changed" }
    val colors = styles().map { it.color }
    val seeds = styles().map { it.seed }
    engine.selectPreset(BrushPresetModel.fromJson(JSONObject().put("name", "Replacement").put("id", "replacement")
        .put("size", 18).put("opacity", 45)), false)
    check(styles().take(2).all { it.name == "Replacement" && it.params[1] == 18 && it.params[2] == 45 })
    check(styles().map { it.seed } == seeds && styles().map { it.color } == colors)
    check(styles().drop(2) == beforeBatch.drop(2))
    engine.setPresetParam(4, 37)
    engine.setPressureResponse("hard", 10, 88)
    check(styles().take(2).all { it.params[4] == 37 && it.pressureCurve == "hard" && it.pressureMin == 10 && it.pressureMax == 88 })
    check(objects().map { it.nodes.toList() } == geometry)
    val stable = styles()
    engine.strokeToolSyncEnabled = false
    engine.brushSize = 77f
    check(styles() == stable)
    engine.strokeToolSyncEnabled = true

    val archive = ByteArrayOutputStream().also { EsenhoProjectIO.save(engine, it) }.toByteArray()
    val savedPixels = pixels()
    val savedObjects = objects().map { it.toJson().toString() }
    EsenhoProjectIO.load(engine, archive.inputStream())
    check(objects().map { it.toJson().toString() } == savedObjects && pixels().contentEquals(savedPixels))
    engine.exitStrokeMode()
    check(engine.selectedStrokeId == null && engine.selectedStrokeIds.isEmpty() && engine.selectedStrokeBounds == null)
    engine.brushSize = 9f
    check(styles() == stable && pixels().contentEquals(savedPixels))
    println("Selected brush editing: exact replay/undo/redo, coalescing, selection controls, multi-edit, locked/unselected isolation, preset/color/flow/pressure, geometry and project passed")
}
