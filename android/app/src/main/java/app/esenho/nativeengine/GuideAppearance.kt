package app.esenho.nativeengine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import kotlin.math.*
import org.json.JSONArray
import org.json.JSONObject

internal data class GuidePaintStyle(val mode: VectorGuideApplyMode, val fill: VectorGuideFillConfig,
    val appearance: GuideAppearance)

data class GuideAppearanceChange(val size: Int? = null, val opacity: Int? = null, val flow: Int? = null,
    val color: Int? = null, val enabled: Boolean? = null, val reversed: Boolean? = null, val scaleWidth: Boolean? = null) {
    internal fun apply(style: GuideAppearance, brush: Boolean): GuideAppearance {
        val params = style.params.toMutableList()
        if (brush) size?.let { params[1] = it.coerceIn(1, 100) }
        opacity?.let { params[2] = it.coerceIn(0, 100) }
        if (brush) flow?.let { params[4] = it.coerceIn(0, 100) }
        return style.copy(params = params, color = color ?: style.color, enabled = enabled ?: style.enabled,
            reversed = if (brush) reversed ?: style.reversed else style.reversed,
            scaleWidth = if (brush) scaleWidth ?: style.scaleWidth else style.scaleWidth)
    }
}

// Persist parameter IDs and asset names, never native slots or live preset references.
data class GuideAppearance(
    val name: String, val color: Int, val params: List<Int>, val surface: Int, val seed: Int,
    val shape: String, val texture: String, val customShape: String, val customTexture: String,
    val pressureMin: Int, val pressureMax: Int, val pressureCurve: String,
    val curves: List<Pair<BrushParameterCurve, SavedBrushCurve>>, val enabled: Boolean = true,
    val reversed: Boolean = false, val scaleWidth: Boolean = false, val hasBrush: Boolean = true,
    val engineId: String = "parametric", val pluginParams: List<Pair<String, Int>> = emptyList(),
    val jsCode: String = "", val jsParams: String = "{}", val jsSpacing: Float = .12f,
    val eraser: Boolean = false,
    val jsDefinition: String = "",
) {
    val needsBackdrop get() = hasBrush && (eraser || engineId != "parametric" ||
        hasParamOrCurve(10) || hasParamOrCurve(11) || hasParamOrCurve(34))

    private fun hasParamOrCurve(id: Int): Boolean {
        if ((params.getOrNull(id) ?: 0) > 0) return true
        for (i in curves.indices) if (curves[i].first.target.id == id) return true
        return false
    }
    fun scaled(factor: Float): GuideAppearance {
        if (!hasBrush || !scaleWidth) return this
        val size = (params[1] * factor).roundToInt().coerceIn(1, 100)
        return if (size == params[1]) this else copy(params = params.toMutableList().apply { set(1, size) })
    }

    fun toJson() = JSONObject().put("name", name).put("color", color).put("params", JSONArray(params))
        .put("surface", surface).put("seed", seed).put("enabled", enabled)
        .put("reversed", reversed).put("scaleWidth", scaleWidth).put("hasBrush", hasBrush)
        .put("engine", engineId).put("parameters", JSONArray().also { array -> pluginParams.forEach { (id, value) ->
            array.put(JSONObject().put("id", id).put("value", value))
        } }).put("jsCode", jsCode).put("jsParams", jsParams).put("jsSpacing", jsSpacing.toDouble()).put("eraser", eraser)
        .put("jsDefinition", jsDefinition)
        .put("shape", shape).put("texture", texture).put("customShape", customShape).put("customTexture", customTexture)
        .put("pressureMin", pressureMin).put("pressureMax", pressureMax).put("pressureCurve", pressureCurve)
        .put("curves", JSONArray().also { array -> curves.forEach { (binding, curve) ->
            array.put(binding.toJson().put("curve", curve.toJson()))
        } })

    companion object {
        fun supported(engine: EsenhoEngine) = engine.activeModel != null

        fun solid(engine: EsenhoEngine) = GuideAppearance("Sólido", engine.currentColor, listOf(0, 0, 100),
            0, 0, "", "", "", "", 0, 100, "linear", emptyList(), hasBrush = false)

        fun capture(engine: EsenhoEngine): GuideAppearance? {
            if (!supported(engine)) return null
            val model = engine.activeModel ?: return null
            val preset = engine.brushSettings ?: return null
            val config = preset.dynamicConfig
            val curves = engine.brushCurves.bindings.filter { it.enabled && engine.supportsCurveTarget(it.target) }
                .mapNotNull { b -> engine.brushCurves.curves.find { it.id == b.curveId }?.let { b to it } }
            val params = List(78) {
                when {
                    it == 14 || it == 18 -> 0
                    model.id == "parametric" || BrushParameterScope.isCommon(it) -> engine.getPresetParam(it)
                    // Procedural controls must not inherit settings from the previous brush.
                    it == 3 || it == 7 || it == 17 || it == 21 -> 100
                    else -> 0
                }
            }
            val script = engine.selectedJsBrush
            return GuideAppearance(engine.activeBrushDisplayName, engine.currentColor, params, engine.drawingSurface,
                kotlin.random.Random.nextInt(), preset.shape, preset.texture, preset.customShapeAsset, preset.customTextureAsset,
                config.optInt("pressure_min", 0), config.optInt("pressure_max", 100), config.optString("pressure_curve", "linear"), curves,
                engineId = model.id, pluginParams = model.params.map { it.id to it.currentVal },
                jsCode = script?.code.orEmpty(), jsParams = script?.valuesFor(model)?.toString() ?: "{}",
                jsSpacing = script?.spacing ?: model.spacing,
                eraser = engine.selectedPreset?.eraser == 1 || engine.currentTool == ToolMode.ERASER,
                jsDefinition = if (script != null) model.guideJsDefinition() else "")
        }

        fun fromJson(json: JSONObject): GuideAppearance {
            val params = json.getJSONArray("params")
            val curves = json.optJSONArray("curves") ?: JSONArray()
            val hasBrush = json.optBoolean("hasBrush", true)
            val parameters = json.optJSONArray("parameters") ?: JSONArray()
            return GuideAppearance(json.getString("name"), json.getInt("color"), List(if (hasBrush) 78 else 3) { params.optInt(it) },
                json.optInt("surface").coerceIn(0, 9), json.getInt("seed"), json.optString("shape", "circle"),
                json.optString("texture", "none"), json.optString("customShape"), json.optString("customTexture"),
                json.optInt("pressureMin"), json.optInt("pressureMax", 100), json.optString("pressureCurve", "linear"),
                List(curves.length()) { curves.getJSONObject(it).let { entry ->
                    BrushParameterCurve.fromJson(entry) to SavedBrushCurve.fromJson(entry.getJSONObject("curve"))
                } }, json.optBoolean("enabled", true), json.optBoolean("reversed"), json.optBoolean("scaleWidth"), hasBrush,
                json.optString("engine", "parametric"), List(parameters.length()) { parameters.getJSONObject(it).let { p ->
                    p.getString("id") to p.getInt("value")
                } }, json.optString("jsCode"), json.optString("jsParams", "{}"),
                json.optDouble("jsSpacing", .12).toFloat().coerceIn(.02f, 1f), json.optBoolean("eraser"),
                json.optString("jsDefinition"))
        }
    }
}

internal class GuidePaintImage(val bitmap: Bitmap, val x: Int, val y: Int, val style: GuideAppearance,
    val documentWidth: Int, val documentHeight: Int, val mode: VectorGuideApplyMode, val fill: VectorGuideFillConfig,
    private val changedPixels: ByteArray? = null,
    private val changedOriginX: Int = 0, private val changedOriginY: Int = 0,
    private val changedWidth: Int = bitmap.width, private val changedHeight: Int = bitmap.height) {
    private fun changedAt(bx: Int, by: Int): Boolean {
        val pixels = changedPixels ?: return false
        val cx = bx - changedOriginX
        val cy = by - changedOriginY
        if (cx !in 0 until changedWidth || cy !in 0 until changedHeight) return false
        return pixels[cy * changedWidth + cx].toInt() != 0
    }

    fun containsPaint(px: Float, py: Float, tolerance: Float): Boolean {
        val cx = px - x; val cy = py - y
        val left = floor(cx - tolerance).toInt().coerceAtLeast(0)
        val top = floor(cy - tolerance).toInt().coerceAtLeast(0)
        val right = floor(cx + tolerance).toInt().coerceAtMost(bitmap.width - 1)
        val bottom = floor(cy + tolerance).toInt().coerceAtMost(bitmap.height - 1)
        if (left > right || top > bottom) return false
        if (tolerance == 0f) return if (changedPixels != null) changedAt(left, top)
            else (bitmap.getPixel(left, top) ushr 24 != 0)
        val tolSq = tolerance * tolerance
        val hasChanged = changedPixels != null
        if (hasChanged) {
            for (by in top..bottom) for (bx in left..right) {
                if (!changedAt(bx, by)) continue
                val dx = maxOf(bx - cx, 0f, cx - bx - 1f)
                val dy = maxOf(by - cy, 0f, cy - by - 1f)
                if (dx * dx + dy * dy <= tolSq) return true
            }
            return false
        }
        val width = right - left + 1; val height = bottom - top + 1
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, left, top, width, height)
        for (j in 0 until height) for (i in 0 until width) {
            if (pixels[j * width + i] ushr 24 == 0) continue
            // Distance to the pixel square keeps the tolerance in screen units at high zoom.
            val dx = maxOf(left + i - cx, 0f, cx - left - i - 1f)
            val dy = maxOf(top + j - cy, 0f, cy - top - j - 1f)
            if (dx * dx + dy * dy <= tolSq) return true
        }
        return false
    }
}

private val EMPTY_STRING_ARRAY = emptyArray<String>()
private val GUIDE_CURVE_FLAG_PAIRS = intArrayOf(1, 39, 4, 40, 2, 77)

private fun parsePressureExponent(curve: String): Float =
    curve.toFloatOrNull()?.takeIf { it.isFinite() }?.coerceIn(.05f, 8f) ?: 1f

private fun mappedPressure(pressure: Float, min: Int, max: Int, curve: String, parsedExp: Float): Float {
    val low = min.coerceIn(0, 99) / 100f
    val high = max.coerceIn(min.coerceIn(0, 99) + 1, 100) / 100f
    val p = (((pressure * 1000).roundToInt().coerceIn(1, 1000) / 1000f - low) / (high - low)).coerceIn(0f, 1f)
    val mapped = when (curve) {
        "linear" -> p
        "soft" -> p.pow(.6f)
        "hard" -> p.pow(1.8f)
        "s-curve", "sigmoid" -> p * p * (3 - 2 * p)
        else -> if (parsedExp == 1f) p else p.pow(parsedExp)
    }
    return (mapped * 1000).roundToInt().toFloat()
}

internal fun VectorGuideObject.paintImage(engine: EsenhoEngine, applyToLayer: Boolean = false, backdrop: Bitmap? = null,
    trackChanges: Boolean = false, probeX: Float = Float.NaN, probeY: Float = 0f, probeMargin: Float = 0f): GuidePaintImage? {
    val style = appearance?.takeIf { rendersAppearance } ?: return null
    val hasProbe = trackChanges && !probeX.isNaN()
    var backdropPixels: IntArray? = null
    var diffOriginX = 0
    var diffOriginY = 0
    var diffWidth = 0
    var diffHeight = 0
    if (!applyToLayer && !style.needsBackdrop) cachedPaint?.let {
        if (it.style === style && it.mode == applyMode && it.fill == fillConfig &&
            it.documentWidth == engine.width && it.documentHeight == engine.height) return it
    }
    fun image(bitmap: Bitmap, x: Int, y: Int, ok: Boolean): GuidePaintImage? {
        val changed = if (ok && !applyToLayer) backdropPixels?.let { before ->
            val after = IntArray(before.size)
            bitmap.getPixels(after, 0, diffWidth, diffOriginX, diffOriginY, diffWidth, diffHeight)
            ByteArray(after.size) { if (before[it] != after[it]) 1 else 0 }
        } else null
        if (applyToLayer || !ok) bitmap.recycle()
        if (!ok) return null
        val cw = if (changed != null) diffWidth else bitmap.width
        val ch = if (changed != null) diffHeight else bitmap.height
        return GuidePaintImage(bitmap, x, y, style, engine.width, engine.height, applyMode, fillConfig,
            changed, diffOriginX, diffOriginY, cw, ch).also {
            if (!applyToLayer && !style.needsBackdrop) cachedPaint = it
        }
    }
    fun drawFill(bitmap: Bitmap, x: Int, y: Int, argb: Int) {
        val canvas = Canvas(bitmap)
        canvas.concat(Matrix().apply { postTranslate(-x.toFloat(), -y.toFloat()) })
        canvas.drawPath(toPath(), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = argb })
    }
    if (applyMode == VectorGuideApplyMode.SOLID_FILL) {
        val b = bounds()
        val x = floor(b.left).toInt().coerceAtLeast(0)
        val y = floor(b.top).toInt().coerceAtLeast(0)
        val w = ceil(b.right).toInt().coerceAtMost(engine.width) - x
        val h = ceil(b.bottom).toInt().coerceAtMost(engine.height) - y
        if (w <= 0 || h <= 0) return null
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val alpha = ((style.color ushr 24) * style.params[2].coerceIn(0, 100) + 50) / 100
        drawFill(bitmap, x, y, (style.color and 0xffffff) or (alpha shl 24))
        return image(bitmap, x, y, !applyToLayer || EsenhoNativeBridge.nativeApplyGuideFill(bitmap,
            engine.toNativeColor(style.color), x, y))
    }
    val hatch = applyMode == VectorGuideApplyMode.BRUSH_FILL
    val paths = if (hatch) previewFillLines() else samplePaintContours()
    val lines = paths.filter { it.isNotEmpty() }.map { if (style.reversed) it.asReversed() else it }
    if (lines.isEmpty()) return null
    val params = style.params.toIntArray()
    val pluginValues = style.pluginParams.map { it.second }.toMutableList()
    val inputs = BrushCurveInputs().apply { setCanvasAndColor(engine.width.toFloat(), engine.height.toFloat(), style.color) }
    val points = FloatArray(lines.sumOf { it.size + 1 } * 4)
    val changes = ArrayList<Int>()
    var index = 0
    var maxSize = 1
    var maxScatter = 0
    fun change(id: Int, value: Int) {
        if (id >= 10000) {
            val slot = id - 10000
            if (slot !in pluginValues.indices || (index != 0 && pluginValues[slot] == value)) return
            pluginValues[slot] = value
            changes.add(index); changes.add(id); changes.add(value)
            return
        }
        val v = when (id) {
            1 -> value.coerceIn(1, 100).also { maxSize = max(maxSize, it) }
            8 -> value.coerceIn(0, 200).also { maxScatter = max(maxScatter, it) }
            5, 17 -> value.coerceIn(1, 500)
            else -> value
        }
        if (index != 0 && params[id] == v) return
        params[id] = v
        changes.add(index); changes.add(id); changes.add(v)
    }
    change(18, engine.guideAsset(style.texture, style.customTexture, true))
    change(14, engine.guideAsset(style.shape, style.customShape, false))
    for (id in 1..77) if (id !in 14..15 && id != 18 && id !in 35..38 && id !in 43..49) change(id, params[id])
    pluginValues.toList().forEachIndexed { slot, value -> change(10000 + slot, value) }
    var hasSizeCurve = false
    for (ci in style.curves.indices) {
        if (style.curves[ci].first.target.id == 1) { hasSizeCurve = true; break }
    }
    for (fi in GUIDE_CURVE_FLAG_PAIRS.indices step 2) {
        val targetId = GUIDE_CURVE_FLAG_PAIRS[fi]
        val flagId = GUIDE_CURVE_FLAG_PAIRS[fi + 1]
        var hasTarget = false
        var hasFlag = false
        for (ci in style.curves.indices) {
            val cid = style.curves[ci].first.target.id
            if (cid == targetId) hasTarget = true
            else if (cid == flagId) hasFlag = true
        }
        if (hasTarget && !hasFlag) change(flagId, 0)
    }
    var low = style.pressureMin
    var high = style.pressureMax
    var pressureCurve = style.pressureCurve
    var pressureExp = if (pressureCurve == "linear" || pressureCurve == "soft" || pressureCurve == "hard" ||
        pressureCurve == "s-curve" || pressureCurve == "sigmoid") 1f else parsePressureExponent(pressureCurve)
    val metrics = GuideMetrics(lines)
    val width = stroke?.settings?.dynamics?.takeIf { !hatch && !closed && it.shapesWidth }
    val uniform = width?.profile == GuideProfile.UNIFORM
    val hasWidthAdjust = width != null || (!hatch && widthProfile != null)
    lines.forEachIndexed { lineIndex, line ->
        val path = metrics.path(lineIndex)
        line.forEachIndexed { i, pt ->
            var size = style.params[1]
            if (style.curves.isNotEmpty()) {
                path.at(i, inputs::setGuideMetrics)
                if (i == 0) inputs.begin(pt.x, pt.y, pt.pressure, 0f, 0f, 0.0)
                else inputs.event(pt.x, pt.y, pt.pressure, 0f, 0f, path.lengths[i] / 240.0)
                inputs.dab(pt.x, pt.y)
                for ((binding, curve) in style.curves) {
                    val target = binding.target
                    val id = target.id
                    val base = when (id) {
                        -2001 -> style.pressureMin
                        -2002 -> style.pressureMax
                        in 10000..Int.MAX_VALUE -> style.pluginParams.getOrNull(id - 10000)?.second ?: 0
                        else -> style.params.getOrNull(id) ?: 0
                    }
                    val value = binding.evaluate(inputs, curve, base.toFloat()).roundToInt()
                    val option = target.options.getOrNull(value)
                    when (id) {
                        -2001 -> low = value
                        -2002 -> high = value
                        -2003 -> {
                            val nextCurve = option ?: style.pressureCurve
                            if (nextCurve != pressureCurve) {
                                pressureCurve = nextCurve
                                pressureExp = if (nextCurve == "linear" || nextCurve == "soft" || nextCurve == "hard" ||
                                    nextCurve == "s-curve" || nextCurve == "sigmoid") 1f else parsePressureExponent(nextCurve)
                            }
                        }
                        1 -> size = value
                        -3001 -> if (option != null) change(14, engine.guideAsset(option, "", false))
                        -3002 -> if (option != null) {
                            change(18, engine.guideAsset(option, "", true)); change(13, if (option == "none") 0 else 1)
                        }
                        in 1..13, 16, 17, in 19..34, in 39..42, in 50..77 -> change(id, value)
                        in 10000..Int.MAX_VALUE -> change(id, value)
                    }
                }
            }
            if (uniform) {
                change(39, 0)
            }
            if (lineIndex == 0 && hasWidthAdjust) {
                val t = path.lengths[i] / path.lengths.last().coerceAtLeast(.001f)
                val local = if (hatch) 1f else widthProfile?.at(if (style.reversed) 1f - t else t) ?: 1f
                size = (size * (width?.widthAt(t) ?: 1f) * local).roundToInt()
            }
            if (hasWidthAdjust || hasSizeCurve) change(1, size)
            points[index * 4] = pt.x; points[index * 4 + 1] = pt.y
            points[index * 4 + 2] = mappedPressure(pt.pressure, low, high, pressureCurve, pressureExp)
            points[index * 4 + 3] = if (i == 0) 0f else 1f
            index++
        }
        points.copyInto(points, index * 4, (index - 1) * 4, index * 4)
        points[index++ * 4 + 3] = 2f
    }
    // Plugin kernels can draw beyond the nominal tip radius and use canvas coordinates.
    val fullCanvas = style.engineId != "parametric" || style.needsBackdrop
    val padding = maxSize * (2f + maxScatter / 100f) + 4f
    val x = if (fullCanvas) 0 else floor(metrics.minX - padding).toInt().coerceAtLeast(0)
    val y = if (fullCanvas) 0 else floor(metrics.minY - padding).toInt().coerceAtLeast(0)
    val w = if (fullCanvas) engine.width else ceil(metrics.maxX + padding).toInt().coerceAtMost(engine.width) - x
    val h = if (fullCanvas) engine.height else ceil(metrics.maxY + padding).toInt().coerceAtMost(engine.height) - y
    if (w <= 0 || h <= 0) return null
    for (i in points.indices step 4) {
        points[i] = points[i] - x; points[i + 1] = points[i + 1] - y
    }
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    if (style.needsBackdrop && !applyToLayer) {
        if (backdrop != null) Canvas(bitmap).drawBitmap(backdrop, null,
            android.graphics.RectF(0f, 0f, w.toFloat(), h.toFloat()), null)
        else EsenhoNativeBridge.nativeGuideLayerBitmap(bitmap)
    }
    val clip = hatch && fillConfig.autoClip
    val clipMask = if (clip && style.needsBackdrop) Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
        drawFill(it, x, y, -1)
    } else null
    if (clip && !style.needsBackdrop) drawFill(bitmap, x, y, -1)
    if (style.needsBackdrop && !applyToLayer && trackChanges) {
        if (hasProbe) {
            val left = floor(probeX - x - probeMargin).toInt().coerceAtLeast(0)
            val top = floor(probeY - y - probeMargin).toInt().coerceAtLeast(0)
            val right = floor(probeX - x + probeMargin).toInt().coerceAtMost(w - 1)
            val bottom = floor(probeY - y + probeMargin).toInt().coerceAtMost(h - 1)
            if (left <= right && top <= bottom) {
                diffOriginX = left; diffOriginY = top
                diffWidth = right - left + 1; diffHeight = bottom - top + 1
                backdropPixels = IntArray(diffWidth * diffHeight).also {
                    bitmap.getPixels(it, 0, diffWidth, left, top, diffWidth, diffHeight)
                }
            }
        } else {
            diffOriginX = 0; diffOriginY = 0; diffWidth = w; diffHeight = h
            backdropPixels = IntArray(w * h).also {
                bitmap.getPixels(it, 0, w, 0, 0, w, h)
            }
        }
    }
    val pluginNames = if (style.pluginParams.isEmpty()) EMPTY_STRING_ARRAY else Array(style.pluginParams.size) { style.pluginParams[it].first }
    val ok = try {
        EsenhoNativeBridge.nativeGuideStroke(bitmap, engine.toNativeColor(style.color), style.seed, style.surface,
            style.engineId, style.jsCode.takeIf { it.isNotEmpty() }?.let { "(\n$it\n)" }, style.jsParams, style.jsSpacing,
            pluginNames, points, changes.toIntArray(),
            if (applyToLayer) x else -1, y, clip, style.needsBackdrop, clipMask, style.eraser)
    } finally { clipMask?.recycle() }
    return image(bitmap, x, y, ok)
}
