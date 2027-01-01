package app.esenho.nativeengine

import java.util.TreeMap
import java.util.UUID
import kotlin.math.*

/** Samples the current pressure and width before changing the stroke's topology. */
private class TrajectoryMaterial(private val trajectory: VectorTrajectoryObject) {
    val curve = TrajectoryCurve(trajectory)
    private val line = trajectory.sampleContours().single()
    private val distances = FloatArray(line.size).also { d ->
        for (i in 1..line.lastIndex) d[i] = d[i - 1] + hypot(line[i].first - line[i - 1].first, line[i].second - line[i - 1].second)
    }
    private val dynamics = trajectory.stroke?.settings?.dynamics ?: TrajectoryDynamics()

    private fun pressure(at: Float): Float {
        val distance = at.coerceIn(0f, 1f) * distances.last()
        val found = distances.binarySearch(distance)
        if (found >= 0) return line[found].third
        val i = (-found - 1).coerceIn(1, line.lastIndex)
        val t = (distance - distances[i - 1]) / (distances[i] - distances[i - 1]).coerceAtLeast(.000001f)
        return line[i - 1].third + (line[i].third - line[i - 1].third) * t
    }

    private fun width(at: Float): Float = (trajectory.widthProfile?.at(at) ?: 1f) *
        if (trajectory.closed) 1f else dynamics.widthAt(if (trajectory.appearance?.reversed == true) 1f - at else at)

    fun fragment(from: Float, to: Float, id: String = trajectory.id): VectorTrajectoryObject {
        val a = curve.distance(from) / curve.length; val b = curve.distance(to) / curve.length
        val result = trajectory.copy(id = id, closed = false, nodes = curve.slice(from, to), stroke = null, widthProfile = null)
        val length = result.contourLength()
        val knots = sortedSetOf(a, b)
        val base = distances.map { it / distances.last() } + (trajectory.widthProfile?.points?.map { it.at } ?: emptyList()) +
            listOf(0f, 1f, .5f, dynamics.startLength, 1f - dynamics.endLength).map {
                if (trajectory.appearance?.reversed == true) 1f - it else it
            }
        for (cycle in 0..1) for (t in base) if (t + cycle > a && t + cycle < b) knots.add(t + cycle)
        fun source(t: Float) = if (t > 1f) t - 1f else t
        val samples = knots.mapIndexed { i, t -> TrajectorySample((t - a) / (b - a) * length, 0f, pressure(source(t)), i.toLong()) }
        val uniform = !trajectory.closed && dynamics.profile == TrajectoryProfile.UNIFORM
        result.stroke = TrajectoryStroke(null, (trajectory.stroke?.settings ?: TrajectoryStrokeSettings()).copy(closed = false,
            dynamics = TrajectoryDynamics(profile = if (uniform) TrajectoryProfile.UNIFORM else TrajectoryProfile.NATURAL)),
            TrajectorySamples(samples), edited = true)
        result.widthProfile = TrajectoryWidthProfile.fromPoints(knots.map { t ->
            TrajectoryWidthPoint(if (t == a) 0f else if (t == b) 1f else (t - a) / (b - a), width(source(t)).coerceIn(0f, 4f))
        }.distinctBy { it.at })
        val measure = TrajectoryCurve(result)
        result.nodes.forEachIndexed { i, n -> n.pressure = pressure(source(a + (b - a) * measure.distance(i.toFloat()) / measure.length)) }
        return result
    }
}

/** Cut/join candidates are kept out of the document until explicit confirmation. */
internal class TrajectoryTopologyEdit(val mode: TrajectoryRefineMode, val trajectories: List<VectorTrajectoryObject>,
    private val radius: Float, private val minimum: Float, x: Float, y: Float) {
    private val snapshots = trajectories.map { it.copy(nodes = it.nodes.mapTo(mutableListOf()) { n -> n.copy() }) }
    private val materials = trajectories.associateWith { TrajectoryMaterial(it) }
    private val splitId = UUID.randomUUID().toString()
    private val startCut = if (mode == TrajectoryRefineMode.CUT) materials.getValue(trajectories.single()).curve.nearest(x, y, radius) else null
    private data class End(val trajectory: VectorTrajectoryObject, val first: Boolean) {
        val node get() = if (first) trajectory.nodes.first() else trajectory.nodes.last()
    }
    private fun endpoint(x: Float, y: Float, allowed: (End) -> Boolean = { true }): End? = trajectories.flatMap {
        listOf(End(it, true), End(it, false))
    }.filter(allowed).minByOrNull { hypot(it.node.x - x, it.node.y - y) }?.takeIf { hypot(it.node.x - x, it.node.y - y) <= radius }
    private val startEnd = if (mode == TrajectoryRefineMode.JOIN) endpoint(x, y) else null
    private var lastX = x
    private var lastY = y
    private var travel = 0f
    private var dirty = true
    var released = false
    var appearanceIndex = 0
        set(value) { field = value.coerceIn(0, trajectories.lastIndex); dirty = true }
    var outputs: List<VectorTrajectoryObject>? = null
        private set
    var removed: VectorTrajectoryObject? = null
        private set
    var connection: VectorTrajectoryObject? = null
        private set
    var sources: List<VectorTrajectoryObject> = trajectories
        private set
    val ready get() = released && outputs != null
    fun unchanged() = trajectories.indices.all { i ->
        val a = trajectories[i]; val b = snapshots[i]
        a.nodes == b.nodes && a.stroke === b.stroke && a.appearance === b.appearance && a.widthProfile === b.widthProfile &&
            a.closed == b.closed && a.name == b.name && a.applyMode == b.applyMode
    }

    fun paint(x: Float, y: Float) {
        if (released || (x == lastX && y == lastY)) return
        travel += hypot(x - lastX, y - lastY)
        lastX = x; lastY = y; dirty = true
    }

    fun update() {
        if (!dirty) return
        dirty = false; outputs = null; removed = null; connection = null
        if (mode == TrajectoryRefineMode.CUT) cut() else join()
    }

    private fun cut() {
        val trajectory = trajectories.single(); val material = materials.getValue(trajectory); val curve = material.curve
        val from = startCut ?: return
        val to = curve.nearest(lastX, lastY, radius) ?: return
        val a = min(from, to); val b = max(from, to)
        val length = curve.distance(b) - curve.distance(a)
        if (curve.length <= .0001f || length < minimum) return
        val kept = mutableListOf<VectorTrajectoryObject>()
        var removeFrom = a; var removeTo = b
        if (trajectory.closed) {
            if (length > curve.length * .5f) {
                if (curve.length - length < minimum) return
                kept.add(material.fragment(a, b))
                removeFrom = b; removeTo = curve.end + a
            } else kept.add(material.fragment(b, curve.end + a))
        } else {
            if (curve.distance(a) > .0001f) kept.add(material.fragment(0f, a))
            if (curve.length - curve.distance(b) > .0001f) kept.add(material.fragment(b, curve.end,
                if (kept.isEmpty()) trajectory.id else splitId).also { if (kept.isNotEmpty()) it.name = "${trajectory.name} · 2" })
        }
        removed = VectorTrajectoryObject(closed = false, nodes = curve.slice(removeFrom, removeTo))
        outputs = kept
    }

    private fun join() {
        if (travel < minimum) return
        val start = startEnd ?: return
        val end = endpoint(lastX, lastY) { if (trajectories.size == 1) it.first != start.first else it.trajectory !== start.trajectory } ?: return
        if (materials.values.any { it.curve.length <= .0001f }) return
        val first = materials.getValue(start.trajectory).let { it.fragment(0f, it.curve.end) }.let { if (start.first) reverse(it) else it }
        val second = if (trajectories.size == 1) null else materials.getValue(end.trajectory).let {
            it.fragment(0f, it.curve.end)
        }.let { if (!end.first) reverse(it) else it }
        sources = if (second == null) listOf(start.trajectory) else listOf(start.trajectory, end.trajectory)
        val owner = if (appearanceIndex == 0 || second == null) first else second
        val a = first.nodes.last(); val b = second?.nodes?.first() ?: first.nodes.first()
        val bridge = hypot(a.x - b.x, a.y - b.y)
        connection = VectorTrajectoryObject(closed = false, nodes = mutableListOf(VectorTrajectoryNode(a.x, a.y), VectorTrajectoryNode(b.x, b.y)))
        val firstLength = first.contourLength(); val secondLength = second?.contourLength() ?: 0f
        val total = firstLength + bridge + secondLength
        if (total <= .0001f) return
        a.outX = a.x; a.outY = a.y; b.inX = b.x; b.inY = b.y
        val nodes = (first.nodes + (second?.nodes ?: emptyList())).toMutableList()
        val width = TreeMap<Float, Float>()
        fun addWidth(part: VectorTrajectoryObject, offset: Float, length: Float) {
            val knots = part.widthProfile?.points ?: listOf(TrajectoryWidthPoint(0f, 1f), TrajectoryWidthPoint(1f, 1f))
            knots.forEach { width[(offset + it.at * length) / total] = it.scale }
        }
        addWidth(first, 0f, firstLength)
        if (second != null) {
            if (bridge < .0001f) {
                val epsilon = min(.001f, min(firstLength, secondLength) * .001f)
                width[(firstLength - epsilon) / total] = first.widthProfile?.at(1f) ?: 1f
            }
            addWidth(second, firstLength + bridge, secondLength)
        } else width[1f] = first.widthProfile?.at(0f) ?: 1f
        val samples = first.stroke!!.source.points.toMutableList()
        if (second != null) samples.addAll(second.stroke!!.source.points.map { it.copy(x = it.x + firstLength + bridge) })
        val stroke = owner.stroke!!.copy(editedSource = TrajectorySamples(samples.mapIndexed { i, p -> p.copy(ms = i.toLong()) }))
        val style = owner.appearance?.let { appearance ->
            if (second != null || !appearance.hasBrush || owner.stroke!!.settings.dynamics.profile != TrajectoryProfile.UNIFORM) appearance
            else appearance.copy(params = appearance.params.toMutableList().apply { set(39, 0) },
                curves = appearance.curves.filter { it.first.target.id != 39 })
        }
        outputs = listOf(first.copy(nodes = nodes, closed = second == null, appearance = style, stroke = stroke,
            widthProfile = TrajectoryWidthProfile.fromPoints(width.map { TrajectoryWidthPoint(it.key, it.value) })))
    }

    private fun reverse(trajectory: VectorTrajectoryObject): VectorTrajectoryObject {
        val length = trajectory.contourLength()
        return trajectory.copy(nodes = trajectory.nodes.asReversed().mapTo(mutableListOf()) { n ->
            n.copy(inX = n.outX, inY = n.outY, outX = n.inX, outY = n.inY)
        }, appearance = trajectory.appearance?.let { it.copy(reversed = !it.reversed) },
            stroke = trajectory.stroke!!.copy(editedSource = TrajectorySamples(trajectory.stroke!!.source.points.asReversed().mapIndexed { i, p ->
                p.copy(x = length - p.x, ms = i.toLong())
            })), widthProfile = trajectory.widthProfile?.let { profile ->
                TrajectoryWidthProfile.fromPoints(profile.points.asReversed().map { TrajectoryWidthPoint(1f - it.at, it.scale) })
            })
    }
}
