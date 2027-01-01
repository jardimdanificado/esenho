package app.esenho.nativeengine

import java.util.TreeMap
import java.util.UUID
import kotlin.math.*

/** Samples the current pressure and width before changing the stroke's topology. */
private class StrokeMaterial(private val stroke: EditableStroke) {
    val curve = StrokeCurve(stroke)
    private val line = stroke.sampleContours().single()
    private val distances = FloatArray(line.size).also { d ->
        for (i in 1..line.lastIndex) d[i] = d[i - 1] + hypot(line[i].first - line[i - 1].first, line[i].second - line[i - 1].second)
    }
    private val dynamics = stroke.stroke?.settings?.dynamics ?: StrokeInputDynamics()

    private fun pressure(at: Float): Float {
        val distance = at.coerceIn(0f, 1f) * distances.last()
        val found = distances.binarySearch(distance)
        if (found >= 0) return line[found].third
        val i = (-found - 1).coerceIn(1, line.lastIndex)
        val t = (distance - distances[i - 1]) / (distances[i] - distances[i - 1]).coerceAtLeast(.000001f)
        return line[i - 1].third + (line[i].third - line[i - 1].third) * t
    }

    private fun width(at: Float): Float = (stroke.widthProfile?.at(at) ?: 1f) *
        if (stroke.closed) 1f else dynamics.widthAt(if (stroke.appearance?.reversed == true) 1f - at else at)

    fun fragment(from: Float, to: Float, id: String = stroke.id): EditableStroke {
        val a = curve.distance(from) / curve.length; val b = curve.distance(to) / curve.length
        val result = stroke.copy(id = id, closed = false, nodes = curve.slice(from, to), stroke = null, widthProfile = null)
        val length = result.contourLength()
        val knots = sortedSetOf(a, b)
        val base = distances.map { it / distances.last() } + (stroke.widthProfile?.points?.map { it.at } ?: emptyList()) +
            listOf(0f, 1f, .5f, dynamics.startLength, 1f - dynamics.endLength).map {
                if (stroke.appearance?.reversed == true) 1f - it else it
            }
        for (cycle in 0..1) for (t in base) if (t + cycle > a && t + cycle < b) knots.add(t + cycle)
        fun source(t: Float) = if (t > 1f) t - 1f else t
        val samples = knots.mapIndexed { i, t -> StrokeSample((t - a) / (b - a) * length, 0f, pressure(source(t)), i.toLong()) }
        val uniform = !stroke.closed && dynamics.profile == StrokeWidthCurve.UNIFORM
        result.stroke = StrokeSource(null, (stroke.stroke?.settings ?: StrokeSourceSettings()).copy(closed = false,
            dynamics = StrokeInputDynamics(profile = if (uniform) StrokeWidthCurve.UNIFORM else StrokeWidthCurve.NATURAL)),
            StrokeSamples(samples), edited = true)
        result.widthProfile = StrokeWidthProfile.fromPoints(knots.map { t ->
            StrokeWidthPoint(if (t == a) 0f else if (t == b) 1f else (t - a) / (b - a), width(source(t)).coerceIn(0f, 4f))
        }.distinctBy { it.at })
        val measure = StrokeCurve(result)
        result.nodes.forEachIndexed { i, n -> n.pressure = pressure(source(a + (b - a) * measure.distance(i.toFloat()) / measure.length)) }
        return result
    }
}

/** Cut/join candidates are kept out of the document until explicit confirmation. */
internal class StrokeTopologyEdit(val mode: StrokeRefineMode, val strokes: List<EditableStroke>,
    private val radius: Float, private val minimum: Float, x: Float, y: Float) {
    private val snapshots = strokes.map { it.copy(nodes = it.nodes.mapTo(mutableListOf()) { n -> n.copy() }) }
    private val materials = strokes.associateWith { StrokeMaterial(it) }
    private val splitId = UUID.randomUUID().toString()
    private val startCut = if (mode == StrokeRefineMode.CUT) materials.getValue(strokes.single()).curve.nearest(x, y, radius) else null
    private data class End(val stroke: EditableStroke, val first: Boolean) {
        val node get() = if (first) stroke.nodes.first() else stroke.nodes.last()
    }
    private fun endpoint(x: Float, y: Float, allowed: (End) -> Boolean = { true }): End? = strokes.flatMap {
        listOf(End(it, true), End(it, false))
    }.filter(allowed).minByOrNull { hypot(it.node.x - x, it.node.y - y) }?.takeIf { hypot(it.node.x - x, it.node.y - y) <= radius }
    private val startEnd = if (mode == StrokeRefineMode.JOIN) endpoint(x, y) else null
    private var lastX = x
    private var lastY = y
    private var travel = 0f
    private var dirty = true
    var released = false
    var appearanceIndex = 0
        set(value) { field = value.coerceIn(0, strokes.lastIndex); dirty = true }
    var outputs: List<EditableStroke>? = null
        private set
    var removed: EditableStroke? = null
        private set
    var connection: EditableStroke? = null
        private set
    var sources: List<EditableStroke> = strokes
        private set
    val ready get() = released && outputs != null
    fun unchanged() = strokes.indices.all { i ->
        val a = strokes[i]; val b = snapshots[i]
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
        if (mode == StrokeRefineMode.CUT) cut() else join()
    }

    private fun cut() {
        val stroke = strokes.single(); val material = materials.getValue(stroke); val curve = material.curve
        val from = startCut ?: return
        val to = curve.nearest(lastX, lastY, radius) ?: return
        val a = min(from, to); val b = max(from, to)
        val length = curve.distance(b) - curve.distance(a)
        if (curve.length <= .0001f || length < minimum) return
        val kept = mutableListOf<EditableStroke>()
        var removeFrom = a; var removeTo = b
        if (stroke.closed) {
            if (length > curve.length * .5f) {
                if (curve.length - length < minimum) return
                kept.add(material.fragment(a, b))
                removeFrom = b; removeTo = curve.end + a
            } else kept.add(material.fragment(b, curve.end + a))
        } else {
            if (curve.distance(a) > .0001f) kept.add(material.fragment(0f, a))
            if (curve.length - curve.distance(b) > .0001f) kept.add(material.fragment(b, curve.end,
                if (kept.isEmpty()) stroke.id else splitId).also { if (kept.isNotEmpty()) it.name = "${stroke.name} · 2" })
        }
        removed = EditableStroke(closed = false, nodes = curve.slice(removeFrom, removeTo))
        outputs = kept
    }

    private fun join() {
        if (travel < minimum) return
        val start = startEnd ?: return
        val end = endpoint(lastX, lastY) { if (strokes.size == 1) it.first != start.first else it.stroke !== start.stroke } ?: return
        if (materials.values.any { it.curve.length <= .0001f }) return
        val first = materials.getValue(start.stroke).let { it.fragment(0f, it.curve.end) }.let { if (start.first) reverse(it) else it }
        val second = if (strokes.size == 1) null else materials.getValue(end.stroke).let {
            it.fragment(0f, it.curve.end)
        }.let { if (!end.first) reverse(it) else it }
        sources = if (second == null) listOf(start.stroke) else listOf(start.stroke, end.stroke)
        val owner = if (appearanceIndex == 0 || second == null) first else second
        val a = first.nodes.last(); val b = second?.nodes?.first() ?: first.nodes.first()
        val bridge = hypot(a.x - b.x, a.y - b.y)
        connection = EditableStroke(closed = false, nodes = mutableListOf(StrokeNode(a.x, a.y), StrokeNode(b.x, b.y)))
        val firstLength = first.contourLength(); val secondLength = second?.contourLength() ?: 0f
        val total = firstLength + bridge + secondLength
        if (total <= .0001f) return
        a.outX = a.x; a.outY = a.y; b.inX = b.x; b.inY = b.y
        val nodes = (first.nodes + (second?.nodes ?: emptyList())).toMutableList()
        val width = TreeMap<Float, Float>()
        fun addWidth(part: EditableStroke, offset: Float, length: Float) {
            val knots = part.widthProfile?.points ?: listOf(StrokeWidthPoint(0f, 1f), StrokeWidthPoint(1f, 1f))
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
        val stroke = owner.stroke!!.copy(editedSource = StrokeSamples(samples.mapIndexed { i, p -> p.copy(ms = i.toLong()) }))
        val style = owner.appearance?.let { appearance ->
            if (second != null || !appearance.hasBrush || owner.stroke!!.settings.dynamics.profile != StrokeWidthCurve.UNIFORM) appearance
            else appearance.copy(params = appearance.params.toMutableList().apply { set(39, 0) },
                curves = appearance.curves.filter { it.first.target.id != 39 })
        }
        outputs = listOf(first.copy(nodes = nodes, closed = second == null, appearance = style, stroke = stroke,
            widthProfile = StrokeWidthProfile.fromPoints(width.map { StrokeWidthPoint(it.key, it.value) })))
    }

    private fun reverse(stroke: EditableStroke): EditableStroke {
        val length = stroke.contourLength()
        return stroke.copy(nodes = stroke.nodes.asReversed().mapTo(mutableListOf()) { n ->
            n.copy(inX = n.outX, inY = n.outY, outX = n.inX, outY = n.inY)
        }, appearance = stroke.appearance?.let { it.copy(reversed = !it.reversed) },
            stroke = stroke.stroke!!.copy(editedSource = StrokeSamples(stroke.stroke!!.source.points.asReversed().mapIndexed { i, p ->
                p.copy(x = length - p.x, ms = i.toLong())
            })), widthProfile = stroke.widthProfile?.let { profile ->
                StrokeWidthProfile.fromPoints(profile.points.asReversed().map { StrokeWidthPoint(1f - it.at, it.scale) })
            })
    }
}
