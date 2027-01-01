package app.esenho.nativeengine

import android.graphics.RectF
import kotlin.math.*

/**
 * Interactive touch controller for Vector Trajectories on the canvas:
 * Pen (Bézier), Node/Handle editing, Freehand Vector Draw, Shapes, and Transform (Move/Scale/Rotate).
 */
class VectorTrajectoryController(private val engine: EsenhoEngine) {
    var tool: VectorTrajectoryTool = VectorTrajectoryTool.NONE
        set(value) {
            if (field != value) {
                candidate = null
                pendingSegmentDrag = null
                segmentDrag = null
                if (field == VectorTrajectoryTool.DRAW) clearStroke()
                clearNodeInsertion()
                clearPendingTrajectorySelection()
                if (value != VectorTrajectoryTool.TRANSFORM && value != VectorTrajectoryTool.NODES) {
                    touchMultiSelectSession = false
                }
                if (field == VectorTrajectoryTool.REFINE) {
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
    var penTrajectoryId: String? = null
        set(value) {
            if (field != value) penFromStart = false
            field = value
        }
    var selectedNodeIndex: Int = -1
    val selectedNodeIndices = linkedSetOf<Int>()
    var nodeAdditiveSelect: Boolean = false
    var marqueeRect: RectF? = null
        private set
    var marqueeSelectsTrajectories: Boolean = false
        private set
    private var isMarqueeSelecting = false
    private var gestureShift = false
    private var touchMultiSelectSession = false
    private var pendingSelectTrajectoryId: String? = null
    private var pendingLongPressTrajectoryId: String? = null
    private var pendingMultiTapToggleId: String? = null
    val hasPendingLongPressTrajectory: Boolean
        get() = pendingLongPressTrajectoryId != null && isDragging && !nodeDragStarted
    private var pendingAdditiveToggleNode: Int = -1
    private var pendingNodeTypeCycle: Int = -1
    private data class NodeSegmentHit(
        val trajectory: VectorTrajectoryObject,
        val contourIndex: Int,
        val nodes: MutableList<VectorTrajectoryNode>,
        val closed: Boolean,
        val count: Int,
        val index: Int,
        val t: Float,
        val a: VectorTrajectoryNode,
        val b: VectorTrajectoryNode,
        val point: Pair<Float, Float>,
    ) {
        fun unchanged(): Boolean {
            val contour = trajectory.contours().getOrNull(contourIndex) ?: return false
            return contour.nodes === nodes && contour.closed == closed && nodes.size == count &&
                nodes.getOrNull(index) == a && nodes.getOrNull((index + 1) % count) == b
        }
    }
    private data class NodeSegmentTap(val hit: NodeSegmentHit, val x: Float, val y: Float,
        val time: Long, val directTouch: Boolean)
    private class SegmentDrag(
        val trajectory: VectorTrajectoryObject,
        val nodes: MutableList<VectorTrajectoryNode>,
        val closed: Boolean,
        val count: Int,
        val index: Int,
        val nextIndex: Int,
        val t: Float,
        val grabX: Float,
        val grabY: Float,
        val baseA: VectorTrajectoryNode,
        val baseB: VectorTrajectoryNode,
        val a: VectorTrajectoryNode,
        val b: VectorTrajectoryNode,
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
    private var compoundDragNodes: List<VectorTrajectoryNode>? = null
    val isDraggingPenHandle: Boolean
        get() = tool == VectorTrajectoryTool.PEN && isDragging && nodeDragStarted
    private var nodeDragSlop = 4f
    private var gestureHitRadius = 18f
    private var prevPenTrajectoryId: String? = null
    private var gestureBefore: VectorTrajectorySnapshot? = null
    private var gestureMutated = false

    private val samples = mutableListOf<TrajectorySample>()
    private var downTime = 0L
    var draftTrajectory: VectorTrajectoryObject? = null
        private set
    var activeSnapLines: List<SnapTrajectoryLine> = emptyList()
        private set
    private var lastViewScale: Float = 1f
    private var appliedDx: Float = 0f
    private var appliedDy: Float = 0f
    private var anchorStartX: Float = 0f
    private var anchorStartY: Float = 0f
    private var transformOrigBounds: RectF? = null
    private var transformTargets: List<Pair<VectorTrajectoryObject, List<VectorTrajectoryNode>>> = emptyList()
    private val activeTransforms = ArrayList<Pair<VectorTrajectoryObject, List<VectorTrajectoryNode>>>()
    private var transformExcludeIds: Set<String> = emptySet()
    private var transformStyles: Map<String, TrajectoryAppearance> = emptyMap()
    private var transformAccumAngleRad: Float = 0f
    private var transformAppliedAngleRad: Float = 0f

    // Vector Brush (DRAW) settings
    var trajectoryAdditiveSelect: Boolean = false
    var applyReversed: Boolean = false
    var applyScaleWidth: Boolean = false
    var drawSettings = TrajectoryStrokeSettings()
    private var gestureSettings = drawSettings
    var showAuxiliaries: Boolean = true
    var hideWhileDrawing = false
    private val preferences = engine.context.getSharedPreferences("esenho_trajectory_brush", android.content.Context.MODE_PRIVATE)
    // Read the old preference namespace as a fallback until the user changes a default.
    private val legacyPreferences = engine.context.getSharedPreferences("esenho_guide_brush", android.content.Context.MODE_PRIVATE)
    var continueStroke = preferences.getBoolean("continue", legacyPreferences.getBoolean("continue", true))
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
    private val savedBehaviorPresets by lazy { engine.storageManager.loadTrajectoryBehaviorPresets().toMutableList() }
    val behaviorPresets: List<TrajectoryBehaviorPreset> get() = TrajectoryBehaviorPreset.builtIns + savedBehaviorPresets
    var activeBehaviorPresetId: String? = null
        private set

    fun saveBehaviorPreset(name: String, replaceId: String? = null): TrajectoryBehaviorPreset? {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || trimmed.length > 60 ||
            behaviorPresets.any { it.id != replaceId && it.name.equals(trimmed, ignoreCase = true) } ||
            (replaceId != null && savedBehaviorPresets.none { it.id == replaceId })) return null
        val preset = TrajectoryBehaviorPreset(replaceId ?: java.util.UUID.randomUUID().toString(), trimmed,
            drawSettings, continueStroke, joinRadius)
        val next = if (replaceId == null) savedBehaviorPresets + preset
            else savedBehaviorPresets.map { if (it.id == replaceId) preset else it }
        if (!engine.storageManager.saveTrajectoryBehaviorPresets(next)) return null
        savedBehaviorPresets.clear()
        savedBehaviorPresets.addAll(next)
        activeBehaviorPresetId = preset.id
        return preset
    }

    fun removeBehaviorPreset(id: String): Boolean {
        if (savedBehaviorPresets.none { it.id == id }) return false
        val next = savedBehaviorPresets.filterNot { it.id == id }
        if (!engine.storageManager.saveTrajectoryBehaviorPresets(next)) return false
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
        engine.notifyTrajectoryOverlayChanged()
        return true
    }

    var candidate: VectorTrajectoryNode? = null
        private set
    internal var closeTarget: VectorTrajectoryNode? = null
        private set
    internal var closeRadius = 0f
        private set
    val closeCandidate: VectorTrajectoryNode?
        get() = closeTarget?.takeIf { target ->
            // The open fit uses the snapped, unstabilized final sample on release.
            val tip = samples.last()
            gestureSettings.closed || (closeRadius > 0f &&
                hypot((tip.snapX ?: tip.x) - target.x, (tip.snapY ?: tip.y) - target.y) <= closeRadius)
        }

    private var dwellAnchor: TrajectorySample? = null
    private var stabilized: VectorTrajectoryNode? = null
    private var continuingTrajectoryId: String? = null
    private var continuingFromStart: Boolean = false

    var refineSettings = TrajectoryRefineSettings()
        set(value) {
            if (field.mode != value.mode) { redraw = null; refinement = null; topology = null }
            field = value
        }
    private var refinement: TrajectoryRefinement? = null
    private var redraw: TrajectoryRedraw? = null
    private var topology: TrajectoryTopologyEdit? = null
    private var refinePressure = 1f
    var refineCursor: Pair<Float, Float>? = null
        private set
    val usesBrushPointer get() = tool == VectorTrajectoryTool.DRAW || tool == VectorTrajectoryTool.REFINE

    private fun topologyTargets(mode: TrajectoryRefineMode): List<VectorTrajectoryObject>? = engine.selectedVectorTrajectories().takeIf { targets ->
        targets.size in (if (mode == TrajectoryRefineMode.CUT) 1..1 else 1..2) && targets.all {
            it.geometryEditable && engine.isVectorTrajectoryVisible(it) && it.nodes.size >= 2 && it.subPaths.isEmpty() &&
                it.applyMode == VectorTrajectoryApplyMode.STROKE && (mode == TrajectoryRefineMode.CUT || !it.closed)
        }
    }

    private fun refinableTrajectory(mode: TrajectoryRefineMode = refineSettings.mode): VectorTrajectoryObject? {
        if (mode.editsTopology) return topologyTargets(mode)?.firstOrNull()
        return engine.selectedVectorTrajectories().singleOrNull()?.takeIf {
        !it.locked && (!it.geometryLocked || mode.editsWidth) && engine.isVectorTrajectoryVisible(it) && it.nodes.size >= (if (mode.editsWidth || mode == TrajectoryRefineMode.PUSH || mode == TrajectoryRefineMode.REDRAW) 2 else 3) &&
            it.subPaths.isEmpty() && (!(mode.editsWidth || mode == TrajectoryRefineMode.REDRAW) || it.applyMode == VectorTrajectoryApplyMode.STROKE) &&
            (mode != TrajectoryRefineMode.REDRAW || !it.closed)
        }
    }

    private fun topologySession(): TrajectoryTopologyEdit? {
        val edit = topology ?: return null
        val selected = topologyTargets(edit.mode)
        if (selected == null || selected.size != edit.trajectories.size || edit.trajectories.any { g -> selected.none { it === g } } || !edit.unchanged()) {
            topology = null
            return null
        }
        return edit
    }

    val hasPendingTopology get() = topologySession()?.let { it.update(); it.ready } == true
    val topologyAppearanceSources get() = topologySession()?.let { it.update(); it.sources } ?: emptyList()
    val topologyAppearanceIndex get() = topologySession()?.appearanceIndex ?: 0
    fun chooseTopologyAppearance(index: Int) {
        topologySession()?.let { it.appearanceIndex = index; it.update(); engine.notifyVectorTrajectoriesChanged() }
    }
    fun finishTopology(confirm: Boolean) {
        val edit = topologySession()
        topology = null
        if (confirm && edit?.ready == true) engine.replaceVectorTrajectoryParts(edit.sources, edit.outputs!!)
        engine.notifyVectorTrajectoriesChanged()
    }

    fun displayTrajectories(trajectory: VectorTrajectoryObject): List<VectorTrajectoryObject> =
        topologySession()?.also { it.update() }?.displayParts(trajectory) ?: listOf(displayTrajectory(trajectory))

    // null means one ordinary trajectory. An empty list means the edit hides it.
    private fun TrajectoryTopologyEdit.displayParts(trajectory: VectorTrajectoryObject): List<VectorTrajectoryObject>? {
        val parts = outputs ?: return null
        if (trajectories.none { it === trajectory }) return null
        return if (sources.first() === trajectory) parts else emptyList()
    }

    // Session validation compares the original nodes. Do it once for the
    // wireframe pass, and avoid allocating a singleton list for every trajectory.
    internal inline fun forEachDisplayTrajectory(draw: (VectorTrajectoryObject, VectorTrajectoryObject) -> Unit) {
        val edit = topologySession()?.also { it.update() }
        val replacement = redrawSession()?.also { it.update() }
        for (i in engine.vectorTrajectories.indices) {
            val stored = engine.vectorTrajectories[i]
            val parts = edit?.displayParts(stored)
            if (parts == null) draw(stored, displayTrajectory(stored, replacement))
            else for (j in parts.indices) draw(stored, parts[j])
        }
    }

    private fun redrawSession(): TrajectoryRedraw? {
        val edit = redraw ?: return null
        if (edit.trajectory !== refinableTrajectory(TrajectoryRefineMode.REDRAW) || !edit.unchanged) {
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
        if (confirm && edit?.ready == true) commitRefinement(edit.trajectory, edit.preview, false)
        engine.notifyVectorTrajectoriesChanged()
    }

    internal fun cancelPendingEdit(): Boolean {
        clearNodeInsertion()
        if (redraw == null && topology == null) return false
        redraw = null
        topology = null
        refineCursor = null
        isDragging = false
        engine.notifyVectorTrajectoriesChanged()
        return true
    }

    private fun finishRefinement(x: Float, y: Float, pressure: Float) {
        refineCursor = null
        if (topology != null) {
            val edit = topologySession() ?: return
            edit.paint(x, y); edit.update(); edit.released = true
            if (!edit.ready) topology = null
            engine.notifyVectorTrajectoriesChanged()
            return
        }
        if (redraw != null) {
            val edit = redrawSession() ?: return
            edit.paint(x, y)
            edit.update()
            edit.released = true
            refineCursor = null
            if (!edit.ready) redraw = null
            engine.notifyVectorTrajectoriesChanged()
            return
        }
        val edit = refinement
        refinement = null
        refineCursor = null
        val trajectory = edit?.trajectory ?: return
        if (trajectory !== refinableTrajectory(edit.mode)) return
        edit.paint(lastX, lastY, x, y, refinePressure, pressure)
        val preview = edit.preview()
        if (preview === trajectory) return
        commitRefinement(trajectory, preview, edit.mode.editsWidth)
    }

    private fun commitRefinement(trajectory: VectorTrajectoryObject, preview: VectorTrajectoryObject, editsWidth: Boolean) {
        val before = engine.beginVectorTrajectoryUndoSnapshot()
        if (!editsWidth) {
            trajectory.nodes.clear()
            trajectory.nodes.addAll(preview.nodes)
            selectedNodeIndices.clear()
            selectedNodeIndex = -1
        }
        trajectory.stroke = preview.stroke
        trajectory.widthProfile = preview.widthProfile
        trajectory.invalidateGeometry(edited = false)
        engine.recordVectorTrajectoryEdit(before)
        engine.notifyVectorTrajectoriesChanged()
    }

    private fun drawEndpoint(x: Float, y: Float, scale: Float) =
        if (continueStroke) findOpenEndpoint(x, y, HandleMetrics.dp(joinRadius, scale)) else null

    fun hover(x: Float, y: Float, scale: Float, exit: Boolean): Boolean {
        if (isDragging) return false
        if (tool == VectorTrajectoryTool.REFINE) {
            val next = if (!exit && !hasPendingRedraw && !hasPendingTopology && refinableTrajectory() != null) x to y else null
            if (refineCursor == next) return false
            refineCursor = next
            return true
        }
        val next = if (exit || tool != VectorTrajectoryTool.DRAW) null else drawEndpoint(x, y, scale)?.let { (g, start) ->
            if (start) g.nodes.first() else g.nodes.last()
        }
        if (candidate === next) return false
        candidate = next
        return true
    }

    var adjustment: TrajectoryStrokeAdjustment? = null
        private set
    var lastSimplification: Float? = null
        private set
    val canRepeatSimplification get() = lastSimplification != null && engine.selectedVectorTrajectories().size == 1 && adjustableTrajectory() != null

    fun repeatSimplification(): Boolean {
        if (!canRepeatSimplification) return false
        onCancel()
        finishAdjustment(false)
        val edit = beginAdjustment() ?: return false
        edit.update(edit.initial.copy(simplification = lastSimplification!!))
        val changed = edit.preview !== edit.trajectory
        finishAdjustment(true)
        return changed
    }

    fun adjustableTrajectory(): VectorTrajectoryObject? {
        val selected = activeTrajectory()
        val trajectory = selected ?: engine.vectorTrajectories.lastOrNull { it.stroke != null }
        return trajectory?.takeIf {
            it.geometryEditable && engine.isVectorTrajectoryVisible(it) && it.nodes.size >= 2 && it.subPaths.isEmpty()
        }
    }

    fun beginAdjustment(): TrajectoryStrokeAdjustment? {
        val trajectory = adjustableTrajectory() ?: return null
        return TrajectoryStrokeAdjustment(trajectory, lastViewScale).also { adjustment = it }
    }

    fun displayTrajectory(trajectory: VectorTrajectoryObject) = displayTrajectory(trajectory, redrawSession()?.also { it.update() })

    private fun displayTrajectory(trajectory: VectorTrajectoryObject, replacement: TrajectoryRedraw?) =
        replacement?.takeIf { it.trajectory === trajectory }?.preview
        ?: refinement?.takeIf { it.trajectory === trajectory }?.preview()
        ?: adjustment?.takeIf { it.trajectory === trajectory }?.preview ?: trajectory

    fun finishAdjustment(confirm: Boolean, useAsDefault: Boolean = false) {
        val edit = adjustment ?: return
        adjustment = null
        val trajectory = edit.trajectory
        if (confirm && trajectory === adjustableTrajectory()) {
            if (useAsDefault) drawSettings = edit.settings
            if (trajectory !== edit.preview) {
                if (edit.settings.simplification > 0f && edit.settings.simplification != edit.initial.simplification)
                    lastSimplification = edit.settings.simplification
                val before = engine.beginVectorTrajectoryUndoSnapshot()
                trajectory.nodes.clear()
                trajectory.nodes.addAll(edit.preview.nodes)
                trajectory.closed = edit.preview.closed
                trajectory.stroke = edit.preview.stroke
                trajectory.invalidateGeometry(edited = false)
                selectedNodeIndices.clear()
                selectedNodeIndex = -1
                engine.recordVectorTrajectoryEdit(before)
            }
        }
        engine.notifyVectorTrajectoriesChanged()
    }

    private fun findOpenEndpoint(x: Float, y: Float, hitR: Float): Pair<VectorTrajectoryObject, Boolean>? {
        var closest: Pair<VectorTrajectoryObject, Boolean>? = null
        var distance = hitR
        for (iTrajectory in engine.vectorTrajectories.lastIndex downTo 0) {
            val g = engine.vectorTrajectories[iTrajectory]
            if (g.closed || !engine.isVectorTrajectoryVisible(g) || !g.geometryEditable || g.nodes.isEmpty()) continue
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

    fun activeTrajectory(): VectorTrajectoryObject? = engine.selectedVectorTrajectory()

    fun finishPen() {
        penTrajectoryId = null
        isDragging = false
        engine.notifyVectorTrajectoriesChanged()
    }

    fun closePen() {
        val g = engine.vectorTrajectories.firstOrNull { it.id == penTrajectoryId } ?: activeTrajectory() ?: return
        if (!g.geometryEditable || !engine.isVectorTrajectoryVisible(g)) return
        if (g.nodes.size >= 2 && !g.closed) {
            val before = engine.beginVectorTrajectoryUndoSnapshot()
            g.closed = true
            g.invalidateGeometry()
            engine.recordVectorTrajectoryEdit(before)
        }
        penTrajectoryId = null
        isDragging = false
        engine.notifyVectorTrajectoriesChanged()
    }

    private fun applyNodeType(trajectory: VectorTrajectoryObject, n: VectorTrajectoryNode, type: VectorTrajectoryNodeType) {
        n.type = type
        if (type == VectorTrajectoryNodeType.LINEAR) {
            n.clearHandles()
        } else {
            if (hypot(n.inX - n.x, n.inY - n.y) < 1f && hypot(n.outX - n.x, n.outY - n.y) < 1f) {
                val contour = trajectory.contours().first { contour -> contour.nodes.any { it === n } }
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

    fun setSelectedNodeType(type: VectorTrajectoryNodeType) {
        val g = activeTrajectory() ?: return
        if (!g.geometryEditable || !engine.isVectorTrajectoryVisible(g)) return
        val all = g.allNodes()
        val targets = if (selectedNodeIndices.isNotEmpty()) selectedNodeIndices.filter { it in all.indices }
        else if (selectedNodeIndex in all.indices) listOf(selectedNodeIndex)
        else emptyList()
        if (targets.isEmpty()) return
        val before = engine.beginVectorTrajectoryUndoSnapshot()
        for (idx in targets) {
            applyNodeType(g, all[idx], type)
        }
        g.invalidateGeometry()
        engine.recordVectorTrajectoryEdit(before)
        engine.notifyVectorTrajectoriesChanged()
    }

    fun selectAllNodes() {
        val g = activeTrajectory() ?: return
        selectedNodeIndices.clear()
        g.allNodes().indices.forEach { selectedNodeIndices.add(it) }
        selectedNodeIndex = selectedNodeIndices.lastOrNull() ?: -1
        engine.notifyVectorTrajectoriesChanged()
    }

    fun clearNodeSelection() {
        clearNodeInsertion()
        selectedNodeIndices.clear()
        selectedNodeIndex = -1
        engine.notifyVectorTrajectoriesChanged()
    }

    fun deleteSelectedNode(): Boolean {
        val g = activeTrajectory() ?: return false
        if (!g.geometryEditable || !engine.isVectorTrajectoryVisible(g)) return false
        val targets = (if (selectedNodeIndices.isNotEmpty()) selectedNodeIndices else listOfNotNull(selectedNodeIndex.takeIf { it >= 0 }))
            .filter { it in g.nodes.indices }
            .sortedDescending()
        if (targets.isEmpty() || g.nodes.size - targets.size < 2) return false
        val before = engine.beginVectorTrajectoryUndoSnapshot()
        targets.forEach { g.nodes.removeAt(it) }
        selectedNodeIndices.clear()
        selectedNodeIndex = g.nodes.lastIndex.coerceAtLeast(0)
        if (selectedNodeIndex in g.nodes.indices) selectedNodeIndices.add(selectedNodeIndex)
        g.invalidateGeometry()
        engine.recordVectorTrajectoryEdit(before)
        engine.notifyVectorTrajectoriesChanged()
        return true
    }

    fun insertMidpointNode(): Boolean {
        val g = activeTrajectory() ?: return false
        if (!g.geometryEditable || !engine.isVectorTrajectoryVisible(g)) return false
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
    private fun splitSegmentAt(g: VectorTrajectoryObject, idx: Int, t: Float, contourIndex: Int = 0): Boolean {
        if (!g.geometryEditable || !engine.isVectorTrajectoryVisible(g)) return false
        val contours = g.contours()
        val contour = contours.getOrNull(contourIndex) ?: return false
        val nodes = contour.nodes
        val n = nodes.size
        if (idx !in 0 until n) return false
        val nextIdx = (idx + 1) % n
        if ((!contour.closed && nextIdx == 0) || t <= 0f || t >= 1f) return false
        val before = engine.beginVectorTrajectoryUndoSnapshot()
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
        val inserted = VectorTrajectoryNode(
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
        engine.recordVectorTrajectoryEdit(before)
        engine.notifyVectorTrajectoriesChanged()
        return true
    }

    private fun clearPendingTrajectorySelection() {
        pendingSelectTrajectoryId = null
        pendingLongPressTrajectoryId = null
        pendingMultiTapToggleId = null
    }

    private fun effectiveTrajectoryAdditive(): Boolean = trajectoryAdditiveSelect || gestureShift

    private fun clearNodeInsertion() {
        lastNodeSegmentTap = null
        pendingNodeInsertion = null
        nodeInsertionPreview = null
    }

    private fun restoreNode(target: VectorTrajectoryNode, base: VectorTrajectoryNode) {
        target.x = base.x
        target.y = base.y
        target.pressure = base.pressure
        target.inX = base.inX
        target.inY = base.inY
        target.outX = base.outX
        target.outY = base.outY
        target.type = base.type
    }

    private fun balanceMovedHandle(node: VectorTrajectoryNode, moved: Int) {
        if (node.type != VectorTrajectoryNodeType.SMOOTH && node.type != VectorTrajectoryNodeType.SYMMETRIC) return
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
        val g = hit.trajectory
        if (!g.geometryEditable || !engine.isVectorTrajectoryVisible(g) || !engine.isVectorTrajectorySelected(g.id)) return false
        val nodes = hit.nodes
        if (hit.count < 2 || nodes.size != hit.count || hit.index !in nodes.indices) return false
        val next = (hit.index + 1) % hit.count
        val a = nodes[hit.index]
        val b = nodes[next]
        if (a === b) return false
        segmentDrag = SegmentDrag(g, nodes, hit.closed, hit.count, hit.index, next, hit.t,
            hit.point.first, hit.point.second, hit.a, hit.b, a, b)
        if (gestureBefore == null) gestureBefore = engine.beginVectorTrajectoryUndoSnapshot()
        nodeDragStarted = true
        isMarqueeSelecting = false
        marqueeRect = null
        marqueeSelectsTrajectories = false
        return true
    }

    private fun applySegmentDrag(x: Float, y: Float) {
        val drag = segmentDrag ?: return
        val g = drag.trajectory
        if (!g.geometryEditable || !engine.isVectorTrajectoryVisible(g) || !engine.isVectorTrajectorySelected(g.id) ||
            drag.nodes.size != drag.count || drag.nodes.getOrNull(drag.index) !== drag.a ||
            drag.nodes.getOrNull(drag.nextIndex) !== drag.b) return
        val a = drag.a
        val b = drag.b
        restoreNode(a, drag.baseA)
        restoreNode(b, drag.baseB)
        val snap = VectorTrajectorySnapSolver.snapPoint(
            drag.grabX + (x - startX), drag.grabY + (y - startY),
            engine, lastViewScale,
            excludeTrajectoryId = g.id,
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
            var moveAnchor = drag.baseA.type == VectorTrajectoryNodeType.LINEAR ||
                drag.baseB.type == VectorTrajectoryNodeType.LINEAR || sum <= 1e-12f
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

        fun checkHandle(node: VectorTrajectoryNode, index: Int, which: Int, hx: Float, hy: Float,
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
    private fun pickNodes(g: VectorTrajectoryObject, x: Float, y: Float, radius: Float, handleRadius: Float): NodePick {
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
                if (n.type != VectorTrajectoryNodeType.LINEAR) {
                    pick.checkHandle(n, index, 1, n.inX, n.inY, x, y, handleRadius)
                    pick.checkHandle(n, index, 2, n.outX, n.outY, x, y, handleRadius)
                }
                index++
            }
        }
        return pick
    }

    private fun nodeSegmentHit(g: VectorTrajectoryObject, x: Float, y: Float, previousPick: NodePick? = null): NodeSegmentHit? {
        if (!showAuxiliaries || nodeAdditiveSelect || effectiveTrajectoryAdditive() || !g.geometryEditable ||
            !engine.isVectorTrajectoryVisible(g)) return null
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
    fun transformTargetNodes(g: VectorTrajectoryObject): List<VectorTrajectoryNode> {
        val all = g.allNodes()
        if (selectedNodeIndices.isNotEmpty()) {
            val sel = selectedNodeIndices.mapNotNull { all.getOrNull(it) }
            if (sel.isNotEmpty()) return sel
        }
        return all
    }

    fun transformTargetBounds(g: VectorTrajectoryObject): RectF {
        if (selectedNodeIndices.isEmpty()) return RectF(g.bounds())
        val targets = transformTargetNodes(g)
        if (targets.size == g.nodes.size + g.subPaths.sumOf { it.nodes.size }) return RectF(g.bounds())
        val minX = targets.minOf { it.x }
        val maxX = targets.maxOf { it.x }
        val minY = targets.minOf { it.y }
        val maxY = targets.maxOf { it.y }
        return RectF(minX, minY, maxX, maxY)
    }

    private fun editableTransformTrajectories(): List<VectorTrajectoryObject> {
        if (engine.selectedVectorTrajectoryIds.size >= 2) {
            return engine.selectedVectorTrajectories().filter {
                it.geometryEditable && engine.isVectorTrajectoryVisible(it) && it.nodes.isNotEmpty()
            }
        }
        return listOfNotNull(activeTrajectory()?.takeIf {
            it.geometryEditable && engine.isVectorTrajectoryVisible(it) && it.nodes.isNotEmpty()
        })
    }

    private fun boundsOfTrajectories(trajectories: List<VectorTrajectoryObject>): RectF? {
        if (trajectories.isEmpty()) return null
        if (trajectories.size == 1) return transformTargetBounds(trajectories[0])
        var left = Float.POSITIVE_INFINITY
        var top = Float.POSITIVE_INFINITY
        var right = Float.NEGATIVE_INFINITY
        var bottom = Float.NEGATIVE_INFINITY
        for (g in trajectories) {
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
        if (isTrajectoryTransformDragging() && transformHandle == 0) {
            val b = transformOrigBounds ?: return null
            return RectF(b.left + appliedDx, b.top + appliedDy, b.right + appliedDx, b.bottom + appliedDy)
        }
        return boundsOfTrajectories(editableTransformTrajectories())
    }

    /** True while geometry moves and appearance previews would rebuild every frame. */
    fun isTrajectoryTransformDragging(): Boolean =
        tool == VectorTrajectoryTool.TRANSFORM && isDragging && nodeDragStarted && !isMarqueeSelecting

    fun isTrajectoryTransformTarget(trajectoryId: String): Boolean =
        isTrajectoryTransformDragging() && trajectoryId in transformExcludeIds

    fun trajectoryTransformOffsetX(trajectoryId: String): Float =
        if (isTrajectoryTransformDragging() && transformHandle == 0 && trajectoryId in transformExcludeIds) appliedDx else 0f

    fun trajectoryTransformOffsetY(trajectoryId: String): Float =
        if (isTrajectoryTransformDragging() && transformHandle == 0 && trajectoryId in transformExcludeIds) appliedDy else 0f

    private fun commitPendingTrajectoryTranslation() {
        if (tool != VectorTrajectoryTool.TRANSFORM || transformHandle != 0 || !gestureMutated) return
        for ((trajectory, nodes) in transformTargets) {
            if (!trajectory.geometryEditable || !engine.isVectorTrajectoryVisible(trajectory.id)) continue
            nodes.forEach { it.move(appliedDx, appliedDy) }
            if (nodes.size == trajectory.nodes.size + trajectory.subPaths.sumOf { it.nodes.size }) {
                trajectory.translateGeometry(appliedDx, appliedDy)
            } else {
                trajectory.invalidateGeometry()
            }
        }
    }

    private fun beginTrajectoryTransform(targets: List<VectorTrajectoryObject>, handle: Int) {
        transformHandle = handle
        transformTargets = targets.map { g ->
            g to if (targets.size == 1) transformTargetNodes(g) else g.allNodes()
        }
        transformExcludeIds = targets.mapTo(HashSet(targets.size * 2)) { it.id }
        transformOrigBounds = boundsOfTrajectories(targets)?.let { RectF(it) }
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
        if (!isDragging || nodeDragStarted || (tool != VectorTrajectoryTool.TRANSFORM && tool != VectorTrajectoryTool.NODES)) {
            return false
        }
        val targetId = pendingLongPressTrajectoryId ?: return false
        clearPendingTrajectorySelection()
        clearNodeInsertion()
        isMarqueeSelecting = false
        marqueeRect = null
        marqueeSelectsTrajectories = false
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
        engine.selectVectorTrajectory(targetId, additive = true)
        selectedNodeIndices.clear()
        selectedNodeIndex = -1
        touchMultiSelectSession = engine.selectedVectorTrajectoryIds.size >= 2
        engine.notifyVectorTrajectoriesChanged()
        return true
    }

    fun onDown(x: Float, y: Float, pressure: Float, viewScale: Float, isDirectTouch: Boolean = false,
        eventTime: Long = System.nanoTime() / 1_000_000, shiftPressed: Boolean = false) {
        if (tool == VectorTrajectoryTool.REFINE && (hasPendingRedraw || hasPendingTopology)) return
        lastViewScale = viewScale.coerceAtLeast(0.1f)
        val hitR = HandleMetrics.handleDp(HandleMetrics.NODE_HIT_DP, viewScale)
        gestureHitRadius = hitR
        nodeDragSlop = HandleMetrics.dp(4f, viewScale)
        startX = x; startY = y; lastX = x; lastY = y
        appliedDx = 0f; appliedDy = 0f
        activeSnapLines = emptyList()
        isDragging = true
        nodeDragStarted = false
        prevPenTrajectoryId = penTrajectoryId
        gestureMutated = false
        gestureBefore = null
        gestureShift = shiftPressed
        pendingNodeTypeCycle = -1
        clearPendingTrajectorySelection()
        isMarqueeSelecting = false
        marqueeRect = null
        marqueeSelectsTrajectories = false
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
            VectorTrajectoryTool.REFINE -> {
                val trajectory = refinableTrajectory()
                refineCursor = if (trajectory != null) x to y else null
                refinePressure = pressure
                topology = if (refineSettings.mode.editsTopology) topologyTargets(refineSettings.mode)?.let {
                    TrajectoryTopologyEdit(refineSettings.mode, it, HandleMetrics.dp(refineSettings.radius, viewScale),
                        HandleMetrics.dp(4f, viewScale), x, y)
                } else null
                redraw = if (refineSettings.mode == TrajectoryRefineMode.REDRAW) trajectory?.let {
                    TrajectoryRedraw(it, HandleMetrics.dp(refineSettings.radius, viewScale), HandleMetrics.dp(1f, viewScale),
                        drawSettings, x, y).also { edit -> edit.paint(x, y) }
                } else null
                refinement = if (refineSettings.mode == TrajectoryRefineMode.REDRAW || refineSettings.mode.editsTopology) null
                    else trajectory?.let { TrajectoryRefinement(it, refineSettings, viewScale) }
                refinement?.paint(x, y, x, y, pressure, pressure)
            }
            VectorTrajectoryTool.PEN -> {
                var trajectory = engine.vectorTrajectories.firstOrNull { it.id == penTrajectoryId }
                if (trajectory != null && (!trajectory.geometryEditable || !engine.isVectorTrajectoryVisible(trajectory.id))) {
                    penTrajectoryId = null
                    trajectory = null
                }
                if (trajectory != null) {
                    val nodes = trajectory.nodes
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
                    if (hitNode == closingIndex && trajectory.nodes.size >= 2) {
                        val before = engine.beginVectorTrajectoryUndoSnapshot()
                        trajectory.closed = true
                        trajectory.invalidateGeometry()
                        penTrajectoryId = null
                        isDragging = false
                        engine.selectVectorTrajectory(trajectory.id)
                        engine.recordVectorTrajectoryEdit(before)
                        return
                    } else if (hitNode != null) {
                        selectedNodeIndex = hitNode
                        isDragging = false
                        engine.notifyVectorTrajectoriesChanged()
                        return
                    }
                }
                if (trajectory == null) {
                    val existing = findOpenEndpoint(x, y, hitR)
                    if (existing != null) {
                        val (found, atStart) = existing
                        penTrajectoryId = found.id
                        penFromStart = atStart
                        engine.selectVectorTrajectory(found.id)
                        selectedNodeIndex = if (atStart) 0 else found.nodes.lastIndex
                        isDragging = false
                        gestureBefore = null
                        engine.notifyVectorTrajectoriesChanged()
                        return
                    }
                    gestureBefore = engine.beginVectorTrajectoryUndoSnapshot()
                    trajectory = VectorTrajectoryObject(
                        name = "Caneta ${engine.vectorTrajectories.size + 1}",
                        closed = false,
                        nodes = mutableListOf(),
                    )
                    engine.vectorTrajectories.add(trajectory)
                    engine.selectVectorTrajectory(trajectory.id)
                    penTrajectoryId = trajectory.id
                } else {
                    gestureBefore = engine.beginVectorTrajectoryUndoSnapshot()
                }
                val prevAnchor = if (penFromStart) trajectory.nodes.firstOrNull() else trajectory.nodes.lastOrNull()
                val snap = VectorTrajectorySnapSolver.snapPoint(
                    x, y, engine, lastViewScale,
                    excludeTrajectoryId = trajectory.id,
                    originX = prevAnchor?.x,
                    originY = prevAnchor?.y,
                )
                activeSnapLines = snap.lines
                selectedNodeIndex = if (penFromStart) 0 else trajectory.nodes.size
                val node = VectorTrajectoryNode(snap.x, snap.y, pressure.coerceIn(0.1f, 1f))
                val widthLength = trajectory.widthProfile?.let { trajectory.contourLength() }
                if (trajectory.stroke != null && prevAnchor != null) {
                    val extension = TrajectorySamples(listOf(TrajectorySample(prevAnchor.x, prevAnchor.y, prevAnchor.pressure, 0),
                        TrajectorySample(node.x, node.y, node.pressure, 1)))
                    trajectory.stroke = trajectory.continuedStroke(extension, penFromStart, trajectory.stroke!!.settings, pen = true)
                }
                trajectory.nodes.add(selectedNodeIndex, node)
                trajectory.invalidateGeometry()
                if (widthLength != null) trajectory.widthProfile = trajectory.widthProfile?.extended(widthLength,
                    (trajectory.contourLength() - widthLength).coerceAtLeast(0f), penFromStart)
                gestureMutated = true
                engine.notifyVectorTrajectoriesChanged()
            }

            VectorTrajectoryTool.NODES -> {
                activeHandle = -1
                pendingAdditiveToggleNode = -1
                isMarqueeSelecting = false
                marqueeRect = null
                marqueeSelectsTrajectories = false
                val cur = activeTrajectory()
                var nodePick: NodePick? = null
                val singleSelected = cur != null && engine.selectedVectorTrajectoryIds.size <= 1
                if (singleSelected && showAuxiliaries && cur != null && cur.geometryEditable && engine.isVectorTrajectoryVisible(cur)) {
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
                    marqueeSelectsTrajectories = cur == null || engine.selectedVectorTrajectoryIds.size != 1 || trajectoryAdditiveSelect
                    val hit = if (singleSelected) cur?.let { nodeSegmentHit(it, x, y, nodePick) } else null
                    val insertionHit = if (hit != null && previousSegmentTap != null &&
                        previousSegmentTap.hit.trajectory === cur &&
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
                        if (!touchMultiSelectSession && !effectiveTrajectoryAdditive()) {
                            val hitTrajectory = hitTestTrajectory(x, y, hitR)
                            if (hitTrajectory != null && !(engine.selectedVectorTrajectoryIds.size == 1 && hitTrajectory.id == engine.selectedVectorTrajectoryId)) {
                                pendingLongPressTrajectoryId = hitTrajectory.id
                            }
                        }
                    }
                    marqueeRect = if (showAuxiliaries && (hit == null || insertionHit != null)) RectF(x, y, x, y) else null
                }
                engine.notifyVectorTrajectoriesChanged()
            }

            VectorTrajectoryTool.TRANSFORM -> {
                transformHandle = -1
                val additiveTrajectory = effectiveTrajectoryAdditive()
                if (additiveTrajectory) {
                    val hit = hitTestTrajectory(x, y, hitR)
                    if (hit != null) {
                        engine.selectVectorTrajectory(hit.id, additive = true)
                        selectedNodeIndices.clear()
                        selectedNodeIndex = -1
                        if (engine.selectedVectorTrajectoryIds.size <= 1) touchMultiSelectSession = false
                        engine.notifyVectorTrajectoriesChanged()
                        isDragging = false
                        return
                    }
                    isMarqueeSelecting = true
                    marqueeSelectsTrajectories = true
                    marqueeRect = if (showAuxiliaries) RectF(x, y, x, y) else null
                    engine.notifyVectorTrajectoriesChanged()
                    return
                }
                val editableSelected = editableTransformTrajectories()
                val selectionBounds = boundsOfTrajectories(editableSelected)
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
                        beginTrajectoryTransform(editableSelected, 5)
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
                            beginTrajectoryTransform(editableSelected, hitCorner)
                        }
                    }
                    if (transformHandle == 5) {
                        transformPivotX = selectionBounds.centerX()
                        transformPivotY = selectionBounds.centerY()
                        transformStartAngle = atan2(y - transformPivotY, x - transformPivotX)
                    }
                }
                if (transformHandle < 0) {
                    val hit = hitTestTrajectory(x, y, hitR)
                    if (hit != null) {
                        val hitSelected = engine.isVectorTrajectorySelected(hit.id)
                        val isSoleSelected = engine.selectedVectorTrajectoryIds.size == 1 && hit.id == engine.selectedVectorTrajectoryId
                        if (!touchMultiSelectSession && !isSoleSelected) {
                            pendingLongPressTrajectoryId = hit.id
                        }
                        if (hitSelected) {
                            if (touchMultiSelectSession) pendingMultiTapToggleId = hit.id
                            if (editableSelected.isNotEmpty()) {
                                beginTrajectoryTransform(editableSelected, 0)
                            } else {
                                isDragging = false
                            }
                        } else if (touchMultiSelectSession) {
                            pendingMultiTapToggleId = hit.id
                        } else {
                            // Defer replacing selection until drag starts or tap finishes so long-press can add.
                            pendingSelectTrajectoryId = hit.id
                        }
                    } else if (showAuxiliaries && selectionBounds != null &&
                        (editableSelected.size >= 2 || selectedNodeIndices.size >= 2) &&
                        selectionBounds.contains(x, y)
                    ) {
                        beginTrajectoryTransform(editableSelected, 0)
                    } else {
                        isMarqueeSelecting = true
                        marqueeSelectsTrajectories = true
                        marqueeRect = if (showAuxiliaries) RectF(x, y, x, y) else null
                    }
                }
                engine.notifyVectorTrajectoriesChanged()
            }

            VectorTrajectoryTool.DRAW -> {
                samples.clear()
                downTime = eventTime
                gestureSettings = drawSettings
                val ep = drawEndpoint(x, y, viewScale)
                candidate = null
                val first = if (ep != null) {
                    continuingTrajectoryId = ep.first.id
                    continuingFromStart = ep.second
                    val anchor = if (ep.second) ep.first.nodes.first() else ep.first.nodes.last()
                    candidate = anchor
                    ep.first.stroke?.let { gestureSettings = gestureSettings.copy(dynamics = it.settings.dynamics) }
                    TrajectorySample(x, y, pressure, 0L, anchor.x, anchor.y)
                } else {
                    continuingTrajectoryId = null
                    continuingFromStart = false
                    val snap = VectorTrajectorySnapSolver.snapPoint(x, y, engine, lastViewScale)
                    activeSnapLines = snap.lines
                    TrajectorySample(x, y, pressure, 0L, snap.x.takeIf { it != x }, snap.y.takeIf { it != y })
                }
                samples.add(first)
                dwellAnchor = first
                val node = first.stabilized(null, 0f)
                stabilized = node
                draftTrajectory = VectorTrajectoryObject(name = "Traço", closed = gestureSettings.closed,
                    nodes = mutableListOf(node))
                updateCloseTarget(eventTime)
            }

            VectorTrajectoryTool.LINE, VectorTrajectoryTool.RECT, VectorTrajectoryTool.ELLIPSE,
            VectorTrajectoryTool.POLYGON, VectorTrajectoryTool.STAR -> {
                val snap = VectorTrajectorySnapSolver.snapPoint(x, y, engine, lastViewScale)
                startX = snap.x; startY = snap.y
                activeSnapLines = snap.lines
                draftTrajectory = buildShapeTrajectory(snap.x, snap.y)
            }

            VectorTrajectoryTool.NONE -> Unit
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
            VectorTrajectoryTool.NODES, VectorTrajectoryTool.PEN -> {
                val pen = tool == VectorTrajectoryTool.PEN
                val segment = if (!pen) segmentDrag else null
                if (!pen && segment == null && (activeHandle < 0 || selectedNodeIndices.size > 1)) return false
                val g = (if (pen) engine.vectorTrajectories.firstOrNull { it.id == penTrajectoryId } else activeTrajectory())
                    ?: return false
                if (!engine.isVectorTrajectorySelected(g.id)) return false // dashed paths can change phase downstream
                if (segment != null) {
                    if (segment.trajectory !== g || segment.nodes.size != segment.count ||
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
            VectorTrajectoryTool.TRANSFORM -> {
                // The first drag frame switches to dragPath and may change selection.
                if (!nodeDragStarted || transformHandle != 0 || selectedNodeIndices.isNotEmpty() ||
                    transformTargets.any { it.first.nodes.size < 2 || it.first.subPaths.isNotEmpty() }) return false
                val b = transformOrigBounds ?: return false
                val arm = HandleMetrics.dp(28f * HandleMetrics.rotOffsetScale, lastViewScale)
                out.set(b.left + appliedDx, b.top + appliedDy - arm, b.right + appliedDx, b.bottom + appliedDy)
            }
            VectorTrajectoryTool.DRAW -> {
                val draft = draftTrajectory ?: return false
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
        if ((tool == VectorTrajectoryTool.NODES || tool == VectorTrajectoryTool.TRANSFORM) &&
            hypot(x - startX, y - startY) >= nodeDragSlop
        ) {
            nodeTapMoved = true
            pendingLongPressTrajectoryId = null
            if (tool == VectorTrajectoryTool.NODES) clearNodeInsertion()
        }
        val dx = x - lastX
        val dy = y - lastY

        when (tool) {
            VectorTrajectoryTool.REFINE -> {
                topologySession()?.let { it.paint(x, y); refineCursor = x to y }
                redrawSession()?.let { it.paint(x, y); refineCursor = x to y }
                refinement?.let {
                    it.paint(lastX, lastY, x, y, refinePressure, pressure)
                    refineCursor = x to y
                    refinePressure = pressure
                }
            }
            VectorTrajectoryTool.PEN -> {
                val g = engine.vectorTrajectories.firstOrNull { it.id == penTrajectoryId } ?: return
                if (!g.geometryEditable || !engine.isVectorTrajectoryVisible(g)) return
                val n = (if (penFromStart) g.nodes.firstOrNull() else g.nodes.lastOrNull()) ?: return
                val snap = VectorTrajectorySnapSolver.snapPoint(
                    x, y, engine, lastViewScale,
                    excludeTrajectoryId = g.id,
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

            VectorTrajectoryTool.NODES -> {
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
                    val g = activeTrajectory() ?: return
                    if (!g.geometryEditable || !engine.isVectorTrajectoryVisible(g) || selectedNodeIndex < 0) return
                    val n = g.nodeAt(selectedNodeIndex) ?: return
                    if (gestureBefore == null) gestureBefore = engine.beginVectorTrajectoryUndoSnapshot()
                    var geometryTranslated = false
                    when (activeHandle) {
                        1 -> {
                            val snap = VectorTrajectorySnapSolver.snapPoint(
                                x, y, engine, lastViewScale,
                                excludeTrajectoryId = g.id,
                                originX = n.x,
                                originY = n.y,
                            )
                            activeSnapLines = snap.lines
                            n.inX = snap.x; n.inY = snap.y
                            n.balanceHandles(1)
                        }
                        2 -> {
                            val snap = VectorTrajectorySnapSolver.snapPoint(
                                x, y, engine, lastViewScale,
                                excludeTrajectoryId = g.id,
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
                            val snap = VectorTrajectorySnapSolver.snapPoint(
                                targetX, targetY, engine, lastViewScale,
                                excludeTrajectoryId = g.id,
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

            VectorTrajectoryTool.TRANSFORM -> {
                if (isMarqueeSelecting) {
                    if (marqueeRect != null) marqueeRect = RectF(
                        min(startX, x), min(startY, y),
                        max(startX, x), max(startY, y),
                    )
                } else {
                    if (!nodeDragStarted) {
                        if (hypot(x - startX, y - startY) < nodeDragSlop) return
                        val deferredId = pendingSelectTrajectoryId
                        if (deferredId != null) {
                            clearPendingTrajectorySelection()
                            val target = engine.vectorTrajectories.firstOrNull {
                                it.id == deferredId && engine.isVectorTrajectoryVisible(it) && !it.locked
                            } ?: return
                            engine.selectVectorTrajectory(target.id)
                            touchMultiSelectSession = false
                            if (!target.geometryEditable || target.nodes.isEmpty()) {
                                isDragging = false
                                return
                            }
                            beginTrajectoryTransform(listOf(target), 0)
                        } else if (transformHandle < 0) {
                            return
                        }
                        clearPendingTrajectorySelection()
                        nodeDragStarted = true
                    }
                    activeTransforms.clear()
                    val activeEntries = transformTargets.filterTo(activeTransforms) { (g, _) ->
                        g.geometryEditable && engine.isVectorTrajectoryVisible(g)
                    }
                    if (activeEntries.isEmpty()) return
                    if (gestureBefore == null) gestureBefore = engine.beginVectorTrajectoryUndoSnapshot()
                    when (transformHandle) {
                        0 -> {
                            val origB = transformOrigBounds
                            if (origB != null) {
                                val snap = VectorTrajectorySnapSolver.snapBoundsDelta(
                                    origB, x - startX, y - startY,
                                    engine, lastViewScale,
                                    excludeTrajectoryIds = transformExcludeIds,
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
                            val cfg = engine.trajectorySnapConfig
                            val targetAngleRad = if (cfg.snapEnabled && cfg.snapAngle) {
                                val deg = Math.toDegrees(transformAccumAngleRad.toDouble()).toFloat()
                                Math.toRadians(VectorTrajectorySnapSolver.snapAngle(deg, cfg.snapAngleStepDeg).toDouble()).toFloat()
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
                            val snap = VectorTrajectorySnapSolver.snapPoint(
                                cornerX + (x - startX), cornerY + (y - startY),
                                engine, lastViewScale,
                                excludeTrajectoryIds = transformExcludeIds,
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

            VectorTrajectoryTool.DRAW -> {
                val draft = draftTrajectory ?: return
                val node = recordSample(x, y, pressure, eventTime).stabilized(stabilized, gestureSettings.stabilization)
                stabilized = node
                val prev = draft.nodes.last()
                if (hypot(node.x - prev.x, node.y - prev.y) >= 3f) {
                    draft.appendDraftNode(node)
                }
                updateCloseTarget(eventTime)
            }

            VectorTrajectoryTool.LINE, VectorTrajectoryTool.RECT, VectorTrajectoryTool.ELLIPSE,
            VectorTrajectoryTool.POLYGON, VectorTrajectoryTool.STAR -> {
                val snap = VectorTrajectorySnapSolver.snapPoint(
                    x, y, engine, lastViewScale,
                    originX = startX,
                    originY = startY,
                )
                activeSnapLines = snap.lines
                draftTrajectory = buildShapeTrajectory(snap.x, snap.y)
            }

            VectorTrajectoryTool.NONE -> Unit
        }
        lastX = x; lastY = y
    }

    private fun recordSample(x: Float, y: Float, pressure: Float, eventTime: Long): TrajectorySample {
        val snap = if (engine.trajectorySnapConfig.anyPointSnapActive())
            VectorTrajectorySnapSolver.snapPoint(x, y, engine, lastViewScale, continuingTrajectoryId) else null
        activeSnapLines = snap?.lines.orEmpty()
        return TrajectorySample(x, y, pressure, max(samples.last().ms, eventTime - downTime),
            snap?.x?.takeIf { snap.lines.any { it.axis == RulerTrajectoryAxis.VERTICAL } },
            snap?.y?.takeIf { snap.lines.any { it.axis == RulerTrajectoryAxis.HORIZONTAL } }).also { sample ->
            samples.add(sample)
            // Compare raw input to a fixed anchor so small, cumulative motion resets the dwell too.
            val anchor = dwellAnchor
            if (anchor == null || hypot(x - anchor.x, y - anchor.y) > HandleMetrics.dp(DWELL_SLOP_DP, lastViewScale)) {
                dwellAnchor = sample
            }
        }
    }

    private fun buildStroke(eventTime: Long): VectorTrajectoryObject? {
        if (samples.size < 2 || samples.none { hypot(it.x - startX, it.y - startY) > .01f }) return null
        val radiusScale = dwellScale(eventTime)
        val source = TrajectorySamples(samples.toList())
        val fitted = source.fit(gestureSettings, lastViewScale)
        if (fitted.size < 2) return null
        val id = continuingTrajectoryId ?: run {
            val snapped = gestureSettings.autoClose(fitted, lastViewScale, radiusScale)
            val settings = if (snapped != null) gestureSettings.copy(closed = true) else gestureSettings
            return draftTrajectory?.copy(name = "Traço ${engine.vectorTrajectories.size + 1}",
                nodes = snapped ?: fitted, closed = settings.closed,
                stroke = TrajectoryStroke(source, settings.copy(dynamics = TrajectoryDynamics())))
        }
        val target = engine.vectorTrajectories.firstOrNull { it.id == id && !it.closed && it.geometryEditable && engine.isVectorTrajectoryVisible(it) } ?: return null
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
            stroke = target.continuedStroke(source, continuingFromStart, settings.copy(dynamics = TrajectoryDynamics())))
        target.widthProfile?.let {
            val oldLength = target.contourLength()
            result.widthProfile = it.extended(oldLength, (result.contourLength() - oldLength).coerceAtLeast(0f), continuingFromStart)
        }
        return result
    }

    private fun updateCloseTarget(eventTime: Long) {
        val draft = checkNotNull(draftTrajectory)
        val id = continuingTrajectoryId
        closeTarget = if (id == null) {
            draft.nodes.firstOrNull()?.takeIf { draft.nodes.size >= 3 }
        } else {
            val target = engine.vectorTrajectories.firstOrNull {
                it.id == id && !it.closed && it.geometryEditable && engine.isVectorTrajectoryVisible(it)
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
        continuingTrajectoryId = null
        continuingFromStart = false
        candidate = null
        closeTarget = null
        closeRadius = 0f
        dwellAnchor = null
        samples.clear()
        stabilized = null
        draftTrajectory = null
    }

    fun onUp(x: Float, y: Float, pressure: Float? = null, eventTime: Long = System.nanoTime() / 1_000_000) {
        if (!isDragging) return
        if ((tool == VectorTrajectoryTool.NODES || tool == VectorTrajectoryTool.TRANSFORM) &&
            (x != lastX || y != lastY) && (gestureMutated || hypot(x - startX, y - startY) >= nodeDragSlop)) {
            onMove(x, y, 1f)
        }
        isDragging = false
        commitPendingTrajectoryTranslation()

        when (tool) {
            VectorTrajectoryTool.REFINE -> finishRefinement(x, y, pressure ?: refinePressure)
            VectorTrajectoryTool.DRAW -> {
                val target = continuingTrajectoryId?.let { id -> engine.vectorTrajectories.firstOrNull { it.id == id } }
                if (samples.isEmpty()) return
                recordSample(x, y, pressure ?: samples.last().pressure, eventTime)
                val result = buildStroke(eventTime)
                clearStroke()
                if (result != null) {
                    result.stroke?.settings?.simplification?.takeIf { it > 0f }?.let { lastSimplification = it }
                    if (target != null) {
                        val before = engine.beginVectorTrajectoryUndoSnapshot()
                        target.stroke = result.stroke
                        target.widthProfile = result.widthProfile
                        target.nodes.clear()
                        target.nodes.addAll(result.nodes)
                        target.closed = result.closed
                        target.invalidateGeometry(edited = false)
                        engine.selectVectorTrajectory(target.id)
                        engine.recordVectorTrajectoryEdit(before)
                    } else engine.addVectorTrajectory(result)
                }
            }

            VectorTrajectoryTool.LINE, VectorTrajectoryTool.RECT, VectorTrajectoryTool.ELLIPSE,
            VectorTrajectoryTool.POLYGON, VectorTrajectoryTool.STAR -> {
                val snap = VectorTrajectorySnapSolver.snapPoint(
                    x, y, engine, lastViewScale,
                    originX = startX,
                    originY = startY,
                )
                if (hypot(snap.x - startX, snap.y - startY) >= 4f) {
                    val g = buildShapeTrajectory(snap.x, snap.y)
                    if (g != null) engine.addVectorTrajectory(g)
                }
                draftTrajectory = null
            }

            VectorTrajectoryTool.TRANSFORM -> {
                if (isMarqueeSelecting) {
                    val box = marqueeRect
                    isMarqueeSelecting = false
                    marqueeRect = null
                    marqueeSelectsTrajectories = false
                    val additive = effectiveTrajectoryAdditive()
                    if (box != null && (box.width() >= 6f || box.height() >= 6f)) {
                        val found = trajectoriesInMarquee(box)
                        engine.selectVectorTrajectories(found.map { it.id }, additive = additive)
                        if (!additive) touchMultiSelectSession = false
                    } else if (!additive) {
                        engine.selectVectorTrajectory(null)
                        touchMultiSelectSession = false
                    }
                    engine.notifyVectorTrajectoriesChanged()
                } else if (pendingMultiTapToggleId != null && !gestureMutated && !nodeDragStarted) {
                    engine.selectVectorTrajectory(pendingMultiTapToggleId, additive = true)
                    if (engine.selectedVectorTrajectoryIds.size <= 1) touchMultiSelectSession = false
                    engine.notifyVectorTrajectoriesChanged()
                } else if (pendingSelectTrajectoryId != null && !gestureMutated && !nodeDragStarted) {
                    engine.selectVectorTrajectory(pendingSelectTrajectoryId)
                    touchMultiSelectSession = false
                    engine.notifyVectorTrajectoriesChanged()
                }
            }

            VectorTrajectoryTool.NODES -> {
                if (isMarqueeSelecting) {
                    val box = marqueeRect
                    val selectTrajectories = marqueeSelectsTrajectories
                    val additiveTrajectory = effectiveTrajectoryAdditive()
                    isMarqueeSelecting = false
                    marqueeRect = null
                    marqueeSelectsTrajectories = false
                    val tapped = !nodeTapMoved && hypot(x - startX, y - startY) < nodeDragSlop &&
                        eventTime - nodeTapDownTime in 0L..350L
                    val insertion = pendingNodeInsertion
                    val releaseHit = if (insertion != null && tapped) activeTrajectory()?.let { nodeSegmentHit(it, x, y) } else null
                    val inserted = insertion != null && tapped && insertion.unchanged() &&
                        activeTrajectory() === insertion.trajectory && releaseHit != null &&
                        releaseHit.contourIndex == insertion.contourIndex &&
                        releaseHit.index == insertion.index &&
                        splitSegmentAt(insertion.trajectory, insertion.index, insertion.t, insertion.contourIndex)
                    clearNodeInsertion()
                    if (!inserted && box != null && (box.width() >= 6f || box.height() >= 6f)) {
                        if (selectTrajectories) {
                            val found = trajectoriesInMarquee(box)
                            engine.selectVectorTrajectories(found.map { it.id }, additive = additiveTrajectory)
                            if (!additiveTrajectory) touchMultiSelectSession = false
                        } else {
                            val cur = activeTrajectory()
                            if (cur != null && cur.geometryEditable && engine.isVectorTrajectoryVisible(cur)) {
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
                        val hit = hitTestTrajectory(x, y, gestureHitRadius)
                        if (hit != null) {
                            val additive = additiveTrajectory || touchMultiSelectSession
                            engine.selectVectorTrajectory(hit.id, additive = additive)
                            if (engine.selectedVectorTrajectoryIds.size <= 1) touchMultiSelectSession = false
                            selectedNodeIndices.clear()
                            selectedNodeIndex = -1
                        } else if (!nodeAdditiveSelect && !additiveTrajectory) {
                            engine.selectVectorTrajectory(null)
                            touchMultiSelectSession = false
                            selectedNodeIndices.clear()
                            selectedNodeIndex = -1
                        }
                        if (tapped) {
                            activeTrajectory()?.let { trajectory ->
                                nodeSegmentHit(trajectory, x, y)?.let { hit ->
                                    lastNodeSegmentTap = NodeSegmentTap(hit, x, y, nodeTapDownTime, nodeTapDirectTouch)
                                }
                            }
                        }
                    }
                    engine.notifyVectorTrajectoriesChanged()
                } else if (pendingAdditiveToggleNode >= 0 && !gestureMutated) {
                    selectedNodeIndices.remove(pendingAdditiveToggleNode)
                    selectedNodeIndex = selectedNodeIndices.lastOrNull() ?: -1
                    engine.notifyVectorTrajectoriesChanged()
                } else if (pendingNodeTypeCycle >= 0 && !gestureMutated && !nodeDragStarted && activeHandle == 0 &&
                    selectedNodeIndex == pendingNodeTypeCycle && selectedNodeIndices.size == 1 &&
                    pendingNodeTypeCycle in selectedNodeIndices && hypot(x - startX, y - startY) <= nodeDragSlop) {
                    val trajectory = activeTrajectory()
                    val node = trajectory?.nodeAt(pendingNodeTypeCycle)
                    if (trajectory != null && engine.isVectorTrajectoryVisible(trajectory.id) && trajectory.geometryEditable && node != null) {
                        gestureBefore = engine.beginVectorTrajectoryUndoSnapshot()
                        val types = VectorTrajectoryNodeType.entries
                        applyNodeType(trajectory, node, types[(node.type.ordinal + 1) % types.size])
                        trajectory.invalidateGeometry()
                        gestureMutated = true
                        engine.notifyVectorTrajectoriesChanged()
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
            engine.recordVectorTrajectoryEdit(before)
            engine.notifyVectorTrajectoriesChanged()
        }
        gestureBefore = null
        gestureMutated = false
        gestureShift = false
        pendingSegmentDrag = null
        segmentDrag = null
        clearPendingTrajectorySelection()
        isMarqueeSelecting = false
        marqueeRect = null
        marqueeSelectsTrajectories = false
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
        clearPendingTrajectorySelection()
        pendingSegmentDrag = null
        segmentDrag = null
        refinement = null
        redraw = null
        topology = null
        refineCursor = null
        val before = gestureBefore
        if (before != null && gestureMutated) {
            engine.vectorTrajectories.clear()
            before.trajectories.forEach { snap -> engine.vectorTrajectories.add(snap.deepCopy()) }
            engine.selectedVectorTrajectoryIds.clear()
            engine.selectedVectorTrajectoryIds.addAll(before.selectedIds)
            engine.selectedVectorTrajectoryId = before.selectedId
            if (tool == VectorTrajectoryTool.PEN) {
                penTrajectoryId = prevPenTrajectoryId
            }
            engine.notifyVectorTrajectoriesChanged()
        }
        isDragging = false
        nodeDragStarted = false
        isMarqueeSelecting = false
        marqueeRect = null
        marqueeSelectsTrajectories = false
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

    private fun buildShapeTrajectory(x: Float, y: Float): VectorTrajectoryObject? {
        val idx = engine.vectorTrajectories.size + 1
        val cx = (startX + x) * 0.5f
        val cy = (startY + y) * 0.5f
        val w = abs(x - startX)
        val h = abs(y - startY)
        val r = hypot(x - startX, y - startY)
        return when (tool) {
            VectorTrajectoryTool.LINE -> VectorTrajectoryObject(
                name = "Linha $idx",
                closed = false,
                shapeConfig = TrajectoryShapeConfig(TrajectoryShapeKind.LINE, cx, cy, x-startX, y-startY),
                nodes = mutableListOf(VectorTrajectoryNode(startX, startY), VectorTrajectoryNode(x, y)),
            )
            VectorTrajectoryTool.RECT -> VectorTrajectoryObject.rectangle(cx, cy, max(4f, w), max(4f, h), "Retângulo $idx")
            VectorTrajectoryTool.ELLIPSE -> VectorTrajectoryObject.ellipse(cx, cy, max(2f, w * 0.5f), max(2f, h * 0.5f), "Elipse $idx")
            VectorTrajectoryTool.POLYGON -> VectorTrajectoryObject.polygon(startX, startY, max(4f, r), 6, "Polígono $idx")
            VectorTrajectoryTool.STAR -> VectorTrajectoryObject.star(startX, startY, max(6f, r), max(3f, r * 0.45f), 5, "Estrela $idx")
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

    private fun trajectoriesInMarquee(box: RectF): List<VectorTrajectoryObject> {
        if (!showAuxiliaries) return emptyList()
        return engine.vectorTrajectories.filter { g ->
            if (!engine.isVectorTrajectoryVisible(g) || g.locked || g.nodes.isEmpty()) return@filter false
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

    private fun hitTestTrajectory(x: Float, y: Float, hitR: Float): VectorTrajectoryObject? {
        if (!showAuxiliaries) return null
        for (iTrajectory in engine.vectorTrajectories.lastIndex downTo 0) {
            val g = engine.vectorTrajectories[iTrajectory]
            if (g.locked || !engine.isVectorTrajectoryVisible(g)) continue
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
        return null
    }
}
