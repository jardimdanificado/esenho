package app.esenho.ui

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import app.esenho.nativeengine.EsenhoEngine
import app.esenho.nativeengine.EsenhoNativeBridge
import app.esenho.nativeengine.CanvasTrajectory
import app.esenho.nativeengine.DrawingTrajectoryType
import app.esenho.nativeengine.TrajectoryPoint
import app.esenho.nativeengine.HandleMetrics
import app.esenho.nativeengine.SnapTrajectoryLine
import app.esenho.nativeengine.ToolMode
import app.esenho.nativeengine.TransformState
import app.esenho.nativeengine.VectorTrajectorySnapSolver
import app.esenho.nativeengine.VectorTrajectoryController
import app.esenho.nativeengine.VectorTrajectoryTool
import kotlin.math.*

class EsenhoCanvasView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : CanvasHost(context, attrs, defStyleAttr) {

    var engine: EsenhoEngine? = null
        set(value) {
            field = value
            invalidate()
        }

    var onStateChanged: (() -> Unit)? = null
    var onColorPicked: ((Int) -> Unit)? = null

    init {
        HandleMetrics.density = resources.displayMetrics.density.coerceAtLeast(1f)
        drawContent = ::drawEditor
    }

    // Transform Matrix for Pan, Zoom & Rotate
    val transformMatrix = Matrix()
    // Cached inverse of transformMatrix; read by the stroke mapping, so the
    // desktop smoke test inspects it to catch a transform that was not applied.
    internal val inverseMatrix = Matrix()
    // Scratch points reused by the touch path. Sharing is safe because no
    // mapping call nests inside another.
    private val strokePoint = FloatArray(2)
    private val screenPoint = FloatArray(2)
    private val snapCandidates = ArrayList<CanvasTrajectory>()
    private var editSnapLines: List<SnapTrajectoryLine> = emptyList()

    // 2-Finger Transform tracking (Pan, Zoom, Rotate)
    private var isTransforming = false
    private var penDragPointerId: Int? = null
    private var lastMidX = 0f
    private var lastMidY = 0f
    private var lastSpan = 0f
    private var lastAngle = 0f

    private var historyGestureStartTime = 0L
    private val matrixBeforeTwoFinger = Matrix()
    private val trajectoryTransformMatrix = Matrix()
    private var twoFingerMoved = false
    private var maxPointersInGesture = 0
    private var historyGestureHandled = false
    private val initialPointerPositions = mutableMapOf<Int, Pair<Float, Float>>()
    private data class PendingCanvasDown(val x: Float, val y: Float, val pressure: Float, val tilt: Int)
    private var pendingCanvasDown: PendingCanvasDown? = null

    private val cameraMotion = CameraMotion()
    private val settleCamera = object : Runnable {
        override fun run() {
            val remaining = cameraMotion.remainingMs(SystemClock.uptimeMillis())
            if (remaining > 0L) postDelayed(this, remaining) else finishCameraMotion()
        }
    }

    private fun cameraMoved() {
        updateInverseMatrix()
        // Keep only one pending wake-up, even with unbuffered touch input.
        if (!cameraMotion.active) postDelayed(settleCamera, CameraMotion.SETTLE_MS)
        cameraMotion.moved(SystemClock.uptimeMillis())
        invalidate()
    }

    private fun finishCameraMotion() {
        if (!cameraMotion.active) return
        removeCallbacks(settleCamera)
        cameraMotion.finish()
        invalidate() // Restore filtering and exact preview size over the entire surface.
    }

    private fun panTo(x: Float, y: Float) {
        val dx = x - lastSingleTouchX
        val dy = y - lastSingleTouchY
        if (dx == 0f && dy == 0f) return
        lastSingleTouchX = x
        lastSingleTouchY = y
        transformMatrix.postTranslate(dx, dy)
        cameraMoved()
    }

    // Floating Transform Tool gesture state (M4 / R1)
    private var activeTransformHandle: app.esenho.nativeengine.TransformState.Handle = app.esenho.nativeengine.TransformState.Handle.NONE
    private val transformHandlePicker = app.esenho.nativeengine.OverlappingHandlePicker<app.esenho.nativeengine.TransformState.Handle>()
    private var transformDragStartX = 0f
    private var transformDragStartY = 0f
    private var initialHandleAngle = 0f
    private var transformDragOrigin = FloatArray(8)
    private val transformDragBounds = RectF()
    private var transformDragHandle: PointF? = null
    private val initialCenter = PointF()

    // Single-finger Pan tracking
    private var lastSingleTouchX = 0f
    private var lastSingleTouchY = 0f
    private val matrixValues = FloatArray(9)
    private var stylusEraserPreviousTool: ToolMode? = null
    private var creatingTrajectoryType: DrawingTrajectoryType? = null
    private var trajectoryStart = TrajectoryPoint(0f, 0f)
    private val trajectoryDraft = mutableListOf<TrajectoryPoint>()
    private var trajectoryPreview: CanvasTrajectory? = null
    private var draggingTrajectoryIndex = -1
    private var trajectoryDragStart = TrajectoryPoint(0f, 0f)
    private var trajectoryDragOriginal: List<List<TrajectoryPoint>> = emptyList()

    private fun restoreStylusEraserTool() {
        val previous = stylusEraserPreviousTool ?: return
        engine?.currentTool = previous
        stylusEraserPreviousTool = null
    }

    // Eyedropper Loupe state
    var isEyedropperActive = false
        private set
    private var loupeScreenX = 0f
    private var loupeScreenY = 0f
    private var loupePickedColor = Color.BLACK

    // Size Preview indicator
    var previewBrushSize: Float = 0f
        set(value) {
            field = value
            invalidate()
        }

    // Paints
    private val bgPaint = Paint().apply {
        color = 0xFF1D2021.toInt()
        style = Paint.Style.FILL
    }

    private val shadowPaint = Paint().apply {
        color = 0x50000000
        style = Paint.Style.FILL
    }

    // The native display includes the opaque checkerboard. Source replacement
    // lets the software blitter skip reading the destination under the image.
    private val displayPaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC) }
    private val visibleDocument = RectF()
    private val displayBounds = RectF()
    private val dirtyDocBounds = IntArray(4)
    private val dirtyScreenBounds = RectF()

    /**
     * Requests a partial surface frame when a brush move only changed a
     * document rectangle and every overlay is static. These tools do not draw
     * an interactive shape preview, and the guards exclude animated overlays
     * (selection ants, loupe, transform, trajectories, vector draft) whose pixels
     * outside the dirty region could be at a different phase.
     */
    private fun strokeDirtyFrame(eng: EsenhoEngine): Boolean {
        if (cameraMotion.active || eng.selectionActive || isEyedropperActive || previewBrushSize > 0f || virtualMouseEnabled) return false
        if (isTransforming || draggingTrajectoryIndex >= 0 || draggingRulerTrajectory != null || creatingTrajectoryType != null) return false
        if (eng.transformState != null || activeTransformHandle != TransformState.Handle.NONE) return false
        if (eng.vectorTrajectoryController.tool != VectorTrajectoryTool.NONE) return false
        if (eng.isStrokeActive && eng.needsCurveTimeTicks) return false
        if (pendingCanvasDown != null) return false
        when (eng.currentTool) {
            ToolMode.BRUSH, ToolMode.ERASER, ToolMode.SMUDGE, ToolMode.BLEND -> {}
            else -> return false
        }
        if (!EsenhoNativeBridge.nativeGetDirtyRect(dirtyDocBounds)) return false
        val x0 = dirtyDocBounds[0]
        val y0 = dirtyDocBounds[1]
        val x1 = dirtyDocBounds[2]
        val y1 = dirtyDocBounds[3]
        if (x0 > x1 || y0 > y1) return false
        dirtyScreenBounds.set(x0.toFloat(), y0.toFloat(), (x1 + 1).toFloat(), (y1 + 1).toFloat())
        transformMatrix.mapRect(dirtyScreenBounds)
        // Include filtering taps and antialiased overlay edges at the boundary.
        return invalidateScreenBounds(4f)
    }

    private fun invalidateScreenBounds(pad: Float): Boolean {
        val left = floor(dirtyScreenBounds.left - pad).toInt().coerceIn(0, width)
        val top = floor(dirtyScreenBounds.top - pad).toInt().coerceIn(0, height)
        val right = ceil(dirtyScreenBounds.right + pad).toInt().coerceIn(0, width)
        val bottom = ceil(dirtyScreenBounds.bottom + pad).toInt().coerceIn(0, height)
        if (right <= left || bottom <= top) return false
        invalidateDirty(left, top, right, bottom)
        return true
    }

    private val paperPaint = Paint().apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }

    private var lastAntsTickMs = 0L

    private val loupeRingPaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 6f
        color = Color.WHITE
        isAntiAlias = true
    }

    private val loupeShadowPaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 8f
        color = 0x80000000.toInt()
        isAntiAlias = true
    }

    private val loupeFillPaint = Paint().apply {
        style = Paint.Style.FILL
        isAntiAlias = true
    }

    private val sizePreviewPaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = Color.WHITE
        isAntiAlias = true
    }

    private val symmetryTrajectoryPaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = 0xAA64B5F6.toInt()
        pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
        isAntiAlias = true
    }

    private val shapePreviewPaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = 0xFF64B5F6.toInt()
        isAntiAlias = true
    }

    private val selectionAntsBlackPaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
        color = Color.BLACK
        isAntiAlias = true
    }

    private val selectionAntsWhitePaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
        color = Color.WHITE
        isAntiAlias = true
    }

    private var antsPhase = 0
    private val antsEffects by lazy(LazyThreadSafetyMode.NONE) {
        val intervals = floatArrayOf(8f, 8f)
        Array(24) { DashPathEffect(intervals, it.toFloat()) }
    }

    private fun setAntsPhase() {
        selectionAntsBlackPaint.pathEffect = antsEffects[antsPhase]
        selectionAntsWhitePaint.pathEffect = antsEffects[antsPhase + 8]
    }

    private val previewOval = RectF()
    private val previewPath = Path()
    private val cursorPath = Path()

    // A fill implicitly closes the contour. Its stroke must remain open.
    private fun lassoPath(eng: EsenhoEngine): Path {
        val points = eng.lassoPoints
        previewPath.reset()
        previewPath.moveTo(points[0].first.toFloat(), points[0].second.toFloat())
        for (i in 1 until points.size) {
            previewPath.lineTo(points[i].first.toFloat(), points[i].second.toFloat())
        }
        return previewPath
    }

    private val selectionFillPaint = Paint().apply {
        style = Paint.Style.FILL
        color = 0x332196F3
        isAntiAlias = true
    }

    private val lassoFillPreviewPaint = Paint().apply {
        style = Paint.Style.FILL
        isAntiAlias = true
    }

    private val lassoStrokePreviewPaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        isAntiAlias = true
    }

    private val selectionBrushPreviewPaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = 0x66FFD166
        isAntiAlias = true
    }

    private val pixelGridPaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 0f // device-pixel hairline, independent of canvas zoom
        // Match the subtle warm grid used by the web canvas.
        color = 0x2EEBDBB2
        isAntiAlias = false
    }

    private val trajectoryPaint = Paint().apply {
        color = 0xDD43D9C2.toInt()
        strokeWidth = 1.75f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        isAntiAlias = true
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            if (engine == null) {
                engine = EsenhoEngine(context, 1080, 1920)
            }
            if (oldw > 0 && oldh > 0) {
                // Opening an inspector preserves zoom and the drawing point at the center.
                transformMatrix.postTranslate((w - oldw) / 2f, (h - oldh) / 2f)
                updateInverseMatrix()
                invalidate()
            } else {
                centerCanvas(w, h)
            }
        }
    }

    fun centerCanvas(viewW: Int = width, viewH: Int = height) {
        val eng = engine ?: return
        if (viewW <= 0 || viewH <= 0) return

        transformMatrix.reset()
        // Fit canvas nicely with 24dp margin
        val margin = 48f
        val scaleX = (viewW - margin) / eng.width.toFloat()
        val scaleY = (viewH - margin) / eng.height.toFloat()
        val fitScale = min(scaleX, scaleY).coerceIn(0.1f, 5.0f)

        val offsetX = (viewW - eng.width * fitScale) / 2f
        val offsetY = (viewH - eng.height * fitScale) / 2f

        transformMatrix.postScale(fitScale, fitScale)
        transformMatrix.postTranslate(offsetX, offsetY)
        updateInverseMatrix()
        invalidate()
    }

    fun resetView() {
        centerCanvas()
    }

    /** Scales the viewport around its center while keeping zoom inside 5%..4000%. */
    fun zoomBy(factor: Float) {
        if (width <= 0 || height <= 0 || factor <= 0f) return
        val current = currentViewScale()
        val target = (current * factor).coerceIn(0.05f, 40f)
        val delta = target / current
        transformMatrix.postScale(delta, delta, width / 2f, height / 2f)
        updateInverseMatrix()
        invalidate()
    }

    /**
     * Maps one screen point into document space and applies trajectory snapping,
     * leaving the result in [strokePoint].
     *
     * The stroke path calls this for every sample, including every historical
     * sample of a batched stylus event, so it allocates nothing: the inverse is
     * kept current by [updateInverseMatrix] instead of being recomputed here,
     * and no Pair or scratch array is created per call.
     */
    private fun mapAndConstrain(screenX: Float, screenY: Float) {
        strokePoint[0] = screenX
        strokePoint[1] = screenY
        inverseMatrix.mapPoints(strokePoint)
        val eng = engine ?: return
        if (constrainToTrajectoryInPlace(strokePoint)) {
            editSnapLines = emptyList()
            return
        }
        when (eng.currentTool) {
            ToolMode.BRUSH, ToolMode.ERASER, ToolMode.SMUDGE, ToolMode.BLEND, ToolMode.SELECT_BRUSH_MASK -> {
                if (eng.trajectorySnapConfig.snapToGrid) {
                    VectorTrajectorySnapSolver.snapStrokeToGrid(strokePoint, eng.trajectorySnapConfig, currentViewScale())
                }
            }
            ToolMode.LINE, ToolMode.RECTANGLE, ToolMode.ELLIPSE,
            ToolMode.ERASE_RECTANGLE, ToolMode.ERASE_ELLIPSE,
            ToolMode.SELECT_RECT, ToolMode.SELECT_ELLIPSE -> {
                val start = pendingCanvasDown
                val snap = VectorTrajectorySnapSolver.snapPoint(
                    strokePoint[0], strokePoint[1], eng, currentViewScale(),
                    originX = start?.x ?: eng.strokeStartX.takeIf { eng.isStrokeActive },
                    originY = start?.y ?: eng.strokeStartY.takeIf { eng.isStrokeActive },
                )
                strokePoint[0] = snap.x
                strokePoint[1] = snap.y
                editSnapLines = snap.lines
            }
            else -> Unit
        }
    }

    /**
     * Recomputes the cached screen-to-document inverse. Every mutation of
     * [transformMatrix] must call this: touch mapping reads the inverse on the
     * hot path instead of inverting per sample.
     */
    internal fun updateInverseMatrix() {
        transformMatrix.invert(inverseMatrix)
    }

    private fun mapToCanvas(screenX: Float, screenY: Float): Pair<Float, Float> {
        mapPoint(screenX, screenY)
        return strokePoint[0] to strokePoint[1]
    }

    private fun mapPoint(screenX: Float, screenY: Float) {
        strokePoint[0] = screenX
        strokePoint[1] = screenY
        inverseMatrix.mapPoints(strokePoint)
    }

    private fun mapToScreen(canvasX: Float, canvasY: Float): Pair<Float, Float> {
        screenPoint[0] = canvasX
        screenPoint[1] = canvasY
        transformMatrix.mapPoints(screenPoint)
        return screenPoint[0] to screenPoint[1]
    }

    private fun distanceToSegment(px: Float, py: Float, a: TrajectoryPoint, b: TrajectoryPoint): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val length = dx * dx + dy * dy
        val t = if (length == 0f) 0f else ((px - a.x) * dx + (py - a.y) * dy) / length
        val clamped = t.coerceIn(0f, 1f)
        return hypot(px - (a.x + clamped * dx), py - (a.y + clamped * dy))
    }

    private fun hitTestTrajectory(screenX: Float, screenY: Float): Int {
        val eng = engine ?: return -1
        val (cx, cy) = mapToCanvas(screenX, screenY)
        transformMatrix.getValues(matrixValues)
        val scale = hypot(matrixValues[Matrix.MSCALE_X], matrixValues[Matrix.MSKEW_Y]).coerceAtLeast(.01f)
        val radius = HandleMetrics.handleDp(HandleMetrics.TRAJECTORY_HIT_DP, scale)
        for (index in eng.canvasTrajectories.indices.reversed()) {
            val trajectory = eng.canvasTrajectories[index]
            if (trajectory.paths.any { path ->
                path.zipWithNext().any { (a, b) -> distanceToSegment(cx, cy, a, b) <= radius }
            }) return index
        }
        return -1
    }

    /** Segment projection shared by mouse, finger, stylus and historical samples. */
    internal fun snapToTrajectory(point: FloatArray, paths: List<FloatArray>, radius: Float): Boolean {
        val x = point[0]; val y = point[1]
        var nearest = radius * radius
        var bestX = x; var bestY = y
        var snapped = false
        for (path in paths) {
            var i = 4
            while (i + 1 < path.size) {
                val ax = path[i - 4]; val ay = path[i - 3]
                val dx = path[i] - ax; val dy = path[i + 1] - ay
                val length = dx * dx + dy * dy
                val t = if (length == 0f) 0f else (((x - ax) * dx + (y - ay) * dy) / length).coerceIn(0f, 1f)
                val px = ax + t * dx; val py = ay + t * dy
                val distance = (x - px) * (x - px) + (y - py) * (y - py)
                if (distance <= nearest) {
                    nearest = distance; bestX = px; bestY = py; snapped = true
                }
                i += 4
            }
        }
        if (snapped) { point[0] = bestX; point[1] = bestY }
        return snapped
    }

    private val strokeNodePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }
    private val strokeSelectedNodePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(255, 0, 230, 118) // Vivid emerald
    }
    private val fingerPressure = FingerContactPressure()

    var fingerContactPressureEnabled: Boolean = true
        set(value) {
            field = value
            fingerPressure.reset()
        }

    var fingerContactPressureSensitivity: Float = FingerContactPressure.DEFAULT_SENSITIVITY
        set(value) {
            field = value.coerceIn(
                FingerContactPressure.MIN_SENSITIVITY,
                FingerContactPressure.MAX_SENSITIVITY,
            )
            fingerPressure.sensitivity = field
            fingerPressure.reset()
        }

    internal fun strokePressure(
        toolType: Int, value: Float, size: Float = 0f, major: Float = 0f, minor: Float = 0f,
        eventTimeMs: Long = 0L,
    ): Float = when (toolType) {
        MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.TOOL_TYPE_ERASER ->
            if (value.isFinite()) value.coerceIn(0f, 1f) else 0f
        MotionEvent.TOOL_TYPE_FINGER ->
            if (fingerContactPressureEnabled) fingerPressure.sample(value, size, major, minor)
            else if (value.isFinite() && value > 0.01f) value.coerceAtMost(1f) else 0.85f
        else -> if (value.isFinite() && value > 0.01f) value.coerceAtMost(1f) else 0.85f
    }

    private fun strokePressure(event: MotionEvent, history: Int = -1): Float {
        val tool = event.getToolType(0)
        val reported = if (history < 0) event.pressure else event.getHistoricalPressure(0, history)
        if (tool != MotionEvent.TOOL_TYPE_FINGER) return strokePressure(tool, reported)
        return if (history < 0) {
            strokePressure(tool, reported, event.size, event.getTouchMajor(0), event.getTouchMinor(0),
                eventTimeMs = event.eventTime)
        } else {
            strokePressure(tool, reported, event.getHistoricalSize(0, history),
                event.getHistoricalTouchMajor(0, history), event.getHistoricalTouchMinor(0, history))
        }
    }

    private val oldTrajectoryBounds = RectF()
    private val newTrajectoryBounds = RectF()

    private fun moveVectorTrajectory(ctrl: VectorTrajectoryController, x: Float, y: Float, metaState: Int,
        time: Long, event: MotionEvent?, syntheticPressure: Float = 0.85f) {
        val eng = engine ?: return
        val draftStart = ctrl.draftTrajectory?.nodes?.lastIndex ?: -1
        val local = !cameraMotion.active && !eng.selectionActive && !isEyedropperActive &&
            previewBrushSize <= 0f && !virtualMouseEnabled && !isTransforming && !eng.isStrokeActive &&
            eng.transformState == null && pendingCanvasDown == null && draggingRulerTrajectory == null &&
            creatingTrajectoryType == null && draggingTrajectoryIndex < 0 && activeTransformHandle == TransformState.Handle.NONE &&
            ctrl.moveBounds(oldTrajectoryBounds, draftStart)
        processTrajectoryHistory(ctrl, event)
        mapPoint(x, y)
        val pressure = event?.let { strokePressure(it) } ?: syntheticPressure
        ctrl.onMove(strokePoint[0], strokePoint[1], pressure, (metaState and android.view.KeyEvent.META_ALT_ON) != 0, time)
        if (!ctrl.hasPendingLongPressTrajectory) cancelTrajectoryLongPress()
        if (!local || !ctrl.moveBounds(newTrajectoryBounds, draftStart)) {
            invalidate()
            return
        }
        dirtyScreenBounds.set(min(oldTrajectoryBounds.left, newTrajectoryBounds.left), min(oldTrajectoryBounds.top, newTrajectoryBounds.top),
            max(oldTrajectoryBounds.right, newTrajectoryBounds.right), max(oldTrajectoryBounds.bottom, newTrajectoryBounds.bottom))
        transformMatrix.mapRect(dirtyScreenBounds)
        // Cover node shapes, miter joins, handles, close marker and antialiasing.
        val pad = 20f * HandleMetrics.density * HandleMetrics.handleScale + 4f
        if (!invalidateScreenBounds(pad)) invalidate()
    }

    private fun processTrajectoryHistory(ctrl: VectorTrajectoryController, event: MotionEvent?) {
        if (!ctrl.usesBrushPointer || event == null) return
        for (h in 0 until event.historySize) {
            mapPoint(event.getHistoricalX(0, h), event.getHistoricalY(0, h))
            ctrl.onMove(strokePoint[0], strokePoint[1], strokePressure(event, h),
                eventTime = event.getHistoricalEventTime(h))
        }
    }

    private fun processHistoricalStrokeSamples(event: MotionEvent) {
        val eng = engine ?: return
        for (h in 0 until event.historySize) {
            mapAndConstrain(event.getHistoricalX(0, h), event.getHistoricalY(0, h))
            val pressure = strokePressure(event, h)
            val tiltRadians = event.getHistoricalAxisValue(MotionEvent.AXIS_TILT, 0, h)
            val tilt = (tiltRadians * 180f / Math.PI).toInt()
            eng.onTouchMove(strokePoint[0], strokePoint[1], pressure, tilt, 0)
        }
    }

    private fun ellipsePath(bounds: Pair<TrajectoryPoint, TrajectoryPoint>, rxFactor: Float = 1f, ryFactor: Float = 1f): List<TrajectoryPoint> {
        val (a, b) = bounds
        val cx = (a.x + b.x) / 2f
        val cy = (a.y + b.y) / 2f
        val rx = abs(b.x - a.x) * 0.5f * rxFactor
        val ry = abs(b.y - a.y) * 0.5f * ryFactor
        return (0..96).map { i ->
            val angle = i * (2.0 * Math.PI / 96.0)
            TrajectoryPoint(cx + cos(angle).toFloat() * rx, cy + sin(angle).toFloat() * ry)
        }
    }

    private fun createTrajectory(type: DrawingTrajectoryType, a: TrajectoryPoint, b: TrajectoryPoint, curve: List<TrajectoryPoint> = emptyList()): CanvasTrajectory {
        val paths = when (type) {
            DrawingTrajectoryType.LINE -> listOf(listOf(a, b))
            DrawingTrajectoryType.CURVE -> listOf((curve + b).distinct())
            DrawingTrajectoryType.ELLIPSE -> listOf(ellipsePath(a to b))
            DrawingTrajectoryType.SPHERE -> listOf(ellipsePath(a to b), ellipsePath(a to b, 0.34f, 1f), ellipsePath(a to b, 1f, 0.34f))
        }
        return CanvasTrajectory(type, paths.filter { it.size >= 2 })
    }

    private fun beginTrajectoryGesture(x: Float, y: Float): Boolean {
        val eng = engine ?: return false
        val type = eng.trajectoryCreationType ?: return false
        val point = mapToCanvas(x, y)
        trajectoryStart = TrajectoryPoint(point.first.coerceIn(0f, eng.width.toFloat()), point.second.coerceIn(0f, eng.height.toFloat()))
        trajectoryPreview = null
        trajectoryDraft.clear()
        trajectoryDraft += trajectoryStart
        creatingTrajectoryType = type
        invalidate()
        return true
    }

    private fun moveTrajectoryGesture(x: Float, y: Float) {
        val eng = engine ?: return
        val type = creatingTrajectoryType ?: return
        val p = mapToCanvas(x, y)
        val point = TrajectoryPoint(p.first.coerceIn(0f, eng.width.toFloat()), p.second.coerceIn(0f, eng.height.toFloat()))
        if (type == DrawingTrajectoryType.CURVE) {
            val last = trajectoryDraft.lastOrNull()
            if (last == null || hypot(point.x - last.x, point.y - last.y) >= 2f) trajectoryDraft += point
        } else if (trajectoryDraft.size == 1) trajectoryDraft += point else trajectoryDraft[1] = point
        trajectoryPreview = null
        invalidate()
    }

    private fun finishTrajectoryGesture(x: Float, y: Float, cancelled: Boolean = false) {
        val eng = engine ?: return
        val type = creatingTrajectoryType ?: return
        if (!cancelled) {
            moveTrajectoryGesture(x, y)
            val end = trajectoryDraft.lastOrNull() ?: trajectoryStart
            val trajectory = createTrajectory(type, trajectoryStart, end, trajectoryDraft)
            if (trajectory.paths.isNotEmpty() && trajectory.paths.any { it.size >= 2 }) {
                eng.canvasTrajectories += trajectory
                eng.activeCanvasTrajectoryIndex = eng.canvasTrajectories.lastIndex
                if (!eng.snapToAllVisibleTrajectories) eng.snapTrajectoryIndices += eng.activeCanvasTrajectoryIndex
            }
        }
        creatingTrajectoryType = null
        trajectoryPreview = null
        trajectoryDraft.clear()
        eng.trajectoryCreationType = null
        onStateChanged?.invoke()
        invalidate()
    }

    /**
     * Snaps [point] onto the nearest enabled trajectory path without allocating.
     * Trajectory snapping runs per stroke sample, and the old version built a list
     * plus `mapNotNull` intermediates for every call even when snapping was
     * off, which on a stylus move with several historical samples meant dozens
     * of short-lived objects per event on the UI thread.
     */
    private fun constrainToTrajectoryInPlace(point: FloatArray): Boolean {
        val eng = engine ?: return false
        val x = point[0]
        val y = point[1]
        var bestDistance = Float.POSITIVE_INFINITY
        var bestX = x
        var bestY = y
        var snapped = false

        if (eng.vectorTrajectorySnapEnabled && eng.vectorTrajectories.isNotEmpty()) {
            val excludeId = eng.vectorTrajectoryController.penTrajectoryId
            val useSelectedOnly = eng.selectedVectorTrajectoryIds.size > 1
            for (gIdx in eng.vectorTrajectories.indices) {
                val vg = eng.vectorTrajectories[gIdx]
                if (!eng.isVectorTrajectoryVisible(vg) || vg.id == excludeId) continue
                if (useSelectedOnly && !eng.isVectorTrajectorySelected(vg.id)) continue
                val contours = vg.snapContours()
                for (cIdx in contours.indices) {
                    val path = contours[cIdx]
                    for (i in 0 until path.lastIndex) {
                        val a = path[i]
                        val b = path[i + 1]
                        val dx = b.first - a.first
                        val dy = b.second - a.second
                        val length = dx * dx + dy * dy
                        val t = if (length <= 0f) 0f else (((x - a.first) * dx + (y - a.second) * dy) / length).coerceIn(0f, 1f)
                        val px = a.first + t * dx
                        val py = a.second + t * dy
                        val distance = (x - px) * (x - px) + (y - py) * (y - py)
                        if (distance < bestDistance) {
                            bestDistance = distance; bestX = px; bestY = py; snapped = true
                        }
                    }
                }
            }
            if (snapped) {
                point[0] = bestX
                point[1] = bestY
                return true
            }
        }

        val tool = eng.currentTool
        if (!eng.trajectorySnapEnabled || eng.trajectoryCreationType != null ||
            (tool != ToolMode.BRUSH && tool != ToolMode.ERASER && tool != ToolMode.SMUDGE && tool != ToolMode.BLEND)) return false
        val allVisible = eng.snapToAllVisibleTrajectories
        val trajectories = eng.canvasTrajectories
        snapCandidates.clear()
        if (allVisible) {
            snapCandidates.addAll(trajectories)
        } else {
            for (index in eng.snapTrajectoryIndices) {
                trajectories.getOrNull(index)?.let { snapCandidates.add(it) }
            }
        }
        if (snapCandidates.isEmpty()) return false

        for (trajectory in snapCandidates) {
            val paths = trajectory.paths
            for (p in 0 until paths.size) {
                val path = paths[p]
                for (i in 0 until path.lastIndex) {
                    val a = path[i]
                    val b = path[i + 1]
                    val dx = b.x - a.x
                    val dy = b.y - a.y
                    val length = dx * dx + dy * dy
                    val t = if (length <= 0f) 0f else (((x - a.x) * dx + (y - a.y) * dy) / length).coerceIn(0f, 1f)
                    val px = a.x + t * dx
                    val py = a.y + t * dy
                    val distance = (x - px) * (x - px) + (y - py) * (y - py)
                    if (distance < bestDistance) { bestDistance = distance; bestX = px; bestY = py }
                }
            }
        }
        point[0] = bestX
        point[1] = bestY
        return bestDistance.isFinite()
    }

    private fun drawTrajectory(canvas: Canvas, trajectory: CanvasTrajectory) {
        val paths = trajectory.drawingPaths
        for (i in paths.indices) canvas.drawPath(paths[i], trajectoryPaint)
    }

    private val vectorTrajectoryPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.4f
        color = Color.argb(235, 213, 0, 249) // Vivid electric magenta
        pathEffect = DashPathEffect(floatArrayOf(12f, 6f), 0f)
    }
    private val vectorTrajectorySelectedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.0f
        color = Color.argb(255, 255, 61, 0) // Vivid coral-red
    }
    private val vectorTrajectoryPreviewPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.8f
        color = Color.argb(200, 0, 145, 234) // Vivid azure
    }
    private val vectorTrajectoryNodePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }
    private val vectorTrajectoryHandleLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f
        color = Color.argb(220, 61, 90, 254) // Vivid indigo
    }
    private val vectorTrajectoryHandleDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(255, 0, 176, 255)
    }
    private val vectorTrajectorySelectedNodePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(255, 0, 230, 118) // Vivid emerald
    }
    private val vectorTrajectoryMarqueeFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(36, 255, 61, 0)
    }
    private val vectorTrajectoryMarqueeStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f
        color = Color.argb(230, 255, 61, 0)
    }
    private var lastMarqueeDashScale = -1f
    private val trajectoryLongPressRunnable = Runnable {
        val vgCtrl = engine?.vectorTrajectoryController ?: return@Runnable
        if (vgCtrl.onLongPress()) {
            performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
            onStateChanged?.invoke()
            invalidate()
        }
    }

    private fun cancelTrajectoryLongPress() {
        removeCallbacks(trajectoryLongPressRunnable)
    }

    private fun scheduleTrajectoryLongPress(vgCtrl: app.esenho.nativeengine.VectorTrajectoryController) {
        cancelTrajectoryLongPress()
        if (vgCtrl.hasPendingLongPressTrajectory) {
            postDelayed(trajectoryLongPressRunnable, android.view.ViewConfiguration.getLongPressTimeout().toLong())
        }
    }

    private var closeDwellWakeAt = 0L
    private val closeDwellWake = Runnable {
        closeDwellWakeAt = 0L
        invalidate()
    }

    private fun updateCloseDwell(ctrl: VectorTrajectoryController) {
        if (ctrl.closeTarget == null && closeDwellWakeAt == 0L) return
        val now = SystemClock.uptimeMillis()
        val delay = ctrl.updateCloseDwell(now)
        // Keep just one wake-up during the initial pause. Moving the anchor postpones it.
        val wakeAt = if (delay != null && delay > 0L) now + delay else 0L
        if (wakeAt != closeDwellWakeAt) {
            removeCallbacks(closeDwellWake)
            closeDwellWakeAt = wakeAt
            if (wakeAt != 0L) postDelayed(closeDwellWake, wakeAt - now)
        }
        if (delay == 0L) postInvalidateOnAnimation()
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(settleCamera)
        cameraMotion.finish()
        removeCallbacks(closeDwellWake)
        closeDwellWakeAt = 0L
        cancelTrajectoryLongPress()
        super.onDetachedFromWindow()
    }
    private val virtualCursorFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(240, 20, 20, 20)
    }
    private val virtualCursorStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f
        color = Color.WHITE
    }
    private val virtualCursorActivePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
        color = Color.argb(230, 255, 193, 7)
    }

    var virtualMouseEnabled: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            if (value) {
                if (virtualCursorX < 0f || virtualCursorY < 0f) {
                    virtualCursorX = (width * 0.5f).coerceAtLeast(1f)
                    virtualCursorY = (height * 0.5f).coerceAtLeast(1f)
                }
            } else if (virtualMousePressed) {
                setVirtualMouseButton(false)
            }
            if (!value) {
                trackpadPointerId = -1
                trackpadTapHoldActive = false
                trackpadLastTapTime = 0L
            }
            invalidate()
        }
    var virtualMousePressed: Boolean = false
        private set
    private var virtualCursorX: Float = -1f
    private var virtualCursorY: Float = -1f
    private var trackpadPointerId: Int = -1
    private var trackpadLastX: Float = 0f
    private var trackpadLastY: Float = 0f
    private var trackpadDownX: Float = 0f
    private var trackpadDownY: Float = 0f
    private var trackpadDownTime: Long = 0L
    private var trackpadLastTapTime: Long = 0L
    private var trackpadTapHoldActive: Boolean = false
    private var trackpadMoved: Boolean = false
    private val scratchNodePath = Path()

    private val designGridMajorPaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 0f
        color = Color.argb(68, 131, 165, 152)
        isAntiAlias = false
    }
    private val designGridMinorPaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 0f
        color = Color.argb(30, 131, 165, 152)
        isAntiAlias = false
    }
    private val rulerBgPaint = Paint().apply {
        style = Paint.Style.FILL
        color = Color.argb(215, 24, 26, 31)
    }
    private val rulerBorderPaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f
        color = Color.argb(140, 255, 255, 255)
    }
    private val rulerTickPaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f
        color = Color.argb(165, 210, 214, 220)
        isAntiAlias = false
    }
    private val rulerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(210, 220, 224, 230)
        textSize = 20f
    }
    private val rulerTrajectoryPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.argb(220, 0, 229, 255)
    }
    private val rulerTrajectoryActivePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.argb(245, 255, 193, 7)
    }
    private val snapLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.argb(235, 255, 64, 129)
    }
    private var draggingRulerTrajectory: app.esenho.nativeengine.RulerTrajectory? = null
    private val rulerScreenPt = FloatArray(2)

    var canvasThemeColors: app.esenho.ui.components.CanvasThemeColors =
        app.esenho.ui.components.CanvasThemeColors.DEFAULT
        set(value) {
            if (field == value) return
            field = value
            bgPaint.color = value.canvasBackground
            shadowPaint.color = value.documentShadow
            pixelGridPaint.color = value.pixelGrid
            designGridMajorPaint.color = value.designGridMajor
            designGridMinorPaint.color = value.designGridMinor
            rulerBgPaint.color = value.rulerBackground
            rulerBorderPaint.color = value.rulerBorder
            rulerTickPaint.color = value.rulerTick
            rulerTextPaint.color = value.rulerText
            invalidate()
        }

    fun setVirtualMouseButton(pressed: Boolean) {
        if (pressed == virtualMousePressed) return
        if (virtualCursorX < 0f || virtualCursorY < 0f) {
            virtualCursorX = (width * 0.5f).coerceAtLeast(1f)
            virtualCursorY = (height * 0.5f).coerceAtLeast(1f)
        }
        virtualMousePressed = pressed
        if (!pressed) finishCameraMotion()
        val now = SystemClock.uptimeMillis()
        dispatchPointerAction(
            actionMasked = if (pressed) MotionEvent.ACTION_DOWN else MotionEvent.ACTION_UP,
            x = virtualCursorX,
            y = virtualCursorY,
            toolType = MotionEvent.TOOL_TYPE_MOUSE,
            pressure = if (pressed) 0.85f else 0f,
            tilt = 0,
            metaState = 0,
            eventTime = now,
            sourceEvent = null,
        )
        invalidate()
    }

    fun moveVirtualMouseBy(dx: Float, dy: Float, metaState: Int = 0, eventTime: Long = SystemClock.uptimeMillis()) {
        if (!virtualMouseEnabled) return
        if (virtualCursorX < 0f || virtualCursorY < 0f) {
            virtualCursorX = (width * 0.5f).coerceAtLeast(1f)
            virtualCursorY = (height * 0.5f).coerceAtLeast(1f)
        }
        val maxW = width.toFloat().coerceAtLeast(1f)
        val maxH = height.toFloat().coerceAtLeast(1f)
        virtualCursorX = (virtualCursorX + dx * 1.15f).coerceIn(0f, maxW)
        virtualCursorY = (virtualCursorY + dy * 1.15f).coerceIn(0f, maxH)
        if (virtualMousePressed) {
            dispatchPointerAction(
                MotionEvent.ACTION_MOVE,
                virtualCursorX,
                virtualCursorY,
                MotionEvent.TOOL_TYPE_MOUSE,
                0.85f,
                0,
                metaState,
                eventTime,
                null,
            )
        } else {
            invalidate()
        }
    }

    private fun currentViewScale(): Float {
        transformMatrix.getValues(matrixValues)
        return hypot(matrixValues[Matrix.MSCALE_X], matrixValues[Matrix.MSKEW_Y]).coerceAtLeast(0.1f)
    }

    private val trajectoryClip = Rect()

    private fun drawVectorTrajectories(canvas: Canvas, eng: EsenhoEngine, scale: Float) {
        val ctrl = eng.vectorTrajectoryController
        updateCloseDwell(ctrl)
        val draft = ctrl.draftTrajectory
        val redrawOriginal = ctrl.redrawOriginal()
        val redrawSketch = ctrl.redrawSketch()
        val hideAuxNow = !ctrl.showAuxiliaries || (ctrl.tool == VectorTrajectoryTool.DRAW && draft != null && ctrl.hideWhileDrawing)
        if (hideAuxNow && draft == null && ctrl.candidate == null && ctrl.closeCandidate == null &&
            ctrl.refineCursor == null && redrawSketch == null && redrawOriginal == null) return
        if (eng.vectorTrajectories.isEmpty() && draft == null) return
        val dp = app.esenho.nativeengine.HandleMetrics.density
        val invScale = 1f / scale
        val hs = app.esenho.nativeengine.HandleMetrics.handleScale
        val nodeR = 6.5f * dp * hs * invScale
        val handleR = 5.0f * dp * hs * invScale
        vectorTrajectoryPaint.strokeWidth = 2.0f * dp * invScale
        vectorTrajectorySelectedPaint.strokeWidth = 2.6f * dp * invScale
        vectorTrajectoryPreviewPaint.strokeWidth = 1.6f * dp * invScale
        vectorTrajectoryHandleLinePaint.strokeWidth = 1.5f * dp * invScale

        // Canvas returns the actual clip in local coordinates, including any
        // expansion by lockCanvas. Leave room for miters and antialiasing.
        val clipped = canvas.getClipBounds(trajectoryClip)
        val margin = (20f * dp * hs + 4f) * invScale
        val left = (if (clipped) trajectoryClip.left.toFloat() else visibleDocument.left) - margin
        val top = (if (clipped) trajectoryClip.top.toFloat() else visibleDocument.top) - margin
        val right = (if (clipped) trajectoryClip.right.toFloat() else visibleDocument.right) + margin
        val bottom = (if (clipped) trajectoryClip.bottom.toFloat() else visibleDocument.bottom) + margin
        val editingNodes = ctrl.tool == VectorTrajectoryTool.NODES || ctrl.tool == VectorTrajectoryTool.PEN
        val selectedIndices = ctrl.selectedNodeIndices
        val singleSelection = selectedIndices.singleOrNull()
        // Wireframe overlays, nodes, handles and transform controls.
        if (!hideAuxNow) ctrl.forEachDisplayTrajectory { stored, trajectory ->
            if (!trajectory.visible || !eng.isVectorTrajectoryGroupVisible(stored.id)) return@forEachDisplayTrajectory
            val isSelected = eng.isVectorTrajectorySelected(stored.id)
            val transforming = ctrl.isTrajectoryTransformTarget(stored.id)
            val offsetX = if (transforming) ctrl.trajectoryTransformOffsetX(stored.id) else 0f
            val offsetY = if (transforming) ctrl.trajectoryTransformOffsetY(stored.id) else 0f
            val b = trajectory.bounds()
            val pathVisible = b.right + offsetX >= left && b.left + offsetX <= right &&
                b.bottom + offsetY >= top && b.top + offsetY <= bottom
            val drawNodes = isSelected && ctrl.tool != VectorTrajectoryTool.TRANSFORM
            // Even a lone moveTo can have a marker. Terminal handles may also
            // be visible when their open curve lies completely outside the clip.
            if (!pathVisible && !drawNodes) return@forEachDisplayTrajectory
            if (offsetX != 0f || offsetY != 0f) {
                canvas.save()
                trajectoryTransformMatrix.reset()
                trajectoryTransformMatrix.postTranslate(offsetX, offsetY)
                canvas.concat(trajectoryTransformMatrix)
            }
            if (pathVisible) {
                val path = if (transforming) trajectory.dragPath() else trajectory.toPath()
                canvas.drawPath(path, if (isSelected) vectorTrajectorySelectedPaint else vectorTrajectoryPaint)
            }
            if (drawNodes) {
                var flatIdx = 0
                for (contour in 0..trajectory.subPaths.size) {
                    val list = if (contour == 0) trajectory.nodes else trajectory.subPaths[contour - 1].nodes
                    for (nIdx in list.indices) {
                        val node = list[nIdx]
                        val index = flatIdx++
                        val outside = node.x < left || node.x > right || node.y < top || node.y > bottom
                        if (editingNodes && node.type != app.esenho.nativeengine.VectorTrajectoryNodeType.LINEAR) {
                            if (outside && ((node.x < left && node.inX < left && node.outX < left) ||
                                (node.x > right && node.inX > right && node.outX > right) ||
                                (node.y < top && node.inY < top && node.outY < top) ||
                                (node.y > bottom && node.inY > bottom && node.outY > bottom))) continue
                            if (node.inX != node.x || node.inY != node.y) {
                                canvas.drawLine(node.x, node.y, node.inX, node.inY, vectorTrajectoryHandleLinePaint)
                                canvas.drawCircle(node.inX, node.inY, handleR, vectorTrajectoryHandleDotPaint)
                            }
                            if (node.outX != node.x || node.outY != node.y) {
                                canvas.drawLine(node.x, node.y, node.outX, node.outY, vectorTrajectoryHandleLinePaint)
                                canvas.drawCircle(node.outX, node.outY, handleR, vectorTrajectoryHandleDotPaint)
                            }
                        }
                        if (outside) continue
                        val isNodeSelected = editingNodes && (index == ctrl.selectedNodeIndex ||
                            index == singleSelection || (selectedIndices.size > 1 && index in selectedIndices))
                        val fillP = if (isNodeSelected) vectorTrajectorySelectedNodePaint else vectorTrajectoryNodePaint
                        when (node.type) {
                            app.esenho.nativeengine.VectorTrajectoryNodeType.CORNER -> {
                                val r = nodeR * 1.3f
                                scratchNodePath.reset()
                                scratchNodePath.moveTo(node.x, node.y - r)
                                scratchNodePath.lineTo(node.x + r * 0.866f, node.y + r * 0.5f)
                                scratchNodePath.lineTo(node.x - r * 0.866f, node.y + r * 0.5f)
                                scratchNodePath.close()
                                canvas.drawPath(scratchNodePath, fillP)
                                canvas.drawPath(scratchNodePath, vectorTrajectorySelectedPaint)
                            }
                            app.esenho.nativeengine.VectorTrajectoryNodeType.LINEAR -> {
                                val r = nodeR * 1.15f
                                val w = r * 0.35f
                                scratchNodePath.reset()
                                scratchNodePath.moveTo(node.x - r, node.y - r + w)
                                scratchNodePath.lineTo(node.x - r + w, node.y - r)
                                scratchNodePath.lineTo(node.x, node.y - w)
                                scratchNodePath.lineTo(node.x + r - w, node.y - r)
                                scratchNodePath.lineTo(node.x + r, node.y - r + w)
                                scratchNodePath.lineTo(node.x + w, node.y)
                                scratchNodePath.lineTo(node.x + r, node.y + r - w)
                                scratchNodePath.lineTo(node.x + r - w, node.y + r)
                                scratchNodePath.lineTo(node.x, node.y + w)
                                scratchNodePath.lineTo(node.x - r + w, node.y + r)
                                scratchNodePath.lineTo(node.x - r, node.y + r - w)
                                scratchNodePath.lineTo(node.x - w, node.y)
                                scratchNodePath.close()
                                canvas.drawPath(scratchNodePath, fillP)
                                canvas.drawPath(scratchNodePath, vectorTrajectorySelectedPaint)
                            }
                            app.esenho.nativeengine.VectorTrajectoryNodeType.SYMMETRIC -> {
                                canvas.drawCircle(node.x, node.y, nodeR, fillP)
                                canvas.drawCircle(node.x, node.y, nodeR, vectorTrajectorySelectedPaint)
                                canvas.drawCircle(node.x, node.y, nodeR * 0.38f, vectorTrajectorySelectedPaint)
                            }
                            app.esenho.nativeengine.VectorTrajectoryNodeType.SMOOTH -> {
                                canvas.drawCircle(node.x, node.y, nodeR, fillP)
                                canvas.drawCircle(node.x, node.y, nodeR, vectorTrajectorySelectedPaint)
                            }
                        }
                    }
                }
            }
            if (offsetX != 0f || offsetY != 0f) canvas.restore()
        }
        if (!hideAuxNow && ctrl.tool == app.esenho.nativeengine.VectorTrajectoryTool.TRANSFORM) {
            ctrl.transformSelectionBounds()?.let { b ->
                canvas.drawRect(b.left, b.top, b.right, b.bottom, vectorTrajectoryHandleLinePaint)
                val rotY = b.top - 28f * dp * app.esenho.nativeengine.HandleMetrics.rotOffsetScale * invScale
                canvas.drawLine(b.centerX(), b.top, b.centerX(), rotY, vectorTrajectoryHandleLinePaint)
                canvas.drawCircle(b.centerX(), rotY, nodeR * 1.15f, vectorTrajectorySelectedNodePaint)
                canvas.drawCircle(b.left, b.top, nodeR, vectorTrajectoryNodePaint); canvas.drawCircle(b.left, b.top, nodeR, vectorTrajectorySelectedPaint)
                canvas.drawCircle(b.right, b.top, nodeR, vectorTrajectoryNodePaint); canvas.drawCircle(b.right, b.top, nodeR, vectorTrajectorySelectedPaint)
                canvas.drawCircle(b.right, b.bottom, nodeR, vectorTrajectoryNodePaint); canvas.drawCircle(b.right, b.bottom, nodeR, vectorTrajectorySelectedPaint)
                canvas.drawCircle(b.left, b.bottom, nodeR, vectorTrajectoryNodePaint); canvas.drawCircle(b.left, b.bottom, nodeR, vectorTrajectorySelectedPaint)
            }
        }
        if (draft != null) {
            canvas.drawPath(draft.toPath(), vectorTrajectorySelectedPaint)
        }
        redrawOriginal?.let { canvas.drawPath(it.toPath(), vectorTrajectoryPreviewPaint) }
        redrawSketch?.let { sketch ->
            canvas.drawPath(sketch.toPath(), vectorTrajectorySelectedPaint)
            val first = sketch.nodes.first()
            val last = sketch.nodes.last()
            canvas.drawCircle(first.x, first.y, nodeR, vectorTrajectorySelectedPaint)
            canvas.drawCircle(last.x, last.y, nodeR, vectorTrajectorySelectedPaint)
        }
        if (ctrl.showAuxiliaries && ctrl.tool == VectorTrajectoryTool.NODES) {
            ctrl.nodeInsertionPreview?.let { (x, y) ->
                val radius = nodeR * 1.15f
                val arm = radius * 0.48f
                canvas.drawCircle(x, y, radius, vectorTrajectoryNodePaint)
                canvas.drawCircle(x, y, radius, vectorTrajectoryPreviewPaint)
                canvas.drawLine(x - arm, y, x + arm, y, vectorTrajectoryPreviewPaint)
                canvas.drawLine(x, y - arm, x, y + arm, vectorTrajectoryPreviewPaint)
            }
        }
        ctrl.candidate?.let { canvas.drawCircle(it.x, it.y, nodeR * 1.7f, vectorTrajectorySelectedPaint) }
        ctrl.closeTarget?.takeIf { ctrl.closeRadius > 0f }
            ?.let { canvas.drawCircle(it.x, it.y, ctrl.closeRadius, vectorTrajectorySelectedPaint) }
        ctrl.closeCandidate?.takeIf { it !== ctrl.candidate }
            ?.let { canvas.drawCircle(it.x, it.y, nodeR * 1.7f, vectorTrajectorySelectedPaint) }
        ctrl.refineCursor?.let { (x, y) ->
            canvas.drawCircle(x, y, HandleMetrics.dp(ctrl.refineSettings.radius, scale), vectorTrajectorySelectedPaint)
        }
        val mRect = ctrl.marqueeRect
        if (mRect != null) {
            if (ctrl.marqueeSelectsTrajectories) {
                vectorTrajectoryMarqueeStrokePaint.strokeWidth = 1.6f * dp * invScale
                if (lastMarqueeDashScale != invScale) {
                    vectorTrajectoryMarqueeStrokePaint.pathEffect =
                        DashPathEffect(floatArrayOf(6f * dp * invScale, 4f * dp * invScale), 0f)
                    lastMarqueeDashScale = invScale
                }
                canvas.drawRect(mRect.left, mRect.top, mRect.right, mRect.bottom, vectorTrajectoryMarqueeFillPaint)
                canvas.drawRect(mRect.left, mRect.top, mRect.right, mRect.bottom, vectorTrajectoryMarqueeStrokePaint)
            } else {
                canvas.drawRect(mRect.left, mRect.top, mRect.right, mRect.bottom, vectorTrajectoryHandleLinePaint)
            }
        }
        drawActiveSnapLines(canvas, eng, ctrl.activeSnapLines, scale)
    }

    private fun drawDesignGrid(canvas: Canvas, eng: EsenhoEngine, scale: Float) {
        val cfg = eng.trajectorySnapConfig
        if (!cfg.showGrid || cfg.gridStep < 4f) return
        val w = eng.width.toFloat()
        val h = eng.height.toFloat()
        val minor = cfg.gridSpacing(scale)
        val iso = cfg.gridType == app.esenho.nativeengine.CanvasGridType.ISOMETRIC
        canvas.save()
        canvas.clipRect(0f, 0f, w, h)
        fun drawGrid(step: Float, paint: Paint) {
            val pitch = if (iso) step * VectorTrajectorySnapSolver.ISO_COS30 else step
            if (pitch * scale < 4f) return
            for (i in 0..floor(w / pitch).toInt()) {
                val x = i * pitch
                canvas.drawLine(x, 0f, x, h, paint)
            }
            // At column i the diagonals meet at y = (row + i / 2) * step.
            val rise = if (iso) w / (2f * VectorTrajectorySnapSolver.ISO_COS30) else 0f
            for (i in floor(-rise / step).toInt()..ceil((h + rise) / step).toInt()) {
                val y = i * step
                canvas.drawLine(0f, y, w, y + rise, paint)
                if (iso) canvas.drawLine(0f, y, w, y - rise, paint)
            }
        }
        if (minor < cfg.gridStep) drawGrid(minor, designGridMinorPaint)
        drawGrid(cfg.gridStep, designGridMajorPaint)
        canvas.restore()
    }

    private var rulerDash = Float.NaN
    private var snapDash = Float.NaN
    private val rulerSteps = floatArrayOf(5f, 10f, 20f, 25f, 50f, 100f, 200f, 250f, 500f, 1000f)

    private fun drawRulerTrajectories(canvas: Canvas, eng: EsenhoEngine, scale: Float) {
        if (eng.rulerTrajectories.isEmpty()) return
        val dp = app.esenho.nativeengine.HandleMetrics.density
        val invScale = 1f / scale
        val dash = 5f * dp * invScale
        if (dash != rulerDash) {
            val effect = DashPathEffect(floatArrayOf(dash, dash), 0f)
            rulerTrajectoryPaint.pathEffect = effect
            rulerTrajectoryActivePaint.pathEffect = effect
            rulerDash = dash
        }
        rulerTrajectoryPaint.strokeWidth = 1.4f * dp * invScale
        rulerTrajectoryActivePaint.strokeWidth = 2.0f * dp * invScale
        val extent = max(eng.width, eng.height).toFloat() * 4f + 4000f
        for (rg in eng.rulerTrajectories) {
            val paint = if (rg === draggingRulerTrajectory) rulerTrajectoryActivePaint else rulerTrajectoryPaint
            if (rg.axis == app.esenho.nativeengine.RulerTrajectoryAxis.HORIZONTAL) {
                canvas.drawLine(-extent, rg.position, extent, rg.position, paint)
            } else {
                canvas.drawLine(rg.position, -extent, rg.position, extent, paint)
            }
        }
    }

    private fun drawActiveSnapLines(
        canvas: Canvas,
        eng: EsenhoEngine,
        lines: List<app.esenho.nativeengine.SnapTrajectoryLine>,
        scale: Float,
    ) {
        if (lines.isEmpty()) return
        val dp = app.esenho.nativeengine.HandleMetrics.density
        val invScale = 1f / scale
        val dash = 4f * dp * invScale
        snapLinePaint.strokeWidth = 1.6f * dp * invScale
        if (dash != snapDash) {
            snapLinePaint.pathEffect = DashPathEffect(floatArrayOf(dash, dash), 0f)
            snapDash = dash
        }
        val extent = max(eng.width, eng.height).toFloat() * 2f + 2000f
        for (line in lines) {
            if (line.axis == app.esenho.nativeengine.RulerTrajectoryAxis.HORIZONTAL) {
                canvas.drawLine(-extent, line.position, extent, line.position, snapLinePaint)
            } else {
                canvas.drawLine(line.position, -extent, line.position, extent, snapLinePaint)
            }
        }
    }

    // Direct-mapped tick labels, bounded even during long pans.
    private val rulerValues = IntArray(256)
    private val rulerLabels = arrayOfNulls<String>(256)

    private fun rulerLabel(value: Int): String {
        val slot = (value * -1640531527) ushr 24
        val label = rulerLabels[slot]
        if (label != null && rulerValues[slot] == value) return label
        rulerValues[slot] = value
        return value.toString().also { rulerLabels[slot] = it }
    }

    private fun drawRulers(canvas: Canvas, eng: EsenhoEngine, scale: Float) {
        if (!eng.trajectorySnapConfig.showRulers) return
        val dp = app.esenho.nativeengine.HandleMetrics.density
        val bar = 20f * dp
        val vw = width.toFloat()
        val vh = height.toFloat()
        if (vw <= bar || vh <= bar) return

        rulerTextPaint.textSize = 9f * dp
        rulerBorderPaint.strokeWidth = 1f * dp
        rulerTickPaint.strokeWidth = 1f * dp

        // Top & left bars
        canvas.drawRect(bar, 0f, vw, bar, rulerBgPaint)
        canvas.drawRect(0f, bar, bar, vh, rulerBgPaint)
        canvas.drawLine(bar, bar, vw, bar, rulerBorderPaint)
        canvas.drawLine(bar, bar, bar, vh, rulerBorderPaint)

        val rawStep = (56f * dp) / scale
        val majorStep = rulerSteps.firstOrNull { it >= rawStep } ?: 1000f
        val minorStep = majorStep / 5f

        val topLeft = mapToCanvas(bar, bar)
        val botRight = mapToCanvas(vw, vh)
        val minCx = min(topLeft.first, botRight.first)
        val maxCx = max(topLeft.first, botRight.first)
        val minCy = min(topLeft.second, botRight.second)
        val maxCy = max(topLeft.second, botRight.second)

        // Horizontal ruler ticks
        canvas.save()
        canvas.clipRect(bar, 0f, vw, bar)
        var cx = floor(minCx / minorStep) * minorStep
        var safety = 0
        while (cx <= maxCx && safety++ < 400) {
            rulerScreenPt[0] = cx
            rulerScreenPt[1] = 0f
            transformMatrix.mapPoints(rulerScreenPt)
            val sx = rulerScreenPt[0]
            val isMajor = abs((cx / majorStep) - (cx / majorStep).roundToInt()) < 0.01f
            val tickLen = if (isMajor) bar * 0.55f else bar * 0.25f
            canvas.drawLine(sx, bar - tickLen, sx, bar, rulerTickPaint)
            if (isMajor) {
                canvas.drawText(rulerLabel(cx.roundToInt()), sx + 2f * dp, 10f * dp, rulerTextPaint)
            }
            cx += minorStep
        }
        canvas.restore()

        // Vertical ruler ticks
        canvas.save()
        canvas.clipRect(0f, bar, bar, vh)
        var cy = floor(minCy / minorStep) * minorStep
        safety = 0
        while (cy <= maxCy && safety++ < 400) {
            rulerScreenPt[0] = 0f
            rulerScreenPt[1] = cy
            transformMatrix.mapPoints(rulerScreenPt)
            val sy = rulerScreenPt[1]
            val isMajor = abs((cy / majorStep) - (cy / majorStep).roundToInt()) < 0.01f
            val tickLen = if (isMajor) bar * 0.55f else bar * 0.25f
            canvas.drawLine(bar - tickLen, sy, bar, sy, rulerTickPaint)
            if (isMajor) {
                canvas.save()
                canvas.rotate(-90f, 10f * dp, sy - 2f * dp)
                canvas.drawText(rulerLabel(cy.roundToInt()), 10f * dp, sy - 2f * dp, rulerTextPaint)
                canvas.restore()
            }
            cy += minorStep
        }
        canvas.restore()

        // Corner badge
        canvas.drawRect(0f, 0f, bar, bar, rulerBgPaint)
        canvas.drawRect(0f, 0f, bar, bar, rulerBorderPaint)
        canvas.drawText("px", 3f * dp, 13f * dp, rulerTextPaint)
    }

    private fun tryStartRulerDrag(x: Float, y: Float): Boolean {
        val eng = engine ?: return false
        if (!eng.trajectorySnapConfig.showRulers) return false
        val bar = 20f * app.esenho.nativeengine.HandleMetrics.density
        if (y <= bar && x > bar) {
            val (_, cy) = mapToCanvas(x, y)
            draggingRulerTrajectory = eng.addRulerTrajectory(app.esenho.nativeengine.RulerTrajectoryAxis.HORIZONTAL, cy)
            invalidate()
            return true
        }
        if (x <= bar && y > bar) {
            val (cx, _) = mapToCanvas(x, y)
            draggingRulerTrajectory = eng.addRulerTrajectory(app.esenho.nativeengine.RulerTrajectoryAxis.VERTICAL, cx)
            invalidate()
            return true
        }
        return false
    }

    private fun updateRulerDrag(x: Float, y: Float) {
        val rg = draggingRulerTrajectory ?: return
        val eng = engine ?: return
        val (cx, cy) = mapToCanvas(x, y)
        val snap = VectorTrajectorySnapSolver.snapPoint(cx, cy, eng, currentViewScale(), excludeRuler = rg)
        rg.position = if (rg.axis == app.esenho.nativeengine.RulerTrajectoryAxis.HORIZONTAL) snap.y else snap.x
        editSnapLines = snap.lines.filter { it.axis == rg.axis }
        invalidate()
    }

    private fun finishRulerDrag(x: Float, y: Float) {
        val rg = draggingRulerTrajectory ?: return
        updateRulerDrag(x, y)
        draggingRulerTrajectory = null
        val eng = engine ?: return
        val bar = 20f * app.esenho.nativeengine.HandleMetrics.density
        val droppedOnBar = if (rg.axis == app.esenho.nativeengine.RulerTrajectoryAxis.HORIZONTAL) y <= bar else x <= bar
        if (droppedOnBar) {
            eng.removeRulerTrajectory(rg.id)
        } else {
            eng.notifyTrajectoryOverlayChanged()
        }
        onStateChanged?.invoke()
        invalidate()
    }

    // Only claim a second finger once a new handle has been pulled out.
    private fun handlePenModifier(event: MotionEvent): Boolean {
        val ctrl = engine?.vectorTrajectoryController ?: return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_CANCEL -> {
                penDragPointerId = null
                return false
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (penDragPointerId != null) return true
                if (event.pointerCount != 2 || !ctrl.isDraggingPenHandle ||
                    event.getToolType(event.actionIndex) != MotionEvent.TOOL_TYPE_FINGER) return false
                penDragPointerId = event.getPointerId(1 - event.actionIndex)
                return true
            }
        }
        val id = penDragPointerId ?: return false
        if (event.actionMasked == MotionEvent.ACTION_UP) {
            penDragPointerId = null
            return true
        }
        // After the drawing finger lifts, consume the remaining touches until the last up.
        val index = event.findPointerIndex(id)
        if (index < 0 || !ctrl.isDraggingPenHandle) return true
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                val (cx, cy) = mapToCanvas(event.getX(index), event.getY(index))
                ctrl.onMove(cx, cy, event.pressure, independentPenHandle = true)
                invalidate()
            }
            MotionEvent.ACTION_POINTER_UP -> {
                if (event.actionIndex == index) {
                    val (cx, cy) = mapToCanvas(event.getX(index), event.getY(index))
                    ctrl.onUp(cx, cy)
                    onStateChanged?.invoke()
                    invalidate()
                } else if (event.pointerCount == 2) {
                    penDragPointerId = null
                }
            }
        }
        return true
    }

    override fun onHoverEvent(event: MotionEvent): Boolean {
        val ctrl = engine?.vectorTrajectoryController
        if (ctrl?.usesBrushPointer != true) return super.onHoverEvent(event)
        val (x, y) = mapToCanvas(event.x, event.y)
        if (ctrl.hover(x, y, currentViewScale(), event.actionMasked == MotionEvent.ACTION_HOVER_EXIT)) invalidate()
        return true
    }

    private var strokeDragStart: Pair<Float, Float>? = null
    private var strokeDragObject: Int? = null
    private var strokeDragNode = -1
    private var strokeDragUsesNodes = false

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val strokeEngine = engine
        if (strokeEngine != null && strokeEngine.strokeMoveMode && strokeEngine.selectedStrokeIndex != null) {
            val (x, y) = mapToCanvas(event.x, event.y)
            fun clearStrokeDrag() {
                strokeDragStart = null; strokeDragObject = null; strokeDragNode = -1
                strokeEngine.strokeNodePreviewIndex = -1
                strokeEngine.strokePreviewDx = 0f; strokeEngine.strokePreviewDy = 0f
            }
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    clearStrokeDrag()
                    strokeDragUsesNodes = strokeEngine.strokeNodeMode
                    if (strokeDragUsesNodes) {
                        val points = strokeEngine.selectedStrokeSamples
                        var distance = app.esenho.nativeengine.HandleMetrics.handleDp(
                            app.esenho.nativeengine.HandleMetrics.NODE_HIT_DP, currentViewScale())
                        if (points != null) for (i in 0 until points.size / 4) {
                            val d = kotlin.math.hypot(x - points[i*4], y - points[i*4+1])
                            if (d < distance) { distance = d; strokeDragNode = i }
                        }
                        if (strokeDragNode < 0) return true
                        strokeEngine.strokeNodePreviewIndex = strokeDragNode
                    }
                    strokeDragObject = strokeEngine.selectedStrokeIndex
                    strokeDragStart = x to y
                    invalidate(); return true
                }
                MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> {
                    clearStrokeDrag(); invalidate()
                }
                MotionEvent.ACTION_MOVE -> if (strokeDragStart != null && event.pointerCount == 1) {
                    if (strokeDragObject != strokeEngine.selectedStrokeIndex) { clearStrokeDrag(); return true }
                    val start = strokeDragStart!!
                    strokeEngine.strokePreviewDx = x - start.first
                    strokeEngine.strokePreviewDy = y - start.second
                    invalidate(); return true
                }
                MotionEvent.ACTION_UP -> if (strokeDragStart != null) {
                    val start = strokeDragStart!!
                    val dx = x - start.first; val dy = y - start.second
                    if (strokeDragObject == strokeEngine.selectedStrokeIndex && kotlin.math.abs(dx) + kotlin.math.abs(dy) > 0.01f) {
                        val ok = if (strokeDragUsesNodes) strokeEngine.modifySelectedStroke(
                            app.esenho.nativeengine.EsenhoEngine.StrokeEdit.NODE, dx, dy, node = strokeDragNode)
                            else strokeEngine.editSelectedStroke(dx = dx, dy = dy)
                        if (!ok) android.widget.Toast.makeText(context,
                            "Não foi possível editar a pincelada. Remova a seleção ou transformação ativa.", android.widget.Toast.LENGTH_SHORT).show()
                    }
                    clearStrokeDrag(); onStateChanged?.invoke(); invalidate(); return true
                }
            }
            return true
        }

        val pointerCount = event.pointerCount
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> finishCameraMotion()
            MotionEvent.ACTION_POINTER_UP -> if (pointerCount == 2) finishCameraMotion()
        }

        if (virtualMouseEnabled && (virtualMousePressed || (pointerCount == 1 && !isTransforming))) {
            if (virtualCursorX < 0f || virtualCursorY < 0f) {
                virtualCursorX = (width * 0.5f).coerceAtLeast(1f)
                virtualCursorY = (height * 0.5f).coerceAtLeast(1f)
            }
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    trackpadPointerId = event.getPointerId(0)
                    trackpadLastX = event.x
                    trackpadLastY = event.y
                    trackpadDownX = event.x
                    trackpadDownY = event.y
                    trackpadDownTime = event.eventTime
                    trackpadMoved = false
                    if (!virtualMousePressed && trackpadLastTapTime > 0L && (event.eventTime - trackpadLastTapTime) < 260L) {
                        trackpadTapHoldActive = true
                        trackpadLastTapTime = 0L
                        setVirtualMouseButton(true)
                    }
                    invalidate()
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    if (trackpadPointerId == -1) {
                        val idx = event.actionIndex
                        trackpadPointerId = event.getPointerId(idx)
                        trackpadLastX = event.getX(idx)
                        trackpadLastY = event.getY(idx)
                    }
                    invalidate()
                }
                MotionEvent.ACTION_MOVE -> {
                    val idx = if (trackpadPointerId != -1) event.findPointerIndex(trackpadPointerId) else 0
                    if (idx >= 0) {
                        val px = event.getX(idx)
                        val py = event.getY(idx)
                        val dx = px - trackpadLastX
                        val dy = py - trackpadLastY
                        trackpadLastX = px
                        trackpadLastY = py
                        if (hypot(px - trackpadDownX, py - trackpadDownY) > 6f) {
                            trackpadMoved = true
                        }
                        moveVirtualMouseBy(dx, dy, event.metaState, event.eventTime)
                    }
                }
                MotionEvent.ACTION_POINTER_UP -> {
                    val upIdx = event.actionIndex
                    if (event.getPointerId(upIdx) == trackpadPointerId) {
                        val nextIdx = if (upIdx == 0) 1 else 0
                        if (nextIdx < event.pointerCount) {
                            trackpadPointerId = event.getPointerId(nextIdx)
                            trackpadLastX = event.getX(nextIdx)
                            trackpadLastY = event.getY(nextIdx)
                        } else {
                            trackpadPointerId = -1
                        }
                    }
                    invalidate()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    trackpadPointerId = -1
                    if (trackpadTapHoldActive) {
                        trackpadTapHoldActive = false
                        setVirtualMouseButton(false)
                    } else if (event.actionMasked == MotionEvent.ACTION_UP &&
                        !trackpadMoved && !virtualMousePressed && (event.eventTime - trackpadDownTime) < 220L
                    ) {
                        trackpadLastTapTime = event.eventTime
                        dispatchPointerAction(
                            MotionEvent.ACTION_DOWN,
                            virtualCursorX,
                            virtualCursorY,
                            MotionEvent.TOOL_TYPE_MOUSE,
                            0.85f,
                            0,
                            event.metaState,
                            event.eventTime,
                            null,
                        )
                        dispatchPointerAction(
                            MotionEvent.ACTION_UP,
                            virtualCursorX,
                            virtualCursorY,
                            MotionEvent.TOOL_TYPE_MOUSE,
                            0f,
                            0,
                            event.metaState,
                            event.eventTime + 10L,
                            null,
                        )
                    }
                    invalidate()
                }
            }
            return true
        }

        if ((pointerCount > 1 || penDragPointerId != null) && handlePenModifier(event)) return true
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                fingerPressure.reset()
                maxPointersInGesture = 1
                historyGestureHandled = false
                initialPointerPositions.clear()
                initialPointerPositions[event.getPointerId(0)] = event.x to event.y
                historyGestureStartTime = event.eventTime
                twoFingerMoved = false
                isTransforming = false
                isEyedropperActive = false
                lastSingleTouchX = event.x
                lastSingleTouchY = event.y

                val tool = engine?.currentTool
                if (tool != null && tool != ToolMode.PAN && tool != ToolMode.EYEDROPPER) {
                    requestUnbufferedDispatch(event)
                }

                val tilt = (event.getAxisValue(MotionEvent.AXIS_TILT) * 180f / Math.PI).toInt()
                return dispatchPointerAction(
                    MotionEvent.ACTION_DOWN,
                    event.x,
                    event.y,
                    event.getToolType(0),
                    strokePressure(event),
                    tilt,
                    event.metaState,
                    event.eventTime,
                    event,
                )
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                maxPointersInGesture = max(maxPointersInGesture, pointerCount)
                initialPointerPositions[event.getPointerId(event.actionIndex)] =
                    event.getX(event.actionIndex) to event.getY(event.actionIndex)
                isEyedropperActive = false

                if (pointerCount >= 2) {
                    // Enter 2-Finger Transform Mode (Pan, Zoom, Rotate)
                    isTransforming = true
                    pendingCanvasDown = null
                    fingerPressure.reset()

                    // Cancel and erase any single-finger dab painted when finger 0 touched down
                    cancelTrajectoryLongPress()
                    engine?.cancelActiveStroke()
                    engine?.vectorTrajectoryController?.onCancel()
                    engine?.transformState?.cancelGesture()
                    activeTransformHandle = app.esenho.nativeengine.TransformState.Handle.NONE
                    restoreStylusEraserTool()

                    val p0x = event.getX(0)
                    val p0y = event.getY(0)
                    val p1x = event.getX(1)
                    val p1y = event.getY(1)

                    lastMidX = (p0x + p1x) / 2f
                    lastMidY = (p0y + p1y) / 2f
                    lastSpan = hypot(p1x - p0x, p1y - p0y)
                    lastAngle = Math.toDegrees(atan2((p1y - p0y).toDouble(), (p1x - p0x).toDouble())).toFloat()

                    if (pointerCount == 2) {
                        matrixBeforeTwoFinger.set(transformMatrix)
                    }

                    invalidate()
                    return true
                }
            }

            MotionEvent.ACTION_MOVE -> {
                if (draggingRulerTrajectory != null && pointerCount == 1) {
                    updateRulerDrag(event.x, event.y)
                    return true
                }
                if (draggingTrajectoryIndex >= 0 && pointerCount == 1) {
                    val (cx, cy) = mapToCanvas(event.x, event.y)
                    val dx = cx - trajectoryDragStart.x
                    val dy = cy - trajectoryDragStart.y
                    val current = engine?.canvasTrajectories?.getOrNull(draggingTrajectoryIndex)
                    if (current != null) {
                        engine?.canvasTrajectories?.set(
                            draggingTrajectoryIndex,
                            CanvasTrajectory(
                                current.type,
                                trajectoryDragOriginal.map { path ->
                                    path.map { TrajectoryPoint(it.x + dx, it.y + dy) }
                                },
                            ),
                        )
                    }
                    invalidate()
                    return true
                }
                if (creatingTrajectoryType != null && pointerCount == 1) {
                    moveTrajectoryGesture(event.x, event.y)
                    return true
                }
                val tState = engine?.transformState
                if (tState != null && activeTransformHandle != app.esenho.nativeengine.TransformState.Handle.NONE && pointerCount == 1) {
                    moveTransform(tState, event.x, event.y, event.metaState)
                    return true
                }

                if (isEyedropperActive) {
                    loupeScreenX = event.x
                    loupeScreenY = event.y
                    val (cx, cy) = mapToCanvas(event.x, event.y)
                    val c = engine?.pickColorAt(cx, cy) ?: Color.BLACK
                    loupePickedColor = c
                    onColorPicked?.invoke(c)
                    invalidate()
                    return true
                }

                if (isTransforming && pointerCount >= 2) {
                    val p0x = event.getX(0)
                    val p0y = event.getY(0)
                    val p1x = event.getX(1)
                    val p1y = event.getY(1)

                    val currMidX = (p0x + p1x) / 2f
                    val currMidY = (p0y + p1y) / 2f
                    val currSpan = hypot(p1x - p0x, p1y - p0y)
                    val currAngle = Math.toDegrees(atan2((p1y - p0y).toDouble(), (p1x - p0x).toDouble())).toFloat()

                    val panDx = currMidX - lastMidX
                    val panDy = currMidY - lastMidY
                    val rawScaleDelta = if (lastSpan > 10f) (currSpan / lastSpan).coerceIn(0.7f, 1.4f) else 1f

                    // Limit zoom range to keep canvas within reasonable bounds (5% to 4000%)
                    transformMatrix.getValues(matrixValues)
                    val currentScale = hypot(matrixValues[Matrix.MSCALE_X], matrixValues[Matrix.MSKEW_Y])
                    val scaleDelta = if ((currentScale * rawScaleDelta < 0.05f && rawScaleDelta < 1f) ||
                                         (currentScale * rawScaleDelta > 40.0f && rawScaleDelta > 1f)) {
                        1.0f
                    } else {
                        rawScaleDelta
                    }

                    var angleDelta = currAngle - lastAngle
                    while (angleDelta > 180f) angleDelta -= 360f
                    while (angleDelta < -180f) angleDelta += 360f

                    // Accurate displacement check: if either finger traveled or span changed, it's a zoom/pan gesture, NOT a tap
                    if (!twoFingerMoved) twoFingerMoved = (0 until pointerCount).any { index ->
                        val initial = initialPointerPositions[event.getPointerId(index)] ?: return@any true
                        hypot(event.getX(index) - initial.first, event.getY(index) - initial.second) > 12f
                    }

                    // Scale and rotate around the previous midpoint before translating.
                    val rotate = abs(angleDelta) > 0.05f
                    val pan = panDx != 0f || panDy != 0f
                    if (scaleDelta != 1f) transformMatrix.postScale(scaleDelta, scaleDelta, lastMidX, lastMidY)
                    if (rotate) transformMatrix.postRotate(angleDelta, lastMidX, lastMidY)
                    if (pan) transformMatrix.postTranslate(panDx, panDy)
                    if (pan || rotate || scaleDelta != 1f) cameraMoved()

                    lastMidX = currMidX
                    lastMidY = currMidY
                    lastSpan = currSpan
                    lastAngle = currAngle
                    return true
                }

                if (!isTransforming && pointerCount == 1) {
                    if (engine?.currentTool == ToolMode.PAN) {
                        panTo(event.x, event.y)
                        return true
                    }

                    if (engine?.transformState != null) {
                        return true
                    }

                    val vgCtrl = engine?.vectorTrajectoryController
                    if (vgCtrl != null && vgCtrl.tool != app.esenho.nativeengine.VectorTrajectoryTool.NONE) {
                        moveVectorTrajectory(vgCtrl, event.x, event.y, event.metaState, event.eventTime, event)
                        return true
                    }

                    pendingCanvasDown?.let { pending ->
                        pendingCanvasDown = null
                        engine?.onTouchDown(pending.x, pending.y, pending.pressure, pending.tilt, 0)
                    }

                    processHistoricalStrokeSamples(event)

                    mapAndConstrain(event.x, event.y)
                    val pressure = strokePressure(event)
                    val tilt = (event.getAxisValue(MotionEvent.AXIS_TILT) * 180f / Math.PI).toInt()

                    val touchStartNs = System.nanoTime()
                    engine?.onTouchMove(strokePoint[0], strokePoint[1], pressure, tilt, 0)
                    PerfTrace.touch(System.nanoTime() - touchStartNs)
                    val eng = engine
                    if (eng == null || !strokeDirtyFrame(eng)) invalidate()
                    return true
                }
            }

            MotionEvent.ACTION_POINTER_UP -> {
                if (isTransforming) {
                    val remaining = event.pointerCount - 1
                    if (remaining >= 2) {
                        val upIndex = event.actionIndex
                        val p0Idx = if (upIndex == 0) 1 else 0
                        val p1Idx = if (upIndex <= 1) 2 else 1
                        val p0x = event.getX(p0Idx)
                        val p0y = event.getY(p0Idx)
                        val p1x = event.getX(p1Idx)
                        val p1y = event.getY(p1Idx)
                        lastMidX = (p0x + p1x) / 2f
                        lastMidY = (p0y + p1y) / 2f
                        lastSpan = hypot(p1x - p0x, p1y - p0y)
                        lastAngle = Math.toDegrees(atan2((p1y - p0y).toDouble(), (p1x - p0x).toDouble())).toFloat()
                    }
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                if (draggingRulerTrajectory != null) {
                    finishRulerDrag(event.x, event.y)
                    return true
                }
                if (draggingTrajectoryIndex >= 0) {
                    draggingTrajectoryIndex = -1
                    trajectoryDragOriginal = emptyList()
                    onStateChanged?.invoke()
                    invalidate()
                    return true
                }
                if (creatingTrajectoryType != null) {
                    finishTrajectoryGesture(event.x, event.y)
                    return true
                }
                if (isTransforming) {
                    val duration = event.eventTime - historyGestureStartTime
                    if (!historyGestureHandled && !twoFingerMoved && duration <= 650L) {
                        historyGestureHandled = true
                        transformMatrix.set(matrixBeforeTwoFinger)
                        updateInverseMatrix()
                        if (maxPointersInGesture >= 3) {
                            engine?.redo()
                        } else if (maxPointersInGesture == 2) {
                            engine?.undo()
                        }
                        onStateChanged?.invoke()
                    }
                    isTransforming = false
                    invalidate()
                    return true
                }

                if (activeTransformHandle != app.esenho.nativeengine.TransformState.Handle.NONE) {
                    finishTransform(event.x, event.y, event.metaState)
                    return true
                }

                val vgCtrl = engine?.vectorTrajectoryController
                if (vgCtrl != null && vgCtrl.tool != app.esenho.nativeengine.VectorTrajectoryTool.NONE) {
                    cancelTrajectoryLongPress()
                    val (cx, cy) = mapToCanvas(event.x, event.y)
                    processTrajectoryHistory(vgCtrl, event)
                    vgCtrl.onUp(cx, cy, strokePressure(event), event.eventTime)
                    onStateChanged?.invoke()
                    invalidate()
                    return true
                }

                if (isEyedropperActive) {
                    isEyedropperActive = false
                    if (engine?.currentTool == ToolMode.EYEDROPPER) {
                        engine?.currentTool = ToolMode.BRUSH
                    }
                    invalidate()
                    return true
                }

                if (isTransforming) {
                    isTransforming = false
                    invalidate()
                    return true
                }

                if (engine?.currentTool == ToolMode.PAN) {
                    invalidate()
                    return true
                }

                if (engine?.transformState != null) {
                    return true
                }

                mapAndConstrain(event.x, event.y)
                // Historical samples reuse strokePoint, so keep the release point
                // before processing them.
                val cx = strokePoint[0]
                val cy = strokePoint[1]
                pendingCanvasDown?.let { pending ->
                    pendingCanvasDown = null
                    engine?.onTouchDown(pending.x, pending.y, pending.pressure, pending.tilt, 0)
                }
                processHistoricalStrokeSamples(event)
                val pressure = strokePressure(event)
                engine?.onTouchUp(cx, cy, pressure)
                restoreStylusEraserTool()
                onStateChanged?.invoke()
                invalidate()
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                cancelTrajectoryLongPress()
                draggingRulerTrajectory?.let { engine?.removeRulerTrajectory(it.id) }
                draggingRulerTrajectory = null
                if (creatingTrajectoryType != null) finishTrajectoryGesture(lastSingleTouchX, lastSingleTouchY, cancelled = true)
                draggingTrajectoryIndex = -1
                trajectoryDragOriginal = emptyList()
                engine?.transformState?.cancelGesture()
                engine?.vectorTrajectoryController?.onCancel()
                activeTransformHandle = app.esenho.nativeengine.TransformState.Handle.NONE
                isEyedropperActive = false
                isTransforming = false
                pendingCanvasDown = null
                fingerPressure.reset()
                engine?.cancelActiveStroke()
                restoreStylusEraserTool()
                invalidate()
                return true
            }
        }

        return super.onTouchEvent(event)
    }

    private fun drawEditor(canvas: Canvas) {
        val drawStartNs = System.nanoTime()
        val eng = engine
        if (eng == null) {
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
            return
        }
        if (eng.isStrokeActive && eng.needsCurveTimeTicks) {
            eng.tickCurveStroke()
            postInvalidateOnAnimation()
        }

        // Basis lengths give the actual zoom even at a quarter turn.
        transformMatrix.getValues(matrixValues)
        val scaleX = hypot(matrixValues[Matrix.MSCALE_X], matrixValues[Matrix.MSKEW_Y])
        val scaleY = hypot(matrixValues[Matrix.MSKEW_X], matrixValues[Matrix.MSCALE_Y])
        val gridScale = min(scaleX, scaleY)
        val rotated = abs(matrixValues[Matrix.MSKEW_Y]) > scaleX * 0.001f
        val filtered = cameraMotion.filterBitmap(gridScale, rotated)
        displayPaint.isFilterBitmap = filtered
        val bmpStartNs = System.nanoTime()
        val bmp = eng.rasterBitmap(gridScale, cameraMotion.active)
        val renderNs = System.nanoTime() - bmpStartNs

        // Test all four inverse-mapped corners, not the rotated document's
        // screen AABB. Keep the original underlays near antialiased edges.
        val docW = eng.width.toFloat()
        val docH = eng.height.toFloat()
        visibleDocument.set(-2f, -2f, width + 2f, height + 2f)
        inverseMatrix.mapRect(visibleDocument)
        val covered = bmp != null && visibleDocument.left >= 0f && visibleDocument.top >= 0f &&
            visibleDocument.right <= docW && visibleDocument.bottom <= docH
        if (!covered) canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
        canvas.save()
        canvas.concat(transformMatrix)
        if (!covered) {
            canvas.drawRect(4f, 4f, docW + 8f, docH + 8f, shadowPaint)
            canvas.drawRect(0f, 0f, docW, docH, paperPaint)
        }

        var bitmapNs = 0L
        if (bmp != null) {
            displayBounds.set(0f, 0f, docW, docH)
            val startNs = System.nanoTime()
            canvas.drawBitmap(bmp, null, displayBounds, displayPaint)
            bitmapNs = System.nanoTime() - startNs
            cameraMotion.recordBitmapDraw(rotated, filtered, bitmapNs)
        }

        // 4. Pixel Art Grid Overlay
        if (eng.pixelArtGrid && gridScale >= 4f) {
            val step = eng.pixelArtGridStep.coerceAtLeast(1).toFloat()
            var gx = floor(max(0f, visibleDocument.left) / step) * step
            while (gx <= docW && gx <= visibleDocument.right) {
                canvas.drawLine(gx, 0f, gx, eng.height.toFloat(), pixelGridPaint)
                gx += step
            }
            var gy = floor(max(0f, visibleDocument.top) / step) * step
            while (gy <= docH && gy <= visibleDocument.bottom) {
                canvas.drawLine(0f, gy, eng.width.toFloat(), gy, pixelGridPaint)
                gy += step
            }
        }

        // 5. Symmetry Trajectories
        if (eng.symmetryMode != app.esenho.nativeengine.SymmetryMode.OFF) {
            val midX = eng.width / 2f
            val midY = eng.height / 2f
            when (eng.symmetryMode) {
                app.esenho.nativeengine.SymmetryMode.MIRROR_X -> {
                    canvas.drawLine(midX, 0f, midX, eng.height.toFloat(), symmetryTrajectoryPaint)
                }
                app.esenho.nativeengine.SymmetryMode.MIRROR_Y -> {
                    canvas.drawLine(0f, midY, eng.width.toFloat(), midY, symmetryTrajectoryPaint)
                }
                app.esenho.nativeengine.SymmetryMode.QUAD -> {
                    canvas.drawLine(midX, 0f, midX, eng.height.toFloat(), symmetryTrajectoryPaint)
                    canvas.drawLine(0f, midY, eng.width.toFloat(), midY, symmetryTrajectoryPaint)
                }
                app.esenho.nativeengine.SymmetryMode.RADIAL -> {
                    canvas.drawLine(midX, 0f, midX, eng.height.toFloat(), symmetryTrajectoryPaint)
                    canvas.drawLine(0f, midY, eng.width.toFloat(), midY, symmetryTrajectoryPaint)
                    canvas.drawLine(0f, 0f, eng.width.toFloat(), eng.height.toFloat(), symmetryTrajectoryPaint)
                    canvas.drawLine(0f, eng.height.toFloat(), eng.width.toFloat(), 0f, symmetryTrajectoryPaint)
                }
                else -> {}
            }
        }

        val overlayScale = scaleX.coerceAtLeast(0.1f)
        for (i in eng.canvasTrajectories.indices) drawTrajectory(canvas, eng.canvasTrajectories[i])
        drawDesignGrid(canvas, eng, overlayScale)
        drawRulerTrajectories(canvas, eng, overlayScale)
        drawVectorTrajectories(canvas, eng, overlayScale)
        eng.selectedStrokeBounds?.let { bounds ->
            vectorTrajectorySelectedPaint.strokeWidth = 2f * HandleMetrics.density / overlayScale
            val editingNodes = eng.strokeNodeMode
            val points = eng.selectedStrokeSamples
            val dx = eng.strokePreviewDx; val dy = eng.strokePreviewDy
            if (editingNodes && points != null && eng.strokePreviewScale == 1f) {
                val radius = app.esenho.nativeengine.HandleMetrics.handleDp(5f, overlayScale)
                var left = bounds.left; var top = bounds.top; var right = bounds.right; var bottom = bounds.bottom
                for (i in 0 until points.size / 4) {
                    val active = i == eng.strokeNodePreviewIndex
                    val x = points[i*4] + if (active) dx else 0f
                    val y = points[i*4+1] + if (active) dy else 0f
                    left = minOf(left, x); right = maxOf(right, x)
                    top = minOf(top, y); bottom = maxOf(bottom, y)
                    canvas.drawCircle(x, y, radius, if (active) strokeSelectedNodePaint else strokeNodePaint)
                    canvas.drawCircle(x, y, radius, vectorTrajectorySelectedPaint)
                }
                canvas.drawRect(left, top, right + 1f, bottom + 1f, vectorTrajectorySelectedPaint)
            } else {
                val halfWidth = bounds.width() * eng.strokePreviewScale * .5f
                val halfHeight = bounds.height() * eng.strokePreviewScale * .5f
                canvas.drawRect(bounds.centerX() - halfWidth + dx, bounds.centerY() - halfHeight + dy,
                    bounds.centerX() + halfWidth + dx + 1f, bounds.centerY() + halfHeight + dy + 1f, vectorTrajectorySelectedPaint)
            }
        }
        if (eng.isStrokeActive || pendingCanvasDown != null || draggingRulerTrajectory != null ||
            activeTransformHandle != TransformState.Handle.NONE || creatingTrajectoryType != null) {
            drawActiveSnapLines(canvas, eng, editSnapLines, overlayScale)
        }
        creatingTrajectoryType?.let { type ->
            if (trajectoryDraft.size >= 2) {
                val preview = trajectoryPreview ?: createTrajectory(type, trajectoryStart, trajectoryDraft.last(), trajectoryDraft)
                    .also { trajectoryPreview = it }
                drawTrajectory(canvas, preview)
            }
        }

        // 6. Active Selection Boundary (Dynamic High-Contrast Marching Ants)
        if (eng.selectionActive) {
            setAntsPhase()

            val path = eng.selectionPath
            if (path != null) {
                canvas.drawPath(path, selectionFillPaint)
                canvas.drawPath(path, selectionAntsBlackPaint)
                canvas.drawPath(path, selectionAntsWhitePaint)
            } else if (eng.selectionBounds != null) {
                val b = eng.selectionBounds!!
                val left = b.left.toFloat()
                val top = b.top.toFloat()
                val right = b.right.toFloat()
                val bottom = b.bottom.toFloat()
                canvas.drawRect(left, top, right, bottom, selectionFillPaint)
                canvas.drawRect(left, top, right, bottom, selectionAntsBlackPaint)
                canvas.drawRect(left, top, right, bottom, selectionAntsWhitePaint)
            }

            val nowMs = SystemClock.uptimeMillis()
            if (nowMs - lastAntsTickMs >= 33L) {
                antsPhase = (antsPhase + 1) % 16
                lastAntsTickMs = nowMs
            }
            // The raster stays cached while the boundary animates at 30 fps.
            postInvalidateDelayed(33L)
        }

        // 7. Interactive Shape Drag Previews
        if (eng.isStrokeActive) {
            val sx = eng.strokeStartX
            val sy = eng.strokeStartY
            val cx = eng.strokeCurrentX
            val cy = eng.strokeCurrentY
            when (eng.currentTool) {
                ToolMode.LINE -> {
                    canvas.drawLine(sx, sy, cx, cy, shapePreviewPaint)
                }
                ToolMode.RECTANGLE, ToolMode.ERASE_RECTANGLE -> {
                    val rx = min(sx, cx)
                    val ry = min(sy, cy)
                    val rw = max(sx, cx)
                    val rh = max(sy, cy)
                    canvas.drawRect(rx, ry, rw, rh, shapePreviewPaint)
                }
                ToolMode.ELLIPSE, ToolMode.ERASE_ELLIPSE -> {
                    previewOval.set(min(sx, cx), min(sy, cy), max(sx, cx), max(sy, cy))
                    canvas.drawOval(previewOval, shapePreviewPaint)
                }
                ToolMode.SELECT_RECT -> {
                    val rx = min(sx, cx)
                    val ry = min(sy, cy)
                    val rw = max(sx, cx)
                    val rh = max(sy, cy)
                    setAntsPhase()
                    canvas.drawRect(rx, ry, rw, rh, selectionFillPaint)
                    canvas.drawRect(rx, ry, rw, rh, selectionAntsBlackPaint)
                    canvas.drawRect(rx, ry, rw, rh, selectionAntsWhitePaint)
                }
                ToolMode.SELECT_ELLIPSE -> {
                    val rx = min(sx, cx)
                    val ry = min(sy, cy)
                    val rw = max(sx, cx)
                    val rh = max(sy, cy)
                    val oval = previewOval.apply { set(rx, ry, rw, rh) }
                    setAntsPhase()
                    canvas.drawOval(oval, selectionFillPaint)
                    canvas.drawOval(oval, selectionAntsBlackPaint)
                    canvas.drawOval(oval, selectionAntsWhitePaint)
                }
                ToolMode.SELECT_LASSO -> {
                    if (eng.lassoPoints.size >= 2) {
                        val path = lassoPath(eng)
                        setAntsPhase()
                        canvas.drawPath(path, selectionFillPaint)
                        canvas.drawPath(path, selectionAntsBlackPaint)
                        canvas.drawPath(path, selectionAntsWhitePaint)
                    }
                }
                ToolMode.SELECT_BRUSH_MASK -> {
                    if (eng.lassoPoints.isNotEmpty()) {
                        val path = lassoPath(eng)
                        selectionBrushPreviewPaint.strokeWidth = eng.brushSize.coerceAtLeast(1f)
                        canvas.drawPath(path, selectionBrushPreviewPaint)
                        if (eng.lassoPoints.size == 1) {
                            val p = eng.lassoPoints.first()
                            canvas.drawCircle(p.first.toFloat(), p.second.toFloat(), eng.brushSize.coerceAtLeast(1f) / 2f, selectionBrushPreviewPaint)
                        }
                    }
                }
                ToolMode.LASSO_FILL -> {
                    if (eng.lassoPoints.size >= 2) {
                        val path = lassoPath(eng)

                        val c = eng.currentColor
                        lassoFillPreviewPaint.color = Color.argb(100, Color.red(c), Color.green(c), Color.blue(c))
                        canvas.drawPath(path, lassoFillPreviewPaint)

                        lassoStrokePreviewPaint.color = c
                        canvas.drawPath(path, lassoStrokePreviewPaint)
                    }
                }
                else -> {}
            }
        }

        // 8. Floating Transform Tool Overlay (M4 / R1)
        eng.transformState?.draw(canvas, scaleX)

        canvas.restore()

        // 4. Eyedropper Magnifying Loupe
        if (isEyedropperActive) {
            val loupeRadius = 55f
            val offsetY = -100f
            val lx = loupeScreenX
            val ly = loupeScreenY + offsetY

            loupeFillPaint.color = loupePickedColor

            canvas.drawCircle(lx, ly, loupeRadius + 3f, loupeShadowPaint)
            canvas.drawCircle(lx, ly, loupeRadius, loupeRingPaint)
            canvas.drawCircle(lx, ly, loupeRadius - 4f, loupeFillPaint)
        }

        // 5. Size Preview indicator
        if (previewBrushSize > 0f) {
            val cx = width / 2f
            val cy = height / 2f
            val r = (previewBrushSize) * 0.5f
            canvas.drawCircle(cx, cy, r, sizePreviewPaint)
        }

        // 6. Virtual Mouse Cursor (Trackpad mode)
        if (virtualMouseEnabled && virtualCursorX >= 0f && virtualCursorY >= 0f) {
            drawVirtualMouseCursor(canvas)
        }

        drawRulers(canvas, eng, overlayScale)

        PerfTrace.draw(System.nanoTime() - drawStartNs, renderNs, bitmapNs)
    }

    private fun drawVirtualMouseCursor(canvas: Canvas) {
        val dp = app.esenho.nativeengine.HandleMetrics.density
        val x = virtualCursorX
        val y = virtualCursorY
        if (virtualMousePressed) {
            canvas.drawCircle(x, y, 10f * dp, virtualCursorActivePaint)
        } else {
            canvas.drawCircle(x, y, 3.5f * dp, virtualCursorStrokePaint)
        }
        val path = cursorPath.apply {
            reset()
            moveTo(x, y)
            lineTo(x, y + 18f * dp)
            lineTo(x + 4.8f * dp, y + 13.5f * dp)
            lineTo(x + 9.5f * dp, y + 19.5f * dp)
            lineTo(x + 12f * dp, y + 18f * dp)
            lineTo(x + 7.5f * dp, y + 12f * dp)
            lineTo(x + 13f * dp, y + 11.5f * dp)
            close()
        }
        canvas.drawPath(path, virtualCursorFillPaint)
        canvas.drawPath(path, virtualCursorStrokePaint)
    }

    private fun finishTransform(x: Float, y: Float, metaState: Int) {
        engine?.transformState?.let { state ->
            if (!state.dstPts.contentEquals(transformDragOrigin)) moveTransform(state, x, y, metaState)
            state.endGesture()
        }
        activeTransformHandle = TransformState.Handle.NONE
        onStateChanged?.invoke()
        invalidate()
    }

    private fun moveTransform(state: TransformState, x: Float, y: Float, metaState: Int) {
        val eng = engine ?: return
        val (cx, cy) = mapToCanvas(x, y)
        val dx = cx - transformDragStartX
        val dy = cy - transformDragStartY
        val shift = (metaState and android.view.KeyEvent.META_SHIFT_ON) != 0
        val free = (metaState and (android.view.KeyEvent.META_CTRL_ON or android.view.KeyEvent.META_META_ON)) != 0
        when (activeTransformHandle) {
            TransformState.Handle.BODY -> {
                val snap = VectorTrajectorySnapSolver.snapBoundsDelta(transformDragBounds, dx, dy, eng, currentViewScale())
                editSnapLines = snap.lines
                // Measure from the original press so slow drags can leave a snap target.
                state.translate(
                    transformDragOrigin[0] + snap.x - state.dstPts[0],
                    transformDragOrigin[1] + snap.y - state.dstPts[1],
                )
            }
            TransformState.Handle.ROTATION -> {
                val angle = atan2(cy - initialCenter.y, cx - initialCenter.x)
                var delta = Math.toDegrees(angle.toDouble()).toFloat() - initialHandleAngle
                while (delta > 180f) delta -= 360f
                while (delta < -180f) delta += 360f
                val cfg = eng.trajectorySnapConfig
                if (shift || (cfg.snapEnabled && cfg.snapAngle)) {
                    delta = VectorTrajectorySnapSolver.snapAngle(delta, if (shift) 15f else cfg.snapAngleStepDeg)
                }
                state.rotateFromOrigin(delta, transformDragOrigin, initialCenter.x, initialCenter.y)
            }
            else -> {
                val handle = transformDragHandle ?: return
                val lock = state.lockAspect || shift
                val snap = if (!lock && (free || state.mode != TransformState.Mode.SKEW)) {
                    VectorTrajectorySnapSolver.snapPoint(handle.x + dx, handle.y + dy, eng, currentViewScale())
                } else null
                state.moveHandle(activeTransformHandle, snap?.let { it.x - handle.x } ?: dx,
                    snap?.let { it.y - handle.y } ?: dy, transformDragOrigin, lock, free)
                val actual = state.getHandlePoint(activeTransformHandle) ?: return
                editSnapLines = snap?.lines.orEmpty().filter {
                    val coordinate = if (it.axis == app.esenho.nativeengine.RulerTrajectoryAxis.VERTICAL) actual.x else actual.y
                    abs(coordinate - it.position) < 0.01f
                }
            }
        }
        invalidate()
    }

    private fun dispatchPointerAction(
        actionMasked: Int,
        x: Float,
        y: Float,
        toolType: Int,
        pressure: Float,
        tilt: Int,
        metaState: Int,
        eventTime: Long,
        sourceEvent: MotionEvent?,
    ): Boolean {
        when (actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                editSnapLines = emptyList()
                if (tryStartRulerDrag(x, y)) return true
                if (beginTrajectoryGesture(x, y)) return true

                val tState = engine?.transformState
                if (tState != null) {
                    transformMatrix.getValues(matrixValues)
                    val currentScale = hypot(matrixValues[Matrix.MSCALE_X], matrixValues[Matrix.MSKEW_Y])
                    val (cx, cy) = mapToCanvas(x, y)
                    val handleRadius = HandleMetrics.handleDp(HandleMetrics.TRANSFORM_HIT_DP, currentScale)
                    val cornerHandles = listOf(
                        TransformState.Handle.TOP_LEFT,
                        TransformState.Handle.TOP_RIGHT,
                        TransformState.Handle.BOTTOM_RIGHT,
                        TransformState.Handle.BOTTOM_LEFT,
                    ).mapNotNull { handle -> tState.getHandlePoint(handle, currentScale)?.let { handle to it } }
                    val baseHit = tState.hitTest(cx, cy, handleRadius, currentScale)
                    val hit = if (baseHit == TransformState.Handle.ROTATION) {
                        baseHit
                    } else {
                        transformHandlePicker.choose(cx, cy, handleRadius * 1.3f, cornerHandles) ?: baseHit
                    }
                    if (hit != app.esenho.nativeengine.TransformState.Handle.NONE) {
                        tState.beginGesture()
                        activeTransformHandle = hit
                        transformDragStartX = cx
                        transformDragStartY = cy
                        val c = tState.getCenter()
                        transformDragOrigin = tState.dstPts.copyOf()
                        transformDragHandle = tState.getHandlePoint(hit, currentScale)
                        val p = transformDragOrigin
                        transformDragBounds.set(
                            min(min(p[0], p[2]), min(p[4], p[6])), min(min(p[1], p[3]), min(p[5], p[7])),
                            max(max(p[0], p[2]), max(p[4], p[6])), max(max(p[1], p[3]), max(p[5], p[7])),
                        )
                        initialCenter.set(c.x, c.y)
                        initialHandleAngle = Math.toDegrees(atan2((cy - c.y).toDouble(), (cx - c.x).toDouble())).toFloat()
                        invalidate()
                        return true
                    }
                }

                if (engine?.currentTool == ToolMode.PAN) return true

                if (engine?.currentTool == ToolMode.EYEDROPPER) {
                    isEyedropperActive = true
                    loupeScreenX = x
                    loupeScreenY = y
                    val (cx, cy) = mapToCanvas(x, y)
                    val c = engine?.pickColorAt(cx, cy) ?: Color.BLACK
                    loupePickedColor = c
                    onColorPicked?.invoke(c)
                    invalidate()
                    return true
                }

                if (engine?.transformState != null) return true

                val vgCtrl = engine?.vectorTrajectoryController
                if (vgCtrl != null && vgCtrl.tool != app.esenho.nativeengine.VectorTrajectoryTool.NONE) {
                    val (cx, cy) = mapToCanvas(x, y)
                    vgCtrl.onDown(
                        cx, cy, pressure, currentViewScale(),
                        isDirectTouch = toolType == MotionEvent.TOOL_TYPE_FINGER && !virtualMouseEnabled,
                        eventTime = eventTime,
                        shiftPressed = (metaState and android.view.KeyEvent.META_SHIFT_ON) != 0,
                    )
                    scheduleTrajectoryLongPress(vgCtrl)
                    onStateChanged?.invoke()
                    invalidate()
                    return true
                }

                if (toolType == MotionEvent.TOOL_TYPE_ERASER && engine?.currentTool != ToolMode.ERASER) {
                    stylusEraserPreviousTool = engine?.currentTool
                    engine?.currentTool = ToolMode.ERASER
                }

                mapAndConstrain(x, y)
                val cx = strokePoint[0]
                val cy = strokePoint[1]
                if (toolType == MotionEvent.TOOL_TYPE_FINGER) {
                    pendingCanvasDown = PendingCanvasDown(cx, cy, pressure, tilt)
                } else {
                    engine?.onTouchDown(cx, cy, pressure, tilt, 0)
                }
                invalidate()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (draggingRulerTrajectory != null) {
                    updateRulerDrag(x, y)
                    return true
                }
                if (draggingTrajectoryIndex >= 0) {
                    val (cx, cy) = mapToCanvas(x, y)
                    val dx = cx - trajectoryDragStart.x
                    val dy = cy - trajectoryDragStart.y
                    val current = engine?.canvasTrajectories?.getOrNull(draggingTrajectoryIndex)
                    if (current != null) {
                        engine?.canvasTrajectories?.set(
                            draggingTrajectoryIndex,
                            CanvasTrajectory(
                                current.type,
                                trajectoryDragOriginal.map { path -> path.map { TrajectoryPoint(it.x + dx, it.y + dy) } },
                            ),
                        )
                    }
                    invalidate()
                    return true
                }
                if (creatingTrajectoryType != null) {
                    moveTrajectoryGesture(x, y)
                    return true
                }
                val tState = engine?.transformState
                if (tState != null && activeTransformHandle != app.esenho.nativeengine.TransformState.Handle.NONE) {
                    moveTransform(tState, x, y, metaState)
                    return true
                }
                if (isEyedropperActive) {
                    loupeScreenX = x
                    loupeScreenY = y
                    val (cx, cy) = mapToCanvas(x, y)
                    val c = engine?.pickColorAt(cx, cy) ?: Color.BLACK
                    loupePickedColor = c
                    onColorPicked?.invoke(c)
                    invalidate()
                    return true
                }
                if (engine?.currentTool == ToolMode.PAN) {
                    panTo(x, y)
                    return true
                }
                if (engine?.transformState != null) return true

                val vgCtrl = engine?.vectorTrajectoryController
                if (vgCtrl != null && vgCtrl.tool != app.esenho.nativeengine.VectorTrajectoryTool.NONE) {
                    moveVectorTrajectory(vgCtrl, x, y, metaState, eventTime, sourceEvent, pressure)
                    return true
                }

                pendingCanvasDown?.let { pending ->
                    pendingCanvasDown = null
                    engine?.onTouchDown(pending.x, pending.y, pending.pressure, pending.tilt, 0)
                }
                if (sourceEvent != null) processHistoricalStrokeSamples(sourceEvent)
                mapAndConstrain(x, y)
                val touchStartNs = System.nanoTime()
                engine?.onTouchMove(strokePoint[0], strokePoint[1], pressure, tilt, 0)
                PerfTrace.touch(System.nanoTime() - touchStartNs)
                val eng = engine
                if (eng == null || !strokeDirtyFrame(eng)) invalidate()
                return true
            }

            MotionEvent.ACTION_UP -> {
                if (draggingRulerTrajectory != null) {
                    finishRulerDrag(x, y)
                    return true
                }
                if (draggingTrajectoryIndex >= 0) {
                    draggingTrajectoryIndex = -1
                    trajectoryDragOriginal = emptyList()
                    onStateChanged?.invoke()
                    invalidate()
                    return true
                }
                if (creatingTrajectoryType != null) {
                    finishTrajectoryGesture(x, y)
                    return true
                }
                if (activeTransformHandle != app.esenho.nativeengine.TransformState.Handle.NONE) {
                    finishTransform(x, y, metaState)
                    return true
                }
                val vgCtrl = engine?.vectorTrajectoryController
                if (vgCtrl != null && vgCtrl.tool != app.esenho.nativeengine.VectorTrajectoryTool.NONE) {
                    cancelTrajectoryLongPress()
                    val (cx, cy) = mapToCanvas(x, y)
                    processTrajectoryHistory(vgCtrl, sourceEvent)
                    vgCtrl.onUp(cx, cy, pressure, eventTime)
                    onStateChanged?.invoke()
                    invalidate()
                    return true
                }
                if (isEyedropperActive) {
                    isEyedropperActive = false
                    if (engine?.currentTool == ToolMode.EYEDROPPER) {
                        engine?.currentTool = ToolMode.BRUSH
                    }
                    invalidate()
                    return true
                }
                if (engine?.currentTool == ToolMode.PAN) {
                    invalidate()
                    return true
                }
                if (engine?.transformState != null) return true

                mapAndConstrain(x, y)
                val cx = strokePoint[0]
                val cy = strokePoint[1]
                pendingCanvasDown?.let { pending ->
                    pendingCanvasDown = null
                    engine?.onTouchDown(pending.x, pending.y, pending.pressure, pending.tilt, 0)
                }
                if (sourceEvent != null) processHistoricalStrokeSamples(sourceEvent)
                engine?.onTouchUp(cx, cy, pressure)
                restoreStylusEraserTool()
                onStateChanged?.invoke()
                invalidate()
                return true
            }
        }
        return false
    }
}
