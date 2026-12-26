package app.esenho.desktop

import app.esenho.desktop.graphics.*
import app.esenho.nativeengine.*
import java.io.ByteArrayOutputStream

internal fun guideDailyActionsTest(engine: EsenhoEngine) {
    engine.createDocument(400, 300, Color.TRANSPARENT)
    engine.selectPreset(BrushPresetModel.fromJson(org.json.JSONObject().put("name", "Daily").put("id", "guide-daily")), false)
    engine.brushSize = 14f
    engine.currentColor = 0xff19568b.toInt()
    engine.guideSnapConfig.snapEnabled = false
    val style = checkNotNull(GuideAppearance.capture(engine))
    val ctrl = engine.vectorGuideController
    val settings = GuideStrokeSettings(stabilization = 0f, simplification = 0f, manualSpacing = true, spacing = 4f,
        dynamics = GuideDynamics(pressure = GuidePressure.SPEED))
    val samples = GuideSamples((0..40).map { i -> GuideSample(60f + i * 6f, 140f + if (i % 2 == 0) 0f else .3f,
        if (i == 20) 1f else .3f, i * 20L) })
    fun stroke(name: String) = VectorGuideObject(name = name, closed = false, nodes = samples.fit(settings),
        stroke = GuideStroke(samples, settings), appearance = style.copy(color = 0xffd65345.toInt()))
    val target = engine.addVectorGuide(stroke("Target"))
    val source = engine.addVectorGuide(VectorGuideObject.rectangle(200f, 90f, 100f, 60f).apply {
        appearance = style
        applyMode = VectorGuideApplyMode.BRUSH_FILL
        fillConfig = VectorGuideFillConfig(spacing = 17f, seed = 927, jitter = .4f)
    })
    val nodes = target.nodes.map { it.copy() }
    val pressure = target.stroke!!.toJson().toString()
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    check(engine.copyGuideAppearance(source.id) && EsenhoNativeBridge.nativePeekUndoToken() == token)
    engine.setGuideAppearance(source, style.copy(color = 0xff00aa00.toInt()))
    check(engine.pasteGuideAppearance(target.id))
    fun current() = engine.vectorGuides.first { it.id == target.id }
    check(current().nodes == nodes && current().stroke!!.toJson().toString() == pressure)
    check(current().appearance == style && current().applyMode == VectorGuideApplyMode.BRUSH_FILL && current().fillConfig == source.fillConfig)
    check(engine.undo() && current().appearance!!.color == 0xffd65345.toInt() && current().applyMode == VectorGuideApplyMode.STROKE)
    check(engine.redo() && current().appearance == style)
    val pastedToken = EsenhoNativeBridge.nativePeekUndoToken()
    check(!engine.pasteGuideAppearance(target.id) && EsenhoNativeBridge.nativePeekUndoToken() == pastedToken)
    check(engine.undo())

    // The last brush is independent of the current raster brush and target direction options.
    engine.selectVectorGuide(null)
    current().appearance = current().appearance!!.copy(reversed = true, scaleWidth = true)
    engine.currentColor = 0xffcc00cc.toInt()
    engine.brushSize = 63f
    val global = checkNotNull(GuideAppearance.capture(engine))
    val last = checkNotNull(engine.lastGuideBrush)
    check(engine.reapplyLastGuideBrush(target.id))
    check(current().appearance == last.copy(reversed = true, scaleWidth = true))
    check(GuideAppearance.capture(engine)!!.copy(seed = global.seed) == global && current().nodes == nodes)
    check(engine.undo())

    engine.selectVectorGuide(target.id)
    engine.toggleVectorGuideGeometryLocked(target.id)
    check(current().geometryLocked && engine.undo() && !current().geometryLocked && engine.redo())
    val lockedState = current().toJson().toString()
    val lockedToken = EsenhoNativeBridge.nativePeekUndoToken()
    ctrl.nodeAdditiveSelect = false
    ctrl.guideAdditiveSelect = false
    ctrl.showAuxiliaries = true
    ctrl.selectedNodeIndices.add(0)
    ctrl.selectedNodeIndex = 0
    ctrl.setSelectedNodeType(VectorGuideNodeType.LINEAR)
    check(!ctrl.deleteSelectedNode() && !ctrl.insertMidpointNode() && ctrl.beginAdjustment() == null)
    for (tool in listOf(VectorGuideTool.NODES, VectorGuideTool.TRANSFORM)) {
        ctrl.tool = tool
        ctrl.onDown(60f, 140f, 1f, 1f)
        ctrl.onUp(80f, 150f)
        check(current().toJson().toString() == lockedState && EsenhoNativeBridge.nativePeekUndoToken() == lockedToken)
    }
    engine.updateVectorGuide(target.id) { it.nodes.first().move(30f, 20f); it.closed = true }
    check(current().toJson().toString() == lockedState)
    ctrl.tool = VectorGuideTool.PEN
    ctrl.penGuideId = target.id
    ctrl.closePen()
    check(current().toJson().toString() == lockedState)
    ctrl.onDown(340f, 200f, 1f, 1f)
    check(ctrl.penGuideId != target.id)
    ctrl.onCancel()
    check(current().toJson().toString() == lockedState)
    ctrl.tool = VectorGuideTool.REFINE
    for (mode in listOf(GuideRefineMode.SMOOTH, GuideRefineMode.SIMPLIFY, GuideRefineMode.PUSH, GuideRefineMode.REDRAW, GuideRefineMode.CUT, GuideRefineMode.JOIN)) {
        engine.selectVectorGuide(target.id)
        ctrl.refineSettings = GuideRefineSettings(mode = mode, radius = 100f, strength = 1f, protectCorners = false)
        ctrl.onDown(100f, 140f, 1f, 1f)
        ctrl.onUp(200f, 160f)
        check(!ctrl.hasPendingRedraw && !ctrl.hasPendingTopology && current().toJson().toString() == lockedState)
    }
    ctrl.refineSettings = GuideRefineSettings(mode = GuideRefineMode.THICKEN, radius = 60f, strength = 1f)
    ctrl.onDown(180f, 140f, 1f, 1f)
    ctrl.onUp(180f, 140f)
    check(current().widthProfile != null && current().nodes == nodes && engine.undo())
    check(engine.pasteGuideAppearance(target.id) && current().geometryLocked && current().nodes == nodes)
    check(engine.undo())
    engine.selectVectorGuide(null)
    current().locked = true
    check(!engine.pasteGuideAppearance(target.id) && !engine.reapplyLastGuideBrush(target.id))
    check(engine.copyGuideAppearance(target.id)) // Copying is read-only, even for locked objects.
    current().locked = false

    val bytes = ByteArrayOutputStream().also { EsenhoProjectIO.save(engine, it) }.toByteArray()
    EsenhoProjectIO.load(engine, bytes.inputStream())
    check(current().geometryLocked && current().nodes == nodes)
    val old = current().toJson().apply { remove("geometryLocked") }
    check(!VectorGuideObject.fromJson(old).geometryLocked)
    val duplicate = checkNotNull(engine.duplicateVectorGuide(target.id))
    check(duplicate.geometryLocked)
    engine.removeVectorGuide(duplicate.id)

    // Cancelling an in-flight transform before locking must not freeze the intermediate geometry.
    engine.toggleVectorGuideGeometryLocked(target.id)
    engine.selectVectorGuide(target.id)
    ctrl.tool = VectorGuideTool.TRANSFORM
    ctrl.showAuxiliaries = true
    ctrl.onDown(120f, 140f, 1f, 1f)
    ctrl.onMove(145f, 160f, 1f)
    check(ctrl.guideTransformOffsetX(target.id) == 25f && ctrl.guideTransformOffsetY(target.id) == 20f)
    engine.toggleVectorGuideGeometryLocked(target.id)
    check(current().geometryLocked && current().nodes == nodes)
    check(engine.undo() && !current().geometryLocked && current().nodes == nodes)

    engine.selectVectorGuide(target.id)
    val edit = checkNotNull(ctrl.beginAdjustment())
    edit.update(edit.initial.copy(simplification = .85f))
    ctrl.finishAdjustment(true)
    check(ctrl.lastSimplification == .85f)
    val cancel = ctrl.beginAdjustment()!!
    cancel.update(cancel.initial.copy(simplification = .25f))
    ctrl.finishAdjustment(false)
    check(ctrl.lastSimplification == .85f)
    val other = engine.addVectorGuide(stroke("Other"))
    val otherCount = other.nodes.size
    check(ctrl.canRepeatSimplification && ctrl.repeatSimplification())
    check(other.nodes.size < otherCount && other.stroke!!.original!!.points == samples.points && other.appearance == style.copy(color = 0xffd65345.toInt()))
    check(other.stroke!!.settings.copy(simplification = 0f) == settings)
    check(engine.undo() && engine.vectorGuides.last().nodes.size == otherCount)
    engine.toggleVectorGuideGeometryLocked(other.id)
    check(!ctrl.canRepeatSimplification && !ctrl.repeatSimplification())

    // Clipboard survives a document switch, and never carries geometry or object identity.
    engine.createDocument(400, 300, Color.TRANSPARENT)
    val fresh = engine.addVectorGuide(VectorGuideObject(closed = false, nodes = mutableListOf(VectorGuideNode(50f, 50f), VectorGuideNode(150f, 50f))))
    check(engine.pasteGuideAppearance(fresh.id) && fresh.nodes.size == 2 && !fresh.geometryLocked)
    ctrl.showAuxiliaries = true
    guideBrushRestoreTest(engine)
    println("Desktop guide daily actions: appearance copy/paste, last brush, repeated simplification, geometry lock, history and project compatibility passed")
}
