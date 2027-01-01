package app.esenho.desktop

import app.esenho.desktop.graphics.Color
import app.esenho.nativeengine.*
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.hypot

internal fun trajectoryStrokeTest(engine: EsenhoEngine) {
    engine.createDocument(240, 180, Color.TRANSPARENT)
    engine.trajectorySnapConfig.snapEnabled = false
    val ctrl = engine.vectorTrajectoryController
    ctrl.continueStroke = true
    ctrl.joinRadius = 18f
    ctrl.tool = VectorTrajectoryTool.DRAW
    val fresh = VectorTrajectoryController(engine).drawSettings
    check(fresh.stabilization == .40f && fresh.smoothing == .50f && fresh.simplification == .90f)
    check(TrajectoryStrokeSettings.fromJson(org.json.JSONObject()) == fresh)
    val previous = TrajectoryStrokeSettings(stabilization = .25f, smoothing = 0f, simplification = 0f)
    check(TrajectoryStrokeSettings.fromJson(previous.toJson()) == previous)

    val defaults = previous.copy(stabilization = 0f)
    ctrl.drawSettings = defaults
    fun current() = engine.vectorTrajectories.single()
    fun reopen() {
        val saved = ByteArrayOutputStream().also { EsenhoProjectIO.save(engine, it) }
        EsenhoProjectIO.load(engine, saved.toByteArray().inputStream())
    }
    ctrl.onDown(25f, 30f, .02f, 1f, eventTime = 1000L)
    ctrl.onMove(50f, 30f, .15f, eventTime = 1010L)
    ctrl.onMove(51f, 30f, 1f, eventTime = 1011L)
    ctrl.onMove(52f, 30f, .15f, eventTime = 1012L)
    ctrl.onMove(110f, 30f, .15f, eventTime = 1020L)
    ctrl.onUp(172f, 30f, .03f, 1030L)
    val original = current().nodes.map { it.copy() }
    val samples = current().stroke!!.original!!.points
    check(samples.map { it.ms } == listOf(0L, 10L, 11L, 12L, 20L, 30L))
    check(samples.first().pressure == .02f && samples.last() == TrajectorySample(172f, 30f, .03f, 30L))
    check(original.size > 2 && original.last().x == 172f)
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    val edit = checkNotNull(ctrl.beginAdjustment())
    val simple = defaults.copy(simplification = .85f)
    edit.update(simple)
    check(edit.preview.nodes.size == 2 && current().nodes == original && ctrl.displayTrajectory(current()) === edit.preview)
    val peak = edit.preview.sampleContours().single().maxBy { it.third }
    check(abs(peak.first - 51f) < .01f && peak.third == 1f) { "Pressure peak lost: $peak" }
    edit.update(defaults)
    check(edit.preview.nodes == original)
    edit.update(simple)
    ctrl.finishAdjustment(false)
    check(current().nodes == original && ctrl.displayTrajectory(current()) === current())
    check(EsenhoNativeBridge.nativePeekUndoToken() == token)
    ctrl.beginAdjustment()!!.apply { update(simple.copy(tension = .02f)); update(simple) }
    ctrl.finishAdjustment(true)
    check(current().nodes.size == 2 && ctrl.drawSettings == defaults)
    check(engine.undo() && current().nodes == original && engine.redo())
    reopen()
    check(current().stroke!!.original!!.points == samples && current().stroke!!.settings == simple)
    ctrl.beginAdjustment()!!.apply {
        check(canRestore && originalSettings == defaults)
        update(originalSettings, restore = true)
    }
    ctrl.finishAdjustment(true)
    check(current().nodes == original) { "Adjustments accumulated on reload" }
    engine.trajectorySnapConfig.snapEnabled = false
    ctrl.tool = VectorTrajectoryTool.NODES
    ctrl.onDown(50f, 30f, 1f, 1f)
    ctrl.onMove(50f, 90f, 1f)
    ctrl.onUp(50f, 90f)
    check(current().stroke!!.edited && current().nodes[1].y == 90f)
    ctrl.tool = VectorTrajectoryTool.DRAW
    val modified = ctrl.beginAdjustment()!!
    check(modified.canRestore)
    modified.update(modified.initial.copy(adaptive = true, tension = .1f))
    check(modified.preview.nodes.maxOf { it.y } > 85f)
    val after = modified.preview.nodes.map { it.copy() }
    ctrl.finishAdjustment(true, useAsDefault = true)
    check(ctrl.drawSettings == modified.settings && current().nodes == after)
    reopen()
    ctrl.beginAdjustment()!!.apply {
        check(canRestore)
        check(originalSettings == defaults && initial != defaults)
        update(originalSettings, restore = true)
        check(preview.nodes == original)
    }
    ctrl.finishAdjustment(true)
    check(current().nodes == original && engine.undo() && current().nodes == after)
    check(current().stroke!!.original!!.points == samples)
    val legacy = VectorTrajectoryObject.fromJson(current().toJson().also { it.remove("stroke") })
    val oldEdit = TrajectoryStrokeAdjustment(legacy)
    check(!oldEdit.canRestore)
    oldEdit.update(simple)
    check(oldEdit.preview.nodes.maxOf { it.y } > 85f)
    val corner = TrajectorySamples(listOf(TrajectorySample(0f, 0f, 1f, 0), TrajectorySample(10f, 0f, 1f, 1), TrajectorySample(10f, 8f, 1f, 2)))
    val protected = corner.fit(defaults.copy(smoothing = .8f, preserveCorners = true, simplification = 1f))
    check(protected.size == 3 && protected[1] == VectorTrajectoryNode(10f, 0f))
    check(corner.fit(defaults.copy(adaptive = true)).size == 3)
    check(corner.fit(defaults.copy(manualSpacing = true, spacing = 100f)).size == 2)
    val short = TrajectorySamples(listOf(TrajectorySample(10f, 10f, 1f, 0), TrajectorySample(11f, 11f, .4f, 2)))
    check(short.fit(defaults.copy(stabilization = .95f)).last().x == 11f)

    trajectoryAutoCloseTest()

    val count = engine.vectorTrajectories.size
    ctrl.onDown(20f, 140f, 1f, 1f)
    ctrl.onMove(50f, 150f, .8f)
    ctrl.onCancel()
    check(ctrl.draftTrajectory == null && engine.vectorTrajectories.size == count)
    engine.trajectorySnapConfig.snapEnabled = false
    ctrl.drawSettings = defaults
    ctrl.onDown(173f, 31f, .2f, 1f)
    ctrl.onUp(173f, 31f)
    check(current().nodes == after) { "Tap beside an endpoint added a segment" }
    ctrl.onDown(172f, 30f, .2f, 1f, eventTime = 2000L)
    ctrl.onMove(194f, 30f, .9f, eventTime = 2010L)
    ctrl.onUp(218f, 30f, .15f, 2020L)
    check(current().nodes.last().x == 218f && current().stroke!!.original!!.points.take(samples.size) == samples)
    val continued = current().stroke!!.original!!.points
    ctrl.tool = VectorTrajectoryTool.PEN
    ctrl.penTrajectoryId = current().id
    ctrl.onDown(218f, 120f, .3f, 1f)
    ctrl.onUp(218f, 120f)
    check(current().stroke!!.original!!.points == continued)
    check(current().sampleContours().first().any { it.first > 180f && it.second < 40f && it.third > .8f })
    ctrl.finishPen()
    current().locked = true
    check(ctrl.beginAdjustment() == null)

    // Closing indicator highlights the node that will close the shape.
    engine.trajectorySnapConfig.snapEnabled = false
    ctrl.tool = VectorTrajectoryTool.DRAW
    ctrl.continueStroke = false
    ctrl.drawSettings = defaults.copy(simplification = 1f)
    val trajectoriesBefore = engine.vectorTrajectories.size
    ctrl.onDown(30f, 30f, 1f, 1f, eventTime = 5000L)
    ctrl.onMove(80f, 30f, 1f, eventTime = 5010L)
    ctrl.onMove(80f, 80f, 1f, eventTime = 5020L)
    val firstDraft = ctrl.draftTrajectory!!.nodes.first()
    check(ctrl.closeCandidate == null)
    ctrl.onMove(49f, 49f, 1f, eventTime = 5030L)
    check(ctrl.closeCandidate === firstDraft) { "Auto-close target was not highlighted" }
    ctrl.onMove(50f, 50f, 1f, eventTime = 5040L)
    check(ctrl.closeCandidate == null) { "Auto-close highlight stayed outside the closing radius" }
    ctrl.onMove(35f, 35f, 1f, eventTime = 5050L)
    check(ctrl.closeCandidate === firstDraft)
    ctrl.onUp(35f, 35f, 1f, 5060L)
    check(ctrl.closeCandidate == null && engine.vectorTrajectories.size == trajectoriesBefore + 1)
    check(engine.vectorTrajectories.last().closed) { "Stroke near its start did not auto-close" }
    checkSimpleSeam(engine.vectorTrajectories.last().nodes)

    val target = VectorTrajectoryObject(
        name = "Close target",
        closed = false,
        nodes = mutableListOf(
            VectorTrajectoryNode(20f, 120f), VectorTrajectoryNode(60f, 120f),
            VectorTrajectoryNode(100f, 120f), VectorTrajectoryNode(140f, 120f),
        ),
    )
    engine.addVectorTrajectory(target)
    val otherTrajectoryCount = engine.vectorTrajectories.size
    ctrl.continueStroke = true
    ctrl.joinRadius = 18f
    ctrl.drawSettings = TrajectoryStrokeSettings(stabilization = 0f, closed = true)
    val end = target.nodes.last()
    ctrl.onDown(end.x, end.y, 1f, 1f, eventTime = 5100L)
    check(ctrl.candidate === end)
    check(ctrl.closeCandidate === target.nodes.first()) { "Closed continuation missed the closing node" }
    ctrl.onMove(end.x + 8f, end.y + 8f, 1f, eventTime = 5110L)
    check(ctrl.closeCandidate === target.nodes.first())
    ctrl.onCancel()
    check(ctrl.closeCandidate == null)
    val start = target.nodes.first()
    ctrl.onDown(start.x, start.y, 1f, 1f, eventTime = 5200L)
    check(ctrl.candidate === start)
    check(ctrl.closeCandidate === target.nodes.last()) { "Prepend continuation missed the closing node" }
    ctrl.onCancel()
    check(engine.vectorTrajectories.size == otherTrajectoryCount)
    trajectoryCloseDwellTest(engine, target)
    println("Trajectory brush: original input, pressure, simplification, dwell, preview, node edits, restoration and reload passed")
}

private fun trajectoryCloseDwellTest(engine: EsenhoEngine, target: VectorTrajectoryObject) {
    val ctrl = engine.vectorTrajectoryController
    ctrl.continueStroke = false
    ctrl.drawSettings = TrajectoryStrokeSettings(stabilization = .5f, simplification = 1f)
    fun drawLoop(time: Long) {
        ctrl.onDown(30f, 30f, 1f, 2f, eventTime = time)
        ctrl.onMove(180f, 30f, 1f, eventTime = time + 10)
        check(ctrl.updateCloseDwell(time + 10) == null)
        ctrl.onMove(180f, 150f, 1f, eventTime = time + 20)
        ctrl.onMove(30f, 46f, 1f, eventTime = time + 30)
    }

    // At 2x zoom the base radius is 14 and the pointer is 16 units from the start.
    drawLoop(6000L)
    val first = ctrl.draftTrajectory!!.nodes.first()
    check(ctrl.closeTarget === first && ctrl.closeCandidate == null)
    check(ctrl.updateCloseDwell(6230L) == 50L && ctrl.closeRadius == 14f)
    check(ctrl.updateCloseDwell(6905L) == 0L && ctrl.closeRadius == 21f)
    check(ctrl.closeCandidate === first)
    ctrl.onMove(31f, 46f, 1f, eventTime = 7000L) // 2 dp jitter
    check(ctrl.closeRadius > 21f)
    check(ctrl.updateCloseDwell(7530L) == null && ctrl.closeRadius == 28f)
    ctrl.onMove(32f, 46f, 1f, eventTime = 7600L) // 4 dp from the original anchor
    check(ctrl.closeRadius == 14f && ctrl.closeCandidate == null)
    ctrl.onUp(32f, 46f, 1f, 8475L) // No intervening frame or MOVE.
    check(engine.vectorTrajectories.last().closed)
    check(ctrl.closeTarget == null && ctrl.closeRadius == 0f && ctrl.updateCloseDwell(8500L) == null)

    drawLoop(9000L)
    ctrl.updateCloseDwell(10530L)
    check(ctrl.closeCandidate != null)
    ctrl.onUp(35f, 46f, 1f, 10540L)
    check(!engine.vectorTrajectories.last().closed) { "Motion on release did not reset dwell" }

    ctrl.drawSettings = TrajectoryStrokeSettings(simplification = 0f)
    drawLoop(11000L)
    check(ctrl.updateCloseDwell(13000L) == null && ctrl.closeRadius == 28f && ctrl.closeCandidate != null) {
        "Zero simplification did not keep auto-close enabled"
    }
    ctrl.onUp(30f, 46f, 1f, 13000L)
    check(engine.vectorTrajectories.last().closed) { "Zero simplification did not auto-close the stroke" }

    ctrl.continueStroke = true
    ctrl.drawSettings = TrajectoryStrokeSettings(stabilization = 0f, simplification = 1f)
    val start = target.nodes.first()
    val end = target.nodes.last()
    ctrl.onDown(end.x, end.y, 1f, 1f, eventTime = 14000L)
    ctrl.onMove(start.x, start.y - 36f, 1f, eventTime = 14010L)
    check(ctrl.closeTarget === start && ctrl.closeCandidate == null)
    ctrl.updateCloseDwell(14885L)
    check(ctrl.closeCandidate === start)
    ctrl.onCancel()
    check(ctrl.updateCloseDwell(14900L) == null && ctrl.closeTarget == null)

    ctrl.onDown(start.x, start.y, 1f, 1f, eventTime = 15000L)
    ctrl.onMove(end.x, end.y - 36f, 1f, eventTime = 15010L)
    check(ctrl.closeTarget === end && ctrl.closeCandidate == null)
    ctrl.updateCloseDwell(15885L)
    check(ctrl.closeCandidate === end)
    ctrl.onUp(end.x, end.y - 36f, 1f, 15885L)
    check(target.closed)
    checkSimpleSeam(target.nodes)
    check(target.nodes.first().x == end.x && target.nodes.first().y == end.y - 36f) {
        "Dwell closure discarded the release point"
    }
}

private fun checkSimpleSeam(nodes: List<VectorTrajectoryNode>) {
    check(nodes.size >= 3)
    val first = nodes.first()
    val last = nodes.last()
    check(first.inX == first.x && first.inY == first.y && last.outX == last.x && last.outY == last.y) {
        "Auto-close invented a curved closing edge"
    }
    for (i in listOf(0, nodes.lastIndex - 1, nodes.lastIndex)) {
        val a = nodes[i]
        val b = nodes[(i + 1) % nodes.size]
        val length = hypot(a.x - b.x, a.y - b.y)
        check(length >= 8f) { "Clustered seam nodes at $i, spacing $length" }
        val cap = .35f * length + .001f
        check(hypot(a.outX - a.x, a.outY - a.y) <= cap && hypot(b.inX - b.x, b.inY - b.y) <= cap) {
            "Unbounded handles on seam segment $i"
        }
    }
}

private fun trajectoryAutoCloseTest() {
    val defaults = TrajectoryStrokeSettings(stabilization = 0f, smoothing = 0f, simplification = 0f)
    // A 24-unit gap closes at half zoom and stays open at double zoom.
    val loop = TrajectorySamples(listOf(TrajectorySample(0f, 0f, 1f, 0), TrajectorySample(100f, 0f, 1f, 1),
        TrajectorySample(100f, 100f, 1f, 2), TrajectorySample(0f, 24f, 1f, 3)))
    val snap = defaults.copy(simplification = 1f)
    val open = loop.fit(snap)
    for (amount in listOf(0f, .02f, .5f, 1f)) {
        val settings = defaults.copy(simplification = amount)
        check(settings.autoCloseDistance() == 28f)
        check(settings.autoCloseDistance(.5f) == 56f && settings.autoCloseDistance(2f) == 14f)
        check(settings.shouldAutoClose(open.first(), open.first(), open.size, .5f))
        check(settings.shouldAutoClose(open.first(), open.last(), open.size, .5f))
        check(!settings.shouldAutoClose(open.first(), open.last(), open.size, 2f))
        checkSimpleSeam(checkNotNull(settings.autoClose(loop.fit(settings), 1f)))
    }
    check(!defaults.shouldAutoClose(open.first(), open.first(), 2))
    check(!defaults.copy(closed = true).shouldAutoClose(open.first(), open.first(), open.size))
    // Explicit ring fitting keeps its existing merge tolerance.
    check(loop.fit(snap.copy(closed = true), .5f).size == 3)
    check(loop.fit(snap.copy(closed = true), 2f).size == 4)

    val sharp = snap.copy(tension = .35f, correctEnds = false, adaptive = true)
    for (offset in listOf(0, 12)) {
        // Cross the start itself or the first edge between two samples.
        val points = listOf(0 to 0, 170 to 0, 170 to 140, offset to 140, offset to 42,
            offset to -24, (offset + 8) to -16)
        val overshoot = TrajectorySamples(points.mapIndexed { i, (x, y) ->
            TrajectorySample(x.toFloat(), y.toFloat(), 1f, i.toLong())
        })
        val trimmed = checkNotNull(sharp.autoClose(overshoot.fit(sharp), 1f))
        checkSimpleSeam(trimmed)
        check(trimmed.none { it.y < 0f }) { "Sparse overshoot crossed the seam" }
    }

    // A continued trajectory can already have a close pair and oversized handles.
    val clustered = mutableListOf(
        VectorTrajectoryNode(0f, 0f, outY = 400f), VectorTrajectoryNode(3f, 3f),
        VectorTrajectoryNode(160f, 0f, inX = -500f), VectorTrajectoryNode(160f, 130f),
        VectorTrajectoryNode(0f, 130f, outY = -400f), VectorTrajectoryNode(0f, 16f, inY = 400f),
        VectorTrajectoryNode(2f, 12f), VectorTrajectoryNode(0f, 0f),
    )
    for (prepend in listOf(false, true)) {
        if (prepend) reverseTrajectoryNodes(clustered)
        val original = clustered.map { it.copy() }
        val cleaned = checkNotNull(defaults.autoClose(clustered, 1f, existingCount = 4, prepend = prepend))
        check(clustered == original) { "Cleanup mutated the live trajectory" }
        checkSimpleSeam(cleaned)
        if (prepend) reverseTrajectoryNodes(cleaned)
        check(cleaned.first().x == 0f && cleaned.first().y == 0f && cleaned.size == 5)
    }
}
