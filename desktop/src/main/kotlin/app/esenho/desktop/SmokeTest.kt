package app.esenho.desktop

import app.esenho.desktop.graphics.*
import app.esenho.desktop.platform.Context
import app.esenho.nativeengine.*
import app.esenho.scripting.*
import app.esenho.ui.EsenhoCanvasView
import app.esenho.ui.components.brushLibrary
import app.esenho.ui.components.presetEntries
import app.esenho.ui.components.availableSliderParameters
import app.esenho.ui.components.writeQuickChoice
import app.esenho.ui.components.quickChoiceValue
import app.esenho.ui.components.QuickParameterKind
import java.io.ByteArrayOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.swing.SwingUtilities

/** Exercises shared editor behavior against the real desktop JNI libraries, without a display. */
fun smokeTest() {
    val context = Context()
    val pressureView = EsenhoCanvasView(context)
    val stylus = app.esenho.desktop.platform.MotionEvent.TOOL_TYPE_STYLUS
    val eraser = app.esenho.desktop.platform.MotionEvent.TOOL_TYPE_ERASER
    val mouse = app.esenho.desktop.platform.MotionEvent.TOOL_TYPE_MOUSE
    check(pressureView.strokePressure(stylus, 0.005f) == 0.005f)
    check(pressureView.strokePressure(stylus, 0f) == 0f)
    check(pressureView.strokePressure(eraser, 0.005f) == 0.005f)
    check(pressureView.strokePressure(mouse, 0f) == 0.85f)
    check(pressureView.strokePressure(stylus, Float.NaN) == 0f)
    check(pressureView.strokePressure(stylus, 2f) == 1f)
    val engine = EsenhoEngine(context, 128, 128)
    check(EsenhoNativeBridge.nativeGetBrushCount() > 0)
    check(EsenhoNativeBridge.nativeGetFilterCount() > 0)
    testBrushParameterControls(engine)
    val previewPixels = intArrayOf(0xff1030c0.toInt(), 0x80ff0000.toInt(), 0, 0xff00ff00.toInt())
    val preview = Bitmap.createBitmap(previewPixels, 2, 2, Bitmap.Config.ARGB_8888).asImageBitmap()
    val converted = IntArray(4)
    preview.readPixels(converted)
    check(previewPixels.contentEquals(converted)) { "Brush preview changed ARGB channels" }
    // Reuse the image and convert only accumulated changed pixels.
    val dirtyBitmap = Bitmap(4, 4)
    val dirtyImage = dirtyBitmap.toImage()
    dirtyBitmap.rgbaBuffer.putInt(0, 0xff0000ff.toInt())
    dirtyBitmap.rgbaBuffer.putInt((3 * 4 + 3) * 4, 0xff00ff00.toInt())
    dirtyBitmap.markDirty(0, 0, 0, 0)
    check(dirtyBitmap.toImage() === dirtyImage)
    check(dirtyImage.getRGB(0, 0) == Color.rgb(255, 0, 0))
    check(dirtyImage.getRGB(3, 3) == 0) { "Converted pixels outside the dirty rectangle" }
    dirtyBitmap.markDirty()
    check(dirtyBitmap.toImage().getRGB(3, 3) == Color.rgb(0, 255, 0))
    dirtyBitmap.setPixel(1, 0, Color.rgb(0, 0, 255))
    dirtyBitmap.setPixel(0, 3, 0x80804020.toInt())
    check(dirtyBitmap.toImage().getRGB(1, 0) == Color.rgb(0, 0, 255))
    check(dirtyImage.getRGB(0, 3) == dirtyBitmap.getPixel(0, 3))
    val transparent = Bitmap(2, 2).apply { eraseColor(0x8080ff40.toInt()) }
    val imported = engine.importImageToLayer(transparent)
    val restored = Bitmap(engine.width, engine.height)
    check(EsenhoNativeBridge.nativeLayerGetBitmap(imported, restored))
    check(restored.getPixel(engine.width / 2, engine.height / 2) == transparent.getPixel(0, 0)) {
        "Canais semitransparentes alterados no JNI"
    }
    engine.deleteLayer(imported)
    // Exercise the same reduced display path used by Android and desktop.
    val reduced = engine.getRenderBitmap(0.125f)!!
    check(reduced.width == 32 && reduced.height == 32)
    val unchangedImage = reduced.toImage()
    check(engine.getRenderBitmap(0.125f) === reduced)
    check(reduced.toImage() === unchangedImage) { "Unchanged viewport invalidated its image cache" }
    EsenhoNativeBridge.nativeDrawLine(125, 0, 125, 127, Color.BLACK)
    check(engine.getRenderBitmap(0.125f) === reduced)
    check(reduced.getPixel(31, 16) == 0xffbfbfbf.toInt()) {
        "One-pixel line vanished or its reduced dirty region was skipped"
    }
    val clearPreview = reduced.getPixel(22, 22)
    engine.selectRect(80, 80, 96, 96)
    check(engine.fillSelection(Color.rgb(20, 90, 200)))
    engine.clearSelection()
    check(engine.getRenderBitmap(0.125f) === reduced)
    check(reduced.getPixel(22, 22) != clearPreview) { "Reduced dirty display did not refresh" }
    check(engine.getRenderBitmap()!!.width == 128)
    check(engine.undo())
    engine.getRenderBitmap(0.125f)
    check(engine.getRenderBitmap()!!.getPixel(88, 88) != Color.rgb(20, 90, 200))
    val initialLayerCount = engine.layers.size
    engine.currentColor = Color.rgb(220, 30, 40)
    val before = engine.getRenderBitmap()!!.getPixel(64, 64)
    engine.onTouchDown(64f, 64f, 1f)
    engine.onTouchMove(80f, 64f, 1f)
    engine.onTouchUp(80f, 64f)
    val after = engine.getRenderBitmap()!!.getPixel(64, 64)
    check(before != after) { "Traço desktop não alterou pixels" }
    check(engine.undo())
    check(engine.getRenderBitmap()!!.getPixel(64, 64) == before)
    check(engine.redo())
    check(engine.getRenderBitmap()!!.getPixel(64, 64) == after)
    engine.addLayer()
    check(engine.layers.size == initialLayerCount + 1)
    engine.selectRect(10, 10, 30, 30)
    check(engine.selectionActive)
    check(engine.fillSelection(Color.rgb(20, 90, 200)))
    engine.clearSelection()
    val archive = ByteArrayOutputStream().also { EsenhoProjectIO.save(engine, it) }.toByteArray()
    engine.createDocument(64, 64)
    EsenhoProjectIO.load(engine, archive.inputStream())
    check(
        engine.width == 128 && engine.height == 128 && engine.layers.size == initialLayerCount + 1
    )
    check(engine.getRenderBitmap()!!.getPixel(15, 15) == Color.rgb(20, 90, 200))
    engine.addAnimationFrame()
    check(engine.renderAnimationFrames().isNotEmpty())
    val bitmap = engine.getRenderBitmap()!!
    for (format in
        listOf(Bitmap.CompressFormat.PNG, Bitmap.CompressFormat.JPEG, Bitmap.CompressFormat.WEBP)) {
        val bytes =
            ByteArrayOutputStream().also { check(bitmap.compress(format, 95, it)) }.toByteArray()
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeStream(bytes.inputStream(), null, bounds)
        check(bounds.outWidth == engine.width && bounds.outHeight == engine.height) {
            "Dimensões inválidas: $format"
        }
        val decoded =
            checkNotNull(BitmapFactory.decodeStream(bytes.inputStream())) {
                "Falha ao reabrir $format"
            }
        check(decoded.width == bitmap.width && decoded.height == bitmap.height)
    }
    val gif =
        ByteArrayOutputStream()
            .also { app.esenho.ui.GifWriter.write(listOf(bitmap, bitmap), 12, true, it) }
            .toByteArray()
    check(String(gif.copyOfRange(0, 3)) == "GIF")
    val video = java.io.File.createTempFile("esenho-export-", ".webm")
    try {
        app.esenho.ui.WebmWriter.write(listOf(bitmap, bitmap), 12, video)
        check(video.length() > 0)
    } finally {
        video.delete()
    }
    val invert = engine.filterCatalog.first { it.id.contains("invert") }
    check(engine.applyFilter(invert))
    val matrix = Matrix()
    val source = floatArrayOf(0f, 0f, 10f, 0f, 10f, 10f, 0f, 10f)
    val destination = floatArrayOf(1f, 2f, 15f, 0f, 12f, 16f, 3f, 12f)
    check(matrix.setPolyToPoly(source, 0, destination, 0, 4))
    val mapped = source.clone()
    matrix.mapPoints(mapped)
    check(mapped.indices.all { kotlin.math.abs(mapped[it] - destination[it]) < .001f })
    val inverse = Matrix()
    check(matrix.invert(inverse))
    inverse.mapPoints(mapped)
    check(mapped.indices.all { kotlin.math.abs(mapped[it] - source[it]) < .001f })
    val done = CountDownLatch(1)
    var scriptError: String? = null
    SwingUtilities.invokeAndWait {
        val canvas = EsenhoCanvasView(context).apply { this.engine = engine }
        val api = NativeScriptApi(engine, canvas, {}, { engine.currentTool = it }, { _, _ -> })
        ScriptSession(
                context,
                api,
                {},
                {},
                {
                    scriptError = it
                    done.countDown()
                },
            )
            .run(
                "esenho.layers.create('Script desktop'); esenho.color.set('#ff0000'); esenho.brush.stroke({points:[{x:1,y:1,pressure:1},{x:8,y:8,pressure:1}]});"
            )
    }
    check(done.await(20, TimeUnit.SECONDS)) { "Runtime JavaScript não concluiu" }
    check(scriptError == null) { "Runtime JavaScript: $scriptError" }
    check(engine.layers.size == initialLayerCount + 2) { "Script não criou camada" }
    mergeSmokeTest(context)
    interactionRegressionTest(context)
    brushWaterTest(engine)
    guideAppearanceTest(engine)
    guideAllBrushesTest(engine)
    guideStrokeTest(engine)
    guideDynamicsTest(engine)
    guideRefinementTest(engine)
    guideWidthTest(engine)
    guidePushTest(engine)
    guideRedrawTest(engine)
    guideTopologyTest(engine)
    guidePickingTest(engine)
    guideDailyActionsTest(engine)
    guideSelectionAppearanceTest(engine)
    guideBehaviorPresetTest(engine)
    themeSmokeTest(context)
    println(
        "Desktop smoke test: pincéis, filtros, traço, undo/redo, camadas, seleção, projeto, animação, PNG/JPEG/WebP/GIF/WebM, filtro, homografia, temas e QuickJS OK"
    )
}

private fun guideAppearanceTest(engine: EsenhoEngine) {
    engine.createDocument(200, 160, Color.TRANSPARENT)
    engine.selectPreset(BrushPresetModel.fromJson(org.json.JSONObject().put("name", "Guia").put("id", "guide-test")), false)
    engine.brushSize = 8f
    engine.brushOpacity = .51f
    engine.currentColor = 0xffdf3445.toInt()
    val ctrl = engine.vectorGuideController
    ctrl.continueStroke = true
    ctrl.joinRadius = 18f
    ctrl.tool = VectorGuideTool.DRAW
    ctrl.drawWithAppearance = true
    ctrl.onDown(42f, 45f, .6f, 1f)
    ctrl.onMove(94f, 53f, .85f)
    ctrl.onUp(145f, 45f)
    val guide = checkNotNull(engine.selectedVectorGuide())
    check(guide.rendersAppearance)
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    val layer = engine.activeLayerIndex
    fun pixels() = engine.getRenderBitmap()!!.let { bmp ->
        IntArray(bmp.width * bmp.height).also { bmp.getPixels(it, 0, bmp.width, 0, 0, bmp.width, bmp.height) }
    }
    val expected = pixels()
    val isolated = checkNotNull(guide.paintImage(engine))
    check(isolated.bitmap.getPixel(42 - isolated.x, 45 - isolated.y) ushr 24 in 120..140)
    check(EsenhoNativeBridge.nativePickColor(42, 45, 0) == 0)
    check(token == EsenhoNativeBridge.nativePeekUndoToken() && engine.activeLayerIndex == layer)
    engine.setGuideAppearance(guide, guide.appearance!!.copy(enabled = false))
    val background = pixels()
    check(!background.contentEquals(expected))
    check(engine.applyVectorGuide(guide.id))
    val applied = Bitmap(200, 160)
    check(EsenhoNativeBridge.nativeLayerGetBitmap(layer, applied))
    fun checkDisplay(actual: IntArray, reference: IntArray) {
        check(actual.indices.all { i -> (0..24 step 8).all { shift ->
            kotlin.math.abs((actual[i] ushr shift and 255) - (reference[i] ushr shift and 255)) <= 1
        } }) { "Appearance changed when applying to layer" }
    }
    checkDisplay(pixels(), expected)
    check(engine.undo() && engine.undo())
    check(engine.applyVectorGuide(guide.id))
    val raster = Bitmap(200, 160)
    check(EsenhoNativeBridge.nativeLayerGetBitmap(engine.activeLayerIndex, raster))
    check(applied.rgbaBuffer == raster.rgbaBuffer) { "Raw guide pixels differ from the raster brush" }
    check(engine.undo())
    check(engine.selectPresetById("pencil"))
    engine.currentColor = 0xff45ff00.toInt()
    ctrl.showAuxiliaries = false
    check(pixels().contentEquals(expected))
    engine.updateVectorGuide(guide.id) { g -> g.nodes.forEach { it.move(0f, 55f) } }
    val moved = pixels()
    check(moved[45 * 200 + 42] == background[45 * 200 + 42] && moved[100 * 200 + 42] != background[100 * 200 + 42])
    val file = ByteArrayOutputStream().also { EsenhoProjectIO.save(engine, it) }.toByteArray()
    EsenhoProjectIO.load(engine, file.inputStream())
    check(pixels().contentEquals(moved)) { "Guide changed on project reload" }
    val png = ByteArrayOutputStream().also { check(engine.getRenderBitmap()!!.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    val decoded = checkNotNull(BitmapFactory.decodeStream(png.toByteArray().inputStream()))
    val exported = IntArray(200 * 160)
    decoded.getPixels(exported, 0, 200, 0, 0, 200, 160)
    check(exported.contentEquals(moved)) { "Guide missing from PNG" }
    val duplicate = checkNotNull(engine.duplicateVectorGuide(guide.id))
    engine.setGuideAppearance(duplicate, duplicate.appearance!!.copy(color = 0xff00ff00.toInt()))
    check(!pixels().contentEquals(moved))
    engine.toggleVectorGuideVisible(duplicate.id)
    check(pixels().contentEquals(moved))
    engine.removeVectorGuide(duplicate.id)
    EsenhoNativeBridge.nativeLayerSetAlphaLock(engine.activeLayerIndex, 1)
    check(!engine.applyVectorGuide(guide.id) && engine.vectorGuides.single().rendersAppearance)
    EsenhoNativeBridge.nativeLayerSetAlphaLock(engine.activeLayerIndex, 0)
    check(engine.applyVectorGuide(guide.id))
    val baked = pixels()
    check(!engine.vectorGuides.single().rendersAppearance)
    checkDisplay(baked, moved)
    check(engine.undo() && engine.vectorGuides.single().rendersAppearance && pixels().contentEquals(moved))
    check(engine.redo() && !engine.vectorGuides.single().rendersAppearance && pixels().contentEquals(baked))
    println("Guide appearance: isolated pixels, edits, project, apply and undo/redo passed")

    engine.createDocument(200, 160, Color.TRANSPARENT)
    val ring = VectorGuideObject.rectangle(100f, 80f, 120f, 100f).apply {
        evenOdd = true
        subPaths.add(VectorGuideContour(VectorGuideObject.rectangle(100f, 80f, 40f, 40f).nodes, true))
        applyMode = VectorGuideApplyMode.SOLID_FILL
        appearance = GuideAppearance.solid(engine).copy(color = 0x80bd6030.toInt(), params = listOf(0, 0, 50))
    }
    engine.addVectorGuide(ring)
    fun current() = engine.vectorGuides.single()
    fun checkApply() {
        val preview = pixels()
        check(engine.applyVectorGuide(current().id))
        checkDisplay(pixels(), preview)
        check(!current().rendersAppearance && engine.undo() && current().rendersAppearance)
        check(pixels().contentEquals(preview))
        check(engine.redo() && !current().rendersAppearance && engine.undo())
    }
    val fill = checkNotNull(ring.paintImage(engine))
    check(fill.x == 40 && fill.y == 30 && fill.bitmap.width == 120 && fill.bitmap.height == 100)
    check(fill.bitmap.getPixel(10, 10) ushr 24 == 64 && fill.bitmap.getPixel(60, 50) == 0)
    check(!ring.copy(applyMode = VectorGuideApplyMode.STROKE).rendersAppearance)
    checkApply()
    val hatch = VectorGuideFillConfig(spacing = 18f, angleDeg = 0f, jitter = .5f, seed = 985, overshoot = 6f)
    val style = isolated.style.copy(params = isolated.style.params.toMutableList().apply { set(1, 14) })
    engine.setGuidePaint(current(), VectorGuideApplyMode.BRUSH_FILL, hatch, style)
    val clipped = pixels()
    val clean = engine.rasterBitmap()!!
    fun outsideChanged(values: IntArray) = values.indices.any { i ->
        val x = i % 200
        val y = i / 200
        (x !in 40..159 || y !in 30..129 || (x in 80..119 && y in 60..99)) && values[i] != clean.getPixel(x, y)
    }
    check(!outsideChanged(clipped) && clipped.indices.any { clipped[it] != clean.getPixel(it % 200, it / 200) })
    engine.setGuidePaint(current(), fill = hatch.copy(autoClip = false))
    check(outsideChanged(pixels())) { "Unclipped tips did not extend past the hatch boundary" }
    check(engine.undo() && pixels().contentEquals(clipped))
    checkApply()
    val original = current()
    val copy = checkNotNull(engine.duplicateVectorGuide(original.id))
    check(original.previewFillLines() == copy.previewFillLines())
    engine.setGuidePaint(copy, fill = hatch.copy(seed = 123))
    check(original.previewFillLines() != copy.previewFillLines())
    engine.setGuidePaint(copy, fill = hatch.copy(spacing = 30f))
    check(original.previewFillLines().size != copy.previewFillLines().size)
    engine.toggleVectorGuideVisible(copy.id)
    val saved = ByteArrayOutputStream().also { EsenhoProjectIO.save(engine, it) }
    EsenhoProjectIO.load(engine, saved.toByteArray().inputStream())
    check(pixels().contentEquals(clipped) && engine.vectorGuides.first { it.id == copy.id }.fillConfig.spacing == 30f)
    engine.removeVectorGuide(copy.id)
    val custom = hatch.copy(pattern = BrushFillPattern.CUSTOM_JS,
        customScript = "return [[[50 + Math.random() * 15, 50], [145, 100]]];")
    engine.setGuidePaint(current(), fill = custom, preview = true)
    val randomLines = current().previewFillLines()
    check(randomLines.isNotEmpty() && randomLines == VectorGuideObject.fromJson(current().toJson()).previewFillLines())
    check(engine.undo() && !current().previewEnabled && current().fillConfig == hatch)
    for (pattern in BrushFillPattern.entries) {
        val sample = current().copy(fillConfig = hatch.copy(pattern = pattern))
        check(sample.paintImage(engine) != null) { "Missing hatch image for $pattern" }
    }
    val empty = current().copy(fillConfig = custom.copy(customScript = "return [];"))
    check(empty.paintImage(engine) == null)
    for (mode in listOf(VectorGuideApplyMode.LENS_FILTER, VectorGuideApplyMode.ERASER_STROKE, VectorGuideApplyMode.SMUDGE_STROKE)) {
        check(!current().copy(applyMode = mode).rendersAppearance)
    }
    println("Guide fills: holes, clipping, seed, spacing, duplicate, reload and raster application passed")

    engine.createDocument(200, 160, Color.TRANSPARENT)
    engine.guideSnapConfig.snapEnabled = false
    val curve = SavedBrushCurve("width", "Width", listOf(0f to 0f, 1f to 1f), "linear")
    val binding = BrushParameterCurve(BrushCurveTarget(1, "Size", 1f, 100f), curve.id, "guide_progress", low = .1f)
    val taper = style.copy(curves = listOf(binding to curve), scaleWidth = true)
    val line = engine.addVectorGuide(VectorGuideObject(closed = false, appearance = taper,
        nodes = mutableListOf(VectorGuideNode(60f, 60f), VectorGuideNode(120f, 60f))))
    fun thickness(x: Int): Int {
        val image = current().paintImage(engine)!!
        return (0 until image.bitmap.height).count { image.bitmap.getPixel(x - image.x, it) ushr 24 > 10 }
    }
    check(thickness(65) < thickness(115))
    engine.setGuideAppearance(line, taper.copy(reversed = true))
    check(thickness(65) > thickness(115))
    check(VectorGuideObject.fromJson(line.toJson()).appearance == line.appearance)
    ctrl.tool = VectorGuideTool.TRANSFORM
    ctrl.showAuxiliaries = true // Scaling uses the visible corner handle.
    ctrl.selectedNodeIndices.clear()
    ctrl.onDown(120f, 60f, 1f, 1f)
    for (x in 121..180) ctrl.onMove(x.toFloat(), 60f, 1f)
    check(current().appearance!!.params[1] == 28)
    ctrl.onCancel()
    check(current().appearance!!.params[1] == 14 && current().nodes.last().x == 120f)
    ctrl.onDown(120f, 60f, 1f, 1f)
    ctrl.onUp(180f, 60f)
    check(current().appearance!!.params[1] == 28 && engine.undo() && current().appearance!!.params[1] == 14)
    ctrl.tool = VectorGuideTool.DRAW
    ctrl.onDown(60f, 60f, 1f, 1f)
    ctrl.onUp(35f, 60f)
    check(current().nodes.map { it.x } == listOf(35f, 60f, 120f) && current().appearance!!.reversed)
    ctrl.tool = VectorGuideTool.PEN
    ctrl.onDown(35f, 60f, 1f, 1f)
    ctrl.onUp(35f, 60f)
    ctrl.onDown(10f, 60f, 1f, 1f)
    ctrl.onMove(5f, 60f, 1f)
    ctrl.onUp(5f, 60f)
    check(current().nodes.map { it.x } == listOf(10f, 35f, 60f, 120f) && current().nodes.first().inX == 5f)
    check(thickness(15) > thickness(115))
    println("Guide direction: taper, endpoint continuation, scaling, cancellation and undo passed")
}

private fun brushWaterTest(engine: EsenhoEngine) {
    engine.initEngine(96, 96)
    EsenhoNativeBridge.nativeDryAllWater()
    check(engine.selectPresetById("clear_water_wash"))
    val before = engine.getRenderBitmap()!!.getPixel(48, 48)
    engine.onTouchDown(48f, 48f, 1f)
    engine.onTouchUp(48f, 48f, 1f)
    check(engine.getRenderBitmap()!!.getPixel(48, 48) == before)
    val probe = JsProceduralBrushDef(code = """({
        renderDab(s, x, y) {
            if (!s.water(x, y) || s.water(0, 0)) throw Error('Unexpected water map');
            s.setPixel(x, y, 0xff1256ab);
        }
    })""")
    check(engine.saveJsBrush(probe))
    val library = engine.brushLibrary()
    check(library.size == engine.brushCatalog.size + engine.jsBrushCatalog.size)
    check(library.single { it.id == "brush:parametric" }.name == "Paramétrico")
    check(engine.presetCatalog.count { it.engine == "parametric" && !it.isCustom } == 77)
    check(library.none { it.id.startsWith("preset:") })
    check(library.distinctBy { it.id }.size == library.size)
    val neon = (library + engine.presetEntries("parametric")).filter { it.matches("Neon Glow", "Luz & FX", null) }
    check(neon.map { it.id }.toSet() == setOf("preset:neon_glow", "brush:neon_glow"))
    for (entry in neon) check(entry.select(engine) && engine.activeBrushId == entry.id)
    val key = "js:${probe.id}"
    for (id in listOf("brush:liquify_warp", "brush:parametric", key, "preset:pencil", "preset:studio_inker")) {
        val visible = if (id.startsWith("preset:")) engine.presetEntries() else library
        val item = visible.single { it.id == id }
        var selections = 0
        var openings = 0
        fun tap() = item.onTap(engine, visible, { selections++ }, { openings++ })
        tap()
        check(selections == 1 && openings == 0) { "First tap should only select $id" }
        val preset = engine.selectedPreset
        val brush = engine.selectedBrush
        tap()
        check(selections == 1 && openings == 1 && engine.selectedPreset === preset && engine.selectedBrush === brush) {
            "Second tap should open parameters without reloading $id"
        }
    }
    val favorites = engine.storageManager.loadFavoriteBrushes()
    check(engine.storageManager.saveFavoriteBrushes(favorites + key))
    val saved = engine.storageManager.loadFavoriteBrushes()
    val entry = library.single { it.id == key }
    check(entry.matches("js", "Personalizados", saved) && !entry.matches("js", null, favorites))
    check(engine.storageManager.saveFavoriteBrushes(favorites))
    check(entry.select(engine) && engine.activeBrushId == key)
    engine.brushOpacity = 1f
    engine.onTouchDown(48f, 48f, 1f)
    engine.onTouchUp(48f, 48f, 1f)
    check(engine.jsBrushRuntime.error == null) { "JS brush: ${engine.jsBrushRuntime.error}" }
    check(engine.recentBrushIds.firstOrNull() == key)
    val layer = EsenhoNativeBridge.nativePickColor(48, 48, 0)
    val composite = engine.getRenderBitmap()!!.getPixel(48, 48)
    check(layer == 0xff1256ab.toInt() && composite == layer) {
        "JS pixel: layer=${layer.toUInt().toString(16)}, composite=${composite.toUInt().toString(16)}"
    }
    check(engine.undo() && engine.getRenderBitmap()!!.getPixel(48, 48) == before)
    engine.deleteJsBrush(probe.id)
    brushPresetTest(engine)
    println("Desktop brushes: ARGB preview, water-only preset, JS sampling and undo OK")
}

private fun brushPresetTest(engine: EsenhoEngine) {
    check(engine.selectPresetById("pencil"))
    val original = engine.presetCatalog.single { it.id == "pencil" }.flow
    engine.setPresetParam(4, 9)
    val copy = engine.saveCurrentPresetAsCustom("Cópia HB")
    check(copy.flow == 9 && engine.presetCatalog.single { it.id == "pencil" }.flow == original)
    val blank = engine.createPreset("Exemplo")
    check(blank.engine == "parametric" && blank.flow == 100 && blank.pressureSize == 0)
    engine.setPresetParam(4, 63)
    check(engine.saveCurrentPresetAsCustom(blank.name, replace = true).id == blank.id)
    check(runCatching { engine.createPreset("Exemplo") }.isFailure)
    val json = engine.exportPresetJson()
    check(runCatching { engine.importPresetJson(org.json.JSONObject(json).put("texture_scale", 0).toString()) }.isFailure)
    check(runCatching { engine.importPresetJson(org.json.JSONObject(json).put("custom_shape_asset", "unknown").toString()) }.isFailure)
    val imported = engine.importPresetJson(json)
    check(imported.flow == 63 && engine.deleteCustomPreset(imported.id))
    check(engine.selectBrushById("liquify_warp"))
    check(runCatching { engine.importPresetJson(json) }.isFailure)
    val mode = availableSliderParameters(engine).single { it.kind == QuickParameterKind.CHOICE }
    check(mode.options.size == 5)
    writeQuickChoice(engine, mode.paramId, "3")
    val variant = engine.saveCurrentPresetAsCustom("Exemplo")
    check(engine.selectBrushById("parametric") && engine.activeLibraryId == "brush:parametric")
    check(engine.selectPresetById(variant.id) && quickChoiceValue(engine, mode.paramId) == "3")
    val invalid = org.json.JSONObject(engine.exportPresetJson())
    invalid.getJSONObject("plugin_state").getJSONObject("liveParams").put("5", -10)
    check(runCatching { engine.importPresetJson(invalid.toString()) }.isFailure)
    check(engine.selectPresetById("pixel_dither:blocks"))
    check(engine.selectedBrush!!.params.take(2).map { it.currentVal } == listOf(4, 0))
    check(engine.selectPresetById("pixel_dither:fine"))
    check(engine.selectedBrush!!.params.take(2).map { it.currentVal } == listOf(1, 2))
    val js = JsProceduralBrushDef(params = org.json.JSONObject("""{"${'$'}brush":{
        "editor":{"groups":[{"id":"basic","controls":[1,2,4,5,"tip","texture"]}]},
        "params":[{"id":"count","type":"select","options":["A","B"]}],
        "presets":{"items":[{"id":"test","name":"Teste","parameters":{"count":1}}],"default":"test"}
    }}"""), code = """({renderDab(s,x,y){if(s.params.count!==0) throw Error('JS preset');s.setPixel(x,y,0xff123456)}})""")
    check(engine.saveJsBrush(js) && engine.selectJsBrush(js.id))
    check(engine.selectedJsBrush!!.params.getInt("count") == 1)
    engine.selectBaseBrush()
    check(engine.selectedPreset == null && engine.selectJsBrush(js.id) && engine.selectedPreset == null)
    writeQuickChoice(engine, -3001, "square")
    writeQuickChoice(engine, -3002, "paper")
    engine.setPresetParam(4, 83)
    check(quickChoiceValue(engine, -3001) == "square" && quickChoiceValue(engine, -3002) == "paper")
    engine.setBrushCustomParam(0, 0)
    val jsPreset = engine.saveCurrentPresetAsCustom("Exemplo")
    val saved = engine.storageManager.loadCustomPresets()
    check(saved.single { it.id == blank.id }.flow == 63)
    for (preset in listOf(variant, jsPreset)) engine.selectPreset(saved.single { it.id == preset.id })
    check(engine.activeLibraryId == "js:${js.id}" && engine.selectedJsBrush!!.params.getInt("count") == 0)
    check(quickChoiceValue(engine, -3001) == "square" && quickChoiceValue(engine, -3002) == "paper" && engine.getPresetParam(4) == 83)
    engine.onTouchDown(35f, 35f, 1f)
    val partial = EsenhoNativeBridge.nativePickColor(35, 35, 0)
    engine.onTouchUp(35f, 35f, 1f)
    check((partial ushr 24) in 211..212) { "JS flow 83%: ${partial.toUInt().toString(16)}" }
    engine.setPresetParam(4, 100)
    engine.onTouchDown(40f, 40f, 1f)
    engine.onTouchUp(40f, 40f, 1f)
    check(engine.jsBrushRuntime.error == null && EsenhoNativeBridge.nativePickColor(40, 40, 0) == 0xff123456.toInt())
    check(engine.deleteCustomPreset(jsPreset.id) && engine.activeLibraryId == "js:${js.id}")
    val sibling = engine.createPreset("Outro")
    check(engine.deleteJsBrush(js.id) && engine.storageManager.loadCustomPresets().none { it.id == sibling.id })
    for (preset in listOf(copy, blank, variant)) check(engine.deleteCustomPreset(preset.id))
    println("Desktop presets: isolated edits, defaults, JSON, C choices, JS rendering and persistence OK")
}

/**
 * Merge Down must leave the composite untouched: layer pixels are straight
 * copies, so a generic premultiplied Canvas draw would corrupt every
 * semi-transparent pixel and drop the source blend mode.
 */
private fun mergeSmokeTest(context: Context) {
    fun fill(engine: EsenhoEngine, x0: Int, y0: Int, x1: Int, y1: Int, color: Int) {
        engine.selectRect(x0, y0, x1, y1)
        check(engine.fillSelection(color))
        engine.clearSelection()
    }

    fun checkPreserved(name: String, prepare: (EsenhoEngine, Int, Int) -> Unit) {
        val engine = EsenhoEngine(context, 96, 96)
        val destination = engine.addLayer()
        val source = engine.addLayer()
        prepare(engine, destination, source)
        val probes = listOf(24, 44, 64, 84)
        val before = probes.map { engine.getRenderBitmap()!!.getPixel(it, it) }
        engine.mergeDown(source)
        val after = probes.map { engine.getRenderBitmap()!!.getPixel(it, it) }
        for (index in probes.indices) {
            for (shift in intArrayOf(24, 16, 8, 0)) {
                val diff =
                    kotlin.math.abs(
                        ((before[index] ushr shift) and 0xff) - ((after[index] ushr shift) and 0xff)
                    )
                check(diff <= 1) {
                    "Mesclar[$name] alterou o composto em (${probes[index]},${probes[index]}): $diff"
                }
            }
        }
    }

    checkPreserved("pixels semi-transparentes") { engine, destination, source ->
        engine.selectLayer(destination)
        fill(engine, 16, 16, 80, 80, 0x80C82828.toInt())
        engine.selectLayer(source)
        fill(engine, 32, 32, 88, 88, 0x803C3CDC.toInt())
    }
    checkPreserved("opacidade da camada") { engine, destination, source ->
        engine.selectLayer(destination)
        fill(engine, 16, 16, 80, 80, Color.rgb(200, 40, 40))
        engine.selectLayer(source)
        fill(engine, 32, 32, 88, 88, Color.rgb(40, 60, 220))
        engine.setLayerOpacity(source, 128)
    }
    checkPreserved("modo de mesclagem") { engine, destination, source ->
        engine.selectLayer(destination)
        fill(engine, 16, 16, 80, 80, Color.rgb(200, 40, 40))
        engine.selectLayer(source)
        fill(engine, 32, 32, 88, 88, Color.rgb(40, 60, 220))
        engine.setLayerBlendMode(source, LayerBlendMode.MULTIPLY)
    }
}

private fun themeSmokeTest(context: Context) {
    val prefs = context.getSharedPreferences(app.esenho.ui.components.EditorThemeController.PREFS_NAME, Context.MODE_PRIVATE)
    prefs.edit()
        .remove(app.esenho.ui.components.EditorThemeController.KEY_THEME_ID)
        .remove(app.esenho.ui.components.EditorThemeController.KEY_CUSTOM_COLORS)
        .apply()

    val presets = app.esenho.ui.components.EditorThemes.builtInPresets
    check(presets.none { it.id == "ink" }) { "Legacy ink theme should be renamed to ink-like" }
    check(presets.any { it.id == "ink-like" && !it.isDark }) { "Ink-like light theme missing" }
    val inked = checkNotNull(presets.firstOrNull { it.id == "inked" }) { "Inked theme missing" }
    check(!inked.isDark && inked.isMonochrome) { "Inked theme must be light and monochrome" }
    check(presets.any { it.id == "monokai" && it.isDark }) { "Monokai dark theme missing" }

    val controller = app.esenho.ui.components.EditorThemeController(context)
    check(controller.activeTheme.id == app.esenho.ui.components.EditorThemes.GRUVBOX_DARK_ID)

    prefs.edit().putString(app.esenho.ui.components.EditorThemeController.KEY_THEME_ID, "ink").apply()
    val migrated = app.esenho.ui.components.EditorThemeController(context)
    check(migrated.activeTheme.id == "ink-like") { "Legacy ink theme did not migrate to ink-like: ${migrated.activeTheme.id}" }

    controller.selectTheme("monokai")
    val reloaded = app.esenho.ui.components.EditorThemeController(context)
    check(reloaded.activeTheme.id == "monokai") { "Persisted theme mismatch: ${reloaded.activeTheme.id}" }

    val canvasColors = reloaded.activeTheme.toCanvasThemeColors()
    check(canvasColors.canvasBackground == app.esenho.ui.components.EditorThemes.monokai.colors.canvasBackground)

    reloaded.copyPresetToCustom(app.esenho.ui.components.EditorThemes.inkLike, activate = true)
    reloaded.updateCustomColor(app.esenho.ui.components.ThemeColorRole.PRIMARY, 0xFFAA2244.toInt(), activate = true)
    reloaded.updateCustomColor(app.esenho.ui.components.ThemeColorRole.CANVAS_BACKGROUND, 0xFF123456.toInt(), activate = true)

    val customReloaded = app.esenho.ui.components.EditorThemeController(context)
    check(customReloaded.selectedThemeId == app.esenho.ui.components.EditorThemes.CUSTOM_ID)
    check(customReloaded.activeTheme.colors[app.esenho.ui.components.ThemeColorRole.PRIMARY] == 0xFFAA2244.toInt())
    check(customReloaded.activeTheme.colors[app.esenho.ui.components.ThemeColorRole.CANVAS_BACKGROUND] == 0xFF123456.toInt())
    check(customReloaded.activeTheme.colors[app.esenho.ui.components.ThemeColorRole.SURFACE] == app.esenho.ui.components.EditorThemes.inkLike.colors.surface)

    customReloaded.setPreview(app.esenho.ui.components.EditorThemes.dracula.colors)
    check(customReloaded.activeTheme.colors.primary == app.esenho.ui.components.EditorThemes.dracula.colors.primary)
    customReloaded.setPreview(null)
    check(customReloaded.activeTheme.colors.primary == 0xFFAA2244.toInt())

    val contrasted = customReloaded.customColors.withAutoContrast()
    check(contrasted.onPrimary != 0)
    check(customReloaded.activeTheme.toMaterialColorScheme().primary.value != 0UL)

    // Restore default so subsequent smoke checks start clean.
    customReloaded.selectTheme(app.esenho.ui.components.EditorThemes.GRUVBOX_DARK_ID)
}
