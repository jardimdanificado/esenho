package app.esenho.scripting

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import androidx.annotation.Keep
import app.esenho.nativeengine.BRUSH_CURVE_INPUT_IDS
import app.esenho.nativeengine.BrushCurveTarget
import app.esenho.nativeengine.BrushFillPattern
import app.esenho.nativeengine.BrushParameterCurve
import app.esenho.nativeengine.DEFAULT_CUSTOM_PATTERN_JS
import app.esenho.nativeengine.DEFAULT_JS_BRUSH_CODE
import app.esenho.nativeengine.EsenhoEngine
import app.esenho.nativeengine.EsenhoNativeBridge
import app.esenho.nativeengine.EsenhoProjectIO
import app.esenho.nativeengine.TrajectoryAppearance
import app.esenho.nativeengine.JsProceduralBrushDef
import app.esenho.nativeengine.LayerBlendMode
import app.esenho.nativeengine.RulerTrajectoryAxis
import app.esenho.nativeengine.SavedBrushCurve
import app.esenho.nativeengine.SelectionOp
import app.esenho.nativeengine.SymmetryMode
import app.esenho.nativeengine.ToolMode
import app.esenho.nativeengine.TransformState
import app.esenho.nativeengine.VectorTrajectoryApplicator
import app.esenho.nativeengine.VectorTrajectoryApplyMode
import app.esenho.nativeengine.VectorTrajectoryBooleanOp
import app.esenho.nativeengine.VectorTrajectoryFillConfig
import app.esenho.nativeengine.VectorTrajectoryJsPattern
import app.esenho.nativeengine.VectorTrajectorySvgExporter
import app.esenho.nativeengine.VectorTrajectoryWasmPattern
import app.esenho.nativeengine.VectorTrajectoryLensConfig
import app.esenho.nativeengine.VectorTrajectoryNode
import app.esenho.nativeengine.VectorTrajectoryNodeType
import app.esenho.nativeengine.VectorTrajectoryObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

/**
 * Unified QuickJS scripting facade over the live EsenhoEngine on Android and Desktop.
 *
 * All commands share one declarative registry and cross JNI through NativeScriptRuntime.
 * Pixel-level procedural brushes stay on the direct C QuickJS path (jsBrush / esenho_js_brush.c).
 */
object EsenhoScriptEngine {
    data class ScriptResult(
        val ok: Boolean,
        val outputJson: String? = null,
        val error: String? = null,
    )

    private const val DEFAULT_TIMEOUT_MS = 30_000L
    private const val MAX_PIXEL_RECT = 1_048_576

    private val BOOTSTRAP_BYTES: ByteArray = """
(function (global) {
  function rawCall(op, args) {
    const raw = __esenhoHost(op, JSON.stringify(args === undefined ? {} : args));
    const res = JSON.parse(raw);
    if (!res.ok) throw new Error(res.error || ("Falha em " + op));
    return res.value;
  }

  function call(op, args) {
    return rawCall(op, args);
  }

  const esenho = {
    call,
    commands: () => call("meta.commands"),
    state: () => call("meta.state"),
    output: (value) => call("meta.output", { value: value === undefined ? null : value }),
    batch: (ops) => call("meta.batch", { ops }),

    canvas: {
      info: () => call("canvas.info"),
      create: (width, height, background) => call("canvas.create", { width, height, background }),
      resize: (width, height, resample) => call("canvas.resize", { width, height, resample }),
      cropToSelection: () => call("canvas.cropToSelection"),
      clear: () => call("canvas.clear"),
      flipH: () => call("canvas.flipH"),
      flipV: () => call("canvas.flipV"),
      pickColor: (x, y) => call("canvas.pickColor", { x, y }),
      surface: () => call("canvas.surface"),
      setSurface: (surface) => call("canvas.setSurface", { surface }),
    },

    layers: {
      list: () => call("layers.list"),
      active: () => call("layers.active"),
      add: () => call("layers.add"),
      duplicate: (id) => call("layers.duplicate", { id }),
      delete: (id) => call("layers.delete", { id }),
      select: (id) => call("layers.select", { id }),
      rename: (id, name) => call("layers.rename", { id, name }),
      clear: () => call("layers.clear"),
      mergeDown: (id) => call("layers.mergeDown", { id }),
      moveUp: (id) => call("layers.moveUp", { id }),
      moveDown: (id) => call("layers.moveDown", { id }),
      setOpacity: (id, opacity) => call("layers.setOpacity", { id, opacity }),
      setVisible: (id, visible) => call("layers.setVisible", { id, visible }),
      setBlendMode: (id, mode) => call("layers.setBlendMode", { id, mode }),
      setAlphaLock: (id, locked) => call("layers.setAlphaLock", { id, locked }),
      setClipping: (id, clipping) => call("layers.setClipping", { id, clipping }),
      flipH: (id) => call("layers.flipH", { id }),
      flipV: (id) => call("layers.flipV", { id }),
      adjustHsv: (hue, saturation, value) => call("layers.adjustHsv", { hue, saturation, value }),
      drawShape: (opts) => call("layers.drawShape", opts),
    },

    history: {
      canUndo: () => call("history.canUndo"),
      canRedo: () => call("history.canRedo"),
      undo: () => call("history.undo"),
      redo: () => call("history.redo"),
    },

    brush: {
      info: () => call("brush.info"),
      list: () => call("brush.list"),
      presets: () => call("brush.presets"),
      select: (id) => call("brush.select", { id }),
      selectPreset: (id) => call("brush.selectPreset", { id }),
      selectBase: () => call("brush.selectBase"),
      reset: () => call("brush.reset"),
      setTool: (tool) => call("brush.setTool", { tool }),
      setColor: (color) => call("brush.setColor", { color }),
      setSize: (size) => call("brush.setSize", { size }),
      setOpacity: (opacity) => call("brush.setOpacity", { opacity }),
      setHardness: (hardness) => call("brush.setHardness", { hardness }),
      setSmooth: (smooth) => call("brush.setSmooth", { smooth }),
      setSymmetry: (mode) => call("brush.setSymmetry", { mode }),
      setShape: (name) => call("brush.setShape", { name }),
      setTexture: (name) => call("brush.setTexture", { name }),
      setParam: (id, value) => call("brush.setParam", { id, value }),
      getParam: (id) => call("brush.getParam", { id }),
      setPluginParam: (index, value) => call("brush.setPluginParam", { index, value }),
      setPressure: (curve, min, max) => call("brush.setPressure", { curve, min, max }),
      stroke: (points, opts) => call("brush.stroke", Object.assign({}, opts || {}, { points })),
      strokeLine: (x0, y0, x1, y1, opts) => call("brush.strokeLine", Object.assign({}, opts || {}, { x0, y0, x1, y1 })),
    },

    curves: {
      inputs: () => call("curves.inputs"),
      list: () => call("curves.list"),
      bindings: () => call("curves.bindings"),
      save: (curve) => call("curves.save", curve),
      delete: (id) => call("curves.delete", { id }),
      bind: (binding) => call("curves.bind", binding),
      unbind: (targetId) => call("curves.unbind", { targetId }),
      reset: () => call("curves.reset"),
    },

    filters: {
      list: () => call("filters.list"),
      apply: (id, p1, p2) => call("filters.apply", { id, p1, p2 }),
    },

    selection: {
      info: () => call("selection.info"),
      rect: (x, y, w, h, op) => call("selection.rect", { x, y, w, h, op }),
      ellipse: (cx, cy, rx, ry, op) => call("selection.ellipse", { cx, cy, rx, ry, op }),
      lasso: (points, op) => call("selection.lasso", { points, op }),
      brushMask: (points, radius, op) => call("selection.brushMask", { points, radius, op }),
      wand: (x, y, tolerance, contiguous, op) => call("selection.wand", { x, y, tolerance, contiguous, op }),
      all: (op) => call("selection.all", { op }),
      clear: () => call("selection.clear"),
      invert: () => call("selection.invert"),
      feather: (radius) => call("selection.feather", { radius }),
      clearPixels: () => call("selection.clearPixels"),
      fill: (color) => call("selection.fill", { color }),
    },

    transform: {
      info: () => call("transform.info"),
      begin: (selectionOnly) => call("transform.begin", { selectionOnly }),
      setMode: (mode) => call("transform.setMode", { mode }),
      setInterpolation: (interpolation) => call("transform.setInterpolation", { interpolation }),
      setLockAspect: (locked) => call("transform.setLockAspect", { locked }),
      translate: (dx, dy) => call("transform.translate", { dx, dy }),
      scale: (sx, sy, px, py) => call("transform.scale", { sx, sy, px, py }),
      rotate: (degrees, px, py) => call("transform.rotate", { degrees, px, py }),
      moveHandle: (handle, dx, dy, opts) => call("transform.moveHandle", Object.assign({}, opts || {}, { handle, dx, dy })),
      flipH: () => call("transform.flipH"),
      flipV: () => call("transform.flipV"),
      rotate90: () => call("transform.rotate90"),
      reset: () => call("transform.reset"),
      center: () => call("transform.center"),
      fit: (margin) => call("transform.fit", { margin }),
      commit: () => call("transform.commit"),
      cancel: () => call("transform.cancel"),
    },

    trajectories: {
      list: () => call("trajectories.list"),
      get: (id) => call("trajectories.get", { id }),
      selected: () => call("trajectories.selected"),
      select: (id, additive) => call("trajectories.select", { id, additive }),
      add: (trajectory) => call("trajectories.add", { trajectory }),
      rectangle: (cx, cy, width, height, opts) => call("trajectories.rectangle", Object.assign({}, opts || {}, { cx, cy, width, height })),
      ellipse: (cx, cy, rx, ry, opts) => call("trajectories.ellipse", Object.assign({}, opts || {}, { cx, cy, rx, ry })),
      polygon: (cx, cy, radius, sides, opts) => call("trajectories.polygon", Object.assign({}, opts || {}, { cx, cy, radius, sides })),
      star: (cx, cy, outerR, innerR, points, opts) => call("trajectories.star", Object.assign({}, opts || {}, { cx, cy, outerR, innerR, points })),
      remove: (id) => call("trajectories.remove", { id }),
      duplicate: (id) => call("trajectories.duplicate", { id }),
      rename: (id, name) => call("trajectories.rename", { id, name }),
      setVisible: (id, visible) => call("trajectories.setVisible", { id, visible }),
      setLocked: (id, locked) => call("trajectories.setLocked", { id, locked }),
      setPaint: (id, opts) => call("trajectories.setPaint", Object.assign({}, opts || {}, { id })),
      generateFill: (id) => call("trajectories.generateFill", { id }),
      combine: (ids, op) => call("trajectories.combine", { ids, op }),
      compound: () => call("trajectories.compound"),
      selectArea: (id, op) => call("trajectories.selectArea", { id, op }),
      apply: (id, keepTrajectory) => call("trajectories.apply", { id, keepTrajectory }),
      applySelected: (keepTrajectory) => call("trajectories.applySelected", { keepTrajectory }),
      evalJsPattern: (id, opts) => call("trajectories.evalJsPattern", Object.assign({}, opts || {}, { id })),
      evalWasmPattern: (id, opts) => call("trajectories.evalWasmPattern", Object.assign({}, opts || {}, { id })),
      rulers: () => call("trajectories.rulers"),
      addRuler: (axis, position) => call("trajectories.addRuler", { axis, position }),
      removeRuler: (id) => call("trajectories.removeRuler", { id }),
      clearRulers: () => call("trajectories.clearRulers"),
      nodeUpdate: (id, index, patch, subPathIndex) => call("trajectories.nodeUpdate", { id, index, patch, subPathIndex }),
      nodeInsert: (id, index, node, subPathIndex) => call("trajectories.nodeInsert", { id, index, node, subPathIndex }),
      nodeRemove: (id, index, subPathIndex) => call("trajectories.nodeRemove", { id, index, subPathIndex }),
      setClosed: (id, closed) => call("trajectories.setClosed", { id, closed }),
      move: (id, dx, dy) => call("trajectories.move", { id, dx, dy }),
      toSvg: (selectedOnly) => call("trajectories.toSvg", { selectedOnly: !!selectedOnly }),
    },

    pixels: {
      get: (x, y, layerId) => call("pixels.get", { x, y, layerId }),
      set: (x, y, color, opts) => call("pixels.set", Object.assign({}, opts || {}, { x, y, color })),
      readRect: (x, y, width, height, layerId) => call("pixels.readRect", { x, y, width, height, layerId }),
      writeRect: (x, y, width, height, pixels, opts) => call("pixels.writeRect", Object.assign({}, opts || {}, { x, y, width, height, pixels })),
    },

    text: {
      fonts: () => call("text.fonts"),
      measure: (text, opts) => call("text.measure", Object.assign({}, opts || {}, { text })),
      outline: (text, opts) => call("text.outline", Object.assign({}, opts || {}, { text })),
      addTrajectory: (opts) => call("text.addTrajectory", opts),
    },

    clipboard: {
      hasData: () => call("clipboard.hasData"),
      copy: () => call("clipboard.copy"),
      cut: () => call("clipboard.cut"),
      paste: () => call("clipboard.paste"),
    },

    groups: {
      list: () => call("groups.list"),
      create: (name) => call("groups.create", { name }),
      rename: (id, name) => call("groups.rename", { id, name }),
      move: (id, delta) => call("groups.move", { id, delta }),
      moveLayer: (layerId, groupId) => call("groups.moveLayer", { layerId, groupId }),
      moveTrajectory: (trajectoryId, groupId) => call("groups.moveTrajectory", { trajectoryId, groupId }),
      nest: (groupId, parentId) => call("groups.nest", { groupId, parentId }),
      toggleVisible: (id) => call("groups.toggleVisible", { id }),
      delete: (id) => call("groups.delete", { id }),
    },

    palettes: {
      list: () => call("palettes.list"),
      active: () => call("palettes.active"),
      create: (name) => call("palettes.create", { name }),
      delete: (id) => call("palettes.delete", { id }),
      addColor: (color, paletteId) => call("palettes.addColor", { color, paletteId }),
      removeColor: (index, paletteId) => call("palettes.removeColor", { index, paletteId }),
    },

    presets: {
      list: () => call("presets.list"),
      exportJson: () => call("presets.exportJson"),
      importJson: (json) => call("presets.importJson", { json }),
      saveCustom: (name, category, replace) => call("presets.saveCustom", { name, category, replace }),
      deleteCustom: (id) => call("presets.deleteCustom", { id }),
    },

    jsBrush: {
      list: () => call("jsBrush.list"),
      save: (def) => call("jsBrush.save", def),
      select: (id) => call("jsBrush.select", { id }),
      delete: (id) => call("jsBrush.delete", { id }),
      preview: (id) => call("jsBrush.preview", { id }),
    },

    wasmBrush: {
      hasBackend: () => call("wasmBrush.hasBackend"),
      list: () => call("wasmBrush.list"),
      inspect: (path) => call("wasmBrush.inspect", { path }),
      loadFile: (path, opts) => call("wasmBrush.loadFile", Object.assign({}, opts || {}, { path })),
      select: (id) => call("wasmBrush.select", { id }),
      delete: (id) => call("wasmBrush.delete", { id }),
      setParam: (index, value) => call("wasmBrush.setParam", { index, value }),
      preview: (id) => call("wasmBrush.preview", { id }),
    },

    wasmFilter: {
      inspect: (path) => call("wasmFilter.inspect", { path }),
      applyFile: (path, p1, p2) => call("wasmFilter.applyFile", { path, p1, p2 }),
    },

    wasmPattern: {
      inspect: (path) => call("wasmPattern.inspect", { path }),
      applyToTrajectory: (id, path, opts) => call("wasmPattern.applyToTrajectory", Object.assign({}, opts || {}, { id, path })),
    },

    water: {
      dry: () => call("water.dry"),
      diffuse: (steps) => call("water.diffuse", { steps }),
    },

    io: {
      savePng: (path) => call("io.savePng", { path }),
      saveLayerPng: (path, layerId) => call("io.saveLayerPng", { path, layerId }),
      exportImage: (path, format, quality) => call("io.exportImage", { path, format, quality }),
      exportLayer: (path, layerId, format, quality) => call("io.exportLayer", { path, layerId, format, quality }),
      loadImageToLayer: (path, addNewLayer) => call("io.loadImageToLayer", { path, addNewLayer }),
      exportTrajectoriesSvg: (path, selectedOnly) => call("io.exportTrajectoriesSvg", { path, selectedOnly: !!selectedOnly }),
      saveProject: (path) => call("io.saveProject", { path }),
      loadProject: (path) => call("io.loadProject", { path }),
    },
  };

  global.esenho = esenho;
})(globalThis);
""".trimIndent().toByteArray(Charsets.UTF_8)

    fun execute(
        engine: EsenhoEngine,
        source: String,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
        shouldStop: () -> Boolean = { false },
    ): ScriptResult {
        val host = Host(engine, System.nanoTime() + timeoutMs.coerceAtLeast(1L) * 1_000_000L, shouldStop)
        val errBytes = NativeScriptRuntime.execute(BOOTSTRAP_BYTES, source.toByteArray(Charsets.UTF_8), host)
        return if (errBytes != null) {
            ScriptResult(ok = false, outputJson = host.outputJson, error = errBytes.toString(Charsets.UTF_8))
        } else {
            ScriptResult(ok = true, outputJson = host.outputJson)
        }
    }

    @Keep
    private class Host(
        private val engine: EsenhoEngine,
        private val deadlineNs: Long,
        private val externalStop: () -> Boolean,
    ) {
        var outputJson: String? = null
        private val commands: Map<String, (JSONObject) -> Any?> = buildCommands()

        @Keep
        fun shouldStop(): Boolean = System.nanoTime() > deadlineNs || externalStop()

        @Keep
        fun invoke(operation: String, input: ByteArray): ByteArray {
            val response = JSONObject()
            try {
                val raw = input.toString(Charsets.UTF_8)
                val args = if (raw.isBlank()) JSONObject() else JSONObject(raw)
                val handler = commands[operation]
                    ?: throw IllegalArgumentException("Comando desconhecido: $operation")
                val value = handler(args)
                response.put("ok", true)
                response.put("value", value ?: JSONObject.NULL)
            } catch (t: Throwable) {
                response.put("ok", false)
                response.put("error", t.message ?: t.javaClass.simpleName)
            }
            return response.toString().toByteArray(Charsets.UTF_8)
        }

        private fun buildCommands(): Map<String, (JSONObject) -> Any?> {
            val map = linkedMapOf<String, (JSONObject) -> Any?>()

            // Meta
            map["meta.commands"] = { JSONArray(map.keys.sorted()) }
            map["meta.state"] = { stateJson() }
            map["meta.output"] = { args ->
                val v = if (args.has("value") && !args.isNull("value")) args.get("value") else JSONObject.NULL
                outputJson = if (v === JSONObject.NULL) "null" else v.toString()
                v
            }
            map["meta.batch"] = { args ->
                val ops = args.getJSONArray("ops")
                val results = JSONArray()
                for (i in 0 until ops.length()) {
                    val item = ops.get(i)
                    val opName: String
                    val opArgs: JSONObject
                    when (item) {
                        is JSONArray -> {
                            opName = item.getString(0)
                            opArgs = if (item.length() > 1 && !item.isNull(1)) item.getJSONObject(1) else JSONObject()
                        }
                        is JSONObject -> {
                            opName = item.getString("cmd")
                            opArgs = item.optJSONObject("args") ?: JSONObject()
                        }
                        else -> throw IllegalArgumentException("Operação inválida no índice $i")
                    }
                    val handler = map[opName] ?: throw IllegalArgumentException("Comando desconhecido: $opName")
                    results.put(handler(opArgs) ?: JSONObject.NULL)
                }
                results
            }

            // Canvas
            map["canvas.info"] = { canvasInfoJson() }
            map["canvas.create"] = { args ->
                val w = args.getInt("width")
                val h = args.getInt("height")
                val bg = if (hasValue(args, "background")) parseColor(args.get("background")) else Color.WHITE
                engine.createDocument(w, h, bg)
                canvasInfoJson()
            }
            map["canvas.resize"] = { args ->
                val w = args.getInt("width")
                val h = args.getInt("height")
                val resample = args.optBoolean("resample", true)
                engine.resizeCanvas(w, h, resample)
            }
            map["canvas.cropToSelection"] = { engine.cropCanvasToSelection() }
            map["canvas.clear"] = { engine.clearCanvas(); true }
            map["canvas.flipH"] = { engine.flipCanvasH(); true }
            map["canvas.flipV"] = { engine.flipCanvasV(); true }
            map["canvas.pickColor"] = { args ->
                colorJson(engine.pickColorAt(args.getDouble("x").toFloat(), args.getDouble("y").toFloat()))
            }
            map["canvas.surface"] = {
                JSONObject()
                    .put("index", engine.drawingSurface)
                    .put("name", engine.surfaceNames.getOrNull(engine.drawingSurface) ?: "")
                    .put("surfaces", JSONArray(engine.surfaceNames))
            }
            map["canvas.setSurface"] = { args ->
                val raw = args.get("surface")
                val index = when (raw) {
                    is Number -> raw.toInt()
                    is String -> engine.surfaceNames.indexOfFirst { it.equals(raw, ignoreCase = true) }
                        .takeIf { it >= 0 }
                        ?: throw IllegalArgumentException("Superfície desconhecida: $raw")
                    else -> throw IllegalArgumentException("Superfície inválida: $raw")
                }
                engine.selectSurface(index)
                engine.drawingSurface
            }

            // Layers
            map["layers.list"] = {
                JSONArray().also { arr ->
                    engine.layers.forEach { layer -> arr.put(layerJson(layer.id)) }
                }
            }
            map["layers.active"] = { layerJson(engine.activeLayerIndex) }
            map["layers.add"] = { engine.addLayer() }
            map["layers.duplicate"] = { args -> engine.duplicateLayer(optLayerId(args)) }
            map["layers.delete"] = { args ->
                val id = optLayerId(args)
                engine.deleteLayer(id)
                true
            }
            map["layers.select"] = { args ->
                val id = args.getInt("id")
                engine.selectLayer(id)
                engine.activeLayerIndex
            }
            map["layers.rename"] = { args ->
                engine.renameLayer(args.getInt("id"), args.getString("name"))
                true
            }
            map["layers.clear"] = { engine.clearActiveLayer(); true }
            map["layers.mergeDown"] = { args -> engine.mergeDown(optLayerId(args)); true }
            map["layers.moveUp"] = { args -> engine.moveLayerUp(optLayerId(args)); true }
            map["layers.moveDown"] = { args -> engine.moveLayerDown(optLayerId(args)); true }
            map["layers.setOpacity"] = { args ->
                engine.setLayerOpacity(args.getInt("id"), args.getInt("opacity"), commitUndo = true)
                true
            }
            map["layers.setVisible"] = { args ->
                engine.setLayerVisible(args.getInt("id"), args.getBoolean("visible"))
                true
            }
            map["layers.setBlendMode"] = { args ->
                engine.setLayerBlendMode(args.getInt("id"), parseBlendMode(args.get("mode")))
                true
            }
            map["layers.setAlphaLock"] = { args ->
                engine.setLayerAlphaLock(args.getInt("id"), args.getBoolean("locked"))
                true
            }
            map["layers.setClipping"] = { args ->
                engine.setLayerClipping(args.getInt("id"), args.getBoolean("clipping"))
                true
            }
            map["layers.flipH"] = { args -> engine.flipLayerH(optLayerId(args)); true }
            map["layers.flipV"] = { args -> engine.flipLayerV(optLayerId(args)); true }
            map["layers.adjustHsv"] = { args ->
                engine.adjustActiveLayerHsv(
                    args.optInt("hue", 0),
                    args.optInt("saturation", 100),
                    args.optInt("value", 100),
                )
                true
            }
            map["layers.drawShape"] = { args ->
                val type = args.optString("type", "rect").lowercase()
                val erase = args.optBoolean("erase", false)
                val prevColor = engine.currentColor
                if (hasValue(args, "color")) engine.currentColor = parseColor(args.get("color"))
                val nativeColor = toNativeColor(engine.currentColor)
                try {
                    val matArr = args.optJSONArray("matrix")
                    if (matArr != null && (type == "rect" || type == "ellipse")) {
                        require(matArr.length() == 9) { "matrix precisa de 9 números" }
                        val values = FloatArray(9) { matArr.getDouble(it).toFloat() }
                        val matrix = Matrix().apply { setValues(values) }
                        engine.drawAffineShape(
                            args.getDouble("x0").toFloat(),
                            args.getDouble("y0").toFloat(),
                            args.getDouble("x1").toFloat(),
                            args.getDouble("y1").toFloat(),
                            matrix,
                            ellipse = type == "ellipse",
                            erase = erase,
                        )
                    } else {
                        when (type) {
                            "line" -> EsenhoNativeBridge.nativeDrawLine(
                                args.getInt("x0"), args.getInt("y0"),
                                args.getInt("x1"), args.getInt("y1"),
                                nativeColor,
                            )
                            "rect" -> if (erase) {
                                EsenhoNativeBridge.nativeEraseRect(
                                    args.getInt("x"), args.getInt("y"),
                                    args.getInt("width"), args.getInt("height"),
                                )
                            } else {
                                EsenhoNativeBridge.nativeDrawRect(
                                    args.getInt("x"), args.getInt("y"),
                                    args.getInt("width"), args.getInt("height"),
                                    nativeColor,
                                )
                            }
                            "circle" -> EsenhoNativeBridge.nativeDrawCircle(
                                args.getInt("cx"), args.getInt("cy"),
                                args.getInt("radius"),
                                nativeColor,
                            )
                            "ellipse" -> if (erase) {
                                EsenhoNativeBridge.nativeEraseEllipse(
                                    args.getInt("cx"), args.getInt("cy"),
                                    args.getInt("rx"), args.getInt("ry"),
                                )
                            } else {
                                EsenhoNativeBridge.nativeDrawEllipse(
                                    args.getInt("cx"), args.getInt("cy"),
                                    args.getInt("rx"), args.getInt("ry"),
                                    nativeColor,
                                )
                            }
                            "grid" -> EsenhoNativeBridge.nativeDrawGrid(args.getInt("step"), nativeColor)
                            else -> throw IllegalArgumentException("Forma desconhecida: $type")
                        }
                    }
                    true
                } finally {
                    engine.currentColor = prevColor
                }
            }

            // History
            map["history.canUndo"] = { engine.canUndo }
            map["history.canRedo"] = { engine.canRedo }
            map["history.undo"] = { engine.undo() }
            map["history.redo"] = { engine.redo() }

            // Brush
            map["brush.info"] = { brushInfoJson() }
            map["brush.list"] = {
                JSONArray().also { arr ->
                    engine.brushCatalog.forEach { b ->
                        arr.put(
                            JSONObject()
                                .put("id", b.id)
                                .put("title", b.title)
                                .put("category", b.category)
                                .put("spacing", b.spacing.toDouble())
                                .put("minRadius", b.minRadius.toDouble())
                                .put("maxRadius", b.maxRadius.toDouble())
                                .put(
                                    "params",
                                    JSONArray().also { pArr ->
                                        b.params.forEach { p ->
                                            pArr.put(
                                                JSONObject()
                                                    .put("id", p.id)
                                                    .put("name", p.name)
                                                    .put("label", p.label)
                                                    .put("type", p.type)
                                                    .put("min", p.min)
                                                    .put("max", p.max)
                                                    .put("default", p.defaultVal)
                                                    .put("value", p.currentVal)
                                                    .put("unit", p.unit)
                                                    .put("options", JSONArray(p.options))
                                            )
                                        }
                                    }
                                )
                        )
                    }
                }
            }
            map["brush.presets"] = {
                JSONArray().also { arr -> engine.presetCatalog.forEach { arr.put(it.toJson()) } }
            }
            map["brush.select"] = { args -> engine.selectBrushById(args.getString("id")) }
            map["brush.selectPreset"] = { args -> engine.selectPresetById(args.getString("id")) }
            map["brush.selectBase"] = { engine.selectBaseBrush(); true }
            map["brush.reset"] = { engine.resetPresetToDefaults(); true }
            map["brush.setTool"] = { args ->
                engine.currentTool = parseToolMode(args.getString("tool"))
                engine.currentTool.name
            }
            map["brush.setColor"] = { args ->
                engine.currentColor = parseColor(args.get("color"))
                colorJson(engine.currentColor)
            }
            map["brush.setSize"] = { args ->
                engine.brushSize = args.getDouble("size").toFloat()
                engine.brushSize.toDouble()
            }
            map["brush.setOpacity"] = { args ->
                engine.brushOpacity = args.getDouble("opacity").toFloat()
                engine.brushOpacity.toDouble()
            }
            map["brush.setHardness"] = { args ->
                engine.brushHardness = args.getInt("hardness")
                engine.brushHardness
            }
            map["brush.setSmooth"] = { args ->
                engine.brushSmooth = args.getInt("smooth")
                engine.brushSmooth
            }
            map["brush.setSymmetry"] = { args ->
                engine.symmetryMode = parseSymmetry(args.get("mode"))
                engine.symmetryMode.name
            }
            map["brush.setShape"] = { args -> engine.setPresetShape(args.getString("name")); true }
            map["brush.setTexture"] = { args -> engine.setPresetTexture(args.getString("name")); true }
            map["brush.setParam"] = { args ->
                engine.setPresetParam(args.getInt("id"), args.getInt("value"))
                true
            }
            map["brush.getParam"] = { args -> engine.getPresetParam(args.getInt("id")) }
            map["brush.setPluginParam"] = { args ->
                engine.setBrushCustomParam(args.getInt("index"), args.getInt("value"))
                true
            }
            map["brush.setPressure"] = { args ->
                engine.setPressureResponse(
                    args.optString("curve", "linear"),
                    args.optInt("min", 0),
                    args.optInt("max", 100),
                )
                true
            }
            map["brush.stroke"] = { args ->
                val pts = parseStrokePoints(args.getJSONArray("points"))
                performStroke(pts, args)
                pts.size
            }
            map["brush.strokeLine"] = { args ->
                val x0 = args.getDouble("x0").toFloat()
                val y0 = args.getDouble("y0").toFloat()
                val x1 = args.getDouble("x1").toFloat()
                val y1 = args.getDouble("y1").toFloat()
                val steps = args.optInt("steps", 16).coerceIn(1, 4096)
                val p = args.optDouble("pressure", 0.85).toFloat()
                val tx = args.optInt("tiltX", 0)
                val ty = args.optInt("tiltY", 0)
                val pts = (0..steps).map { i ->
                    val t = i.toFloat() / steps.toFloat()
                    StrokeSample(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t, p, tx, ty)
                }
                performStroke(pts, args)
                pts.size
            }

            // Curves
            map["curves.inputs"] = { JSONArray(BRUSH_CURVE_INPUT_IDS) }
            map["curves.list"] = {
                JSONArray().also { arr -> engine.brushCurves.curves.forEach { arr.put(it.toJson()) } }
            }
            map["curves.bindings"] = {
                JSONArray().also { arr -> engine.brushCurves.bindings.forEach { arr.put(it.toJson()) } }
            }
            map["curves.save"] = { args ->
                val curve = SavedBrushCurve.fromJson(
                    JSONObject(args.toString()).apply {
                        if (!has("id") || optString("id").isBlank()) put("id", "curve_${UUID.randomUUID().toString().take(8)}")
                    }
                )
                engine.brushCurves.save(curve)
            }
            map["curves.delete"] = { args ->
                val defaults = engine.selectedPreset?.curveBindings?.let { mapOf(engine.activeLibraryId.orEmpty() to it) } ?: emptyMap()
                engine.brushCurves.delete(args.getString("id"), defaults)
            }
            map["curves.bind"] = { args ->
                val targetObj = args.getJSONObject("target")
                val target = BrushCurveTarget.fromJson(targetObj)
                val binding = BrushParameterCurve(
                    target = target,
                    curveId = args.getString("curveId"),
                    input = args.optString("input", "pressure"),
                    scale = args.optDouble("scale", 200.0).toFloat(),
                    repeat = args.optBoolean("repeat", false),
                    low = args.optDouble("low", 0.0).toFloat(),
                    high = args.optDouble("high", 1.0).toFloat(),
                    enabled = args.optBoolean("enabled", true),
                )
                engine.brushCurves.bind(binding)
            }
            map["curves.unbind"] = { args -> engine.brushCurves.unbind(args.getInt("targetId")) }
            map["curves.reset"] = { engine.brushCurves.resetActiveBindings() }

            // Filters
            map["filters.list"] = {
                JSONArray().also { arr ->
                    engine.filterCatalog.forEach { f ->
                        arr.put(
                            JSONObject()
                                .put("id", f.id)
                                .put("title", f.title)
                                .put(
                                    "params",
                                    JSONArray().also { pArr ->
                                        f.params.forEach { p ->
                                            pArr.put(
                                                JSONObject()
                                                    .put("name", p.name)
                                                    .put("min", p.min)
                                                    .put("max", p.max)
                                                    .put("default", p.defaultVal)
                                                    .put("unit", p.unit)
                                            )
                                        }
                                    }
                                )
                        )
                    }
                }
            }
            map["filters.apply"] = { args ->
                val id = args.getString("id")
                val filter = engine.filterCatalog.firstOrNull { it.id == id }
                    ?: throw IllegalArgumentException("Filtro desconhecido: $id")
                val p1 = if (hasValue(args, "p1")) args.getInt("p1") else filter.params.getOrNull(0)?.defaultVal ?: 0
                val p2 = if (hasValue(args, "p2")) args.getInt("p2") else filter.params.getOrNull(1)?.defaultVal ?: 0
                engine.applyFilter(filter, p1, p2)
            }

            // Selection
            map["selection.info"] = { selectionInfoJson() }
            map["selection.rect"] = { args ->
                engine.selectRect(
                    args.getInt("x"), args.getInt("y"),
                    args.getInt("w"), args.getInt("h"),
                    parseSelectionOp(args.opt("op")),
                )
                selectionInfoJson()
            }
            map["selection.ellipse"] = { args ->
                engine.selectEllipse(
                    args.getInt("cx"), args.getInt("cy"),
                    args.getInt("rx"), args.getInt("ry"),
                    parseSelectionOp(args.opt("op")),
                )
                selectionInfoJson()
            }
            map["selection.lasso"] = { args ->
                engine.selectLasso(parseIntPoints(args.getJSONArray("points")), parseSelectionOp(args.opt("op")))
                selectionInfoJson()
            }
            map["selection.brushMask"] = { args ->
                engine.selectBrushMask(
                    parseIntPoints(args.getJSONArray("points")),
                    args.getInt("radius"),
                    parseSelectionOp(args.opt("op")),
                )
                selectionInfoJson()
            }
            map["selection.wand"] = { args ->
                val x = args.getInt("x").coerceIn(0, engine.width - 1)
                val y = args.getInt("y").coerceIn(0, engine.height - 1)
                val tolerance = args.optInt("tolerance", engine.wandTolerance).coerceIn(0, 255)
                val contiguous = if (args.optBoolean("contiguous", engine.wandContiguous)) 1 else 0
                val op = parseSelectionOp(args.opt("op"))
                engine.selectionPath = null
                EsenhoNativeBridge.nativeSelectWand(engine.activeLayerIndex, x, y, tolerance, contiguous, op.id)
                engine.updateSelectionInfo()
                selectionInfoJson()
            }
            map["selection.all"] = { args ->
                engine.selectAll(parseSelectionOp(args.opt("op"), SelectionOp.REPLACE))
                selectionInfoJson()
            }
            map["selection.clear"] = { engine.clearSelection(); selectionInfoJson() }
            map["selection.invert"] = { engine.invertSelection(); selectionInfoJson() }
            map["selection.feather"] = { args -> engine.featherSelection(args.getInt("radius")); selectionInfoJson() }
            map["selection.clearPixels"] = { engine.clearSelectedPixels(); true }
            map["selection.fill"] = { args ->
                val color = if (hasValue(args, "color")) parseColor(args.get("color")) else engine.currentColor
                engine.fillSelection(color)
            }

            // Transform
            map["transform.info"] = { transformInfoJson() }
            map["transform.begin"] = { args -> engine.beginTransform(args.optBoolean("selectionOnly", false)) }
            map["transform.setMode"] = { args ->
                val mode = parseTransformMode(args.getString("mode"))
                engine.transformModePreference = mode
                engine.transformState?.mode = mode
                mode.name
            }
            map["transform.setInterpolation"] = { args ->
                val interp = parseTransformInterp(args.getString("interpolation"))
                engine.transformInterpolation = interp
                engine.transformState?.interpolation = interp
                interp.name
            }
            map["transform.setLockAspect"] = { args ->
                val locked = args.getBoolean("locked")
                engine.transformLockAspect = locked
                engine.transformState?.lockAspect = locked
                locked
            }
            map["transform.translate"] = { args ->
                val st = requireTransform()
                st.beginGesture()
                st.translate(args.getDouble("dx").toFloat(), args.getDouble("dy").toFloat())
                st.endGesture()
                transformInfoJson()
            }
            map["transform.scale"] = { args ->
                val st = requireTransform()
                val center = st.getCenter()
                val px = if (hasValue(args, "px")) args.getDouble("px").toFloat() else center.x
                val py = if (hasValue(args, "py")) args.getDouble("py").toFloat() else center.y
                st.beginGesture()
                st.scale(args.getDouble("sx").toFloat(), args.getDouble("sy").toFloat(), px, py)
                st.endGesture()
                transformInfoJson()
            }
            map["transform.rotate"] = { args ->
                val st = requireTransform()
                val center = st.getCenter()
                val px = if (hasValue(args, "px")) args.getDouble("px").toFloat() else center.x
                val py = if (hasValue(args, "py")) args.getDouble("py").toFloat() else center.y
                st.beginGesture()
                st.rotate(args.getDouble("degrees").toFloat(), px, py)
                st.endGesture()
                transformInfoJson()
            }
            map["transform.moveHandle"] = { args ->
                val st = requireTransform()
                val handle = TransformState.Handle.valueOf(args.getString("handle").uppercase())
                st.beginGesture()
                st.moveHandle(
                    handle = handle,
                    dx = args.getDouble("dx").toFloat(),
                    dy = args.getDouble("dy").toFloat(),
                    lockAspect = args.optBoolean("lockAspect", st.lockAspect),
                    forceFreeCorner = args.optBoolean("freeCorner", false),
                )
                st.endGesture()
                transformInfoJson()
            }
            map["transform.flipH"] = { engine.flipTransformH(); transformInfoJson() }
            map["transform.flipV"] = { engine.flipTransformV(); transformInfoJson() }
            map["transform.rotate90"] = { engine.rotateTransform90(); transformInfoJson() }
            map["transform.reset"] = { engine.resetTransform(); transformInfoJson() }
            map["transform.center"] = { engine.centerTransform(); transformInfoJson() }
            map["transform.fit"] = { args ->
                val st = requireTransform()
                st.beginGesture()
                st.fitToCanvas(engine.width, engine.height, args.optDouble("margin", 0.05).toFloat())
                st.endGesture()
                transformInfoJson()
            }
            map["transform.commit"] = { engine.commitTransform(); true }
            map["transform.cancel"] = { engine.cancelTransform(); true }

            // Vector trajectories & rulers
            map["trajectories.list"] = {
                JSONArray().also { arr -> engine.vectorTrajectories.forEach { arr.put(it.toJson()) } }
            }
            map["trajectories.get"] = { args -> requireTrajectory(args.getString("id")).toJson() }
            map["trajectories.selected"] = {
                JSONArray().also { arr -> engine.selectedVectorTrajectories().forEach { arr.put(it.toJson()) } }
            }
            map["trajectories.select"] = { args ->
                val id = if (hasValue(args, "id")) args.getString("id") else null
                engine.selectVectorTrajectory(id, args.optBoolean("additive", false))
                engine.selectedVectorTrajectoryId
            }
            map["trajectories.add"] = { args ->
                val trajectory = VectorTrajectoryObject.fromJson(args.getJSONObject("trajectory"))
                engine.addVectorTrajectory(trajectory).toJson()
            }
            map["trajectories.rectangle"] = { args ->
                val trajectory = VectorTrajectoryObject.rectangle(
                    args.getDouble("cx").toFloat(),
                    args.getDouble("cy").toFloat(),
                    args.getDouble("width").toFloat(),
                    args.getDouble("height").toFloat(),
                    args.optString("name", "Retângulo"),
                )
                configureNewTrajectory(trajectory, args)
                engine.addVectorTrajectory(trajectory).toJson()
            }
            map["trajectories.ellipse"] = { args ->
                val trajectory = VectorTrajectoryObject.ellipse(
                    args.getDouble("cx").toFloat(),
                    args.getDouble("cy").toFloat(),
                    args.getDouble("rx").toFloat(),
                    args.getDouble("ry").toFloat(),
                    args.optString("name", "Elipse"),
                )
                configureNewTrajectory(trajectory, args)
                engine.addVectorTrajectory(trajectory).toJson()
            }
            map["trajectories.polygon"] = { args ->
                val trajectory = VectorTrajectoryObject.polygon(
                    args.getDouble("cx").toFloat(),
                    args.getDouble("cy").toFloat(),
                    args.getDouble("radius").toFloat(),
                    args.optInt("sides", 6),
                    args.optString("name", "Polígono"),
                )
                configureNewTrajectory(trajectory, args)
                engine.addVectorTrajectory(trajectory).toJson()
            }
            map["trajectories.star"] = { args ->
                val trajectory = VectorTrajectoryObject.star(
                    args.getDouble("cx").toFloat(),
                    args.getDouble("cy").toFloat(),
                    args.getDouble("outerR").toFloat(),
                    args.getDouble("innerR").toFloat(),
                    args.optInt("points", 5),
                    args.optString("name", "Estrela"),
                )
                configureNewTrajectory(trajectory, args)
                engine.addVectorTrajectory(trajectory).toJson()
            }
            map["trajectories.remove"] = { args -> engine.removeVectorTrajectory(args.getString("id")) }
            map["trajectories.duplicate"] = { args -> engine.duplicateVectorTrajectory(args.getString("id"))?.toJson() }
            map["trajectories.rename"] = { args ->
                engine.renameVectorTrajectory(args.getString("id"), args.getString("name"))
                true
            }
            map["trajectories.setVisible"] = { args ->
                val g = requireTrajectory(args.getString("id"))
                val target = args.getBoolean("visible")
                if (g.visible != target) engine.toggleVectorTrajectoryVisible(g.id)
                g.visible
            }
            map["trajectories.setLocked"] = { args ->
                val g = requireTrajectory(args.getString("id"))
                val target = args.getBoolean("locked")
                if (g.locked != target) engine.toggleVectorTrajectoryLocked(g.id)
                g.locked
            }
            map["trajectories.setPaint"] = { args ->
                val g = requireTrajectory(args.getString("id"))
                val mode = if (hasValue(args, "mode")) parseTrajectoryMode(args.getString("mode")) else g.applyMode
                val fill = if (hasValue(args, "fill")) VectorTrajectoryFillConfig.fromJson(args.getJSONObject("fill")) else g.fillConfig
                val style = if (hasValue(args, "appearance")) TrajectoryAppearance.fromJson(args.getJSONObject("appearance")) else g.appearance
                if (hasValue(args, "lens")) {
                    engine.updateVectorTrajectory(g.id) { it.lensConfig = VectorTrajectoryLensConfig.fromJson(args.getJSONObject("lens")) }
                }
                engine.setTrajectoryPaint(g, mode = mode, fill = fill, style = style)
                g.toJson()
            }
            map["trajectories.generateFill"] = { args ->
                val g = requireTrajectory(args.getString("id"))
                polylinesToJson(VectorTrajectoryApplicator.generateFillPolylines(g))
            }
            map["trajectories.combine"] = { args ->
                val idsArr = args.getJSONArray("ids")
                val ids = List(idsArr.length()) { idsArr.getString(it) }
                val op = parseBooleanOp(args.getString("op"))
                engine.combineVectorTrajectories(ids, op)?.toJson()
            }
            map["trajectories.compound"] = { engine.combineSelectedTrajectoriesCompound()?.toJson() }
            map["trajectories.selectArea"] = { args ->
                engine.selectVectorTrajectoryArea(args.getString("id"), parseSelectionOp(args.opt("op"), SelectionOp.REPLACE))
            }
            map["trajectories.apply"] = { args ->
                engine.applyVectorTrajectory(args.getString("id"), args.optBoolean("keepTrajectory", true))
            }
            map["trajectories.applySelected"] = { args ->
                engine.applySelectedVectorTrajectories(args.optBoolean("keepTrajectory", true))
            }
            map["trajectories.evalJsPattern"] = { args ->
                val g = requireTrajectory(args.getString("id"))
                val script = if (hasValue(args, "script")) args.getString("script") else null
                val autoClip = if (hasValue(args, "autoClip")) args.getBoolean("autoClip") else null
                val timeoutMs = args.optLong("timeoutMs", 350L)
                val res = VectorTrajectoryJsPattern.evaluate(g, script, autoClip, timeoutMs)
                JSONObject()
                    .put("polylines", polylinesToJson(res.polylines))
                    .put("error", res.error ?: JSONObject.NULL)
            }
            map["trajectories.evalWasmPattern"] = { args ->
                val g = requireTrajectory(args.getString("id"))
                val autoClip = if (hasValue(args, "autoClip")) args.getBoolean("autoClip") else null
                val res = when {
                    hasValue(args, "path") -> {
                        val file = File(args.getString("path"))
                        require(file.isFile) { "Arquivo WASM não encontrado: ${file.path}" }
                        VectorTrajectoryWasmPattern.evaluate(g, file.readBytes(), autoClip)
                    }
                    hasValue(args, "wasmBase64") -> {
                        val (decoded, err) = VectorTrajectoryWasmPattern.decodeBase64(args.getString("wasmBase64"))
                        if (decoded == null) {
                            VectorTrajectoryJsPattern.EvalResult(emptyList(), err ?: "Base64 WASM inválido")
                        } else {
                            VectorTrajectoryWasmPattern.evaluate(g, decoded, autoClip)
                        }
                    }
                    else -> VectorTrajectoryWasmPattern.evaluate(g, null, autoClip)
                }
                JSONObject()
                    .put("polylines", polylinesToJson(res.polylines))
                    .put("error", res.error ?: JSONObject.NULL)
            }
            map["trajectories.rulers"] = {
                JSONArray().also { arr -> engine.rulerTrajectories.forEach { arr.put(it.toJson()) } }
            }
            map["trajectories.addRuler"] = { args ->
                val axis = RulerTrajectoryAxis.valueOf(args.getString("axis").uppercase())
                engine.addRulerTrajectory(axis, args.getDouble("position").toFloat()).toJson()
            }
            map["trajectories.removeRuler"] = { args -> engine.removeRulerTrajectory(args.getString("id")); true }
            map["trajectories.clearRulers"] = { engine.clearRulerTrajectories(); true }
            map["trajectories.nodeUpdate"] = { args ->
                val id = args.getString("id")
                val index = args.getInt("index")
                val patch = args.getJSONObject("patch")
                val subPathIndex = if (hasValue(args, "subPathIndex")) args.getInt("subPathIndex") else -1
                val trajectory = requireTrajectory(id)
                val ok = engine.editVectorTrajectory(id) { g ->
                    val nodes = trajectoryContourNodes(g, subPathIndex)
                    require(index in nodes.indices) { "Índice de nó inválido: $index" }
                    val node = nodes[index]
                    val movedX = hasValue(patch, "x")
                    val movedY = hasValue(patch, "y")
                    val newX = if (movedX) patch.getDouble("x").toFloat() else node.x
                    val newY = if (movedY) patch.getDouble("y").toFloat() else node.y
                    val dx = newX - node.x
                    val dy = newY - node.y
                    val moveHandlesWithNode = patch.optBoolean("moveHandles", true)
                    if (movedX || movedY) {
                        if (moveHandlesWithNode) node.move(dx, dy) else { node.x = newX; node.y = newY }
                    }
                    if (hasValue(patch, "pressure")) node.pressure = patch.getDouble("pressure").toFloat().coerceIn(0.05f, 1f)
                    val movedIn = hasValue(patch, "inX") || hasValue(patch, "inY")
                    val movedOut = hasValue(patch, "outX") || hasValue(patch, "outY")
                    if (hasValue(patch, "inX")) node.inX = patch.getDouble("inX").toFloat()
                    if (hasValue(patch, "inY")) node.inY = patch.getDouble("inY").toFloat()
                    if (hasValue(patch, "outX")) node.outX = patch.getDouble("outX").toFloat()
                    if (hasValue(patch, "outY")) node.outY = patch.getDouble("outY").toFloat()
                    if (hasValue(patch, "type")) {
                        node.type = VectorTrajectoryNodeType.valueOf(patch.getString("type").uppercase())
                    }
                    if (movedIn || movedOut || hasValue(patch, "type")) {
                        val moved = when {
                            movedIn && !movedOut -> 1
                            movedOut && !movedIn -> 2
                            else -> 0
                        }
                        node.balanceHandles(moved)
                    }
                }
                check(ok) { "Trajetória bloqueada para edição de geometria: ${trajectory.id}" }
                trajectory.toJson()
            }
            map["trajectories.nodeInsert"] = { args ->
                val id = args.getString("id")
                val rawIndex = args.getInt("index")
                val node = VectorTrajectoryNode.fromJson(args.getJSONObject("node"))
                val subPathIndex = if (hasValue(args, "subPathIndex")) args.getInt("subPathIndex") else -1
                val trajectory = requireTrajectory(id)
                val ok = engine.editVectorTrajectory(id) { g ->
                    val nodes = trajectoryContourNodes(g, subPathIndex)
                    val insertAt = rawIndex.coerceIn(0, nodes.size)
                    nodes.add(insertAt, node)
                }
                check(ok) { "Trajetória bloqueada para edição de geometria: ${trajectory.id}" }
                trajectory.toJson()
            }
            map["trajectories.nodeRemove"] = { args ->
                val id = args.getString("id")
                val index = args.getInt("index")
                val subPathIndex = if (hasValue(args, "subPathIndex")) args.getInt("subPathIndex") else -1
                val trajectory = requireTrajectory(id)
                val ok = engine.editVectorTrajectory(id) { g ->
                    val nodes = trajectoryContourNodes(g, subPathIndex)
                    require(index in nodes.indices) { "Índice de nó inválido: $index" }
                    val isClosed = if (subPathIndex >= 0) g.subPaths[subPathIndex].closed else g.closed
                    val minNodes = if (isClosed) 3 else 2
                    require(nodes.size > minNodes) { "Contorno precisa de ao menos $minNodes nós" }
                    nodes.removeAt(index)
                }
                check(ok) { "Trajetória bloqueada para edição de geometria: ${trajectory.id}" }
                trajectory.toJson()
            }
            map["trajectories.setClosed"] = { args ->
                val id = args.getString("id")
                val closed = args.getBoolean("closed")
                val trajectory = requireTrajectory(id)
                val ok = engine.editVectorTrajectory(id) { g ->
                    if (closed) require(g.nodes.size >= 3) { "Trajetória fechada precisa de ao menos 3 nós" }
                    g.closed = closed
                }
                check(ok) { "Trajetória bloqueada para edição de geometria: ${trajectory.id}" }
                trajectory.toJson()
            }
            map["trajectories.move"] = { args ->
                val id = args.getString("id")
                val dx = args.getDouble("dx").toFloat()
                val dy = args.getDouble("dy").toFloat()
                val trajectory = requireTrajectory(id)
                val ok = engine.editVectorTrajectory(id) { g ->
                    g.nodes.forEach { it.move(dx, dy) }
                    g.subPaths.forEach { sp -> sp.nodes.forEach { it.move(dx, dy) } }
                }
                check(ok) { "Trajetória bloqueada para edição de geometria: ${trajectory.id}" }
                trajectory.toJson()
            }

            // Raw pixels (straight ARGB integers, matching Bitmap.getPixels / setPixels)
            map["pixels.get"] = { args ->
                val x = args.getInt("x")
                val y = args.getInt("y")
                val layerId = if (hasValue(args, "layerId")) args.getInt("layerId") else null
                colorJson(readPixelRect(x, y, 1, 1, layerId)[0])
            }
            map["pixels.set"] = { args ->
                val x = args.getInt("x")
                val y = args.getInt("y")
                val color = parseColor(args.get("color"))
                val layerId = optLayerId(args, "layerId")
                val blend = args.optBoolean("blend", false)
                writePixelRect(x, y, 1, 1, intArrayOf(color), layerId, blend)
                true
            }
            map["pixels.readRect"] = { args ->
                val x = args.getInt("x")
                val y = args.getInt("y")
                val w = args.getInt("width")
                val h = args.getInt("height")
                val layerId = if (hasValue(args, "layerId")) args.getInt("layerId") else null
                val data = readPixelRect(x, y, w, h, layerId)
                val arr = JSONArray()
                for (px in data) arr.put(px)
                JSONObject()
                    .put("x", x)
                    .put("y", y)
                    .put("width", w)
                    .put("height", h)
                    .put("pixels", arr)
            }
            map["pixels.writeRect"] = { args ->
                val x = args.getInt("x")
                val y = args.getInt("y")
                val w = args.getInt("width")
                val h = args.getInt("height")
                val pixelsArr = args.getJSONArray("pixels")
                val count = Math.multiplyExact(w, h)
                require(count in 1..MAX_PIXEL_RECT) { "Área inválida para escrita de pixels: ${w}x$h (máx $MAX_PIXEL_RECT)" }
                require(pixelsArr.length() == count) { "Esperado $count pixels, recebido ${pixelsArr.length()}" }
                val data = IntArray(count) { i ->
                    when (val raw = pixelsArr.get(i)) {
                        is Number -> raw.toLong().toInt()
                        else -> parseColor(raw)
                    }
                }
                val layerId = optLayerId(args, "layerId")
                val blend = args.optBoolean("blend", false)
                writePixelRect(x, y, w, h, data, layerId, blend)
                true
            }

            // Text (uses host VectorFont directly)
            map["text.fonts"] = { JSONArray(engine.availableTextFonts()) }
            map["text.measure"] = { args ->
                engine.measureTextWidth(
                    text = args.getString("text"),
                    size = args.optDouble("size", 48.0).toFloat(),
                    family = args.optString("family", "sans"),
                    weight = args.optString("weight", "normal"),
                    style = args.optString("style", "normal"),
                ).toDouble()
            }
            map["text.outline"] = { args ->
                val contours = engine.textOutline(
                    text = args.getString("text"),
                    size = args.optDouble("size", 48.0).toFloat(),
                    family = args.optString("family", "sans"),
                    weight = args.optString("weight", "normal"),
                    style = args.optString("style", "normal"),
                )
                JSONArray().also { arr ->
                    contours.forEach { contour ->
                        arr.put(JSONArray().also { c ->
                            contour.forEach { (px, py) -> c.put(JSONArray().put(px.toDouble()).put(py.toDouble())) }
                        })
                    }
                }
            }
            map["text.addTrajectory"] = { args ->
                engine.addTextVectorTrajectory(
                    text = args.getString("text"),
                    size = args.optDouble("size", 48.0).toFloat(),
                    family = args.optString("family", "sans"),
                    weight = args.optString("weight", "normal"),
                    style = args.optString("style", "normal"),
                    x = if (hasValue(args, "x")) args.getDouble("x").toFloat() else engine.width * 0.25f,
                    y = if (hasValue(args, "y")) args.getDouble("y").toFloat() else engine.height * 0.5f,
                )?.toJson()
            }

            // Clipboard
            map["clipboard.hasData"] = { engine.hasSelectionClipboard }
            map["clipboard.copy"] = { engine.copySelectionToClipboard() }
            map["clipboard.cut"] = { engine.cutSelectionToClipboard() }
            map["clipboard.paste"] = { engine.pasteSelectionClipboard() }

            // Layer groups
            map["groups.list"] = {
                JSONArray().also { arr ->
                    engine.rasterLayerGroups.values.forEach { g ->
                        arr.put(
                            JSONObject()
                                .put("id", g.id)
                                .put("name", g.name)
                                .put("collapsed", g.collapsed)
                                .put("visible", g.visible)
                                .put("parentId", g.parentId ?: JSONObject.NULL)
                                .put("layerIds", JSONArray(g.layerIds))
                                .put("childGroupIds", JSONArray(g.childGroupIds))
                                .put("vectorTrajectoryIds", JSONArray(g.vectorTrajectoryIds))
                        )
                    }
                }
            }
            map["groups.create"] = { args ->
                val g = engine.createRasterLayerGroup(if (hasValue(args, "name")) args.getString("name") else null)
                JSONObject().put("id", g.id).put("name", g.name)
            }
            map["groups.rename"] = { args ->
                engine.renameRasterLayerGroup(args.getString("id"), args.getString("name"))
                true
            }
            map["groups.move"] = { args ->
                engine.moveRasterLayerGroup(args.getString("id"), args.getInt("delta"))
                true
            }
            map["groups.moveLayer"] = { args ->
                val groupId = if (hasValue(args, "groupId")) args.getString("groupId") else null
                engine.moveLayerToRasterGroup(args.getInt("layerId"), groupId)
                true
            }
            map["groups.moveTrajectory"] = { args ->
                val groupId = if (hasValue(args, "groupId")) args.getString("groupId") else null
                engine.moveVectorTrajectoryToRasterGroup(args.getString("trajectoryId"), groupId)
                true
            }
            map["groups.nest"] = { args ->
                val parentId = if (hasValue(args, "parentId")) args.getString("parentId") else null
                engine.nestRasterLayerGroup(args.getString("groupId"), parentId)
                true
            }
            map["groups.toggleVisible"] = { args ->
                engine.toggleRasterLayerGroupVisibility(args.getString("id"))
                true
            }
            map["groups.delete"] = { args ->
                engine.deleteRasterLayerGroup(args.getString("id"))
                true
            }

            // Palettes
            map["palettes.list"] = {
                JSONArray().also { arr -> engine.palettes.forEach { arr.put(it.toJson()) } }
            }
            map["palettes.active"] = { engine.getActivePalette()?.toJson() }
            map["palettes.create"] = { args -> engine.createCustomPalette(args.getString("name")).toJson() }
            map["palettes.delete"] = { args -> engine.deletePalette(args.getString("id")) }
            map["palettes.addColor"] = { args ->
                val color = parseColor(args.get("color"))
                val paletteId = if (hasValue(args, "paletteId")) args.getString("paletteId") else null
                if (paletteId != null) engine.addColorToPalette(paletteId, color)
                else engine.addColorToActivePalette(color)
            }
            map["palettes.removeColor"] = { args ->
                val index = args.getInt("index")
                val paletteId = if (hasValue(args, "paletteId")) args.getString("paletteId") else null
                if (paletteId != null) engine.removeColorFromPalette(paletteId, index)
                else engine.removeColorFromActivePalette(index)
            }

            // Presets
            map["presets.list"] = {
                JSONArray().also { arr -> engine.presetCatalog.forEach { arr.put(it.toJson()) } }
            }
            map["presets.exportJson"] = { engine.exportPresetJson() }
            map["presets.importJson"] = { args ->
                val raw = args.get("json")
                val json = if (raw is JSONObject) raw.toString() else raw.toString()
                engine.importPresetJson(json).toJson()
            }
            map["presets.saveCustom"] = { args ->
                engine.saveCurrentPresetAsCustom(
                    args.getString("name"),
                    args.optString("category", "Personalizado"),
                    args.optBoolean("replace", false),
                ).toJson()
            }
            map["presets.deleteCustom"] = { args -> engine.deleteCustomPreset(args.getString("id")) }

            // JS Procedural Brushes (direct C QuickJS engine with TypedArray planes)
            map["jsBrush.list"] = {
                JSONArray().also { arr -> engine.jsBrushCatalog.forEach { arr.put(it.toJson()) } }
            }
            map["jsBrush.save"] = { args ->
                val def = JsProceduralBrushDef(
                    id = args.optString("id").takeIf { it.isNotBlank() } ?: "js_${UUID.randomUUID().toString().take(8)}",
                    title = args.optString("title", "Pincel JS"),
                    code = args.optString("code", DEFAULT_JS_BRUSH_CODE),
                    spacing = args.optDouble("spacing", 0.12).toFloat().coerceIn(0.02f, 1.0f),
                    params = args.optJSONObject("params") ?: JSONObject(),
                )
                check(engine.saveJsBrush(def)) { "Falha ao salvar pincel JS" }
                def.toJson()
            }
            map["jsBrush.select"] = { args -> engine.selectJsBrush(args.getString("id")) }
            map["jsBrush.delete"] = { args -> engine.deleteJsBrush(args.getString("id")) }
            map["jsBrush.preview"] = { args ->
                val id = args.getString("id")
                val def = engine.jsBrushCatalog.firstOrNull { it.id == id }
                    ?: throw IllegalArgumentException("Pincel JS não encontrado: $id")
                val (_, err) = engine.jsBrushRuntime.evaluatePreview(def)
                JSONObject().put("ok", err == null).put("error", err ?: JSONObject.NULL)
            }

            // Embedded wasm3 brushes & filters
            map["wasmBrush.hasBackend"] = { EsenhoNativeBridge.nativeWasmHasBackend() }
            map["wasmBrush.list"] = {
                JSONArray().also { arr -> engine.wasmBrushCatalog.forEach { arr.put(it.toJson()) } }
            }
            map["wasmBrush.inspect"] = { args ->
                val file = File(args.getString("path"))
                require(file.isFile) { "Arquivo WASM não encontrado: ${file.path}" }
                val raw = EsenhoNativeBridge.nativeWasmBrushInspect(file.readBytes()).toString(Charsets.UTF_8)
                val obj = JSONObject(raw)
                if (obj.has("error")) throw IllegalArgumentException(obj.getString("error"))
                obj
            }
            map["wasmBrush.loadFile"] = { args ->
                val file = File(args.getString("path"))
                require(file.isFile) { "Arquivo WASM não encontrado: ${file.path}" }
                val manifest = if (hasValue(args, "manifest")) args.getJSONObject("manifest") else {
                    val sidecar = File(file.parentFile, "${file.nameWithoutExtension}.brush.json")
                    if (sidecar.isFile) JSONObject(sidecar.readText(Charsets.UTF_8)) else null
                }
                val def = engine.loadWasmBrush(file.readBytes(), sourcePath = file.absolutePath, manifestJson = manifest)
                def.toJson()
            }
            map["wasmBrush.select"] = { args -> engine.selectWasmBrush(args.getString("id")) }
            map["wasmBrush.delete"] = { args -> engine.deleteWasmBrush(args.getString("id")) }
            map["wasmBrush.setParam"] = { args ->
                engine.setWasmBrushParam(args.getInt("index"), args.getInt("value"))
            }
            map["wasmBrush.preview"] = { args ->
                val id = args.getString("id")
                val def = engine.wasmBrushCatalog.firstOrNull { it.id == id }
                    ?: throw IllegalArgumentException("Brush WASM não encontrado: $id")
                val (pixels, err) = engine.wasmBrushRuntime.evaluatePreview(def)
                JSONObject()
                    .put("ok", pixels != null && err == null)
                    .put("error", err ?: JSONObject.NULL)
                    .put("width", if (pixels != null) 320 else 0)
                    .put("height", if (pixels != null) 88 else 0)
            }
            map["wasmFilter.inspect"] = { args ->
                val file = File(args.getString("path"))
                require(file.isFile) { "Arquivo WASM não encontrado: ${file.path}" }
                val raw = EsenhoNativeBridge.nativeWasmFilterInspect(file.readBytes()).toString(Charsets.UTF_8)
                val obj = JSONObject(raw)
                if (obj.has("error")) throw IllegalArgumentException(obj.getString("error"))
                obj
            }
            map["wasmFilter.applyFile"] = { args ->
                val file = File(args.getString("path"))
                require(file.isFile) { "Arquivo WASM não encontrado: ${file.path}" }
                val bytes = file.readBytes()
                val infoObj = JSONObject(EsenhoNativeBridge.nativeWasmFilterInspect(bytes).toString(Charsets.UTF_8))
                if (infoObj.has("error")) throw IllegalArgumentException(infoObj.getString("error"))
                val params = infoObj.optJSONArray("params")
                val p1 = if (hasValue(args, "p1")) args.getInt("p1") else params?.optJSONObject(0)?.optInt("default", 0) ?: 0
                val p2 = if (hasValue(args, "p2")) args.getInt("p2") else params?.optJSONObject(1)?.optInt("default", 0) ?: 0
                val err = engine.applyWasmFilter(bytes, p1, p2)
                if (err != null) throw IllegalStateException(err)
                true
            }
            map["wasmPattern.inspect"] = { args ->
                val file = File(args.getString("path"))
                require(file.isFile) { "Arquivo WASM não encontrado: ${file.path}" }
                val obj = VectorTrajectoryWasmPattern.inspect(file.readBytes())
                if (obj.has("error")) throw IllegalArgumentException(obj.getString("error"))
                obj
            }
            map["wasmPattern.applyToTrajectory"] = { args ->
                val g = requireTrajectory(args.getString("id"))
                val file = File(args.getString("path"))
                require(file.isFile) { "Arquivo WASM não encontrado: ${file.path}" }
                val bytes = file.readBytes()
                val info = VectorTrajectoryWasmPattern.inspect(bytes)
                if (info.has("error")) throw IllegalArgumentException(info.getString("error"))
                val label = if (hasValue(args, "name")) args.getString("name") else (
                    info.optString("title").takeIf { it.isNotBlank() }
                        ?: info.optString("id").takeIf { it.isNotBlank() }
                        ?: file.name
                )
                val base = g.fillConfig
                val nextFill = base.copy(
                    pattern = BrushFillPattern.CUSTOM_WASM,
                    spacing = if (hasValue(args, "spacing")) args.getDouble("spacing").toFloat().coerceIn(2f, 200f) else base.spacing,
                    angleDeg = if (hasValue(args, "angleDeg")) args.getDouble("angleDeg").toFloat() else base.angleDeg,
                    overshoot = if (hasValue(args, "overshoot")) args.getDouble("overshoot").toFloat().coerceIn(-20f, 100f) else base.overshoot,
                    jitter = if (hasValue(args, "jitter")) args.getDouble("jitter").toFloat().coerceIn(0f, 1f) else base.jitter,
                    seed = if (hasValue(args, "seed")) args.getInt("seed") else base.seed,
                    autoClip = if (hasValue(args, "autoClip")) args.getBoolean("autoClip") else base.autoClip,
                    customWasmBase64 = VectorTrajectoryWasmPattern.encodeBase64(bytes),
                    customWasmName = label,
                )
                engine.setTrajectoryPaint(g, mode = VectorTrajectoryApplyMode.BRUSH_FILL, fill = nextFill)
                g.toJson()
            }

            // Wet paint physics
            map["water.dry"] = { engine.dryPaintWater(); true }
            map["water.diffuse"] = { args -> engine.diffusePaintWater(args.optInt("steps", 1)); true }

            // Image / Project I/O (supports every format exposed by the app: PNG, JPEG, WEBP, .esenho)
            map["io.savePng"] = { args -> exportCompositeImage(args.getString("path"), "PNG", 100) }
            map["io.exportImage"] = { args ->
                val format = args.optString("format", "PNG")
                val quality = if (hasValue(args, "quality")) args.getInt("quality") else defaultQuality(format)
                exportCompositeImage(args.getString("path"), format, quality)
            }
            map["io.saveLayerPng"] = { args -> exportLayerImage(args.getString("path"), optLayerId(args), "PNG", 100) }
            map["io.exportLayer"] = { args ->
                val format = args.optString("format", "PNG")
                val quality = if (hasValue(args, "quality")) args.getInt("quality") else defaultQuality(format)
                exportLayerImage(args.getString("path"), optLayerId(args, "layerId"), format, quality)
            }
            map["io.loadImageToLayer"] = { args ->
                val file = File(args.getString("path"))
                require(file.isFile) { "Arquivo não encontrado: ${file.path}" }
                val bitmap = checkNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "Falha ao decodificar imagem" }
                try {
                    engine.importImageToLayer(bitmap, args.optBoolean("addNewLayer", true))
                } finally {
                    bitmap.recycle()
                }
            }
            map["io.exportTrajectoriesSvg"] = { args ->
                val selectedOnly = args.optBoolean("selectedOnly", false)
                val result = VectorTrajectorySvgExporter.export(
                    engine,
                    VectorTrajectorySvgExporter.ExportOptions(selectedOnly = selectedOnly),
                )
                val file = resolveOutputFile(args.getString("path"))
                FileOutputStream(file).use { out -> out.write(result.svg.toByteArray(Charsets.UTF_8)) }
                JSONObject()
                    .put("path", file.absolutePath)
                    .put("trajectoryCount", result.trajectoryCount)
                    .put("skippedCount", result.skippedCount)
            }
            map["trajectories.toSvg"] = { args ->
                val selectedOnly = args.optBoolean("selectedOnly", false)
                val result = VectorTrajectorySvgExporter.export(
                    engine,
                    VectorTrajectorySvgExporter.ExportOptions(selectedOnly = selectedOnly),
                )
                JSONObject()
                    .put("svg", result.svg)
                    .put("trajectoryCount", result.trajectoryCount)
                    .put("skippedCount", result.skippedCount)
            }
            map["io.saveProject"] = { args ->
                val file = resolveOutputFile(args.getString("path"))
                FileOutputStream(file).use { out -> EsenhoProjectIO.save(engine, out) }
                file.absolutePath
            }
            map["io.loadProject"] = { args ->
                val file = File(args.getString("path"))
                require(file.isFile) { "Arquivo não encontrado: ${file.path}" }
                file.inputStream().use { input -> EsenhoProjectIO.load(engine, input) }
                canvasInfoJson()
            }

            return map
        }

        private data class StrokeSample(val x: Float, val y: Float, val pressure: Float, val tiltX: Int, val tiltY: Int)

        private fun performStroke(pts: List<StrokeSample>, opts: JSONObject) {
            require(pts.isNotEmpty()) { "Traço precisa de ao menos 1 ponto" }
            val prevColor = engine.currentColor
            val prevTool = engine.currentTool
            if (hasValue(opts, "color")) engine.currentColor = parseColor(opts.get("color"))
            if (hasValue(opts, "tool")) {
                engine.currentTool = parseToolMode(opts.getString("tool"))
            } else if (opts.optBoolean("eraser", false)) {
                engine.currentTool = ToolMode.ERASER
            }
            try {
                val first = pts.first()
                engine.onTouchDown(first.x, first.y, first.pressure, first.tiltX, first.tiltY)
                for (i in 1 until pts.size) {
                    val p = pts[i]
                    engine.onTouchMove(p.x, p.y, p.pressure, p.tiltX, p.tiltY)
                }
                val last = pts.last()
                engine.onTouchUp(last.x, last.y, 0f, last.tiltX, last.tiltY)
                if (engine.selectedWasmBrush != null) {
                    engine.wasmBrushRuntime.error?.let { throw IllegalStateException(it) }
                }
            } finally {
                engine.currentColor = prevColor
                engine.currentTool = prevTool
            }
        }

        private fun configureNewTrajectory(trajectory: VectorTrajectoryObject, args: JSONObject) {
            if (hasValue(args, "mode")) trajectory.applyMode = parseTrajectoryMode(args.getString("mode"))
            if (hasValue(args, "fill")) trajectory.fillConfig = VectorTrajectoryFillConfig.fromJson(args.getJSONObject("fill"))
            if (hasValue(args, "appearance")) trajectory.appearance = TrajectoryAppearance.fromJson(args.getJSONObject("appearance"))
            if (trajectory.applyMode == VectorTrajectoryApplyMode.BRUSH_FILL && trajectory.fillConfig.pattern == BrushFillPattern.CUSTOM_JS &&
                trajectory.fillConfig.customScript.isBlank()) {
                trajectory.fillConfig = trajectory.fillConfig.copy(customScript = DEFAULT_CUSTOM_PATTERN_JS)
            }
        }

        private fun stateJson(): JSONObject = JSONObject()
            .put("canvas", canvasInfoJson())
            .put("brush", brushInfoJson())
            .put("selection", selectionInfoJson())
            .put("transform", transformInfoJson())
            .put("canUndo", engine.canUndo)
            .put("canRedo", engine.canRedo)
            .put("layerCount", engine.layers.size)
            .put("trajectoryCount", engine.vectorTrajectories.size)
            .put("filterCount", engine.filterCatalog.size)
            .put("brushCount", engine.brushCatalog.size)
            .put("presetCount", engine.presetCatalog.size)

        private fun canvasInfoJson(): JSONObject = JSONObject()
            .put("width", engine.width)
            .put("height", engine.height)
            .put("activeLayer", engine.activeLayerIndex)
            .put("surface", engine.drawingSurface)
            .put("surfaceName", engine.surfaceNames.getOrNull(engine.drawingSurface) ?: "")

        private fun layerJson(id: Int): JSONObject {
            val layer = engine.layers.firstOrNull { it.id == id }
                ?: throw IllegalArgumentException("Camada não encontrada: $id")
            return JSONObject()
                .put("id", layer.id)
                .put("name", layer.name)
                .put("opacity", layer.opacity)
                .put("visible", layer.visible)
                .put("blendMode", layer.blendMode.name)
                .put("alphaLock", layer.alphaLock)
                .put("clipping", layer.clipping)
        }

        private fun brushInfoJson(): JSONObject = JSONObject()
            .put("id", engine.activeBrushId ?: JSONObject.NULL)
            .put("name", engine.activeBrushDisplayName)
            .put("tool", engine.currentTool.name)
            .put("size", engine.brushSize.toDouble())
            .put("opacity", engine.brushOpacity.toDouble())
            .put("hardness", engine.brushHardness)
            .put("smooth", engine.brushSmooth)
            .put("symmetry", engine.symmetryMode.name)
            .put("color", colorJson(engine.currentColor))

        private fun selectionInfoJson(): JSONObject {
            val b = engine.selectionBounds
            return JSONObject()
                .put("active", engine.selectionActive)
                .put("hasMask", engine.selectionHasMask)
                .put(
                    "bounds",
                    if (b == null) JSONObject.NULL
                    else JSONObject()
                        .put("x", b.left)
                        .put("y", b.top)
                        .put("w", b.right - b.left)
                        .put("h", b.bottom - b.top)
                )
        }

        private fun transformInfoJson(): JSONObject {
            val st = engine.transformState
            if (st == null) return JSONObject().put("active", false)
            return JSONObject()
                .put("active", true)
                .put("mode", st.mode.name)
                .put("interpolation", st.interpolation.name)
                .put("lockAspect", st.lockAspect)
                .put("canUndo", st.canUndo)
                .put("canRedo", st.canRedo)
                .put("dstPts", JSONArray().also { arr -> st.dstPts.forEach { arr.put(it.toDouble()) } })
        }

        private fun optLayerId(args: JSONObject, key: String = "id"): Int =
            if (hasValue(args, key)) args.getInt(key) else engine.activeLayerIndex

        private fun trajectoryContourNodes(g: VectorTrajectoryObject, subPathIndex: Int): MutableList<VectorTrajectoryNode> =
            if (subPathIndex < 0) g.nodes
            else {
                require(subPathIndex in g.subPaths.indices) { "Subpath inválido: $subPathIndex" }
                g.subPaths[subPathIndex].nodes
            }

        private fun readPixelRect(x: Int, y: Int, w: Int, h: Int, layerId: Int?): IntArray {
            val count = Math.multiplyExact(w, h)
            require(count in 1..MAX_PIXEL_RECT) { "Área inválida para leitura de pixels: ${w}x$h (máx $MAX_PIXEL_RECT)" }
            require(x >= 0 && y >= 0 && x + w <= engine.width && y + h <= engine.height) {
                "Área fora do canvas (${engine.width}x${engine.height})"
            }
            val out = IntArray(count)
            if (layerId == null) {
                val composite = checkNotNull(engine.getRenderBitmap(1f)) { "Canvas indisponível" }
                composite.getPixels(out, 0, w, x, y, w, h)
            } else {
                val bitmap = Bitmap.createBitmap(engine.width, engine.height, Bitmap.Config.ARGB_8888)
                try {
                    check(EsenhoNativeBridge.nativeLayerGetBitmap(layerId, bitmap)) { "Falha ao ler camada $layerId" }
                    bitmap.getPixels(out, 0, w, x, y, w, h)
                } finally {
                    bitmap.recycle()
                }
            }
            return out
        }

        private fun writePixelRect(x: Int, y: Int, w: Int, h: Int, pixels: IntArray, layerId: Int, blend: Boolean) {
            require(w > 0 && h > 0 && x >= 0 && y >= 0 && x + w <= engine.width && y + h <= engine.height) {
                "Área fora do canvas (${engine.width}x${engine.height})"
            }
            EsenhoNativeBridge.nativePushUndo()
            if (blend) {
                val patch = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                try {
                    patch.setPixels(pixels, 0, w, 0, 0, w, h)
                    EsenhoNativeBridge.nativeLayerDrawBitmap(layerId, patch, x, y, w, h)
                } finally {
                    patch.recycle()
                }
            } else {
                val full = Bitmap.createBitmap(engine.width, engine.height, Bitmap.Config.ARGB_8888)
                try {
                    check(EsenhoNativeBridge.nativeLayerGetBitmap(layerId, full)) { "Falha ao ler camada $layerId" }
                    full.setPixels(pixels, 0, w, x, y, w, h)
                    EsenhoNativeBridge.nativeLayerClear(layerId)
                    EsenhoNativeBridge.nativeLayerDrawBitmap(layerId, full, 0, 0, engine.width, engine.height)
                } finally {
                    full.recycle()
                }
            }
        }

        private fun defaultQuality(format: String): Int =
            if (format.equals("PNG", ignoreCase = true)) 100 else 95

        private fun parseCompressFormat(raw: String): Bitmap.CompressFormat = when (raw.uppercase()) {
            "PNG" -> Bitmap.CompressFormat.PNG
            "JPEG", "JPG" -> Bitmap.CompressFormat.JPEG
            "WEBP" -> Bitmap.CompressFormat.WEBP
            else -> throw IllegalArgumentException("Formato de exportação não suportado pelo app: $raw (use PNG, JPEG ou WEBP)")
        }

        private fun exportCompositeImage(path: String, formatName: String, quality: Int): String {
            val file = resolveOutputFile(path)
            val format = parseCompressFormat(formatName)
            val bitmap = checkNotNull(engine.getRenderBitmap(1f)) { "Canvas indisponível" }
            FileOutputStream(file).use { out ->
                check(bitmap.compress(format, quality.coerceIn(0, 100), out)) { "Falha ao salvar $formatName" }
            }
            return file.absolutePath
        }

        private fun exportLayerImage(path: String, layerId: Int, formatName: String, quality: Int): String {
            val file = resolveOutputFile(path)
            val format = parseCompressFormat(formatName)
            val bitmap = Bitmap.createBitmap(engine.width, engine.height, Bitmap.Config.ARGB_8888)
            try {
                check(EsenhoNativeBridge.nativeLayerGetBitmap(layerId, bitmap)) { "Falha ao ler camada $layerId" }
                FileOutputStream(file).use { out ->
                    check(bitmap.compress(format, quality.coerceIn(0, 100), out)) { "Falha ao salvar $formatName" }
                }
                return file.absolutePath
            } finally {
                bitmap.recycle()
            }
        }

        private fun requireTransform(): TransformState =
            engine.transformState ?: throw IllegalStateException("Transformação não está ativa")

        private fun requireTrajectory(id: String): VectorTrajectoryObject =
            engine.vectorTrajectories.firstOrNull { it.id == id }
                ?: throw IllegalArgumentException("Trajetória não encontrada: $id")

        private fun resolveOutputFile(path: String): File {
            val file = File(path)
            file.parentFile?.mkdirs()
            return file
        }

        private fun hasValue(obj: JSONObject, key: String): Boolean = obj.has(key) && !obj.isNull(key)

        private fun colorJson(argb: Int): JSONObject {
            val a = Color.alpha(argb)
            val r = Color.red(argb)
            val g = Color.green(argb)
            val b = Color.blue(argb)
            return JSONObject()
                .put("argb", argb)
                .put("hex", String.format("#%02X%02X%02X%02X", a, r, g, b))
                .put("r", r)
                .put("g", g)
                .put("b", b)
                .put("a", a)
        }

        private fun toNativeColor(color: Int): Int {
            val a = (color ushr 24) and 0xFF
            val r = (color ushr 16) and 0xFF
            val g = (color ushr 8) and 0xFF
            val b = color and 0xFF
            return (a shl 24) or (b shl 16) or (g shl 8) or r
        }

        private fun parseColor(raw: Any): Int = when (raw) {
            is Number -> raw.toLong().toInt()
            is String -> engine.parseColorHex(raw)
            is JSONObject -> Color.argb(
                raw.optInt("a", 255).coerceIn(0, 255),
                raw.getInt("r").coerceIn(0, 255),
                raw.getInt("g").coerceIn(0, 255),
                raw.getInt("b").coerceIn(0, 255),
            )
            else -> throw IllegalArgumentException("Cor inválida: $raw")
        }

        private fun parseStrokePoints(arr: JSONArray): List<StrokeSample> =
            List(arr.length()) { i ->
                when (val item = arr.get(i)) {
                    is JSONArray -> StrokeSample(
                        x = item.getDouble(0).toFloat(),
                        y = item.getDouble(1).toFloat(),
                        pressure = if (item.length() > 2) item.getDouble(2).toFloat() else 0.85f,
                        tiltX = if (item.length() > 3) item.getInt(3) else 0,
                        tiltY = if (item.length() > 4) item.getInt(4) else 0,
                    )
                    is JSONObject -> StrokeSample(
                        x = item.getDouble("x").toFloat(),
                        y = item.getDouble("y").toFloat(),
                        pressure = item.optDouble("pressure", 0.85).toFloat(),
                        tiltX = item.optInt("tiltX", 0),
                        tiltY = item.optInt("tiltY", 0),
                    )
                    else -> throw IllegalArgumentException("Ponto inválido no índice $i")
                }
            }

        private fun parseIntPoints(arr: JSONArray): List<Pair<Int, Int>> =
            List(arr.length()) { i ->
                when (val item = arr.get(i)) {
                    is JSONArray -> item.getInt(0) to item.getInt(1)
                    is JSONObject -> item.getInt("x") to item.getInt("y")
                    else -> throw IllegalArgumentException("Ponto inválido no índice $i")
                }
            }

        private fun parseBlendMode(raw: Any): LayerBlendMode = when (raw) {
            is Number -> LayerBlendMode.values().firstOrNull { it.id == raw.toInt() }
                ?: throw IllegalArgumentException("Blend mode inválido: $raw")
            is String -> LayerBlendMode.values().firstOrNull { it.name.equals(raw, ignoreCase = true) }
                ?: throw IllegalArgumentException("Blend mode inválido: $raw")
            else -> throw IllegalArgumentException("Blend mode inválido: $raw")
        }

        private fun parseSelectionOp(raw: Any?, fallback: SelectionOp = engine.selectionOp): SelectionOp = when (raw) {
            null, JSONObject.NULL -> fallback
            is Number -> SelectionOp.values().firstOrNull { it.id == raw.toInt() }
                ?: throw IllegalArgumentException("Operação de seleção inválida: $raw")
            is String -> SelectionOp.values().firstOrNull { it.name.equals(raw, ignoreCase = true) }
                ?: throw IllegalArgumentException("Operação de seleção inválida: $raw")
            else -> throw IllegalArgumentException("Operação de seleção inválida: $raw")
        }

        private fun parseSymmetry(raw: Any): SymmetryMode = when (raw) {
            is Number -> SymmetryMode.values().firstOrNull { it.id == raw.toInt() }
                ?: throw IllegalArgumentException("Simetria inválida: $raw")
            is String -> SymmetryMode.values().firstOrNull { it.name.equals(raw, ignoreCase = true) }
                ?: throw IllegalArgumentException("Simetria inválida: $raw")
            else -> throw IllegalArgumentException("Simetria inválida: $raw")
        }

        private fun parseToolMode(raw: String): ToolMode =
            ToolMode.values().firstOrNull { it.name.equals(raw, ignoreCase = true) }
                ?: throw IllegalArgumentException("Ferramenta inválida: $raw")

        private fun parseTransformMode(raw: String): TransformState.Mode =
            TransformState.Mode.values().firstOrNull { it.name.equals(raw, ignoreCase = true) }
                ?: throw IllegalArgumentException("Modo de transformação inválido: $raw")

        private fun parseTransformInterp(raw: String): TransformState.Interpolation =
            TransformState.Interpolation.values().firstOrNull { it.name.equals(raw, ignoreCase = true) }
                ?: throw IllegalArgumentException("Interpolação inválida: $raw")

        private fun parseTrajectoryMode(raw: String): VectorTrajectoryApplyMode =
            VectorTrajectoryApplyMode.values().firstOrNull { it.name.equals(raw, ignoreCase = true) }
                ?: throw IllegalArgumentException("Modo de trajetória inválido: $raw")

        private fun parseBooleanOp(raw: String): VectorTrajectoryBooleanOp =
            VectorTrajectoryBooleanOp.values().firstOrNull { it.name.equals(raw, ignoreCase = true) }
                ?: throw IllegalArgumentException("Operação booleana inválida: $raw")

        private fun polylinesToJson(lines: List<List<VectorTrajectoryApplicator.StrokePoint>>): JSONArray =
            JSONArray().also { arr ->
                lines.forEach { line ->
                    arr.put(JSONArray().also { l ->
                        line.forEach { pt ->
                            l.put(JSONArray().put(pt.x.toDouble()).put(pt.y.toDouble()).put(pt.pressure.toDouble()))
                        }
                    })
                }
            }
    }
}
