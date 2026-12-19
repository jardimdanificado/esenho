package app.esenho.desktop

import app.esenho.desktop.graphics.*
import app.esenho.nativeengine.*

/** Width-aware geometric picking (ribbon/stroke radius + filled interiors) with zero raster preview bitmaps. */
internal fun guidePickingTest(engine: EsenhoEngine) {
    engine.createDocument(400, 300, Color.TRANSPARENT)
    engine.selectVectorGuide(null)
    engine.selectPreset(BrushPresetModel.fromJson(org.json.JSONObject().put("name", "Picking").put("id", "guide-picking")), false)
    engine.brushSize = 100f
    engine.brushOpacity = 1f
    engine.currentColor = 0xff19568b.toInt()
    engine.guideSnapConfig.snapEnabled = false
    engine.guidePreviewEnabled = true
    val style = checkNotNull(GuideAppearance.capture(engine))
    val ctrl = engine.vectorGuideController
    ctrl.showAuxiliaries = false
    ctrl.nodeAdditiveSelect = false
    ctrl.guideAdditiveSelect = false

    fun line(y: Float = 140f) = VectorGuideObject(
        closed = false,
        appearance = style,
        nodes = mutableListOf(VectorGuideNode(80f, y), VectorGuideNode(320f, y)),
    )
    fun scene(vararg guides: VectorGuideObject) {
        ctrl.onCancel()
        ctrl.tool = VectorGuideTool.NODES
        engine.vectorGuides.clear()
        engine.vectorGuides.addAll(guides)
        engine.selectVectorGuide(null)
        ctrl.selectedNodeIndices.clear()
        ctrl.selectedNodeIndex = -1
    }
    fun pick(x: Float, y: Float, expected: VectorGuideObject?, zoom: Float = 1f) {
        ctrl.onDown(x, y, 1f, zoom)
        ctrl.onUp(x, y)
        check(engine.selectedVectorGuideId == expected?.id) {
            "Pick ($x,$y), zoom=$zoom, tool=${ctrl.tool}: expected ${expected?.id}, got ${engine.selectedVectorGuideId}"
        }
    }

    // Thick stroke is pickable across its full visual radius (50 px) even with auxiliaries hidden.
    val thick = line()
    scene(thick)
    val edgeY = 140f - 48f
    check(140f - edgeY > HandleMetrics.NODE_HIT_DP + 4f)
    val before = thick.toJson().toString()
    val raster = engine.rasterBitmap()!!.toImage().getRGB(0, 0, 400, 300, null, 0, 400)
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    for (tool in listOf(VectorGuideTool.NODES, VectorGuideTool.TRANSFORM)) {
        ctrl.tool = tool
        pick(200f, edgeY, thick)
        ctrl.onDown(200f, edgeY, 1f, 1f)
        ctrl.onMove(201f, edgeY + 1f, 1f)
        ctrl.onUp(201f, edgeY + 1f)
    }
    check(thick.toJson().toString() == before && EsenhoNativeBridge.nativePeekUndoToken() == token)
    check(raster.contentEquals(engine.rasterBitmap()!!.toImage().getRGB(0, 0, 400, 300, null, 0, 400)))
    check(!engine.canUndo)

    // Closed SOLID_FILL respects evenOdd holes; lower guide wins inside the hole.
    val box = VectorGuideObject.rectangle(200f, 150f, 160f, 120f).apply {
        applyMode = VectorGuideApplyMode.SOLID_FILL
        appearance = GuideAppearance.solid(engine)
    }
    val ring = box.copy(
        nodes = box.nodes.mapTo(mutableListOf()) { it.copy() },
        evenOdd = true,
        subPaths = mutableListOf(VectorGuideContour(VectorGuideObject.rectangle(200f, 150f, 80f, 60f).nodes, true)),
    )
    val lower = line(150f).copy(appearance = style.copy(params = style.params.toMutableList().apply { set(1, 8) }))
    scene(lower, ring)
    pick(200f, 150f, lower)
    pick(150f, 150f, ring)
    pick(162f, 150f, lower)

    // Locked, hidden, or hidden-group upper guides pass picking through.
    val upper = line(150f)
    scene(lower, upper)
    pick(200f, 150f, upper)
    upper.locked = true
    pick(200f, 150f, lower)
    upper.locked = false
    upper.visible = false
    pick(200f, 150f, lower)
    upper.visible = true
    val group = engine.createRasterLayerGroup("Hidden paint")
    engine.moveVectorGuideToRasterGroup(upper.id, group.id)
    group.visible = false
    pick(200f, 150f, lower)
    group.visible = true
    engine.moveVectorGuideToRasterGroup(upper.id, null)

    // Variable-width ribbon hit-testing honors tapered ends.
    val tapered = VectorGuideObject(
        closed = false,
        appearance = style.copy(params = style.params.toMutableList().apply { set(1, 80) }),
        stroke = GuideStroke(
            GuideSamples((0..10).map { i -> GuideSample(80f + i * 24f, 150f, 1f, i * 20L) }),
            GuideStrokeSettings(dynamics = GuideDynamics(pressure = GuidePressure.FIXED, fixed = 1f, profile = GuideProfile.TIPS, startLength = 0.5f, endLength = 0.5f)),
        ),
        nodes = mutableListOf(VectorGuideNode(80f, 150f), VectorGuideNode(320f, 150f)),
    )
    scene(tapered)
    pick(200f, 150f - 36f, tapered) // Thick center hits.
    pick(84f, 150f - 36f, null) // Tapered tip misses outside narrow tip width.

    // Hidden auxiliaries ignore handle drags until shown.
    val handled = line().copy(appearance = lower.appearance).apply { nodes.first().outX = 130f; nodes.first().outY = 80f }
    scene(handled)
    engine.selectVectorGuide(handled.id)
    ctrl.selectedNodeIndices.add(0)
    val nodes = handled.nodes.map { it.copy() }
    ctrl.onDown(80f, 140f, 1f, 1f)
    ctrl.onMove(105f, 160f, 1f)
    ctrl.onUp(105f, 160f)
    check(handled.nodes == nodes && ctrl.selectedNodeIndices == setOf(0))
    pick(130f, 80f, null)
    ctrl.showAuxiliaries = true
    engine.selectVectorGuide(handled.id)
    ctrl.onDown(80f, 140f, 1f, 1f)
    ctrl.onUp(90f, 150f)
    check(handled.nodes.first().x == 90f && handled.nodes.first().y == 150f)
    check(engine.undo())
    ctrl.showAuxiliaries = false

    // Transform drags across the stroke edge in one undo step.
    scene(thick)
    ctrl.tool = VectorGuideTool.TRANSFORM
    val originalNodes = thick.nodes.map { it.copy() }
    ctrl.onDown(200f, edgeY, 1f, 1f)
    ctrl.onMove(215f, edgeY + 10f, 1f)
    ctrl.onUp(230f, edgeY + 20f)
    check(thick.nodes == originalNodes.map { it.copy().apply { move(30f, 20f) } })
    check(engine.undo() && engine.vectorGuides.single().nodes == originalNodes)
    check(engine.redo())

    // Disabling both preview and auxiliaries disables picking cleanly.
    engine.guidePreviewEnabled = false
    ctrl.showAuxiliaries = false
    pick(200f, 140f, null)
    engine.guidePreviewEnabled = true

    // Auxiliary-only shapes retain accurate interior/segment selection, including holes.
    val technical = ring.copy(appearance = null)
    scene(technical)
    ctrl.showAuxiliaries = true
    pick(145f, 150f, technical)
    pick(200f, 150f, null)

    // Drawing over paint obeys Novo/Continuar.
    for (zoom in listOf(.5f, 4f)) {
        val far = line(150f)
        val near = line(155f)
        scene(far, near)
        ctrl.tool = VectorGuideTool.DRAW
        ctrl.drawSettings = GuideStrokeSettings(stabilization = 0f)
        ctrl.joinRadius = 18f
        ctrl.continueStroke = false
        ctrl.onDown(80f, 155f, 1f, zoom)
        ctrl.onUp(100f, 180f)
        check(engine.vectorGuides.size == 3 && near.nodes.size == 2 && far.nodes.size == 2)
        check(engine.undo())
        engine.selectVectorGuide(far.id)
        ctrl.continueStroke = true
        ctrl.onDown(320f, 154f, 1f, zoom)
        ctrl.onUp(350f, 175f)
        check(engine.vectorGuides.size == 2 && engine.selectedVectorGuideId == near.id)
        check(engine.vectorGuides.first { it.id == near.id }.nodes.last().x == 350f)
        check(engine.vectorGuides.first { it.id == far.id }.nodes.last().x == 320f)
        check(engine.undo())
    }
    println("Desktop guide picking: width-aware stroke/ribbon, holes, locks, groups, zoom and draw endpoint behavior passed")
}
