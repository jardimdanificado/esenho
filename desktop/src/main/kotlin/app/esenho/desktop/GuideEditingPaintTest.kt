package app.esenho.desktop

import app.esenho.desktop.graphics.*
import app.esenho.nativeengine.*

/** Editing geometry invalidates only the edited guide's lightweight vector preview cache. */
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
        val neighborRibbon = checkNotNull(neighbor.previewRibbon(320, 240))
        checkNotNull(target.previewRibbon(320, 240))
        val before = target.toJson().toString()
        val token = EsenhoNativeBridge.nativePeekUndoToken()
        val start = target.nodes[2].let { if (handle) it.outX to it.outY else it.x to it.y }
        ctrl.onDown(start.first, start.second, 1f, 1f)
        ctrl.onMove(start.first + 12f, start.second + 10f, 1f)
        check(target.toJson().toString() != before && target.cachedPreviewRibbon == null)
        check(neighbor.previewRibbon(320, 240) === neighborRibbon) { "Editing invalidated neighbor vector cache" }
        if (cancel) {
            ctrl.onCancel()
            check(engine.vectorGuides.first().toJson().toString() == before)
            check(EsenhoNativeBridge.nativePeekUndoToken() == token)
        } else {
            ctrl.onUp(start.first + 12f, start.second + 10f)
            val after = target.toJson().toString()
            check(target.previewRibbon(320, 240) != null)
            check(engine.undo() && engine.vectorGuides.first().toJson().toString() == before)
            check(EsenhoNativeBridge.nativePeekUndoToken() == token)
            check(engine.redo() && engine.vectorGuides.first().toJson().toString() == after)
        }
    }

    for (mode in GuideRefineMode.entries) for (cancel in listOf(false, true)) {
        val (target, neighbor) = scene(VectorGuideTool.REFINE, mode)
        val neighborRibbon = checkNotNull(neighbor.previewRibbon(320, 240))
        val before = target.toJson().toString()
        ctrl.onDown(140f, 100f, 1f, 1f)
        ctrl.onMove(150f, 92f, 1f)
        check(neighbor.previewRibbon(320, 240) === neighborRibbon)
        check(target.toJson().toString() == before) { "$mode committed before release" }
        if (cancel) ctrl.onCancel() else ctrl.onUp(150f, 92f, 1f)
        if (cancel) check(target.toJson().toString() == before)
    }
    ctrl.onCancel()
    ctrl.tool = VectorGuideTool.NONE
    println("Desktop guide editing vector cache: nodes/handles, refiners, neighbor isolation, cancel and undo/redo passed")
}
