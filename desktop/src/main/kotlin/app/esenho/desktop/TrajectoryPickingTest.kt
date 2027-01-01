package app.esenho.desktop

import app.esenho.desktop.graphics.*
import app.esenho.nativeengine.*

/** Wireframe picking uses trajectory geometry, independent of the brush used for application. */
internal fun trajectoryPickingTest(engine: EsenhoEngine) {
    engine.createDocument(400, 300, Color.TRANSPARENT)
    engine.selectVectorTrajectory(null)
    engine.selectPreset(BrushPresetModel.fromJson(org.json.JSONObject().put("name", "Picking").put("id", "trajectory-picking")), false)
    engine.brushSize = 100f
    engine.brushOpacity = 1f
    engine.currentColor = 0xff19568b.toInt()
    engine.trajectorySnapConfig.snapEnabled = false
    val style = checkNotNull(TrajectoryAppearance.capture(engine))
    val ctrl = engine.vectorTrajectoryController
    ctrl.showAuxiliaries = true
    ctrl.nodeAdditiveSelect = false
    ctrl.trajectoryAdditiveSelect = false

    fun line(y: Float = 140f) = VectorTrajectoryObject(
        closed = false,
        appearance = style,
        nodes = mutableListOf(VectorTrajectoryNode(80f, y), VectorTrajectoryNode(320f, y)),
    )
    fun scene(vararg trajectories: VectorTrajectoryObject) {
        ctrl.onCancel()
        ctrl.tool = VectorTrajectoryTool.NODES
        engine.vectorTrajectories.clear()
        engine.vectorTrajectories.addAll(trajectories)
        engine.syncTrajectoryObjects()
        engine.selectVectorTrajectory(null)
        ctrl.selectedNodeIndices.clear()
        ctrl.selectedNodeIndex = -1
    }
    fun pick(x: Float, y: Float, expected: VectorTrajectoryObject?, zoom: Float = 1f) {
        ctrl.onDown(x, y, 1f, zoom)
        ctrl.onUp(x, y)
        check(engine.selectedVectorTrajectoryId == expected?.id) {
            "Pick ($x,$y), zoom=$zoom, tool=${ctrl.tool}: expected ${expected?.id}, got ${engine.selectedVectorTrajectoryId}"
        }
    }

    // A thick brush must not expand the visible trajectory's hit radius.
    val thick = line()
    scene(thick)
    val edgeY = 140f - 48f
    check(140f - edgeY > HandleMetrics.NODE_HIT_DP + 4f)
    val before = thick.toJson().toString()
    val raster = engine.rasterBitmap()!!.toImage().getRGB(0, 0, 400, 300, null, 0, 400)
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    for (tool in listOf(VectorTrajectoryTool.NODES, VectorTrajectoryTool.TRANSFORM)) {
        ctrl.tool = tool
        pick(200f, edgeY, null)
        pick(200f, 140f, thick)
    }
    check(thick.toJson().toString() == before && EsenhoNativeBridge.nativePeekUndoToken() == token)
    check(raster.contentEquals(engine.rasterBitmap()!!.toImage().getRGB(0, 0, 400, 300, null, 0, 400)))
    check(!engine.canUndo)

    // Closed SOLID_FILL respects evenOdd holes; lower trajectory wins inside the hole.
    val box = VectorTrajectoryObject.rectangle(200f, 150f, 160f, 120f).apply {
        applyMode = VectorTrajectoryApplyMode.SOLID_FILL
        appearance = TrajectoryAppearance.solid(engine)
    }
    val ring = box.copy(
        nodes = box.nodes.mapTo(mutableListOf()) { it.copy() },
        evenOdd = true,
        subPaths = mutableListOf(VectorTrajectoryContour(VectorTrajectoryObject.rectangle(200f, 150f, 80f, 60f).nodes, true)),
    )
    val lower = line(150f).copy(appearance = style.copy(params = style.params.toMutableList().apply { set(1, 8) }))
    scene(lower, ring)
    pick(200f, 150f, lower)
    pick(150f, 150f, ring)
    pick(162f, 150f, ring) // Close to the visible inner contour.

    // Locked, hidden, or hidden-group upper trajectories pass picking through.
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
    engine.moveVectorTrajectoryToRasterGroup(upper.id, group.id)
    group.visible = false
    pick(200f, 150f, lower)
    group.visible = true
    engine.moveVectorTrajectoryToRasterGroup(upper.id, null)

    // Tapering the applied stroke does not change picking along the wireframe.
    val tapered = VectorTrajectoryObject(
        closed = false,
        appearance = style.copy(params = style.params.toMutableList().apply { set(1, 80) }),
        stroke = TrajectoryStroke(
            TrajectorySamples((0..10).map { i -> TrajectorySample(80f + i * 24f, 150f, 1f, i * 20L) }),
            TrajectoryStrokeSettings(dynamics = TrajectoryDynamics(pressure = TrajectoryPressure.FIXED, fixed = 1f, profile = TrajectoryProfile.TIPS, startLength = 0.5f, endLength = 0.5f)),
        ),
        nodes = mutableListOf(VectorTrajectoryNode(80f, 150f), VectorTrajectoryNode(320f, 150f)),
    )
    scene(tapered)
    pick(200f, 150f - 36f, null)
    pick(84f, 150f - 36f, null)
    pick(200f, 150f, tapered)

    // Hidden auxiliaries ignore handle drags until shown.
    ctrl.showAuxiliaries = false
    val handled = line().copy(appearance = lower.appearance).apply { nodes.first().outX = 130f; nodes.first().outY = 80f }
    scene(handled)
    engine.selectVectorTrajectory(handled.id)
    ctrl.selectedNodeIndices.add(0)
    val nodes = handled.nodes.map { it.copy() }
    ctrl.onDown(80f, 140f, 1f, 1f)
    ctrl.onMove(105f, 160f, 1f)
    ctrl.onUp(105f, 160f)
    check(handled.nodes == nodes && ctrl.selectedNodeIndices == setOf(0))
    pick(130f, 80f, null)
    ctrl.showAuxiliaries = true
    engine.selectVectorTrajectory(handled.id)
    ctrl.onDown(80f, 140f, 1f, 1f)
    ctrl.onUp(90f, 150f)
    check(handled.nodes.first().x == 90f && handled.nodes.first().y == 150f)
    check(engine.undo())

    // Transform drags along the visible path in one undo step.
    scene(thick)
    ctrl.tool = VectorTrajectoryTool.TRANSFORM
    val originalNodes = thick.nodes.map { it.copy() }
    ctrl.onDown(200f, 140f, 1f, 1f)
    ctrl.onMove(215f, 150f, 1f)
    ctrl.onUp(230f, 160f)
    check(thick.nodes == originalNodes.map { it.copy().apply { move(30f, 20f) } })
    check(engine.undo() && engine.vectorTrajectories.single().nodes == originalNodes)
    check(engine.redo())

    // Hidden trajectories are not pickable even on their exact centerline.
    ctrl.showAuxiliaries = false
    pick(200f, 160f, null)

    // Auxiliary-only shapes retain accurate interior/segment selection, including holes.
    val technical = ring.copy(appearance = null)
    scene(technical)
    ctrl.showAuxiliaries = true
    pick(145f, 150f, technical)
    pick(200f, 150f, null)

    // Drawing over paint obeys Novo/Continuar.
    for (zoom in listOf(.5f, 4f)) {
        val far = line(150f)
        val near = line(155f)
        scene(far, near)
        ctrl.tool = VectorTrajectoryTool.DRAW
        ctrl.drawSettings = TrajectoryStrokeSettings(stabilization = 0f)
        ctrl.joinRadius = 18f
        ctrl.continueStroke = false
        ctrl.onDown(80f, 155f, 1f, zoom)
        ctrl.onUp(100f, 180f)
        check(engine.vectorTrajectories.size == 3 && near.nodes.size == 2 && far.nodes.size == 2)
        check(engine.undo())
        engine.selectVectorTrajectory(far.id)
        ctrl.continueStroke = true
        ctrl.onDown(320f, 154f, 1f, zoom)
        ctrl.onUp(350f, 175f)
        check(engine.vectorTrajectories.size == 2 && engine.selectedVectorTrajectoryId == near.id)
        check(engine.vectorTrajectories.first { it.id == near.id }.nodes.last().x == 350f)
        check(engine.vectorTrajectories.first { it.id == far.id }.nodes.last().x == 320f)
        check(engine.undo())
    }
    println("Desktop trajectory picking: wireframes, holes, locks, groups, zoom and draw endpoint behavior passed")
}
