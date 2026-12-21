package app.esenho.nativeengine

import java.util.Locale
import kotlin.math.roundToInt

/** Pure-Kotlin SVG exporter for vector guide geometry (lines, solid fills and hatch lines). */
object VectorGuideSvgExporter {
    data class ExportOptions(
        val selectedOnly: Boolean = false,
    )

    data class ExportResult(
        val svg: String,
        val guideCount: Int,
        val skippedCount: Int,
    )

    private sealed interface PreparedGuide {
        val guide: VectorGuideObject
        val groupName: String?

        data class SolidFill(
            override val guide: VectorGuideObject,
            override val groupName: String?,
            val d: String,
            val color: Int,
            val opacity: Float,
            val evenOdd: Boolean,
        ) : PreparedGuide

        data class Stroke(
            override val guide: VectorGuideObject,
            override val groupName: String?,
            val d: String,
            val color: Int,
            val opacity: Float,
            val strokeWidth: Float,
        ) : PreparedGuide

        data class HatchFill(
            override val guide: VectorGuideObject,
            override val groupName: String?,
            val linesD: String,
            val dots: List<Pair<Float, Float>>,
            val clipD: String?,
            val evenOdd: Boolean,
            val color: Int,
            val opacity: Float,
            val strokeWidth: Float,
        ) : PreparedGuide
    }

    fun countExportable(engine: EsenhoEngine, options: ExportOptions = ExportOptions()): Int =
        collectCandidates(engine, options).count { prepareGuide(engine, it, null) != null }

    fun export(engine: EsenhoEngine, options: ExportOptions = ExportOptions()): ExportResult {
        val ownerGroupName = HashMap<String, String>()
        engine.rasterLayerGroups.values.forEach { group ->
            group.vectorGuideIds.forEach { guideId -> ownerGroupName[guideId] = group.name }
        }
        val candidates = collectCandidates(engine, options)
        val prepared = ArrayList<PreparedGuide>(candidates.size)
        var skipped = 0
        for (guide in candidates) {
            val item = prepareGuide(engine, guide, ownerGroupName[guide.id])
            if (item != null) prepared.add(item) else skipped++
        }

        val defs = StringBuilder()
        val body = StringBuilder()
        var clipCounter = 0

        for (item in prepared) {
            val guideId = "guide_${sanitizeId(item.guide.id)}"
            val nameAttr = attr("data-name", item.guide.name)
            val groupAttr = item.groupName?.let { attr("data-group", it) }.orEmpty()
            when (item) {
                is PreparedGuide.SolidFill -> {
                    val rule = if (item.evenOdd) "evenodd" else "nonzero"
                    body.append("  <path").append(attr("id", guideId)).append(nameAttr).append(groupAttr)
                        .append(attr("d", item.d))
                        .append(attr("fill", hexColor(item.color)))
                    if (item.opacity < 0.9995f) body.append(attr("fill-opacity", fmt(item.opacity)))
                    body.append(attr("fill-rule", rule)).append("/>\n")
                }
                is PreparedGuide.Stroke -> {
                    body.append("  <path").append(attr("id", guideId)).append(nameAttr).append(groupAttr)
                        .append(attr("d", item.d))
                        .append(attr("fill", "none"))
                        .append(attr("stroke", hexColor(item.color)))
                        .append(attr("stroke-width", fmt(item.strokeWidth)))
                    if (item.opacity < 0.9995f) body.append(attr("stroke-opacity", fmt(item.opacity)))
                    body.append(" stroke-linecap=\"round\" stroke-linejoin=\"round\"/>\n")
                }
                is PreparedGuide.HatchFill -> {
                    val clipId = if (item.clipD != null) {
                        val id = "clip_${++clipCounter}"
                        val rule = if (item.evenOdd) "evenodd" else "nonzero"
                        defs.append("    <clipPath").append(attr("id", id)).append("><path")
                            .append(attr("d", item.clipD))
                            .append(attr("clip-rule", rule))
                            .append("/></clipPath>\n")
                        id
                    } else null
                    body.append("  <g").append(attr("id", guideId)).append(nameAttr).append(groupAttr)
                    if (clipId != null) body.append(attr("clip-path", "url(#$clipId)"))
                    body.append(">\n")
                    val colorHex = hexColor(item.color)
                    val opAttr = if (item.opacity < 0.9995f) attr("stroke-opacity", fmt(item.opacity)) else ""
                    val fillOpAttr = if (item.opacity < 0.9995f) attr("fill-opacity", fmt(item.opacity)) else ""
                    if (item.linesD.isNotEmpty()) {
                        body.append("    <path").append(attr("d", item.linesD))
                            .append(" fill=\"none\"")
                            .append(attr("stroke", colorHex))
                            .append(attr("stroke-width", fmt(item.strokeWidth)))
                            .append(opAttr)
                            .append(" stroke-linecap=\"round\" stroke-linejoin=\"round\"/>\n")
                    }
                    if (item.dots.isNotEmpty()) {
                        val radius = fmt((item.strokeWidth * 0.5f).coerceAtLeast(0.25f))
                        for ((dx, dy) in item.dots) {
                            body.append("    <circle").append(attr("cx", fmt(dx))).append(attr("cy", fmt(dy)))
                                .append(attr("r", radius)).append(attr("fill", colorHex)).append(fillOpAttr)
                                .append("/>\n")
                        }
                    }
                    body.append("  </g>\n")
                }
            }
        }

        val w = engine.width
        val h = engine.height
        val svg = StringBuilder()
        svg.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        svg.append("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"").append(w)
            .append("\" height=\"").append(h)
            .append("\" viewBox=\"0 0 ").append(w).append(' ').append(h).append("\">\n")
        if (defs.isNotEmpty()) {
            svg.append("  <defs>\n").append(defs).append("  </defs>\n")
        }
        svg.append(body)
        svg.append("</svg>\n")
        return ExportResult(svg.toString(), prepared.size, skipped)
    }

    private fun collectCandidates(engine: EsenhoEngine, options: ExportOptions): List<VectorGuideObject> =
        if (options.selectedOnly) {
            engine.vectorGuides.filter { engine.isVectorGuideSelected(it.id) }
        } else {
            engine.vectorGuides.filter { engine.isVectorGuideVisible(it.id) }
        }

    private fun prepareGuide(engine: EsenhoEngine, guide: VectorGuideObject, groupName: String?): PreparedGuide? {
        if (guide.applyMode == VectorGuideApplyMode.LENS_FILTER) return null
        val style = guide.appearance
        if (guide.usesBrushAppearance && style != null &&
            (style.isEraser || style.toolMode == ToolMode.SMUDGE || style.toolMode == ToolMode.BLEND)
        ) {
            return null
        }
        val baseColor = style?.color ?: engine.currentColor
        val opacityPercent = (style?.params?.getOrElse(2) { 100 } ?: 100).coerceIn(0, 100)
        val opacity = (((baseColor ushr 24) and 0xFF) / 255f) * (opacityPercent / 100f)
        if (!opacity.isFinite() || opacity <= 0f) return null
        val strokeWidth = (style?.params?.getOrNull(1) ?: 14).coerceIn(1, 100).toFloat()

        return when (guide.applyMode) {
            VectorGuideApplyMode.SOLID_FILL -> {
                val d = buildGuidePathData(guide, minNodes = 3)
                if (d.isEmpty()) null
                else PreparedGuide.SolidFill(guide, groupName, d, baseColor, opacity, guide.evenOdd)
            }
            VectorGuideApplyMode.STROKE -> {
                val d = buildGuidePathData(guide, minNodes = 2)
                if (d.isEmpty()) null
                else PreparedGuide.Stroke(guide, groupName, d, baseColor, opacity, strokeWidth)
            }
            VectorGuideApplyMode.BRUSH_FILL -> {
                val lines = guide.previewFillLines()
                val linesD = StringBuilder()
                val dots = ArrayList<Pair<Float, Float>>()
                for (poly in lines) {
                    if (poly.isEmpty()) continue
                    if (poly.size == 1) {
                        val pt = poly[0]
                        if (pt.x.isFinite() && pt.y.isFinite()) dots.add(pt.x to pt.y)
                        continue
                    }
                    var started = false
                    for (pt in poly) {
                        if (!pt.x.isFinite() || !pt.y.isFinite()) continue
                        if (!started) {
                            if (linesD.isNotEmpty()) linesD.append(' ')
                            linesD.append('M').append(fmt(pt.x)).append(' ').append(fmt(pt.y))
                            started = true
                        } else {
                            linesD.append('L').append(fmt(pt.x)).append(' ').append(fmt(pt.y))
                        }
                    }
                }
                if (linesD.isEmpty() && dots.isEmpty()) null
                else {
                    val clipD = if (guide.fillConfig.autoClip) {
                        buildGuidePathData(guide, minNodes = 3).takeIf { it.isNotEmpty() }
                    } else null
                    PreparedGuide.HatchFill(
                        guide = guide,
                        groupName = groupName,
                        linesD = linesD.toString(),
                        dots = dots,
                        clipD = clipD,
                        evenOdd = guide.evenOdd,
                        color = baseColor,
                        opacity = opacity,
                        strokeWidth = strokeWidth,
                    )
                }
            }
            VectorGuideApplyMode.LENS_FILTER -> null
        }
    }

    private fun buildGuidePathData(guide: VectorGuideObject, minNodes: Int): String {
        val out = StringBuilder()
        for (contour in guide.contours()) {
            val pts = contour.nodes
            if (pts.size < minNodes) continue
            if (pts.any { !it.x.isFinite() || !it.y.isFinite() || !it.inX.isFinite() || !it.inY.isFinite() || !it.outX.isFinite() || !it.outY.isFinite() }) {
                continue
            }
            if (out.isNotEmpty()) out.append(' ')
            out.append('M').append(fmt(pts[0].x)).append(' ').append(fmt(pts[0].y))
            for (i in 1 until pts.size) {
                appendSegment(out, pts[i - 1], pts[i])
            }
            if (contour.closed && pts.size >= 2) {
                val last = pts.last()
                val first = pts.first()
                if (last.outX != last.x || last.outY != last.y || first.inX != first.x || first.inY != first.y) {
                    out.append('C')
                        .append(fmt(last.outX)).append(' ').append(fmt(last.outY)).append(' ')
                        .append(fmt(first.inX)).append(' ').append(fmt(first.inY)).append(' ')
                        .append(fmt(first.x)).append(' ').append(fmt(first.y))
                }
                out.append('Z')
            }
        }
        return out.toString()
    }

    private fun appendSegment(out: StringBuilder, a: VectorGuideNode, b: VectorGuideNode) {
        if (a.outX == a.x && a.outY == a.y && b.inX == b.x && b.inY == b.y) {
            out.append('L').append(fmt(b.x)).append(' ').append(fmt(b.y))
        } else {
            out.append('C')
                .append(fmt(a.outX)).append(' ').append(fmt(a.outY)).append(' ')
                .append(fmt(b.inX)).append(' ').append(fmt(b.inY)).append(' ')
                .append(fmt(b.x)).append(' ').append(fmt(b.y))
        }
    }

    private fun fmt(value: Float): String {
        if (!value.isFinite()) return "0"
        val scaled = (value * 1000f).roundToInt()
        if (scaled == 0) return "0"
        val text = String.format(Locale.US, "%.3f", scaled / 1000f)
        var end = text.length
        while (end > 0 && text[end - 1] == '0') end--
        if (end > 0 && text[end - 1] == '.') end--
        return text.substring(0, end)
    }

    private fun hexColor(argb: Int): String =
        String.format(Locale.US, "#%06x", argb and 0x00FFFFFF)

    private fun sanitizeId(raw: String): String =
        buildString(raw.length) {
            for (ch in raw) {
                if (ch.isLetterOrDigit() || ch == '_' || ch == '-') append(ch) else append('_')
            }
        }.ifEmpty { "item" }

    private fun attr(name: String, value: String): String =
        " $name=\"${escapeXml(value)}\""

    private fun escapeXml(value: String): String =
        buildString(value.length) {
            for (ch in value) {
                when (ch) {
                    '&' -> append("&amp;")
                    '<' -> append("&lt;")
                    '>' -> append("&gt;")
                    '"' -> append("&quot;")
                    '\'' -> append("&apos;")
                    else -> append(ch)
                }
            }
        }
}
