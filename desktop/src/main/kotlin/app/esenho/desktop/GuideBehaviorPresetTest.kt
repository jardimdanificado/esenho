package app.esenho.desktop

import app.esenho.desktop.graphics.Color
import app.esenho.nativeengine.*
import java.io.ByteArrayOutputStream
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

internal fun guideBehaviorPresetTest(engine: EsenhoEngine) {
    engine.createDocument(400, 300, Color.TRANSPARENT)
    engine.selectPreset(BrushPresetModel.fromJson(JSONObject().put("name", "Behavior").put("id", "guide-behavior")), false)
    val ctrl = engine.vectorGuideController
    val library = ctrl.behaviorPresets
    try {
        val settings = GuideStrokeSettings(stabilization = .6f, smoothing = .35f, simplification = .45f,
            adaptive = true, preserveCorners = true, manualSpacing = true, spacing = 19f, tension = .22f,
            correctEnds = false, dynamics = GuideDynamics(pressure = GuidePressure.SPEED, minimum = .1f,
                maximum = .9f, influence = .7f, inverted = true, smoothing = .2f, profile = GuideProfile.TIPS,
                startLength = .15f, endLength = .3f, startAmount = .8f, endAmount = .6f))
        ctrl.drawSettings = settings
        ctrl.continueStroke = false
        ctrl.joinRadius = 27f
        val guide = engine.addVectorGuide(VectorGuideObject(closed = false,
            nodes = mutableListOf(VectorGuideNode(60f, 80f), VectorGuideNode(300f, 80f)),
            appearance = GuideAppearance.capture(engine)))
        val document = guide.toJson().toString()
        val token = EsenhoNativeBridge.nativePeekUndoToken()
        val preset = checkNotNull(ctrl.saveBehaviorPreset("  Teste de comportamento  "))
        check(preset.name == "Teste de comportamento" && preset.settings == settings)
        check(GuideBehaviorPreset.fromJson(preset.toJson()) == preset)
        check(ctrl.saveBehaviorPreset(" ") == null && ctrl.saveBehaviorPreset("x".repeat(61)) == null)
        check(ctrl.saveBehaviorPreset("TESTE DE COMPORTAMENTO") == null && ctrl.saveBehaviorPreset("Missing", "missing") == null)
        check(EsenhoNativeBridge.nativePeekUndoToken() == token)

        engine.currentColor = 0xffd65345.toInt()
        engine.brushSize = 47f
        val brush = checkNotNull(GuideAppearance.capture(engine))
        ctrl.drawSettings = GuideStrokeSettings(closed = true)
        ctrl.continueStroke = true
        ctrl.joinRadius = 4f
        ctrl.drawWithAppearance = false
        ctrl.showAuxiliaries = false
        ctrl.hideWhileDrawing = true
        check(ctrl.applyBehaviorPreset(preset.id))
        check(ctrl.drawSettings == settings && !ctrl.continueStroke && ctrl.joinRadius == 27f)
        check(!ctrl.drawWithAppearance && !ctrl.showAuxiliaries && ctrl.hideWhileDrawing)
        check(GuideAppearance.capture(engine)!!.copy(seed = brush.seed) == brush)
        check(guide.toJson().toString() == document && EsenhoNativeBridge.nativePeekUndoToken() == token)
        check(!ctrl.applyBehaviorPreset("missing") && !ctrl.removeBehaviorPreset("missing"))
        check(preset.toJson().keySet() == setOf("id", "name", "settings", "continueStroke", "joinRadius"))

        // A fresh controller loads the library from disk; project files do not own the library.
        val reopened = VectorGuideController(engine)
        check(reopened.behaviorPresets.first { it.id == preset.id } == preset && reopened.applyBehaviorPreset(preset.id))
        check(reopened.drawSettings == settings && !reopened.continueStroke && reopened.joinRadius == 27f)
        val bytes = ByteArrayOutputStream().also { EsenhoProjectIO.save(engine, it) }.toByteArray()
        engine.createDocument(400, 300, Color.TRANSPARENT)
        check(ctrl.behaviorPresets.any { it == preset } && ctrl.applyBehaviorPreset(preset.id))
        EsenhoProjectIO.load(engine, bytes.inputStream())
        check(engine.vectorGuides.single().toJson().toString() == document)

        ctrl.tool = VectorGuideTool.DRAW
        ctrl.showAuxiliaries = true
        ctrl.drawWithAppearance = true
        engine.guideSnapConfig.snapEnabled = false
        ctrl.onDown(55f, 180f, .2f, 1f, eventTime = 1000L)
        for (i in 1..10) ctrl.onMove(55f + i * 25f, 180f + i % 2 * 8f, .2f + i * .06f, eventTime = 1000L + i * 20)
        ctrl.onUp(330f, 180f, pressure = .8f, eventTime = 1300L)
        val drawn = engine.vectorGuides.last()
        check(drawn.stroke!!.settings == settings && drawn.appearance!!.color == brush.color && drawn.appearance!!.params[1] == brush.params[1])
        val drawnJson = drawn.toJson().toString()
        val drawnToken = EsenhoNativeBridge.nativePeekUndoToken()
        ctrl.drawSettings = settings.copy(smoothing = .8f)
        val updated = checkNotNull(ctrl.saveBehaviorPreset("Teste atualizado", preset.id))
        check(updated.id == preset.id && ctrl.behaviorPresets.count { it.id == preset.id } == 1 && preset.settings == settings)
        val adjustment = checkNotNull(ctrl.beginAdjustment())
        adjustment.update(adjustment.initial.copy(simplification = .9f))
        check(ctrl.applyBehaviorPreset(updated.id) && ctrl.adjustment == null)
        check(engine.vectorGuides.last().toJson().toString() == drawnJson && EsenhoNativeBridge.nativePeekUndoToken() == drawnToken)
        ctrl.onDown(50f, 230f, .5f, 1f)
        ctrl.onMove(150f, 235f, .8f)
        check(ctrl.paintPreview() != null)
        check(ctrl.applyBehaviorPreset(updated.id) && ctrl.paintPreview() == null && engine.vectorGuides.size == 2)
        check(EsenhoNativeBridge.nativePeekUndoToken() == drawnToken)

        val file = File(engine.context.filesDir, "esenho_guide_behavior_presets.json")
        val valid = file.readText()
        file.writeText("invalid json")
        check(engine.storageManager.loadGuideBehaviorPresets().isEmpty())
        val invalid = updated.toJson().put("id", "")
        val clamped = updated.toJson().put("id", "clamped").put("joinRadius", 500)
        clamped.getJSONObject("settings").put("stabilization", 999).getJSONObject("dynamics").put("pressure", "future")
        file.writeText(JSONArray().put(JSONObject()).put(invalid).put(updated.toJson()).put(updated.toJson()).put(clamped).toString())
        val loaded = engine.storageManager.loadGuideBehaviorPresets()
        check(loaded.size == 2 && loaded.first() == updated)
        check(loaded.last().joinRadius == 48f && loaded.last().settings.stabilization == .95f && loaded.last().settings.dynamics.pressure == GuidePressure.REAL)
        file.writeText(valid)
        check(ctrl.removeBehaviorPreset(updated.id) && ctrl.activeBehaviorPresetId == null)
        check(engine.storageManager.loadGuideBehaviorPresets() == library && ctrl.drawSettings == updated.settings)
        check(engine.vectorGuides.last().toJson().toString() == drawnJson && EsenhoNativeBridge.nativePeekUndoToken() == drawnToken)
    } finally {
        check(engine.storageManager.saveGuideBehaviorPresets(library))
        ctrl.showAuxiliaries = true
    }
    println("Desktop guide behavior presets: disk reload, project reuse, brush isolation, drawing, cancellation, validation, update and removal passed")
}
