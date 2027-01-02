package app.esenho.nativeengine

import android.graphics.Bitmap
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Drawing-thread API: each frame owns its pixels and leaves the document intact. */
object ReplayExporter {
    val scales = listOf(50, 100, 200, 400)
    const val MAX_FRAMES = 120
    const val MAX_TOTAL_PIXELS = 32L * 1024 * 1024

    fun dimensions(engine: EsenhoEngine, percent: Int): Pair<Int, Int> {
        require(percent in scales) { "Escala inválida" }
        val w = (engine.width.toLong() * percent / 100).coerceAtLeast(1)
        val h = (engine.height.toLong() * percent / 100).coerceAtLeast(1)
        require(w <= 8192 && h <= 8192 && w * h <= 4194304 &&
            w * h * (24 + 4L * engine.layers.size) <= 128L * 1024 * 1024) {
            "Esta escala excede o limite de exportação. Escolha uma escala menor."
        }
        return w.toInt() to h.toInt()
    }

    fun count(engine: EsenhoEngine): Int {
        check(!engine.isStrokeActive && engine.transformState == null) {
            "Conclua o traço ou a transformação antes de exportar."
        }
        return EsenhoNativeBridge.nativeReplayExportCount().also { check(it >= 0) }
    }

    fun prefixes(total: Int, requestedFrames: Int): List<Int> {
        require(total >= 0 && requestedFrames in 2..MAX_FRAMES)
        val frames = minOf(total.toLong() + 1, requestedFrames.toLong()).toInt()
        return if (frames == 1) listOf(0) else List(frames) { (it.toLong() * total / (frames - 1)).toInt() }
    }

    fun frame(engine: EsenhoEngine, percent: Int, prefix: Int = -1): Bitmap {
        count(engine)
        val (w, h) = dimensions(engine, percent)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        try {
            check(EsenhoNativeBridge.nativeReplayExportFrame(bitmap, percent, prefix)) {
                "Não foi possível renderizar esta exportação."
            }
            return bitmap
        } catch (failure: Throwable) { bitmap.recycle(); throw failure }
    }

    /** A bounded PNG sequence; no video codec or undocumented action history. */
    fun sequence(engine: EsenhoEngine, percent: Int, fps: Int, frames: Int, output: OutputStream) {
        require(fps in listOf(12, 24, 30)) { "FPS inválido" }
        val total = count(engine)
        val prefixes = prefixes(total, frames)
        val (w, h) = dimensions(engine, percent)
        require(w.toLong() * h * prefixes.size <= MAX_TOTAL_PIXELS) {
            "Sequência muito grande. Reduza a escala ou o número de quadros."
        }
        ZipOutputStream(output).use { zip ->
            val entries = JSONArray()
            prefixes.forEachIndexed { index, prefix ->
                val name = "frames/%04d.png".format(java.util.Locale.ROOT, index)
                val bitmap = frame(engine, percent, prefix)
                try {
                    zip.putNextEntry(ZipEntry(name))
                    check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, zip))
                    zip.closeEntry()
                } finally { bitmap.recycle() }
                entries.put(JSONObject().put("file", name).put("prefix", prefix))
            }
            val manifest = JSONObject().put("format", "esenho-png-sequence-1")
                .put("width", w).put("height", h).put("scalePercent", percent)
                .put("fps", fps).put("frameCount", prefixes.size).put("operations", total)
                .put("durationSeconds", prefixes.size.toDouble() / fps)
                .put("order", "retained-log").put("flattenedContent", "initial-base")
                .put("frames", entries)
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(manifest.toString(2).toByteArray(Charsets.UTF_8)); zip.closeEntry()
        }
    }
}
