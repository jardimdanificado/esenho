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
    fun rewriteArchive(change: (String, ByteArray) -> ByteArray?): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            ZipInputStream(output.inputStream()).use { input ->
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
    val beforeFlatten = pixels()
    engine.setEditableStrokes(false, persistDefault = true)
    check(engine.recordedStrokes().isEmpty() && pixels().contentEquals(beforeFlatten))
    val flattened = ByteArrayOutputStream().also { EsenhoProjectIO.save(engine, it) }.toByteArray()
    EsenhoProjectIO.load(engine, flattened.inputStream())
    check(!engine.editableStrokes && engine.recordedStrokes().isEmpty() && pixels().contentEquals(beforeFlatten))
    engine.createDocument(128, 96)
    check(!engine.editableStrokes) // workspace default survives a new document
    engine.setEditableStrokes(true, persistDefault = true)

    // A future/invalid object payload falls back to the exact PNG cache.
    EsenhoProjectIO.load(engine, output.inputStream())
    val intact = pixels()
    val unsupported = rewriteArchive { name, bytes ->
        if (name.startsWith("strokes/")) bytes.copyOf().also { it[4] = 99 } else bytes
    }
    EsenhoProjectIO.load(engine, unsupported.inputStream())
    check(engine.recordedStrokes().isEmpty() && pixels().contentEquals(intact))
    check(engine.strokeObjectsLoadWarning != null)

    // No stroke payload is written while the global toggle is OFF.
    ZipInputStream(flattened.inputStream()).use { zip ->
        while (true) {
            val entry = zip.nextEntry ?: break
            check(!entry.name.startsWith("strokes/"))
        }
    }

    // Existing format-10 readers/writers have no object field or payloads.
    val oldArchive = rewriteArchive { name, bytes ->
        when {
            name.startsWith("strokes/") -> null
            name == "project.json" -> org.json.JSONObject(bytes.toString(Charsets.UTF_8)).apply {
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
    println("Stroke objects: shared archive round-trip/delete/move/history/toggle/default/legacy/invalid passed")
}
