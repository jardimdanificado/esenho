package app.esenho.desktop

import app.esenho.nativeengine.*
import app.esenho.desktop.graphics.*
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import org.json.JSONObject

internal fun replayExportTest(engine: EsenhoEngine) {
    fun raw() = engine.layers.map { checkNotNull(EsenhoNativeBridge.nativeLayerGetRgba(it.id)) }
    fun logs() = engine.layers.map { EsenhoNativeBridge.nativeStrokeObjectsExport(it.id) }
    fun snapshot(bitmap: Bitmap) = IntArray(bitmap.width * bitmap.height).also { bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height) }
    fun paint(x: Float, color: Int) {
        engine.currentColor = color; engine.brushSize = 11f
        engine.onTouchDown(x, 14f, .8f)
        for (y in 18..58 step 4) engine.onTouchMove(x + y / 6, y.toFloat(), .8f)
        engine.onTouchUp(x + 10, 62f, .8f)
    }
    engine.createDocument(96, 72, Color.WHITE)
    engine.selectPreset(engine.presetCatalog.first { it.id == "pencil" })
    paint(15f, 0xffa92847.toInt()); paint(58f, 0xff2368c0.toInt())
    check(ReplayExporter.count(engine) == 2)
    val before = raw(); val objects = logs(); val display = snapshot(engine.getRenderBitmap()!!)
    val selected = engine.activeLayerIndex; val brush = engine.brushSize
    val first = ReplayExporter.frame(engine, 100, 0)
    check(snapshot(first).all { it == Color.WHITE }); first.recycle()
    val middle = ReplayExporter.frame(engine, 100, 1)
    val end = ReplayExporter.frame(engine, 100)
    val expected = snapshot(end)
    check(!snapshot(middle).contentEquals(expected)); middle.recycle()
    check(expected.contentEquals(display)) { "Final 100% frame differs from opaque live document" }
    end.recycle()
    for (scale in ReplayExporter.scales) {
        val bitmap = ReplayExporter.frame(engine, scale)
        check(bitmap.width == 96 * scale / 100 && bitmap.height == 72 * scale / 100)
        check(snapshot(bitmap).any { it != Color.WHITE }); bitmap.recycle()
    }
    check(raw().indices.all { raw()[it].contentEquals(before[it]) }) { "Export changed native pixels" }
    check(logs().indices.all { logs()[it]?.contentEquals(objects[it] ?: byteArrayOf()) ?: (objects[it] == null) }) { "Export changed retained log" }
    check(snapshot(engine.getRenderBitmap()!!).contentEquals(display)) { "Export changed display" }
    check(selected == engine.activeLayerIndex && brush == engine.brushSize)
    engine.undo(); check(ReplayExporter.count(engine) == 1); engine.redo()
    check(raw().indices.all { raw()[it].contentEquals(before[it]) }) { "Export changed undo/redo" }
    val archive = ByteArrayOutputStream().also { ReplayExporter.sequence(engine, 100, 24, 60, it) }.toByteArray()
    val entries = linkedMapOf<String, ByteArray>()
    ZipInputStream(archive.inputStream()).use { zip -> while (true) {
        val entry = zip.nextEntry ?: break; entries[entry.name] = zip.readBytes()
    } }
    val manifest = JSONObject(entries.getValue("manifest.json").toString(Charsets.UTF_8))
    check(manifest.getInt("fps") == 24 && manifest.getInt("frameCount") == 3)
    check(manifest.getString("order") == "retained-log")
    val last = entries.getValue("frames/0002.png")
    val decoded = BitmapFactory.decodeByteArray(last, 0, last.size)!!
    check(snapshot(decoded).contentEquals(expected)); decoded.recycle()
    for (bad in listOf(0, 25, 800)) check(runCatching { ReplayExporter.frame(engine, bad) }.isFailure)
    check(runCatching { ReplayExporter.frame(engine, 100, 99) }.isFailure)
    check(runCatching { ReplayExporter.sequence(engine, 100, 0, 60, ByteArrayOutputStream()) }.isFailure)
    check(ReplayExporter.prefixes(1000, 30).let { it.size == 30 && it.first() == 0 && it.last() == 1000 && it.zipWithNext().all { (a,b) -> b > a } })
    check(engine.beginTransform())
    check(runCatching { ReplayExporter.frame(engine, 100) }.isFailure); engine.cancelTransform()
    // Transparent consolidated material remains visible from frame zero; no checkerboard.
    engine.createDocument(32, 24, Color.TRANSPARENT)
    engine.setEditableStrokes(false)
    val bytes = ByteArray(32 * 24 * 4) { when(it % 4) { 0 -> 210; 1 -> 80; 2 -> 41; else -> 128 }.toByte() }
    check(EsenhoNativeBridge.nativeLayerSetRgba(engine.activeLayerIndex, bytes))
    check(ReplayExporter.count(engine) == 0)
    val flat = ReplayExporter.frame(engine, 100, 0)
    check(snapshot(flat).all { Color.alpha(it) == 128 && Color.red(it) in 209..211 }); flat.recycle()
    check(EsenhoNativeBridge.nativeLayerGetRgba(engine.activeLayerIndex)!!.contentEquals(bytes))
    // Hard limits reject before allocating output.
    engine.createDocument(1100, 1000, Color.WHITE)
    check(runCatching { ReplayExporter.frame(engine, 400) }.isFailure)
    println("Replay export: exact document/log/display/history, base/prefix/final, scales, alpha, ZIP/manifest/fps and limits passed")
}
