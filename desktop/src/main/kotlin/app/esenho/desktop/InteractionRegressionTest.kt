package app.esenho.desktop

import app.esenho.desktop.graphics.*
import app.esenho.desktop.platform.Context
import app.esenho.desktop.platform.MotionEvent
import app.esenho.nativeengine.*
import app.esenho.ui.EsenhoCanvasView
import app.esenho.ui.components.LayerReorderDrag
import java.awt.event.InputEvent
import java.awt.event.MouseEvent

/** Regression checks for shared Android/desktop vector and transform interactions. */
fun interactionRegressionTest(context: Context) {
    overlappingTransformHandleRegression()
    trajectoryRepeatedTransformRegression(context)
    val engine = EsenhoEngine(context, 256, 256)
    val trajectory = engine.addVectorTrajectory(VectorTrajectoryObject.rectangle(128f, 128f, 160f, 160f, "Selection"))
    val ctrl = engine.vectorTrajectoryController
    ctrl.tool = VectorTrajectoryTool.NODES
    val original = trajectory.toJson().toString()
    val undoToken = EsenhoNativeBridge.nativePeekUndoToken()
    ctrl.onDown(48f, 48f, 1f, 1f)
    ctrl.onUp(48f, 48f)
    check(trajectory.toJson().toString() == original) { "Selecting a node changed its type or handles" }
    check(EsenhoNativeBridge.nativePeekUndoToken() == undoToken) { "Selection added a history entry" }

    ctrl.selectAllNodes()
    ctrl.onDown(128f, 128f, 1f, 1f)
    ctrl.onUp(128f, 128f)
    check(trajectory.toJson().toString() == original) { "Tapping a multi-node selection changed a node" }
    check(ctrl.selectedNodeIndices.size == 4)
    ctrl.onDown(128f, 128f, 1f, 1f)
    ctrl.onMove(138f, 140f, 1f)
    ctrl.onUp(138f, 140f)
    check(trajectory.nodes.first().x == 58f && trajectory.nodes.first().y == 60f)
    check(engine.undo())
    check(engine.selectedVectorTrajectory()!!.toJson().toString() == original)
    check(engine.redo())
    check(engine.selectedVectorTrajectory()!!.nodes.first().x == 58f)

    ctrl.tool = VectorTrajectoryTool.PEN
    ctrl.penTrajectoryId = trajectory.id
    val penTrajectory = engine.selectedVectorTrajectory()!!
    val existing = penTrajectory.nodes[1]
    val count = penTrajectory.nodes.size
    ctrl.onDown(existing.x, existing.y, 1f, 1f)
    ctrl.onUp(existing.x, existing.y)
    check(penTrajectory.nodes.size == count) { "Pen added a duplicate at an existing node" }
    check(existing.type == VectorTrajectoryNodeType.CORNER)

    val smooth = penTrajectory.nodes.last().apply {
        type = VectorTrajectoryNodeType.SMOOTH
        inX = x - 30f
        outX = x + 30f
    }
    val beforePenTap = penTrajectory.toJson().toString()
    ctrl.onDown(smooth.x, smooth.y, 1f, 1f)
    ctrl.onMove(smooth.x + 5f, smooth.y, 1f)
    ctrl.onUp(smooth.x + 5f, smooth.y)
    check(penTrajectory.toJson().toString() == beforePenTap) { "Pen selection changed existing handles" }

    ctrl.tool = VectorTrajectoryTool.NODES
    ctrl.clearNodeSelection()
    ctrl.onDown(smooth.x, smooth.y, 1f, 1f)
    ctrl.onUp(smooth.x, smooth.y)
    ctrl.setSelectedNodeType(VectorTrajectoryNodeType.LINEAR)
    check(smooth.inX == smooth.x && smooth.outX == smooth.x)
    check(smooth.inY == smooth.y && smooth.outY == smooth.y)
    val linearCopy = VectorTrajectoryObject.fromJson(penTrajectory.toJson()).nodes.last()
    check(linearCopy.type == VectorTrajectoryNodeType.LINEAR)
    check(engine.undo())
    check(engine.selectedVectorTrajectory()!!.nodes.last().type == VectorTrajectoryNodeType.SMOOTH)
    check(engine.redo())
    check(engine.selectedVectorTrajectory()!!.nodes.last().type == VectorTrajectoryNodeType.LINEAR)

    nodeHandleAngleRegression(engine)
    angularNodeRegression(engine)
    nodeHitRegression(engine)
    directTouchNodeTypeRegression(engine, context)
    newNodeTypeRegression(engine)
    val snapEnabled = engine.trajectorySnapConfig.snapEnabled
    try {
        engine.trajectorySnapConfig.snapEnabled = false
        penHandleModifierRegression(engine, context)
    } finally {
        engine.trajectorySnapConfig.snapEnabled = snapEnabled
    }
    virtualMouseSelectionRegression(engine, context)

    ctrl.tool = VectorTrajectoryTool.NONE
    engine.selectRect(60, 60, 40, 40)
    check(engine.fillSelection(Color.rgb(220, 30, 40)))
    engine.clearSelection()
    check(engine.beginTransform())
    val transform = engine.transformState!!
    val initial = transform.dstPts.copyOf()
    engine.rotateTransformBy(90f)
    val rotated = transform.dstPts.copyOf()
    check(!initial.contentEquals(rotated))
    check(engine.undo())
    check(engine.transformState === transform) { "Undo cancelled the transform instead of undoing its last edit" }
    check(transform.dstPts.contentEquals(initial))
    check(engine.redo())
    check(transform.dstPts.contentEquals(rotated))
    transform.beginGesture()
    repeat(20) { transform.translate(1f, 0f) }
    transform.endGesture()
    val moved = transform.dstPts.copyOf()
    check(engine.undo())
    check(transform.dstPts.contentEquals(rotated)) { "Drag created more than one history step" }
    check(engine.redo())
    check(transform.dstPts.contentEquals(moved))
    check(engine.undo())
    transform.beginGesture()
    transform.translate(50f, 50f)
    transform.cancelGesture()
    check(transform.dstPts.contentEquals(rotated))
    check(engine.canRedo && engine.redo()) { "Cancelled gesture lost redo history" }
    check(engine.undo())
    engine.flipTransformH()
    check(!engine.canRedo) { "New transform edit did not clear redo history" }
    check(engine.undo())
    check(transform.dstPts.contentEquals(rotated))
    for (action in listOf<() -> Unit>(
        { engine.flipTransformV() }, { engine.rotateTransform90() },
        { engine.centerTransform() }, { engine.fitTransformToCanvas() }, { engine.resetTransform() },
    )) {
        action()
        check(engine.undo())
        check(transform.dstPts.contentEquals(rotated)) { "Transform action did not restore its previous matrix" }
    }
    engine.cancelTransform()

    check(engine.beginTransform())
    val dragTransform = engine.transformState!!
    val beforeDrag = dragTransform.dstPts.copyOf()
    val view = EsenhoCanvasView(context).apply {
        this.engine = engine
        setSize(256, 256)
        onSizeChanged(256, 256, 0, 0)
        transformMatrix.reset()
        updateInverseMatrix()
    }
    view.onTouchEvent(MotionEvent(MotionEvent.ACTION_DOWN, 80f, 80f))
    repeat(10) { view.onTouchEvent(MotionEvent(MotionEvent.ACTION_MOVE, 81f + it, 80f)) }
    view.onTouchEvent(MotionEvent(MotionEvent.ACTION_UP, 90f, 80f))
    check(engine.undo())
    check(dragTransform.dstPts.contentEquals(beforeDrag)) { "Pointer drag did not undo as one step" }
    check(!engine.canUndo)
    engine.transformState!!.translate(30f, 0f)
    engine.commitTransform()
    val committed = Bitmap(engine.width, engine.height)
    check(EsenhoNativeBridge.nativeLayerGetBitmap(engine.activeLayerIndex, committed))
    check(committed.getPixel(110, 80) == Color.rgb(220, 30, 40))
    check(engine.undo())
    check(EsenhoNativeBridge.nativeLayerGetBitmap(engine.activeLayerIndex, committed))
    check(committed.getPixel(70, 80) == Color.rgb(220, 30, 40))
    check(committed.getPixel(110, 80) == Color.TRANSPARENT)
    check(engine.redo())
    check(EsenhoNativeBridge.nativeLayerGetBitmap(engine.activeLayerIndex, committed))
    check(committed.getPixel(110, 80) == Color.rgb(220, 30, 40))
    layerDragRegression()
    nodeMarkerRegression(context)
    renameRegression(context)
    folderGroupingRegression(context)
    trajectorySnapRegression(context)
    trajectoryNodeInsertionTest(context)
    println("Interaction regression test: node selection, multi-node drag, pen reuse and transform history OK")
}

private fun trajectoryRepeatedTransformRegression(context: Context) {
    val engine = EsenhoEngine(context, 256, 256)
    engine.createDocument(256, 256, Color.TRANSPARENT)
    engine.trajectorySnapConfig.snapEnabled = false
    val trajectory = engine.addVectorTrajectory(VectorTrajectoryObject(closed = false, nodes = mutableListOf(
        VectorTrajectoryNode(80f, 120f), VectorTrajectoryNode(180f, 120f),
    )))
    val ctrl = engine.vectorTrajectoryController
    ctrl.tool = VectorTrajectoryTool.TRANSFORM
    ctrl.showAuxiliaries = true
    fun drag(x: Float, y: Float, dx: Float, dy: Float) {
        ctrl.onDown(x, y, 1f, 1f)
        ctrl.onMove(x + dx * 0.5f, y + dy * 0.5f, 1f)
        // The overlay asks for bounds every frame while the trajectory is dragged.
        repeat(4) { ctrl.transformSelectionBounds() }
        ctrl.onMove(x + dx, y + dy, 1f)
        repeat(4) { ctrl.transformSelectionBounds() }
        ctrl.onUp(x + dx, y + dy)
    }
    drag(130f, 120f, 20f, 12f)
    check(trajectory.nodes.map { it.x to it.y } == listOf(100f to 132f, 200f to 132f)) {
        "First drag failed: ${trajectory.nodes.map { it.x to it.y }}"
    }
    drag(150f, 132f, 25f, -10f)
    check(trajectory.nodes.map { it.x to it.y } == listOf(125f to 122f, 225f to 122f)) {
        "Repeated drag failed: ${trajectory.nodes.map { it.x to it.y }}"
    }
    engine.selectVectorTrajectory(null)
    ctrl.onDown(175f, 122f, 1f, 1f)
    ctrl.onUp(175f, 122f)
    check(engine.selectedVectorTrajectoryId == trajectory.id) { "Trajectory not selectable after drag" }
    drag(175f, 122f, 5f, 8f)
    check(trajectory.nodes.map { it.x to it.y } == listOf(130f to 130f, 230f to 130f)) {
        "Drag after reselect failed: ${trajectory.nodes.map { it.x to it.y }}"
    }
    // A drawn (stroked) trajectory must remain selectable and draggable too.
    engine.vectorTrajectories.clear()
    val canvasTrajectory = VectorTrajectoryObject(closed = false, nodes = mutableListOf(
        VectorTrajectoryNode(80f, 120f), VectorTrajectoryNode(180f, 120f),
    ))
    engine.vectorTrajectories.add(canvasTrajectory)
    engine.selectVectorTrajectory(null)
    val view = EsenhoCanvasView(context).apply {
        this.engine = engine
        setSize(256, 256)
        onSizeChanged(256, 256, 0, 0)
        transformMatrix.reset()
        updateInverseMatrix()
    }
    repeat(2) { round ->
        val x = 130f + round * 30f
        view.onTouchEvent(MotionEvent(MotionEvent.ACTION_DOWN, x, 120f))
        view.onTouchEvent(MotionEvent(MotionEvent.ACTION_MOVE, x + 15f, 120f))
        view.onTouchEvent(MotionEvent(MotionEvent.ACTION_MOVE, x + 30f, 120f))
        view.onTouchEvent(MotionEvent(MotionEvent.ACTION_UP, x + 30f, 120f))
    }
    check(engine.vectorTrajectories.single().nodes.map { it.x } == listOf(140f, 240f)) {
        "Canvas repeated drag failed: ${engine.vectorTrajectories.single().nodes.map { it.x }}"
    }
    engine.selectVectorTrajectory(null)
    view.onTouchEvent(MotionEvent(MotionEvent.ACTION_DOWN, 190f, 120f))
    view.onTouchEvent(MotionEvent(MotionEvent.ACTION_UP, 190f, 120f))
    check(engine.selectedVectorTrajectoryId == engine.vectorTrajectories.single().id) { "Canvas pick after drag failed" }
}

private fun overlappingTransformHandleRegression() {
    val picker = OverlappingHandlePicker<String>()
    val overlapping = listOf(
        "top-left" to PointF(20f, 20f),
        "bottom-right" to PointF(20f, 20f),
    )
    check(picker.choose(20f, 20f, 12f, overlapping) == "top-left")
    check(picker.choose(20f, 20f, 12f, overlapping) == "bottom-right") {
        "Repeated tap did not select the other coincident transform handle"
    }
}

private fun nodeHitRegression(engine: EsenhoEngine) {
    val ctrl = engine.vectorTrajectoryController
    val prevSnap = engine.trajectorySnapConfig.snapEnabled
    engine.trajectorySnapConfig.snapEnabled = false
    try {
        val trajectory = engine.addVectorTrajectory(VectorTrajectoryObject(nodes = mutableListOf(
            VectorTrajectoryNode(100f, 100f, inX = 80f, outX = 120f, type = VectorTrajectoryNodeType.SMOOTH),
            VectorTrajectoryNode(110f, 100f),
        )))
        ctrl.tool = VectorTrajectoryTool.NODES
        ctrl.clearNodeSelection()
        ctrl.onDown(109f, 100f, 1f, 1f)
        ctrl.onUp(109f, 100f)
        check(ctrl.selectedNodeIndex == 1) { "Nearby handle stole an anchor selection" }
        ctrl.clearNodeSelection()
        ctrl.onDown(120f, 100f, 1f, 1f)
        ctrl.onMove(126f, 100f, 1f)
        ctrl.onUp(126f, 100f)
        check(trajectory.nodes[0].outX == 126f) { "Visible handle could not be dragged" }

        try {
            HandleMetrics.density = 3f
            ctrl.clearNodeSelection()
            ctrl.onDown(104f, 100f, 1f, 16f)
            ctrl.onUp(104f, 100f)
            check(ctrl.selectedNodeIndex == -1) { "Hit area grew with high zoom" }
            ctrl.clearNodeSelection()
            ctrl.onDown(300f, 100f, 1f, 0.05f)
            ctrl.onUp(300f, 100f)
            check(ctrl.selectedNodeIndex == 1) { "Hit area shrank when zoomed out" }
        } finally {
            HandleMetrics.density = 1f
        }
    } finally {
        engine.trajectorySnapConfig.snapEnabled = prevSnap
    }
}

private fun renameRegression(context: Context) {
    val engine = EsenhoEngine(context, 64, 64)
    val firstLayerId = engine.activeLayerIndex
    val originalLayerName = engine.layers.first { it.id == firstLayerId }.name
    engine.selectRect(4, 4, 12, 12)
    check(engine.fillSelection(Color.rgb(20, 90, 200)))
    engine.clearSelection()
    val secondLayerId = engine.addLayer()
    val secondLayerName = engine.layers.first { it.id == secondLayerId }.name
    val trajectory = engine.addVectorTrajectory(VectorTrajectoryObject.rectangle(24f, 24f, 16f, 16f, "Trajetória original"))
    val otherTrajectory = engine.addVectorTrajectory(VectorTrajectoryObject.ellipse(40f, 40f, 8f, 8f, "Outra trajetória"))
    val geometry = trajectory.toJson().also { it.remove("name") }.toString()
    val layerOrder = engine.layers.map { it.id }

    engine.renameLayer(firstLayerId, "  Esboço à lápis  ")
    check(engine.layers.first { it.id == firstLayerId }.name == "Esboço à lápis")
    check(engine.layers.first { it.id == secondLayerId }.name == secondLayerName)
    check(engine.activeLayerIndex == secondLayerId) { "Rename changed the active layer" }
    engine.syncLayers()
    check(engine.layers.first { it.id == firstLayerId }.name == "Esboço à lápis")
    check(engine.undo())
    check(engine.layers.first { it.id == firstLayerId }.name == originalLayerName)
    check(engine.redo())
    check(engine.layers.first { it.id == firstLayerId }.name == "Esboço à lápis")

    val revision = engine.vectorTrajectoriesRevision
    engine.renameVectorTrajectory(trajectory.id, "  Contorno do coração  ")
    check(engine.vectorTrajectories.first { it.id == trajectory.id }.name == "Contorno do coração")
    check(engine.vectorTrajectoriesRevision > revision)
    check(engine.selectedVectorTrajectoryId == otherTrajectory.id) { "Rename changed the selected trajectory" }
    check(engine.vectorTrajectories.first { it.id == otherTrajectory.id }.name == "Outra trajetória")
    check(engine.vectorTrajectories.first { it.id == trajectory.id }.toJson().also { it.remove("name") }.toString() == geometry) {
        "Rename changed vector geometry or settings"
    }
    check(engine.undo())
    check(engine.vectorTrajectories.first { it.id == trajectory.id }.name == "Trajetória original")
    val undoToken = EsenhoNativeBridge.nativePeekUndoToken()
    val redoToken = EsenhoNativeBridge.nativePeekRedoToken()
    val noOpRevision = engine.vectorTrajectoriesRevision
    for (name in listOf("", " \t\n", "  Trajetória original  ")) engine.renameVectorTrajectory(trajectory.id, name)
    for (name in listOf("", " \t\n", "  Esboço à lápis  ")) engine.renameLayer(firstLayerId, name)
    engine.renameVectorTrajectory("missing-trajectory", "Nome")
    engine.renameLayer(-1, "Nome")
    check(EsenhoNativeBridge.nativePeekUndoToken() == undoToken)
    check(EsenhoNativeBridge.nativePeekRedoToken() == redoToken)
    check(engine.vectorTrajectoriesRevision == noOpRevision) { "Invalid or unchanged name created an edit" }
    check(engine.redo())
    check(engine.vectorTrajectories.first { it.id == trajectory.id }.name == "Contorno do coração")
    check(engine.layers.map { it.id } == layerOrder)

    val savedNames = engine.layers.map { it.name }
    val archive = java.io.ByteArrayOutputStream().also { EsenhoProjectIO.save(engine, it) }.toByteArray()
    EsenhoProjectIO.load(engine, archive.inputStream())
    check(engine.layers.map { it.name } == savedNames) { "Project lost renamed layers" }
    check(engine.vectorTrajectories.first { it.id == trajectory.id }.name == "Contorno do coração") { "Project lost renamed trajectory" }
    check(engine.vectorTrajectories.first { it.id == trajectory.id }.toJson().also { it.remove("name") }.toString() == geometry)
    check(engine.selectedVectorTrajectoryId == otherTrajectory.id)
    check(engine.getRenderBitmap()!!.getPixel(8, 8) == Color.rgb(20, 90, 200)) { "Rename changed layer pixels" }
    println("Rename regression test: stable targets, validation, undo/redo and project round trip OK")
}

private fun folderGroupingRegression(context: Context) {
    val engine = EsenhoEngine(context, 96, 96)
    val layerId = engine.addLayer()
    val insideTrajectory = engine.addVectorTrajectory(VectorTrajectoryObject.rectangle(30f, 30f, 20f, 20f, "Dentro"))
    val otherTrajectory = engine.addVectorTrajectory(VectorTrajectoryObject.ellipse(60f, 60f, 10f, 10f, "Fora"))
    val root = engine.editRasterGroups { engine.createRasterLayerGroup("Personagem") }
    val child = engine.editRasterGroups {
        engine.createRasterLayerGroup("Rosto").also { engine.nestRasterLayerGroup(it.id, root.id) }
    }
    engine.editRasterGroups {
        engine.moveLayerToRasterGroup(layerId, root.id)
        engine.moveVectorTrajectoryToRasterGroup(insideTrajectory.id, child.id)
    }
    check(engine.rasterLayerGroups[root.id]?.layerIds == listOf(layerId))
    check(engine.rasterLayerGroups[child.id]?.vectorTrajectoryIds == listOf(insideTrajectory.id))
    check(engine.isVectorTrajectoryVisible(insideTrajectory.id) && engine.isVectorTrajectoryVisible(otherTrajectory.id))
    check(engine.rasterLayerGroups.values.none { otherTrajectory.id in it.vectorTrajectoryIds })

    engine.editRasterGroups { engine.moveVectorTrajectoryToRasterGroup(insideTrajectory.id, root.id) }
    check(insideTrajectory.id in engine.rasterLayerGroups[root.id]!!.vectorTrajectoryIds)
    check(engine.undo())
    check(insideTrajectory.id in engine.rasterLayerGroups[child.id]!!.vectorTrajectoryIds) {
        "Undo failed to restore trajectory folder membership"
    }
    check(engine.redo())
    check(insideTrajectory.id in engine.rasterLayerGroups[root.id]!!.vectorTrajectoryIds)
    engine.editRasterGroups { engine.moveVectorTrajectoryToRasterGroup(insideTrajectory.id, child.id) }

    engine.editRasterGroups { engine.toggleRasterLayerGroupVisibility(root.id) }
    check(!engine.isVectorTrajectoryVisible(insideTrajectory.id)) { "Hidden parent folder did not hide nested trajectory" }
    check(engine.isVectorTrajectoryVisible(otherTrajectory.id)) { "Folder visibility leaked onto unrelated trajectory" }
    check(engine.undo() && engine.isVectorTrajectoryVisible(insideTrajectory.id))
    check(engine.redo() && !engine.isVectorTrajectoryVisible(insideTrajectory.id))
    check(engine.undo())

    check(engine.removeVectorTrajectory(insideTrajectory.id))
    check(insideTrajectory.id !in engine.rasterLayerGroups[child.id]!!.vectorTrajectoryIds)
    check(engine.undo())
    check(engine.vectorTrajectories.any { it.id == insideTrajectory.id })
    check(insideTrajectory.id in engine.rasterLayerGroups[child.id]!!.vectorTrajectoryIds) {
        "Undoing trajectory deletion failed to restore its folder"
    }
    check(engine.redo())
    check(engine.vectorTrajectories.none { it.id == insideTrajectory.id })
    check(insideTrajectory.id !in engine.rasterLayerGroups[child.id]!!.vectorTrajectoryIds)
    check(engine.undo())

    val archive = java.io.ByteArrayOutputStream().also { EsenhoProjectIO.save(engine, it) }.toByteArray()
    EsenhoProjectIO.load(engine, archive.inputStream())
    check(engine.rasterLayerGroups[root.id]?.layerIds?.contains(layerId) == true)
    check(engine.rasterLayerGroups[child.id]?.vectorTrajectoryIds?.contains(insideTrajectory.id) == true)
    check(engine.isVectorTrajectoryVisible(insideTrajectory.id))
    println("Folder regression test: layers, trajectories, nesting, visibility, history and project round trip OK")
}

private fun nodeHandleAngleRegression(engine: EsenhoEngine) {
    val ctrl = engine.vectorTrajectoryController
    val trajectory = engine.addVectorTrajectory(VectorTrajectoryObject(
        closed = false,
        nodes = mutableListOf(VectorTrajectoryNode(80f, 20f), VectorTrajectoryNode(80f, 80f), VectorTrajectoryNode(80f, 140f)),
    ))
    ctrl.tool = VectorTrajectoryTool.NODES
    ctrl.selectAllNodes()
    ctrl.setSelectedNodeType(VectorTrajectoryNodeType.SMOOTH)
    for (node in trajectory.nodes) {
        check(kotlin.math.abs(node.inX - node.x) < 0.001f && kotlin.math.abs(node.outX - node.x) < 0.001f) {
            "New handles must follow a vertical path, not the horizontal axis"
        }
        check(node.inY < node.y && node.outY > node.y)
    }
    check(engine.undo())
    check(engine.selectedVectorTrajectory()!!.nodes.all { it.type == VectorTrajectoryNodeType.CORNER && it.inY == it.y })
    check(engine.redo())
    check(engine.selectedVectorTrajectory()!!.nodes.all { it.outY > it.y })

    val compound = engine.addVectorTrajectory(VectorTrajectoryObject(
        nodes = mutableListOf(VectorTrajectoryNode(20f, 20f), VectorTrajectoryNode(140f, 20f)),
        subPaths = mutableListOf(VectorTrajectoryContour(mutableListOf(
            VectorTrajectoryNode(60f, 40f), VectorTrajectoryNode(60f, 100f), VectorTrajectoryNode(60f, 160f),
        ))),
    ))
    ctrl.selectAllNodes()
    ctrl.setSelectedNodeType(VectorTrajectoryNodeType.SYMMETRIC)
    for (node in compound.subPaths.single().nodes) {
        check(kotlin.math.abs(node.outX - node.x) < 0.001f && node.outY > node.y) {
            "Handle angle used a different contour's neighbors"
        }
    }

    val closed = engine.addVectorTrajectory(VectorTrajectoryObject(
        nodes = mutableListOf(VectorTrajectoryNode(80f, 80f), VectorTrajectoryNode(140f, 140f), VectorTrajectoryNode(20f, 20f)),
    ))
    ctrl.clearNodeSelection()
    ctrl.selectedNodeIndex = 0
    ctrl.setSelectedNodeType(VectorTrajectoryNodeType.SMOOTH)
    val node = closed.nodes.first()
    check(node.outX > node.x && node.outY > node.y && node.inX < node.x && node.inY < node.y) {
        "Closed contour must wrap its neighbors when creating handles"
    }
    check(kotlin.math.abs((node.outX - node.x) - (node.outY - node.y)) < 0.001f)
    val handles = listOf(node.inX, node.inY, node.outX, node.outY)
    ctrl.setSelectedNodeType(VectorTrajectoryNodeType.SYMMETRIC)
    check(listOf(node.inX, node.inY, node.outX, node.outY).zip(handles).all { (actual, expected) ->
        kotlin.math.abs(actual - expected) < 0.001f
    }) { "Conversion rotated existing handles" }

    val isolated = engine.addVectorTrajectory(VectorTrajectoryObject(nodes = mutableListOf(VectorTrajectoryNode(80f, 80f))))
    ctrl.selectAllNodes()
    ctrl.setSelectedNodeType(VectorTrajectoryNodeType.SMOOTH)
    check(isolated.nodes.single().outX.isFinite() && isolated.nodes.single().outY.isFinite())
}

private fun directTouchNodeTypeRegression(engine: EsenhoEngine, context: Context) {
    val trajectoryId = engine.addVectorTrajectory(VectorTrajectoryObject(
        closed = false,
        nodes = mutableListOf(VectorTrajectoryNode(100f, 30f), VectorTrajectoryNode(100f, 100f), VectorTrajectoryNode(100f, 170f)),
    )).id
    val ctrl = engine.vectorTrajectoryController
    ctrl.tool = VectorTrajectoryTool.NODES
    ctrl.clearNodeSelection()
    val view = EsenhoCanvasView(context).apply {
        this.engine = engine
        setSize(200, 200)
        onSizeChanged(200, 200, 0, 0)
        transformMatrix.reset()
        updateInverseMatrix()
    }
    fun tap(x: Float = 100f, y: Float = 100f, toolType: Int = MotionEvent.TOOL_TYPE_FINGER) {
        view.onTouchEvent(MotionEvent(MotionEvent.ACTION_DOWN, x, y, toolType = toolType))
        view.onTouchEvent(MotionEvent(MotionEvent.ACTION_UP, x, y, toolType = toolType))
    }
    fun trajectory() = engine.vectorTrajectories.first { it.id == trajectoryId }

    val original = trajectory().toJson().toString()
    val beforeSelection = EsenhoNativeBridge.nativePeekUndoToken()
    tap()
    check(ctrl.selectedNodeIndices == setOf(1))
    check(trajectory().toJson().toString() == original) { "First direct touch must only select" }
    check(EsenhoNativeBridge.nativePeekUndoToken() == beforeSelection)
    tap()
    check(trajectory().nodes[1].type == VectorTrajectoryNodeType.SMOOTH) { "Second direct touch must cycle the selected node type" }
    check(trajectory().nodes[1].outY > 100f && kotlin.math.abs(trajectory().nodes[1].outX - 100f) < 0.001f)
    check(engine.undo())
    check(trajectory().toJson().toString() == original) { "Touch type change was not undoable" }
    check(engine.redo())
    check(trajectory().nodes[1].type == VectorTrajectoryNodeType.SMOOTH)

    // History restoration clears node selection; selecting again must not cycle.
    tap()
    check(trajectory().nodes[1].type == VectorTrajectoryNodeType.SMOOTH)
    for (expected in listOf(VectorTrajectoryNodeType.SYMMETRIC, VectorTrajectoryNodeType.LINEAR, VectorTrajectoryNodeType.CORNER)) {
        tap()
        check(trajectory().nodes[1].type == expected) { "Direct touch skipped a node type" }
    }
    check(trajectory().nodes[1].inY < 100f && trajectory().nodes[1].outY > 100f) {
        "Cycling from no handles to Angular must restore editable handles"
    }
    for (input in listOf(MotionEvent.TOOL_TYPE_MOUSE, MotionEvent.TOOL_TYPE_STYLUS)) {
        repeat(3) { tap(toolType = input) }
        check(trajectory().nodes[1].type == VectorTrajectoryNodeType.CORNER) { "Non-touch input cycled node type" }
    }

    val beforeDrag = trajectory().toJson().toString()
    view.onTouchEvent(MotionEvent(MotionEvent.ACTION_DOWN, 100f, 100f, toolType = MotionEvent.TOOL_TYPE_FINGER))
    view.onTouchEvent(MotionEvent(MotionEvent.ACTION_MOVE, 110f, 100f, toolType = MotionEvent.TOOL_TYPE_FINGER))
    view.onTouchEvent(MotionEvent(MotionEvent.ACTION_UP, 110f, 100f, toolType = MotionEvent.TOOL_TYPE_FINGER))
    check(trajectory().nodes[1].type == VectorTrajectoryNodeType.CORNER && trajectory().nodes[1].x == 110f) {
        "Dragging a selected node must not cycle its type"
    }
    check(engine.undo())
    check(trajectory().toJson().toString() == beforeDrag)
    tap()
    val beforeCancel = trajectory().toJson().toString()
    view.onTouchEvent(MotionEvent(MotionEvent.ACTION_DOWN, 100f, 100f, toolType = MotionEvent.TOOL_TYPE_FINGER))
    view.onTouchEvent(MotionEvent(MotionEvent.ACTION_CANCEL, 100f, 100f, toolType = MotionEvent.TOOL_TYPE_FINGER))
    view.onTouchEvent(MotionEvent(MotionEvent.ACTION_UP, 100f, 100f, toolType = MotionEvent.TOOL_TYPE_FINGER))
    check(trajectory().toJson().toString() == beforeCancel) { "Cancelled tap cycled node type" }

    ctrl.selectAllNodes()
    val beforeMulti = trajectory().toJson().toString()
    val beforeMultiToken = EsenhoNativeBridge.nativePeekUndoToken()
    tap()
    tap(y = 130f)
    check(ctrl.selectedNodeIndices.size == 3)
    check(trajectory().toJson().toString() == beforeMulti) { "Touch on multi-selection cycled node type" }
    check(EsenhoNativeBridge.nativePeekUndoToken() == beforeMultiToken)
    ctrl.nodeAdditiveSelect = true
    tap()
    check(1 !in ctrl.selectedNodeIndices && ctrl.selectedNodeIndices.size == 2)
    check(trajectory().toJson().toString() == beforeMulti) { "Additive touch cycled node type" }
    ctrl.nodeAdditiveSelect = false

    ctrl.tool = VectorTrajectoryTool.PEN
    ctrl.penTrajectoryId = trajectoryId
    repeat(2) { tap() }
    check(trajectory().toJson().toString() == beforeMulti) { "Pen touch changed an existing node" }
    ctrl.finishPen()
}

private fun newNodeTypeRegression(engine: EsenhoEngine) {
    val ctrl = engine.vectorTrajectoryController
    ctrl.tool = VectorTrajectoryTool.PEN
    ctrl.onDown(30f, 30f, 1f, 1f)
    ctrl.onMove(60f, 60f, 1f)
    ctrl.onUp(60f, 60f)
    ctrl.onDown(190f, 30f, 1f, 1f)
    ctrl.onUp(190f, 30f)
    ctrl.finishPen()
    val pen = engine.selectedVectorTrajectory()!!.nodes
    check(pen.size == 2 && pen.all { it.type == VectorTrajectoryNodeType.CORNER })
    check(pen.first().inY < pen.first().y && pen.first().outY > pen.first().y)

    ctrl.tool = VectorTrajectoryTool.NODES
    ctrl.clearNodeSelection()
    check(ctrl.insertMidpointNode())
    val inserted = pen[1]
    check(inserted.type == VectorTrajectoryNodeType.CORNER && inserted.inX < inserted.x && inserted.outX > inserted.x)

    val drawSettings = ctrl.drawSettings
    try {
        // Keep this three-point node-type fixture independent of stabilization and snapping.
        ctrl.drawSettings = drawSettings.copy(stabilization = 0f)
        ctrl.tool = VectorTrajectoryTool.DRAW
        ctrl.onDown(30f, 210f, 1f, 1f)
        ctrl.onMove(110f, 150f, 1f)
        ctrl.onMove(190f, 210f, 1f)
        ctrl.onUp(190f, 210f)
        val stroke = engine.selectedVectorTrajectory()!!.nodes
        check(stroke.size == 3 && stroke.all { it.type == VectorTrajectoryNodeType.CORNER })
        check(stroke[1].inX < stroke[1].x && stroke[1].outX > stroke[1].x)
    } finally {
        ctrl.drawSettings = drawSettings
    }
}

private fun penHandleModifierRegression(engine: EsenhoEngine, context: Context) {
    val ctrl = engine.vectorTrajectoryController
    ctrl.tool = VectorTrajectoryTool.PEN
    ctrl.finishPen()
    val view = EsenhoCanvasView(context).apply {
        this.engine = engine
        setSize(256, 256)
        onSizeChanged(256, 256, 0, 0)
        transformMatrix.reset()
        updateInverseMatrix()
    }
    fun mouse(action: Int, x: Int, y: Int, alt: Boolean = false) {
        val modifiers = (if (action == MouseEvent.MOUSE_RELEASED) 0 else InputEvent.BUTTON1_DOWN_MASK) or
            (if (alt) InputEvent.ALT_DOWN_MASK else 0)
        view.dispatchEvent(MouseEvent(view, action, 0L, modifiers, x, y, 1, false,
            if (action == MouseEvent.MOUSE_DRAGGED) MouseEvent.NOBUTTON else MouseEvent.BUTTON1))
    }
    fun touch(action: Int, x: Float, y: Float, second: Boolean = false, index: Int = 0) {
        view.onTouchEvent(MotionEvent(action, x, y, toolType = MotionEvent.TOOL_TYPE_FINGER,
            secondPointer = if (second) 230f to 230f else null, actionIndex = index))
    }
    fun node() = engine.selectedVectorTrajectory()!!.nodes.last()
    mouse(MouseEvent.MOUSE_PRESSED, 20, 120)
    mouse(MouseEvent.MOUSE_DRAGGED, 50, 120, alt = true)
    check(node().inX == 20f && node().outX == 50f) { "Alt must only pull the outgoing handle: ${node()}" }
    mouse(MouseEvent.MOUSE_DRAGGED, 20, 150)
    check(node().inY == 90f && node().outY == 150f) { "Releasing Alt must restore mirroring" }
    mouse(MouseEvent.MOUSE_DRAGGED, 20, 120, alt = true)
    check(node().inY == 90f && node().outY == 120f) { "Retracting the outgoing handle moved the incoming one" }
    mouse(MouseEvent.MOUSE_RELEASED, 20, 120)
    val before = engine.selectedVectorTrajectory()!!.toJson().toString()
    touch(MotionEvent.ACTION_DOWN, 120f, 120f)
    touch(MotionEvent.ACTION_MOVE, 150f, 120f)
    touch(MotionEvent.ACTION_POINTER_DOWN, 150f, 120f, true, 1)
    touch(MotionEvent.ACTION_MOVE, 120f, 160f, true)
    touch(MotionEvent.ACTION_POINTER_UP, 120f, 160f, true, 0)
    touch(MotionEvent.ACTION_UP, 230f, 230f)
    check(node().type == VectorTrajectoryNodeType.CORNER && node().inX == 90f && node().inY == 120f)
    check(node().outX == 120f && node().outY == 160f)
    val after = engine.selectedVectorTrajectory()!!.toJson().toString()
    check(engine.undo() && engine.selectedVectorTrajectory()!!.toJson().toString() == before)
    check(engine.redo() && engine.selectedVectorTrajectory()!!.toJson().toString() == after)
    ctrl.penTrajectoryId = engine.selectedVectorTrajectory()!!.id
    touch(MotionEvent.ACTION_DOWN, 200f, 120f)
    touch(MotionEvent.ACTION_MOVE, 230f, 120f)
    touch(MotionEvent.ACTION_POINTER_DOWN, 230f, 120f, true, 1)
    touch(MotionEvent.ACTION_MOVE, 200f, 150f, true)
    touch(MotionEvent.ACTION_POINTER_UP, 200f, 150f, true, 1)
    touch(MotionEvent.ACTION_MOVE, 200f, 160f)
    check(node().inY == 80f && node().outY == 160f)
    touch(MotionEvent.ACTION_MOVE, 200f, 120f)
    check(node().inY == 120f && node().outY == 120f)
    touch(MotionEvent.ACTION_CANCEL, 200f, 120f)
    check(engine.selectedVectorTrajectory()!!.toJson().toString() == after)

    engine.trajectorySnapConfig.snapEnabled = true
    touch(MotionEvent.ACTION_DOWN, 200f, 120f)
    touch(MotionEvent.ACTION_MOVE, 201f, 120f)
    touch(MotionEvent.ACTION_POINTER_DOWN, 201f, 120f, true, 1)
    check(engine.selectedVectorTrajectory()!!.toJson().toString() == after) { "Pinching before a pen drag must cancel the provisional node" }
    touch(MotionEvent.ACTION_CANCEL, 201f, 120f)

    touch(MotionEvent.ACTION_DOWN, 200f, 120f)
    touch(MotionEvent.ACTION_MOVE, 230f, 120f)
    val incoming = node().inX to node().inY
    touch(MotionEvent.ACTION_POINTER_DOWN, 230f, 120f, true, 1)
    touch(MotionEvent.ACTION_MOVE, 200f, 160f, true)
    check(node().inX to node().inY == incoming && node().outY > node().y) { "Snapping moved the fixed handle" }
    touch(MotionEvent.ACTION_CANCEL, 200f, 160f)
    check(engine.selectedVectorTrajectory()!!.toJson().toString() == after)
    ctrl.finishPen()
}

private fun angularNodeRegression(engine: EsenhoEngine) {
    val ctrl = engine.vectorTrajectoryController
    val trajectory = engine.addVectorTrajectory(VectorTrajectoryObject(
        closed = false,
        nodes = mutableListOf(VectorTrajectoryNode(80f, 20f), VectorTrajectoryNode(80f, 80f), VectorTrajectoryNode(80f, 140f)),
    ))
    ctrl.tool = VectorTrajectoryTool.NODES
    ctrl.clearNodeSelection()
    ctrl.selectedNodeIndex = 1
    ctrl.selectedNodeIndices.add(1)
    ctrl.setSelectedNodeType(VectorTrajectoryNodeType.LINEAR)
    ctrl.setSelectedNodeType(VectorTrajectoryNodeType.CORNER)
    val node = trajectory.nodes[1]
    check(node.type == VectorTrajectoryNodeType.CORNER && node.inY < node.y && node.outY > node.y) {
        "Angular conversion must create handles aligned with the path"
    }
    val incoming = node.inX to node.inY
    val beforeDrag = trajectory.toJson().toString()
    ctrl.onDown(node.outX, node.outY, 1f, 1f)
    ctrl.onMove(node.outX + 12f, node.outY + 5f, 1f)
    ctrl.onUp(node.outX, node.outY)
    check(node.inX to node.inY == incoming) { "Angular handles must move independently" }
    check(node.type == VectorTrajectoryNodeType.CORNER && node.outX > node.x)
    check(engine.undo())
    check(engine.selectedVectorTrajectory()!!.toJson().toString() == beforeDrag)
    check(engine.undo())
    check(engine.selectedVectorTrajectory()!!.nodes[1].type == VectorTrajectoryNodeType.LINEAR)
    check(engine.redo())
    check(engine.selectedVectorTrajectory()!!.nodes[1].type == VectorTrajectoryNodeType.CORNER)
}

private fun nodeMarkerRegression(context: Context) {
    val engine = EsenhoEngine(context, 256, 256)
    val trajectory = engine.addVectorTrajectory(VectorTrajectoryObject(nodes = mutableListOf(VectorTrajectoryNode(128f, 128f))))
    engine.vectorTrajectoryController.apply {
        tool = VectorTrajectoryTool.NODES
        selectedNodeIndex = 0
        selectedNodeIndices.add(0)
    }
    val view = EsenhoCanvasView(context).apply {
        this.engine = engine
        setSize(256, 256)
        onSizeChanged(256, 256, 0, 0)
        transformMatrix.reset()
        updateInverseMatrix()
    }
    val density = HandleMetrics.density
    try {
        HandleMetrics.density = 2f
        fun render(type: VectorTrajectoryNodeType): Bitmap {
            trajectory.nodes.single().type = type
            return Bitmap(256, 256).also { view.onDraw(Canvas(it)) }
        }
        val corner = render(VectorTrajectoryNodeType.CORNER)
        val linear = render(VectorTrajectoryNodeType.LINEAR)
        val smooth = render(VectorTrajectoryNodeType.SMOOTH)
        val symmetric = render(VectorTrajectoryNodeType.SYMMETRIC)
        check(corner.getPixel(128, 110) != Color.WHITE && corner.getPixel(128, 142) == Color.WHITE) {
            "Angular marker must be a triangle"
        }
        check(linear.getPixel(138, 138) != Color.WHITE && linear.getPixel(128, 138) == Color.WHITE) {
            "No-handles marker must be an X"
        }
        for (circle in listOf(smooth, symmetric)) {
            check(circle.getPixel(128, 110) == Color.WHITE && circle.getPixel(128, 142) != Color.WHITE) {
                "Smooth and symmetric markers must be round"
            }
        }
        check(symmetric.getPixel(133, 128) != smooth.getPixel(133, 128)) {
            "Symmetric marker must have an inner ring distinct from the smooth marker"
        }
    } finally {
        HandleMetrics.density = density
    }
}

private fun virtualMouseSelectionRegression(engine: EsenhoEngine, context: Context) {
    val trajectory = engine.addVectorTrajectory(VectorTrajectoryObject(nodes = mutableListOf(VectorTrajectoryNode(100f, 100f))))
    val ctrl = engine.vectorTrajectoryController
    ctrl.tool = VectorTrajectoryTool.NODES
    ctrl.clearNodeSelection()
    val view = EsenhoCanvasView(context).apply {
        this.engine = engine
        setSize(200, 200)
        onSizeChanged(200, 200, 0, 0)
        transformMatrix.reset()
        updateInverseMatrix()
        virtualMouseEnabled = true
    }
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    view.setVirtualMouseButton(true)
    view.setVirtualMouseButton(false)
    check(ctrl.selectedNodeIndex == 0)
    check(trajectory.nodes.single().type == VectorTrajectoryNodeType.CORNER)
    check(EsenhoNativeBridge.nativePeekUndoToken() == token) { "Virtual mouse selection mutated the document" }
    repeat(3) {
        view.setVirtualMouseButton(true)
        view.setVirtualMouseButton(false)
    }
    check(trajectory.nodes.single().type == VectorTrajectoryNodeType.CORNER) { "Repeated virtual mouse clicks cycled node type" }
    check(EsenhoNativeBridge.nativePeekUndoToken() == token)
    ctrl.nodeAdditiveSelect = true
    view.setVirtualMouseButton(true)
    view.setVirtualMouseButton(false)
    check(ctrl.selectedNodeIndices.isEmpty()) { "Additive tap did not deselect the node" }
    ctrl.nodeAdditiveSelect = false
}

private fun layerDragRegression() {
    val drag = LayerReorderDrag()
    drag.start(200f)
    check(drag.move(239f, 40f) == 0)
    check(drag.move(240f, 40f) == 1)
    // Reordering moves the row, not the finger's root coordinate.
    repeat(5) { check(drag.move(240f, 40f) == 0) }
    check(drag.move(280f, 40f) == 1)
    check(drag.move(240f, 40f) == -1)
    drag.start(200f)
    check(drag.move(120f, 40f) == -2)
}
