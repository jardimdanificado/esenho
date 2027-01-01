package app.esenho.nativeengine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import org.json.JSONArray
import org.json.JSONObject
import java.util.ArrayDeque
import kotlin.math.*

const val MIN_UNDO_HISTORY_STEPS = 5
const val MAX_UNDO_HISTORY_STEPS = 100
const val DEFAULT_UNDO_HISTORY_STEPS = 24

enum class ToolMode(val id: Int, val displayName: String) {
    BRUSH(0, "Pincel"),
    ERASER(0, "Borracha"),
    SMUDGE(1, "Borrar (Smudge)"),
    BLEND(2, "Mesclar (Blend)"),
    FILL(3, "Balde de Tinta"),
    LASSO_FILL(4, "Laço Preenchido"),
    EYEDROPPER(5, "Conta-gotas"),
    LINE(6, "Linha"),
    RECTANGLE(7, "Retângulo"),
    ELLIPSE(8, "Elipse"),
    SELECT_RECT(9, "Seleção Retangular"),
    SELECT_LASSO(9, "Seleção com Laço"),
    SELECT_ELLIPSE(9, "Seleção Elíptica"),
    SELECT_BRUSH_MASK(9, "Pincel de Seleção"),
    SELECT_WAND(12, "Varinha Mágica"),
    PAN(10, "Mover Tela"),
    TRANSFORM(11, "Transformar"),
    ERASE_RECTANGLE(13, "Apagar Retângulo"),
    ERASE_ELLIPSE(14, "Apagar Elipse")
}

enum class SymmetryMode(val id: Int, val displayName: String) {
    OFF(0, "Desativado"),
    MIRROR_X(1, "Espelho X"),
    MIRROR_Y(2, "Espelho Y"),
    QUAD(3, "Espelho 4x"),
    RADIAL(4, "Radial (8x)")
}

enum class SelectionOp(val id: Int, val displayName: String) {
    REPLACE(0, "Nova"),
    ADD(1, "Adicionar +"),
    SUB(2, "Subtrair −"),
    INTERSECT(3, "Intersecção")
}

enum class LayerBlendMode(val id: Int, val displayName: String) {
    NORMAL(0, "Normal"),
    MULTIPLY(1, "Multiplicação"),
    SCREEN(2, "Divisão (Screen)"),
    OVERLAY(3, "Sobreposição"),
    DODGE(4, "Subexposição (Dodge)"),
    ADD(5, "Adição (Add)")
}

data class ColorPaletteModel(
    val id: String,
    var name: String,
    val colors: MutableList<Int>,
    val isBuiltIn: Boolean = false
) {
    fun toJson(): JSONObject {
        val obj = JSONObject()
        obj.put("id", id)
        obj.put("name", name)
        obj.put("isBuiltIn", isBuiltIn)
        val arr = JSONArray()
        for (c in colors) {
            arr.put(c)
        }
        obj.put("colors", arr)
        return obj
    }

    companion object {
        fun fromJson(obj: JSONObject): ColorPaletteModel {
            val id = obj.optString("id", "pal_${System.currentTimeMillis()}")
            val name = obj.optString("name", "Paleta")
            val isBuiltIn = obj.optBoolean("isBuiltIn", false)
            val colorsList = mutableListOf<Int>()
            val arr = obj.optJSONArray("colors")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    colorsList.add(arr.getInt(i))
                }
            }
            return ColorPaletteModel(id, name, colorsList, isBuiltIn)
        }

        fun getDefaultPalettes(): List<ColorPaletteModel> {
            return listOf(
                ColorPaletteModel(
                    id = "classic",
                    name = "Clássico",
                    colors = mutableListOf(
                        0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFFE63946.toInt(),
                        0xFFF4A261.toInt(), 0xFFE9C46A.toInt(), 0xFF2A9D8F.toInt(),
                        0xFF264653.toInt(), 0xFF457B9D.toInt(), 0xFF9C27B0.toInt(), 0xFFE91E63.toInt()
                    ),
                    isBuiltIn = true
                ),
                ColorPaletteModel(
                    id = "skin",
                    name = "Pele",
                    colors = mutableListOf(
                        0xFFFFDFC4.toInt(), 0xFFF0D5BE.toInt(), 0xFFEECEB3.toInt(),
                        0xFFE1B899.toInt(), 0xFFCEAB93.toInt(), 0xFFB68B68.toInt(),
                        0xFF966847.toInt(), 0xFF654321.toInt(), 0xFF3D2314.toInt()
                    ),
                    isBuiltIn = true
                ),
                ColorPaletteModel(
                    id = "cyberpunk",
                    name = "Cyberpunk",
                    colors = mutableListOf(
                        0xFF00FFCC.toInt(), 0xFFFF0055.toInt(), 0xFF7928CA.toInt(),
                        0xFF0070F3.toInt(), 0xFFF5A623.toInt(), 0xFF50E3C2.toInt(),
                        0xFFFF007F.toInt(), 0xFF00F0FF.toInt(), 0xFF7000FF.toInt()
                    ),
                    isBuiltIn = true
                ),
                ColorPaletteModel(
                    id = "pastel",
                    name = "Pastel",
                    colors = mutableListOf(
                        0xFFFFB3BA.toInt(), 0xFFFFDFBA.toInt(), 0xFFFFFFBA.toInt(),
                        0xFFBAFFC9.toInt(), 0xFFBAE1FF.toInt(), 0xFFE8BAFF.toInt(),
                        0xFFC5BAFF.toInt(), 0xFFFFBAED.toInt()
                    ),
                    isBuiltIn = true
                ),
                ColorPaletteModel(
                    id = "manga",
                    name = "Manga",
                    colors = mutableListOf(
                        0xFF1A1A24.toInt(), 0xFF2E3440.toInt(), 0xFF4C566A.toInt(),
                        0xFFD8DEE9.toInt(), 0xFFECEFF4.toInt(), 0xFF88C0D0.toInt(),
                        0xFFBF616A.toInt(), 0xFFA3BE8C.toInt()
                    ),
                    isBuiltIn = true
                )
            )
        }
    }
}

data class FilterParamModel(
    val name: String,
    val min: Int,
    val max: Int,
    val defaultVal: Int,
    val unit: String,
    var currentVal: Int
)

data class FilterModel(
    val id: String,
    val title: String,
    val params: List<FilterParamModel>
)

data class LayerModel(
    val id: Int,
    var name: String,
    var opacity: Int = 255,
    var visible: Boolean = true,
    var blendMode: LayerBlendMode = LayerBlendMode.NORMAL,
    var alphaLock: Boolean = false,
    var clipping: Boolean = false
)

enum class DrawingTrajectoryType { LINE, CURVE, ELLIPSE, SPHERE }

data class TrajectoryPoint(val x: Float, val y: Float)

data class CanvasTrajectory(val type: DrawingTrajectoryType, val paths: List<List<TrajectoryPoint>>) {
    // Edits replace the trajectory. Keep paths with their immutable point lists.
    internal val drawingPaths by lazy(LazyThreadSafetyMode.NONE) {
        paths.mapNotNull { points ->
            if (points.size < 2) return@mapNotNull null
            android.graphics.Path().apply {
                moveTo(points[0].x, points[0].y)
                for (i in 1 until points.size) lineTo(points[i].x, points[i].y)
            }
        }
    }
}

data class AnimationCel(
    val id: String,
    var bitmap: Bitmap,
    var duration: Int = 1,
    var visible: Boolean = true,
    var opacity: Int = 255
)

data class AnimationTrack(
    val layerId: Int,
    val frames: MutableList<AnimationCel> = mutableListOf(),
    var activeCelIndex: Int = 0
)

data class RasterLayerGroup(
    val id: String,
    var name: String,
    val layerIds: MutableList<Int> = mutableListOf(),
    val childGroupIds: MutableList<String> = mutableListOf(),
    val vectorTrajectoryIds: MutableList<String> = mutableListOf(),
    var collapsed: Boolean = false,
    var visible: Boolean = true,
    var parentId: String? = null
)

class EsenhoEngine(
    val context: Context,
    var width: Int = 1080,
    var height: Int = 1920
) {

    private val rasterUiPreferences = context.getSharedPreferences("esenho_raster_preferences", Context.MODE_PRIVATE)
    val surfaceNames = listOf("Original", "Bristol liso", "Sulfite", "Kraft", "Papel jornal",
        "Papel pastel", "Tela de algodão", "Tela de linho", "Papelão", "Madeira")
    var drawingSurface = rasterUiPreferences.getInt("drawing_surface", 0).coerceIn(surfaceNames.indices)
        private set

    fun selectSurface(index: Int, persistPreference: Boolean = true) {
        if (index !in surfaceNames.indices) return
        drawingSurface = index
        EsenhoNativeBridge.nativeSetSurface(index)
        if (persistPreference) {
            rasterUiPreferences.edit().putInt("drawing_surface", index).apply()
            onRasterToolChanged(TrajectoryToolPatch.Surface(index))
        }
    }

    // Catalogs
    val recentBrushIds = mutableListOf<String>().apply {
        try {
            val saved = JSONArray(rasterUiPreferences.getString("recent_brush_ids", "[]") ?: "[]")
            for (i in 0 until saved.length()) {
                val id = BrushPresetAliases.canonicalToolId(saved.optString(i))
                if (id.isNotBlank() && id !in this) add(id)
            }
        } catch (_: Exception) { }
    }

    private val strokeUsageHistory = StrokeUsageHistory()

    private fun commitStrokeHistory() {
        val changed = strokeUsageHistory.commit(recentBrushIds, recentColors)
        if (changed and StrokeUsageHistory.BRUSH_CHANGED != 0) {
            rasterUiPreferences.edit().putString("recent_brush_ids", JSONArray(recentBrushIds).toString()).apply()
        }
        if (changed and StrokeUsageHistory.COLOR_CHANGED != 0) storageManager.saveRecentColors(recentColors)
    }

    val brushCurves by lazy {
        BrushCurveLibrary(storageManager).also { library ->
            library.onTrajectoryCurveChanged = { binding, curve, removedId ->
                val targetId = binding?.target?.id ?: removedId
                if (targetId != null) {
                    val owner = when {
                        targetId >= 10000 -> activeModel?.id
                        targetId < 0 || BrushParameterScope.isCommon(targetId) -> null
                        else -> "parametric"
                    }
                    when {
                        binding != null && curve != null ->
                            onRasterToolChanged(TrajectoryToolPatch.BindCurve(binding, curve, owner))
                        removedId != null ->
                            onRasterToolChanged(TrajectoryToolPatch.UnbindCurve(removedId, owner))
                    }
                }
            }
        }
    }
    private val curveRuntime = BrushCurveRuntime(this)
    val needsCurveTimeTicks: Boolean get() = curveRuntime.needsTimeTicks
    fun curveParameterBase(target: BrushCurveTarget): Float = curveRuntime.base(target)
    fun supportsCurveTarget(target: BrushCurveTarget): Boolean = curveRuntime.supports(target)
    fun endCurveStroke() = curveRuntime.end()
    fun tickCurveStroke() { if (isStrokeActive) curveRuntime.tick(strokeSmoothX, strokeSmoothY) }
    internal fun nativeCurveStrokeColor(): Int = toNativeColor(currentColor)
    internal fun restoreCurveTexture() {
        val preset = brushSettings ?: return
        val slot = customBrushAssetSlots[preset.customTextureAsset]
            ?: EsenhoNativeBridge.nativeSelectTexture(preset.texture.ifBlank { "none" })
        parametricTextureSlot = slot
        EsenhoNativeBridge.nativeBrushSetParam(18, slot)
        EsenhoNativeBridge.nativeBrushSetParam(13, preset.texMode)
    }
    internal fun setTrajectoryCurveMetrics(
        progress: Float,
        lineIndexNorm: Float,
        totalLength: Float,
        curvature: Float,
        boundsX: Float,
        boundsY: Float,
    ) = curveRuntime.setTrajectoryMetrics(progress, lineIndexNorm, totalLength, curvature, boundsX, boundsY)

    internal fun clearTrajectoryCurveMetrics() = curveRuntime.clearTrajectoryMetrics()

    var editableStrokes = true
        private set
    var selectedStrokeBounds: RectF? = null
        private set
    var selectedStrokeIndex: Int? = null
        set(value) {
            field = value
            // Canvas previews use this small cache; listing scans/checkpoints pixels.
            selectedStrokeBounds = value?.let { index -> recordedStrokes().find { it.index == index }?.bounds }
            selectedStrokeSamples = value?.let { EsenhoNativeBridge.nativeStrokeObjectSamples(it) }
            value?.let { idx ->
                val id=recordedStrokes().find { it.index == idx }?.objectId?.takeIf { it.isNotBlank() }
                selectedVectorTrajectoryId=id;selectedVectorTrajectoryIds.clear();if(id!=null) selectedVectorTrajectoryIds.add(id)
            }
            strokeNodePreviewIndex = -1
            strokePreviewDx = 0f; strokePreviewDy = 0f; strokePreviewScale = 1f
        }
    var selectedStrokeSamples: FloatArray? = null
        private set
    var strokeNodePreviewIndex = -1
    var strokeNodeMode = false
    var trajectoryDynamics = StrokeDynamics()
    var strokeMoveMode = false
    var strokePreviewDx = 0f
    var strokePreviewScale = 1f
    var strokePreviewDy = 0f
    var strokeObjectsLoadWarning: String? = null

    data class RecordedStroke(val index: Int, val id: String, val name: String,
        val color: Int, val flags: Int, val bounds: RectF, val eraser: Boolean = false, val inkless: Boolean = false, val legacy: Boolean = false, val objectId: String = "", val operation: Int = 0)

    fun recordedStrokes(layer: Int = activeLayerIndex): List<RecordedStroke> {
        val array = JSONArray(EsenhoNativeBridge.nativeStrokeObjectsList(layer))
        return List(array.length()) { i ->
            val obj = array.getJSONObject(i)
            val id = obj.getString("id")
            val bounds = obj.getJSONArray("bounds")
            val nativeColor = obj.getInt("color")
            val color = (nativeColor and 0xff00ff00.toInt()) or
                ((nativeColor and 255) shl 16) or ((nativeColor ushr 16) and 255)
            val name = vectorTrajectories.firstOrNull { it.id == obj.optString("objectId") }?.name ?: presetCatalog.find { "preset:${it.id}" == id || it.id == id }?.name
                ?: brushCatalog.find { "brush:${it.id}" == id || it.id == id }?.title ?: id.ifBlank { "Trajetória" }
            RecordedStroke(obj.getInt("index"), id, name, color, obj.getInt("flags"),
                RectF(bounds.getDouble(0).toFloat(), bounds.getDouble(1).toFloat(),
                    bounds.getDouble(2).toFloat(), bounds.getDouble(3).toFloat()), obj.optBoolean("eraser"), obj.optBoolean("inkless"), obj.optBoolean("legacy"), obj.optString("objectId"), obj.optInt("operation"))
        }
    }

    fun hasRecordedStrokes() = layers.any { recordedStrokes(it.id).isNotEmpty() }

    fun setEditableStrokes(enabled: Boolean, persistDefault: Boolean = false) {
        cancelActiveStroke()
        editableStrokes = enabled
        selectedStrokeIndex = null
        strokeMoveMode = false
        strokePreviewDx = 0f; strokePreviewDy = 0f; strokePreviewScale = 1f
        EsenhoNativeBridge.nativeStrokeObjectsEnable(enabled)
        if (persistDefault) context.getSharedPreferences("esenho_workspace", Context.MODE_PRIVATE)
            .edit().putBoolean("editable_strokes", enabled).apply()
    }

    // Ordinals match ESENHO_EDIT_* in esenho_stroke_recorder.h.
    enum class StrokeEdit { MOVE, DELETE, RECOLOR, SCALE, ORDER, DUPLICATE, PARAMS, NODE }

    fun editSelectedStroke(remove: Boolean = false, dx: Float = 0f, dy: Float = 0f): Boolean =
        modifySelectedStroke(if (remove) StrokeEdit.DELETE else StrokeEdit.MOVE, dx, dy)

    fun modifySelectedStroke(action: StrokeEdit, a: Float = 0f, b: Float = 0f,
                             color: Int = currentColor, node: Int = -1): Boolean {
        val index = selectedStrokeIndex ?: return false
        if (isStrokeActive || transformState != null || selectionActive) return false
        val selected = recordedStrokes().find { it.index == index && it.flags == 0 } ?: return false
        if (action == StrokeEdit.RECOLOR && selected.eraser) return false
        if (((action == StrokeEdit.MOVE || action == StrokeEdit.NODE) && a == 0f && b == 0f) ||
            (action == StrokeEdit.SCALE && a == 1f) ||
            (action == StrokeEdit.PARAMS && a == 1f && b == 1f)) return true
        val rich = vectorTrajectories.firstOrNull { it.id == selected.objectId }
        if (rich != null && action !in listOf(StrokeEdit.ORDER, StrokeEdit.DUPLICATE)) {
            if (rich.locked || (rich.geometryLocked && action in listOf(StrokeEdit.MOVE, StrokeEdit.SCALE, StrokeEdit.NODE))) return false
            val before = captureVectorTrajectoryState()
            val folders = captureVectorTrajectoryFolderMembership()
            val token = pushUndoSnapshot()
            if (token == 0L) return false
            when (action) {
                StrokeEdit.DELETE -> {
                    vectorTrajectories.remove(rich)
                    rasterLayerGroups.values.forEach { it.vectorTrajectoryIds.remove(rich.id) }
                    selectedVectorTrajectoryIds.remove(rich.id)
                    if(selectedVectorTrajectoryId == rich.id) selectedVectorTrajectoryId = selectedVectorTrajectoryIds.lastOrNull()
                }
                StrokeEdit.MOVE -> { rich.allNodes().forEach { it.move(a,b) }; rich.translateGeometry(a,b) }
                StrokeEdit.SCALE -> {
                    val cx=(selected.bounds.left+selected.bounds.right)/2f; val cy=(selected.bounds.top+selected.bounds.bottom)/2f
                    val shape=rich.shapeConfig
                    if(shape!=null) rich.updateShape(shape.copy(centerX=cx+(shape.centerX-cx)*a,centerY=cy+(shape.centerY-cy)*a,
                        width=shape.width*a,height=shape.height*a))
                    else {
                        rich.allNodes().forEach { n ->
                            n.x=cx+(n.x-cx)*a; n.y=cy+(n.y-cy)*a
                            n.inX=cx+(n.inX-cx)*a; n.inY=cy+(n.inY-cy)*a
                            n.outX=cx+(n.outX-cx)*a; n.outY=cy+(n.outY-cy)*a
                        }; rich.invalidateGeometry()
                    }
                }
                StrokeEdit.NODE -> {
                    val n=rich.nodeAt(node) ?: run { EsenhoNativeBridge.nativeCancelStroke(); return false }
                    n.move(a,b);rich.invalidateGeometry()
                }
                StrokeEdit.RECOLOR -> rich.appearance=(rich.appearance ?: currentTrajectoryAppearance(rich))?.copy(color=color)
                StrokeEdit.PARAMS -> {
                    val style=rich.appearance ?: currentTrajectoryAppearance(rich)
                    if(style!=null) rich.appearance=style.copy(params=style.params.toMutableList().also {
                        it[1]=(it[1]*a).roundToInt().coerceIn(1,100);it[2]=(it[2]*b).roundToInt().coerceIn(0,100)
                    })
                }
                else -> Unit
            }
            if(action==StrokeEdit.MOVE || action==StrokeEdit.SCALE) {
                if(EsenhoNativeBridge.nativeStrokeObjectModify(index,action.ordinal,a,b,0)<0 ||
                    !EsenhoNativeBridge.nativeStrokeObjectMetadataSet(index,rich.id,trajectoryMetadata(rich))) {
                    EsenhoNativeBridge.nativeCancelStroke();restoreTrajectoryProjection();return false
                }
            }
            if(!recordVectorTrajectoryEdit(before,folders,token)) return false
            selectedStrokeIndex=if(action==StrokeEdit.DELETE) null else strokeIndexForTrajectory(rich.id)
            captureCurrentFrame();rasterBitmap();return true
        }
        // A complete gesture is one history entry, including the portable log/maps.
        if (pushUndoSnapshot() == 0L) return false
        val result = EsenhoNativeBridge.nativeStrokeObjectModify(index, action.ordinal, a, b, if (action == StrokeEdit.NODE) node else toNativeColor(color))
        if (result == -1) {
            EsenhoNativeBridge.nativeCancelStroke()
            return false
        }
        if (action == StrokeEdit.DUPLICATE) restoreTrajectoryProjection()
        selectedStrokeIndex = result.takeIf { it >= 0 }
        strokeMoveMode = selectedStrokeIndex != null
        captureCurrentFrame()
        rasterBitmap()
        return true
    }

    private fun recordedTrajectoryAppearance(index: Int, row: RecordedStroke): TrajectoryAppearance? {
        val json=EsenhoNativeBridge.nativeStrokeObjectAppearance(index)?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return null
        val rawBrush=json.optString("brush")
        val engineId=if(rawBrush.isBlank() || rawBrush=="classic") "parametric" else rawBrush
        val parameters=json.getJSONArray("params")
        val params=List(78) { parameters.optInt(it) }
        val plugins=json.optJSONArray("pluginParams") ?: JSONArray()
        val model=brushCatalog.firstOrNull { it.id==engineId }
        val assets=json.optJSONArray("assets") ?: JSONArray()
        val nativeColor=json.optInt("color")
        val color=(nativeColor and 0xff00ff00.toInt()) or ((nativeColor and 255) shl 16) or ((nativeColor ushr 16) and 255)
        val eraser=json.optBoolean("eraser")
        val tool=if(eraser) ToolMode.ERASER else when(params[15]) { 1 -> ToolMode.SMUDGE;2 -> ToolMode.BLEND;else -> ToolMode.BRUSH }
        return TrajectoryAppearance(name=row.name,color=color,params=params,surface=json.optInt("surface"),seed=json.optLong("seed").toInt(),
            shape=assets.optString(0).ifBlank { "circle" },texture=assets.optString(2).ifBlank { "none" },customShape="",customTexture="",
            pressureMin=json.optInt("pressureMin"),pressureMax=json.optInt("pressureMax",100),pressureCurve=json.optString("pressureCurve","linear"),
            curves=emptyList(),engineId=engineId,pluginParams=(0 until plugins.length()).map { i ->
                (model?.params?.getOrNull(i)?.id ?: "p$i") to plugins.getInt(i)
            },eraser=eraser,toolMode=tool)
    }

    /** Attach editable curve metadata to this exact recorded operation without changing its ink. */
    fun ensureStrokeTrajectory(index: Int, recordHistory: Boolean = true): VectorTrajectoryObject? {
        val row=recordedStrokes().find { it.index==index && it.flags==0 && !it.legacy } ?: return null
        vectorTrajectories.firstOrNull { it.id==row.objectId }?.let { return it }
        if(!editableStrokes || isStrokeActive || transformState!=null || selectionActive) return null
        val samples=EsenhoNativeBridge.nativeStrokeObjectSamples(index)?.takeIf { it.size>=8 } ?: return null
        val points=List(samples.size/4) { i -> TrajectorySample(samples[i*4],samples[i*4+1],samples[i*4+2],samples[i*4+3].toLong()) }
        val trajectory=VectorTrajectoryObject(name=row.name,closed=false,
            nodes=points.map { VectorTrajectoryNode(it.x,it.y,it.pressure,type=VectorTrajectoryNodeType.LINEAR) }.toMutableList(),
            stroke=TrajectoryStroke(TrajectorySamples(points),TrajectoryStrokeSettings()),
            appearance=recordedTrajectoryAppearance(index,row))
        val before=captureVectorTrajectoryState()
        nativeAppearanceTrajectories.add(trajectory.id)
        val token=if(recordHistory) pushUndoSnapshot() else 0L
        if(recordHistory && token==0L) { nativeAppearanceTrajectories.remove(trajectory.id);return null }
        if(!EsenhoNativeBridge.nativeStrokeObjectMetadataSet(index,trajectory.id,trajectoryMetadata(trajectory))) {
            nativeAppearanceTrajectories.remove(trajectory.id)
            if(recordHistory) EsenhoNativeBridge.nativeCancelStroke();return null
        }
        vectorTrajectories.add(trajectory);trajectoryLayers[trajectory.id]=activeLayerIndex
        selectedVectorTrajectoryId=trajectory.id;selectedVectorTrajectoryIds.clear();selectedVectorTrajectoryIds.add(trajectory.id)
        // Metadata is already committed; avoid rebaking existing effective ink merely to attach an editor.
        if(recordHistory) recordVectorTrajectoryEdit(before,token=token)
        selectedStrokeIndex=index
        return trajectory
    }

    /** Editable projection of metadata carried by the ordered native stroke log. */
    private val trajectoryLayers = mutableMapOf<String, Int>()
    private val nativeAppearanceTrajectories = mutableSetOf<String>()
    private var syncingTrajectories = false
    private val pendingTrajectoryInk = mutableSetOf<String>()
    private val trajectoryReplacementSources = mutableMapOf<String,String>()
    private val trajectoryInsertionAnchors = mutableMapOf<String,String>()

    internal fun trajectoryLayer(id: String): Int = trajectoryLayers[id] ?: activeLayerIndex

    internal fun strokeIndexForTrajectory(id: String): Int? = layers.asSequence().flatMap { recordedStrokes(it.id).asSequence() }
        .firstOrNull { it.objectId == id }?.index

    internal fun restoreTrajectoryProjection() {
        val restored = mutableListOf<VectorTrajectoryObject>()
        trajectoryLayers.clear()
        nativeAppearanceTrajectories.clear()
        layers.forEach { layer -> recordedStrokes(layer.id).forEach { row ->
            val raw = EsenhoNativeBridge.nativeStrokeObjectMetadata(row.index) ?: return@forEach
            val json = runCatching { JSONObject(raw) }.getOrNull() ?: return@forEach
            if(row.objectId.isNotBlank()) json.put("id",row.objectId)
            val trajectory = runCatching { VectorTrajectoryObject.fromJson(json) }.getOrNull() ?: return@forEach
            restored.add(trajectory)
            if(json.optBoolean("nativeAppearance")) nativeAppearanceTrajectories.add(trajectory.id)
            trajectoryLayers[trajectory.id] = layer.id
            json.optJSONArray("folderIds")?.let { ids -> repeat(ids.length()) { i ->
                rasterLayerGroups[ids.optString(i)]?.vectorTrajectoryIds?.let { if (trajectory.id !in it) it.add(trajectory.id) }
            } }
        } }
        vectorTrajectories.clear(); vectorTrajectories.addAll(restored)
        val ids = restored.map { it.id }.toSet()
        selectedVectorTrajectoryIds.retainAll(ids)
        if (selectedVectorTrajectoryId !in ids) selectedVectorTrajectoryId = selectedVectorTrajectoryIds.lastOrNull()
        vectorTrajectoriesRevision++
    }

    private fun trajectoryMetadata(trajectory: VectorTrajectoryObject): String = trajectory.toJson()
        .put("folderIds", JSONArray(rasterLayerGroups.values.filter { trajectory.id in it.vectorTrajectoryIds }.map { it.id }))
        .put("nativeAppearance",trajectory.id in nativeAppearanceTrajectories)
        .toString()

    /** Commit projection changes after the gesture's undo snapshot, never during drag preview. */
    internal fun syncTrajectoryObjects() {
        if (syncingTrajectories || !editableStrokes) return
        syncingTrajectories = true
        try {
            val ids = vectorTrajectories.map { it.id }.toSet()
            val native = layers.flatMap { layer -> recordedStrokes(layer.id).map { layer.id to it } }
            native.filter { it.second.objectId.isNotBlank() && it.second.objectId !in ids && it.second.objectId !in trajectoryReplacementSources.values }
                .sortedByDescending { it.second.index }.forEach { (_, row) ->
                    check(EsenhoNativeBridge.nativeStrokeObjectModify(row.index, StrokeEdit.DELETE.ordinal, 0f, 0f, 0) != -1)
                }
            vectorTrajectories.forEach { trajectory ->
                val layer = trajectoryLayer(trajectory.id)
                val index = strokeIndexForTrajectory(trajectory.id) ?: trajectoryReplacementSources[trajectory.id]?.let { strokeIndexForTrajectory(it) }
                val json = trajectoryMetadata(trajectory)
                val previous=index?.let { EsenhoNativeBridge.nativeStrokeObjectMetadata(it) }
                val row=index?.let { idx -> recordedStrokes(layer).find { it.index==idx } }
                if(previous!=json) {
                    val old=previous?.let { runCatching { JSONObject(it) }.getOrNull() }
                    val next=JSONObject(json)
                    val renderKeys=listOf("nodes","subPaths","closed","evenOdd","applyMode","fillConfig","lensConfig","appearance","stroke","widthProfile")
                    val renderChanged=old==null || renderKeys.any { old.opt(it)?.toString()!=next.opt(it)?.toString() }
                    if(row!=null && !row.inkless && renderChanged && trajectory.id in nativeAppearanceTrajectories &&
                        trajectory.applyMode==VectorTrajectoryApplyMode.STROKE &&
                        old?.opt("appearance")?.toString()==next.opt("appearance")?.toString() &&
                        old?.optJSONObject("stroke")?.opt("settings")?.toString()==next.optJSONObject("stroke")?.opt("settings")?.toString() &&
                        old?.opt("widthProfile")?.toString()==next.opt("widthProfile")?.toString()) {
                        val path=trajectoryNativePath(trajectory).first
                        check(EsenhoNativeBridge.nativeStrokePathSet(index!!,path) &&
                            EsenhoNativeBridge.nativeStrokeObjectMetadataSet(index,trajectory.id,json)) {
                            "Não foi possível editar a trajetória com a aparência original"
                        }
                    } else if(row!=null && !row.inkless && renderChanged) {
                        nativeAppearanceTrajectories.remove(trajectory.id)
                        val activeBefore=activeLayerIndex
                        if(layer!=activeBefore) { EsenhoNativeBridge.nativeLayerSelect(layer);activeLayerIndex=layer }
                        try {
                            check(recordTrajectoryApplication(trajectory,trajectory.appearance ?: currentTrajectoryAppearance(trajectory))) {
                                "Não foi possível atualizar o objeto gravado"
                            }
                        } finally {
                            if(layer!=activeBefore) { EsenhoNativeBridge.nativeLayerSelect(activeBefore);activeLayerIndex=activeBefore }
                        }
                    } else {
                        var result=if(row==null || (row.inkless && renderChanged)) {
                            val samples=trajectoryNativePath(trajectory)
                            EsenhoNativeBridge.nativeStrokeTrajectoryAdd(layer,samples.first,index ?: -1,samples.second)
                        } else index ?: -1
                        check(result>=0 && EsenhoNativeBridge.nativeStrokeObjectMetadataSet(result,trajectory.id,json)) {
                            "Não foi possível gravar a trajetória"
                        }
                        trajectoryInsertionAnchors.remove(trajectory.id)?.let { anchor ->
                            // New split parts must precede later operations, including ordinary ink.
                            val rows = recordedStrokes(layer).filter { it.flags == 0 }
                            val from = rows.indexOfFirst { it.index == result }
                            val after = rows.indexOfFirst { it.objectId == anchor }
                            check(after >= 0 && from > after) { "Parte da trajetória sem posição de origem" }
                            repeat(from - after - 1) {
                                result = EsenhoNativeBridge.nativeStrokeObjectModify(result, StrokeEdit.ORDER.ordinal, -1f, 0f, 0)
                                check(result >= 0) { "Não foi possível ordenar as partes da trajetória" }
                            }
                        }
                        trajectoryLayers[trajectory.id]=layer
                        if(trajectory.id in pendingTrajectoryInk) {
                            check(recordTrajectoryApplication(trajectory,trajectory.appearance ?: currentTrajectoryAppearance(trajectory))) {
                                "Não foi possível aplicar tinta ao novo objeto"
                            }
                            pendingTrajectoryInk.remove(trajectory.id)
                        }
                    }
                    trajectoryReplacementSources.remove(trajectory.id)
                }
                strokeIndexForTrajectory(trajectory.id)?.let { check(EsenhoNativeBridge.nativeStrokeObjectVisibleSet(it,trajectory.visible && isVectorTrajectoryGroupVisible(trajectory.id))) }
            }
        } finally { syncingTrajectories = false }
    }

    private fun trajectoryNativePath(trajectory: VectorTrajectoryObject): Pair<FloatArray, FloatArray> {
        val contour = trajectory.sampleContours(rawPressure = true).firstOrNull().orEmpty()
        val points = if (contour.size >= 2) contour else List(2) { contour.firstOrNull() ?: Triple(0f, 0f, 1f) }
        val data = FloatArray(points.size * 4)
        points.forEachIndexed { i, p -> data[i*4] = p.first; data[i*4+1] = p.second; data[i*4+2] = p.third; data[i*4+3] = 1f }
        return data to FloatArray(points.size) { it * 8f }
    }

    /** Apply once at the object's existing replay position; source geometry remains editable. */
    internal fun recordTrajectoryApplication(trajectory: VectorTrajectoryObject, style: TrajectoryAppearance?,
                                             dynamics: TrajectoryDynamics? = null): Boolean {
        if (!editableStrokes || isStrokeActive || transformState != null || selectionActive || (trajectory.locked && !syncingTrajectories)) return false
        val layer = trajectoryLayer(trajectory.id)
        if (layer != activeLayerIndex) return false
        var index = strokeIndexForTrajectory(trajectory.id)
        if (index == null) {
            val path = trajectoryNativePath(trajectory)
            index = EsenhoNativeBridge.nativeStrokeTrajectoryAdd(layer, path.first, -1, path.second).takeIf { it >= 0 } ?: return false
            trajectoryLayers[trajectory.id] = layer
        }
        val result = when (trajectory.applyMode) {
            VectorTrajectoryApplyMode.SOLID_FILL, VectorTrajectoryApplyMode.LENS_FILTER -> {
                if (trajectory.contours().any { !it.closed || it.nodes.size < 3 }) return false
                val (points, ends) = VectorTrajectoryApplicator.regionGeometry(trajectory)
                val alpha = if (style == null) 255 else ((style.color ushr 24) * style.params.getOrElse(2) { 100 } + 50) / 100
                val color = if (style == null) 0 else (style.color and 0xffffff) or (alpha shl 24)
                EsenhoNativeBridge.nativeStrokeRegionSet(index, points, ends, trajectory.evenOdd,
                    if (trajectory.applyMode == VectorTrajectoryApplyMode.SOLID_FILL) 2 else 3,
                    toNativeColor(color), if(trajectory.lensConfig.filterId=="gaussian_blur") "blur" else trajectory.lensConfig.filterId, trajectory.lensConfig.param1, trajectory.lensConfig.param2)
            }
            else -> {
                if (style == null || selectedJsBrush != null || selectedWasmBrush != null) return false
                val current = TrajectoryAppearance.capture(this)
                val presetBefore=selectedPreset;val brushBefore=selectedBrush
                val scriptBefore=selectedJsBrush;val wasmBefore=selectedWasmBrush
                val baseBefore=baseSettings
                val colorBefore=currentColor;val toolBefore=currentTool;val surfaceBefore=drawingSurface
                try {
                    if (!style.restoreBrush(this)) return false
                    val prepared = trajectory.prepareRecordedPaint(this,style,dynamics) ?: return false
                    val painted=EsenhoNativeBridge.nativeStrokePaintSet(index,prepared.points,prepared.changes,toNativeColor(style.color),
                        style.seed,style.surface,style.isEraser)
                    if(painted && trajectory.applyMode==VectorTrajectoryApplyMode.BRUSH_FILL && trajectory.fillConfig.autoClip) {
                        val (points,ends)=VectorTrajectoryApplicator.regionGeometry(trajectory)
                        EsenhoNativeBridge.nativeStrokeRegionSet(index,points,ends,trajectory.evenOdd,4,0,null,0,0)
                    } else painted
                } finally {
                    current?.restoreBrush(this,presetBefore)
                    selectedPreset=presetBefore;selectedBrush=brushBefore;selectedJsBrush=scriptBefore;selectedWasmBrush=wasmBefore;baseSettings=baseBefore
                    currentColor=colorBefore;currentTool=toolBefore;selectSurface(surfaceBefore,persistPreference=false)
                }
            }
        }
        if (!result) return false
        if (style != null) trajectory.appearance = style
        return EsenhoNativeBridge.nativeStrokeObjectMetadataSet(index, trajectory.id, trajectoryMetadata(trajectory)) &&
            EsenhoNativeBridge.nativeStrokeObjectVisibleSet(index,trajectory.visible && isVectorTrajectoryGroupVisible(trajectory.id))
    }

    /** Paths come directly from layer stroke logs; there is no second object collection. */
    fun trajectoryPaths(): List<FloatArray> = layers.filter { it.visible && isRasterLayerGroupVisible(it.id) }
        .flatMap { layer -> recordedStrokes(layer.id).filter { it.inkless && !it.legacy && it.index != selectedStrokeIndex }
            .mapNotNull { EsenhoNativeBridge.nativeStrokeObjectSamples(it.index) } }

    fun setSelectedStrokeInk(ink: Boolean): Boolean {
        val index = selectedStrokeIndex ?: return false
        if (!editableStrokes || isStrokeActive || transformState != null || selectionActive) return false
        val row = recordedStrokes().find { it.index == index && it.flags == 0 && !it.legacy } ?: return false
        if (ink == !row.inkless) return true
        val rich=vectorTrajectories.firstOrNull { it.id==row.objectId }
        if(rich!=null) {
            val token=pushUndoSnapshot();if(token==0L) return false
            val ok=if(ink) recordTrajectoryApplication(rich,rich.appearance ?: currentTrajectoryAppearance(rich),rich.stroke?.settings?.dynamics)
                else EsenhoNativeBridge.nativeStrokeSetInk(index,false,null,0)>=0
            if(!ok) { EsenhoNativeBridge.nativeCancelStroke();return false }
            selectedStrokeIndex=index;strokeMoveMode=true;captureCurrentFrame();rasterBitmap();return true
        }
        if (ink && (selectedJsBrush != null || selectedWasmBrush != null)) return false
        val path = if (ink) EsenhoNativeBridge.nativeStrokeObjectSamples(index)?.let { trajectoryDynamics.bake(it) } ?: return false else null
        if (pushUndoSnapshot() == 0L) return false
        EsenhoNativeBridge.nativeStrokeRecordingIdentity(activeBrushId)
        val result = EsenhoNativeBridge.nativeStrokeSetInk(index, ink, path, toNativeColor(currentColor))
        if (result < 0) { EsenhoNativeBridge.nativeCancelStroke(); return false }
        if(!ink) ensureStrokeTrajectory(result,recordHistory=false)
        selectedStrokeIndex = result
        strokeMoveMode = true
        captureCurrentFrame(); rasterBitmap()
        return true
    }

    internal fun beginCurveStroke(x: Float, y: Float, pressure: Float, tiltX: Int = 0, tiltY: Int = 0) {
        EsenhoNativeBridge.nativeStrokeRecordingIdentity(activeBrushId)
        curveRuntime.begin(x, y, pressure, tiltX, tiltY)
    }

    internal fun eventCurveStroke(x: Float, y: Float, pressure: Float, tiltX: Int = 0, tiltY: Int = 0) =
        curveRuntime.event(x, y, pressure, tiltX, tiltY)

    internal fun emitTrajectoryCurveStroke(
        state: Int,
        x: Float,
        y: Float,
        previousX: Float,
        previousY: Float,
        eraser: Int,
        pressure: Int,
        tiltX: Int = 0,
        tiltY: Int = 0,
        widthScale: Float? = null,
        uniformWidth: Boolean = false,
    ) {
        curveRuntime.applyAt(x, y)
        if (widthScale != null) {
            val size = curveRuntime.effective(1, brushSize.roundToInt())
            if (uniformWidth) EsenhoNativeBridge.nativeBrushSetParam(39, 0)
            EsenhoNativeBridge.nativeBrushSetSize((size * widthScale).roundToInt().coerceIn(1, 100).toFloat())
        }
        EsenhoNativeBridge.nativeStrokeExt(
            state, x, y, previousX, previousY,
            nativeCurveStrokeColor(), eraser, pressure, tiltX, tiltY,
        )
    }

    private fun emitCurveStroke(state: Int, x: Float, y: Float, previousX: Float, previousY: Float,
        color: Int, eraser: Int, pressure: Int, tiltX: Int, tiltY: Int) {
        curveRuntime.applyAt(x, y)
        EsenhoNativeBridge.nativeStrokeExt(state, x, y, previousX, previousY, color, eraser, pressure, tiltX, tiltY)
    }
    val realismParameters = mutableListOf<BrushRealismParameter>()
    val presetCatalog = mutableListOf<BrushPresetModel>()
    // Removed presets stay resolvable for old documents and scripts, but are
    // kept out of the user-facing catalog and library listings.
    val legacyPresetCatalog = mutableListOf<BrushPresetModel>()
    val brushCatalog = mutableListOf<BrushModel>()
    val filterCatalog = mutableListOf<FilterModel>()
    var selectedPreset: BrushPresetModel? = null
        private set
    private var baseSettings: BrushPresetModel? = null
    internal val brushSettings get() = selectedPreset ?: baseSettings
    private var parametricTextureSlot = -1
    internal fun parametricParameterState() = ParametricBrushParameterState(
        shapeId = getPresetParam(14),
        hasTexture = getPresetParam(13) > 0 || parametricTextureSlot >= 0,
        granulation = getPresetParam(52),
        mode = getPresetParam(15),
        paperResponse = getPresetParam(67),
    )
    private val liveBrushSliderParams = mutableMapOf(
        3 to 75, 4 to 100, 5 to 5, 6 to 0, 7 to 100, 8 to 0, 9 to 32,
        10 to 0, 11 to 0, 12 to 0, 17 to 100, 19 to 30, 20 to 50, 21 to 100,
        27 to 0, 28 to 0, 29 to 0, 30 to 0
    )
    private val proceduralToolStates = mutableMapOf<String, JSONObject>()
    var selectedBrush: BrushModel? = null
        private set

    val activeBrushDisplayName: String
        get() = selectedPreset?.name ?: selectedWasmBrush?.title ?: selectedBrush?.title ?: selectedJsBrush?.title ?: "Pincel"

    val activeBrushId: String?
        get() = selectedPreset?.let { "preset:${it.id}" } ?: activeLibraryId

    val activeLibraryId: String?
        get() = selectedWasmBrush?.let { "wasm:${it.id}" } ?: selectedJsBrush?.let { "js:${it.id}" } ?: activeModel?.let { "brush:${it.id}" }
    val activeModel: BrushModel?
        get() = selectedBrush ?: brushCatalog.find { it.id == selectedPreset?.engine }
    private val lastPresetByBrush = mutableMapOf<String, String>()
    private fun modelFor(id: String): BrushModel? = if (id.startsWith("js:")) {
        jsBrushCatalog.find { "js:${it.id}" == id }?.let { runCatching { it.model() }.getOrNull() }
    } else brushCatalog.find { it.id == id }

    // Layer Stack
    val layers = mutableListOf<LayerModel>()
    val layerNames = mutableMapOf<Int, String>()
    val layerBaseOpacities = mutableMapOf<Int, Int>()
    val layerBaseVisibility = mutableMapOf<Int, Boolean>()
    val rasterLayerGroups = linkedMapOf<String, RasterLayerGroup>()
    val rasterGroupOrder = mutableListOf<String>()
    private var nextRasterGroupId = 1
    var activeLayerIndex: Int = 3

    // Vector Trajectories (stored in project & object list, applied on demand to active raster layer)
    val vectorTrajectories = mutableListOf<VectorTrajectoryObject>()
    var selectedVectorTrajectoryId: String? = null
    val selectedVectorTrajectoryIds = linkedSetOf<String>()
    var vectorTrajectoriesRevision: Int = 0
        private set
    var vectorTrajectorySnapEnabled: Boolean = false
    var trajectoryToolSyncEnabled: Boolean = true
    private var trajectoryToolSyncDepth: Int = 0
    private var lastTrajectoryPatchUndoToken: Long = 0L
    private var lastTrajectoryPatchKey: String? = null
    private var lastTrajectoryPatchTimeMs: Long = 0L
    private val trajectoryPatchCoalesceWindowMs: Long = 600L
    val trajectorySnapConfig = TrajectorySnapConfig()
    val rulerTrajectories = mutableListOf<RulerTrajectory>()
    var trajectoryOverlayRevision: Int = 0
        private set
    val vectorTrajectoryController = VectorTrajectoryController(this)
    private var copiedTrajectoryPaint: TrajectoryPaintStyle? = null
    val hasCopiedTrajectoryAppearance get() = copiedTrajectoryPaint != null
    var lastTrajectoryBrush: TrajectoryAppearance? = null
        private set

    internal inline fun <T> restoringBrush(block: () -> T): T = withoutTrajectoryToolSync(block)

    internal inline fun <T> withoutTrajectoryToolSync(block: () -> T): T {
        trajectoryToolSyncDepth++
        try {
            return block()
        } finally {
            trajectoryToolSyncDepth--
        }
    }

    fun endTrajectoryToolGesture() {
        lastTrajectoryPatchKey = null
        lastTrajectoryPatchUndoToken = 0L
        lastTrajectoryPatchTimeMs = 0L
    }

    fun exitTrajectoryMode() {
        endTrajectoryToolGesture()
        vectorTrajectoryController.onCancel()
        vectorTrajectoryController.finishAdjustment(false)
        vectorTrajectoryController.tool = VectorTrajectoryTool.NONE
        vectorTrajectoryController.penTrajectoryId = null
        selectVectorTrajectory(null)
    }

    private fun syncEditorFromTrajectory(trajectory: VectorTrajectoryObject) {
        // Trajectories render with the editor's live brush; selecting one never replaces the user's tool.
    }

    internal fun onRasterToolChanged(patch: TrajectoryToolPatch) {
        // Kept for call-site compatibility. Trajectories no longer store or follow a per-trajectory brush.
    }

    fun notifyTrajectoryOverlayChanged() {
        trajectoryOverlayRevision++
        vectorTrajectoriesRevision++
    }

    fun addRulerTrajectory(axis: RulerTrajectoryAxis, position: Float): RulerTrajectory {
        val g = RulerTrajectory(axis = axis, position = position)
        rulerTrajectories.add(g)
        notifyTrajectoryOverlayChanged()
        return g
    }

    fun removeRulerTrajectory(id: String) {
        if (rulerTrajectories.removeAll { it.id == id }) {
            notifyTrajectoryOverlayChanged()
        }
    }

    fun clearRulerTrajectories() {
        if (rulerTrajectories.isNotEmpty()) {
            rulerTrajectories.clear()
            notifyTrajectoryOverlayChanged()
        }
    }

    // JS Procedural Brushes (QuickJS runtime, works offline on Android & Desktop)
    val jsBrushCatalog by lazy { storageManager.loadJsBrushes().toMutableList() }
    var selectedJsBrush: JsProceduralBrushDef? = null
    var jsBrushesRevision: Int = 0
        private set
    val jsBrushRuntime = JsProceduralBrushRuntime(this)

    // Embedded wasm3 plugins (brushes & filters)
    val wasmBrushCatalog = mutableListOf<WasmBrushDef>()
    var selectedWasmBrush: WasmBrushDef? = null
    val wasmBrushRuntime = WasmBrushRuntime(this)

    fun loadWasmBrush(bytes: ByteArray, sourcePath: String = "", manifestJson: JSONObject? = null): WasmBrushDef {
        val def = WasmBrushDef.fromBytes(bytes, sourcePath = sourcePath, manifestJson = manifestJson)
        val idx = wasmBrushCatalog.indexOfFirst { it.id == def.id }
        if (idx >= 0) wasmBrushCatalog[idx] = def else wasmBrushCatalog.add(def)
        if (selectedWasmBrush?.id == def.id) selectedWasmBrush = def
        return def
    }

    fun selectWasmBrush(id: String): Boolean {
        val def = wasmBrushCatalog.firstOrNull { it.id == id } ?: return false
        withoutTrajectoryToolSync {
            endCurveStroke()
            rememberProceduralToolState()
            selectedPreset = null
            selectedBrush = null
            selectedJsBrush = null
            selectedWasmBrush = def
            EsenhoNativeBridge.nativeBrushReset()
            EsenhoNativeBridge.nativeSelectBrush(null)
            EsenhoNativeBridge.nativeBrushSetPressureMap(0, 100, 0, 1f)
            EsenhoNativeBridge.nativeBrushSetProceduralSpacing(def.spacing)
            EsenhoNativeBridge.nativeBrushSetProceduralOpacity(brushOpacity)
            EsenhoNativeBridge.nativeBrushSetSymmetry(symmetryMode.id)
            setPresetParam(4, 100)
            currentTool = ToolMode.BRUSH
        }
        return true
    }

    fun deleteWasmBrush(id: String): Boolean {
        val removed = wasmBrushCatalog.removeAll { it.id == id }
        if (removed && selectedWasmBrush?.id == id) {
            wasmBrushRuntime.cancel()
            selectedWasmBrush = null
        }
        return removed
    }

    fun setWasmBrushParam(index: Int, value: Int): Boolean {
        val def = selectedWasmBrush ?: return false
        val param = def.params.getOrNull(index) ?: return false
        param.currentVal = value.coerceIn(param.min, param.max)
        wasmBrushRuntime.setParam(index, param.currentVal)
        return true
    }

    fun applyWasmFilter(bytes: ByteArray, p1: Int = 0, p2: Int = 0): String? {
        EsenhoNativeBridge.nativePushUndo()
        val err = EsenhoNativeBridge.nativeWasmFilterApply(bytes, p1, p2)?.decodeToString()
        if (err != null) {
            EsenhoNativeBridge.nativeUndo()
            return err
        }
        return null
    }

    fun saveJsBrush(def: JsProceduralBrushDef): Boolean {
        val builtins = runCatching { def.model().builtinPresets() }.getOrNull() ?: return false
        if (!storageManager.saveJsBrushes(jsBrushCatalog.filterNot { it.id == def.id } + def)) return false
        val idx = jsBrushCatalog.indexOfFirst { it.id == def.id }
        if (idx >= 0) {
            jsBrushCatalog[idx] = def
        } else {
            jsBrushCatalog.add(def)
        }
        presetCatalog.removeAll { !it.isCustom && it.engine == "js:${def.id}" }
        presetCatalog.addAll(builtins)
        lastPresetByBrush.remove("js:${def.id}")
        if (selectedJsBrush?.id == def.id && selectedPreset?.brushSnapshot == null) activateJsBrush(def, null, null)
        proceduralToolStates.remove("js:${def.id}")
        jsBrushesRevision++
        return true
    }

    fun selectJsBrush(id: String): Boolean {
        val def = jsBrushCatalog.firstOrNull { it.id == id } ?: return false
        val model = modelFor("js:$id") ?: return false
        val wasTopLevel = trajectoryToolSyncDepth == 0
        val ok = withoutTrajectoryToolSync {
            if (selectDefaultPreset(model)) true
            else {
                activateJsBrush(def, proceduralToolStates[model.id] ?: storageManager.loadFavoriteToolState(model.id), null)
                true
            }
        }
        if (ok && wasTopLevel) {
            TrajectoryAppearance.capture(this)?.let { captured ->
                val hasColor = selectedPreset?.color?.startsWith("#") == true
                onRasterToolChanged(TrajectoryToolPatch.FullBrush(captured, applyColor = hasColor))
            }
        }
        return ok
    }

    /** Activate a trajectory snapshot without adding it to the user's catalog. */
    internal fun selectCapturedBrush(preset: BrushPresetModel, script: JsProceduralBrushDef?): Boolean {
        if (script != null) {
            activateJsBrush(script, preset.pluginState, preset.editableCopy())
        } else {
            if (modelFor(preset.engine) == null) return false
            selectPreset(preset.copy(brushSnapshot = null), restoreFavoriteState = false)
        }
        selectedPreset?.brushSnapshot = preset.brushSnapshot?.let { JSONObject(it.toString()) }
        if (selectedBrush != null) {
            fun assetSlot(id: String): Int? = customBrushAssetSlots[id]
                ?: storageManager.loadCustomBrushAsset(id)?.let { bitmap ->
                    try { EsenhoNativeBridge.nativeCreateBrushAsset(bitmap).takeIf { it >= 0 }
                        ?.also { customBrushAssetSlots[id] = it } }
                    finally { bitmap.recycle() }
                }
            if (preset.customShapeAsset.isNotBlank()) assetSlot(preset.customShapeAsset)?.let { slot ->
                brushSettings?.customShapeAsset = preset.customShapeAsset
                EsenhoNativeBridge.nativeBrushSetParam(14, slot)
            }
            if (preset.customTextureAsset.isNotBlank()) assetSlot(preset.customTextureAsset)?.let { slot ->
                brushSettings?.customTextureAsset = preset.customTextureAsset
                EsenhoNativeBridge.nativeBrushSetParam(18, slot)
            }
        }
        return true
    }

    private fun activateJsBrush(def: JsProceduralBrushDef, saved: JSONObject?, preset: BrushPresetModel?) {
        withoutTrajectoryToolSync {
            endCurveStroke()
            rememberProceduralToolState()
            selectedWasmBrush = null
            val model = def.model().withSettings(saved)
            selectedPreset = preset
            selectedBrush = model
            val spacing = saved?.optJSONObject("liveParams")?.optInt("5", (def.spacing * 100).roundToInt())
            selectedJsBrush = def.copy(params = def.valuesFor(model), spacing = spacing?.let { it / 100f } ?: def.spacing)
            EsenhoNativeBridge.nativeBrushReset()
            EsenhoNativeBridge.nativeSelectBrush(null)
            brushSize = saved?.optDouble("size", brushSize.toDouble())?.toFloat() ?: brushSize
            brushOpacity = saved?.optDouble("opacity", brushOpacity.toDouble())?.toFloat() ?: brushOpacity
            liveBrushSliderParams[5] = (selectedJsBrush!!.spacing * 100).roundToInt()
            EsenhoNativeBridge.nativeBrushSetPressureMap(0, 100, 0, 1f)
            EsenhoNativeBridge.nativeBrushSetParam(38, symmetryMode.id)
            setPresetParam(4, saved?.optJSONObject("liveParams")?.optInt("4", 100) ?: 100)
            restorePluginImages(model, saved)
            brushCurves.activate(activeBrushId!!, if (saved?.has("curve_bindings") == true)
                readBrushParameterCurves(saved.optJSONArray("curve_bindings")) else preset?.curveBindings.orEmpty())
            preset?.color?.takeIf { it.startsWith("#") }?.let { runCatching { currentColor = Color.parseColor(it) } }
            currentTool = if (preset?.eraser == 1) ToolMode.ERASER else ToolMode.BRUSH
            jsBrushesRevision++
        }
    }

    fun deleteJsBrush(id: String): Boolean {
        val owner = "js:$id"
        fun dependsOnSource(preset: BrushPresetModel) = preset.engine == owner && preset.brushSnapshot == null
        if (jsBrushCatalog.none { it.id == id }) return false
        if (!storageManager.saveJsBrushes(jsBrushCatalog.filterNot { it.id == id })) return false
        if (presetCatalog.any { it.isCustom && dependsOnSource(it) } &&
            !storageManager.saveCustomPresets(presetCatalog.filter { it.isCustom && !dependsOnSource(it) })) {
            storageManager.saveJsBrushes(jsBrushCatalog)
            return false
        }
        jsBrushCatalog.removeAll { it.id == id }
        presetCatalog.removeAll { dependsOnSource(it) }
        if (selectedJsBrush?.id == id && selectedPreset?.brushSnapshot == null) {
            presetCatalog.firstOrNull()?.let { selectPreset(it) }
            storageManager.saveSessionState(selectedPreset?.id, activePaletteId, currentColor)
        }
        proceduralToolStates.remove(owner)
        lastPresetByBrush.remove(owner)
        jsBrushesRevision++
        return true
    }

    fun notifyVectorTrajectoriesChanged() {
        vectorTrajectoriesRevision++
    }

    fun selectedVectorTrajectory(): VectorTrajectoryObject? =
        vectorTrajectories.firstOrNull { it.id == selectedVectorTrajectoryId }

    fun availableTextFonts(): List<String> = VectorFont.availableFamilies()

    fun measureTextWidth(
        text: String,
        size: Float = 48f,
        family: String = "sans",
        weight: String = "normal",
        style: String = "normal",
    ): Float = VectorFont.measure(text, size, family, weight, style)

    fun textOutline(
        text: String,
        size: Float = 48f,
        family: String = "sans",
        weight: String = "normal",
        style: String = "normal",
    ): List<List<Pair<Float, Float>>> = VectorFont.outline(text, size, family, weight, style)

    fun addTextVectorTrajectory(
        text: String,
        size: Float = 48f,
        family: String = "sans",
        weight: String = "normal",
        style: String = "normal",
        x: Float = width * 0.25f,
        y: Float = height * 0.5f,
    ): VectorTrajectoryObject? {
        val rawContours = VectorFont.outline(text, size, family, weight, style)
        if (rawContours.isEmpty()) return null
        val contours = rawContours.mapNotNull { pts ->
            if (pts.size < 3) null
            else VectorTrajectoryContour(
                pts.map { (px, py) -> VectorTrajectoryNode(x + px, y + py) }.toMutableList(),
                closed = true,
            )
        }
        if (contours.isEmpty()) return null
        val trajectory = VectorTrajectoryObject(
            name = "Texto: ${text.take(16)}",
            closed = true,
            evenOdd = true,
            nodes = contours.first().nodes,
            subPaths = contours.drop(1).toMutableList(),
            applyMode = VectorTrajectoryApplyMode.SOLID_FILL,
        )
        return addVectorTrajectory(trajectory)
    }

    private data class VectorTrajectoryEdit(
        val serial: Long,
        val paintedLayer: Int?,
        val before: List<VectorTrajectoryObject>,
        val beforeSelectedId: String?,
        var after: List<VectorTrajectoryObject>,
        var afterSelectedId: String?,
        val beforeFolderMembership: Map<String, List<String>>,
        var afterFolderMembership: Map<String, List<String>>,
        val beforeSelectedIds: List<String>,
        val afterSelectedIds: List<String>,
    )
    private val vectorTrajectoryHistory = mutableMapOf<Long, VectorTrajectoryEdit>()
    private val redoVectorTrajectoryTokens = mutableSetOf<Long>()
    private val redoGroupEditTokens = mutableSetOf<Long>()

    private fun captureVectorTrajectoryState(): VectorTrajectorySnapshot {
        val snapTrajectories = ArrayList<VectorTrajectoryObject>(vectorTrajectories.size)
        for (i in vectorTrajectories.indices) snapTrajectories.add(vectorTrajectories[i].historySnapshot())
        return VectorTrajectorySnapshot(snapTrajectories, selectedVectorTrajectoryId, selectedVectorTrajectoryIds.toList())
    }

    private fun captureVectorTrajectoryFolderMembership(): Map<String, List<String>> =
        rasterLayerGroups.mapValues { it.value.vectorTrajectoryIds.toList() }

    internal fun recordVectorTrajectoryEdit(
        before: VectorTrajectorySnapshot,
        beforeFolderMembership: Map<String, List<String>> = captureVectorTrajectoryFolderMembership(),
        token: Long = pushUndoSnapshot(),
        paintedLayer: Int? = null,
        beforeSelectedIds: List<String> = before.selectedIds,
    ): Boolean {
        try {
            check(token!=0L) { "Não foi possível criar o histórico" }
            syncTrajectoryObjects()
        } catch(failure:RuntimeException) {
            if(token!=0L) EsenhoNativeBridge.nativeCancelStroke()
            pendingTrajectoryInk.clear();trajectoryReplacementSources.clear();trajectoryInsertionAnchors.clear()
            vectorTrajectories.clear();vectorTrajectories.addAll(before.trajectories.map { it.deepCopy() })
            selectedVectorTrajectoryId=before.selectedId;selectedVectorTrajectoryIds.clear();selectedVectorTrajectoryIds.addAll(before.selectedIds)
            rasterLayerGroups.values.forEach { group -> group.vectorTrajectoryIds.clear();group.vectorTrajectoryIds.addAll(beforeFolderMembership[group.id].orEmpty()) }
            strokeObjectsLoadWarning=failure.message ?: "Não foi possível atualizar o objeto gravado"
            vectorTrajectoriesRevision++
            return false
        }
        val after = captureVectorTrajectoryState()
        val afterFolderMembership = captureVectorTrajectoryFolderMembership()
        if (token != 0L) {
            vectorTrajectoryHistory[token] = VectorTrajectoryEdit(
                undoSnapshotSerial, paintedLayer,
                before.trajectories,
                before.selectedId,
                after.trajectories,
                after.selectedId,
                beforeFolderMembership,
                afterFolderMembership,
                beforeSelectedIds,
                after.selectedIds,
            )
        }
        return true
    }

    internal fun beginVectorTrajectoryUndoSnapshot(): VectorTrajectorySnapshot =
        captureVectorTrajectoryState()

    private fun restoreVectorTrajectoryHistory(token: Long, redo: Boolean): Boolean {
        val edit = vectorTrajectoryHistory[token] ?: return false
        if (redo) redoVectorTrajectoryTokens.remove(token) else redoVectorTrajectoryTokens.add(token)
        val targetList = if (redo) edit.after else edit.before
        val targetSel = if (redo) edit.afterSelectedId else edit.beforeSelectedId
        vectorTrajectories.clear()
        val trajectoryIdSet = HashSet<String>(targetList.size * 2)
        for (i in targetList.indices) {
            val restored = targetList[i].deepCopy()
            vectorTrajectories.add(restored)
            trajectoryIdSet.add(restored.id)
        }
        val targetFolderMembership = if (redo) edit.afterFolderMembership else edit.beforeFolderMembership
        rasterLayerGroups.values.forEach { group ->
            val ids = targetFolderMembership[group.id] ?: group.vectorTrajectoryIds
            group.vectorTrajectoryIds.clear()
            ids.forEach { id -> if (id in trajectoryIdSet) group.vectorTrajectoryIds.add(id) }
        }
        val previousSelectedId = selectedVectorTrajectoryId
        val previousSelectedAppearance = selectedVectorTrajectory()?.appearance
        selectedVectorTrajectoryId = targetSel
        selectedVectorTrajectoryIds.clear()
        val targetSelectedIds = if (redo) edit.afterSelectedIds else edit.beforeSelectedIds
        targetSelectedIds.forEach { id -> if (id in trajectoryIdSet) selectedVectorTrajectoryIds.add(id) }
        targetSel?.let { selectedVectorTrajectoryIds.add(it) }
        edit.paintedLayer?.let { captureCurrentFrame(it) }
        vectorTrajectoryController.penTrajectoryId = null
        vectorTrajectoryController.selectedNodeIndex = -1
        vectorTrajectoryController.selectedNodeIndices.clear()
        endTrajectoryToolGesture()
        if (selectedVectorTrajectoryIds.size == 1) {
            selectedVectorTrajectory()?.let { restored ->
                if (restored.id != previousSelectedId || restored.appearance != previousSelectedAppearance) {
                    // Selection never writes into the editor brush.
                }
            }
        }
        vectorTrajectoriesRevision++
        return true
    }

    fun addVectorTrajectory(trajectory: VectorTrajectoryObject): VectorTrajectoryObject {
        val before = captureVectorTrajectoryState()
        vectorTrajectories.add(trajectory)
        trajectoryLayers.putIfAbsent(trajectory.id,activeLayerIndex)
        selectedVectorTrajectoryIds.clear()
        selectedVectorTrajectoryIds.add(trajectory.id)
        selectedVectorTrajectoryId = trajectory.id
        rememberTrajectoryBrush(trajectory)
        recordVectorTrajectoryEdit(before)
        vectorTrajectoriesRevision++
        return trajectory
    }

    fun isVectorTrajectorySelected(id: String): Boolean =
        id == selectedVectorTrajectoryId || id in selectedVectorTrajectoryIds

    fun selectedVectorTrajectories(): List<VectorTrajectoryObject> =
        vectorTrajectories.filter { isVectorTrajectorySelected(it.id) }

    fun selectVectorTrajectory(id: String?, additive: Boolean = false) {
        if (selectedVectorTrajectoryId != id || additive) vectorTrajectoryController.cancelPendingEdit()
        endTrajectoryToolGesture()
        if (!additive) {
            if (selectedVectorTrajectoryId != id) {
                vectorTrajectoryController.selectedNodeIndices.clear()
                vectorTrajectoryController.selectedNodeIndex = -1
            }
            selectedVectorTrajectoryIds.clear()
            if (id != null) selectedVectorTrajectoryIds.add(id)
            selectedVectorTrajectoryId = id
        } else if (id != null) {
            if (!selectedVectorTrajectoryIds.remove(id)) {
                selectedVectorTrajectoryIds.add(id)
                selectedVectorTrajectoryId = id
            } else {
                selectedVectorTrajectoryId = selectedVectorTrajectoryIds.lastOrNull()
            }
            vectorTrajectoryController.selectedNodeIndices.clear()
            vectorTrajectoryController.selectedNodeIndex = -1
        }
        vectorTrajectoriesRevision++
    }

    fun selectVectorTrajectories(ids: Collection<String>, additive: Boolean = false) {
        vectorTrajectoryController.cancelPendingEdit()
        endTrajectoryToolGesture()
        val idSet = ids.toSet()
        val validIds = vectorTrajectories.filter { it.id in idSet }.map { it.id }
        if (!additive) {
            selectedVectorTrajectoryIds.clear()
            selectedVectorTrajectoryIds.addAll(validIds)
        } else {
            for (id in validIds) {
                if (id !in selectedVectorTrajectoryIds) selectedVectorTrajectoryIds.add(id)
            }
        }
        selectedVectorTrajectoryId = selectedVectorTrajectoryIds.lastOrNull()
        vectorTrajectoryController.selectedNodeIndices.clear()
        vectorTrajectoryController.selectedNodeIndex = -1
        vectorTrajectoriesRevision++
    }

    fun toggleAllVectorTrajectoriesVisible() {
        if (vectorTrajectories.isEmpty()) return
        val before=captureVectorTrajectoryState()
        val target = vectorTrajectories.none { it.visible }
        vectorTrajectories.forEach { it.visible = target }
        recordVectorTrajectoryEdit(before)
        vectorTrajectoriesRevision++
    }

    fun removeVectorTrajectory(id: String): Boolean {
        val before = captureVectorTrajectoryState()
        val beforeFolderMembership = captureVectorTrajectoryFolderMembership()
        val removed = vectorTrajectories.removeAll { it.id == id }
        if (removed) {
            rasterLayerGroups.values.forEach { it.vectorTrajectoryIds.remove(id) }
            selectedVectorTrajectoryIds.remove(id)
            if (selectedVectorTrajectoryId == id) selectedVectorTrajectoryId = selectedVectorTrajectoryIds.lastOrNull() ?: vectorTrajectories.lastOrNull()?.id
            recordVectorTrajectoryEdit(before, beforeFolderMembership)
            vectorTrajectoriesRevision++
        }
        return removed
    }

    internal fun replaceVectorTrajectoryParts(originals: List<VectorTrajectoryObject>, parts: List<VectorTrajectoryObject>) {
        val before = captureVectorTrajectoryState()
        val selectedBefore = selectedVectorTrajectories().map { it.id }
        val folders = captureVectorTrajectoryFolderMembership()
        val ids = originals.map { it.id }.toSet()
        val primary = originals.first()
        val sourceLayer=trajectoryLayer(primary.id)
        val sourceHadInk=strokeIndexForTrajectory(primary.id)?.let { idx -> recordedStrokes(sourceLayer).find { it.index==idx }?.inkless==false } ?: false
        parts.forEach { trajectoryLayers[it.id]=sourceLayer;if(sourceHadInk) pendingTrajectoryInk.add(it.id) }
        parts.firstOrNull()?.let { trajectoryReplacementSources[it.id]=primary.id }
        parts.zipWithNext().forEach { (previous, next) -> trajectoryInsertionAnchors[next.id] = previous.id }
        val position = vectorTrajectories.takeWhile { it !== primary }.count { it.id !in ids }
        vectorTrajectories.removeAll { it.id in ids }
        vectorTrajectories.addAll(position, parts)
        rasterLayerGroups.values.forEach { group ->
            val previous = group.vectorTrajectoryIds.toList()
            group.vectorTrajectoryIds.clear()
            previous.forEach { id ->
                if (id == primary.id) group.vectorTrajectoryIds.addAll(parts.map { it.id })
                else if (id !in ids) group.vectorTrajectoryIds.add(id)
            }
        }
        selectedVectorTrajectoryIds.clear()
        selectedVectorTrajectoryId = parts.firstOrNull()?.id
        selectedVectorTrajectoryId?.let { selectedVectorTrajectoryIds.add(it) }
        vectorTrajectoryController.penTrajectoryId = null
        vectorTrajectoryController.selectedNodeIndex = -1
        vectorTrajectoryController.selectedNodeIndices.clear()
        recordVectorTrajectoryEdit(before, folders, beforeSelectedIds = selectedBefore)
        notifyVectorTrajectoriesChanged()
    }

    fun duplicateVectorTrajectory(id: String): VectorTrajectoryObject? {
        val src = vectorTrajectories.firstOrNull { it.id == id } ?: return null
        val copy = src.deepCopy().copy(
            id = java.util.UUID.randomUUID().toString(),
            name = "${src.name} Cópia",
        )
        val sourceLayer=trajectoryLayer(src.id)
        val hadInk=strokeIndexForTrajectory(src.id)?.let { idx -> recordedStrokes(sourceLayer).find { it.index==idx }?.inkless==false } ?: false
        if(hadInk) pendingTrajectoryInk.add(copy.id)
        trajectoryLayers[copy.id]=sourceLayer
        return addVectorTrajectory(copy)
    }

    fun renameVectorTrajectory(id: String, name: String) {
        val trajectory = vectorTrajectories.firstOrNull { it.id == id } ?: return
        val normalized = name.trim()
        if (normalized.isEmpty() || trajectory.name == normalized) return
        val before = captureVectorTrajectoryState()
        trajectory.name = normalized
        recordVectorTrajectoryEdit(before)
        vectorTrajectoriesRevision++
    }

    fun toggleVectorTrajectoryVisible(id: String) {
        val g = vectorTrajectories.firstOrNull { it.id == id } ?: return
        val before=captureVectorTrajectoryState()
        g.visible = !g.visible
        recordVectorTrajectoryEdit(before)
        vectorTrajectoriesRevision++
    }

    fun toggleVectorTrajectoryLocked(id: String) {
        val g = vectorTrajectories.firstOrNull { it.id == id } ?: return
        val before=captureVectorTrajectoryState()
        g.locked = !g.locked
        recordVectorTrajectoryEdit(before)
        vectorTrajectoriesRevision++
    }

    fun toggleVectorTrajectoryGeometryLocked(id: String) {
        if (vectorTrajectories.firstOrNull { it.id == id }?.locked != false) return
        vectorTrajectoryController.onCancel()
        vectorTrajectoryController.finishAdjustment(false)
        val trajectory = vectorTrajectories.firstOrNull { it.id == id } ?: return
        val before = captureVectorTrajectoryState()
        trajectory.geometryLocked = !trajectory.geometryLocked
        if (vectorTrajectoryController.penTrajectoryId == id) vectorTrajectoryController.finishPen()
        vectorTrajectoryController.clearNodeSelection()
        recordVectorTrajectoryEdit(before)
        notifyVectorTrajectoriesChanged()
    }

    fun copyTrajectoryAppearance(id: String): Boolean {
        val trajectory = vectorTrajectories.firstOrNull { it.id == id } ?: return false
        val style = trajectory.appearance ?: return false
        if (!trajectory.supportsAppearance || (!style.hasBrush && trajectory.applyMode != VectorTrajectoryApplyMode.SOLID_FILL)) return false
        copiedTrajectoryPaint = TrajectoryPaintStyle(
            trajectory.applyMode,
            trajectory.fillConfig,
            style.copy(params = style.params.toList(), curves = style.curves.toList(), pluginParams = style.pluginParams.toList()),
        )
        notifyVectorTrajectoriesChanged()
        return true
    }

    private fun trajectoryForPaintAction(id: String): VectorTrajectoryObject? {
        if (vectorTrajectories.firstOrNull { it.id == id }?.locked != false) return null
        vectorTrajectoryController.onCancel()
        vectorTrajectoryController.finishAdjustment(false)
        return vectorTrajectories.firstOrNull { it.id == id }
    }

    fun pasteTrajectoryAppearance(id: String): Boolean {
        val paint = copiedTrajectoryPaint ?: return false
        val trajectory = trajectoryForPaintAction(id) ?: return false
        if (trajectory.applyMode == paint.mode && trajectory.fillConfig == paint.fill && trajectory.appearance == paint.appearance) return false
        setTrajectoryPaint(
            trajectory,
            mode = paint.mode,
            fill = paint.fill,
            style = paint.appearance.copy(
                params = paint.appearance.params.toList(),
                curves = paint.appearance.curves.toList(),
                pluginParams = paint.appearance.pluginParams.toList(),
            ),
        )
        if (selectedVectorTrajectoryIds.size == 1 && selectedVectorTrajectoryId == trajectory.id) {
            syncEditorFromTrajectory(trajectory)
        }
        return true
    }

    fun reapplyLastTrajectoryBrush(id: String): Boolean {
        val brush = lastTrajectoryBrush ?: return false
        val trajectory = trajectoryForPaintAction(id) ?: return false
        if (!trajectory.usesBrushAppearance) return false
        val style = brush.copy(
            reversed = trajectory.appearance?.reversed ?: false,
            scaleWidth = trajectory.appearance?.scaleWidth ?: false,
        )
        if (trajectory.appearance == style) return false
        setTrajectoryAppearance(trajectory, style)
        if (selectedVectorTrajectoryIds.size == 1 && selectedVectorTrajectoryId == trajectory.id) {
            syncEditorFromTrajectory(trajectory)
        }
        return true
    }

    private fun rememberTrajectoryBrush(trajectory: VectorTrajectoryObject) {
        val s = trajectory.appearance ?: return
        if (trajectory.usesBrushAppearance && s.hasBrush) {
            lastTrajectoryBrush = s.copy(params = s.params.toList(), curves = s.curves.toList(), pluginParams = s.pluginParams.toList())
        }
    }

    fun updateVectorTrajectory(id: String, mutate: (VectorTrajectoryObject) -> Unit) {
        val g = vectorTrajectories.firstOrNull { it.id == id } ?: return
        val protected = if (!g.geometryEditable) g.copy(nodes = g.nodes.mapTo(mutableListOf()) { it.copy() },
            subPaths = g.subPaths.mapTo(mutableListOf()) { it.copy(nodes = it.nodes.mapTo(mutableListOf()) { n -> n.copy() }) }) else null
        val previous = g.stroke?.let { g.nodes.map { n -> n.copy() } }
        val closed = g.closed
        mutate(g)
        if (protected != null) {
            g.nodes.clear(); g.nodes.addAll(protected.nodes)
            g.subPaths.clear(); g.subPaths.addAll(protected.subPaths)
            g.closed = protected.closed
            g.evenOdd = protected.evenOdd
        }
        g.invalidateGeometry(edited = closed != g.closed || previous != g.nodes)
        vectorTrajectoriesRevision++
    }

    fun editVectorTrajectory(id: String, mutate: (VectorTrajectoryObject) -> Unit): Boolean {
        val g = vectorTrajectories.firstOrNull { it.id == id } ?: return false
        if (!g.geometryEditable) return false
        val before = captureVectorTrajectoryState()
        updateVectorTrajectory(id, mutate)
        recordVectorTrajectoryEdit(before)
        return true
    }

    fun combineVectorTrajectories(ids: List<String>, op: VectorTrajectoryBooleanOp): VectorTrajectoryObject? {
        val targets = ids.mapNotNull { id -> vectorTrajectories.firstOrNull { it.id == id } }
        val combined = VectorTrajectoryObject.combineBoolean(targets, op) ?: return null
        val source = targets.firstOrNull()
        if (source != null) {
            combined.applyMode = source.applyMode
            combined.fillConfig = source.fillConfig
            combined.lensConfig = source.lensConfig
        }
        return addVectorTrajectory(combined)
    }

    fun setTrajectoryPaint(
        trajectory: VectorTrajectoryObject,
        mode: VectorTrajectoryApplyMode = trajectory.applyMode,
        fill: VectorTrajectoryFillConfig = trajectory.fillConfig,
        style: TrajectoryAppearance? = null,
    ) {
        if (trajectory.locked || vectorTrajectories.none { it === trajectory }) return
        if (trajectory.applyMode == mode && trajectory.fillConfig == fill &&
            (style == null || trajectory.appearance == style)) return
        val before = captureVectorTrajectoryState()
        trajectory.applyMode = mode
        trajectory.fillConfig = fill
        if (style != null) trajectory.appearance = style
        trajectory.pendingLegacyToolMode = null
        rememberTrajectoryBrush(trajectory)
        recordVectorTrajectoryEdit(before)
        vectorTrajectoriesRevision++
    }

    fun setTrajectoryAppearance(trajectory: VectorTrajectoryObject, style: TrajectoryAppearance) = setTrajectoryPaint(trajectory, style = style)

    fun updateSelectedTrajectoryAppearance(change: TrajectoryAppearanceChange): Int {
        vectorTrajectoryController.onCancel()
        vectorTrajectoryController.finishAdjustment(false)
        val updates = selectedVectorTrajectories().filter { !it.locked }.mapNotNull { trajectory ->
            val solid = trajectory.applyMode == VectorTrajectoryApplyMode.SOLID_FILL
            if (!solid && !trajectory.usesBrushAppearance) return@mapNotNull null
            val existing = trajectory.appearance?.takeIf { solid || it.hasBrush }
            val style = existing ?: if (solid) TrajectoryAppearance.solid(this) else TrajectoryAppearance.capture(this)
            val next = style?.let { change.apply(it, !solid) } ?: return@mapNotNull null
            if (trajectory.appearance == next) null else trajectory to next
        }
        if (updates.isEmpty()) return 0
        val before = captureVectorTrajectoryState()
        val selectedBefore = selectedVectorTrajectories().map { it.id }
        updates.forEach { (trajectory, style) ->
            trajectory.appearance = style
            trajectory.pendingLegacyToolMode = null
            rememberTrajectoryBrush(trajectory)
        }
        recordVectorTrajectoryEdit(before, beforeSelectedIds = selectedBefore)
        notifyVectorTrajectoriesChanged()
        return updates.size
    }

    internal fun trajectoryAsset(name: String, custom: String, texture: Boolean): Int {
        if (custom.isBlank()) return EsenhoNativeBridge.nativeTrajectoryAsset(name, texture)
        return customBrushAssetSlots[custom] ?: storageManager.loadCustomBrushAsset(custom)?.let { image ->
            try {
                EsenhoNativeBridge.nativeCreateBrushAsset(image).takeIf { it >= 0 }?.also { customBrushAssetSlots[custom] = it }
            } finally { image.recycle() }
        } ?: if (texture) -1 else 0
    }

    internal fun currentTrajectoryAppearance(trajectory: VectorTrajectoryObject): TrajectoryAppearance? =
        when (trajectory.applyMode) {
            VectorTrajectoryApplyMode.LENS_FILTER -> null
            VectorTrajectoryApplyMode.SOLID_FILL -> TrajectoryAppearance.solid(this)
            VectorTrajectoryApplyMode.STROKE, VectorTrajectoryApplyMode.BRUSH_FILL ->
                TrajectoryAppearance.capture(this)?.copy(
                    seed = 0,
                    reversed = vectorTrajectoryController.applyReversed,
                    scaleWidth = vectorTrajectoryController.applyScaleWidth,
                )
        }

    fun applyVectorTrajectory(id: String, keepTrajectory: Boolean = true): Boolean =
        applyTrajectoryTargets(listOf(id),keepTrajectory)

    fun applySelectedVectorTrajectories(keepTrajectory: Boolean = true): Boolean =
        applyTrajectoryTargets(selectedVectorTrajectories().map { it.id },keepTrajectory)

    private fun applyTrajectoryTargets(ids: List<String>, keepSource: Boolean): Boolean {
        if(!editableStrokes || isStrokeActive || transformState!=null || selectionActive) return false
        val sources=ids.mapNotNull { id -> vectorTrajectories.firstOrNull { it.id==id && !it.locked } }
        if(sources.isEmpty() || sources.any { trajectoryLayer(it.id)!=activeLayerIndex }) return false
        val before=captureVectorTrajectoryState();val folders=captureVectorTrajectoryFolderMembership()
        val token=pushUndoSnapshot();if(token==0L) return false
        val applied=mutableListOf<VectorTrajectoryObject>()
        for(source in sources) {
            val target=if(keepSource) source.deepCopy().copy(id=java.util.UUID.randomUUID().toString(),name="${source.name} · tinta") else source
            if(keepSource) {
                vectorTrajectories.add(target);trajectoryLayers[target.id]=activeLayerIndex
                rasterLayerGroups.values.filter { source.id in it.vectorTrajectoryIds }.forEach { it.vectorTrajectoryIds.add(target.id) }
            }
            val style=if(target.applyMode==VectorTrajectoryApplyMode.LENS_FILTER) null else currentTrajectoryAppearance(target)
            if(!recordTrajectoryApplication(target,style,target.stroke?.settings?.dynamics ?: vectorTrajectoryController.drawSettings.dynamics)) {
                EsenhoNativeBridge.nativeCancelStroke();restoreTrajectoryProjection();return false
            }
            applied.add(target)
        }
        selectedVectorTrajectoryIds.clear();selectedVectorTrajectoryIds.addAll(applied.map { it.id })
        selectedVectorTrajectoryId=applied.lastOrNull()?.id
        if(!recordVectorTrajectoryEdit(before,folders,token,activeLayerIndex)) return false
        selectedStrokeIndex=applied.lastOrNull()?.let { strokeIndexForTrajectory(it.id) }
        captureCurrentFrame();rasterBitmap();notifyVectorTrajectoriesChanged();return true
    }

    fun combineSelectedTrajectoriesCompound(): VectorTrajectoryObject? {
        val targets = selectedVectorTrajectories().filter { it.nodes.isNotEmpty() || it.subPaths.isNotEmpty() }
        if (targets.size < 2) return null
        val parts = mutableListOf<VectorTrajectoryContour>()
        for (g in targets) {
            if (g.nodes.isNotEmpty()) {
                parts.add(VectorTrajectoryContour(g.nodes.map { it.copy() }.toMutableList(), g.closed))
            }
            for (sp in g.subPaths) {
                if (sp.nodes.isNotEmpty()) {
                    parts.add(VectorTrajectoryContour(sp.nodes.map { it.copy() }.toMutableList(), sp.closed))
                }
            }
        }
        if (parts.isEmpty()) return null
        val first = parts.first()
        val combined = VectorTrajectoryObject(
            name = "Grupo ${vectorTrajectories.size + 1}",
            nodes = first.nodes,
            closed = first.closed,
            subPaths = parts.drop(1).toMutableList(),
            applyMode = targets.first().applyMode,
        )
        return addVectorTrajectory(combined)
    }

    fun selectVectorTrajectoryArea(id: String, op: SelectionOp): Boolean {
        val trajectory = vectorTrajectories.firstOrNull { it.id == id } ?: return false
        return VectorTrajectoryApplicator.selectTrajectoryArea(this, trajectory, op)
    }

    // History / Undo / Redo
    private val undoStack = ArrayDeque<Bitmap>()
    private val redoStack = ArrayDeque<Bitmap>()
    // Keep metadata and retained cel bitmaps aligned with the JNI pixel
    // snapshot stack, whose step limit follows the user setting.
    internal var maxUndoSteps = DEFAULT_UNDO_HISTORY_STEPS
    var historySteps: Int = DEFAULT_UNDO_HISTORY_STEPS
        private set

    /** Applies the step limit to both existing native stacks and future edits. */
    fun setHistorySteps(steps: Int): Int {
        val clamped = steps.coerceIn(MIN_UNDO_HISTORY_STEPS, MAX_UNDO_HISTORY_STEPS)
        val applied = EsenhoNativeBridge.nativeSetHistoryLimits(clamped, 0L)
        historySteps = applied
        maxUndoSteps = applied
        return applied
    }

    // Animation / Raster Animator
    val animationTracks = linkedMapOf<Int, AnimationTrack>()
    val animationFrames: MutableList<AnimationCel>
        get() = activeAnimationTrack().frames
    var currentFrameIndex: Int
        get() = activeAnimationTrack().activeCelIndex
        set(value) {
            val track = activeAnimationTrack()
            track.activeCelIndex = if (track.frames.isEmpty()) 0 else value.coerceIn(track.frames.indices)
        }
    var currentAnimationTick: Int = 0

    private data class LayerResizeHistory(
        val layerId: Int,
        val cel: AnimationCel,
        val before: Bitmap,
        val after: Bitmap,
        val snapshotSerial: Long
    )
    private val layerResizeHistory = linkedMapOf<Long, LayerResizeHistory>()
    private val redoLayerResizeTokens = mutableSetOf<Long>()
    private data class LayerOrderHistory(
        val before: List<Int>,
        var after: List<Int>,
        val snapshotSerial: Long
    )
    private val layerOrderHistory = linkedMapOf<Long, LayerOrderHistory>()
    private val redoLayerOrderTokens = mutableSetOf<Long>()
    private data class RasterLayerState(
        val name: String,
        val opacity: Int,
        val visible: Boolean,
        val blendMode: Int,
        val alphaLock: Boolean,
        val clipping: Boolean
    )
    private data class RasterLayerHistory(
        val layerId: Int,
        val before: RasterLayerState,
        var after: RasterLayerState,
        val snapshotSerial: Long
    )
    private val rasterLayerHistory = linkedMapOf<Long, RasterLayerHistory>()
    private val redoRasterLayerTokens = mutableSetOf<Long>()
    private var pendingLayerOpacityEdit: Pair<Int, Long>? = null
    private data class CelTimelineState(val duration: Int, val visible: Boolean, val opacity: Int)
    private data class CelTimelineHistory(
        val track: AnimationTrack,
        val cel: AnimationCel,
        val before: CelTimelineState,
        var after: CelTimelineState,
        val beforeTick: Int,
        var afterTick: Int,
        val snapshotSerial: Long
    )
    private val celTimelineHistory = linkedMapOf<Long, CelTimelineHistory>()
    private val redoCelTimelineTokens = mutableSetOf<Long>()
    private var pendingCelDurationEdit: Pair<String, Long>? = null
    private data class AnimationStructureHistory(
        val track: AnimationTrack,
        val before: List<AnimationCel>,
        var after: List<AnimationCel>,
        val beforeTick: Int,
        var afterTick: Int,
        val snapshotSerial: Long
    )
    private val animationStructureHistory = linkedMapOf<Long, AnimationStructureHistory>()
    private val redoAnimationStructureTokens = mutableSetOf<Long>()
    private data class LayerMergeHistory(
        val sourceLayerId: Int,
        val destinationLayerId: Int,
        val sourceLayerState: RasterLayerState,
        val sourceTrack: AnimationTrack,
        val destinationTrackBefore: AnimationTrack,
        val destinationTrackAfter: AnimationTrack,
        val sourceWidth: Int,
        val sourceHeight: Int,
        val sourceOrderPosition: Int,
        val activeLayerBefore: Int,
        val tickBefore: Int,
        var tickAfter: Int,
        val groupLayerIdsBefore: Map<String, List<Int>>,
        var groupLayerIdsAfter: Map<String, List<Int>>,
        val snapshotSerial: Long
    )
    private val layerMergeHistory = linkedMapOf<Long, LayerMergeHistory>()
    private val redoLayerMergeTokens = mutableSetOf<Long>()
    private data class LayerDeleteHistory(
        val layerId: Int,
        val layerState: RasterLayerState,
        val track: AnimationTrack,
        val width: Int,
        val height: Int,
        val orderPosition: Int,
        val activeLayerBefore: Int,
        var activeLayerAfter: Int,
        val tickBefore: Int,
        var tickAfter: Int,
        val groupLayerIdsBefore: Map<String, List<Int>>,
        var groupLayerIdsAfter: Map<String, List<Int>>,
        val snapshotSerial: Long
    )
    private val layerDeleteHistory = linkedMapOf<Long, LayerDeleteHistory>()
    private val redoLayerDeleteTokens = mutableSetOf<Long>()
    private data class LayerAddHistory(
        val layerId: Int,
        val layerState: RasterLayerState,
        val track: AnimationTrack,
        val width: Int,
        val height: Int,
        val orderPosition: Int,
        val activeLayerBefore: Int,
        val activeLayerAfter: Int,
        val tickBefore: Int,
        val tickAfter: Int,
        val groupLayerIdsBefore: Map<String, List<Int>>,
        val groupLayerIdsAfter: Map<String, List<Int>>,
        val snapshotSerial: Long
    )
    private val layerAddHistory = linkedMapOf<Long, LayerAddHistory>()
    private val redoLayerAddTokens = mutableSetOf<Long>()
    private val groupEdits = linkedMapOf<Long, GroupEdit>()
    private var undoSnapshotSerial = 0L

    private fun activeAnimationTrack(): AnimationTrack {
        animationTracks[activeLayerIndex]?.let { return it }

        // Drawable layers must never borrow another layer's timeline. This can
        // happen briefly while layer state is being synchronized (for example
        // after importing a project or creating a layer).
        val activeLayerIsDrawable = layers.any { it.id == activeLayerIndex && it.id >= 3 }
        if (!activeLayerIsDrawable) {
            animationTracks.values.firstOrNull()?.let { return it }
        }

        return run {
            val layerWidth = EsenhoNativeBridge.nativeLayerGetWidth(activeLayerIndex).takeIf { it > 0 } ?: width
            val layerHeight = EsenhoNativeBridge.nativeLayerGetHeight(activeLayerIndex).takeIf { it > 0 } ?: height
            val bitmap = Bitmap.createBitmap(layerWidth, layerHeight, Bitmap.Config.ARGB_8888)
            EsenhoNativeBridge.nativeLayerGetBitmap(activeLayerIndex, bitmap)
            AnimationTrack(activeLayerIndex, mutableListOf(AnimationCel("Frame 1", bitmap))).also {
                animationTracks[activeLayerIndex] = it
            }
        }
    }

    fun syncAnimationTracks(blankLayerId: Int? = null) {
        val drawingLayerIds = layers.map { it.id }.filter { it >= 3 }.toSet()
        drawingLayerIds.forEach { layerId ->
            if (layerId !in animationTracks) {
                val layerWidth = EsenhoNativeBridge.nativeLayerGetWidth(layerId).takeIf { it > 0 } ?: width
                val layerHeight = EsenhoNativeBridge.nativeLayerGetHeight(layerId).takeIf { it > 0 } ?: height
                val bitmap = Bitmap.createBitmap(layerWidth, layerHeight, Bitmap.Config.ARGB_8888)
                if (layerId != blankLayerId) EsenhoNativeBridge.nativeLayerGetBitmap(layerId, bitmap)
                animationTracks[layerId] = AnimationTrack(layerId, mutableListOf(AnimationCel(
                    // Layer visibility and opacity are stored separately as base state.
                    // Keep a new cel neutral so applyAnimationTick doesn't apply them twice.
                    "Frame 1", bitmap, visible = true, opacity = 255
                )))
            }
        }
        (animationTracks.keys - drawingLayerIds).forEach { staleId ->
            animationTracks.remove(staleId)?.frames?.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
        }
    }

    fun totalAnimationTicks(): Int = 1

    /** Keep multi-layer edits atomic for compositing, including early returns. */
    private inline fun <T> withNativeLayerUpdate(action: () -> T): T {
        EsenhoNativeBridge.nativeBeginLayerUpdate()
        try {
            return action()
        } finally {
            EsenhoNativeBridge.nativeEndLayerUpdate()
        }
    }

    fun applyAnimationTick(tick: Int, captureActive: Boolean = true) {
        if (transformState != null) cancelTransform()
        if (captureActive) captureCurrentFrame()
        currentAnimationTick = tick.coerceIn(0, totalAnimationTicks() - 1)
        withNativeLayerUpdate {
            animationTracks.values.forEach { track ->
                val frameIndex = if (track.frames.isEmpty()) -1 else 0
                track.activeCelIndex = frameIndex
                if (frameIndex < 0) {
                    EsenhoNativeBridge.nativeLayerClear(track.layerId)
                    EsenhoNativeBridge.nativeLayerSetVisible(track.layerId, 0)
                    return@forEach
                }
                track.frames.getOrNull(frameIndex)?.let { cel ->
                    if (cel.bitmap.width != width || cel.bitmap.height != height) {
                        val normalized = resizeBitmapToCanvas(cel.bitmap, width, height, true)
                        if (!cel.bitmap.isRecycled) cel.bitmap.recycle()
                        cel.bitmap = normalized
                    }
                    val layerWidth = EsenhoNativeBridge.nativeLayerGetWidth(track.layerId)
                    val layerHeight = EsenhoNativeBridge.nativeLayerGetHeight(track.layerId)
                    if (layerWidth != width || layerHeight != height) {
                        EsenhoNativeBridge.nativeLayerResize(track.layerId, width, height, 0)
                    }
                    EsenhoNativeBridge.nativeLayerClear(track.layerId)
                    EsenhoNativeBridge.nativeLayerDrawBitmap(track.layerId, cel.bitmap, 0, 0, width, height)
                    val baseVisible = layerBaseVisibility[track.layerId] ?: true
                    val baseOpacity = layerBaseOpacities[track.layerId] ?: 255
                    EsenhoNativeBridge.nativeLayerSetVisible(
                        track.layerId,
                        if (baseVisible && isRasterLayerGroupVisible(track.layerId) && cel.visible) 1 else 0
                    )
                    EsenhoNativeBridge.nativeLayerSetOpacity(track.layerId, (baseOpacity * cel.opacity.coerceIn(0, 255)) / 255)
                }
            }
        }
        rasterBitmap()
    }

    // State
    var currentTool: ToolMode = ToolMode.BRUSH
        set(value) {
            if (value == field) return
            field = value
            if (value == ToolMode.BRUSH || value == ToolMode.ERASER || value == ToolMode.SMUDGE || value == ToolMode.BLEND) {
                onRasterToolChanged(TrajectoryToolPatch.Tool(value))
            }
        }
    var brushSize: Float = 14f
        set(value) {
            endCurveStroke()
            field = value.coerceIn(1f, 100f)
            liveBrushSliderParams[1] = field.toInt()
            selectedPreset?.let { preset ->
                preset.size = field.toInt()
            }
            EsenhoNativeBridge.nativeBrushSetSize(field)
            EsenhoNativeBridge.nativeBrushSetParam(1, field.toInt())
            onRasterToolChanged(TrajectoryToolPatch.Param(1, field.toInt()))
        }

    var brushOpacity: Float = 1.0f
        set(value) {
            endCurveStroke()
            field = value.coerceIn(0f, 1.0f)
            val opInt = (field * 100).roundToInt()
            liveBrushSliderParams[2] = opInt
            EsenhoNativeBridge.nativeBrushSetParam(2, opInt)
            EsenhoNativeBridge.nativeBrushSetProceduralOpacity(field)
            selectedPreset?.let { it.opacity = opInt }
            onRasterToolChanged(TrajectoryToolPatch.Param(2, opInt))
        }

    var brushHardness: Int = 75
        set(value) {
            field = value.coerceIn(0, 100)
            liveBrushSliderParams[3] = field
            EsenhoNativeBridge.nativeBrushSetParam(3, field)
            onRasterToolChanged(TrajectoryToolPatch.Param(3, field))
        }

    var brushSmooth: Int = 30
        set(value) {
            field = value.coerceIn(0, 100)
            liveBrushSliderParams[19] = field
            selectedPreset?.smoothing = field
            EsenhoNativeBridge.nativeBrushSetParam(19, field)
            onRasterToolChanged(TrajectoryToolPatch.Param(19, field))
        }

    // Storage & Custom Palettes
    val storageManager by lazy { EsenhoStorageManager(context) }
    private val customBrushAssetSlots = mutableMapOf<String, Int>()
    val palettes = mutableListOf<ColorPaletteModel>()
    var activePaletteId: String = "classic"

    fun getActivePalette(): ColorPaletteModel? {
        return palettes.find { it.id == activePaletteId } ?: palettes.firstOrNull()
    }

    var currentColor: Int = Color.rgb(24, 24, 24)
        set(value) {
            if (value == field) return
            field = value
            if (trajectoryToolSyncDepth == 0) {
                try {
                    storageManager.saveSessionState(selectedPreset?.id, activePaletteId, value)
                } catch (_: Exception) {}
            }
            onRasterToolChanged(TrajectoryToolPatch.Color(value))
        }

    val recentColors = mutableListOf<Int>()

    var symmetryMode: SymmetryMode = SymmetryMode.OFF
        set(value) {
            field = value
            EsenhoNativeBridge.nativeBrushSetSymmetry(value.id)
            EsenhoNativeBridge.nativeBrushSetParam(38, value.id)
        }

    var selectionOp: SelectionOp = SelectionOp.values().firstOrNull {
        it.name == rasterUiPreferences.getString("selection_op", SelectionOp.REPLACE.name)
    } ?: SelectionOp.REPLACE
        set(value) {
            field = value
            rasterUiPreferences.edit().putString("selection_op", value.name).apply()
        }
    var wandTolerance: Int = rasterUiPreferences.getInt("wand_tolerance", 30).coerceIn(0, 255)
        set(value) {
            field = value.coerceIn(0, 255)
            rasterUiPreferences.edit().putInt("wand_tolerance", field).apply()
        }
    var wandContiguous: Boolean = rasterUiPreferences.getBoolean("wand_contiguous", true)
        set(value) {
            field = value
            rasterUiPreferences.edit().putBoolean("wand_contiguous", value).apply()
        }
    var selectionActive: Boolean = false
        private set
    var selectionBounds: android.graphics.Rect? = null
        private set
    var selectionHasMask: Boolean = false
        private set
    var selectionPath: android.graphics.Path? = null
    private data class TransformSelectionBackup(val bounds: android.graphics.Rect, val mask: ByteArray?)
    private var transformSelectionBackup: TransformSelectionBackup? = null
    private var transformUndoToken = 0L
    private var selectionClipboard: Bitmap? = null
    val hasSelectionClipboard: Boolean
        get() = selectionClipboard?.isRecycled == false

    var pixelArtGrid: Boolean = false
    // The pixel art overlay follows the actual document pixel boundaries.
    var pixelArtGridStep: Int = 1
    var trajectorySnapEnabled: Boolean = true
    var snapToAllVisibleTrajectories: Boolean = false
    val snapTrajectoryIndices = mutableSetOf<Int>()
    var trajectoryCreationType: DrawingTrajectoryType? = null
    val canvasTrajectories = mutableListOf<CanvasTrajectory>()
    var activeCanvasTrajectoryIndex: Int = -1

    fun removeCanvasTrajectory(index: Int) {
        if (index !in canvasTrajectories.indices) return
        canvasTrajectories.removeAt(index)
        val adjusted = snapTrajectoryIndices.mapNotNull { selected ->
            when {
                selected == index -> null
                selected > index -> selected - 1
                else -> selected
            }
        }
        snapTrajectoryIndices.clear()
        snapTrajectoryIndices.addAll(adjusted)
        activeCanvasTrajectoryIndex = when {
            activeCanvasTrajectoryIndex == index -> canvasTrajectories.lastIndex
            activeCanvasTrajectoryIndex > index -> activeCanvasTrajectoryIndex - 1
            else -> activeCanvasTrajectoryIndex
        }
    }

    val lassoPoints = mutableListOf<Pair<Int, Int>>()
    private var selectionBrushScratchLayer = -1
    private var selectionBrushRestoreLayer = -1
    private var selectionBrushOriginalInfo: IntArray? = null
    private var selectionBrushOriginalMask: ByteArray? = null
    var strokeStartX = 0f
    var strokeStartY = 0f
    var strokeCurrentX = 0f
    var strokeCurrentY = 0f

    private var renderVersion = 0L
    private var renderBitmap: Bitmap? = null
        set(value) {
            field = value
            renderVersion = 0L
        }
    var isStrokeActive = false
        private set
    private var activeStrokeUndoToken = 0L
    private var lastX = 0f
    private var lastY = 0f
    private var strokeSmoothX = 0f
    private var strokeSmoothY = 0f
    private var strokeLastMidX = 0f
    private var strokeLastMidY = 0f
    private var strokePrevTargetX = 0f
    private var strokePrevTargetY = 0f

    init {
        loadCatalogs()
        initEngine(width, height)
    }

    private fun loadCatalogs() {
        try {
            val resId = context.resources.getIdentifier("esenho_native_metadata", "raw", context.packageName)
            check(resId != 0) { "Catálogo nativo não gerado" }
            val jsonStr = context.resources.openRawResource(resId).bufferedReader().use { it.readText() }
            val root = JSONObject(jsonStr)

            brushCurves.installBuiltins(root.optJSONArray("responseCurves"))
            realismParameters.clear()
            root.optJSONArray("realismParameters")?.let { parameters ->
                for (i in 0 until parameters.length()) {
                    realismParameters.add(BrushRealismParameter.fromJson(parameters.getJSONObject(i)))
                }
            }

            val hasBuiltinBrushes = EsenhoNativeBridge.nativeGetBrushCount() > 0
            val hasBuiltinFilters = EsenhoNativeBridge.nativeGetFilterCount() > 0

            // 1. Curated Presets (from src/presets_data.js) — skipped on bare builds without builtin brushes
            val presetsArr = root.optJSONArray("presets")
            presetCatalog.clear()
            if (hasBuiltinBrushes && presetsArr != null) {
                for (i in 0 until presetsArr.length()) {
                    val p = presetsArr.getJSONObject(i)
                    // Keep one catalog entry per brush; storage resolves legacy IDs.
                    if (BrushPresetAliases.isAlias(p.getString("id"))) continue
                    presetCatalog.add(BrushPresetModel.fromJson(p).copy(isCustom = false))
                }
            }
            val legacyPresetsArr = root.optJSONArray("legacyPresets")
            legacyPresetCatalog.clear()
            if (hasBuiltinBrushes && legacyPresetsArr != null) {
                for (i in 0 until legacyPresetsArr.length()) {
                    legacyPresetCatalog.add(BrushPresetModel.fromJson(legacyPresetsArr.getJSONObject(i)).copy(isCustom = false))
                }
            }

            // 1b. User Custom Presets (persisted in filesDir)
            try {
                val customPresets = storageManager.loadCustomPresets()
                for (cp in customPresets) {
                    if (hasBuiltinBrushes && presetCatalog.none { it.id == cp.id }) {
                        presetCatalog.add(cp)
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }

            // 2. Procedural Brushes (from src/plugins/brushes/*.c)
            val brushesArr = root.optJSONArray("brushes")
            brushCatalog.clear()
            if (hasBuiltinBrushes && brushesArr != null) {
                for (i in 0 until brushesArr.length()) {
                    val obj = brushesArr.getJSONObject(i)
                    val id = obj.getString("id")
                    val title = obj.optString("title", id)
                    val spacing = obj.optDouble("spacing", 0.08).toFloat()
                    val model = BrushModel.fromJson(obj, id, title,
                        readBrushParameterCurves(root.optJSONObject("proceduralCurveBindings")?.optJSONArray(id)), spacing)
                    brushCatalog.add(model)
                    presetCatalog.addAll(model.builtinPresets())
                }
            }
            jsBrushCatalog.forEach { def ->
                runCatching { def.model().builtinPresets() }.onSuccess { presetCatalog.addAll(it) }
            }

            // 3. Filters (from src/plugins/*.c)
            val filtersArr = root.optJSONArray("filters")
            filterCatalog.clear()
            if (hasBuiltinFilters && filtersArr != null) {
                for (i in 0 until filtersArr.length()) {
                    val obj = filtersArr.getJSONObject(i)
                    val id = obj.getString("id")
                    val title = obj.optString("title", id)
                    val paramsList = mutableListOf<FilterParamModel>()
                    val paramsArr = obj.optJSONArray("params")
                    if (paramsArr != null) {
                        for (p in 0 until paramsArr.length()) {
                            val pObj = paramsArr.getJSONObject(p)
                            val pName = pObj.getString("name")
                            val pMin = pObj.optInt("min", 0)
                            val pMax = pObj.optInt("max", 100)
                            val pDef = pObj.optInt("default", 50)
                            val pUnit = pObj.optString("unit", "")
                            paramsList.add(FilterParamModel(pName, pMin, pMax, pDef, pUnit, pDef))
                        }
                    }
                    filterCatalog.add(FilterModel(id, title, paramsList))
                }
            }

            // 4. Load Palettes and Recent Colors from persistent storage
            try {
                palettes.clear()
                palettes.addAll(storageManager.loadPalettes())

                val savedRecent = storageManager.loadRecentColors()
                if (savedRecent.isNotEmpty()) {
                    recentColors.clear()
                    recentColors.addAll(savedRecent)
                }

                // 5. Restore session state
                val session = storageManager.loadSessionState()
                if (session.activePaletteId != null && palettes.any { it.id == session.activePaletteId }) {
                    activePaletteId = session.activePaletteId
                }
                if (session.currentColor != null) {
                    currentColor = session.currentColor
                }
                if (selectedPreset == null && presetCatalog.isNotEmpty()) {
                    val restorePreset = if (session.lastPresetId != null) {
                        presetCatalog.find { it.id == session.lastPresetId }
                            ?: legacyPresetCatalog.find { it.id == session.lastPresetId }
                    } else null
                    val initial = brushCatalog.find { it.editor.curated }?.editor?.defaultId
                    val defaultPreset = restorePreset?.takeIf { it.brushSnapshot != null || modelFor(it.engine) != null }
                        ?: presetCatalog.find { it.id == initial } ?: presetCatalog.first()
                    selectPreset(defaultPreset)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun initEngine(w: Int, h: Int) {
        cancelActiveStroke()
        transformState?.release()
        transformState = null
        if (renderBitmap != null) {
            // w_init() resizes an initialized native canvas; it does not discard its layers.
            // Keep one ordered layer as the new background and remove the old document stack.
            val existingLayerIds = (0 until EsenhoNativeBridge.nativeLayerGetCount())
                .mapNotNull { EsenhoNativeBridge.nativeLayerGetOrder(it).takeIf { id -> id >= 0 } }
            existingLayerIds.firstOrNull()?.let { backgroundId ->
                existingLayerIds.drop(1).forEach(EsenhoNativeBridge::nativeLayerDelete)
                EsenhoNativeBridge.nativeLayerSelect(backgroundId)
                EsenhoNativeBridge.nativeLayerClear(backgroundId)
                EsenhoNativeBridge.nativeLayerSetVisible(backgroundId, 1)
                EsenhoNativeBridge.nativeLayerSetOpacity(backgroundId, 255)
                EsenhoNativeBridge.nativeLayerSetBlendMode(backgroundId, LayerBlendMode.NORMAL.id)
                EsenhoNativeBridge.nativeLayerSetAlphaLock(backgroundId, 0)
                EsenhoNativeBridge.nativeLayerSetClipping(backgroundId, 0)
            }
        }
        discardViewportBitmap()
        renderBitmap?.takeUnless { it.isRecycled }?.recycle()
        undoStack.forEach { if (!it.isRecycled) it.recycle() }
        redoStack.forEach { if (!it.isRecycled) it.recycle() }
        undoStack.clear()
        redoStack.clear()
        layerResizeHistory.values.forEach {
            if (!it.before.isRecycled) it.before.recycle()
            if (!it.after.isRecycled) it.after.recycle()
        }
        val historyCels = animationStructureHistory.values.flatMap { it.before + it.after } +
            celTimelineHistory.values.map { it.cel } + layerResizeHistory.values.map { it.cel } +
            layerMergeHistory.values.flatMap {
                it.sourceTrack.frames + it.destinationTrackBefore.frames + it.destinationTrackAfter.frames
            } + layerDeleteHistory.values.flatMap { it.track.frames } +
            layerAddHistory.values.flatMap { it.track.frames }
        layerResizeHistory.clear()
        redoLayerResizeTokens.clear()
        layerOrderHistory.clear()
        redoLayerOrderTokens.clear()
        rasterLayerHistory.clear()
        redoRasterLayerTokens.clear()
        pendingLayerOpacityEdit = null
        celTimelineHistory.clear()
        redoCelTimelineTokens.clear()
        pendingCelDurationEdit = null
        animationStructureHistory.clear()
        redoAnimationStructureTokens.clear()
        layerMergeHistory.clear()
        redoLayerMergeTokens.clear()
        layerDeleteHistory.clear()
        redoLayerDeleteTokens.clear()
        layerAddHistory.clear()
        redoLayerAddTokens.clear()
        recycleUnreferencedAnimationCels(historyCels)
        undoSnapshotSerial = 0L
        EsenhoNativeBridge.nativeSelectClear()
        selectionActive = false
        selectionBounds = null
        selectionHasMask = false
        selectionPath = null
        transformSelectionBackup = null
        transformUndoToken = 0L
        clearSelectionBrushState()
        currentTool = ToolMode.BRUSH
        width = w
        height = h
        selectionClipboard?.takeUnless { it.isRecycled }?.recycle()
        selectionClipboard = null
        animationTracks.values.flatMap { it.frames }.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
        animationTracks.clear()
        layerNames.clear()
        layerBaseOpacities.clear()
        layerBaseVisibility.clear()
        rasterLayerGroups.clear()
        groupEdits.clear()
        redoGroupEditTokens.clear()
        rasterGroupOrder.clear()
        canvasTrajectories.clear()
        rulerTrajectories.clear()
        vectorTrajectories.clear()
        trajectoryLayers.clear()
        pendingTrajectoryInk.clear();trajectoryReplacementSources.clear();trajectoryInsertionAnchors.clear()
        vectorTrajectoryHistory.clear()
        redoVectorTrajectoryTokens.clear()
        selectedVectorTrajectoryId = null
        vectorTrajectoriesRevision++
        snapTrajectoryIndices.clear()
        snapToAllVisibleTrajectories = false
        activeCanvasTrajectoryIndex = -1
        nextRasterGroupId = 1
        currentAnimationTick = 0
        EsenhoNativeBridge.nativeInit(width, height)
        selectedStrokeIndex = null
        strokeMoveMode = false
        strokePreviewDx = 0f; strokePreviewDy = 0f; strokePreviewScale = 1f
        strokeObjectsLoadWarning = null
        editableStrokes = context.getSharedPreferences("esenho_workspace", Context.MODE_PRIVATE)
            .getBoolean("editable_strokes", true)
        EsenhoNativeBridge.nativeStrokeObjectsEnable(editableStrokes)
        EsenhoNativeBridge.nativeSetSurface(drawingSurface)
        customBrushAssetSlots.clear()
        renderBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)

        // Reset brush params
        EsenhoNativeBridge.nativeBrushSetSize(brushSize)
        EsenhoNativeBridge.nativeBrushSetParam(1, brushSize.toInt())
        EsenhoNativeBridge.nativeBrushSetParam(2, (brushOpacity * 100).roundToInt())
        EsenhoNativeBridge.nativeBrushSetParam(3, brushHardness)
        EsenhoNativeBridge.nativeBrushSetParam(4, 100) // Flow 100%
        EsenhoNativeBridge.nativeBrushSetParam(19, brushSmooth)

        // Draw background canvas layer white
        EsenhoNativeBridge.nativeDrawRect(0, 0, width, height, toNativeColor(Color.WHITE))

        // Create standard drawing layer directly above Background so Background is preserved during undo / erase
        val drawLayerId = EsenhoNativeBridge.nativeLayerAdd()
        if (drawLayerId >= 0) {
            EsenhoNativeBridge.nativeLayerSelect(drawLayerId)
        }

        syncLayers()

        // syncLayers creates one first cel for each drawable layer.
        currentFrameIndex = 0
        selectedPreset?.let { selectPreset(it) }
    }

    fun createDocument(w: Int, h: Int, background: Int = Color.WHITE) {
        initEngine(w,h)
        if(background != Color.WHITE) {
            val drawing = activeLayerIndex
            val base = layers.firstOrNull()?.id ?: drawing
            selectLayer(base)
            EsenhoNativeBridge.nativeLayerClear(base)
            if(background != Color.TRANSPARENT) EsenhoNativeBridge.nativeDrawRect(0,0,w,h,toNativeColor(background))
            captureCurrentFrame(base)
            selectLayer(drawing)
            rasterBitmap()
        }
    }

    fun resize(w: Int, h: Int) {
        if (w <= 0 || h <= 0 || (w == width && h == height)) return
        width = w
        height = h
        EsenhoNativeBridge.nativeResize(w, h)
        discardViewportBitmap()
        renderBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        undoStack.clear()
        redoStack.clear()
        syncLayers()
    }

    /** Resize the document and every raster cel, matching the web canvas resize operation. */
    fun resizeCanvas(newWidth: Int, newHeight: Int, resample: Boolean = true): Boolean {
        if (transformState != null || newWidth !in 1..8192 || newHeight !in 1..8192 ||
            newWidth.toLong() * newHeight > 32_000_000L ||
            (newWidth == width && newHeight == height)) return false

        captureAllCurrentFrames()
        val resizedCels = mutableListOf<Pair<AnimationCel, Bitmap>>()
        val resizedLayers = mutableListOf<Pair<Int, Bitmap>>()
        try {
            layers.filter { it.id >= 3 }.forEach { layer ->
                val source = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                if (!EsenhoNativeBridge.nativeLayerGetBitmap(layer.id, source)) {
                    source.recycle()
                    error("Could not read layer ${layer.name}")
                }
                resizedLayers += layer.id to resizeBitmapToCanvas(source, newWidth, newHeight, resample)
                source.recycle()
            }
            animationTracks.values.forEach { track ->
                track.frames.forEach { cel ->
                    val scaled = resizeBitmapToCanvas(cel.bitmap, newWidth, newHeight, resample)
                    resizedCels += cel to scaled
                }
            }
        } catch (error: Exception) {
            resizedCels.forEach { (_, bitmap) -> if (!bitmap.isRecycled) bitmap.recycle() }
            resizedLayers.forEach { (_, bitmap) -> if (!bitmap.isRecycled) bitmap.recycle() }
            return false
        } catch (error: OutOfMemoryError) {
            resizedCels.forEach { (_, bitmap) -> if (!bitmap.isRecycled) bitmap.recycle() }
            resizedLayers.forEach { (_, bitmap) -> if (!bitmap.isRecycled) bitmap.recycle() }
            return false
        }

        clearSelection()
        val oldWidth = width
        val oldHeight = height
        width = newWidth
        height = newHeight
        EsenhoNativeBridge.nativeResize(newWidth, newHeight)
        resizedLayers.forEach { (layerId, bitmap) ->
            EsenhoNativeBridge.nativeLayerClear(layerId)
            EsenhoNativeBridge.nativeLayerDrawBitmap(layerId, bitmap, 0, 0, newWidth, newHeight)
            if (!bitmap.isRecycled) bitmap.recycle()
        }
        resizedCels.forEach { (cel, bitmap) ->
            if (cel.bitmap !== bitmap && !cel.bitmap.isRecycled) cel.bitmap.recycle()
            cel.bitmap = bitmap
        }
        transformTrajectoriesForCanvasResize(oldWidth, oldHeight, newWidth, newHeight, resample)
        discardViewportBitmap()
        renderBitmap?.takeUnless { it.isRecycled }?.recycle()
        renderBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        syncLayers()
        currentAnimationTick = currentAnimationTick.coerceIn(0, totalAnimationTicks() - 1)
        applyAnimationTick(currentAnimationTick, captureActive = false)
        return true
    }

    private fun transformTrajectoriesForCanvasResize(
        oldWidth: Int,
        oldHeight: Int,
        newWidth: Int,
        newHeight: Int,
        resample: Boolean,
    ) {
        if (oldWidth <= 0 || oldHeight <= 0) return
        val sx = newWidth.toFloat() / oldWidth.toFloat()
        val sy = newHeight.toFloat() / oldHeight.toFloat()
        val avgScale = (sx + sy) * 0.5f
        val dx = (newWidth - oldWidth) / 2f
        val dy = (newHeight - oldHeight) / 2f

        if (vectorTrajectories.isNotEmpty()) {
            vectorTrajectories.forEach { trajectory ->
                trajectory.allNodes().forEach { node ->
                    if (resample) {
                        node.x *= sx
                        node.y *= sy
                        node.inX *= sx
                        node.inY *= sy
                        node.outX *= sx
                        node.outY *= sy
                    } else {
                        node.move(dx, dy)
                    }
                }
                if (resample) {
                    trajectory.appearance = trajectory.appearance?.scaled(kotlin.math.sqrt(sx * sy))
                    trajectory.fillConfig = trajectory.fillConfig.copy(
                        spacing = (trajectory.fillConfig.spacing * avgScale).coerceIn(2f, 200f),
                    )
                }
                trajectory.invalidateGeometry()
            }
            notifyVectorTrajectoriesChanged()
        }

        if (canvasTrajectories.isNotEmpty()) {
            for (i in canvasTrajectories.indices) {
                val trajectory = canvasTrajectories[i]
                val updatedPaths = trajectory.paths.map { path ->
                    path.map { pt ->
                        if (resample) TrajectoryPoint(pt.x * sx, pt.y * sy)
                        else TrajectoryPoint(pt.x + dx, pt.y + dy)
                    }
                }
                canvasTrajectories[i] = trajectory.copy(paths = updatedPaths)
            }
        }
    }

    private fun resizeBitmapToCanvas(source: Bitmap, newWidth: Int, newHeight: Int, resample: Boolean): Bitmap {
        if (resample) return Bitmap.createScaledBitmap(source, newWidth, newHeight, true)
        return Bitmap.createBitmap(newWidth, newHeight, Bitmap.Config.ARGB_8888).also { target ->
            val canvas = android.graphics.Canvas(target)
            canvas.drawBitmap(source, ((newWidth - source.width) / 2).toFloat(), ((newHeight - source.height) / 2).toFloat(), null)
        }
    }

    /** Crops the document and every raster cel to the active selection bounds. */
    fun cropCanvasToSelection(): Boolean {
        if (transformState != null) return false
        val bounds = selectionBounds ?: return false
        val left = bounds.left.coerceIn(0, width)
        val top = bounds.top.coerceIn(0, height)
        val right = bounds.right.coerceIn(left, width)
        val bottom = bounds.bottom.coerceIn(top, height)
        val cropWidth = right - left
        val cropHeight = bottom - top
        if (cropWidth <= 0 || cropHeight <= 0 || (cropWidth == width && cropHeight == height)) return false

        captureAllCurrentFrames()
        val croppedCels = mutableListOf<Pair<AnimationCel, Bitmap>>()
        try {
            animationTracks.values.forEach { track ->
                track.frames.forEach { cel ->
                    val cropped = Bitmap.createBitmap(cropWidth, cropHeight, Bitmap.Config.ARGB_8888)
                    Canvas(cropped).drawBitmap(cel.bitmap, -left.toFloat(), -top.toFloat(), Paint(Paint.FILTER_BITMAP_FLAG))
                    croppedCels += cel to cropped
                }
            }
        } catch (error: Exception) {
            croppedCels.forEach { (_, bitmap) -> if (!bitmap.isRecycled) bitmap.recycle() }
            return false
        } catch (error: OutOfMemoryError) {
            croppedCels.forEach { (_, bitmap) -> if (!bitmap.isRecycled) bitmap.recycle() }
            return false
        }

        clearSelection()
        val dx = -left.toFloat()
        val dy = -top.toFloat()
        if (dx != 0f || dy != 0f) {
            vectorTrajectories.forEach { trajectory ->
                trajectory.allNodes().forEach { it.move(dx, dy) }
                trajectory.invalidateGeometry()
            }
            rulerTrajectories.forEach { rg ->
                rg.position += if (rg.axis == RulerTrajectoryAxis.HORIZONTAL) dy else dx
            }
            if (canvasTrajectories.isNotEmpty()) {
                val shifted = canvasTrajectories.map { cg ->
                    cg.copy(paths = cg.paths.map { path -> path.map { pt -> TrajectoryPoint(pt.x + dx, pt.y + dy) } })
                }
                canvasTrajectories.clear()
                canvasTrajectories.addAll(shifted)
            }
            if (vectorTrajectories.isNotEmpty() || rulerTrajectories.isNotEmpty()) {
                vectorTrajectoriesRevision++
            }
        }
        width = cropWidth
        height = cropHeight
        EsenhoNativeBridge.nativeResize(width, height)
        croppedCels.forEach { (cel, bitmap) ->
            if (!cel.bitmap.isRecycled) cel.bitmap.recycle()
            cel.bitmap = bitmap
        }
        discardViewportBitmap()
        renderBitmap?.takeUnless { it.isRecycled }?.recycle()
        renderBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        syncLayers()
        currentAnimationTick = currentAnimationTick.coerceIn(0, totalAnimationTicks() - 1)
        applyAnimationTick(currentAnimationTick, captureActive = false)
        return true
    }

    // ── Brush Preset & Procedural Selection & Tuning ──

    /**
     * Select a catalog preset by its bare id. Resolves against the current catalog
     * every call, so stale shelf entries cannot silently do nothing. Returns false
     * when the id no longer exists.
     */
    fun selectPresetById(id: String): Boolean {
        val canonical = BrushPresetAliases.canonicalPresetId(id)
        val preset = presetCatalog.firstOrNull { it.id == canonical }
            ?: legacyPresetCatalog.firstOrNull { it.id == canonical }
            ?: return false
        if (preset.brushSnapshot == null && modelFor(preset.engine) == null) return false
        selectPreset(preset)
        return preset.brushSnapshot == null || selectedPreset?.id == preset.id
    }

    private fun selectDefaultPreset(model: BrushModel): Boolean {
        val default = model.editor.defaultId
        val id = lastPresetByBrush[model.id] ?: if (model.editor.curated) default else "${model.id}:$default"
        return presetCatalog.any { it.engine == model.id && it.id == id } && selectPresetById(id)
    }

    fun selectBrushById(id: String): Boolean {
        val brush = modelFor(if (id == "classic") "parametric" else id) ?: return false
        selectBrush(brush)
        return true
    }

    fun selectPreset(sourcePreset: BrushPresetModel, restoreFavoriteState: Boolean = true) {
        val wasTopLevel = trajectoryToolSyncDepth == 0
        val applied = withoutTrajectoryToolSync {
            endCurveStroke()
            rememberProceduralToolState()
            val saved = (if (restoreFavoriteState) storageManager.loadFavoriteToolState("preset:${sourcePreset.id}") else null)
                ?.takeIf { it.optString("kind") == "preset" }
                ?.optJSONObject("preset")
            // Never mutate the catalog while editing a preset or saving a copy.
            val preset = saved?.let { BrushPresetModel.fromJson(it) } ?: sourcePreset.editableCopy()
            lastPresetByBrush[preset.engine] = preset.id
            preset.brushSnapshot?.let { snapshot ->
                TrajectoryAppearance.fromJson(snapshot).restoreBrush(this, preset)
                return@withoutTrajectoryToolSync preset
            }
            if (preset.pluginState != null) {
                if (preset.engine.startsWith("js:")) {
                    val def = jsBrushCatalog.find { "js:${it.id}" == preset.engine } ?: return@withoutTrajectoryToolSync null
                    activateJsBrush(def, preset.pluginState, preset)
                    return@withoutTrajectoryToolSync preset
                }
                val plugin = modelFor(preset.engine) ?: return@withoutTrajectoryToolSync null
                activateBrush(plugin, preset.pluginState, preset)
                return@withoutTrajectoryToolSync preset
            }
            applyStandardPreset(sourcePreset, preset)
            preset
        }
        if (applied != null && wasTopLevel) {
            TrajectoryAppearance.capture(this)?.let { captured ->
                onRasterToolChanged(TrajectoryToolPatch.FullBrush(captured, applyColor = applied.color.startsWith("#")))
            }
        }
    }

    private fun applyStandardPreset(sourcePreset: BrushPresetModel, preset: BrushPresetModel) {
        if (!sourcePreset.isCustom && !preset.isCustom && sourcePreset.texture == "none" &&
            preset.customTextureAsset.isBlank() && preset.texture in setOf(
                "paper", "canvas", "linen", "charcoal_tooth", "pastel_board", "watercolor",
                "washi", "dry_scrape", "stipple_noise", "spatter_drops", "grunge"
            )) {
            // Migrate the former shipped masks in saved favorites, preserving
            // custom image textures and intentional decorative screens.
            preset.texture = "none"
            preset.texMode = 0
            preset.grain = sourcePreset.grain
        }
        selectedPreset = preset
        selectedBrush = null
        selectedJsBrush = null
        EsenhoNativeBridge.nativeBrushReset()
        EsenhoNativeBridge.nativeSelectBrush("parametric")
        EsenhoNativeBridge.nativeBrushSetParam(38, symmetryMode.id)

        brushSize = preset.size.toFloat()
        brushOpacity = preset.opacity / 100f
        brushHardness = preset.hardness
        brushSmooth = preset.smoothing
        parametricTextureSlot = -1

        // Select exact tip shape and grain texture from builtin library
        if (preset.customShapeAsset.isNotBlank()) {
            val slot = customBrushAssetSlots[preset.customShapeAsset]
                ?: storageManager.loadCustomBrushAsset(preset.customShapeAsset)?.let { bitmap ->
                    try {
                        EsenhoNativeBridge.nativeCreateBrushAsset(bitmap).takeIf { it >= 0 }
                    } finally {
                        bitmap.recycle()
                    }
                }
            if (slot != null && slot >= 0) {
                customBrushAssetSlots[preset.customShapeAsset] = slot
                preset.shapeId = slot
            } else {
                preset.shapeId = 0
            }
        } else if (preset.shape.isNotBlank()) {
            val shapeSlot = EsenhoNativeBridge.nativeSelectShape(preset.shape)
            preset.shapeId = shapeSlot
        }
        if (preset.customTextureAsset.isNotBlank()) {
            val slot = customBrushAssetSlots[preset.customTextureAsset]
                ?: storageManager.loadCustomBrushAsset(preset.customTextureAsset)?.let { bitmap ->
                    try {
                        EsenhoNativeBridge.nativeCreateBrushAsset(bitmap).takeIf { it >= 0 }
                    } finally {
                        bitmap.recycle()
                    }
                }
            if (slot != null && slot >= 0) {
                customBrushAssetSlots[preset.customTextureAsset] = slot
                parametricTextureSlot = slot
                EsenhoNativeBridge.nativeBrushSetParam(18, slot)
                if (preset.texMode == 0) preset.texMode = 1
            } else {
                EsenhoNativeBridge.nativeSelectTexture("none")
                EsenhoNativeBridge.nativeBrushSetParam(18, -1)
            }
        } else if (preset.texture.isNotBlank() && preset.texture != "none") {
            val texSlot = EsenhoNativeBridge.nativeSelectTexture(preset.texture)
            if (texSlot >= 0) {
                parametricTextureSlot = texSlot
                EsenhoNativeBridge.nativeBrushSetParam(18, texSlot)
                if (preset.texMode == 0) preset.texMode = 1
            }
        } else {
            EsenhoNativeBridge.nativeSelectTexture("none")
            EsenhoNativeBridge.nativeBrushSetParam(18, -1)
        }

        // Configure all C Quadro Engine physical params
        EsenhoNativeBridge.nativeBrushSetParam(1, preset.size)
        EsenhoNativeBridge.nativeBrushSetParam(2, preset.opacity)
        EsenhoNativeBridge.nativeBrushSetParam(3, preset.hardness)
        EsenhoNativeBridge.nativeBrushSetParam(4, preset.flow)
        EsenhoNativeBridge.nativeBrushSetParam(5, preset.spacing)
        EsenhoNativeBridge.nativeBrushSetParam(9, preset.tolerance.coerceIn(0, 255))
        EsenhoNativeBridge.nativeBrushSetParam(6, preset.angle)
        EsenhoNativeBridge.nativeBrushSetParam(7, preset.roundness)
        EsenhoNativeBridge.nativeBrushSetParam(8, preset.scatter)
        EsenhoNativeBridge.nativeBrushSetParam(10, preset.smudge)
        EsenhoNativeBridge.nativeBrushSetParam(11, preset.wetness)
        EsenhoNativeBridge.nativeBrushSetParam(12, preset.grain)
        EsenhoNativeBridge.nativeBrushSetParam(13, preset.texMode)
        EsenhoNativeBridge.nativeBrushSetParam(14, preset.shapeId)
        EsenhoNativeBridge.nativeBrushSetParam(15, preset.mode)
        EsenhoNativeBridge.nativeBrushSetParam(16, preset.texAngle)
        EsenhoNativeBridge.nativeBrushSetParam(17, preset.textureScale)
        EsenhoNativeBridge.nativeBrushSetParam(19, preset.smoothing)
        EsenhoNativeBridge.nativeBrushSetParam(20, preset.midpoint)
        EsenhoNativeBridge.nativeBrushSetParam(21, preset.textureContrast)
        EsenhoNativeBridge.nativeBrushSetParam(22, preset.autoRotate)
        EsenhoNativeBridge.nativeBrushSetParam(23, preset.velocity)
        EsenhoNativeBridge.nativeBrushSetParam(24, preset.taperIn)
        EsenhoNativeBridge.nativeBrushSetParam(25, preset.taperOut)
        EsenhoNativeBridge.nativeBrushSetParam(26, preset.fade)
        EsenhoNativeBridge.nativeBrushSetParam(27, preset.sizeJitter)
        EsenhoNativeBridge.nativeBrushSetParam(28, preset.angleJitter)
        EsenhoNativeBridge.nativeBrushSetParam(29, preset.opacityJitter)
        EsenhoNativeBridge.nativeBrushSetParam(30, preset.colorJitter)
        EsenhoNativeBridge.nativeBrushSetParam(31, preset.dabBlend)
        EsenhoNativeBridge.nativeBrushSetParam(32, preset.subpixel)
        EsenhoNativeBridge.nativeBrushSetParam(33, preset.depletion)
        EsenhoNativeBridge.nativeBrushSetParam(34, preset.colorPickup)
        EsenhoNativeBridge.nativeBrushSetParam(39, preset.pressureSize)
        EsenhoNativeBridge.nativeBrushSetParam(40, preset.pressureFlow)
        EsenhoNativeBridge.nativeBrushSetParam(41, preset.tiltAngle)
        EsenhoNativeBridge.nativeBrushSetParam(42, preset.buildup)
        EsenhoNativeBridge.nativeBrushSetParam(50, preset.water)
        EsenhoNativeBridge.nativeBrushSetParam(51, preset.bleed)
        EsenhoNativeBridge.nativeBrushSetParam(52, preset.granulation)
        EsenhoNativeBridge.nativeBrushSetParam(53, preset.fringe)
        EsenhoNativeBridge.nativeBrushSetParam(54, preset.pigmentMode)
        EsenhoNativeBridge.nativeBrushSetParam(55, preset.impasto)
        EsenhoNativeBridge.nativeBrushSetParam(56, preset.dryingRate)
        EsenhoNativeBridge.nativeBrushSetParam(57, preset.texScaleWithSize)

        realismParameters.forEach { param ->
            EsenhoNativeBridge.nativeBrushSetParam(param.id,
                preset.realismConfig.optInt(param.key, param.default).coerceIn(param.min, param.max))
        }
        syncPressureResponse(preset)

        listOf(3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 17, 19, 20, 21, 27, 28, 29, 30)
            .forEach { liveBrushSliderParams[it] = getPresetParam(it) }

        if (preset.color.isNotBlank()) {
            try {
                if (preset.color.startsWith("#")) {
                    currentColor = Color.parseColor(preset.color)
                }
            } catch (_: Exception) {}
        }

        brushCurves.activate("preset:${preset.id}", preset.curveBindings)
        currentTool = if (preset.eraser == 1) ToolMode.ERASER else ToolMode.BRUSH
    }

    private fun syncPressureResponse(preset: BrushPresetModel) {
        val pressureCurve = preset.dynamicConfig.opt("pressure_curve")?.toString()?.lowercase().orEmpty()
        val curveType = when (pressureCurve) {
            "soft" -> 1
            "hard" -> 2
            "s-curve", "sigmoid" -> 3
            else -> if (pressureCurve.toFloatOrNull() != null) 4 else 0
        }
        EsenhoNativeBridge.nativeBrushSetPressureMap(
            preset.dynamicConfig.optInt("pressure_min", 0),
            preset.dynamicConfig.optInt("pressure_max", 100),
            curveType,
            pressureCurve.toFloatOrNull() ?: 1f
        )
    }

    fun setPressureResponse(curve: String, min: Int, max: Int) {
        endCurveStroke()
        val preset = selectedPreset ?: return
        val lower = min.coerceIn(0, 99)
        val upper = max.coerceIn(lower + 1, 100)
        preset.dynamicConfig.put("pressure_curve", curve)
        preset.dynamicConfig.put("pressure_min", lower)
        preset.dynamicConfig.put("pressure_max", upper)
        syncPressureResponse(preset)
        onRasterToolChanged(TrajectoryToolPatch.Pressure(curve, lower, upper))
    }

    fun setPresetParam(paramId: Int, value: Int) {
        endCurveStroke()
        val p = selectedPreset
        var emittedValue = value
        realismParameters.firstOrNull { it.id == paramId }?.let { param ->
            if (selectedBrush != null) return
            val limited = value.coerceIn(param.min, param.max)
            p?.realismConfig?.put(param.key, limited)
            liveBrushSliderParams[paramId] = limited
            EsenhoNativeBridge.nativeBrushSetParam(paramId, limited)
            onRasterToolChanged(TrajectoryToolPatch.Param(paramId, limited))
            return
        }
        liveBrushSliderParams[paramId] = value
        if (p == null || selectedBrush != null) {
            withoutTrajectoryToolSync {
                when (paramId) {
                    1 -> brushSize = value.toFloat()
                    2 -> brushOpacity = value / 100f
                    19 -> brushSmooth = value
                    5 -> {
                        val spacing = value.coerceIn(2, 100)
                        emittedValue = spacing
                        liveBrushSliderParams[5] = spacing
                        selectedJsBrush?.spacing = spacing / 100f
                        EsenhoNativeBridge.nativeBrushSetProceduralSpacing(spacing / 100f)
                    }
                }
            }
            EsenhoNativeBridge.nativeBrushSetParam(paramId, value)
            onRasterToolChanged(TrajectoryToolPatch.Param(paramId, emittedValue))
            return
        }
        withoutTrajectoryToolSync {
            when (paramId) {
                1 -> brushSize = value.toFloat()
                2 -> { p.opacity = value; brushOpacity = value / 100f }
                3 -> { p.hardness = value; brushHardness = value }
                4 -> p.flow = value.coerceIn(0, 100)
                5 -> p.spacing = value.coerceIn(1, 100)
                9 -> p.tolerance = value.coerceIn(0, 255)
                6 -> p.angle = value
                7 -> p.roundness = value
                8 -> p.scatter = value
                10 -> p.smudge = value
                11 -> p.wetness = value
                12 -> p.grain = value
                13 -> p.texMode = value
                14 -> p.shapeId = value
                15 -> p.mode = value
                16 -> p.texAngle = value
                17 -> p.textureScale = value
                19 -> { p.smoothing = value; brushSmooth = value }
                20 -> p.midpoint = value
                21 -> p.textureContrast = value
                22 -> p.autoRotate = value
                23 -> p.velocity = value
                24 -> p.taperIn = value
                25 -> p.taperOut = value
                26 -> p.fade = value
                27 -> p.sizeJitter = value
                28 -> p.angleJitter = value
                29 -> p.opacityJitter = value
                30 -> p.colorJitter = value
                31 -> p.dabBlend = value
                32 -> p.subpixel = value
                33 -> p.depletion = value
                34 -> p.colorPickup = value
                39 -> p.pressureSize = value
                40 -> p.pressureFlow = value
                41 -> p.tiltAngle = value
                42 -> p.buildup = value
                50 -> p.water = value
                51 -> p.bleed = value
                52 -> p.granulation = value
                53 -> p.fringe = value
                54 -> p.pigmentMode = value
                55 -> p.impasto = value
                56 -> p.dryingRate = value
                57 -> p.texScaleWithSize = value
            }
        }
        EsenhoNativeBridge.nativeBrushSetParam(paramId, value)
        onRasterToolChanged(TrajectoryToolPatch.Param(paramId, value))
    }

    fun getPresetParam(paramId: Int): Int {
        realismParameters.firstOrNull { it.id == paramId }?.let { param ->
            return selectedPreset?.realismConfig?.optInt(param.key, param.default)
                ?: liveBrushSliderParams[paramId] ?: param.default
        }
        val p = selectedPreset?.takeIf { selectedBrush == null } ?: return when (paramId) {
            1 -> brushSize.toInt()
            2 -> (brushOpacity * 100).roundToInt()
            19 -> brushSmooth
            else -> liveBrushSliderParams[paramId] ?: 0
        }
        return when (paramId) {
            1 -> p.size
            2 -> p.opacity
            3 -> p.hardness
            4 -> p.flow
            5 -> p.spacing
            9 -> p.tolerance
            6 -> p.angle
            7 -> p.roundness
            8 -> p.scatter
            10 -> p.smudge
            11 -> p.wetness
            12 -> p.grain
            13 -> p.texMode
            14 -> p.shapeId
            15 -> p.mode
            16 -> p.texAngle
            17 -> p.textureScale
            19 -> p.smoothing
            20 -> p.midpoint
            21 -> p.textureContrast
            22 -> p.autoRotate
            23 -> p.velocity
            24 -> p.taperIn
            25 -> p.taperOut
            26 -> p.fade
            27 -> p.sizeJitter
            28 -> p.angleJitter
            29 -> p.opacityJitter
            30 -> p.colorJitter
            31 -> p.dabBlend
            32 -> p.subpixel
            33 -> p.depletion
            34 -> p.colorPickup
            39 -> p.pressureSize
            40 -> p.pressureFlow
            41 -> p.tiltAngle
            42 -> p.buildup
            50 -> p.water
            51 -> p.bleed
            52 -> p.granulation
            53 -> p.fringe
            54 -> p.pigmentMode
            55 -> p.impasto
            56 -> p.dryingRate
            57 -> p.texScaleWithSize
            else -> 0
        }
    }

    fun setPresetShape(shapeName: String) {
        endCurveStroke()
        val p = brushSettings ?: return
        p.shape = shapeName
        p.customShapeAsset = ""
        val slot = EsenhoNativeBridge.nativeSelectShape(shapeName)
        p.shapeId = slot
        EsenhoNativeBridge.nativeBrushSetParam(14, slot)
    }

    fun setPresetTexture(textureName: String) {
        endCurveStroke()
        val p = brushSettings ?: return
        p.texture = textureName
        p.customTextureAsset = ""
        if (textureName.isNotBlank() && textureName != "none") {
            val slot = EsenhoNativeBridge.nativeSelectTexture(textureName)
            parametricTextureSlot = slot
            if (slot >= 0) {
                EsenhoNativeBridge.nativeBrushSetParam(18, slot)
                p.texMode = 1
                EsenhoNativeBridge.nativeBrushSetParam(13, 1)
            }
        } else {
            parametricTextureSlot = -1
            EsenhoNativeBridge.nativeSelectTexture("none")
            EsenhoNativeBridge.nativeBrushSetParam(18, -1)
            p.texMode = 0
            EsenhoNativeBridge.nativeBrushSetParam(13, 0)
        }
    }

    private fun restorePluginImages(model: BrushModel, saved: JSONObject?) {
        baseSettings = if (selectedPreset == null) model.defaultPreset(model.title) else null
        val settings = brushSettings ?: return
        if (model.editor.hasControl("tip")) setPresetShape(saved?.optString("shape", settings.shape) ?: settings.shape)
        if (model.editor.hasControl("texture")) setPresetTexture(saved?.optString("texture", settings.texture) ?: settings.texture)
    }

    private fun proceduralToolState(brush: BrushModel): JSONObject {
        val params = org.json.JSONArray()
        val named = JSONObject()
        brush.params.forEach { params.put(it.currentVal); named.put(it.id, it.currentVal) }
        val liveParams = JSONObject()
        listOf(1, 2, 4, 5, 19, 20).forEach { liveParams.put(it.toString(), getPresetParam(it)) }
        return JSONObject().put("kind", "brush")
            .put("shape", brushSettings?.shape).put("texture", brushSettings?.texture)
            .put("curve_bindings", JSONArray().also { arr -> brushCurves.bindings.forEach { arr.put(it.toJson()) } })
            .put("size", brushSize).put("opacity", brushOpacity)
            .put("liveParams", liveParams).put("params", params).put("parameters", named)
    }

    private fun rememberProceduralToolState() {
        selectedBrush?.let { brush ->
            val preset = selectedPreset
            if (preset != null) preset.pluginState = proceduralToolState(brush)
            else proceduralToolStates[brush.id] = proceduralToolState(brush)
        }
    }

    fun selectBrush(brush: BrushModel?) {
        if (brush == null) { selectBrushById("parametric"); return }
        if (brush.id.startsWith("js:")) { selectJsBrush(brush.id.removePrefix("js:")); return }
        val wasTopLevel = trajectoryToolSyncDepth == 0
        withoutTrajectoryToolSync {
            if (selectDefaultPreset(brush)) return@withoutTrajectoryToolSync
            endCurveStroke()
            rememberProceduralToolState()
            val saved = brush.let { proceduralToolStates[it.id]
                ?: storageManager.loadFavoriteToolState("brush:${it.id}")?.takeIf { state -> state.optString("kind") == "brush" } }
            activateBrush(brush, saved, null)
        }
        if (wasTopLevel) {
            TrajectoryAppearance.capture(this)?.let { captured ->
                val hasColor = selectedPreset?.color?.startsWith("#") == true
                onRasterToolChanged(TrajectoryToolPatch.FullBrush(captured, applyColor = hasColor))
            }
        }
    }

    private fun activateBrush(brush: BrushModel?, saved: JSONObject?, preset: BrushPresetModel?) {
        withoutTrajectoryToolSync {
            selectedWasmBrush = null
            val selected = brush?.withSettings(saved)
            selectedPreset = preset
            selectedBrush = selected
            selectedJsBrush = null
            EsenhoNativeBridge.nativeBrushSetPressureMap(0, 100, 0, 1f)
            EsenhoNativeBridge.nativeBrushReset()
            EsenhoNativeBridge.nativeSelectBrush(selected?.id ?: "parametric")
            EsenhoNativeBridge.nativeBrushSetParam(38, symmetryMode.id)
            // Only host controls are shared with procedural kernels; classic tip/material
            // settings must never overwrite the kernel's own parameters.
            brushSize = saved?.optDouble("size", brushSize.toDouble())?.toFloat() ?: brushSize
            brushOpacity = saved?.optDouble("opacity", brushOpacity.toDouble())?.toFloat() ?: brushOpacity
            val common = saved?.optJSONObject("liveParams")
            setPresetParam(4, common?.optInt("4", 100) ?: 100)
            setPresetParam(19, common?.optInt("19", brushSmooth) ?: brushSmooth)
            setPresetParam(20, common?.optInt("20", 50) ?: 50)
            if (selected == null) {
                EsenhoNativeBridge.nativeBrushSetProceduralSpacing(-1f)
            } else {
                restorePluginImages(selected, saved)
                setPresetParam(5, common?.optInt("5", (selected.spacing * 100).roundToInt())
                    ?: (selected.spacing * 100).roundToInt())
                selected.params.forEachIndexed { idx, param ->
                    EsenhoNativeBridge.nativeSetBrushParam(idx, param.currentVal)
                }
            }
            brushCurves.activate(preset?.let { "preset:${it.id}" } ?: selected?.let { "brush:${it.id}" } ?: "classic",
                if (saved?.has("curve_bindings") == true) readBrushParameterCurves(saved.optJSONArray("curve_bindings")) else preset?.curveBindings ?: selected?.curveBindings.orEmpty())
            preset?.color?.takeIf { it.startsWith("#") }?.let { runCatching { currentColor = Color.parseColor(it) } }
            currentTool = if (preset?.eraser == 1) ToolMode.ERASER else ToolMode.BRUSH
        }
    }

    fun snapshotSelectedFavoriteTool(): Pair<String, JSONObject>? {
        selectedPreset?.let { preset ->
            val id = "preset:${preset.id}"
            // A procedural variant owns its settings even when only the base is a favorite.
            if (id !in storageManager.loadFavoriteBrushes()) return null
            selectedBrush?.let { preset.pluginState = proceduralToolState(it) }
            if (preset.brushSnapshot != null) preset.brushSnapshot = captureCurrentBrushSnapshot()
            return id to JSONObject().put("kind", "preset").put("preset", preset.toJson().put("curve_bindings",
                JSONArray().also { arr -> brushCurves.bindings.forEach { arr.put(it.toJson()) } }))
        }
        selectedBrush?.let { brush ->
            val id = activeLibraryId ?: return null
            if (id in storageManager.loadFavoriteBrushes()) {
                return id to proceduralToolState(brush)
            }
        }
        return null
    }

    fun resetPresetToDefaults() {
        endCurveStroke()
        if (!brushCurves.resetActiveBindings()) return
        val original = presetCatalog.find { it.id == selectedPreset?.id }
        if (original != null) selectPreset(original, restoreFavoriteState = false)
        else selectBaseBrush()
    }

    fun selectBaseBrush() {
        val model = activeModel?.let { modelFor(it.id) } ?: return
        lastPresetByBrush.remove(model.id)
        if (model.editor.curated) {
            selectDefaultPreset(model)
        } else {
            lastPresetByBrush[model.id] = ""
            val defaults = model.defaultPreset(model.title)
            val script = jsBrushCatalog.find { "js:${it.id}" == model.id }
            if (script == null) activateBrush(model, defaults.pluginState, null)
            else activateJsBrush(script, defaults.pluginState, null)
        }
    }

    // ── Custom Presets CRUD & Persistence ──

    fun createPreset(name: String): BrushPresetModel {
        val model = checkNotNull(activeModel)
        require(model.editor.canCreate) { "Criação de presets desativada" }
        return storePreset(model.defaultPreset(name.trim()), null)
    }

    fun exportPresetJson(): String {
        val data = currentPresetSnapshot("$activeBrushDisplayName (Cópia)", selectedPreset?.category ?: "Personalizado").toJson()
        data.remove("id")
        return data.toString(2)
    }

    fun importPresetJson(input: String): BrushPresetModel {
        val model = checkNotNull(activeModel)
        require(model.editor.enabled && model.editor.presets.optBoolean("allowImport", true)) { "Importação desativada" }
        require(input.length <= 262144) { "Preset muito grande" }
        val json = JSONObject(input)
        val data = BrushPresetModel.fromJson(json).copy(name = json.getString("name").trim())
        require(data.engine == model.id && (data.pluginState == null) == model.editor.curated) { "Preset incompatível com este pincel" }
        data.validateSettings(model)
        for (texture in listOf(false, true)) {
            val asset = if (texture) data.customTextureAsset else data.customShapeAsset
            if (asset.isBlank()) continue
            require(model.editor.curated && presetCatalog.any {
                asset == if (texture) it.customTextureAsset else it.customShapeAsset
            } && storageManager.loadCustomBrushAsset(asset)?.also { it.recycle() } != null) { "Imagem ausente neste dispositivo" }
        }
        return storePreset(data, null)
    }

    fun saveCurrentPresetAsCustom(name: String, category: String = "Personalizado", replace: Boolean = false): BrushPresetModel {
        val model = checkNotNull(activeModel)
        val current = selectedPreset?.takeIf { it.isCustom && it.name.equals(name.trim(), true) }
        require(if (replace) current != null else model.editor.canDuplicate) { "Não é possível salvar esse preset" }
        return storePreset(currentPresetSnapshot(name, category), if (replace) current?.id else null)
    }

    private fun currentPresetSnapshot(name: String, category: String): BrushPresetModel {
        val model = checkNotNull(activeModel)
        val base = brushSettings?.editableCopy() ?: model.defaultPreset(name)
        return base.copy(
            id = "", name = name.trim(), category = category, isCustom = true,
            size = brushSize.toInt(), opacity = (brushOpacity * 100).roundToInt(),
            hardness = brushHardness, flow = getPresetParam(4), spacing = getPresetParam(5),
            smoothing = brushSmooth, midpoint = getPresetParam(20),
            eraser = if (currentTool == ToolMode.ERASER) 1 else 0,
            color = String.format("#%06X", 0xFFFFFF and currentColor),
            engine = model.id, pluginState = selectedBrush?.let(::proceduralToolState),
            curveBindings = brushCurves.bindings.toList(),
            brushSnapshot = if (base.brushSnapshot != null) captureCurrentBrushSnapshot() else null,
        )
    }

    private fun captureCurrentBrushSnapshot(): JSONObject? = TrajectoryAppearance.capture(this)?.copy(
        curves = brushCurves.bindings.mapNotNull { binding ->
            brushCurves.curves.firstOrNull { it.id == binding.curveId }?.let { binding to it }
        },
    )?.toJson()

    private fun storePreset(data: BrushPresetModel, replaceId: String?): BrushPresetModel {
        require(data.name.isNotBlank()) { "Digite um nome para o preset" }
        require(presetCatalog.none { it.id != replaceId && it.engine == data.engine && it.name.equals(data.name, true) }) {
            "Este pincel já tem um preset com esse nome"
        }
        val newPreset = data.copy(id = replaceId ?: "custom_${java.util.UUID.randomUUID()}", isCustom = true)
        val custom = presetCatalog.filter { it.isCustom && it.id != replaceId } + newPreset
        check(storageManager.saveCustomPresets(custom)) { "Não foi possível salvar o preset" }
        val index = presetCatalog.indexOfFirst { it.id == replaceId }
        if (index >= 0) presetCatalog[index] = newPreset else presetCatalog.add(newPreset)
        if (replaceId != null && "preset:$replaceId" in storageManager.loadFavoriteBrushes()) {
            storageManager.saveFavoriteToolState("preset:$replaceId", JSONObject().put("kind", "preset").put("preset", newPreset.toJson()))
        }

        selectPreset(newPreset, restoreFavoriteState = false)
        storageManager.saveSessionState(newPreset.id, activePaletteId, currentColor)
        return newPreset
    }

    private fun createCustomAssetPreset(name: String, bitmap: Bitmap, grainTexture: Boolean): Boolean {
        val normalizedName = name.trim().take(40)
        if (normalizedName.isEmpty() || bitmap.isRecycled || bitmap.width > 2048 || bitmap.height > 2048 ||
            bitmap.width.toLong() * bitmap.height > 4_194_304L) return false
        val presetName = "${selectedPreset?.name ?: "Pincel"} · $normalizedName"
        val preset = try {
            if (selectedBrush == null) saveCurrentPresetAsCustom(presetName)
            else {
                val model = brushCatalog.firstOrNull { it.editor.curated } ?: return false
                storePreset(model.defaultPreset(presetName).copy(size = brushSize.toInt(),
                    opacity = (brushOpacity * 100).roundToInt()), null)
            }
        } catch (_: Exception) {
            return false
        }
        val assetId = "${preset.id}_${if (grainTexture) "grain" else "shape"}"
        if (!storageManager.saveCustomBrushAsset(assetId, bitmap)) {
            deleteCustomPreset(preset.id)
            return false
        }
        if (grainTexture) {
            preset.customTextureAsset = assetId
            preset.texture = "custom"
            preset.texMode = 1
        } else {
            preset.customShapeAsset = assetId
            preset.shape = "custom"
            preset.shapeId = -1
        }
        customBrushAssetSlots.remove(assetId)
        selectPreset(preset, restoreFavoriteState = false)
        if (assetId !in customBrushAssetSlots) {
            deleteCustomPreset(preset.id)
            storageManager.deleteCustomBrushAsset(assetId)
            return false
        }
        if (!storageManager.saveCustomPresets(presetCatalog.filter { it.isCustom })) {
            deleteCustomPreset(preset.id)
            return false
        }
        return true
    }

    fun createGrainTextureFromSelection(name: String): Boolean {
        if (!copySelectionToClipboard()) return false
        val selectionBitmap = selectionClipboard ?: return false
        return createCustomAssetPreset(name, selectionBitmap, grainTexture = true)
    }

    fun createBrushTipFromSelection(name: String): Boolean {
        if (!copySelectionToClipboard()) return false
        val selectionBitmap = selectionClipboard ?: return false
        return createCustomAssetPreset(name, selectionBitmap, grainTexture = false)
    }

    private fun captureActiveLayerForBrushAsset(): Bitmap? {
        if (width <= 0 || height <= 0) return null
        val bitmap = runCatching { Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888) }.getOrNull() ?: return null
        if (!EsenhoNativeBridge.nativeLayerGetBitmap(activeLayerIndex, bitmap)) {
            bitmap.recycle()
            return null
        }
        return bitmap
    }

    fun createBrushTipFromActiveLayer(name: String): Boolean {
        val bitmap = captureActiveLayerForBrushAsset() ?: return false
        return try { createCustomAssetPreset(name, bitmap, grainTexture = false) } finally { bitmap.recycle() }
    }

    fun createGrainTextureFromActiveLayer(name: String): Boolean {
        val bitmap = captureActiveLayerForBrushAsset() ?: return false
        return try { createCustomAssetPreset(name, bitmap, grainTexture = true) } finally { bitmap.recycle() }
    }

    fun deleteCustomPreset(presetId: String): Boolean {
        val p = presetCatalog.find { it.id == presetId } ?: return false
        if (!p.isCustom) return false

        if (!storageManager.saveCustomPresets(presetCatalog.filter { it.isCustom && it.id != presetId })) return false
        presetCatalog.remove(p)
        if (lastPresetByBrush[p.engine] == presetId) lastPresetByBrush.remove(p.engine)
        if (p.customShapeAsset.isNotBlank() && presetCatalog.none { it.customShapeAsset == p.customShapeAsset }) {
            customBrushAssetSlots.remove(p.customShapeAsset)
            storageManager.deleteCustomBrushAsset(p.customShapeAsset)
        }
        if (p.customTextureAsset.isNotBlank() && presetCatalog.none { it.customTextureAsset == p.customTextureAsset }) {
            customBrushAssetSlots.remove(p.customTextureAsset)
            storageManager.deleteCustomBrushAsset(p.customTextureAsset)
        }
        if (selectedPreset?.id == presetId) {
            selectBaseBrush()
            storageManager.saveSessionState(selectedPreset?.id, activePaletteId, currentColor)
        }
        return true
    }

    // ── Custom Palettes CRUD & Persistence ──

    fun parseColorHex(hex: String): Int {
        val clean = hex.trim()
        if (!clean.matches(Regex("^#?([A-Fa-f0-9]{6}|[A-Fa-f0-9]{8})$"))) {
            throw IllegalArgumentException("Formato de cor hexadecimal inválido: $hex")
        }
        val formatted = if (clean.startsWith("#")) clean else "#$clean"
        return Color.parseColor(formatted)
    }

    fun createCustomPalette(name: String): ColorPaletteModel {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            throw IllegalArgumentException("O nome da paleta não pode ser vazio")
        }

        val id = "custom_pal_${System.currentTimeMillis()}"
        val newPal = ColorPaletteModel(
            id = id,
            name = trimmed,
            colors = mutableListOf(),
            isBuiltIn = false
        )
        palettes.add(newPal)
        activePaletteId = id
        storageManager.savePalettes(palettes)
        storageManager.saveSessionState(selectedPreset?.id, activePaletteId, currentColor)
        return newPal
    }

    fun deletePalette(paletteId: String): Boolean {
        val pal = palettes.find { it.id == paletteId } ?: return false
        if (pal.isBuiltIn) {
            throw IllegalArgumentException("Paletas padrão não podem ser excluídas")
        }
        palettes.remove(pal)
        if (activePaletteId == paletteId) {
            activePaletteId = palettes.firstOrNull()?.id ?: "classic"
        }
        storageManager.savePalettes(palettes)
        storageManager.saveSessionState(selectedPreset?.id, activePaletteId, currentColor)
        return true
    }

    fun deletePalette(index: Int): Boolean {
        if (index !in palettes.indices) return false
        val pal = palettes[index]
        if (pal.isBuiltIn) {
            throw IllegalArgumentException("Paletas padrão não podem ser excluídas")
        }
        return deletePalette(pal.id)
    }

    fun addColorToActivePalette(color: Int): Boolean {
        return addColorToPalette(activePaletteId, color)
    }

    fun addColorToActivePalette(hex: String): Boolean {
        val colorInt = parseColorHex(hex)
        return addColorToActivePalette(colorInt)
    }

    fun addColorToPalette(paletteId: String, color: Int): Boolean {
        val pal = palettes.find { it.id == paletteId } ?: return false
        if (pal.isBuiltIn) return false
        pal.colors.add(color)
        storageManager.savePalettes(palettes)
        return true
    }

    fun addColorToPalette(paletteId: String, hex: String): Boolean {
        val colorInt = parseColorHex(hex)
        return addColorToPalette(paletteId, colorInt)
    }

    fun removeColorFromActivePalette(index: Int): Boolean {
        return removeColorFromPalette(activePaletteId, index)
    }

    fun removeColorFromPalette(paletteId: String, index: Int): Boolean {
        val pal = palettes.find { it.id == paletteId } ?: return false
        if (pal.isBuiltIn) return false
        if (index in pal.colors.indices) {
            pal.colors.removeAt(index)
            storageManager.savePalettes(palettes)
            return true
        }
        return false
    }

    fun setBrushCustomParam(paramIdx: Int, value: Int) {
        endCurveStroke()
        if (selectedWasmBrush != null) {
            setWasmBrushParam(paramIdx, value)
            return
        }
        val b = selectedBrush ?: return
        if (paramIdx in b.params.indices) {
            val param = b.params[paramIdx]
            param.currentVal = value.coerceIn(param.min, param.max)
            val script = selectedJsBrush
            if (script != null) script.params.put(param.id, param.currentVal)
            else EsenhoNativeBridge.nativeSetBrushParam(paramIdx, param.currentVal)
            onRasterToolChanged(TrajectoryToolPatch.PluginParam(b.id, param.id, param.currentVal))
        }
    }

    // ── Filter Application ──

    fun applyFilter(filter: FilterModel, p1: Int = 0, p2: Int = 0): Boolean {
        if (transformState != null) cancelTransform()
        pushUndoSnapshot()
        val ok = EsenhoNativeBridge.nativeApplyFilter(filter.id, p1, p2)
        if (ok) {
            captureCurrentFrame()
            rasterBitmap()
        }
        return ok
    }

    /** Apply web-compatible relative HSV adjustments to the active raster cel. */
    fun adjustActiveLayerHsv(hue: Int, saturationPercent: Int, valuePercent: Int) {
        if (transformState != null) cancelTransform()
        pushUndoSnapshot()
        EsenhoNativeBridge.nativeLayerAdjustHsv(activeLayerIndex, hue, saturationPercent, valuePercent)
        captureCurrentFrame()
        rasterBitmap()
    }

    // ── Layer Operations ──

    fun syncLayers(blankLayerId: Int? = null) {
        layers.clear()
        val count = EsenhoNativeBridge.nativeLayerGetCount()
        activeLayerIndex = EsenhoNativeBridge.nativeLayerGetActive()

        for (pos in 0 until count) {
            val layerIdx = EsenhoNativeBridge.nativeLayerGetOrder(pos)
            val opacity = layerBaseOpacities.getOrPut(layerIdx) { EsenhoNativeBridge.nativeLayerGetOpacity(layerIdx) }.coerceIn(0, 255)
            val visible = layerBaseVisibility.getOrPut(layerIdx) { EsenhoNativeBridge.nativeLayerGetVisible(layerIdx) == 1 }
            val blendModeInt = EsenhoNativeBridge.nativeLayerGetBlendMode(layerIdx)
            val blendMode = LayerBlendMode.values().find { it.id == blendModeInt } ?: LayerBlendMode.NORMAL
            val alphaLock = EsenhoNativeBridge.nativeLayerGetAlphaLock(layerIdx) == 1
            val clipping = EsenhoNativeBridge.nativeLayerGetClipping(layerIdx) == 1

            val defaultName = if (layerIdx <= 3) "Plano de Fundo" else "Camada ${layerIdx - 3}"
            val name = layerNames.getOrPut(layerIdx) { defaultName }
            layers.add(LayerModel(layerIdx, name, opacity, visible, blendMode, alphaLock, clipping))
        }
        layerNames.keys.retainAll(layers.map { it.id }.toSet())
        layerBaseOpacities.keys.retainAll(layers.map { it.id }.toSet())
        layerBaseVisibility.keys.retainAll(layers.map { it.id }.toSet())
        val validLayerIds = layers.map { it.id }.toSet()
        rasterLayerGroups.values.forEach { group -> group.layerIds.retainAll(validLayerIds) }
        val validTrajectoryIds = vectorTrajectories.map { it.id }.toSet()
        rasterLayerGroups.values.forEach { group -> group.vectorTrajectoryIds.retainAll(validTrajectoryIds) }
        rasterGroupOrder.retainAll(rasterLayerGroups.keys)
        rasterLayerGroups.values.forEach { group -> group.childGroupIds.retainAll(rasterLayerGroups.keys) }
        syncAnimationTracks(blankLayerId)
    }

    private data class GroupState(val groups: List<RasterLayerGroup>, val order: List<String>, val layers: List<Int>)
    private data class GroupEdit(val before: GroupState, val after: GroupState, val serial: Long)
    private fun groupState() = GroupState(
        rasterLayerGroups.values.map {
            it.copy(
                layerIds = it.layerIds.toMutableList(),
                childGroupIds = it.childGroupIds.toMutableList(),
                vectorTrajectoryIds = it.vectorTrajectoryIds.toMutableList(),
            )
        },
        rasterGroupOrder.toList(),
        layers.map { it.id },
    )

    /** One user group operation, including membership/order/visibility metadata. */
    fun <T> editRasterGroups(action: () -> T): T {
        val before = groupState()
        val token = pushUndoSnapshot()
        val result = try { action() } catch (failure: Throwable) {
            if(token != 0L) EsenhoNativeBridge.nativeCancelStroke()
            applyGroupState(before)
            throw failure
        }
        syncTrajectoryObjects()
        val after = groupState()
        if(token != 0L) groupEdits[token] = GroupEdit(before,after,undoSnapshotSerial)
        return result
    }

    private fun restoreGroupEdit(token: Long, redo: Boolean): Boolean {
        val edit = groupEdits[token] ?: return false
        if (redo) redoGroupEditTokens.remove(token) else redoGroupEditTokens.add(token)
        val state = if(redo) edit.after else edit.before
        applyGroupState(state)
        return true
    }

    private fun applyGroupState(state: GroupState) {
        rasterLayerGroups.clear()
        state.groups.forEach {
            rasterLayerGroups[it.id] = it.copy(
                layerIds = it.layerIds.toMutableList(),
                childGroupIds = it.childGroupIds.toMutableList(),
                vectorTrajectoryIds = it.vectorTrajectoryIds.toMutableList(),
            )
        }
        rasterGroupOrder.clear(); rasterGroupOrder.addAll(state.order)
        syncLayers()
        for ((position,id) in state.layers.withIndex()) {
            var current = (0 until EsenhoNativeBridge.nativeLayerGetCount()).firstOrNull { EsenhoNativeBridge.nativeLayerGetOrder(it) == id } ?: -1
            while(current > position) { EsenhoNativeBridge.nativeLayerMoveDown(id); current-- }
            while(current in 0 until position) { EsenhoNativeBridge.nativeLayerMoveUp(id); current++ }
        }
        syncLayers()
        applyAnimationTick(currentAnimationTick,captureActive=false)
        vectorTrajectoriesRevision++
    }

    fun createRasterLayerGroup(name: String? = null): RasterLayerGroup {
        while ("raster_group_$nextRasterGroupId" in rasterLayerGroups) nextRasterGroupId++
        val id = "raster_group_${nextRasterGroupId++}"
        return RasterLayerGroup(id, name?.trim()?.takeIf { it.isNotEmpty() } ?: "Grupo ${rasterLayerGroups.size + 1}")
            .also { rasterLayerGroups[id] = it; rasterGroupOrder.add(0, id) }
    }

    fun renameRasterLayerGroup(id: String, name: String) {
        val normalized = name.trim()
        if (normalized.isNotEmpty()) rasterLayerGroups[id]?.name = normalized
    }

    fun moveRasterLayerGroup(id: String, delta: Int) {
        val group = rasterLayerGroups[id] ?: return
        val order = group.parentId?.let { rasterLayerGroups[it]?.childGroupIds } ?: rasterGroupOrder
        val from = order.indexOf(id)
        if (from < 0) return
        val to = (from + delta).coerceIn(0,order.lastIndex)
        if (from != to) { order.removeAt(from); order.add(to,id); syncNativeLayerOrderFromRasterGroups() }
    }

    fun moveLayerToRasterGroup(layerId: Int, groupId: String?) {
        rasterLayerGroups.values.forEach { it.layerIds.remove(layerId) }
        if (groupId != null) rasterLayerGroups[groupId]?.let { group ->
            if (layerId in layers.map { it.id }) group.layerIds.add(layerId)
        }
        val celVisible = animationTracks[layerId]?.let { track -> track.frames.getOrNull(track.activeCelIndex)?.visible ?: false } ?: true
        val layerVisible = layerBaseVisibility[layerId] ?: true
        EsenhoNativeBridge.nativeLayerSetVisible(
            layerId,
            if (layerVisible && isRasterLayerGroupVisible(layerId) && celVisible) 1 else 0
        )
        syncNativeLayerOrderFromRasterGroups()
    }

    fun moveVectorTrajectoryToRasterGroup(trajectoryId: String, groupId: String?) {
        if (vectorTrajectories.none { it.id == trajectoryId }) return
        rasterLayerGroups.values.forEach { it.vectorTrajectoryIds.remove(trajectoryId) }
        if (groupId != null) rasterLayerGroups[groupId]?.vectorTrajectoryIds?.add(trajectoryId)
        syncTrajectoryObjects()
        vectorTrajectoriesRevision++
    }

    fun isVectorTrajectoryGroupVisible(trajectoryId: String): Boolean {
        if (rasterLayerGroups.isEmpty()) return true
        val owner = rasterLayerGroups.values.firstOrNull { trajectoryId in it.vectorTrajectoryIds } ?: return true
        return isRasterGroupEffectivelyVisible(owner.id)
    }

    // Callers already walking vectorTrajectories must not search the collection again for every id.
    internal fun isVectorTrajectoryVisible(trajectory: VectorTrajectoryObject): Boolean =
        trajectory.visible && isVectorTrajectoryGroupVisible(trajectory.id) &&
            (layers.firstOrNull { it.id==trajectoryLayer(trajectory.id) }?.visible != false) && isRasterLayerGroupVisible(trajectoryLayer(trajectory.id))

    fun isVectorTrajectoryVisible(trajectoryId: String): Boolean =
        vectorTrajectories.firstOrNull { it.id == trajectoryId }?.let { isVectorTrajectoryVisible(it) } ?: false

    fun nestRasterLayerGroup(groupId: String, parentId: String?) {
        val group = rasterLayerGroups[groupId] ?: return
        if (groupId == parentId || (parentId != null && isRasterGroupDescendant(groupId, parentId))) return
        rasterLayerGroups.values.forEach { it.childGroupIds.remove(groupId) }
        rasterGroupOrder.remove(groupId)
        group.parentId = parentId
        if (parentId == null) rasterGroupOrder.add(0, groupId)
        else rasterLayerGroups[parentId]?.childGroupIds?.add(0, groupId) ?: run {
            group.parentId = null
            rasterGroupOrder.add(0, groupId)
        }
        applyRasterGroupVisibility(groupId)
        syncNativeLayerOrderFromRasterGroups()
    }

    private fun isRasterGroupDescendant(groupId: String, possibleDescendantId: String): Boolean {
        val group = rasterLayerGroups[groupId] ?: return false
        return possibleDescendantId in group.childGroupIds || group.childGroupIds.any { isRasterGroupDescendant(it, possibleDescendantId) }
    }

    fun rasterGroupLayerIds(groupId: String): List<Int> {
        val group = rasterLayerGroups[groupId] ?: return emptyList()
        return group.layerIds.toList() + group.childGroupIds.flatMap(::rasterGroupLayerIds)
    }

    private fun isRasterGroupEffectivelyVisible(groupId: String): Boolean {
        val group = rasterLayerGroups[groupId] ?: return true
        return group.visible && (group.parentId?.let(::isRasterGroupEffectivelyVisible) ?: true)
    }

    private fun isRasterLayerGroupVisible(layerId: Int): Boolean {
        val owner = rasterLayerGroups.values.firstOrNull { layerId in it.layerIds } ?: return true
        return isRasterGroupEffectivelyVisible(owner.id)
    }

    private fun applyRasterGroupVisibility(groupId: String) {
        rasterGroupLayerIds(groupId).forEach { layerId ->
            val celVisible = animationTracks[layerId]?.let { track -> track.frames.getOrNull(track.activeCelIndex)?.visible ?: false } ?: true
            val layerVisible = layerBaseVisibility[layerId] ?: true
            EsenhoNativeBridge.nativeLayerSetVisible(
                layerId,
                if (layerVisible && isRasterLayerGroupVisible(layerId) && celVisible) 1 else 0
            )
        }
        rasterBitmap()
    }

    private fun syncNativeLayerOrderFromRasterGroups() {
        if (rasterLayerGroups.isEmpty() || layers.isEmpty()) return
        val orderedDrawingIds = mutableListOf<Int>()
        val orderedDrawingSet = HashSet<Int>()
        val layerIdSet = HashSet<Int>(layers.size * 2).apply { layers.forEach { add(it.id) } }
        val visited = mutableSetOf<String>()
        fun appendGroup(id: String) {
            if (!visited.add(id)) return
            val group = rasterLayerGroups[id] ?: return
            group.layerIds.forEach { if (it >= 3 && it in layerIdSet && orderedDrawingSet.add(it)) orderedDrawingIds.add(it) }
            group.childGroupIds.forEach(::appendGroup)
        }
        rasterGroupOrder.forEach(::appendGroup)
        rasterLayerGroups.keys.forEach(::appendGroup)
        val orderedIds = layers.asSequence().map { it.id }.filter { it >= 3 && it !in orderedDrawingSet }.toList()
        val drawingOrder = orderedDrawingIds + orderedIds
        val drawingIterator = drawingOrder.iterator()
        val targetOrder = layers.map { layer -> if (layer.id >= 3) drawingIterator.next() else layer.id }
        for (targetPosition in targetOrder.indices) {
            val targetId = targetOrder[targetPosition]
            var currentPosition = (0 until EsenhoNativeBridge.nativeLayerGetCount())
                .firstOrNull { EsenhoNativeBridge.nativeLayerGetOrder(it) == targetId } ?: continue
            while (currentPosition > targetPosition) {
                EsenhoNativeBridge.nativeLayerMoveDown(targetId)
                currentPosition--
            }
            while (currentPosition < targetPosition) {
                EsenhoNativeBridge.nativeLayerMoveUp(targetId)
                currentPosition++
            }
        }
        syncLayers()
    }

    fun toggleRasterLayerGroupVisibility(id: String) {
        val group = rasterLayerGroups[id] ?: return
        group.visible = !group.visible
        applyRasterGroupVisibility(group.id)
        syncTrajectoryObjects()
        vectorTrajectoriesRevision++
    }

    fun deleteRasterLayerGroup(id: String) {
        val group = rasterLayerGroups.remove(id) ?: return
        val ungroupedLayers = group.layerIds.toList()
        group.vectorTrajectoryIds.clear()
        if (group.parentId == null) rasterGroupOrder.remove(id)
        else rasterLayerGroups[group.parentId]?.childGroupIds?.remove(id)
        group.childGroupIds.forEach { childId -> nestRasterLayerGroup(childId, group.parentId) }
        group.layerIds.clear()
        ungroupedLayers.forEach { layerId ->
            val layerVisible = layerBaseVisibility[layerId] ?: true
            val celVisible = animationTracks[layerId]?.let { track -> track.frames.getOrNull(track.activeCelIndex)?.visible ?: false } ?: true
            EsenhoNativeBridge.nativeLayerSetVisible(layerId, if (layerVisible && celVisible) 1 else 0)
        }
        syncNativeLayerOrderFromRasterGroups()
        rasterBitmap()
        vectorTrajectoriesRevision++
    }

    fun renameLayer(idx: Int, name: String) {
        val normalized = name.trim()
        if (normalized.isEmpty() || layers.none { it.id == idx }) return
        if (layerNames[idx] == normalized || layers.firstOrNull { it.id == idx }?.name == normalized) return
        val historyToken = beginRasterLayerEdit(idx)
        layerNames[idx] = normalized
        layers.firstOrNull { it.id == idx }?.name = normalized
        finishRasterLayerEdit(historyToken)
    }

    fun addLayer(): Int {
        // A pending transform (e.g. right after importing an image) holds the
        // only copy of the edited layer pixels. Commit it before adding a layer,
        // otherwise cancel restores the pre-transform backup and loses edits.
        if (transformState != null) commitTransform()
        // Only the active cel can have uncaptured edits. Existing native layers
        // already represent the shared tick; creating an empty layer must not
        // copy every cel and replay the entire timeline.
        captureCurrentFrame()
        val previousActive = activeLayerIndex
        val previousTick = currentAnimationTick
        val groupsBefore = rasterGroupMembershipSnapshot()
        val token = pushUndoSnapshot()
        val idx = withNativeLayerUpdate {
            val added = EsenhoNativeBridge.nativeLayerAdd()
            if (added < 0) {
                if (token != 0L) EsenhoNativeBridge.nativeCancelStroke()
                EsenhoNativeBridge.nativeLayerSelect(previousActive)
                return@withNativeLayerUpdate added
            }
            syncLayers(blankLayerId = added)
            animationTracks[added]?.let { track ->
                // Exposures remain half-open: a new one-tick cel may not be
                // exposed at the existing global tick. Update only this layer.
                track.activeCelIndex = if (track.frames.isEmpty()) -1 else 0
                if (track.activeCelIndex < 0) {
                    EsenhoNativeBridge.nativeLayerSetVisible(added, 0)
                }
            }
            if (token != 0L) recordLayerAddHistory(token, added, previousActive, previousTick, groupsBefore)
            added
        }
        if (idx >= 0) rasterBitmap()
        return idx
    }

    fun duplicateLayer(idx: Int): Int {
        if (layers.none { it.id == idx }) return -1
        if (transformState != null) cancelTransform()
        captureAllCurrentFrames()
        val previousActive = activeLayerIndex
        val previousTick = currentAnimationTick
        val groupsBefore = rasterGroupMembershipSnapshot()
        val token = pushUndoSnapshot()
        val newIdx = EsenhoNativeBridge.nativeLayerDuplicate(idx)
        if (newIdx < 0) {
            if (token != 0L) EsenhoNativeBridge.nativeCancelStroke()
            EsenhoNativeBridge.nativeLayerSelect(previousActive)
            return newIdx
        }
        syncLayers()
        if (token != 0L) recordLayerAddHistory(token, newIdx, previousActive, previousTick, groupsBefore)
        applyAnimationTick(previousTick, captureActive = false)
        return newIdx
    }

    private fun rasterGroupMembershipSnapshot(): Map<String, List<Int>> =
        rasterLayerGroups.mapValues { (_, group) -> group.layerIds.toList() }

    private fun recordLayerAddHistory(
        token: Long,
        layerId: Int,
        activeBefore: Int,
        tickBefore: Int,
        groupsBefore: Map<String, List<Int>>
    ) {
        val track = animationTracks[layerId] ?: return
        if (track.frames.isEmpty()) return
        val width = EsenhoNativeBridge.nativeLayerGetWidth(layerId).takeIf { it > 0 }
            ?: track.frames[track.activeCelIndex.coerceIn(track.frames.indices)].bitmap.width
        val height = EsenhoNativeBridge.nativeLayerGetHeight(layerId).takeIf { it > 0 }
            ?: track.frames[track.activeCelIndex.coerceIn(track.frames.indices)].bitmap.height
        layerAddHistory[token] = LayerAddHistory(
            layerId = layerId,
            layerState = captureRasterLayerState(layerId),
            track = track,
            width = width,
            height = height,
            orderPosition = layers.indexOfFirst { it.id == layerId }.coerceAtLeast(0),
            activeLayerBefore = activeBefore,
            activeLayerAfter = layerId,
            tickBefore = tickBefore,
            tickAfter = currentAnimationTick,
            groupLayerIdsBefore = groupsBefore,
            groupLayerIdsAfter = rasterGroupMembershipSnapshot(),
            snapshotSerial = undoSnapshotSerial
        )
    }

    fun selectLayer(idx: Int) {
        // A pending transform (e.g. the one opened automatically after importing
        // an image) holds the only copy of the edited pixels. Commit it before
        // switching layers, otherwise replaying the cel would restore the
        // untransformed bitmap and discard the user's edits.
        if (transformState != null) commitTransform()
        // Creation already selects and synchronizes the new layer. In
        // particular, scripting must not replay all tracks a second time.
        if (idx == activeLayerIndex) return
        selectedStrokeIndex = null; strokeMoveMode = false
        val preservedTick = currentAnimationTick
        captureCurrentFrame()
        EsenhoNativeBridge.nativeLayerSelect(idx)
        activeLayerIndex = idx
        syncAnimationTracks()
        // Changing the active layer must not move the shared timeline. Resolve
        // the cel for every layer at the existing global tick instead.
        applyAnimationTick(preservedTick, captureActive = false)
    }

    fun deleteLayer(idx: Int) {
        if (layers.size <= 1) return
        if (layers.none { it.id == idx }) return
        if (transformState != null) cancelTransform()
        captureAllCurrentFrames()
        syncAnimationTracks()
        val track = animationTracks[idx] ?: return
        if (track.frames.isEmpty()) return
        val orderPosition = layers.indexOfFirst { it.id == idx }
        val layerState = captureRasterLayerState(idx)
        val groupLayerIdsBefore = rasterLayerGroups.mapValues { (_, group) -> group.layerIds.toList() }
        val previousActive = activeLayerIndex
        val previousTick = currentAnimationTick
        EsenhoNativeBridge.nativeLayerSelect(idx)
        val token = pushUndoSnapshot()
        if (token == 0L) {
            EsenhoNativeBridge.nativeLayerSelect(previousActive)
            return
        }
        val width = EsenhoNativeBridge.nativeLayerGetWidth(idx).takeIf { it > 0 }
            ?: track.frames[track.activeCelIndex.coerceIn(track.frames.indices)].bitmap.width
        val height = EsenhoNativeBridge.nativeLayerGetHeight(idx).takeIf { it > 0 }
            ?: track.frames[track.activeCelIndex.coerceIn(track.frames.indices)].bitmap.height
        val history = LayerDeleteHistory(
            layerId = idx,
            layerState = layerState,
            track = track,
            width = width,
            height = height,
            orderPosition = orderPosition,
            activeLayerBefore = previousActive,
            activeLayerAfter = previousActive,
            tickBefore = previousTick,
            tickAfter = previousTick,
            groupLayerIdsBefore = groupLayerIdsBefore,
            groupLayerIdsAfter = groupLayerIdsBefore,
            snapshotSerial = undoSnapshotSerial
        )
        layerDeleteHistory[token] = history
        animationTracks.remove(idx)
        EsenhoNativeBridge.nativeLayerDelete(idx)
        syncLayers()
        history.groupLayerIdsAfter = rasterLayerGroups.mapValues { (_, group) -> group.layerIds.toList() }
        val afterActive = previousActive.takeIf { layerId -> layers.any { it.id == layerId } }
            ?: activeLayerIndex
        EsenhoNativeBridge.nativeLayerSelect(afterActive)
        activeLayerIndex = afterActive
        history.activeLayerAfter = afterActive
        currentAnimationTick = previousTick.coerceIn(0, (totalAnimationTicks() - 1).coerceAtLeast(0))
        history.tickAfter = currentAnimationTick
        applyAnimationTick(currentAnimationTick, captureActive = false)
    }

    fun setLayerOpacity(idx: Int, opacity: Int, commitUndo: Boolean = false) {
        val baseOpacity = opacity.coerceIn(0, 255)
        var pending = pendingLayerOpacityEdit
        if (pending != null && pending.first != idx) {
            finishRasterLayerEdit(pending.second)
            pending = null
        }
        if (pending == null) {
            pending = idx to beginRasterLayerEdit(idx)
            pendingLayerOpacityEdit = pending
        }
        layerBaseOpacities[idx] = baseOpacity
        val celOpacity = animationTracks[idx]?.frames?.getOrNull(animationTracks[idx]?.activeCelIndex ?: -1)?.opacity ?: 255
        EsenhoNativeBridge.nativeLayerSetOpacity(idx, baseOpacity * celOpacity / 255)
        finishRasterLayerEdit(pending.second, closeOpacityEdit = commitUndo)
        syncLayers()
        rasterBitmap()
    }

    fun setLayerVisible(idx: Int, visible: Boolean) {
        if ((layerBaseVisibility[idx] ?: (EsenhoNativeBridge.nativeLayerGetVisible(idx) == 1)) == visible) return
        val historyToken = beginRasterLayerEdit(idx)
        layerBaseVisibility[idx] = visible
        val celVisible = animationTracks[idx]?.let { track -> track.frames.getOrNull(track.activeCelIndex)?.visible ?: false } ?: true
        EsenhoNativeBridge.nativeLayerSetVisible(
            idx,
            if (visible && isRasterLayerGroupVisible(idx) && celVisible) 1 else 0
        )
        finishRasterLayerEdit(historyToken)
        syncLayers()
    }

    fun setLayerBlendMode(idx: Int, mode: LayerBlendMode) {
        if (EsenhoNativeBridge.nativeLayerGetBlendMode(idx) == mode.id) return
        val historyToken = beginRasterLayerEdit(idx)
        EsenhoNativeBridge.nativeLayerSetBlendMode(idx, mode.id)
        finishRasterLayerEdit(historyToken)
        syncLayers()
    }

    fun setLayerAlphaLock(idx: Int, locked: Boolean) {
        if ((EsenhoNativeBridge.nativeLayerGetAlphaLock(idx) == 1) == locked) return
        val historyToken = beginRasterLayerEdit(idx)
        EsenhoNativeBridge.nativeLayerSetAlphaLock(idx, if (locked) 1 else 0)
        finishRasterLayerEdit(historyToken)
        syncLayers()
    }

    fun setLayerClipping(idx: Int, clipping: Boolean) {
        if ((EsenhoNativeBridge.nativeLayerGetClipping(idx) == 1) == clipping) return
        val historyToken = beginRasterLayerEdit(idx)
        EsenhoNativeBridge.nativeLayerSetClipping(idx, if (clipping) 1 else 0)
        finishRasterLayerEdit(historyToken)
        syncLayers()
    }

    fun moveLayerUp(idx: Int) {
        moveLayerByOrderDelta(idx, -1)
    }

    fun moveLayerDown(idx: Int) {
        moveLayerByOrderDelta(idx, 1)
    }

    fun beginLayerOrderChange(): Long {
        val before = layers.map { it.id }
        val token = pushUndoSnapshot()
        if (token != 0L) {
            layerOrderHistory[token] = LayerOrderHistory(before, before, undoSnapshotSerial)
        }
        return token
    }

    fun moveLayerByOrderDelta(
        idx: Int,
        delta: Int,
        captureUndo: Boolean = true,
        orderHistoryToken: Long = 0L
    ) {
        if (delta == 0) return
        val token = if (captureUndo) beginLayerOrderChange() else orderHistoryToken
        var moved = false
        if (delta < 0) {
            for (step in 0 until -delta) {
                if (EsenhoNativeBridge.nativeLayerMoveUp(idx) != 1) break
                moved = true
            }
        } else {
            for (step in 0 until delta) {
                if (EsenhoNativeBridge.nativeLayerMoveDown(idx) != 1) break
                moved = true
            }
        }
        if (moved) {
            syncLayers()
            val positions = layers.mapIndexed { index, layer -> layer.id to index }.toMap()
            rasterLayerGroups.values.forEach { group -> group.layerIds.sortBy { positions[it] ?: Int.MAX_VALUE } }
            if (rasterLayerGroups.isNotEmpty()) syncNativeLayerOrderFromRasterGroups()
            if (token != 0L) layerOrderHistory[token]?.after = layers.map { it.id }
        } else if (captureUndo && token != 0L) {
            layerOrderHistory.remove(token)
        }
    }

    private fun captureRasterLayerState(idx: Int): RasterLayerState {
        val model = layers.firstOrNull { it.id == idx }
        return RasterLayerState(
            name = layerNames[idx] ?: model?.name.orEmpty(),
            opacity = layerBaseOpacities[idx] ?: model?.opacity ?: EsenhoNativeBridge.nativeLayerGetOpacity(idx),
            visible = layerBaseVisibility[idx] ?: model?.visible ?: (EsenhoNativeBridge.nativeLayerGetVisible(idx) == 1),
            blendMode = EsenhoNativeBridge.nativeLayerGetBlendMode(idx),
            alphaLock = EsenhoNativeBridge.nativeLayerGetAlphaLock(idx) == 1,
            clipping = EsenhoNativeBridge.nativeLayerGetClipping(idx) == 1
        )
    }

    private fun beginRasterLayerEdit(idx: Int): Long {
        val before = captureRasterLayerState(idx)
        val token = pushUndoSnapshot()
        if (token != 0L) {
            rasterLayerHistory[token] = RasterLayerHistory(idx, before, before, undoSnapshotSerial)
        }
        return token
    }

    private fun finishRasterLayerEdit(token: Long, closeOpacityEdit: Boolean = true) {
        if (token != 0L) {
            rasterLayerHistory[token]?.let { it.after = captureRasterLayerState(it.layerId) }
        }
        if (closeOpacityEdit && pendingLayerOpacityEdit?.second == token) pendingLayerOpacityEdit = null
    }

    fun mergeDown(idx: Int) {
        if (layers.none { it.id == idx }) return
        if (transformState != null) cancelTransform()
        captureAllCurrentFrames()
        syncAnimationTracks()

        val sourcePosition = layers.indexOfFirst { it.id == idx }
        if (sourcePosition <= 0) return
        val destinationId = layers[sourcePosition - 1].id
        val sourceTrack = animationTracks[idx] ?: return
        val destinationTrack = animationTracks[destinationId] ?: return
        if (sourceTrack.frames.isEmpty() || destinationTrack.frames.isEmpty()) return

        val sourceState = captureRasterLayerState(idx)
        val beforeGroups = rasterLayerGroups.mapValues { (_, group) -> group.layerIds.toList() }
        val mergedFrames = buildMergedTrackFrames(
            destinationTrack,
            sourceTrack,
            sourceState.opacity,
            sourceState.blendMode,
            sourceState.clipping,
            // Base visibility, not the current cel's flag: hidden cels must not be
            // baked in, but the merge still walks every exposure of the track.
            sourceState.visible && isRasterLayerGroupVisible(idx)
        ) ?: return
        val previousActive = activeLayerIndex
        val previousTick = currentAnimationTick

        EsenhoNativeBridge.nativeLayerSelect(idx)
        val token = pushUndoSnapshot()
        if (token == 0L) {
            mergedFrames.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
            EsenhoNativeBridge.nativeLayerSelect(previousActive)
            return
        }
        val sourceWidth = EsenhoNativeBridge.nativeLayerGetWidth(idx).takeIf { it > 0 }
            ?: sourceTrack.frames[sourceTrack.activeCelIndex.coerceIn(sourceTrack.frames.indices)].bitmap.width
        val sourceHeight = EsenhoNativeBridge.nativeLayerGetHeight(idx).takeIf { it > 0 }
            ?: sourceTrack.frames[sourceTrack.activeCelIndex.coerceIn(sourceTrack.frames.indices)].bitmap.height
        val history = LayerMergeHistory(
            sourceLayerId = idx,
            destinationLayerId = destinationId,
            sourceLayerState = sourceState,
            sourceTrack = sourceTrack,
            destinationTrackBefore = destinationTrack,
            destinationTrackAfter = AnimationTrack(destinationId, mergedFrames),
            sourceWidth = sourceWidth,
            sourceHeight = sourceHeight,
            sourceOrderPosition = sourcePosition,
            activeLayerBefore = previousActive,
            tickBefore = previousTick,
            tickAfter = previousTick,
            groupLayerIdsBefore = beforeGroups,
            groupLayerIdsAfter = beforeGroups,
            snapshotSerial = undoSnapshotSerial
        )
        layerMergeHistory[token] = history

        animationTracks.remove(idx)
        animationTracks[destinationId] = history.destinationTrackAfter
        EsenhoNativeBridge.nativeLayerSelect(destinationId)
        EsenhoNativeBridge.nativeLayerDelete(idx)
        syncLayers()
        history.groupLayerIdsAfter = rasterLayerGroups.mapValues { (_, group) -> group.layerIds.toList() }
        currentAnimationTick = previousTick.coerceIn(0, (totalAnimationTicks() - 1).coerceAtLeast(0))
        history.tickAfter = currentAnimationTick
        activeLayerIndex = destinationId
        applyAnimationTick(currentAnimationTick, captureActive = false)
    }

    private fun buildMergedTrackFrames(
        destination: AnimationTrack,
        source: AnimationTrack,
        sourceLayerOpacity: Int,
        sourceBlendMode: Int = LayerBlendMode.NORMAL.id,
        sourceClipping: Boolean = false,
        sourceVisible: Boolean = true
    ): MutableList<AnimationCel>? {
        fun celAt(track: AnimationTrack, tick: Int): AnimationCel? =
            track.frames.firstOrNull()

        val totalTicks = maxOf(
            destination.frames.sumOf { it.duration.coerceAtLeast(1) },
            source.frames.sumOf { it.duration.coerceAtLeast(1) }
        )
        if (totalTicks <= 0) return null
        val boundaries = sortedSetOf(0, totalTicks)
        listOf(destination, source).forEach { track ->
            var boundary = 0
            track.frames.forEach { cel ->
                boundary += cel.duration.coerceAtLeast(1)
                if (boundary in 1 until totalTicks) boundaries.add(boundary)
            }
        }

        val segments = boundaries.toList().zipWithNext()
        val merged = mutableListOf<AnimationCel>()
        return try {
            segments.forEachIndexed { index, (start, end) ->
                val destinationCel = celAt(destination, start)
                val sourceCel = celAt(source, start)
                val bitmap = Bitmap.createBitmap(
                    width,
                    height,
                    Bitmap.Config.ARGB_8888
                )
                // Cels are raw copies of layer pixels, so composite them with the
                // engine's own blending instead of Canvas.drawBitmap: a Canvas draw
                // assumes premultiplied pixels and destroys semi-transparent ones.
                val sourceOpacity = (sourceLayerOpacity.coerceIn(0, 255) * (sourceCel?.opacity ?: 0).coerceIn(0, 255)) / 255
                EsenhoNativeBridge.nativeMergeCelBitmaps(
                    out = bitmap,
                    destination = destinationCel?.bitmap?.takeIf { destinationCel.visible && !it.isRecycled },
                    source = sourceCel?.bitmap?.takeIf {
                        sourceVisible && sourceCel.visible && !it.isRecycled && sourceOpacity > 0
                    },
                    sourceOpacity = sourceOpacity,
                    blendMode = sourceBlendMode,
                    clipToDestination = sourceClipping
                )
                merged += AnimationCel(
                    id = "merge_${System.nanoTime()}_$index",
                    bitmap = bitmap,
                    duration = (end - start).coerceAtLeast(1),
                    visible = destinationCel?.visible == true || sourceCel?.visible == true,
                    opacity = destinationCel?.opacity ?: 255
                )
            }
            merged
        } catch (_: OutOfMemoryError) {
            merged.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
            null
        } catch (error: RuntimeException) {
            merged.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
            throw error
        }
    }

    fun clearActiveLayer() {
        if (transformState != null) cancelTransform()
        pushUndoSnapshot()
        EsenhoNativeBridge.nativeLayerClear(activeLayerIndex)
        captureCurrentFrame()
    }

    fun dryPaintWater() {
        EsenhoNativeBridge.nativeDryAllWater()
        rasterBitmap()
    }

    fun diffusePaintWater(steps: Int = 1) {
        pushUndoSnapshot()
        EsenhoNativeBridge.nativeStepWaterDiffusion(steps.coerceIn(1, 16))
        captureCurrentFrame()
        rasterBitmap()
    }

    /** Compatibility alias. Raster dimensions belong to the full project. */
    fun resizeActiveCel(newWidth: Int, newHeight: Int, resample: Boolean): Boolean = resizeCanvas(newWidth, newHeight, resample)

    // ── Animation Frame-by-Frame (Raster Animator) ──

    fun captureCurrentFrame(layerId: Int = activeLayerIndex) {
        captureCurrentFrame(layerId, null)
    }

    private fun captureCurrentFrame(layerId: Int, dirtyRect: IntArray?) {
        val track = animationTracks[layerId] ?: return
        if (track.activeCelIndex in track.frames.indices) {
            val cel = track.frames[track.activeCelIndex]
            var requiresFullRefresh = false
            if (cel.bitmap.isRecycled || cel.bitmap.width != width || cel.bitmap.height != height) {
                val replacement =
                    if (cel.bitmap.isRecycled)
                        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    else resizeBitmapToCanvas(cel.bitmap, width, height, true)
                if (!cel.bitmap.isRecycled) cel.bitmap.recycle()
                cel.bitmap = replacement
                requiresFullRefresh = true
            } else if (dirtyRect == null) {
                cel.bitmap.eraseColor(Color.TRANSPARENT)
            }
            val partial = dirtyRect?.takeIf { !requiresFullRefresh &&
                it.size >= 4 && it[0] >= 0 && it[1] >= 0 && it[2] >= it[0] && it[3] >= it[1] &&
                    it[2] < width && it[3] < height
            }
            if (partial == null || !EsenhoNativeBridge.nativeLayerGetBitmapRegion(
                    track.layerId, cel.bitmap, partial[0], partial[1], partial[2], partial[3]
                )) {
                cel.bitmap.eraseColor(Color.TRANSPARENT)
                EsenhoNativeBridge.nativeLayerGetBitmap(track.layerId, cel.bitmap)
            }
        }
    }

    private fun captureAllCurrentFrames() {
        animationTracks.keys.toList().forEach(::captureCurrentFrame)
    }

    // ── Drawing & Touch Execution ──

    internal fun toNativeColor(color: Int): Int {
        val a = (color ushr 24) and 0xFF
        val r = (color ushr 16) and 0xFF
        val g = (color ushr 8) and 0xFF
        val b = color and 0xFF
        // ABGR little-endian: (A << 24) | (B << 16) | (G << 8) | R
        return (a shl 24) or (b shl 16) or (g shl 8) or r
    }

    fun pickColorAt(x: Float, y: Float): Int {
        val picked = EsenhoNativeBridge.nativePickColor(x.toInt(), y.toInt(), 1)
        if ((picked ushr 24) > 0) {
            currentColor = picked
        }
        return currentColor
    }

    fun onTouchDown(x: Float, y: Float, pressure: Float = 0.85f, tiltX: Int = 0, tiltY: Int = 0) {
        endCurveStroke()
        strokeUsageHistory.cancel()
        if (currentTool == ToolMode.EYEDROPPER) {
            pickColorAt(x, y)
            return
        }

        activeStrokeUndoToken = 0L

        if (currentTool == ToolMode.SELECT_WAND) {
            selectionPath = null
            EsenhoNativeBridge.nativeSelectWand(
                activeLayerIndex,
                x.roundToInt().coerceIn(0, width - 1),
                y.roundToInt().coerceIn(0, height - 1),
                wandTolerance.coerceIn(0, 255),
                if (wandContiguous) 1 else 0,
                selectionOp.id
            )
            updateSelectionInfo()
            isStrokeActive = false
            return
        }

        if (currentTool != ToolMode.PAN && currentTool != ToolMode.SELECT_RECT && currentTool != ToolMode.SELECT_LASSO && currentTool != ToolMode.SELECT_ELLIPSE && currentTool != ToolMode.SELECT_BRUSH_MASK) {
            activeStrokeUndoToken = pushUndoSnapshot()
        }

        isStrokeActive = true
        val usesBrush = currentTool in setOf(ToolMode.BRUSH, ToolMode.ERASER, ToolMode.SMUDGE, ToolMode.BLEND)
        val usesColor = currentTool in setOf(ToolMode.BRUSH, ToolMode.BLEND, ToolMode.LINE,
            ToolMode.RECTANGLE, ToolMode.ELLIPSE, ToolMode.LASSO_FILL)
        strokeUsageHistory.begin(
            if (usesBrush) activeBrushId else null,
            if (usesColor) currentColor else null,
        )
        strokeStartX = x
        strokeStartY = y
        strokeCurrentX = x
        strokeCurrentY = y
        lastX = x
        lastY = y
        strokeSmoothX = x
        strokeSmoothY = y
        strokeLastMidX = x
        strokeLastMidY = y
        strokePrevTargetX = x
        strokePrevTargetY = y

        if (currentTool in setOf(ToolMode.BRUSH, ToolMode.ERASER, ToolMode.SMUDGE, ToolMode.BLEND)) {
            EsenhoNativeBridge.nativeStrokeRecordingIdentity(activeBrushId)
            curveRuntime.begin(x, y, pressure, tiltX, tiltY)
        }
        val isEraser = if (currentTool == ToolMode.ERASER) 1 else 0
        val nativeCol = toNativeColor(currentColor)
        val pInt = (pressure.coerceIn(0.01f, 1f) * 1000).toInt()

        when (currentTool) {
            ToolMode.BRUSH, ToolMode.ERASER, ToolMode.SMUDGE, ToolMode.BLEND -> {
                val activeWasm = selectedWasmBrush
                val activeJs = selectedJsBrush
                if (activeWasm != null) {
                    wasmBrushRuntime.beginStroke(activeWasm)
                    wasmBrushRuntime.segment(0, x, y, pressure, tiltX, tiltY)
                } else if (activeJs != null) {
                    jsBrushRuntime.beginStroke(activeJs)
                    curveRuntime.applyAt(x, y)
                    jsBrushRuntime.segment(0, x, y, pressure, tiltX, tiltY)
                } else {
                    val mode = when (currentTool) {
                        ToolMode.SMUDGE -> 1
                        ToolMode.BLEND -> 2
                        else -> 0
                    }
                    EsenhoNativeBridge.nativeBrushSetType(mode)
                    emitCurveStroke(0, x, y, x, y, nativeCol, isEraser, pInt, tiltX, tiltY)
                }
            }
            ToolMode.FILL -> {
                EsenhoNativeBridge.nativeBrushSetType(3) // W_MODE_FILL
                emitCurveStroke(0, x, y, x, y, nativeCol, 0, 1000, 0, 0)
                isStrokeActive = false
                captureCurrentFrame()
            }
            ToolMode.LASSO_FILL -> {
                lassoPoints.clear()
                lassoPoints.add(Pair(x.toInt(), y.toInt()))
                EsenhoNativeBridge.nativeBrushSetType(4) // W_MODE_LASSO_FILL
                emitCurveStroke(0, x, y, x, y, nativeCol, 0, 1000, 0, 0)
            }
            ToolMode.SELECT_LASSO -> {
                lassoPoints.clear()
                lassoPoints.add(Pair(x.toInt(), y.toInt()))
            }
            ToolMode.SELECT_BRUSH_MASK -> {
                lassoPoints.clear()
                lassoPoints.add(Pair(x.roundToInt(), y.roundToInt()))
                selectionBrushRestoreLayer = activeLayerIndex
                selectionBrushScratchLayer = EsenhoNativeBridge.nativeGetSelectionScratchLayer()
                val info = IntArray(6)
                selectionBrushOriginalInfo = if (EsenhoNativeBridge.nativeSelectGetInfo(info) && info[0] != 0) info else null
                selectionBrushOriginalMask = selectionBrushOriginalInfo?.takeIf { it[5] != 0 }?.let { selection ->
                    ByteArray(selection[3] * selection[4]).also { EsenhoNativeBridge.nativeSelectGetMask(it) }
                }
                if (selectionBrushScratchLayer >= 0) {
                    EsenhoNativeBridge.nativeSelectClear()
                    EsenhoNativeBridge.nativeLayerSelect(selectionBrushScratchLayer)
                    EsenhoNativeBridge.nativeLayerClear(selectionBrushScratchLayer)
                    EsenhoNativeBridge.nativeBrushSetType(0)
                    emitCurveStroke(0, x, y, x, y, toNativeColor(Color.WHITE), 0, pInt, tiltX, tiltY)
                    lastX = x
                    lastY = y
                }
            }
            else -> {}
        }

    }

    fun onTouchMove(x: Float, y: Float, pressure: Float = 0.85f, tiltX: Int = 0, tiltY: Int = 0) {
        if (!isStrokeActive) return
        curveRuntime.event(x, y, pressure, tiltX, tiltY)
        if (selectedJsBrush != null) curveRuntime.applyAt(x, y)
        else curveRuntime.applyAt(strokeLastMidX, strokeLastMidY)

        strokeCurrentX = x
        strokeCurrentY = y

        val nativeCol = toNativeColor(currentColor)
        val pInt = (pressure.coerceIn(0.01f, 1f) * 1000).toInt()

        when (currentTool) {
            ToolMode.BRUSH, ToolMode.ERASER, ToolMode.SMUDGE, ToolMode.BLEND -> {
                val activeWasm = selectedWasmBrush
                val activeJs = selectedJsBrush
                if (activeWasm != null) {
                    wasmBrushRuntime.segment(1, x, y, pressure, tiltX, tiltY)
                } else if (activeJs != null) {
                    jsBrushRuntime.segment(1, x, y, pressure, tiltX, tiltY)
                } else {
                val p = selectedPreset?.takeIf { selectedBrush == null }
                val smooth = curveRuntime.effective(19, p?.smoothing ?: brushSmooth)
                val midpoint = curveRuntime.effective(20, p?.midpoint ?: getPresetParam(20))

                // Responsive Exponential Moving Average when smooth > 0; direct 1.0 tracking when smooth == 0
                val s = smooth / 100f
                val factor = if (smooth > 0) max(0.015f, (1.0f - s * 0.96f).pow(2.2f)) else 1.0f
                val targetX = strokeSmoothX + (x - strokeSmoothX) * factor
                val targetY = strokeSmoothY + (y - strokeSmoothY) * factor

                val pPrevX = strokeSmoothX
                val pPrevY = strokeSmoothY
                val pCurrX = targetX
                val pCurrY = targetY

                // Midpoint & Curvature Tension Dynamics:
                // - 0%: tension = 0 -> collapses into straight chords
                // - 50%: tension = 1.0 -> standard smooth quadratic Bézier curve
                // - 100%: tension = 2.0 -> deep elastic curvature
                val midClamped = midpoint.coerceIn(0, 100)
                val ratio = 0.15f + (midClamped / 100f) * 0.70f
                val tension = midClamped / 50f

                val midPrevX = strokeLastMidX
                val midPrevY = strokeLastMidY
                val midCurrX = pPrevX + (pCurrX - pPrevX) * ratio
                val midCurrY = pPrevY + (pCurrY - pPrevY) * ratio

                val chordMidX = (midPrevX + midCurrX) * 0.5f
                val chordMidY = (midPrevY + midCurrY) * 0.5f
                val ctrlX = chordMidX + (pPrevX - chordMidX) * tension
                val ctrlY = chordMidY + (pPrevY - chordMidY) * tension

                val chordDist = hypot(midCurrX - midPrevX, midCurrY - midPrevY)
                val arcDist = hypot(ctrlX - midPrevX, ctrlY - midPrevY) + hypot(midCurrX - ctrlX, midCurrY - ctrlY)
                val curveLen = (chordDist + arcDist) * 0.5f
                val deltaArc = arcDist - chordDist

                var steps = 1
                if (tension > 0.05f && curveLen > 1.5f && deltaArc > 0.35f) {
                    steps = min(8, max(2, ceil(curveLen / 4.0f).toInt()))
                }

                var lastSubX = midPrevX
                var lastSubY = midPrevY

                for (step in 1..steps) {
                    val t = step.toFloat() / steps.toFloat()
                    val invT = 1.0f - t
                    val bx = invT * invT * midPrevX + 2.0f * invT * t * ctrlX + t * t * midCurrX
                    val by = invT * invT * midPrevY + 2.0f * invT * t * ctrlY + t * t * midCurrY

                    val strokeEraser = if (currentTool == ToolMode.ERASER) 1 else 0
                    emitCurveStroke(1, bx, by, lastSubX, lastSubY, nativeCol, strokeEraser, pInt, tiltX, tiltY)
                    lastSubX = bx
                    lastSubY = by
                }

                strokeSmoothX = targetX
                strokeSmoothY = targetY
                strokeLastMidX = midCurrX
                strokeLastMidY = midCurrY
                strokePrevTargetX = pPrevX
                strokePrevTargetY = pPrevY
                lastX = targetX
                lastY = targetY
                }
            }
            ToolMode.LASSO_FILL -> {
                lassoPoints.add(Pair(x.toInt(), y.toInt()))
                emitCurveStroke(1, x, y, lastX, lastY, nativeCol, 0, 1000, 0, 0)
                lastX = x
                lastY = y
            }
            ToolMode.SELECT_LASSO -> {
                lassoPoints.add(Pair(x.toInt(), y.toInt()))
            }
            ToolMode.SELECT_BRUSH_MASK -> {
                lassoPoints.add(Pair(x.roundToInt(), y.roundToInt()))
                if (selectionBrushScratchLayer >= 0) {
                    emitCurveStroke(
                        1, x, y, lastX, lastY, toNativeColor(Color.WHITE), 0, pInt, tiltX, tiltY
                    )
                    lastX = x
                    lastY = y
                }
            }
            else -> {}
        }
    }

    fun onTouchUp(x: Float, y: Float, pressure: Float = 0f, tiltX: Int = 0, tiltY: Int = 0) {
        if (!isStrokeActive) return
        isStrokeActive = false

        strokeCurrentX = x
        strokeCurrentY = y

        val isEraser = if (currentTool == ToolMode.ERASER) 1 else 0
        val nativeCol = toNativeColor(currentColor)
        val pInt = (pressure.coerceIn(0.01f, 1f) * 1000).toInt()

        when (currentTool) {
            ToolMode.BRUSH, ToolMode.ERASER, ToolMode.SMUDGE, ToolMode.BLEND -> {
                if (selectedWasmBrush != null) {
                    wasmBrushRuntime.segment(2, x, y, pressure, tiltX, tiltY)
                } else if (selectedJsBrush != null) {
                    jsBrushRuntime.segment(2, x, y, pressure, tiltX, tiltY)
                } else {
                val finalX = strokeSmoothX
                val finalY = strokeSmoothY
                val dEnd = hypot(finalX - strokeLastMidX, finalY - strokeLastMidY)
                var lastSubX = strokeLastMidX
                var lastSubY = strokeLastMidY

                if (dEnd > 0.25f) {
                    val steps = max(1, min(8, ceil(dEnd / 3.0f).toInt()))
                    for (step in 1..steps) {
                        val t = step.toFloat() / steps.toFloat()
                        val invT = 1.0f - t
                        val bx = invT * invT * strokeLastMidX + 2.0f * invT * t * finalX + t * t * finalX
                        val by = invT * invT * strokeLastMidY + 2.0f * invT * t * finalY + t * t * finalY
                        emitCurveStroke(1, bx, by, lastSubX, lastSubY, nativeCol, isEraser, pInt, tiltX, tiltY)
                        lastSubX = bx
                        lastSubY = by
                    }
                }
                emitCurveStroke(2, finalX, finalY, lastSubX, lastSubY, nativeCol, isEraser, pInt, tiltX, tiltY)
                }
            }
            ToolMode.LASSO_FILL -> {
                lassoPoints.add(Pair(x.toInt(), y.toInt()))
                emitCurveStroke(2, x, y, lastX, lastY, nativeCol, 0, 1000, 0, 0)
                lassoPoints.clear()
                rasterBitmap()
            }
            ToolMode.LINE -> {
                EsenhoNativeBridge.nativeDrawLine(strokeStartX.toInt(), strokeStartY.toInt(), x.toInt(), y.toInt(), nativeCol)
            }
            ToolMode.RECTANGLE -> {
                val rx = Math.min(strokeStartX, x).toInt()
                val ry = Math.min(strokeStartY, y).toInt()
                val rw = Math.abs(x - strokeStartX).toInt()
                val rh = Math.abs(y - strokeStartY).toInt()
                if (rw > 0 && rh > 0) {
                    EsenhoNativeBridge.nativeDrawRect(rx, ry, rw, rh, nativeCol)
                }
            }
            ToolMode.ELLIPSE -> {
                val cx = ((strokeStartX + x) / 2f).toInt()
                val cy = ((strokeStartY + y) / 2f).toInt()
                val rx = (abs(x - strokeStartX) / 2f).roundToInt()
                val ry = (abs(y - strokeStartY) / 2f).roundToInt()
                if (rx > 0 && ry > 0) {
                    EsenhoNativeBridge.nativeDrawEllipse(cx, cy, rx, ry, nativeCol)
                }
            }
            ToolMode.ERASE_RECTANGLE -> {
                val rx = min(strokeStartX, x).toInt()
                val ry = min(strokeStartY, y).toInt()
                val rw = abs(x - strokeStartX).toInt()
                val rh = abs(y - strokeStartY).toInt()
                if (rw > 0 && rh > 0) EsenhoNativeBridge.nativeEraseRect(rx, ry, rw, rh)
                rasterBitmap()
            }
            ToolMode.ERASE_ELLIPSE -> {
                val cx = ((strokeStartX + x) / 2f).roundToInt()
                val cy = ((strokeStartY + y) / 2f).roundToInt()
                val rx = (abs(x - strokeStartX) / 2f).roundToInt()
                val ry = (abs(y - strokeStartY) / 2f).roundToInt()
                if (rx > 0 && ry > 0) EsenhoNativeBridge.nativeEraseEllipse(cx, cy, rx, ry)
                rasterBitmap()
            }
            ToolMode.SELECT_RECT -> {
                val rx = Math.min(strokeStartX, x).toInt()
                val ry = Math.min(strokeStartY, y).toInt()
                val rw = Math.abs(x - strokeStartX).toInt()
                val rh = Math.abs(y - strokeStartY).toInt()
                if (rw > 2 && rh > 2) {
                    selectRect(rx, ry, rw, rh)
                }
            }
            ToolMode.SELECT_ELLIPSE -> {
                val centerX = ((strokeStartX + x) / 2f).roundToInt()
                val centerY = ((strokeStartY + y) / 2f).roundToInt()
                val radiusX = (abs(x - strokeStartX) / 2f).roundToInt()
                val radiusY = (abs(y - strokeStartY) / 2f).roundToInt()
                if (radiusX > 0 && radiusY > 0) {
                    selectEllipse(centerX, centerY, radiusX, radiusY)
                }
            }
            ToolMode.SELECT_LASSO -> {
                lassoPoints.add(Pair(x.toInt(), y.toInt()))
                if (lassoPoints.size >= 3) {
                    selectLasso(lassoPoints)
                }
                lassoPoints.clear()
            }
            ToolMode.SELECT_BRUSH_MASK -> {
                lassoPoints.add(Pair(x.roundToInt(), y.roundToInt()))
                if (selectionBrushScratchLayer >= 0) {
                    emitCurveStroke(2, x, y, lastX, lastY, toNativeColor(Color.WHITE), 0, pInt, tiltX, tiltY)
                    finishSelectionBrushStroke()
                } else {
                    selectBrushMask(lassoPoints, max(1, (brushSize / 2f).roundToInt()))
                }
                lassoPoints.clear()
            }
            else -> {}
        }

        if (currentTool in setOf(ToolMode.RECTANGLE, ToolMode.ELLIPSE) &&
            (x == strokeStartX || y == strokeStartY)) strokeUsageHistory.cancel()
        commitStrokeHistory()

        val brushStroke = currentTool in setOf(ToolMode.BRUSH, ToolMode.ERASER, ToolMode.SMUDGE, ToolMode.BLEND)
        val strokeDirtyRect = if (brushStroke) EsenhoNativeBridge.nativeStrokeDirtyRect() else null
        if (brushStroke && activeStrokeUndoToken != 0L && strokeDirtyRect?.size == 4 &&
            strokeDirtyRect[2] >= strokeDirtyRect[0] && strokeDirtyRect[3] >= strokeDirtyRect[1]) {
            EsenhoNativeBridge.nativeCompactUndoToRect(
                activeStrokeUndoToken, strokeDirtyRect[0], strokeDirtyRect[1], strokeDirtyRect[2], strokeDirtyRect[3]
            )
        }

        // Keep the active cel and its timeline thumbnail in sync with edits as
        // soon as a stroke or raster shape is committed.
        if (brushStroke) captureCurrentFrame(activeLayerIndex, strokeDirtyRect) else captureCurrentFrame()
        endCurveStroke()
        activeStrokeUndoToken = 0L
    }

    // ── Selection Operations ──

    fun updateSelectionInfo() {
        val info = IntArray(6)
        val hasSel = EsenhoNativeBridge.nativeSelectGetInfo(info)
        if (hasSel && info[0] != 0 && info[3] > 0 && info[4] > 0) {
            selectionActive = true
            selectionBounds = android.graphics.Rect(info[1], info[2], info[1] + info[3], info[2] + info[4])
            selectionHasMask = (info.size >= 6 && info[5] != 0)
            selectionPath = if (selectionHasMask) buildSelectionOutline(info) else null
        } else {
            selectionActive = false
            selectionBounds = null
            selectionHasMask = false
            selectionPath = null
        }
    }

    private fun buildSelectionOutline(info: IntArray): android.graphics.Path? {
        val left = info[1]
        val top = info[2]
        val maskWidth = info[3]
        val maskHeight = info[4]
        if (maskWidth <= 0 || maskHeight <= 0 || maskWidth.toLong() * maskHeight > Int.MAX_VALUE) return null
        val mask = ByteArray(maskWidth * maskHeight)
        if (!EsenhoNativeBridge.nativeSelectGetMask(mask)) return null
        fun isSelected(x: Int, y: Int): Boolean =
            x in 0 until maskWidth && y in 0 until maskHeight && mask[y * maskWidth + x].toInt() != 0

        val stride = maskWidth + 1
        val edgeMask = ByteArray(stride * (maskHeight + 1))
        for (y in 0 until maskHeight) {
            for (x in 0 until maskWidth) {
                if (!isSelected(x, y)) continue
                if (!isSelected(x, y - 1)) {
                    val idx = y * stride + x
                    edgeMask[idx] = (edgeMask[idx].toInt() or 1).toByte() // Right
                }
                if (!isSelected(x + 1, y)) {
                    val idx = y * stride + (x + 1)
                    edgeMask[idx] = (edgeMask[idx].toInt() or 2).toByte() // Down
                }
                if (!isSelected(x, y + 1)) {
                    val idx = (y + 1) * stride + (x + 1)
                    edgeMask[idx] = (edgeMask[idx].toInt() or 4).toByte() // Left
                }
                if (!isSelected(x - 1, y)) {
                    val idx = (y + 1) * stride + x
                    edgeMask[idx] = (edgeMask[idx].toInt() or 8).toByte() // Up
                }
            }
        }

        val dx = intArrayOf(1, 0, -1, 0)
        val dy = intArrayOf(0, 1, 0, -1)
        val outline = android.graphics.Path().apply {
            fillType = android.graphics.Path.FillType.EVEN_ODD
        }

        for (sy in 0..maskHeight) {
            for (sx in 0..maskWidth) {
                while (true) {
                    val startBits = edgeMask[sy * stride + sx].toInt() and 0xF
                    if (startBits == 0) break
                    var dir = Integer.numberOfTrailingZeros(startBits)
                    var vx = sx
                    var vy = sy
                    var prevDir = dir
                    outline.moveTo((left + vx).toFloat(), (top + vy).toFloat())

                    while (true) {
                        val vIdx = vy * stride + vx
                        val bit = 1 shl dir
                        if ((edgeMask[vIdx].toInt() and bit) == 0) break
                        edgeMask[vIdx] = (edgeMask[vIdx].toInt() and bit.inv()).toByte()

                        vx += dx[dir]
                        vy += dy[dir]
                        if (vx == sx && vy == sy) {
                            outline.close()
                            break
                        }

                        val nextBits = edgeMask[vy * stride + vx].toInt() and 0xF
                        // Prefer right turn (+1), straight (+0), left turn (+3) to keep loops non-crossing.
                        val nextDir = when {
                            (nextBits and (1 shl ((dir + 1) and 3))) != 0 -> (dir + 1) and 3
                            (nextBits and (1 shl dir)) != 0 -> dir
                            (nextBits and (1 shl ((dir + 3) and 3))) != 0 -> (dir + 3) and 3
                            (nextBits and (1 shl ((dir + 2) and 3))) != 0 -> (dir + 2) and 3
                            else -> -1
                        }
                        if (nextDir < 0) {
                            outline.lineTo((left + vx).toFloat(), (top + vy).toFloat())
                            break
                        }
                        if (nextDir != prevDir) {
                            outline.lineTo((left + vx).toFloat(), (top + vy).toFloat())
                            prevDir = nextDir
                        }
                        dir = nextDir
                    }
                }
            }
        }
        return outline
    }

    /** Filled shape expressed in an affine document reference, with normal editor history. */
    fun drawAffineShape(x0: Float, y0: Float, x1: Float, y1: Float, matrix: Matrix, ellipse: Boolean, erase: Boolean) {
        if (x0 == x1 || y0 == y1) return
        check(transformState == null && !isStrokeActive)
        val values = FloatArray(9)
        matrix.getValues(values)
        pushUndoSnapshot()
        EsenhoNativeBridge.nativeDrawAffineShape(x0, y0, x1, y1,
            floatArrayOf(values[0], values[3], values[1], values[4], values[2], values[5]),
            ellipse, erase, toNativeColor(currentColor))
        if (!erase) {
            strokeUsageHistory.begin(null, currentColor)
            commitStrokeHistory()
        }
        captureCurrentFrame()
        rasterBitmap()
    }

    fun selectRect(x: Int, y: Int, w: Int, h: Int, op: SelectionOp = selectionOp) {
        selectionPath = null
        EsenhoNativeBridge.nativeSelectRect(x, y, w, h, op.id)
        updateSelectionInfo()
    }

    fun selectLasso(points: List<Pair<Int, Int>>, op: SelectionOp = selectionOp) {
        if (points.size < 3) return
        val arr = IntArray(points.size * 2)
        points.forEachIndexed { i, p ->
            arr[i * 2] = p.first
            arr[i * 2 + 1] = p.second
        }
        EsenhoNativeBridge.nativeSelectLasso(arr, points.size, op.id)
        val path = android.graphics.Path()
        path.moveTo(points[0].first.toFloat(), points[0].second.toFloat())
        for (i in 1 until points.size) {
            path.lineTo(points[i].first.toFloat(), points[i].second.toFloat())
        }
        path.close()
        selectionPath = path
        updateSelectionInfo()
    }

    fun selectBrushMask(points: List<Pair<Int, Int>>, radius: Int, op: SelectionOp = selectionOp) {
        if (points.isEmpty()) return
        val arr = IntArray(points.size * 2)
        points.forEachIndexed { i, point ->
            arr[i * 2] = point.first
            arr[i * 2 + 1] = point.second
        }
        EsenhoNativeBridge.nativeSelectBrushMask(arr, points.size, radius.coerceAtLeast(1), op.id)
        selectionPath = null
        updateSelectionInfo()
    }

    private fun finishSelectionBrushStroke() {
        val scratchId = selectionBrushScratchLayer
        val originalLayerId = selectionBrushRestoreLayer
        var brushBounds: android.graphics.Rect? = null
        var brushMask: ByteArray? = null

        if (scratchId >= 0 && width > 0 && height > 0) {
            val scratchBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            if (EsenhoNativeBridge.nativeLayerGetBitmap(scratchId, scratchBitmap)) {
                val rowPixels = IntArray(width)
                var minX = width
                var minY = height
                var maxX = -1
                var maxY = -1
                for (y in 0 until height) {
                    scratchBitmap.getPixels(rowPixels, 0, width, 0, y, width, 1)
                    for (x in 0 until width) {
                        if ((rowPixels[x] ushr 24) != 0) {
                            if (x < minX) minX = x
                            if (x > maxX) maxX = x
                            if (y < minY) minY = y
                            if (y > maxY) maxY = y
                        }
                    }
                }
                if (maxX >= minX && maxY >= minY) {
                    val maskWidth = maxX - minX + 1
                    val maskHeight = maxY - minY + 1
                    val mask = ByteArray(maskWidth * maskHeight)
                    for (y in 0 until maskHeight) {
                        scratchBitmap.getPixels(rowPixels, 0, width, 0, minY + y, width, 1)
                        for (x in 0 until maskWidth) {
                            if ((rowPixels[minX + x] ushr 24) != 0) mask[y * maskWidth + x] = 1
                        }
                    }
                    brushBounds = android.graphics.Rect(minX, minY, maxX + 1, maxY + 1)
                    brushMask = mask
                }
            }
            scratchBitmap.recycle()
            EsenhoNativeBridge.nativeLayerClear(scratchId)
        }

        if (originalLayerId >= 0) EsenhoNativeBridge.nativeLayerSelect(originalLayerId)
        restoreSelectionBrushOriginal()
        if (brushBounds != null && brushMask != null) {
            EsenhoNativeBridge.nativeSelectApplyMask(
                brushMask,
                brushBounds.left,
                brushBounds.top,
                brushBounds.width(),
                brushBounds.height(),
                selectionOp.id
            )
        }

        clearSelectionBrushState()
        updateSelectionInfo()
        rasterBitmap()
    }

    private fun restoreSelectionBrushOriginal() {
        selectionBrushOriginalInfo?.let { info ->
            val mask = selectionBrushOriginalMask
            if (info[5] != 0 && mask != null) {
                EsenhoNativeBridge.nativeSelectApplyMask(mask, info[1], info[2], info[3], info[4], SelectionOp.REPLACE.id)
            } else {
                EsenhoNativeBridge.nativeSelectRect(info[1], info[2], info[3], info[4], SelectionOp.REPLACE.id)
            }
        }
    }

    private fun clearSelectionBrushState() {
        selectionBrushScratchLayer = -1
        selectionBrushRestoreLayer = -1
        selectionBrushOriginalInfo = null
        selectionBrushOriginalMask = null
    }

    fun selectEllipse(centerX: Int, centerY: Int, radiusX: Int, radiusY: Int, op: SelectionOp = selectionOp) {
        if (radiusX <= 0 || radiusY <= 0) return
        selectionPath = android.graphics.Path().apply {
            addOval(android.graphics.RectF((centerX - radiusX).toFloat(), (centerY - radiusY).toFloat(), (centerX + radiusX).toFloat(), (centerY + radiusY).toFloat()), android.graphics.Path.Direction.CW)
        }
        EsenhoNativeBridge.nativeSelectEllipse(centerX, centerY, radiusX, radiusY, op.id)
        updateSelectionInfo()
    }

    // Match the web command: Select All replaces the current selection,
    // regardless of the boolean operation chosen for subsequent marquee tools.
    fun selectAll(op: SelectionOp = SelectionOp.REPLACE) {
        selectionPath = null
        EsenhoNativeBridge.nativeSelectAll(op.id)
        updateSelectionInfo()
    }

    fun clearSelection() {
        selectionPath = null
        selectionHasMask = false
        EsenhoNativeBridge.nativeSelectClear()
        updateSelectionInfo()
    }

    fun invertSelection() {
        selectionPath = null
        EsenhoNativeBridge.nativeSelectInvert()
        updateSelectionInfo()
    }

    fun featherSelection(radius: Int) {
        EsenhoNativeBridge.nativeSelectFeather(radius.coerceIn(1, 16))
        selectionPath = null
        updateSelectionInfo()
        rasterBitmap()
    }

    fun clearSelectedPixels() {
        pushUndoSnapshot()
        EsenhoNativeBridge.nativeClearSelectedPixels()
        captureCurrentFrame()
        rasterBitmap()
    }

    fun fillSelection(color: Int = currentColor): Boolean {
        val bounds = selectionBounds ?: return false
        val left = bounds.left.coerceIn(0, width)
        val top = bounds.top.coerceIn(0, height)
        val right = bounds.right.coerceIn(left, width)
        val bottom = bounds.bottom.coerceIn(top, height)
        val fillWidth = right - left
        val fillHeight = bottom - top
        if (fillWidth <= 0 || fillHeight <= 0) return false

        val fillPixels = IntArray(fillWidth * fillHeight)
        if (selectionHasMask) {
            val mask = ByteArray(fillPixels.size)
            if (!EsenhoNativeBridge.nativeSelectGetMask(mask)) return false
            for (i in fillPixels.indices) {
                if ((mask[i].toInt() and 0xFF) != 0) fillPixels[i] = color
            }
        } else {
            fillPixels.fill(color)
        }

        val fillBitmap = Bitmap.createBitmap(fillWidth, fillHeight, Bitmap.Config.ARGB_8888)
        try {
            fillBitmap.setPixels(fillPixels, 0, fillWidth, 0, 0, fillWidth, fillHeight)
            pushUndoSnapshot()
            EsenhoNativeBridge.nativeLayerDrawBitmap(activeLayerIndex, fillBitmap, left, top, fillWidth, fillHeight)
            captureCurrentFrame()
            rasterBitmap()
            return true
        } finally {
            fillBitmap.recycle()
        }
    }

    fun copySelectionToClipboard(): Boolean {
        val bounds = selectionBounds ?: return false
        val left = bounds.left.coerceIn(0, width)
        val top = bounds.top.coerceIn(0, height)
        val right = bounds.right.coerceIn(left, width)
        val bottom = bounds.bottom.coerceIn(top, height)
        val copyWidth = right - left
        val copyHeight = bottom - top
        if (copyWidth <= 0 || copyHeight <= 0) return false

        val layerBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        if (!EsenhoNativeBridge.nativeLayerGetBitmap(activeLayerIndex, layerBitmap)) {
            layerBitmap.recycle()
            return false
        }
        val cropped = Bitmap.createBitmap(layerBitmap, left, top, copyWidth, copyHeight)
        layerBitmap.recycle()
        val copied = cropped.copy(Bitmap.Config.ARGB_8888, true)
        if (cropped !== copied) cropped.recycle()
        if (selectionHasMask) {
            val mask = ByteArray(copyWidth * copyHeight)
            if (EsenhoNativeBridge.nativeSelectGetMask(mask)) {
                val pixels = IntArray(copyWidth * copyHeight)
                copied.getPixels(pixels, 0, copyWidth, 0, 0, copyWidth, copyHeight)
                for (y in 0 until copyHeight) for (x in 0 until copyWidth) {
                    if ((mask[y * copyWidth + x].toInt() and 0xFF) == 0) {
                        pixels[y * copyWidth + x] = 0
                    }
                }
                copied.setPixels(pixels, 0, copyWidth, 0, 0, copyWidth, copyHeight)
            }
        }
        selectionClipboard?.takeUnless { it.isRecycled }?.recycle()
        selectionClipboard = copied
        return true
    }

    fun cutSelectionToClipboard(): Boolean {
        if (!copySelectionToClipboard()) return false
        pushUndoSnapshot()
        EsenhoNativeBridge.nativeClearSelectedPixels()
        captureCurrentFrame()
        rasterBitmap()
        return true
    }

    fun pasteSelectionClipboard(): Boolean {
        val clipboard = selectionClipboard?.takeUnless { it.isRecycled } ?: return false
        pushUndoSnapshot()
        val bounds = selectionBounds
        val x = bounds?.left ?: ((width - clipboard.width) / 2)
        val y = bounds?.top ?: ((height - clipboard.height) / 2)
        EsenhoNativeBridge.nativeLayerDrawBitmap(activeLayerIndex, clipboard, x, y, clipboard.width, clipboard.height)
        EsenhoNativeBridge.nativeSelectRect(x, y, clipboard.width, clipboard.height, SelectionOp.REPLACE.id)
        selectionPath = null
        updateSelectionInfo()
        captureCurrentFrame()
        rasterBitmap()
        return true
    }

    // ── Flip & Transform Operations ──

    fun flipLayerH(layerIdx: Int = activeLayerIndex) {
        pushUndoSnapshot()
        EsenhoNativeBridge.nativeLayerFlipH(layerIdx)
        captureCurrentFrame(layerIdx)
        rasterBitmap()
    }

    fun flipLayerV(layerIdx: Int = activeLayerIndex) {
        pushUndoSnapshot()
        EsenhoNativeBridge.nativeLayerFlipV(layerIdx)
        captureCurrentFrame(layerIdx)
        rasterBitmap()
    }

    fun flipCanvasH() {
        pushUndoSnapshot()
        EsenhoNativeBridge.nativeCanvasFlipH()
        captureAllCurrentFrames()
        rasterBitmap()
    }

    fun flipCanvasV() {
        pushUndoSnapshot()
        EsenhoNativeBridge.nativeCanvasFlipV()
        captureAllCurrentFrames()
        rasterBitmap()
    }

    fun importImageToLayer(bitmap: Bitmap, addNewLayer: Boolean = true): Int {
        // addLayer() already snapshots the pre-import document. Avoid pushing
        // the same state twice when the image gets its own layer.
        if (!addNewLayer) pushUndoSnapshot()
        val targetLayer = if (addNewLayer) addLayer() else activeLayerIndex
        // Match the web import path: preserve aspect ratio, shrink only when
        // needed, and center the image on the canvas before starting transform.
        val scale = min(width.toFloat() / bitmap.width, height.toFloat() / bitmap.height).coerceAtMost(1f)
        val drawWidth = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val drawHeight = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        val drawX = (width - drawWidth) / 2
        val drawY = (height - drawHeight) / 2
        val drawBitmap = if (drawWidth != bitmap.width || drawHeight != bitmap.height) {
            Bitmap.createScaledBitmap(bitmap, drawWidth, drawHeight, true)
        } else bitmap
        try {
            EsenhoNativeBridge.nativeLayerDrawBitmap(targetLayer, drawBitmap, drawX, drawY, drawWidth, drawHeight)
        } finally {
            if (drawBitmap !== bitmap && !drawBitmap.isRecycled) drawBitmap.recycle()
        }
        syncLayers()
        captureCurrentFrame(targetLayer)
        rasterBitmap()
        return targetLayer
    }

    private fun releaseResizeHistory(token: Long) {
        layerResizeHistory.remove(token)?.let { history ->
            if (!history.before.isRecycled) history.before.recycle()
            if (!history.after.isRecycled) history.after.recycle()
            recycleUnreferencedAnimationCels(listOf(history.cel))
        }
        redoLayerResizeTokens.remove(token)
    }

    private fun releaseLayerOrderHistory(token: Long) {
        layerOrderHistory.remove(token)
        redoLayerOrderTokens.remove(token)
    }

    private fun releaseRasterLayerHistory(token: Long) {
        rasterLayerHistory.remove(token)
        redoRasterLayerTokens.remove(token)
        if (pendingLayerOpacityEdit?.second == token) pendingLayerOpacityEdit = null
    }

    private fun releaseCelTimelineHistory(token: Long) {
        celTimelineHistory.remove(token)?.let { recycleUnreferencedAnimationCels(listOf(it.cel)) }
        redoCelTimelineTokens.remove(token)
        if (pendingCelDurationEdit?.second == token) pendingCelDurationEdit = null
    }

    private fun releaseAnimationStructureHistory(token: Long) {
        val removed = animationStructureHistory.remove(token) ?: return
        redoAnimationStructureTokens.remove(token)
        recycleUnreferencedAnimationCels(removed.before + removed.after)
    }

    private fun releaseLayerMergeHistory(token: Long) {
        val removed = layerMergeHistory.remove(token) ?: return
        redoLayerMergeTokens.remove(token)
        recycleUnreferencedAnimationCels(
            removed.sourceTrack.frames + removed.destinationTrackBefore.frames + removed.destinationTrackAfter.frames
        )
    }

    private fun releaseLayerDeleteHistory(token: Long) {
        val removed = layerDeleteHistory.remove(token) ?: return
        redoLayerDeleteTokens.remove(token)
        recycleUnreferencedAnimationCels(removed.track.frames)
    }

    private fun releaseLayerAddHistory(token: Long) {
        val removed = layerAddHistory.remove(token) ?: return
        redoLayerAddTokens.remove(token)
        recycleUnreferencedAnimationCels(removed.track.frames)
    }

    private fun recycleUnreferencedAnimationCels(candidates: List<AnimationCel>) {
        val retained = animationTracks.values.flatMap { it.frames }.toMutableList()
        animationStructureHistory.values.forEach { retained.addAll(it.before); retained.addAll(it.after) }
        celTimelineHistory.values.forEach { retained.add(it.cel) }
        layerResizeHistory.values.forEach { retained.add(it.cel) }
        layerMergeHistory.values.forEach {
            retained.addAll(it.sourceTrack.frames)
            retained.addAll(it.destinationTrackBefore.frames)
            retained.addAll(it.destinationTrackAfter.frames)
        }
        layerDeleteHistory.values.forEach { retained.addAll(it.track.frames) }
        layerAddHistory.values.forEach { retained.addAll(it.track.frames) }
        candidates.forEach { cel ->
            if (retained.none { it === cel } && !cel.bitmap.isRecycled) cel.bitmap.recycle()
        }
    }

    internal fun pushUndoSnapshot(): Long {
        if (transformState != null) cancelTransform()
        pendingLayerOpacityEdit?.second?.let { finishRasterLayerEdit(it) }
        redoLayerResizeTokens.toList().forEach(::releaseResizeHistory)
        redoLayerOrderTokens.toList().forEach(::releaseLayerOrderHistory)
        redoRasterLayerTokens.toList().forEach(::releaseRasterLayerHistory)
        redoCelTimelineTokens.toList().forEach(::releaseCelTimelineHistory)
        redoAnimationStructureTokens.toList().forEach(::releaseAnimationStructureHistory)
        redoLayerMergeTokens.toList().forEach(::releaseLayerMergeHistory)
        redoLayerDeleteTokens.toList().forEach(::releaseLayerDeleteHistory)
        redoLayerAddTokens.toList().forEach(::releaseLayerAddHistory)
        redoVectorTrajectoryTokens.forEach { vectorTrajectoryHistory.remove(it) }
        redoVectorTrajectoryTokens.clear()
        redoGroupEditTokens.forEach { groupEdits.remove(it) }
        redoGroupEditTokens.clear()
        undoSnapshotSerial++
        vectorTrajectoryHistory.entries.removeAll { undoSnapshotSerial - it.value.serial >= maxUndoSteps }
        groupEdits.entries.removeAll { undoSnapshotSerial - it.value.serial >= maxUndoSteps }
        layerResizeHistory.filterValues { undoSnapshotSerial - it.snapshotSerial >= maxUndoSteps }
            .keys.toList().forEach(::releaseResizeHistory)
        layerOrderHistory.filterValues { undoSnapshotSerial - it.snapshotSerial >= maxUndoSteps }
            .keys.toList().forEach(::releaseLayerOrderHistory)
        rasterLayerHistory.filterValues { undoSnapshotSerial - it.snapshotSerial >= maxUndoSteps }
            .keys.toList().forEach(::releaseRasterLayerHistory)
        celTimelineHistory.filterValues { undoSnapshotSerial - it.snapshotSerial >= maxUndoSteps }
            .keys.toList().forEach(::releaseCelTimelineHistory)
        animationStructureHistory.filterValues { undoSnapshotSerial - it.snapshotSerial >= maxUndoSteps }
            .keys.toList().forEach(::releaseAnimationStructureHistory)
        layerMergeHistory.filterValues { undoSnapshotSerial - it.snapshotSerial >= maxUndoSteps }
            .keys.toList().forEach(::releaseLayerMergeHistory)
        layerDeleteHistory.filterValues { undoSnapshotSerial - it.snapshotSerial >= maxUndoSteps }
            .keys.toList().forEach(::releaseLayerDeleteHistory)
        layerAddHistory.filterValues { undoSnapshotSerial - it.snapshotSerial >= maxUndoSteps }
            .keys.toList().forEach(::releaseLayerAddHistory)
        return EsenhoNativeBridge.nativePushUndo()
    }

    private fun restoreLayerResizeHistory(token: Long, redo: Boolean): Boolean {
        val history = layerResizeHistory[token] ?: return false
        val source = if (redo) history.after else history.before
        if (source.isRecycled) return false
        val replacement = source.copy(Bitmap.Config.ARGB_8888, true) ?: return false
        if (!history.cel.bitmap.isRecycled) history.cel.bitmap.recycle()
        history.cel.bitmap = replacement
        if (redo) redoLayerResizeTokens.remove(token) else redoLayerResizeTokens.add(token)
        applyAnimationTick(currentAnimationTick, captureActive = false)
        return true
    }

    private fun restoreLayerOrderHistory(token: Long, redo: Boolean): Boolean {
        val history = layerOrderHistory[token] ?: return false
        val target = if (redo) history.after else history.before
        if (target.size != layers.size || target.toSet() != layers.map { it.id }.toSet()) return false
        target.forEachIndexed { targetPosition, layerId ->
            var currentPosition = (0 until EsenhoNativeBridge.nativeLayerGetCount())
                .firstOrNull { EsenhoNativeBridge.nativeLayerGetOrder(it) == layerId } ?: return@forEachIndexed
            while (currentPosition > targetPosition) {
                if (EsenhoNativeBridge.nativeLayerMoveDown(layerId) != 1) break
                currentPosition--
            }
            while (currentPosition < targetPosition) {
                if (EsenhoNativeBridge.nativeLayerMoveUp(layerId) != 1) break
                currentPosition++
            }
        }
        syncLayers()
        if (redo) redoLayerOrderTokens.remove(token) else redoLayerOrderTokens.add(token)
        val positions = layers.mapIndexed { index, layer -> layer.id to index }.toMap()
        rasterLayerGroups.values.forEach { group -> group.layerIds.sortBy { positions[it] ?: Int.MAX_VALUE } }
        rasterBitmap()
        return true
    }

    private fun restoreRasterLayerHistory(token: Long, redo: Boolean): Boolean {
        val history = rasterLayerHistory[token] ?: return false
        val idx = history.layerId
        if (layers.none { it.id == idx }) return false
        val state = if (redo) history.after else history.before
        layerNames[idx] = state.name
        layerBaseOpacities[idx] = state.opacity
        layerBaseVisibility[idx] = state.visible
        EsenhoNativeBridge.nativeLayerSetBlendMode(idx, state.blendMode)
        EsenhoNativeBridge.nativeLayerSetAlphaLock(idx, if (state.alphaLock) 1 else 0)
        EsenhoNativeBridge.nativeLayerSetClipping(idx, if (state.clipping) 1 else 0)
        val cel = animationTracks[idx]?.frames?.getOrNull(animationTracks[idx]?.activeCelIndex ?: -1)
        EsenhoNativeBridge.nativeLayerSetOpacity(idx, state.opacity * (cel?.opacity ?: 255) / 255)
        EsenhoNativeBridge.nativeLayerSetVisible(
            idx,
            if (state.visible && isRasterLayerGroupVisible(idx) && (cel?.visible ?: (idx !in animationTracks))) 1 else 0
        )
        syncLayers()
        if (redo) redoRasterLayerTokens.remove(token) else redoRasterLayerTokens.add(token)
        rasterBitmap()
        return true
    }

    private fun restoreCelTimelineHistory(token: Long, redo: Boolean): Boolean {
        val history = celTimelineHistory[token] ?: return false
        val state = if (redo) history.after else history.before
        history.cel.duration = state.duration
        history.cel.visible = state.visible
        history.cel.opacity = state.opacity
        currentAnimationTick = (if (redo) history.afterTick else history.beforeTick)
            .coerceIn(0, (totalAnimationTicks() - 1).coerceAtLeast(0))
        applyAnimationTick(currentAnimationTick, captureActive = false)
        if (redo) redoCelTimelineTokens.remove(token) else redoCelTimelineTokens.add(token)
        return true
    }

    private fun restoreAnimationStructureHistory(token: Long, redo: Boolean): Boolean {
        val history = animationStructureHistory[token] ?: return false
        if (animationTracks[history.track.layerId] !== history.track) return false
        val target = if (redo) history.after else history.before
        history.track.frames.clear()
        history.track.frames.addAll(target)
        currentAnimationTick = (if (redo) history.afterTick else history.beforeTick)
            .coerceIn(0, (totalAnimationTicks() - 1).coerceAtLeast(0))
        applyAnimationTick(currentAnimationTick, captureActive = false)
        if (redo) redoAnimationStructureTokens.remove(token) else redoAnimationStructureTokens.add(token)
        return true
    }

    private fun restoreLayerMergeUndoSlot(history: LayerMergeHistory): Boolean {
        if (layers.any { it.id == history.sourceLayerId }) return true
        val restored = EsenhoNativeBridge.nativeLayerRestoreSlot(
            history.sourceLayerId,
            history.sourceWidth,
            history.sourceHeight,
            1,
            history.sourceOrderPosition
        )
        if (restored != history.sourceLayerId) return false

        layerNames[history.sourceLayerId] = history.sourceLayerState.name
        layerBaseOpacities[history.sourceLayerId] = history.sourceLayerState.opacity
        layerBaseVisibility[history.sourceLayerId] = history.sourceLayerState.visible
        EsenhoNativeBridge.nativeLayerSetOpacity(history.sourceLayerId, history.sourceLayerState.opacity)
        EsenhoNativeBridge.nativeLayerSetVisible(
            history.sourceLayerId,
            if (history.sourceLayerState.visible) 1 else 0
        )
        EsenhoNativeBridge.nativeLayerSetBlendMode(history.sourceLayerId, history.sourceLayerState.blendMode)
        EsenhoNativeBridge.nativeLayerSetAlphaLock(
            history.sourceLayerId,
            if (history.sourceLayerState.alphaLock) 1 else 0
        )
        EsenhoNativeBridge.nativeLayerSetClipping(
            history.sourceLayerId,
            if (history.sourceLayerState.clipping) 1 else 0
        )
        animationTracks[history.sourceLayerId] = history.sourceTrack
        animationTracks[history.destinationLayerId] = history.destinationTrackBefore
        restoreGroupLayerMemberships(history.groupLayerIdsBefore)
        syncLayers()
        return true
    }

    private fun restoreLayerDeleteUndoSlot(history: LayerDeleteHistory): Boolean {
        if (layers.any { it.id == history.layerId }) return true
        val restored = EsenhoNativeBridge.nativeLayerRestoreSlot(
            history.layerId,
            history.width,
            history.height,
            1,
            history.orderPosition
        )
        if (restored != history.layerId) return false
        val state = history.layerState
        layerNames[history.layerId] = state.name
        layerBaseOpacities[history.layerId] = state.opacity
        layerBaseVisibility[history.layerId] = state.visible
        EsenhoNativeBridge.nativeLayerSetOpacity(history.layerId, state.opacity)
        EsenhoNativeBridge.nativeLayerSetVisible(history.layerId, if (state.visible) 1 else 0)
        EsenhoNativeBridge.nativeLayerSetBlendMode(history.layerId, state.blendMode)
        EsenhoNativeBridge.nativeLayerSetAlphaLock(history.layerId, if (state.alphaLock) 1 else 0)
        EsenhoNativeBridge.nativeLayerSetClipping(history.layerId, if (state.clipping) 1 else 0)
        animationTracks[history.layerId] = history.track
        restoreGroupLayerMemberships(history.groupLayerIdsBefore)
        syncLayers()
        return true
    }

    private fun restoreLayerAddRedoSlot(history: LayerAddHistory): Boolean {
        if (layers.any { it.id == history.layerId }) return true
        val restored = EsenhoNativeBridge.nativeLayerRestoreSlot(
            history.layerId,
            history.width,
            history.height,
            1,
            history.orderPosition
        )
        if (restored != history.layerId) return false
        val state = history.layerState
        layerNames[history.layerId] = state.name
        layerBaseOpacities[history.layerId] = state.opacity
        layerBaseVisibility[history.layerId] = state.visible
        EsenhoNativeBridge.nativeLayerSetOpacity(history.layerId, state.opacity)
        EsenhoNativeBridge.nativeLayerSetVisible(history.layerId, if (state.visible) 1 else 0)
        EsenhoNativeBridge.nativeLayerSetBlendMode(history.layerId, state.blendMode)
        EsenhoNativeBridge.nativeLayerSetAlphaLock(history.layerId, if (state.alphaLock) 1 else 0)
        EsenhoNativeBridge.nativeLayerSetClipping(history.layerId, if (state.clipping) 1 else 0)
        animationTracks[history.layerId] = history.track
        restoreGroupLayerMemberships(history.groupLayerIdsAfter)
        syncLayers()
        return true
    }

    private fun restoreGroupLayerMemberships(memberships: Map<String, List<Int>>) {
        rasterLayerGroups.forEach { (id, group) ->
            group.layerIds.clear()
            group.layerIds.addAll(memberships[id].orEmpty())
        }
    }

    private fun restoreLayerMergeHistory(token: Long, redo: Boolean): Boolean {
        val history = layerMergeHistory[token] ?: return false
        if (redo) {
            if (layers.none { it.id == history.sourceLayerId }) return false
            EsenhoNativeBridge.nativeLayerSelect(history.destinationLayerId)
            EsenhoNativeBridge.nativeLayerDelete(history.sourceLayerId)
            animationTracks.remove(history.sourceLayerId)
            animationTracks[history.destinationLayerId] = history.destinationTrackAfter
            restoreGroupLayerMemberships(history.groupLayerIdsAfter)
            activeLayerIndex = history.destinationLayerId
            syncLayers()
            currentAnimationTick = history.tickAfter.coerceIn(0, (totalAnimationTicks() - 1).coerceAtLeast(0))
            applyAnimationTick(currentAnimationTick, captureActive = false)
            redoLayerMergeTokens.remove(token)
        } else {
            if (!restoreLayerMergeUndoSlot(history)) return false
            val desiredActive = history.activeLayerBefore
                .takeIf { layerId -> layers.any { it.id == layerId } }
                ?: history.sourceLayerId
            EsenhoNativeBridge.nativeLayerSelect(desiredActive)
            activeLayerIndex = desiredActive
            syncLayers()
            currentAnimationTick = history.tickBefore.coerceIn(0, (totalAnimationTicks() - 1).coerceAtLeast(0))
            applyAnimationTick(currentAnimationTick, captureActive = false)
            redoLayerMergeTokens.add(token)
        }
        return true
    }

    private fun restoreLayerDeleteHistory(token: Long, redo: Boolean): Boolean {
        val history = layerDeleteHistory[token] ?: return false
        if (redo) {
            if (layers.none { it.id == history.layerId }) return false
            EsenhoNativeBridge.nativeLayerDelete(history.layerId)
            animationTracks.remove(history.layerId)
            restoreGroupLayerMemberships(history.groupLayerIdsAfter)
            val desiredActive = history.activeLayerAfter
                .takeIf { layerId -> layers.any { it.id == layerId } && layerId != history.layerId }
                ?: EsenhoNativeBridge.nativeLayerGetActive()
            EsenhoNativeBridge.nativeLayerSelect(desiredActive)
            activeLayerIndex = desiredActive
            syncLayers()
            currentAnimationTick = history.tickAfter.coerceIn(0, (totalAnimationTicks() - 1).coerceAtLeast(0))
            applyAnimationTick(currentAnimationTick, captureActive = false)
            redoLayerDeleteTokens.remove(token)
        } else {
            if (!restoreLayerDeleteUndoSlot(history)) return false
            val desiredActive = history.activeLayerBefore
                .takeIf { layerId -> layers.any { it.id == layerId } }
                ?: history.layerId
            EsenhoNativeBridge.nativeLayerSelect(desiredActive)
            activeLayerIndex = desiredActive
            syncLayers()
            currentAnimationTick = history.tickBefore.coerceIn(0, (totalAnimationTicks() - 1).coerceAtLeast(0))
            applyAnimationTick(currentAnimationTick, captureActive = false)
            redoLayerDeleteTokens.add(token)
        }
        return true
    }

    private fun restoreLayerAddHistory(token: Long, redo: Boolean): Boolean {
        val history = layerAddHistory[token] ?: return false
        if (redo) {
            if (!restoreLayerAddRedoSlot(history)) return false
            val desiredActive = history.activeLayerAfter
                .takeIf { layerId -> layers.any { it.id == layerId } }
                ?: history.layerId
            EsenhoNativeBridge.nativeLayerSelect(desiredActive)
            activeLayerIndex = desiredActive
            syncLayers()
            currentAnimationTick = history.tickAfter.coerceIn(0, (totalAnimationTicks() - 1).coerceAtLeast(0))
            applyAnimationTick(currentAnimationTick, captureActive = false)
            redoLayerAddTokens.remove(token)
        } else {
            if (layers.none { it.id == history.layerId }) return false
            EsenhoNativeBridge.nativeLayerDelete(history.layerId)
            animationTracks.remove(history.layerId)
            restoreGroupLayerMemberships(history.groupLayerIdsBefore)
            syncLayers()
            val desiredActive = history.activeLayerBefore
                .takeIf { layerId -> layers.any { it.id == layerId } }
                ?: EsenhoNativeBridge.nativeLayerGetActive()
            EsenhoNativeBridge.nativeLayerSelect(desiredActive)
            activeLayerIndex = desiredActive
            syncLayers()
            currentAnimationTick = history.tickBefore.coerceIn(0, (totalAnimationTicks() - 1).coerceAtLeast(0))
            applyAnimationTick(currentAnimationTick, captureActive = false)
            redoLayerAddTokens.add(token)
        }
        return true
    }

    fun cancelActiveStroke() {
        if (selectedWasmBrush != null) wasmBrushRuntime.cancel()
        if (selectedJsBrush != null) EsenhoNativeBridge.nativeJsBrushCancel()
        endCurveStroke()
        strokeUsageHistory.cancel()
        val hadActiveStroke = isStrokeActive
        isStrokeActive = false
        // Cancellation pops the latest native undo snapshot. Marquee and
        // selection-brush gestures have no snapshot, so they must not consume
        // an unrelated preceding edit.
        if (hadActiveStroke && activeStrokeUndoToken != 0L) EsenhoNativeBridge.nativeCancelStroke()
        activeStrokeUndoToken = 0L
        if (selectionBrushScratchLayer >= 0) {
            EsenhoNativeBridge.nativeLayerClear(selectionBrushScratchLayer)
            if (selectionBrushRestoreLayer >= 0) EsenhoNativeBridge.nativeLayerSelect(selectionBrushRestoreLayer)
            restoreSelectionBrushOriginal()
            clearSelectionBrushState()
            lassoPoints.clear()
            updateSelectionInfo()
        }
        rasterBitmap()
    }

    fun undo(): Boolean {
        selectedStrokeIndex = null; strokeMoveMode = false
        if (vectorTrajectoryController.cancelPendingEdit()) return true
        transformState?.let { state ->
            val changed = state.undo()
            if (changed) rasterBitmap()
            return changed
        }
        val pendingToken = EsenhoNativeBridge.nativePeekUndoToken()
        val pendingMerge = layerMergeHistory[pendingToken]
        if (pendingMerge != null && pendingToken !in redoLayerMergeTokens &&
            !restoreLayerMergeUndoSlot(pendingMerge)) return false
        val pendingDelete = layerDeleteHistory[pendingToken]
        if (pendingDelete != null && pendingToken !in redoLayerDeleteTokens &&
            !restoreLayerDeleteUndoSlot(pendingDelete)) return false
        val token = EsenhoNativeBridge.nativeUndo()
        if (token != 0L) {
            if (!restoreVectorTrajectoryHistory(token, redo = false) &&
                !restoreGroupEdit(token, redo = false) && !restoreLayerMergeHistory(token, redo = false) &&
                !restoreLayerDeleteHistory(token, redo = false) &&
                !restoreLayerAddHistory(token, redo = false) &&
                !restoreLayerResizeHistory(token, redo = false) &&
                !restoreLayerOrderHistory(token, redo = false) &&
                !restoreRasterLayerHistory(token, redo = false) &&
                !restoreCelTimelineHistory(token, redo = false) &&
                !restoreAnimationStructureHistory(token, redo = false)) captureCurrentFrame()
            restoreTrajectoryProjection()
            rasterBitmap()
        }
        return token != 0L
    }

    fun redo(): Boolean {
        selectedStrokeIndex = null; strokeMoveMode = false
        if (vectorTrajectoryController.cancelPendingEdit()) return true
        transformState?.let { state ->
            val changed = state.redo()
            if (changed) rasterBitmap()
            return changed
        }
        val pendingToken = EsenhoNativeBridge.nativePeekRedoToken()
        val pendingMerge = layerMergeHistory[pendingToken]
        if (pendingMerge != null && pendingToken in redoLayerMergeTokens) {
            if (layers.none { it.id == pendingMerge.sourceLayerId }) return false
            EsenhoNativeBridge.nativeLayerSelect(pendingMerge.sourceLayerId)
        }
        val pendingDelete = layerDeleteHistory[pendingToken]
        if (pendingDelete != null && pendingToken in redoLayerDeleteTokens) {
            if (layers.none { it.id == pendingDelete.layerId }) return false
            EsenhoNativeBridge.nativeLayerSelect(pendingDelete.layerId)
        }
        val pendingAdd = layerAddHistory[pendingToken]
        if (pendingAdd != null && pendingToken in redoLayerAddTokens &&
            !restoreLayerAddRedoSlot(pendingAdd)) return false
        val token = EsenhoNativeBridge.nativeRedo()
        if (token != 0L) {
            if (!restoreVectorTrajectoryHistory(token, redo = true) &&
                !restoreGroupEdit(token, redo = true) && !restoreLayerMergeHistory(token, redo = true) &&
                !restoreLayerDeleteHistory(token, redo = true) &&
                !restoreLayerAddHistory(token, redo = true) &&
                !restoreLayerResizeHistory(token, redo = true) &&
                !restoreLayerOrderHistory(token, redo = true) &&
                !restoreRasterLayerHistory(token, redo = true) &&
                !restoreCelTimelineHistory(token, redo = true) &&
                !restoreAnimationStructureHistory(token, redo = true)) captureCurrentFrame()
            restoreTrajectoryProjection()
            rasterBitmap()
        }
        return token != 0L
    }

    fun clearCanvas() {
        if (transformState != null) cancelTransform()
        pushUndoSnapshot()
        EsenhoNativeBridge.nativeLayerClear(activeLayerIndex)
        if (activeLayerIndex <= 3) {
            EsenhoNativeBridge.nativeDrawRect(0, 0, width, height, toNativeColor(Color.WHITE))
        }
        captureCurrentFrame()
        rasterBitmap()
    }

    fun render(targetBitmap: Bitmap): Boolean {
        return EsenhoNativeBridge.nativeRenderToBitmap(targetBitmap)
    }

    private var viewportBitmap: Bitmap? = null
    private var viewportVersion = 0L
    private var viewportDivisor = 0

    private fun discardViewportBitmap() {
        viewportBitmap?.takeUnless { it.isRecycled }?.recycle()
        viewportBitmap = null
    }

    fun getRenderBitmap(viewScale: Float = 1f): Bitmap? = rasterBitmap(viewScale)

    internal fun rasterBitmap(viewScale: Float = 1f, cameraMoving: Boolean = false): Bitmap? {
        // Both sizes can remain current across zoom changes. A new bitmap
        // starts at version zero and only a successful copy advances it.
        val version = EsenhoNativeBridge.nativeDisplayVersion()
        val cachedDivisor = if (cameraMoving && viewportVersion == version &&
            viewportBitmap?.isRecycled == false) viewportDivisor else 0
        val divisor = displayDivisor(viewScale, maxOf(width, height), cachedDivisor)
        if (divisor > 1) {
            val targetWidth = maxOf(1, (width + divisor - 1) / divisor)
            val targetHeight = maxOf(1, (height + divisor - 1) / divisor)
            var preview = viewportBitmap
            if (preview == null || preview.isRecycled || preview.width != targetWidth || preview.height != targetHeight) {
                preview?.takeUnless { it.isRecycled }?.recycle()
                preview = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                viewportBitmap = preview
                viewportVersion = 0L
            }
            if (viewportDivisor != divisor) {
                viewportDivisor = divisor
                viewportVersion = 0L
            }
            if (viewportVersion == version) return preview
            if (EsenhoNativeBridge.nativeRenderDisplayBitmap(preview, viewportVersion)) {
                viewportVersion = version
                return preview
            }
        }
        var bmp = renderBitmap ?: return null
        if (bmp.isRecycled) {
            bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            renderBitmap = bmp
        }
        if (renderVersion != version) {
            if (!EsenhoNativeBridge.nativeRenderDisplayBitmap(bmp, renderVersion)) return null
            renderVersion = version
        }
        return bmp
    }

    // ── Floating Transform Tool (M4 / R1) ──

    var transformState: TransformState? = null
    var transformInterpolation: TransformState.Interpolation = TransformState.Interpolation.NEAREST
    var transformLockAspect: Boolean = rasterUiPreferences.getBoolean("transform_lock_aspect", true)
        set(value) {
            field = value
            rasterUiPreferences.edit().putBoolean("transform_lock_aspect", value).apply()
        }
    var transformModePreference: TransformState.Mode = TransformState.Mode.values().firstOrNull {
        it.name == rasterUiPreferences.getString("transform_mode", TransformState.Mode.SCALE.name)
    } ?: TransformState.Mode.SCALE
        set(value) {
            field = value
            rasterUiPreferences.edit().putString("transform_mode", value.name).apply()
        }

    fun beginTransform(selectionOnly: Boolean = false): Boolean {
        if (width <= 0 || height <= 0 || transformState != null) return false

        val fullLayerBackup = try {
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        } catch (_: OutOfMemoryError) {
            return false
        }
        if (!EsenhoNativeBridge.nativeLayerGetBitmap(activeLayerIndex, fullLayerBackup)) {
            fullLayerBackup.recycle()
            return false
        }

        val isSel = selectionOnly || selectionActive
        if (isSel && selectionActive) {
            val info = IntArray(6)
            if (EsenhoNativeBridge.nativeSelectGetInfo(info) && info[0] == 1) {
                val sx = info[1].coerceIn(0, width - 1)
                val sy = info[2].coerceIn(0, height - 1)
                val sw = info[3].coerceIn(1, width - sx)
                val sh = info[4].coerceIn(1, height - sy)
                val hasMask = info[5] == 1
                var originalMask: ByteArray? = null

                val sourceBmp = try {
                    val cropped = Bitmap.createBitmap(fullLayerBackup, sx, sy, sw, sh)
                    try {
                        cropped.copy(Bitmap.Config.ARGB_8888, true)
                            ?: throw OutOfMemoryError("Could not copy selection transform source")
                    } finally {
                        // createBitmap may return the input itself when the
                        // selection covers the complete layer.
                        if (cropped !== fullLayerBackup) cropped.recycle()
                    }
                } catch (_: OutOfMemoryError) {
                    fullLayerBackup.recycle()
                    return false
                }

                if (hasMask) {
                    try {
                        val maskBytes = ByteArray(sw * sh)
                        if (!EsenhoNativeBridge.nativeSelectGetMask(maskBytes)) {
                            // Do not degrade a masked selection to its bounding
                            // rectangle: that would transform unselected pixels.
                            sourceBmp.recycle()
                            fullLayerBackup.recycle()
                            return false
                        }
                        originalMask = maskBytes
                        val pixels = IntArray(sw * sh)
                        sourceBmp.getPixels(pixels, 0, sw, 0, 0, sw, sh)
                        for (index in pixels.indices) {
                            val maskValue = maskBytes[index].toInt() and 0xFF
                            // The native mask is binary (0/1); accept 0..255 too.
                            val maskAlpha = if (maskValue <= 1) maskValue * 255 else maskValue
                            val pixel = pixels[index]
                            val alpha = ((pixel ushr 24) * maskAlpha) / 255
                            pixels[index] = (alpha shl 24) or (pixel and 0x00FFFFFF)
                        }
                        sourceBmp.setPixels(pixels, 0, sw, 0, 0, sw, sh)
                    } catch (_: OutOfMemoryError) {
                        sourceBmp.recycle()
                        fullLayerBackup.recycle()
                        return false
                    }
                }

                val undoToken = pushUndoSnapshot()
                if (undoToken == 0L) {
                    sourceBmp.recycle()
                    fullLayerBackup.recycle()
                    return false
                }
                if (EsenhoNativeBridge.nativeLayerResize(activeLayerIndex, width, height, 0) != 0) {
                    if (EsenhoNativeBridge.nativePeekUndoToken() == undoToken) EsenhoNativeBridge.nativeCancelStroke()
                    sourceBmp.recycle()
                    fullLayerBackup.recycle()
                    return false
                }
                transformUndoToken = undoToken
                transformSelectionBackup = TransformSelectionBackup(
                    android.graphics.Rect(sx, sy, sx + sw, sy + sh), originalMask
                )
                EsenhoNativeBridge.nativeClearSelectedPixels()

                transformState?.release()
                transformState = TransformState(
                    sourceBitmap = sourceBmp,
                    initialBounds = RectF(sx.toFloat(), sy.toFloat(), (sx + sw).toFloat(), (sy + sh).toFloat()),
                    isSelectionOnly = true,
                    originalLayerBackup = fullLayerBackup
                ).also {
                    it.mode = transformModePreference
                    it.interpolation = transformInterpolation
                    it.lockAspect = transformLockAspect
                }
                clearSelection()
                currentTool = ToolMode.TRANSFORM
                rasterBitmap()
                return true
            }
        }

        // Whole active layer transform. Prepare the source before mutating the
        // layer so allocation failure can leave the document untouched.
        var minX = width
        var minY = height
        var maxX = 0
        var maxY = 0
        val rowPixels = try {
            IntArray(width)
        } catch (_: OutOfMemoryError) {
            fullLayerBackup.recycle()
            return false
        }
        for (y in 0 until height) {
            fullLayerBackup.getPixels(rowPixels, 0, width, 0, y, width, 1)
            for (x in 0 until width) {
                if ((rowPixels[x] ushr 24) > 0) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }

        val initialBounds: RectF
        val sourceBmp: Bitmap
        if (minX <= maxX && minY <= maxY) {
            val bw = (maxX - minX + 1).coerceAtLeast(1)
            val bh = (maxY - minY + 1).coerceAtLeast(1)
            initialBounds = RectF(minX.toFloat(), minY.toFloat(), (maxX + 1).toFloat(), (maxY + 1).toFloat())
            sourceBmp = try {
                val cropped = Bitmap.createBitmap(fullLayerBackup, minX, minY, bw, bh)
                try {
                    cropped.copy(Bitmap.Config.ARGB_8888, true) ?: throw OutOfMemoryError("Could not copy transform source")
                } finally {
                    cropped.recycle()
                }
            } catch (_: OutOfMemoryError) {
                fullLayerBackup.recycle()
                return false
            }
        } else {
            initialBounds = RectF(0f, 0f, width.toFloat(), height.toFloat())
            sourceBmp = try {
                fullLayerBackup.copy(Bitmap.Config.ARGB_8888, true)
                    ?: throw OutOfMemoryError("Could not copy transform source")
            } catch (_: OutOfMemoryError) {
                fullLayerBackup.recycle()
                return false
            }
        }

        val undoToken = pushUndoSnapshot()
        if (undoToken == 0L) {
            sourceBmp.recycle()
            fullLayerBackup.recycle()
            return false
        }
        if (EsenhoNativeBridge.nativeLayerResize(activeLayerIndex, width, height, 0) != 0) {
            if (EsenhoNativeBridge.nativePeekUndoToken() == undoToken) EsenhoNativeBridge.nativeCancelStroke()
            sourceBmp.recycle()
            fullLayerBackup.recycle()
            return false
        }
        transformUndoToken = undoToken
        EsenhoNativeBridge.nativeLayerClear(activeLayerIndex)
        transformState?.release()
        transformState = TransformState(
            sourceBitmap = sourceBmp,
            initialBounds = initialBounds,
            isSelectionOnly = false,
            originalLayerBackup = fullLayerBackup
        ).also {
            it.mode = transformModePreference
            it.interpolation = transformInterpolation
            it.lockAspect = transformLockAspect
        }
        transformSelectionBackup = null
        clearSelection()
        currentTool = ToolMode.TRANSFORM
        rasterBitmap()
        return true
    }

    fun commitTransform() {
        val state = transformState ?: run {
            currentTool = ToolMode.BRUSH
            return
        }

        val resultBmp = try {
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        } catch (_: OutOfMemoryError) {
            cancelTransform()
            return
        }
        try {
            val canvas = Canvas(resultBmp)

            if (state.isSelectionOnly) {
                val existingLayerBmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                EsenhoNativeBridge.nativeLayerGetBitmap(activeLayerIndex, existingLayerBmp)
                canvas.drawBitmap(existingLayerBmp, 0f, 0f, null)
                existingLayerBmp.recycle()
            }

            state.drawTransformedBitmapExact(canvas)

            // Transformed content can extend beyond a previously resized cel.
            // Expand the backing layer to the document bounds before writing it.
            EsenhoNativeBridge.nativeLayerResize(activeLayerIndex, width, height, 0)
            EsenhoNativeBridge.nativeLayerClear(activeLayerIndex)
            EsenhoNativeBridge.nativeLayerDrawBitmap(activeLayerIndex, resultBmp, 0, 0, width, height)
            // A transform edits the active animation cel just like a brush
            // stroke; keep its timeline thumbnail and saved pixels in sync.
            captureCurrentFrame()
        } catch (e: Exception) {
            e.printStackTrace()
            state.originalLayerBackup?.takeUnless { it.isRecycled }?.let { backup ->
                EsenhoNativeBridge.nativeLayerClear(activeLayerIndex)
                EsenhoNativeBridge.nativeLayerDrawBitmap(activeLayerIndex, backup, 0, 0, width, height)
                captureCurrentFrame()
            }
        } catch (e: OutOfMemoryError) {
            e.printStackTrace()
            state.originalLayerBackup?.takeUnless { it.isRecycled }?.let { backup ->
                EsenhoNativeBridge.nativeLayerClear(activeLayerIndex)
                EsenhoNativeBridge.nativeLayerDrawBitmap(activeLayerIndex, backup, 0, 0, width, height)
                captureCurrentFrame()
            }
        } finally {
            resultBmp.takeUnless { it.isRecycled }?.recycle()
            transformSelectionBackup = null
            transformUndoToken = 0L
            state.release()
            transformState = null
            currentTool = ToolMode.BRUSH
            rasterBitmap()
        }
    }

    fun cancelTransform() {
        val state = transformState ?: run {
            currentTool = ToolMode.BRUSH
            return
        }

        try {
            // beginTransform reserves one undo snapshot before clearing the
            // layer. Rolling it back also removes that pending history entry.
            // Cancelling a pending transform rolls back its own
            // reserved snapshot; don't consume the preceding
            // user action as part of the same tap gesture.
            if (transformUndoToken != 0L && EsenhoNativeBridge.nativePeekUndoToken() == transformUndoToken) {
                EsenhoNativeBridge.nativeCancelStroke()
            } else {
                state.originalLayerBackup?.takeUnless { it.isRecycled }?.let { backup ->
                    EsenhoNativeBridge.nativeLayerClear(activeLayerIndex)
                    EsenhoNativeBridge.nativeLayerDrawBitmap(activeLayerIndex, backup, 0, 0, width, height)
                }
            }
            captureCurrentFrame()
            transformSelectionBackup?.let { selection ->
                val bounds = selection.bounds
                if (selection.mask != null) {
                    EsenhoNativeBridge.nativeSelectApplyMask(
                        selection.mask, bounds.left, bounds.top, bounds.width(), bounds.height(), SelectionOp.REPLACE.id
                    )
                } else {
                    EsenhoNativeBridge.nativeSelectRect(
                        bounds.left, bounds.top, bounds.width(), bounds.height(), SelectionOp.REPLACE.id
                    )
                }
                updateSelectionInfo()
            }
        } catch (e: Exception) {
            e.printStackTrace()
            state.originalLayerBackup?.let { backup ->
                if (!backup.isRecycled) {
                    EsenhoNativeBridge.nativeLayerClear(activeLayerIndex)
                    EsenhoNativeBridge.nativeLayerDrawBitmap(activeLayerIndex, backup, 0, 0, width, height)
                    captureCurrentFrame()
                }
            }
        } finally {
            transformSelectionBackup = null
            transformUndoToken = 0L
            state.release()
            transformState = null
            currentTool = ToolMode.BRUSH
            rasterBitmap()
        }
    }

    fun flipTransformH() {
        transformState?.flipHorizontal()
        rasterBitmap()
    }

    fun flipTransformV() {
        transformState?.flipVertical()
        rasterBitmap()
    }

    fun rotateTransform90() {
        transformState?.rotate90()
        rasterBitmap()
    }

    fun rotateTransformBy(degrees: Float) {
        val state = transformState ?: return
        val center = state.getCenter()
        state.rotate(degrees, center.x, center.y)
        rasterBitmap()
    }

    fun resetTransform() {
        transformState?.reset()
        rasterBitmap()
    }

    fun centerTransform() {
        transformState?.centerOnCanvas(width, height)
        rasterBitmap()
    }

    fun fitTransformToCanvas() {
        transformState?.fitToCanvas(width, height)
        rasterBitmap()
    }

    val canUndo: Boolean get() = transformState?.canUndo ?: EsenhoNativeBridge.nativeCanUndo()
    val canRedo: Boolean get() = transformState?.canRedo ?: EsenhoNativeBridge.nativeCanRedo()
}
