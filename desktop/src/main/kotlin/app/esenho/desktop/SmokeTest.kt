package app.esenho.desktop

import app.esenho.desktop.graphics.*
import app.esenho.desktop.platform.Context
import app.esenho.nativeengine.*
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
    val finger = app.esenho.desktop.platform.MotionEvent.TOOL_TYPE_FINGER
    check(pressureView.strokePressure(finger, 0f) == 0.55f)
    pressureView.fingerContactPressureEnabled = false
    check(pressureView.strokePressure(finger, 0f) == 0.85f)
    check(pressureView.strokePressure(finger, 0.6f) == 0.6f)
    check(pressureView.strokePressure(finger, Float.NaN) == 0.85f)
    check(pressureView.strokePressure(stylus, 2f) == 1f)
    pressureView.fingerContactPressureEnabled = true
    check(pressureView.strokePressure(finger, 0.6f) == 0.55f)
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
    check(engine.selectBrushById("parametric"))
    engine.brushSize = 8f
    engine.currentColor = Color.rgb(220, 30, 40)
    val preservedColor = Color.rgb(15, 180, 95)
    EsenhoNativeBridge.nativeDrawRect(110, 110, 4, 4, engine.toNativeColor(preservedColor))
    engine.captureCurrentFrame()
    val before = engine.getRenderBitmap()!!.getPixel(64, 64)
    engine.onTouchDown(64f, 64f, 1f)
    engine.onTouchMove(80f, 64f, 1f)
    engine.onTouchUp(80f, 64f)
    val dirtyStroke = checkNotNull(EsenhoNativeBridge.nativeStrokeDirtyRect())
    check(dirtyStroke[0] >= 0 && dirtyStroke[2] < engine.width && dirtyStroke[3] < engine.height)
    check((dirtyStroke[2] - dirtyStroke[0] + 1) < engine.width / 2) { "Stroke bounds unexpectedly cover the canvas: ${dirtyStroke.toList()}" }
    val after = engine.getRenderBitmap()!!.getPixel(64, 64)
    check(before != after) { "Traço desktop não alterou pixels" }
    check(engine.undo())
    check(engine.getRenderBitmap()!!.getPixel(64, 64) == before)
    check(engine.getRenderBitmap()!!.getPixel(111, 111) == preservedColor) { "Regional undo changed pixels outside stroke" }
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
    mergeSmokeTest(context)
    interactionRegressionTest(context)
    brushWaterTest(engine)
    trajectoryAppearanceTest(engine)
    trajectoryAllBrushesTest(engine)
    trajectoryModelFeaturesTest()
    trajectoryMigrationTest(engine)
    trajectorySnapTest(context)
    strokeObjectsTest(engine)
    trajectoryStrokeTest(engine)
    trajectoryDynamicsTest(engine)
    trajectoryRefinementTest(engine)
    trajectoryWidthTest(engine)
    trajectoryPushTest(engine)
    trajectoryRedrawTest(engine)
    trajectoryTopologyTest(engine)
    trajectoryPickingTest(engine)
    trajectorySegmentDragTest(engine)
    trajectoryDailyActionsTest(engine)
    trajectorySelectionAppearanceTest(engine)
    trajectoryBehaviorPresetTest(engine)
    themeSmokeTest(context)
    scriptEngineSmokeTest(context)
    wasmPluginSmokeTest(context)
    wasmPatternSmokeTest(context)
    println(
        "Desktop smoke test: pincéis, filtros, traço, undo/redo, camadas, seleção, projeto, PNG/JPEG/WebP, filtro, homografia e temas OK"
    )
}

private fun trajectoryAppearanceTest(engine: EsenhoEngine) {
    engine.createDocument(200, 160, Color.TRANSPARENT)
    engine.selectPreset(BrushPresetModel.fromJson(org.json.JSONObject().put("name", "Trajetória").put("id", "trajectory-test")), false)
    engine.selectVectorTrajectory(null)
    engine.brushSize = 8f
    engine.brushOpacity = .51f
    engine.currentColor = 0xffdf3445.toInt()
    val ctrl = engine.vectorTrajectoryController
    ctrl.continueStroke = true
    ctrl.joinRadius = 18f
    ctrl.tool = VectorTrajectoryTool.DRAW
    ctrl.onDown(42f, 45f, .6f, 1f)
    ctrl.onMove(94f, 53f, .85f)
    ctrl.onUp(145f, 45f)
    val trajectory = checkNotNull(engine.selectedVectorTrajectory())
    check(trajectory.appearance == null) { "A new trajectory must not capture its own brush" }
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    val layer = engine.activeLayerIndex
    fun pixels() = engine.getRenderBitmap()!!.let { bmp ->
        IntArray(bmp.width * bmp.height).also { bmp.getPixels(it, 0, bmp.width, 0, 0, bmp.width, bmp.height) }
    }
    val emptyCanvas = pixels()
    check(EsenhoNativeBridge.nativePickColor(42, 45, 0) == 0)
    check(token == EsenhoNativeBridge.nativePeekUndoToken() && engine.activeLayerIndex == layer)
    val sizeBefore = engine.brushSize
    val colorBefore = engine.currentColor
    engine.selectVectorTrajectory(trajectory.id)
    check(engine.brushSize == sizeBefore && engine.currentColor == colorBefore) {
        "Selecting a trajectory replaced the editor brush"
    }
    check(engine.applyVectorTrajectory(trajectory.id))
    val applied = Bitmap(200, 160)
    check(EsenhoNativeBridge.nativeLayerGetBitmap(layer, applied))
    val expected = pixels()
    check(!expected.contentEquals(emptyCanvas))
    check(engine.undo() && pixels().contentEquals(emptyCanvas))
    check(engine.applyVectorTrajectory(trajectory.id))
    val raster = Bitmap(200, 160)
    check(EsenhoNativeBridge.nativeLayerGetBitmap(engine.activeLayerIndex, raster))
    check(applied.rgbaBuffer == raster.rgbaBuffer) { "Trajectory apply is not deterministic" }
    check(engine.undo())
    engine.currentColor = 0xff2f7fff.toInt()
    check(engine.applyVectorTrajectory(trajectory.id))
    check(!pixels().contentEquals(expected)) { "Trajectory apply ignored the editor's current color" }
    check(engine.undo() && pixels().contentEquals(emptyCanvas))
    engine.selectVectorTrajectory(null)
    check(engine.selectPresetById("pencil"))
    engine.currentColor = 0xff45ff00.toInt()
    ctrl.showAuxiliaries = false
    check(pixels().contentEquals(emptyCanvas))
    engine.updateVectorTrajectory(trajectory.id) { g -> g.nodes.forEach { it.move(0f, 55f) } }
    val file = ByteArrayOutputStream().also { EsenhoProjectIO.save(engine, it) }.toByteArray()
    EsenhoProjectIO.load(engine, file.inputStream())
    check(engine.vectorTrajectories.single().appearance == null) { "Trajectory loaded with a stale private brush" }
    val png = ByteArrayOutputStream().also { check(engine.getRenderBitmap()!!.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    val decoded = checkNotNull(BitmapFactory.decodeStream(png.toByteArray().inputStream()))
    val exported = IntArray(200 * 160)
    decoded.getPixels(exported, 0, 200, 0, 0, 200, 160)
    check(exported.contentEquals(emptyCanvas)) { "Unapplied trajectory leaked into PNG export" }
    val movedTrajectory = engine.vectorTrajectories.single()
    val duplicate = checkNotNull(engine.duplicateVectorTrajectory(movedTrajectory.id))
    check(duplicate.appearance == null)
    engine.removeVectorTrajectory(duplicate.id)
    EsenhoNativeBridge.nativeLayerSetAlphaLock(engine.activeLayerIndex, 1)
    check(!engine.applyVectorTrajectory(movedTrajectory.id))
    EsenhoNativeBridge.nativeLayerSetAlphaLock(engine.activeLayerIndex, 0)
    check(engine.applyVectorTrajectory(movedTrajectory.id))
    val baked = pixels()
    check(baked[45 * 200 + 42] == emptyCanvas[45 * 200 + 42] && baked[100 * 200 + 42] != emptyCanvas[100 * 200 + 42])
    check(engine.undo() && pixels().contentEquals(emptyCanvas))
    check(engine.redo() && pixels().contentEquals(baked))
    println("Trajectory appearance: live brush/color apply, isolated edits, project, clean export and undo/redo passed")

    engine.createDocument(200, 160, Color.TRANSPARENT)
    engine.currentColor = 0x80bd6030.toInt()
    engine.brushOpacity = .5f
    val ring = VectorTrajectoryObject.rectangle(100f, 80f, 120f, 100f).apply {
        evenOdd = true
        subPaths.add(VectorTrajectoryContour(VectorTrajectoryObject.rectangle(100f, 80f, 40f, 40f).nodes, true))
        applyMode = VectorTrajectoryApplyMode.SOLID_FILL
    }
    engine.addVectorTrajectory(ring)
    fun current() = engine.vectorTrajectories.single()
    fun checkApply() {
        val base = pixels()
        check(engine.applyVectorTrajectory(current().id))
        val after = pixels()
        check(!after.contentEquals(base))
        check(engine.undo() && pixels().contentEquals(base))
        check(engine.redo() && pixels().contentEquals(after) && engine.undo())
    }
    check(engine.applyVectorTrajectory(current().id))
    val fillApplied = Bitmap(200, 160)
    check(EsenhoNativeBridge.nativeLayerGetBitmap(engine.activeLayerIndex, fillApplied))
    check(fillApplied.getPixel(50, 40) ushr 24 == 64 && fillApplied.getPixel(100, 80) == 0)
    check(engine.undo())
    val hatch = VectorTrajectoryFillConfig(spacing = 18f, angleDeg = 0f, jitter = .5f, seed = 985, overshoot = 6f)
    val baseStyle = checkNotNull(TrajectoryAppearance.capture(engine))
    val style = baseStyle.copy(params = baseStyle.params.toMutableList().apply { set(1, 14) })
    engine.currentColor = 0xff19568b.toInt()
    engine.brushOpacity = 1f
    engine.brushSize = 14f
    engine.setTrajectoryPaint(current(), VectorTrajectoryApplyMode.BRUSH_FILL, hatch)
    val clean = engine.rasterBitmap()!!.let { bmp -> IntArray(200 * 160).also { bmp.getPixels(it, 0, 200, 0, 0, 200, 160) } }
    fun outsideChanged(values: IntArray) = values.indices.any { i ->
        val x = i % 200
        val y = i / 200
        (x !in 40..159 || y !in 30..129 || (x in 80..119 && y in 60..99)) && values[i] != clean[i]
    }
    check(engine.applyVectorTrajectory(current().id))
    val clipped = pixels()
    check(!outsideChanged(clipped) && !clipped.contentEquals(clean))
    check(engine.undo())
    engine.setTrajectoryPaint(current(), fill = hatch.copy(autoClip = false))
    check(engine.applyVectorTrajectory(current().id))
    check(outsideChanged(pixels())) { "Unclipped tips did not extend past the hatch boundary" }
    check(engine.undo() && engine.undo())
    checkApply()
    val original = current()
    val copy = checkNotNull(engine.duplicateVectorTrajectory(original.id))
    check(original.previewFillLines() == copy.previewFillLines())
    engine.setTrajectoryPaint(copy, fill = hatch.copy(seed = 123))
    check(original.previewFillLines() != copy.previewFillLines())
    engine.setTrajectoryPaint(copy, fill = hatch.copy(spacing = 30f))
    check(original.previewFillLines().size != copy.previewFillLines().size)
    engine.toggleVectorTrajectoryVisible(copy.id)
    val saved = ByteArrayOutputStream().also { EsenhoProjectIO.save(engine, it) }
    EsenhoProjectIO.load(engine, saved.toByteArray().inputStream())
    check(engine.vectorTrajectories.first { it.id == copy.id }.fillConfig.spacing == 30f)
    engine.removeVectorTrajectory(copy.id)
    val custom = hatch.copy(pattern = BrushFillPattern.CUSTOM_JS,
        customScript = "return [[[50 + Math.random() * 15, 50], [145, 100]]];")
    engine.setTrajectoryPaint(current(), fill = custom)
    val randomLines = current().previewFillLines()
    check(randomLines.isNotEmpty() && randomLines == VectorTrajectoryObject.fromJson(current().toJson()).previewFillLines())
    check(engine.undo() && current().fillConfig == hatch)
    for (pattern in BrushFillPattern.entries) {
        if (pattern == BrushFillPattern.CUSTOM_WASM) continue
        val sample = current().copy(fillConfig = hatch.copy(pattern = pattern))
        check(sample.previewFillLines().any { it.isNotEmpty() }) { "Missing fill geometry for $pattern" }
        check(sample.applyAppearanceToLayer(engine)) { "Missing hatch apply for $pattern" }
        EsenhoNativeBridge.nativeLayerClear(engine.activeLayerIndex)
    }
    val empty = current().copy(fillConfig = custom.copy(customScript = "return [];"))
    check(!empty.applyAppearanceToLayer(engine))
    val emptyWasm = current().copy(fillConfig = hatch.copy(pattern = BrushFillPattern.CUSTOM_WASM, customWasmBase64 = ""))
    check(emptyWasm.previewFillLines().isEmpty() && !emptyWasm.applyAppearanceToLayer(engine))
    for (dotPattern in listOf(BrushFillPattern.DOT_GRID, BrushFillPattern.STIPPLING)) {
        val dotTrajectory = current().copy(fillConfig = hatch.copy(pattern = dotPattern, spacing = 14f))
        check(dotTrajectory.previewFillLines().any { it.isNotEmpty() }) { "Missing dots for $dotPattern" }
    }
    println("Trajectory fills: holes, clipping, seed, spacing, duplicate, reload, fill geometry and raster application passed")

    engine.createDocument(200, 160, Color.TRANSPARENT)
    engine.trajectorySnapConfig.snapEnabled = false
    val curve = SavedBrushCurve("width", "Width", listOf(0f to 0f, 1f to 1f), "linear")
    val binding = BrushParameterCurve(BrushCurveTarget(1, "Size", 1f, 100f), curve.id, "trajectory_progress", low = .1f)
    val taper = style.copy(curves = listOf(binding to curve), scaleWidth = true)
    val line = engine.addVectorTrajectory(VectorTrajectoryObject(closed = false, appearance = taper,
        nodes = mutableListOf(VectorTrajectoryNode(60f, 60f), VectorTrajectoryNode(120f, 60f))))
    fun thickness(x: Int): Int {
        check(current().applyAppearanceToLayer(engine))
        val bmp = Bitmap(200, 160)
        check(EsenhoNativeBridge.nativeLayerGetBitmap(engine.activeLayerIndex, bmp))
        val count = (0 until 160).count { bmp.getPixel(x, it) ushr 24 > 10 }
        bmp.recycle()
        EsenhoNativeBridge.nativeLayerClear(engine.activeLayerIndex)
        return count
    }
    check(thickness(65) < thickness(115))
    engine.setTrajectoryAppearance(line, taper.copy(reversed = true))
    check(thickness(65) > thickness(115))
    check(VectorTrajectoryObject.fromJson(line.toJson()).appearance == line.appearance)
    ctrl.tool = VectorTrajectoryTool.TRANSFORM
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
    ctrl.tool = VectorTrajectoryTool.DRAW
    ctrl.onDown(60f, 60f, 1f, 1f)
    ctrl.onUp(35f, 60f)
    check(current().nodes.map { it.x } == listOf(35f, 60f, 120f) && current().appearance!!.reversed)
    ctrl.tool = VectorTrajectoryTool.PEN
    ctrl.onDown(35f, 60f, 1f, 1f)
    ctrl.onUp(35f, 60f)
    ctrl.onDown(10f, 60f, 1f, 1f)
    ctrl.onMove(5f, 60f, 1f)
    ctrl.onUp(5f, 60f)
    check(current().nodes.map { it.x } == listOf(10f, 35f, 60f, 120f) && current().nodes.first().inX == 5f)
    check(thickness(15) > thickness(115))
    println("Trajectory direction: taper, endpoint continuation, scaling, cancellation and undo passed")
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
    check(engine.presetCatalog.count { it.engine == "parametric" && !it.isCustom } == 72)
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

private fun scriptEngineSmokeTest(context: Context) {
    val engine = EsenhoEngine(context, 128, 128)
    val tempDir = java.nio.file.Files.createTempDirectory("esenho-script-smoke-").toFile()
    try {
        val pngPath = java.io.File(tempDir, "composite.png").absolutePath.replace("\\", "\\\\")
        val jpgPath = java.io.File(tempDir, "composite.jpg").absolutePath.replace("\\", "\\\\")
        val webpPath = java.io.File(tempDir, "composite.webp").absolutePath.replace("\\", "\\\\")
        val layerPngPath = java.io.File(tempDir, "layer.png").absolutePath.replace("\\", "\\\\")
        val layerJpgPath = java.io.File(tempDir, "layer.jpg").absolutePath.replace("\\", "\\\\")
        val projectPath = java.io.File(tempDir, "scene.esenho").absolutePath.replace("\\", "\\\\")
        val script = """
            const assert = (cond, msg) => { if (!cond) throw new Error(msg || "assert failed"); };
            const cmds = esenho.commands();
            assert(Array.isArray(cmds) && cmds.length >= 80, "expected >=80 commands, got " + cmds.length);

            const created = esenho.canvas.create(128, 128, "#FFFFFFFF");
            assert(created.width === 128 && created.height === 128, "canvas.create failed");
            assert(esenho.canvas.surface().surfaces.length > 0, "surfaces empty");
            esenho.canvas.setSurface(0);

            // Layers & shapes & history
            const l2 = esenho.layers.add();
            esenho.layers.rename(l2, "Script Layer");
            esenho.layers.setOpacity(l2, 200);
            esenho.layers.setBlendMode(l2, "MULTIPLY");
            esenho.layers.setAlphaLock(l2, false);
            esenho.layers.setClipping(l2, false);
            esenho.layers.setVisible(l2, true);
            esenho.layers.drawShape({ type: "rect", x: 10, y: 10, width: 40, height: 40, color: "#FF3366CC" });
            esenho.layers.drawShape({ type: "line", x0: 0, y0: 0, x1: 60, y1: 60, color: "#FFCC3344" });
            esenho.layers.drawShape({ type: "circle", cx: 80, cy: 40, radius: 12, color: "#FF22AA55" });
            const picked = esenho.canvas.pickColor(15, 40);
            assert(picked.a === 255 && picked.b > picked.r, "pickColor mismatch: " + JSON.stringify(picked));
            const l3 = esenho.layers.duplicate(l2);
            esenho.layers.moveDown(l3);
            esenho.layers.moveUp(l3);
            esenho.layers.adjustHsv(10, 100, 100);
            esenho.layers.flipH(l3);
            esenho.layers.flipV(l3);
            esenho.layers.mergeDown(l3);

            // Brushes, stroke batch, undo/redo
            const brushes = esenho.brush.list();
            const presets = esenho.brush.presets();
            assert(brushes.length >= 100 && presets.length > 0, "missing catalogs");
            assert(esenho.brush.select(brushes[0].id), "brush.select failed");
            esenho.brush.setColor("#FF112233");
            esenho.brush.setSize(12);
            esenho.brush.setOpacity(0.9);
            esenho.brush.setSymmetry("OFF");
            esenho.brush.setPressure("linear", 10, 100);
            esenho.brush.stroke([[20, 80, 0.8], [45, 90, 0.9], [70, 80, 0.6]]);
            esenho.brush.strokeLine(10, 100, 100, 100, { pressure: 0.7, steps: 8 });
            assert(esenho.history.canUndo(), "should be able to undo");
            assert(esenho.history.undo(), "undo failed");
            assert(esenho.history.redo(), "redo failed");
            esenho.brush.selectBase();

            // Curves
            assert(esenho.curves.inputs().length === 21, "expected 21 curve inputs");
            assert(esenho.curves.save({ id: "sc_curve", name: "ScriptCurve", interpolation: "smooth", points: [[0, 0.2], [1, 1.0]] }), "curves.save failed");
            assert(esenho.curves.bind({
              target: { id: 1, name: "Tamanho", min: 1, max: 100, kind: "slider" },
              curveId: "sc_curve",
              input: "pressure",
              low: 0.2,
              high: 1.0
            }), "curves.bind failed");
            assert(esenho.curves.bindings().length > 0, "missing binding");
            assert(esenho.curves.unbind(1), "curves.unbind failed");
            assert(esenho.curves.reset(), "curves.reset failed");
            assert(esenho.curves.delete("sc_curve"), "curves.delete failed");

            // Filters & water
            const filters = esenho.filters.list();
            assert(filters.length >= 90, "missing filters");
            assert(esenho.filters.apply(filters[0].id), "filter apply failed");
            esenho.water.diffuse(1);
            esenho.water.dry();

            // Selection & clipboard
            const sel = esenho.selection.rect(12, 12, 24, 24, "REPLACE");
            assert(sel.active && sel.bounds.w === 24, "selection.rect failed");
            assert(esenho.selection.fill("#FFAA5500"), "selection.fill failed");
            assert(esenho.clipboard.copy() && esenho.clipboard.hasData(), "clipboard.copy failed");
            assert(esenho.clipboard.paste(), "clipboard.paste failed");
            assert(esenho.clipboard.cut(), "clipboard.cut failed");
            esenho.selection.ellipse(64, 64, 16, 12, "REPLACE");
            esenho.selection.lasso([[10, 10], [30, 10], [20, 30]], "REPLACE");
            esenho.selection.brushMask([[40, 40], [50, 50]], 6, "REPLACE");
            esenho.selection.wand(20, 20, 30, true, "REPLACE");
            esenho.selection.all("REPLACE");
            esenho.selection.invert();
            esenho.selection.feather(2);
            esenho.selection.clear();

            // Transform
            assert(esenho.transform.begin(false), "transform.begin failed");
            esenho.transform.setMode("PERSPECTIVE");
            esenho.transform.setInterpolation("BILINEAR");
            esenho.transform.translate(4, 2);
            esenho.transform.scale(0.9, 0.9);
            esenho.transform.rotate(10);
            esenho.transform.moveHandle("TOP_RIGHT", 3, -2, { freeCorner: true });
            esenho.transform.flipH();
            esenho.transform.flipV();
            esenho.transform.rotate90();
            esenho.transform.reset();
            esenho.transform.center();
            esenho.transform.fit(0.05);
            assert(esenho.transform.commit(), "transform.commit failed");

            // Vector trajectories, Skia booleans, fill & JS pattern, rulers
            const g1 = esenho.trajectories.rectangle(50, 50, 50, 50, { name: "G1", mode: "BRUSH_FILL", fill: { pattern: "PARALLEL", spacing: 10 } });
            const g2 = esenho.trajectories.ellipse(70, 50, 25, 25, { name: "G2" });
            const fillLines = esenho.trajectories.generateFill(g1.id);
            assert(fillLines.length > 0, "trajectories.generateFill empty");
            const jsPat = esenho.trajectories.evalJsPattern(g1.id, { script: "return [[[40,40],[60,60]]];", autoClip: true });
            assert(!jsPat.error && jsPat.polylines.length > 0, "trajectories.evalJsPattern failed: " + jsPat.error);
            const merged = esenho.trajectories.combine([g1.id, g2.id], "UNION");
            assert(merged && merged.nodes.length >= 3, "trajectories.combine failed");
            assert(esenho.trajectories.apply(merged.id, true), "trajectories.apply failed");
            const r = esenho.trajectories.addRuler("HORIZONTAL", 32);
            assert(esenho.trajectories.rulers().length === 1, "addRuler failed");
            esenho.trajectories.removeRuler(r.id);
            esenho.trajectories.clearRulers();

            // Granular trajectory node editing + undo/redo
            const gn = esenho.trajectories.rectangle(40, 40, 20, 20, { name: "Editable" });
            const origX = gn.nodes[0].x;
            const movedNode = esenho.trajectories.nodeUpdate(gn.id, 0, { x: origX + 10, type: "SMOOTH", outX: origX + 20, outY: 30 });
            assert(Math.abs(movedNode.nodes[0].x - (origX + 10)) < 0.01 && movedNode.nodes[0].type === "SMOOTH", "trajectories.nodeUpdate failed");
            assert(esenho.history.undo(), "undo nodeUpdate failed");
            assert(Math.abs(esenho.trajectories.get(gn.id).nodes[0].x - origX) < 0.01, "undo did not restore node position");
            assert(esenho.history.redo(), "redo nodeUpdate failed");
            const withExtra = esenho.trajectories.nodeInsert(gn.id, 1, { x: 40, y: 20, type: "LINEAR" });
            assert(withExtra.nodes.length === 5, "trajectories.nodeInsert failed");
            const afterRemove = esenho.trajectories.nodeRemove(gn.id, 1);
            assert(afterRemove.nodes.length === 4, "trajectories.nodeRemove failed");
            const opened = esenho.trajectories.setClosed(gn.id, false);
            assert(opened.closed === false, "trajectories.setClosed failed");
            const shifted = esenho.trajectories.move(gn.id, 5, -3);
            assert(Math.abs(shifted.nodes[0].x - (origX + 15)) < 0.01, "trajectories.move failed");
            esenho.trajectories.remove(gn.id);

            // Raw pixels (read/write + exact transparent overwrite + blend)
            esenho.pixels.set(4, 4, "#FFFF0000", { layerId: l2 });
            const pxRed = esenho.pixels.get(4, 4, l2);
            assert(pxRed.a === 255 && pxRed.r === 255 && pxRed.g === 0, "pixels.set/get failed: " + JSON.stringify(pxRed));
            esenho.pixels.writeRect(2, 2, 2, 2, [0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0x00000000], { layerId: l2, blend: false });
            const rectRead = esenho.pixels.readRect(2, 2, 2, 2, l2);
            assert(rectRead.width === 2 && rectRead.height === 2 && rectRead.pixels[3] === 0, "pixels.readRect/writeRect exact replace failed");
            esenho.pixels.set(4, 4, 0x00000000, { layerId: l2, blend: false });
            assert(esenho.pixels.get(4, 4, l2).a === 0, "transparent overwrite failed");

            // Text (host VectorFont)
            assert(esenho.text.fonts().length > 0, "text.fonts empty");
            assert(esenho.text.measure("Oi", { size: 24 }) > 0, "text.measure failed");
            assert(esenho.text.measure("O", { size: 24.75 }) > esenho.text.measure("O", { size: 24 }), "text.measure truncated fractional size");
            assert(esenho.text.outline("A", { size: 24 }).length > 0, "text.outline empty");
            const oContours = esenho.text.outline("O", { size: 64 });
            assert(oContours.length >= 2, "text.outline('O') missing inner contour");
            for (const c of oContours) {
                assert(c.length > 16, "text.outline('O') curves were not flattened: " + c.length);
                let maxEdge = 0;
                for (let i = 0; i < c.length; i++) {
                    const a = c[i];
                    const b = c[(i + 1) % c.length];
                    const d = Math.hypot(b[0] - a[0], b[1] - a[1]);
                    if (d > maxEdge) maxEdge = d;
                }
                assert(maxEdge < 12, "text.outline('O') has unflattened segment: " + maxEdge);
            }
            const tg = esenho.text.addTrajectory({ text: "Hi", size: 24, x: 16, y: 64 });
            assert(tg && tg.nodes.length >= 3, "text.addTrajectory failed");
            assert(tg.applyMode === "SOLID_FILL" && tg.evenOdd === true, "text.addTrajectory must default to SOLID_FILL with evenOdd");
            const og = esenho.text.addTrajectory({ text: "O", size: 64, x: 16, y: 96 });
            assert(og && og.subPaths.length >= 1 && og.evenOdd === true && og.applyMode === "SOLID_FILL", "text.addTrajectory('O') hole lost");

            // Groups
            const grp = esenho.groups.create("GrupoScript");
            esenho.groups.rename(grp.id, "GrupoJS");
            esenho.groups.moveLayer(l2, grp.id);
            esenho.groups.moveTrajectory(merged.id, grp.id);
            esenho.groups.toggleVisible(grp.id);
            assert(esenho.groups.list().length === 1, "groups.list failed");
            esenho.groups.delete(grp.id);

            // Palettes
            const pal = esenho.palettes.create("PaletaJS");
            assert(esenho.palettes.addColor("#FF3344", pal.id), "palettes.addColor failed");
            assert(esenho.palettes.removeColor(0, pal.id), "palettes.removeColor failed");
            assert(esenho.palettes.delete(pal.id), "palettes.delete failed");

            // Presets JSON
            assert(esenho.brush.selectPreset(presets[0].id), "selectPreset failed");
            const exported = esenho.presets.exportJson();
            assert(typeof exported === "string" && exported.includes("name"), "exportPresetJson failed");
            const savedCustom = esenho.presets.saveCustom("ScriptPresetTemp", "Teste", false);
            assert(esenho.presets.deleteCustom(savedCustom.id), "deleteCustom failed");

            // Direct C JS procedural brush
            const jb = esenho.jsBrush.save({
              id: "script_smoke_jb",
              title: "Smoke JB",
              spacing: 0.2,
              code: "({ renderDab(s, x, y, r, p, a, sp, c) { s.fillCircle(x, y, Math.max(1, r * p), c, 0.8); } })"
            });
            const prev = esenho.jsBrush.preview(jb.id);
            assert(prev.ok, "jsBrush.preview failed: " + prev.error);
            assert(esenho.jsBrush.select(jb.id), "jsBrush.select failed");
            assert(esenho.jsBrush.delete(jb.id), "jsBrush.delete failed");

            // I/O (PNG, JPEG, WEBP, SVG, layer export, image import, .esenho project round-trip)
            const svgPath = "${tempDir.absolutePath}/trajectories.svg";
            const svgRes = esenho.io.exportTrajectoriesSvg(svgPath, false);
            assert(svgRes.trajectoryCount >= 2, "exportTrajectoriesSvg missing trajectories: " + svgRes.trajectoryCount);
            const svgObj = esenho.trajectories.toSvg(false);
            assert(svgObj.svg.includes("<svg") && svgObj.svg.includes("fill-rule=\"evenodd\"") && svgObj.svg.includes("</svg>"), "trajectories.toSvg invalid");
            esenho.io.savePng("$pngPath");
            esenho.io.exportImage("$jpgPath", "JPEG", 90);
            esenho.io.exportImage("$webpPath", "WEBP", 90);
            esenho.io.saveLayerPng("$layerPngPath", l2);
            esenho.io.exportLayer("$layerJpgPath", l2, "JPEG", 85);
            let badFmt = false;
            try { esenho.io.exportImage("$pngPath", "BMP"); } catch (e) { badFmt = String(e).includes("não suportado"); }
            assert(badFmt, "unsupported format did not throw");
            const importedLayer = esenho.io.loadImageToLayer("$layerPngPath", true);
            assert(importedLayer >= 3, "loadImageToLayer failed");
            esenho.io.saveProject("$projectPath");
            esenho.canvas.create(64, 64, "#FF000000");
            const loaded = esenho.io.loadProject("$projectPath");
            assert(loaded.width === 128 && loaded.height === 128, "loadProject failed");

            // Batch call
            const batchOut = esenho.batch([
              ["canvas.info", {}],
              { cmd: "history.canUndo", args: {} }
            ]);
            assert(batchOut.length === 2 && batchOut[0].width === 128, "batch failed");

            // Error propagation check
            let sawError = false;
            try { esenho.call("nope.missing", {}); } catch (e) { sawError = String(e).includes("desconhecido"); }
            assert(sawError, "missing command did not throw expected JS error");

            esenho.output({ commands: cmds.length, loadedWidth: loaded.width });
        """.trimIndent()

        val result = app.esenho.scripting.EsenhoScriptEngine.execute(engine, script)
        check(result.ok) { "EsenhoScriptEngine smoke test failed: ${result.error}" }
        val out = org.json.JSONObject(checkNotNull(result.outputJson) { "Missing script output" })
        check(out.getInt("loadedWidth") == 128)
        check(java.io.File(tempDir, "trajectories.svg").length() > 0L) { "exportTrajectoriesSvg wrote empty file" }
        check(java.io.File(pngPath).length() > 0L) { "savePng wrote empty file" }
        check(java.io.File(jpgPath).length() > 0L) { "exportImage JPEG wrote empty file" }
        check(java.io.File(webpPath).length() > 0L) { "exportImage WEBP wrote empty file" }
        check(java.io.File(layerPngPath).length() > 0L) { "saveLayerPng wrote empty file" }
        check(java.io.File(layerJpgPath).length() > 0L) { "exportLayer JPEG wrote empty file" }
        check(java.io.File(projectPath).length() > 0L) { "saveProject wrote empty file" }
        println("Desktop script engine: ${out.getInt("commands")} commands, pixels, node edits, PNG/JPEG/WEBP, trajectories, Skia booleans, VectorFont, JS brushes, I/O and batch OK")
    } finally {
        tempDir.deleteRecursively()
    }
}

private fun wasmPluginSmokeTest(context: Context) {
    val root = java.io.File("bin/wasm-plugins")
    check(EsenhoNativeBridge.nativeWasmHasBackend()) { "Embedded wasm3 backend must be enabled" }
    val manifest = java.io.File(root, "manifest.json")
    if (!manifest.isFile) {
        println("Desktop wasm plugins: skipped (run 'make wasm-plugins' to build .wasm modules)")
        return
    }
    val json = org.json.JSONObject(manifest.readText())
    val brushes = json.getJSONArray("brushes")
    val filters = json.getJSONArray("filters")
    check(brushes.length() == 106) { "Expected 106 WASM brushes, got ${brushes.length()}" }
    check(filters.length() == 97) { "Expected 97 WASM filters, got ${filters.length()}" }

    // 1. Parity check for filters: invert, bloom, watercolor_paper (WASM vs native builtin C)
    val filterIds = listOf("invert", "bloom", "watercolor_paper")
    val eng = EsenhoEngine(context, 96, 96)
    for (fid in filterIds) {
        val wasmFile = java.io.File(root, "filters/$fid.wasm")
        eng.createDocument(96, 96, Color.rgb(30, 60, 120))
        EsenhoNativeBridge.nativeDrawRect(16, 16, 64, 64, 0xFF22CCEE.toInt())
        val nativeFilter = checkNotNull(eng.filterCatalog.firstOrNull { it.id == fid }) { "Missing native filter $fid" }
        val p1 = nativeFilter.params.getOrNull(0)?.defaultVal ?: 0
        val p2 = nativeFilter.params.getOrNull(1)?.defaultVal ?: 0
        check(eng.applyFilter(nativeFilter, p1, p2)) { "Native filter failed: $fid" }
        val nativePx = IntArray(96 * 96)
        eng.getRenderBitmap(1f)!!.getPixels(nativePx, 0, 96, 0, 0, 96, 96)

        eng.createDocument(96, 96, Color.rgb(30, 60, 120))
        EsenhoNativeBridge.nativeDrawRect(16, 16, 64, 64, 0xFF22CCEE.toInt())
        val err = eng.applyWasmFilter(wasmFile.readBytes(), p1, p2)
        check(err == null) { "WASM filter $fid failed: $err" }
        val wasmPx = IntArray(96 * 96)
        eng.getRenderBitmap(1f)!!.getPixels(wasmPx, 0, 96, 0, 0, 96, 96)

        var maxDiff = 0
        for (i in nativePx.indices) {
            val a = nativePx[i]; val b = wasmPx[i]
            val d = maxOf(
                kotlin.math.abs(((a ushr 24) and 255) - ((b ushr 24) and 255)),
                kotlin.math.abs(((a ushr 16) and 255) - ((b ushr 16) and 255)),
                kotlin.math.abs(((a ushr 8) and 255) - ((b ushr 8) and 255)),
                kotlin.math.abs((a and 255) - (b and 255)),
            )
            if (d > maxDiff) maxDiff = d
        }
        check(maxDiff <= 1) { "Filter parity drift for $fid: maxDiff=$maxDiff" }
    }

    // 2. Execute representative WASM brushes (dab, set_context, studio, segment v2 parametric) through EsenhoScriptEngine
    val engine = EsenhoEngine(context, 128, 128)
    val basePath = root.absolutePath.replace("\\", "\\\\")
    val script = """
        const assert = (cond, msg) => { if (!cond) throw new Error(msg || "assert failed"); };
        assert(esenho.wasmBrush.hasBackend() === true, "wasm backend missing");
        const ids = ["aurora_borealis", "ballpoint_pen", "filbert", "parametric"];
        for (const id of ids) {
          esenho.canvas.create(128, 128, "#FFFFFFFF");
          const path = "$basePath/brushes/" + id + ".wasm";
          const def = esenho.wasmBrush.loadFile(path);
          assert(def && def.id === id, "loadFile mismatch for " + id);
          assert(esenho.wasmBrush.select(id), "select failed for " + id);
          const prev = esenho.wasmBrush.preview(id);
          assert(prev.ok && prev.width === 320 && prev.height === 88, "preview failed for " + id + ": " + prev.error);
          esenho.brush.setColor("#FFCC3344");
          esenho.brush.setSize(18);
          esenho.brush.setOpacity(1.0);
          esenho.brush.stroke([[24, 64, 0.8], [64, 60, 0.9], [104, 68, 0.85]]);
          const px = esenho.pixels.readRect(20, 40, 88, 48).pixels;
          const changed = px.some(p => p !== -1);
          assert(changed, "WASM brush did not paint pixels: " + id);
          assert(esenho.wasmBrush.delete(id), "delete failed for " + id);
        }
        esenho.canvas.create(96, 96, "#FFFFFFFF");
        esenho.layers.drawShape({ type: "rect", x: 16, y: 16, width: 64, height: 64, color: "#FF224488" });
        const fInfo = esenho.wasmFilter.inspect("$basePath/filters/invert.wasm");
        assert(fInfo.title === "Invert", "wasmFilter.inspect mismatch: " + JSON.stringify(fInfo));
        assert(esenho.wasmFilter.applyFile("$basePath/filters/invert.wasm", 100, 0), "wasmFilter.applyFile failed");
        const inv = esenho.pixels.get(48, 48);
        assert(inv.r > inv.b, "wasmFilter invert did not flip channels: " + JSON.stringify(inv));
        let badWasm = false;
        try { esenho.wasmFilter.applyFile("/nonexistent/plugin.wasm"); } catch (e) { badWasm = true; }
        assert(badWasm, "missing wasm file did not throw");
        esenho.output({ wasmBrushes: ids.length, ok: true });
    """.trimIndent()
    val res = app.esenho.scripting.EsenhoScriptEngine.execute(engine, script)
    check(res.ok) { "WASM plugin script test failed: ${res.error}" }
    println("Desktop wasm3 plugins: 106/106 brushes & 97/97 filters compiled; filter parity (invert/bloom/watercolor_paper) + dab/context/studio/segment brushes OK")
}

private fun wasmPatternSmokeTest(context: Context) {
    check(EsenhoNativeBridge.nativeWasmHasBackend()) { "Embedded wasm3 backend must be enabled" }
    val clang = System.getenv("WASM_CC") ?: "clang"
    val hasClang = runCatching {
        ProcessBuilder(clang, "--version").redirectErrorStream(true).start().waitFor() == 0
    }.getOrDefault(false)
    if (!hasClang) {
        println("Desktop wasm pattern: skipped (clang not available)")
        return
    }
    val tmpDir = java.nio.file.Files.createTempDirectory("esenho-wasm-pat-").toFile()
    try {
        val includeDir = sequenceOf(
            java.io.File("src/include"),
            java.io.File("../src/include"),
        ).first { java.io.File(it, "quadro_pattern_plugin.h").isFile }.absolutePath
        fun compile(name: String, code: String): java.io.File {
            val src = java.io.File(tmpDir, "$name.c").apply { writeText(code) }
            val out = java.io.File(tmpDir, "$name.wasm")
            val proc = ProcessBuilder(
                clang, "--target=wasm32", "-O2", "-ffreestanding", "-nostdlib", "-mno-simd128",
                "-I$includeDir",
                "-Wl,--no-entry", "-Wl,--gc-sections",
                "-Wl,--export-if-defined=w_pattern_get_info",
                "-Wl,--export-if-defined=w_pattern_generate",
                "-Wl,--export-if-defined=w_wasm_heap_base",
                src.absolutePath, "-o", out.absolutePath,
            ).redirectErrorStream(true).start()
            val log = proc.inputStream.bufferedReader().readText()
            check(proc.waitFor() == 0) { "clang failed for $name.c:\n$log" }
            return out
        }

        val goodWasm = compile(
            "diag_hatch",
            """
            #include "quadro_pattern_plugin.h"
            extern unsigned char __heap_base;
            __attribute__((export_name("w_wasm_heap_base")))
            uint32_t w_wasm_heap_base(void) {
                return ((uint32_t)(uintptr_t)&__heap_base + 15u) & ~15u;
            }
            __attribute__((export_name("w_pattern_get_info")))
            const char *w_pattern_get_info(void) {
                return "{\"id\":\"diag_hatch\",\"title\":\"Hachura WASM\"}";
            }
            __attribute__((export_name("w_pattern_generate")))
            int32_t w_pattern_generate(
                const w_pattern_input_t *in,
                float *out_pts, int32_t max_points,
                int32_t *out_counts, int32_t max_polys
            ) {
                float step = in->spacing < 4.0f ? 4.0f : in->spacing;
                float offset = (float)(in->seed % 5u);
                int32_t polys = 0, used = 0;
                for (float y = in->top + offset; y <= in->bottom && polys < max_polys && used + 2 <= max_points; y += step) {
                    out_pts[used * 3 + 0] = in->left - 12.0f;
                    out_pts[used * 3 + 1] = y;
                    out_pts[used * 3 + 2] = 0.0f;
                    out_pts[(used + 1) * 3 + 0] = in->right + 12.0f;
                    out_pts[(used + 1) * 3 + 1] = y;
                    out_pts[(used + 1) * 3 + 2] = 2.0f;
                    out_counts[polys++] = 2;
                    used += 2;
                }
                if (polys < max_polys && used + 1 <= max_points) {
                    float nanv = __builtin_nanf("");
                    out_pts[used * 3 + 0] = nanv;
                    out_pts[used * 3 + 1] = in->cy;
                    out_pts[used * 3 + 2] = 0.5f;
                    out_counts[polys++] = 1;
                }
                return polys;
            }
            """.trimIndent(),
        )
        val badSigWasm = compile(
            "bad_sig",
            """
            __attribute__((export_name("w_pattern_generate")))
            int w_pattern_generate(int x) { return x; }
            """.trimIndent(),
        )
        val errCodeWasm = compile(
            "err_code",
            """
            #include "quadro_pattern_plugin.h"
            __attribute__((export_name("w_pattern_generate")))
            int32_t w_pattern_generate(
                const w_pattern_input_t *in,
                float *out_pts, int32_t max_points,
                int32_t *out_counts, int32_t max_polys
            ) {
                (void)in; (void)out_pts; (void)max_points; (void)out_counts; (void)max_polys;
                return -7;
            }
            """.trimIndent(),
        )
        val overflowHeapWasm = compile(
            "overflow_heap",
            """
            #include "quadro_pattern_plugin.h"
            __attribute__((export_name("w_wasm_heap_base")))
            uint32_t w_wasm_heap_base(void) { return 0xFFFFFFF0u; }
            __attribute__((export_name("w_pattern_generate")))
            int32_t w_pattern_generate(
                const w_pattern_input_t *in,
                float *out_pts, int32_t max_points,
                int32_t *out_counts, int32_t max_polys
            ) {
                (void)in; (void)out_pts; (void)max_points; (void)out_counts; (void)max_polys;
                return 0;
            }
            """.trimIndent(),
        )

        val engine = EsenhoEngine(context, 160, 120)
        engine.createDocument(160, 120, Color.TRANSPARENT)
        val goodPath = goodWasm.absolutePath.replace("\\", "\\\\")
        val badSigPath = badSigWasm.absolutePath.replace("\\", "\\\\")
        val errPath = errCodeWasm.absolutePath.replace("\\", "\\\\")
        val overflowPath = overflowHeapWasm.absolutePath.replace("\\", "\\\\")

        val script = """
            const assert = (cond, msg) => { if (!cond) throw new Error(msg || "assert failed"); };
            const info = esenho.wasmPattern.inspect("$goodPath");
            assert(info.id === "diag_hatch" && info.title === "Hachura WASM", "inspect mismatch: " + JSON.stringify(info));

            const g = esenho.trajectories.rectangle(80, 60, 80, 60, { name: "PatTrajectory", mode: "BRUSH_FILL" });
            const evalRes = esenho.trajectories.evalWasmPattern(g.id, { path: "$goodPath", autoClip: true });
            assert(!evalRes.error && evalRes.polylines.length > 0, "evalWasmPattern failed: " + evalRes.error);
            for (const poly of evalRes.polylines) {
              for (const pt of poly) {
                assert(pt[0] >= 39.5 && pt[0] <= 120.5, "autoClip failed: " + JSON.stringify(pt));
                assert(pt[2] >= 0.05 && pt[2] <= 1.0, "pressure clamp failed: " + JSON.stringify(pt));
              }
            }

            const updated = esenho.wasmPattern.applyToTrajectory(g.id, "$goodPath", { spacing: 10, seed: 77, autoClip: true });
            assert(updated.fillConfig.pattern === "CUSTOM_WASM", "pattern not set");
            assert(updated.fillConfig.customWasmName === "Hachura WASM", "name not set");
            assert(updated.fillConfig.spacing === 10 && updated.fillConfig.seed === 77, "fill params not set");

            const lines = esenho.trajectories.generateFill(g.id);
            assert(lines.length === evalRes.polylines.length || lines.length > 0, "generateFill empty");
            esenho.brush.setColor("#FF112233");
            esenho.brush.setSize(4);
            assert(esenho.trajectories.apply(g.id, true), "trajectories.apply CUSTOM_WASM failed");
            const px = esenho.pixels.readRect(40, 30, 80, 60).pixels;
            assert(px.some(p => (p >>> 24) > 0), "CUSTOM_WASM apply did not paint pixels");

            const b64Err = esenho.trajectories.evalWasmPattern(g.id, { wasmBase64: "!!!bad!!!" });
            assert(!!b64Err.error, "invalid base64 should return error");
            const errCodeRes = esenho.trajectories.evalWasmPattern(g.id, { path: "$errPath" });
            assert(errCodeRes.error && errCodeRes.error.includes("-7"), "negative return should fail: " + JSON.stringify(errCodeRes));
            const ovRes = esenho.trajectories.evalWasmPattern(g.id, { path: "$overflowPath" });
            assert(!!ovRes.error, "overflow heap_base should fail");

            let badSigThrew = false;
            try { esenho.wasmPattern.inspect("$badSigPath"); } catch (e) { badSigThrew = true; }
            assert(badSigThrew, "bad signature should throw");

            let missingThrew = false;
            try { esenho.wasmPattern.applyToTrajectory(g.id, "/nonexistent/pattern.wasm"); } catch (e) { missingThrew = true; }
            assert(missingThrew, "missing wasm file should throw");

            esenho.output({ ok: true, lines: lines.length });
        """.trimIndent()
        val res = app.esenho.scripting.EsenhoScriptEngine.execute(engine, script)
        check(res.ok) { "WASM pattern script test failed: ${res.error}" }

        // Verify .esenho project round-trip preserves embedded WASM pattern bytes and output.
        val gBefore = engine.vectorTrajectories.first { it.name == "PatTrajectory" }
        val linesBefore = gBefore.previewFillLines()
        val saved = ByteArrayOutputStream().also { EsenhoProjectIO.save(engine, it) }
        EsenhoProjectIO.load(engine, saved.toByteArray().inputStream())
        val gAfter = engine.vectorTrajectories.first { it.name == "PatTrajectory" }
        check(gAfter.fillConfig.pattern == BrushFillPattern.CUSTOM_WASM)
        check(gAfter.fillConfig.customWasmBase64 == gBefore.fillConfig.customWasmBase64)
        check(gAfter.previewFillLines() == linesBefore)
        println("Desktop wasm3 pattern: inspect, eval, autoClip, sanitize, apply, error guards and .esenho round-trip OK")
    } finally {
        tmpDir.deleteRecursively()
    }
}
