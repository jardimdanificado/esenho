package app.esenho.desktop

import app.esenho.desktop.graphics.Color
import app.esenho.nativeengine.*
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry

/** Exercises the shared editor/project IO through the real desktop JNI library. */
internal fun strokeObjectsTest(engine: EsenhoEngine) {
    engine.createDocument(128, 96, Color.TRANSPARENT)
    engine.setEditableStrokes(true)
    engine.currentTool = ToolMode.BRUSH
    engine.selectPreset(engine.presetCatalog.first { it.id == "pencil" })
    engine.brushSize = 14f
    fun paint(y: Float) {
        engine.onTouchDown(10f, y, .7f)
        for (x in 20..110 step 10) engine.onTouchMove(x.toFloat(), y, .7f)
        engine.onTouchUp(115f, y, .7f)
    }
    paint(30f); paint(40f); paint(50f)
    check(engine.recordedStrokes().size == 3 && engine.recordedStrokes().all { it.flags == 0 })
    val output = ByteArrayOutputStream().also { EsenhoProjectIO.save(engine, it) }.toByteArray()
    fun rewriteArchive(archive: ByteArray = output, change: (String, ByteArray) -> ByteArray?): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            ZipInputStream(archive.inputStream()).use { input ->
                while (true) {
                    val entry = input.nextEntry ?: break
                    val bytes = change(entry.name, input.readBytes()) ?: continue
                    zip.putNextEntry(ZipEntry(entry.name))
                    zip.write(bytes)
                    zip.closeEntry()
                }
            }
        }
        return out.toByteArray()
    }
    fun pixels(): ByteArray = ByteArrayOutputStream().also { out ->
        val bitmap = app.esenho.desktop.graphics.Bitmap.createBitmap(128, 96, app.esenho.desktop.graphics.Bitmap.Config.ARGB_8888)
        check(EsenhoNativeBridge.nativeLayerGetBitmap(engine.activeLayerIndex, bitmap))
        bitmap.compress(app.esenho.desktop.graphics.Bitmap.CompressFormat.PNG, 100, out)
        bitmap.recycle()
    }.toByteArray()
    engine.selectedStrokeIndex = engine.recordedStrokes()[1].index
    check(engine.editSelectedStroke(remove = true))
    val deleted = pixels()
    EsenhoProjectIO.load(engine, output.inputStream())
    check(engine.editableStrokes && engine.recordedStrokes().size == 3)
    engine.selectedStrokeIndex = engine.recordedStrokes()[1].index
    check(engine.editSelectedStroke(remove = true) && pixels().contentEquals(deleted))
    check(engine.undo() && engine.recordedStrokes().size == 3)
    engine.selectedStrokeIndex = engine.recordedStrokes()[1].index
    check(engine.editSelectedStroke(dx = 5f, dy = -3f))
    val moved = pixels()
    check(engine.undo() && engine.redo() && pixels().contentEquals(moved))
    // Editable stroke recording is a document invariant, including legacy OFF requests.
    val beforeFlatten = pixels()
    engine.setEditableStrokes(false, persistDefault = true)
    check(engine.editableStrokes && engine.recordedStrokes().size == 3 && pixels().contentEquals(beforeFlatten))
    val flattened = ByteArrayOutputStream().also { EsenhoProjectIO.save(engine, it) }.toByteArray()
    EsenhoProjectIO.load(engine, flattened.inputStream())
    check(engine.editableStrokes && engine.recordedStrokes().size == 3 && pixels().contentEquals(beforeFlatten))
    engine.createDocument(128, 96)
    check(engine.editableStrokes)
    engine.setEditableStrokes(true, persistDefault = true)

    // A future/invalid object payload retains the exact pixel cache.
    EsenhoProjectIO.load(engine, output.inputStream())
    val intact = pixels()
    val unsupported = rewriteArchive { name, bytes ->
        if (name.startsWith("strokes/")) bytes.copyOf().also { it[4] = 99 } else bytes
    }
    EsenhoProjectIO.load(engine, unsupported.inputStream())
    check(engine.recordedStrokes().isEmpty() && pixels().contentEquals(intact))
    check(engine.strokeObjectsLoadWarning != null)

    // Each layer persists its editable log and the raster/material base checkpoint.
    var flattenedPayloads = 0
    ZipInputStream(flattened.inputStream()).use { zip ->
        while (true) {
            val entry = zip.nextEntry ?: break
            if (entry.name.startsWith("strokes/")) {
                val payload = zip.readBytes()
                check(payload.size >= 8 && payload.copyOfRange(0, 4).contentEquals("EESO".toByteArray()) && payload[4].toInt() == 3) {
                    "strokeObjectsTest: invalid flattened checkpoint in ${entry.name}"
                }
                flattenedPayloads++
            }
        }
    }
    check(flattenedPayloads == engine.layers.size) { "strokeObjectsTest: missing per-layer flattened checkpoints" }
    EsenhoProjectIO.load(engine, flattened.inputStream())
    check(engine.editableStrokes && engine.recordedStrokes().size == 3 && pixels().contentEquals(beforeFlatten)) {
        "strokeObjectsTest: checkpoint lost editable objects or changed pixels"
    }

    // Existing format-10 readers/writers have no object field or payloads.
    val oldArchive = rewriteArchive { name, bytes ->
        when {
            name.startsWith("strokes/") -> null
            name == "project.json" -> org.json.JSONObject(bytes.toString(Charsets.UTF_8)).apply {
                put("format", 10)
                remove("editableStrokes")
                val layers = getJSONArray("layers")
                repeat(layers.length()) { i -> layers.getJSONObject(i).apply {
                    remove("strokeObjectsVersion"); remove("strokeObjectsFlattened")
                } }
            }.toString().toByteArray()
            else -> bytes
        }
    }
    EsenhoProjectIO.load(engine, oldArchive.inputStream())
    check(engine.editableStrokes && engine.recordedStrokes().isEmpty() && pixels().contentEquals(intact))
    check(engine.strokeObjectsLoadWarning == null)
    // Node edits repaint the same recorded object; appearance and dynamics stay per stroke.
    EsenhoProjectIO.load(engine, output.inputStream())
    engine.selectedStrokeIndex = engine.recordedStrokes()[1].index
    check(engine.modifySelectedStroke(EsenhoEngine.StrokeEdit.NODE, 5f, -8f, node = 4))
    val nodeMoved = pixels()
    check(!nodeMoved.contentEquals(intact))
    check(engine.undo() && pixels().contentEquals(intact))
    check(engine.redo() && pixels().contentEquals(nodeMoved))
    engine.selectedStrokeIndex = engine.recordedStrokes()[1].index
    val sourceIndex = engine.selectedStrokeIndex!!
    val originalSamples = engine.selectedStrokeSamples!!.copyOf()
    // Native brush strokes acquire curve metadata when opened in the node editor.
    val originalStroke = checkNotNull(engine.ensureEditableStroke(sourceIndex)).deepCopy()
    check(engine.selectedStroke()?.id == originalStroke.id &&
        engine.recordedStrokes().single { it.index == sourceIndex }.objectId == originalStroke.id)
    check(engine.recordedStrokes().size == 3 && pixels().contentEquals(nodeMoved) &&
        engine.selectedStrokeSamples!!.contentEquals(originalSamples)) {
        "strokeObjectsTest: attaching curve metadata changed the recorded ink"
    }
    check(engine.modifySelectedStroke(EsenhoEngine.StrokeEdit.NODE, 3f, 2f, node = 4))
    val movedNodes = originalStroke.nodes.mapIndexed { i, n -> n.copy().apply { if (i == 4) move(3f, 2f) } }
    check(engine.selectedStroke()!!.nodes == movedNodes) { "strokeObjectsTest: moved the wrong editable anchor" }
    check(engine.selectedStrokeSamples!!.asList().chunked(4).any { it[0] == movedNodes[4].x && it[1] == movedNodes[4].y }) {
        "strokeObjectsTest: resampled native path lost the moved anchor"
    }
    check(!engine.selectedStrokeSamples!!.contentEquals(originalSamples))
    check(!pixels().contentEquals(nodeMoved) && engine.recordedStrokes().size == 3)
    check(engine.undo() && pixels().contentEquals(nodeMoved))
    engine.selectedStrokeIndex = sourceIndex
    engine.selectPreset(engine.presetCatalog.first { it.id == "pencil" })
    engine.currentColor = 0xff265ad3.toInt()
    val stroke = checkNotNull(engine.selectedStroke())
    val retainedAppearance = checkNotNull(stroke.appearance)
    check(engine.editStroke(stroke.id) { target ->
        target.stroke = target.stroke!!.let { it.copy(settings = it.settings.copy(
            dynamics = StrokeInputDynamics(pressure = StrokeInputPressure.FIXED, fixed = .4f))) }
    })
    engine.strokeInputDynamics = StrokeDynamics(pressure = StrokePressure.FIXED, fixed = .9f)
    check(engine.recordedStrokes().all { !it.legacy })
    check(engine.selectedStroke()!!.appearance == retainedAppearance) { "strokeObjectsTest: dynamics edit replaced retained appearance" }
    check(engine.recordedStrokes().single { it.index == sourceIndex }.color == retainedAppearance.color) {
        "strokeObjectsTest: native stroke lost retained color"
    }
    val repainted = pixels()
    check(!repainted.contentEquals(nodeMoved))
    val repaintedSamples = checkNotNull(EsenhoNativeBridge.nativeStrokeObjectSamples(sourceIndex))
    check(repaintedSamples.isNotEmpty() && repaintedSamples.filterIndexed { i,_ -> i%4==2 }
        .all { kotlin.math.abs(it-.4f)<.002f }) {
        "strokeObjectsTest: native stroke lost its fixed pressure"
    }
    check(engine.undo() && pixels().contentEquals(nodeMoved))
    check(engine.redo() && pixels().contentEquals(repainted))
    engine.selectedStrokeIndex = sourceIndex
    val strokeZip = ByteArrayOutputStream().also { EsenhoProjectIO.save(engine, it) }.toByteArray()
    EsenhoProjectIO.load(engine, strokeZip.inputStream())
    check(engine.recordedStrokes().size == 3 && pixels().contentEquals(repainted))
    ZipInputStream(strokeZip.inputStream()).use { zip ->
        while (true) {
            val entry = zip.nextEntry ?: break
            val bytes = zip.readBytes()
            if (entry.name == "project.json") {
                val json = org.json.JSONObject(bytes.toString(Charsets.UTF_8))
                check(json.getInt("format") == 12)
                val layers = json.getJSONArray("layers")
                repeat(layers.length()) { check(layers.getJSONObject(it).getString("pixelEncoding") == "rgba8-straight") }
                check(listOf("vectorGuides", "guides", "rulerGuides", "guideSnapConfig", "selectedVectorGuideId").none { json.has(it) })
                val groups = json.getJSONArray("rasterGroups")
                repeat(groups.length()) { check(!groups.getJSONObject(it).has("vectorGuideIds")) }
            }
        }
    }
    // A format-10 compound path remains one editable object with both contours.
    val oldWithPaths = rewriteArchive { name, bytes ->
        if (name == "project.json") org.json.JSONObject(bytes.toString(Charsets.UTF_8)).apply {
            put("format",10)
            put("vectorGuides", org.json.JSONArray("""[{"id":"old-curve","name":"Guia antiga","closed":false,
                "nodes":[{"x":10,"y":10,"outX":10,"outY":50,"pressure":0.2},{"x":100,"y":10,"inX":100,"inY":50,"pressure":0.8}],
                "subPaths":[{"closed":false,"nodes":[{"x":20,"y":60},{"x":100,"y":60}]}],"applyMode":"LENS_FILTER"}]"""))
        }.toString().toByteArray() else bytes
    }
    EsenhoProjectIO.load(engine, oldWithPaths.inputStream())
    check(engine.recordedStrokes().size == 4)
    check(engine.recordedStrokes().all { !it.legacy } && !pixels().contentEquals(intact))
    val migrated = engine.editableStrokeObjects.single { it.id == "old-curve" }
    val migratedPixels = pixels()
    val migratedCurve = migrated.toJson().toString()
    check(migrated.let {
        it.id == "old-curve" && it.nodes.size == 2 && it.nodes.first().outY == 50f && it.nodes.last().inY == 50f &&
            it.subPaths.single().nodes.map { n -> n.x to n.y } == listOf(20f to 60f, 100f to 60f) &&
            it.applyMode == StrokeOperation.STROKE
    }) { "strokeObjectsTest: migration lost compound geometry or lens settings" }
    val curve = engine.recordedStrokes().single { it.objectId == "old-curve" }
    val samples = EsenhoNativeBridge.nativeStrokeObjectSamples(curve.index)!!
    check(samples.filterIndexed { i,_ -> i%4==1 }.max() > 30f)
    val migratedZip = ByteArrayOutputStream().also { EsenhoProjectIO.save(engine, it) }.toByteArray()
    EsenhoProjectIO.load(engine,migratedZip.inputStream())
    check(engine.recordedStrokes().size == 4 && engine.recordedStrokes().all { !it.legacy } && pixels().contentEquals(migratedPixels))
    check(engine.editableStrokeObjects.single { it.id == "old-curve" }.toJson().toString() == migratedCurve) { "strokeObjectsTest: reload changed compound metadata" }
    // Pre-vector formats: polyline contours and ruler positions migrate as well.
    val ancient = rewriteArchive(oldArchive) { name,bytes ->
        if(name=="project.json") org.json.JSONObject(bytes.toString(Charsets.UTF_8)).apply {
            put("format",6)
            put("guides",org.json.JSONArray("""[{"type":"LINE","paths":[[[10,20],[110,20]]]}]"""))
            put("rulerGuides",org.json.JSONArray("""[{"axis":"VERTICAL","position":64}]"""))
        }.toString().toByteArray() else bytes
    }
    EsenhoProjectIO.load(engine,ancient.inputStream())
    check(engine.recordedStrokes().size==2 && engine.recordedStrokes().all { !it.legacy })
    check(!pixels().contentEquals(intact))
    // Every shape tool completes directly into one inked stroke, then edits that object in place.
    for (tool in listOf(StrokeTool.LINE, StrokeTool.RECT, StrokeTool.ELLIPSE, StrokeTool.POLYGON, StrokeTool.STAR)) {
        engine.createDocument(128, 96, Color.TRANSPARENT)
        engine.selectPreset(engine.presetCatalog.first { it.id == "pencil" })
        engine.currentColor = 0xff2357bd.toInt()
        engine.brushSize = 7f
        engine.strokeSnapConfig.snapEnabled = false
        val blankPixels = pixels()
        val ctrl = engine.strokeController
        ctrl.tool = tool
        ctrl.onDown(64f, 48f, .7f, 1f)
        ctrl.onMove(90f, 68f, .7f)
        check(engine.recordedStrokes().isEmpty()) { "$tool persisted a separate construction object" }
        ctrl.onUp(90f, 68f, .7f)
        val shape = engine.editableStrokeObjects.single()
        val row = engine.recordedStrokes().single()
        val shapeStyle = checkNotNull(shape.appearance)
        check(row.objectId == shape.id && row.color == engine.currentColor && shapeStyle.color == engine.currentColor)
        check(!pixels().contentEquals(blankPixels)) { "$tool created an object without painting it" }
        val paintedShape = pixels()
        val identity = shape.id
        // Drawing defaults stay independent after leaving object editing.
        // In shape/edit mode, changing color now intentionally recolors the selection.
        ctrl.tool = StrokeTool.NONE
        engine.currentColor = 0xffdd8041.toInt()
        check(engine.editStroke(identity) { it.nodes.first().move(5f, -6f) })
        val editedShape = pixels()
        check(engine.recordedStrokes().single().objectId == identity && !editedShape.contentEquals(paintedShape))
        check(engine.editableStrokeObjects.single().appearance == shapeStyle)
        check(engine.undo() && pixels().contentEquals(paintedShape))
        check(engine.redo() && pixels().contentEquals(editedShape))
        ctrl.tool = StrokeTool.NONE
    }
    println("Stroke objects: archive/checkpoints, compound migration, direct shape tools/ink, anchor edits, retained dynamics/appearance and history passed")
}
