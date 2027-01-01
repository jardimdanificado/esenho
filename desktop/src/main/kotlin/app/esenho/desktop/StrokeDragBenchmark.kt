package app.esenho.desktop

import app.esenho.desktop.graphics.Color
import app.esenho.desktop.graphics.Canvas
import app.esenho.desktop.graphics.Matrix
import app.esenho.desktop.graphics.Paint
import app.esenho.desktop.graphics.RectF
import app.esenho.desktop.platform.Context
import app.esenho.nativeengine.EsenhoEngine
import app.esenho.nativeengine.StrokeNode
import app.esenho.nativeengine.EditableStroke
import app.esenho.nativeengine.StrokeTool
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import java.awt.image.BufferedImage

internal fun strokeDragBenchmark(context: Context) {
    for (strokeNodeCount in listOf(4096, 16384, 65536)) {
        val samples = LongArray(800)
        val engine = EsenhoEngine(context, 1200, 900)
        engine.createDocument(1200, 900, Color.TRANSPARENT)
        engine.strokeSnapConfig.snapEnabled = false
        val ctrl = engine.strokeController
        ctrl.tool = StrokeTool.TRANSFORM
        ctrl.showAuxiliaries = true
        val image = BufferedImage(1200, 900, BufferedImage.TYPE_INT_ARGB)
        val canvas = Canvas(image.createGraphics(), 1200, 900)
        val matrix = Matrix()
        val paint = Paint().apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f
            color = 0xff1f2937.toInt()
        }
        repeat(3) { round ->
            val item = EditableStroke(
                name = "Drag benchmark",
                closed = true,
                nodes = MutableList(strokeNodeCount) { index ->
                    val angle = 2.0 * PI * index / strokeNodeCount
                    val radius = 280f + 18f * sin(angle * 17.0).toFloat()
                    StrokeNode(600f + cos(angle).toFloat() * radius, 450f + sin(angle).toFloat() * radius)
                },
            )
            engine.editableStrokeObjects.clear()
            engine.editableStrokeObjects.add(item)
            engine.selectStroke(item.id)
            val cachedPath = item.toPath()
            val dragPath = item.dragPath()
            val initialX = item.nodes.first().x
            ctrl.onDown(880f, 450f, 1f, 1f)
            repeat(samples.size) { index ->
                val x = 880f + index * 0.04f
                val started = System.nanoTime()
                ctrl.onMove(x, 450f, 1f)
                item.toPath().computeBounds(RectF(), true)
                canvas.save()
                matrix.reset()
                matrix.postTranslate(ctrl.strokeTransformOffsetX(item.id), ctrl.strokeTransformOffsetY(item.id))
                canvas.concat(matrix)
                canvas.drawPath(dragPath, paint)
                canvas.restore()
                samples[index] = System.nanoTime() - started
            }
            check(kotlin.math.abs(ctrl.strokeTransformOffsetX(item.id) - 31.96f) < .01f) {
                "Canvas overlay did not track the pending stroke translation"
            }
            check(item.nodes.first().x == initialX) { "Transform mutated nodes before pointer release" }
            check(item.toPath() === cachedPath) { "Transform rebuilt its cached path while dragging" }
            ctrl.onUp(912f, 450f)
            check(ctrl.strokeTransformOffsetX(item.id) == 0f) { "Pending translation remained after release" }
            check(kotlin.math.abs(item.nodes.first().x - 912f) < .01f) { "Release did not commit pending translation" }
            val reducedPath = item.dragPath()
            fun renderAverage(path: app.esenho.desktop.graphics.Path): Double {
                val started = System.nanoTime()
                repeat(160) { canvas.drawPath(path, paint) }
                return (System.nanoTime() - started) / 160.0 / 1_000_000.0
            }
            val fullRenderMs = renderAverage(item.toPath())
            val reducedRenderMs = renderAverage(reducedPath)
            val sorted = samples.copyOf().apply { sort() }
            val average = samples.average() / 1_000_000.0
            val p95 = sorted[(sorted.size * .95).toInt()] / 1_000_000.0
            println("Stroke drag round ${round + 1}: nodes=$strokeNodeCount moves=${samples.size} avg=${"%.3f".format(average)}ms p95=${"%.3f".format(p95)}ms fullDraw=${"%.3f".format(fullRenderMs)}ms dragDraw=${"%.3f".format(reducedRenderMs)}ms")
        }
    }
}
