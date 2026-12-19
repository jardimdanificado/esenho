package app.esenho.desktop

import app.esenho.desktop.graphics.*
import app.esenho.nativeengine.*
import java.io.ByteArrayOutputStream
import org.json.JSONObject

/** Every guide keeps an independent snapshot of its engine/tool and applies straight to the active layer. */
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
            // Layer readback copies straight RGBA, bypassing Bitmap's premultiplied pixel access.
            IntArray(width * height) { i ->
                val rgba = bitmap.rgbaBuffer.getInt(i * 4)
                (rgba and -0xff0100) or ((rgba and 255) shl 16) or (rgba ushr 16 and 255)
            }
        } finally { bitmap.recycle() }
    }
    fun line(style: GuideAppearance) = VectorGuideObject(
        closed = false,
        appearance = style,
        nodes = mutableListOf(VectorGuideNode(48f, 90f), VectorGuideNode(128f, 108f), VectorGuideNode(208f, 90f)),
    )
    fun applyPixels(guide: VectorGuideObject): IntArray {
        val before = activeLayerPixels()
        check(guide.applyAppearanceToLayer(engine)) { "Guide apply rejected ${guide.appearance?.name}" }
        val after = activeLayerPixels()
        // Restore active layer cleanly via undo-like direct write by recreating? Better: use engine.applyVectorGuide!
        check(after.isNotEmpty() && before.size == after.size)
        return after
    }
    fun applyViaUndo(guide: VectorGuideObject): IntArray {
        val added = engine.addVectorGuide(guide)
        val beforeRender = engine.getRenderBitmap()!!.pixels()
        val beforeLayer = activeLayerPixels()
        check(beforeRender.contentEquals(engine.rasterBitmap()!!.pixels())) {
            "Unapplied guide leaked into getRenderBitmap(): ${guide.appearance?.name}"
        }
        check(engine.applyVectorGuide(added.id)) { "applyVectorGuide failed for ${guide.appearance?.name}" }
        val afterLayer = activeLayerPixels()
        check(engine.undo() && activeLayerPixels().contentEquals(beforeLayer)) {
            "Undo failed to restore active layer for ${guide.appearance?.name}"
        }
        engine.removeVectorGuide(added.id)
        return afterLayer
    }

    val destructive = setOf("blending_stump", "kneaded_eraser", "liquify_warp")
    val samples = linkedMapOf<String, Pair<GuideAppearance, IntArray>>()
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
        engine.activeModel?.params?.firstOrNull()?.let { p ->
            engine.setBrushCustomParam(0, if (p.currentVal == p.max) p.min else p.max)
        }
        check(style.toJson().toString() == saved) { "Snapshot aliases live parameters: ${brush.id}" }
        check(engine.selectBrushById("parametric"))
        val current = checkNotNull(GuideAppearance.capture(engine))
        val guide = line(copy)
        val first = applyViaUndo(guide)
        val second = applyViaUndo(guide.deepCopy())
        check(first.contentEquals(second)) { "Unstable guide apply: ${brush.id}" }
        check(current == GuideAppearance.capture(engine)!!.copy(seed = current.seed)) {
            "Applying guide changed current brush: ${brush.id}"
        }
        if (brush.id !in destructive) check(first.any { it ushr 24 != 0 }) { "Empty guide apply: ${brush.id}" }
        samples[brush.id] = copy to first
    }

    val legacy = samples.getValue("parametric").first.toJson().also {
        listOf("engine", "parameters", "jsCode", "jsParams", "jsSpacing", "toolMode").forEach(it::remove)
    }
    val legacyStyle = GuideAppearance.fromJson(legacy)
    check(legacyStyle.engineId == "parametric" && legacyStyle.pluginParams.isEmpty() &&
        legacyStyle.jsCode.isEmpty() && legacyStyle.toolMode == ToolMode.BRUSH)
    check(applyViaUndo(line(legacyStyle)).contentEquals(samples.getValue("parametric").second)) { "Legacy guide changed" }
    check(!samples.getValue("pixel_dither").second.contentEquals(samples.getValue("parametric").second)) {
        "Procedural guide rendered through parametric engine"
    }

    // Legacy ERASER_STROKE / SMUDGE_STROKE migrate cleanly to STROKE + toolMode.
    val legacyEraserJson = line(samples.getValue("parametric").first).toJson()
        .put("applyMode", "ERASER_STROKE")
    val legacyEraser = VectorGuideObject.fromJson(legacyEraserJson)
    check(legacyEraser.applyMode == VectorGuideApplyMode.STROKE && legacyEraser.appearance!!.toolMode == ToolMode.ERASER &&
        legacyEraser.appearance!!.isEraser)
    val legacySmudgeJson = line(samples.getValue("parametric").first).toJson()
        .put("applyMode", "SMUDGE_STROKE")
    val legacySmudge = VectorGuideObject.fromJson(legacySmudgeJson)
    check(legacySmudge.applyMode == VectorGuideApplyMode.STROKE && legacySmudge.appearance!!.toolMode == ToolMode.SMUDGE)

    // Custom parameter curve captured inside a procedural guide stays independent after deleting library entry.
    check(engine.selectBrushById("pixel_dither"))
    val grid = engine.activeModel!!.params[0]
    engine.setBrushCustomParam(0, grid.max)
    val response = SavedBrushCurve("guide-all-engines-grid", "Guide engine grid", listOf(0f to 0f, 1f to 1f), "linear")
    check(engine.brushCurves.save(response))
    check(engine.brushCurves.bind(BrushParameterCurve(
        BrushCurveTarget(10000, grid.name, grid.min.toFloat(), grid.max.toFloat(), owner = "wasm:pixel_dither"),
        response.id, input = "guide_progress")))
    val dynamic = checkNotNull(GuideAppearance.capture(engine))
    check(dynamic.curves.any { it.first.target.id == 10000 })
    check(engine.brushCurves.unbind(10000) && engine.brushCurves.delete(response.id, emptyMap()))
    check(!applyViaUndo(line(dynamic)).contentEquals(applyViaUndo(line(dynamic.copy(curves = emptyList()))))) {
        "Procedural guide did not evaluate captured custom parameter curve"
    }

    // Backdrop curves, destructive brushes, alpha lock, and selection clipping on apply.
    val backdropCurve = SavedBrushCurve("guide-backdrop", "Guide backdrop", listOf(0f to 1f, 1f to 1f), "linear")
    val curveBackdrop = Bitmap(width, height)
    for (y in 28 until height - 28) for (x in 28 until width - 28) {
        curveBackdrop.setPixel(x, y, if ((x / 6 + y / 6) % 2 == 0) 0xff19568b.toInt() else 0xffe4a54c.toInt())
    }
    for (id in listOf(10, 11, 34)) {
        engine.createDocument(width, height, Color.TRANSPARENT)
        EsenhoNativeBridge.nativeLayerDrawBitmap(engine.activeLayerIndex, curveBackdrop, 0, 0, width, height)
        val parameters = samples.getValue("parametric").first.params.toMutableList().apply {
            set(1, 24); set(2, 100); set(4, 100)
            set(10, 0); set(11, 0); set(34, 0)
        }
        val binding = BrushParameterCurve(BrushCurveTarget(id, "Guide backdrop $id", 0f, 100f),
            backdropCurve.id, input = "guide_progress")
        val style = samples.getValue("parametric").first.copy(
            color = 0xffef314b.toInt(), params = parameters, curves = listOf(binding to backdropCurve),
        )
        val reference = style.copy(params = parameters.toMutableList().apply { set(id, 100) }, curves = emptyList())
        check(applyViaUndo(line(style)).contentEquals(applyViaUndo(line(reference)))) {
            "Curve $id with zero base differs from explicit parameter"
        }
    }

    for (id in destructive) {
        engine.createDocument(width, height, Color.TRANSPARENT)
        EsenhoNativeBridge.nativeLayerDrawBitmap(engine.activeLayerIndex, curveBackdrop, 0, 0, width, height)
        val raster = engine.rasterBitmap()!!.pixels()
        val guide = engine.addVectorGuide(line(samples.getValue(id).first.copy(
            params = samples.getValue(id).first.params.toMutableList().apply { set(1, 24) })))
        check(engine.getRenderBitmap()!!.pixels().contentEquals(raster)) { "Unapplied guide modified render: $id" }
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

    // Hatch with autoClip respects boundary, and BRUSH_FILL now supports ERASER, SMUDGE, and BLEND toolModes too.
    engine.createDocument(width, height, Color.TRANSPARENT)
    val hatchBackdrop = Bitmap(width, height).apply { eraseColor(0xff19568b.toInt()) }
    EsenhoNativeBridge.nativeLayerDrawBitmap(engine.activeLayerIndex, hatchBackdrop, 0, 0, width, height)
    val hatchBase = engine.rasterBitmap()!!.pixels()
    val hatch = engine.addVectorGuide(VectorGuideObject.rectangle(128f, 96f, 88f, 56f).apply {
        appearance = samples.getValue("kneaded_eraser").first.copy(
            params = samples.getValue("kneaded_eraser").first.params.toMutableList().apply { set(1, 24) })
        applyMode = VectorGuideApplyMode.BRUSH_FILL
        fillConfig = VectorGuideFillConfig(spacing = 8f, angleDeg = 0f, autoClip = true, jitter = 0f, seed = 27)
    })
    check(engine.getRenderBitmap()!!.pixels().contentEquals(hatchBase))
    check(engine.applyVectorGuide(hatch.id))
    val hatchApplied = engine.rasterBitmap()!!.pixels()
    check(hatchApplied.indices.any { hatchApplied[it] != hatchBase[it] })
    check(hatchApplied.indices.filter { it % width < 82 || it % width > 174 || it / width < 66 || it / width > 126 }
        .all { hatchApplied[it] == hatchBase[it] }) { "Backdrop hatch escaped its clipping shape" }

    // Explicit ERASER, SMUDGE, and BLEND toolModes on parametric STROKE and BRUSH_FILL.
    engine.createDocument(width, height, Color.TRANSPARENT)
    EsenhoNativeBridge.nativeLayerDrawBitmap(engine.activeLayerIndex, hatchBackdrop, 0, 0, width, height)
    engine.selectVectorGuide(null)
    check(engine.selectBrushById("parametric"))
    engine.brushSize = 24f
    engine.brushOpacity = 1f
    engine.setPresetParam(4, 100)
    engine.currentTool = ToolMode.ERASER
    val eraserStyle = checkNotNull(GuideAppearance.capture(engine))
    check(eraserStyle.toolMode == ToolMode.ERASER && eraserStyle.isEraser &&
        GuideAppearance.fromJson(eraserStyle.toJson()).toolMode == ToolMode.ERASER)
    engine.currentTool = ToolMode.BRUSH
    val eraserGuide = engine.addVectorGuide(line(eraserStyle))
    check(engine.applyVectorGuide(eraserGuide.id))
    check(activeLayerPixels()[108 * width + 128] ushr 24 < 255) { "ERASER guide painted instead of erasing" }
    check(engine.undo())

    // SMUDGE and BLEND across a color split must pull/mix pixels.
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
        val style = checkNotNull(GuideAppearance.capture(engine))
        check(style.toolMode == mode && style.needsBackdrop)
        val before = activeLayerPixels()
        val g = engine.addVectorGuide(line(style))
        check(engine.applyVectorGuide(g.id))
        val after = activeLayerPixels()
        check(!after.contentEquals(before)) { "$mode guide had no effect when applied" }
        check(engine.undo() && activeLayerPixels().contentEquals(before))
        // Also works on BRUSH_FILL hatch!
        val h = engine.addVectorGuide(VectorGuideObject.rectangle(128f, 96f, 80f, 60f).apply {
            applyMode = VectorGuideApplyMode.BRUSH_FILL
            fillConfig = VectorGuideFillConfig(spacing = 10f, angleDeg = 0f, autoClip = true)
            appearance = style
        })
        check(engine.applyVectorGuide(h.id))
        check(!activeLayerPixels().contentEquals(before)) { "$mode hatch had no effect when applied" }
        check(engine.undo() && activeLayerPixels().contentEquals(before))
    }
    split.recycle()

    // JS brush snapshot stays independent of catalog edits and does not clobber live JS runtime.
    engine.createDocument(width, height, Color.TRANSPARENT)
    engine.selectVectorGuide(null)
    val script = JsProceduralBrushDef(
        id = "guide-all-brushes",
        title = "Guide JS snapshot",
        spacing = .18f,
        params = JSONObject("""{"ink":4280539697,"${'$'}brush":{"params":[{"id":"count","min":1,"max":12,"default":3}]}}"""),
        code = """({
            salt: Math.random(),
            strokeBegin(s) { this.count = s.params.count; },
            renderDab(s,x,y,r,p,a,v,color) {
                if (this.count !== 5) throw Error('Missing captured parameter');
                s.fillCircle(x,y,Math.max(1,r*(.5+this.salt*.1+Math.random()*.1)),color,.7);
                s.fillCircle(x+r*.8,y+2,1+s.random(),s.params.ink,.8);
            }
        })""",
    )
    check(engine.saveJsBrush(script) && engine.selectJsBrush(script.id))
    engine.setBrushCustomParam(0, 5)
    engine.brushSize = 12f
    engine.brushOpacity = .8f
    val captured = checkNotNull(GuideAppearance.capture(engine)) { "Cannot capture JavaScript brush" }
    check(captured.engineId == "js:${script.id}" && captured.jsCode == script.code &&
        JSONObject(captured.jsParams).getInt("count") == 5 && captured.jsSpacing == engine.selectedJsBrush!!.spacing)
    val js = line(GuideAppearance.fromJson(captured.toJson()))
    val jsPixels = applyViaUndo(js)
    check(jsPixels.any { it ushr 24 != 0 }) { "Empty JavaScript guide" }
    check(engine.saveJsBrush(script.copy(code = "({renderDab(){throw Error('Changed library')}})")))
    check(engine.deleteJsBrush(script.id))
    check(engine.selectBrushById("parametric"))
    check(jsPixels.contentEquals(applyViaUndo(js.deepCopy()))) { "JavaScript guide depends on current library entry" }

    engine.brushOpacity = 1f
    engine.setPresetParam(4, 100)
    val liveSource = """({renderDab(){},strokeEnd(s){s.setPixel(24,150,0xff123456)}})""".toByteArray()
    check(EsenhoNativeBridge.nativeJsBrushBegin(liveSource, "{}".toByteArray(), .12f) == null)
    check(EsenhoNativeBridge.nativeJsBrushSegment(0, 24f, 150f, 1f, 0, 0, 0xff19568b.toInt(), false) == null)
    val tempGuide = line(captured)
    check(tempGuide.applyAppearanceToLayer(engine))
    check(EsenhoNativeBridge.nativeJsBrushSegment(2, 24f, 150f, 1f, 0, 0, 0xff19568b.toInt(), false) == null)
    check(EsenhoNativeBridge.nativePickColor(24, 150, 0) == 0xff123456.toInt()) { "Guide apply replaced live JS runtime" }

    // Roundtrip project with mixed engines and low-alpha sampling.
    engine.createDocument(width, height, Color.TRANSPARENT)
    hatchBackdrop.setPixel(2, 2, 0)
    EsenhoNativeBridge.nativeLayerDrawBitmap(engine.activeLayerIndex, hatchBackdrop, 0, 0, width, height)
    val sampling = engine.addVectorGuide(line(captured.copy(
        params = captured.params.toMutableList().apply { set(2, 100); set(4, 100) },
        jsCode = """({renderDab(s) { s.setPixel(2,2,s.getPixel(80,80)); }})""",
    )))
    val saved = ByteArrayOutputStream().also { EsenhoProjectIO.save(engine, it) }.toByteArray()
    EsenhoProjectIO.load(engine, saved.inputStream())
    check(activeLayerPixels()[2 * width + 2] == 0)
    check(engine.applyVectorGuide(sampling.id) && activeLayerPixels()[2 * width + 2] == 0xff19568b.toInt())
    check(engine.undo() && activeLayerPixels()[2 * width + 2] == 0)
    hatchBackdrop.recycle()

    // JS contour reset between hatch lines.
    engine.createDocument(width, height, Color.TRANSPARENT)
    val jsHatch = VectorGuideObject.rectangle(128f, 96f, 112f, 80f).apply {
        appearance = captured.copy(jsCode = """({
            strokeBegin(s) {
                if (this.finished || s.params.count !== 5) throw Error('Contour reuses previous stroke state');
            },
            renderDab(s,x,y,r,p,a,v,color) { s.fillCircle(x,y,2,color); },
            strokeEnd(s) { this.finished = true; s.params.count = -1; }
        })""")
        applyMode = VectorGuideApplyMode.BRUSH_FILL
        fillConfig = VectorGuideFillConfig(spacing = 10f, angleDeg = 0f, autoClip = true, jitter = 0f, seed = 48)
    }
    check(jsHatch.previewFillLines().size > 1)
    check(applyPixels(jsHatch).any { it ushr 24 != 0 }) { "JS contours do not reset stroke state" }
    println("Desktop guide engines: ${samples.size} native brushes, ERASER/SMUDGE/BLEND, JS snapshots, clipping, legacy migration and apply/undo passed")
}
