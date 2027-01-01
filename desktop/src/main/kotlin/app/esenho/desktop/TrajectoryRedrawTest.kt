package app.esenho.desktop

import app.esenho.desktop.graphics.*
import app.esenho.nativeengine.*
import java.io.ByteArrayOutputStream
import kotlin.math.*

internal fun trajectoryRedrawTest(engine: EsenhoEngine) {
    engine.createDocument(320, 240, Color.TRANSPARENT)
    engine.selectPreset(BrushPresetModel.fromJson(org.json.JSONObject().put("id", "redraw-test").put("name", "Redesenhar")), false)
    engine.brushSize = 12f
    engine.currentColor = 0xff19568b.toInt()
    val ctrl = engine.vectorTrajectoryController
    val settings = TrajectoryRefineSettings(mode = TrajectoryRefineMode.REDRAW, radius = 8f)
    ctrl.tool = VectorTrajectoryTool.REFINE
    ctrl.refineSettings = settings
    ctrl.drawSettings = TrajectoryStrokeSettings()
    val source = TrajectorySamples(listOf(TrajectorySample(40f, 120f, .2f, 0), TrajectorySample(100f, 120f, .8f, 25),
        TrajectorySample(160f, 120f, .3f, 50), TrajectorySample(220f, 120f, .7f, 75), TrajectorySample(280f, 120f, .4f, 100)))
    val width = TrajectoryWidthProfile.fromJson(org.json.JSONArray("[[0,1],[0.15,1.8],[0.5,1],[0.85,0.5],[1,1]]"))
    fun line() = VectorTrajectoryObject(closed = false, appearance = TrajectoryAppearance.capture(engine),
        stroke = TrajectoryStroke(source, TrajectoryStrokeSettings()), widthProfile = width,
        nodes = mutableListOf(VectorTrajectoryNode(40f, 120f, .2f), VectorTrajectoryNode(280f, 120f, .4f)))
    fun select(g: VectorTrajectoryObject) {
        ctrl.onCancel()
        engine.vectorTrajectories.clear(); engine.vectorTrajectories.add(g)
        engine.syncTrajectoryObjects()
        engine.selectVectorTrajectory(g.id)
    }
    fun gesture(reverse: Boolean = false, scale: Float = 1f, dense: Boolean = true) {
        val path = listOf(100f to 120f, 160f to 70f, 220f to 120f).let { if (reverse) it.reversed() else it }
        ctrl.onDown(path.first().first / scale, path.first().second / scale, .1f, scale)
        for (i in 1..path.lastIndex) {
            val a = path[i - 1]; val b = path[i]
            val count = if (dense) 30 else 1
            for (s in 1..count) {
                val t = s.toFloat() / count
                ctrl.onMove((a.first + (b.first - a.first) * t) / scale,
                    (a.second + (b.second - a.second) * t) / scale, .1f)
                ctrl.displayTrajectory(engine.vectorTrajectories.first())
            }
        }
        ctrl.onUp(path.last().first / scale, path.last().second / scale, .1f)
    }
    fun pixels(preview: Boolean = false): IntArray {
        val targets = engine.vectorTrajectories.filter { it.visible && engine.isVectorTrajectoryGroupVisible(it.id) }.map { stored ->
            if (preview) ctrl.displayTrajectory(stored) else stored
        }
        return trajectoryTestPreviewPixels(engine, targets)
    }
    fun close(a: Float, b: Float, tolerance: Float = .01f) = check(abs(a - b) < tolerance) { "$a != $b" }
    fun valuesAt(g: VectorTrajectoryObject, x: Float): Pair<Float, Float> {
        val line = g.sampleContours(rawPressure = true).single()
        val lengths = FloatArray(line.size)
        for (i in 1..line.lastIndex) lengths[i] = lengths[i - 1] + hypot(line[i].first - line[i - 1].first, line[i].second - line[i - 1].second)
        val i = line.indices.minBy { hypot(line[it].first - x, line[it].second - 120f) }
        return line[i].third to (g.widthProfile?.at(lengths[i] / lengths.last()) ?: 1f)
    }
    val g = line()
    select(g)
    val neighbor = line().apply { nodes.forEach { it.move(0f, 15f) }; appearance = null }
    engine.vectorTrajectories.add(neighbor)
    val adjacent = neighbor.toJson().toString()
    val before = g.toJson().toString()
    val original = pixels()
    val values = listOf(65f, 255f).map { valuesAt(g, it) }
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    gesture()
    check(ctrl.hasPendingRedraw && g.toJson().toString() == before) { "Redraw committed on release" }
    val preview = ctrl.displayTrajectory(g)
    check(preview.nodes.any { it.y < 80f } && ctrl.redrawOriginal() != null && ctrl.redrawSketch() != null)
    check(preview.nodes.first().x == 40f && preview.nodes.last().x == 280f)
    check(preview.stroke!!.original === source && preview.stroke!!.settings == g.stroke!!.settings && preview.appearance === g.appearance)
    for ((i, x) in listOf(65f, 255f).withIndex()) {
        val after = valuesAt(preview, x)
        close(after.first, values[i].first, .025f); close(after.second, values[i].second, .04f)
    }
    val live = pixels(true)
    check(!live.contentEquals(original) && pixels().contentEquals(original)) { "Pending redraw leaked into export" }
    check(EsenhoNativeBridge.nativePeekUndoToken() == token && neighbor.toJson().toString() == adjacent)
    ctrl.onDown(160f, 120f, 1f, 1f); ctrl.onMove(160f, 180f, 1f); ctrl.onUp(160f, 180f, 1f)
    check(ctrl.displayTrajectory(g) === preview) { "Canvas click replaced an unconfirmed redraw" }
    ctrl.finishRedraw(false)
    check(!ctrl.hasPendingRedraw && ctrl.displayTrajectory(g) === g && pixels().contentEquals(original))
    gesture()
    ctrl.finishRedraw(true)
    check(pixels().contentEquals(live)) { "Confirmation changed the preview" }
    val after = g.toJson().toString()
    ctrl.finishRedraw(true)
    check(engine.undo() && engine.vectorTrajectories.first().toJson().toString() == before)
    check(EsenhoNativeBridge.nativePeekUndoToken() == token) { "Redraw recorded multiple undo actions" }
    check(engine.redo() && engine.vectorTrajectories.first().toJson().toString() == after)
    val saved = ByteArrayOutputStream().also { EsenhoProjectIO.save(engine, it) }
    EsenhoProjectIO.load(engine, saved.toByteArray().inputStream())
    check(engine.vectorTrajectories.first().toJson().toString() == after && pixels().contentEquals(live))

    // Both cuts may lie in one cubic; its two exterior pieces must be exact.
    fun cubic(a: VectorTrajectoryNode, b: VectorTrajectoryNode, t: Float): Pair<Float, Float> {
        val u = 1f - t
        return u*u*u*a.x + 3f*u*u*t*a.outX + 3f*u*t*t*b.inX + t*t*t*b.x to
            u*u*u*a.y + 3f*u*u*t*a.outY + 3f*u*t*t*b.inY + t*t*t*b.y
    }
    val a = VectorTrajectoryNode(30f, 150f, .4f, outX = 80f, outY = 10f)
    val b = VectorTrajectoryNode(290f, 150f, .7f, inX = 240f, inY = 10f)
    val curved = VectorTrajectoryObject(closed = false, nodes = mutableListOf(a.copy(), b.copy()))
    select(curved)
    val left = cubic(a, b, .25f); val right = cubic(a, b, .75f)
    ctrl.onDown(left.first, left.second, 1f, 1f)
    ctrl.onMove(160f, 110f, 1f)
    ctrl.onUp(right.first, right.second, 1f)
    check(ctrl.hasPendingRedraw)
    val pieces = ctrl.displayTrajectory(curved).nodes
    for (i in 0..20) {
        val t = i / 20f
        val expectedLeft = cubic(a, b, .25f * t)
        val actualLeft = cubic(pieces[0], pieces[1], t)
        val expectedRight = cubic(a, b, .75f + .25f * t)
        val actualRight = cubic(pieces[pieces.lastIndex - 1], pieces.last(), t)
        close(actualLeft.first, expectedLeft.first); close(actualLeft.second, expectedLeft.second)
        close(actualRight.first, expectedRight.first); close(actualRight.second, expectedRight.second)
    }
    ctrl.finishRedraw(true)
    check(curved.stroke!!.original == null && curved.stroke!!.editedSource != null)

    // Zoom, event batching and input direction preserve the same replacement.
    var expected: List<VectorTrajectoryNode>? = null
    for (scale in listOf(.5f, 1f, 4f, 40f)) for (dense in listOf(false, true)) for (reverse in listOf(false, true)) {
        val target = line().apply { this.nodes.forEach { n -> n.x /= scale; n.y /= scale; n.clearHandles() } }
        select(target)
        gesture(reverse, scale, dense)
        check(ctrl.hasPendingRedraw) { "No redraw at scale=$scale dense=$dense reverse=$reverse" }
        ctrl.finishRedraw(true)
        val normalized = target.nodes.map { n -> n.copy(x = n.x * scale, y = n.y * scale,
            inX = n.inX * scale, inY = n.inY * scale, outX = n.outX * scale, outY = n.outY * scale) }
        expected?.let { baseline ->
            check(normalized.size == baseline.size)
            normalized.forEachIndexed { i, n -> close(n.x, baseline[i].x, .03f); close(n.y, baseline[i].y, .03f) }
        } ?: run { expected = normalized }
    }
    for (blocked in 0..6) {
        val target = line()
        select(target)
        when (blocked) {
            0 -> target.closed = true
            1 -> target.locked = true
            2 -> target.visible = false
            3 -> target.applyMode = VectorTrajectoryApplyMode.SOLID_FILL
            4 -> engine.selectVectorTrajectory(null)
            5 -> { engine.vectorTrajectories.add(neighbor); engine.selectVectorTrajectory(neighbor.id, additive = true) }
            6 -> target.subPaths.add(VectorTrajectoryContour(nodes = mutableListOf(VectorTrajectoryNode(0f, 0f), VectorTrajectoryNode(1f, 1f))))
        }
        val json = target.toJson().toString()
        gesture(); ctrl.finishRedraw(true)
        check(target.toJson().toString() == json && !ctrl.hasPendingRedraw)
    }
    for (cancel in 0..7) {
        val target = line()
        select(target)
        gesture()
        check(ctrl.hasPendingRedraw)
        val json = target.toJson().toString()
        when (cancel) {
            0 -> ctrl.onCancel()
            1 -> ctrl.tool = VectorTrajectoryTool.NODES
            2 -> ctrl.refineSettings = settings.copy(mode = TrajectoryRefineMode.PUSH)
            3 -> engine.selectVectorTrajectory(null)
            4 -> target.locked = true
            5 -> {
                val undoToken = EsenhoNativeBridge.nativePeekUndoToken()
                check(engine.undo())
                check(EsenhoNativeBridge.nativePeekUndoToken() == undoToken)
            }
            6 -> { engine.selectVectorTrajectory(null); engine.selectVectorTrajectory(target.id) }
            7 -> { target.nodes[0].x += 1f; ctrl.finishRedraw(true); target.nodes[0].x -= 1f }
        }
        ctrl.finishRedraw(true)
        if (cancel == 4) target.locked = false
        check(target.toJson().toString() == json && !ctrl.hasPendingRedraw)
        ctrl.tool = VectorTrajectoryTool.REFINE; ctrl.refineSettings = settings
    }
    val invalid = line()
    select(invalid)
    val invalidBefore = invalid.toJson().toString()
    val invalidToken = EsenhoNativeBridge.nativePeekUndoToken()
    for ((x, y) in listOf(100f to 120f, 100f to 180f)) {
        ctrl.onDown(x, y, 1f, 1f)
        ctrl.onMove(160f, 180f, 1f)
        ctrl.onUp(220f, 180f, 1f)
        check(!ctrl.hasPendingRedraw)
    }
    ctrl.onDown(100f, 120f, 1f, 1f); ctrl.onUp(100f, 120f, 1f)
    check(!ctrl.hasPendingRedraw && invalid.toJson().toString() == invalidBefore && EsenhoNativeBridge.nativePeekUndoToken() == invalidToken)
    ctrl.tool = VectorTrajectoryTool.NONE
    println("Desktop trajectory redraw: exact exterior cubics, preview/confirm/cancel, pressure, width, history, project, direction, zoom and batching passed")
}
