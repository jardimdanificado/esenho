package app.esenho.nativeengine

import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import java.io.File

/** Android side of the shared vector text API; discovers built-in and system fonts. */
object VectorFont {
    private val systemFontFiles: Map<String, File> by lazy {
        val dirs = listOf(File("/system/fonts"), File("/product/fonts"), File("/system/product/fonts"))
        val map = sortedMapOf<String, File>(String.CASE_INSENSITIVE_ORDER)
        for (dir in dirs) {
            val files = dir.listFiles() ?: continue
            for (file in files) {
                if (!file.isFile) continue
                val ext = file.extension.lowercase()
                if (ext != "ttf" && ext != "otf") continue
                val baseName = file.nameWithoutExtension
                    .replace(Regex("[-_](Regular|Bold|Italic|Medium|Light|Thin|Black|Condensed)$", RegexOption.IGNORE_CASE), "")
                if (baseName.isNotBlank() && !map.containsKey(baseName)) {
                    map[baseName] = file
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
        val baseFace = when (family.lowercase()) {
            "sans", "sans-serif", "" -> Typeface.SANS_SERIF
            "serif" -> Typeface.SERIF
            "monospace", "mono" -> Typeface.MONOSPACE
            else -> typefaceCache.getOrPut(family) {
                val f = systemFontFiles[family]
                if (f != null) runCatching { Typeface.createFromFile(f) }.getOrDefault(Typeface.SANS_SERIF)
                else Typeface.create(family, Typeface.NORMAL)
            }
        }
        paint.typeface = Typeface.create(baseFace, faceStyle)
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
        val points = path.approximate(.25f)
        val result = mutableListOf<List<Pair<Float, Float>>>()
        var contour = mutableListOf<Pair<Float, Float>>()
        var i = 0
        while (i + 2 < points.size) {
            val x = points[i]
            val y = points[i + 1]
            val progress = points[i + 2]
            if (progress < 0f) {
                if (contour.size > 2) result += contour
                contour = mutableListOf()
            }
            contour += x to y
            i += 3
        }
        if (contour.size > 2) result += contour
        return result
    }
}
