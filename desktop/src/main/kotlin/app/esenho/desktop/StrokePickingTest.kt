package app.esenho.desktop

import app.esenho.desktop.graphics.*
import app.esenho.nativeengine.*

/** Wireframe picking uses stroke geometry, independent of the brush used for application. */
internal fun strokePickingTest(engine: EsenhoEngine) {
    engine.createDocument(400, 300, Color.TRANSPARENT)
    engine.selectStroke(null)
    engine.selectPreset(BrushPresetModel.fromJson(org.json.JSONObject().put("name", "Picking").put("id", "stroke-picking")), false)
    engine.brushSize = 100f
    engine.brushOpacity = 1f
    engine.currentColor = 0xff19568b.toInt()
    engine.strokeSnapConfig.snapEnabled = false
    val style = checkNotNull(StrokeAppearance.capture(engine))
    val ctrl = engine.strokeController
    ctrl.showAuxiliaries = true
    ctrl.nodeAdditiveSelect = false
    ctrl.strokeAdditiveSelect = false

    fun line(y: Float = 140f) = EditableStroke(
        closed = false,
        appearance = style,
        nodes = mutableListOf(StrokeNode(80f, y), StrokeNode(320f, y)),
    )
    fun scene(vararg strokes: EditableStroke) {
        ctrl.onCancel()
        ctrl.tool = StrokeTool.NODES
        engine.editableStrokeObjects.clear()
        engine.editableStrokeObjects.addAll(strokes)
        engine.syncStrokeObjects()
        engine.selectStroke(null)
        ctrl.selectedNodeIndices.clear()
        ctrl.selectedNodeIndex = -1
    }
    fun pick(x: Float, y: Float, expected: EditableStroke?, zoom: Float = 1f) {
        ctrl.onDown(x, y, 1f, zoom)
        ctrl.onUp(x, y)
        check(engine.selectedStrokeId == expected?.id) {
            "Pick ($x,$y), zoom=$zoom, tool=${ctrl.tool}: expected ${expected?.id}, got ${engine.selectedStrokeId}"
        }
    }

    // A thick brush must not expand the visible stroke's hit radius.
    val thick = line()
    scene(thick)
    val edgeY = 140f - 48f
    check(140f - edgeY > HandleMetrics.NODE_HIT_DP + 4f)
    val before = thick.toJson().toString()
    val raster = engine.rasterBitmap()!!.toImage().getRGB(0, 0, 400, 300, null, 0, 400)
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    for (tool in listOf(StrokeTool.NODES, StrokeTool.TRANSFORM)) {
        ctrl.tool = tool
        pick(200f, edgeY, null)
        pick(200f, 140f, thick)
    }
    check(thick.toJson().toString() == before && EsenhoNativeBridge.nativePeekUndoToken() == token)
    check(raster.contentEquals(engine.rasterBitmap()!!.toImage().getRGB(0, 0, 400, 300, null, 0, 400)))
    check(!engine.canUndo)

    // Closed SOLID_FILL respects evenOdd holes; lower stroke wins inside the hole.
    val box = EditableStroke.rectangle(200f, 150f, 160f, 120f).apply {
        applyMode = StrokeOperation.SOLID_FILL
        appearance = StrokeAppearance.solid(engine)
    }
    val ring = box.copy(
        nodes = box.nodes.mapTo(mutableListOf()) { it.copy() },
        evenOdd = true,
        subPaths = mutableListOf(StrokeContour(EditableStroke.rectangle(200f, 150f, 80f, 60f).nodes, true)),
    )
    val lower = line(150f).copy(appearance = style.copy(params = style.params.toMutableList().apply { set(1, 8) }))
    scene(lower, ring)
    pick(200f, 150f, lower)
    pick(150f, 150f, ring)
    pick(162f, 150f, ring) // Close to the visible inner contour.

    // Locked, hidden, or hidden-group upper strokes pass picking through.
    val upper = line(150f)
    scene(lower, upper)
    pick(200f, 150f, upper)
    upper.locked = true
    pick(200f, 150f, lower)
    upper.locked = false
    upper.visible = false
    pick(200f, 150f, lower)
    upper.visible = true
    val group = engine.createRasterLayerGroup("Hidden paint")
    engine.moveStrokeToRasterGroup(upper.id, group.id)
    group.visible = false
    pick(200f, 150f, lower)
    group.visible = true
    engine.moveStrokeToRasterGroup(upper.id, null)

    // Tapering the applied stroke does not change picking along the wireframe.
    val tapered = EditableStroke(
        closed = false,
        appearance = style.copy(params = style.params.toMutableList().apply { set(1, 80) }),
        stroke = StrokeSource(
            StrokeSamples((0..10).map { i -> StrokeSample(80f + i * 24f, 150f, 1f, i * 20L) }),
            StrokeSourceSettings(dynamics = StrokeInputDynamics(pressure = StrokeInputPressure.FIXED, fixed = 1f, profile = StrokeWidthCurve.TIPS, startLength = 0.5f, endLength = 0.5f)),
        ),
        nodes = mutableListOf(StrokeNode(80f, 150f), StrokeNode(320f, 150f)),
    )
    scene(tapered)
    pick(200f, 150f - 36f, null)
    pick(84f, 150f - 36f, null)
    pick(200f, 150f, tapered)

    // Hidden auxiliaries ignore handle drags until shown.
    ctrl.showAuxiliaries = false
    val handled = line().copy(appearance = lower.appearance).apply { nodes.first().outX = 130f; nodes.first().outY = 80f }
    scene(handled)
    engine.selectStroke(handled.id)
    ctrl.selectedNodeIndices.add(0)
    val nodes = handled.nodes.map { it.copy() }
    ctrl.onDown(80f, 140f, 1f, 1f)
    ctrl.onMove(105f, 160f, 1f)
    ctrl.onUp(105f, 160f)
    check(handled.nodes == nodes && ctrl.selectedNodeIndices == setOf(0))
    pick(130f, 80f, null)
    ctrl.showAuxiliaries = true
    engine.selectStroke(handled.id)
    ctrl.onDown(80f, 140f, 1f, 1f)
    ctrl.onUp(90f, 150f)
    check(handled.nodes.first().x == 90f && handled.nodes.first().y == 150f)
    check(engine.undo())

    // Transform drags along the visible path in one undo step.
    scene(thick)
    ctrl.tool = StrokeTool.TRANSFORM
    val originalNodes = thick.nodes.map { it.copy() }
    ctrl.onDown(200f, 140f, 1f, 1f)
    ctrl.onMove(215f, 150f, 1f)
    ctrl.onUp(230f, 160f)
    check(thick.nodes == originalNodes.map { it.copy().apply { move(30f, 20f) } })
    check(engine.undo() && engine.editableStrokeObjects.single().nodes == originalNodes)
    check(engine.redo())

    // Hidden strokes are not pickable even on their exact centerline.
    ctrl.showAuxiliaries = false
    pick(200f, 160f, null)

    // Auxiliary-only shapes retain accurate interior/segment selection, including holes.
    val technical = ring.copy(appearance = null)
    scene(technical)
    ctrl.showAuxiliaries = true
    pick(145f, 150f, technical)
    pick(200f, 150f, null)

    // Ordinary brush ink can be picked on the canvas without changing its pixels or undo stack.
    engine.createDocument(200, 160, Color.TRANSPARENT)
    engine.currentTool = ToolMode.BRUSH
    ctrl.tool = StrokeTool.NONE
    engine.onTouchDown(30f, 50f, .8f, 0, 0)
    engine.onTouchMove(100f, 80f, .7f, 0, 0)
    engine.onTouchUp(160f, 110f, .6f)
    val ordinaryBefore = engine.rasterBitmap()!!.toImage().getRGB(0, 0, 200, 160, null, 0, 200)
    val ordinaryToken = EsenhoNativeBridge.nativePeekUndoToken()
    check(engine.editableStrokeObjects.isEmpty())
    ctrl.showAuxiliaries = false
    val recordedInk = engine.recordedStrokes().single()
    val samples = checkNotNull(EsenhoNativeBridge.nativeStrokeObjectSamples(recordedInk.index))
    // Native stabilization can lag input; pick a point on the ink that was actually recorded.
    val middle = (samples.size / 8) * 4
    val pickedInk = checkNotNull(ctrl.hitTestStroke(samples[middle], samples[middle + 1], 20f, ignoreAuxiliaries = true)) {
        "Recorded ink was not pickable: row=$recordedInk, samples=${samples.size}, active=${engine.isStrokeActive}"
    }
    check(engine.recordedStrokes().single().objectId == pickedInk.id)
    check(EsenhoNativeBridge.nativePeekUndoToken() == ordinaryToken)
    check(ordinaryBefore.contentEquals(engine.rasterBitmap()!!.toImage().getRGB(0, 0, 200, 160, null, 0, 200)))
    check(ctrl.hitTestStroke(180f, 30f, 10f, ignoreAuxiliaries = true) == null)
    engine.selectStroke(null)
    ctrl.showAuxiliaries = true
    engine.createDocument(400, 300, Color.TRANSPARENT)

    // Drawing over paint obeys Novo/Continuar.
    for (zoom in listOf(.5f, 4f)) {
        val far = line(150f)
        val near = line(155f)
        scene(far, near)
        ctrl.tool = StrokeTool.DRAW
        ctrl.drawSettings = StrokeSourceSettings(stabilization = 0f)
        ctrl.joinRadius = 18f
        ctrl.continueStroke = false
        ctrl.onDown(80f, 155f, 1f, zoom)
        ctrl.onUp(100f, 180f)
        check(engine.editableStrokeObjects.size == 3 && near.nodes.size == 2 && far.nodes.size == 2)
        check(engine.undo())
        engine.selectStroke(far.id)
        ctrl.continueStroke = true
        ctrl.onDown(320f, 154f, 1f, zoom)
        ctrl.onUp(350f, 175f)
        check(engine.editableStrokeObjects.size == 2 && engine.selectedStrokeId == near.id)
        check(engine.editableStrokeObjects.first { it.id == near.id }.nodes.last().x == 350f)
        check(engine.editableStrokeObjects.first { it.id == far.id }.nodes.last().x == 320f)
        check(engine.undo())
    }
    println("Desktop stroke picking: wireframes, holes, locks, groups, zoom and draw endpoint behavior passed")
}
