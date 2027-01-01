package app.esenho.desktop

import app.esenho.nativeengine.*
import org.json.JSONObject

/** Loading a trajectory brush restores its snapshot without polluting document, catalog, curves JSON, or surface prefs. */
internal fun trajectoryBrushRestoreTest(engine: EsenhoEngine) {
    engine.selectVectorTrajectory(null)
    val initialSurface = engine.drawingSurface
    val neutral = engine.presetCatalog.first { it.engine == "parametric" && it.brushSnapshot == null }
    fun verify(style: TrajectoryAppearance) {
        val token = EsenhoNativeBridge.nativePeekUndoToken()
        val layer = engine.activeLayerIndex
        val trajectories = engine.vectorTrajectories.map { it.toJson().toString() }
        val catalog = engine.presetCatalog.map { it.toJson().toString() }
        val scripts = engine.jsBrushCatalog.map { it.toJson().toString() }
        val curveLibrary = engine.storageManager.loadBrushCurveLibrary().toJson().toString()
        val tool = engine.vectorTrajectoryController.tool
        val snapshot = style.toJson().toString()
        check(style.canUseAsCurrentBrush(engine) && style.useAsCurrentBrush(engine))
        val restored = checkNotNull(TrajectoryAppearance.capture(engine)).copy(
            seed = style.seed, reversed = style.reversed, scaleWidth = style.scaleWidth,
        )
        check(restored == style) { "Trajectory brush restore changed ${style.engineId}:\n${style.toJson()}\n${restored.toJson()}" }
        check(engine.currentTool == style.toolMode)
        check(style.toJson().toString() == snapshot && engine.vectorTrajectories.map { it.toJson().toString() } == trajectories)
        check(engine.activeLayerIndex == layer && EsenhoNativeBridge.nativePeekUndoToken() == token)
        check(engine.vectorTrajectoryController.tool == tool)
        check(engine.presetCatalog.map { it.toJson().toString() } == catalog)
        check(engine.jsBrushCatalog.map { it.toJson().toString() } == scripts)
        check(engine.storageManager.loadBrushCurveLibrary().toJson().toString() == curveLibrary)
    }

    engine.selectPreset(BrushPresetModel(
        id = "trajectory-restore-source", name = "Snapshot clássico", desc = "",
        category = "Teste", isCustom = true, shape = "square", texture = "paper", size = 37, opacity = 68,
        flow = 53, spacing = 17, angle = 44, texMode = 1,
    ), restoreFavoriteState = false)
    engine.currentColor = 0x8f19568b.toInt()
    engine.selectSurface(3)
    engine.setPressureResponse("soft", 11, 84)
    engine.setPresetParam(58, 71)
    val curve = SavedBrushCurve("trajectory-restore-detached", "Curva capturada", listOf(0f to .2f, 1f to .8f), "linear")
    val classic = checkNotNull(TrajectoryAppearance.capture(engine)).copy(
        reversed = true, scaleWidth = true,
        curves = listOf(BrushParameterCurve(BrushCurveTarget(1, "Tamanho", 1f, 100f), curve.id) to curve),
    )
    check(engine.brushCurves.curves.none { it.id == curve.id })
    check(engine.selectBrushById("pixel_dither"))
    verify(TrajectoryAppearance.fromJson(classic.toJson()))
    check(engine.selectBrushById("pixel_dither"))
    check(engine.brushCurves.curves.none { it.id == curve.id }) { "Captured curves leaked into another brush" }

    // Ephemeral trajectory curve editing never pollutes global esenho_brush_curves.json.
    val libBefore = engine.storageManager.loadBrushCurveLibrary().toJson().toString()
    val g = engine.addVectorTrajectory(VectorTrajectoryObject(closed = false, appearance = classic,
        nodes = mutableListOf(VectorTrajectoryNode(10f, 10f), VectorTrajectoryNode(100f, 10f))))
    engine.selectVectorTrajectory(null)
    engine.selectSurface(2)
    engine.selectVectorTrajectory(g.id)
    check(engine.drawingSurface == 2) { "Selecting a trajectory changed the editor brush" }
    check(engine.storageManager.loadBrushCurveLibrary().toJson().toString() == libBefore)
    engine.selectVectorTrajectory(null)
    engine.removeVectorTrajectory(g.id)

    check(engine.selectBrushById("pixel_dither"))
    val parameter = engine.activeModel!!.params.first()
    engine.setBrushCustomParam(0, parameter.max)
    engine.brushSize = 23f
    engine.brushOpacity = .47f
    engine.setPresetParam(4, 61)
    val procedural = checkNotNull(TrajectoryAppearance.capture(engine)).withToolMode(ToolMode.ERASER)
    check(engine.selectBrushById("parametric"))
    verify(procedural)

    val script = JsProceduralBrushDef(
        id = "trajectory-restore-js", title = "Snapshot JS", spacing = .18f,
        code = "({renderDab(s,x,y,r,p,a,v,c){s.fillCircle(x,y,r,c,s.params.count/10)}})",
        params = JSONObject("""{"ink":4280539697,"${'$'}brush":{"params":[{"id":"count","name":"Quantidade","label":"Quantidade","min":1,"max":12,"default":3}]}}"""),
    )
    check(engine.saveJsBrush(script) && engine.selectJsBrush(script.id))
    engine.setBrushCustomParam(0, 5)
    engine.brushSize = 29f
    engine.brushOpacity = .72f
    engine.currentColor = 0xffa24b19.toInt()
    val binding = BrushParameterCurve(BrushCurveTarget(10000, "Quantidade", 1f, 12f,
        owner = "wasm:js:${script.id}"), curve.id)
    val js = checkNotNull(TrajectoryAppearance.capture(engine)).copy(curves = listOf(binding to curve))
    check(engine.saveJsBrush(script.copy(code = "({renderDab(){throw Error('Changed source')}})")))
    check(engine.deleteJsBrush(script.id))
    verify(TrajectoryAppearance.fromJson(js.toJson()))
    check(engine.selectedJsBrush!!.code == script.code && engine.selectedJsBrush!!.params.getInt("count") == 5)
    check(engine.activeModel!!.params.single().label == "Quantidade")
    check(engine.brushCurves.curves.first { it.id == curve.id } == curve)

    val legacy = TrajectoryAppearance.fromJson(js.toJson().also { it.remove("jsDefinition") })
    check(engine.selectBrushById("parametric") && legacy.useAsCurrentBrush(engine))
    check(engine.selectedJsBrush!!.code == script.code && engine.selectedJsBrush!!.params.getInt("count") == 5)
    check(engine.activeModel!!.params.single().id == "count")
    val current = checkNotNull(TrajectoryAppearance.capture(engine))
    check(!TrajectoryAppearance.solid(engine).canUseAsCurrentBrush(engine) && !TrajectoryAppearance.solid(engine).useAsCurrentBrush(engine))
    check(!current.copy(engineId = "missing-engine").useAsCurrentBrush(engine))
    check(checkNotNull(TrajectoryAppearance.capture(engine)).copy(seed = current.seed) == current)

    fun currentMatches(expected: TrajectoryAppearance, name: String) {
        val actual = checkNotNull(TrajectoryAppearance.capture(engine))
        check(actual.copy(seed = expected.seed) == expected.copy(
            name = name, reversed = false, scaleWidth = false, surface = engine.drawingSurface,
            color = engine.parseColorHex(checkNotNull(engine.selectedPreset).color),
        )) {
            "Saved trajectory preset changed its captured brush:\n${expected.toJson()}\n${actual.toJson()}"
        }
    }
    fun reloadSaved(id: String): BrushPresetModel {
        val stored = engine.storageManager.loadCustomPresets().single { it.id == id }
        check(stored.brushSnapshot != null)
        check(stored.brushSnapshot!!.optJSONObject("brush_snapshot") == null)
        val copy = stored.editableCopy()
        copy.brushSnapshot!!.put("name", "Changed detached copy")
        check(stored.brushSnapshot!!.getString("name") != "Changed detached copy")
        engine.selectPreset(neutral, restoreFavoriteState = false)
        engine.presetCatalog[engine.presetCatalog.indexOfFirst { it.id == id }] = stored
        engine.selectSurface(2)
        check(engine.selectPresetById(id) && engine.selectedPreset!!.id == id)
        check(engine.drawingSurface == 2)
        return stored
    }
    fun favoriteRoundtrip(id: String) {
        val favorites = engine.storageManager.loadFavoriteBrushes()
        val key = "preset:$id"
        check(engine.storageManager.saveFavoriteBrushes(favorites + key))
        try {
            val catalog = engine.presetCatalog.single { it.id == id }.toJson().toString()
            val stored = engine.storageManager.loadCustomPresets().single { it.id == id }.toJson().toString()
            engine.brushSize = 59f
            engine.setPresetParam(4, 27)
            engine.selectedBrush?.params?.firstOrNull()?.let { p ->
                engine.setBrushCustomParam(0, if (p.currentVal == p.max) p.min else p.max)
            }
            val b = engine.brushCurves.bindings.single().copy(input = "distance", scale = 53f, low = .25f, high = .75f)
            check(engine.brushCurves.bind(b))
            val expected = checkNotNull(TrajectoryAppearance.capture(engine))
            val (owner, state) = checkNotNull(engine.snapshotSelectedFavoriteTool())
            check(owner == key && engine.storageManager.saveFavoriteToolState(owner, state))
            val snapshot = TrajectoryAppearance.fromJson(state.getJSONObject("preset").getJSONObject("brush_snapshot"))
            check(snapshot.copy(seed = expected.seed) == expected)
            engine.selectPreset(neutral, restoreFavoriteState = false)
            check(engine.selectPresetById(id) && engine.selectedPreset!!.id == id)
            currentMatches(expected, expected.name)
            check(engine.brushCurves.bindings.single() == b)
            check(engine.presetCatalog.single { it.id == id }.toJson().toString() == catalog)
            check(engine.storageManager.loadCustomPresets().single { it.id == id }.toJson().toString() == stored)
        } finally {
            check(engine.storageManager.saveFavoriteBrushes(favorites))
        }
    }

    engine.selectPreset(neutral, restoreFavoriteState = false)
    val changedCurve = curve.copy(points = listOf(0f to 1f, 1f to 0f))
    check(engine.brushCurves.save(changedCurve))
    check(classic.useAsCurrentBrush(engine))
    engine.brushSize = 46f
    engine.setPresetParam(4, 42)
    val editedClassic = checkNotNull(TrajectoryAppearance.capture(engine))
    val savedClassic = engine.saveCurrentPresetAsCustom("Preset da trajetória com curva")
    check(engine.selectedPreset!!.id == savedClassic.id)
    currentMatches(editedClassic, savedClassic.name)
    check(engine.storageManager.loadBrushCurveLibrary().curves.single { it.id == curve.id } == changedCurve)
    engine.selectPreset(neutral, restoreFavoriteState = false)
    check(engine.brushCurves.delete(curve.id, emptyMap()))
    reloadSaved(savedClassic.id)
    currentMatches(editedClassic, savedClassic.name)
    check(engine.brushCurves.curves.single { it.id == curve.id } == curve)
    check(engine.storageManager.loadBrushCurveLibrary().curves.none { it.id == curve.id })
    favoriteRoundtrip(savedClassic.id)

    check(js.useAsCurrentBrush(engine))
    engine.brushSize = 41f
    engine.setBrushCustomParam(0, 7)
    val editedJs = checkNotNull(TrajectoryAppearance.capture(engine))
    val savedJs = engine.saveCurrentPresetAsCustom("Preset da trajetória JS")
    check(engine.selectedPreset!!.id == savedJs.id)
    currentMatches(editedJs, savedJs.name)
    check(engine.saveJsBrush(script.copy(code = "({renderDab(){throw Error('New library source')}})")))
    check(engine.selectedPreset!!.id == savedJs.id && engine.selectedJsBrush!!.code == script.code)
    check(engine.deleteJsBrush(script.id))
    reloadSaved(savedJs.id)
    currentMatches(editedJs, savedJs.name)
    check(engine.selectedJsBrush!!.params.getInt("count") == 7)
    favoriteRoundtrip(savedJs.id)
    engine.selectPreset(neutral, restoreFavoriteState = false)
    check(engine.deleteCustomPreset(savedClassic.id) && engine.deleteCustomPreset(savedJs.id))
    engine.selectSurface(initialSurface)
    println("Desktop trajectory brush restore: classic/procedural/JS snapshots, ephemeral curves, toolMode and favorites passed")
}
