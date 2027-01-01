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

suspend fun exerciseStrokeBrush(window: java.awt.Window) {
    val view = checkNotNull(desktopUiTestCanvas)
    val engine = checkNotNull(view.engine)
    val ctrl = engine.strokeController
    val target = children(window).filterIsInstance<SkiaLayer>().first().canvas
    engine.selectPreset(BrushPresetModel.fromJson(org.json.JSONObject().put("name", "Pincelada").put("id", "stroke-test")), false)
    engine.selectStroke(null)
    engine.brushSize = 32f
    engine.currentColor = 0xff19568b.toInt()
    ctrl.hideWhileDrawing = true
    ctrl.drawSettings = StrokeSourceSettings(dynamics = StrokeInputDynamics(profile = StrokeWidthCurve.TIPS))
    checkNotNull(desktopUiTestCommand)("strokeBrush")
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
    captureEditor(window, File("desktop/build/ui-stroke-preview.png"))
    check(ctrl.draftStroke?.appearance != null && engine.editableStrokeObjects.isEmpty())
    mouse(MouseEvent.MOUSE_RELEASED, 138, -15)
    delay(400)
    check(engine.editableStrokeObjects.single().appearance != null && ctrl.draftStroke == null)
    captureEditor(window, File("desktop/build/ui-stroke-stroke.png"))
    awaitStrokeControl(window, "Pincelada")
    clickStrokeControl(window, "Parâmetros do traço")
    awaitStrokeControl(window, "Parâmetros do traço")
    captureEditor(window, File("desktop/build/ui-stroke-popup.png"))
    exerciseStrokePopup(window, "wide")
}

private fun strokeWindows(window: java.awt.Window): List<java.awt.Window> = listOf(window) +
    java.awt.Window.getWindows().filter { candidate ->
        candidate !== window && candidate.isShowing && generateSequence(candidate.owner) { it.owner }.any { it === window }
    }

private fun strokeControl(window: java.awt.Window, name: String): javax.accessibility.AccessibleContext? {
    fun find(accessible: javax.accessibility.Accessible): javax.accessibility.AccessibleContext? {
        val ctx = accessible.accessibleContext ?: return null
        if (ctx.accessibleName == name || ctx.accessibleDescription == name) return ctx
        for (i in 0 until ctx.accessibleChildrenCount) {
            ctx.getAccessibleChild(i)?.let { find(it) }?.let { return it }
        }
        return null
    }
    return strokeWindows(window).asReversed().firstNotNullOfOrNull { find(it) }
}

private suspend fun awaitStrokeControl(window: java.awt.Window, name: String): javax.accessibility.AccessibleContext {
    repeat(20) {
        strokeControl(window, name)?.let { return it }
        delay(50)
    }
    fun names(accessible: javax.accessibility.Accessible): List<String> {
        val ctx = accessible.accessibleContext ?: return emptyList()
        return listOfNotNull(ctx.accessibleName, ctx.accessibleDescription) + (0 until ctx.accessibleChildrenCount).flatMap {
            ctx.getAccessibleChild(it)?.let(::names) ?: emptyList()
        }
    }
    val strokeNames = names(window).filter { it.contains("Pincelada") || it.contains("Refin") }
    println("Available stroke controls: $strokeNames")
    error("Stroke popup did not expose control: $name")
}

private suspend fun clickStrokeControl(window: java.awt.Window, name: String) {
    if (name.startsWith("Pincelada: ") && strokeControl(window, name) != null) {
        scrollBarToControl(window, "Barra de ferramentas", name)
    } else if (strokeControl(window, name) == null && strokeControl(window, "Barra de propriedades da pincelada") != null) {
        scrollBarToControl(window, "Barra de propriedades da pincelada", name)
    }
    awaitStrokeControl(window, name)
    // Let popup placement settle before translating accessibility bounds into a mouse target.
    delay(120)
    val component = checkNotNull(awaitStrokeControl(window, name).accessibleComponent)
    val owner = strokeWindows(window).lastOrNull { strokeControl(it, name) != null } ?: window
    val target = children(owner).filterIsInstance<SkiaLayer>().first().canvas
    val point = component.locationOnScreen
    val origin = target.locationOnScreen
    val x = point.x - origin.x + component.size.width / 2
    val y = point.y - origin.y + component.size.height / 2
    check(x in 0 until target.width && y in 0 until target.height) { "$name is outside the visible window" }
    clickEditor(owner, x, y)
}

internal suspend fun exerciseStrokePopup(window: java.awt.Window, name: String) {
    val engine = checkNotNull(desktopUiTestCanvas?.engine)
    val ctrl = engine.strokeController
    if (strokeControl(window, "Parâmetros do traço") == null) clickStrokeControl(window, "Parâmetros do traço")
    awaitStrokeControl(window, "Pincelada")
    awaitStrokeControl(window, "Pressão")
    check(strokeControl(window, "Opções") == null && strokeControl(window, "Aparência") == null)
    clickStrokeControl(window, "Novo traço")
    check(!ctrl.continueStroke)
    clickStrokeControl(window, "Continuar")
    check(ctrl.continueStroke)
    clickStrokeControl(window, "Pressão")
    clickStrokeControl(window, "Fixa")
    check(ctrl.drawSettings.dynamics.pressure == StrokeInputPressure.FIXED)
    captureEditor(window, File("desktop/build/ui-stroke-pressure-$name.png"))
    clickStrokeControl(window, "Ajustar último traço")
    check(ctrl.adjustment != null) { "Adjust stroke did not open an adjustment session" }
    val before = engine.editableStrokeObjects.single().toJson().toString()
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    clickStrokeControl(window, "Pressão")
    clickStrokeControl(window, "Velocidade")
    check(ctrl.adjustment!!.settings.dynamics.pressure == StrokeInputPressure.SPEED)
    check(engine.editableStrokeObjects.single().toJson().toString() == before)
    captureEditor(window, File("desktop/build/ui-stroke-adjust-$name.png"))
    clickStrokeControl(window, "Extremidades")
    awaitStrokeControl(window, "Comprimento inicial")
    clickStrokeControl(window, "Uniforme")
    check(ctrl.adjustment!!.settings.dynamics.profile == StrokeWidthCurve.UNIFORM)
    captureEditor(window, File("desktop/build/ui-stroke-tips-$name.png"))
    clickStrokeControl(window, "Cancelar")
    check(ctrl.adjustment == null && engine.editableStrokeObjects.single().toJson().toString() == before)
    check(EsenhoNativeBridge.nativePeekUndoToken() == token)
    clickStrokeControl(window, "Parâmetros do traço")
    clickStrokeControl(window, "Ajustar último traço")
    clickStrokeControl(window, "Pressão")
    clickStrokeControl(window, "Fixa")
    clickStrokeControl(window, "Confirmar")
    check(ctrl.adjustment == null && engine.editableStrokeObjects.single().stroke!!.settings.dynamics.pressure == StrokeInputPressure.FIXED)
    check(engine.undo() && engine.editableStrokeObjects.single().toJson().toString() == before)
    checkNotNull(desktopUiTestCommand)("strokeBrush")
    println("Desktop stroke UI ($name): popup, pressure, new/continue, cancellation, confirmation and undo passed")
}

internal suspend fun exerciseStrokePopupSections(window: java.awt.Window, name: String) {
    val view = checkNotNull(desktopUiTestCanvas)
    val engine = checkNotNull(view.engine)
    val ctrl = engine.strokeController
    val savedSettings = ctrl.drawSettings
    val savedJoin = ctrl.continueStroke
    val savedHide = ctrl.hideWhileDrawing
    val savedAuxiliaries = ctrl.showAuxiliaries
    val settings = savedSettings.copy(stabilization = .25f, closed = false, adaptive = true, manualSpacing = true, spacing = 37f,
        tension = .24f, dynamics = savedSettings.dynamics.copy(pressure = StrokeInputPressure.REAL,
            minimum = .1f, maximum = .9f, influence = .8f, inverted = true, startLength = .2f, endLength = .15f))
    ctrl.drawSettings = settings
    ctrl.continueStroke = true; ctrl.hideWhileDrawing = false; ctrl.showAuxiliaries = true
    checkNotNull(desktopUiTestCommand)("strokeBrush")
    delay(200)
    val before = engine.editableStrokeObjects.map { it.toJson().toString() }
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    clickStrokeControl(window, "Parâmetros do traço")
    for (tab in listOf("Pincelada", "Pressão"))
        awaitStrokeControl(window, tab)
    check(strokeControl(window, "Opções") == null && strokeControl(window, "Aparência") == null &&
        strokeControl(window, "Linhas e nós visíveis") == null)
    awaitStrokeControl(window, "25%")
    check(strokeControl(window, "26%") == null) { "Stabilizer 0.25f must display 25%, not 26%" }
    check(strokeControl(window, "Tensão") == null && strokeControl(window, "Espaçamento manual") == null)
    val triggerComp = checkNotNull(awaitStrokeControl(window, "Parâmetros do traço").accessibleComponent)
    val popupOwner = strokeWindows(window).lastOrNull { strokeControl(it, "Parâmetros do traço") != null } ?: window
    val popupBottom = popupOwner.locationOnScreen.y + popupOwner.height
    if (popupOwner !== window) {
        check(popupBottom <= triggerComp.locationOnScreen.y) {
            "Vector brush popup overlaps trigger bar: popupBottom=$popupBottom triggerTop=${triggerComp.locationOnScreen.y}"
        }
    }
    captureEditor(window, File("desktop/build/ui-stroke-sections-default-$name.png"))
    val target = children(window).filterIsInstance<SkiaLayer>().first().canvas
    suspend fun scrollPopup(anchorName: String, amount: Int) {
        val scrollOwner = strokeWindows(window).lastOrNull { strokeControl(it, anchorName) != null } ?: window
        val scrollTarget = children(scrollOwner).filterIsInstance<SkiaLayer>().first().canvas
        val anchor = checkNotNull(awaitStrokeControl(window, anchorName).accessibleComponent)
        val origin = scrollTarget.locationOnScreen
        val scrollX = anchor.locationOnScreen.x - origin.x + anchor.size.width / 2
        val scrollY = anchor.locationOnScreen.y - origin.y + anchor.size.height / 2
        scrollTarget.dispatchEvent(java.awt.event.MouseWheelEvent(scrollTarget, MouseEvent.MOUSE_WHEEL,
            System.currentTimeMillis(), 0, scrollX, scrollY, 0, false,
            java.awt.event.MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, amount))
        delay(200)
    }
    clickStrokeControl(window, "Novo traço")
    check(!ctrl.continueStroke && strokeControl(window, "Raio de união") == null)
    clickStrokeControl(window, "Continuar")
    awaitStrokeControl(window, "Raio de união")
    clickStrokeControl(window, "Ocultar pinceladas ao pintar")
    check(ctrl.hideWhileDrawing)
    clickStrokeControl(window, "Ocultar pinceladas ao pintar")
    clickStrokeControl(window, "Fechar caminho")
    check(ctrl.drawSettings.closed)
    clickStrokeControl(window, "Pressão")
    check(strokeControl(window, "Extremidades") == null && strokeControl(window, "Perfil de espessura") == null)
    clickStrokeControl(window, "Pincelada")
    clickStrokeControl(window, "Fechar caminho")
    if (name == "short") scrollPopup("Fechar caminho", 6)
    clickStrokeControl(window, "Avançados")
    awaitStrokeControl(window, "Tensão")
    awaitStrokeControl(window, "Distância entre nós")
    if (name != "short") {
        scrollPopup("Avançados", 6)
        clickStrokeControl(window, "Amostragem adaptativa")
        check(!ctrl.drawSettings.adaptive)
        clickStrokeControl(window, "Amostragem adaptativa")
        scrollPopup("Amostragem adaptativa", 6)
        clickStrokeControl(window, "Espaçamento manual")
        check(!ctrl.drawSettings.manualSpacing && strokeControl(window, "Distância entre nós") == null)
        clickStrokeControl(window, "Espaçamento manual")
        scrollPopup("Espaçamento manual", -10)
    }
    check(ctrl.drawSettings == settings)
    clickStrokeControl(window, "Avançados")
    check(strokeControl(window, "Tensão") == null)
    clickStrokeControl(window, "Pressão")
    check(strokeControl(window, "Estabilizador") == null && strokeControl(window, "Mínimo") == null)
    awaitStrokeControl(window, "Perfil de espessura")
    if (name == "short") scrollPopup("Perfil de espessura", 6)
    clickStrokeControl(window, "Avançados")
    scrollPopup("Avançados", 8)
    clickStrokeControl(window, "Inverter pressão")
    check(!ctrl.drawSettings.dynamics.inverted)
    clickStrokeControl(window, "Inverter pressão")
    check(ctrl.drawSettings == settings)
    captureEditor(window, File("desktop/build/ui-stroke-sections-advanced-$name.png"))
    scrollPopup("Inverter pressão", if (name == "short") -2 else -12)
    clickStrokeControl(window, "Avançados")
    clickStrokeControl(window, "Extremidades")
    awaitStrokeControl(window, "Comprimento inicial")
    check(strokeControl(window, "Afinamento inicial") == null)
    scrollPopup("Comprimento inicial", 6)
    clickStrokeControl(window, "Corrigir extremidades")
    check(ctrl.drawSettings.correctEnds != settings.correctEnds)
    clickStrokeControl(window, "Corrigir extremidades")
    captureEditor(window, File("desktop/build/ui-stroke-sections-visibility-$name.png"))
    check(ctrl.drawSettings == settings && engine.editableStrokeObjects.map { it.toJson().toString() } == before)
    check(EsenhoNativeBridge.nativePeekUndoToken() == token)
    clickEditor(window, target.width - 16, 72)
    delay(150)
    check(strokeControl(window, "Parâmetros do traço") == null)
    ctrl.drawSettings = savedSettings; ctrl.continueStroke = savedJoin
    ctrl.hideWhileDrawing = savedHide; ctrl.showAuxiliaries = savedAuxiliaries
    checkNotNull(desktopUiTestCommand)("strokeBrush")
    delay(200)
    println("Desktop stroke sections ($name): compact 2-tab layout, preview, inline sliders, stabilizer scale, bounds and scrolling passed")
}

internal suspend fun exerciseStrokeBehaviorPresets(window: java.awt.Window, name: String) {
    val engine = checkNotNull(desktopUiTestCanvas?.engine)
    val ctrl = engine.strokeController
    val savedSettings = ctrl.drawSettings
    val savedJoin = ctrl.continueStroke
    val savedRadius = ctrl.joinRadius
    ctrl.drawSettings = StrokeSourceSettings(stabilization = .7f,
        dynamics = StrokeInputDynamics(pressure = StrokeInputPressure.SPEED, profile = StrokeWidthCurve.TIPS, startLength = .25f))
    ctrl.continueStroke = false
    ctrl.joinRadius = 33f
    val settings = ctrl.drawSettings
    val document = engine.editableStrokeObjects.map { it.toJson().toString() }
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    val brush = checkNotNull(StrokeAppearance.capture(engine))
    checkNotNull(desktopUiTestCommand)("strokeBrush")
    delay(200)
    clickStrokeControl(window, "Parâmetros do traço")
    clickStrokeControl(window, "Presets de comportamento")
    awaitStrokeControl(window, "Prontos do Esenho")
    clickStrokeControl(window, "Contorno suave")
    check(ctrl.activeBehaviorPresetId == "stroke:builtin:outline" && ctrl.continueStroke)
    check(engine.editableStrokeObjects.map { it.toJson().toString() } == document && EsenhoNativeBridge.nativePeekUndoToken() == token)
    captureEditor(window, File("desktop/build/ui-stroke-presets-builtin-$name.png"))
    clickStrokeControl(window, "Presets de comportamento")
    check(strokeControl(window, "Atualizar preset…") == null && strokeControl(window, "Excluir preset") == null)
    clickStrokeControl(window, "Salvar cópia…")
    clickStrokeControl(window, "Cancelar")
    ctrl.drawSettings = settings
    ctrl.continueStroke = false
    ctrl.joinRadius = 33f
    checkNotNull(desktopUiTestCommand)("strokeBrush")
    clickStrokeControl(window, "Presets de comportamento")
    clickStrokeControl(window, "Salvar cópia…")
    val field = awaitStrokeControl(window, "Nome do comportamento")
    checkNotNull(field.accessibleEditableText) { "Behavior name does not expose editable text" }.setTextContents("Comportamento UI $name")
    delay(150)
    captureEditor(window, File("desktop/build/ui-stroke-presets-save-$name.png"))
    clickStrokeControl(window, "Salvar")
    val preset = ctrl.behaviorPresets.single { it.name == "Comportamento UI $name" }
    check(preset.settings == settings && !preset.continueStroke && preset.joinRadius == 33f)
    check(engine.storageManager.loadStrokeBehaviorPresets().any { it == preset })
    clickStrokeControl(window, "Continuar")
    check(ctrl.continueStroke)
    clickStrokeControl(window, "Presets de comportamento")
    clickStrokeControl(window, preset.name)
    check(!ctrl.continueStroke && ctrl.drawSettings == settings && ctrl.joinRadius == 33f)
    captureEditor(window, File("desktop/build/ui-stroke-presets-applied-$name.png"))
    clickStrokeControl(window, "Continuar")
    clickStrokeControl(window, "Presets de comportamento")
    clickStrokeControl(window, "Atualizar preset…")
    clickStrokeControl(window, "Cancelar")
    check(ctrl.behaviorPresets.single { it.id == preset.id } == preset && ctrl.continueStroke)
    clickStrokeControl(window, "Presets de comportamento")
    clickStrokeControl(window, "Atualizar preset…")
    clickStrokeControl(window, "Salvar")
    check(ctrl.behaviorPresets.single { it.id == preset.id }.continueStroke)
    clickStrokeControl(window, "Presets de comportamento")
    clickStrokeControl(window, "Excluir preset")
    check(ctrl.behaviorPresets.none { it.id == preset.id } && ctrl.activeBehaviorPresetId == null)
    check(engine.editableStrokeObjects.map { it.toJson().toString() } == document && EsenhoNativeBridge.nativePeekUndoToken() == token)
    check(StrokeAppearance.capture(engine)!!.copy(seed = brush.seed) == brush)
    captureEditor(window, File("desktop/build/ui-stroke-presets-removed-$name.png"))
    val target = children(window).filterIsInstance<SkiaLayer>().first().canvas
    clickEditor(window, target.width - 16, 72)
    ctrl.drawSettings = savedSettings
    ctrl.continueStroke = savedJoin
    ctrl.joinRadius = savedRadius
    checkNotNull(desktopUiTestCommand)("strokeBrush")
    delay(200)
    println("Desktop stroke behavior presets UI ($name): built-in choice, protected originals, copy/cancel, named save, persistence, update and removal passed")
}

internal suspend fun exerciseStrokeSelectionAppearance(window: java.awt.Window, name: String) {
    val view = checkNotNull(desktopUiTestCanvas)
    val engine = checkNotNull(view.engine)
    val saved = engine.editableStrokeObjects.toList()
    val selected = engine.selectedStrokeId
    val style = checkNotNull(saved.first().appearance)
    val p = floatArrayOf(view.editorBounds.width / 2f - 60f, view.editorBounds.height / 2f,
        view.editorBounds.width / 2f + 60f, view.editorBounds.height / 2f)
    view.inverseMatrix.mapPoints(p)
    val strokes = (0..2).map { i -> EditableStroke(closed = false,
        nodes = mutableListOf(StrokeNode(p[0], p[1] + i * 100f), StrokeNode(p[2], p[3] + i * 100f)),
        appearance = style.copy(color = listOf(0xff19568b, 0xffd65345, 0xff619a42)[i].toInt(),
            params = style.params.toMutableList().apply { set(1, 10 + i * 20) }, reversed = i == 0, scaleWidth = false)) }
    engine.editableStrokeObjects.clear()
    engine.editableStrokeObjects.addAll(strokes)
    engine.selectStroke(strokes[0].id)
    strokes.drop(1).forEach { engine.selectStroke(it.id, additive = true) }
    checkNotNull(desktopUiTestCommand)("strokeBrush")
    delay(200)
    clickStrokeControl(window, "Parâmetros do traço")
    awaitStrokeControl(window, "Editando 3 pinceladas")
    // triStateToggleable merges its children, so the mixed value belongs to
    // the labeled checkbox rather than a separately accessible "Misto" text.
    val mixedDirection = awaitStrokeControl(window, "Inverter direção").accessibleStateSet
    check(mixedDirection.contains(javax.accessibility.AccessibleState.INDETERMINATE)) {
        "Mixed stroke directions must expose an indeterminate checkbox: $mixedDirection"
    }
    for (control in listOf("Tamanho da seleção", "Opacidade da seleção", "Fluxo da seleção", "Usar cor atual"))
        check(strokeControl(window, control) == null) { "Stroke parameters still expose brush control: $control" }
    captureEditor(window, File("desktop/build/ui-stroke-selection-mixed-$name.png"))
    val before = strokes.map { it.toJson().toString() }
    val canvas = children(window).filterIsInstance<SkiaLayer>().first().canvas
    clickStrokeControl(window, "Inverter direção")
    check(strokes.all { it.appearance!!.reversed })
    val unifiedDirection = awaitStrokeControl(window, "Inverter direção").accessibleStateSet
    check(unifiedDirection.contains(javax.accessibility.AccessibleState.CHECKED) &&
        !unifiedDirection.contains(javax.accessibility.AccessibleState.INDETERMINATE)) {
        "Unified stroke directions must expose a checked checkbox: $unifiedDirection"
    }
    strokes.forEachIndexed { i, stroke ->
        val old = EditableStroke.fromJson(org.json.JSONObject(before[i]))
        check(stroke.nodes == old.nodes && stroke.appearance == old.appearance!!.copy(reversed = true))
    }
    clickStrokeControl(window, "Escalar espessura")
    check(strokes.all { it.appearance!!.scaleWidth })
    captureEditor(window, File("desktop/build/ui-stroke-selection-options-$name.png"))
    clickEditor(window, canvas.width - 16, 72)
    checkNotNull(desktopUiTestCommand)("undo")
    check(engine.editableStrokeObjects.all { !it.appearance!!.scaleWidth && it.appearance!!.reversed })
    checkNotNull(desktopUiTestCommand)("undo")
    check(engine.editableStrokeObjects.map { it.toJson().toString() } == before && engine.selectedEditableStrokes().size == 3)
    engine.editableStrokeObjects[0].locked = true
    engine.editableStrokeObjects[1].geometryLocked = true
    checkNotNull(desktopUiTestCommand)("strokeBrush")
    delay(200)
    clickStrokeControl(window, "Parâmetros do traço")
    awaitStrokeControl(window, "1 bloqueadas")
    clickStrokeControl(window, "Inverter direção")
    check(engine.editableStrokeObjects.all { it.appearance!!.reversed })
    clickEditor(window, canvas.width - 16, 72)
    checkNotNull(desktopUiTestCommand)("undo")
    check(engine.editableStrokeObjects[0].locked && engine.editableStrokeObjects[1].geometryLocked && !engine.editableStrokeObjects[1].appearance!!.reversed)
    val source = engine.editableStrokeObjects[2]
    val appearance = checkNotNull(source.appearance)
    engine.selectStroke(source.id)
    val autoSynced = checkNotNull(StrokeAppearance.capture(engine))
    check(autoSynced.name == appearance.name && autoSynced.color == appearance.color && autoSynced.params == appearance.params)
    checkNotNull(desktopUiTestCommand)("strokeBrush")
    delay(200)
    clickStrokeControl(window, "Parâmetros do traço")
    for (control in listOf("Inverter direção", "Escalar espessura"))
        awaitStrokeControl(window, control)
    for (control in listOf("Tamanho", "Opacidade", "Fluxo", "Usar cor atual"))
        check(strokeControl(window, control) == null) { "Stroke parameters still expose brush control: $control" }
    captureEditor(window, File("desktop/build/ui-stroke-brush-restored-$name.png"))
    clickEditor(window, canvas.width - 16, 72)
    engine.brushSize = 7f
    engine.currentColor = 0xffa83280.toInt()
    check(source.appearance!!.params[1] == 7 && source.appearance!!.color == 0xffa83280.toInt())
    engine.editableStrokeObjects.clear()
    engine.editableStrokeObjects.addAll(saved)
    engine.selectStroke(selected)
    checkNotNull(desktopUiTestCommand)("strokeBrush")
    delay(200)
    println("Desktop stroke parameters UI ($name): exclusive options, mixed selection, locks, undo and brush restoration passed")
}

internal suspend fun exerciseStrokeDailyActions(window: java.awt.Window, name: String) {
    val view = checkNotNull(desktopUiTestCanvas)
    val engine = checkNotNull(view.engine)
    val ctrl = engine.strokeController
    val saved = engine.editableStrokeObjects.toList()
    val selected = engine.selectedStrokeId
    val style = checkNotNull(saved.first().appearance)
    val points = floatArrayOf(view.editorBounds.center.x - view.editorBounds.left - 60f,
        view.editorBounds.center.y - view.editorBounds.top,
        view.editorBounds.center.x - view.editorBounds.left + 60f,
        view.editorBounds.center.y - view.editorBounds.top)
    view.inverseMatrix.mapPoints(points)
    val source = EditableStroke(name = "Source", closed = false, appearance = style.copy(color = 0xff19568b.toInt()),
        nodes = mutableListOf(StrokeNode(points[0], points[1]), StrokeNode(points[2], points[3])))
    val target = source.copy(id = java.util.UUID.randomUUID().toString(), name = "Target",
        appearance = style.copy(color = 0xffd65345.toInt()), nodes = source.nodes.mapTo(mutableListOf()) { it.copy().apply { move(0f, 120f) } })
    engine.editableStrokeObjects.clear()
    engine.editableStrokeObjects.addAll(listOf(source, target))
    engine.selectStroke(source.id)
    checkNotNull(desktopUiTestCommand)("strokeBrush")
    delay(200)
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    suspend fun action(label: String) {
        clickStrokeControl(window, "Mais ações da pincelada")
        clickStrokeControl(window, label)
        delay(150)
    }
    action("Copiar aparência")
    check(engine.hasCopiedStrokeAppearance && EsenhoNativeBridge.nativePeekUndoToken() == token)
    engine.selectStroke(target.id)
    checkNotNull(desktopUiTestCommand)("strokeBrush")
    delay(200)
    val nodes = target.nodes.map { it.copy() }
    action("Bloquear geometria")
    check(target.geometryLocked)
    action("Colar aparência")
    check(target.appearance == source.appearance && target.nodes == nodes && target.geometryLocked)
    captureEditor(window, File("desktop/build/ui-stroke-daily-paste-$name.png"))
    checkNotNull(desktopUiTestCommand)("undo")
    fun current() = engine.editableStrokeObjects.first { it.id == target.id }
    check(current().appearance!!.color == 0xffd65345.toInt() && current().geometryLocked)
    action("Reaplicar último pincel")
    check(current().appearance!!.color == 0xff19568b.toInt() && current().nodes == nodes)
    action("Bloquear pincelada")
    clickStrokeControl(window, "Mais ações da pincelada")
    check(!awaitStrokeControl(window, "Colar aparência").accessibleStateSet.contains(javax.accessibility.AccessibleState.ENABLED))
    check(!awaitStrokeControl(window, "Desbloquear geometria").accessibleStateSet.contains(javax.accessibility.AccessibleState.ENABLED))
    captureEditor(window, File("desktop/build/ui-stroke-daily-lock-$name.png"))
    clickStrokeControl(window, "Desbloquear pincelada")
    action("Desbloquear geometria")
    check(current().geometryEditable)
    val simplify = ctrl.beginAdjustment()!!
    simplify.update(simplify.initial.copy(simplification = .8f))
    ctrl.finishAdjustment(true)
    val samples = StrokeSamples((0..24).map { i -> StrokeSample(points[0] + (points[2] - points[0]) * i / 24f,
        points[1] + if (i % 2 == 0) 0f else .3f, .6f, i * 10L) })
    val settings = StrokeSourceSettings(stabilization = 0f, simplification = 0f, manualSpacing = true, spacing = 4f)
    val dense = EditableStroke(closed = false, appearance = style, nodes = samples.fit(settings), stroke = StrokeSource(samples, settings))
    engine.editableStrokeObjects.add(dense)
    engine.selectStroke(dense.id)
    checkNotNull(desktopUiTestCommand)("strokeBrush")
    delay(200)
    val count = dense.nodes.size
    action("Repetir simplificação")
    check(dense.nodes.size < count && dense.stroke!!.settings.simplification == .8f)
    checkNotNull(desktopUiTestCommand)("undo")
    check(engine.editableStrokeObjects.last().nodes.size == count)
    engine.editableStrokeObjects.clear()
    engine.editableStrokeObjects.addAll(saved)
    engine.selectStroke(selected)
    checkNotNull(desktopUiTestCommand)("strokeBrush")
    delay(200)
    println("Desktop daily actions UI ($name): copy/paste, last brush, geometry/full locks, repeated simplification and undo passed")
}

internal suspend fun exerciseStrokePicking(window: java.awt.Window, name: String) {
    val view = checkNotNull(desktopUiTestCanvas)
    val engine = checkNotNull(view.engine)
    val ctrl = engine.strokeController
    val saved = engine.editableStrokeObjects.toList()
    val selected = engine.selectedStrokeId
    val matrix = app.esenho.desktop.graphics.Matrix(view.transformMatrix)
    val snapEnabled = engine.strokeSnapConfig.snapEnabled
    // Picking and exact movement must be independent of saved editing preferences.
    engine.strokeSnapConfig.snapEnabled = false
    engine.selectPreset(BrushPresetModel.fromJson(org.json.JSONObject().put("name", "Picking").put("id", "stroke-picking")), false)
    engine.brushSize = 100f
    engine.brushOpacity = 1f
    engine.currentColor = 0xff19568b.toInt()
    val style = checkNotNull(StrokeAppearance.capture(engine))
    ctrl.showAuxiliaries = true
    ctrl.nodeAdditiveSelect = false
    ctrl.strokeAdditiveSelect = false
    checkNotNull(desktopUiTestCommand)("strokeBrush")
    delay(250)
    clickStrokeControl(window, "Pincelada: Editar Nós")
    check(ctrl.tool == StrokeTool.NODES)
    val x = view.editorBounds.center.x.toInt()
    val y = view.editorBounds.center.y.toInt()
    // Test setup puts one document pixel on one screen pixel in both window sizes.
    view.transformMatrix.reset()
    view.transformMatrix.postTranslate(x - view.editorBounds.left - engine.width / 2f,
        y - view.editorBounds.top - engine.height / 2f)
    view.updateInverseMatrix()
    fun stroke(offset: Int, color: Int): EditableStroke {
        val p = floatArrayOf(x - 70f - view.editorBounds.left, y + offset - view.editorBounds.top,
            x + 70f - view.editorBounds.left, y + offset - view.editorBounds.top)
        view.inverseMatrix.mapPoints(p)
        return EditableStroke(name = if (offset < 0) "Azul" else "Coral", closed = false,
            appearance = style.copy(color = color), nodes = mutableListOf(
                StrokeNode(p[0], p[1], type = StrokeNodeType.SMOOTH),
                StrokeNode(p[2], p[3], type = StrokeNodeType.SMOOTH)))
    }
    val first = stroke(-70, 0xff19568b.toInt())
    val second = stroke(70, 0xffd65345.toInt())
    engine.editableStrokeObjects.clear()
    engine.editableStrokeObjects.addAll(listOf(first, second))
    engine.selectStroke(first.id)
    engine.notifyEditableStrokesChanged()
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
    suspend fun checkNodes(suffix: String, selectedStroke: EditableStroke?) {
        val output = File("desktop/build/ui-stroke-picking-$suffix-$name.png")
        delay(150)
        captureEditor(window, output)
        val image = ImageIO.read(output)
        for (g in listOf(first, second)) {
            val point = screen(g.nodes.first().x, g.nodes.first().y)
            check(white(image, point) == (g === selectedStroke)) { "Nodes rendered outside the selected stroke ($name/$suffix)" }
        }
    }
    checkNodes("first", first)
    val midX = (second.nodes.first().x + second.nodes.last().x) / 2f
    val edge = screen(midX, second.nodes.first().y)
    val before = engine.editableStrokeObjects.map { it.toJson().toString() }
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    clickEditor(window, edge.first, edge.second)
    check(engine.selectedStrokeId == second.id && ctrl.selectedNodeIndices.isEmpty())
    checkNodes("second", second)
    clickStrokeControl(window, "Mais ações da pincelada")
    clickStrokeControl(window, "Ocultar linhas e nós")
    check(!ctrl.showAuxiliaries)
    for (attempt in 0 until 30) {
        if (strokeControl(window, "Ocultar linhas e nós") == null &&
            strokeControl(window, "Mostrar linhas e nós") == null) break
        delay(60)
    }
    check(strokeControl(window, "Ocultar linhas e nós") == null &&
        strokeControl(window, "Mostrar linhas e nós") == null) { "Stroke actions menu did not dismiss" }
    val firstCenter = screen((first.nodes.first().x + first.nodes.last().x) / 2f, first.nodes.first().y)
    clickEditor(window, firstCenter.first, firstCenter.second)
    check(engine.selectedStrokeId == null && ctrl.selectedNodeIndices.isEmpty()) {
        "Hidden-auxiliary picking ($name): selected=${engine.selectedStrokeId}, expected=null, " +
            "nodes=${ctrl.selectedNodeIndices}, tool=${ctrl.tool}, target=$firstCenter, bounds=${view.editorBounds}"
    }
    checkNodes("hidden", null)
    check(engine.editableStrokeObjects.map { it.toJson().toString() } == before && EsenhoNativeBridge.nativePeekUndoToken() == token)
    clickStrokeControl(window, "Mais ações da pincelada")
    clickStrokeControl(window, "Mostrar linhas e nós")
    clickStrokeControl(window, "Pincelada: Mover/Escalar/Rotacionar")
    check(ctrl.tool == StrokeTool.TRANSFORM)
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
    check(engine.selectedStrokeId == second.id && second.nodes == original.map { it.copy().apply { move(20f, 12f) } })
    captureEditor(window, File("desktop/build/ui-stroke-picking-moved-$name.png"))
    checkNotNull(desktopUiTestCommand)("undo")
    check(engine.editableStrokeObjects.last().nodes == original)
    clickEditor(window, x, y + 210)
    check(engine.selectedStrokeId == null)
    engine.editableStrokeObjects.clear()
    engine.editableStrokeObjects.addAll(saved)
    engine.selectStroke(selected)
    ctrl.showAuxiliaries = true
    engine.strokeSnapConfig.snapEnabled = snapEnabled
    view.transformMatrix.set(matrix)
    view.updateInverseMatrix()
    checkNotNull(desktopUiTestCommand)("strokeBrush")
    delay(200)
    println("Desktop picking UI ($name): wireframes, selected nodes, hidden auxiliaries, move, undo and blank selection passed")
}

internal suspend fun exerciseStrokeRefinement(window: java.awt.Window, name: String) {
    val view = checkNotNull(desktopUiTestCanvas)
    val engine = checkNotNull(view.engine)
    val ctrl = engine.strokeController
    val saved = engine.editableStrokeObjects.toList()
    val selected = engine.selectedStrokeId
    val target = children(window).filterIsInstance<SkiaLayer>().first().canvas
    val x = view.editorBounds.center.x.toInt()
    val y = view.editorBounds.center.y.toInt()
    val localX = x - view.editorBounds.left
    val localY = y - view.editorBounds.top
    val positions = floatArrayOf(localX - 80f, localY, localX, localY + 3f, localX + 80f, localY)
    view.inverseMatrix.mapPoints(positions)
    val stroke = EditableStroke(name = "Refino", closed = false, appearance = saved.first().appearance,
        nodes = (0..20).mapTo(mutableListOf()) { i ->
            val t = i / 20f
            StrokeNode(positions[0] + (positions[4] - positions[0]) * t,
                positions[1] + if (i % 2 == 0) 0f else positions[3] - positions[1], .6f)
        })
    engine.editableStrokeObjects.clear()
    engine.editableStrokeObjects.add(stroke)
    engine.selectStroke(stroke.id)
    ctrl.refineSettings = StrokeRefineSettings(radius = 60f, strength = 1f)
    if (name == "wide") clickStrokeControl(window, "Pincelada: Refinar")
    else checkNotNull(desktopUiTestCommand)("strokeRefine")
    delay(250)
    check(ctrl.tool == StrokeTool.REFINE)
    clickStrokeControl(window, "Propriedades do refino local")
    awaitStrokeControl(window, "Refino local")
    captureEditor(window, File("desktop/build/ui-stroke-refine-popup-$name.png"))
    // Choose each mode through the visible control, retaining the same pressure and radius.
    clickStrokeControl(window, "Simplificar")
    check(ctrl.refineSettings.mode == StrokeRefineMode.SIMPLIFY)
    clickStrokeControl(window, "Suavizar")
    check(ctrl.refineSettings.mode == StrokeRefineMode.SMOOTH)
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
    val before = stroke.toJson().toString()
    ctrl.showAuxiliaries = false
    mouse(MouseEvent.MOUSE_MOVED, -10)
    check(ctrl.refineCursor != null) { "Desktop hover didn't show the radius" }
    captureEditor(window, File("desktop/build/ui-stroke-refine-cursor-$name.png"))
    mouse(MouseEvent.MOUSE_PRESSED, -10)
    for (dx in -5..15 step 5) mouse(MouseEvent.MOUSE_DRAGGED, dx)
    check(ctrl.displayStroke(stroke).nodes != stroke.nodes) { "Mouse gesture didn't refine the selected stroke" }
    check(stroke.toJson().toString() == before) { "Mouse gesture committed before release" }
    captureEditor(window, File("desktop/build/ui-stroke-refine-preview-$name.png"))
    mouse(MouseEvent.MOUSE_RELEASED, 20)
    check(stroke.toJson().toString() != before && ctrl.refineCursor == null)
    captureEditor(window, File("desktop/build/ui-stroke-refine-result-$name.png"))
    check(engine.undo() && engine.editableStrokeObjects.single().toJson().toString() == before)
    check(engine.redo() && engine.editableStrokeObjects.single().toJson().toString() != before)
    ctrl.showAuxiliaries = true
    clickStrokeControl(window, "Propriedades do refino local")
    clickStrokeControl(window, "Simplificar")
    clickEditor(window, x, y - 120)
    delay(150)
    val refined = engine.editableStrokeObjects.single()
    val nodeCount = refined.nodes.size
    val smoothJson = refined.toJson().toString()
    mouse(MouseEvent.MOUSE_PRESSED, -10)
    for (dx in -5..15 step 5) mouse(MouseEvent.MOUSE_DRAGGED, dx)
    check(ctrl.displayStroke(refined).nodes.size < nodeCount && refined.nodes.size == nodeCount)
    captureEditor(window, File("desktop/build/ui-stroke-refine-simplify-$name.png"))
    mouse(MouseEvent.MOUSE_RELEASED, 20)
    for (attempt in 0 until 40) {
        if (refined.nodes.size < nodeCount) break
        delay(50)
    }
    check(refined.nodes.size < nodeCount) { "Simplification was not committed after the release event" }
    check(engine.undo() && engine.editableStrokeObjects.single().toJson().toString() == smoothJson)
    engine.editableStrokeObjects.clear()
    engine.editableStrokeObjects.addAll(saved)
    engine.selectStroke(selected)
    checkNotNull(desktopUiTestCommand)("strokeBrush")
    delay(200)
    println("Desktop refinement UI ($name): smooth, simplify, radius cursor, preview, release and undo/redo passed")
}

internal suspend fun exerciseStrokeTopology(window: java.awt.Window, name: String) {
    val view = checkNotNull(desktopUiTestCanvas)
    val engine = checkNotNull(view.engine)
    val ctrl = engine.strokeController
    val saved = engine.editableStrokeObjects.toList()
    val selected = engine.selectedStrokeId
    val target = children(window).filterIsInstance<SkiaLayer>().first().canvas
    val x = view.editorBounds.center.x.toInt()
    val y = view.editorBounds.center.y.toInt()
    val positions = floatArrayOf(x - view.editorBounds.left - 130f, y - view.editorBounds.top,
        x - view.editorBounds.left + 130f, y - view.editorBounds.top)
    view.inverseMatrix.mapPoints(positions)
    val stroke = EditableStroke(name = "Corte", closed = false, appearance = saved.first().appearance,
        nodes = mutableListOf(StrokeNode(positions[0], positions[1], .6f), StrokeNode(positions[2], positions[3], .6f)))
    engine.editableStrokeObjects.clear(); engine.editableStrokeObjects.add(stroke); engine.selectStroke(stroke.id)
    ctrl.refineSettings = StrokeRefineSettings(radius = 12f)
    ctrl.showAuxiliaries = false
    checkNotNull(desktopUiTestCommand)("strokeRefine")
    delay(200)
    clickStrokeControl(window, "Propriedades do refino local")
    clickStrokeControl(window, "Cortar")
    check(ctrl.refineSettings.mode == StrokeRefineMode.CUT)
    captureEditor(window, File("desktop/build/ui-stroke-cut-popup-$name.png"))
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
    val before = stroke.toJson().toString()
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    gesture()
    check(ctrl.displayStrokes(stroke).size == 2 && stroke.toJson().toString() == before)
    captureEditor(window, File("desktop/build/ui-stroke-cut-preview-$name.png"))
    clickStrokeControl(window, "Cancelar corte")
    check(!ctrl.hasPendingTopology && engine.editableStrokeObjects.single().toJson().toString() == before)
    gesture()
    clickStrokeControl(window, "Confirmar corte")
    check(engine.editableStrokeObjects.size == 2)
    captureEditor(window, File("desktop/build/ui-stroke-cut-result-$name.png"))
    check(engine.undo() && engine.editableStrokeObjects.single().toJson().toString() == before)
    check(EsenhoNativeBridge.nativePeekUndoToken() == token)
    check(engine.redo() && engine.editableStrokeObjects.size == 2)
    val first = engine.editableStrokeObjects[0].apply { this.name = "Azul" }
    val second = engine.editableStrokeObjects[1].apply { this.name = "Vermelho"; appearance = appearance!!.copy(color = 0xffb32330.toInt()) }
    engine.selectStroke(first.id); engine.selectStroke(second.id, additive = true)
    checkNotNull(desktopUiTestCommand)("strokeRefine")
    delay(150)
    clickStrokeControl(window, "Propriedades do refino local")
    clickStrokeControl(window, "Unir pontas")
    check(ctrl.refineSettings.mode == StrokeRefineMode.JOIN)
    clickEditor(window, x, y - 170)
    delay(150)
    val pairBefore = engine.editableStrokeObjects.map { it.toJson().toString() }
    gesture()
    clickStrokeControl(window, "Escolher aparência da união")
    awaitStrokeControl(window, "Aparência da união")
    clickStrokeControl(window, "2: Vermelho")
    check(ctrl.topologyAppearanceIndex == 1 && ctrl.displayStrokes(first).single().appearance!!.color == second.appearance!!.color)
    captureEditor(window, File("desktop/build/ui-stroke-join-appearance-$name.png"))
    clickEditor(window, x, y - 170)
    delay(150)
    clickStrokeControl(window, "Cancelar união")
    check(engine.editableStrokeObjects.map { it.toJson().toString() } == pairBefore)
    gesture()
    clickStrokeControl(window, "Escolher aparência da união")
    clickStrokeControl(window, "2: Vermelho")
    clickEditor(window, x, y - 170)
    delay(150)
    captureEditor(window, File("desktop/build/ui-stroke-join-preview-$name.png"))
    clickStrokeControl(window, "Confirmar união")
    check(engine.editableStrokeObjects.size == 1 && engine.editableStrokeObjects.single().appearance!!.color == second.appearance!!.color)
    val joined = engine.editableStrokeObjects.single().toJson().toString()
    captureEditor(window, File("desktop/build/ui-stroke-join-result-$name.png"))
    check(engine.undo() && engine.editableStrokeObjects.map { it.toJson().toString() } == pairBefore && engine.selectedEditableStrokes().size == 2)
    check(engine.redo() && engine.editableStrokeObjects.single().toJson().toString() == joined)
    engine.editableStrokeObjects.clear(); engine.editableStrokeObjects.addAll(saved); engine.selectStroke(selected)
    ctrl.showAuxiliaries = true
    checkNotNull(desktopUiTestCommand)("strokeBrush")
    delay(200)
    println("Desktop cut/join UI ($name): controls, local cut, two endpoints, appearance choice, cancel/confirm and undo/redo passed")
}

internal suspend fun exerciseStrokeRedraw(window: java.awt.Window, name: String) {
    val view = checkNotNull(desktopUiTestCanvas)
    val engine = checkNotNull(view.engine)
    val ctrl = engine.strokeController
    val saved = engine.editableStrokeObjects.toList()
    val selected = engine.selectedStrokeId
    val target = children(window).filterIsInstance<SkiaLayer>().first().canvas
    val x = view.editorBounds.center.x.toInt()
    val y = view.editorBounds.center.y.toInt()
    val positions = floatArrayOf(x - view.editorBounds.left - 130f, y - view.editorBounds.top,
        x - view.editorBounds.left + 130f, y - view.editorBounds.top)
    view.inverseMatrix.mapPoints(positions)
    val stroke = EditableStroke(name = "Redesenhar", closed = false, appearance = saved.first().appearance,
        nodes = mutableListOf(StrokeNode(positions[0], positions[1], .6f), StrokeNode(positions[2], positions[3], .6f)))
    engine.editableStrokeObjects.clear(); engine.editableStrokeObjects.add(stroke); engine.selectStroke(stroke.id)
    ctrl.refineSettings = StrokeRefineSettings(radius = 12f)
    ctrl.drawSettings = StrokeSourceSettings()
    ctrl.showAuxiliaries = false
    checkNotNull(desktopUiTestCommand)("strokeRefine")
    delay(200)
    clickStrokeControl(window, "Propriedades do refino local")
    clickStrokeControl(window, "Redesenhar")
    check(ctrl.refineSettings.mode == StrokeRefineMode.REDRAW)
    awaitStrokeControl(window, "Encaixe")
    captureEditor(window, File("desktop/build/ui-stroke-redraw-popup-$name.png"))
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
        awaitStrokeControl(window, "Confirmar trecho")
        awaitStrokeControl(window, "Cancelar trecho")
    }
    val before = stroke.toJson().toString()
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    gesture()
    check(stroke.toJson().toString() == before && EsenhoNativeBridge.nativePeekUndoToken() == token)
    check(ctrl.redrawOriginal() != null && ctrl.displayStroke(stroke).nodes.any { it.y < positions[1] })
    captureEditor(window, File("desktop/build/ui-stroke-redraw-preview-$name.png"))
    clickStrokeControl(window, "Cancelar trecho")
    check(!ctrl.hasPendingRedraw && stroke.toJson().toString() == before)
    gesture()
    val preview = ctrl.displayStroke(stroke).toJson().toString()
    clickStrokeControl(window, "Confirmar trecho")
    check(!ctrl.hasPendingRedraw && stroke.toJson().toString() == preview)
    captureEditor(window, File("desktop/build/ui-stroke-redraw-result-$name.png"))
    check(engine.undo() && engine.editableStrokeObjects.single().toJson().toString() == before)
    check(EsenhoNativeBridge.nativePeekUndoToken() == token)
    check(engine.redo() && engine.editableStrokeObjects.single().toJson().toString() == preview)
    engine.editableStrokeObjects.clear(); engine.editableStrokeObjects.addAll(saved); engine.selectStroke(selected)
    ctrl.showAuxiliaries = true
    checkNotNull(desktopUiTestCommand)("strokeBrush")
    delay(200)
    println("Desktop redraw UI ($name): mode control, stroke, highlighted interval, explicit confirmation, cancellation and undo/redo passed")
}

internal suspend fun exerciseStrokePush(window: java.awt.Window, name: String) {
    val view = checkNotNull(desktopUiTestCanvas)
    val engine = checkNotNull(view.engine)
    val ctrl = engine.strokeController
    val saved = engine.editableStrokeObjects.toList()
    val selected = engine.selectedStrokeId
    val target = children(window).filterIsInstance<SkiaLayer>().first().canvas
    val x = view.editorBounds.center.x.toInt()
    val y = view.editorBounds.center.y.toInt()
    val localX = x - view.editorBounds.left
    val localY = y - view.editorBounds.top
    val positions = floatArrayOf(localX - 130f, localY, localX + 130f, localY)
    view.inverseMatrix.mapPoints(positions)
    val stroke = EditableStroke(name = "Empurrar", closed = false, appearance = saved.first().appearance,
        nodes = (0..20).mapTo(mutableListOf()) { i ->
            StrokeNode(positions[0] + (positions[2] - positions[0]) * i / 20f, positions[1], .6f)
        })
    engine.editableStrokeObjects.clear()
    engine.editableStrokeObjects.add(stroke)
    engine.selectStroke(stroke.id)
    ctrl.refineSettings = StrokeRefineSettings(radius = 60f, strength = 1f)
    checkNotNull(desktopUiTestCommand)("strokeRefine")
    delay(200)
    clickStrokeControl(window, "Propriedades do refino local")
    clickStrokeControl(window, "Empurrar")
    check(ctrl.refineSettings.mode == StrokeRefineMode.PUSH)
    check(strokeControl(window, "Proteger cantos") == null)
    clickStrokeControl(window, "Avançados")
    awaitStrokeControl(window, "Proteger cantos")
    captureEditor(window, File("desktop/build/ui-stroke-push-popup-$name.png"))
    clickEditor(window, x, y - 160)
    delay(150)
    suspend fun mouse(id: Int, dy: Int) {
        val drag = id == MouseEvent.MOUSE_DRAGGED
        val mask = if (id == MouseEvent.MOUSE_RELEASED) 0 else MouseEvent.BUTTON1_DOWN_MASK
        target.dispatchEvent(MouseEvent(target, id, System.currentTimeMillis(), mask, x, y + dy,
            if (drag) 0 else 1, false, if (drag) 0 else 1))
        delay(80)
    }
    val before = stroke.toJson().toString()
    val nodes = stroke.nodes.map { it.copy() }
    ctrl.showAuxiliaries = false
    mouse(MouseEvent.MOUSE_PRESSED, 0)
    check(ctrl.displayStroke(stroke) === stroke)
    for (dy in -4 downTo -24 step 4) mouse(MouseEvent.MOUSE_DRAGGED, dy)
    val preview = ctrl.displayStroke(stroke)
    check(preview.nodes[10].y < stroke.nodes[10].y && preview.nodes.first() == nodes.first() &&
        preview.nodes.last() == nodes.last()) { "Desktop mouse did not push the local curve" }
    check(stroke.toJson().toString() == before)
    captureEditor(window, File("desktop/build/ui-stroke-push-preview-$name.png"))
    mouse(MouseEvent.MOUSE_RELEASED, -24)
    check(stroke.nodes == preview.nodes && ctrl.refineCursor == null)
    val after = stroke.toJson().toString()
    ctrl.showAuxiliaries = true
    view.invalidate()
    delay(150)
    captureEditor(window, File("desktop/build/ui-stroke-push-result-$name.png"))
    check(engine.undo() && engine.editableStrokeObjects.single().toJson().toString() == before)
    check(engine.redo() && engine.editableStrokeObjects.single().toJson().toString() == after)
    val restored = engine.editableStrokeObjects.single()
    mouse(MouseEvent.MOUSE_PRESSED, -24)
    mouse(MouseEvent.MOUSE_DRAGGED, -36)
    check(ctrl.displayStroke(restored).nodes != restored.nodes)
    checkNotNull(desktopUiTestCommand)("strokeBrush")
    mouse(MouseEvent.MOUSE_RELEASED, -36)
    check(restored.toJson().toString() == after) { "Tool switch committed the push preview" }
    engine.editableStrokeObjects.clear()
    engine.editableStrokeObjects.addAll(saved)
    engine.selectStroke(selected)
    checkNotNull(desktopUiTestCommand)("strokeBrush")
    delay(200)
    println("Desktop push UI ($name): mode control, local drag, preview, release, cancellation and undo/redo passed")
}

internal suspend fun exerciseStrokeWidth(window: java.awt.Window, name: String) {
    val view = checkNotNull(desktopUiTestCanvas)
    val engine = checkNotNull(view.engine)
    val ctrl = engine.strokeController
    val saved = engine.editableStrokeObjects.toList()
    val selected = engine.selectedStrokeId
    val target = children(window).filterIsInstance<SkiaLayer>().first().canvas
    val x = view.editorBounds.center.x.toInt()
    val y = view.editorBounds.center.y.toInt()
    val localX = x - view.editorBounds.left
    val localY = y - view.editorBounds.top
    val positions = floatArrayOf(localX - 130f, localY, localX + 130f, localY)
    view.inverseMatrix.mapPoints(positions)
    val stroke = EditableStroke(name = "Espessura", closed = false,
        appearance = saved.first().appearance, nodes = mutableListOf(
            StrokeNode(positions[0], positions[1], .6f), StrokeNode(positions[2], positions[3], .6f)))
    engine.editableStrokeObjects.clear()
    engine.editableStrokeObjects.add(stroke)
    engine.selectStroke(stroke.id)
    ctrl.refineSettings = StrokeRefineSettings(radius = 44f, strength = 1f)
    ctrl.showAuxiliaries = false
    checkNotNull(desktopUiTestCommand)("strokeRefine")
    delay(200)
    clickStrokeControl(window, "Propriedades do refino local")
    clickStrokeControl(window, "Engrossar")
    check(ctrl.refineSettings.mode == StrokeRefineMode.THICKEN)
    captureEditor(window, File("desktop/build/ui-stroke-width-popup-$name.png"))
    clickEditor(window, x, y - 140)
    delay(150)
    val nodes = stroke.nodes.map { it.copy() }
    val source = stroke.stroke
    val before = stroke.toJson().toString()
    suspend fun mouse(id: Int) {
        val mask = if (id == MouseEvent.MOUSE_RELEASED) 0 else MouseEvent.BUTTON1_DOWN_MASK
        target.dispatchEvent(MouseEvent(target, id, System.currentTimeMillis(), mask, x, y, 1, false, 1))
        delay(120)
    }
    mouse(MouseEvent.MOUSE_PRESSED)
    check(ctrl.displayStroke(stroke).widthProfile!!.at(.5f) > 1.9f && stroke.widthProfile == null)
    captureEditor(window, File("desktop/build/ui-stroke-width-preview-$name.png"))
    mouse(MouseEvent.MOUSE_RELEASED)
    check(stroke.nodes == nodes && stroke.stroke === source && stroke.widthProfile!!.at(.5f) > 1.9f)
    val after = stroke.toJson().toString()
    check(engine.undo() && engine.editableStrokeObjects.single().toJson().toString() == before)
    check(engine.redo() && engine.editableStrokeObjects.single().toJson().toString() == after)
    clickStrokeControl(window, "Propriedades do refino local")
    clickStrokeControl(window, "Afinar")
    check(ctrl.refineSettings.mode == StrokeRefineMode.THIN)
    clickEditor(window, x, y - 140)
    delay(150)
    mouse(MouseEvent.MOUSE_PRESSED)
    mouse(MouseEvent.MOUSE_RELEASED)
    mouse(MouseEvent.MOUSE_PRESSED)
    captureEditor(window, File("desktop/build/ui-stroke-width-thin-$name.png"))
    mouse(MouseEvent.MOUSE_RELEASED)
    val thin = engine.editableStrokeObjects.single()
    check(thin.widthProfile!!.at(.5f) < .6f && thin.nodes == nodes)
    check(engine.undo())
    engine.editableStrokeObjects.clear()
    engine.editableStrokeObjects.addAll(saved)
    engine.selectStroke(selected)
    ctrl.showAuxiliaries = true
    checkNotNull(desktopUiTestCommand)("strokeBrush")
    delay(200)
    println("Desktop width UI ($name): thickening, thinning, sparse stroke, preview and undo/redo passed")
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

/** Reorders a layer from the top-bar layer manager and checks the stack really moved. */
suspend fun exerciseLayerReordering(window: java.awt.Window) {
    val engine = checkNotNull(desktopUiTestCanvas).engine!!
    checkNotNull(desktopUiTestCommand)("layersBar")
    kotlinx.coroutines.delay(450)
    val before = engine.layers.map { it.id }
    check(before.size >= 3) { "expected at least three layers, got $before" }
    val topLayer = engine.layers.last()
    checkNotNull(compactBarLabelBounds(window, topLayer.name)) {
        "Layer row ${topLayer.name} is not visible in the layer manager"
    }
    clickBarControl(window, "Ações de ${topLayer.name}")
    clickBarControl(window, "Mover para baixo")
    kotlinx.coroutines.delay(500)
    val after = engine.layers.map { it.id }
    check(after.toSet() == before.toSet()) { "layer reorder lost a layer: $before -> $after" }
    check(after != before) { "layer reorder did not move the stack: $before" }
    captureEditor(window, File("desktop/build/ui-layers-reordered.png"))
    checkNotNull(desktopUiTestCommand)("compact")
    println("Desktop UI: layer manager reorder OK")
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
