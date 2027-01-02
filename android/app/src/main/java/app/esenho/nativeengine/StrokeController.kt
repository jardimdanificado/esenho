package app.esenho.nativeengine

import android.graphics.RectF
import kotlin.math.*

/**
 * Interactive controller for brush marks on the canvas:
 * Pen (Bézier), Node/Handle editing, Freehand drawing, Shapes, and Transform (Move/Scale/Rotate).
 */
class StrokeController(private val engine: EsenhoEngine) {
    var tool: StrokeTool = StrokeTool.NONE
        set(value) {
            if (field != value) {
                candidate = null
                pendingSegmentDrag = null
                segmentDrag = null
                if (field == StrokeTool.DRAW) clearStroke()
                clearNodeInsertion()
                clearPendingStrokeSelection()
                if (value != StrokeTool.TRANSFORM && value != StrokeTool.NODES) {
                    touchMultiSelectSession = false
                }
                if (field == StrokeTool.REFINE) {
                    refinement = null
                    redraw = null
                    topology = null
                    refineCursor = null
                    isDragging = false
                }
            }
            field = value
        }
    private var penFromStart = false
    var penStrokeId: String? = null
        set(value) {
            if (field != value) penFromStart = false
            field = value
        }
    var selectedNodeIndex: Int = -1
    val selectedNodeIndices = linkedSetOf<Int>()
    var nodeAdditiveSelect: Boolean = false
    var marqueeRect: RectF? = null
        private set
    var marqueeSelectsStrokes: Boolean = false
        private set
    private var isMarqueeSelecting = false
    private var gestureShift = false
    private var touchMultiSelectSession = false
    private var pendingSelectStrokeId: String? = null
    private var pendingLongPressStrokeId: String? = null
    private var pendingMultiTapToggleId: String? = null
    val hasPendingLongPressStroke: Boolean
        get() = pendingLongPressStrokeId != null && isDragging && !nodeDragStarted
    private var pendingAdditiveToggleNode: Int = -1
    private var pendingNodeTypeCycle: Int = -1
    private data class NodeSegmentHit(
        val stroke: EditableStroke,
        val contourIndex: Int,
        val nodes: MutableList<StrokeNode>,
        val closed: Boolean,
        val count: Int,
        val index: Int,
        val t: Float,
        val a: StrokeNode,
        val b: StrokeNode,
        val point: Pair<Float, Float>,
    ) {
        fun unchanged(): Boolean {
            val contour = stroke.contours().getOrNull(contourIndex) ?: return false
            return contour.nodes === nodes && contour.closed == closed && nodes.size == count &&
                nodes.getOrNull(index) == a && nodes.getOrNull((index + 1) % count) == b
        }
    }
    private data class NodeSegmentTap(val hit: NodeSegmentHit, val x: Float, val y: Float,
        val time: Long, val directTouch: Boolean)
    private class SegmentDrag(
        val stroke: EditableStroke,
        val nodes: MutableList<StrokeNode>,
        val closed: Boolean,
        val count: Int,
        val index: Int,
        val nextIndex: Int,
        val t: Float,
        val grabX: Float,
        val grabY: Float,
        val baseA: StrokeNode,
        val baseB: StrokeNode,
        val a: StrokeNode,
        val b: StrokeNode,
    )
    private var lastNodeSegmentTap: NodeSegmentTap? = null
    private var pendingNodeInsertion: NodeSegmentHit? = null
    private var pendingSegmentDrag: NodeSegmentHit? = null
    private var segmentDrag: SegmentDrag? = null
    private var nodeTapDownTime = 0L
    private var nodeTapDirectTouch = false
    private var nodeTapMoved = false
    var nodeInsertionPreview: Pair<Float, Float>? = null
        private set
    private var activeHandle: Int = -1 // 0=anchor, 1=in, 2=out
    private var transformHandle: Int = -1 // 0=move, 1=TL, 2=TR, 3=BR, 4=BL, 5=rotate
    private val transformCornerPicker = OverlappingHandlePicker<Int>()
    private var transformBounds: RectF? = null
    private var transformPivotX: Float = 0f
    private var transformPivotY: Float = 0f
    private var transformStartAngle: Float = 0f
    private var startX: Float = 0f
    private var startY: Float = 0f
    private var lastX: Float = 0f
    private var lastY: Float = 0f
    private var isDragging = false
    private var nodeDragStarted = false
    private var compoundDragNodes: List<StrokeNode>? = null
    val isDraggingPenHandle: Boolean
        get() = tool == StrokeTool.PEN && isDragging && nodeDragStarted
    private var nodeDragSlop = 4f
    private var gestureHitRadius = 18f
    private var prevPenStrokeId: String? = null
    private var gestureBefore: StrokeSnapshot? = null
    private var gestureMutated = false

    private val samples = mutableListOf<StrokeSample>()
    private var downTime = 0L
    var draftStroke: EditableStroke? = null
        private set
    var activeSnapLines: List<SnapStrokeLine> = emptyList()
        private set
    private var lastViewScale: Float = 1f
    private var appliedDx: Float = 0f
    private var appliedDy: Float = 0f
    private var anchorStartX: Float = 0f
    private var anchorStartY: Float = 0f
    private var transformOrigBounds: RectF? = null
    private var transformTargets: List<Pair<EditableStroke, List<StrokeNode>>> = emptyList()
    private val activeTransforms = ArrayList<Pair<EditableStroke, List<StrokeNode>>>()
    private var transformExcludeIds: Set<String> = emptySet()
    private var transformStyles: Map<String, StrokeAppearance> = emptyMap()
    private var transformAccumAngleRad: Float = 0f
    private var transformAppliedAngleRad: Float = 0f

    // Freehand brush settings
    var strokeAdditiveSelect: Boolean = false
    var applyReversed: Boolean = false
    var applyScaleWidth: Boolean = false
    var drawSettings = StrokeSourceSettings()
    private var gestureSettings = drawSettings
    var showAuxiliaries: Boolean = true
    var hideWhileDrawing = false
    private val preferences = engine.context.getSharedPreferences("esenho_stroke_brush", android.content.Context.MODE_PRIVATE)
    // Read the old preference namespace as a fallback until the user changes a default.
    private val legacyPreferences = LegacyStrokeMigration.brushPreferences(engine.context)
    var continueStroke = preferences.getBoolean("continue", legacyPreferences.getBoolean("continue", false))
        set(value) {
            field = value
            candidate = null
            preferences.edit().putBoolean("continue", value).apply()
        }
    var joinRadius = preferences.getFloat("joinRadius", legacyPreferences.getFloat("joinRadius", HandleMetrics.NODE_HIT_DP)).coerceIn(2f, 48f)
        set(value) {
            field = value.coerceIn(2f, 48f)
            candidate = null
            preferences.edit().putFloat("joinRadius", field).apply()
        }
    private val savedBehaviorPresets by lazy { engine.storageManager.loadStrokeBehaviorPresets().toMutableList() }
    val behaviorPresets: List<StrokeBehaviorPreset> get() = StrokeBehaviorPreset.builtIns + savedBehaviorPresets
    var activeBehaviorPresetId: String? = null
        private set

    fun saveBehaviorPreset(name: String, replaceId: String? = null): StrokeBehaviorPreset? {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || trimmed.length > 60 ||
            behaviorPresets.any { it.id != replaceId && it.name.equals(trimmed, ignoreCase = true) } ||
            (replaceId != null && savedBehaviorPresets.none { it.id == replaceId })) return null
        val preset = StrokeBehaviorPreset(replaceId ?: java.util.UUID.randomUUID().toString(), trimmed,
            drawSettings, continueStroke, joinRadius)
        val next = if (replaceId == null) savedBehaviorPresets + preset
            else savedBehaviorPresets.map { if (it.id == replaceId) preset else it }
        if (!engine.storageManager.saveStrokeBehaviorPresets(next)) return null
        savedBehaviorPresets.clear()
        savedBehaviorPresets.addAll(next)
        activeBehaviorPresetId = preset.id
        return preset
    }

    fun removeBehaviorPreset(id: String): Boolean {
        if (savedBehaviorPresets.none { it.id == id }) return false
        val next = savedBehaviorPresets.filterNot { it.id == id }
        if (!engine.storageManager.saveStrokeBehaviorPresets(next)) return false
        savedBehaviorPresets.clear()
        savedBehaviorPresets.addAll(next)
        if (activeBehaviorPresetId == id) activeBehaviorPresetId = null
        return true
    }

    fun applyBehaviorPreset(id: String): Boolean {
        val preset = behaviorPresets.firstOrNull { it.id == id } ?: return false
        onCancel()
        finishAdjustment(false)
        drawSettings = preset.settings
        continueStroke = preset.continueStroke
        joinRadius = preset.joinRadius
        activeBehaviorPresetId = id
        engine.notifyStrokeOverlayChanged()
        return true
    }

    var candidate: StrokeNode? = null
        private set
    internal var closeTarget: StrokeNode? = null
        private set
    internal var closeRadius = 0f
        private set
    val closeCandidate: StrokeNode?
        get() = closeTarget?.takeIf { target ->
            // The open fit uses the snapped, unstabilized final sample on release.
            val tip = samples.last()
            gestureSettings.closed || (closeRadius > 0f &&
                hypot((tip.snapX ?: tip.x) - target.x, (tip.snapY ?: tip.y) - target.y) <= closeRadius)
        }

    private var dwellAnchor: StrokeSample? = null
    private var stabilized: StrokeNode? = null
    private var continuingStrokeId: String? = null
    private var continuingFromStart: Boolean = false

    var refineSettings = StrokeRefineSettings()
        set(value) {
            if (field.mode != value.mode) { redraw = null; refinement = null; topology = null }
            field = value
        }
    private var refinement: StrokeRefinement? = null
    private var redraw: StrokeRedraw? = null
    private var topology: StrokeTopologyEdit? = null
    private var refinePressure = 1f
    var refineCursor: Pair<Float, Float>? = null
        private set
    val usesBrushPointer get() = tool == StrokeTool.DRAW || tool == StrokeTool.REFINE

    private fun topologyTargets(mode: StrokeRefineMode): List<EditableStroke>? = engine.selectedEditableStrokes().takeIf { targets ->
        targets.size in (if (mode == StrokeRefineMode.CUT) 1..1 else 1..2) && targets.all {
            it.geometryEditable && engine.isStrokeVisible(it) && it.nodes.size >= 2 && it.subPaths.isEmpty() &&
                it.applyMode == StrokeOperation.STROKE && (mode == StrokeRefineMode.CUT || !it.closed)
        }
    }

    private fun refinableStroke(mode: StrokeRefineMode = refineSettings.mode): EditableStroke? {
        if (mode.editsTopology) return topologyTargets(mode)?.firstOrNull()
        return engine.selectedEditableStrokes().singleOrNull()?.takeIf {
        !it.locked && (!it.geometryLocked || mode.editsWidth) && engine.isStrokeVisible(it) && it.nodes.size >= (if (mode.editsWidth || mode == StrokeRefineMode.PUSH || mode == StrokeRefineMode.REDRAW) 2 else 3) &&
            it.subPaths.isEmpty() && (!(mode.editsWidth || mode == StrokeRefineMode.REDRAW) || it.applyMode == StrokeOperation.STROKE) &&
            (mode != StrokeRefineMode.REDRAW || !it.closed)
        }
    }

    private fun topologySession(): StrokeTopologyEdit? {
        val edit = topology ?: return null
        val selected = topologyTargets(edit.mode)
        if (selected == null || selected.size != edit.strokes.size || edit.strokes.any { g -> selected.none { it === g } } || !edit.unchanged()) {
            topology = null
            return null
        }
        return edit
    }

    val hasPendingTopology get() = topologySession()?.let { it.update(); it.ready } == true
    val topologyAppearanceSources get() = topologySession()?.let { it.update(); it.sources } ?: emptyList()
    val topologyAppearanceIndex get() = topologySession()?.appearanceIndex ?: 0
    fun chooseTopologyAppearance(index: Int) {
        topologySession()?.let { it.appearanceIndex = index; it.update(); engine.notifyEditableStrokesChanged() }
    }
    fun finishTopology(confirm: Boolean) {
        val edit = topologySession()
        topology = null
        if (confirm && edit?.ready == true) engine.replaceStrokeParts(edit.sources, edit.outputs!!)
        engine.notifyEditableStrokesChanged()
    }

    fun displayStrokes(stroke: EditableStroke): List<EditableStroke> =
        topologySession()?.also { it.update() }?.displayParts(stroke) ?: listOf(displayStroke(stroke))

    // null means one ordinary stroke. An empty list means the edit hides it.
    private fun StrokeTopologyEdit.displayParts(stroke: EditableStroke): List<EditableStroke>? {
        val parts = outputs ?: return null
        if (strokes.none { it === stroke }) return null
        return if (sources.first() === stroke) parts else emptyList()
    }

    // Session validation compares the original nodes. Do it once for the
    // wireframe pass, and avoid allocating a singleton list for every stroke.
    internal inline fun forEachDisplayStroke(draw: (EditableStroke, EditableStroke) -> Unit) {
        val edit = topologySession()?.also { it.update() }
        val replacement = redrawSession()?.also { it.update() }
        for (i in engine.editableStrokeObjects.indices) {
            val stored = engine.editableStrokeObjects[i]
            val parts = edit?.displayParts(stored)
            if (parts == null) draw(stored, displayStroke(stored, replacement))
            else for (j in parts.indices) draw(stored, parts[j])
        }
    }

    private fun redrawSession(): StrokeRedraw? {
        val edit = redraw ?: return null
        if (edit.stroke !== refinableStroke(StrokeRefineMode.REDRAW) || !edit.unchanged) {
            redraw = null
            return null
        }
        return edit
    }

    val hasPendingRedraw get() = redrawSession()?.let { it.update(); it.ready } == true
    fun redrawOriginal() = topologySession()?.let { it.update(); it.removed } ?: redrawSession()?.let { it.update(); it.removed }
    fun redrawSketch() = topologySession()?.let { it.update(); it.connection } ?: redrawSession()?.let { it.update(); it.sketch }

    fun finishRedraw(confirm: Boolean) {
        val edit = redrawSession()
        redraw = null
        if (confirm && edit?.ready == true) commitRefinement(edit.stroke, edit.preview, false)
        engine.notifyEditableStrokesChanged()
    }

    internal fun cancelPendingEdit(): Boolean {
        clearNodeInsertion()
        if (redraw == null && topology == null) return false
        redraw = null
        topology = null
        refineCursor = null
        isDragging = false
        engine.notifyEditableStrokesChanged()
        return true
    }

    private fun finishRefinement(x: Float, y: Float, pressure: Float) {
        refineCursor = null
        if (topology != null) {
            val edit = topologySession() ?: return
            edit.paint(x, y); edit.update(); edit.released = true
            if (!edit.ready) topology = null
            engine.notifyEditableStrokesChanged()
            return
        }
        if (redraw != null) {
            val edit = redrawSession() ?: return
            edit.paint(x, y)
            edit.update()
            edit.released = true
            refineCursor = null
            if (!edit.ready) redraw = null
            engine.notifyEditableStrokesChanged()
            return
        }
        val edit = refinement
        refinement = null
        refineCursor = null
        val stroke = edit?.stroke ?: return
        if (stroke !== refinableStroke(edit.mode)) return
        edit.paint(lastX, lastY, x, y, refinePressure, pressure)
        val preview = edit.preview()
        if (preview === stroke) return
        commitRefinement(stroke, preview, edit.mode.editsWidth)
    }

    private fun commitRefinement(stroke: EditableStroke, preview: EditableStroke, editsWidth: Boolean) {
        val before = engine.beginStrokeUndoSnapshot()
        if (!editsWidth) {
            stroke.nodes.clear()
            stroke.nodes.addAll(preview.nodes)
            selectedNodeIndices.clear()
            selectedNodeIndex = -1
        }
        stroke.stroke = preview.stroke
        stroke.widthProfile = preview.widthProfile
        stroke.invalidateGeometry(edited = false)
        engine.recordStrokeEdit(before)
        engine.notifyEditableStrokesChanged()
    }

    private fun drawEndpoint(x: Float, y: Float, scale: Float) =
        if (continueStroke) findOpenEndpoint(x, y, HandleMetrics.dp(joinRadius, scale)) else null

    fun hover(x: Float, y: Float, scale: Float, exit: Boolean): Boolean {
        if (isDragging) return false
        if (tool == StrokeTool.REFINE) {
            val next = if (!exit && !hasPendingRedraw && !hasPendingTopology && refinableStroke() != null) x to y else null
            if (refineCursor == next) return false
            refineCursor = next
            return true
        }
        val next = if (exit || tool != StrokeTool.DRAW) null else drawEndpoint(x, y, scale)?.let { (g, start) ->
            if (start) g.nodes.first() else g.nodes.last()
        }
        if (candidate === next) return false
        candidate = next
        return true
    }

    var adjustment: StrokeSourceAdjustment? = null
        private set
    var lastSimplification: Float? = null
        private set
    val canRepeatSimplification get() = lastSimplification != null && engine.selectedEditableStrokes().size == 1 && adjustableStroke() != null

    fun repeatSimplification(): Boolean {
        if (!canRepeatSimplification) return false
        onCancel()
        finishAdjustment(false)
        val edit = beginAdjustment() ?: return false
        edit.update(edit.initial.copy(simplification = lastSimplification!!))
        val changed = edit.preview !== edit.stroke
        finishAdjustment(true)
        return changed
    }

    fun adjustableStroke(): EditableStroke? {
        val selected = activeStroke()
        val stroke = selected ?: engine.editableStrokeObjects.lastOrNull { it.stroke != null }
        return stroke?.takeIf {
            it.geometryEditable && engine.isStrokeVisible(it) && it.nodes.size >= 2 && it.subPaths.isEmpty()
        }
    }

    fun beginAdjustment(): StrokeSourceAdjustment? {
        val stroke = adjustableStroke() ?: return null
        return StrokeSourceAdjustment(stroke, lastViewScale).also { adjustment = it }
    }

    fun displayStroke(stroke: EditableStroke) = displayStroke(stroke, redrawSession()?.also { it.update() })

    private fun displayStroke(stroke: EditableStroke, replacement: StrokeRedraw?) =
        replacement?.takeIf { it.stroke === stroke }?.preview
        ?: refinement?.takeIf { it.stroke === stroke }?.preview()
        ?: adjustment?.takeIf { it.stroke === stroke }?.preview ?: stroke

    fun finishAdjustment(confirm: Boolean, useAsDefault: Boolean = false) {
        val edit = adjustment ?: return
        adjustment = null
        val stroke = edit.stroke
        if (confirm && stroke === adjustableStroke()) {
            if (useAsDefault) drawSettings = edit.settings
            if (stroke !== edit.preview) {
                if (edit.settings.simplification > 0f && edit.settings.simplification != edit.initial.simplification)
                    lastSimplification = edit.settings.simplification
                val before = engine.beginStrokeUndoSnapshot()
                stroke.nodes.clear()
                stroke.nodes.addAll(edit.preview.nodes)
                stroke.closed = edit.preview.closed
                stroke.stroke = edit.preview.stroke
                stroke.invalidateGeometry(edited = false)
                selectedNodeIndices.clear()
                selectedNodeIndex = -1
                engine.recordStrokeEdit(before)
            }
        }
        engine.notifyEditableStrokesChanged()
    }

    private fun findOpenEndpoint(x: Float, y: Float, hitR: Float): Pair<EditableStroke, Boolean>? {
        var closest: Pair<EditableStroke, Boolean>? = null
        var distance = hitR
        for (iStroke in engine.editableStrokeObjects.lastIndex downTo 0) {
            val g = engine.editableStrokeObjects[iStroke]
            if (g.closed || !engine.isStrokeVisible(g) || !g.geometryEditable || g.nodes.isEmpty()) continue
            for (i in 0..1) {
                val first = i == 1
                val node = if (first) g.nodes.first() else g.nodes.last()
                if (abs(x - node.x) > distance || abs(y - node.y) > distance) continue
                val d = hypot(x - node.x, y - node.y)
                if (d <= hitR && (closest == null || d < distance)) {
                    closest = g to first
                    distance = d
                }
            }
        }
        return closest
    }

    fun activeStroke(): EditableStroke? = engine.selectedStroke()

    fun finishPen() {
        penStrokeId = null
        isDragging = false
        engine.notifyEditableStrokesChanged()
    }

    fun closePen() {
        val g = engine.editableStrokeObjects.firstOrNull { it.id == penStrokeId } ?: activeStroke() ?: return
        if (!g.geometryEditable || !engine.isStrokeVisible(g)) return
        if (g.nodes.size >= 2 && !g.closed) {
            val before = engine.beginStrokeUndoSnapshot()
            g.closed = true
            g.invalidateGeometry()
            engine.recordStrokeEdit(before)
        }
        penStrokeId = null
        isDragging = false
        engine.notifyEditableStrokesChanged()
    }

    private fun applyNodeType(stroke: EditableStroke, n: StrokeNode, type: StrokeNodeType) {
        n.type = type
        if (type == StrokeNodeType.LINEAR) {
            n.clearHandles()
        } else {
            if (hypot(n.inX - n.x, n.inY - n.y) < 1f && hypot(n.outX - n.x, n.outY - n.y) < 1f) {
                val contour = stroke.contours().first { contour -> contour.nodes.any { it === n } }
                val nodes = contour.nodes
                val index = nodes.indexOfFirst { it === n }
                val prev = nodes.getOrNull(index - 1)
                    ?: nodes.lastOrNull()?.takeIf { contour.closed && nodes.size > 1 }
                val next = nodes.getOrNull(index + 1)
                    ?: nodes.firstOrNull()?.takeIf { contour.closed && nodes.size > 1 }
                var dx = (next?.x ?: n.x) - (prev?.x ?: n.x)
                var dy = (next?.y ?: n.y) - (prev?.y ?: n.y)
                if (hypot(dx, dy) < 0.0001f) {
                    dx = (next?.x ?: n.x) - n.x
                    dy = (next?.y ?: n.y) - n.y
                }
                if (hypot(dx, dy) < 0.0001f) {
                    dx = n.x - (prev?.x ?: n.x)
                    dy = n.y - (prev?.y ?: n.y)
                }
                if (hypot(dx, dy) < 0.0001f) {
                    dx = 1f; dy = 0f
                }
                val scale = 18f / hypot(dx, dy)
                n.inX = n.x - dx * scale; n.inY = n.y - dy * scale
                n.outX = n.x + dx * scale; n.outY = n.y + dy * scale
            } else {
                n.balanceHandles(0)
            }
        }
    }

    fun setSelectedNodeType(type: StrokeNodeType) {
        val g = activeStroke() ?: return
        if (!g.geometryEditable || !engine.isStrokeVisible(g)) return
        val all = g.allNodes()
        val targets = if (selectedNodeIndices.isNotEmpty()) selectedNodeIndices.filter { it in all.indices }
        else if (selectedNodeIndex in all.indices) listOf(selectedNodeIndex)
        else emptyList()
        if (targets.isEmpty()) return
        val before = engine.beginStrokeUndoSnapshot()
        for (idx in targets) {
            applyNodeType(g, all[idx], type)
        }
        g.invalidateGeometry()
        engine.recordStrokeEdit(before)
        engine.notifyEditableStrokesChanged()
    }

    fun selectAllNodes() {
        val g = activeStroke() ?: return
        selectedNodeIndices.clear()
        g.allNodes().indices.forEach { selectedNodeIndices.add(it) }
        selectedNodeIndex = selectedNodeIndices.lastOrNull() ?: -1
        engine.notifyEditableStrokesChanged()
    }

    fun clearNodeSelection() {
        clearNodeInsertion()
        selectedNodeIndices.clear()
        selectedNodeIndex = -1
        engine.notifyEditableStrokesChanged()
    }

    fun deleteSelectedNode(): Boolean {
        val g = activeStroke() ?: return false
        if (!g.geometryEditable || !engine.isStrokeVisible(g)) return false
        val targets = (if (selectedNodeIndices.isNotEmpty()) selectedNodeIndices else listOfNotNull(selectedNodeIndex.takeIf { it >= 0 }))
            .filter { it in g.nodes.indices }
            .sortedDescending()
        if (targets.isEmpty() || g.nodes.size - targets.size < 2) return false
        val before = engine.beginStrokeUndoSnapshot()
        targets.forEach { g.nodes.removeAt(it) }
        selectedNodeIndices.clear()
        selectedNodeIndex = g.nodes.lastIndex.coerceAtLeast(0)
        if (selectedNodeIndex in g.nodes.indices) selectedNodeIndices.add(selectedNodeIndex)
        g.invalidateGeometry()
        engine.recordStrokeEdit(before)
        engine.notifyEditableStrokesChanged()
        return true
    }

    fun insertMidpointNode(): Boolean {
        val g = activeStroke() ?: return false
        if (!g.geometryEditable || !engine.isStrokeVisible(g)) return false
        if (g.nodes.size < 2) return false
        val n = g.nodes.size
        var idx = -1
        if (selectedNodeIndices.size >= 2) {
            for (s in selectedNodeIndices) {
                if (s !in g.nodes.indices) continue
                val next = (s + 1) % n
                if ((g.closed || next > s) && next in selectedNodeIndices) {
                    idx = s
                    break
                }
            }
        }
        if (idx < 0) {
            idx = if (selectedNodeIndex in g.nodes.indices) selectedNodeIndex else 0
        }
        val nextIdx = (idx + 1) % n
        if (!g.closed && nextIdx == 0) return false
        return splitSegmentAt(g, idx, 0.5f)
    }

    /** Splits cubic Bézier segment [idx -> (idx+1)%n] at parameter t in (0..1) using De Casteljau. */
    private fun splitSegmentAt(g: EditableStroke, idx: Int, t: Float, contourIndex: Int = 0): Boolean {
        if (!g.geometryEditable || !engine.isStrokeVisible(g)) return false
        val contours = g.contours()
        val contour = contours.getOrNull(contourIndex) ?: return false
        val nodes = contour.nodes
        val n = nodes.size
        if (idx !in 0 until n) return false
        val nextIdx = (idx + 1) % n
        if ((!contour.closed && nextIdx == 0) || t <= 0f || t >= 1f) return false
        val before = engine.beginStrokeUndoSnapshot()
        val a = nodes[idx]
        val b = nodes[nextIdx]
        val u = 1f - t
        val p01x = u * a.x + t * a.outX; val p01y = u * a.y + t * a.outY
        val p12x = u * a.outX + t * b.inX; val p12y = u * a.outY + t * b.inY
        val p23x = u * b.inX + t * b.x; val p23y = u * b.inY + t * b.y
        val p012x = u * p01x + t * p12x; val p012y = u * p01y + t * p12y
        val p123x = u * p12x + t * p23x; val p123y = u * p12y + t * p23y
        val mx = u * p012x + t * p123x
        val my = u * p012y + t * p123y

        a.outX = p01x; a.outY = p01y
        b.inX = p23x; b.inY = p23y
        val inserted = StrokeNode(
            x = mx,
            y = my,
            pressure = u * a.pressure + t * b.pressure,
            inX = p012x,
            inY = p012y,
            outX = p123x,
            outY = p123y,
        )
        val insertPos = idx + 1
        nodes.add(insertPos, inserted)
        val selectedIndex = contours.take(contourIndex).sumOf { it.nodes.size } + insertPos
        selectedNodeIndices.clear()
        selectedNodeIndices.add(selectedIndex)
        selectedNodeIndex = selectedIndex
        g.invalidateGeometry()
        engine.recordStrokeEdit(before)
        engine.notifyEditableStrokesChanged()
        return true
    }

    private fun clearPendingStrokeSelection() {
        pendingSelectStrokeId = null
        pendingLongPressStrokeId = null
        pendingMultiTapToggleId = null
    }

    private fun effectiveStrokeAdditive(): Boolean = strokeAdditiveSelect || gestureShift

    private fun clearNodeInsertion() {
        lastNodeSegmentTap = null
        pendingNodeInsertion = null
        nodeInsertionPreview = null
    }

    private fun restoreNode(target: StrokeNode, base: StrokeNode) {
        target.x = base.x
        target.y = base.y
        target.pressure = base.pressure
        target.inX = base.inX
        target.inY = base.inY
        target.outX = base.outX
        target.outY = base.outY
        target.type = base.type
    }

    private fun balanceMovedHandle(node: StrokeNode, moved: Int) {
        if (node.type != StrokeNodeType.SMOOTH && node.type != StrokeNodeType.SYMMETRIC) return
        val movedLength = if (moved == 1) hypot(node.inX - node.x, node.inY - node.y)
            else hypot(node.outX - node.x, node.outY - node.y)
        if (movedLength > .0001f) {
            node.balanceHandles(moved)
            return
        }
        val otherLength = if (moved == 1) hypot(node.outX - node.x, node.outY - node.y)
            else hypot(node.inX - node.x, node.inY - node.y)
        if (otherLength > .0001f) node.balanceHandles(if (moved == 1) 2 else 1)
    }

    private fun beginSegmentDrag(hit: NodeSegmentHit): Boolean {
        val g = hit.stroke
        if (!g.geometryEditable || !engine.isStrokeVisible(g) || !engine.isStrokeSelected(g.id)) return false
        val nodes = hit.nodes
        if (hit.count < 2 || nodes.size != hit.count || hit.index !in nodes.indices) return false
        val next = (hit.index + 1) % hit.count
        val a = nodes[hit.index]
        val b = nodes[next]
        if (a === b) return false
        segmentDrag = SegmentDrag(g, nodes, hit.closed, hit.count, hit.index, next, hit.t,
            hit.point.first, hit.point.second, hit.a, hit.b, a, b)
        if (gestureBefore == null) gestureBefore = engine.beginStrokeUndoSnapshot()
        nodeDragStarted = true
        isMarqueeSelecting = false
        marqueeRect = null
        marqueeSelectsStrokes = false
        return true
    }

    private fun applySegmentDrag(x: Float, y: Float) {
        val drag = segmentDrag ?: return
        val g = drag.stroke
        if (!g.geometryEditable || !engine.isStrokeVisible(g) || !engine.isStrokeSelected(g.id) ||
            drag.nodes.size != drag.count || drag.nodes.getOrNull(drag.index) !== drag.a ||
            drag.nodes.getOrNull(drag.nextIndex) !== drag.b) return
        val a = drag.a
        val b = drag.b
        restoreNode(a, drag.baseA)
        restoreNode(b, drag.baseB)
        val snap = StrokeSnapSolver.snapPoint(
            drag.grabX + (x - startX), drag.grabY + (y - startY),
            engine, lastViewScale,
            excludeStrokeId = g.id,
            originX = drag.grabX,
            originY = drag.grabY,
        )
        activeSnapLines = snap.lines
        val dx = snap.x - drag.grabX
        val dy = snap.y - drag.grabY
        if (dx != 0f || dy != 0f) {
            val t = drag.t
            val u = 1f - t
            val alpha = 3f * u * u * t
            val beta = 3f * u * t * t
            val sum = alpha * alpha + beta * beta
            var moveAnchor = drag.baseA.type == StrokeNodeType.LINEAR ||
                drag.baseB.type == StrokeNodeType.LINEAR || sum <= 1e-12f
            if (!moveAnchor) {
                val k0 = alpha / sum
                val k1 = beta / sum
                if (max(abs(k0), abs(k1)) <= SEGMENT_HANDLE_GAIN) {
                    a.outX = drag.baseA.outX + dx * k0
                    a.outY = drag.baseA.outY + dy * k0
                    b.inX = drag.baseB.inX + dx * k1
                    b.inY = drag.baseB.inY + dy * k1
                    balanceMovedHandle(a, 2)
                    balanceMovedHandle(b, 1)
                } else {
                    moveAnchor = true
                }
            }
            if (moveAnchor) {
                if (t <= 0.5f) {
                    val weight = (u * u * (u + 3f * t)).coerceAtLeast(1e-4f)
                    a.move(dx / weight, dy / weight)
                } else {
                    val weight = (t * t * (3f * u + t)).coerceAtLeast(1e-4f)
                    b.move(dx / weight, dy / weight)
                }
            }
        }
        g.invalidateGeometry()
        gestureMutated = dx != 0f || dy != 0f
    }

    private class NodePick {
        var anchor = -1
        var anchorDistance = Float.POSITIVE_INFINITY
        var handleNode = -1
        var handle = -1
        var handleDistance = Float.POSITIVE_INFINITY

        fun checkHandle(node: StrokeNode, index: Int, which: Int, hx: Float, hy: Float,
            x: Float, y: Float, radius: Float) {
            if (abs(hx - x) > radius || abs(hy - y) > radius ||
                (hx == node.x && hy == node.y) || hypot(hx - node.x, hy - node.y) <= .001f) return
            val distance = hypot(hx - x, hy - y)
            if (distance <= radius && distance < handleDistance) {
                handleNode = index
                handle = which
                handleDistance = distance
            }
        }
    }

    // Walk contours in display order, keeping the first tie for each kind.
    // Never use path bounds to reject handles (open ends may extend outside).
    private fun pickNodes(g: EditableStroke, x: Float, y: Float, radius: Float, handleRadius: Float): NodePick {
        val pick = NodePick()
        var index = 0
        for (ci in 0..g.subPaths.size) {
            val nodes = if (ci == 0) g.nodes else g.subPaths[ci - 1].nodes
            for (i in nodes.indices) {
                val n = nodes[i]
                if (abs(n.x - x) <= radius && abs(n.y - y) <= radius) {
                    val distance = hypot(n.x - x, n.y - y)
                    if (distance <= radius && distance < pick.anchorDistance) {
                        pick.anchor = index
                        pick.anchorDistance = distance
                    }
                }
                if (n.type != StrokeNodeType.LINEAR) {
                    pick.checkHandle(n, index, 1, n.inX, n.inY, x, y, handleRadius)
                    pick.checkHandle(n, index, 2, n.outX, n.outY, x, y, handleRadius)
                }
                index++
            }
        }
        return pick
    }

    private fun nodeSegmentHit(g: EditableStroke, x: Float, y: Float, previousPick: NodePick? = null): NodeSegmentHit? {
        if (!showAuxiliaries || nodeAdditiveSelect || effectiveStrokeAdditive() || !g.geometryEditable ||
            !engine.isStrokeVisible(g)) return null
        val radius = gestureHitRadius
        val handleRadius = HandleMetrics.handleDp(12f, lastViewScale)
        val pick = previousPick ?: pickNodes(g, x, y, radius, handleRadius)
        if (pick.anchor >= 0 || pick.handleNode >= 0) return null
        var result: NodeSegmentHit? = null
        var bestDistance = radius
        g.contours().forEachIndexed { contourIndex, contour ->
            val nodes = contour.nodes
            if (nodes.size < 2) return@forEachIndexed
            val position = nearestSegment(nodes, contour.closed, x, y, bestDistance) ?: return@forEachIndexed
            val index = floor(position).toInt()
            val t = position - index
            if (t <= 0f || t >= 1f) return@forEachIndexed
            val point = cubicPoint(nodes[index], nodes[(index + 1) % nodes.size], t)
            bestDistance = hypot(point.first - x, point.second - y)
            result = NodeSegmentHit(g, contourIndex, nodes, contour.closed, nodes.size, index, t,
                nodes[index].copy(), nodes[(index + 1) % nodes.size].copy(), point)
        }
        return result
    }

    /** Returns selected nodes if any are selected, otherwise all nodes of [g]. */
    fun transformTargetNodes(g: EditableStroke): List<StrokeNode> {
        val all = g.allNodes()
        if (selectedNodeIndices.isNotEmpty()) {
            val sel = selectedNodeIndices.mapNotNull { all.getOrNull(it) }
            if (sel.isNotEmpty()) return sel
        }
        return all
    }

    fun transformTargetBounds(g: EditableStroke): RectF {
        if (selectedNodeIndices.isEmpty()) return RectF(g.bounds())
        val targets = transformTargetNodes(g)
        if (targets.size == g.nodes.size + g.subPaths.sumOf { it.nodes.size }) return RectF(g.bounds())
        val minX = targets.minOf { it.x }
        val maxX = targets.maxOf { it.x }
        val minY = targets.minOf { it.y }
        val maxY = targets.maxOf { it.y }
        return RectF(minX, minY, maxX, maxY)
    }

    private fun editableTransformStrokes(): List<EditableStroke> {
        if (engine.selectedStrokeIds.size >= 2) {
            return engine.selectedEditableStrokes().filter {
                it.geometryEditable && engine.isStrokeVisible(it) && it.nodes.isNotEmpty()
            }
        }
        return listOfNotNull(activeStroke()?.takeIf {
            it.geometryEditable && engine.isStrokeVisible(it) && it.nodes.isNotEmpty()
        })
    }

    private fun boundsOfStrokes(strokes: List<EditableStroke>): RectF? {
        if (strokes.isEmpty()) return null
        if (strokes.size == 1) return transformTargetBounds(strokes[0])
        var left = Float.POSITIVE_INFINITY
        var top = Float.POSITIVE_INFINITY
        var right = Float.NEGATIVE_INFINITY
        var bottom = Float.NEGATIVE_INFINITY
        for (g in strokes) {
            val b = g.bounds()
            if (b.left < left) left = b.left
            if (b.top < top) top = b.top
            if (b.right > right) right = b.right
            if (b.bottom > bottom) bottom = b.bottom
        }
        return if (left.isFinite() && top.isFinite() && right.isFinite() && bottom.isFinite()) {
            RectF(left, top, right, bottom)
        } else null
    }

    fun transformSelectionBounds(): RectF? {
        if (isStrokeTransformDragging() && transformHandle == 0) {
            val b = transformOrigBounds ?: return null
            return RectF(b.left + appliedDx, b.top + appliedDy, b.right + appliedDx, b.bottom + appliedDy)
        }
        return boundsOfStrokes(editableTransformStrokes())
    }

    /** True while geometry moves and appearance previews would rebuild every frame. */
    fun isStrokeTransformDragging(): Boolean =
        tool == StrokeTool.TRANSFORM && isDragging && nodeDragStarted && !isMarqueeSelecting

    fun isStrokeTransformTarget(strokeId: String): Boolean =
        isStrokeTransformDragging() && strokeId in transformExcludeIds

    fun strokeTransformOffsetX(strokeId: String): Float =
        if (isStrokeTransformDragging() && transformHandle == 0 && strokeId in transformExcludeIds) appliedDx else 0f

    fun strokeTransformOffsetY(strokeId: String): Float =
        if (isStrokeTransformDragging() && transformHandle == 0 && strokeId in transformExcludeIds) appliedDy else 0f

    private fun commitPendingStrokeTranslation() {
        if (tool != StrokeTool.TRANSFORM || transformHandle != 0 || !gestureMutated) return
        for ((stroke, nodes) in transformTargets) {
            if (!stroke.geometryEditable || !engine.isStrokeVisible(stroke.id)) continue
            nodes.forEach { it.move(appliedDx, appliedDy) }
            if (nodes.size == stroke.nodes.size + stroke.subPaths.sumOf { it.nodes.size }) {
                stroke.translateGeometry(appliedDx, appliedDy)
            } else {
                stroke.invalidateGeometry()
            }
        }
    }

    private fun beginStrokeTransform(targets: List<EditableStroke>, handle: Int) {
        transformHandle = handle
        transformTargets = targets.map { g ->
            g to if (targets.size == 1) transformTargetNodes(g) else g.allNodes()
        }
        transformExcludeIds = targets.mapTo(HashSet(targets.size * 2)) { it.id }
        transformOrigBounds = boundsOfStrokes(targets)?.let { RectF(it) }
        transformStyles = buildMap {
            for ((g, nodes) in transformTargets) {
                g.appearance?.takeIf {
                    it.scaleWidth && g.usesBrushAppearance && nodes.size == g.nodes.size + g.subPaths.sumOf { it.nodes.size }
                }?.let { put(g.id, it) }
            }
        }
        transformAccumAngleRad = 0f
        transformAppliedAngleRad = 0f
    }

    fun onLongPress(): Boolean {
        if (!isDragging || nodeDragStarted || (tool != StrokeTool.TRANSFORM && tool != StrokeTool.NODES)) {
            return false
        }
        val targetId = pendingLongPressStrokeId ?: return false
        clearPendingStrokeSelection()
        clearNodeInsertion()
        isMarqueeSelecting = false
        marqueeRect = null
        marqueeSelectsStrokes = false
        pendingAdditiveToggleNode = -1
        pendingNodeTypeCycle = -1
        transformHandle = -1
        activeHandle = -1
        pendingSegmentDrag = null
        segmentDrag = null
        compoundDragNodes = null
        activeTransforms.clear()
        transformTargets = emptyList()
        transformExcludeIds = emptySet()
        transformStyles = emptyMap()
        transformOrigBounds = null
        gestureBefore = null
        gestureMutated = false
        isDragging = false
        engine.selectStroke(targetId, additive = true)
        selectedNodeIndices.clear()
        selectedNodeIndex = -1
        touchMultiSelectSession = engine.selectedStrokeIds.size >= 2
        engine.notifyEditableStrokesChanged()
        return true
    }

    fun onDown(x: Float, y: Float, pressure: Float, viewScale: Float, isDirectTouch: Boolean = false,
        eventTime: Long = System.nanoTime() / 1_000_000, shiftPressed: Boolean = false) {
        if (tool == StrokeTool.REFINE && (hasPendingRedraw || hasPendingTopology)) return
        lastViewScale = viewScale.coerceAtLeast(0.1f)
        val hitR = HandleMetrics.handleDp(HandleMetrics.NODE_HIT_DP, viewScale)
        gestureHitRadius = hitR
        nodeDragSlop = HandleMetrics.dp(4f, viewScale)
        startX = x; startY = y; lastX = x; lastY = y
        appliedDx = 0f; appliedDy = 0f
        activeSnapLines = emptyList()
        isDragging = true
        nodeDragStarted = false
        prevPenStrokeId = penStrokeId
        gestureMutated = false
        gestureBefore = null
        gestureShift = shiftPressed
        pendingNodeTypeCycle = -1
        clearPendingStrokeSelection()
        isMarqueeSelecting = false
        marqueeRect = null
        marqueeSelectsStrokes = false
        compoundDragNodes = null
        activeTransforms.clear()
        transformTargets = emptyList()
        transformExcludeIds = emptySet()
        transformStyles = emptyMap()
        val previousSegmentTap = lastNodeSegmentTap
        clearNodeInsertion()
        pendingSegmentDrag = null
        segmentDrag = null
        nodeTapDownTime = eventTime
        nodeTapDirectTouch = isDirectTouch
        nodeTapMoved = false

        when (tool) {
            StrokeTool.REFINE -> {
                val stroke = refinableStroke()
                refineCursor = if (stroke != null) x to y else null
                refinePressure = pressure
                topology = if (refineSettings.mode.editsTopology) topologyTargets(refineSettings.mode)?.let {
                    StrokeTopologyEdit(refineSettings.mode, it, HandleMetrics.dp(refineSettings.radius, viewScale),
                        HandleMetrics.dp(4f, viewScale), x, y)
                } else null
                redraw = if (refineSettings.mode == StrokeRefineMode.REDRAW) stroke?.let {
                    StrokeRedraw(it, HandleMetrics.dp(refineSettings.radius, viewScale), HandleMetrics.dp(1f, viewScale),
                        drawSettings, x, y).also { edit -> edit.paint(x, y) }
                } else null
                refinement = if (refineSettings.mode == StrokeRefineMode.REDRAW || refineSettings.mode.editsTopology) null
                    else stroke?.let { StrokeRefinement(it, refineSettings, viewScale) }
                refinement?.paint(x, y, x, y, pressure, pressure)
            }
            StrokeTool.PEN -> {
                var stroke = engine.editableStrokeObjects.firstOrNull { it.id == penStrokeId }
                if (stroke != null && (!stroke.geometryEditable || !engine.isStrokeVisible(stroke.id))) {
                    penStrokeId = null
                    stroke = null
                }
                if (stroke != null) {
                    val nodes = stroke.nodes
                    var hitNode: Int? = null
                    var best = hitR
                    for (i in nodes.indices) {
                        val n = nodes[i]
                        if (abs(x - n.x) > best || abs(y - n.y) > best) continue
                        val distance = hypot(x - n.x, y - n.y)
                        if (distance < best || (hitNode == null && distance == best)) {
                            best = distance
                            hitNode = i
                        }
                    }
                    val closingIndex = if (penFromStart) nodes.lastIndex else 0
                    if (hitNode == closingIndex && stroke.nodes.size >= 2) {
                        val before = engine.beginStrokeUndoSnapshot()
                        stroke.closed = true
                        stroke.invalidateGeometry()
                        penStrokeId = null
                        isDragging = false
                        engine.selectStroke(stroke.id)
                        engine.recordStrokeEdit(before)
                        return
                    } else if (hitNode != null) {
                        selectedNodeIndex = hitNode
                        isDragging = false
                        engine.notifyEditableStrokesChanged()
                        return
                    }
                }
                if (stroke == null) {
                    val existing = findOpenEndpoint(x, y, hitR)
                    if (existing != null) {
                        val (found, atStart) = existing
                        penStrokeId = found.id
                        penFromStart = atStart
                        engine.selectStroke(found.id)
                        selectedNodeIndex = if (atStart) 0 else found.nodes.lastIndex
                        isDragging = false
                        gestureBefore = null
                        engine.notifyEditableStrokesChanged()
                        return
                    }
                    gestureBefore = engine.beginStrokeUndoSnapshot()
                    stroke = EditableStroke(
                        name = "Caneta ${engine.editableStrokeObjects.size + 1}",
                        closed = false,
                        nodes = mutableListOf(),
                    )
                    engine.editableStrokeObjects.add(stroke)
                    engine.selectStroke(stroke.id)
                    penStrokeId = stroke.id
                } else {
                    gestureBefore = engine.beginStrokeUndoSnapshot()
                }
                val prevAnchor = if (penFromStart) stroke.nodes.firstOrNull() else stroke.nodes.lastOrNull()
                val snap = StrokeSnapSolver.snapPoint(
                    x, y, engine, lastViewScale,
                    excludeStrokeId = stroke.id,
                    originX = prevAnchor?.x,
                    originY = prevAnchor?.y,
                )
                activeSnapLines = snap.lines
                selectedNodeIndex = if (penFromStart) 0 else stroke.nodes.size
                val node = StrokeNode(snap.x, snap.y, pressure.coerceIn(0.1f, 1f))
                val widthLength = stroke.widthProfile?.let { stroke.contourLength() }
                if (stroke.stroke != null && prevAnchor != null) {
                    val extension = StrokeSamples(listOf(StrokeSample(prevAnchor.x, prevAnchor.y, prevAnchor.pressure, 0),
                        StrokeSample(node.x, node.y, node.pressure, 1)))
                    stroke.stroke = stroke.continuedStroke(extension, penFromStart, stroke.stroke!!.settings, pen = true)
                }
                stroke.nodes.add(selectedNodeIndex, node)
                stroke.invalidateGeometry()
                if (widthLength != null) stroke.widthProfile = stroke.widthProfile?.extended(widthLength,
                    (stroke.contourLength() - widthLength).coerceAtLeast(0f), penFromStart)
                gestureMutated = true
                engine.notifyEditableStrokesChanged()
            }

            StrokeTool.NODES -> {
                activeHandle = -1
                pendingAdditiveToggleNode = -1
                isMarqueeSelecting = false
                marqueeRect = null
                marqueeSelectsStrokes = false
                val cur = activeStroke()
                var nodePick: NodePick? = null
                val singleSelected = cur != null && engine.selectedStrokeIds.size <= 1
                if (singleSelected && showAuxiliaries && cur != null && cur.geometryEditable && engine.isStrokeVisible(cur)) {
                    val handleRadius = HandleMetrics.handleDp(12f, viewScale)
                    val pick = pickNodes(cur, x, y, hitR, handleRadius)
                    // When zoom is clamped, insertion uses a different handle radius.
                    if (viewScale == lastViewScale) nodePick = pick
                    val hitNode = when {
                        pick.anchorDistance <= HandleMetrics.handleDp(9f, viewScale) -> pick.anchor
                        pick.handleDistance < handleRadius -> {
                            activeHandle = pick.handle
                            pick.handleNode
                        }
                        else -> pick.anchor
                    }
                    if (hitNode >= 0 && activeHandle < 0) activeHandle = 0
                    if (hitNode >= 0) {
                        if (isDirectTouch && !nodeAdditiveSelect && !gestureShift && !touchMultiSelectSession && activeHandle == 0 &&
                            selectedNodeIndex == hitNode && selectedNodeIndices.size == 1 && hitNode in selectedNodeIndices) {
                            pendingNodeTypeCycle = hitNode
                        }
                        selectedNodeIndex = hitNode
                        if (activeHandle == 0) {
                            if (nodeAdditiveSelect || gestureShift) {
                                if (hitNode in selectedNodeIndices) {
                                    // Defer deselect until onUp so dragging moves all selected nodes
                                    pendingAdditiveToggleNode = hitNode
                                } else {
                                    selectedNodeIndices.add(hitNode)
                                }
                            } else if (hitNode !in selectedNodeIndices) {
                                selectedNodeIndices.clear()
                                selectedNodeIndices.add(hitNode)
                            }
                        }
                    } else if (selectedNodeIndices.size >= 2) {
                        // Allow dragging anywhere inside the bounding box of multiple selected nodes
                        val all = cur.allNodes()
                        val selNodes = selectedNodeIndices.mapNotNull { all.getOrNull(it) }
                        if (selNodes.size >= 2) {
                            val minX = selNodes.minOf { it.x } - hitR * 0.5f
                            val maxX = selNodes.maxOf { it.x } + hitR * 0.5f
                            val minY = selNodes.minOf { it.y } - hitR * 0.5f
                            val maxY = selNodes.maxOf { it.y } + hitR * 0.5f
                            if (x in minX..maxX && y in minY..maxY) {
                                activeHandle = 0
                                selectedNodeIndex = selectedNodeIndices.first()
                            }
                        }
                    }
                }
                if (activeHandle >= 0) {
                    if (activeHandle == 0 && cur != null) {
                        val anchor = cur.nodeAt(selectedNodeIndex)
                        if (anchor != null) {
                            anchorStartX = anchor.x
                            anchorStartY = anchor.y
                        }
                    }
                } else {
                    isMarqueeSelecting = true
                    marqueeSelectsStrokes = cur == null || engine.selectedStrokeIds.size != 1 || strokeAdditiveSelect
                    val hit = if (singleSelected) cur?.let { nodeSegmentHit(it, x, y, nodePick) } else null
                    val insertionHit = if (hit != null && previousSegmentTap != null &&
                        previousSegmentTap.hit.stroke === cur &&
                        previousSegmentTap.hit.contourIndex == hit.contourIndex &&
                        previousSegmentTap.hit.index == hit.index && previousSegmentTap.hit.unchanged() &&
                        previousSegmentTap.directTouch == isDirectTouch &&
                        eventTime - previousSegmentTap.time in 0L..350L &&
                        hypot(x - previousSegmentTap.x, y - previousSegmentTap.y) <= hitR) hit else null
                    if (insertionHit != null) {
                        pendingNodeInsertion = insertionHit
                        nodeInsertionPreview = insertionHit.point
                    } else {
                        if (hit != null) pendingSegmentDrag = hit
                        if (!touchMultiSelectSession && !effectiveStrokeAdditive()) {
                            val hitStroke = hitTestStroke(x, y, hitR)
                            if (hitStroke != null && !(engine.selectedStrokeIds.size == 1 && hitStroke.id == engine.selectedStrokeId)) {
                                pendingLongPressStrokeId = hitStroke.id
                            }
                        }
                    }
                    marqueeRect = if (showAuxiliaries && (hit == null || insertionHit != null)) RectF(x, y, x, y) else null
                }
                engine.notifyEditableStrokesChanged()
            }

            StrokeTool.TRANSFORM -> {
                transformHandle = -1
                val additiveStroke = effectiveStrokeAdditive()
                if (additiveStroke) {
                    val hit = hitTestStroke(x, y, hitR)
                    if (hit != null) {
                        engine.selectStroke(hit.id, additive = true)
                        selectedNodeIndices.clear()
                        selectedNodeIndex = -1
                        if (engine.selectedStrokeIds.size <= 1) touchMultiSelectSession = false
                        engine.notifyEditableStrokesChanged()
                        isDragging = false
                        return
                    }
                    isMarqueeSelecting = true
                    marqueeSelectsStrokes = true
                    marqueeRect = if (showAuxiliaries) RectF(x, y, x, y) else null
                    engine.notifyEditableStrokesChanged()
                    return
                }
                val editableSelected = editableTransformStrokes()
                val selectionBounds = boundsOfStrokes(editableSelected)
                if (showAuxiliaries && selectionBounds != null) {
                    transformBounds = RectF(selectionBounds)
                    val rotX = selectionBounds.centerX()
                    val rotY = selectionBounds.top - (28f * HandleMetrics.density * HandleMetrics.rotOffsetScale / viewScale.coerceAtLeast(0.2f))
                    val corners = listOf(
                        selectionBounds.left to selectionBounds.top,
                        selectionBounds.right to selectionBounds.top,
                        selectionBounds.right to selectionBounds.bottom,
                        selectionBounds.left to selectionBounds.bottom,
                    )
                    if (hypot(x - rotX, y - rotY) <= hitR) {
                        beginStrokeTransform(editableSelected, 5)
                    } else {
                        val cornerHits = corners.mapIndexed { index, (cx, cy) ->
                            (index + 1) to android.graphics.PointF(cx, cy)
                        }
                        val hitCorner = transformCornerPicker.choose(x, y, hitR, cornerHits)
                        if (hitCorner != null) {
                            val cornerIndex = hitCorner - 1
                            val opp = corners[(cornerIndex + 2) % 4]
                            transformPivotX = opp.first
                            transformPivotY = opp.second
                            beginStrokeTransform(editableSelected, hitCorner)
                        }
                    }
                    if (transformHandle == 5) {
                        transformPivotX = selectionBounds.centerX()
                        transformPivotY = selectionBounds.centerY()
                        transformStartAngle = atan2(y - transformPivotY, x - transformPivotX)
                    }
                }
                if (transformHandle < 0) {
                    val hit = hitTestStroke(x, y, hitR)
                    if (hit != null) {
                        val hitSelected = engine.isStrokeSelected(hit.id)
                        val isSoleSelected = engine.selectedStrokeIds.size == 1 && hit.id == engine.selectedStrokeId
                        if (!touchMultiSelectSession && !isSoleSelected) {
                            pendingLongPressStrokeId = hit.id
                        }
                        if (hitSelected) {
                            if (touchMultiSelectSession) pendingMultiTapToggleId = hit.id
                            if (editableSelected.isNotEmpty()) {
                                beginStrokeTransform(editableSelected, 0)
                            } else {
                                isDragging = false
                            }
                        } else if (touchMultiSelectSession) {
                            pendingMultiTapToggleId = hit.id
                        } else {
                            // Defer replacing selection until drag starts or tap finishes so long-press can add.
                            pendingSelectStrokeId = hit.id
                        }
                    } else if (showAuxiliaries && selectionBounds != null &&
                        (editableSelected.size >= 2 || selectedNodeIndices.size >= 2) &&
                        selectionBounds.contains(x, y)
                    ) {
                        beginStrokeTransform(editableSelected, 0)
                    } else {
                        isMarqueeSelecting = true
                        marqueeSelectsStrokes = true
                        marqueeRect = if (showAuxiliaries) RectF(x, y, x, y) else null
                    }
                }
                engine.notifyEditableStrokesChanged()
            }

            StrokeTool.DRAW -> {
                samples.clear()
                downTime = eventTime
                gestureSettings = drawSettings
                val ep = drawEndpoint(x, y, viewScale)
                candidate = null
                val first = if (ep != null) {
                    continuingStrokeId = ep.first.id
                    continuingFromStart = ep.second
                    val anchor = if (ep.second) ep.first.nodes.first() else ep.first.nodes.last()
                    candidate = anchor
                    ep.first.stroke?.let { gestureSettings = gestureSettings.copy(dynamics = it.settings.dynamics) }
                    StrokeSample(x, y, pressure, 0L, anchor.x, anchor.y)
                } else {
                    continuingStrokeId = null
                    continuingFromStart = false
                    val snap = StrokeSnapSolver.snapPoint(x, y, engine, lastViewScale)
                    activeSnapLines = snap.lines
                    StrokeSample(x, y, pressure, 0L, snap.x.takeIf { it != x }, snap.y.takeIf { it != y })
                }
                samples.add(first)
                dwellAnchor = first
                val node = first.stabilized(null, 0f)
                stabilized = node
                draftStroke = EditableStroke(name = "Traço", closed = gestureSettings.closed,
                    nodes = mutableListOf(node))
                updateCloseTarget(eventTime)
            }

            StrokeTool.LINE, StrokeTool.RECT, StrokeTool.ELLIPSE,
            StrokeTool.POLYGON, StrokeTool.STAR -> {
                val snap = StrokeSnapSolver.snapPoint(x, y, engine, lastViewScale)
                startX = snap.x; startY = snap.y
                activeSnapLines = snap.lines
                draftStroke = buildShapeStroke(snap.x, snap.y)
            }

            StrokeTool.NONE -> Unit
        }
    }

    /**
     * Conservative document-space damage for one move, sampled both before
     * and after dispatch. The view adds screen-sized dots, joins and AA.
     * A false result requests a full frame (selection, snap lines, etc.).
     */
    internal fun moveBounds(out: RectF, draftStart: Int): Boolean {
        if (!isDragging || isMarqueeSelecting || activeSnapLines.isNotEmpty() || adjustment != null ||
            redraw != null || topology != null || nodeInsertionPreview != null) return false
        when (tool) {
            StrokeTool.NODES, StrokeTool.PEN -> {
                val pen = tool == StrokeTool.PEN
                val segment = if (!pen) segmentDrag else null
                if (!pen && segment == null && (activeHandle < 0 || selectedNodeIndices.size > 1)) return false
                val g = (if (pen) engine.editableStrokeObjects.firstOrNull { it.id == penStrokeId } else activeStroke())
                    ?: return false
                if (!engine.isStrokeSelected(g.id)) return false // dashed paths can change phase downstream
                if (segment != null) {
                    if (segment.stroke !== g || segment.nodes.size != segment.count ||
                        segment.index !in segment.nodes.indices || segment.nextIndex !in segment.nodes.indices) return false
                    val nodes = segment.nodes
                    val a = nodes[segment.index]
                    val b = nodes[segment.nextIndex]
                    out.set(a.x, a.y, a.x, a.y)
                    out.include(a.inX, a.inY)
                    out.include(a.outX, a.outY)
                    out.include(b.x, b.y)
                    out.include(b.inX, b.inY)
                    out.include(b.outX, b.outY)
                    if (segment.closed || segment.index > 0) {
                        val prev = nodes[if (segment.index == 0) nodes.lastIndex else segment.index - 1]
                        out.include(prev.x, prev.y)
                        out.include(prev.outX, prev.outY)
                    }
                    if (segment.closed || segment.nextIndex < nodes.lastIndex) {
                        val next = nodes[if (segment.nextIndex == nodes.lastIndex) 0 else segment.nextIndex + 1]
                        out.include(next.x, next.y)
                        out.include(next.inX, next.inY)
                    }
                    return true
                }
                var index = if (pen) (if (penFromStart) 0 else g.nodes.lastIndex) else selectedNodeIndex
                var nodes = g.nodes
                var closed = g.closed
                var ci = 0
                while (index >= nodes.size) {
                    index -= nodes.size
                    val contour = g.subPaths.getOrNull(ci++) ?: return false
                    nodes = contour.nodes
                    closed = contour.closed
                }
                val n = nodes.getOrNull(index) ?: return false
                out.set(n.x, n.y, n.x, n.y)
                out.include(n.inX, n.inY)
                out.include(n.outX, n.outY)
                if (closed || index > 0) {
                    val prev = nodes[if (index == 0) nodes.lastIndex else index - 1]
                    out.include(prev.x, prev.y)
                    out.include(prev.outX, prev.outY)
                }
                if (closed || index < nodes.lastIndex) {
                    val next = nodes[if (index == nodes.lastIndex) 0 else index + 1]
                    out.include(next.inX, next.inY)
                    out.include(next.x, next.y)
                }
            }
            StrokeTool.TRANSFORM -> {
                // The first drag frame switches to dragPath and may change selection.
                if (!nodeDragStarted || transformHandle != 0 || selectedNodeIndices.isNotEmpty() ||
                    transformTargets.any { it.first.nodes.size < 2 || it.first.subPaths.isNotEmpty() }) return false
                val b = transformOrigBounds ?: return false
                val arm = HandleMetrics.dp(28f * HandleMetrics.rotOffsetScale, lastViewScale)
                out.set(b.left + appliedDx, b.top + appliedDy - arm, b.right + appliedDx, b.bottom + appliedDy)
            }
            StrokeTool.DRAW -> {
                val draft = draftStroke ?: return false
                if (draft.closed || draftStart !in draft.nodes.indices) return false
                val tail = draft.nodes[draftStart]
                out.set(tail.x, tail.y, tail.x, tail.y)
                for (i in draftStart + 1 until draft.nodes.size) out.include(draft.nodes[i].x, draft.nodes[i].y)
                closeTarget?.let {
                    // Dwell may grow between input and draw.
                    val r = gestureSettings.autoCloseDistance(lastViewScale) * DWELL_MAX_SCALE
                    out.include(it.x - r, it.y - r)
                    out.include(it.x + r, it.y + r)
                }
            }
            else -> return false
        }
        return true
    }

    private fun RectF.include(x: Float, y: Float) {
        if (x < left) left = x
        if (x > right) right = x
        if (y < top) top = y
        if (y > bottom) bottom = y
    }

    fun onMove(x: Float, y: Float, pressure: Float, independentPenHandle: Boolean = false,
        eventTime: Long = System.nanoTime() / 1_000_000) {
        if (!isDragging) return
        if ((tool == StrokeTool.NODES || tool == StrokeTool.TRANSFORM) &&
            hypot(x - startX, y - startY) >= nodeDragSlop
        ) {
            nodeTapMoved = true
            pendingLongPressStrokeId = null
            if (tool == StrokeTool.NODES) clearNodeInsertion()
        }
        val dx = x - lastX
        val dy = y - lastY

        when (tool) {
            StrokeTool.REFINE -> {
                topologySession()?.let { it.paint(x, y); refineCursor = x to y }
                redrawSession()?.let { it.paint(x, y); refineCursor = x to y }
                refinement?.let {
                    it.paint(lastX, lastY, x, y, refinePressure, pressure)
                    refineCursor = x to y
                    refinePressure = pressure
                }
            }
            StrokeTool.PEN -> {
                val g = engine.editableStrokeObjects.firstOrNull { it.id == penStrokeId } ?: return
                if (!g.geometryEditable || !engine.isStrokeVisible(g)) return
                val n = (if (penFromStart) g.nodes.firstOrNull() else g.nodes.lastOrNull()) ?: return
                val snap = StrokeSnapSolver.snapPoint(
                    x, y, engine, lastViewScale,
                    excludeStrokeId = g.id,
                    originX = n.x,
                    originY = n.y,
                )
                activeSnapLines = snap.lines
                val radius = HandleMetrics.dp(3f, lastViewScale)
                val retract = hypot(x - n.x, y - n.y) < radius || hypot(snap.x - n.x, snap.y - n.y) < radius
                if (!nodeDragStarted && hypot(x - startX, y - startY) < radius) return
                if (!retract || nodeDragStarted) {
                    nodeDragStarted = true
                    val hx = if (retract) n.x else snap.x
                    val hy = if (retract) n.y else snap.y
                    if (penFromStart || !independentPenHandle) {
                        n.inX = if (penFromStart) hx else 2f * n.x - hx
                        n.inY = if (penFromStart) hy else 2f * n.y - hy
                    }
                    if (!penFromStart || !independentPenHandle) {
                        n.outX = if (penFromStart) 2f * n.x - hx else hx
                        n.outY = if (penFromStart) 2f * n.y - hy else hy
                    }
                    g.invalidateGeometry()
                    gestureMutated = true
                }
            }

            StrokeTool.NODES -> {
                val pendingSegment = pendingSegmentDrag
                if (pendingSegment != null && hypot(x - startX, y - startY) >= nodeDragSlop) {
                    pendingSegmentDrag = null
                    if (!beginSegmentDrag(pendingSegment)) {
                        isMarqueeSelecting = true
                        marqueeRect = if (showAuxiliaries) RectF(
                            min(startX, x), min(startY, y),
                            max(startX, x), max(startY, y),
                        ) else null
                    }
                }
                if (segmentDrag != null) {
                    applySegmentDrag(x, y)
                } else if (isMarqueeSelecting) {
                    if (marqueeRect != null) marqueeRect = RectF(
                        min(startX, x), min(startY, y),
                        max(startX, x), max(startY, y),
                    )
                } else {
                    if (!nodeDragStarted) {
                        if (hypot(x - startX, y - startY) < nodeDragSlop) return
                        nodeDragStarted = true
                    }
                    val g = activeStroke() ?: return
                    if (!g.geometryEditable || !engine.isStrokeVisible(g) || selectedNodeIndex < 0) return
                    val n = g.nodeAt(selectedNodeIndex) ?: return
                    if (gestureBefore == null) gestureBefore = engine.beginStrokeUndoSnapshot()
                    var geometryTranslated = false
                    when (activeHandle) {
                        1 -> {
                            val snap = StrokeSnapSolver.snapPoint(
                                x, y, engine, lastViewScale,
                                excludeStrokeId = g.id,
                                originX = n.x,
                                originY = n.y,
                            )
                            activeSnapLines = snap.lines
                            n.inX = snap.x; n.inY = snap.y
                            n.balanceHandles(1)
                        }
                        2 -> {
                            val snap = StrokeSnapSolver.snapPoint(
                                x, y, engine, lastViewScale,
                                excludeStrokeId = g.id,
                                originX = n.x,
                                originY = n.y,
                            )
                            activeSnapLines = snap.lines
                            n.outX = snap.x; n.outY = snap.y
                            n.balanceHandles(2)
                        }
                        0 -> {
                            val targetX = anchorStartX + (x - startX)
                            val targetY = anchorStartY + (y - startY)
                            val snap = StrokeSnapSolver.snapPoint(
                                targetX, targetY, engine, lastViewScale,
                                excludeStrokeId = g.id,
                                originX = anchorStartX,
                                originY = anchorStartY,
                            )
                            activeSnapLines = snap.lines
                            val desiredDx = snap.x - anchorStartX
                            val desiredDy = snap.y - anchorStartY
                            val stepDx = desiredDx - appliedDx
                            val stepDy = desiredDy - appliedDy
                            var moved = 0
                            if (selectedNodeIndices.size > 1 && selectedNodeIndex in selectedNodeIndices) {
                                // The gesture moves existing nodes without changing contour membership.
                                val nodes = compoundDragNodes ?: g.allNodes().also { compoundDragNodes = it }
                                for (index in selectedNodeIndices) {
                                    val node = nodes.getOrNull(index) ?: continue
                                    node.move(stepDx, stepDy)
                                    moved++
                                }
                            } else {
                                n.move(stepDx, stepDy)
                                moved = 1
                            }
                            if (moved == g.nodes.size + g.subPaths.sumOf { it.nodes.size }) {
                                g.translateGeometry(stepDx, stepDy)
                                geometryTranslated = true
                            }
                            appliedDx = desiredDx
                            appliedDy = desiredDy
                        }
                    }
                    if (!geometryTranslated) g.invalidateGeometry()
                    gestureMutated = true
                }
            }

            StrokeTool.TRANSFORM -> {
                if (isMarqueeSelecting) {
                    if (marqueeRect != null) marqueeRect = RectF(
                        min(startX, x), min(startY, y),
                        max(startX, x), max(startY, y),
                    )
                } else {
                    if (!nodeDragStarted) {
                        if (hypot(x - startX, y - startY) < nodeDragSlop) return
                        val deferredId = pendingSelectStrokeId
                        if (deferredId != null) {
                            clearPendingStrokeSelection()
                            val target = engine.editableStrokeObjects.firstOrNull {
                                it.id == deferredId && engine.isStrokeVisible(it) && !it.locked
                            } ?: return
                            engine.selectStroke(target.id)
                            touchMultiSelectSession = false
                            if (!target.geometryEditable || target.nodes.isEmpty()) {
                                isDragging = false
                                return
                            }
                            beginStrokeTransform(listOf(target), 0)
                        } else if (transformHandle < 0) {
                            return
                        }
                        clearPendingStrokeSelection()
                        nodeDragStarted = true
                    }
                    activeTransforms.clear()
                    val activeEntries = transformTargets.filterTo(activeTransforms) { (g, _) ->
                        g.geometryEditable && engine.isStrokeVisible(g)
                    }
                    if (activeEntries.isEmpty()) return
                    if (gestureBefore == null) gestureBefore = engine.beginStrokeUndoSnapshot()
                    when (transformHandle) {
                        0 -> {
                            val origB = transformOrigBounds
                            if (origB != null) {
                                val snap = StrokeSnapSolver.snapBoundsDelta(
                                    origB, x - startX, y - startY,
                                    engine, lastViewScale,
                                    excludeStrokeIds = transformExcludeIds,
                                )
                                activeSnapLines = snap.lines
                                appliedDx = snap.x
                                appliedDy = snap.y
                            } else {
                                appliedDx += dx
                                appliedDy += dy
                            }
                        }
                        5 -> {
                            val ang = atan2(y - transformPivotY, x - transformPivotX)
                            var rawStep = ang - transformStartAngle
                            while (rawStep > PI.toFloat()) rawStep -= (2f * PI.toFloat())
                            while (rawStep < -PI.toFloat()) rawStep += (2f * PI.toFloat())
                            transformStartAngle = ang
                            transformAccumAngleRad += rawStep
                            val cfg = engine.strokeSnapConfig
                            val targetAngleRad = if (cfg.snapEnabled && cfg.snapAngle) {
                                val deg = Math.toDegrees(transformAccumAngleRad.toDouble()).toFloat()
                                Math.toRadians(StrokeSnapSolver.snapAngle(deg, cfg.snapAngleStepDeg).toDouble()).toFloat()
                            } else {
                                transformAccumAngleRad
                            }
                            val delta = targetAngleRad - transformAppliedAngleRad
                            transformAppliedAngleRad = targetAngleRad
                            val c = cos(delta)
                            val s = sin(delta)
                            activeEntries.forEach { (_, nodes) ->
                                nodes.forEach { n ->
                                    val x0 = n.x - transformPivotX; val y0 = n.y - transformPivotY
                                    val ix = n.inX - transformPivotX; val iy = n.inY - transformPivotY
                                    val ox = n.outX - transformPivotX; val oy = n.outY - transformPivotY
                                    n.x = transformPivotX + x0 * c - y0 * s
                                    n.y = transformPivotY + x0 * s + y0 * c
                                    n.inX = transformPivotX + ix * c - iy * s
                                    n.inY = transformPivotY + ix * s + iy * c
                                    n.outX = transformPivotX + ox * c - oy * s
                                    n.outY = transformPivotY + ox * s + oy * c
                                }
                            }
                        }
                        in 1..4 -> {
                            val b = transformOrigBounds ?: return
                            val cornerX = if (transformHandle == 1 || transformHandle == 4) b.left else b.right
                            val cornerY = if (transformHandle <= 2) b.top else b.bottom
                            val snap = StrokeSnapSolver.snapPoint(
                                cornerX + (x - startX), cornerY + (y - startY),
                                engine, lastViewScale,
                                excludeStrokeIds = transformExcludeIds,
                            )
                            activeSnapLines = snap.lines
                            val ox = cornerX + appliedDx - transformPivotX
                            val oy = cornerY + appliedDy - transformPivotY
                            val sx = if (abs(ox) > 0.001f) ((snap.x - transformPivotX) / ox).coerceIn(0.2f, 5f) else 1f
                            val sy = if (abs(oy) > 0.001f) ((snap.y - transformPivotY) / oy).coerceIn(0.2f, 5f) else 1f
                            appliedDx += ox * (sx - 1f)
                            appliedDy += oy * (sy - 1f)
                            if (transformStyles.isNotEmpty()) {
                                val fx = if (b.width() > .001f) abs((cornerX + appliedDx - transformPivotX) / b.width()) else null
                                val fy = if (b.height() > .001f) abs((cornerY + appliedDy - transformPivotY) / b.height()) else null
                                val factor = if (fx != null && fy != null) sqrt(fx * fy) else fx ?: fy ?: 1f
                                activeEntries.forEach { (g, _) ->
                                    transformStyles[g.id]?.let { original -> g.appearance = original.scaled(factor) }
                                }
                            }
                            activeEntries.forEach { (_, nodes) ->
                                nodes.forEach { n ->
                                    n.x = transformPivotX + (n.x - transformPivotX) * sx
                                    n.y = transformPivotY + (n.y - transformPivotY) * sy
                                    n.inX = transformPivotX + (n.inX - transformPivotX) * sx
                                    n.inY = transformPivotY + (n.inY - transformPivotY) * sy
                                    n.outX = transformPivotX + (n.outX - transformPivotX) * sx
                                    n.outY = transformPivotY + (n.outY - transformPivotY) * sy
                                }
                            }
                        }
                    }
                    if (transformHandle != 0) activeEntries.forEach { (g, _) -> g.invalidateGeometry() }
                    gestureMutated = true
                }
            }

            StrokeTool.DRAW -> {
                val draft = draftStroke ?: return
                val node = recordSample(x, y, pressure, eventTime).stabilized(stabilized, gestureSettings.stabilization)
                stabilized = node
                val prev = draft.nodes.last()
                if (hypot(node.x - prev.x, node.y - prev.y) >= 3f) {
                    draft.appendDraftNode(node)
                }
                updateCloseTarget(eventTime)
            }

            StrokeTool.LINE, StrokeTool.RECT, StrokeTool.ELLIPSE,
            StrokeTool.POLYGON, StrokeTool.STAR -> {
                val snap = StrokeSnapSolver.snapPoint(
                    x, y, engine, lastViewScale,
                    originX = startX,
                    originY = startY,
                )
                activeSnapLines = snap.lines
                draftStroke = buildShapeStroke(snap.x, snap.y)
            }

            StrokeTool.NONE -> Unit
        }
        lastX = x; lastY = y
    }

    private fun recordSample(x: Float, y: Float, pressure: Float, eventTime: Long): StrokeSample {
        val snap = if (engine.strokeSnapConfig.anyPointSnapActive())
            StrokeSnapSolver.snapPoint(x, y, engine, lastViewScale, continuingStrokeId) else null
        activeSnapLines = snap?.lines.orEmpty()
        return StrokeSample(x, y, pressure, max(samples.last().ms, eventTime - downTime),
            snap?.x?.takeIf { snap.lines.any { it.axis == RulerStrokeAxis.VERTICAL } },
            snap?.y?.takeIf { snap.lines.any { it.axis == RulerStrokeAxis.HORIZONTAL } }).also { sample ->
            samples.add(sample)
            // Compare raw input to a fixed anchor so small, cumulative motion resets the dwell too.
            val anchor = dwellAnchor
            if (anchor == null || hypot(x - anchor.x, y - anchor.y) > HandleMetrics.dp(DWELL_SLOP_DP, lastViewScale)) {
                dwellAnchor = sample
            }
        }
    }

    private fun buildStroke(eventTime: Long): EditableStroke? {
        if (samples.size < 2 || samples.none { hypot(it.x - startX, it.y - startY) > .01f }) return null
        val radiusScale = dwellScale(eventTime)
        val source = StrokeSamples(samples.toList())
        val fitted = source.fit(gestureSettings, lastViewScale)
        if (fitted.size < 2) return null
        val id = continuingStrokeId ?: run {
            val snapped = gestureSettings.autoClose(fitted, lastViewScale, radiusScale)
            val settings = if (snapped != null) gestureSettings.copy(closed = true) else gestureSettings
            return draftStroke?.copy(name = "Traço ${engine.editableStrokeObjects.size + 1}",
                nodes = snapped ?: fitted, closed = settings.closed,
                stroke = StrokeSource(source, settings.copy(dynamics = StrokeInputDynamics())))
        }
        val target = engine.editableStrokeObjects.firstOrNull { it.id == id && !it.closed && it.geometryEditable && engine.isStrokeVisible(it) } ?: return null
        val nodes = target.nodes.toMutableList()
        if (continuingFromStart) {
            val prefix = fitted.drop(1).asReversed().map { n ->
                n.copy(inX = n.outX, inY = n.outY, outX = n.inX, outY = n.inY)
            }
            nodes.addAll(0, prefix)
        } else nodes.addAll(fitted.drop(1))
        val snapped = gestureSettings.autoClose(nodes, lastViewScale, radiusScale, target.nodes.size, continuingFromStart)
        val settings = if (snapped != null) gestureSettings.copy(closed = true) else gestureSettings
        val result = target.copy(nodes = snapped ?: nodes, closed = settings.closed,
            stroke = target.continuedStroke(source, continuingFromStart, settings.copy(dynamics = StrokeInputDynamics())))
        target.widthProfile?.let {
            val oldLength = target.contourLength()
            result.widthProfile = it.extended(oldLength, (result.contourLength() - oldLength).coerceAtLeast(0f), continuingFromStart)
        }
        return result
    }

    private fun updateCloseTarget(eventTime: Long) {
        val draft = checkNotNull(draftStroke)
        val id = continuingStrokeId
        closeTarget = if (id == null) {
            draft.nodes.firstOrNull()?.takeIf { draft.nodes.size >= 3 }
        } else {
            val target = engine.editableStrokeObjects.firstOrNull {
                it.id == id && !it.closed && it.geometryEditable && engine.isStrokeVisible(it)
            }
            if (target == null || target.nodes.isEmpty() || target.nodes.size + draft.nodes.size - 1 < 3) null
            else if (continuingFromStart) target.nodes.last() else target.nodes.first()
        }
        updateCloseDwell(eventTime)
    }

    private companion object {
        // Ignore up to 3 dp of jitter. After 250 ms, ease from 1x to 2x by 1.5 s of stillness.
        const val DWELL_SLOP_DP = 3f
        const val DWELL_DELAY_MS = 250L
        const val DWELL_CAP_MS = 1500L
        const val DWELL_MAX_SCALE = 2f
        // Near a segment endpoint a handle-only solve would amplify the drag;
        // move the closer anchor instead when the gain exceeds this cap.
        const val SEGMENT_HANDLE_GAIN = 3f
    }

    private fun dwellScale(now: Long): Float {
        val elapsed = now - downTime - (dwellAnchor?.ms ?: return 1f)
        val t = ((elapsed - DWELL_DELAY_MS).toFloat() / (DWELL_CAP_MS - DWELL_DELAY_MS)).coerceIn(0f, 1f)
        return 1f + (DWELL_MAX_SCALE - 1f) * t * t * (3f - 2f * t) // smoothstep
    }

    /** Update the preview without adding samples. Return ms until growth, zero during it, or null when done. */
    internal fun updateCloseDwell(now: Long): Long? {
        val base = if (closeTarget != null && !gestureSettings.closed) gestureSettings.autoCloseDistance(lastViewScale) else 0f
        closeRadius = base * dwellScale(now)
        if (base <= 0f) return null
        val elapsed = now - downTime - (dwellAnchor?.ms ?: return null)
        return if (elapsed >= DWELL_CAP_MS) null else (DWELL_DELAY_MS - elapsed).coerceAtLeast(0L)
    }

    private fun clearStroke() {
        continuingStrokeId = null
        continuingFromStart = false
        candidate = null
        closeTarget = null
        closeRadius = 0f
        dwellAnchor = null
        samples.clear()
        stabilized = null
        draftStroke = null
    }

    fun onUp(x: Float, y: Float, pressure: Float? = null, eventTime: Long = System.nanoTime() / 1_000_000) {
        if (!isDragging) return
        if ((tool == StrokeTool.NODES || tool == StrokeTool.TRANSFORM) &&
            (x != lastX || y != lastY) && (gestureMutated || hypot(x - startX, y - startY) >= nodeDragSlop)) {
            onMove(x, y, 1f)
        }
        isDragging = false
        commitPendingStrokeTranslation()

        when (tool) {
            StrokeTool.REFINE -> finishRefinement(x, y, pressure ?: refinePressure)
            StrokeTool.DRAW -> {
                val target = continuingStrokeId?.let { id -> engine.editableStrokeObjects.firstOrNull { it.id == id } }
                if (samples.isEmpty()) return
                recordSample(x, y, pressure ?: samples.last().pressure, eventTime)
                val result = buildStroke(eventTime)
                clearStroke()
                if (result != null) {
                    result.stroke?.settings?.simplification?.takeIf { it > 0f }?.let { lastSimplification = it }
                    if (target != null) {
                        val before = engine.beginStrokeUndoSnapshot()
                        target.stroke = result.stroke
                        target.widthProfile = result.widthProfile
                        target.nodes.clear()
                        target.nodes.addAll(result.nodes)
                        target.closed = result.closed
                        target.invalidateGeometry(edited = false)
                        engine.selectStroke(target.id)
                        engine.recordStrokeEdit(before)
                    } else engine.addStroke(result)
                }
            }

            StrokeTool.LINE, StrokeTool.RECT, StrokeTool.ELLIPSE,
            StrokeTool.POLYGON, StrokeTool.STAR -> {
                val snap = StrokeSnapSolver.snapPoint(
                    x, y, engine, lastViewScale,
                    originX = startX,
                    originY = startY,
                )
                if (hypot(snap.x - startX, snap.y - startY) >= 4f) {
                    val g = buildShapeStroke(snap.x, snap.y)
                    if (g != null) engine.addStroke(g)
                }
                draftStroke = null
            }

            StrokeTool.TRANSFORM -> {
                if (isMarqueeSelecting) {
                    val box = marqueeRect
                    isMarqueeSelecting = false
                    marqueeRect = null
                    marqueeSelectsStrokes = false
                    val additive = effectiveStrokeAdditive()
                    if (box != null && (box.width() >= 6f || box.height() >= 6f)) {
                        val found = strokesInMarquee(box)
                        engine.selectEditableStrokes(found.map { it.id }, additive = additive)
                        if (!additive) touchMultiSelectSession = false
                    } else if (!additive) {
                        engine.selectStroke(null)
                        touchMultiSelectSession = false
                    }
                    engine.notifyEditableStrokesChanged()
                } else if (pendingMultiTapToggleId != null && !gestureMutated && !nodeDragStarted) {
                    engine.selectStroke(pendingMultiTapToggleId, additive = true)
                    if (engine.selectedStrokeIds.size <= 1) touchMultiSelectSession = false
                    engine.notifyEditableStrokesChanged()
                } else if (pendingSelectStrokeId != null && !gestureMutated && !nodeDragStarted) {
                    engine.selectStroke(pendingSelectStrokeId)
                    touchMultiSelectSession = false
                    engine.notifyEditableStrokesChanged()
                }
            }

            StrokeTool.NODES -> {
                if (isMarqueeSelecting) {
                    val box = marqueeRect
                    val selectStrokes = marqueeSelectsStrokes
                    val additiveStroke = effectiveStrokeAdditive()
                    isMarqueeSelecting = false
                    marqueeRect = null
                    marqueeSelectsStrokes = false
                    val tapped = !nodeTapMoved && hypot(x - startX, y - startY) < nodeDragSlop &&
                        eventTime - nodeTapDownTime in 0L..350L
                    val insertion = pendingNodeInsertion
                    val releaseHit = if (insertion != null && tapped) activeStroke()?.let { nodeSegmentHit(it, x, y) } else null
                    val inserted = insertion != null && tapped && insertion.unchanged() &&
                        activeStroke() === insertion.stroke && releaseHit != null &&
                        releaseHit.contourIndex == insertion.contourIndex &&
                        releaseHit.index == insertion.index &&
                        splitSegmentAt(insertion.stroke, insertion.index, insertion.t, insertion.contourIndex)
                    clearNodeInsertion()
                    if (!inserted && box != null && (box.width() >= 6f || box.height() >= 6f)) {
                        if (selectStrokes) {
                            val found = strokesInMarquee(box)
                            engine.selectEditableStrokes(found.map { it.id }, additive = additiveStroke)
                            if (!additiveStroke) touchMultiSelectSession = false
                        } else {
                            val cur = activeStroke()
                            if (cur != null && cur.geometryEditable && engine.isStrokeVisible(cur)) {
                                if (!nodeAdditiveSelect && !gestureShift) selectedNodeIndices.clear()
                                cur.allNodes().forEachIndexed { idx, n ->
                                    if (box.contains(n.x, n.y)) {
                                        selectedNodeIndices.add(idx)
                                        selectedNodeIndex = idx
                                    }
                                }
                            }
                        }
                    } else if (!inserted && (box != null || hypot(x - startX, y - startY) <= nodeDragSlop)) {
                        val hit = hitTestStroke(x, y, gestureHitRadius)
                        if (hit != null) {
                            val additive = additiveStroke || touchMultiSelectSession
                            engine.selectStroke(hit.id, additive = additive)
                            if (engine.selectedStrokeIds.size <= 1) touchMultiSelectSession = false
                            selectedNodeIndices.clear()
                            selectedNodeIndex = -1
                        } else if (!nodeAdditiveSelect && !additiveStroke) {
                            engine.selectStroke(null)
                            touchMultiSelectSession = false
                            selectedNodeIndices.clear()
                            selectedNodeIndex = -1
                        }
                        if (tapped) {
                            activeStroke()?.let { stroke ->
                                nodeSegmentHit(stroke, x, y)?.let { hit ->
                                    lastNodeSegmentTap = NodeSegmentTap(hit, x, y, nodeTapDownTime, nodeTapDirectTouch)
                                }
                            }
                        }
                    }
                    engine.notifyEditableStrokesChanged()
                } else if (pendingAdditiveToggleNode >= 0 && !gestureMutated) {
                    selectedNodeIndices.remove(pendingAdditiveToggleNode)
                    selectedNodeIndex = selectedNodeIndices.lastOrNull() ?: -1
                    engine.notifyEditableStrokesChanged()
                } else if (pendingNodeTypeCycle >= 0 && !gestureMutated && !nodeDragStarted && activeHandle == 0 &&
                    selectedNodeIndex == pendingNodeTypeCycle && selectedNodeIndices.size == 1 &&
                    pendingNodeTypeCycle in selectedNodeIndices && hypot(x - startX, y - startY) <= nodeDragSlop) {
                    val stroke = activeStroke()
                    val node = stroke?.nodeAt(pendingNodeTypeCycle)
                    if (stroke != null && engine.isStrokeVisible(stroke.id) && stroke.geometryEditable && node != null) {
                        gestureBefore = engine.beginStrokeUndoSnapshot()
                        val types = StrokeNodeType.entries
                        applyNodeType(stroke, node, types[(node.type.ordinal + 1) % types.size])
                        stroke.invalidateGeometry()
                        gestureMutated = true
                        engine.notifyEditableStrokesChanged()
                    }
                }
                pendingAdditiveToggleNode = -1
                pendingNodeInsertion = null
                nodeInsertionPreview = null
            }

            else -> Unit
        }
        val before = gestureBefore
        if (before != null && gestureMutated) {
            engine.recordStrokeEdit(before)
            engine.notifyEditableStrokesChanged()
        }
        gestureBefore = null
        gestureMutated = false
        gestureShift = false
        pendingSegmentDrag = null
        segmentDrag = null
        clearPendingStrokeSelection()
        isMarqueeSelecting = false
        marqueeRect = null
        marqueeSelectsStrokes = false
        pendingNodeTypeCycle = -1
        transformHandle = -1
        activeHandle = -1
        activeSnapLines = emptyList()
        transformOrigBounds = null
        compoundDragNodes = null
        activeTransforms.clear()
        transformTargets = emptyList()
        transformExcludeIds = emptySet()
        transformStyles = emptyMap()
    }

    fun onCancel() {
        clearNodeInsertion()
        clearPendingStrokeSelection()
        pendingSegmentDrag = null
        segmentDrag = null
        refinement = null
        redraw = null
        topology = null
        refineCursor = null
        val before = gestureBefore
        if (before != null && gestureMutated) {
            engine.editableStrokeObjects.clear()
            before.strokes.forEach { snap -> engine.editableStrokeObjects.add(snap.deepCopy()) }
            engine.selectedStrokeIds.clear()
            engine.selectedStrokeIds.addAll(before.selectedIds)
            engine.selectedStrokeId = before.selectedId
            if (tool == StrokeTool.PEN) {
                penStrokeId = prevPenStrokeId
            }
            engine.notifyEditableStrokesChanged()
        }
        isDragging = false
        nodeDragStarted = false
        isMarqueeSelecting = false
        marqueeRect = null
        marqueeSelectsStrokes = false
        gestureShift = false
        activeSnapLines = emptyList()
        transformOrigBounds = null
        compoundDragNodes = null
        activeTransforms.clear()
        transformTargets = emptyList()
        transformExcludeIds = emptySet()
        transformStyles = emptyMap()
        clearStroke()
        gestureBefore = null
        gestureMutated = false
        pendingNodeTypeCycle = -1
        transformHandle = -1
        activeHandle = -1
        pendingSegmentDrag = null
        segmentDrag = null
    }

    private fun buildShapeStroke(x: Float, y: Float): EditableStroke? {
        val idx = engine.editableStrokeObjects.size + 1
        val cx = (startX + x) * 0.5f
        val cy = (startY + y) * 0.5f
        val w = abs(x - startX)
        val h = abs(y - startY)
        val r = hypot(x - startX, y - startY)
        return when (tool) {
            StrokeTool.LINE -> EditableStroke(
                name = "Linha $idx",
                closed = false,
                shapeConfig = StrokeShapeConfig(StrokeShapeKind.LINE, cx, cy, x-startX, y-startY),
                nodes = mutableListOf(StrokeNode(startX, startY), StrokeNode(x, y)),
            )
            StrokeTool.RECT -> EditableStroke.rectangle(cx, cy, max(4f, w), max(4f, h), "Retângulo $idx")
            StrokeTool.ELLIPSE -> EditableStroke.ellipse(cx, cy, max(2f, w * 0.5f), max(2f, h * 0.5f), "Elipse $idx")
            StrokeTool.POLYGON -> EditableStroke.polygon(startX, startY, max(4f, r), 6, "Polígono $idx")
            StrokeTool.STAR -> EditableStroke.star(startX, startY, max(6f, r), max(3f, r * 0.45f), 5, "Estrela $idx")
            else -> null
        }
    }

    private fun segmentIntersectsRect(x0: Float, y0: Float, x1: Float, y1: Float, r: RectF): Boolean {
        val dx = x1 - x0
        val dy = y1 - y0
        var t0 = 0f
        var t1 = 1f
        fun clip(p: Float, q: Float): Boolean {
            if (p == 0f) return q >= 0f
            val t = q / p
            if (p < 0f) {
                if (t > t1) return false
                if (t > t0) t0 = t
            } else {
                if (t < t0) return false
                if (t < t1) t1 = t
            }
            return true
        }
        return clip(-dx, x0 - r.left) &&
            clip(dx, r.right - x0) &&
            clip(-dy, y0 - r.top) &&
            clip(dy, r.bottom - y0)
    }

    private fun strokesInMarquee(box: RectF): List<EditableStroke> {
        if (!showAuxiliaries) return emptyList()
        return engine.editableStrokeObjects.filter { g ->
            if (!engine.isStrokeVisible(g) || g.locked || g.nodes.isEmpty()) return@filter false
            val b = g.bounds()
            if (b.right < box.left || b.left > box.right || b.bottom < box.top || b.top > box.bottom) {
                return@filter false
            }
            if (box.left <= b.left && box.right >= b.right && box.top <= b.top && box.bottom >= b.bottom) {
                return@filter true
            }
            for (poly in g.sampleContours(4f, includePressure = false)) {
                if (poly.size == 1) {
                    val p = poly[0]
                    if (p.first in box.left..box.right && p.second in box.top..box.bottom) return@filter true
                    continue
                }
                for (i in 1..poly.lastIndex) {
                    val a = poly[i - 1]
                    val c = poly[i]
                    if (segmentIntersectsRect(a.first, a.second, c.first, c.second, box)) return@filter true
                }
            }
            false
        }
    }

    internal fun hitTestStroke(x: Float, y: Float, hitR: Float, includeRecorded: Boolean = true,
        ignoreAuxiliaries: Boolean = false): EditableStroke? {
        if (!showAuxiliaries && !ignoreAuxiliaries) return null
        for (iStroke in engine.editableStrokeObjects.lastIndex downTo 0) {
            val g = engine.editableStrokeObjects[iStroke]
            if (g.locked || !engine.isStrokeVisible(g)) continue
            val b = g.bounds()
            if (x < b.left - hitR || x > b.right + hitR || y < b.top - hitR || y > b.bottom + hitR) continue
            val samples = g.sampleContours(min(4f, hitR * .5f), includePressure = false)
            for (poly in samples) {
                if (poly.size == 1 && hypot(poly[0].first - x, poly[0].second - y) <= hitR) return g
                for (i in 1..poly.lastIndex) {
                    val a = poly[i - 1]; val bPt = poly[i]
                    if (x < min(a.first, bPt.first) - hitR || x > max(a.first, bPt.first) + hitR ||
                        y < min(a.second, bPt.second) - hitR || y > max(a.second, bPt.second) + hitR) continue
                    val dx = bPt.first - a.first; val dy = bPt.second - a.second
                    val t = (((x - a.first) * dx + (y - a.second) * dy) / (dx * dx + dy * dy).coerceAtLeast(.000001f)).coerceIn(0f, 1f)
                    if (hypot(a.first + dx * t - x, a.second + dy * t - y) <= hitR) return g
                }
            }
            if (g.closed && b.contains(x, y)) {
                var winding = 0
                for (poly in samples) for (i in 1..poly.lastIndex) {
                    val a = poly[i - 1]; val bPt = poly[i]
                    if ((a.second > y) == (bPt.second > y)) continue
                    val side = (bPt.first - a.first) * (y - a.second) - (x - a.first) * (bPt.second - a.second)
                    if (a.second <= y && bPt.second > y && side > 0f) winding++
                    if (a.second > y && bPt.second <= y && side < 0f) winding--
                }
                if (if (g.evenOdd) winding % 2 != 0 else winding != 0) return g
            }
        }
        return if (includeRecorded) engine.recordedStrokeAt(x, y, hitR)?.let {
            engine.ensureEditableStroke(it, recordHistory = false)
        } else null
    }
}
