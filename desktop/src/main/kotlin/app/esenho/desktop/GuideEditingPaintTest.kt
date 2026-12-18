package app.esenho.desktop

import app.esenho.desktop.graphics.*
import app.esenho.nativeengine.*

/** Real compositor coverage: editing geometry must not replay its captured brush. */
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

    fun guide(y: Float) = VectorGuideObject(closed = false, appearance = appearance,
        nodes = (0..4).mapTo(mutableListOf()) { i ->
            VectorGuideNode(40f + i * 50f, y + if (i % 2 == 0) 0f else 2f)
        })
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
    fun paintedIds(): Set<String> {
        val bitmap = Bitmap(320, 240)
        val painted = linkedSetOf<String>()
        try {
            engine.drawGuidePaint(Canvas(bitmap), preview = true, onPaint = { guide, _ -> painted += guide.id })
        } finally {
            bitmap.recycle()
        }
        return painted
    }
    fun suspended(target: VectorGuideObject, neighbor: VectorGuideObject) {
        val geometry = ctrl.displayGuides(target)
        check(geometry.isNotEmpty() && geometry.any { it.nodes.isNotEmpty() }) { "Editing removed the geometric preview" }
        val cached = geometry.map { it.cachedPaint }
        repeat(3) {
            check(paintedIds() == setOf(neighbor.id)) { "Editing replayed the target brush or hid the neighboring guide" }
            check(geometry.indices.all { geometry[it].cachedPaint === cached[it] }) { "Editing regenerated the painted cache" }
        }
    }

    // Node anchors and tangents keep moving while only the neighbor is painted.
    for (handle in listOf(false, true)) for (cancel in listOf(false, true)) {
        val (target, neighbor) = scene(VectorGuideTool.NODES)
        target.nodes[2].apply {
            type = VectorGuideNodeType.SMOOTH
            outX = x + 20f
            outY = y - 20f
        }
        check(paintedIds() == setOf(target.id, neighbor.id))
        val before = target.toJson().toString()
        val token = EsenhoNativeBridge.nativePeekUndoToken()
        val start = target.nodes[2].let { if (handle) it.outX to it.outY else it.x to it.y }
        ctrl.onDown(start.first, start.second, 1f, 1f)
        ctrl.onMove(start.first + 12f, start.second + 10f, 1f)
        check(target.toJson().toString() != before && target.cachedPaint == null)
        suspended(target, neighbor)
        if (cancel) {
            ctrl.onCancel()
            check(engine.vectorGuides.first().toJson().toString() == before)
            check(EsenhoNativeBridge.nativePeekUndoToken() == token)
        } else {
            ctrl.onUp(start.first + 12f, start.second + 10f)
            val after = target.toJson().toString()
            check(paintedIds() == setOf(target.id, neighbor.id) && target.cachedPaint != null)
            check(engine.undo() && engine.vectorGuides.first().toJson().toString() == before)
            check(EsenhoNativeBridge.nativePeekUndoToken() == token)
            check(engine.redo() && engine.vectorGuides.first().toJson().toString() == after)
        }
        check(paintedIds() == setOf(target.id, neighbor.id)) { "Node release/cancellation did not restore painting" }
    }

    // Every refiner, including pending confirmation tools, resumes painting on release.
    for (mode in GuideRefineMode.entries) for (cancel in listOf(false, true)) {
        val (target, neighbor) = scene(VectorGuideTool.REFINE, mode)
        check(paintedIds() == setOf(target.id, neighbor.id))
        val before = target.toJson().toString()
        ctrl.onDown(140f, 100f, 1f, 1f)
        ctrl.onMove(150f, 92f, 1f)
        suspended(target, neighbor)
        check(target.toJson().toString() == before) { "$mode committed before release" }
        if (cancel) ctrl.onCancel() else ctrl.onUp(150f, 92f, 1f)
        check(paintedIds().contains(neighbor.id) && paintedIds().any { it != neighbor.id }) {
            "$mode release/cancellation did not restore painting"
        }
        if (cancel) check(target.toJson().toString() == before)
    }
    ctrl.onCancel()
    ctrl.tool = VectorGuideTool.NONE
    println("Desktop guide editing paint: nodes/handles, all refiners, neighboring paint, geometric previews, release/cancel and undo/redo passed")
}
