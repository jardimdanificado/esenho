package app.esenho.desktop

import app.esenho.desktop.graphics.Color
import app.esenho.nativeengine.*
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Real JNI/ZIP round trips, including low alpha and RGB under zero alpha. */
internal fun projectPixelsTest(engine: EsenhoEngine) {
    fun save() = ByteArrayOutputStream().also { EsenhoProjectIO.save(engine, it) }.toByteArray()
    fun rgba() = engine.layers.map { checkNotNull(EsenhoNativeBridge.nativeLayerGetRgba(it.id)) }
    fun display() = engine.getRenderBitmap()!!.toImage().getRGB(0, 0, engine.width, engine.height, null, 0, engine.width)
    fun rewrite(archive: ByteArray, change: (String, ByteArray) -> ByteArray?): ByteArray {
        val result = ByteArrayOutputStream()
        ZipOutputStream(result).use { output ->
            ZipInputStream(archive.inputStream()).use { input ->
                while (true) {
                    val entry = input.nextEntry ?: break
                    val data = change(entry.name, input.readBytes()) ?: continue
                    output.putNextEntry(ZipEntry(entry.name)); output.write(data); output.closeEntry()
                }
            }
        }
        return result.toByteArray()
    }
    fun exact(expected: List<ByteArray>) {
        val actual = rgba()
        check(actual.size == expected.size && actual.indices.all { actual[it].contentEquals(expected[it]) }) {
            "Native RGBA changed on save/reopen"
        }
    }
    engine.createDocument(256, 16, Color.TRANSPARENT)
    engine.setEditableStrokes(false)
    val layer = engine.activeLayerIndex
    val pattern = ByteArray(engine.width * engine.height * 4) { index ->
        val pixel = index / 4
        when (index % 4) { 0 -> 209; 1 -> pixel * 59; 2 -> pixel * 97; else -> pixel % 256 }.toByte()
    }
    check(EsenhoNativeBridge.nativeLayerSetRgba(layer, pattern))
    check(!EsenhoNativeBridge.nativeLayerSetRgba(layer, pattern.copyOf(pattern.size - 1)))
    check(!EsenhoNativeBridge.nativeLayerSetRgba(999999, pattern))
    check(EsenhoNativeBridge.nativeLayerGetRgba(999999) == null)
    check(EsenhoNativeBridge.nativeLayerGetRgba(layer)!!.contentEquals(pattern))
    val expected = rgba()
    val expectedDisplay = display()
    val archive = save()
    exact(expected)
    repeat(3) {
        EsenhoProjectIO.load(engine, (if (it == 0) archive else save()).inputStream())
        exact(expected)
        check(display().contentEquals(expectedDisplay))
    }
    val snapshot = EsenhoProjectIO.capture(engine)
    try {
        val flattenedArchive = ByteArrayOutputStream().also { output ->
            EsenhoProjectIO.write(snapshot.copy(layers = snapshot.layers.map { it.copy(strokeObjects = null) }), output)
        }.toByteArray()
        EsenhoProjectIO.load(engine, flattenedArchive.inputStream()); exact(expected)
    } finally { EsenhoProjectIO.recycle(snapshot) }
    // A required cache must fail before initEngine destroys the current work.
    for (kind in listOf("missing", "short", "long", "encoding")) {
        val corrupt = rewrite(archive) { name, data -> when {
            name == "layers/0.rgba" && kind == "missing" -> null
            name == "layers/0.rgba" && kind == "short" -> data.copyOf(data.size - 1)
            name == "layers/0.rgba" && kind == "long" -> data + byteArrayOf(0)
            name == "project.json" && kind == "encoding" -> JSONObject(data.toString(Charsets.UTF_8)).apply {
                getJSONArray("layers").getJSONObject(0).put("pixelEncoding", "unknown")
            }.toString().toByteArray()
            else -> data
        } }
        check(runCatching { EsenhoProjectIO.load(engine, corrupt.inputStream()) }.isFailure) { "Accepted $kind cache" }
        exact(expected)
    }
    // Read a genuine PNG-only archive schema, then stabilize its already rounded pixels.
    for (version in 1..11) {
        val legacy = rewrite(archive) { name, data -> when {
            name.endsWith(".rgba") || name.startsWith("strokes/") -> null
            name == "project.json" -> JSONObject(data.toString(Charsets.UTF_8)).apply {
                put("format", version)
                val layers = getJSONArray("layers")
                repeat(layers.length()) {
                    layers.getJSONObject(it).remove("pixelEncoding")
                    layers.getJSONObject(it).remove("strokeObjectsVersion")
                    layers.getJSONObject(it).remove("strokeObjectsFlattened")
                }
            }.toString().toByteArray()
            else -> data
        } }
        EsenhoProjectIO.load(engine, legacy.inputStream())
        val loaded = rgba()
        EsenhoProjectIO.load(engine, save().inputStream()); exact(loaded)
    }
    // The active-transform snapshot remains explicitly PNG/flattened. Its next
    // regular save captures the loaded native cache without further rounding.
    engine.createDocument(64, 48, Color.TRANSPARENT)
    engine.setEditableStrokes(false)
    val opaque = ByteArray(64 * 48 * 4) { if (it % 4 == 3) 255.toByte() else 59 }
    check(EsenhoNativeBridge.nativeLayerSetRgba(engine.activeLayerIndex, opaque))
    check(engine.beginTransform())
    val transformed = save()
    EsenhoProjectIO.load(engine, transformed.inputStream())
    val flattened = rgba()
    EsenhoProjectIO.load(engine, save().inputStream()); exact(flattened)
    for (preset in listOf("pencil", "real_sable_wash", "watercolor", "smudge")) {
        engine.createDocument(96, 64, Color.TRANSPARENT)
        engine.selectPreset(engine.presetCatalog.first { it.id == preset })
        engine.currentColor = 0xffd13b50.toInt()
        engine.brushSize = 13f; engine.brushOpacity = .37f
        engine.onTouchDown(8f, 20f, .3f)
        for (x in 12..80 step 4) engine.onTouchMove(x.toFloat(), 20f + x / 4f, .6f)
        engine.onTouchUp(84f, 41f, .4f)
        val before = rgba()
        val rendered = display()
        val objects = engine.editableStrokeObjects.map { it.toJson().toString() }
        repeat(3) {
            EsenhoProjectIO.load(engine, save().inputStream()); exact(before)
            check(display().contentEquals(rendered)) { "$preset display changed" }
            check(engine.editableStrokeObjects.map { it.toJson().toString() } == objects)
        }
    }
    println("Project pixels: exact RGBA/all alpha values/hidden RGB/three cycles/display/invalid caches/PNG formats 1..11/active transform/four brush caches and objects passed")
}
