package app.esenho.desktop

import app.esenho.desktop.graphics.Bitmap
import app.esenho.desktop.graphics.Canvas
import app.esenho.desktop.graphics.Color
import app.esenho.desktop.platform.Context
import app.esenho.desktop.platform.MotionEvent
import app.esenho.nativeengine.*
import app.esenho.ui.EsenhoCanvasView
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.math.hypot

/** Shared mouse/touch gestures: inserting a node must never change the existing curve. */
internal fun trajectoryNodeInsertionTest(context: Context) {
    val engine = EsenhoEngine(context, 600, 400)
    val ctrl = engine.vectorTrajectoryController
    val originalDensity = HandleMetrics.density
    fun line(y: Float = 200f) = VectorTrajectoryObject(closed = false,
        nodes = mutableListOf(VectorTrajectoryNode(40f, y), VectorTrajectoryNode(560f, y)))
    fun scene(trajectory: VectorTrajectoryObject = line()): VectorTrajectoryObject {
        ctrl.onCancel()
        ctrl.tool = VectorTrajectoryTool.NONE
        engine.createDocument(600, 400, Color.TRANSPARENT)
        engine.trajectorySnapConfig.snapEnabled = false
        ctrl.tool = VectorTrajectoryTool.NODES
        ctrl.showAuxiliaries = true
        ctrl.nodeAdditiveSelect = false
        ctrl.trajectoryAdditiveSelect = false
        ctrl.clearNodeSelection()
        return engine.addVectorTrajectory(trajectory)
    }
    fun tap(x: Float, y: Float, time: Long, touch: Boolean = false, zoom: Float = 1f) {
        ctrl.onDown(x, y, 1f, zoom, isDirectTouch = touch, eventTime = time)
        ctrl.onUp(x, y, eventTime = time + 25L)
    }
    fun doubleTap(x: Float, y: Float, touch: Boolean = false, zoom: Float = 1f) {
        tap(x, y, 1000L, touch, zoom)
        tap(x, y, 1200L, touch, zoom)
    }
    fun current(id: String) = engine.vectorTrajectories.first { it.id == id }
    fun unchanged(trajectory: VectorTrajectoryObject, action: () -> Unit) {
        val before = trajectory.toJson().toString()
        val token = EsenhoNativeBridge.nativePeekUndoToken()
        action()
        check(current(trajectory.id).toJson().toString() == before && EsenhoNativeBridge.nativePeekUndoToken() == token) {
            "A selection, cancelled gesture, or unavailable insertion changed vector geometry/history"
        }
    }

    try {
        HandleMetrics.density = 1f
        // Both input paths insert only on the second completed tap, and a single undo restores all handles.
        for (touch in listOf(false, true)) {
            val trajectory = scene(VectorTrajectoryObject(closed = false, nodes = mutableListOf(
                VectorTrajectoryNode(80f, 260f, pressure = .2f, outX = 100f, outY = 40f),
                VectorTrajectoryNode(520f, 260f, pressure = .8f, inX = 500f, inY = 40f),
            )))
            val a = trajectory.nodes[0].copy()
            val b = trajectory.nodes[1].copy()
            val original = trajectory.toJson().toString()
            unchanged(trajectory) { tap(300f, 95f, 1000L, touch) }
            ctrl.onDown(300f, 95f, 1f, 1f, isDirectTouch = touch, eventTime = 1200L)
            check(trajectory.nodes.size == 2) { "Insertion must wait for a completed second tap" }
            check(ctrl.nodeInsertionPreview?.let { hypot(it.first - 300f, it.second - 95f) < .05f } == true)
            ctrl.onUp(300f, 95f, eventTime = 1225L)
            check(ctrl.nodeInsertionPreview == null) { "Insertion preview survived pointer release" }
            check(trajectory.nodes.size == 3 && ctrl.selectedNodeIndices == setOf(1) && ctrl.selectedNodeIndex == 1) {
                "Double tap/click must insert and select one node"
            }
            val inserted = trajectory.nodes[1]
            check(hypot(inserted.x - 300f, inserted.y - 95f) < .05f)
            check(abs(inserted.pressure - .5f) < .001f)
            // Compare the original cubic against its two halves, rather than reimplementing the split.
            for (step in 0..100) {
                val t = step / 100f
                val expected = nodeInsertionCubic(a, b, t)
                val actual = if (t <= .5f) nodeInsertionCubic(trajectory.nodes[0], inserted, t * 2f)
                    else nodeInsertionCubic(inserted, trajectory.nodes[2], (t - .5f) * 2f)
                check(hypot(actual.first - expected.first, actual.second - expected.second) < .01f) {
                    "Inserting a node deformed the original Bezier curve at t=$t"
                }
            }
            val split = trajectory.toJson().toString()
            check(engine.undo() && current(trajectory.id).toJson().toString() == original) {
                "Insertion must undo completely in one history step"
            }
            check(engine.redo() && current(trajectory.id).toJson().toString() == split)
        }

        // Timing and tap distance distinguish insertion from ordinary independent selections.
        var trajectory = scene()
        unchanged(trajectory) { tap(300f, 200f, 1000L); tap(300f, 200f, 1600L) }
        trajectory = scene()
        unchanged(trajectory) { tap(200f, 200f, 1000L); tap(350f, 200f, 1200L) }
        trajectory = scene()
        unchanged(trajectory) {
            tap(300f, 200f, 1000L)
            ctrl.onDown(300f, 200f, 1f, 1f, eventTime = 1200L)
            check(ctrl.nodeInsertionPreview != null)
            ctrl.onCancel()
            check(ctrl.nodeInsertionPreview == null) { "Cancelled tap kept the insertion preview" }
            ctrl.onUp(300f, 200f, eventTime = 1225L)
        }
        trajectory = scene()
        unchanged(trajectory) {
            tap(300f, 200f, 1000L)
            ctrl.onDown(300f, 200f, 1f, 1f, eventTime = 1200L)
            check(ctrl.nodeInsertionPreview != null)
            ctrl.onMove(340f, 230f, 1f, eventTime = 1225L)
            check(ctrl.nodeInsertionPreview == null) { "Dragging kept the insertion preview" }
            ctrl.onUp(340f, 230f, eventTime = 1250L)
        }
        trajectory = scene()
        unchanged(trajectory) {
            tap(300f, 200f, 1000L)
            ctrl.onDown(300f, 200f, 1f, 1f, eventTime = 1200L)
            ctrl.onMove(340f, 230f, 1f, eventTime = 1225L)
            ctrl.onMove(300f, 200f, 1f, eventTime = 1250L)
            ctrl.onUp(300f, 200f, eventTime = 1275L)
        }
        trajectory = scene()
        unchanged(trajectory) {
            tap(300f, 200f, 1000L)
            ctrl.onDown(300f, 200f, 1f, 1f, eventTime = 1200L)
            ctrl.onUp(300f, 200f, eventTime = 2000L)
        }
        check(ctrl.nodeInsertionPreview == null) { "Long press kept the insertion preview" }
        trajectory = scene()
        unchanged(trajectory) {
            tap(300f, 200f, 1000L)
            ctrl.tool = VectorTrajectoryTool.TRANSFORM
            ctrl.tool = VectorTrajectoryTool.NODES
            tap(300f, 200f, 1200L)
        }

        // Existing anchors/handles win hit testing even if a segment also passes underneath them.
        trajectory = scene()
        unchanged(trajectory) { doubleTap(40f, 200f) }
        trajectory = scene(VectorTrajectoryObject(closed = false, nodes = mutableListOf(
            VectorTrajectoryNode(40f, 200f, outX = 180f, outY = 200f), VectorTrajectoryNode(560f, 200f),
        )))
        unchanged(trajectory) { doubleTap(180f, 200f) }
        check(ctrl.selectedNodeIndex == 0)

        // Node/group movement and rectangle selection keep their original meanings.
        trajectory = scene(VectorTrajectoryObject.rectangle(300f, 200f, 440f, 240f))
        ctrl.selectAllNodes()
        unchanged(trajectory) { doubleTap(300f, 80f) }
        val beforeGroup = trajectory.nodes.map { it.copy() }
        ctrl.onDown(300f, 200f, 1f, 1f, eventTime = 2000L)
        ctrl.onMove(310f, 215f, 1f, eventTime = 2020L)
        ctrl.onUp(310f, 215f, eventTime = 2050L)
        check(trajectory.nodes.size == beforeGroup.size && trajectory.nodes.indices.all {
            trajectory.nodes[it].x == beforeGroup[it].x + 10f && trajectory.nodes[it].y == beforeGroup[it].y + 15f
        }) { "Multi-node drag was intercepted by insertion" }
        trajectory = scene()
        unchanged(trajectory) {
            ctrl.onDown(20f, 175f, 1f, 1f, eventTime = 1000L)
            ctrl.onMove(80f, 225f, 1f, eventTime = 1020L)
            ctrl.onUp(80f, 225f, eventTime = 1050L)
        }
        check(ctrl.selectedNodeIndices == setOf(0)) { "Marquee selection was intercepted by insertion" }

        // Locked, hidden, auxiliary-free, and additive editing never create points.
        for (guard in listOf<(VectorTrajectoryObject) -> Unit>(
            { it.locked = true }, { it.geometryLocked = true }, { it.visible = false },
            { ctrl.showAuxiliaries = false }, { ctrl.nodeAdditiveSelect = true }, { ctrl.trajectoryAdditiveSelect = true },
        )) {
            trajectory = scene()
            guard(trajectory)
            unchanged(trajectory) { doubleTap(300f, 200f) }
        }

        // The initial tap can select another trajectory; it cannot insert into an unselected background trajectory.
        trajectory = scene()
        val other = engine.addVectorTrajectory(line(300f))
        unchanged(trajectory) { tap(300f, 200f, 1000L) }
        check(engine.selectedVectorTrajectoryId == trajectory.id && other.nodes.size == 2)
        tap(300f, 200f, 1200L)
        check(trajectory.nodes.size == 3 && other.nodes.size == 2)

        // The closing edge and secondary contours are editable, not just the main open path.
        trajectory = scene(VectorTrajectoryObject.rectangle(300f, 200f, 440f, 240f))
        doubleTap(80f, 200f)
        check(trajectory.closed && trajectory.nodes.size == 5)
        check(trajectory.nodes.any { hypot(it.x - 80f, it.y - 200f) < .05f })
        trajectory = scene(VectorTrajectoryObject.rectangle(300f, 200f, 500f, 300f).apply {
            subPaths.add(VectorTrajectoryContour(mutableListOf(VectorTrajectoryNode(180f, 200f), VectorTrajectoryNode(420f, 200f)), false))
        })
        val main = trajectory.nodes.map { it.copy() }
        doubleTap(300f, 200f)
        check(trajectory.nodes == main && trajectory.subPaths.single().nodes.size == 3) {
            "Insertion must split the touched secondary contour, leaving the outer contour unchanged"
        }
        check(ctrl.selectedNodeIndex == main.size + 1 && ctrl.selectedNodeIndices == setOf(main.size + 1))

        // Exercise actual view dispatch, including its mouse/finger routing and document mapping.
        val view = EsenhoCanvasView(context).apply {
            this.engine = engine
            setSize(600, 400)
            onSizeChanged(600, 400, 0, 0)
            transformMatrix.reset()
            updateInverseMatrix()
        }
        for (input in listOf(MotionEvent.TOOL_TYPE_MOUSE, MotionEvent.TOOL_TYPE_FINGER)) {
            trajectory = scene()
            val original = trajectory.toJson().toString()
            fun event(action: Int, time: Long) {
                check(view.onTouchEvent(MotionEvent(action, 300f, 200f, toolType = input, eventTime = time)))
            }
            event(MotionEvent.ACTION_DOWN, 1000L)
            event(MotionEvent.ACTION_UP, 1025L)
            val beforePreview = Bitmap(600, 400).also { view.onDraw(Canvas(it)) }
            event(MotionEvent.ACTION_DOWN, 1200L)
            check(trajectory.nodes.size == 2 && ctrl.nodeInsertionPreview != null) {
                "View input=$input failed to route the second press as a pending insertion"
            }
            val preview = Bitmap(600, 400).also { view.onDraw(Canvas(it)) }
            val changedPixels = (190..210).sumOf { y ->
                (290..310).count { x -> beforePreview.getPixel(x, y) != preview.getPixel(x, y) }
            }
            fun blue(x: Int, y: Int): Boolean {
                val color = preview.getPixel(x, y)
                return (color and 255) > (color ushr 16 and 255) + 40 &&
                    (color and 255) > (color ushr 8 and 255) + 20
            }
            check(changedPixels >= 80 && blue(300, 198) && blue(298, 200) &&
                blue(302, 200) && blue(300, 202) && !blue(302, 202)) {
                "Pending insertion did not render a visible plus marker: input=$input, changed=$changedPixels"
            }
            if (input == MotionEvent.TOOL_TYPE_MOUSE) {
                val output = File("desktop/build/ui-node-insertion-preview.png")
                output.parentFile.mkdirs()
                ImageIO.write(preview.toImage(), "png", output)
            }
            event(MotionEvent.ACTION_UP, 1225L)
            check(trajectory.nodes.size == 3 && ctrl.nodeInsertionPreview == null && ctrl.selectedNodeIndices == setOf(1)) {
                "View input=$input failed to insert/select exactly one node on release"
            }
            check(engine.undo() && current(trajectory.id).toJson().toString() == original)
        }

        // Hit areas stay in screen units across desktop zoom and dense Android displays.
        for ((density, zoom) in listOf(1f to 4f, 3f to .5f)) {
            HandleMetrics.density = density
            trajectory = scene()
            doubleTap(300f, 200f, touch = true, zoom = zoom)
            check(trajectory.nodes.size == 3) { "Insertion failed at density=$density and zoom=$zoom" }
        }
        println("Trajectory node insertion: mouse/touch, exact curves, history, priority, cancellation, selection, contours and zoom OK")
    } finally {
        HandleMetrics.density = originalDensity
        ctrl.onCancel()
        ctrl.tool = VectorTrajectoryTool.NONE
    }
}

private fun nodeInsertionCubic(a: VectorTrajectoryNode, b: VectorTrajectoryNode, t: Float): Pair<Float, Float> {
    val u = 1f - t
    return (u * u * u * a.x + 3f * u * u * t * a.outX + 3f * u * t * t * b.inX + t * t * t * b.x) to
        (u * u * u * a.y + 3f * u * u * t * a.outY + 3f * u * t * t * b.inY + t * t * t * b.y)
}
