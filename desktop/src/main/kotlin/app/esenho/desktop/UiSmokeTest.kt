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

suspend fun exerciseTrajectoryBrush(window: java.awt.Window) {
    val view = checkNotNull(desktopUiTestCanvas)
    val engine = checkNotNull(view.engine)
    val ctrl = engine.vectorTrajectoryController
    val target = children(window).filterIsInstance<SkiaLayer>().first().canvas
    engine.selectPreset(BrushPresetModel.fromJson(org.json.JSONObject().put("name", "Trajetória").put("id", "trajectory-test")), false)
    engine.selectVectorTrajectory(null)
    engine.brushSize = 32f
    engine.currentColor = 0xff19568b.toInt()
    ctrl.hideWhileDrawing = true
    ctrl.drawSettings = TrajectoryStrokeSettings(dynamics = TrajectoryDynamics(profile = TrajectoryProfile.TIPS))
    checkNotNull(desktopUiTestCommand)("trajectoryBrush")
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
    captureEditor(window, File("desktop/build/ui-trajectory-preview.png"))
    check(ctrl.draftTrajectory?.appearance != null && engine.vectorTrajectories.isEmpty())
    mouse(MouseEvent.MOUSE_RELEASED, 138, -15)
    delay(400)
    check(engine.vectorTrajectories.single().appearance != null && ctrl.draftTrajectory == null)
    captureEditor(window, File("desktop/build/ui-trajectory-stroke.png"))
    awaitTrajectoryControl(window, "Traço")
    clickTrajectoryControl(window, "Propriedades do pincel vetorial")
    awaitTrajectoryControl(window, "Pincel vetorial")
    captureEditor(window, File("desktop/build/ui-trajectory-popup.png"))
    exerciseTrajectoryPopup(window, "wide")
}

private fun trajectoryWindows(window: java.awt.Window): List<java.awt.Window> = listOf(window) +
    java.awt.Window.getWindows().filter { candidate ->
        candidate !== window && candidate.isShowing && generateSequence(candidate.owner) { it.owner }.any { it === window }
    }

private fun trajectoryControl(window: java.awt.Window, name: String): javax.accessibility.AccessibleContext? {
    fun find(accessible: javax.accessibility.Accessible): javax.accessibility.AccessibleContext? {
        val ctx = accessible.accessibleContext ?: return null
        if (ctx.accessibleName == name || ctx.accessibleDescription == name) return ctx
        for (i in 0 until ctx.accessibleChildrenCount) {
            ctx.getAccessibleChild(i)?.let { find(it) }?.let { return it }
        }
        return null
    }
    return trajectoryWindows(window).asReversed().firstNotNullOfOrNull { find(it) }
}

private suspend fun awaitTrajectoryControl(window: java.awt.Window, name: String): javax.accessibility.AccessibleContext {
    repeat(20) {
        trajectoryControl(window, name)?.let { return it }
        delay(50)
    }
    fun names(accessible: javax.accessibility.Accessible): List<String> {
        val ctx = accessible.accessibleContext ?: return emptyList()
        return listOfNotNull(ctx.accessibleName, ctx.accessibleDescription) + (0 until ctx.accessibleChildrenCount).flatMap {
            ctx.getAccessibleChild(it)?.let(::names) ?: emptyList()
        }
    }
    val trajectoryNames = names(window).filter { it.contains("Trajetória") || it.contains("Refin") }
    println("Available trajectory controls: $trajectoryNames")
    error("Trajectory popup did not expose control: $name")
}

private suspend fun clickTrajectoryControl(window: java.awt.Window, name: String) {
    if (name.startsWith("Trajetória: ") && trajectoryControl(window, name) != null) {
        scrollBarToControl(window, "Barra de ferramentas", name)
    } else if (trajectoryControl(window, name) == null && trajectoryControl(window, "Barra de propriedades da trajetória") != null) {
        scrollBarToControl(window, "Barra de propriedades da trajetória", name)
    }
    awaitTrajectoryControl(window, name)
    // Let popup placement settle before translating accessibility bounds into a mouse target.
    delay(120)
    val component = checkNotNull(awaitTrajectoryControl(window, name).accessibleComponent)
    val owner = trajectoryWindows(window).lastOrNull { trajectoryControl(it, name) != null } ?: window
    val target = children(owner).filterIsInstance<SkiaLayer>().first().canvas
    val point = component.locationOnScreen
    val origin = target.locationOnScreen
    val x = point.x - origin.x + component.size.width / 2
    val y = point.y - origin.y + component.size.height / 2
    check(x in 0 until target.width && y in 0 until target.height) { "$name is outside the visible window" }
    clickEditor(owner, x, y)
}

internal suspend fun exerciseTrajectoryPopup(window: java.awt.Window, name: String) {
    val engine = checkNotNull(desktopUiTestCanvas?.engine)
    val ctrl = engine.vectorTrajectoryController
    if (trajectoryControl(window, "Pincel vetorial") == null) clickTrajectoryControl(window, "Propriedades do pincel vetorial")
    awaitTrajectoryControl(window, "Traço")
    awaitTrajectoryControl(window, "Pressão")
    check(trajectoryControl(window, "Opções") == null && trajectoryControl(window, "Aparência") == null)
    clickTrajectoryControl(window, "Novo traço")
    check(!ctrl.continueStroke)
    clickTrajectoryControl(window, "Continuar")
    check(ctrl.continueStroke)
    clickTrajectoryControl(window, "Pressão")
    clickTrajectoryControl(window, "Fixa")
    check(ctrl.drawSettings.dynamics.pressure == TrajectoryPressure.FIXED)
    captureEditor(window, File("desktop/build/ui-trajectory-pressure-$name.png"))
    clickTrajectoryControl(window, "Ajustar último traço")
    check(ctrl.adjustment != null) { "Adjust stroke did not open an adjustment session" }
    val before = engine.vectorTrajectories.single().toJson().toString()
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    clickTrajectoryControl(window, "Pressão")
    clickTrajectoryControl(window, "Velocidade")
    check(ctrl.adjustment!!.settings.dynamics.pressure == TrajectoryPressure.SPEED)
    check(engine.vectorTrajectories.single().toJson().toString() == before)
    captureEditor(window, File("desktop/build/ui-trajectory-adjust-$name.png"))
    clickTrajectoryControl(window, "Extremidades")
    awaitTrajectoryControl(window, "Comprimento inicial")
    clickTrajectoryControl(window, "Uniforme")
    check(ctrl.adjustment!!.settings.dynamics.profile == TrajectoryProfile.UNIFORM)
    captureEditor(window, File("desktop/build/ui-trajectory-tips-$name.png"))
    clickTrajectoryControl(window, "Cancelar")
    check(ctrl.adjustment == null && engine.vectorTrajectories.single().toJson().toString() == before)
    check(EsenhoNativeBridge.nativePeekUndoToken() == token)
    clickTrajectoryControl(window, "Propriedades do pincel vetorial")
    clickTrajectoryControl(window, "Ajustar último traço")
    clickTrajectoryControl(window, "Pressão")
    clickTrajectoryControl(window, "Fixa")
    clickTrajectoryControl(window, "Confirmar")
    check(ctrl.adjustment == null && engine.vectorTrajectories.single().stroke!!.settings.dynamics.pressure == TrajectoryPressure.FIXED)
    check(engine.undo() && engine.vectorTrajectories.single().toJson().toString() == before)
    checkNotNull(desktopUiTestCommand)("trajectoryBrush")
    println("Desktop trajectory UI ($name): popup, pressure, new/continue, cancellation, confirmation and undo passed")
}

internal suspend fun exerciseTrajectoryPopupSections(window: java.awt.Window, name: String) {
    val view = checkNotNull(desktopUiTestCanvas)
    val engine = checkNotNull(view.engine)
    val ctrl = engine.vectorTrajectoryController
    val savedSettings = ctrl.drawSettings
    val savedJoin = ctrl.continueStroke
    val savedHide = ctrl.hideWhileDrawing
    val savedAuxiliaries = ctrl.showAuxiliaries
    val settings = savedSettings.copy(stabilization = .25f, closed = false, adaptive = true, manualSpacing = true, spacing = 37f,
        tension = .24f, dynamics = savedSettings.dynamics.copy(pressure = TrajectoryPressure.REAL,
            minimum = .1f, maximum = .9f, influence = .8f, inverted = true, startLength = .2f, endLength = .15f))
    ctrl.drawSettings = settings
    ctrl.continueStroke = true; ctrl.hideWhileDrawing = false; ctrl.showAuxiliaries = true
    checkNotNull(desktopUiTestCommand)("trajectoryBrush")
    delay(200)
    val before = engine.vectorTrajectories.map { it.toJson().toString() }
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    clickTrajectoryControl(window, "Propriedades do pincel vetorial")
    for (tab in listOf("Traço", "Pressão"))
        awaitTrajectoryControl(window, tab)
    check(trajectoryControl(window, "Opções") == null && trajectoryControl(window, "Aparência") == null &&
        trajectoryControl(window, "Linhas e nós visíveis") == null)
    awaitTrajectoryControl(window, "25%")
    check(trajectoryControl(window, "26%") == null) { "Stabilizer 0.25f must display 25%, not 26%" }
    check(trajectoryControl(window, "Tensão") == null && trajectoryControl(window, "Espaçamento manual") == null)
    val triggerComp = checkNotNull(awaitTrajectoryControl(window, "Propriedades do pincel vetorial").accessibleComponent)
    val popupOwner = trajectoryWindows(window).lastOrNull { trajectoryControl(it, "Pincel vetorial") != null } ?: window
    val popupBottom = popupOwner.locationOnScreen.y + popupOwner.height
    if (popupOwner !== window) {
        check(popupBottom <= triggerComp.locationOnScreen.y) {
            "Vector brush popup overlaps trigger bar: popupBottom=$popupBottom triggerTop=${triggerComp.locationOnScreen.y}"
        }
    }
    captureEditor(window, File("desktop/build/ui-trajectory-sections-default-$name.png"))
    val target = children(window).filterIsInstance<SkiaLayer>().first().canvas
    suspend fun scrollPopup(anchorName: String, amount: Int) {
        val scrollOwner = trajectoryWindows(window).lastOrNull { trajectoryControl(it, anchorName) != null } ?: window
        val scrollTarget = children(scrollOwner).filterIsInstance<SkiaLayer>().first().canvas
        val anchor = checkNotNull(awaitTrajectoryControl(window, anchorName).accessibleComponent)
        val origin = scrollTarget.locationOnScreen
        val scrollX = anchor.locationOnScreen.x - origin.x + anchor.size.width / 2
        val scrollY = anchor.locationOnScreen.y - origin.y + anchor.size.height / 2
        scrollTarget.dispatchEvent(java.awt.event.MouseWheelEvent(scrollTarget, MouseEvent.MOUSE_WHEEL,
            System.currentTimeMillis(), 0, scrollX, scrollY, 0, false,
            java.awt.event.MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, amount))
        delay(200)
    }
    clickTrajectoryControl(window, "Novo traço")
    check(!ctrl.continueStroke && trajectoryControl(window, "Raio de união") == null)
    clickTrajectoryControl(window, "Continuar")
    awaitTrajectoryControl(window, "Raio de união")
    clickTrajectoryControl(window, "Ocultar trajetórias ao pintar")
    check(ctrl.hideWhileDrawing)
    clickTrajectoryControl(window, "Ocultar trajetórias ao pintar")
    clickTrajectoryControl(window, "Fechar caminho")
    check(ctrl.drawSettings.closed)
    clickTrajectoryControl(window, "Pressão")
    check(trajectoryControl(window, "Extremidades") == null && trajectoryControl(window, "Perfil de espessura") == null)
    clickTrajectoryControl(window, "Traço")
    clickTrajectoryControl(window, "Fechar caminho")
    if (name == "short") scrollPopup("Fechar caminho", 6)
    clickTrajectoryControl(window, "Avançados")
    awaitTrajectoryControl(window, "Tensão")
    awaitTrajectoryControl(window, "Distância entre nós")
    if (name != "short") {
        scrollPopup("Avançados", 6)
        clickTrajectoryControl(window, "Amostragem adaptativa")
        check(!ctrl.drawSettings.adaptive)
        clickTrajectoryControl(window, "Amostragem adaptativa")
        scrollPopup("Amostragem adaptativa", 6)
        clickTrajectoryControl(window, "Espaçamento manual")
        check(!ctrl.drawSettings.manualSpacing && trajectoryControl(window, "Distância entre nós") == null)
        clickTrajectoryControl(window, "Espaçamento manual")
        scrollPopup("Espaçamento manual", -10)
    }
    check(ctrl.drawSettings == settings)
    clickTrajectoryControl(window, "Avançados")
    check(trajectoryControl(window, "Tensão") == null)
    clickTrajectoryControl(window, "Pressão")
    check(trajectoryControl(window, "Estabilizador") == null && trajectoryControl(window, "Mínimo") == null)
    awaitTrajectoryControl(window, "Perfil de espessura")
    if (name == "short") scrollPopup("Perfil de espessura", 6)
    clickTrajectoryControl(window, "Avançados")
    scrollPopup("Avançados", 8)
    clickTrajectoryControl(window, "Inverter pressão")
    check(!ctrl.drawSettings.dynamics.inverted)
    clickTrajectoryControl(window, "Inverter pressão")
    check(ctrl.drawSettings == settings)
    captureEditor(window, File("desktop/build/ui-trajectory-sections-advanced-$name.png"))
    scrollPopup("Inverter pressão", if (name == "short") -2 else -12)
    clickTrajectoryControl(window, "Avançados")
    clickTrajectoryControl(window, "Extremidades")
    awaitTrajectoryControl(window, "Comprimento inicial")
    check(trajectoryControl(window, "Afinamento inicial") == null)
    scrollPopup("Comprimento inicial", 6)
    clickTrajectoryControl(window, "Corrigir extremidades")
    check(ctrl.drawSettings.correctEnds != settings.correctEnds)
    clickTrajectoryControl(window, "Corrigir extremidades")
    captureEditor(window, File("desktop/build/ui-trajectory-sections-visibility-$name.png"))
    check(ctrl.drawSettings == settings && engine.vectorTrajectories.map { it.toJson().toString() } == before)
    check(EsenhoNativeBridge.nativePeekUndoToken() == token)
    clickEditor(window, target.width - 16, 72)
    delay(150)
    check(trajectoryControl(window, "Pincel vetorial") == null)
    ctrl.drawSettings = savedSettings; ctrl.continueStroke = savedJoin
    ctrl.hideWhileDrawing = savedHide; ctrl.showAuxiliaries = savedAuxiliaries
    checkNotNull(desktopUiTestCommand)("trajectoryBrush")
    delay(200)
    println("Desktop trajectory sections ($name): compact 2-tab layout, preview, inline sliders, stabilizer scale, bounds and scrolling passed")
}

internal suspend fun exerciseTrajectoryBehaviorPresets(window: java.awt.Window, name: String) {
    val engine = checkNotNull(desktopUiTestCanvas?.engine)
    val ctrl = engine.vectorTrajectoryController
    val savedSettings = ctrl.drawSettings
    val savedJoin = ctrl.continueStroke
    val savedRadius = ctrl.joinRadius
    ctrl.drawSettings = TrajectoryStrokeSettings(stabilization = .7f,
        dynamics = TrajectoryDynamics(pressure = TrajectoryPressure.SPEED, profile = TrajectoryProfile.TIPS, startLength = .25f))
    ctrl.continueStroke = false
    ctrl.joinRadius = 33f
    val settings = ctrl.drawSettings
    val document = engine.vectorTrajectories.map { it.toJson().toString() }
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    val brush = checkNotNull(TrajectoryAppearance.capture(engine))
    checkNotNull(desktopUiTestCommand)("trajectoryBrush")
    delay(200)
    clickTrajectoryControl(window, "Propriedades do pincel vetorial")
    clickTrajectoryControl(window, "Presets de comportamento")
    awaitTrajectoryControl(window, "Prontos do Esenho")
    clickTrajectoryControl(window, "Contorno suave")
    check(ctrl.activeBehaviorPresetId == "trajectory:builtin:outline" && ctrl.continueStroke)
    check(engine.vectorTrajectories.map { it.toJson().toString() } == document && EsenhoNativeBridge.nativePeekUndoToken() == token)
    captureEditor(window, File("desktop/build/ui-trajectory-presets-builtin-$name.png"))
    clickTrajectoryControl(window, "Presets de comportamento")
    check(trajectoryControl(window, "Atualizar preset…") == null && trajectoryControl(window, "Excluir preset") == null)
    clickTrajectoryControl(window, "Salvar cópia…")
    clickTrajectoryControl(window, "Cancelar")
    ctrl.drawSettings = settings
    ctrl.continueStroke = false
    ctrl.joinRadius = 33f
    checkNotNull(desktopUiTestCommand)("trajectoryBrush")
    clickTrajectoryControl(window, "Presets de comportamento")
    clickTrajectoryControl(window, "Salvar cópia…")
    val field = awaitTrajectoryControl(window, "Nome do comportamento")
    checkNotNull(field.accessibleEditableText) { "Behavior name does not expose editable text" }.setTextContents("Comportamento UI $name")
    delay(150)
    captureEditor(window, File("desktop/build/ui-trajectory-presets-save-$name.png"))
    clickTrajectoryControl(window, "Salvar")
    val preset = ctrl.behaviorPresets.single { it.name == "Comportamento UI $name" }
    check(preset.settings == settings && !preset.continueStroke && preset.joinRadius == 33f)
    check(engine.storageManager.loadTrajectoryBehaviorPresets().any { it == preset })
    clickTrajectoryControl(window, "Continuar")
    check(ctrl.continueStroke)
    clickTrajectoryControl(window, "Presets de comportamento")
    clickTrajectoryControl(window, preset.name)
    check(!ctrl.continueStroke && ctrl.drawSettings == settings && ctrl.joinRadius == 33f)
    captureEditor(window, File("desktop/build/ui-trajectory-presets-applied-$name.png"))
    clickTrajectoryControl(window, "Continuar")
    clickTrajectoryControl(window, "Presets de comportamento")
    clickTrajectoryControl(window, "Atualizar preset…")
    clickTrajectoryControl(window, "Cancelar")
    check(ctrl.behaviorPresets.single { it.id == preset.id } == preset && ctrl.continueStroke)
    clickTrajectoryControl(window, "Presets de comportamento")
    clickTrajectoryControl(window, "Atualizar preset…")
    clickTrajectoryControl(window, "Salvar")
    check(ctrl.behaviorPresets.single { it.id == preset.id }.continueStroke)
    clickTrajectoryControl(window, "Presets de comportamento")
    clickTrajectoryControl(window, "Excluir preset")
    check(ctrl.behaviorPresets.none { it.id == preset.id } && ctrl.activeBehaviorPresetId == null)
    check(engine.vectorTrajectories.map { it.toJson().toString() } == document && EsenhoNativeBridge.nativePeekUndoToken() == token)
    check(TrajectoryAppearance.capture(engine)!!.copy(seed = brush.seed) == brush)
    captureEditor(window, File("desktop/build/ui-trajectory-presets-removed-$name.png"))
    val target = children(window).filterIsInstance<SkiaLayer>().first().canvas
    clickEditor(window, target.width - 16, 72)
    ctrl.drawSettings = savedSettings
    ctrl.continueStroke = savedJoin
    ctrl.joinRadius = savedRadius
    checkNotNull(desktopUiTestCommand)("trajectoryBrush")
    delay(200)
    println("Desktop trajectory behavior presets UI ($name): built-in choice, protected originals, copy/cancel, named save, persistence, update and removal passed")
}

internal suspend fun exerciseTrajectorySelectionAppearance(window: java.awt.Window, name: String) {
    val view = checkNotNull(desktopUiTestCanvas)
    val engine = checkNotNull(view.engine)
    val saved = engine.vectorTrajectories.toList()
    val selected = engine.selectedVectorTrajectoryId
    val style = checkNotNull(saved.first().appearance)
    val p = floatArrayOf(view.editorBounds.width / 2f - 60f, view.editorBounds.height / 2f,
        view.editorBounds.width / 2f + 60f, view.editorBounds.height / 2f)
    view.inverseMatrix.mapPoints(p)
    val trajectories = (0..2).map { i -> VectorTrajectoryObject(closed = false,
        nodes = mutableListOf(VectorTrajectoryNode(p[0], p[1] + i * 100f), VectorTrajectoryNode(p[2], p[3] + i * 100f)),
        appearance = style.copy(color = listOf(0xff19568b, 0xffd65345, 0xff619a42)[i].toInt(),
            params = style.params.toMutableList().apply { set(1, 10 + i * 20) }, reversed = i == 0, scaleWidth = false)) }
    engine.vectorTrajectories.clear()
    engine.vectorTrajectories.addAll(trajectories)
    engine.selectVectorTrajectory(trajectories[0].id)
    trajectories.drop(1).forEach { engine.selectVectorTrajectory(it.id, additive = true) }
    checkNotNull(desktopUiTestCommand)("trajectoryBrush")
    delay(200)
    clickTrajectoryControl(window, "Parâmetros da seleção")
    awaitTrajectoryControl(window, "Editando 3 trajetórias")
    // triStateToggleable merges its children, so the mixed value belongs to
    // the labeled checkbox rather than a separately accessible "Misto" text.
    val mixedDirection = awaitTrajectoryControl(window, "Inverter direção").accessibleStateSet
    check(mixedDirection.contains(javax.accessibility.AccessibleState.INDETERMINATE)) {
        "Mixed trajectory directions must expose an indeterminate checkbox: $mixedDirection"
    }
    for (control in listOf("Tamanho da seleção", "Opacidade da seleção", "Fluxo da seleção", "Usar cor atual"))
        check(trajectoryControl(window, control) == null) { "Trajectory parameters still expose brush control: $control" }
    captureEditor(window, File("desktop/build/ui-trajectory-selection-mixed-$name.png"))
    val before = trajectories.map { it.toJson().toString() }
    val canvas = children(window).filterIsInstance<SkiaLayer>().first().canvas
    clickTrajectoryControl(window, "Inverter direção")
    check(trajectories.all { it.appearance!!.reversed })
    val unifiedDirection = awaitTrajectoryControl(window, "Inverter direção").accessibleStateSet
    check(unifiedDirection.contains(javax.accessibility.AccessibleState.CHECKED) &&
        !unifiedDirection.contains(javax.accessibility.AccessibleState.INDETERMINATE)) {
        "Unified trajectory directions must expose a checked checkbox: $unifiedDirection"
    }
    trajectories.forEachIndexed { i, trajectory ->
        val old = VectorTrajectoryObject.fromJson(org.json.JSONObject(before[i]))
        check(trajectory.nodes == old.nodes && trajectory.appearance == old.appearance!!.copy(reversed = true))
    }
    clickTrajectoryControl(window, "Escalar espessura")
    check(trajectories.all { it.appearance!!.scaleWidth })
    captureEditor(window, File("desktop/build/ui-trajectory-selection-options-$name.png"))
    clickEditor(window, canvas.width - 16, 72)
    checkNotNull(desktopUiTestCommand)("undo")
    check(engine.vectorTrajectories.all { !it.appearance!!.scaleWidth && it.appearance!!.reversed })
    checkNotNull(desktopUiTestCommand)("undo")
    check(engine.vectorTrajectories.map { it.toJson().toString() } == before && engine.selectedVectorTrajectories().size == 3)
    engine.vectorTrajectories[0].locked = true
    engine.vectorTrajectories[1].geometryLocked = true
    checkNotNull(desktopUiTestCommand)("trajectoryBrush")
    delay(200)
    clickTrajectoryControl(window, "Parâmetros da seleção")
    awaitTrajectoryControl(window, "1 bloqueadas")
    clickTrajectoryControl(window, "Inverter direção")
    check(engine.vectorTrajectories.all { it.appearance!!.reversed })
    clickEditor(window, canvas.width - 16, 72)
    checkNotNull(desktopUiTestCommand)("undo")
    check(engine.vectorTrajectories[0].locked && engine.vectorTrajectories[1].geometryLocked && !engine.vectorTrajectories[1].appearance!!.reversed)
    val source = engine.vectorTrajectories[2]
    val appearance = checkNotNull(source.appearance)
    engine.selectVectorTrajectory(source.id)
    val autoSynced = checkNotNull(TrajectoryAppearance.capture(engine))
    check(autoSynced.name == appearance.name && autoSynced.color == appearance.color && autoSynced.params == appearance.params)
    checkNotNull(desktopUiTestCommand)("trajectoryBrush")
    delay(200)
    clickTrajectoryControl(window, "Parâmetros da trajetória")
    for (control in listOf("Inverter direção", "Escalar espessura"))
        awaitTrajectoryControl(window, control)
    for (control in listOf("Tamanho", "Opacidade", "Fluxo", "Usar cor atual"))
        check(trajectoryControl(window, control) == null) { "Trajectory parameters still expose brush control: $control" }
    captureEditor(window, File("desktop/build/ui-trajectory-brush-restored-$name.png"))
    clickEditor(window, canvas.width - 16, 72)
    engine.brushSize = 7f
    engine.currentColor = 0xffa83280.toInt()
    check(source.appearance!!.params[1] == 7 && source.appearance!!.color == 0xffa83280.toInt())
    engine.vectorTrajectories.clear()
    engine.vectorTrajectories.addAll(saved)
    engine.selectVectorTrajectory(selected)
    checkNotNull(desktopUiTestCommand)("trajectoryBrush")
    delay(200)
    println("Desktop trajectory parameters UI ($name): exclusive options, mixed selection, locks, undo and brush restoration passed")
}

internal suspend fun exerciseTrajectoryDailyActions(window: java.awt.Window, name: String) {
    val view = checkNotNull(desktopUiTestCanvas)
    val engine = checkNotNull(view.engine)
    val ctrl = engine.vectorTrajectoryController
    val saved = engine.vectorTrajectories.toList()
    val selected = engine.selectedVectorTrajectoryId
    val style = checkNotNull(saved.first().appearance)
    val points = floatArrayOf(view.editorBounds.center.x - view.editorBounds.left - 60f,
        view.editorBounds.center.y - view.editorBounds.top,
        view.editorBounds.center.x - view.editorBounds.left + 60f,
        view.editorBounds.center.y - view.editorBounds.top)
    view.inverseMatrix.mapPoints(points)
    val source = VectorTrajectoryObject(name = "Source", closed = false, appearance = style.copy(color = 0xff19568b.toInt()),
        nodes = mutableListOf(VectorTrajectoryNode(points[0], points[1]), VectorTrajectoryNode(points[2], points[3])))
    val target = source.copy(id = java.util.UUID.randomUUID().toString(), name = "Target",
        appearance = style.copy(color = 0xffd65345.toInt()), nodes = source.nodes.mapTo(mutableListOf()) { it.copy().apply { move(0f, 120f) } })
    engine.vectorTrajectories.clear()
    engine.vectorTrajectories.addAll(listOf(source, target))
    engine.selectVectorTrajectory(source.id)
    checkNotNull(desktopUiTestCommand)("trajectoryBrush")
    delay(200)
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    suspend fun action(label: String) {
        clickTrajectoryControl(window, "Mais ações da trajetória")
        clickTrajectoryControl(window, label)
        delay(150)
    }
    action("Copiar aparência")
    check(engine.hasCopiedTrajectoryAppearance && EsenhoNativeBridge.nativePeekUndoToken() == token)
    engine.selectVectorTrajectory(target.id)
    checkNotNull(desktopUiTestCommand)("trajectoryBrush")
    delay(200)
    val nodes = target.nodes.map { it.copy() }
    action("Bloquear geometria")
    check(target.geometryLocked)
    action("Colar aparência")
    check(target.appearance == source.appearance && target.nodes == nodes && target.geometryLocked)
    captureEditor(window, File("desktop/build/ui-trajectory-daily-paste-$name.png"))
    checkNotNull(desktopUiTestCommand)("undo")
    fun current() = engine.vectorTrajectories.first { it.id == target.id }
    check(current().appearance!!.color == 0xffd65345.toInt() && current().geometryLocked)
    action("Reaplicar último pincel")
    check(current().appearance!!.color == 0xff19568b.toInt() && current().nodes == nodes)
    action("Bloquear trajetória")
    clickTrajectoryControl(window, "Mais ações da trajetória")
    check(!awaitTrajectoryControl(window, "Colar aparência").accessibleStateSet.contains(javax.accessibility.AccessibleState.ENABLED))
    check(!awaitTrajectoryControl(window, "Desbloquear geometria").accessibleStateSet.contains(javax.accessibility.AccessibleState.ENABLED))
    captureEditor(window, File("desktop/build/ui-trajectory-daily-lock-$name.png"))
    clickTrajectoryControl(window, "Desbloquear trajetória")
    action("Desbloquear geometria")
    check(current().geometryEditable)
    val simplify = ctrl.beginAdjustment()!!
    simplify.update(simplify.initial.copy(simplification = .8f))
    ctrl.finishAdjustment(true)
    val samples = TrajectorySamples((0..24).map { i -> TrajectorySample(points[0] + (points[2] - points[0]) * i / 24f,
        points[1] + if (i % 2 == 0) 0f else .3f, .6f, i * 10L) })
    val settings = TrajectoryStrokeSettings(stabilization = 0f, simplification = 0f, manualSpacing = true, spacing = 4f)
    val dense = VectorTrajectoryObject(closed = false, appearance = style, nodes = samples.fit(settings), stroke = TrajectoryStroke(samples, settings))
    engine.vectorTrajectories.add(dense)
    engine.selectVectorTrajectory(dense.id)
    checkNotNull(desktopUiTestCommand)("trajectoryBrush")
    delay(200)
    val count = dense.nodes.size
    action("Repetir simplificação")
    check(dense.nodes.size < count && dense.stroke!!.settings.simplification == .8f)
    checkNotNull(desktopUiTestCommand)("undo")
    check(engine.vectorTrajectories.last().nodes.size == count)
    engine.vectorTrajectories.clear()
    engine.vectorTrajectories.addAll(saved)
    engine.selectVectorTrajectory(selected)
    checkNotNull(desktopUiTestCommand)("trajectoryBrush")
    delay(200)
    println("Desktop daily actions UI ($name): copy/paste, last brush, geometry/full locks, repeated simplification and undo passed")
}

internal suspend fun exerciseTrajectoryPicking(window: java.awt.Window, name: String) {
    val view = checkNotNull(desktopUiTestCanvas)
    val engine = checkNotNull(view.engine)
    val ctrl = engine.vectorTrajectoryController
    val saved = engine.vectorTrajectories.toList()
    val selected = engine.selectedVectorTrajectoryId
    val matrix = app.esenho.desktop.graphics.Matrix(view.transformMatrix)
    val snapEnabled = engine.trajectorySnapConfig.snapEnabled
    // Picking and exact movement must be independent of saved editing preferences.
    engine.trajectorySnapConfig.snapEnabled = false
    engine.selectPreset(BrushPresetModel.fromJson(org.json.JSONObject().put("name", "Picking").put("id", "trajectory-picking")), false)
    engine.brushSize = 100f
    engine.brushOpacity = 1f
    engine.currentColor = 0xff19568b.toInt()
    val style = checkNotNull(TrajectoryAppearance.capture(engine))
    ctrl.showAuxiliaries = true
    ctrl.nodeAdditiveSelect = false
    ctrl.trajectoryAdditiveSelect = false
    checkNotNull(desktopUiTestCommand)("trajectoryBrush")
    delay(250)
    clickTrajectoryControl(window, "Trajetória: Editar Nós")
    check(ctrl.tool == VectorTrajectoryTool.NODES)
    val x = view.editorBounds.center.x.toInt()
    val y = view.editorBounds.center.y.toInt()
    // Test setup puts one document pixel on one screen pixel in both window sizes.
    view.transformMatrix.reset()
    view.transformMatrix.postTranslate(x - view.editorBounds.left - engine.width / 2f,
        y - view.editorBounds.top - engine.height / 2f)
    view.updateInverseMatrix()
    fun trajectory(offset: Int, color: Int): VectorTrajectoryObject {
        val p = floatArrayOf(x - 70f - view.editorBounds.left, y + offset - view.editorBounds.top,
            x + 70f - view.editorBounds.left, y + offset - view.editorBounds.top)
        view.inverseMatrix.mapPoints(p)
        return VectorTrajectoryObject(name = if (offset < 0) "Azul" else "Coral", closed = false,
            appearance = style.copy(color = color), nodes = mutableListOf(
                VectorTrajectoryNode(p[0], p[1], type = VectorTrajectoryNodeType.SMOOTH),
                VectorTrajectoryNode(p[2], p[3], type = VectorTrajectoryNodeType.SMOOTH)))
    }
    val first = trajectory(-70, 0xff19568b.toInt())
    val second = trajectory(70, 0xffd65345.toInt())
    engine.vectorTrajectories.clear()
    engine.vectorTrajectories.addAll(listOf(first, second))
    engine.selectVectorTrajectory(first.id)
    engine.notifyVectorTrajectoriesChanged()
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
    suspend fun checkNodes(suffix: String, selectedTrajectory: VectorTrajectoryObject?) {
        val output = File("desktop/build/ui-trajectory-picking-$suffix-$name.png")
        delay(150)
        captureEditor(window, output)
        val image = ImageIO.read(output)
        for (g in listOf(first, second)) {
            val point = screen(g.nodes.first().x, g.nodes.first().y)
            check(white(image, point) == (g === selectedTrajectory)) { "Nodes rendered outside the selected trajectory ($name/$suffix)" }
        }
    }
    checkNodes("first", first)
    val midX = (second.nodes.first().x + second.nodes.last().x) / 2f
    val edge = screen(midX, second.nodes.first().y)
    val before = engine.vectorTrajectories.map { it.toJson().toString() }
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    clickEditor(window, edge.first, edge.second)
    check(engine.selectedVectorTrajectoryId == second.id && ctrl.selectedNodeIndices.isEmpty())
    checkNodes("second", second)
    clickTrajectoryControl(window, "Mais ações da trajetória")
    clickTrajectoryControl(window, "Ocultar linhas e nós")
    check(!ctrl.showAuxiliaries)
    for (attempt in 0 until 30) {
        if (trajectoryControl(window, "Ocultar linhas e nós") == null &&
            trajectoryControl(window, "Mostrar linhas e nós") == null) break
        delay(60)
    }
    check(trajectoryControl(window, "Ocultar linhas e nós") == null &&
        trajectoryControl(window, "Mostrar linhas e nós") == null) { "Trajectory actions menu did not dismiss" }
    val firstCenter = screen((first.nodes.first().x + first.nodes.last().x) / 2f, first.nodes.first().y)
    clickEditor(window, firstCenter.first, firstCenter.second)
    check(engine.selectedVectorTrajectoryId == null && ctrl.selectedNodeIndices.isEmpty()) {
        "Hidden-auxiliary picking ($name): selected=${engine.selectedVectorTrajectoryId}, expected=null, " +
            "nodes=${ctrl.selectedNodeIndices}, tool=${ctrl.tool}, target=$firstCenter, bounds=${view.editorBounds}"
    }
    checkNodes("hidden", null)
    check(engine.vectorTrajectories.map { it.toJson().toString() } == before && EsenhoNativeBridge.nativePeekUndoToken() == token)
    clickTrajectoryControl(window, "Mais ações da trajetória")
    clickTrajectoryControl(window, "Mostrar linhas e nós")
    clickTrajectoryControl(window, "Trajetória: Mover/Escalar/Rotacionar")
    check(ctrl.tool == VectorTrajectoryTool.TRANSFORM)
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
    check(engine.selectedVectorTrajectoryId == second.id && second.nodes == original.map { it.copy().apply { move(20f, 12f) } })
    captureEditor(window, File("desktop/build/ui-trajectory-picking-moved-$name.png"))
    checkNotNull(desktopUiTestCommand)("undo")
    check(engine.vectorTrajectories.last().nodes == original)
    clickEditor(window, x, y + 210)
    check(engine.selectedVectorTrajectoryId == null)
    engine.vectorTrajectories.clear()
    engine.vectorTrajectories.addAll(saved)
    engine.selectVectorTrajectory(selected)
    ctrl.showAuxiliaries = true
    engine.trajectorySnapConfig.snapEnabled = snapEnabled
    view.transformMatrix.set(matrix)
    view.updateInverseMatrix()
    checkNotNull(desktopUiTestCommand)("trajectoryBrush")
    delay(200)
    println("Desktop picking UI ($name): wireframes, selected nodes, hidden auxiliaries, move, undo and blank selection passed")
}

internal suspend fun exerciseTrajectoryRefinement(window: java.awt.Window, name: String) {
    val view = checkNotNull(desktopUiTestCanvas)
    val engine = checkNotNull(view.engine)
    val ctrl = engine.vectorTrajectoryController
    val saved = engine.vectorTrajectories.toList()
    val selected = engine.selectedVectorTrajectoryId
    val target = children(window).filterIsInstance<SkiaLayer>().first().canvas
    val x = view.editorBounds.center.x.toInt()
    val y = view.editorBounds.center.y.toInt()
    val localX = x - view.editorBounds.left
    val localY = y - view.editorBounds.top
    val positions = floatArrayOf(localX - 80f, localY, localX, localY + 3f, localX + 80f, localY)
    view.inverseMatrix.mapPoints(positions)
    val trajectory = VectorTrajectoryObject(name = "Refino", closed = false, appearance = saved.first().appearance,
        nodes = (0..20).mapTo(mutableListOf()) { i ->
            val t = i / 20f
            VectorTrajectoryNode(positions[0] + (positions[4] - positions[0]) * t,
                positions[1] + if (i % 2 == 0) 0f else positions[3] - positions[1], .6f)
        })
    engine.vectorTrajectories.clear()
    engine.vectorTrajectories.add(trajectory)
    engine.selectVectorTrajectory(trajectory.id)
    ctrl.refineSettings = TrajectoryRefineSettings(radius = 60f, strength = 1f)
    if (name == "wide") clickTrajectoryControl(window, "Trajetória: Refinar")
    else checkNotNull(desktopUiTestCommand)("trajectoryRefine")
    delay(250)
    check(ctrl.tool == VectorTrajectoryTool.REFINE)
    clickTrajectoryControl(window, "Propriedades do refino local")
    awaitTrajectoryControl(window, "Refino local")
    captureEditor(window, File("desktop/build/ui-trajectory-refine-popup-$name.png"))
    // Choose each mode through the visible control, retaining the same pressure and radius.
    clickTrajectoryControl(window, "Simplificar")
    check(ctrl.refineSettings.mode == TrajectoryRefineMode.SIMPLIFY)
    clickTrajectoryControl(window, "Suavizar")
    check(ctrl.refineSettings.mode == TrajectoryRefineMode.SMOOTH)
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
    val before = trajectory.toJson().toString()
    ctrl.showAuxiliaries = false
    mouse(MouseEvent.MOUSE_MOVED, -10)
    check(ctrl.refineCursor != null) { "Desktop hover didn't show the radius" }
    captureEditor(window, File("desktop/build/ui-trajectory-refine-cursor-$name.png"))
    mouse(MouseEvent.MOUSE_PRESSED, -10)
    for (dx in -5..15 step 5) mouse(MouseEvent.MOUSE_DRAGGED, dx)
    check(ctrl.displayTrajectory(trajectory).nodes != trajectory.nodes) { "Mouse gesture didn't refine the selected trajectory" }
    check(trajectory.toJson().toString() == before) { "Mouse gesture committed before release" }
    captureEditor(window, File("desktop/build/ui-trajectory-refine-preview-$name.png"))
    mouse(MouseEvent.MOUSE_RELEASED, 20)
    check(trajectory.toJson().toString() != before && ctrl.refineCursor == null)
    captureEditor(window, File("desktop/build/ui-trajectory-refine-result-$name.png"))
    check(engine.undo() && engine.vectorTrajectories.single().toJson().toString() == before)
    check(engine.redo() && engine.vectorTrajectories.single().toJson().toString() != before)
    ctrl.showAuxiliaries = true
    clickTrajectoryControl(window, "Propriedades do refino local")
    clickTrajectoryControl(window, "Simplificar")
    clickEditor(window, x, y - 120)
    delay(150)
    val refined = engine.vectorTrajectories.single()
    val nodeCount = refined.nodes.size
    val smoothJson = refined.toJson().toString()
    mouse(MouseEvent.MOUSE_PRESSED, -10)
    for (dx in -5..15 step 5) mouse(MouseEvent.MOUSE_DRAGGED, dx)
    check(ctrl.displayTrajectory(refined).nodes.size < nodeCount && refined.nodes.size == nodeCount)
    captureEditor(window, File("desktop/build/ui-trajectory-refine-simplify-$name.png"))
    mouse(MouseEvent.MOUSE_RELEASED, 20)
    for (attempt in 0 until 40) {
        if (refined.nodes.size < nodeCount) break
        delay(50)
    }
    check(refined.nodes.size < nodeCount) { "Simplification was not committed after the release event" }
    check(engine.undo() && engine.vectorTrajectories.single().toJson().toString() == smoothJson)
    engine.vectorTrajectories.clear()
    engine.vectorTrajectories.addAll(saved)
    engine.selectVectorTrajectory(selected)
    checkNotNull(desktopUiTestCommand)("trajectoryBrush")
    delay(200)
    println("Desktop refinement UI ($name): smooth, simplify, radius cursor, preview, release and undo/redo passed")
}

internal suspend fun exerciseTrajectoryTopology(window: java.awt.Window, name: String) {
    val view = checkNotNull(desktopUiTestCanvas)
    val engine = checkNotNull(view.engine)
    val ctrl = engine.vectorTrajectoryController
    val saved = engine.vectorTrajectories.toList()
    val selected = engine.selectedVectorTrajectoryId
    val target = children(window).filterIsInstance<SkiaLayer>().first().canvas
    val x = view.editorBounds.center.x.toInt()
    val y = view.editorBounds.center.y.toInt()
    val positions = floatArrayOf(x - view.editorBounds.left - 130f, y - view.editorBounds.top,
        x - view.editorBounds.left + 130f, y - view.editorBounds.top)
    view.inverseMatrix.mapPoints(positions)
    val trajectory = VectorTrajectoryObject(name = "Corte", closed = false, appearance = saved.first().appearance,
        nodes = mutableListOf(VectorTrajectoryNode(positions[0], positions[1], .6f), VectorTrajectoryNode(positions[2], positions[3], .6f)))
    engine.vectorTrajectories.clear(); engine.vectorTrajectories.add(trajectory); engine.selectVectorTrajectory(trajectory.id)
    ctrl.refineSettings = TrajectoryRefineSettings(radius = 12f)
    ctrl.showAuxiliaries = false
    checkNotNull(desktopUiTestCommand)("trajectoryRefine")
    delay(200)
    clickTrajectoryControl(window, "Propriedades do refino local")
    clickTrajectoryControl(window, "Cortar")
    check(ctrl.refineSettings.mode == TrajectoryRefineMode.CUT)
    captureEditor(window, File("desktop/build/ui-trajectory-cut-popup-$name.png"))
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
    val before = trajectory.toJson().toString()
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    gesture()
    check(ctrl.displayTrajectories(trajectory).size == 2 && trajectory.toJson().toString() == before)
    captureEditor(window, File("desktop/build/ui-trajectory-cut-preview-$name.png"))
    clickTrajectoryControl(window, "Cancelar corte")
    check(!ctrl.hasPendingTopology && engine.vectorTrajectories.single().toJson().toString() == before)
    gesture()
    clickTrajectoryControl(window, "Confirmar corte")
    check(engine.vectorTrajectories.size == 2)
    captureEditor(window, File("desktop/build/ui-trajectory-cut-result-$name.png"))
    check(engine.undo() && engine.vectorTrajectories.single().toJson().toString() == before)
    check(EsenhoNativeBridge.nativePeekUndoToken() == token)
    check(engine.redo() && engine.vectorTrajectories.size == 2)
    val first = engine.vectorTrajectories[0].apply { this.name = "Azul" }
    val second = engine.vectorTrajectories[1].apply { this.name = "Vermelho"; appearance = appearance!!.copy(color = 0xffb32330.toInt()) }
    engine.selectVectorTrajectory(first.id); engine.selectVectorTrajectory(second.id, additive = true)
    checkNotNull(desktopUiTestCommand)("trajectoryRefine")
    delay(150)
    clickTrajectoryControl(window, "Propriedades do refino local")
    clickTrajectoryControl(window, "Unir pontas")
    check(ctrl.refineSettings.mode == TrajectoryRefineMode.JOIN)
    clickEditor(window, x, y - 170)
    delay(150)
    val pairBefore = engine.vectorTrajectories.map { it.toJson().toString() }
    gesture()
    clickTrajectoryControl(window, "Escolher aparência da união")
    awaitTrajectoryControl(window, "Aparência da união")
    clickTrajectoryControl(window, "2: Vermelho")
    check(ctrl.topologyAppearanceIndex == 1 && ctrl.displayTrajectories(first).single().appearance!!.color == second.appearance!!.color)
    captureEditor(window, File("desktop/build/ui-trajectory-join-appearance-$name.png"))
    clickEditor(window, x, y - 170)
    delay(150)
    clickTrajectoryControl(window, "Cancelar união")
    check(engine.vectorTrajectories.map { it.toJson().toString() } == pairBefore)
    gesture()
    clickTrajectoryControl(window, "Escolher aparência da união")
    clickTrajectoryControl(window, "2: Vermelho")
    clickEditor(window, x, y - 170)
    delay(150)
    captureEditor(window, File("desktop/build/ui-trajectory-join-preview-$name.png"))
    clickTrajectoryControl(window, "Confirmar união")
    check(engine.vectorTrajectories.size == 1 && engine.vectorTrajectories.single().appearance!!.color == second.appearance!!.color)
    val joined = engine.vectorTrajectories.single().toJson().toString()
    captureEditor(window, File("desktop/build/ui-trajectory-join-result-$name.png"))
    check(engine.undo() && engine.vectorTrajectories.map { it.toJson().toString() } == pairBefore && engine.selectedVectorTrajectories().size == 2)
    check(engine.redo() && engine.vectorTrajectories.single().toJson().toString() == joined)
    engine.vectorTrajectories.clear(); engine.vectorTrajectories.addAll(saved); engine.selectVectorTrajectory(selected)
    ctrl.showAuxiliaries = true
    checkNotNull(desktopUiTestCommand)("trajectoryBrush")
    delay(200)
    println("Desktop cut/join UI ($name): controls, local cut, two endpoints, appearance choice, cancel/confirm and undo/redo passed")
}

internal suspend fun exerciseTrajectoryRedraw(window: java.awt.Window, name: String) {
    val view = checkNotNull(desktopUiTestCanvas)
    val engine = checkNotNull(view.engine)
    val ctrl = engine.vectorTrajectoryController
    val saved = engine.vectorTrajectories.toList()
    val selected = engine.selectedVectorTrajectoryId
    val target = children(window).filterIsInstance<SkiaLayer>().first().canvas
    val x = view.editorBounds.center.x.toInt()
    val y = view.editorBounds.center.y.toInt()
    val positions = floatArrayOf(x - view.editorBounds.left - 130f, y - view.editorBounds.top,
        x - view.editorBounds.left + 130f, y - view.editorBounds.top)
    view.inverseMatrix.mapPoints(positions)
    val trajectory = VectorTrajectoryObject(name = "Redesenhar", closed = false, appearance = saved.first().appearance,
        nodes = mutableListOf(VectorTrajectoryNode(positions[0], positions[1], .6f), VectorTrajectoryNode(positions[2], positions[3], .6f)))
    engine.vectorTrajectories.clear(); engine.vectorTrajectories.add(trajectory); engine.selectVectorTrajectory(trajectory.id)
    ctrl.refineSettings = TrajectoryRefineSettings(radius = 12f)
    ctrl.drawSettings = TrajectoryStrokeSettings()
    ctrl.showAuxiliaries = false
    checkNotNull(desktopUiTestCommand)("trajectoryRefine")
    delay(200)
    clickTrajectoryControl(window, "Propriedades do refino local")
    clickTrajectoryControl(window, "Redesenhar")
    check(ctrl.refineSettings.mode == TrajectoryRefineMode.REDRAW)
    awaitTrajectoryControl(window, "Encaixe")
    captureEditor(window, File("desktop/build/ui-trajectory-redraw-popup-$name.png"))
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
        awaitTrajectoryControl(window, "Confirmar trecho")
        awaitTrajectoryControl(window, "Cancelar trecho")
    }
    val before = trajectory.toJson().toString()
    val token = EsenhoNativeBridge.nativePeekUndoToken()
    gesture()
    check(trajectory.toJson().toString() == before && EsenhoNativeBridge.nativePeekUndoToken() == token)
    check(ctrl.redrawOriginal() != null && ctrl.displayTrajectory(trajectory).nodes.any { it.y < positions[1] })
    captureEditor(window, File("desktop/build/ui-trajectory-redraw-preview-$name.png"))
    clickTrajectoryControl(window, "Cancelar trecho")
    check(!ctrl.hasPendingRedraw && trajectory.toJson().toString() == before)
    gesture()
    val preview = ctrl.displayTrajectory(trajectory).toJson().toString()
    clickTrajectoryControl(window, "Confirmar trecho")
    check(!ctrl.hasPendingRedraw && trajectory.toJson().toString() == preview)
    captureEditor(window, File("desktop/build/ui-trajectory-redraw-result-$name.png"))
    check(engine.undo() && engine.vectorTrajectories.single().toJson().toString() == before)
    check(EsenhoNativeBridge.nativePeekUndoToken() == token)
    check(engine.redo() && engine.vectorTrajectories.single().toJson().toString() == preview)
    engine.vectorTrajectories.clear(); engine.vectorTrajectories.addAll(saved); engine.selectVectorTrajectory(selected)
    ctrl.showAuxiliaries = true
    checkNotNull(desktopUiTestCommand)("trajectoryBrush")
    delay(200)
    println("Desktop redraw UI ($name): mode control, stroke, highlighted interval, explicit confirmation, cancellation and undo/redo passed")
}

internal suspend fun exerciseTrajectoryPush(window: java.awt.Window, name: String) {
    val view = checkNotNull(desktopUiTestCanvas)
    val engine = checkNotNull(view.engine)
    val ctrl = engine.vectorTrajectoryController
    val saved = engine.vectorTrajectories.toList()
    val selected = engine.selectedVectorTrajectoryId
    val target = children(window).filterIsInstance<SkiaLayer>().first().canvas
    val x = view.editorBounds.center.x.toInt()
    val y = view.editorBounds.center.y.toInt()
    val localX = x - view.editorBounds.left
    val localY = y - view.editorBounds.top
    val positions = floatArrayOf(localX - 130f, localY, localX + 130f, localY)
    view.inverseMatrix.mapPoints(positions)
    val trajectory = VectorTrajectoryObject(name = "Empurrar", closed = false, appearance = saved.first().appearance,
        nodes = (0..20).mapTo(mutableListOf()) { i ->
            VectorTrajectoryNode(positions[0] + (positions[2] - positions[0]) * i / 20f, positions[1], .6f)
        })
    engine.vectorTrajectories.clear()
    engine.vectorTrajectories.add(trajectory)
    engine.selectVectorTrajectory(trajectory.id)
    ctrl.refineSettings = TrajectoryRefineSettings(radius = 60f, strength = 1f)
    checkNotNull(desktopUiTestCommand)("trajectoryRefine")
    delay(200)
    clickTrajectoryControl(window, "Propriedades do refino local")
    clickTrajectoryControl(window, "Empurrar")
    check(ctrl.refineSettings.mode == TrajectoryRefineMode.PUSH)
    check(trajectoryControl(window, "Proteger cantos") == null)
    clickTrajectoryControl(window, "Avançados")
    awaitTrajectoryControl(window, "Proteger cantos")
    captureEditor(window, File("desktop/build/ui-trajectory-push-popup-$name.png"))
    clickEditor(window, x, y - 160)
    delay(150)
    suspend fun mouse(id: Int, dy: Int) {
        val drag = id == MouseEvent.MOUSE_DRAGGED
        val mask = if (id == MouseEvent.MOUSE_RELEASED) 0 else MouseEvent.BUTTON1_DOWN_MASK
        target.dispatchEvent(MouseEvent(target, id, System.currentTimeMillis(), mask, x, y + dy,
            if (drag) 0 else 1, false, if (drag) 0 else 1))
        delay(80)
    }
    val before = trajectory.toJson().toString()
    val nodes = trajectory.nodes.map { it.copy() }
    ctrl.showAuxiliaries = false
    mouse(MouseEvent.MOUSE_PRESSED, 0)
    check(ctrl.displayTrajectory(trajectory) === trajectory)
    for (dy in -4 downTo -24 step 4) mouse(MouseEvent.MOUSE_DRAGGED, dy)
    val preview = ctrl.displayTrajectory(trajectory)
    check(preview.nodes[10].y < trajectory.nodes[10].y && preview.nodes.first() == nodes.first() &&
        preview.nodes.last() == nodes.last()) { "Desktop mouse did not push the local curve" }
    check(trajectory.toJson().toString() == before)
    captureEditor(window, File("desktop/build/ui-trajectory-push-preview-$name.png"))
    mouse(MouseEvent.MOUSE_RELEASED, -24)
    check(trajectory.nodes == preview.nodes && ctrl.refineCursor == null)
    val after = trajectory.toJson().toString()
    ctrl.showAuxiliaries = true
    view.invalidate()
    delay(150)
    captureEditor(window, File("desktop/build/ui-trajectory-push-result-$name.png"))
    check(engine.undo() && engine.vectorTrajectories.single().toJson().toString() == before)
    check(engine.redo() && engine.vectorTrajectories.single().toJson().toString() == after)
    val restored = engine.vectorTrajectories.single()
    mouse(MouseEvent.MOUSE_PRESSED, -24)
    mouse(MouseEvent.MOUSE_DRAGGED, -36)
    check(ctrl.displayTrajectory(restored).nodes != restored.nodes)
    checkNotNull(desktopUiTestCommand)("trajectoryBrush")
    mouse(MouseEvent.MOUSE_RELEASED, -36)
    check(restored.toJson().toString() == after) { "Tool switch committed the push preview" }
    engine.vectorTrajectories.clear()
    engine.vectorTrajectories.addAll(saved)
    engine.selectVectorTrajectory(selected)
    checkNotNull(desktopUiTestCommand)("trajectoryBrush")
    delay(200)
    println("Desktop push UI ($name): mode control, local drag, preview, release, cancellation and undo/redo passed")
}

internal suspend fun exerciseTrajectoryWidth(window: java.awt.Window, name: String) {
    val view = checkNotNull(desktopUiTestCanvas)
    val engine = checkNotNull(view.engine)
    val ctrl = engine.vectorTrajectoryController
    val saved = engine.vectorTrajectories.toList()
    val selected = engine.selectedVectorTrajectoryId
    val target = children(window).filterIsInstance<SkiaLayer>().first().canvas
    val x = view.editorBounds.center.x.toInt()
    val y = view.editorBounds.center.y.toInt()
    val localX = x - view.editorBounds.left
    val localY = y - view.editorBounds.top
    val positions = floatArrayOf(localX - 130f, localY, localX + 130f, localY)
    view.inverseMatrix.mapPoints(positions)
    val trajectory = VectorTrajectoryObject(name = "Espessura", closed = false,
        appearance = saved.first().appearance, nodes = mutableListOf(
            VectorTrajectoryNode(positions[0], positions[1], .6f), VectorTrajectoryNode(positions[2], positions[3], .6f)))
    engine.vectorTrajectories.clear()
    engine.vectorTrajectories.add(trajectory)
    engine.selectVectorTrajectory(trajectory.id)
    ctrl.refineSettings = TrajectoryRefineSettings(radius = 44f, strength = 1f)
    ctrl.showAuxiliaries = false
    checkNotNull(desktopUiTestCommand)("trajectoryRefine")
    delay(200)
    clickTrajectoryControl(window, "Propriedades do refino local")
    clickTrajectoryControl(window, "Engrossar")
    check(ctrl.refineSettings.mode == TrajectoryRefineMode.THICKEN)
    captureEditor(window, File("desktop/build/ui-trajectory-width-popup-$name.png"))
    clickEditor(window, x, y - 140)
    delay(150)
    val nodes = trajectory.nodes.map { it.copy() }
    val source = trajectory.stroke
    val before = trajectory.toJson().toString()
    suspend fun mouse(id: Int) {
        val mask = if (id == MouseEvent.MOUSE_RELEASED) 0 else MouseEvent.BUTTON1_DOWN_MASK
        target.dispatchEvent(MouseEvent(target, id, System.currentTimeMillis(), mask, x, y, 1, false, 1))
        delay(120)
    }
    mouse(MouseEvent.MOUSE_PRESSED)
    check(ctrl.displayTrajectory(trajectory).widthProfile!!.at(.5f) > 1.9f && trajectory.widthProfile == null)
    captureEditor(window, File("desktop/build/ui-trajectory-width-preview-$name.png"))
    mouse(MouseEvent.MOUSE_RELEASED)
    check(trajectory.nodes == nodes && trajectory.stroke === source && trajectory.widthProfile!!.at(.5f) > 1.9f)
    val after = trajectory.toJson().toString()
    check(engine.undo() && engine.vectorTrajectories.single().toJson().toString() == before)
    check(engine.redo() && engine.vectorTrajectories.single().toJson().toString() == after)
    clickTrajectoryControl(window, "Propriedades do refino local")
    clickTrajectoryControl(window, "Afinar")
    check(ctrl.refineSettings.mode == TrajectoryRefineMode.THIN)
    clickEditor(window, x, y - 140)
    delay(150)
    mouse(MouseEvent.MOUSE_PRESSED)
    mouse(MouseEvent.MOUSE_RELEASED)
    mouse(MouseEvent.MOUSE_PRESSED)
    captureEditor(window, File("desktop/build/ui-trajectory-width-thin-$name.png"))
    mouse(MouseEvent.MOUSE_RELEASED)
    val thin = engine.vectorTrajectories.single()
    check(thin.widthProfile!!.at(.5f) < .6f && thin.nodes == nodes)
    check(engine.undo())
    engine.vectorTrajectories.clear()
    engine.vectorTrajectories.addAll(saved)
    engine.selectVectorTrajectory(selected)
    ctrl.showAuxiliaries = true
    checkNotNull(desktopUiTestCommand)("trajectoryBrush")
    delay(200)
    println("Desktop width UI ($name): thickening, thinning, sparse trajectory, preview and undo/redo passed")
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
