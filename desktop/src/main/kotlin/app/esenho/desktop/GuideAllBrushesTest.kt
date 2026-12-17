package app.esenho.desktop

import app.esenho.desktop.graphics.*
import app.esenho.nativeengine.*
import java.io.ByteArrayOutputStream
import org.json.JSONObject

/** A guide keeps the actual engine and an independent snapshot of its brush. */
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
    fun activeLayerVisiblePixels(): IntArray {
        val bitmap = Bitmap(width, height)
        return try {
            check(EsenhoNativeBridge.nativeGuideLayerBitmap(bitmap))
            bitmap.pixels()
        } finally { bitmap.recycle() }
    }
    fun line(style: GuideAppearance) = VectorGuideObject(closed = false, appearance = style,
        nodes = mutableListOf(VectorGuideNode(48f, 90f), VectorGuideNode(128f, 108f), VectorGuideNode(208f, 90f)))
    fun image(guide: VectorGuideObject): IntArray {
        val image = checkNotNull(guide.paintImage(engine)) { "Guide renderer rejected ${guide.appearance!!.name}" }
        val result = IntArray(width * height)
        val pixels = image.bitmap.pixels()
        for (y in 0 until image.bitmap.height) for (x in 0 until image.bitmap.width) {
            result[(y + image.y) * width + x + image.x] = pixels[y * image.bitmap.width + x]
        }
        if (guide.appearance!!.needsBackdrop) image.bitmap.recycle()
        return result
    }
    val destructive = setOf("blending_stump", "kneaded_eraser", "liquify_warp")
    val samples = linkedMapOf<String, Pair<GuideAppearance, IntArray>>()
    engine.createDocument(width, height, Color.TRANSPARENT)
    engine.currentTool = ToolMode.BRUSH
    engine.currentColor = 0xff19568b.toInt()
    for (brush in engine.brushCatalog.toList()) {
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
        // Mutating the source and selecting another engine must not affect the captured guide.
        engine.activeModel?.params?.firstOrNull()?.let { p ->
            engine.setBrushCustomParam(0, if (p.currentVal == p.max) p.min else p.max)
        }
        check(style.toJson().toString() == saved) { "Snapshot aliases live parameters: ${brush.id}" }
        check(engine.selectBrushById("parametric"))
        val current = checkNotNull(GuideAppearance.capture(engine))
        val layer = engine.activeLayerIndex
        val token = EsenhoNativeBridge.nativePeekUndoToken()
        val raster = engine.rasterBitmap()!!.pixels()
        val guide = line(copy)
        val first = image(guide)
        guide.invalidateGeometry(edited = false)
        check(first.contentEquals(image(guide))) { "Unstable guide rerender: ${brush.id}" }
        check(current == GuideAppearance.capture(engine)!!.copy(seed = current.seed)) { "Rendering changes current brush: ${brush.id}" }
        check(layer == engine.activeLayerIndex && token == EsenhoNativeBridge.nativePeekUndoToken()) { "Rendering changes history or layer: ${brush.id}" }
        check(raster.contentEquals(engine.rasterBitmap()!!.pixels())) { "Preview changes raster: ${brush.id}" }
        if (brush.id !in destructive) check(first.any { it ushr 24 != 0 }) { "Empty guide: ${brush.id}" }
        samples[brush.id] = copy to first
    }
    val legacy = samples.getValue("parametric").first.toJson().also {
        listOf("engine", "parameters", "jsCode", "jsParams", "jsSpacing").forEach(it::remove)
    }
    val legacyStyle = GuideAppearance.fromJson(legacy)
    check(legacyStyle.engineId == "parametric" && legacyStyle.pluginParams.isEmpty() && legacyStyle.jsCode.isEmpty())
    check(image(line(legacyStyle)).contentEquals(samples.getValue("parametric").second)) { "Legacy guide changed" }
    check(samples.getValue("pixel_dither").second.contentEquals(samples.getValue("parametric").second).not()) {
        "Procedural guide rendered through the parametric engine"
    }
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
    check(!image(line(dynamic)).contentEquals(image(line(dynamic.copy(curves = emptyList()))))) {
        "Procedural guide does not evaluate captured custom parameter curves"
    }

    val backdropCurve = SavedBrushCurve("guide-backdrop", "Guide backdrop", listOf(0f to 1f, 1f to 1f), "linear")
    val curveBackdrop = Bitmap(width, height)
    for (y in 28 until height - 28) for (x in 28 until width - 28) {
        curveBackdrop.setPixel(x, y, if ((x / 6 + y / 6) % 2 == 0) 0xff19568b.toInt() else 0xffe4a54c.toInt())
    }
    for (id in listOf(10, 11, 34)) {
        engine.createDocument(width, height, Color.TRANSPARENT)
        EsenhoNativeBridge.nativeLayerDrawBitmap(engine.activeLayerIndex, curveBackdrop, 0, 0, width, height)
        val raster = activeLayerPixels()
        val parameters = samples.getValue("parametric").first.params.toMutableList().apply {
            set(1, 24); set(2, 100); set(4, 100)
            set(10, 0); set(11, 0); set(34, 0)
        }
        val binding = BrushParameterCurve(BrushCurveTarget(id, "Guide backdrop $id", 0f, 100f),
            backdropCurve.id, input = "guide_progress")
        val style = samples.getValue("parametric").first.copy(color = 0xffef314b.toInt(),
            params = parameters, curves = listOf(binding to backdropCurve))
        val reference = style.copy(params = parameters.toMutableList().apply { set(id, 100) }, curves = emptyList())
        val expected = image(line(reference))
        val guide = engine.addVectorGuide(line(style))
        check(expected.contentEquals(image(guide))) { "Curve $id with zero base does not sample the destination layer" }
        check(raster.contentEquals(activeLayerPixels())) { "Backdrop curve preview changes the raster layer: $id" }
        val preview = engine.getRenderBitmap()!!.pixels()
        check(engine.applyVectorGuide(guide.id))
        val applied = engine.getRenderBitmap()!!.pixels()
        check(preview.indices.all { i -> (0..24 step 8).all { channel ->
            kotlin.math.abs((preview[i] ushr channel and 255) - (applied[i] ushr channel and 255)) <= 1
        } }) { "Backdrop curve $id changes when applied" }
    }
    curveBackdrop.recycle()

    for (id in destructive) {
        engine.createDocument(width, height, Color.TRANSPARENT)
        val backdrop = Bitmap(width, height)
        for (y in 28 until height - 28) for (x in 28 until width - 28) {
            backdrop.setPixel(x, y, if ((x / 6 + y / 6) % 2 == 0) 0xff19568b.toInt() else 0xffe4a54c.toInt())
        }
        EsenhoNativeBridge.nativeLayerDrawBitmap(engine.activeLayerIndex, backdrop, 0, 0, width, height)
        val raster = engine.rasterBitmap()!!.pixels()
        val guide = engine.addVectorGuide(line(samples.getValue(id).first.copy(
            params = samples.getValue(id).first.params.toMutableList().apply { set(1, 24) })))
        val preview = engine.getRenderBitmap()!!.pixels()
        check(!preview.contentEquals(raster)) { "Backdrop brush has no visible guide effect: $id" }
        check(raster.contentEquals(engine.rasterBitmap()!!.pixels())) { "Backdrop guide modifies raster before apply: $id" }
        check(engine.applyVectorGuide(guide.id))
        val applied = engine.getRenderBitmap()!!.pixels()
        check(preview.indices.all { i -> (0..24 step 8).all { channel ->
            kotlin.math.abs((preview[i] ushr channel and 255) - (applied[i] ushr channel and 255)) <= 1
        } }) { "Backdrop guide changed when applied: $id" }
        check(engine.undo() && preview.contentEquals(engine.getRenderBitmap()!!.pixels())) { "Backdrop apply cannot be undone: $id" }
        check(raster.contentEquals(engine.rasterBitmap()!!.pixels())) { "Backdrop apply undo did not restore raster: $id" }
        EsenhoNativeBridge.nativeLayerSetAlphaLock(engine.activeLayerIndex, 1)
        val lockedBefore = activeLayerPixels()
        check(engine.applyVectorGuide(guide.id)) { "Alpha lock should permit guide application: $id" }
        val lockedAfter = activeLayerPixels()
        check(lockedBefore.indices.all { i -> lockedBefore[i] ushr 24 == lockedAfter[i] ushr 24 }) {
            "Backdrop guide changes locked alpha: $id"
        }
        check(lockedBefore.indices.filter { lockedBefore[it] ushr 24 == 0 }.all { lockedAfter[it] == 0 }) {
            "Backdrop guide paints transparent pixels under alpha lock: $id"
        }
        check(engine.undo() && engine.vectorGuides.single().rendersAppearance && activeLayerPixels().contentEquals(lockedBefore))
        EsenhoNativeBridge.nativeLayerSetAlphaLock(engine.activeLayerIndex, 0)
        engine.selectRect(0, 0, width / 2, height, SelectionOp.REPLACE)
        check(engine.applyVectorGuide(guide.id))
        val clipped = engine.rasterBitmap()!!.pixels()
        check(clipped.indices.filter { it % width >= width / 2 }.all { clipped[it] == raster[it] }) {
            "Backdrop guide writes outside raster selection: $id"
        }
        check(clipped.indices.any { it % width < width / 2 && clipped[it] != raster[it] })
        check(engine.undo())
        engine.clearSelection()
    }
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
    val hatchPreview = engine.getRenderBitmap()!!.pixels()
    check(hatchPreview.indices.any { hatchPreview[it] != hatchBase[it] }) { "Empty backdrop hatch" }
    check(hatchPreview.indices.filter { it % width < 82 || it % width > 174 || it / width < 66 || it / width > 126 }
        .all { hatchPreview[it] == hatchBase[it] }) { "Backdrop hatch escapes its clipping shape" }
    check(engine.applyVectorGuide(hatch.id))
    val hatchApplied = engine.getRenderBitmap()!!.pixels()
    check(hatchPreview.indices.all { i -> (0..24 step 8).all { channel ->
        kotlin.math.abs((hatchPreview[i] ushr channel and 255) - (hatchApplied[i] ushr channel and 255)) <= 1
    } }) { "Backdrop hatch differs when applied" }
    engine.createDocument(width, height, Color.TRANSPARENT)
    EsenhoNativeBridge.nativeLayerDrawBitmap(engine.activeLayerIndex, hatchBackdrop, 0, 0, width, height)
    check(engine.selectBrushById("parametric"))
    engine.brushSize = 24f
    engine.brushOpacity = 1f
    engine.setPresetParam(4, 100)
    engine.currentTool = ToolMode.ERASER
    val eraserStyle = checkNotNull(GuideAppearance.capture(engine))
    check(eraserStyle.eraser && GuideAppearance.fromJson(eraserStyle.toJson()).eraser)
    engine.currentTool = ToolMode.BRUSH
    val eraserGuide = engine.addVectorGuide(line(eraserStyle))
    val eraserLayerPreview = image(eraserGuide)
    val eraserPreview = engine.getRenderBitmap()!!.pixels()
    check(eraserLayerPreview[108 * width + 128] ushr 24 < 255) { "Captured eraser paints instead of erasing" }
    check(engine.applyVectorGuide(eraserGuide.id))
    check(activeLayerPixels()[108 * width + 128] ushr 24 == eraserLayerPreview[108 * width + 128] ushr 24) {
        "Applied eraser changed destination alpha"
    }
    check(activeLayerVisiblePixels()[108 * width + 128] == eraserLayerPreview[108 * width + 128]) {
        "Applied eraser changed visible destination color"
    }
    check(eraserPreview.contentEquals(engine.getRenderBitmap()!!.pixels())) { "Eraser guide differs when applied" }
    check(engine.undo() && eraserPreview.contentEquals(engine.getRenderBitmap()!!.pixels()))

    // Effects act on the destination layer, including when other visible layers contain paint.
    for (effect in listOf(samples.getValue("blending_stump").first, eraserStyle)) {
        engine.createDocument(width, height, Color.TRANSPARENT)
        val lower = engine.activeLayerIndex
        EsenhoNativeBridge.nativeLayerDrawBitmap(lower, hatchBackdrop, 0, 0, width, height)
        val empty = engine.addLayer()
        check(empty >= 0 && engine.activeLayerIndex == empty)
        val base = engine.getRenderBitmap()!!.pixels()
        val emptyGuide = engine.addVectorGuide(line(effect))
        check(base.contentEquals(engine.getRenderBitmap()!!.pixels())) {
            "${effect.name} preview modifies a different raster layer"
        }
        check(engine.applyVectorGuide(emptyGuide.id))
        check(base.contentEquals(engine.getRenderBitmap()!!.pixels())) {
            "${effect.name} changes when applied to an empty layer above paint"
        }

        engine.createDocument(width, height, Color.TRANSPARENT)
        val bottom = engine.activeLayerIndex
        EsenhoNativeBridge.nativeLayerDrawBitmap(bottom, hatchBackdrop, 0, 0, width, height)
        val destination = engine.addLayer()
        val destinationPaint = Bitmap(width, height)
        for (y in 38 until 150) for (x in 32 until 224) {
            destinationPaint.setPixel(x, y, if ((x / 5 + y / 5) % 2 == 0) 0xffb94763.toInt() else 0xff69bf88.toInt())
        }
        EsenhoNativeBridge.nativeLayerDrawBitmap(destination, destinationPaint, 0, 0, width, height)
        engine.setLayerOpacity(destination, 177, commitUndo = true)
        engine.setLayerBlendMode(destination, LayerBlendMode.MULTIPLY)
        val upper = engine.addLayer()
        val overlay = Bitmap(width, height)
        for (y in 78 until 114) for (x in 170 until 236) overlay.setPixel(x, y, 0x9090b0e0.toInt())
        EsenhoNativeBridge.nativeLayerDrawBitmap(upper, overlay, 0, 0, width, height)
        engine.selectLayer(destination)
        val rasterBefore = engine.rasterBitmap()!!.pixels()
        val layeredGuide = engine.addVectorGuide(line(effect))
        val layeredPreview = engine.getRenderBitmap()!!.pixels()
        check(!rasterBefore.contentEquals(layeredPreview)) { "${effect.name} layered fixture has no effect" }
        check(engine.applyVectorGuide(layeredGuide.id))
        val layeredApply = engine.getRenderBitmap()!!.pixels()
        check(layeredPreview.indices.all { i -> (0..24 step 8).all { channel ->
            kotlin.math.abs((layeredPreview[i] ushr channel and 255) - (layeredApply[i] ushr channel and 255)) <= 1
        } }) { "${effect.name} preview ignores destination opacity/blend or upper/lower layers" }
        check(engine.undo() && layeredPreview.contentEquals(engine.getRenderBitmap()!!.pixels()))
        check(rasterBefore.contentEquals(engine.rasterBitmap()!!.pixels()))
        destinationPaint.recycle()
        overlay.recycle()
    }

    // Unchanged translucent source pixels retain their exact native values and never acquire a hit.
    engine.createDocument(width, height, Color.TRANSPARENT)
    val translucent = Bitmap(width, height).apply { eraseColor(0xc80d5369.toInt()) }
    EsenhoNativeBridge.nativeLayerDrawBitmap(engine.activeLayerIndex, translucent, 0, 0, width, height)
    val translucentBase = engine.rasterBitmap()!!.pixels()
    val translucentLayerBase = activeLayerPixels()
    val translucentLayerVisibleBase = activeLayerVisiblePixels()
    val translucentGuide = engine.addVectorGuide(line(samples.getValue("kneaded_eraser").first))
    val translucentPreview = engine.getRenderBitmap()!!.pixels()
    val outside = 8 * width + 8
    check(translucentPreview[outside] == translucentBase[outside]) { "Guide replay changes untouched translucent pixels" }
    check(engine.hitGuidePaint(8f, 8f, 0f) == null && engine.hitGuidePaint(8f, 8f, 3f) == null) {
        "Unchanged translucent background is picked as guide paint"
    }
    val translucentPick = checkNotNull(translucentGuide.paintImage(engine, trackChanges = true))
    check(!translucentPick.containsPaint(8f, 8f, 0f))
    check(translucentPick.bitmap.getPixel(8, 8) == translucentLayerVisibleBase[outside]) {
        "Picking replay changes untouched translucent layer pixels"
    }
    translucentPick.bitmap.recycle()
    repeat(3) {
        translucentGuide.invalidateGeometry(edited = false)
        check(image(translucentGuide)[outside] == translucentLayerVisibleBase[outside])
    }
    check(engine.applyVectorGuide(translucentGuide.id))
    check(engine.rasterBitmap()!!.getPixel(8, 8) == translucentBase[outside])
    check(activeLayerPixels()[outside] == translucentLayerBase[outside])
    check(engine.undo() && activeLayerPixels().contentEquals(translucentLayerBase))
    translucent.recycle()
    engine.createDocument(width, height, Color.TRANSPARENT)

    // Source code and live custom parameters belong to the guide snapshot, even if its library entry changes.
    val script = JsProceduralBrushDef(id = "guide-all-brushes", title = "Guide JS snapshot", spacing = .18f,
        params = JSONObject("""{"ink":4280539697,"${'$'}brush":{"params":[{"id":"count","min":1,"max":12,"default":3}]}}"""),
        code = """({
            salt: Math.random(),
            strokeBegin(s) { this.count = s.params.count; },
            renderDab(s,x,y,r,p,a,v,color) {
                if (this.count !== 5) throw Error('Missing captured parameter');
                s.fillCircle(x,y,Math.max(1,r*(.5+this.salt*.1+Math.random()*.1)),color,.7);
                s.fillCircle(x+r*.8,y+2,1+s.random(),s.params.ink,.8);
            }
        })""")
    check(engine.saveJsBrush(script) && engine.selectJsBrush(script.id))
    engine.setBrushCustomParam(0, 5)
    engine.brushSize = 12f
    engine.brushOpacity = .8f
    val captured = checkNotNull(GuideAppearance.capture(engine)) { "Cannot capture JavaScript brush" }
    check(captured.engineId == "js:${script.id}" && captured.jsCode == script.code &&
        JSONObject(captured.jsParams).getInt("count") == 5 && captured.jsSpacing == engine.selectedJsBrush!!.spacing)
    val js = line(GuideAppearance.fromJson(captured.toJson()))
    val jsPixels = image(js)
    check(jsPixels.any { it ushr 24 != 0 }) { "Empty JavaScript guide" }
    check(engine.saveJsBrush(script.copy(code = "({renderDab(){throw Error('Changed library')}})")))
    check(engine.deleteJsBrush(script.id))
    check(engine.selectBrushById("parametric"))
    js.invalidateGeometry(edited = false)
    check(jsPixels.contentEquals(image(js))) { "JavaScript guide depends on current library entry" }
    engine.brushOpacity = 1f
    engine.setPresetParam(4, 100)
    val liveSource = """({renderDab(){},strokeEnd(s){s.setPixel(24,150,0xff123456)}})""".toByteArray()
    check(EsenhoNativeBridge.nativeJsBrushBegin(liveSource, "{}".toByteArray(), .12f) == null)
    check(EsenhoNativeBridge.nativeJsBrushSegment(0, 24f, 150f, 1f, 0, 0, 0xff19568b.toInt(), false) == null)
    js.invalidateGeometry(edited = false)
    image(js)
    check(EsenhoNativeBridge.nativeJsBrushSegment(2, 24f, 150f, 1f, 0, 0, 0xff19568b.toInt(), false) == null)
    check(EsenhoNativeBridge.nativePickColor(24, 150, 0) == 0xff123456.toInt()) { "Guide rendering replaced the live JS runtime" }
    engine.createDocument(width, height, Color.TRANSPARENT)
    engine.addVectorGuide(js)
    val native = samples.getValue("pixel_dither").first
    val procedural = engine.addVectorGuide(line(native).apply { nodes.forEach { it.move(0f, 38f) } })
    val before = engine.getRenderBitmap()!!.pixels()
    val saved = ByteArrayOutputStream().also { EsenhoProjectIO.save(engine, it) }.toByteArray()
    EsenhoProjectIO.load(engine, saved.inputStream())
    check(before.contentEquals(engine.getRenderBitmap()!!.pixels())) { "Mixed-engine guides change on project reload" }
    check(engine.vectorGuides.single { it.id == js.id }.appearance!!.toJson().toString() == captured.toJson().toString())
    check(engine.applyVectorGuide(js.id))
    val jsApplied = engine.getRenderBitmap()!!.pixels()
    check(before.indices.all { i -> (0..24 step 8).all { channel ->
        kotlin.math.abs((before[i] ushr channel and 255) - (jsApplied[i] ushr channel and 255)) <= 1
    } }) { "JavaScript guide changed when applied to the raster layer" }
    check(engine.undo() && before.contentEquals(engine.getRenderBitmap()!!.pixels()))
    check(engine.applyVectorGuide(procedural.id))
    check(engine.undo() && engine.vectorGuides.single { it.id == procedural.id }.rendersAppearance)
    check(before.contentEquals(engine.getRenderBitmap()!!.pixels())) { "Applying a procedural guide is not undoable" }
    val png = ByteArrayOutputStream().also { check(engine.getRenderBitmap()!!.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    check(before.contentEquals(checkNotNull(BitmapFactory.decodeStream(png.toByteArray().inputStream())).pixels())) {
        "Mixed-engine guide appearances are missing from export"
    }
    engine.createDocument(width, height, Color.TRANSPARENT)
    hatchBackdrop.setPixel(2, 2, 0)
    EsenhoNativeBridge.nativeLayerDrawBitmap(engine.activeLayerIndex, hatchBackdrop, 0, 0, width, height)
    val sampling = engine.addVectorGuide(line(captured.copy(
        params = captured.params.toMutableList().apply { set(2, 100); set(4, 100) }, jsCode = """({renderDab(s) {
        if (s.width !== 256 || s.height !== 192) throw Error('Guide canvas dimensions');
        s.setPixel(2,2,s.getPixel(80,80));
    }})""")))
    check(engine.getRenderBitmap()!!.getPixel(2, 2) == 0xff19568b.toInt()) { "JS guide cannot sample the existing canvas" }
    check(activeLayerPixels()[2 * width + 2] == 0) { "Sampling guide changed raster before apply" }
    check(engine.applyVectorGuide(sampling.id) && activeLayerPixels()[2 * width + 2] == 0xff19568b.toInt())
    check(engine.undo() && activeLayerPixels()[2 * width + 2] == 0)
    fun lowAlphaSamplingTest() {
        engine.createDocument(width, height, Color.TRANSPARENT)
        engine.brushOpacity = 1f
        engine.setPresetParam(4, 100)
        val source = intArrayOf(0x010d5369, 0x0847ab35, 0x20e158a7, 0x7f319ae3)
        val seedSource = """({renderDab(s) {
            [0x010d5369,0x0847ab35,0x20e158a7,0x7f319ae3].forEach((color,i)=>s.setPixel(40+i,40,color));
        }})""".toByteArray()
        check(EsenhoNativeBridge.nativeJsBrushBegin(seedSource, "{}".toByteArray(), .12f) == null)
        check(EsenhoNativeBridge.nativeJsBrushSegment(0, 40f, 40f, 1f, 0, 0, 0, false) == null)
        check(EsenhoNativeBridge.nativeJsBrushSegment(2, 40f, 40f, 1f, 0, 0, 0, false) == null)
        val layerReadback = activeLayerPixels()
        val visibleLayerReadback = activeLayerVisiblePixels()
        source.forEachIndexed { i, color ->
            check(EsenhoNativeBridge.nativePickColor(40 + i, 40, 0) == color) { "Low-alpha fixture lost straight source color" }
            check(layerReadback[40 * width + 40 + i] == color) { "Raw layer readback changed source color" }
        }
        check(source.indices.any { source[it] != visibleLayerReadback[40 * width + 40 + it] }) {
            "Low-alpha fixture must exercise lossy premultiplied bitmap readback"
        }
        val guide = engine.addVectorGuide(line(captured.copy(
            params = captured.params.toMutableList().apply { set(2, 100); set(4, 100) }, jsCode = """({renderDab(s) {
            for(let i=0;i<4;i++) s.setPixel(80+i,40,(s.getPixel(40+i,40)|0xff000000)>>>0);
        }})""")))
        val preview = image(guide)
        val scene = engine.getRenderBitmap()!!.pixels()
        check(engine.applyVectorGuide(guide.id))
        val applied = activeLayerPixels()
        check(scene.contentEquals(engine.getRenderBitmap()!!.pixels())) { "Low-alpha sampling guide changes when applied" }
        source.forEachIndexed { i, color ->
            val expected = color or 0xff000000.toInt()
            val at = 40 * width + 80 + i
            check(applied[at] == expected) { "JS Apply changed exact source RGB at alpha ${color ushr 24}" }
            check(preview[at] == expected && scene[at] == expected) {
                "JS preview samples quantized RGB at alpha ${color ushr 24}: " +
                    "preview=${preview[at].toUInt().toString(16)}, apply=${applied[at].toUInt().toString(16)}"
            }
        }
        check(engine.undo() && activeLayerPixels().contentEquals(layerReadback))
    }
    lowAlphaSamplingTest()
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
    check(image(jsHatch).any { it ushr 24 != 0 }) { "JS contours do not reset stroke state and source parameters" }
    println("Desktop guide engines: ${samples.size} native brushes, stable snapshots, JS source/parameters, project, apply/undo and PNG passed")
}
