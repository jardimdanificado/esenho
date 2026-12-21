package app.esenho.nativeengine

import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.Typeface
import java.io.File
import kotlin.math.abs

/** Android side of the shared vector text API; discovers built-in and system fonts. */
object VectorFont {
    private data class FontFamilyFiles(
        val regular: File? = null,
        val bold: File? = null,
        val italic: File? = null,
        val boldItalic: File? = null,
        val fallback: File,
    )

    private val styleSuffix = Regex(
        "[-_](Regular|Bold[-_]?Italic|Bold[-_]?Oblique|Italic|Oblique|Bold)$",
        RegexOption.IGNORE_CASE,
    )

    private val systemFontFiles: Map<String, FontFamilyFiles> by lazy {
        val dirs = listOf(File("/system/fonts"), File("/product/fonts"), File("/system/product/fonts"))
        val map = sortedMapOf<String, FontFamilyFiles>(String.CASE_INSENSITIVE_ORDER)
        for (dir in dirs) {
            val files = dir.listFiles() ?: continue
            for (file in files) {
                if (!file.isFile) continue
                val ext = file.extension.lowercase()
                if (ext != "ttf" && ext != "otf") continue
                val stem = file.nameWithoutExtension
                val match = styleSuffix.find(stem)
                val suffix = match?.groupValues?.get(1)?.lowercase()?.replace("-", "")?.replace("_", "")
                val baseName = if (match != null) stem.substring(0, match.range.first) else stem
                if (baseName.isBlank()) continue
                val current = map[baseName] ?: FontFamilyFiles(fallback = file)
                map[baseName] = when (suffix) {
                    "bolditalic", "boldoblique" -> if (current.boldItalic == null) current.copy(boldItalic = file) else current
                    "bold" -> if (current.bold == null) current.copy(bold = file) else current
                    "italic", "oblique" -> if (current.italic == null) current.copy(italic = file) else current
                    "regular", null -> if (current.regular == null) current.copy(regular = file, fallback = file) else current
                    else -> current
                }
            }
        }
        map
    }

    private val typefaceCache = mutableMapOf<String, Typeface>()

    fun availableFamilies(): List<String> =
        listOf("sans", "serif", "monospace") + systemFontFiles.keys.toList()

    fun apply(paint: Paint, family: String, weight: String = "normal", style: String = "normal") {
        val faceStyle =
            when {
                weight.equals("bold", true) && style.equals("italic", true) -> Typeface.BOLD_ITALIC
                weight.equals("bold", true) -> Typeface.BOLD
                style.equals("italic", true) -> Typeface.ITALIC
                else -> Typeface.NORMAL
            }
        val key = family.lowercase()
        val typeface = when (key) {
            "sans", "sans-serif", "" -> Typeface.create(Typeface.SANS_SERIF, faceStyle)
            "serif" -> Typeface.create(Typeface.SERIF, faceStyle)
            "monospace", "mono" -> Typeface.create(Typeface.MONOSPACE, faceStyle)
            else -> typefaceCache.getOrPut("$key:$faceStyle") {
                val files = systemFontFiles[family]
                if (files != null) {
                    val exact = when (faceStyle) {
                        Typeface.BOLD_ITALIC -> files.boldItalic
                        Typeface.BOLD -> files.bold
                        Typeface.ITALIC -> files.italic
                        else -> files.regular
                    }
                    if (exact != null) {
                        runCatching { Typeface.createFromFile(exact) }.getOrElse {
                            Typeface.create(Typeface.SANS_SERIF, faceStyle)
                        }
                    } else {
                        val base = runCatching { Typeface.createFromFile(files.regular ?: files.fallback) }
                            .getOrDefault(Typeface.SANS_SERIF)
                        Typeface.create(base, faceStyle)
                    }
                } else {
                    Typeface.create(family, faceStyle)
                }
            }
        }
        paint.typeface = typeface
    }

    fun measure(text: String, size: Float, family: String, weight: String = "normal", style: String = "normal"): Float {
        if (text.isEmpty()) return 0f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size.coerceAtLeast(1f)
            apply(this, family, weight, style)
        }
        return paint.measureText(text)
    }

    /** Glyph outlines as closed contours, flattened with the native path API. */
    fun outline(
        text: String,
        size: Float,
        family: String,
        weight: String = "normal",
        style: String = "normal",
    ): List<List<Pair<Float, Float>>> {
        if (text.isEmpty()) return emptyList()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size.coerceAtLeast(1f)
            apply(this, family, weight, style)
        }
        val path = Path()
        paint.getTextPath(text, 0, text.length, 0f, 0f, path)
        val result = mutableListOf<List<Pair<Float, Float>>>()
        val measure = PathMeasure(path, false)
        val contourPath = Path()
        do {
            val length = measure.length
            if (length <= 0f) continue
            contourPath.reset()
            if (!measure.getSegment(0f, length, contourPath, true)) continue
            // Android Path.approximate returns [fraction, x, y] triples.
            val points = contourPath.approximate(.25f)
            val contour = mutableListOf<Pair<Float, Float>>()
            var i = 0
            while (i + 2 < points.size) {
                val x = points[i + 1]
                val y = points[i + 2]
                val prev = contour.lastOrNull()
                if (prev == null || abs(x - prev.first) > 1e-3f || abs(y - prev.second) > 1e-3f) {
                    contour += x to y
                }
                i += 3
            }
            if (contour.size > 1) {
                val first = contour.first()
                val last = contour.last()
                if (abs(first.first - last.first) <= 1e-3f && abs(first.second - last.second) <= 1e-3f) {
                    contour.removeAt(contour.lastIndex)
                }
            }
            if (contour.size > 2) result += contour
        } while (measure.nextContour())
        return result
    }
}
