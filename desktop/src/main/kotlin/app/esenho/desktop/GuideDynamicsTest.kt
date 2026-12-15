package app.esenho.desktop

import app.esenho.desktop.graphics.*
import app.esenho.nativeengine.*
import java.io.ByteArrayOutputStream
import kotlin.math.abs

internal fun guideDynamicsTest(engine: EsenhoEngine) {
    engine.createDocument(300, 200, Color.TRANSPARENT)
    engine.selectPreset(BrushPresetModel.fromJson(org.json.JSONObject().put("name", "Dynamics").put("id", "guide-dynamics")), false)
    engine.brushSize = 24f
    engine.brushOpacity = .55f
    engine.currentColor = 0xff19568b.toInt()
    engine.setPresetParam(39, 1)
    engine.setPresetParam(40, 1)
    engine.guideSnapConfig.snapEnabled = false
    val ctrl = engine.vectorGuideController
    ctrl.tool = VectorGuideTool.DRAW
    ctrl.continueStroke = false
    ctrl.drawWithAppearance = true
    val settings = GuideStrokeSettings(stabilization = 0f, simplification = 1f)
    ctrl.drawSettings = settings
    fun pixels(preview: Boolean = false): IntArray {
        val bmp = Bitmap(300, 200)
        engine.drawGuidePaint(Canvas(bmp), preview = preview)
        return IntArray(300 * 200).also { bmp.getPixels(it, 0, 300, 0, 0, 300, 200); bmp.recycle() }
    }
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    ctrl.onDown(50f, 80f, .2f, 1f, eventTime = 1000)
    ctrl.onMove(100f, 80f, .4f, eventTime = 1100)
    ctrl.onMove(150f, 80f, .9f, eventTime = 1110)
    ctrl.onMove(200f, 80f, .3f, eventTime = 1120)
    val draft = ctrl.paintPreview()!!
    val live = pixels(preview = true)
    check(live.any { it != 0 } && pixels().all { it == 0 }) { "Draft leaked into export or failed to render" }
    check(EsenhoNativeBridge.nativePeekUndoToken() == token)
    ctrl.onUp(200f, 80f, .3f, 1120)
    fun current() = engine.vectorGuides.single()
    check(current().appearance!!.seed == draft.appearance!!.seed && live.contentEquals(pixels())) {
        "Release changed the brush texture or stamped the endpoint twice"
    }
    val original = current().stroke!!.original!!
    val raw = current().sampleContours().single().map { it.third }
    for (profile in GuideProfile.entries) {
        val edit = ctrl.beginAdjustment()!!
        edit.update(edit.initial.copy(dynamics = GuideDynamics(profile = profile, startLength = .2f)))
        check(edit.preview.sampleContours().single().map { it.third } == raw) { "$profile changed recorded pressure" }
        check(edit.preview.stroke!!.original === original)
        ctrl.finishAdjustment(false)
    }
    fun pressure(d: GuideDynamics): List<Triple<Float, Float, Float>> {
        val edit = GuideStrokeAdjustment(current())
        edit.update(edit.initial.copy(dynamics = d))
        return edit.preview.sampleContours().single()
    }
    check(pressure(GuideDynamics(pressure = GuidePressure.FIXED, fixed = .25f)).all { abs(it.third - .25f) < .0001f })
    val mapped = pressure(GuideDynamics(minimum = .2f, maximum = .8f, influence = .5f, inverted = true))
    check(abs(mapped.first().third - .74f) < .001f)
    val speed = pressure(GuideDynamics(pressure = GuidePressure.SPEED))
    check(speed.first().third > speed.last().third + .3f) { "Speed pressure ignores timestamps" }
    val smooth = pressure(GuideDynamics(smoothing = .8f))
    check(smooth.maxOf { it.third } < raw.max())

    // A width-only adjustment must keep hand-edited anchors and handles exactly as they are.
    engine.updateVectorGuide(current().id) { g -> g.nodes.first().move(0f, 20f) }
    val nodes = current().nodes.map { it.copy() }
    val edit = ctrl.beginAdjustment()!!
    val dynamics = GuideDynamics(pressure = GuidePressure.FIXED, fixed = .65f,
        profile = GuideProfile.TIPS, startLength = .35f, endLength = .8f, startAmount = .6f)
    edit.update(edit.initial.copy(dynamics = dynamics))
    check(edit.preview.nodes == nodes)
    ctrl.finishAdjustment(true)
    val painted = pixels()
    check(current().nodes == nodes && engine.undo() && engine.redo())
    val saved = ByteArrayOutputStream().also { EsenhoProjectIO.save(engine, it) }
    EsenhoProjectIO.load(engine, saved.toByteArray().inputStream())
    check(current().stroke!!.settings.dynamics == dynamics && current().nodes == nodes && pixels().contentEquals(painted))
    check(current().stroke!!.original!!.points == original.points)
    val beforeBake = engine.getRenderBitmap()!!.toImage().getRGB(0, 0, 300, 200, null, 0, 300)
    check(engine.applyVectorGuide(current().id))
    val afterBake = engine.getRenderBitmap()!!.toImage().getRGB(0, 0, 300, 200, null, 0, 300)
    check(beforeBake.indices.all { i -> (0..24 step 8).all { shift ->
        abs((beforeBake[i] ushr shift and 255) - (afterBake[i] ushr shift and 255)) <= 1
    } }) { "Baking guide dynamics changed pixels" }
    check(engine.undo())

    // Uniform width keeps pressure-driven flow, and the native brush is restored after applying.
    val line = current().copy(nodes = mutableListOf(VectorGuideNode(50f, 80f), VectorGuideNode(200f, 80f)),
        stroke = GuideStroke(original, settings.copy(dynamics = GuideDynamics(profile = GuideProfile.UNIFORM))))
    val image = line.paintImage(engine)!!
    fun thickness(x: Int) = (0 until image.bitmap.height).count { image.bitmap.getPixel(x - image.x, it) ushr 24 > 3 }
    check(abs(thickness(70) - thickness(150)) <= 2) { "Uniform width still follows pressure" }
    val naturalLine = line.copy(stroke = line.stroke!!.copy(settings = settings))
    check(line.sampleContours() == naturalLine.sampleContours())
    val closed = line.copy(closed = true)
    val naturalClosed = closed.copy(stroke = closed.stroke!!.copy(settings = settings))
    check(closed.paintImage(engine)!!.bitmap.rgbaBuffer == naturalClosed.paintImage(engine)!!.bitmap.rgbaBuffer)
    val short = line.copy(nodes = mutableListOf(VectorGuideNode(50f, 80f), VectorGuideNode(51f, 80f)),
        stroke = line.stroke!!.copy(settings = settings.copy(dynamics = GuideDynamics(profile = GuideProfile.TIPS))))
    check(short.paintImage(engine)!!.bitmap.toImage().getRGB(0, 0, short.cachedPaint!!.bitmap.width,
        short.cachedPaint!!.bitmap.height, null, 0, short.cachedPaint!!.bitmap.width).any { it ushr 24 > 0 })
    val overlap = GuideDynamics(startLength = .8f, endLength = .8f)
    check(abs(overlap.widthAt(.5f) - .390625f) < .0001f) { "Overlapping tips changed their configured lengths" }

    engine.guideSnapConfig.snapEnabled = false
    ctrl.drawSettings = settings
    ctrl.continueStroke = true
    ctrl.joinRadius = 18f
    check(VectorGuideController(engine).continueStroke && VectorGuideController(engine).joinRadius == 18f)
    for (zoom in listOf(.5f, 4f)) {
        val end = current().nodes.last()
        ctrl.hover(end.x + 17f / zoom, end.y, zoom, false)
        check(ctrl.candidate === end)
        ctrl.hover(end.x + 19f / zoom, end.y, zoom, false)
        check(ctrl.candidate == null)
        for (start in listOf(false, true)) {
            val base = current().toJson().toString()
            val count = current().nodes.size
            val endpoint = if (start) current().nodes.first() else current().nodes.last()
            val x = endpoint.x; val y = endpoint.y
            val to = if (start) x - 25f else x + 25f
            val undo = EsenhoNativeBridge.nativePeekUndoToken()
            ctrl.onDown(x, y, .6f, zoom, eventTime = 2000)
            ctrl.onMove(to, y, .7f, eventTime = 2100)
            check(ctrl.paintPreview()!!.id == current().id && current().toJson().toString() == base)
            check(EsenhoNativeBridge.nativePeekUndoToken() == undo)
            pixels(preview = true)
            ctrl.onCancel()
            check(ctrl.paintPreview() == null && current().toJson().toString() == base)
            ctrl.onDown(x, y, .6f, zoom, eventTime = 2000)
            ctrl.onUp(to, y, .7f, 2100)
            check(current().nodes.size > count)
            check((if (start) current().nodes.first().x else current().nodes.last().x) == to)
            check(engine.undo() && current().toJson().toString() == base)
        }
        ctrl.continueStroke = false
        val end2 = current().nodes.last()
        ctrl.onDown(end2.x, end2.y, .4f, zoom, eventTime = 3000)
        ctrl.onUp(end2.x + 25f, end2.y + 3f, .4f, 3100)
        check(engine.vectorGuides.size == 2) { "New stroke joined an existing endpoint" }
        check(engine.undo())
        ctrl.continueStroke = true
    }
    fun rasterApply(guide: VectorGuideObject): Bitmap {
        val result = Bitmap(300, 200)
        check(VectorGuideApplicator.applyToActiveLayer(engine, guide))
        check(EsenhoNativeBridge.nativeLayerGetBitmap(engine.activeLayerIndex, result))
        check(engine.undo())
        return result
    }
    val naturalBefore = rasterApply(naturalLine)
    val uniformRaster = rasterApply(line)
    // Layer snapshots contain straight RGBA; guide images contain premultiplied RGBA.
    check((0 until 300 * 200).all { i ->
        val x = i % 300 - image.x; val y = i / 300 - image.y
        val expected = if (x in 0 until image.bitmap.width && y in 0 until image.bitmap.height)
            image.bitmap.rgbaBuffer.getInt((y * image.bitmap.width + x) * 4) else 0
        val actual = uniformRaster.rgbaBuffer.getInt(i * 4)
        val alpha = actual ushr 24
        abs(alpha - (expected ushr 24)) <= 1 && (0..16 step 8).all { shift ->
            abs(((actual ushr shift and 255) * alpha + 127) / 255 - (expected ushr shift and 255)) <= 1
        }
    }) { "Uniform width differs between guide and active layer after converting alpha" }
    fun rasterThickness(bitmap: Bitmap, x: Int) = (0 until bitmap.height).count { y -> bitmap.getPixel(x, y) ushr 24 > 8 }
    check(abs(rasterThickness(uniformRaster, 70) - rasterThickness(uniformRaster, 150)) <= 1) {
        "Uniform width still follows pressure: ${rasterThickness(uniformRaster, 70)} vs ${rasterThickness(uniformRaster, 150)}"
    }
    check(rasterThickness(naturalBefore, 150) > rasterThickness(naturalBefore, 70) + 2) {
        "Real pressure no longer changes the natural brush width"
    }
    check(engine.getPresetParam(39) == 1) { "Uniform width leaked into the next brush stroke" }
    check(naturalBefore.rgbaBuffer == rasterApply(naturalLine).rgbaBuffer) { "Uniform width changed the following native stroke" }
    println("Guide dynamics: pressure, profiles, painted preview, release, edit, reload, bake and endpoint modes passed")
}
