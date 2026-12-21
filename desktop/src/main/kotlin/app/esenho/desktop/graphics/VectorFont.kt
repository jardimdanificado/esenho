package app.esenho.desktop.graphics

import java.awt.Font
import java.awt.GraphicsEnvironment
import java.awt.font.FontRenderContext
import java.awt.geom.PathIterator
import kotlin.math.abs

/** JVM side of the shared vector text API used by generated nativeengine sources. */
object VectorFont {
    private val systemFamilies: List<String> by lazy {
        runCatching {
            GraphicsEnvironment.getLocalGraphicsEnvironment().availableFontFamilyNames.toList()
        }.getOrDefault(emptyList())
    }

    fun availableFamilies(): List<String> =
        listOf("sans", "serif", "monospace") + systemFamilies

    private fun context() = FontRenderContext(null, true, true)

    private fun familyName(family: String) =
        when (family.lowercase()) {
            "sans", "sans-serif", "" -> "SansSerif"
            "serif" -> "Serif"
            "monospace", "mono" -> "Monospaced"
            else -> family
        }

    private fun awt(family: String, size: Float, weight: String, style: String): Font {
        val faceStyle =
            when {
                weight.equals("bold", true) && style.equals("italic", true) -> Font.BOLD or Font.ITALIC
                weight.equals("bold", true) -> Font.BOLD
                style.equals("italic", true) -> Font.ITALIC
                else -> Font.PLAIN
            }
        return Font(familyName(family), faceStyle, 1).deriveFont(size.coerceAtLeast(1f))
    }

    fun apply(paint: Paint, family: String, weight: String = "normal", style: String = "normal") {
        paint.typeface = familyName(family)
        paint.bold = weight.equals("bold", true)
        paint.italic = style.equals("italic", true)
    }

    fun measure(
        text: String,
        size: Float,
        family: String,
        weight: String = "normal",
        style: String = "normal",
    ): Float {
        if (text.isEmpty()) return 0f
        return awt(family, size, weight, style).getStringBounds(text, context()).width.toFloat()
    }

    fun outline(
        text: String,
        size: Float,
        family: String,
        weight: String = "normal",
        style: String = "normal",
    ): List<List<Pair<Float, Float>>> {
        if (text.isEmpty()) return emptyList()
        val shape = awt(family, size, weight, style).createGlyphVector(context(), text).outline
        val iterator = shape.getPathIterator(null, 0.25)
        val coords = DoubleArray(6)
        val result = mutableListOf<List<Pair<Float, Float>>>()
        var contour = mutableListOf<Pair<Float, Float>>()
        fun flushContour() {
            if (contour.size > 1) {
                val first = contour.first()
                val last = contour.last()
                if (abs(first.first - last.first) <= 1e-3f && abs(first.second - last.second) <= 1e-3f) {
                    contour.removeAt(contour.lastIndex)
                }
            }
            if (contour.size > 2) result += contour
            contour = mutableListOf()
        }
        fun appendPoint(x: Float, y: Float) {
            val prev = contour.lastOrNull()
            if (prev == null || abs(x - prev.first) > 1e-3f || abs(y - prev.second) > 1e-3f) {
                contour += x to y
            }
        }
        while (!iterator.isDone) {
            when (iterator.currentSegment(coords)) {
                PathIterator.SEG_MOVETO -> {
                    flushContour()
                    appendPoint(coords[0].toFloat(), coords[1].toFloat())
                }
                PathIterator.SEG_LINETO -> appendPoint(coords[0].toFloat(), coords[1].toFloat())
                PathIterator.SEG_QUADTO -> appendPoint(coords[2].toFloat(), coords[3].toFloat())
                PathIterator.SEG_CUBICTO -> appendPoint(coords[4].toFloat(), coords[5].toFloat())
                PathIterator.SEG_CLOSE -> flushContour()
            }
            iterator.next()
        }
        flushContour()
        return result
    }
}
