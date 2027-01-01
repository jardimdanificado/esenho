package app.esenho.nativeengine

import kotlin.math.*
import org.json.JSONArray
import org.json.JSONObject

data class TrajectoryStrokeSettings(
    val stabilization: Float = .40f,
    val smoothing: Float = .50f,
    val simplification: Float = .90f,
    val tension: Float = 1f / 6f,
    val manualSpacing: Boolean = false,
    val spacing: Float = 24f,
    val adaptive: Boolean = false,
    val preserveCorners: Boolean = false,
    val correctEnds: Boolean = true,
    val closed: Boolean = false,
    val dynamics: TrajectoryDynamics = TrajectoryDynamics(),
) {
    fun toJson() = JSONObject().put("stabilization", stabilization).put("smoothing", smoothing)
        .put("simplification", simplification).put("tension", tension).put("manualSpacing", manualSpacing)
        .put("spacing", spacing).put("adaptive", adaptive).put("preserveCorners", preserveCorners)
        .put("correctEnds", correctEnds).put("closed", closed)
        .put("dynamics", dynamics.toJson())

    companion object {
        fun fromJson(json: JSONObject): TrajectoryStrokeSettings {
            fun value(key: String, default: Float, low: Float = 0f, high: Float = 1f) =
                json.optDouble(key, default.toDouble()).toFloat().takeIf { it.isFinite() }?.coerceIn(low, high) ?: default
            return TrajectoryStrokeSettings(value("stabilization", .40f, high = .95f), value("smoothing", .50f),
                value("simplification", .90f), value("tension", 1f / 6f, high = .35f), json.optBoolean("manualSpacing"),
                value("spacing", 24f, 4f, 250f), json.optBoolean("adaptive"), json.optBoolean("preserveCorners"),
                json.optBoolean("correctEnds", true), json.optBoolean("closed"),
                json.optJSONObject("dynamics")?.let { TrajectoryDynamics.fromJson(it) } ?: TrajectoryDynamics())
        }
    }
}

/** Auto-close radius in document units. This is independent of path fitting. */
internal fun TrajectoryStrokeSettings.autoCloseDistance(viewScale: Float = 1f): Float =
    HandleMetrics.dp(HandleMetrics.TRAJECTORY_AUTO_CLOSE_DP, viewScale)

internal fun TrajectoryStrokeSettings.shouldAutoClose(
    first: VectorTrajectoryNode,
    last: VectorTrajectoryNode,
    nodeCount: Int,
    viewScale: Float = 1f,
    radiusScale: Float = 1f,
): Boolean {
    val distance = autoCloseDistance(viewScale) * radiusScale
    return !closed && distance > 0f && nodeCount >= 3 &&
        hypot(last.x - first.x, last.y - first.y) <= distance
}

data class TrajectorySample(val x: Float, val y: Float, val pressure: Float, val ms: Long,
    val snapX: Float? = null, val snapY: Float? = null) {
    fun stabilized(previous: VectorTrajectoryNode?, amount: Float): VectorTrajectoryNode {
        val px = snapX ?: previous?.let { x + (it.x - x) * amount } ?: x
        val py = snapY ?: previous?.let { y + (it.y - y) * amount } ?: y
        return VectorTrajectoryNode(px, py, pressure)
    }
}

/**
 * Folds the end of a closed stroke into its first node: the terminal stretch
 * that returns to (or overshoots) the start is dropped together with the seam
 * point itself, instead of leaving a duplicate node at the joint.
 */
internal fun mergeClosedSeam(nodes: MutableList<VectorTrajectoryNode>, tolerance: Float, fromIndex: Int = -1): Boolean {
    if (nodes.size < 4 || tolerance <= 0f) return false
    val first = nodes.first()
    val last = nodes.last()
    if (hypot(last.x - first.x, last.y - first.y) > tolerance) return false
    val searchStart = if (fromIndex >= 0) max(3, fromIndex) else max(3, nodes.size / 2)
    var seam = -1
    var best = tolerance
    for (i in searchStart until nodes.size) {
        val d = hypot(nodes[i].x - first.x, nodes[i].y - first.y)
        if (d <= tolerance && (seam < 0 || d < best)) {
            best = d
            seam = i
        }
    }
    if (seam < 0) return false
    while (nodes.size > seam) nodes.removeAt(nodes.lastIndex)
    return true
}

/**
 * Close the open fit without letting ring smoothing move the snap target.
 * Work in drawing order so a prepend also keeps the original target fixed.
 * A continuation shares nodes with the live trajectory until the edit is committed.
 */
internal fun TrajectoryStrokeSettings.autoClose(
    fitted: List<VectorTrajectoryNode>,
    viewScale: Float,
    radiusScale: Float = 1f,
    existingCount: Int = 0,
    prepend: Boolean = false,
): MutableList<VectorTrajectoryNode>? {
    if (fitted.size < 3 || !shouldAutoClose(fitted.first(), fitted.last(), fitted.size, viewScale, radiusScale)) return null
    val nodes = fitted.mapTo(mutableListOf()) { it.copy() }
    if (prepend) reverseTrajectoryNodes(nodes)
    val first = nodes.first()
    val spacing = HandleMetrics.dp(HandleMetrics.TRAJECTORY_AUTO_CLOSE_SEAM_SPACING_DP, viewScale)
    fun distance(a: VectorTrajectoryNode, b: VectorTrajectoryNode) = hypot(a.x - b.x, a.y - b.y)
    fun side(a: VectorTrajectoryNode, b: VectorTrajectoryNode, p: VectorTrajectoryNode) =
        (b.x - a.x) * (p.y - a.y) - (b.y - a.y) * (p.x - a.x)
    val departure = nodes.indexOfFirst { distance(first, it) >= spacing }
    if (departure < 0) return null
    val second = nodes[departure]

    // A sparse overshoot can pass through the target or cross the departure
    // chord between samples. Keep a distant dwell release unless it does so.
    val radius = autoCloseDistance(viewScale) * radiusScale
    var end = nodes.size
    for (i in nodes.lastIndex downTo max(departure + 2, existingCount)) {
        val a = nodes[i - 1]
        val b = nodes[i]
        if (distance(b, first) > radius) break
        val dx = b.x - a.x
        val dy = b.y - a.y
        val t = (((first.x - a.x) * dx + (first.y - a.y) * dy) /
            (dx * dx + dy * dy).coerceAtLeast(.0001f)).coerceIn(0f, 1f)
        val crossesStart = side(first, second, a) * side(first, second, b) < 0f &&
            side(a, b, first) * side(a, b, second) < 0f
        if (crossesStart || hypot(a.x + t * dx - first.x, a.y + t * dy - first.y) < spacing) end = i
    }
    nodes.subList(end, nodes.size).clear()
    nodes.subList(1, departure).clear()

    // Keep a distinct release point when only its predecessor is too close.
    while (nodes.size >= 3) {
        val last = nodes.last()
        val previous = nodes[nodes.lastIndex - 1]
        when {
            distance(first, last) < spacing -> nodes.removeAt(nodes.lastIndex)
            distance(previous, last) < spacing -> nodes.removeAt(nodes.lastIndex - 1)
            else -> break
        }
    }
    if (nodes.size < 3) return null

    // The implicit closing line uses no handles. Bound both controls of
    // each adjoining cubic by its own chord, including previously edited
    // handles. Discard tangents that point backwards or across the closing
    // line, keeping each cubic on the same side as its non-seam anchor.
    val last = nodes.last()
    first.inX = first.x; first.inY = first.y
    last.outX = last.x; last.outY = last.y
    first.type = VectorTrajectoryNodeType.CORNER
    last.type = VectorTrajectoryNodeType.CORNER
    fun limit(node: VectorTrajectoryNode, neighbor: VectorTrajectoryNode, outgoing: Boolean) {
        val dx = (if (outgoing) node.outX else node.inX) - node.x
        val dy = (if (outgoing) node.outY else node.inY) - node.y
        val forward = dx * (neighbor.x - node.x) + dy * (neighbor.y - node.y)
        val anchorSide = side(first, last, node) + side(first, last, neighbor)
        val controlSide = side(first, last, node) + (last.x - first.x) * dy - (last.y - first.y) * dx
        val scale = if (forward <= 0f || anchorSide * controlSide < 0f) 0f
            else min(1f, .35f * distance(node, neighbor) / hypot(dx, dy))
        if (scale == 1f) return
        val x = node.x + dx * scale
        val y = node.y + dy * scale
        if (outgoing) { node.outX = x; node.outY = y }
        else { node.inX = x; node.inY = y }
    }
    limit(first, nodes[1], true)
    limit(nodes[1], first, false)
    limit(nodes[nodes.lastIndex - 1], last, true)
    limit(last, nodes[nodes.lastIndex - 1], false)
    if (prepend) reverseTrajectoryNodes(nodes)
    return nodes
}

/** Reverses a closed contour in place, swapping incoming/outgoing handles. */
internal fun reverseTrajectoryNodes(nodes: MutableList<VectorTrajectoryNode>) {
    for (n in nodes) {
        val ix = n.inX; val iy = n.inY
        n.inX = n.outX; n.inY = n.outY
        n.outX = ix; n.outY = iy
    }
    nodes.reverse()
}

/** Immutable samples are shared by successive trajectory history snapshots. */
class TrajectorySamples(val points: List<TrajectorySample>) {
    init { require(points.size >= 2) }

    val json by lazy {
        JSONArray().also { array -> points.forEach { p ->
            val row = JSONArray().put(p.x).put(p.y).put(p.pressure).put(p.ms)
            if (p.snapX != null || p.snapY != null) row.put(p.snapX ?: JSONObject.NULL).put(p.snapY ?: JSONObject.NULL)
            array.put(row)
        } }
    }

    private val distances by lazy {
        FloatArray(points.size).also { d ->
            for (i in 1..points.lastIndex) {
                val a = points[i - 1]; val b = points[i]
                d[i] = d[i - 1] + hypot((b.snapX ?: b.x) - (a.snapX ?: a.x), (b.snapY ?: b.y) - (a.snapY ?: a.y))
            }
        }
    }

    // Map by arc length, adding narrow pressure peaks even between two geometry samples.
    fun applyPressure(line: MutableList<Triple<Float, Float, Float>>, dynamics: TrajectoryDynamics = TrajectoryDynamics()) {
        val d = distances
        if (d.last() <= 0f || line.size < 2) return
        val lengths = FloatArray(line.size)
        for (i in 1..line.lastIndex) lengths[i] = lengths[i - 1] +
            hypot(line[i].first - line[i - 1].first, line[i].second - line[i - 1].second)
        if (lengths.last() <= 0f) return
        val values = dynamics.pressures(points, d)
        val out = ArrayList<Triple<Float, Float, Float>>(line.size)
        var j = 1
        var previous = 0f
        line.forEachIndexed { i, pt ->
            val at = lengths[i] / lengths.last() * d.last()
            while (j < points.lastIndex && d[j] < at) {
                val p = values[j]
                if (d[j] > previous && (p - values[j - 1]) * (values[j + 1] - p) < 0f) {
                    val a = line[i - 1]
                    val t = (d[j] - previous) / (at - previous)
                    out.add(Triple(a.first + (pt.first - a.first) * t, a.second + (pt.second - a.second) * t, p))
                }
                j++
            }
            val t = ((at - d[j - 1]) / (d[j] - d[j - 1]).coerceAtLeast(.0001f)).coerceIn(0f, 1f)
            val a = values[j - 1]
            out.add(Triple(pt.first, pt.second, a + (values[j] - a) * t))
            previous = at
        }
        line.clear()
        line.addAll(out)
    }

    fun fit(settings: TrajectoryStrokeSettings, viewScale: Float = 1f): MutableList<VectorTrajectoryNode> {
        val path = mutableListOf<VectorTrajectoryNode>()
        var previous: VectorTrajectoryNode? = null
        points.forEachIndexed { i, p ->
            val last = i == points.lastIndex
            val node = p.stabilized(previous, if (last) 0f else settings.stabilization)
            previous = node
            val anchor = path.lastOrNull()
            if (anchor == null || hypot(node.x - anchor.x, node.y - anchor.y) >= 3f) path.add(node)
            else if (last && path.size > 1) path[path.lastIndex] = node
            else if (last && hypot(node.x - anchor.x, node.y - anchor.y) > .01f) path.add(node)
        }
        if (path.size < 2) return path
        if (settings.closed && path.size >= 3) {
            // Preserve the explicit ring fit's original merge tolerance.
            val explicitSeamTolerance = HandleMetrics.dp(36f, viewScale) * settings.simplification.coerceIn(0f, 1f)
            mergeClosedSeam(path, max(explicitSeamTolerance, 2f))
        }
        val ring = settings.closed && path.size >= 3
        val corners = BooleanArray(path.size)
        val startIndex = if (ring) 0 else 1
        val endIndex = if (ring) path.size else path.lastIndex
        if (settings.preserveCorners) {
            for (i in startIndex until endIndex) {
                val a = path[if (i == 0) path.lastIndex else i - 1]
                val p = path[i]
                val b = path[if (i == path.lastIndex) 0 else i + 1]
                val dot = (p.x - a.x) * (b.x - p.x) + (p.y - a.y) * (b.y - p.y)
                val norm = hypot(p.x - a.x, p.y - a.y) * hypot(b.x - p.x, b.y - p.y)
                corners[i] = dot < .6f * norm
            }
        }
        // These nodes belong only to this fit. Keep the original left neighbor
        // and seam in registers so each pass still reads the previous pass.
        if (settings.smoothing > 0f) repeat(3) {
            val firstX = path.first().x
            val firstY = path.first().y
            var leftX = if (ring) path.last().x else firstX
            var leftY = if (ring) path.last().y else firstY
            for (i in startIndex until endIndex) {
                val p = path[i]
                val x = p.x
                val y = p.y
                if (!corners[i]) {
                    val rightX = if (i == path.lastIndex) firstX else path[i + 1].x
                    val rightY = if (i == path.lastIndex) firstY else path[i + 1].y
                    p.x = x + ((leftX + rightX) * .5f - x) * settings.smoothing * .5f
                    p.y = y + ((leftY + rightY) * .5f - y) * settings.smoothing * .5f
                    p.clearHandles()
                }
                leftX = x
                leftY = y
            }
        }
        val spacing = if (settings.manualSpacing) settings.spacing else 8f
        val keep = corners.copyOf()
        if (ring) {
            val size = path.size
            val anchors = ArrayList<Int>()
            for (i in 0 until size) if (keep[i]) anchors.add(i)
            if (!keep[0]) { keep[0] = true; anchors.add(0) }
            while (anchors.size < min(3, size)) {
                var next = -1
                var nextScore = -1f
                for (i in 0 until size) if (!keep[i]) {
                    var nearest = Float.MAX_VALUE
                    for (a in anchors) {
                        val d = hypot(path[i].x - path[a].x, path[i].y - path[a].y)
                        if (d < nearest) nearest = d
                    }
                    if (nearest > nextScore) { nextScore = nearest; next = i }
                }
                if (next < 0) break
                keep[next] = true
                anchors.add(next)
            }
        } else {
            keep[0] = true
            keep[path.lastIndex] = true
        }
        val forced = keep.copyOf()
        if (!settings.adaptive || settings.manualSpacing) {
            if (ring) {
                var lastIndex = 0
                for (i in 1 until path.size) {
                    val p = path[i]
                    val lastPoint = path[lastIndex]
                    if (keep[i] || hypot(p.x - lastPoint.x, p.y - lastPoint.y) >= spacing) {
                        keep[i] = true
                        lastIndex = i
                    }
                }
                if (lastIndex > 0 && keep[lastIndex] && !forced[lastIndex] &&
                    hypot(path[lastIndex].x - path[0].x, path[lastIndex].y - path[0].y) < spacing) {
                    keep[lastIndex] = false
                }
            } else {
                var last = path.first()
                for (i in 1 until path.lastIndex) {
                    val p = path[i]
                    if (keep[i] || hypot(p.x - last.x, p.y - last.y) >= spacing) {
                        keep[i] = true
                        last = p
                    }
                }
            }
        }
        if (settings.adaptive || settings.simplification > 0f) {
            // Subdivide at the largest perpendicular error between protected anchors.
            val tolerance = if (settings.adaptive) .8f + 12f * settings.simplification else 12f * settings.simplification
            if (ring) {
                val size = path.size
                // The ring is split into arcs between well-separated anchors; the arc crossing the
                // seam uses the real chord between its two anchors instead of the former tiny seam edge.
                val splitAnchors = if (settings.adaptive) keep else forced
                val anchors = (0 until size).filter { splitAnchors[it] }
                for (index in anchors.indices) {
                    val from = anchors[index]
                    val to = if (index + 1 < anchors.size) anchors[index + 1] else anchors[0] + size
                    if (to - from <= 1) continue
                    val sequence = ArrayList<Int>(to - from + 1)
                    for (k in from..to) sequence.add(k % size)
                    val pending = java.util.ArrayDeque<IntRange>()
                    pending.add(0..sequence.lastIndex)
                    while (pending.isNotEmpty()) {
                        val range = pending.removeLast()
                        val a = path[sequence[range.first]]; val b = path[sequence[range.last]]
                        val dx = b.x - a.x; val dy = b.y - a.y
                        val length2 = (dx * dx + dy * dy).coerceAtLeast(.0001f)
                        var best = tolerance
                        var split = -1
                        for (pos in range.first + 1 until range.last) {
                            val idx = sequence[pos]
                            if (!settings.adaptive && !keep[idx]) continue
                            val x = path[idx].x - a.x; val y = path[idx].y - a.y
                            val t = ((x * dx + y * dy) / length2).coerceIn(0f, 1f)
                            val error = hypot(x - dx * t, y - dy * t)
                            if (error > best) { best = error; split = pos }
                        }
                        if (split >= 0) {
                            keep[sequence[split]] = true
                            pending.add(range.first..split)
                            pending.add(split..range.last)
                        } else if (settings.simplification > 0f) {
                            for (pos in range.first + 1 until range.last) keep[sequence[pos]] = false
                        }
                    }
                }
            } else {
                val pending = java.util.ArrayDeque<IntRange>()
                var start = 0
                for (i in 1..path.lastIndex) {
                    if (i == path.lastIndex || corners[i] || (settings.adaptive && keep[i])) {
                        pending.add(start..i)
                        start = i
                    }
                }
                while (pending.isNotEmpty()) {
                    val range = pending.removeLast()
                    val a = path[range.first]; val b = path[range.last]
                    val dx = b.x - a.x; val dy = b.y - a.y
                    val length2 = (dx * dx + dy * dy).coerceAtLeast(.0001f)
                    var best = tolerance
                    var split = -1
                    for (i in range.first + 1 until range.last) {
                        if (!settings.adaptive && !keep[i]) continue
                        val x = path[i].x - a.x; val y = path[i].y - a.y
                        val t = ((x * dx + y * dy) / length2).coerceIn(0f, 1f)
                        val error = hypot(x - dx * t, y - dy * t)
                        if (error > best) { best = error; split = i }
                    }
                    if (split >= 0) {
                        keep[split] = true
                        if (settings.adaptive || settings.simplification > 0f) {
                            pending.add(range.first..split)
                            pending.add(split..range.last)
                        }
                    } else if (settings.simplification > 0f) {
                        for (i in range.first + 1 until range.last) keep[i] = false
                    }
                }
            }
        }
        val indices = path.indices.filter { keep[it] }
        val nodes = indices.mapTo(mutableListOf()) { path[it] }
        nodes.forEachIndexed { i, n ->
            if (settings.tension <= .01f || corners[indices[i]]) return@forEachIndexed
            val loop = ring && nodes.size >= 3
            val a = nodes.getOrNull(i - 1) ?: if (loop) nodes.last() else n
            val b = nodes.getOrNull(i + 1) ?: if (loop) nodes.first() else n
            val dx = (b.x - a.x) * settings.tension; val dy = (b.y - a.y) * settings.tension
            val len = hypot(dx, dy).coerceAtLeast(.001f)
            fun limit(neighbor: VectorTrajectoryNode) = if (loop) {
                min(1f, .5f * hypot(n.x - neighbor.x, n.y - neighbor.y) / len)
            } else if (settings.correctEnds &&
                (neighbor === nodes.first() || neighbor === nodes.last() || n === nodes.first() || n === nodes.last())) {
                min(1f, .5f * hypot(n.x - neighbor.x, n.y - neighbor.y) / len)
            } else 1f
            val before = limit(a); val after = limit(b)
            n.inX = n.x - dx * before; n.inY = n.y - dy * before
            n.outX = n.x + dx * after; n.outY = n.y + dy * after
        }
        return nodes
    }

    companion object {
        fun fromJson(array: JSONArray) = TrajectorySamples(List(array.length()) { i ->
            val row = array.getJSONArray(i)
            fun coordinate(index: Int) = row.getDouble(index).toFloat().also { require(it.isFinite()) }
            TrajectorySample(coordinate(0), coordinate(1), coordinate(2).coerceIn(0f, 1f), row.getLong(3),
                if (row.isNull(4)) null else coordinate(4), if (row.isNull(5)) null else coordinate(5))
        })
    }
}

data class TrajectoryStroke(val original: TrajectorySamples?, val settings: TrajectoryStrokeSettings,
    val editedSource: TrajectorySamples? = null, val edited: Boolean = false,
    val originalSettings: TrajectoryStrokeSettings = settings) {
    val source get() = editedSource ?: requireNotNull(original)

    fun toJson() = JSONObject().put("original", original?.json).put("settings", settings.toJson())
        .put("originalSettings", originalSettings.takeIf { it != settings }?.toJson())
        .put("editedSource", editedSource?.json).put("edited", edited)

    companion object {
        fun fromJson(json: JSONObject): TrajectoryStroke {
            val settings = TrajectoryStrokeSettings.fromJson(json.getJSONObject("settings"))
            val original = json.optJSONArray("original")?.let { TrajectorySamples.fromJson(it) }
            val edited = json.optJSONArray("editedSource")?.let { TrajectorySamples.fromJson(it) }
            require(original != null || edited != null)
            return TrajectoryStroke(original, settings, edited, json.optBoolean("edited"),
                json.optJSONObject("originalSettings")?.let { TrajectoryStrokeSettings.fromJson(it) } ?: settings)
        }
    }
}

internal fun VectorTrajectoryObject.editedSamples(): TrajectorySamples {
    val path = if (closed) copy(closed = false) else this
    return TrajectorySamples(path.sampleContours(rawPressure = true).first().mapIndexed { i, (x, y, pressure) ->
        TrajectorySample(x, y, pressure, i.toLong())
    })
}

internal fun VectorTrajectoryObject.continuedStroke(segment: TrajectorySamples, prepend: Boolean,
    settings: TrajectoryStrokeSettings, pen: Boolean = false): TrajectoryStroke {
    fun join(base: TrajectorySamples): TrajectorySamples {
        val old = base.points
        val added = segment.points
        val duration = added.last().ms
        return TrajectorySamples(if (prepend) {
            added.asReversed().map { it.copy(ms = duration - it.ms) } + old.map { it.copy(ms = it.ms + duration) }
        } else old + added.map { it.copy(ms = it.ms + old.last().ms) })
    }
    val previous = stroke
    val geometry = if (nodes.size >= 2 && (previous == null || previous.edited)) editedSamples() else previous?.source
    val original = if (pen) previous?.original else previous?.original?.let(::join) ?: if (nodes.size == 1) segment else null
    val merged = if (geometry == null || (!pen && geometry === previous?.original)) null else join(geometry)
    return TrajectoryStroke(original, settings, merged, edited = true, originalSettings = previous?.originalSettings ?: settings)
}

class TrajectoryStrokeAdjustment internal constructor(val trajectory: VectorTrajectoryObject, private val viewScale: Float = 1f) {
    private val existing = trajectory.stroke
    private val fromNodes = existing == null || existing.edited
    private val base = if (fromNodes) trajectory.editedSamples() else requireNotNull(existing).source
    // Start adjustments of existing geometry without applying new-stroke corrections again.
    val initial = if (fromNodes) TrajectoryStrokeSettings(stabilization = 0f, smoothing = 0f, simplification = 0f, closed = trajectory.closed,
        dynamics = existing?.settings?.dynamics ?: TrajectoryDynamics())
        else requireNotNull(existing).settings
    val originalSettings = existing?.originalSettings ?: initial
    val canRestore = existing?.original != null && (fromNodes || existing.editedSource != null || originalSettings != initial)
    var settings = initial
        private set
    var restoring = false
        private set
    var preview = trajectory
        private set

    fun update(next: TrajectoryStrokeSettings, restore: Boolean = restoring) {
        settings = next
        restoring = restore && canRestore
        if (!restoring && next == initial) {
            preview = trajectory
            return
        }
        val source = if (restoring) requireNotNull(existing?.original) else base
        if (!restoring && next.copy(dynamics = initial.dynamics) == initial) {
            val stroke = existing?.copy(settings = existing.settings.copy(dynamics = next.dynamics))
                ?: TrajectoryStroke(null, next, base, edited = true)
            preview = trajectory.copy(nodes = trajectory.nodes.toMutableList(), stroke = stroke)
            return
        }
        val fitted = source.fit(next, viewScale)
        if (fitted.size < 2) {
            preview = trajectory
            return
        }
        val snapped = next.autoClose(fitted, viewScale)
        val closedSettings = if (snapped != null) next.copy(closed = true) else next
        val stroke = TrajectoryStroke(existing?.original, closedSettings, source.takeUnless { it === existing?.original },
            originalSettings = originalSettings)
        preview = trajectory.copy(nodes = snapped ?: fitted, closed = closedSettings.closed, stroke = stroke)
    }
}
