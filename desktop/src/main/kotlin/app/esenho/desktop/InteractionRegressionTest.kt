package app.esenho.desktop

import app.esenho.desktop.graphics.*
import app.esenho.desktop.platform.Context
import app.esenho.desktop.platform.MotionEvent
import app.esenho.nativeengine.*
import app.esenho.ui.EsenhoCanvasView
import app.esenho.ui.components.LayerReorderDrag

/** Regression checks for shared Android/desktop vector and transform interactions. */
fun interactionRegressionTest(context: Context) {
    val engine = EsenhoEngine(context, 256, 256)
    val guide = engine.addVectorGuide(VectorGuideObject.rectangle(128f, 128f, 160f, 160f, "Selection"))
    val ctrl = engine.vectorGuideController
    ctrl.tool = VectorGuideTool.NODES
    val original = guide.toJson().toString()
    val undoToken = EsenhoNativeBridge.nativePeekUndoToken()
    ctrl.onDown(48f, 48f, 1f, 1f)
    ctrl.onUp(48f, 48f)
    check(guide.toJson().toString() == original) { "Selecting a node changed its type or handles" }
    check(EsenhoNativeBridge.nativePeekUndoToken() == undoToken) { "Selection added a history entry" }

    ctrl.selectAllNodes()
    ctrl.onDown(128f, 128f, 1f, 1f)
    ctrl.onUp(128f, 128f)
    check(guide.toJson().toString() == original) { "Tapping a multi-node selection changed a node" }
    check(ctrl.selectedNodeIndices.size == 4)
    ctrl.onDown(128f, 128f, 1f, 1f)
    ctrl.onMove(138f, 140f, 1f)
    ctrl.onUp(138f, 140f)
    check(guide.nodes.first().x == 58f && guide.nodes.first().y == 60f)
    check(engine.undo())
    check(engine.selectedVectorGuide()!!.toJson().toString() == original)
    check(engine.redo())
    check(engine.selectedVectorGuide()!!.nodes.first().x == 58f)

    ctrl.tool = VectorGuideTool.PEN
    ctrl.penGuideId = guide.id
    val penGuide = engine.selectedVectorGuide()!!
    val existing = penGuide.nodes[1]
    val count = penGuide.nodes.size
    ctrl.onDown(existing.x, existing.y, 1f, 1f)
    ctrl.onUp(existing.x, existing.y)
    check(penGuide.nodes.size == count) { "Pen added a duplicate at an existing node" }
    check(existing.type == VectorGuideNodeType.CORNER)

    val smooth = penGuide.nodes.last().apply {
        type = VectorGuideNodeType.SMOOTH
        inX = x - 30f
        outX = x + 30f
    }
    val beforePenTap = penGuide.toJson().toString()
    ctrl.onDown(smooth.x, smooth.y, 1f, 1f)
    ctrl.onMove(smooth.x + 5f, smooth.y, 1f)
    ctrl.onUp(smooth.x + 5f, smooth.y)
    check(penGuide.toJson().toString() == beforePenTap) { "Pen selection changed existing handles" }

    ctrl.tool = VectorGuideTool.NODES
    ctrl.clearNodeSelection()
    ctrl.onDown(smooth.x, smooth.y, 1f, 1f)
    ctrl.onUp(smooth.x, smooth.y)
    ctrl.setSelectedNodeType(VectorGuideNodeType.LINEAR)
    check(smooth.inX == smooth.x && smooth.outX == smooth.x)
    check(smooth.inY == smooth.y && smooth.outY == smooth.y)
    val linearCopy = VectorGuideObject.fromJson(penGuide.toJson()).nodes.last()
    check(linearCopy.type == VectorGuideNodeType.LINEAR)
    check(engine.undo())
    check(engine.selectedVectorGuide()!!.nodes.last().type == VectorGuideNodeType.SMOOTH)
    check(engine.redo())
    check(engine.selectedVectorGuide()!!.nodes.last().type == VectorGuideNodeType.LINEAR)

    nodeHitRegression(engine)
    virtualMouseSelectionRegression(engine, context)

    ctrl.tool = VectorGuideTool.NONE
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
    println("Interaction regression test: node selection, multi-node drag, pen reuse and transform history OK")
}

private fun nodeHitRegression(engine: EsenhoEngine) {
    val ctrl = engine.vectorGuideController
    val guide = engine.addVectorGuide(VectorGuideObject(nodes = mutableListOf(
        VectorGuideNode(100f, 100f, inX = 80f, outX = 120f, type = VectorGuideNodeType.SMOOTH),
        VectorGuideNode(110f, 100f),
    )))
    ctrl.tool = VectorGuideTool.NODES
    ctrl.clearNodeSelection()
    ctrl.onDown(109f, 100f, 1f, 1f)
    ctrl.onUp(109f, 100f)
    check(ctrl.selectedNodeIndex == 1) { "Nearby handle stole an anchor selection" }
    ctrl.clearNodeSelection()
    ctrl.onDown(120f, 100f, 1f, 1f)
    ctrl.onMove(126f, 100f, 1f)
    ctrl.onUp(126f, 100f)
    check(guide.nodes[0].outX == 126f) { "Visible handle could not be dragged" }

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
}

private fun virtualMouseSelectionRegression(engine: EsenhoEngine, context: Context) {
    val guide = engine.addVectorGuide(VectorGuideObject(nodes = mutableListOf(VectorGuideNode(100f, 100f))))
    val ctrl = engine.vectorGuideController
    ctrl.tool = VectorGuideTool.NODES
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
    check(guide.nodes.single().type == VectorGuideNodeType.CORNER)
    check(EsenhoNativeBridge.nativePeekUndoToken() == token) { "Virtual mouse selection mutated the document" }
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
