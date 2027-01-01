package app.esenho.nativeengine

import org.json.JSONArray
import org.json.JSONObject

/** Compatibility reader. The editable curves are retained in stroke metadata, never flattened away. */
internal object LegacyTrajectoryMigration {
    fun load(engine: EsenhoEngine, metadata: JSONObject) {
        engine.restoreTrajectoryProjection()
        engine.trajectorySnapConfig.reset()
        engine.trajectorySnapConfig.applyFromJson(metadata.optJSONObject("trajectorySnapConfig") ?: metadata.optJSONObject("guideSnapConfig"))
        engine.vectorTrajectorySnapEnabled = metadata.optBoolean("trajectorySnapEnabled", true)
        val migrated = engine.vectorTrajectories.map { it.id }.toMutableSet()
        val legacyRows = engine.layers.flatMap { layer -> engine.recordedStrokes(layer.id).filter { it.legacy }.map { layer.id to it.index } }
        val old = metadata.optJSONArray("vectorGuides") ?: JSONArray()
        val hasLegacy = legacyRows.isNotEmpty() || old.length() > 0 || (metadata.optJSONArray("guides")?.length() ?: 0) > 0 ||
            (metadata.optJSONArray("rulerGuides")?.length() ?: 0) > 0
        if (hasLegacy && !engine.editableStrokes) engine.setEditableStrokes(true)
        fun add(json: JSONObject, layer: Int, replace: Int = -1) {
            val trajectory = VectorTrajectoryObject.fromJson(json)
            if (trajectory.id in migrated) return
            val first = trajectory.sampleContours(rawPressure = true).firstOrNull().orEmpty()
            require(first.isNotEmpty()) { "Trajetória legada sem geometria" }
            val points = if (first.size == 1) first + first else first
            val path = FloatArray(points.size * 4)
            points.forEachIndexed { i,p -> path[i*4]=p.first; path[i*4+1]=p.second; path[i*4+2]=p.third; path[i*4+3]=1f }
            val index = EsenhoNativeBridge.nativeStrokeTrajectoryAdd(layer,path,replace,FloatArray(points.size){it*8f})
            check(index >= 0 && EsenhoNativeBridge.nativeStrokeObjectMetadataSet(index,trajectory.id,trajectory.toJson().toString())) {
                "Não foi possível migrar a trajetória ${trajectory.name}"
            }
            migrated.add(trajectory.id)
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
                    first.put("id","legacy-canvas-$i").put("name","Trajetória ${i+1}")
                    if(sub.length()>1) first.put("subPaths",JSONArray().also { rest -> for(c in 1 until sub.length()) rest.put(sub.getJSONObject(c)) })
                    add(first,engine.activeLayerIndex)
                }
            } else add(JSONObject().put("id","legacy-canvas-$i").put("closed",false)
                .put("nodes",line(obj.optString("orientation")=="VERTICAL",obj.optDouble("position",0.0))),engine.activeLayerIndex)
        }
        engine.restoreTrajectoryProjection()
        engine.selectedVectorTrajectoryId = metadata.optString("selectedTrajectoryId",metadata.optString("selectedVectorGuideId"))
            .takeIf { id -> engine.vectorTrajectories.any { it.id == id } }
        engine.selectedVectorTrajectoryIds.clear()
        engine.selectedVectorTrajectoryId?.let { engine.selectedVectorTrajectoryIds.add(it) }
    }
}
