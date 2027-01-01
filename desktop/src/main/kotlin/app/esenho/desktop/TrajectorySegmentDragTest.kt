package app.esenho.desktop

import app.esenho.desktop.graphics.Color
import app.esenho.desktop.graphics.RectF
import app.esenho.nativeengine.*
import kotlin.math.abs
import kotlin.math.hypot

/** Dragging a curve segment deforms only that segment without jumps or anchor surprises. */
internal fun trajectorySegmentDragTest(engine: EsenhoEngine) {
    engine.createDocument(640, 480, Color.TRANSPARENT)
    engine.selectVectorTrajectory(null)
    engine.selectPreset(BrushPresetModel.fromJson(org.json.JSONObject()
        .put("name", "Segment drag test").put("id", "trajectory-segment-drag-test")), false)
    val snapEnabled = engine.trajectorySnapConfig.snapEnabled
    engine.trajectorySnapConfig.snapEnabled = false
    val ctrl = engine.vectorTrajectoryController
    ctrl.showAuxiliaries = true
    ctrl.nodeAdditiveSelect = false
    ctrl.trajectoryAdditiveSelect = false

    fun scene(trajectory: VectorTrajectoryObject): VectorTrajectoryObject {
        ctrl.onCancel()
        ctrl.tool = VectorTrajectoryTool.NODES
        engine.vectorTrajectories.clear()
        engine.vectorTrajectories.add(trajectory)
        engine.syncTrajectoryObjects()
        engine.selectVectorTrajectory(trajectory.id)
        ctrl.clearNodeSelection()
        return trajectory
    }
    fun current() = engine.vectorTrajectories.single()
    fun point(nodes: List<VectorTrajectoryNode>, index: Int, t: Float) =
        cubicPoint(nodes[index], nodes[(index + 1) % nodes.size], t)

    try {
        // Grab tracking at mid-segment: the curve point follows the finger exactly
        // while anchors stay put and both segment handles share the deformation.
        val open = scene(VectorTrajectoryObject(closed = false, nodes = mutableListOf(
            VectorTrajectoryNode(80f, 260f, outX = 160f, outY = 160f),
            VectorTrajectoryNode(400f, 260f, inX = 320f, inY = 360f),
        )))
        val openBefore = open.toJson().toString()
        val openBase = open.nodes.map { it.copy() }
        val grab = point(openBase, 0, .5f)
        check(hypot(grab.first - 240f, grab.second - 260f) < .01f)
        val token = EsenhoNativeBridge.nativePeekUndoToken()
        ctrl.onDown(grab.first, grab.second, 1f, 1f)
        ctrl.onMove(255f, 240f, 1f)
        val damage = RectF()
        check(ctrl.moveBounds(damage, -1) && damage.left <= 255f && damage.right >= 255f &&
            damage.top <= 240f && damage.bottom >= 240f) { "Segment drag emitted no local damage bounds" }
        ctrl.onMove(270f, 220f, 1f)
        val dragged = point(open.nodes, 0, .5f)
        check(hypot(dragged.first - 270f, dragged.second - 220f) < .05f) {
            "Grabbed point did not follow the finger: $dragged"
        }
        check(open.nodes[0].x == 80f && open.nodes[0].y == 260f &&
            open.nodes[1].x == 400f && open.nodes[1].y == 260f) { "Mid-segment drag moved an anchor" }
        check(open.nodes[0].outX != openBase[0].outX && open.nodes[1].inX != openBase[1].inX) {
            "Mid-segment drag did not adjust both segment handles"
        }
        check(open.nodes[0].type == VectorTrajectoryNodeType.CORNER &&
            open.nodes[1].type == VectorTrajectoryNodeType.CORNER)
        ctrl.onUp(270f, 220f)
        val openAfter = current().toJson().toString()
        check(openAfter != openBefore)
        check(engine.undo() && current().toJson().toString() == openBefore &&
            EsenhoNativeBridge.nativePeekUndoToken() == token) {
            "Segment drag did not undo in one history step"
        }
        check(engine.redo() && current().toJson().toString() == openAfter)

        // Cancel restores the exact pre-drag curve and consumes no history entry.
        val cancelTrajectory = scene(VectorTrajectoryObject(closed = false, nodes = mutableListOf(
            VectorTrajectoryNode(80f, 260f, outX = 160f, outY = 160f),
            VectorTrajectoryNode(400f, 260f, inX = 320f, inY = 360f),
        )))
        val cancelBefore = cancelTrajectory.toJson().toString()
        val cancelToken = EsenhoNativeBridge.nativePeekUndoToken()
        ctrl.onDown(240f, 260f, 1f, 1f)
        ctrl.onMove(280f, 210f, 1f)
        check(cancelTrajectory.toJson().toString() != cancelBefore)
        ctrl.onCancel()
        check(current().toJson().toString() == cancelBefore)
        check(EsenhoNativeBridge.nativePeekUndoToken() == cancelToken) { "Cancelled segment drag changed history" }

        // Corner nodes stay corners, and handles on the other side of each anchor
        // (belonging to neighboring segments) are untouched.
        val corners = scene(VectorTrajectoryObject(closed = false, nodes = mutableListOf(
            VectorTrajectoryNode(100f, 240f, inX = 60f, inY = 280f, outX = 180f, outY = 160f),
            VectorTrajectoryNode(420f, 240f, inX = 340f, inY = 320f, outX = 480f, outY = 200f),
        )))
        val cornersBase = corners.nodes.map { it.copy() }
        ctrl.onDown(260f, 240f, 1f, 1f)
        ctrl.onMove(280f, 210f, 1f)
        ctrl.onUp(280f, 210f)
        check(corners.nodes[0].type == VectorTrajectoryNodeType.CORNER &&
            corners.nodes[1].type == VectorTrajectoryNodeType.CORNER) { "Corner nodes changed type" }
        check(corners.nodes[0].inX == cornersBase[0].inX && corners.nodes[0].inY == cornersBase[0].inY &&
            corners.nodes[1].outX == cornersBase[1].outX && corners.nodes[1].outY == cornersBase[1].outY) {
            "Segment drag modified a handle outside the grabbed segment"
        }
        val cornerPoint = point(corners.nodes, 0, .5f)
        check(hypot(cornerPoint.first - 280f, cornerPoint.second - 210f) < .05f)

        // Closed trajectories drag the closing segment (last node -> first node) like any other.
        val closed = scene(VectorTrajectoryObject(closed = true, nodes = mutableListOf(
            VectorTrajectoryNode(120f, 140f),
            VectorTrajectoryNode(440f, 140f),
            VectorTrajectoryNode(440f, 360f),
            VectorTrajectoryNode(120f, 360f),
        )))
        val closedBefore = closed.toJson().toString()
        val closedBase = closed.nodes.map { it.copy() }
        val closedToken = EsenhoNativeBridge.nativePeekUndoToken()
        ctrl.onDown(120f, 250f, 1f, 1f)
        ctrl.onMove(105f, 260f, 1f)
        ctrl.onMove(90f, 270f, 1f)
        val closePoint = point(closed.nodes, 3, .5f)
        check(hypot(closePoint.first - 90f, closePoint.second - 270f) < .05f) {
            "Closing segment did not follow the drag: $closePoint"
        }
        ctrl.onUp(90f, 270f)
        check(closed.closed && closed.nodes[0].x == 120f && closed.nodes[0].y == 140f &&
            closed.nodes[3].x == 120f && closed.nodes[3].y == 360f)
        check(closed.nodes[1] == closedBase[1] && closed.nodes[2] == closedBase[2]) {
            "Closing segment drag changed an unrelated node"
        }
        check(closed.nodes[3].inX == closedBase[3].inX && closed.nodes[3].inY == closedBase[3].inY &&
            closed.nodes[0].outX == closedBase[0].outX && closed.nodes[0].outY == closedBase[0].outY) {
            "Closing segment drag changed handles outside the closing seam"
        }
        val closedAfter = current().toJson().toString()
        check(VectorTrajectoryObject.fromJson(current().toJson()).toJson().toString() == closedAfter) {
            "Segment drag broke trajectory serialization"
        }
        check(engine.undo() && current().toJson().toString() == closedBefore &&
            EsenhoNativeBridge.nativePeekUndoToken() == closedToken)

        // Smooth nodes keep collinear handles and preserve their other handle lengths.
        val smooth = scene(VectorTrajectoryObject(closed = false, nodes = mutableListOf(
            VectorTrajectoryNode(100f, 200f, inX = 70f, inY = 230f, outX = 160f, outY = 140f,
                type = VectorTrajectoryNodeType.SMOOTH),
            VectorTrajectoryNode(400f, 200f, inX = 340f, inY = 260f, outX = 460f, outY = 140f,
                type = VectorTrajectoryNodeType.SMOOTH),
        )))
        val smoothBase = smooth.nodes.map { it.copy() }
        ctrl.onDown(250f, 200f, 1f, 1f)
        ctrl.onMove(270f, 170f, 1f)
        ctrl.onUp(270f, 170f)
        check(smooth.nodes[0].type == VectorTrajectoryNodeType.SMOOTH &&
            smooth.nodes[1].type == VectorTrajectoryNodeType.SMOOTH)
        for (i in 0..1) {
            val n = smooth.nodes[i]
            val ix = n.inX - n.x; val iy = n.inY - n.y
            val ox = n.outX - n.x; val oy = n.outY - n.y
            check(abs(ix * oy - iy * ox) < .05f * hypot(ix, iy) * hypot(ox, oy)) {
                "Smooth node $i lost handle collinearity"
            }
            check(ix * ox + iy * oy < 0f) { "Smooth node $i handles flipped direction" }
        }
        check(abs(hypot(smooth.nodes[0].inX - smooth.nodes[0].x, smooth.nodes[0].inY - smooth.nodes[0].y) -
            hypot(smoothBase[0].inX - smoothBase[0].x, smoothBase[0].inY - smoothBase[0].y)) < .01f)
        check(abs(hypot(smooth.nodes[1].outX - smooth.nodes[1].x, smooth.nodes[1].outY - smooth.nodes[1].y) -
            hypot(smoothBase[1].outX - smoothBase[1].x, smoothBase[1].outY - smoothBase[1].y)) < .01f)
        val smoothPoint = point(smooth.nodes, 0, .5f)
        check(hypot(smoothPoint.first - 270f, smoothPoint.second - 170f) < .05f)

        // Near an endpoint the closest anchor absorbs the drag instead of
        // amplifying one handle past the stability cap.
        val straight = scene(VectorTrajectoryObject(closed = false, nodes = mutableListOf(
            VectorTrajectoryNode(100f, 300f),
            VectorTrajectoryNode(500f, 300f),
        )))
        val straightBase = straight.nodes.map { it.copy() }
        val nearT = checkNotNull(nearestSegment(straightBase, false, 122f, 300f, 18f))
        ctrl.onDown(122f, 300f, 1f, 1f)
        ctrl.onMove(122f, 280f, 1f)
        ctrl.onUp(122f, 280f)
        check(straight.nodes[0].y != 300f && straight.nodes[1].y == 300f) {
            "Near-endpoint drag did not move the closer anchor"
        }
        check(straight.nodes[0].outX == straight.nodes[0].x && straight.nodes[0].outY == straight.nodes[0].y) {
            "Anchor fallback added handles to a straight endpoint"
        }
        val fallbackPoint = cubicPoint(straight.nodes[0], straight.nodes[1], nearT)
        check(hypot(fallbackPoint.first - 122f, fallbackPoint.second - 280f) < .2f) {
            "Anchor fallback lost the grabbed point: $fallbackPoint"
        }

        // Handles keep priority: pressing one drags the handle directly, not the segment.
        val handleTrajectory = scene(VectorTrajectoryObject(closed = false, nodes = mutableListOf(
            VectorTrajectoryNode(80f, 260f, outX = 160f, outY = 160f),
            VectorTrajectoryNode(400f, 260f, inX = 320f, inY = 360f),
        )))
        ctrl.onDown(160f, 160f, 1f, 1f)
        ctrl.onMove(170f, 165f, 1f)
        ctrl.onUp(170f, 165f)
        check(handleTrajectory.nodes[0].outX == 170f && handleTrajectory.nodes[0].outY == 165f &&
            handleTrajectory.nodes[1].inX == 320f && handleTrajectory.nodes[1].inY == 360f) {
            "Handle press was captured by segment dragging"
        }

        // No-op interactions: tap, sub-slop move, and drag returning to the start
        // leave geometry and history untouched.
        fun noOpTrajectory() = scene(VectorTrajectoryObject(closed = false, nodes = mutableListOf(
            VectorTrajectoryNode(80f, 260f, outX = 160f, outY = 160f),
            VectorTrajectoryNode(400f, 260f, inX = 320f, inY = 360f),
        )))
        var noOp = noOpTrajectory()
        var noOpBefore = noOp.toJson().toString()
        var noOpToken = EsenhoNativeBridge.nativePeekUndoToken()
        ctrl.onDown(240f, 260f, 1f, 1f, eventTime = 1000L)
        ctrl.onUp(240f, 260f, eventTime = 1025L)
        check(noOp.toJson().toString() == noOpBefore && EsenhoNativeBridge.nativePeekUndoToken() == noOpToken)

        noOp = noOpTrajectory()
        noOpBefore = noOp.toJson().toString()
        noOpToken = EsenhoNativeBridge.nativePeekUndoToken()
        ctrl.onDown(240f, 260f, 1f, 1f, eventTime = 2000L)
        ctrl.onMove(242f, 261f, 1f, eventTime = 2010L)
        ctrl.onUp(242f, 261f, eventTime = 2050L)
        check(noOp.toJson().toString() == noOpBefore && EsenhoNativeBridge.nativePeekUndoToken() == noOpToken)

        noOp = noOpTrajectory()
        noOpBefore = noOp.toJson().toString()
        noOpToken = EsenhoNativeBridge.nativePeekUndoToken()
        ctrl.onDown(240f, 260f, 1f, 1f, eventTime = 3000L)
        ctrl.onMove(280f, 210f, 1f, eventTime = 3010L)
        check(noOp.toJson().toString() != noOpBefore)
        ctrl.onMove(240f, 260f, 1f, eventTime = 3020L)
        ctrl.onUp(240f, 260f, eventTime = 3050L)
        check(noOp.toJson().toString() == noOpBefore && EsenhoNativeBridge.nativePeekUndoToken() == noOpToken) {
            "Drag returning to the start left geometry or history changed"
        }
        println("Desktop trajectory segment drag: tracking, closed seam, corners, smoothness, fallback, priority and no-ops passed")
    } finally {
        engine.trajectorySnapConfig.snapEnabled = snapEnabled
        ctrl.onCancel()
        ctrl.tool = VectorTrajectoryTool.NONE
    }
}
