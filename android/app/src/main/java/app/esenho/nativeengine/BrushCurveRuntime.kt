package app.esenho.nativeengine

import kotlin.math.roundToInt

internal fun BrushParameterCurve.evaluate(inputs: BrushCurveInputs, curve: SavedBrushCurve, base: Float): Float {
    val y = curve.evaluator.valueAt(inputs.value(input, scale, repeat, target.id))
    return if (target.kind == "slider" && base != 0f) {
        (base * (low + (high - low) * y)).coerceIn(target.min, target.max)
    } else {
        BrushResponseCurve.mapOutput(y, low.coerceIn(0f, 1f), high.coerceIn(0f, 1f),
            target.min, target.max, target.kind != "slider")
    }
}

/** Transient modulation writes to the renderer, never to preset/favorite values. */
internal class BrushCurveRuntime(private val engine: EsenhoEngine) {
    private val inputs = BrushCurveInputs()
    private var prepared = emptyList<Pair<BrushParameterCurve, SavedBrushCurve>>()
    private val bases = linkedMapOf<Int, Pair<BrushCurveTarget, Float>>()
    private val values = mutableMapOf<Int, Float>()
    private val intrinsicFlags = mutableMapOf<Int, Int>()
    private val changedTargets = mutableListOf<BrushCurveTarget>()
    private var lastPressure = .85f
    private var lastTiltX = 0
    private var lastTiltY = 0
    private var lastEventAt = 0.0
    val active get() = prepared.isNotEmpty()
    val needsTimeTicks get() = engine.selectedBrush?.id?.startsWith("js:") != true && prepared.any { it.first.input == "time" } &&
        (effective(42, engine.getPresetParam(42)) == 1 || prepared.any { it.first.target.id == 42 && it.first.input == "time" })
    fun effective(id: Int, fallback: Int): Int = values[id]?.roundToInt() ?: fallback

    fun supports(target: BrushCurveTarget): Boolean {
        val brush = engine.selectedBrush
        if (target.id < 0 && target.id !in setOf(-3001, -3002, -2001, -2002, -2003)) return false
        if (target.id == 25) return false
        val name = if (target.id >= 10000) {
            val param = brush?.params?.getOrNull(target.id - 10000) ?: return false
            if (param.hidden) return false
            param.name
        } else ""
        // Contextual controls remain valid curve targets: another binding may
        // enable their tip, texture or paint mode during the same stroke.
        return BrushParameterScope.matches(target.owner, if (target.id >= 10000) target.name else "",
            brush?.id, target.id, name)
    }
    fun base(target: BrushCurveTarget): Float {
        val p = engine.brushSettings
        return when {
            target.id >= 10000 -> engine.selectedBrush?.params?.getOrNull(target.id - 10000)?.currentVal?.toFloat() ?: target.min
            target.id == -3001 -> target.options.indexOf(p?.shape ?: "circle").coerceAtLeast(0).toFloat()
            target.id == -3002 -> target.options.indexOf(p?.texture ?: "none").coerceAtLeast(0).toFloat()
            target.id == -2003 -> target.options.indexOf(p?.dynamicConfig?.optString("pressure_curve", "linear") ?: "linear").coerceAtLeast(0).toFloat()
            target.id == -2001 -> p?.dynamicConfig?.optInt("pressure_min", 0)?.toFloat() ?: 0f
            target.id == -2002 -> p?.dynamicConfig?.optInt("pressure_max", 100)?.toFloat() ?: 100f
            target.id == 1 -> engine.brushSize
            target.id == 2 -> engine.brushOpacity * 100f
            else -> engine.getPresetParam(target.id).toFloat()
        }
    }
    fun begin(x: Float, y: Float, pressure: Float, tiltX: Int, tiltY: Int) {
        end()
        prepared = engine.brushCurves.bindings.filter { it.enabled && supports(it.target) }.mapNotNull { binding ->
            engine.brushCurves.curves.firstOrNull { it.id == binding.curveId }?.let { binding to it }
        }
        if (!active) return
        prepared.forEach { (binding, _) -> bases[binding.target.id] = binding.target to base(binding.target) }
        if (engine.selectedPreset != null && engine.selectedBrush == null) {
            // A response bound directly to size/flow replaces their simple pressure switches.
            listOf(1 to 39, 4 to 40, 2 to 77).forEach { (target, flag) ->
                if (target in bases && flag !in bases) {
                    intrinsicFlags[flag] = engine.getPresetParam(flag)
                    EsenhoNativeBridge.nativeBrushSetParam(flag, 0)
                }
            }
        }
        lastEventAt = System.nanoTime() / 1e9
        inputs.setCanvasAndColor(engine.width.toFloat(), engine.height.toFloat(), engine.currentColor)
        inputs.begin(x, y, pressure, tiltX.toFloat(), tiltY.toFloat(), lastEventAt)
        lastPressure = pressure; lastTiltX = tiltX; lastTiltY = tiltY
    }
    fun setTrajectoryMetrics(
        progress: Float,
        lineIndexNorm: Float,
        totalLength: Float,
        curvature: Float,
        boundsX: Float,
        boundsY: Float,
    ) = inputs.setTrajectoryMetrics(progress, lineIndexNorm, totalLength, curvature, boundsX, boundsY)

    fun clearTrajectoryMetrics() = inputs.clearTrajectoryMetrics()

    fun event(x: Float, y: Float, pressure: Float, tiltX: Int, tiltY: Int) {
        if (!active) return
        lastEventAt = System.nanoTime() / 1e9
        lastPressure = pressure; lastTiltX = tiltX; lastTiltY = tiltY
        inputs.setCanvasAndColor(engine.width.toFloat(), engine.height.toFloat(), engine.currentColor)
        inputs.event(x, y, pressure, tiltX.toFloat(), tiltY.toFloat(), lastEventAt)
    }
    fun tick(x: Float, y: Float): Boolean {
        if (!needsTimeTicks || System.nanoTime() / 1e9 - lastEventAt < .016) return false
        event(x, y, lastPressure, lastTiltX, lastTiltY)
        applyAt(x, y)
        EsenhoNativeBridge.nativeStrokeExt(1, x, y, x, y, engine.nativeCurveStrokeColor(),
            if (engine.currentTool == ToolMode.ERASER) 1 else 0, (lastPressure * 1000).roundToInt(), lastTiltX, lastTiltY)
        return true
    }
    fun applyAt(x: Float, y: Float) {
        if (!active) return
        inputs.setCanvasAndColor(engine.width.toFloat(), engine.height.toFloat(), engine.currentColor)
        inputs.dab(x, y)
        val changed = changedTargets
        changed.clear()
        prepared.forEach { (binding, curve) ->
            val target = binding.target
            val baseVal = bases[target.id]?.second ?: base(target)
            var output = binding.evaluate(inputs, curve, baseVal)
            if (target.id >= 0 && target.id != 1) output = output.roundToInt().toFloat()
            if (values[target.id] != output) {
                values[target.id] = output
                changed += target
            }
        }
        for (i in changed.indices) {
            val target = changed[i]
            send(target, values.getValue(target.id))
        }
        if (changed.any { it.id in -2003..-2001 }) sendPressureMap()
    }
    private fun send(target: BrushCurveTarget, value: Float) {
        val id = target.id
        when {
            id >= 10000 -> engine.selectedBrush?.params?.getOrNull(id - 10000)?.let {
                val bounded = value.roundToInt().coerceIn(it.min, it.max)
                if (engine.selectedBrush?.id?.startsWith("js:") == true) EsenhoNativeBridge.nativeJsBrushSetParam(it.id, bounded)
                else EsenhoNativeBridge.nativeSetBrushParam(id - 10000, bounded)
            }
            id == 5 && engine.selectedBrush?.id?.startsWith("js:") == true ->
                EsenhoNativeBridge.nativeJsBrushSetParam(null, value.roundToInt())
            id == -3001 -> {
                val key = target.options.getOrNull(value.roundToInt()) ?: return
                val slot = EsenhoNativeBridge.nativeSelectShape(key)
                if (slot >= 0) EsenhoNativeBridge.nativeBrushSetParam(14, slot)
            }
            id == -3002 -> {
                val key = target.options.getOrNull(value.roundToInt()) ?: return
                val slot = EsenhoNativeBridge.nativeSelectTexture(key)
                EsenhoNativeBridge.nativeBrushSetParam(18, if (key == "none") -1 else slot)
                EsenhoNativeBridge.nativeBrushSetParam(13, if (key == "none") 0 else 1)
            }
            id in -2003..-2001 -> Unit // Combined pressure map is applied after all outputs.
            id == 1 -> {
                EsenhoNativeBridge.nativeBrushSetSize(value.coerceIn(1f, 100f))
            }
            else -> {
                EsenhoNativeBridge.nativeBrushSetParam(id, value.roundToInt())
                if (id == 2) EsenhoNativeBridge.nativeBrushSetProceduralOpacity((value/100).coerceIn(0f, 1f))
                if (id == 5 && engine.selectedBrush != null) EsenhoNativeBridge.nativeBrushSetProceduralSpacing(value.coerceIn(2f, 100f)/100)
            }
        }
    }
    private fun sendPressureMap() {
        val config = engine.selectedPreset?.dynamicConfig
        val low = (values[-2001]?.roundToInt() ?: config?.optInt("pressure_min", 0) ?: 0).coerceIn(0, 99)
        val high = (values[-2002]?.roundToInt() ?: config?.optInt("pressure_max", 100) ?: 100).coerceIn(low + 1, 100)
        val target = bases[-2003]?.first
        val key = target?.options?.getOrNull(values[-2003]?.roundToInt() ?: -1)
            ?: config?.optString("pressure_curve", "linear") ?: "linear"
        val type = when (key) { "soft" -> 1; "hard" -> 2; "s-curve" -> 3; else -> if (key.toFloatOrNull() != null) 4 else 0 }
        EsenhoNativeBridge.nativeBrushSetPressureMap(low, high, type, key.toFloatOrNull() ?: 1f)
    }
    fun end() {
        if (!active) return
        values.clear()
        bases.values.forEach { (target, value) ->
            when (target.id) {
                -3001 -> EsenhoNativeBridge.nativeBrushSetParam(14, engine.brushSettings?.shapeId ?: 0)
                -3002 -> engine.restoreCurveTexture()
                else -> send(target, value)
            }
        }
        if (bases.keys.any { it in -2003..-2001 }) sendPressureMap()
        intrinsicFlags.forEach { (id, value) -> EsenhoNativeBridge.nativeBrushSetParam(id, value) }
        bases.clear(); intrinsicFlags.clear(); prepared = emptyList()
    }
}
