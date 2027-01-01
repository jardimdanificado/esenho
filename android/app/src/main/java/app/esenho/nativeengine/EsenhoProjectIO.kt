package app.esenho.nativeengine

import android.graphics.Bitmap
import java.io.InputStream
import java.io.OutputStream
import java.io.BufferedInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Editable project archive: canvas metadata plus one lossless PNG per layer. */
object EsenhoProjectIO {
    data class LayerSnapshot(
        val name: String,
        val bitmap: Bitmap,
        val opacity: Int,
        val visible: Boolean,
        val blend: Int,
        val alphaLock: Boolean,
        val clipping: Boolean,
        val strokeObjects: ByteArray? = null,
    )
    data class GroupSnapshot(
        val id: String,
        val name: String,
        val collapsed: Boolean,
        val visible: Boolean,
        val parentId: String?,
        val layerOrders: List<Int>,
        val childGroupIds: List<String>,
        val strokeObjectIds: List<String>,
    )
    data class Snapshot(
        val width: Int,
        val height: Int,
        val active: Int,
        val layers: List<LayerSnapshot>,
        val rasterGroups: List<GroupSnapshot>,
        val rasterGroupOrder: List<String>,
        val selectionOp: SelectionOp,
        val wandTolerance: Int,
        val wandContiguous: Boolean,
        val transformMode: TransformState.Mode,
        val transformInterpolation: TransformState.Interpolation,
        val transformLockAspect: Boolean,
        val editableStrokes: Boolean = true,
        val trajectorySnapConfig: org.json.JSONObject? = null,
        val selectedTrajectoryId: String? = null,
        val trajectorySnapEnabled: Boolean = true,
    )

    fun capture(engine: EsenhoEngine): Snapshot {
        engine.syncTrajectoryObjects()
        val activeTransform = engine.transformState
        val transformedLayerId = if (activeTransform != null) engine.activeLayerIndex else null
        val layers = mutableListOf<LayerSnapshot>()
        try {
            // A transformed cache has no corresponding object replay; save it flattened.
            engine.layers.forEach { layer ->
                val bitmap = Bitmap.createBitmap(engine.width, engine.height, Bitmap.Config.ARGB_8888)
                check(EsenhoNativeBridge.nativeLayerGetBitmap(layer.id, bitmap)) { "Não foi possível ler a camada ${layer.name}" }
                if (layer.id == transformedLayerId) {
                    val canvas = android.graphics.Canvas(bitmap)
                    activeTransform?.drawTransformedBitmapExact(canvas)
                }
                layers += LayerSnapshot(layer.name, bitmap, layer.opacity, layer.visible, layer.blendMode.id, layer.alphaLock, layer.clipping,
                    if (layer.id == transformedLayerId) null else
                        checkNotNull(EsenhoNativeBridge.nativeStrokeObjectsExport(layer.id)) { "Não foi possível salvar as pinceladas" })
            }
            val drawingLayers = engine.layers.filter { it.id >= 3 }
            val groups = engine.rasterLayerGroups.values.map { group ->
                GroupSnapshot(
                    group.id,
                    group.name,
                    group.collapsed,
                    group.visible,
                    group.parentId,
                    group.layerIds.mapNotNull { layerId -> drawingLayers.indexOfFirst { it.id == layerId }.takeIf { it >= 0 } },
                    group.childGroupIds.toList(),
                    group.vectorTrajectoryIds.toList(),
                )
            }
            return Snapshot(
                engine.width,
                engine.height,
                engine.layers.indexOfFirst { it.id == engine.activeLayerIndex },
                layers,
                groups,
                engine.rasterGroupOrder.toList(),
                engine.selectionOp,
                engine.wandTolerance,
                engine.wandContiguous,
                activeTransform?.mode ?: engine.transformModePreference,
                engine.transformInterpolation,
                engine.transformLockAspect,
                engine.editableStrokes,
                engine.trajectorySnapConfig.toJson(),
                engine.selectedVectorTrajectoryId,
                engine.vectorTrajectorySnapEnabled,
            )
        } catch (failure: Throwable) {
            layers.forEach { it.bitmap.recycle() }
            throw failure
        }
    }

    fun save(engine: EsenhoEngine, output: OutputStream) {
        val snapshot = capture(engine)
        try {
            write(snapshot, output)
        } finally {
            recycle(snapshot)
        }
    }

    fun recycle(snapshot: Snapshot) {
        snapshot.layers.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
    }

    fun write(snapshot: Snapshot, output: OutputStream) {
        val zip = ZipOutputStream(output)
        val layersJson = org.json.JSONArray()
        snapshot.layers.forEach { layer ->
            layersJson.put(org.json.JSONObject().put("name", layer.name).put("opacity", layer.opacity).put("visible", layer.visible)
                .put("blend", layer.blend).put("alphaLock", layer.alphaLock).put("clipping", layer.clipping)
                .put("strokeObjectsVersion", layer.strokeObjects?.getOrNull(4)?.toInt() ?: 1).put("strokeObjectsFlattened", layer.strokeObjects == null))
        }
        val groupsJson = org.json.JSONArray()
        snapshot.rasterGroups.forEach { group ->
            groupsJson.put(org.json.JSONObject()
                .put("id", group.id)
                .put("name", group.name)
                .put("collapsed", group.collapsed)
                .put("visible", group.visible)
                .put("parentId", group.parentId)
                .put("layerOrders", org.json.JSONArray(group.layerOrders))
                .put("childGroupIds", org.json.JSONArray(group.childGroupIds))
                .put("strokeObjectIds", org.json.JSONArray(group.strokeObjectIds)))
        }
        val metadata = org.json.JSONObject().put("format", 11).put("width", snapshot.width).put("height", snapshot.height)
            .put("active", snapshot.active).put("layers", layersJson)
            .put("editableStrokes", snapshot.editableStrokes)
            .put("rasterGroups", groupsJson).put("rasterGroupOrder", org.json.JSONArray(snapshot.rasterGroupOrder))
            .put("selectionOp", snapshot.selectionOp.name)
            .put("wandTolerance", snapshot.wandTolerance)
            .put("wandContiguous", snapshot.wandContiguous)
            .put("transformMode", snapshot.transformMode.name)
            .put("transformInterpolation", snapshot.transformInterpolation.name)
            .put("transformLockAspect", snapshot.transformLockAspect)
            .put("trajectorySnapConfig",snapshot.trajectorySnapConfig)
            .put("selectedTrajectoryId",snapshot.selectedTrajectoryId)
            .put("trajectorySnapEnabled",snapshot.trajectorySnapEnabled)
        zip.putNextEntry(ZipEntry("project.json"))
        zip.write(metadata.toString().toByteArray(Charsets.UTF_8))
        zip.closeEntry()
        snapshot.layers.forEachIndexed { i, layer ->
            layer.strokeObjects?.let { data ->
                zip.putNextEntry(ZipEntry("strokes/$i.eeso"))
                zip.write(data)
                zip.closeEntry()
            }
            zip.putNextEntry(ZipEntry("layers/$i.png"))
            layer.bitmap.compress(Bitmap.CompressFormat.PNG, 100, zip)
            zip.closeEntry()
        }
        zip.finish()
    }

    fun load(engine: EsenhoEngine, input: InputStream) {
        val buffered = if (input is BufferedInputStream) input else BufferedInputStream(input)
        buffered.mark(4)
        val signature = ByteArray(2)
        val signatureLength = buffered.read(signature)
        buffered.reset()
        if (signatureLength != 2 || signature[0] != 'P'.code.toByte() || signature[1] != 'K'.code.toByte()) {
            WebRasterProjectIO.load(engine, buffered.readBytes())
            return
        }
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(buffered).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory) entries[entry.name] = zip.readBytes()
                zip.closeEntry()
            }
        }
        val meta = entries["project.json"] ?: error("Arquivo de projeto inválido")
        val json = org.json.JSONObject(meta.toString(Charsets.UTF_8))
        val format = json.optInt("format", 1)
        require(format in 1..11) { "Versão de projeto não suportada" }
        val width = json.getInt("width").coerceIn(1, 8192)
        val height = json.getInt("height").coerceIn(1, 8192)
        val savedLayers = json.getJSONArray("layers")
        require(savedLayers.length() > 0) { "O projeto não contém camadas" }

        engine.initEngine(width, height)
        engine.setEditableStrokes(json.optBoolean("editableStrokes", true))
        engine.layerNames.clear()
        engine.transformInterpolation = runCatching {
            TransformState.Interpolation.valueOf(json.optString("transformInterpolation", "NEAREST"))
        }.getOrDefault(TransformState.Interpolation.NEAREST)
        engine.transformModePreference = runCatching {
            TransformState.Mode.valueOf(json.optString("transformMode", "SCALE"))
        }.getOrDefault(TransformState.Mode.SCALE)
        engine.transformLockAspect = json.optBoolean("transformLockAspect", true)
        while (engine.layers.size > savedLayers.length() && engine.layers.size > 1) {
            EsenhoNativeBridge.nativeLayerDelete(engine.layers.last().id)
            engine.syncLayers()
        }
        while (engine.layers.size < savedLayers.length()) engine.addLayer()
        val layerList = engine.layers.toList()
        layerList.forEachIndexed { index, layer ->
            EsenhoNativeBridge.nativeLayerClear(layer.id)
            entries["layers/$index.png"]?.let { bytes ->
                val bitmap = BitmapFactoryCompat.decode(bytes) ?: error("Imagem da camada ${index + 1} inválida")
                EsenhoNativeBridge.nativeLayerDrawBitmap(layer.id, bitmap, 0, 0, width, height)
                bitmap.recycle()
            }
            if (index < savedLayers.length()) {
                val item = savedLayers.getJSONObject(index)
                engine.layerNames[layer.id] = item.optString("name", layer.name)
                val opacity = item.optInt("opacity", 255).coerceIn(0, 255)
                val visible = item.optBoolean("visible", true)
                engine.layerBaseOpacities[layer.id] = opacity
                engine.layerBaseVisibility[layer.id] = visible
                EsenhoNativeBridge.nativeLayerSetOpacity(layer.id, opacity)
                EsenhoNativeBridge.nativeLayerSetVisible(layer.id, if (visible) 1 else 0)
                EsenhoNativeBridge.nativeLayerSetBlendMode(layer.id, item.optInt("blend", LayerBlendMode.NORMAL.id))
                EsenhoNativeBridge.nativeLayerSetAlphaLock(layer.id, if (item.optBoolean("alphaLock")) 1 else 0)
                EsenhoNativeBridge.nativeLayerSetClipping(layer.id, if (item.optBoolean("clipping")) 1 else 0)
            }
        }
        layerList.forEachIndexed { index, layer ->
            val item = savedLayers.getJSONObject(index)
            val data = entries["strokes/$index.eeso"]
            if ((data != null && (item.optInt("strokeObjectsVersion", 1) !in 1..4 ||
                    !EsenhoNativeBridge.nativeStrokeObjectsImport(layer.id, data))) ||
                (data == null && item.has("strokeObjectsVersion") && !item.optBoolean("strokeObjectsFlattened", true))) {
                engine.strokeObjectsLoadWarning = "Algumas pinceladas foram consolidadas: dados incompatíveis ou inválidos. A imagem foi preservada."
            }
        }
        layerList.getOrNull(json.optInt("active", 0).coerceIn(layerList.indices))?.let { EsenhoNativeBridge.nativeLayerSelect(it.id) }
        engine.syncLayers()
        LegacyTrajectoryMigration.load(engine, json)
        engine.animationTracks.values.flatMap { it.frames }.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
        engine.animationTracks.clear()
        val drawingLayers = engine.layers.filter { it.id >= 3 }
        engine.rasterLayerGroups.clear()
        val groupsJson = json.optJSONArray("rasterGroups") ?: org.json.JSONArray()
        repeat(groupsJson.length()) { groupIndex ->
            val groupJson = groupsJson.optJSONObject(groupIndex) ?: return@repeat
            val id = groupJson.optString("id", "raster_group_${groupIndex + 1}")
            val group = RasterLayerGroup(
                id,
                groupJson.optString("name", "Grupo ${groupIndex + 1}"),
                collapsed = groupJson.optBoolean("collapsed", false),
                visible = groupJson.optBoolean("visible", true)
            )
            val orders = groupJson.optJSONArray("layerOrders") ?: org.json.JSONArray()
            repeat(orders.length()) { orderIndex ->
                drawingLayers.getOrNull(orders.optInt(orderIndex, -1))?.let { layer -> group.layerIds.add(layer.id) }
            }
            engine.rasterLayerGroups[id] = group
        }
        repeat(groupsJson.length()) { groupIndex ->
            val groupJson = groupsJson.optJSONObject(groupIndex) ?: return@repeat
            val id = groupJson.optString("id", "raster_group_${groupIndex + 1}")
            val group = engine.rasterLayerGroups[id] ?: return@repeat
            val objectIds = groupJson.optJSONArray("strokeObjectIds") ?: groupJson.optJSONArray("vectorGuideIds") ?: org.json.JSONArray()
            repeat(objectIds.length()) { i -> objectIds.optString(i).takeIf { id -> engine.vectorTrajectories.any { it.id == id } }?.let { group.vectorTrajectoryIds.add(it) } }
            group.parentId = groupJson.optString("parentId").takeIf { it.isNotEmpty() && it != "null" }
            val childIds = groupJson.optJSONArray("childGroupIds") ?: org.json.JSONArray()
            repeat(childIds.length()) { childIndex ->
                childIds.optString(childIndex).takeIf { it in engine.rasterLayerGroups }?.let { group.childGroupIds.add(it) }
            }
        }
        val rootOrder = json.optJSONArray("rasterGroupOrder")
        if (rootOrder != null) {
            repeat(rootOrder.length()) { index -> rootOrder.optString(index).takeIf { it in engine.rasterLayerGroups }?.let { engine.rasterGroupOrder.add(it) } }
        } else {
            engine.rasterLayerGroups.values.filter { it.parentId == null }.forEach { engine.rasterGroupOrder.add(it.id) }
        }
        engine.restoreTrajectoryProjection()
        engine.selectionOp = runCatching {
            SelectionOp.valueOf(json.optString("selectionOp", SelectionOp.REPLACE.name))
        }.getOrDefault(SelectionOp.REPLACE)
        engine.wandTolerance = json.optInt("wandTolerance", engine.wandTolerance).coerceIn(0, 255)
        engine.wandContiguous = json.optBoolean("wandContiguous", engine.wandContiguous)
        layerList.getOrNull(json.optInt("active", 0).coerceIn(layerList.indices))?.let {
            EsenhoNativeBridge.nativeLayerSelect(it.id)
            engine.activeLayerIndex = it.id
        }
        engine.getRenderBitmap()
    }
}

private object BitmapFactoryCompat {
    fun decode(bytes: ByteArray): Bitmap? = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
}
