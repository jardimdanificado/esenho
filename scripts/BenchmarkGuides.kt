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
    val ctrl = engine.vectorGuideController
    engine.guideSnapConfig.snapEnabled = false
    ctrl.tool = VectorGuideTool.NODES
    val ring = VectorGuideObject(nodes = MutableList(4096) { i ->
        val a = 2 * PI * i / 4096
        VectorGuideNode(512f + 450f * cos(a).toFloat(), 512f + 450f * sin(a).toFloat())
    })
    engine.vectorGuides.add(ring)
    engine.selectVectorGuide(ring.id)
    measure("center miss, selected ring", 12) {
        ctrl.onDown(512f, 512f, 1f, 1f)
        ctrl.onCancel()
    }
    measure("mask", 12) { VectorGuideApplicator.rasterizeMask(ring, 1024, 1024) }
    measure("hatch", 40) { VectorGuideApplicator.generateFillPolylines(ring) }
    measure("paint samples", 100) { ring.samplePaintContours(GuideDynamics()) }
    val refine = GuideRefinement(ring, GuideRefineSettings(), 1f)
    measure("smooth sample", 500) { refine.paint(962f, 512f, 962f, 513f, 1f, 1f) }
    engine.vectorGuides.clear()
    repeat(512) { i ->
        engine.vectorGuides.add(VectorGuideObject(closed = false, nodes = MutableList(64) {
            VectorGuideNode(2f * i, it * 10f)
        }))
    }
    engine.selectVectorGuide(null)
    measure("empty pick", 100) {
        ctrl.onDown(-100f, -100f, 1f, 1f)
        ctrl.onCancel()
    }
    measure("history capture", 20) { engine.beginVectorGuideUndoSnapshot() }
    engine.guideSnapConfig.snapEnabled = true
    measure("smart snap", 100) { VectorGuideSnapSolver.snapPoint(501f, 501f, engine, 1f) }
    engine.guideSnapConfig.snapEnabled = false
    engine.vectorGuides.clear()
    val compound = VectorGuideObject(closed = false,
        nodes = mutableListOf(VectorGuideNode(40f, 30f), VectorGuideNode(80f, 30f)),
        subPaths = MutableList(64) { j ->
            VectorGuideContour(MutableList(64) { i -> VectorGuideNode(i * 10f, 80f + j * 10f) })
        })
    engine.vectorGuides.add(compound)
    engine.selectVectorGuide(compound.id)
    ctrl.onDown(100f, 580f, 1f, 1f)
    measure("compound node move", 1000) { ctrl.onMove(110f + it % 2, 580f, 1f) }
    check(compound.subPaths[50].nodes[10].x == 111f)
    ctrl.onCancel()
    engine.vectorGuides.clear()
    val view = EsenhoCanvasView(context).apply {
        this.engine = engine
        setSize(1024, 1024)
        transformMatrix.reset()
        updateInverseMatrix()
    }
    repeat(256) { i ->
        engine.vectorGuides.add(VectorGuideObject.rectangle(32f + i % 16 * 64f, 32f + i / 16 * 64f, 48f, 48f))
    }
    val image = BufferedImage(1024, 1024, BufferedImage.TYPE_INT_ARGB_PRE)
    val graphics = image.createGraphics()
    graphics.setClip(460, 460, 104, 104)
    val canvas = Canvas(graphics, 1024, 1024)
    measure("clipped desktop draw", 15) { view.onDraw(canvas) }
    graphics.dispose()
    engine.vectorGuides.clear()
    ctrl.tool = VectorGuideTool.DRAW
    val samples = GuideSamples(List(2048) { i -> GuideSample(i * 2f, 300f + 80f * sin(i * .03f), .7f, i.toLong()) })
    measure("2048 moves, preview every 8", 8) {
        ctrl.onDown(0f, 300f, .7f, 1f, eventTime = 0)
        for (i in samples.points.indices) {
            val p = samples.points[i]
            ctrl.onMove(p.x, p.y, p.pressure, eventTime = p.ms)
            if (i % 8 == 7) sink = ctrl.draftGuide!!.toPath()
        }
        ctrl.onCancel()
    }
    val settings = GuideStrokeSettings()
    measure("default fit", 60) { samples.fit(settings) }
}
