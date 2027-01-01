package app.esenho.desktop

import app.esenho.desktop.graphics.Bitmap
import app.esenho.desktop.graphics.Canvas
import app.esenho.desktop.graphics.RectF
import app.esenho.desktop.platform.Context
import app.esenho.desktop.platform.MotionEvent
import app.esenho.nativeengine.*
import app.esenho.ui.EsenhoCanvasView
import kotlin.math.abs
import kotlin.math.roundToInt

internal fun trajectorySnapRegression(context: Context) {
    val engine = EsenhoEngine(context, 256, 256)
    val view = EsenhoCanvasView(context).apply {
        this.engine = engine
        setSize(256, 256)
        onSizeChanged(256, 256, 0, 0)
        transformMatrix.reset()
        updateInverseMatrix()
    }
    val config = engine.trajectorySnapConfig.apply {
        check(!snapEnabled) { "Edit snap must start disabled" }
        snapEnabled = true
        val saved = toJson()
        reset()
        check(!snapEnabled) { "Reset must disable edit snap" }
        applyFromJson(org.json.JSONObject())
        check(!snapEnabled) { "Older projects must default to edit snap disabled" }
        applyFromJson(saved)
        check(snapEnabled) { "An explicitly saved edit snap setting must be restored" }
        snapToGrid = true
        snapToCanvasBounds = false
        snapToSmartTrajectories = false
        snapToleranceDp = 4f
    }
    fun event(action: Int, x: Float, y: Float, tool: Int = MotionEvent.TOOL_TYPE_MOUSE) {
        check(view.onTouchEvent(MotionEvent(action, x, y, toolType = tool)))
    }
    for (tool in listOf(MotionEvent.TOOL_TYPE_MOUSE, MotionEvent.TOOL_TYPE_FINGER, MotionEvent.TOOL_TYPE_STYLUS)) {
        engine.currentTool = ToolMode.LINE
        event(MotionEvent.ACTION_DOWN, 34f, 51f, tool)
        event(MotionEvent.ACTION_MOVE, 82f, 114f, tool)
        check(engine.strokeStartX == 32f && engine.strokeStartY == 48f)
        check(engine.strokeCurrentX == 80f && engine.strokeCurrentY == 112f)
        event(MotionEvent.ACTION_UP, 94f, 130f, tool)
        check(engine.strokeCurrentX == 96f && engine.strokeCurrentY == 128f)
    }
    config.snapEnabled = false
    event(MotionEvent.ACTION_DOWN, 34f, 51f)
    event(MotionEvent.ACTION_UP, 94f, 130f)
    check(engine.strokeStartX == 34f && engine.strokeCurrentY == 130f)
    engine.currentTool = ToolMode.BRUSH
    event(MotionEvent.ACTION_DOWN, 33f, 51f)
    event(MotionEvent.ACTION_UP, 33f, 51f)
    check(engine.strokeStartX == 33f && engine.strokeStartY == 51f)
    config.snapEnabled = true
    event(MotionEvent.ACTION_DOWN, 33f, 51f)
    event(MotionEvent.ACTION_MOVE, 64f, 81f)
    check(engine.strokeStartX == 32f && engine.strokeStartY == 48f)
    check(engine.strokeCurrentX == 64f && engine.strokeCurrentY == 80f)
    event(MotionEvent.ACTION_UP, 64f, 81f)
    config.snapAngle = true
    val angled = VectorTrajectorySnapSolver.snapPoint(65f, 29f, engine, 1f, originX = 16f, originY = 16f)
    check(abs(angled.x - 64f) < 0.001f && abs(angled.y - 28.86156f) < 0.001f)
    check(angled.lines.single().axis == RulerTrajectoryAxis.VERTICAL)
    config.snapAngle = false
    config.showRulers = true
    event(MotionEvent.ACTION_DOWN, 64f, 5f)
    event(MotionEvent.ACTION_MOVE, 64f, 40f)
    event(MotionEvent.ACTION_MOVE, 64f, 41f)
    check(engine.rulerTrajectories.single().position == 41f) { "Ruler snapped to itself" }
    event(MotionEvent.ACTION_UP, 64f, 47f)
    check(engine.rulerTrajectories.single().position == 48f)
    config.snapToGrid = false
    config.snapToCanvasBounds = true
    engine.currentTool = ToolMode.SELECT_RECT
    event(MotionEvent.ACTION_DOWN, 125f, 51f)
    event(MotionEvent.ACTION_UP, 221f, 201f)
    check(engine.strokeStartX == 128f && engine.strokeStartY == 48f)
    engine.clearSelection()
    engine.clearRulerTrajectories()
    config.snapToGrid = true
    config.snapToCanvasBounds = false
    fun point(x: Float, y: Float, scale: Float) = VectorTrajectorySnapSolver.snapPoint(x, y, engine, scale)
    check(point(49f, 51f, 2f).x == 48f && point(49f, 51f, 2f).y == 51f)
    check(point(49f, 51f, 0.25f).x == 64f) { "Hidden subdivisions captured a point" }
    config.gridType = CanvasGridType.ISOMETRIC
    val pitch = 16f * VectorTrajectorySnapSolver.ISO_COS30
    val iso = point(3 * pitch + 1f, 42f, 1f)
    check(iso.x == 3 * pitch && iso.y == 40f)
    val intersection = point(181f, 167f, 1f)
    val gx = intersection.x.roundToInt()
    val gy = intersection.y.roundToInt()
    val paper = Bitmap(256, 256).also { view.onDraw(Canvas(it)) }
    config.showGrid = true
    val grid = Bitmap(256, 256).also { view.onDraw(Canvas(it)) }
    fun gridAt(dx: Int, dy: Int) = (-1..1).any { offset ->
        val x = gx + dx + offset
        grid.getPixel(x, gy + dy) != paper.getPixel(x, gy + dy)
    }
    check(gridAt(0, 6) && gridAt(5, 3) && gridAt(5, -3) && !gridAt(5, 0)) {
        "Isometric subdivision did not cross the snap target at ($gx, $gy)"
    }
    val move = VectorTrajectorySnapSolver.snapBoundsDelta(RectF(10f, 10f, 100f, 10f), 3 * pitch - 9f, 32f, engine, 1f)
    check(abs(10f + move.x - iso.x) < 0.001f && 10f + move.y == iso.y)
    config.gridType = CanvasGridType.SQUARE
    val ctrl = engine.vectorTrajectoryController
    ctrl.tool = VectorTrajectoryTool.DRAW
    // Keep the grid-snapped interior node for the smart-trajectory assertion below.
    ctrl.drawSettings = TrajectoryStrokeSettings(smoothing = 0f, simplification = 0f)
    ctrl.onDown(33f, 63f, 1f, 1f)
    ctrl.onMove(79f, 94f, 1f)
    check(ctrl.draftTrajectory!!.nodes.last().x == 80f)
    ctrl.onUp(98f, 113f)
    val path = engine.selectedVectorTrajectory()!!
    check(path.nodes.first().x == 32f && path.nodes.first().y == 64f)
    check(path.nodes.last().x == 96f && path.nodes.last().y == 112f)
    config.snapToGrid = false
    config.snapToSmartTrajectories = true
    check(path.nodes.any { it.x == 80f && it.y == 96f })
    check(point(81f, 95f, 1f).x == 80f)
    path.visible = false
    check(point(81f, 95f, 1f).lines.isEmpty())
    config.snapToGrid = true
    ctrl.tool = VectorTrajectoryTool.TRANSFORM
    val rect = engine.addVectorTrajectory(VectorTrajectoryObject.rectangle(96f, 96f, 128f, 128f))
    ctrl.onDown(158f, 159f, 1f, 1f)
    ctrl.onMove(173f, 174f, 1f)
    ctrl.onUp(189f, 190f)
    check(rect.bounds().right == 192f && rect.bounds().bottom == 192f)
    check(rect.bounds().left == 32f && rect.bounds().top == 32f)
    ctrl.tool = VectorTrajectoryTool.NONE
    config.snapToSmartTrajectories = false
    engine.selectRect(32, 32, 128, 128)
    check(engine.beginTransform(selectionOnly = true))
    val transform = engine.transformState!!
    val initial = transform.dstPts.copyOf()
    event(MotionEvent.ACTION_DOWN, 96f, 96f)
    for (i in 1..17) event(MotionEvent.ACTION_MOVE, 96f + i, 96f)
    check(transform.dstPts[0] == 48f && transform.dstPts[1] == 32f)
    event(MotionEvent.ACTION_UP, 127f, 96f)
    check(transform.dstPts[0] == 64f)
    check(engine.undo() && transform.dstPts.contentEquals(initial))
    engine.cancelTransform()
    println("Trajectory snap regression: raster, rulers, grid, zoom, vector drawing and transforms OK")
}
