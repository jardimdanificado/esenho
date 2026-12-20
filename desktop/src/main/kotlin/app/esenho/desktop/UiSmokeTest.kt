package app.esenho.desktop

import java.awt.Component
import java.awt.Container
import java.io.File
import java.awt.event.MouseEvent
import app.esenho.nativeengine.*
import kotlinx.coroutines.delay
import javax.imageio.ImageIO
import org.jetbrains.skia.Image
import org.jetbrains.skiko.SkiaLayer

internal var desktopUiTestCanvas: app.esenho.ui.EsenhoCanvasView? = null

internal var desktopUiTestCommand: ((String) -> Unit)? = null

private fun children(component: Component): Sequence<Component> = sequence {
    yield(component)
    if (component is Container) component.components.forEach { yieldAll(children(it)) }
}

/** Captures this application's actual Compose framebuffer, including canvas and overlays. */
fun captureEditor(window: java.awt.Window, output: File) {
    val windows =
        java.awt.Window.getWindows().filter { candidate ->
            candidate.isShowing && generateSequence(candidate) { it.owner }.any { it === window }
        }
    val layers =
        windows
            .flatMap { children(it).filterIsInstance<SkiaLayer>().toList() }
            .filter { it.isShowing }
    check(layers.isNotEmpty())
    val bounds =
        layers
            .map { java.awt.Rectangle(it.locationOnScreen, it.size) }
            .reduce { a, b -> a.union(b) }
    val result =
        java.awt.image.BufferedImage(
            bounds.width,
            bounds.height,
            java.awt.image.BufferedImage.TYPE_INT_ARGB,
        )
    val graphics = result.createGraphics()
    try {
        for (layer in layers) {
            val point = layer.locationOnScreen
            val bitmap = layer.screenshot() ?: continue
            val chrome =
                bitmap.use {
                    Image.makeFromBitmap(it).use { image ->
                        image.encodeToData()!!.use { data ->
                            ImageIO.read(data.bytes.inputStream())
                        }
                    }
                }
            graphics.drawImage(
                chrome,
                point.x - bounds.x,
                point.y - bounds.y,
                layer.width,
                layer.height,
                null,
            )
        }
    } finally {
        graphics.dispose()
    }
    output.parentFile?.mkdirs()
    ImageIO.write(result, "png", output)
    println("Desktop UI screenshot: ${output.absolutePath} (${layers.size} render buffers)")
}

suspend fun exerciseGuideBrush(window: java.awt.Window) {
    val view = checkNotNull(desktopUiTestCanvas)
    val engine = checkNotNull(view.engine)
    val ctrl = engine.vectorGuideController
    val target = children(window).filterIsInstance<SkiaLayer>().first().canvas
    engine.selectPreset(BrushPresetModel.fromJson(org.json.JSONObject().put("name", "Guia").put("id", "guide-test")), false)
    engine.selectVectorGuide(null)
    engine.brushSize = 32f
    engine.currentColor = 0xff19568b.toInt()
    ctrl.hideWhileDrawing = true
    ctrl.drawSettings = GuideStrokeSettings(dynamics = GuideDynamics(profile = GuideProfile.TIPS))
    checkNotNull(desktopUiTestCommand)("guideBrush")
    delay(600)
    val x = view.editorBounds.center.x.toInt()
    val y = view.editorBounds.center.y.toInt()
    suspend fun mouse(id: Int, dx: Int, dy: Int) {
        val drag = id == MouseEvent.MOUSE_DRAGGED
        val mask = if (id == MouseEvent.MOUSE_RELEASED) 0 else MouseEvent.BUTTON1_DOWN_MASK
        target.dispatchEvent(MouseEvent(target, id, System.currentTimeMillis(), mask, x + dx, y + dy,
            if (drag) 0 else 1, false, if (drag) 0 else 1))
        delay(30)
    }
    mouse(MouseEvent.MOUSE_PRESSED, -150, 0)
    for (i in 1..24) mouse(MouseEvent.MOUSE_DRAGGED, -150 + i * 12, (55 * kotlin.math.sin(i / 4.0)).toInt())
    delay(400)
    captureEditor(window, File("desktop/build/ui-guide-preview.png"))
    check(ctrl.draftGuide?.appearance != null && engine.vectorGuides.isEmpty())
    mouse(MouseEvent.MOUSE_RELEASED, 138, -15)
    delay(400)
    check(engine.vectorGuides.single().appearance != null && ctrl.draftGuide == null)
    captureEditor(window, File("desktop/build/ui-guide-stroke.png"))
    awaitGuideControl(window, "Traço")
    clickGuideControl(window, "Propriedades do pincel vetorial")
    awaitGuideControl(window, "Pincel vetorial")
    captureEditor(window, File("desktop/build/ui-guide-popup.png"))
    exerciseGuidePopup(window, "wide")
}

private fun guideWindows(window: java.awt.Window): List<java.awt.Window> = listOf(window) +
    java.awt.Window.getWindows().filter { candidate ->
        candidate !== window && candidate.isShowing && generateSequence(candidate.owner) { it.owner }.any { it === window }
    }

private fun guideControl(window: java.awt.Window, name: String): javax.accessibility.AccessibleContext? {
    fun find(accessible: javax.accessibility.Accessible): javax.accessibility.AccessibleContext? {
        val ctx = accessible.accessibleContext ?: return null
        if (ctx.accessibleName == name || ctx.accessibleDescription == name) return ctx
        for (i in 0 until ctx.accessibleChildrenCount) {
            ctx.getAccessibleChild(i)?.let { find(it) }?.let { return it }
        }
        return null
    }
    return guideWindows(window).asReversed().firstNotNullOfOrNull { find(it) }
}

private suspend fun awaitGuideControl(window: java.awt.Window, name: String): javax.accessibility.AccessibleContext {
    repeat(20) {
        guideControl(window, name)?.let { return it }
        delay(50)
    }
    fun names(accessible: javax.accessibility.Accessible): List<String> {
        val ctx = accessible.accessibleContext ?: return emptyList()
        return listOfNotNull(ctx.accessibleName, ctx.accessibleDescription) + (0 until ctx.accessibleChildrenCount).flatMap {
            ctx.getAccessibleChild(it)?.let(::names) ?: emptyList()
        }
    }
    val guideNames = names(window).filter { it.contains("Guia") || it.contains("Refin") }
    println("Available guide controls: $guideNames")
    error("Guide popup did not expose control: $name")
}

private suspend fun clickGuideControl(window: java.awt.Window, name: String) {
    if (name.startsWith("Guia: ") && guideControl(window, name) != null) {
        scrollBarToControl(window, "Barra de ferramentas", name)
    } else if (guideControl(window, name) == null && guideControl(window, "Barra de propriedades da guia") != null) {
        scrollBarToControl(window, "Barra de propriedades da guia", name)
    }
    awaitGuideControl(window, name)
    // Let popup placement settle before translating accessibility bounds into a mouse target.
    delay(120)
    val component = checkNotNull(awaitGuideControl(window, name).accessibleComponent)
    val owner = guideWindows(window).lastOrNull { guideControl(it, name) != null } ?: window
    val target = children(owner).filterIsInstance<SkiaLayer>().first().canvas
    val point = component.locationOnScreen
    val origin = target.locationOnScreen
    val x = point.x - origin.x + component.size.width / 2
    val y = point.y - origin.y + component.size.height / 2
    check(x in 0 until target.width && y in 0 until target.height) { "$name is outside the visible window" }
    clickEditor(owner, x, y)
}

internal suspend fun exerciseGuidePopup(window: java.awt.Window, name: String) {
    val engine = checkNotNull(desktopUiTestCanvas?.engine)
    val ctrl = engine.vectorGuideController
    if (guideControl(window, "Pincel vetorial") == null) clickGuideControl(window, "Propriedades do pincel vetorial")
    awaitGuideControl(window, "Traço")
    awaitGuideControl(window, "Pressão")
    awaitGuideControl(window, "Opções")
    clickGuideControl(window, "Opções")
    clickGuideControl(window, "Novo traço")
    check(!ctrl.continueStroke)
    clickGuideControl(window, "Continuar")
    check(ctrl.continueStroke)
    clickGuideControl(window, "Pressão")
    clickGuideControl(window, "Fixa")
    check(ctrl.drawSettings.dynamics.pressure == GuidePressure.FIXED)
    captureEditor(window, File("desktop/build/ui-guide-pressure-$name.png"))
    clickGuideControl(window, "Ajustar último traço")
    check(ctrl.adjustment != null) { "Adjust stroke did not open an adjustment session" }
    val before = engine.vectorGuides.single().toJson().toString()
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    clickGuideControl(window, "Pressão")
    clickGuideControl(window, "Velocidade")
    check(ctrl.adjustment!!.settings.dynamics.pressure == GuidePressure.SPEED)
    check(engine.vectorGuides.single().toJson().toString() == before)
    captureEditor(window, File("desktop/build/ui-guide-adjust-$name.png"))
    clickGuideControl(window, "Extremidades")
    awaitGuideControl(window, "Comprimento inicial")
    clickGuideControl(window, "Uniforme")
    check(ctrl.adjustment!!.settings.dynamics.profile == GuideProfile.UNIFORM)
    captureEditor(window, File("desktop/build/ui-guide-tips-$name.png"))
    clickGuideControl(window, "Cancelar")
    check(ctrl.adjustment == null && engine.vectorGuides.single().toJson().toString() == before)
    check(EsenhoNativeBridge.nativePeekUndoToken() == token)
    clickGuideControl(window, "Propriedades do pincel vetorial")
    clickGuideControl(window, "Ajustar último traço")
    clickGuideControl(window, "Pressão")
    clickGuideControl(window, "Fixa")
    clickGuideControl(window, "Confirmar")
    check(ctrl.adjustment == null && engine.vectorGuides.single().stroke!!.settings.dynamics.pressure == GuidePressure.FIXED)
    check(engine.undo() && engine.vectorGuides.single().toJson().toString() == before)
    checkNotNull(desktopUiTestCommand)("guideBrush")
    println("Desktop guide UI ($name): popup, pressure, new/continue, cancellation, confirmation and undo passed")
}

internal suspend fun exerciseGuidePopupSections(window: java.awt.Window, name: String) {
    val view = checkNotNull(desktopUiTestCanvas)
    val engine = checkNotNull(view.engine)
    val ctrl = engine.vectorGuideController
    val savedSettings = ctrl.drawSettings
    val savedJoin = ctrl.continueStroke
    val savedHide = ctrl.hideWhileDrawing
    val savedAuxiliaries = ctrl.showAuxiliaries
    val settings = savedSettings.copy(stabilization = .25f, closed = false, adaptive = true, manualSpacing = true, spacing = 37f,
        tension = .24f, dynamics = savedSettings.dynamics.copy(pressure = GuidePressure.REAL,
            minimum = .1f, maximum = .9f, influence = .8f, inverted = true, startLength = .2f, endLength = .15f))
    ctrl.drawSettings = settings
    ctrl.continueStroke = true; ctrl.hideWhileDrawing = false; ctrl.showAuxiliaries = true
    checkNotNull(desktopUiTestCommand)("guideBrush")
    delay(200)
    val before = engine.vectorGuides.map { it.toJson().toString() }
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    clickGuideControl(window, "Propriedades do pincel vetorial")
    for (tab in listOf("Traço", "Pressão", "Opções"))
        awaitGuideControl(window, tab)
    awaitGuideControl(window, "25%")
    check(guideControl(window, "26%") == null) { "Stabilizer 0.25f must display 25%, not 26%" }
    check(guideControl(window, "Tensão") == null && guideControl(window, "Espaçamento manual") == null)
    val triggerComp = checkNotNull(awaitGuideControl(window, "Propriedades do pincel vetorial").accessibleComponent)
    val popupOwner = guideWindows(window).lastOrNull { guideControl(it, "Pincel vetorial") != null } ?: window
    val popupBottom = popupOwner.locationOnScreen.y + popupOwner.height
    if (popupOwner !== window) {
        check(popupBottom <= triggerComp.locationOnScreen.y) {
            "Vector brush popup overlaps trigger bar: popupBottom=$popupBottom triggerTop=${triggerComp.locationOnScreen.y}"
        }
    }
    captureEditor(window, File("desktop/build/ui-guide-sections-default-$name.png"))
    val target = children(window).filterIsInstance<SkiaLayer>().first().canvas
    suspend fun scrollPopup(anchorName: String, amount: Int) {
        val scrollOwner = guideWindows(window).lastOrNull { guideControl(it, anchorName) != null } ?: window
        val scrollTarget = children(scrollOwner).filterIsInstance<SkiaLayer>().first().canvas
        val anchor = checkNotNull(awaitGuideControl(window, anchorName).accessibleComponent)
        val origin = scrollTarget.locationOnScreen
        val scrollX = anchor.locationOnScreen.x - origin.x + anchor.size.width / 2
        val scrollY = anchor.locationOnScreen.y - origin.y + anchor.size.height / 2
        scrollTarget.dispatchEvent(java.awt.event.MouseWheelEvent(scrollTarget, MouseEvent.MOUSE_WHEEL,
            System.currentTimeMillis(), 0, scrollX, scrollY, 0, false,
            java.awt.event.MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, amount))
        delay(200)
    }
    clickGuideControl(window, "Avançados")
    awaitGuideControl(window, "Tensão")
    awaitGuideControl(window, "Distância entre nós")
    if (name != "short") {
        scrollPopup("Avançados", 6)
        clickGuideControl(window, "Amostragem adaptativa")
        check(!ctrl.drawSettings.adaptive)
        clickGuideControl(window, "Amostragem adaptativa")
        scrollPopup("Amostragem adaptativa", 6)
        clickGuideControl(window, "Espaçamento manual")
        check(!ctrl.drawSettings.manualSpacing && guideControl(window, "Distância entre nós") == null)
        clickGuideControl(window, "Espaçamento manual")
        scrollPopup("Espaçamento manual", -10)
    }
    check(ctrl.drawSettings == settings)
    clickGuideControl(window, "Avançados")
    check(guideControl(window, "Tensão") == null)
    clickGuideControl(window, "Pressão")
    check(guideControl(window, "Estabilizador") == null && guideControl(window, "Mínimo") == null)
    awaitGuideControl(window, "Perfil de espessura")
    if (name == "short") scrollPopup("Perfil de espessura", 8)
    clickGuideControl(window, "Avançados")
    scrollPopup("Avançados", 8)
    clickGuideControl(window, "Inverter pressão")
    check(!ctrl.drawSettings.dynamics.inverted)
    clickGuideControl(window, "Inverter pressão")
    check(ctrl.drawSettings == settings)
    captureEditor(window, File("desktop/build/ui-guide-sections-advanced-$name.png"))
    scrollPopup("Inverter pressão", -12)
    clickGuideControl(window, "Avançados")
    if (name == "short") scrollPopup("Perfil de espessura", 6)
    clickGuideControl(window, "Extremidades")
    awaitGuideControl(window, "Comprimento inicial")
    check(guideControl(window, "Afinamento inicial") == null)
    scrollPopup("Comprimento inicial", 8)
    clickGuideControl(window, "Corrigir extremidades")
    check(ctrl.drawSettings.correctEnds != settings.correctEnds)
    clickGuideControl(window, "Corrigir extremidades")
    clickGuideControl(window, "Opções")
    clickGuideControl(window, "Novo traço")
    check(!ctrl.continueStroke && guideControl(window, "Raio de união") == null)
    clickGuideControl(window, "Continuar")
    awaitGuideControl(window, "Raio de união")
    clickGuideControl(window, "Fechar caminho")
    check(ctrl.drawSettings.closed)
    clickGuideControl(window, "Pressão")
    check(guideControl(window, "Extremidades") == null && guideControl(window, "Perfil de espessura") == null)
    clickGuideControl(window, "Opções")
    clickGuideControl(window, "Fechar caminho")
    clickGuideControl(window, "Pressão")
    awaitGuideControl(window, "Extremidades")
    clickGuideControl(window, "Opções")
    awaitGuideControl(window, "Aparência")
    awaitGuideControl(window, "Visualização")
    if (name == "short") scrollPopup("Visualização", 8)
    clickGuideControl(window, "Linhas e nós visíveis")
    check(!ctrl.showAuxiliaries)
    clickGuideControl(window, "Linhas e nós visíveis")
    clickGuideControl(window, "Ocultar guias ao pintar")
    check(ctrl.hideWhileDrawing)
    clickGuideControl(window, "Ocultar guias ao pintar")
    captureEditor(window, File("desktop/build/ui-guide-sections-visibility-$name.png"))
    check(ctrl.drawSettings == settings && engine.vectorGuides.map { it.toJson().toString() } == before)
    check(EsenhoNativeBridge.nativePeekUndoToken() == token)
    clickEditor(window, target.width - 16, 72)
    delay(150)
    check(guideControl(window, "Pincel vetorial") == null)
    ctrl.drawSettings = savedSettings; ctrl.continueStroke = savedJoin
    ctrl.hideWhileDrawing = savedHide; ctrl.showAuxiliaries = savedAuxiliaries
    checkNotNull(desktopUiTestCommand)("guideBrush")
    delay(200)
    println("Desktop guide sections ($name): tabs, preview, stabilizer scale, bounds, profile picker and scrolling passed")
}

internal suspend fun exerciseGuideBehaviorPresets(window: java.awt.Window, name: String) {
    val engine = checkNotNull(desktopUiTestCanvas?.engine)
    val ctrl = engine.vectorGuideController
    val savedSettings = ctrl.drawSettings
    val savedJoin = ctrl.continueStroke
    val savedRadius = ctrl.joinRadius
    ctrl.drawSettings = GuideStrokeSettings(stabilization = .7f,
        dynamics = GuideDynamics(pressure = GuidePressure.SPEED, profile = GuideProfile.TIPS, startLength = .25f))
    ctrl.continueStroke = false
    ctrl.joinRadius = 33f
    val settings = ctrl.drawSettings
    val document = engine.vectorGuides.map { it.toJson().toString() }
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    val brush = checkNotNull(GuideAppearance.capture(engine))
    checkNotNull(desktopUiTestCommand)("guideBrush")
    delay(200)
    clickGuideControl(window, "Propriedades do pincel vetorial")
    clickGuideControl(window, "Presets de comportamento")
    awaitGuideControl(window, "Prontos do Esenho")
    clickGuideControl(window, "Contorno suave")
    check(ctrl.activeBehaviorPresetId == "guide:builtin:outline" && ctrl.continueStroke)
    awaitGuideControl(window, "Curvas estáveis, pontas suaves e continuação pelas extremidades.")
    check(engine.vectorGuides.map { it.toJson().toString() } == document && EsenhoNativeBridge.nativePeekUndoToken() == token)
    captureEditor(window, File("desktop/build/ui-guide-presets-builtin-$name.png"))
    clickGuideControl(window, "Presets de comportamento")
    check(guideControl(window, "Atualizar preset…") == null && guideControl(window, "Excluir preset") == null)
    clickGuideControl(window, "Salvar cópia…")
    clickGuideControl(window, "Cancelar")
    ctrl.drawSettings = settings
    ctrl.continueStroke = false
    ctrl.joinRadius = 33f
    checkNotNull(desktopUiTestCommand)("guideBrush")
    clickGuideControl(window, "Presets de comportamento")
    clickGuideControl(window, "Salvar cópia…")
    val field = awaitGuideControl(window, "Nome do comportamento")
    checkNotNull(field.accessibleEditableText) { "Behavior name does not expose editable text" }.setTextContents("Comportamento UI $name")
    delay(150)
    captureEditor(window, File("desktop/build/ui-guide-presets-save-$name.png"))
    clickGuideControl(window, "Salvar")
    val preset = ctrl.behaviorPresets.single { it.name == "Comportamento UI $name" }
    check(preset.settings == settings && !preset.continueStroke && preset.joinRadius == 33f)
    check(engine.storageManager.loadGuideBehaviorPresets().any { it == preset })
    clickGuideControl(window, "Opções")
    clickGuideControl(window, "Continuar")
    check(ctrl.continueStroke)
    clickGuideControl(window, "Presets de comportamento")
    clickGuideControl(window, preset.name)
    check(!ctrl.continueStroke && ctrl.drawSettings == settings && ctrl.joinRadius == 33f)
    captureEditor(window, File("desktop/build/ui-guide-presets-applied-$name.png"))
    clickGuideControl(window, "Continuar")
    clickGuideControl(window, "Presets de comportamento")
    clickGuideControl(window, "Atualizar preset…")
    clickGuideControl(window, "Cancelar")
    check(ctrl.behaviorPresets.single { it.id == preset.id } == preset && ctrl.continueStroke)
    clickGuideControl(window, "Presets de comportamento")
    clickGuideControl(window, "Atualizar preset…")
    clickGuideControl(window, "Salvar")
    check(ctrl.behaviorPresets.single { it.id == preset.id }.continueStroke)
    clickGuideControl(window, "Presets de comportamento")
    clickGuideControl(window, "Excluir preset")
    check(ctrl.behaviorPresets.none { it.id == preset.id } && ctrl.activeBehaviorPresetId == null)
    check(engine.vectorGuides.map { it.toJson().toString() } == document && EsenhoNativeBridge.nativePeekUndoToken() == token)
    check(GuideAppearance.capture(engine)!!.copy(seed = brush.seed) == brush)
    captureEditor(window, File("desktop/build/ui-guide-presets-removed-$name.png"))
    val target = children(window).filterIsInstance<SkiaLayer>().first().canvas
    clickEditor(window, target.width - 16, 72)
    ctrl.drawSettings = savedSettings
    ctrl.continueStroke = savedJoin
    ctrl.joinRadius = savedRadius
    checkNotNull(desktopUiTestCommand)("guideBrush")
    delay(200)
    println("Desktop guide behavior presets UI ($name): built-in choice, protected originals, copy/cancel, named save, persistence, update and removal passed")
}

internal suspend fun exerciseGuideSelectionAppearance(window: java.awt.Window, name: String) {
    val view = checkNotNull(desktopUiTestCanvas)
    val engine = checkNotNull(view.engine)
    val saved = engine.vectorGuides.toList()
    val selected = engine.selectedVectorGuideId
    val style = checkNotNull(saved.first().appearance)
    val p = floatArrayOf(view.editorBounds.width / 2f - 60f, view.editorBounds.height / 2f,
        view.editorBounds.width / 2f + 60f, view.editorBounds.height / 2f)
    view.inverseMatrix.mapPoints(p)
    val guides = (0..2).map { i -> VectorGuideObject(closed = false,
        nodes = mutableListOf(VectorGuideNode(p[0], p[1] + i * 100f), VectorGuideNode(p[2], p[3] + i * 100f)),
        appearance = style.copy(color = listOf(0xff19568b, 0xffd65345, 0xff619a42)[i].toInt(),
            params = style.params.toMutableList().apply { set(1, 10 + i * 20) }, reversed = i == 0, scaleWidth = false)) }
    engine.vectorGuides.clear()
    engine.vectorGuides.addAll(guides)
    engine.selectVectorGuide(guides[0].id)
    guides.drop(1).forEach { engine.selectVectorGuide(it.id, additive = true) }
    checkNotNull(desktopUiTestCommand)("guideBrush")
    delay(200)
    clickGuideControl(window, "Parâmetros da seleção")
    awaitGuideControl(window, "Editando 3 guias")
    // triStateToggleable merges its children, so the mixed value belongs to
    // the labeled checkbox rather than a separately accessible "Misto" text.
    val mixedDirection = awaitGuideControl(window, "Inverter direção").accessibleStateSet
    check(mixedDirection.contains(javax.accessibility.AccessibleState.INDETERMINATE)) {
        "Mixed guide directions must expose an indeterminate checkbox: $mixedDirection"
    }
    for (control in listOf("Tamanho da seleção", "Opacidade da seleção", "Fluxo da seleção", "Usar cor atual"))
        check(guideControl(window, control) == null) { "Guide parameters still expose brush control: $control" }
    captureEditor(window, File("desktop/build/ui-guide-selection-mixed-$name.png"))
    val before = guides.map { it.toJson().toString() }
    val canvas = children(window).filterIsInstance<SkiaLayer>().first().canvas
    clickGuideControl(window, "Inverter direção")
    check(guides.all { it.appearance!!.reversed })
    val unifiedDirection = awaitGuideControl(window, "Inverter direção").accessibleStateSet
    check(unifiedDirection.contains(javax.accessibility.AccessibleState.CHECKED) &&
        !unifiedDirection.contains(javax.accessibility.AccessibleState.INDETERMINATE)) {
        "Unified guide directions must expose a checked checkbox: $unifiedDirection"
    }
    guides.forEachIndexed { i, guide ->
        val old = VectorGuideObject.fromJson(org.json.JSONObject(before[i]))
        check(guide.nodes == old.nodes && guide.appearance == old.appearance!!.copy(reversed = true))
    }
    clickGuideControl(window, "Escalar espessura")
    check(guides.all { it.appearance!!.scaleWidth })
    captureEditor(window, File("desktop/build/ui-guide-selection-options-$name.png"))
    clickEditor(window, canvas.width - 16, 72)
    checkNotNull(desktopUiTestCommand)("undo")
    check(engine.vectorGuides.all { !it.appearance!!.scaleWidth && it.appearance!!.reversed })
    checkNotNull(desktopUiTestCommand)("undo")
    check(engine.vectorGuides.map { it.toJson().toString() } == before && engine.selectedVectorGuides().size == 3)
    engine.vectorGuides[0].locked = true
    engine.vectorGuides[1].geometryLocked = true
    checkNotNull(desktopUiTestCommand)("guideBrush")
    delay(200)
    clickGuideControl(window, "Parâmetros da seleção")
    awaitGuideControl(window, "1 bloqueadas")
    clickGuideControl(window, "Inverter direção")
    check(engine.vectorGuides.all { it.appearance!!.reversed })
    clickEditor(window, canvas.width - 16, 72)
    checkNotNull(desktopUiTestCommand)("undo")
    check(engine.vectorGuides[0].locked && engine.vectorGuides[1].geometryLocked && !engine.vectorGuides[1].appearance!!.reversed)
    val source = engine.vectorGuides[2]
    val appearance = checkNotNull(source.appearance)
    engine.selectVectorGuide(source.id)
    val autoSynced = checkNotNull(GuideAppearance.capture(engine))
    check(autoSynced.name == appearance.name && autoSynced.color == appearance.color && autoSynced.params == appearance.params)
    checkNotNull(desktopUiTestCommand)("guideBrush")
    delay(200)
    clickGuideControl(window, "Parâmetros da guia")
    for (control in listOf("Inverter direção", "Escalar espessura"))
        awaitGuideControl(window, control)
    for (control in listOf("Tamanho", "Opacidade", "Fluxo", "Usar cor atual"))
        check(guideControl(window, control) == null) { "Guide parameters still expose brush control: $control" }
    captureEditor(window, File("desktop/build/ui-guide-brush-restored-$name.png"))
    clickEditor(window, canvas.width - 16, 72)
    engine.brushSize = 7f
    engine.currentColor = 0xffa83280.toInt()
    check(source.appearance!!.params[1] == 7 && source.appearance!!.color == 0xffa83280.toInt())
    engine.vectorGuides.clear()
    engine.vectorGuides.addAll(saved)
    engine.selectVectorGuide(selected)
    checkNotNull(desktopUiTestCommand)("guideBrush")
    delay(200)
    println("Desktop guide parameters UI ($name): exclusive options, mixed selection, locks, undo and brush restoration passed")
}

internal suspend fun exerciseGuideDailyActions(window: java.awt.Window, name: String) {
    val view = checkNotNull(desktopUiTestCanvas)
    val engine = checkNotNull(view.engine)
    val ctrl = engine.vectorGuideController
    val saved = engine.vectorGuides.toList()
    val selected = engine.selectedVectorGuideId
    val style = checkNotNull(saved.first().appearance)
    val points = floatArrayOf(view.editorBounds.center.x - view.editorBounds.left - 60f,
        view.editorBounds.center.y - view.editorBounds.top,
        view.editorBounds.center.x - view.editorBounds.left + 60f,
        view.editorBounds.center.y - view.editorBounds.top)
    view.inverseMatrix.mapPoints(points)
    val source = VectorGuideObject(name = "Source", closed = false, appearance = style.copy(color = 0xff19568b.toInt()),
        nodes = mutableListOf(VectorGuideNode(points[0], points[1]), VectorGuideNode(points[2], points[3])))
    val target = source.copy(id = java.util.UUID.randomUUID().toString(), name = "Target",
        appearance = style.copy(color = 0xffd65345.toInt()), nodes = source.nodes.mapTo(mutableListOf()) { it.copy().apply { move(0f, 120f) } })
    engine.vectorGuides.clear()
    engine.vectorGuides.addAll(listOf(source, target))
    engine.selectVectorGuide(source.id)
    checkNotNull(desktopUiTestCommand)("guideBrush")
    delay(200)
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    suspend fun action(label: String) {
        clickGuideControl(window, "Mais ações da guia")
        clickGuideControl(window, label)
        delay(150)
    }
    action("Copiar aparência")
    check(engine.hasCopiedGuideAppearance && EsenhoNativeBridge.nativePeekUndoToken() == token)
    engine.selectVectorGuide(target.id)
    checkNotNull(desktopUiTestCommand)("guideBrush")
    delay(200)
    val nodes = target.nodes.map { it.copy() }
    action("Bloquear geometria")
    check(target.geometryLocked)
    action("Colar aparência")
    check(target.appearance == source.appearance && target.nodes == nodes && target.geometryLocked)
    captureEditor(window, File("desktop/build/ui-guide-daily-paste-$name.png"))
    checkNotNull(desktopUiTestCommand)("undo")
    fun current() = engine.vectorGuides.first { it.id == target.id }
    check(current().appearance!!.color == 0xffd65345.toInt() && current().geometryLocked)
    action("Reaplicar último pincel")
    check(current().appearance!!.color == 0xff19568b.toInt() && current().nodes == nodes)
    action("Bloquear guia")
    clickGuideControl(window, "Mais ações da guia")
    check(!awaitGuideControl(window, "Colar aparência").accessibleStateSet.contains(javax.accessibility.AccessibleState.ENABLED))
    check(!awaitGuideControl(window, "Desbloquear geometria").accessibleStateSet.contains(javax.accessibility.AccessibleState.ENABLED))
    captureEditor(window, File("desktop/build/ui-guide-daily-lock-$name.png"))
    clickGuideControl(window, "Desbloquear guia")
    action("Desbloquear geometria")
    check(current().geometryEditable)
    val simplify = ctrl.beginAdjustment()!!
    simplify.update(simplify.initial.copy(simplification = .8f))
    ctrl.finishAdjustment(true)
    val samples = GuideSamples((0..24).map { i -> GuideSample(points[0] + (points[2] - points[0]) * i / 24f,
        points[1] + if (i % 2 == 0) 0f else .3f, .6f, i * 10L) })
    val settings = GuideStrokeSettings(stabilization = 0f, manualSpacing = true, spacing = 4f)
    val dense = VectorGuideObject(closed = false, appearance = style, nodes = samples.fit(settings), stroke = GuideStroke(samples, settings))
    engine.vectorGuides.add(dense)
    engine.selectVectorGuide(dense.id)
    checkNotNull(desktopUiTestCommand)("guideBrush")
    delay(200)
    val count = dense.nodes.size
    action("Repetir simplificação")
    check(dense.nodes.size < count && dense.stroke!!.settings.simplification == .8f)
    checkNotNull(desktopUiTestCommand)("undo")
    check(engine.vectorGuides.last().nodes.size == count)
    engine.vectorGuides.clear()
    engine.vectorGuides.addAll(saved)
    engine.selectVectorGuide(selected)
    checkNotNull(desktopUiTestCommand)("guideBrush")
    delay(200)
    println("Desktop daily actions UI ($name): copy/paste, last brush, geometry/full locks, repeated simplification and undo passed")
}

internal suspend fun exerciseGuidePicking(window: java.awt.Window, name: String) {
    val view = checkNotNull(desktopUiTestCanvas)
    val engine = checkNotNull(view.engine)
    val ctrl = engine.vectorGuideController
    val saved = engine.vectorGuides.toList()
    val selected = engine.selectedVectorGuideId
    val matrix = app.esenho.desktop.graphics.Matrix(view.transformMatrix)
    val snapEnabled = engine.guideSnapConfig.snapEnabled
    // Picking and exact movement must be independent of saved editing preferences.
    engine.guideSnapConfig.snapEnabled = false
    engine.selectPreset(BrushPresetModel.fromJson(org.json.JSONObject().put("name", "Picking").put("id", "guide-picking")), false)
    engine.brushSize = 100f
    engine.brushOpacity = 1f
    engine.currentColor = 0xff19568b.toInt()
    val style = checkNotNull(GuideAppearance.capture(engine))
    ctrl.showAuxiliaries = true
    ctrl.nodeAdditiveSelect = false
    ctrl.guideAdditiveSelect = false
    checkNotNull(desktopUiTestCommand)("guideBrush")
    delay(250)
    clickGuideControl(window, "Guia: Editar Nós")
    check(ctrl.tool == VectorGuideTool.NODES)
    val x = view.editorBounds.center.x.toInt()
    val y = view.editorBounds.center.y.toInt()
    // Test setup puts one document pixel on one screen pixel in both window sizes.
    view.transformMatrix.reset()
    view.transformMatrix.postTranslate(x - view.editorBounds.left - engine.width / 2f,
        y - view.editorBounds.top - engine.height / 2f)
    view.updateInverseMatrix()
    fun guide(offset: Int, color: Int): VectorGuideObject {
        val p = floatArrayOf(x - 70f - view.editorBounds.left, y + offset - view.editorBounds.top,
            x + 70f - view.editorBounds.left, y + offset - view.editorBounds.top)
        view.inverseMatrix.mapPoints(p)
        return VectorGuideObject(name = if (offset < 0) "Azul" else "Coral", closed = false,
            appearance = style.copy(color = color), nodes = mutableListOf(
                VectorGuideNode(p[0], p[1], type = VectorGuideNodeType.SMOOTH),
                VectorGuideNode(p[2], p[3], type = VectorGuideNodeType.SMOOTH)))
    }
    val first = guide(-70, 0xff19568b.toInt())
    val second = guide(70, 0xffd65345.toInt())
    engine.vectorGuides.clear()
    engine.vectorGuides.addAll(listOf(first, second))
    engine.selectVectorGuide(first.id)
    engine.notifyVectorGuidesChanged()
    view.invalidate()
    delay(250)
    fun screen(dx: Float, dy: Float): Pair<Int, Int> {
        val p = floatArrayOf(dx, dy)
        view.transformMatrix.mapPoints(p)
        return (p[0] + view.editorBounds.left).toInt() to (p[1] + view.editorBounds.top).toInt()
    }
    fun white(image: java.awt.image.BufferedImage, point: Pair<Int, Int>): Boolean {
        val color = image.getRGB(point.first, point.second)
        return (0..16 step 8).all { (color ushr it and 255) > 235 }
    }
    suspend fun checkNodes(suffix: String, selectedGuide: VectorGuideObject?) {
        val output = File("desktop/build/ui-guide-picking-$suffix-$name.png")
        delay(150)
        captureEditor(window, output)
        val image = ImageIO.read(output)
        for (g in listOf(first, second)) {
            val point = screen(g.nodes.first().x, g.nodes.first().y)
            check(white(image, point) == (g === selectedGuide)) { "Nodes rendered outside the selected guide ($name/$suffix)" }
        }
    }
    checkNodes("first", first)
    val midX = (second.nodes.first().x + second.nodes.last().x) / 2f
    val halfW = (second.appearance!!.params[1] * 0.5f)
    val edgeY = second.nodes.first().y - halfW + 4f
    check(second.nodes.first().y - edgeY > 18f)
    val edge = screen(midX, edgeY)
    val before = engine.vectorGuides.map { it.toJson().toString() }
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    clickEditor(window, edge.first, edge.second)
    check(engine.selectedVectorGuideId == second.id && ctrl.selectedNodeIndices.isEmpty())
    checkNodes("second", second)
    clickGuideControl(window, "Mais ações da guia")
    clickGuideControl(window, "Ocultar linhas e nós")
    check(!ctrl.showAuxiliaries)
    for (attempt in 0 until 30) {
        if (guideControl(window, "Ocultar linhas e nós") == null &&
            guideControl(window, "Mostrar linhas e nós") == null) break
        delay(60)
    }
    check(guideControl(window, "Ocultar linhas e nós") == null &&
        guideControl(window, "Mostrar linhas e nós") == null) { "Guide actions menu did not dismiss" }
    val firstCenter = screen((first.nodes.first().x + first.nodes.last().x) / 2f, first.nodes.first().y)
    clickEditor(window, firstCenter.first, firstCenter.second)
    check(engine.selectedVectorGuideId == first.id && ctrl.selectedNodeIndices.isEmpty()) {
        "Hidden-auxiliary picking ($name): selected=${engine.selectedVectorGuideId}, expected=${first.id}, " +
            "nodes=${ctrl.selectedNodeIndices}, tool=${ctrl.tool}, target=$firstCenter, bounds=${view.editorBounds}"
    }
    checkNodes("hidden", null)
    check(engine.vectorGuides.map { it.toJson().toString() } == before && EsenhoNativeBridge.nativePeekUndoToken() == token)
    clickGuideControl(window, "Guia: Mover/Escalar/Rotacionar")
    check(ctrl.tool == VectorGuideTool.TRANSFORM)
    val target = children(window).filterIsInstance<SkiaLayer>().first().canvas
    suspend fun mouse(id: Int, dx: Int, dy: Int) {
        val drag = id == MouseEvent.MOUSE_DRAGGED
        target.dispatchEvent(MouseEvent(target, id, System.currentTimeMillis(),
            if (id == MouseEvent.MOUSE_RELEASED) 0 else MouseEvent.BUTTON1_DOWN_MASK,
            edge.first + dx, edge.second + dy, if (drag) 0 else 1, false, if (drag) 0 else 1))
        delay(50)
    }
    val original = second.nodes.map { it.copy() }
    mouse(MouseEvent.MOUSE_PRESSED, 0, 0)
    mouse(MouseEvent.MOUSE_DRAGGED, 20, 12)
    mouse(MouseEvent.MOUSE_RELEASED, 20, 12)
    check(engine.selectedVectorGuideId == second.id && second.nodes == original.map { it.copy().apply { move(20f, 12f) } })
    captureEditor(window, File("desktop/build/ui-guide-picking-moved-$name.png"))
    checkNotNull(desktopUiTestCommand)("undo")
    check(engine.vectorGuides.last().nodes == original)
    clickEditor(window, x, y + 210)
    check(engine.selectedVectorGuideId == null)
    engine.vectorGuides.clear()
    engine.vectorGuides.addAll(saved)
    engine.selectVectorGuide(selected)
    ctrl.showAuxiliaries = true
    engine.guideSnapConfig.snapEnabled = snapEnabled
    view.transformMatrix.set(matrix)
    view.updateInverseMatrix()
    checkNotNull(desktopUiTestCommand)("guideBrush")
    delay(200)
    println("Desktop picking UI ($name): painted edges, selected nodes, hidden auxiliaries, move, undo and blank selection passed")
}

internal suspend fun exerciseGuideRefinement(window: java.awt.Window, name: String) {
    val view = checkNotNull(desktopUiTestCanvas)
    val engine = checkNotNull(view.engine)
    val ctrl = engine.vectorGuideController
    val saved = engine.vectorGuides.toList()
    val selected = engine.selectedVectorGuideId
    val target = children(window).filterIsInstance<SkiaLayer>().first().canvas
    val x = view.editorBounds.center.x.toInt()
    val y = view.editorBounds.center.y.toInt()
    val localX = x - view.editorBounds.left
    val localY = y - view.editorBounds.top
    val positions = floatArrayOf(localX - 80f, localY, localX, localY + 3f, localX + 80f, localY)
    view.inverseMatrix.mapPoints(positions)
    val guide = VectorGuideObject(name = "Refino", closed = false, appearance = saved.first().appearance,
        nodes = (0..20).mapTo(mutableListOf()) { i ->
            val t = i / 20f
            VectorGuideNode(positions[0] + (positions[4] - positions[0]) * t,
                positions[1] + if (i % 2 == 0) 0f else positions[3] - positions[1], .6f)
        })
    engine.vectorGuides.clear()
    engine.vectorGuides.add(guide)
    engine.selectVectorGuide(guide.id)
    ctrl.refineSettings = GuideRefineSettings(radius = 60f, strength = 1f)
    if (name == "wide") clickGuideControl(window, "Guia: Refinar")
    else checkNotNull(desktopUiTestCommand)("guideRefine")
    delay(250)
    check(ctrl.tool == VectorGuideTool.REFINE)
    clickGuideControl(window, "Propriedades do refino local")
    awaitGuideControl(window, "Refino local")
    captureEditor(window, File("desktop/build/ui-guide-refine-popup-$name.png"))
    // Choose each mode through the visible control, retaining the same pressure and radius.
    clickGuideControl(window, "Simplificar")
    check(ctrl.refineSettings.mode == GuideRefineMode.SIMPLIFY)
    clickGuideControl(window, "Suavizar")
    check(ctrl.refineSettings.mode == GuideRefineMode.SMOOTH)
    clickEditor(window, x, y - 120)
    delay(150)
    suspend fun mouse(id: Int, dx: Int) {
        val drag = id == MouseEvent.MOUSE_DRAGGED
        val mask = if (id == MouseEvent.MOUSE_RELEASED || id == MouseEvent.MOUSE_MOVED) 0 else MouseEvent.BUTTON1_DOWN_MASK
        target.dispatchEvent(MouseEvent(target, id, System.currentTimeMillis(), mask, x + dx, y,
            if (drag || id == MouseEvent.MOUSE_MOVED) 0 else 1, false,
            if (drag || id == MouseEvent.MOUSE_MOVED) 0 else 1))
        delay(60)
    }
    val before = guide.toJson().toString()
    ctrl.showAuxiliaries = false
    mouse(MouseEvent.MOUSE_MOVED, -10)
    check(ctrl.refineCursor != null) { "Desktop hover didn't show the radius" }
    captureEditor(window, File("desktop/build/ui-guide-refine-cursor-$name.png"))
    mouse(MouseEvent.MOUSE_PRESSED, -10)
    for (dx in -5..15 step 5) mouse(MouseEvent.MOUSE_DRAGGED, dx)
    check(ctrl.displayGuide(guide).nodes != guide.nodes) { "Mouse gesture didn't refine the selected guide" }
    check(guide.toJson().toString() == before) { "Mouse gesture committed before release" }
    captureEditor(window, File("desktop/build/ui-guide-refine-preview-$name.png"))
    mouse(MouseEvent.MOUSE_RELEASED, 20)
    check(guide.toJson().toString() != before && ctrl.refineCursor == null)
    captureEditor(window, File("desktop/build/ui-guide-refine-result-$name.png"))
    check(engine.undo() && engine.vectorGuides.single().toJson().toString() == before)
    check(engine.redo() && engine.vectorGuides.single().toJson().toString() != before)
    ctrl.showAuxiliaries = true
    clickGuideControl(window, "Propriedades do refino local")
    clickGuideControl(window, "Simplificar")
    clickEditor(window, x, y - 120)
    delay(150)
    val refined = engine.vectorGuides.single()
    val nodeCount = refined.nodes.size
    val smoothJson = refined.toJson().toString()
    mouse(MouseEvent.MOUSE_PRESSED, -10)
    for (dx in -5..15 step 5) mouse(MouseEvent.MOUSE_DRAGGED, dx)
    check(ctrl.displayGuide(refined).nodes.size < nodeCount && refined.nodes.size == nodeCount)
    captureEditor(window, File("desktop/build/ui-guide-refine-simplify-$name.png"))
    mouse(MouseEvent.MOUSE_RELEASED, 20)
    for (attempt in 0 until 40) {
        if (refined.nodes.size < nodeCount) break
        delay(50)
    }
    check(refined.nodes.size < nodeCount) { "Simplification was not committed after the release event" }
    check(engine.undo() && engine.vectorGuides.single().toJson().toString() == smoothJson)
    engine.vectorGuides.clear()
    engine.vectorGuides.addAll(saved)
    engine.selectVectorGuide(selected)
    checkNotNull(desktopUiTestCommand)("guideBrush")
    delay(200)
    println("Desktop refinement UI ($name): smooth, simplify, radius cursor, preview, release and undo/redo passed")
}

internal suspend fun exerciseGuideTopology(window: java.awt.Window, name: String) {
    val view = checkNotNull(desktopUiTestCanvas)
    val engine = checkNotNull(view.engine)
    val ctrl = engine.vectorGuideController
    val saved = engine.vectorGuides.toList()
    val selected = engine.selectedVectorGuideId
    val target = children(window).filterIsInstance<SkiaLayer>().first().canvas
    val x = view.editorBounds.center.x.toInt()
    val y = view.editorBounds.center.y.toInt()
    val positions = floatArrayOf(x - view.editorBounds.left - 130f, y - view.editorBounds.top,
        x - view.editorBounds.left + 130f, y - view.editorBounds.top)
    view.inverseMatrix.mapPoints(positions)
    val guide = VectorGuideObject(name = "Corte", closed = false, appearance = saved.first().appearance,
        nodes = mutableListOf(VectorGuideNode(positions[0], positions[1], .6f), VectorGuideNode(positions[2], positions[3], .6f)))
    engine.vectorGuides.clear(); engine.vectorGuides.add(guide); engine.selectVectorGuide(guide.id)
    ctrl.refineSettings = GuideRefineSettings(radius = 12f)
    ctrl.showAuxiliaries = false
    checkNotNull(desktopUiTestCommand)("guideRefine")
    delay(200)
    clickGuideControl(window, "Propriedades do refino local")
    clickGuideControl(window, "Cortar")
    check(ctrl.refineSettings.mode == GuideRefineMode.CUT)
    captureEditor(window, File("desktop/build/ui-guide-cut-popup-$name.png"))
    clickEditor(window, x, y - 170)
    delay(150)
    suspend fun mouse(id: Int, dx: Int) {
        val drag = id == MouseEvent.MOUSE_DRAGGED
        val mask = if (id == MouseEvent.MOUSE_RELEASED) 0 else MouseEvent.BUTTON1_DOWN_MASK
        target.dispatchEvent(MouseEvent(target, id, System.currentTimeMillis(), mask, x + dx, y,
            if (drag) 0 else 1, false, if (drag) 0 else 1))
        delay(65)
    }
    suspend fun gesture() {
        mouse(MouseEvent.MOUSE_PRESSED, -45)
        for (dx in -30..45 step 15) mouse(MouseEvent.MOUSE_DRAGGED, dx)
        mouse(MouseEvent.MOUSE_RELEASED, 45)
        check(ctrl.hasPendingTopology)
    }
    val before = guide.toJson().toString()
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    gesture()
    check(ctrl.displayGuides(guide).size == 2 && guide.toJson().toString() == before)
    captureEditor(window, File("desktop/build/ui-guide-cut-preview-$name.png"))
    clickGuideControl(window, "Cancelar corte")
    check(!ctrl.hasPendingTopology && engine.vectorGuides.single().toJson().toString() == before)
    gesture()
    clickGuideControl(window, "Confirmar corte")
    check(engine.vectorGuides.size == 2)
    captureEditor(window, File("desktop/build/ui-guide-cut-result-$name.png"))
    check(engine.undo() && engine.vectorGuides.single().toJson().toString() == before)
    check(EsenhoNativeBridge.nativePeekUndoToken() == token)
    check(engine.redo() && engine.vectorGuides.size == 2)
    val first = engine.vectorGuides[0].apply { this.name = "Azul" }
    val second = engine.vectorGuides[1].apply { this.name = "Vermelho"; appearance = appearance!!.copy(color = 0xffb32330.toInt()) }
    engine.selectVectorGuide(first.id); engine.selectVectorGuide(second.id, additive = true)
    checkNotNull(desktopUiTestCommand)("guideRefine")
    delay(150)
    clickGuideControl(window, "Propriedades do refino local")
    clickGuideControl(window, "Unir pontas")
    check(ctrl.refineSettings.mode == GuideRefineMode.JOIN)
    clickEditor(window, x, y - 170)
    delay(150)
    val pairBefore = engine.vectorGuides.map { it.toJson().toString() }
    gesture()
    clickGuideControl(window, "Escolher aparência da união")
    awaitGuideControl(window, "Aparência da união")
    clickGuideControl(window, "2: Vermelho")
    check(ctrl.topologyAppearanceIndex == 1 && ctrl.displayGuides(first).single().appearance!!.color == second.appearance!!.color)
    captureEditor(window, File("desktop/build/ui-guide-join-appearance-$name.png"))
    clickEditor(window, x, y - 170)
    delay(150)
    clickGuideControl(window, "Cancelar união")
    check(engine.vectorGuides.map { it.toJson().toString() } == pairBefore)
    gesture()
    clickGuideControl(window, "Escolher aparência da união")
    clickGuideControl(window, "2: Vermelho")
    clickEditor(window, x, y - 170)
    delay(150)
    captureEditor(window, File("desktop/build/ui-guide-join-preview-$name.png"))
    clickGuideControl(window, "Confirmar união")
    check(engine.vectorGuides.size == 1 && engine.vectorGuides.single().appearance!!.color == second.appearance!!.color)
    val joined = engine.vectorGuides.single().toJson().toString()
    captureEditor(window, File("desktop/build/ui-guide-join-result-$name.png"))
    check(engine.undo() && engine.vectorGuides.map { it.toJson().toString() } == pairBefore && engine.selectedVectorGuides().size == 2)
    check(engine.redo() && engine.vectorGuides.single().toJson().toString() == joined)
    engine.vectorGuides.clear(); engine.vectorGuides.addAll(saved); engine.selectVectorGuide(selected)
    ctrl.showAuxiliaries = true
    checkNotNull(desktopUiTestCommand)("guideBrush")
    delay(200)
    println("Desktop cut/join UI ($name): controls, local cut, two endpoints, appearance choice, cancel/confirm and undo/redo passed")
}

internal suspend fun exerciseGuideRedraw(window: java.awt.Window, name: String) {
    val view = checkNotNull(desktopUiTestCanvas)
    val engine = checkNotNull(view.engine)
    val ctrl = engine.vectorGuideController
    val saved = engine.vectorGuides.toList()
    val selected = engine.selectedVectorGuideId
    val target = children(window).filterIsInstance<SkiaLayer>().first().canvas
    val x = view.editorBounds.center.x.toInt()
    val y = view.editorBounds.center.y.toInt()
    val positions = floatArrayOf(x - view.editorBounds.left - 130f, y - view.editorBounds.top,
        x - view.editorBounds.left + 130f, y - view.editorBounds.top)
    view.inverseMatrix.mapPoints(positions)
    val guide = VectorGuideObject(name = "Redesenhar", closed = false, appearance = saved.first().appearance,
        nodes = mutableListOf(VectorGuideNode(positions[0], positions[1], .6f), VectorGuideNode(positions[2], positions[3], .6f)))
    engine.vectorGuides.clear(); engine.vectorGuides.add(guide); engine.selectVectorGuide(guide.id)
    ctrl.refineSettings = GuideRefineSettings(radius = 12f)
    ctrl.drawSettings = GuideStrokeSettings()
    ctrl.showAuxiliaries = false
    checkNotNull(desktopUiTestCommand)("guideRefine")
    delay(200)
    clickGuideControl(window, "Propriedades do refino local")
    clickGuideControl(window, "Redesenhar")
    check(ctrl.refineSettings.mode == GuideRefineMode.REDRAW)
    awaitGuideControl(window, "Encaixe")
    captureEditor(window, File("desktop/build/ui-guide-redraw-popup-$name.png"))
    clickEditor(window, x, y - 170)
    delay(150)
    suspend fun mouse(id: Int, dx: Int, dy: Int) {
        val drag = id == MouseEvent.MOUSE_DRAGGED
        val mask = if (id == MouseEvent.MOUSE_RELEASED) 0 else MouseEvent.BUTTON1_DOWN_MASK
        target.dispatchEvent(MouseEvent(target, id, System.currentTimeMillis(), mask, x + dx, y + dy,
            if (drag) 0 else 1, false, if (drag) 0 else 1))
        delay(55)
    }
    suspend fun gesture() {
        mouse(MouseEvent.MOUSE_PRESSED, -65, 0)
        for (i in 1..12) mouse(MouseEvent.MOUSE_DRAGGED, -65 + 130 * i / 12,
            -(45 * kotlin.math.sin(Math.PI * i / 12)).toInt())
        mouse(MouseEvent.MOUSE_RELEASED, 65, 0)
        check(ctrl.hasPendingRedraw)
        awaitGuideControl(window, "Confirmar trecho")
        awaitGuideControl(window, "Cancelar trecho")
    }
    val before = guide.toJson().toString()
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    gesture()
    check(guide.toJson().toString() == before && EsenhoNativeBridge.nativePeekUndoToken() == token)
    check(ctrl.redrawOriginal() != null && ctrl.displayGuide(guide).nodes.any { it.y < positions[1] })
    captureEditor(window, File("desktop/build/ui-guide-redraw-preview-$name.png"))
    clickGuideControl(window, "Cancelar trecho")
    check(!ctrl.hasPendingRedraw && guide.toJson().toString() == before)
    gesture()
    val preview = ctrl.displayGuide(guide).toJson().toString()
    clickGuideControl(window, "Confirmar trecho")
    check(!ctrl.hasPendingRedraw && guide.toJson().toString() == preview)
    captureEditor(window, File("desktop/build/ui-guide-redraw-result-$name.png"))
    check(engine.undo() && engine.vectorGuides.single().toJson().toString() == before)
    check(EsenhoNativeBridge.nativePeekUndoToken() == token)
    check(engine.redo() && engine.vectorGuides.single().toJson().toString() == preview)
    engine.vectorGuides.clear(); engine.vectorGuides.addAll(saved); engine.selectVectorGuide(selected)
    ctrl.showAuxiliaries = true
    checkNotNull(desktopUiTestCommand)("guideBrush")
    delay(200)
    println("Desktop redraw UI ($name): mode control, stroke, highlighted interval, explicit confirmation, cancellation and undo/redo passed")
}

internal suspend fun exerciseGuidePush(window: java.awt.Window, name: String) {
    val view = checkNotNull(desktopUiTestCanvas)
    val engine = checkNotNull(view.engine)
    val ctrl = engine.vectorGuideController
    val saved = engine.vectorGuides.toList()
    val selected = engine.selectedVectorGuideId
    val target = children(window).filterIsInstance<SkiaLayer>().first().canvas
    val x = view.editorBounds.center.x.toInt()
    val y = view.editorBounds.center.y.toInt()
    val localX = x - view.editorBounds.left
    val localY = y - view.editorBounds.top
    val positions = floatArrayOf(localX - 130f, localY, localX + 130f, localY)
    view.inverseMatrix.mapPoints(positions)
    val guide = VectorGuideObject(name = "Empurrar", closed = false, appearance = saved.first().appearance,
        nodes = (0..20).mapTo(mutableListOf()) { i ->
            VectorGuideNode(positions[0] + (positions[2] - positions[0]) * i / 20f, positions[1], .6f)
        })
    engine.vectorGuides.clear()
    engine.vectorGuides.add(guide)
    engine.selectVectorGuide(guide.id)
    ctrl.refineSettings = GuideRefineSettings(radius = 60f, strength = 1f)
    checkNotNull(desktopUiTestCommand)("guideRefine")
    delay(200)
    clickGuideControl(window, "Propriedades do refino local")
    clickGuideControl(window, "Empurrar")
    check(ctrl.refineSettings.mode == GuideRefineMode.PUSH)
    check(guideControl(window, "Proteger cantos") == null)
    clickGuideControl(window, "Avançados")
    awaitGuideControl(window, "Proteger cantos")
    captureEditor(window, File("desktop/build/ui-guide-push-popup-$name.png"))
    clickEditor(window, x, y - 160)
    delay(150)
    suspend fun mouse(id: Int, dy: Int) {
        val drag = id == MouseEvent.MOUSE_DRAGGED
        val mask = if (id == MouseEvent.MOUSE_RELEASED) 0 else MouseEvent.BUTTON1_DOWN_MASK
        target.dispatchEvent(MouseEvent(target, id, System.currentTimeMillis(), mask, x, y + dy,
            if (drag) 0 else 1, false, if (drag) 0 else 1))
        delay(80)
    }
    val before = guide.toJson().toString()
    val nodes = guide.nodes.map { it.copy() }
    ctrl.showAuxiliaries = false
    mouse(MouseEvent.MOUSE_PRESSED, 0)
    check(ctrl.displayGuide(guide) === guide)
    for (dy in -4 downTo -24 step 4) mouse(MouseEvent.MOUSE_DRAGGED, dy)
    val preview = ctrl.displayGuide(guide)
    check(preview.nodes[10].y < guide.nodes[10].y && preview.nodes.first() == nodes.first() &&
        preview.nodes.last() == nodes.last()) { "Desktop mouse did not push the local curve" }
    check(guide.toJson().toString() == before)
    captureEditor(window, File("desktop/build/ui-guide-push-preview-$name.png"))
    mouse(MouseEvent.MOUSE_RELEASED, -24)
    check(guide.nodes == preview.nodes && ctrl.refineCursor == null)
    val after = guide.toJson().toString()
    ctrl.showAuxiliaries = true
    view.invalidate()
    delay(150)
    captureEditor(window, File("desktop/build/ui-guide-push-result-$name.png"))
    check(engine.undo() && engine.vectorGuides.single().toJson().toString() == before)
    check(engine.redo() && engine.vectorGuides.single().toJson().toString() == after)
    val restored = engine.vectorGuides.single()
    mouse(MouseEvent.MOUSE_PRESSED, -24)
    mouse(MouseEvent.MOUSE_DRAGGED, -36)
    check(ctrl.displayGuide(restored).nodes != restored.nodes)
    checkNotNull(desktopUiTestCommand)("guideBrush")
    mouse(MouseEvent.MOUSE_RELEASED, -36)
    check(restored.toJson().toString() == after) { "Tool switch committed the push preview" }
    engine.vectorGuides.clear()
    engine.vectorGuides.addAll(saved)
    engine.selectVectorGuide(selected)
    checkNotNull(desktopUiTestCommand)("guideBrush")
    delay(200)
    println("Desktop push UI ($name): mode control, local drag, preview, release, cancellation and undo/redo passed")
}

internal suspend fun exerciseGuideWidth(window: java.awt.Window, name: String) {
    val view = checkNotNull(desktopUiTestCanvas)
    val engine = checkNotNull(view.engine)
    val ctrl = engine.vectorGuideController
    val saved = engine.vectorGuides.toList()
    val selected = engine.selectedVectorGuideId
    val target = children(window).filterIsInstance<SkiaLayer>().first().canvas
    val x = view.editorBounds.center.x.toInt()
    val y = view.editorBounds.center.y.toInt()
    val localX = x - view.editorBounds.left
    val localY = y - view.editorBounds.top
    val positions = floatArrayOf(localX - 130f, localY, localX + 130f, localY)
    view.inverseMatrix.mapPoints(positions)
    val guide = VectorGuideObject(name = "Espessura", closed = false,
        appearance = saved.first().appearance, nodes = mutableListOf(
            VectorGuideNode(positions[0], positions[1], .6f), VectorGuideNode(positions[2], positions[3], .6f)))
    engine.vectorGuides.clear()
    engine.vectorGuides.add(guide)
    engine.selectVectorGuide(guide.id)
    ctrl.refineSettings = GuideRefineSettings(radius = 44f, strength = 1f)
    ctrl.showAuxiliaries = false
    checkNotNull(desktopUiTestCommand)("guideRefine")
    delay(200)
    clickGuideControl(window, "Propriedades do refino local")
    clickGuideControl(window, "Engrossar")
    check(ctrl.refineSettings.mode == GuideRefineMode.THICKEN)
    captureEditor(window, File("desktop/build/ui-guide-width-popup-$name.png"))
    clickEditor(window, x, y - 140)
    delay(150)
    val nodes = guide.nodes.map { it.copy() }
    val source = guide.stroke
    val before = guide.toJson().toString()
    suspend fun mouse(id: Int) {
        val mask = if (id == MouseEvent.MOUSE_RELEASED) 0 else MouseEvent.BUTTON1_DOWN_MASK
        target.dispatchEvent(MouseEvent(target, id, System.currentTimeMillis(), mask, x, y, 1, false, 1))
        delay(120)
    }
    mouse(MouseEvent.MOUSE_PRESSED)
    check(ctrl.displayGuide(guide).widthProfile!!.at(.5f) > 1.9f && guide.widthProfile == null)
    captureEditor(window, File("desktop/build/ui-guide-width-preview-$name.png"))
    mouse(MouseEvent.MOUSE_RELEASED)
    check(guide.nodes == nodes && guide.stroke === source && guide.widthProfile!!.at(.5f) > 1.9f)
    val after = guide.toJson().toString()
    check(engine.undo() && engine.vectorGuides.single().toJson().toString() == before)
    check(engine.redo() && engine.vectorGuides.single().toJson().toString() == after)
    clickGuideControl(window, "Propriedades do refino local")
    clickGuideControl(window, "Afinar")
    check(ctrl.refineSettings.mode == GuideRefineMode.THIN)
    clickEditor(window, x, y - 140)
    delay(150)
    mouse(MouseEvent.MOUSE_PRESSED)
    mouse(MouseEvent.MOUSE_RELEASED)
    mouse(MouseEvent.MOUSE_PRESSED)
    captureEditor(window, File("desktop/build/ui-guide-width-thin-$name.png"))
    mouse(MouseEvent.MOUSE_RELEASED)
    val thin = engine.vectorGuides.single()
    check(thin.widthProfile!!.at(.5f) < .6f && thin.nodes == nodes)
    check(engine.undo())
    engine.vectorGuides.clear()
    engine.vectorGuides.addAll(saved)
    engine.selectVectorGuide(selected)
    ctrl.showAuxiliaries = true
    checkNotNull(desktopUiTestCommand)("guideBrush")
    delay(200)
    println("Desktop width UI ($name): thickening, thinning, sparse guide, preview and undo/redo passed")
}

suspend fun exerciseDesktopCanvas(window: java.awt.Window) {
    val view = checkNotNull(desktopUiTestCanvas)
    check(view.width > 0 && view.height > 0)
    val engine = checkNotNull(view.engine)
    // The session may restore any color; the stroke checks need a known ink against the page.
    engine.currentColor = 0xFF102030.toInt()
    val before =
        engine
            .getRenderBitmap()!!
            .toImage()
            .getRGB(0, 0, engine.width, engine.height, null, 0, engine.width)
    val x = view.width / 2
    val y = view.height / 2
    val target = children(window).filterIsInstance<SkiaLayer>().first().canvas
    val origin =
        java.awt.Point((view.editorBounds.left + x).toInt(), (view.editorBounds.top + y).toInt())
    val time = System.currentTimeMillis()
    target.dispatchEvent(
        java.awt.event.MouseEvent(
            target,
            java.awt.event.MouseEvent.MOUSE_PRESSED,
            time,
            java.awt.event.InputEvent.BUTTON1_DOWN_MASK,
            origin.x,
            origin.y,
            1,
            false,
            1,
        )
    )
    kotlinx.coroutines.delay(100)
    target.dispatchEvent(
        java.awt.event.MouseEvent(
            target,
            java.awt.event.MouseEvent.MOUSE_DRAGGED,
            time + 20,
            java.awt.event.InputEvent.BUTTON1_DOWN_MASK,
            origin.x + 40,
            origin.y + 20,
            0,
            false,
            0,
        )
    )
    kotlinx.coroutines.delay(400)
    val during =
        engine
            .getRenderBitmap()!!
            .toImage()
            .getRGB(0, 0, engine.width, engine.height, null, 0, engine.width)
    val movedColumns = before.indices.filter { before[it] != during[it] }.map { it % engine.width }
    check(movedColumns.isNotEmpty() && movedColumns.max() - movedColumns.min() > 30) {
        captureEditor(window, File("desktop/build/ui-input-failure.png"))
        "Arraste não continuou o traço antes de soltar o botão: changed=${movedColumns.size}, " +
            "span=${if (movedColumns.isEmpty()) 0 else movedColumns.max()-movedColumns.min()}, " +
            "tool=${engine.currentTool}, stroke=${engine.isStrokeActive}, " +
            "bounds=${view.editorBounds}, view=${view.width}x${view.height}, target=${target.width}x${target.height}, " +
            "origin=$origin, activeWindow=${java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow?.name}"
    }
    check(engine.isStrokeActive) { "Traço terminou durante o arraste" }
    target.dispatchEvent(
        java.awt.event.MouseEvent(
            target,
            java.awt.event.MouseEvent.MOUSE_RELEASED,
            time + 40,
            0,
            origin.x + 40,
            origin.y + 20,
            1,
            false,
            1,
        )
    )
    kotlinx.coroutines.delay(400)
    val after =
        engine
            .getRenderBitmap()!!
            .toImage()
            .getRGB(0, 0, engine.width, engine.height, null, 0, engine.width)
    check(!before.contentEquals(after)) { "Mouse desktop não desenhou no documento" }
    val changedX = before.indices.filter { before[it] != after[it] }.map { it % engine.width }
    check(changedX.max() - changedX.min() > 30) {
        "Traço interrompido: apenas ${changedX.max()-changedX.min()} colunas alteradas"
    }
    check(!engine.isStrokeActive) { "Soltar o botão não terminou o traço" }
    check(engine.canUndo)
    println("Desktop UI: entrada de mouse e renderização OK")
}

suspend fun clickEditor(window: java.awt.Window, x: Int, y: Int) {
    val target = children(window).filterIsInstance<SkiaLayer>().first().canvas
    val time = System.currentTimeMillis()
    target.dispatchEvent(
        java.awt.event.MouseEvent(
            target,
            java.awt.event.MouseEvent.MOUSE_PRESSED,
            time,
            java.awt.event.InputEvent.BUTTON1_DOWN_MASK,
            x,
            y,
            1,
            false,
            1,
        )
    )
    kotlinx.coroutines.delay(100)
    target.dispatchEvent(
        java.awt.event.MouseEvent(
            target,
            java.awt.event.MouseEvent.MOUSE_RELEASED,
            System.currentTimeMillis(),
            0,
            x,
            y,
            1,
            false,
            1,
        )
    )
    kotlinx.coroutines.delay(400)
}

/** Long-press drags a layer chip sideways and checks the stack order really moved. */
suspend fun exerciseLayerReordering(window: java.awt.Window) {
    val engine = checkNotNull(desktopUiTestCanvas).engine!!
    checkNotNull(desktopUiTestCommand)("layersBar")
    kotlinx.coroutines.delay(450)
    val before = engine.layers.map { it.id }
    check(before.size >= 3) { "expected at least three layers, got $before" }
    val target = children(window).filterIsInstance<SkiaLayer>().first { it.isShowing }.canvas
    val topLayer = engine.layers.last()
    scrollBarToControl(window, "Barra de camadas", topLayer.name)
    val chipBounds = checkNotNull(compactBarLabelBounds(window, topLayer.name)) {
        "Layer chip ${topLayer.name} is not visible in Barra de camadas"
    }
    val startX = chipBounds.centerX.toInt()
    val y = chipBounds.centerY.toInt()
    var stamp = System.currentTimeMillis()
    fun event(id: Int, x: Int, mask: Int) {
        stamp += 30
        target.dispatchEvent(
            java.awt.event.MouseEvent(
                target,
                id,
                stamp,
                mask,
                x,
                y,
                1,
                false,
                1,
            )
        )
    }
    event(java.awt.event.MouseEvent.MOUSE_PRESSED, startX, java.awt.event.InputEvent.BUTTON1_DOWN_MASK)
    kotlinx.coroutines.delay(700)
    val dragSteps = 20
    for (step in 1..dragSteps) {
        event(
            java.awt.event.MouseEvent.MOUSE_DRAGGED,
            startX + step * 10,
            java.awt.event.InputEvent.BUTTON1_DOWN_MASK,
        )
        kotlinx.coroutines.delay(40)
    }
    event(java.awt.event.MouseEvent.MOUSE_RELEASED, startX + dragSteps * 10, 0)
    kotlinx.coroutines.delay(500)
    val after = engine.layers.map { it.id }
    check(after.toSet() == before.toSet()) { "layer drag lost a layer: $before -> $after" }
    check(after != before) { "layer drag did not reorder the stack: $before" }
    val biggestMove =
        before.indices.maxOf { index ->
            kotlin.math.abs(after.indexOf(before[index]) - index)
        }
    check(biggestMove >= 2) { "layer drag only moved one position: $before -> $after" }
    captureEditor(window, File("desktop/build/ui-layers-dragged.png"))
    println("Desktop UI: layer chip long-press reorder OK")
}

/** A vertical drag over a slider must scroll the list and keep the brush value unchanged. */
suspend fun exerciseBrushSliderScroll(window: java.awt.Window) {
    val engine = checkNotNull(desktopUiTestCanvas).engine!!
    checkNotNull(desktopUiTestCommand)("brushTinta")
    kotlinx.coroutines.delay(700)
    val target = children(window).filterIsInstance<SkiaLayer>().first { it.isShowing }.canvas
    val before = engine.getPresetParam(50)
    val x = target.width - 190
    var stamp = System.currentTimeMillis()
    fun event(id: Int, y: Int, mask: Int) {
        stamp += 30
        target.dispatchEvent(java.awt.event.MouseEvent(target, id, stamp, mask, x, y, 1, false, 1))
    }
    event(java.awt.event.MouseEvent.MOUSE_PRESSED, 205, java.awt.event.InputEvent.BUTTON1_DOWN_MASK)
    kotlinx.coroutines.delay(60)
    for (step in 1..10) {
        event(
            java.awt.event.MouseEvent.MOUSE_DRAGGED,
            205 - step * 14,
            java.awt.event.InputEvent.BUTTON1_DOWN_MASK,
        )
        kotlinx.coroutines.delay(30)
    }
    event(java.awt.event.MouseEvent.MOUSE_RELEASED, 65, 0)
    kotlinx.coroutines.delay(400)
    check(engine.getPresetParam(50) == before) {
        "vertical scroll over a slider changed the brush value: $before -> ${engine.getPresetParam(50)}"
    }
    captureEditor(window, File("desktop/build/ui-brush-scrolled.png"))
    println("Desktop UI: brush slider keeps vertical scroll OK")
}

/** Opens the brush picker from the parameter bar and checks repeated preset changes. */
suspend fun exerciseBrushShelf(window: java.awt.Window) {
    val view = checkNotNull(desktopUiTestCanvas)
    val engine = checkNotNull(view.engine)
    checkNotNull(desktopUiTestCommand)("shelfShow")
    kotlinx.coroutines.delay(500)
    checkNotNull(desktopUiTestCommand)("shelfFill")
    kotlinx.coroutines.delay(500)
    val favorites = engine.presetCatalog.take(6)
    check(favorites.size >= 3)
    clickCompactShelfBrush(window, favorites[1].name)
    kotlinx.coroutines.delay(300)
    captureEditor(window, File("desktop/build/ui-brush-picker.png"))
    check(engine.selectedPreset?.id == favorites[1].id) {
        "Brush picker click did not switch brush: selected=${engine.selectedPreset?.id}, expected=${favorites[1].id}"
    }
    clickCompactShelfBrush(window, favorites[2].name)
    kotlinx.coroutines.delay(300)
    check(engine.selectedPreset?.id == favorites[2].id) {
        "Second picker click did not switch brush: selected=${engine.selectedPreset?.id}, expected=${favorites[2].id}"
    }
    println("Desktop UI: parameter-bar brush picker switches brush OK")
}

suspend fun exerciseProjectMenu(window: java.awt.Window) {
    val before =
        checkNotNull(desktopUiTestCanvas)
            .engine!!
            .getRenderBitmap()!!
            .copy(app.esenho.desktop.graphics.Bitmap.Config.ARGB_8888, false)
    clickEditor(window, 20, 20)
    val output = File("desktop/build/ui-project-menu.png")
    captureEditor(window, output)
    val image = ImageIO.read(output)
    check((image.getRGB(image.width / 2, image.height / 2) ushr 24) == 255) {
        "Canvas deixou um furo na camada Compose"
    }
    clickEditor(window, 20, 60)
    val after = checkNotNull(desktopUiTestCanvas).engine!!.getRenderBitmap()!!
    check(
        before
            .toImage()
            .getRGB(0, 0, before.width, before.height, null, 0, before.width)
            .contentEquals(
                after.toImage().getRGB(0, 0, after.width, after.height, null, 0, after.width)
            )
    ) {
        "Interagir com menu desenhou no canvas"
    }
    before.recycle()
    // Repeat focus transitions between the document canvas and an overlay.
    repeat(3) {
        clickEditor(window, 20, 20)
        clickEditor(window, 20, 60)
    }
    println("Desktop UI: menu de projeto e troca de foco OK")
}

/**
 * A desktop mouse wheel zooms or rotates the view. Strokes map through the
 * cached screen->document inverse, so every transform change must refresh it;
 * otherwise the brush keeps drawing at the pre-zoom coordinates.
 */
suspend fun exerciseWheelZoomMapping() {
    val view = checkNotNull(desktopUiTestCanvas)
    val saved = app.esenho.desktop.graphics.Matrix().also { it.set(view.transformMatrix) }
    val anchorX = view.width / 2
    val anchorY = view.height / 2
    // Away from the wheel anchor, where a zoom really changes the mapping.
    val probe = floatArrayOf(anchorX + 60f, anchorY + 40f)
    view.dispatchEvent(
        java.awt.event.MouseWheelEvent(
            view,
            java.awt.event.MouseEvent.MOUSE_WHEEL,
            System.currentTimeMillis(),
            0,
            anchorX,
            anchorY,
            0,
            false,
            java.awt.event.MouseWheelEvent.WHEEL_UNIT_SCROLL,
            1,
            -2,
        )
    )
    kotlinx.coroutines.delay(100)
    val cached = probe.copyOf()
    view.inverseMatrix.mapPoints(cached)
    val expected = probe.copyOf()
    val fresh = app.esenho.desktop.graphics.Matrix()
    check(view.transformMatrix.invert(fresh)) { "view transform is not invertible" }
    fresh.mapPoints(expected)
    check(
        kotlin.math.abs(cached[0] - expected[0]) < 0.01f &&
            kotlin.math.abs(cached[1] - expected[1]) < 0.01f
    ) {
        "wheel zoom left a stale screen->document inverse: " +
            "cached=${cached.toList()} expected=${expected.toList()}"
    }
    view.transformMatrix.set(saved)
    view.updateInverseMatrix()
    println("Desktop UI: wheel zoom keeps the stroke mapping OK")
}

suspend fun exerciseThemes(window: java.awt.Window) {
    val canvas = checkNotNull(desktopUiTestCanvas)
    clickBarControl(window, "Opções da interface")
    clickBarControl(window, "Tema · Gruvbox Dark")
    delay(350)
    captureEditor(window, File("desktop/build/ui-theme-palettes.png"))

    clickBarControl(window, "Tema Ink-like")
    delay(350)
    check(app.esenho.ui.components.ActiveEditorThemeState.current.id == "ink-like") {
        "Theme Ink-like did not activate: ${app.esenho.ui.components.ActiveEditorThemeState.current.id}"
    }
    check(!app.esenho.ui.components.ActiveEditorThemeState.current.isDark)
    check(canvas.canvasThemeColors.canvasBackground == app.esenho.ui.components.EditorThemes.inkLike.colors.canvasBackground)
    captureEditor(window, File("desktop/build/ui-theme-ink-like.png"))

    clickBarControl(window, "Tema Inked")
    delay(350)
    check(app.esenho.ui.components.ActiveEditorThemeState.current.id == "inked") {
        "Theme Inked did not activate: ${app.esenho.ui.components.ActiveEditorThemeState.current.id}"
    }
    check(!app.esenho.ui.components.ActiveEditorThemeState.current.isDark)
    check(app.esenho.ui.components.ActiveEditorThemeState.current.isMonochrome)
    check(canvas.canvasThemeColors.canvasBackground == app.esenho.ui.components.EditorThemes.inked.colors.canvasBackground)
    captureEditor(window, File("desktop/build/ui-theme-inked.png"))

    clickBarControl(window, "Tema Monokai")
    delay(350)
    check(app.esenho.ui.components.ActiveEditorThemeState.current.id == "monokai")
    check(canvas.canvasThemeColors.canvasBackground == app.esenho.ui.components.EditorThemes.monokai.colors.canvasBackground)
    captureEditor(window, File("desktop/build/ui-theme-monokai.png"))

    clickBarControl(window, "Personalizado")
    delay(350)
    captureEditor(window, File("desktop/build/ui-theme-custom.png"))

    clickBarControl(window, "Editar Fundo do canvas")
    delay(350)
    captureEditor(window, File("desktop/build/ui-theme-color-picker.png"))
    clickBarControl(window, "Aplicar")
    delay(250)
    check(app.esenho.ui.components.ActiveEditorThemeState.current.id == app.esenho.ui.components.EditorThemes.CUSTOM_ID)

    clickBarControl(window, "Paletas")
    delay(250)
    clickBarControl(window, "Tema Gruvbox Dark")
    delay(250)
    clickBarControl(window, "Fechar Tema da interface")
    delay(250)
    println("Desktop UI: themes (Gruvbox Dark, Ink-like, Inked, Monokai, Custom color picker) OK")
}
