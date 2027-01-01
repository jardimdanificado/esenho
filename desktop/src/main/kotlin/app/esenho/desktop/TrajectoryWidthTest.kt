package app.esenho.desktop

import app.esenho.desktop.graphics.*
import app.esenho.nativeengine.*
import java.io.ByteArrayOutputStream
import kotlin.math.abs

internal fun trajectoryWidthTest(engine: EsenhoEngine) {
    engine.createDocument(320, 240, Color.TRANSPARENT)
    engine.selectPreset(BrushPresetModel.fromJson(org.json.JSONObject().put("id", "width-test").put("name", "Espessura")), false)
    engine.brushSize = 28f
    engine.brushOpacity = .6f
    engine.setPresetParam(39, 0)
    engine.setPresetParam(40, 1)
    engine.currentColor = 0xff19568b.toInt()
    engine.trajectorySnapConfig.snapEnabled = false
    val ctrl = engine.vectorTrajectoryController
    ctrl.tool = VectorTrajectoryTool.REFINE
    val settings = TrajectoryRefineSettings(mode = TrajectoryRefineMode.THICKEN, radius = 32f, strength = 1f)
    ctrl.refineSettings = settings
    val source = TrajectorySamples(listOf(TrajectorySample(60f, 120f, .5f, 0),
        TrajectorySample(160f, 120f, .7f, 25), TrajectorySample(260f, 120f, .5f, 50)))
    val stroke = TrajectoryStroke(source, TrajectoryStrokeSettings(dynamics = TrajectoryDynamics(profile = TrajectoryProfile.UNIFORM)))
    fun line() = VectorTrajectoryObject(closed = false, appearance = TrajectoryAppearance.capture(engine), stroke = stroke,
        nodes = mutableListOf(VectorTrajectoryNode(60f, 120f, .5f), VectorTrajectoryNode(260f, 120f, .5f)))
    fun select(trajectory: VectorTrajectoryObject) {
        ctrl.onCancel()
        engine.vectorTrajectories.clear()
        engine.vectorTrajectories.add(trajectory)
        engine.syncTrajectoryObjects()
        engine.selectVectorTrajectory(trajectory.id)
    }
    fun gesture(x: Float = 160f, y: Float = 120f, pressure: Float = 1f) {
        ctrl.onDown(x, y, pressure, 1f)
        ctrl.onUp(x, y, pressure)
    }
    fun pixels(preview: Boolean = false): IntArray {
        val targets = engine.vectorTrajectories.filter { it.visible && it.appearance != null && engine.isVectorTrajectoryGroupVisible(it.id) }.map { stored ->
            if (preview) ctrl.displayTrajectory(stored) else stored
        }
        return trajectoryTestPreviewPixels(engine, targets)
    }
    fun thickness(pixels: IntArray, x: Int) = (0 until 240).count { pixels[it * 320 + x] ushr 24 > 8 }
    fun close(a: Float, b: Float, message: String = "Width mismatch: $a != $b") = check(abs(a - b) < .0001f) { message }
    val trajectory = line()
    select(trajectory)
    val neighbor = line().apply { nodes.forEach { it.move(0f, 12f) } }
    engine.vectorTrajectories.add(neighbor)
    neighbor.appearance = null
    val adjacent = neighbor.toJson().toString()
    val nodes = trajectory.nodes.map { it.copy() }
    val raw = trajectory.sampleContours(rawPressure = true)
    val sampled = trajectory.sampleContours()
    val before = trajectory.toJson().toString()
    val original = pixels()
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    ctrl.onDown(160f, 120f, 1f, 1f)
    val preview = ctrl.displayTrajectory(trajectory)
    check(preview !== trajectory && preview.nodes == nodes && preview.stroke === stroke)
    close(preview.widthProfile!!.at(.5f), 2f)
    close(preview.widthProfile!!.at(.1f), 1f)
    check(pixels().contentEquals(original) && trajectory.toJson().toString() == before)
    check(EsenhoNativeBridge.nativePeekUndoToken() == token)
    repeat(20) { ctrl.onMove(160f, 120f, 1f) }
    close(ctrl.displayTrajectory(trajectory).widthProfile!!.at(.5f), 2f)
    ctrl.onCancel()
    check(ctrl.displayTrajectory(trajectory) === trajectory && trajectory.widthProfile == null && pixels().contentEquals(original))
    check(pixels(true).contentEquals(original)) { "Cancellation did not restore the width appearance" }
    gesture()
    val live = pixels()
    check(pixels(true).contentEquals(live)) { "Release did not restore the width appearance" }
    check(thickness(live, 160) > thickness(original, 160) + 6) { "Width didn't change rendered pixels" }
    check((0 until 240).filter { it < 70 || it > 170 }.all { live[it * 320 + 90] == original[it * 320 + 90] }) {
        "Width affected distant pixels"
    }
    check(trajectory.nodes == nodes && trajectory.stroke === stroke && trajectory.sampleContours(rawPressure = true) == raw && trajectory.sampleContours() == sampled)
    check(trajectory.appearance === preview.appearance)
    check(neighbor.toJson().toString() == adjacent) { "Width edited neighboring trajectory" }
    val after = trajectory.toJson().toString()
    check(engine.undo() && engine.vectorTrajectories.first().toJson().toString() == before)
    check(EsenhoNativeBridge.nativePeekUndoToken() == token) { "Width gesture created multiple undo actions" }
    check(engine.redo() && engine.vectorTrajectories.first().toJson().toString() == after)
    val persisted = ByteArrayOutputStream().also { EsenhoProjectIO.save(engine, it) }
    EsenhoProjectIO.load(engine, persisted.toByteArray().inputStream())
    check(engine.vectorTrajectories.first().toJson().toString() == after && pixels().contentEquals(live))
    val loaded = engine.vectorTrajectories.first()
    close(loaded.widthProfile!!.at(.5f), 2f)
    ctrl.refineSettings = settings.copy(mode = TrajectoryRefineMode.THIN)
    gesture()
    close(loaded.widthProfile?.at(.5f) ?: 1f, 1f)
    check(loaded.nodes == nodes && loaded.stroke!!.original!!.points == source.points)
    gesture()
    close(loaded.widthProfile!!.at(.5f), .5f)
    check(thickness(pixels(), 160) < thickness(original, 160))
    val thinProfile = loaded.widthProfile!!
    val widthOnly = ctrl.beginAdjustment()!!
    widthOnly.update(widthOnly.initial.copy(dynamics = widthOnly.initial.dynamics.copy(profile = TrajectoryProfile.TIPS)))
    check(widthOnly.preview.widthProfile === thinProfile)
    ctrl.finishAdjustment(false)
    for (mode in listOf(TrajectoryRefineMode.THICKEN, TrajectoryRefineMode.THIN)) {
        val test = line()
        select(test)
        ctrl.refineSettings = settings.copy(mode = mode)
        repeat(10) { gesture() }
        close(test.widthProfile!!.at(.5f), if (mode == TrajectoryRefineMode.THICKEN) 4f else .1f)
    }
    select(line())
    ctrl.refineSettings = settings.copy(pressureInfluence = 1f)
    gesture(pressure = 0f)
    check(engine.vectorTrajectories.single().widthProfile == null)
    gesture(pressure = .5f)
    close(engine.vectorTrajectories.single().widthProfile!!.at(.5f), kotlin.math.sqrt(2f))
    select(line())
    ctrl.refineSettings = settings.copy(strength = 0f)
    gesture()
    check(engine.vectorTrajectories.single().widthProfile == null)
    ctrl.refineSettings = settings
    gesture(y = 200f)
    check(engine.vectorTrajectories.single().widthProfile == null)

    // Width editing allows sparse paths, endpoints and the seam of a closed contour.
    val closed = VectorTrajectoryObject(closed = true, nodes = mutableListOf(
        VectorTrajectoryNode(80f, 80f), VectorTrajectoryNode(240f, 80f), VectorTrajectoryNode(160f, 180f)))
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
            2 -> test.applyMode = VectorTrajectoryApplyMode.SOLID_FILL
            3 -> engine.selectVectorTrajectory(null)
            4 -> { engine.vectorTrajectories.add(neighbor); engine.selectVectorTrajectory(neighbor.id, additive = true) }
        }
        gesture()
        check(test.widthProfile == null)
    }
    val cancelled = line()
    select(cancelled)
    ctrl.onDown(160f, 120f, 1f, 1f)
    ctrl.tool = VectorTrajectoryTool.NODES
    ctrl.onUp(160f, 120f)
    check(cancelled.widthProfile == null)
    ctrl.tool = VectorTrajectoryTool.REFINE

    // The same pass under zoom and with dense/sparse input must produce the same width.
    for (zoom in listOf(.5f, 4f)) for (dense in listOf(false, true)) {
        val test = line().apply { this.nodes.forEach { n -> n.x /= zoom; n.y /= zoom; n.clearHandles() } }
        select(test)
        ctrl.onDown(120f / zoom, 120f / zoom, 1f, zoom)
        if (dense) for (x in 121..200) ctrl.onMove(x / zoom, 120f / zoom, 1f)
        ctrl.onUp(200f / zoom, 120f / zoom, 1f)
        val profile = checkNotNull(test.widthProfile) {
            "No width profile: zoom=$zoom dense=$dense tool=${ctrl.tool} settings=${ctrl.refineSettings} nodes=${test.nodes} selected=${engine.selectedVectorTrajectoryId}"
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
        ctrl.tool = VectorTrajectoryTool.DRAW
        ctrl.drawSettings = TrajectoryStrokeSettings(stabilization = 0f)
        ctrl.continueStroke = true
        val x = if (prepend) 60f else 260f
        val to = if (prepend) 20f else 300f
        ctrl.onDown(x, 120f, .5f, 1f)
        ctrl.onUp(to, 120f, .5f)
        close(test.widthProfile!!.at((if (prepend) 140f else 100f) / 240f), 2f)
        close(test.widthProfile!!.at(if (prepend) 0f else 1f), 1f)
        ctrl.tool = VectorTrajectoryTool.REFINE
    }

    fun checkRaster(trajectory: VectorTrajectoryObject) {
        select(trajectory)
        val expected = trajectoryTestPreviewPixels(engine, listOf(trajectory))
        check(engine.applyVectorTrajectory(trajectory.id))
        val bitmap = Bitmap(320, 240)
        check(EsenhoNativeBridge.nativeLayerGetBitmap(engine.activeLayerIndex, bitmap))
        val actual = IntArray(320 * 240).also { bitmap.getPixels(it, 0, 320, 0, 0, 320, 240) }
        check(actual.contentEquals(expected)) { "Width differs between direct apply and engine apply" }
        check(engine.undo())
        bitmap.recycle()
    }
    val applied = line()
    select(applied)
    gesture()
    checkRaster(applied)
    checkRaster(VectorTrajectoryObject.fromJson(applied.toJson()).apply { appearance = TrajectoryAppearance.capture(engine) })
    check(engine.getPresetParam(39) == 0 && engine.brushSize == 28f)
    val old = line().toJson().apply { remove("widthProfile") }
    check(VectorTrajectoryObject.fromJson(old).widthProfile == null)
    val invalid = line().toJson().put("widthProfile", org.json.JSONArray("[[0,1],[0.5,-2],[1,1]]"))
    check(runCatching { VectorTrajectoryObject.fromJson(invalid) }.isFailure) {
        "Invalid width metadata must be rejected rather than silently discarding the profile"
    }
    ctrl.tool = VectorTrajectoryTool.NONE
    println("Desktop trajectory width: sparse paths, independent pressure, pixels, history, project, continuation and raster application passed")
}
