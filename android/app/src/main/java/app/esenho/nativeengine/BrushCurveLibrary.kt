package app.esenho.nativeengine

import org.json.JSONArray
import org.json.JSONObject

data class BrushCurveLibraryState(
    val curves: List<SavedBrushCurve> = emptyList(),
    val bindings: Map<String, List<BrushParameterCurve>> = emptyMap(),
) {
    fun toJson(): JSONObject {
        val curvesJson = JSONArray().also { arr -> curves.forEach { arr.put(it.toJson()) } }
        val bindingsJson = JSONObject().also { root -> bindings.forEach { (key, values) ->
            root.put(BrushPresetAliases.canonicalToolId(key), JSONArray().also { arr -> values.forEach { arr.put(it.toJson()) } })
        } }
        return JSONObject().put("version", 1).put("curves", curvesJson).put("bindings", bindingsJson)
    }
    companion object {
        fun fromJson(root: JSONObject): BrushCurveLibraryState {
            val array = root.optJSONArray("curves") ?: JSONArray()
            val curves = (0 until array.length()).mapNotNull {
                runCatching { SavedBrushCurve.fromJson(array.getJSONObject(it)) }.getOrNull()
            }.distinctBy { it.id }
            val raw = root.optJSONObject("bindings") ?: JSONObject()
            val bindings = buildMap {
                val keys = raw.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val canonical = BrushPresetAliases.canonicalToolId(key)
                    if (canonical == key || !containsKey(canonical)) put(canonical, readBrushParameterCurves(raw.optJSONArray(key)))
                }
            }
            return BrushCurveLibraryState(curves, bindings)
        }
    }
}

class BrushCurveLibrary(private val storage: EsenhoStorageManager) {
    private var state = storage.loadBrushCurveLibrary()
    private var builtins = emptyList<SavedBrushCurve>()
    private var activeKey = ""
    private var defaults = emptyList<BrushParameterCurve>()
    private var capturedCurves = emptyList<SavedBrushCurve>()
    private var isStrokeEphemeral = false
    private var ephemeralBindings = emptyList<BrushParameterCurve>()
    internal var onStrokeCurveChanged: ((BrushParameterCurve?, SavedBrushCurve?, Int?) -> Unit)? = null
    val curves: List<SavedBrushCurve> get() = capturedCurves +
        (builtins + state.curves).filterNot { curve -> capturedCurves.any { it.id == curve.id } }
    val bindings: List<BrushParameterCurve> get() = if (isStrokeEphemeral) ephemeralBindings else state.bindings[activeKey] ?: defaults
    var revision: Int = 0
        private set

    fun installBuiltins(array: JSONArray?) {
        builtins = if (array == null) emptyList() else (0 until array.length()).mapNotNull {
            runCatching { SavedBrushCurve.fromJson(array.getJSONObject(it), true) }.getOrNull()
        }
        revision++
    }
    fun activate(toolKey: String, defaults: List<BrushParameterCurve>) {
        activeKey = toolKey
        isStrokeEphemeral = false
        ephemeralBindings = emptyList()
        this.defaults = defaults
        capturedCurves = emptyList()
        revision++
    }
    /** A stroke owns its curves even after the saved library changes. */
    internal fun activateSnapshot(toolKey: String, snapshot: List<Pair<BrushParameterCurve, SavedBrushCurve>>) {
        activate(toolKey, snapshot.map { it.first })
        capturedCurves = snapshot.map { it.second }.distinctBy { it.id }
    }
    /** Ephemeral in-memory curve bindings for the selected stroke; never persisted in global library JSON. */
    internal fun activateStrokeSnapshot(strokeId: String, snapshot: List<Pair<BrushParameterCurve, SavedBrushCurve>>) {
        activeKey = "stroke:$strokeId"
        isStrokeEphemeral = true
        ephemeralBindings = snapshot.map { it.first }
        defaults = ephemeralBindings
        capturedCurves = snapshot.map { it.second }.distinctBy { it.id }
        revision++
    }
    fun save(curve: SavedBrushCurve): Boolean {
        require(!curve.builtin && curve.name.isNotBlank())
        if (curves.any { it.id != curve.id && it.name.equals(curve.name.trim(), true) }) return false
        val trimmed = curve.copy(name = curve.name.trim())
        val next = state.copy(curves = state.curves.filterNot { it.id == curve.id } + trimmed)
        if (!commit(next)) return false
        capturedCurves = capturedCurves.map { if (it.id == curve.id) trimmed else it }
        bindings.filter { it.curveId == trimmed.id }.forEach { binding ->
            onStrokeCurveChanged?.invoke(binding, trimmed, null)
        }
        return true
    }
    fun bind(binding: BrushParameterCurve): Boolean {
        if (activeKey.isBlank()) return false
        val curve = curves.firstOrNull { it.id == binding.curveId } ?: return false
        if (isStrokeEphemeral) {
            ephemeralBindings = ephemeralBindings.filterNot { it.target.id == binding.target.id } + binding
            capturedCurves = (capturedCurves.filterNot { it.id == curve.id } + curve)
            revision++
            onStrokeCurveChanged?.invoke(binding, curve, null)
            return true
        }
        val next = bindings.filterNot { it.target.id == binding.target.id } + binding
        return commit(state.copy(bindings = state.bindings + (activeKey to next))).also { ok ->
            if (ok) onStrokeCurveChanged?.invoke(binding, curve, null)
        }
    }
    fun resetActiveBindings(): Boolean {
        val removedIds = bindings.map { it.target.id }
        if (isStrokeEphemeral) {
            ephemeralBindings = emptyList()
            revision++
            removedIds.forEach { onStrokeCurveChanged?.invoke(null, null, it) }
            return true
        }
        return commit(state.copy(bindings = state.bindings - activeKey)).also { ok ->
            if (ok) removedIds.forEach { onStrokeCurveChanged?.invoke(null, null, it) }
        }
    }
    fun unbind(parameterId: Int): Boolean {
        if (isStrokeEphemeral) {
            ephemeralBindings = ephemeralBindings.filterNot { it.target.id == parameterId }
            revision++
            onStrokeCurveChanged?.invoke(null, null, parameterId)
            return true
        }
        return commit(state.copy(bindings = state.bindings +
            (activeKey to bindings.filterNot { it.target.id == parameterId }))).also { ok ->
            if (ok) onStrokeCurveChanged?.invoke(null, null, parameterId)
        }
    }

    fun delete(curveId: String, presetDefaults: Map<String, List<BrushParameterCurve>>): Boolean {
        if (builtins.any { it.id == curveId }) return false
        val removed = bindings.filter { it.curveId == curveId }.map { it.target.id }
        val all = presetDefaults + state.bindings + if (isStrokeEphemeral) emptyMap() else mapOf(activeKey to bindings)
        val cleaned = all.mapValues { (_, bindings) -> bindings.filterNot { it.curveId == curveId } }
        val next = state.copy(curves = state.curves.filterNot { it.id == curveId }, bindings = cleaned)
        if (!commit(next)) return false
        capturedCurves = capturedCurves.filterNot { it.id == curveId }
        if (isStrokeEphemeral) {
            ephemeralBindings = ephemeralBindings.filterNot { it.curveId == curveId }
        }
        removed.forEach { onStrokeCurveChanged?.invoke(null, null, it) }
        return true
    }
    private fun commit(next: BrushCurveLibraryState): Boolean {
        if (!storage.saveBrushCurveLibrary(next)) return false
        state = next
        revision++
        return true
    }
}
