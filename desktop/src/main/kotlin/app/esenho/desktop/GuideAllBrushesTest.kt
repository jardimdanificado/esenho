package app.esenho.desktop

import app.esenho.desktop.graphics.*
import app.esenho.nativeengine.*
import java.io.ByteArrayOutputStream
import org.json.JSONObject

/** Every guide renders with the editor's current brush, color and tool when applied. */
internal fun guideAllBrushesTest(engine: EsenhoEngine) {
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
    fun line() = VectorGuideObject(
        closed = false,
        nodes = mutableListOf(VectorGuideNode(48f, 90f), VectorGuideNode(128f, 108f), VectorGuideNode(208f, 90f)),
    )
    fun applyViaUndo(guide: VectorGuideObject): IntArray {
        val added = engine.addVectorGuide(guide)
        val beforeRender = engine.getRenderBitmap()!!.pixels()
        val beforeLayer = activeLayerPixels()
        check(beforeRender.contentEquals(engine.rasterBitmap()!!.pixels())) {
            "Unapplied guide leaked into getRenderBitmap()"
        }
        check(engine.applyVectorGuide(added.id)) { "applyVectorGuide failed" }
        val afterLayer = activeLayerPixels()
        check(engine.undo() && activeLayerPixels().contentEquals(beforeLayer)) {
            "Undo failed to restore active layer"
        }
        engine.removeVectorGuide(added.id)
        return afterLayer
    }

    val destructive = setOf("blending_stump", "kneaded_eraser", "liquify_warp")
    val samples = linkedMapOf<String, IntArray>()
    engine.createDocument(width, height, Color.TRANSPARENT)
    engine.currentTool = ToolMode.BRUSH
    engine.currentColor = 0xff19568b.toInt()
    for (brush in engine.brushCatalog.toList()) {
        engine.selectVectorGuide(null)
        check(engine.selectBrushById(brush.id)) { "Cannot select ${brush.id}" }
        engine.brushSize = 12f
        engine.brushOpacity = 1f
        engine.setPresetParam(4, 100)
        val style = checkNotNull(GuideAppearance.capture(engine)) { "Cannot capture ${brush.id}" }
        check(style.engineId == brush.id) { "Captured wrong engine for ${brush.id}" }
        check(style.pluginParams == engine.activeModel!!.params.map { it.id to it.currentVal }) {
            "Missing custom parameters for ${brush.id}"
        }
        val saved = style.toJson().toString()
        val copy = GuideAppearance.fromJson(JSONObject(saved))
        check(copy.toJson().toString() == saved) { "Snapshot roundtrip changed ${brush.id}" }
        val firstParam = engine.activeModel?.params?.firstOrNull()
        val originalParam = firstParam?.currentVal
        firstParam?.let { p -> engine.setBrushCustomParam(0, if (p.currentVal == p.max) p.min else p.max) }
        check(style.toJson().toString() == saved) { "Snapshot aliases live parameters: ${brush.id}" }
        if (originalParam != null) engine.setBrushCustomParam(0, originalParam)
        // Stale per-guide appearance must be ignored by engine apply.
        val guide = line().copy(appearance = style.copy(seed = 12345, color = 0xff00ff00.toInt()))
        val beforeApply = checkNotNull(GuideAppearance.capture(engine))
        val first = applyViaUndo(guide)
        val second = applyViaUndo(guide.deepCopy())
        check(first.contentEquals(second)) { "Unstable guide apply: ${brush.id}" }
        check(engine.activeModel?.id == brush.id) { "Applying guide changed current brush: ${brush.id}" }
        check(GuideAppearance.capture(engine)!!.copy(seed = beforeApply.seed) == beforeApply) {
            "Applying guide changed editor brush state: ${brush.id}"
        }
        if (brush.id !in destructive) check(first.any { it ushr 24 != 0 }) { "Empty guide apply: ${brush.id}" }
        samples[brush.id] = first
    }

    val legacy = checkNotNull(GuideAppearance.capture(engine)).toJson().also {
        listOf("engine", "parameters", "jsCode", "jsParams", "jsSpacing", "toolMode").forEach(it::remove)
    }
    val legacyStyle = GuideAppearance.fromJson(legacy)
    check(legacyStyle.engineId == "parametric" && legacyStyle.pluginParams.isEmpty() &&
        legacyStyle.jsCode.isEmpty() && legacyStyle.toolMode == ToolMode.BRUSH)
    check(engine.selectBrushById("parametric"))
    engine.brushSize = 12f
    engine.brushOpacity = 1f
    engine.currentColor = 0xff19568b.toInt()
    engine.setPresetParam(4, 100)
    check(applyViaUndo(line()).contentEquals(samples.getValue("parametric"))) { "Legacy guide changed" }

    // Legacy ERASER_STROKE / SMUDGE_STROKE migrate cleanly to STROKE + toolMode.
    val legacyEraserJson = line().copy(appearance = legacyStyle).toJson().put("applyMode", "ERASER_STROKE")
    val legacyEraser = VectorGuideObject.fromJson(legacyEraserJson)
    check(legacyEraser.applyMode == VectorGuideApplyMode.STROKE && legacyEraser.appearance!!.toolMode == ToolMode.ERASER &&
        legacyEraser.appearance!!.isEraser)
    val legacySmudgeJson = line().copy(appearance = legacyStyle).toJson().put("applyMode", "SMUDGE_STROKE")
    val legacySmudge = VectorGuideObject.fromJson(legacySmudgeJson)
    check(legacySmudge.applyMode == VectorGuideApplyMode.STROKE && legacySmudge.appearance!!.toolMode == ToolMode.SMUDGE)

    // Current brush curves apply live and changing/binding them changes the result.
    check(engine.selectBrushById("pixel_dither"))
    val grid = engine.activeModel!!.params[0]
    engine.setBrushCustomParam(0, grid.max)
    val response = SavedBrushCurve("guide-all-engines-grid", "Guide engine grid", listOf(0f to 0f, 1f to 1f), "linear")
    check(engine.brushCurves.save(response))
    check(engine.brushCurves.bind(BrushParameterCurve(
        BrushCurveTarget(10000, grid.name, grid.min.toFloat(), grid.max.toFloat(), owner = "wasm:pixel_dither"),
        response.id, input = "guide_progress")))
    val curved = applyViaUndo(line())
    check(engine.brushCurves.unbind(10000) && engine.brushCurves.delete(response.id, emptyMap()))
    val uncurved = applyViaUndo(line())
    check(!curved.contentEquals(uncurved)) { "Guide did not follow the editor's current brush curve" }

    // Backdrop curves, destructive brushes, alpha lock, and selection clipping on apply.
    val backdropCurve = SavedBrushCurve("guide-backdrop", "Guide backdrop", listOf(0f to 1f, 1f to 1f), "linear")
    val curveBackdrop = Bitmap(width, height)
    for (y in 28 until height - 28) for (x in 28 until width - 28) {
        curveBackdrop.setPixel(x, y, if ((x / 6 + y / 6) % 2 == 0) 0xff19568b.toInt() else 0xffe4a54c.toInt())
    }
    fun applyOverride(style: GuideAppearance): IntArray {
        engine.createDocument(width, height, Color.TRANSPARENT)
        EsenhoNativeBridge.nativeLayerDrawBitmap(engine.activeLayerIndex, curveBackdrop, 0, 0, width, height)
        val guide = line()
        check(guide.applyAppearanceToLayer(engine, style))
        return engine.rasterBitmap()!!.pixels()
    }
    val baseStyle = checkNotNull(GuideAppearance.capture(engine))
    val parameters = baseStyle.params.toMutableList().apply {
        set(1, 24); set(2, 100); set(4, 100)
        set(10, 0); set(11, 0); set(34, 0)
    }
    for (id in listOf(10, 11, 34)) {
        val binding = BrushParameterCurve(BrushCurveTarget(id, "Guide backdrop $id", 0f, 100f),
            backdropCurve.id, input = "guide_progress")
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
        check(engine.selectBrushById(id))
        engine.brushSize = 24f
        engine.brushOpacity = 1f
        engine.setPresetParam(4, 100)
        val guide = engine.addVectorGuide(line())
        check(engine.applyVectorGuide(guide.id))
        val applied = engine.rasterBitmap()!!.pixels()
        check(!applied.contentEquals(raster)) { "Backdrop brush had no effect when applied: $id" }
        check(engine.undo() && engine.rasterBitmap()!!.pixels().contentEquals(raster))
        EsenhoNativeBridge.nativeLayerSetAlphaLock(engine.activeLayerIndex, 1)
        val lockedBefore = activeLayerPixels()
        check(engine.applyVectorGuide(guide.id))
        val lockedAfter = activeLayerPixels()
        check(lockedBefore.indices.all { i -> lockedBefore[i] ushr 24 == lockedAfter[i] ushr 24 }) {
            "Backdrop guide changed locked alpha: $id"
        }
        check(engine.undo() && activeLayerPixels().contentEquals(lockedBefore))
        EsenhoNativeBridge.nativeLayerSetAlphaLock(engine.activeLayerIndex, 0)
        engine.selectRect(0, 0, width / 2, height, SelectionOp.REPLACE)
        check(engine.applyVectorGuide(guide.id))
        val clipped = engine.rasterBitmap()!!.pixels()
        check(clipped.indices.filter { it % width >= width / 2 }.all { clipped[it] == raster[it] })
        check(clipped.indices.any { it % width < width / 2 && clipped[it] != raster[it] })
        check(engine.undo())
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
    val hatch = engine.addVectorGuide(VectorGuideObject.rectangle(128f, 96f, 88f, 56f).apply {
        applyMode = VectorGuideApplyMode.BRUSH_FILL
        fillConfig = VectorGuideFillConfig(spacing = 8f, angleDeg = 0f, autoClip = true, jitter = 0f, seed = 27)
    })
    check(engine.getRenderBitmap()!!.pixels().contentEquals(hatchBase))
    check(engine.applyVectorGuide(hatch.id))
    val hatchApplied = engine.rasterBitmap()!!.pixels()
    check(hatchApplied.indices.any { hatchApplied[it] != hatchBase[it] })
    check(hatchApplied.indices.filter { it % width < 82 || it % width > 174 || it / width < 66 || it / width > 126 }
        .all { hatchApplied[it] == hatchBase[it] }) { "Backdrop hatch escaped its clipping shape" }

    // ERASER, SMUDGE, and BLEND tool modes come from the editor at apply time.
    engine.createDocument(width, height, Color.TRANSPARENT)
    EsenhoNativeBridge.nativeLayerDrawBitmap(engine.activeLayerIndex, hatchBackdrop, 0, 0, width, height)
    engine.selectVectorGuide(null)
    check(engine.selectBrushById("parametric"))
    engine.brushSize = 24f
    engine.brushOpacity = 1f
    engine.setPresetParam(4, 100)
    engine.currentTool = ToolMode.ERASER
    val eraserGuide = engine.addVectorGuide(line())
    check(engine.applyVectorGuide(eraserGuide.id))
    check(activeLayerPixels()[108 * width + 128] ushr 24 < 255) { "ERASER tool did not erase guide" }
    check(engine.undo())
    engine.currentTool = ToolMode.BRUSH

    engine.createDocument(width, height, Color.TRANSPARENT)
    val split = Bitmap(width, height)
    for (y in 0 until height) for (x in 0 until width) {
        split.setPixel(x, y, if (x < 128) 0xffd65345.toInt() else 0xff19568b.toInt())
    }
    EsenhoNativeBridge.nativeLayerDrawBitmap(engine.activeLayerIndex, split, 0, 0, width, height)
    for (mode in listOf(ToolMode.SMUDGE, ToolMode.BLEND)) {
        engine.selectVectorGuide(null)
        engine.currentTool = mode
        engine.brushSize = 24f
        engine.brushOpacity = 1f
        engine.setPresetParam(4, 100)
        val captured = checkNotNull(GuideAppearance.capture(engine))
        check(captured.toolMode == mode && captured.needsBackdrop)
        val before = activeLayerPixels()
        val g = engine.addVectorGuide(line())
        check(engine.applyVectorGuide(g.id))
        val after = activeLayerPixels()
        check(!after.contentEquals(before)) { "$mode guide had no effect when applied" }
        check(engine.undo() && activeLayerPixels().contentEquals(before))
        val h = engine.addVectorGuide(VectorGuideObject.rectangle(128f, 96f, 80f, 60f).apply {
            applyMode = VectorGuideApplyMode.BRUSH_FILL
            fillConfig = VectorGuideFillConfig(spacing = 10f, angleDeg = 0f, autoClip = true)
        })
        check(engine.applyVectorGuide(h.id))
        check(!activeLayerPixels().contentEquals(before)) { "$mode hatch had no effect when applied" }
        check(engine.undo() && activeLayerPixels().contentEquals(before))
    }
    split.recycle()
    engine.currentTool = ToolMode.BRUSH

    // Applying follows the current JS brush; switching back to a native brush changes the result.
    engine.createDocument(width, height, Color.TRANSPARENT)
    engine.selectVectorGuide(null)
    val script = JsProceduralBrushDef(
        id = "guide-all-brushes",
        title = "Guide JS brush",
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
    val jsPixels = applyViaUndo(line())
    check(jsPixels.any { it ushr 24 != 0 }) { "Empty JavaScript guide" }
    check(engine.selectBrushById("parametric"))
    val nativePixels = applyViaUndo(line())
    check(!jsPixels.contentEquals(nativePixels)) { "Guide stayed bound to its old JS brush" }
    check(engine.deleteJsBrush(script.id))

    // Project roundtrip preserves geometry/fill and keeps using the editor brush.
    hatchBackdrop.recycle()
    engine.createDocument(width, height, Color.TRANSPARENT)
    val sampling = engine.addVectorGuide(line())
    val saved = ByteArrayOutputStream().also { EsenhoProjectIO.save(engine, it) }.toByteArray()
    EsenhoProjectIO.load(engine, saved.inputStream())
    check(engine.vectorGuides.single().appearance == null)
    engine.selectBrushById("parametric")
    engine.currentColor = 0xff19568b.toInt()
    engine.brushSize = 24f
    engine.brushOpacity = 1f
    engine.setPresetParam(4, 100)
    val beforeRoundtrip = activeLayerPixels()
    check(engine.applyVectorGuide(sampling.id))
    check(!activeLayerPixels().contentEquals(beforeRoundtrip))

    println("Desktop guide engines: ${samples.size} dynamic current brushes, ERASER/SMUDGE/BLEND, JS switch, clipping, legacy migration and apply/undo passed")
}
