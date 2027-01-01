package app.esenho.desktop

import app.esenho.desktop.graphics.Color
import app.esenho.desktop.graphics.Canvas
import app.esenho.ui.EsenhoCanvasView
import java.awt.image.BufferedImage
import app.esenho.desktop.platform.Context
import app.esenho.nativeengine.*
import java.lang.management.ManagementFactory
import kotlin.math.*

/** Compile alongside the desktop engine. Run with a disposable XDG_DATA_HOME. */
private var sink: Any? = null

private fun measure(name: String, iterations: Int, work: (Int) -> Any?) {
    val bean = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
    val thread = Thread.currentThread().id
    val times = LongArray(5)
    val bytes = LongArray(5)
    repeat(8) { round ->
        val allocated = bean.getThreadAllocatedBytes(thread)
        val start = System.nanoTime()
        repeat(iterations) { sink = work(it) }
        if (round >= 3) {
            times[round - 3] = (System.nanoTime() - start) / iterations
            bytes[round - 3] = (bean.getThreadAllocatedBytes(thread) - allocated) / iterations
        }
    }
    println("$name  ${times.sorted()[2]} ns  ${bytes.sorted()[2]} B")
}

fun main() {
    val context = Context()
    val engine = EsenhoEngine(context, 1024, 1024)
    engine.createDocument(1024, 1024, Color.TRANSPARENT)
    val ctrl = engine.strokeController
    engine.strokeSnapConfig.snapEnabled = false
    ctrl.tool = StrokeTool.NODES
    val ring = EditableStroke(nodes = MutableList(4096) { i ->
        val a = 2 * PI * i / 4096
        StrokeNode(512f + 450f * cos(a).toFloat(), 512f + 450f * sin(a).toFloat())
    })
    engine.editableStrokeObjects.add(ring)
    engine.selectStroke(ring.id)
    measure("center miss, selected ring", 12) {
        ctrl.onDown(512f, 512f, 1f, 1f)
        ctrl.onCancel()
    }
    measure("mask", 12) { StrokeRenderer.rasterizeMask(ring, 1024, 1024) }
    measure("hatch", 40) { StrokeRenderer.generateFillPolylines(ring) }
    measure("paint samples", 100) { ring.samplePaintContours(StrokeInputDynamics()) }
    val refine = StrokeRefinement(ring, StrokeRefineSettings(), 1f)
    measure("smooth sample", 500) { refine.paint(962f, 512f, 962f, 513f, 1f, 1f) }
    engine.editableStrokeObjects.clear()
    repeat(512) { i ->
        engine.editableStrokeObjects.add(EditableStroke(closed = false, nodes = MutableList(64) {
            StrokeNode(2f * i, it * 10f)
        }))
    }
    engine.selectStroke(null)
    measure("empty pick", 100) {
        ctrl.onDown(-100f, -100f, 1f, 1f)
        ctrl.onCancel()
    }
    measure("history capture", 20) { engine.beginStrokeUndoSnapshot() }
    engine.strokeSnapConfig.snapEnabled = true
    measure("smart snap", 100) { StrokeSnapSolver.snapPoint(501f, 501f, engine, 1f) }
    engine.strokeSnapConfig.snapEnabled = false
    engine.editableStrokeObjects.clear()
    val compound = EditableStroke(closed = false,
        nodes = mutableListOf(StrokeNode(40f, 30f), StrokeNode(80f, 30f)),
        subPaths = MutableList(64) { j ->
            StrokeContour(MutableList(64) { i -> StrokeNode(i * 10f, 80f + j * 10f) })
        })
    engine.editableStrokeObjects.add(compound)
    engine.selectStroke(compound.id)
    ctrl.onDown(100f, 580f, 1f, 1f)
    measure("compound node move", 1000) { ctrl.onMove(110f + it % 2, 580f, 1f) }
    check(compound.subPaths[50].nodes[10].x == 111f)
    ctrl.onCancel()
    engine.editableStrokeObjects.clear()
    val view = EsenhoCanvasView(context).apply {
        this.engine = engine
        setSize(1024, 1024)
        transformMatrix.reset()
        updateInverseMatrix()
    }
    repeat(256) { i ->
        engine.editableStrokeObjects.add(EditableStroke.rectangle(32f + i % 16 * 64f, 32f + i / 16 * 64f, 48f, 48f))
    }
    val image = BufferedImage(1024, 1024, BufferedImage.TYPE_INT_ARGB_PRE)
    val graphics = image.createGraphics()
    graphics.setClip(460, 460, 104, 104)
    val canvas = Canvas(graphics, 1024, 1024)
    measure("clipped desktop draw", 15) { view.onDraw(canvas) }
    graphics.dispose()
    engine.editableStrokeObjects.clear()
    ctrl.tool = StrokeTool.DRAW
    val samples = StrokeSamples(List(2048) { i -> StrokeSample(i * 2f, 300f + 80f * sin(i * .03f), .7f, i.toLong()) })
    measure("2048 moves, preview every 8", 8) {
        ctrl.onDown(0f, 300f, .7f, 1f, eventTime = 0)
        for (i in samples.points.indices) {
            val p = samples.points[i]
            ctrl.onMove(p.x, p.y, p.pressure, eventTime = p.ms)
            if (i % 8 == 7) sink = ctrl.draftStroke!!.toPath()
        }
        ctrl.onCancel()
    }
    val settings = StrokeSourceSettings()
    measure("default fit", 60) { samples.fit(settings) }
}
