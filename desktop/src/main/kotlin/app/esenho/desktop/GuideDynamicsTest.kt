package app.esenho.desktop

import app.esenho.desktop.graphics.*
import app.esenho.nativeengine.*
import java.io.ByteArrayOutputStream
import kotlin.math.abs

internal fun guideDynamicsTest(engine: EsenhoEngine) {
    engine.createDocument(300, 200, Color.TRANSPARENT)
    engine.selectVectorGuide(null)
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
    val settings = GuideStrokeSettings(stabilization = 0f, simplification = 1f)
    ctrl.drawSettings = settings

    fun appliedPixels(guide: VectorGuideObject): IntArray {
        val temp = guide.deepCopy().copy(id = java.util.UUID.randomUUID().toString())
        val added = engine.addVectorGuide(temp)
        val before = engine.rasterBitmap()!!.let { bmp ->
            IntArray(300 * 200).also { bmp.getPixels(it, 0, 300, 0, 0, 300, 200) }
        }
        check(engine.getRenderBitmap()!!.let { bmp ->
            IntArray(300 * 200).also { bmp.getPixels(it, 0, 300, 0, 0, 300, 200) }
        }.contentEquals(before)) { "Unapplied guide leaked into getRenderBitmap()" }
        check(engine.applyVectorGuide(added.id))
        val bmp = Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888)
        check(EsenhoNativeBridge.nativeLayerGetBitmap(engine.activeLayerIndex, bmp))
        val out = IntArray(300 * 200).also { bmp.getPixels(it, 0, 300, 0, 0, 300, 200) }
        check(engine.undo())
        engine.removeVectorGuide(added.id)
        return out
    }

    val token = EsenhoNativeBridge.nativePeekUndoToken()
    ctrl.onDown(50f, 80f, .2f, 1f, eventTime = 1000)
    ctrl.onMove(100f, 80f, .4f, eventTime = 1100)
    ctrl.onMove(150f, 80f, .9f, eventTime = 1110)
    ctrl.onMove(200f, 80f, .3f, eventTime = 1120)
    val draft = ctrl.draftGuide!!
    check(draft.appearance == null && draft.nodes.isNotEmpty())
    check(EsenhoNativeBridge.nativePeekUndoToken() == token)
    ctrl.onUp(200f, 80f, .3f, 1120)
    fun current() = engine.vectorGuides.single()
    check(current().appearance == null) { "Drawn guide captured its own brush" }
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

    // A width-only adjustment keeps hand-edited anchors and handles intact, and builds a variable vector ribbon.
    engine.updateVectorGuide(current().id) { g -> g.nodes.first().move(0f, 20f) }
    val nodes = current().nodes.map { it.copy() }
    val edit = ctrl.beginAdjustment()!!
    val dynamics = GuideDynamics(
        pressure = GuidePressure.FIXED, fixed = .65f,
        profile = GuideProfile.TIPS, startLength = .35f, endLength = .8f, startAmount = .6f,
    )
    edit.update(edit.initial.copy(dynamics = dynamics))
    check(edit.preview.nodes == nodes)
    ctrl.finishAdjustment(true)
    val savedDynamics = current().stroke!!.settings.dynamics
    check(savedDynamics.widthAt(0f) < savedDynamics.widthAt(.5f) && savedDynamics.widthAt(1f) < savedDynamics.widthAt(.5f))
    val appliedBeforeSave = appliedPixels(current().deepCopy())
    check(current().nodes == nodes && engine.undo() && engine.redo())
    val saved = ByteArrayOutputStream().also { EsenhoProjectIO.save(engine, it) }
    EsenhoProjectIO.load(engine, saved.toByteArray().inputStream())
    check(current().stroke!!.settings.dynamics == dynamics && current().nodes == nodes)
    check(current().stroke!!.original!!.points == original.points)
    check(appliedPixels(current().deepCopy()).contentEquals(appliedBeforeSave))

    // Uniform width keeps pressure-driven flow without tapering size.
    val line = current().copy(
        nodes = mutableListOf(VectorGuideNode(50f, 80f), VectorGuideNode(200f, 80f)),
        stroke = GuideStroke(original, settings.copy(dynamics = GuideDynamics(profile = GuideProfile.UNIFORM))),
    )
    ctrl.drawSettings = ctrl.drawSettings.copy(dynamics = GuideDynamics(profile = GuideProfile.UNIFORM))
    val uniformPixels = appliedPixels(line)
    fun rasterThickness(pixels: IntArray, x: Int) = (0 until 200).count { y -> pixels[y * 300 + x] ushr 24 > 8 }
    check(abs(rasterThickness(uniformPixels, 70) - rasterThickness(uniformPixels, 150)) <= 2) {
        "Uniform width still follows pressure"
    }
    ctrl.drawSettings = ctrl.drawSettings.copy(dynamics = GuideDynamics(profile = GuideProfile.NATURAL))
    val naturalLine = line.copy(stroke = line.stroke!!.copy(settings = settings))
    val naturalPixels = appliedPixels(naturalLine)
    check(rasterThickness(naturalPixels, 150) > rasterThickness(naturalPixels, 70) + 2) {
        "Real pressure no longer changes natural brush width"
    }
    val closed = line.copy(closed = true)
    val naturalClosed = closed.copy(stroke = closed.stroke!!.copy(settings = settings))
    check(appliedPixels(closed).contentEquals(appliedPixels(naturalClosed)))
    ctrl.drawSettings = ctrl.drawSettings.copy(dynamics = GuideDynamics(profile = GuideProfile.TIPS))
    val short = line.copy(
        nodes = mutableListOf(VectorGuideNode(50f, 80f), VectorGuideNode(51f, 80f)),
        stroke = line.stroke!!.copy(settings = settings.copy(dynamics = GuideDynamics(profile = GuideProfile.TIPS))),
    )
    check(appliedPixels(short).any { it ushr 24 > 0 })
    val overlap = GuideDynamics(startLength = .8f, endLength = .8f)
    check(abs(overlap.widthAt(.5f) - .390625f) < .0001f) { "Overlapping tips changed their configured lengths" }

    // Continue / New stroke endpoint handling across zoom levels.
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
            check(ctrl.draftGuide != null && current().toJson().toString() == base)
            check(EsenhoNativeBridge.nativePeekUndoToken() == undo)
            ctrl.onCancel()
            check(ctrl.draftGuide == null && current().toJson().toString() == base)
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
    check(engine.getPresetParam(39) == 1) { "Uniform width leaked into the next brush stroke" }
    println("Guide dynamics: pressure, profiles, release, edit, reload, apply and endpoint modes passed")
}
