package app.esenho.desktop

import app.esenho.desktop.graphics.*
import app.esenho.nativeengine.*
import java.io.ByteArrayOutputStream
import kotlin.math.abs

internal fun strokeWidthTest(engine: EsenhoEngine) {
    engine.createDocument(320, 240, Color.TRANSPARENT)
    engine.selectPreset(BrushPresetModel.fromJson(org.json.JSONObject().put("id", "width-test").put("name", "Espessura")), false)
    engine.brushSize = 28f
    engine.brushOpacity = .6f
    engine.setPresetParam(39, 0)
    engine.setPresetParam(40, 1)
    engine.currentColor = 0xff19568b.toInt()
    engine.strokeSnapConfig.snapEnabled = false
    val ctrl = engine.strokeController
    ctrl.tool = StrokeTool.REFINE
    val settings = StrokeRefineSettings(mode = StrokeRefineMode.THICKEN, radius = 32f, strength = 1f)
    ctrl.refineSettings = settings
    val source = StrokeSamples(listOf(StrokeSample(60f, 120f, .5f, 0),
        StrokeSample(160f, 120f, .7f, 25), StrokeSample(260f, 120f, .5f, 50)))
    val sourceStroke = StrokeSource(source, StrokeSourceSettings(dynamics = StrokeInputDynamics(profile = StrokeWidthCurve.UNIFORM)))
    fun line() = EditableStroke(closed = false, appearance = StrokeAppearance.capture(engine), stroke = sourceStroke,
        nodes = mutableListOf(StrokeNode(60f, 120f, .5f), StrokeNode(260f, 120f, .5f)))
    fun select(stroke: EditableStroke) {
        ctrl.onCancel()
        engine.editableStrokeObjects.clear()
        engine.editableStrokeObjects.add(stroke)
        engine.syncStrokeObjects()
        engine.selectStroke(stroke.id)
    }
    fun gesture(x: Float = 160f, y: Float = 120f, pressure: Float = 1f) {
        ctrl.onDown(x, y, pressure, 1f)
        ctrl.onUp(x, y, pressure)
    }
    fun pixels(preview: Boolean = false): IntArray {
        val targets = engine.editableStrokeObjects.filter { it.visible && it.appearance != null && engine.isStrokeGroupVisible(it.id) }.map { stored ->
            if (preview) ctrl.displayStroke(stored) else stored
        }
        return strokeTestPreviewPixels(engine, targets)
    }
    fun thickness(pixels: IntArray, x: Int) = (0 until 240).count { pixels[it * 320 + x] ushr 24 > 8 }
    fun close(a: Float, b: Float, message: String = "Width mismatch: $a != $b") = check(abs(a - b) < .0001f) { message }
    val stroke = line()
    select(stroke)
    val neighbor = line().apply { nodes.forEach { it.move(0f, 12f) } }
    engine.editableStrokeObjects.add(neighbor)
    neighbor.visible = false
    val adjacent = neighbor.toJson().toString()
    val nodes = stroke.nodes.map { it.copy() }
    val raw = stroke.sampleContours(rawPressure = true)
    val sampled = stroke.sampleContours()
    val before = stroke.toJson().toString()
    val original = pixels()
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    ctrl.onDown(160f, 120f, 1f, 1f)
    val preview = ctrl.displayStroke(stroke)
    check(preview !== stroke && preview.nodes == nodes && preview.stroke === sourceStroke)
    close(preview.widthProfile!!.at(.5f), 2f)
    close(preview.widthProfile!!.at(.1f), 1f)
    check(pixels().contentEquals(original) && stroke.toJson().toString() == before)
    check(EsenhoNativeBridge.nativePeekUndoToken() == token)
    repeat(20) { ctrl.onMove(160f, 120f, 1f) }
    close(ctrl.displayStroke(stroke).widthProfile!!.at(.5f), 2f)
    ctrl.onCancel()
    check(ctrl.displayStroke(stroke) === stroke && stroke.widthProfile == null && pixels().contentEquals(original))
    check(pixels(true).contentEquals(original)) { "Cancellation did not restore the width appearance" }
    gesture()
    val live = pixels()
    check(pixels(true).contentEquals(live)) { "Release did not restore the width appearance" }
    check(thickness(live, 160) > thickness(original, 160) + 6) { "Width didn't change rendered pixels" }
    check((0 until 240).filter { it < 70 || it > 170 }.all { live[it * 320 + 90] == original[it * 320 + 90] }) {
        "Width affected distant pixels"
    }
    check(stroke.nodes == nodes && stroke.stroke === sourceStroke && stroke.sampleContours(rawPressure = true) == raw && stroke.sampleContours() == sampled)
    check(stroke.appearance === preview.appearance)
    check(neighbor.toJson().toString() == adjacent) { "Width edited neighboring stroke" }
    val after = stroke.toJson().toString()
    check(engine.undo() && engine.editableStrokeObjects.first().toJson().toString() == before)
    check(EsenhoNativeBridge.nativePeekUndoToken() == token) { "Width gesture created multiple undo actions" }
    check(engine.redo() && engine.editableStrokeObjects.first().toJson().toString() == after)
    val persisted = ByteArrayOutputStream().also { EsenhoProjectIO.save(engine, it) }
    EsenhoProjectIO.load(engine, persisted.toByteArray().inputStream())
    check(engine.editableStrokeObjects.first().toJson().toString() == after && pixels().contentEquals(live))
    val loaded = engine.editableStrokeObjects.first()
    close(loaded.widthProfile!!.at(.5f), 2f)
    ctrl.refineSettings = settings.copy(mode = StrokeRefineMode.THIN)
    gesture()
    close(loaded.widthProfile?.at(.5f) ?: 1f, 1f)
    check(loaded.nodes == nodes && loaded.stroke!!.original!!.points == source.points)
    gesture()
    close(loaded.widthProfile!!.at(.5f), .5f)
    check(thickness(pixels(), 160) < thickness(original, 160))
    val thinProfile = loaded.widthProfile!!
    val widthOnly = ctrl.beginAdjustment()!!
    widthOnly.update(widthOnly.initial.copy(dynamics = widthOnly.initial.dynamics.copy(profile = StrokeWidthCurve.TIPS)))
    check(widthOnly.preview.widthProfile === thinProfile)
    ctrl.finishAdjustment(false)
    for (mode in listOf(StrokeRefineMode.THICKEN, StrokeRefineMode.THIN)) {
        val test = line()
        select(test)
        ctrl.refineSettings = settings.copy(mode = mode)
        repeat(10) { gesture() }
        close(test.widthProfile!!.at(.5f), if (mode == StrokeRefineMode.THICKEN) 4f else .1f)
    }
    select(line())
    ctrl.refineSettings = settings.copy(pressureInfluence = 1f)
    gesture(pressure = 0f)
    check(engine.editableStrokeObjects.single().widthProfile == null)
    gesture(pressure = .5f)
    close(engine.editableStrokeObjects.single().widthProfile!!.at(.5f), kotlin.math.sqrt(2f))
    select(line())
    ctrl.refineSettings = settings.copy(strength = 0f)
    gesture()
    check(engine.editableStrokeObjects.single().widthProfile == null)
    ctrl.refineSettings = settings
    gesture(y = 200f)
    check(engine.editableStrokeObjects.single().widthProfile == null)

    // Width editing allows sparse paths, endpoints and the seam of a closed contour.
    val closed = EditableStroke(closed = true, nodes = mutableListOf(
        StrokeNode(80f, 80f), StrokeNode(240f, 80f), StrokeNode(160f, 180f)))
    val closedNodes = closed.nodes.map { it.copy() }
    select(closed)
    gesture(80f, 80f)
    close(closed.widthProfile!!.at(0f), 2f)
    close(closed.widthProfile!!.at(1f), 2f)
    check(closed.closed && closed.nodes == closedNodes)
    for (blocked in 0..4) {
        val test = line()
        select(test)
        when (blocked) {
            0 -> test.locked = true
            1 -> test.visible = false
            2 -> test.applyMode = StrokeOperation.SOLID_FILL
            3 -> engine.selectStroke(null)
            4 -> { engine.editableStrokeObjects.add(neighbor); engine.selectStroke(neighbor.id, additive = true) }
        }
        gesture()
        check(test.widthProfile == null)
    }
    val cancelled = line()
    select(cancelled)
    ctrl.onDown(160f, 120f, 1f, 1f)
    ctrl.tool = StrokeTool.NODES
    ctrl.onUp(160f, 120f)
    check(cancelled.widthProfile == null)
    ctrl.tool = StrokeTool.REFINE

    // The same pass under zoom and with dense/sparse input must produce the same width.
    for (zoom in listOf(.5f, 4f)) for (dense in listOf(false, true)) {
        val test = line().apply { this.nodes.forEach { n -> n.x /= zoom; n.y /= zoom; n.clearHandles() } }
        select(test)
        ctrl.onDown(120f / zoom, 120f / zoom, 1f, zoom)
        if (dense) for (x in 121..200) ctrl.onMove(x / zoom, 120f / zoom, 1f)
        ctrl.onUp(200f / zoom, 120f / zoom, 1f)
        val profile = checkNotNull(test.widthProfile) {
            "No width profile: zoom=$zoom dense=$dense tool=${ctrl.tool} settings=${ctrl.refineSettings} nodes=${test.nodes} selected=${engine.selectedStrokeId}"
        }
        close(profile.at(.5f), 2f)
        close(test.widthProfile!!.at(0f), 1f)
    }

    // Direction changes keep local thickness at the same position on the canvas.
    val narrow = line()
    select(narrow)
    ctrl.refineSettings = settings.copy(radius = 8f)
    ctrl.onDown(161.13f, 120f, 1f, 40f)
    ctrl.onUp(161.13f, 120f, 1f)
    val painted = narrow.samplePaintContours().single()
    check(painted.size > narrow.sampleContours().single().size)
    val paintLength = painted.zipWithNext().sumOf { (a, b) -> kotlin.math.hypot(b.x - a.x, b.y - a.y).toDouble() }
    var at = 0.0
    var maximum = 1f
    painted.forEachIndexed { i, point ->
        if (i > 0) at += kotlin.math.hypot(point.x - painted[i - 1].x, point.y - painted[i - 1].y)
        maximum = maxOf(maximum, narrow.widthProfile!!.at((at / paintLength).toFloat()))
    }
    check(maximum > 1.95f) { "Narrow correction fell between render samples" }
    ctrl.refineSettings = settings
    val directional = line()
    select(directional)
    gesture(100f, 120f)
    val forward = pixels()
    directional.appearance = directional.appearance!!.copy(reversed = true)
    directional.invalidateGeometry(edited = false)
    val reversed = pixels()
    check(abs(thickness(forward, 100) - thickness(reversed, 100)) <= 2)
    check(thickness(reversed, 100) > thickness(reversed, 220) + 4)

    // Extending either endpoint keeps width on the old part and returns to natural width at the new end.
    for (prepend in listOf(false, true)) {
        val test = line()
        select(test)
        gesture()
        ctrl.tool = StrokeTool.DRAW
        ctrl.drawSettings = StrokeSourceSettings(stabilization = 0f)
        ctrl.continueStroke = true
        val x = if (prepend) 60f else 260f
        val to = if (prepend) 20f else 300f
        ctrl.onDown(x, 120f, .5f, 1f)
        ctrl.onUp(to, 120f, .5f)
        close(test.widthProfile!!.at((if (prepend) 140f else 100f) / 240f), 2f)
        close(test.widthProfile!!.at(if (prepend) 0f else 1f), 1f)
        ctrl.tool = StrokeTool.REFINE
    }

    fun checkRaster(stroke: EditableStroke) {
        select(stroke)
        val expected = strokeTestPreviewPixels(engine, listOf(stroke))
        check(engine.recordedStrokes().single().objectId == stroke.id)
        val bitmap = Bitmap(320, 240)
        check(EsenhoNativeBridge.nativeLayerGetBitmap(engine.activeLayerIndex, bitmap))
        val actual = IntArray(320 * 240).also { bitmap.getPixels(it, 0, 320, 0, 0, 320, 240) }
        check(actual.contentEquals(expected)) { "Width differs between direct apply and engine apply" }
        check(engine.editableStrokeObjects.single().id == stroke.id)
        bitmap.recycle()
    }
    val applied = line()
    select(applied)
    gesture()
    checkRaster(applied)
    checkRaster(EditableStroke.fromJson(applied.toJson()).apply { appearance = StrokeAppearance.capture(engine) })
    check(engine.getPresetParam(39) == 0 && engine.brushSize == 28f)
    val old = line().toJson().apply { remove("widthProfile") }
    check(EditableStroke.fromJson(old).widthProfile == null)
    val invalid = line().toJson().put("widthProfile", org.json.JSONArray("[[0,1],[0.5,-2],[1,1]]"))
    check(runCatching { EditableStroke.fromJson(invalid) }.isFailure) {
        "Invalid width metadata must be rejected rather than silently discarding the profile"
    }
    ctrl.tool = StrokeTool.NONE
    println("Desktop stroke width: sparse paths, independent pressure, pixels, history, project, continuation and raster application passed")
}
