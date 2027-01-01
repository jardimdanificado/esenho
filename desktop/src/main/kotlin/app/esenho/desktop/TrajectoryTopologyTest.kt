package app.esenho.desktop

import app.esenho.desktop.graphics.*
import app.esenho.nativeengine.*
import java.io.ByteArrayOutputStream
import kotlin.math.*

internal fun trajectoryTopologyTest(engine: EsenhoEngine) {
    engine.createDocument(400, 280, Color.TRANSPARENT)
    engine.selectPreset(BrushPresetModel.fromJson(org.json.JSONObject().put("id", "topology-test").put("name", "Cortar e unir")), false)
    engine.brushSize = 20f
    engine.currentColor = 0xff19568b.toInt()
    val ctrl = engine.vectorTrajectoryController
    val cut = TrajectoryRefineSettings(mode = TrajectoryRefineMode.CUT, radius = 8f)
    ctrl.tool = VectorTrajectoryTool.REFINE
    ctrl.refineSettings = cut
    val style = TrajectoryAppearance.capture(engine)!!
    val source = TrajectorySamples(listOf(TrajectorySample(30f, 140f, .2f, 0), TrajectorySample(100f, 140f, .8f, 30),
        TrajectorySample(200f, 140f, .4f, 90), TrajectorySample(300f, 140f, .9f, 120), TrajectorySample(370f, 140f, .5f, 170)))
    val dynamics = TrajectoryDynamics(pressure = TrajectoryPressure.SPEED, smoothing = .4f, startLength = .3f, endLength = .3f)
    fun line() = VectorTrajectoryObject(name = "Traço", closed = false, appearance = style,
        stroke = TrajectoryStroke(source, TrajectoryStrokeSettings(dynamics = dynamics)),
        widthProfile = TrajectoryWidthProfile.fromJson(org.json.JSONArray("[[0,1],[0.2,1.5],[0.5,1],[0.8,0.6],[1,1]]")),
        nodes = mutableListOf(VectorTrajectoryNode(30f, 140f, .2f), VectorTrajectoryNode(370f, 140f, .5f)))
    fun select(vararg trajectories: VectorTrajectoryObject) {
        ctrl.onCancel()
        engine.vectorTrajectories.clear(); engine.vectorTrajectories.addAll(trajectories)
        engine.syncTrajectoryObjects()
        engine.selectVectorTrajectory(trajectories.firstOrNull()?.id)
        trajectories.drop(1).forEach { engine.selectVectorTrajectory(it.id, additive = true) }
    }
    fun gesture(x0: Float, y0: Float, x: Float, y: Float, zoom: Float = 1f, dense: Boolean = false) {
        ctrl.onDown(x0 / zoom, y0 / zoom, 1f, zoom)
        if (dense) for (i in 1..20) {
            ctrl.onMove((x0 + (x - x0) * i / 20f) / zoom, (y0 + (y - y0) * i / 20f) / zoom, 1f)
            engine.vectorTrajectories.forEach { ctrl.displayTrajectories(it) }
        }
        ctrl.onUp(x / zoom, y / zoom, 1f)
    }
    fun pixels(preview: Boolean = false): IntArray {
        val targets = engine.vectorTrajectories.filter { it.visible && engine.isVectorTrajectoryGroupVisible(it.id) }.flatMap { stored ->
            if (preview) ctrl.displayTrajectories(stored) else listOf(stored)
        }
        return trajectoryTestPreviewPixels(engine, targets)
    }
    fun close(a: Float, b: Float, tolerance: Float = .01f) = check(abs(a - b) < tolerance) { "$a != $b" }
    fun at(g: VectorTrajectoryObject, x: Float, y: Float): Pair<Float, Float> {
        val line = g.sampleContours().single()
        val distances = FloatArray(line.size)
        for (i in 1..line.lastIndex) distances[i] = distances[i - 1] + hypot(line[i].first - line[i - 1].first, line[i].second - line[i - 1].second)
        val i = line.indices.minBy { hypot(line[it].first - x, line[it].second - y) }
        val t = distances[i] / distances.last()
        val width = (g.widthProfile?.at(t) ?: 1f) * if (g.closed) 1f else
            (g.stroke?.settings?.dynamics?.widthAt(if (g.appearance?.reversed == true) 1f - t else t) ?: 1f)
        return line[i].third to width
    }
    val original = line()
    select(original)
    val neighbor = line().apply { name = "Vizinho"; nodes.forEach { it.move(0f, 25f) }; appearance = null }
    engine.vectorTrajectories.add(neighbor)
    val group = engine.createRasterLayerGroup("Trajetórias")
    engine.moveVectorTrajectoryToRasterGroup(original.id, group.id)
    val before = original.toJson().toString()
    val adjacent = neighbor.toJson().toString()
    val oldPixels = pixels()
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    gesture(140f, 140f, 260f, 140f, dense = true)
    check(ctrl.hasPendingTopology && original.toJson().toString() == before)
    val parts = ctrl.displayTrajectories(original)
    check(parts.size == 2 && parts.first().id == original.id && parts.last().id != original.id)
    close(parts.first().nodes.last().x, 140f); close(parts.last().nodes.first().x, 260f)
    check(parts.all { !it.closed && it.appearance === style && it.stroke!!.original == null })
    for ((part, x) in listOf(parts.first() to 80f, parts.last() to 320f)) {
        val expected = at(original, x, 140f); val actual = at(part, x, 140f)
        close(actual.first, expected.first, .025f); close(actual.second, expected.second, .04f)
    }
    check(parts.first().widthProfile!!.at(0f) == 0f && parts.last().widthProfile!!.at(1f) == 0f) { "Cut lost original taper endpoints" }
    val live = pixels(true)
    check(live[140 * 400 + 200] == 0 && oldPixels[140 * 400 + 200] != 0)
    check(pixels().contentEquals(oldPixels) && EsenhoNativeBridge.nativePeekUndoToken() == token)
    repeat(10) { ctrl.onMove(260f, 140f, 1f) }
    check(ctrl.displayTrajectories(original).map { it.toJson().toString() } == parts.map { it.toJson().toString() })
    ctrl.finishTopology(false)
    check(!ctrl.hasPendingTopology && original.toJson().toString() == before && pixels().contentEquals(oldPixels))
    gesture(140f, 140f, 260f, 140f)
    ctrl.finishTopology(true)
    check(engine.vectorTrajectories.size == 3 && engine.vectorTrajectories.last() === neighbor && neighbor.toJson().toString() == adjacent)
    check(engine.recordedStrokes().map { it.objectId } == engine.vectorTrajectories.map { it.id }) {
        "Trajectory split placed a part after its native replay neighbor"
    }
    check(group.vectorTrajectoryIds == engine.vectorTrajectories.take(2).map { it.id })
    check(pixels().contentEquals(live)) { "Cut confirmation changed the preview" }
    val after = engine.vectorTrajectories.map { it.toJson().toString() }
    check(engine.undo() && engine.vectorTrajectories.first().toJson().toString() == before)
    check(EsenhoNativeBridge.nativePeekUndoToken() == token && engine.rasterLayerGroups[group.id]!!.vectorTrajectoryIds == listOf(original.id))
    check(engine.redo() && engine.vectorTrajectories.map { it.toJson().toString() } == after) {
        "Trajectory split redo changed object order or metadata"
    }
    val project = ByteArrayOutputStream().also { EsenhoProjectIO.save(engine, it) }
    EsenhoProjectIO.load(engine, project.toByteArray().inputStream())
    check(engine.vectorTrajectories.map { it.toJson().toString() } == after && pixels().contentEquals(live))
    check(engine.rasterLayerGroups[group.id]!!.vectorTrajectoryIds == engine.vectorTrajectories.take(2).map { it.id })

    // Closed contours keep the longer arc, including cuts across the original seam.
    for (seam in listOf(false, true)) {
        val closed = VectorTrajectoryObject.rectangle(200f, 140f, 240f, 120f).apply {
            appearance = style; stroke = TrajectoryStroke(source, TrajectoryStrokeSettings(dynamics = dynamics))
        }
        select(closed)
        if (seam) gesture(80f, 100f, 110f, 80f) else gesture(140f, 80f, 260f, 80f)
        check(ctrl.hasPendingTopology)
        val kept = ctrl.displayTrajectories(closed).single()
        check(!kept.closed && kept.nodes.size >= 4)
        close(kept.contourLength(), if (seam) 670f else 600f, .05f)
        check(kept.widthProfile == null) { "Cut introduced taper on a formerly closed contour" }
        ctrl.finishTopology(true)
        check(engine.vectorTrajectories.single().closed == false)
    }
    // A cut inside one cubic keeps both external sections exactly.
    fun point(a: VectorTrajectoryNode, b: VectorTrajectoryNode, t: Float): Pair<Float, Float> {
        val u = 1f - t
        return u*u*u*a.x + 3f*u*u*t*a.outX + 3f*u*t*t*b.inX + t*t*t*b.x to
            u*u*u*a.y + 3f*u*u*t*a.outY + 3f*u*t*t*b.inY + t*t*t*b.y
    }
    val a = VectorTrajectoryNode(30f, 180f, outX = 100f, outY = 20f)
    val b = VectorTrajectoryNode(370f, 180f, inX = 300f, inY = 20f)
    val curved = VectorTrajectoryObject(closed = false, nodes = mutableListOf(a.copy(), b.copy()))
    select(curved)
    val left = point(a, b, .25f); val right = point(a, b, .75f)
    gesture(left.first, left.second, right.first, right.second)
    check(ctrl.hasPendingTopology)
    val outside = ctrl.displayTrajectories(curved)
    for (i in 0..20) {
        val t = i / 20f
        val l = point(outside[0].nodes.first(), outside[0].nodes.last(), t)
        val r = point(outside[1].nodes.first(), outside[1].nodes.last(), t)
        val expectedLeft = point(a, b, .25f * t); val expectedRight = point(a, b, .75f + .25f * t)
        close(l.first, expectedLeft.first); close(l.second, expectedLeft.second)
        close(r.first, expectedRight.first); close(r.second, expectedRight.second)
    }
    ctrl.finishTopology(false)
    // Removing all of an open stroke is still one reversible operation.
    select(line())
    gesture(30f, 140f, 370f, 140f)
    check(ctrl.hasPendingTopology && ctrl.displayTrajectories(engine.vectorTrajectories.single()).isEmpty())
    ctrl.finishTopology(true)
    check(engine.vectorTrajectories.isEmpty() && engine.selectedVectorTrajectoryId == null)
    check(engine.undo() && engine.vectorTrajectories.size == 1)

    ctrl.refineSettings = cut.copy(mode = TrajectoryRefineMode.JOIN)
    fun segment(name: String, x0: Float, x1: Float, y: Float, color: Int) = VectorTrajectoryObject(name = name, closed = false,
        appearance = style.copy(color = color), nodes = mutableListOf(
            VectorTrajectoryNode(x0, y, .3f, outX = x0 + 20f, outY = y - 12f),
            VectorTrajectoryNode(x1, y, .8f, inX = x1 - 20f, inY = y - 12f)))
    for (startFirst in listOf(false, true)) for (endFirst in listOf(false, true)) {
        val first = segment("Azul", 30f, 140f, 100f, 0xff19568b.toInt())
        val second = segment("Vermelho", 260f, 370f, 150f, 0xffb32330.toInt())
        select(first, second)
        val beforeJoin = engine.vectorTrajectories.map { it.toJson().toString() }
        val firstGroup = engine.createRasterLayerGroup("Primeiro")
        val secondGroup = engine.createRasterLayerGroup("Segundo")
        engine.moveVectorTrajectoryToRasterGroup(first.id, firstGroup.id); engine.moveVectorTrajectoryToRasterGroup(second.id, secondGroup.id)
        val undoToken = EsenhoNativeBridge.nativePeekUndoToken()
        val start = if (startFirst) first.nodes.first() else first.nodes.last()
        val end = if (endFirst) second.nodes.first() else second.nodes.last()
        gesture(start.x, start.y, end.x, end.y, dense = true)
        check(ctrl.hasPendingTopology && ctrl.displayTrajectories(second).isEmpty())
        check(ctrl.topologyAppearanceSources.map { it.id } == listOf(first.id, second.id))
        val blue = ctrl.displayTrajectories(first).single()
        check(blue.appearance!!.color == first.appearance!!.color)
        ctrl.chooseTopologyAppearance(1)
        val joined = ctrl.displayTrajectories(first).single()
        check(joined.appearance!!.color == second.appearance!!.color && joined.appearance!!.reversed == !endFirst)
        check(joined.nodes.size == 4 && !joined.closed)
        for (i in 0..10) {
            val t = i / 10f
            val p = point(joined.nodes[0], joined.nodes[1], t)
            val q = point(joined.nodes[2], joined.nodes[3], t)
            val expectedFirst = point(first.nodes[0], first.nodes[1], if (startFirst) 1f - t else t)
            val expectedSecond = point(second.nodes[0], second.nodes[1], if (endFirst) t else 1f - t)
            close(p.first, expectedFirst.first); close(p.second, expectedFirst.second)
            close(q.first, expectedSecond.first); close(q.second, expectedSecond.second)
        }
        val pending = pixels(true)
        check(engine.vectorTrajectories.map { it.toJson().toString() } == beforeJoin)
        ctrl.finishTopology(true)
        check(engine.vectorTrajectories.single().id == first.id && pixels().contentEquals(pending))
        check(firstGroup.vectorTrajectoryIds == listOf(first.id) && secondGroup.vectorTrajectoryIds.isEmpty())
        check(engine.undo() && engine.vectorTrajectories.map { it.toJson().toString() } == beforeJoin)
        check(engine.selectedVectorTrajectories().size == 2 && EsenhoNativeBridge.nativePeekUndoToken() == undoToken)
        check(engine.rasterLayerGroups[secondGroup.id]!!.vectorTrajectoryIds == listOf(second.id))
        check(engine.redo() && engine.vectorTrajectories.single().appearance!!.color == second.appearance!!.color)
    }
    // Coincident endpoints keep each side's width without spreading the change over a whole piece.
    val touchingA = segment("A", 30f, 200f, 100f, style.color)
    val touchingB = segment("B", 200f, 370f, 100f, style.color).apply {
        widthProfile = TrajectoryWidthProfile.fromJson(org.json.JSONArray("[[0,2],[1,2]]"))
    }
    select(touchingA, touchingB)
    ctrl.onDown(200f, 100f, 1f, 1f)
    check(!ctrl.hasPendingTopology)
    ctrl.onMove(200f, 105f, 1f)
    ctrl.onUp(200f, 100f, 1f)
    check(ctrl.hasPendingTopology)
    val touching = ctrl.displayTrajectories(touchingA).single()
    close(touching.widthProfile!!.at(.25f), 1f)
    close(touching.widthProfile!!.at(.75f), 2f)
    check(touching.sampleContours().single().all { it.third.isFinite() })
    ctrl.finishTopology(true)
    // Starting on the later trajectory retains that trajectory's place and leaves an intervening neighbor untouched.
    val earlier = segment("Antes", 30f, 140f, 100f, style.color)
    val later = segment("Depois", 260f, 370f, 150f, style.color)
    select(earlier, later)
    val middle = segment("Vizinho", 30f, 370f, 220f, style.color)
    engine.vectorTrajectories.add(1, middle)
    val middleJson = middle.toJson().toString()
    gesture(260f, 150f, 140f, 100f)
    check(ctrl.hasPendingTopology && ctrl.topologyAppearanceSources.first() === later)
    ctrl.finishTopology(true)
    check(engine.vectorTrajectories.map { it.id } == listOf(middle.id, later.id) && middle.toJson().toString() == middleJson)
    engine.vectorTrajectories.remove(middle)
    val joinedJson = engine.vectorTrajectories.single().toJson().toString()
    val joinedPixels = pixels()
    val joinedProject = ByteArrayOutputStream().also { EsenhoProjectIO.save(engine, it) }
    EsenhoProjectIO.load(engine, joinedProject.toByteArray().inputStream())
    check(engine.vectorTrajectories.single().toJson().toString() == joinedJson && pixels().contentEquals(joinedPixels))
    val closeTrajectory = segment("Fechar", 70f, 250f, 150f, style.color).apply {
        stroke = TrajectoryStroke(source, TrajectoryStrokeSettings(dynamics = TrajectoryDynamics(profile = TrajectoryProfile.UNIFORM)))
    }
    select(closeTrajectory)
    gesture(250f, 150f, 70f, 150f)
    check(ctrl.hasPendingTopology)
    ctrl.finishTopology(true)
    check(engine.vectorTrajectories.single().closed && engine.vectorTrajectories.single().appearance!!.params[39] == 0)
    check(engine.undo() && !engine.vectorTrajectories.single().closed)

    // Sparse and dense pointer delivery use the same cut at all screen scales.
    ctrl.refineSettings = cut
    for (zoom in listOf(.5f, 4f, 40f)) for (dense in listOf(false, true)) {
        val target = line().apply { this.nodes.forEach { n -> n.x /= zoom; n.y /= zoom; n.clearHandles() } }
        select(target)
        gesture(140f, 140f, 260f, 140f, zoom, dense)
        check(ctrl.hasPendingTopology)
        val pieces = ctrl.displayTrajectories(target)
        close(pieces.first().nodes.last().x * zoom, 140f)
        close(pieces.last().nodes.first().x * zoom, 260f)
        ctrl.finishTopology(false)
    }
    for (mode in listOf(TrajectoryRefineMode.CUT, TrajectoryRefineMode.JOIN)) for (blocked in 0..5) {
        ctrl.refineSettings = cut.copy(mode = mode)
        val target = line()
        select(target)
        when (blocked) {
            0 -> target.locked = true
            1 -> target.visible = false
            2 -> target.applyMode = VectorTrajectoryApplyMode.SOLID_FILL
            3 -> engine.selectVectorTrajectory(null)
            4 -> target.subPaths.add(VectorTrajectoryContour(nodes = mutableListOf(VectorTrajectoryNode(0f, 0f), VectorTrajectoryNode(1f, 1f))))
            5 -> { engine.moveVectorTrajectoryToRasterGroup(target.id, group.id); engine.rasterLayerGroups[group.id]!!.visible = false }
        }
        val json = target.toJson().toString()
        gesture(30f, 140f, 370f, 140f)
        check(!ctrl.hasPendingTopology && target.toJson().toString() == json)
        engine.rasterLayerGroups[group.id]!!.visible = true
    }
    for (cancel in 0..5) {
        ctrl.refineSettings = cut
        val target = line()
        select(target)
        val json = target.toJson().toString()
        gesture(140f, 140f, 260f, 140f)
        check(ctrl.hasPendingTopology)
        val undoToken = EsenhoNativeBridge.nativePeekUndoToken()
        when (cancel) {
            0 -> ctrl.onCancel()
            1 -> ctrl.tool = VectorTrajectoryTool.NODES
            2 -> ctrl.refineSettings = cut.copy(mode = TrajectoryRefineMode.SMOOTH)
            3 -> { engine.selectVectorTrajectory(null); engine.selectVectorTrajectory(target.id) }
            4 -> target.locked = true
            5 -> check(engine.undo())
        }
        ctrl.finishTopology(true)
        if (cancel == 4) target.locked = false
        check(target.toJson().toString() == json && EsenhoNativeBridge.nativePeekUndoToken() == undoToken)
        ctrl.tool = VectorTrajectoryTool.REFINE
    }
    ctrl.tool = VectorTrajectoryTool.NONE
    println("Desktop trajectory topology: open/closed cuts, exact cubics, appearance choice, endpoints, pressure, taper, preview/export, folders, history, project and zoom passed")
}
