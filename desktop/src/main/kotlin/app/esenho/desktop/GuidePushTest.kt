package app.esenho.desktop

import app.esenho.desktop.graphics.*
import app.esenho.nativeengine.*
import java.io.ByteArrayOutputStream
import kotlin.math.abs

internal fun guidePushTest(engine: EsenhoEngine) {
    engine.createDocument(320, 240, Color.TRANSPARENT)
    engine.selectPreset(BrushPresetModel.fromJson(org.json.JSONObject().put("id", "push-test").put("name", "Empurrar")), false)
    engine.brushSize = 10f
    engine.currentColor = 0xff19568b.toInt()
    val ctrl = engine.vectorGuideController
    val settings = GuideRefineSettings(mode = GuideRefineMode.PUSH, radius = 40f, strength = 1f)
    ctrl.tool = VectorGuideTool.REFINE
    ctrl.refineSettings = settings
    val source = GuideSamples(listOf(GuideSample(32f, 120f, .3f, 0),
        GuideSample(160f, 120f, .8f, 25), GuideSample(288f, 120f, .4f, 50)))
    val stroke = GuideStroke(source, GuideStrokeSettings())
    val width = GuideWidthProfile.fromJson(org.json.JSONArray("[[0,1],[0.5,1.5],[1,1]]"))!!
    fun line() = VectorGuideObject(closed = false, appearance = GuideAppearance.capture(engine),
        stroke = stroke, widthProfile = width, nodes = (0..16).mapTo(mutableListOf()) { i ->
            val x = 32f + i * 16f
            VectorGuideNode(x, 120f, .3f + i * .025f, inX = x - 4f, outX = x + 4f,
                type = VectorGuideNodeType.SYMMETRIC)
        })
    fun select(g: VectorGuideObject) {
        ctrl.onCancel()
        engine.vectorGuides.clear()
        engine.vectorGuides.add(g)
        engine.selectVectorGuide(g.id)
    }
    fun gesture(x: Float = 160f, y: Float = 120f, dy: Float = -12f, pressure: Float = 1f) {
        ctrl.onDown(x, y, pressure, 1f)
        ctrl.onUp(x, y + dy, pressure)
    }
    fun pixels(preview: Boolean = false): IntArray {
        val bitmap = Bitmap(320, 240)
        EsenhoNativeBridge.nativeLayerClear(engine.activeLayerIndex)
        engine.vectorGuides.filter { it.visible && engine.isVectorGuideGroupVisible(it.id) }.forEach { stored ->
            val target = if (preview) ctrl.displayGuide(stored) else stored
            target.applyAppearanceToLayer(engine)
        }
        check(EsenhoNativeBridge.nativeLayerGetBitmap(engine.activeLayerIndex, bitmap))
        val out = IntArray(320 * 240).also { bitmap.getPixels(it, 0, 320, 0, 0, 320, 240); bitmap.recycle() }
        EsenhoNativeBridge.nativeLayerClear(engine.activeLayerIndex)
        return out
    }
    fun close(a: Float, b: Float) = check(abs(a - b) < .001f) { "$a != $b" }

    val g = line()
    select(g)
    val neighbor = line().apply { nodes.forEach { it.move(0f, 15f) }; appearance = null }
    engine.vectorGuides.add(neighbor)
    val neighborBefore = neighbor.toJson().toString()
    val before = g.toJson().toString()
    val nodes = g.nodes.map { it.copy() }
    val original = pixels()
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    ctrl.onDown(160f, 120f, 1f, 1f)
    check(ctrl.displayGuide(g) === g) { "Stationary push moved the guide" }
    ctrl.onMove(160f, 108f, 1f)
    val preview = ctrl.displayGuide(g)
    check(preview.nodes[8].y < 110f && preview.nodes[7].y > preview.nodes[8].y) { "Push direction or falloff is wrong" }
    check(g.toJson().toString() == before && neighbor.toJson().toString() == neighborBefore)
    check(preview.stroke!!.original === source && preview.stroke!!.source === source && preview.stroke!!.edited)
    check(preview.appearance === g.appearance && preview.widthProfile === width)
    for (i in nodes.indices) {
        val a = nodes[i]; val b = preview.nodes[i]
        check(a.pressure == b.pressure && a.type == b.type)
        close(b.inX - b.x, a.inX - a.x); close(b.inY - b.y, a.inY - a.y)
        close(b.outX - b.x, a.outX - a.x); close(b.outY - b.y, a.outY - a.y)
        if (i !in 6..10) check(a == b) { "Push changed a distant segment: $i" }
    }
    check(preview.cachedPreviewRibbon == null) { "Push regenerated preview ribbon unexpectedly" }
    check(pixels().contentEquals(original)) { "Push preview leaked into export" }
    check(EsenhoNativeBridge.nativePeekUndoToken() == token)
    repeat(20) { ctrl.onMove(160f, 108f, 1f); check(ctrl.displayGuide(g).nodes == preview.nodes) }
    ctrl.onCancel()
    check(ctrl.displayGuide(g) === g && g.toJson().toString() == before && ctrl.refineCursor == null)
    check(pixels(true).contentEquals(original)) { "Cancellation did not restore the pushed appearance" }
    check(EsenhoNativeBridge.nativePeekUndoToken() == token)
    gesture()
    val live = pixels()
    check(!live.contentEquals(original) && pixels(true).contentEquals(live)) { "Release did not render the pushed guide" }
    val after = g.toJson().toString()
    check(engine.undo() && engine.vectorGuides.first().toJson().toString() == before)
    check(EsenhoNativeBridge.nativePeekUndoToken() == token) { "Push recorded multiple undo entries" }
    check(engine.redo() && engine.vectorGuides.first().toJson().toString() == after)
    val project = ByteArrayOutputStream().also { EsenhoProjectIO.save(engine, it) }
    EsenhoProjectIO.load(engine, project.toByteArray().inputStream())
    check(engine.vectorGuides.first().toJson().toString() == after && pixels().contentEquals(live))

    // Sparse and dense input, with or without rendering between events, share spatial steps.
    var expected: List<VectorGuideNode>? = null
    for (zoom in listOf(.5f, 1f, 4f)) for (dense in listOf(false, true)) {
        val target = line().apply { this.nodes.forEach { n ->
            n.x /= zoom; n.y /= zoom; n.inX /= zoom; n.inY /= zoom; n.outX /= zoom; n.outY /= zoom
        } }
        select(target)
        ctrl.onDown(160f / zoom, 120f / zoom, .2f, zoom)
        if (dense) for (i in 1..37) {
            ctrl.onMove(160f / zoom, (120f - i) / zoom, .2f + .8f * i / 37f)
            ctrl.displayGuide(target)
        }
        ctrl.onUp(160f / zoom, 83f / zoom, 1f)
        val normalized = target.nodes.map { n -> n.copy(x = n.x * zoom, y = n.y * zoom,
            inX = n.inX * zoom, inY = n.inY * zoom, outX = n.outX * zoom, outY = n.outY * zoom) }
        expected?.let { baseline -> normalized.forEachIndexed { i, n ->
            close(n.x, baseline[i].x); close(n.y, baseline[i].y)
            close(n.inY, baseline[i].inY); close(n.outY, baseline[i].outY)
        } } ?: run { expected = normalized }
    }
    // A sub-step preview is disposable, including a return to the starting point.
    val tiny = line()
    select(tiny)
    val tinyToken = EsenhoNativeBridge.nativePeekUndoToken()
    ctrl.onDown(160f, 120f, 1f, 1f)
    ctrl.onMove(160f, 119.5f, 1f)
    val tinyPreview = ctrl.displayGuide(tiny)
    check(tinyPreview.nodes != tiny.nodes)
    val frozen = tinyPreview.nodes.map { it.copy() }
    ctrl.onMove(160f, 120f, 1f)
    check(ctrl.displayGuide(tiny) === tiny && tinyPreview.nodes == frozen)
    ctrl.onUp(160f, 120f, 1f)
    check(EsenhoNativeBridge.nativePeekUndoToken() == tinyToken)

    // No mutation or undo for unavailable selections, no force, or cancellation.
    for (blocked in 0..5) {
        val target = line()
        select(target)
        when (blocked) {
            0 -> target.locked = true
            1 -> target.visible = false
            2 -> engine.selectVectorGuide(null)
            3 -> { engine.vectorGuides.add(neighbor); engine.selectVectorGuide(neighbor.id, additive = true) }
            4 -> target.subPaths.add(VectorGuideContour(nodes = mutableListOf(VectorGuideNode(0f, 0f), VectorGuideNode(1f, 1f))))
            5 -> { target.nodes.clear(); target.nodes.add(VectorGuideNode(160f, 120f)) }
        }
        val json = target.toJson().toString()
        val undo = EsenhoNativeBridge.nativePeekUndoToken()
        gesture()
        check(target.toJson().toString() == json && EsenhoNativeBridge.nativePeekUndoToken() == undo)
    }
    for (cancel in 0..2) {
        val target = line()
        select(target)
        val json = target.toJson().toString()
        ctrl.onDown(160f, 120f, 1f, 1f)
        ctrl.onMove(160f, 108f, 1f)
        check(ctrl.displayGuide(target).nodes != target.nodes)
        when (cancel) {
            0 -> ctrl.tool = VectorGuideTool.NODES
            1 -> engine.selectVectorGuide(null)
            2 -> target.locked = true
        }
        ctrl.onUp(160f, 108f, 1f)
        if (cancel == 2) target.locked = false
        check(target.toJson().toString() == json)
        ctrl.tool = VectorGuideTool.REFINE
    }
    val powerless = line()
    select(powerless)
    val powerlessJson = powerless.toJson().toString()
    val powerlessToken = EsenhoNativeBridge.nativePeekUndoToken()
    ctrl.refineSettings = settings.copy(strength = 0f)
    gesture()
    ctrl.refineSettings = settings.copy(pressureInfluence = 1f)
    gesture(pressure = 0f)
    check(powerless.toJson().toString() == powerlessJson && EsenhoNativeBridge.nativePeekUndoToken() == powerlessToken)
    gesture(pressure = .25f)
    val lowForce = powerless.nodes[8].y
    select(line())
    gesture()
    check(engine.vectorGuides.single().nodes[8].y < lowForce)
    ctrl.refineSettings = settings

    // Open endpoints can be pushed when their adjacent segment fits in the brush.
    val short = VectorGuideObject(closed = false,
        nodes = mutableListOf(VectorGuideNode(152f, 120f), VectorGuideNode(168f, 120f)))
    select(short)
    gesture()
    check(short.nodes.all { it.y < 120f } && short.nodes.size == 2 && !short.closed)
    val boundary = line().apply { this.nodes[7].outY = 200f }
    select(boundary)
    val boundaryNodes = boundary.nodes.map { it.copy() }
    gesture()
    check(boundary.nodes[7] == boundaryNodes[7] && boundary.nodes[8] == boundaryNodes[8]) {
        "Push deformed a cubic whose control hull leaves the brush"
    }
    // Visiting every control point separately does not enclose the curve between them.
    val around = VectorGuideObject(closed = false, nodes = mutableListOf(
        VectorGuideNode(120f, 60f), VectorGuideNode(60f, 120f), VectorGuideNode(120f, 180f)))
    select(around)
    val aroundNodes = around.nodes.map { it.copy() }
    ctrl.refineSettings = settings.copy(radius = 20f, protectCorners = false)
    ctrl.onDown(120f, 60f, 1f, 1f)
    ctrl.onMove(60f, 60f, 1f)
    ctrl.onMove(60f, 180f, 1f)
    ctrl.onUp(120f, 180f, 1f)
    check(around.nodes == aroundNodes) { "Push treated a nonconvex swept region as a convex cubic hull" }
    ctrl.refineSettings = settings
    // Protect corners at every index, including both sides of the closed seam.
    for (closed in listOf(false, true)) {
        val corner = VectorGuideObject(closed = closed, nodes = mutableListOf(
            VectorGuideNode(145f, 130f), VectorGuideNode(160f, 115f), VectorGuideNode(175f, 130f)))
        select(corner)
        val corners = corner.nodes.map { it.copy() }
        gesture(y = 115f, dy = -5f)
        if (closed) check(corner.nodes == corners) else check(corner.nodes[1] == corners[1])
        ctrl.refineSettings = settings.copy(protectCorners = false)
        gesture(y = 115f, dy = -5f)
        check(corner.nodes[1].y < 115f)
        if (closed) check(corner.nodes.first() != corners.first() && corner.nodes.last() != corners.last())
        ctrl.refineSettings = settings
    }
    ctrl.tool = VectorGuideTool.NONE
    println("Desktop guide push: local geometry, falloff, handles, pressure, preview/export, history, project, zoom and event batching passed")
}
