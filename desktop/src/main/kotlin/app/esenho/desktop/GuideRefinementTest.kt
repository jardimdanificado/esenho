package app.esenho.desktop

import app.esenho.desktop.graphics.*
import app.esenho.nativeengine.*
import kotlin.math.abs

internal fun guideRefinementTest(engine: EsenhoEngine) {
    engine.createDocument(320, 240, Color.TRANSPARENT)
    engine.selectPreset(BrushPresetModel.fromJson(org.json.JSONObject().put("id", "refine-test").put("name", "Refino")), false)
    engine.brushSize = 12f
    engine.currentColor = 0xff19568b.toInt()
    val ctrl = engine.vectorGuideController
    ctrl.tool = VectorGuideTool.REFINE
    val defaults = GuideRefineSettings(radius = 32f, strength = 1f)
    ctrl.refineSettings = defaults
    fun guide() = VectorGuideObject(closed = false, nodes = (0..10).mapTo(mutableListOf()) { i ->
        VectorGuideNode(40f + i * 16f, 100f + if (i % 2 == 0) 0f else 2f, .2f + i * .06f,
            type = VectorGuideNodeType.LINEAR)
    })
    fun select(g: VectorGuideObject) {
        ctrl.onCancel()
        engine.vectorGuides.clear()
        engine.vectorGuides.add(g)
        engine.selectVectorGuide(g.id)
    }
    fun gesture(x: Float = 120f, y: Float = 102f, pressure: Float = 1f, scale: Float = 1f) {
        ctrl.onDown(x, y, pressure, scale)
        ctrl.onMove(x + 1f, y, pressure)
        ctrl.onUp(x + 2f, y, pressure)
    }
    fun pixels(preview: Boolean): IntArray {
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

    val g = guide().apply { appearance = GuideAppearance.capture(engine) }
    select(g)
    val neighbor = guide()
    engine.vectorGuides.add(neighbor)
    val before = g.toJson().toString()
    val neighborBefore = neighbor.toJson().toString()
    val originalNodes = g.nodes.map { it.copy() }
    val exported = pixels(false)
    check(exported.any { it != 0 })
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    ctrl.onDown(120f, 102f, 1f, 1f)
    val preview = ctrl.displayGuide(g)
    check(preview.nodes[5].y < g.nodes[5].y) { "Smoothing did not lower the bump" }
    check(g.toJson().toString() == before && neighbor.toJson().toString() == neighborBefore)
    check(preview.cachedPreviewRibbon == null) { "Refinement regenerated preview ribbon unexpectedly" }
    check(pixels(false).contentEquals(exported)) { "Preview leaked into export" }
    check(EsenhoNativeBridge.nativePeekUndoToken() == token)
    repeat(20) { ctrl.onMove(120f, 102f, 1f) }
    check(ctrl.displayGuide(g).nodes == preview.nodes) { "Repeated pointer events amplified smoothing" }
    ctrl.onCancel()
    check(ctrl.displayGuide(g) === g && g.toJson().toString() == before && ctrl.refineCursor == null)
    check(pixels(true).contentEquals(exported)) { "Cancellation did not restore the appearance" }
    check(EsenhoNativeBridge.nativePeekUndoToken() == token)

    ctrl.onDown(120f, 102f, 1f, 1f)
    ctrl.onUp(120f, 102f, 1f)
    val after = g.toJson().toString()
    check(!pixels(false).contentEquals(exported) && pixels(true).contentEquals(pixels(false))) {
        "Release did not render the final refinement"
    }
    check(g.nodes[5] != originalNodes[5] && g.nodes[5].pressure == originalNodes[5].pressure)
    for (i in listOf(0, 1, 2, 3, 7, 8, 9, 10)) check(g.nodes[i] == originalNodes[i]) { "Moved node outside brush: $i" }
    check(g.appearance === preview.appearance && neighbor.toJson().toString() == neighborBefore)
    check(VectorGuideObject.fromJson(g.toJson()).toJson().toString() == after)
    check(engine.undo() && engine.vectorGuides.first().toJson().toString() == before)
    check(EsenhoNativeBridge.nativePeekUndoToken() == token) { "One gesture created more than one undo entry" }
    check(engine.redo() && engine.vectorGuides.first().toJson().toString() == after)

    for (blocked in 0..4) {
        val target = guide()
        select(target)
        when (blocked) {
            0 -> target.locked = true
            1 -> target.visible = false
            2 -> engine.selectVectorGuide(null)
            3 -> { engine.vectorGuides.add(neighbor); engine.selectVectorGuide(neighbor.id, additive = true) }
            4 -> target.subPaths.add(VectorGuideContour(nodes = mutableListOf(VectorGuideNode(0f, 0f), VectorGuideNode(1f, 1f))))
        }
        val json = target.toJson().toString()
        gesture()
        check(target.toJson().toString() == json) { "Edited unavailable selection: $blocked" }
    }

    for (cancel in 0..2) {
        val target = guide()
        select(target)
        val json = target.toJson().toString()
        ctrl.onDown(120f, 102f, 1f, 1f)
        when (cancel) {
            0 -> ctrl.tool = VectorGuideTool.NODES
            1 -> engine.selectVectorGuide(null)
            2 -> target.locked = true
        }
        ctrl.onUp(120f, 102f)
        if (cancel == 2) target.locked = false
        check(target.toJson().toString() == json)
        ctrl.tool = VectorGuideTool.REFINE
    }

    select(guide())
    val zero = engine.vectorGuides.single().toJson().toString()
    ctrl.refineSettings = defaults.copy(strength = 0f)
    gesture()
    check(engine.vectorGuides.single().toJson().toString() == zero)
    ctrl.refineSettings = defaults.copy(pressureInfluence = 1f)
    gesture(pressure = 0f)
    check(engine.vectorGuides.single().toJson().toString() == zero)
    gesture(pressure = .25f)
    val lowForce = engine.vectorGuides.single().nodes[5].y
    select(guide())
    gesture()
    check(engine.vectorGuides.single().nodes[5].y < lowForce)

    val corner = VectorGuideObject(closed = false, nodes = mutableListOf(
        VectorGuideNode(100f, 120f), VectorGuideNode(120f, 100f), VectorGuideNode(140f, 120f)))
    select(corner)
    ctrl.refineSettings = defaults
    gesture(120f, 100f)
    check(corner.nodes[1].y == 100f)
    ctrl.refineSettings = defaults.copy(protectCorners = false)
    gesture(120f, 100f)
    check(corner.nodes[1].y > 100f && corner.nodes.first().x == 100f && corner.nodes.last().x == 140f)

    // Preserve handle types and both tangents, including symmetric nodes.
    val handled = guide()
    handled.nodes[5].apply { inX = x - 4f; outX = x + 4f; type = VectorGuideNodeType.SYMMETRIC }
    select(handled)
    ctrl.refineSettings = defaults
    gesture()
    check(handled.nodes[5].type == VectorGuideNodeType.SYMMETRIC)
    check(abs(handled.nodes[5].inX + handled.nodes[5].outX - 2f * handled.nodes[5].x) < .0001f)
    check(abs(handled.nodes[5].inY + handled.nodes[5].outY - 2f * handled.nodes[5].y) < .0001f)

    val boundary = guide().apply { nodes[4].outY = 180f }
    select(boundary)
    val boundaryNodes = boundary.nodes.map { it.copy() }
    gesture()
    check(boundary.nodes[4] == boundaryNodes[4] && boundary.nodes[5] == boundaryNodes[5]) {
        "Changed a cubic whose control hull leaves the brush"
    }

    // Screen-space radius and swept gestures must be equivalent under zoom and event batching.
    var expected: List<VectorGuideNode>? = null
    for (scale in listOf(.5f, 1f, 4f)) for (dense in listOf(false, true)) {
        val target = guide().apply { nodes.forEach { n ->
            n.x /= scale; n.y /= scale; n.inX /= scale; n.inY /= scale; n.outX /= scale; n.outY /= scale
        } }
        select(target)
        ctrl.onDown(80f / scale, 102f / scale, 1f, scale)
        if (dense) for (x in 81..160) ctrl.onMove(x / scale, 102f / scale, 1f)
        ctrl.onUp(160f / scale, 102f / scale, 1f)
        val normalized = target.nodes.map { it.copy(x = it.x * scale, y = it.y * scale,
            inX = it.inX * scale, inY = it.inY * scale, outX = it.outX * scale, outY = it.outY * scale) }
        expected?.let { check(normalized == it) { "Zoom or event batching changed refinement" } }
        expected = normalized
    }

    ctrl.refineSettings = defaults.copy(mode = GuideRefineMode.SIMPLIFY, radius = 40f)
    val simple = guide().apply { nodes.forEach { it.y = 100f; it.clearHandles() }; nodes[5].pressure = 1f }
    select(simple)
    val baseline = simple.nodes.map { it.copy() }
    gesture(120f, 100f)
    check(simple.nodes.size < baseline.size && simple.nodes.first() == baseline.first() && simple.nodes.last() == baseline.last())
    check(simple.nodes.filter { it.x < 96f || it.x > 144f } == baseline.filter { it.x < 96f || it.x > 144f })
    check(simple.sampleContours(rawPressure = true).single().maxOf { it.third } > .99f) { "Simplification lost pressure peak" }
    check(VectorGuideObject.fromJson(simple.toJson()).sampleContours(rawPressure = true) == simple.sampleContours(rawPressure = true))

    val curved = VectorGuideObject(closed = false, nodes = mutableListOf(
        VectorGuideNode(100f, 100f, outY = 80f),
        VectorGuideNode(120f, 100f, inY = 80f, outY = 120f),
        VectorGuideNode(140f, 100f, inY = 120f)))
    select(curved)
    ctrl.refineSettings = ctrl.refineSettings.copy(protectCorners = false)
    val curvedNodes = curved.nodes.map { it.copy() }
    gesture(120f, 100f)
    check(curved.nodes == curvedNodes) { "Simplification flattened curves with collinear anchors" }

    val recorded = guide().apply { stroke = GuideStroke(GuideSamples(listOf(
        GuideSample(40f, 100f, .2f, 0), GuideSample(120f, 102f, .9f, 30), GuideSample(200f, 100f, .4f, 50))),
        GuideStrokeSettings(dynamics = GuideDynamics(pressure = GuidePressure.SPEED))) }
    val source = recorded.stroke!!.original
    select(recorded)
    gesture()
    check(recorded.stroke!!.original === source && recorded.stroke!!.source === source && recorded.stroke!!.edited)

    // Closed contours keep at least three anchors; smoothing can cross the closing segment.
    val closed = guide().apply { closed = true }
    select(closed)
    val seam = closed.nodes.first().copy()
    ctrl.refineSettings = defaults.copy(radius = 160f, protectCorners = false)
    gesture(120f, 100f)
    check(closed.closed && closed.nodes.first() != seam)
    ctrl.refineSettings = ctrl.refineSettings.copy(mode = GuideRefineMode.SIMPLIFY)
    repeat(10) { gesture(120f, 100f) }
    check(closed.closed && closed.nodes.size >= 3)
    ctrl.refineSettings = defaults
    ctrl.tool = VectorGuideTool.NONE
    guideEditingPaintTest(engine)
    println("Desktop guide refinement: local geometry, pressure, preview/export, cancellation, undo/redo, zoom and batching passed")
}
