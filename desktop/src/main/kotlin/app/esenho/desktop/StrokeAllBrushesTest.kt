package app.esenho.desktop

import app.esenho.desktop.graphics.*
import app.esenho.nativeengine.*
import java.io.ByteArrayOutputStream
import org.json.JSONObject

/** Every shape becomes an inked editable stroke with its own brush snapshot. */
internal fun strokeAllBrushesTest(engine: EsenhoEngine) {
    val width = 256
    val height = 192
    fun Bitmap.pixels() = IntArray(this.width * this.height).also {
        getPixels(it, 0, this.width, 0, 0, this.width, this.height)
    }
    fun activeLayerPixels(): IntArray {
        val bitmap = Bitmap(width, height)
        return try {
            check(EsenhoNativeBridge.nativeLayerGetBitmap(engine.activeLayerIndex, bitmap))
            IntArray(width * height) { i ->
                val rgba = bitmap.rgbaBuffer.getInt(i * 4)
                (rgba and -0xff0100) or ((rgba and 255) shl 16) or (rgba ushr 16 and 255)
            }
        } finally { bitmap.recycle() }
    }
    fun line() = EditableStroke(
        closed = false,
        nodes = mutableListOf(StrokeNode(48f, 90f), StrokeNode(128f, 108f), StrokeNode(208f, 90f)),
    )
    fun applyViaUndo(stroke: EditableStroke): IntArray {
        val beforeLayer = activeLayerPixels()
        val count = engine.recordedStrokes().size
        val added = engine.addStroke(stroke)
        check(engine.recordedStrokes().size == count + 1 && added.appearance != null) { "Stroke was not recorded at creation" }
        val afterLayer = activeLayerPixels()
        check(engine.undo() && activeLayerPixels().contentEquals(beforeLayer) && engine.recordedStrokes().size == count) {
            "Undo failed to restore active layer and object log"
        }
        return afterLayer
    }
    fun assertRecordedApplyRefused(stroke: EditableStroke, reason: String) {
        val pixels = activeLayerPixels()
        val log = checkNotNull(EsenhoNativeBridge.nativeStrokeObjectsExport(engine.activeLayerIndex))
        val objects = engine.editableStrokeObjects.map { it.toJson().toString() }
        val token = EsenhoNativeBridge.nativePeekUndoToken()
        val candidate = stroke.deepCopy().copy(id = java.util.UUID.randomUUID().toString())
        engine.addStroke(candidate)
        check(engine.editableStrokeObjects.none { it.id == candidate.id }) { "Recorded stroke creation must refuse $reason" }
        val samePixels = activeLayerPixels().contentEquals(pixels)
        val sameLog = checkNotNull(EsenhoNativeBridge.nativeStrokeObjectsExport(engine.activeLayerIndex)).contentEquals(log)
        val sameObjects = engine.editableStrokeObjects.map { it.toJson().toString() } == objects
        val sameHistory = EsenhoNativeBridge.nativePeekUndoToken() == token
        check(samePixels && sameLog && sameObjects && sameHistory) {
            "Refusing $reason changed state: pixels=$samePixels log=$sameLog objects=$sameObjects history=$sameHistory"
        }
    }
    fun previewViaUndo(stroke: EditableStroke): IntArray {
        val before = activeLayerPixels()
        check(engine.pushUndoSnapshot() != 0L)
        check(stroke.renderAppearancePreviewToLayer(engine))
        val after = activeLayerPixels()
        check(engine.undo() && activeLayerPixels().contentEquals(before)) { "Preview undo changed the original raster" }
        return after
    }

    val destructive = setOf("blending_stump", "kneaded_eraser", "liquify_warp")
    val samples = linkedMapOf<String, IntArray>()
    var parametricStyle: StrokeAppearance? = null
    engine.createDocument(width, height, Color.TRANSPARENT)
    engine.currentTool = ToolMode.BRUSH
    engine.currentColor = 0xff19568b.toInt()
    for (brush in engine.brushCatalog.toList()) {
        engine.selectStroke(null)
        check(engine.selectBrushById(brush.id)) { "Cannot select ${brush.id}" }
        engine.brushSize = 12f
        engine.brushOpacity = 1f
        engine.setPresetParam(4, 100)
        val style = checkNotNull(StrokeAppearance.capture(engine)) { "Cannot capture ${brush.id}" }
        check(style.engineId == brush.id) { "Captured wrong engine for ${brush.id}" }
        check(style.pluginParams == engine.activeModel!!.params.map { it.id to it.currentVal }) {
            "Missing custom parameters for ${brush.id}"
        }
        val saved = style.toJson().toString()
        val copy = StrokeAppearance.fromJson(JSONObject(saved))
        check(copy.toJson().toString() == saved) { "Snapshot roundtrip changed ${brush.id}" }
        val firstParam = engine.activeModel?.params?.firstOrNull()
        val originalParam = firstParam?.currentVal
        firstParam?.let { p -> engine.setBrushCustomParam(0, if (p.currentVal == p.max) p.min else p.max) }
        check(style.toJson().toString() == saved) { "Snapshot aliases live parameters: ${brush.id}" }
        if (originalParam != null) engine.setBrushCustomParam(0, originalParam)
        // A supplied stroke appearance is retained independently of the editor.
        val stroke = line().copy(appearance = style.copy(seed = 12345))
        if (brush.id == "parametric") parametricStyle = stroke.appearance
        val beforeApply = checkNotNull(StrokeAppearance.capture(engine))
        val first = applyViaUndo(stroke)
        val second = applyViaUndo(stroke.deepCopy())
        check(first.contentEquals(second)) { "Unstable stroke apply: ${brush.id}" }
        check(engine.activeModel?.id == brush.id) { "Applying stroke changed current brush: ${brush.id}" }
        check(StrokeAppearance.capture(engine)!!.copy(seed = beforeApply.seed) == beforeApply) {
            "Applying stroke changed editor brush state: ${brush.id}"
        }
        if (brush.id !in destructive) check(first.any { it ushr 24 != 0 }) { "Empty stroke apply: ${brush.id}" }
        samples[brush.id] = first
    }

    val legacy = checkNotNull(parametricStyle).toJson().also {
        listOf("engine", "parameters", "jsCode", "jsParams", "jsSpacing", "toolMode").forEach(it::remove)
    }
    val legacyStyle = StrokeAppearance.fromJson(legacy)
    check(legacyStyle.engineId == "parametric" && legacyStyle.pluginParams.isEmpty() &&
        legacyStyle.jsCode.isEmpty() && legacyStyle.toolMode == ToolMode.BRUSH)
    check(engine.selectBrushById("parametric"))
    engine.brushSize = 12f
    engine.brushOpacity = 1f
    engine.currentColor = 0xff19568b.toInt()
    engine.setPresetParam(4, 100)
    check(applyViaUndo(line().copy(appearance = legacyStyle)).contentEquals(samples.getValue("parametric"))) { "Legacy stroke changed" }

    // Legacy ERASER_STROKE / SMUDGE_STROKE migrate cleanly to STROKE + toolMode.
    val legacyEraserJson = line().copy(appearance = legacyStyle).toJson().put("applyMode", "ERASER_STROKE")
    val legacyEraser = EditableStroke.fromJson(legacyEraserJson)
    check(legacyEraser.applyMode == StrokeOperation.STROKE && legacyEraser.appearance!!.toolMode == ToolMode.ERASER &&
        legacyEraser.appearance!!.isEraser)
    val legacySmudgeJson = line().copy(appearance = legacyStyle).toJson().put("applyMode", "SMUDGE_STROKE")
    val legacySmudge = EditableStroke.fromJson(legacySmudgeJson)
    check(legacySmudge.applyMode == StrokeOperation.STROKE && legacySmudge.appearance!!.toolMode == ToolMode.SMUDGE)

    // Current brush curves apply live and changing/binding them changes the result.
    check(engine.selectBrushById("pixel_dither"))
    val grid = engine.activeModel!!.params[0]
    engine.setBrushCustomParam(0, grid.max)
    val response = SavedBrushCurve("stroke-all-engines-grid", "Stroke engine grid", listOf(0f to 0f, 1f to 1f), "linear")
    check(engine.brushCurves.save(response))
    check(engine.brushCurves.bind(BrushParameterCurve(
        BrushCurveTarget(10000, grid.name, grid.min.toFloat(), grid.max.toFloat(), owner = "wasm:pixel_dither"),
        response.id, input = "stroke_progress")))
    val curved = applyViaUndo(line())
    check(engine.brushCurves.unbind(10000) && engine.brushCurves.delete(response.id, emptyMap()))
    val uncurved = applyViaUndo(line())
    check(!curved.contentEquals(uncurved)) { "Stroke did not follow the editor's current brush curve" }

    // Backdrop curves, destructive brushes, alpha lock, and selection clipping on apply.
    val backdropCurve = SavedBrushCurve("stroke-backdrop", "Stroke backdrop", listOf(0f to 1f, 1f to 1f), "linear")
    val curveBackdrop = Bitmap(width, height)
    for (y in 28 until height - 28) for (x in 28 until width - 28) {
        curveBackdrop.setPixel(x, y, if ((x / 6 + y / 6) % 2 == 0) 0xff19568b.toInt() else 0xffe4a54c.toInt())
    }
    fun applyOverride(style: StrokeAppearance): IntArray {
        engine.createDocument(width, height, Color.TRANSPARENT)
        EsenhoNativeBridge.nativeLayerDrawBitmap(engine.activeLayerIndex, curveBackdrop, 0, 0, width, height)
        val stroke = line()
        check(stroke.renderAppearancePreviewToLayer(engine, style))
        return engine.rasterBitmap()!!.pixels()
    }
    val baseStyle = checkNotNull(StrokeAppearance.capture(engine))
    val parameters = baseStyle.params.toMutableList().apply {
        set(1, 24); set(2, 100); set(4, 100)
        set(10, 0); set(11, 0); set(34, 0)
    }
    for (id in listOf(10, 11, 34)) {
        val binding = BrushParameterCurve(BrushCurveTarget(id, "Stroke backdrop $id", 0f, 100f),
            backdropCurve.id, input = "stroke_progress")
        val style = baseStyle.copy(
            color = 0xffef314b.toInt(), params = parameters, curves = listOf(binding to backdropCurve),
        )
        val reference = style.copy(params = parameters.toMutableList().apply { set(id, 100) }, curves = emptyList())
        check(applyOverride(style).contentEquals(applyOverride(reference))) {
            "Curve $id with zero base differs from explicit parameter"
        }
    }

    for (id in destructive) {
        engine.createDocument(width, height, Color.TRANSPARENT)
        EsenhoNativeBridge.nativeLayerDrawBitmap(engine.activeLayerIndex, curveBackdrop, 0, 0, width, height)
        val raster = engine.rasterBitmap()!!.pixels()
        val layerBefore = activeLayerPixels()
        check(engine.selectBrushById(id))
        engine.brushSize = 24f
        engine.brushOpacity = 1f
        engine.setPresetParam(4, 100)
        val stroke = engine.addStroke(line())
        check(engine.recordedStrokes().single().objectId == stroke.id)
        val applied = engine.rasterBitmap()!!.pixels()
        check(!applied.contentEquals(raster)) { "Backdrop brush had no effect when applied: $id" }
        check(engine.undo() && engine.rasterBitmap()!!.pixels().contentEquals(raster))
        EsenhoNativeBridge.nativeLayerSetAlphaLock(engine.activeLayerIndex, 1)
        val lockedBefore = activeLayerPixels()
        val lockedStroke = engine.addStroke(line())
        check(engine.recordedStrokes().single().objectId == lockedStroke.id)
        val lockedAfter = activeLayerPixels()
        check(lockedBefore.indices.all { i -> lockedBefore[i] ushr 24 == lockedAfter[i] ushr 24 }) {
            "Backdrop stroke changed locked alpha: $id"
        }
        check(engine.undo() && activeLayerPixels().contentEquals(lockedBefore)) {
            "Alpha-locked stroke undo failed to restore active layer: $id"
        }
        EsenhoNativeBridge.nativeLayerSetAlphaLock(engine.activeLayerIndex, 0)
        engine.selectRect(0, 0, width / 2, height, SelectionOp.REPLACE)
        // The legacy preview renderer supports selection masks; recorded objects refuse them.
        assertRecordedApplyRefused(stroke, "an active raster selection")
        val clipped = previewViaUndo(stroke)
        // Preview returns layer pixels; the display raster includes the checkerboard.
        check(clipped.indices.filter { it % width >= width / 2 }.all { clipped[it] == layerBefore[it] })
        check(clipped.indices.any { it % width < width / 2 && clipped[it] != layerBefore[it] })
        engine.clearSelection()
    }
    curveBackdrop.recycle()

    // Hatch with autoClip respects boundary; current ERASER applies erasing hatch too.
    engine.createDocument(width, height, Color.TRANSPARENT)
    val hatchBackdrop = Bitmap(width, height).apply { eraseColor(0xff19568b.toInt()) }
    EsenhoNativeBridge.nativeLayerDrawBitmap(engine.activeLayerIndex, hatchBackdrop, 0, 0, width, height)
    val hatchBase = engine.rasterBitmap()!!.pixels()
    check(engine.selectBrushById("kneaded_eraser"))
    engine.brushSize = 24f
    engine.brushOpacity = 1f
    engine.setPresetParam(4, 100)
    val hatch = engine.addStroke(EditableStroke.rectangle(128f, 96f, 88f, 56f).apply {
        applyMode = StrokeOperation.BRUSH_FILL
        fillConfig = StrokeFillConfig(spacing = 8f, angleDeg = 0f, autoClip = true, jitter = 0f, seed = 27)
    })
    check(engine.recordedStrokes().single().objectId == hatch.id)
    val hatchApplied = engine.rasterBitmap()!!.pixels()
    check(hatchApplied.indices.any { hatchApplied[it] != hatchBase[it] })
    check(hatchApplied.indices.filter { it % width < 82 || it % width > 174 || it / width < 66 || it / width > 126 }
        .all { hatchApplied[it] == hatchBase[it] }) { "Backdrop hatch escaped its clipping shape" }

    // ERASER, SMUDGE, and BLEND tool modes come from the editor at apply time.
    engine.createDocument(width, height, Color.TRANSPARENT)
    EsenhoNativeBridge.nativeLayerDrawBitmap(engine.activeLayerIndex, hatchBackdrop, 0, 0, width, height)
    engine.selectStroke(null)
    check(engine.selectBrushById("parametric"))
    engine.brushSize = 24f
    engine.brushOpacity = 1f
    engine.setPresetParam(4, 100)
    engine.currentTool = ToolMode.ERASER
    val eraserStroke = engine.addStroke(line())
    check(engine.recordedStrokes().single().objectId == eraserStroke.id)
    check(activeLayerPixels()[108 * width + 128] ushr 24 < 255) { "ERASER tool did not erase stroke" }
    check(engine.undo())
    engine.currentTool = ToolMode.BRUSH

    engine.createDocument(width, height, Color.TRANSPARENT)
    val split = Bitmap(width, height)
    for (y in 0 until height) for (x in 0 until width) {
        split.setPixel(x, y, if (x < 128) 0xffd65345.toInt() else 0xff19568b.toInt())
    }
    EsenhoNativeBridge.nativeLayerDrawBitmap(engine.activeLayerIndex, split, 0, 0, width, height)
    for (mode in listOf(ToolMode.SMUDGE, ToolMode.BLEND)) {
        engine.selectStroke(null)
        engine.currentTool = mode
        engine.brushSize = 24f
        engine.brushOpacity = 1f
        engine.setPresetParam(4, 100)
        val captured = checkNotNull(StrokeAppearance.capture(engine))
        check(captured.toolMode == mode && captured.needsBackdrop)
        val before = activeLayerPixels()
        val g = engine.addStroke(line())
        check(engine.recordedStrokes().single().objectId == g.id)
        val after = activeLayerPixels()
        check(!after.contentEquals(before)) { "$mode stroke had no effect when applied" }
        check(engine.undo() && activeLayerPixels().contentEquals(before))
        val h = engine.addStroke(EditableStroke.rectangle(128f, 96f, 80f, 60f).apply {
            applyMode = StrokeOperation.BRUSH_FILL
            fillConfig = StrokeFillConfig(spacing = 10f, angleDeg = 0f, autoClip = true)
        })
        check(engine.recordedStrokes().single().objectId == h.id)
        check(!activeLayerPixels().contentEquals(before)) { "$mode hatch had no effect when applied" }
        check(engine.undo() && activeLayerPixels().contentEquals(before))
    }
    split.recycle()
    engine.currentTool = ToolMode.BRUSH

    // JS preview follows the current brush; recorded application explicitly refuses JS engines.
    engine.createDocument(width, height, Color.TRANSPARENT)
    engine.selectStroke(null)
    val script = JsProceduralBrushDef(
        id = "stroke-all-brushes",
        title = "Stroke JS brush",
        spacing = .18f,
        code = """({
            renderDab(s,x,y,r,p,a,v,color) {
                s.fillCircle(x,y,Math.max(1,r*.5),color,.7);
            }
        })""",
    )
    check(engine.saveJsBrush(script) && engine.selectJsBrush(script.id))
    engine.brushSize = 12f
    engine.brushOpacity = .8f
    val jsStroke = line()
    assertRecordedApplyRefused(jsStroke, "a JavaScript brush engine")
    val jsPixels = previewViaUndo(jsStroke)
    check(jsPixels.any { it ushr 24 != 0 }) { "Empty JavaScript stroke" }
    check(engine.selectBrushById("parametric"))
    val nativePixels = applyViaUndo(line())
    check(!jsPixels.contentEquals(nativePixels)) { "Stroke stayed bound to its old JS brush" }
    check(engine.deleteJsBrush(script.id))

    // Project roundtrip preserves geometry/fill and keeps using the editor brush.
    hatchBackdrop.recycle()
    engine.createDocument(width, height, Color.TRANSPARENT)
    val sampling = engine.addStroke(line())
    val saved = ByteArrayOutputStream().also { EsenhoProjectIO.save(engine, it) }.toByteArray()
    EsenhoProjectIO.load(engine, saved.inputStream())
    val storedStyle = checkNotNull(engine.editableStrokeObjects.single().appearance)
    engine.selectBrushById("parametric")
    engine.currentColor = 0xff19568b.toInt()
    engine.brushSize = 24f
    engine.brushOpacity = 1f
    engine.setPresetParam(4, 100)
    val beforeRoundtrip = activeLayerPixels()
    check(engine.editableStrokeObjects.single().appearance == storedStyle)
    check(activeLayerPixels().contentEquals(beforeRoundtrip))
    check(engine.updateStrokeFromCurrentBrush(sampling.id))
    check(engine.recordedStrokes().size == 1 && !activeLayerPixels().contentEquals(beforeRoundtrip))

    println("Desktop stroke engines: ${samples.size} recorded native brushes, ERASER/SMUDGE/BLEND, JS/selection preview and nonmutating recording refusal, clipping, migration and apply/undo passed")
}
