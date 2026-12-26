package app.esenho.desktop

import app.esenho.desktop.graphics.*
import app.esenho.nativeengine.*

/** Editing geometry invalidates only the edited guide's wireframe path. */
internal fun guideEditingPaintTest(engine: EsenhoEngine) {
    engine.createDocument(320, 240, Color.TRANSPARENT)
    engine.selectPreset(BrushPresetModel.fromJson(org.json.JSONObject()
        .put("id", "editing-paint-test").put("name", "Pintura durante edição")), false)
    engine.brushSize = 12f
    val appearance = checkNotNull(GuideAppearance.capture(engine))
    val ctrl = engine.vectorGuideController
    ctrl.showAuxiliaries = true
    ctrl.nodeAdditiveSelect = false
    ctrl.guideAdditiveSelect = false
    engine.guideSnapConfig.snapEnabled = false

    fun guide(y: Float) = VectorGuideObject(
        closed = false,
        appearance = appearance,
        stroke = GuideStroke(
            GuideSamples((0..4).map { i -> GuideSample(40f + i * 50f, y, 0.3f + i * 0.15f, i * 20L) }),
            GuideStrokeSettings(dynamics = GuideDynamics(profile = GuideProfile.TIPS)),
        ),
        nodes = (0..4).mapTo(mutableListOf()) { i ->
            VectorGuideNode(40f + i * 50f, y + if (i % 2 == 0) 0f else 2f)
        },
    )
    fun scene(tool: VectorGuideTool, mode: GuideRefineMode = GuideRefineMode.SMOOTH): Pair<VectorGuideObject, VectorGuideObject> {
        ctrl.onCancel()
        ctrl.tool = tool
        ctrl.refineSettings = GuideRefineSettings(mode = mode, radius = 32f, strength = 1f)
        val target = guide(100f)
        val neighbor = guide(190f)
        engine.vectorGuides.clear()
        engine.vectorGuides.addAll(listOf(target, neighbor))
        engine.selectVectorGuide(target.id)
        ctrl.selectedNodeIndices.clear()
        ctrl.selectedNodeIndex = -1
        return target to neighbor
    }

    for (handle in listOf(false, true)) for (cancel in listOf(false, true)) {
        val (target, neighbor) = scene(VectorGuideTool.NODES)
        target.nodes[2].apply {
            type = VectorGuideNodeType.SMOOTH
            outX = x + 20f
            outY = y - 20f
        }
        val neighborPath = neighbor.toPath()
        val history = engine.beginVectorGuideUndoSnapshot()
        val samples = target.samplePaintContours(GuideDynamics())
        check(target.samplePaintContours(GuideDynamics()) === samples)
        val targetPath = target.toPath()
        val before = target.toJson().toString()
        val token = EsenhoNativeBridge.nativePeekUndoToken()
        val start = target.nodes[2].let { if (handle) it.outX to it.outY else it.x to it.y }
        ctrl.onDown(start.first, start.second, 1f, 1f)
        val damage = RectF()
        check(ctrl.moveBounds(damage, -1) && damage.left <= 90f && damage.right >= 190f && damage.top <= 80f)
        ctrl.onMove(start.first + 12f, start.second + 10f, 1f)
        check(ctrl.moveBounds(damage, -1))
        val changed = engine.beginVectorGuideUndoSnapshot()
        check(history.guides[0] !== changed.guides[0] && history.guides[1] === changed.guides[1])
        check(history.guides[0].toJson().toString() == before)
        check(target.samplePaintContours(GuideDynamics()) !== samples)
        check(target.toJson().toString() != before && target.toPath() !== targetPath)
        check(neighbor.toPath() === neighborPath) { "Editing invalidated neighbor vector cache" }
        if (cancel) {
            ctrl.onCancel()
            check(engine.vectorGuides.first().toJson().toString() == before)
            check(EsenhoNativeBridge.nativePeekUndoToken() == token)
        } else {
            ctrl.onUp(start.first + 12f, start.second + 10f)
            val after = target.toJson().toString()
            check(!target.toPath().isEmpty)
            check(engine.undo() && engine.vectorGuides.first().toJson().toString() == before)
            check(EsenhoNativeBridge.nativePeekUndoToken() == token)
            check(engine.redo() && engine.vectorGuides.first().toJson().toString() == after)
        }
    }

    // An open preview is append-only, including batched samples. Its close
    // ring and all newly visible segments must be inside the redraw bounds.
    val previousSettings = ctrl.drawSettings
    ctrl.drawSettings = GuideStrokeSettings()
    engine.vectorGuides.clear()
    ctrl.tool = VectorGuideTool.DRAW
    ctrl.onDown(20f, 20f, 1f, 1f)
    val draft = checkNotNull(ctrl.draftGuide)
    val path = draft.toPath()
    ctrl.onMove(120f, 80f, 1f)
    ctrl.onMove(210f, 20f, 1f)
    val damage = RectF()
    check(ctrl.moveBounds(damage, 0) && damage.left <= 20f - 56f && damage.right >= draft.nodes.last().x)
    check(path === draft.toPath())
    check(path.approximate(.1f).contentEquals(draft.deepCopy().toPath().approximate(.1f)))
    ctrl.onCancel()
    ctrl.drawSettings = previousSettings

    // Edges crossing scan blocks and both fill rules. The second contour
    // becomes a hole only with even-odd enabled.
    val ring = VectorGuideObject.rectangle(80f, 70f, 120f, 100f)
    ring.subPaths.add(VectorGuideContour(VectorGuideObject.rectangle(80f, 70f, 48f, 42f).nodes, true))
    for (parity in listOf(false, true)) {
        ring.evenOdd = parity
        val mask = VectorGuideApplicator.rasterizeMask(ring, 160, 140)
        for (y in 0 until 140) for (x in 0 until 160) {
            val inside = x in 20 until 140 && y in 20 until 120 &&
                !(parity && x in 56 until 104 && y in 49 until 91)
            check((mask[y * 160 + x].toInt() != 0) == inside)
        }
    }

    for (mode in GuideRefineMode.entries) for (cancel in listOf(false, true)) {
        val (target, neighbor) = scene(VectorGuideTool.REFINE, mode)
        val neighborPath = neighbor.toPath()
        val before = target.toJson().toString()
        ctrl.onDown(140f, 100f, 1f, 1f)
        ctrl.onMove(150f, 92f, 1f)
        check(neighbor.toPath() === neighborPath)
        check(target.toJson().toString() == before) { "$mode committed before release" }
        if (cancel) ctrl.onCancel() else ctrl.onUp(150f, 92f, 1f)
        if (cancel) check(target.toJson().toString() == before)
    }
    ctrl.onCancel()
    ctrl.tool = VectorGuideTool.NONE
    println("Desktop guide editing vector cache: nodes/handles, refiners, neighbor isolation, cancel and undo/redo passed")
}
