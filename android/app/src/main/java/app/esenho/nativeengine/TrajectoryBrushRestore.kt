package app.esenho.nativeengine

import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

/** Keep the editor metadata with JS code so deleted brushes remain editable. */
internal fun BrushModel.trajectoryJsDefinition(): String = JSONObject()
    .put("category", category).put("minRadius", minRadius).put("maxRadius", maxRadius)
    .put("params", JSONArray().also { array -> params.forEach { param ->
        array.put(JSONObject().put("id", param.id).put("name", param.name).put("label", param.label)
            .put("min", param.min).put("max", param.max).put("default", param.defaultVal)
            .put("unit", param.unit).put("type", param.type).put("options", JSONArray(param.options))
            .put("group", param.group).put("hidden", param.hidden))
    } })
    .put("editor", JSONObject().put("groups", JSONArray().also { array -> editor.groups.forEach { group ->
        array.put(JSONObject().put("id", group.id).put("label", group.label).put("controls", JSONArray(group.controls)))
    } }))
    .put("presets", JSONObject(editor.presets.toString())).toString()

fun TrajectoryAppearance.canUseAsCurrentBrush(engine: EsenhoEngine): Boolean = hasBrush &&
    if (engineId.startsWith("js:")) jsCode.isNotBlank() else engine.brushCatalog.any { it.id == engineId }

/** Restore brush settings; rendering and geometry options continue to belong to the trajectory. */
fun TrajectoryAppearance.useAsCurrentBrush(engine: EsenhoEngine): Boolean = restoreBrush(engine)

internal fun TrajectoryAppearance.restoreBrush(
    engine: EsenhoEngine,
    identity: BrushPresetModel? = null,
    trajectoryId: String? = null,
): Boolean {
    if (!canUseAsCurrentBrush(engine)) return false
    return engine.withoutTrajectoryToolSync {
        val common = JSONObject()
        listOf(1, 2, 4, 5, 19, 20).forEach { common.put(it.toString(), params[it]) }
        val state = if (engineId == "parametric") null else JSONObject()
            .put("size", params[1]).put("opacity", params[2] / 100.0).put("liveParams", common)
            .put("shape", shape).put("texture", texture)
            .put("parameters", JSONObject().also { values -> pluginParams.forEach { (id, value) -> values.put(id, value) } })
        val presetId = identity?.id ?: if (trajectoryId != null) "trajectory_tool:$trajectoryId" else "trajectory_snapshot_${UUID.randomUUID()}"
        val preset = BrushPresetModel(
            id = presetId,
            name = identity?.name ?: name,
            desc = identity?.desc.orEmpty(),
            category = identity?.category ?: "Trajetória",
            isCustom = identity?.isCustom ?: true,
            color = identity?.color.orEmpty(),
            engine = engineId,
            shape = shape,
            texture = texture,
            customShapeAsset = customShape,
            customTextureAsset = customTexture,
            size = params[1],
            opacity = params[2],
            hardness = params[3],
            flow = params[4],
            spacing = params[5],
            eraser = if (isEraser) 1 else 0,
            pluginState = state,
            dynamicConfig = JSONObject().put("pressure_min", pressureMin).put("pressure_max", pressureMax)
                .put("pressure_curve", pressureCurve),
            curveBindings = curves.map { it.first },
            brushSnapshot = toJson(),
        )
        val script = if (!engineId.startsWith("js:")) null else {
            // Older projects only captured values. Rebuild usable controls from those
            // values and curve ranges when the original declaration is unavailable.
            val definition = if (jsDefinition.isNotBlank()) JSONObject(jsDefinition) else JSONObject()
                .put("params", JSONArray().also { array -> pluginParams.forEachIndexed { index, (id, value) ->
                    val target = curves.firstOrNull { it.first.target.id == 10000 + index }?.first?.target
                    array.put(JSONObject().put("id", id).put("name", target?.name ?: id)
                        .put("min", target?.min?.toInt() ?: minOf(0, value))
                        .put("max", target?.max?.toInt() ?: maxOf(100, value, 1)).put("default", value))
                } })
            JsProceduralBrushDef(
                id = engineId.removePrefix("js:"),
                title = name,
                code = jsCode,
                spacing = jsSpacing,
                params = JSONObject(jsParams).put("\$brush", definition),
            )
        }
        if (!engine.selectCapturedBrush(preset, script)) return@withoutTrajectoryToolSync false
        params.forEachIndexed { id, value ->
            if (id in 1..77 && id !in setOf(14, 18, 35, 36, 37, 38) &&
                (engineId == "parametric" || BrushParameterScope.isCommon(id))) {
                engine.setPresetParam(id, value)
            }
        }
        engine.setPressureResponse(pressureCurve, pressureMin, pressureMax)
        if (identity == null) {
            engine.currentColor = color
            engine.selectSurface(surface, persistPreference = false)
            engine.currentTool = toolMode
        } else {
            identity.color.takeIf { it.startsWith("#") }?.let { saved ->
                runCatching { engine.parseColorHex(saved) }.getOrNull()?.let { engine.currentColor = it }
            }
            engine.currentTool = if (preset.eraser == 1) ToolMode.ERASER else ToolMode.BRUSH
        }
        if (trajectoryId != null) {
            engine.brushCurves.activateTrajectorySnapshot(trajectoryId, curves)
        } else {
            engine.brushCurves.activateSnapshot(checkNotNull(engine.activeBrushId), curves)
        }
        true
    }
}
