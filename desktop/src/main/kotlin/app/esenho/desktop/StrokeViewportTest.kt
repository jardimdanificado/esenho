package app.esenho.desktop

import app.esenho.desktop.platform.Context
import app.esenho.nativeengine.EsenhoEngine
import app.esenho.nativeengine.StrokeTool
import app.esenho.ui.EsenhoCanvasView
import java.awt.event.MouseEvent
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import javax.swing.SwingUtilities

/** Reproduces the camera inherited by the unified-brush UI test, without a display. */
internal fun strokeViewportTest(context: Context) {
    SwingUtilities.invokeAndWait {
        val engine = EsenhoEngine(context, 1080, 1920)
        val view = EsenhoCanvasView(context).apply { this.engine = engine }
        var previousWidth = 0
        var previousHeight = 0
        fun resize(width: Int, height: Int) {
            view.setSize(width, height)
            view.onSizeChanged(width, height, previousWidth, previousHeight)
            previousWidth = width
            previousHeight = height
        }

        resize(1440, 828)
        resize(1000, 800)
        engine.createDocument(320, 240)
        val wideStart = floatArrayOf(80f, 70f).also(view.transformMatrix::mapPoints)
        resize(360, 800)
        val narrowStart = floatArrayOf(80f, 70f).also(view.transformMatrix::mapPoints)
        check(wideStart[0] > 0f && narrowStart[0] < 0f) {
            "Fixture must reproduce the inherited offscreen camera: wide=${wideStart.toList()}, narrow=${narrowStart.toList()}"
        }
        println("Inherited camera: wide=${wideStart.toList()}, narrow=${narrowStart.toList()}")

        for (width in listOf(1000, 360)) {
            resize(width, 800)
            engine.createDocument(320, 240)
            // The UI smoke leaves the sixth favorite brush active before this workflow.
            engine.selectPreset(engine.presetCatalog.take(6).last())
            engine.strokeController.tool = StrokeTool.NONE
            engine.currentColor = 0xff185399.toInt()
            engine.brushSize = 12f
            view.resetView()

            fun pointer(id: Int, x: Float, y: Float) {
                val point = floatArrayOf(x, y).also(view.transformMatrix::mapPoints)
                check(point[0] >= 0f && point[0] < view.width && point[1] >= 0f && point[1] < view.height) {
                    "Viewport $width: document point ($x, $y) maps outside the canvas: ${point.toList()}"
                }
                val dragging = id == MouseEvent.MOUSE_DRAGGED
                view.dispatchEvent(MouseEvent(view, id, System.currentTimeMillis(),
                    if (id == MouseEvent.MOUSE_RELEASED) 0 else MouseEvent.BUTTON1_DOWN_MASK,
                    point[0].toInt(), point[1].toInt(), 0, 0, if (dragging) 0 else 1, false,
                    if (dragging) 0 else MouseEvent.BUTTON1))
            }
            pointer(MouseEvent.MOUSE_PRESSED, 80f, 70f)
            for (i in 1..12) pointer(MouseEvent.MOUSE_DRAGGED, 80f + i * 12f, 70f + i * 5f)
            pointer(MouseEvent.MOUSE_RELEASED, 224f, 130f)
            val stroke = engine.recordedStrokes().single()
            check(stroke.flags == 0) { "Viewport $width: ordinary brush did not record editable ink" }
            // Render the real shared canvas after the corrected gesture. This
            // works without X11; Compose bars and menus still need the UI test.
            val image = BufferedImage(view.width, view.height, BufferedImage.TYPE_INT_ARGB)
            val graphics = image.createGraphics()
            try {
                view.onDraw(app.esenho.desktop.graphics.Canvas(graphics, view.width, view.height))
            } finally {
                graphics.dispose()
            }
            val output = File("desktop/build/viewport-regression-$width.png")
            output.parentFile.mkdirs()
            check(ImageIO.write(image, "png", output)) { "Cannot write viewport capture: $output" }
            println("Stroke viewport canvas capture (without Compose chrome): ${output.absolutePath}")
            println("Stroke viewport regression: width=$width, exactly one editable brush mark OK")
        }
    }
}
