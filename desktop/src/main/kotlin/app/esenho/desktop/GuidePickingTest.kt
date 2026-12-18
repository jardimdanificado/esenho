package app.esenho.desktop

import app.esenho.desktop.graphics.*
import app.esenho.nativeengine.*

/** Real brush alpha, shared controller gestures, and document/history isolation. */
internal fun guidePickingTest(engine: EsenhoEngine) {
    engine.createDocument(400, 300, Color.TRANSPARENT)
    engine.selectPreset(BrushPresetModel.fromJson(org.json.JSONObject().put("name", "Picking").put("id", "guide-picking")), false)
    engine.brushSize = 100f
    engine.brushOpacity = 1f
    engine.currentColor = 0xff19568b.toInt()
    engine.guideSnapConfig.snapEnabled = false
    val style = checkNotNull(GuideAppearance.capture(engine))
    val ctrl = engine.vectorGuideController
    ctrl.showAuxiliaries = false
    ctrl.nodeAdditiveSelect = false
    ctrl.guideAdditiveSelect = false
    fun line(y: Float = 140f) = VectorGuideObject(closed = false, appearance = style,
        nodes = mutableListOf(VectorGuideNode(80f, y), VectorGuideNode(320f, y)))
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
    val thick = line()
    scene(thick)
    val image = checkNotNull(thick.paintImage(engine))
    val edgeY = (0 until image.bitmap.height).first { image.bitmap.getPixel(200 - image.x, it) ushr 24 > 32 } + image.y
    check(140f - edgeY > HandleMetrics.NODE_HIT_DP + 4f) { "Fixture must exceed the old centerline hit radius" }
    val before = thick.toJson().toString()
    val params = GuideAppearance.capture(engine)!!
    val raster = engine.rasterBitmap()!!.toImage().getRGB(0, 0, 400, 300, null, 0, 400)
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    for (tool in listOf(VectorGuideTool.NODES, VectorGuideTool.TRANSFORM)) {
        ctrl.tool = tool
        pick(200f, edgeY + .5f, thick)
        ctrl.onDown(200f, edgeY + .5f, 1f, 1f)
        ctrl.onMove(201f, edgeY + 1.5f, 1f)
        ctrl.onUp(201f, edgeY + 1.5f)
    }
    check(thick.toJson().toString() == before && EsenhoNativeBridge.nativePeekUndoToken() == token)
    check(GuideAppearance.capture(engine)!!.copy(seed = params.seed) == params)
    check(raster.contentEquals(engine.rasterBitmap()!!.toImage().getRGB(0, 0, 400, 300, null, 0, 400)))
    check(!engine.canUndo) { "Selection or jitter created an undo entry" }

    // The 3 dp margin stays constant, even when a document pixel spans many screen pixels.
    val box = VectorGuideObject.rectangle(200f, 150f, 160f, 120f).apply {
        applyMode = VectorGuideApplyMode.SOLID_FILL
        appearance = GuideAppearance.solid(engine)
    }
    for (density in listOf(1f, 3f)) for (zoom in listOf(.05f, .5f, 4f, 40f)) {
        HandleMetrics.density = density
        scene(box)
        pick(120f - 2f * density / zoom, 150f, box, zoom)
        pick(120f - 4f * density / zoom, 150f, null, zoom)
    }
    HandleMetrics.density = 1f

    // Exact visible paint wins over a nearby upper edge; holes pass through to lower paint.
    val ring = box.copy(nodes = box.nodes.mapTo(mutableListOf()) { it.copy() }, evenOdd = true,
        subPaths = mutableListOf(VectorGuideContour(VectorGuideObject.rectangle(200f, 150f, 80f, 60f).nodes, true)))
    val lower = line(150f).copy(appearance = style.copy(params = style.params.toMutableList().apply { set(1, 8) }))
    scene(lower, ring)
    pick(200f, 150f, lower)
    pick(150f, 150f, ring)
    pick(162f, 150f, lower) // Inside the hole, within the upper guide's margin.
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

    // Transparent styles and gaps in a hatch never acquire a bounding-box hit.
    for (appearance in listOf(style.copy(enabled = false), style.copy(color = 0),
        style.copy(params = style.params.toMutableList().apply { set(2, 0) }))) {
        val transparent = line().copy(appearance = appearance)
        scene(transparent)
        pick(200f, 140f, null)
    }
    val hatch = box.copy(applyMode = VectorGuideApplyMode.BRUSH_FILL,
        appearance = style.copy(params = style.params.toMutableList().apply { set(1, 2) }),
        fillConfig = VectorGuideFillConfig(spacing = 35f, angleDeg = 0f, jitter = 0f, seed = 123))
    scene(hatch)
    val hatchImage = checkNotNull(hatch.paintImage(engine))
    val gapY = (105..195).first { !hatchImage.containsPaint(200f, it.toFloat(), 5f) }
    val inkY = (105..195).first { hatchImage.containsPaint(200f, it.toFloat(), 0f) }
    pick(200f, gapY.toFloat(), null)
    pick(200f, inkY.toFloat(), hatch)

    // Hidden anchors/handles and invisible marquee regions cannot edit the selected guide.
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

    // Paint outside the geometric bounds can start a move; one drag is one undo.
    scene(thick)
    ctrl.tool = VectorGuideTool.TRANSFORM
    val originalNodes = thick.nodes.map { it.copy() }
    ctrl.onDown(200f, edgeY + .5f, 1f, 1f)
    ctrl.onMove(215f, edgeY + 10.5f, 1f)
    ctrl.onUp(230f, edgeY + 20.5f)
    check(thick.nodes == originalNodes.map { it.copy().apply { move(30f, 20f) } })
    check(engine.undo() && engine.vectorGuides.single().nodes == originalNodes)
    check(engine.redo())
    scene(ring, lower)
    ctrl.tool = VectorGuideTool.TRANSFORM
    ctrl.showAuxiliaries = true
    engine.selectVectorGuide(ring.id)
    pick(200f, 150f, lower) // Transparent interior of selected bounds cannot steal another guide.
    ctrl.showAuxiliaries = false
    pick(390f, 290f, null)
    val blankToken = EsenhoNativeBridge.nativePeekUndoToken()
    val blankState = engine.vectorGuides.map { it.toJson().toString() }
    ctrl.onDown(390f, 290f, 1f, 1f)
    ctrl.onUp(360f, 250f)
    check(engine.selectedVectorGuideId == null && EsenhoNativeBridge.nativePeekUndoToken() == blankToken)
    check(engine.vectorGuides.map { it.toJson().toString() } == blankState)
    ctrl.guideAdditiveSelect = true
    pick(200f, 150f, lower)
    pick(140f, 100f, ring)
    check(engine.selectedVectorGuideIds == setOf(lower.id, ring.id))
    pick(140f, 100f, lower)
    ctrl.guideAdditiveSelect = false

    // Auxiliary-only shapes retain accurate interior/segment selection, including holes.
    val technical = ring.copy(appearance = null)
    scene(technical)
    ctrl.showAuxiliaries = true
    pick(145f, 150f, technical)
    pick(200f, 150f, null)
    val diagonal = VectorGuideObject(closed = false, nodes = mutableListOf(VectorGuideNode(40f, 40f), VectorGuideNode(300f, 200f)))
    scene(diagonal)
    pick(170f, 120f, diagonal, 40f)
    ctrl.showAuxiliaries = false
    pick(170f, 120f, null, 40f)

    // Drawing over paint obeys Novo/Continuar, never paint selection.
    for (zoom in listOf(.5f, 4f)) {
        val far = line(150f)
        val near = line(155f)
        scene(far, near)
        ctrl.tool = VectorGuideTool.DRAW
        ctrl.drawSettings = GuideStrokeSettings(stabilization = 0f)
        ctrl.drawWithAppearance = true
        ctrl.joinRadius = 18f
        ctrl.continueStroke = false
        ctrl.onDown(80f, 155f, 1f, zoom)
        ctrl.onUp(100f, 180f)
        check(engine.vectorGuides.size == 3 && near.nodes.size == 2 && far.nodes.size == 2)
        check(engine.undo())
        engine.selectVectorGuide(far.id) // Active selection must not override the nearest endpoint.
        ctrl.continueStroke = true
        ctrl.onDown(320f, 154f, 1f, zoom)
        ctrl.onUp(350f, 175f)
        check(engine.vectorGuides.size == 2 && engine.selectedVectorGuideId == near.id)
        check(engine.vectorGuides.first { it.id == far.id }.nodes.size == 2)
        check(engine.undo())
        ctrl.onDown(200f, 150f, 1f, zoom)
        ctrl.onUp(200f, 185f)
        check(engine.vectorGuides.size == 3) { "Continue joined the body of another stroke" }
        check(engine.undo())
    }
    for (excluded in 0..4) {
        val bottom = line(150f)
        val top = line(150f)
        scene(bottom, top)
        ctrl.tool = VectorGuideTool.DRAW
        engine.selectVectorGuide(bottom.id)
        when (excluded) {
            1 -> top.locked = true
            2 -> top.visible = false
            3 -> { engine.moveVectorGuideToRasterGroup(top.id, group.id); group.visible = false }
            4 -> top.closed = true
        }
        ctrl.onDown(320f, 150f, 1f, 1f)
        ctrl.onUp(350f, 175f)
        check(engine.selectedVectorGuideId == (if (excluded == 0) top.id else bottom.id)) {
            "Endpoint ties must follow paint order and skip ineligible guides"
        }
        check(engine.undo())
        group.visible = true
    }
    ctrl.showAuxiliaries = true
    val normalHit = HandleMetrics.handleDp(HandleMetrics.NODE_HIT_DP, 1f)
    HandleMetrics.largeHandles = true
    try {
        val largeHit = HandleMetrics.handleDp(HandleMetrics.NODE_HIT_DP, 1f)
        check(largeHit > normalHit * 1.5f && HandleMetrics.rotOffsetScale > 1f) {
            "Large handles must enlarge node hits and rotation handle offset: normal=$normalHit large=$largeHit"
        }
        val midOffset = (normalHit + largeHit) * 0.5f
        val nodeTest = VectorGuideObject(closed = false,
            nodes = mutableListOf(VectorGuideNode(80f, 140f), VectorGuideNode(320f, 140f)))
        scene(nodeTest)
        ctrl.showAuxiliaries = true
        engine.selectVectorGuide(nodeTest.id)
        HandleMetrics.largeHandles = false
        ctrl.onDown(80f, 140f - midOffset, 1f, 1f)
        ctrl.onMove(95f, 155f, 1f)
        ctrl.onUp(95f, 155f)
        check(nodeTest.nodes.first().x == 80f) { "Normal handle size grabbed node at $midOffset" }
        engine.selectVectorGuide(nodeTest.id)
        HandleMetrics.largeHandles = true
        ctrl.onDown(80f, 140f - midOffset, 1f, 1f)
        ctrl.onMove(95f, 155f, 1f)
        ctrl.onUp(95f, 155f)
        check(nodeTest.nodes.first().x == 95f) { "Large handles failed to grab node at $midOffset" }
    } finally {
        HandleMetrics.largeHandles = false
    }
    println("Desktop guide picking: visible alpha, overlap, holes, hatches, locks, hidden handles, history, zoom, density and drawing modes passed")
}
