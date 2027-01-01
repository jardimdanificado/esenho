package app.esenho.desktop

import app.esenho.desktop.graphics.*
import app.esenho.nativeengine.*
import java.io.ByteArrayOutputStream

internal fun strokeDailyActionsTest(engine: EsenhoEngine) {
    engine.createDocument(400, 300, Color.TRANSPARENT)
    engine.selectPreset(BrushPresetModel.fromJson(org.json.JSONObject().put("name", "Daily").put("id", "stroke-daily")), false)
    engine.brushSize = 14f
    engine.currentColor = 0xff19568b.toInt()
    engine.strokeSnapConfig.snapEnabled = false
    val style = checkNotNull(StrokeAppearance.capture(engine))
    val ctrl = engine.strokeController
    val settings = StrokeSourceSettings(stabilization = 0f, simplification = 0f, manualSpacing = true, spacing = 4f,
        dynamics = StrokeInputDynamics(pressure = StrokeInputPressure.SPEED))
    val samples = StrokeSamples((0..40).map { i -> StrokeSample(60f + i * 6f, 140f + if (i % 2 == 0) 0f else .3f,
        if (i == 20) 1f else .3f, i * 20L) })
    fun stroke(name: String) = EditableStroke(name = name, closed = false, nodes = samples.fit(settings),
        stroke = StrokeSource(samples, settings), appearance = style.copy(color = 0xffd65345.toInt()))
    val target = engine.addStroke(stroke("Target"))
    val source = engine.addStroke(EditableStroke.rectangle(200f, 90f, 100f, 60f).apply {
        appearance = style
        fillConfig = StrokeFillConfig(spacing = 17f, seed = 927, jitter = .4f)
    })
    val nodes = target.nodes.map { it.copy() }
    val pressure = target.stroke!!.toJson().toString()
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    check(engine.copyStrokeAppearance(source.id) && EsenhoNativeBridge.nativePeekUndoToken() == token)
    engine.setStrokeAppearance(source, style.copy(color = 0xff00aa00.toInt()))
    check(engine.pasteStrokeAppearance(target.id))
    fun current() = engine.editableStrokeObjects.first { it.id == target.id }
    check(current().nodes == nodes && current().stroke!!.toJson().toString() == pressure)
    check(current().appearance == style && current().applyMode == StrokeOperation.STROKE && current().fillConfig == source.fillConfig)
    check(engine.undo() && current().appearance!!.color == 0xffd65345.toInt() && current().applyMode == StrokeOperation.STROKE)
    check(engine.redo() && current().appearance == style)
    val pastedToken = EsenhoNativeBridge.nativePeekUndoToken()
    check(!engine.pasteStrokeAppearance(target.id) && EsenhoNativeBridge.nativePeekUndoToken() == pastedToken)
    check(engine.undo())

    // The last brush is independent of the current raster brush and target direction options.
    engine.selectStroke(null)
    current().appearance = current().appearance!!.copy(reversed = true, scaleWidth = true)
    engine.currentColor = 0xffcc00cc.toInt()
    engine.brushSize = 63f
    val global = checkNotNull(StrokeAppearance.capture(engine))
    val last = checkNotNull(engine.lastStrokeBrush)
    check(engine.reapplyLastStrokeBrush(target.id))
    check(current().appearance == last.copy(reversed = true, scaleWidth = true))
    check(StrokeAppearance.capture(engine)!!.copy(seed = global.seed) == global && current().nodes == nodes)
    check(engine.undo())

    engine.selectStroke(target.id)
    engine.toggleStrokeGeometryLocked(target.id)
    check(current().geometryLocked && engine.undo() && !current().geometryLocked && engine.redo())
    val lockedState = current().toJson().toString()
    val lockedToken = EsenhoNativeBridge.nativePeekUndoToken()
    ctrl.nodeAdditiveSelect = false
    ctrl.strokeAdditiveSelect = false
    ctrl.showAuxiliaries = true
    ctrl.selectedNodeIndices.add(0)
    ctrl.selectedNodeIndex = 0
    ctrl.setSelectedNodeType(StrokeNodeType.LINEAR)
    check(!ctrl.deleteSelectedNode() && !ctrl.insertMidpointNode() && ctrl.beginAdjustment() == null)
    for (tool in listOf(StrokeTool.NODES, StrokeTool.TRANSFORM)) {
        ctrl.tool = tool
        ctrl.onDown(60f, 140f, 1f, 1f)
        ctrl.onUp(80f, 150f)
        check(current().toJson().toString() == lockedState && EsenhoNativeBridge.nativePeekUndoToken() == lockedToken)
    }
    engine.updateStroke(target.id) { it.nodes.first().move(30f, 20f); it.closed = true }
    check(current().toJson().toString() == lockedState)
    ctrl.tool = StrokeTool.PEN
    ctrl.penStrokeId = target.id
    ctrl.closePen()
    check(current().toJson().toString() == lockedState)
    ctrl.onDown(340f, 200f, 1f, 1f)
    check(ctrl.penStrokeId != target.id)
    ctrl.onCancel()
    check(current().toJson().toString() == lockedState)
    ctrl.tool = StrokeTool.REFINE
    for (mode in listOf(StrokeRefineMode.SMOOTH, StrokeRefineMode.SIMPLIFY, StrokeRefineMode.PUSH, StrokeRefineMode.REDRAW, StrokeRefineMode.CUT, StrokeRefineMode.JOIN)) {
        engine.selectStroke(target.id)
        ctrl.refineSettings = StrokeRefineSettings(mode = mode, radius = 100f, strength = 1f, protectCorners = false)
        ctrl.onDown(100f, 140f, 1f, 1f)
        ctrl.onUp(200f, 160f)
        check(!ctrl.hasPendingRedraw && !ctrl.hasPendingTopology && current().toJson().toString() == lockedState)
    }
    ctrl.refineSettings = StrokeRefineSettings(mode = StrokeRefineMode.THICKEN, radius = 60f, strength = 1f)
    ctrl.onDown(180f, 140f, 1f, 1f)
    ctrl.onUp(180f, 140f)
    check(current().widthProfile != null && current().nodes == nodes && engine.undo())
    check(engine.pasteStrokeAppearance(target.id) && current().geometryLocked && current().nodes == nodes)
    check(engine.undo())
    engine.selectStroke(null)
    current().locked = true
    check(!engine.pasteStrokeAppearance(target.id) && !engine.reapplyLastStrokeBrush(target.id))
    check(engine.copyStrokeAppearance(target.id)) // Copying is read-only, even for locked objects.
    current().locked = false

    val bytes = ByteArrayOutputStream().also { EsenhoProjectIO.save(engine, it) }.toByteArray()
    EsenhoProjectIO.load(engine, bytes.inputStream())
    check(current().geometryLocked && current().nodes == nodes)
    val old = current().toJson().apply { remove("geometryLocked") }
    check(!EditableStroke.fromJson(old).geometryLocked)
    val duplicate = checkNotNull(engine.duplicateStroke(target.id))
    check(duplicate.geometryLocked)
    engine.removeStroke(duplicate.id)

    // Cancelling an in-flight transform before locking must not freeze the intermediate geometry.
    engine.toggleStrokeGeometryLocked(target.id)
    engine.selectStroke(target.id)
    ctrl.tool = StrokeTool.TRANSFORM
    ctrl.showAuxiliaries = true
    ctrl.onDown(120f, 140f, 1f, 1f)
    ctrl.onMove(145f, 160f, 1f)
    check(ctrl.strokeTransformOffsetX(target.id) == 25f && ctrl.strokeTransformOffsetY(target.id) == 20f)
    engine.toggleStrokeGeometryLocked(target.id)
    check(current().geometryLocked && current().nodes == nodes)
    check(engine.undo() && !current().geometryLocked && current().nodes == nodes)

    engine.selectStroke(target.id)
    val edit = checkNotNull(ctrl.beginAdjustment())
    edit.update(edit.initial.copy(simplification = .85f))
    ctrl.finishAdjustment(true)
    check(ctrl.lastSimplification == .85f)
    val cancel = ctrl.beginAdjustment()!!
    cancel.update(cancel.initial.copy(simplification = .25f))
    ctrl.finishAdjustment(false)
    check(ctrl.lastSimplification == .85f)
    val other = engine.addStroke(stroke("Other"))
    val otherCount = other.nodes.size
    check(ctrl.canRepeatSimplification && ctrl.repeatSimplification())
    check(other.nodes.size < otherCount && other.stroke!!.original!!.points == samples.points && other.appearance == style.copy(color = 0xffd65345.toInt()))
    check(other.stroke!!.settings.copy(simplification = 0f) == settings)
    check(engine.undo() && engine.editableStrokeObjects.last().nodes.size == otherCount)
    engine.toggleStrokeGeometryLocked(other.id)
    check(!ctrl.canRepeatSimplification && !ctrl.repeatSimplification())

    // Clipboard survives a document switch, and never carries geometry or object identity.
    engine.createDocument(400, 300, Color.TRANSPARENT)
    val fresh = engine.addStroke(EditableStroke(closed = false, nodes = mutableListOf(StrokeNode(50f, 50f), StrokeNode(150f, 50f))))
    check(engine.pasteStrokeAppearance(fresh.id) && fresh.nodes.size == 2 && !fresh.geometryLocked)
    // Brush-fill appearance needs an area that can actually produce recorded ink.
    val fillSource = engine.addStroke(EditableStroke.rectangle(100f, 100f, 80f, 60f).apply {
        appearance = style
        applyMode = StrokeOperation.BRUSH_FILL
        fillConfig = StrokeFillConfig(spacing = 17f, seed = 927, jitter = .4f)
    })
    val fillTarget = engine.addStroke(EditableStroke.rectangle(250f, 100f, 100f, 80f).apply {
        appearance = style.copy(color = 0xffd65345.toInt())
    })
    val fillNodes = fillTarget.nodes.map { it.copy() }
    fun filled() = engine.editableStrokeObjects.single { it.id == fillTarget.id }
    check(engine.copyStrokeAppearance(fillSource.id) && engine.pasteStrokeAppearance(fillTarget.id))
    check(filled().nodes == fillNodes && filled().appearance == style &&
        filled().applyMode == StrokeOperation.BRUSH_FILL && filled().fillConfig == fillSource.fillConfig)
    check(engine.undo() && filled().applyMode == StrokeOperation.STROKE && filled().appearance!!.color == 0xffd65345.toInt())
    check(engine.redo() && filled().applyMode == StrokeOperation.BRUSH_FILL && filled().nodes == fillNodes)
    ctrl.showAuxiliaries = true
    strokeBrushRestoreTest(engine)
    println("Desktop stroke daily actions: appearance copy/paste, last brush, repeated simplification, geometry lock, history and project compatibility passed")
}
