package app.esenho.nativeengine

import org.json.JSONArray
import org.json.JSONObject

/** Compatibility reader. The editable curves are retained in stroke metadata, never flattened away. */
internal object LegacyStrokeMigration {
    fun brushPreferences(context: android.content.Context) =
        context.getSharedPreferences("esenho_guide_brush", android.content.Context.MODE_PRIVATE)

    fun behaviorPresetsFile(context: android.content.Context) =
        java.io.File(context.filesDir, "esenho_guide_behavior_presets.json")

    fun strokeObjectIds(json: JSONObject): JSONArray =
        json.optJSONArray("strokeObjectIds") ?: json.optJSONArray("vectorGuideIds") ?: JSONArray()

    fun load(engine: EsenhoEngine, metadata: JSONObject) {
        engine.restoreStrokeProjection()
        engine.strokeSnapConfig.reset()
        engine.strokeSnapConfig.applyFromJson(metadata.optJSONObject("strokeSnapConfig") ?: metadata.optJSONObject("trajectorySnapConfig") ?: metadata.optJSONObject("guideSnapConfig"))
        engine.strokeSnapEnabled = metadata.optBoolean("strokeSnapEnabled", metadata.optBoolean("trajectorySnapEnabled", true))
        // Previous releases stored geometry metadata on a row that could omit paint.
        // The native reader marks only those historical rows for one-time conversion.
        val migratedRows = engine.layers.flatMap { layer -> engine.recordedStrokes(layer.id).map { layer.id to it } }
        migratedRows.forEach { (layer, row) ->
            val metadataJson = EsenhoNativeBridge.nativeStrokeObjectMetadata(row.index)?.let { JSONObject(it) } ?: return@forEach
            if (!metadataJson.optBoolean("legacyStrokeMigration")) return@forEach
            val stroke = engine.editableStrokeObjects.firstOrNull { it.id == row.objectId } ?: return@forEach
            stroke.applyMode = StrokeOperation.STROKE
            if (stroke.appearance?.hasBrush != true) stroke.appearance = engine.currentStrokeAppearance(stroke)
            val activeBefore = engine.activeLayerIndex
            if (layer != activeBefore) { EsenhoNativeBridge.nativeLayerSelect(layer); engine.activeLayerIndex = layer }
            try {
                check(engine.recordStrokeApplication(stroke, stroke.appearance)) { "Não foi possível restaurar o stroke ${stroke.name}" }
            } finally {
                if (layer != activeBefore) { EsenhoNativeBridge.nativeLayerSelect(activeBefore); engine.activeLayerIndex = activeBefore }
            }
        }
        val migrated = engine.editableStrokeObjects.map { it.id }.toMutableSet()
        val legacyRows = engine.layers.flatMap { layer -> engine.recordedStrokes(layer.id).filter { it.legacy }.map { layer.id to it.index } }
        val old = metadata.optJSONArray("vectorGuides") ?: JSONArray()
        val hasLegacy = legacyRows.isNotEmpty() || old.length() > 0 || (metadata.optJSONArray("guides")?.length() ?: 0) > 0 ||
            (metadata.optJSONArray("rulerGuides")?.length() ?: 0) > 0
        if (hasLegacy && !engine.editableStrokes) engine.setEditableStrokes(true)
        fun add(json: JSONObject, layer: Int, replace: Int = -1) {
            val stroke = EditableStroke.fromJson(json).also {
                it.applyMode = StrokeOperation.STROKE
                if (it.appearance?.hasBrush != true) it.appearance = engine.currentStrokeAppearance(it)
            }
            if (stroke.id in migrated) return
            val first = stroke.sampleContours(rawPressure = true).firstOrNull().orEmpty()
            require(first.isNotEmpty()) { "Pincelada legada sem geometria" }
            val points = if (first.size == 1) first + first else first
            val path = FloatArray(points.size * 4)
            points.forEachIndexed { i,p -> path[i*4]=p.first; path[i*4+1]=p.second; path[i*4+2]=p.third; path[i*4+3]=1f }
            val activeBefore = engine.activeLayerIndex
            if (layer != activeBefore) { EsenhoNativeBridge.nativeLayerSelect(layer); engine.activeLayerIndex = layer }
            val defaults = StrokeAppearance.capture(engine)
            try {
                stroke.appearance?.let { check(it.restoreBrush(engine)) { "Pincel salvo indisponível: ${it.name}" } }
                val index = EsenhoNativeBridge.nativeStrokePathAdd(layer,path,replace,FloatArray(points.size){it*8f},engine.toNativeColor(stroke.appearance?.color ?: engine.currentColor))
                check(index >= 0 && EsenhoNativeBridge.nativeStrokeObjectMetadataSet(index,stroke.id,stroke.toJson().toString())) {
                    "Não foi possível migrar o stroke ${stroke.name}"
                }
                check(engine.recordStrokeApplication(stroke,stroke.appearance)) { "Não foi possível restaurar o pincel do stroke ${stroke.name}" }
                migrated.add(stroke.id)
            } finally {
                defaults?.restoreBrush(engine)
                if (layer != activeBefore) { EsenhoNativeBridge.nativeLayerSelect(activeBefore); engine.activeLayerIndex = activeBefore }
            }
        }
        legacyRows.forEach { (layer,index) -> add(JSONObject(requireNotNull(EsenhoNativeBridge.nativeStrokeLegacyData(index))),layer,index) }
        repeat(old.length()) { i ->
            val obj=old.getJSONObject(i)
            val layer=obj.optInt("layerId",engine.activeLayerIndex).takeIf { id -> engine.layers.any { it.id==id } } ?: engine.activeLayerIndex
            add(obj,layer)
        }
        fun line(vertical:Boolean,position:Double)=JSONArray()
            .put(JSONObject().put("x",if(vertical) position else 0).put("y",if(vertical) 0 else position))
            .put(JSONObject().put("x",if(vertical) position else engine.width).put("y",if(vertical) engine.height else position))
        val rulers=metadata.optJSONArray("rulerGuides") ?: JSONArray()
        repeat(rulers.length()) { i -> val r=rulers.getJSONObject(i)
            add(JSONObject().put("id",r.optString("id","legacy-ruler-$i")).put("name","Régua ${i+1}").put("closed",false)
                .put("nodes",line(r.optString("axis")=="VERTICAL",r.optDouble("position",0.0))),engine.activeLayerIndex)
        }
        val paths=metadata.optJSONArray("guides") ?: JSONArray()
        repeat(paths.length()) { i -> val obj=paths.getJSONObject(i);val contours=obj.optJSONArray("paths")
            if(contours!=null) {
                val sub=JSONArray()
                repeat(contours.length()) { c -> val pts=contours.getJSONArray(c);val nodes=JSONArray()
                    repeat(pts.length()) { j -> val p=pts.getJSONArray(j);nodes.put(JSONObject().put("x",p.getDouble(0)).put("y",p.getDouble(1))) }
                    if(nodes.length()>=2) sub.put(JSONObject().put("nodes",nodes).put("closed",obj.optString("type") in listOf("ELLIPSE","SPHERE")))
                }
                if(sub.length()>0) {
                    val first=sub.getJSONObject(0)
                    first.put("id","legacy-canvas-$i").put("name","Pincelada ${i+1}")
                    if(sub.length()>1) first.put("subPaths",JSONArray().also { rest -> for(c in 1 until sub.length()) rest.put(sub.getJSONObject(c)) })
                    add(first,engine.activeLayerIndex)
                }
            } else add(JSONObject().put("id","legacy-canvas-$i").put("closed",false)
                .put("nodes",line(obj.optString("orientation")=="VERTICAL",obj.optDouble("position",0.0))),engine.activeLayerIndex)
        }
        engine.restoreStrokeProjection()
        engine.selectedStrokeId = metadata.optString("selectedStrokeId",metadata.optString("selectedTrajectoryId",metadata.optString("selectedVectorGuideId")))
            .takeIf { id -> engine.editableStrokeObjects.any { it.id == id } }
        engine.selectedStrokeIds.clear()
        engine.selectedStrokeId?.let { engine.selectedStrokeIds.add(it) }
    }
}
