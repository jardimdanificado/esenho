package app.esenho.desktop

import app.esenho.nativeengine.ToolMode
import app.esenho.nativeengine.VectorGuideTool
import app.esenho.nativeengine.VectorGuideObject
import app.esenho.nativeengine.VectorGuideNode
import app.esenho.nativeengine.GuideAppearance
import app.esenho.nativeengine.GuideRefineMode
import app.esenho.nativeengine.GuideRefineSettings
import app.esenho.nativeengine.VectorGuideApplyMode
import app.esenho.nativeengine.BrushFillPattern
import app.esenho.nativeengine.ColorPaletteModel
import java.awt.Component
import java.awt.Container
import java.awt.Rectangle
import java.awt.Window
import java.awt.event.KeyEvent
import java.awt.event.MouseEvent
import java.awt.event.MouseWheelEvent
import java.awt.event.InputEvent
import java.io.File
import javax.accessibility.Accessible
import javax.accessibility.AccessibleContext
import kotlinx.coroutines.delay
import org.jetbrains.skiko.SkiaLayer

private data class BarControl(val owner: Window, val context: AccessibleContext)

private fun barWindows(window: Window): List<Window> = listOf(window) + Window.getWindows().filter {
    it !== window && it.isShowing && generateSequence(it.owner) { owner -> owner.owner }.any { owner -> owner === window }
}

private fun barChildren(component: Component): Sequence<Component> = sequence {
    yield(component)
    if (component is Container) component.components.forEach { yieldAll(barChildren(it)) }
}

private fun barControl(window: Window, matches: (String) -> Boolean): BarControl? {
    fun find(accessible: Accessible): AccessibleContext? {
        val context = accessible.accessibleContext ?: return null
        if (listOfNotNull(context.accessibleName, context.accessibleDescription).any(matches)) return context
        for (index in 0 until context.accessibleChildrenCount) {
            context.getAccessibleChild(index)?.let(::find)?.let { return it }
        }
        return null
    }
    return barWindows(window).asReversed().firstNotNullOfOrNull { owner -> find(owner)?.let { BarControl(owner, it) } }
}

/** Used by older guide tests now that related tools share a family selector. */
internal fun compactBarFamilyName(window: Window, prefix: String): String? =
    barControl(window) { it.startsWith(prefix) }?.context?.let { it.accessibleDescription ?: it.accessibleName }

/** Visible control bounds relative to the main framebuffer. */
internal fun compactBarLabelBounds(window: Window, label: String): Rectangle? {
    val control = barControl(window) { it == label } ?: return null
    val component = control.context.accessibleComponent ?: return null
    val layer = barChildren(window).filterIsInstance<SkiaLayer>().first { it.isShowing }
    val origin = layer.canvas.locationOnScreen
    val point = component.locationOnScreen
    val bounds = Rectangle(point.x - origin.x, point.y - origin.y, component.size.width, component.size.height)
    return bounds.takeIf { it.width > 0 && it.height > 0 && Rectangle(0, 0, layer.canvas.width, layer.canvas.height).contains(it) }
}

private suspend fun awaitBarControl(window: Window, label: String, prefix: Boolean = false): BarControl {
    repeat(30) {
        barControl(window) { if (prefix) it.startsWith(label) else it == label }?.let { return it }
        delay(60)
    }
    error("Compact bar did not expose '$label'")
}

private fun checkBarBounds(control: BarControl, label: String) {
    val component = checkNotNull(control.context.accessibleComponent) { "No bounds for $label" }
    val layer = barChildren(control.owner).filterIsInstance<SkiaLayer>().first { it.isShowing }
    val viewport = Rectangle(layer.locationOnScreen, layer.size)
    val bounds = Rectangle(component.locationOnScreen, component.size)
    check(bounds.width > 0 && bounds.height > 0 && viewport.contains(bounds)) {
        "Compact bar clipped '$label': control=$bounds viewport=$viewport"
    }
}

private suspend fun assertBarVisible(window: Window, label: String, prefix: Boolean = false): BarControl =
    awaitBarControl(window, label, prefix).also { checkBarBounds(it, label) }

private suspend fun assertUniformBar(window: Window, label: String, controls: List<String>) {
    assertBarVisible(window, label)
    val bar = checkNotNull(compactBarLabelBounds(window, label))
    check(bar.height == 30) { "$label must be 30dp tall: $bar" }
    controls.forEach { control ->
        assertBarVisible(window, control)
        val bounds = checkNotNull(compactBarLabelBounds(window, control))
        check(bar.contains(bounds) && kotlin.math.abs(bounds.centerY - bar.centerY) <= 1.0) {
            "$control must fit and stay centered in $label: control=$bounds bar=$bar"
        }
    }
}

internal suspend fun clickBarControl(window: Window, label: String, prefix: Boolean = false) {
    assertBarVisible(window, label, prefix)
    // Menu/submenu placement can change after accessibility first exposes it.
    delay(160)
    val control = assertBarVisible(window, label, prefix)
    val component = checkNotNull(control.context.accessibleComponent)
    val target = barChildren(control.owner).filterIsInstance<SkiaLayer>().first { it.isShowing }.canvas
    val point = component.locationOnScreen
    val origin = target.locationOnScreen
    clickEditor(control.owner, point.x - origin.x + component.size.width / 2,
        point.y - origin.y + component.size.height / 2)
}

private fun barEditableField(window: Window): AccessibleContext? {
    fun find(accessible: Accessible): AccessibleContext? {
        val context = accessible.accessibleContext ?: return null
        if (context.accessibleEditableText != null) return context
        for (index in 0 until context.accessibleChildrenCount) {
            context.getAccessibleChild(index)?.let(::find)?.let { return it }
        }
        return null
    }
    return barWindows(window).asReversed().firstNotNullOfOrNull(::find)
}

/** The former shelf shortcut now lives on the parameter bar and opens the full picker. */
internal suspend fun clickCompactShelfBrush(window: Window, name: String) {
    if (barControl(window) { it == "Pincel & Parâmetros" } == null) {
        clickBarControl(window, "Pincéis e presets")
    }
    clickBarControl(window, "Pincéis")
    clickBarControl(window, "Favoritos")
    val engine = checkNotNull(desktopUiTestCanvas?.engine)
    val preset = engine.presetCatalog.first { it.name == name }
    val search = checkNotNull(barEditableField(window)) { "Brush picker did not expose its search field" }
    // Searching by ID also keeps the editable query from matching the visible card label.
    checkNotNull(search.accessibleEditableText).setTextContents(preset.id)
    delay(250)
    clickBarControl(window, name)
    check(engine.selectedPreset?.id == preset.id) {
        "Brush picker selected preset=${engine.selectedPreset?.id}, brush=${engine.activeBrushId}; expected=${preset.id} ($name)"
    }
    clickEditor(window, 2, 45)
}

/** Shift + wheel reveals the swatch tail without changing color before a click. */
private suspend fun exerciseScrollableSwatches(window: Window, name: String) {
    val engine = checkNotNull(desktopUiTestCanvas?.engine)
    val colors = MutableList(80) { index -> 0xFF000000.toInt() or ((index + 1) * 0x020317 and 0xFFFFFF) }
    engine.palettes.removeAll { it.id == "compact-long" }
    engine.palettes.add(ColorPaletteModel("compact-long", "Paleta longa", colors))
    engine.activePaletteId = "compact-long"
    engine.currentColor = colors.first()
    checkNotNull(desktopUiTestCommand)("shelfShow")
    delay(350)
    check(barControl(window) { it == "Todas as cores" || it == "Todos os pincéis da barra" } == null) {
        "Removed shelf dropdown remained exposed"
    }
    val strip = assertBarVisible(window, "Amostras de cor")
    val component = checkNotNull(strip.context.accessibleComponent)
    val target = barChildren(window).filterIsInstance<SkiaLayer>().first { it.isShowing }.canvas
    val origin = target.locationOnScreen
    val bounds = Rectangle(component.locationOnScreen, component.size).apply { translate(-origin.x, -origin.y) }
    val tail = "Usar cor #%06X".format(colors.last() and 0xFFFFFF)
    fun tailFullyVisible() = compactBarLabelBounds(window, tail)?.let(bounds::contains) == true
    check(!tailFullyVisible()) { "Long palette unexpectedly fit without scrolling" }
    val before = engine.currentColor
    val scrollX = bounds.x + bounds.width / 2
    val scrollY = bounds.y + bounds.height / 2
    target.dispatchEvent(MouseEvent(target, MouseEvent.MOUSE_MOVED, System.currentTimeMillis(),
        0, scrollX, scrollY, 0, false, MouseEvent.NOBUTTON))
    // Desktop horizontalScroll follows trackpad/Shift+wheel input; mouse dragging
    // stays available for selecting controls rather than emulating a touch gesture.
    for (attempt in 0 until 40) {
        if (tailFullyVisible()) break
        target.dispatchEvent(MouseWheelEvent(target, MouseEvent.MOUSE_WHEEL,
            System.currentTimeMillis(), InputEvent.SHIFT_DOWN_MASK, scrollX, scrollY, 0, false,
            MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, 6))
        delay(160)
    }
    check(engine.currentColor == before) { "Swatch scrolling changed color before a selection" }
    check(tailFullyVisible()) { "Last swatch did not fully enter its strip: strip=$bounds, swatch=${compactBarLabelBounds(window, tail)}" }
    clickBarControl(window, tail)
    check(engine.currentColor == colors.last()) { "Scrolled swatch did not select its color" }
    assertBarVisible(window, "Cor atual #", prefix = true)
    assertBarVisible(window, "Mostrar cores recentes")
    assertUniformBar(window, "Barra de amostras de cor", listOf("Mostrar cores recentes", "Amostras de cor"))
    captureEditor(window, File("desktop/build/ui-compact-colors-$name.png"))
}

private suspend fun exercisePinnedNumericValue(window: Window, name: String) {
    val engine = checkNotNull(desktopUiTestCanvas?.engine)
    val before = engine.brushSize
    val requested = if (before == 37f) 41f else 37f
    clickBarControl(window, "Tamanho (Diâmetro); arraste para ajustar", prefix = true)
    clickBarControl(window, "Valor de Tamanho (Diâmetro)")
    val field = awaitBarControl(window, "Valor de Tamanho (Diâmetro)")
    checkNotNull(field.context.accessibleEditableText) { "Pinned numeric field is not editable" }
        .setTextContents(requested.toInt().toString())
    delay(150)
    check(engine.brushSize == before) { "Numeric draft changed the brush before confirmation" }
    val target = barChildren(field.owner).filterIsInstance<SkiaLayer>().first { it.isShowing }.canvas
    target.dispatchEvent(KeyEvent(target, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0, KeyEvent.VK_ENTER, '\n'))
    target.dispatchEvent(KeyEvent(target, KeyEvent.KEY_RELEASED, System.currentTimeMillis(), 0, KeyEvent.VK_ENTER, '\n'))
    delay(250)
    check(engine.brushSize == requested) { "Pinned numeric edit did not commit on Enter: ${engine.brushSize} != $requested" }
    captureEditor(window, File("desktop/build/ui-compact-numeric-$name.png"))
    clickEditor(window, 2, 45)
}

/** The most crowded guide states must keep one 30dp row even at 360dp. */
private suspend fun exerciseGuideContextBar(window: Window, name: String) {
    val engine = checkNotNull(desktopUiTestCanvas?.engine)
    val ctrl = engine.vectorGuideController
    val command = checkNotNull(desktopUiTestCommand)
    val savedGuides = engine.vectorGuides.toList()
    val savedSelection = engine.selectedVectorGuides().map { it.id }
    val savedRefineSettings = ctrl.refineSettings
    val appearance = GuideAppearance.capture(engine)
    fun segment(label: String, x0: Float, x1: Float) = VectorGuideObject(
        name = label,
        closed = false,
        appearance = appearance,
        nodes = mutableListOf(VectorGuideNode(x0, 100f, .6f), VectorGuideNode(x1, 100f, .6f)),
    )
    val first = segment("Primeiro traço aberto com nome comprido", 30f, 110f)
    val second = segment("Segundo traço aberto com nome comprido", 180f, 280f)
    ctrl.onCancel()
    engine.vectorGuides.clear()
    engine.vectorGuides.add(first)
    engine.selectVectorGuide(first.id)
    command("guideBrush")
    clickBarControl(window, "Guia:", true)
    clickBarControl(window, "Editar nós")
    check(ctrl.tool == VectorGuideTool.NODES)
    assertUniformBar(window, "Barra de propriedades da guia", listOf(
        "Configurar Grid, Réguas e Snap", "Continuar desenhando path a partir do último nó",
        "Somar nós", "Opções dos nós", "Parâmetros da guia", "Aplicar na camada ativa", "Mais ações da guia",
    ))
    clickBarControl(window, "Opções dos nós")
    clickBarControl(window, "Selecionar todos os nós")
    check(ctrl.selectedNodeIndices.size == first.nodes.size)
    assertUniformBar(window, "Barra de propriedades da guia", listOf("Opções dos nós", "Mais ações da guia"))
    captureEditor(window, File("desktop/build/ui-compact-guide-nodes-$name.png"))

    engine.vectorGuides.add(second)
    engine.selectVectorGuide(first.id)
    engine.selectVectorGuide(second.id, additive = true)
    ctrl.refineSettings = GuideRefineSettings(mode = GuideRefineMode.JOIN, radius = 12f)
    command("guideRefine")
    ctrl.onDown(110f, 100f, 1f, 1f)
    for (step in 1..12) ctrl.onMove(110f + 70f * step / 12f, 100f, 1f)
    ctrl.onUp(180f, 100f, 1f)
    check(ctrl.hasPendingTopology) { "Guide join fixture did not produce a pending preview" }
    // Refresh the actual UI while preserving the pending session and tool.
    command("guideRefine")
    assertUniformBar(window, "Barra de propriedades da guia", listOf(
        "Configurar Grid, Réguas e Snap", "Confirmar união", "Cancelar união",
        "Escolher aparência da união", "Parâmetros da guia", "Aplicar na camada ativa", "Mais ações da guia",
    ))
    captureEditor(window, File("desktop/build/ui-compact-guide-join-$name.png"))
    clickBarControl(window, "Cancelar união")
    check(!ctrl.hasPendingTopology && engine.vectorGuides.map { it.id } == listOf(first.id, second.id)) {
        "Canceling the compact join preview changed the source paths"
    }
    ctrl.onCancel()
    engine.vectorGuides.clear()
    engine.vectorGuides.addAll(savedGuides)
    engine.selectVectorGuide(savedSelection.firstOrNull())
    savedSelection.drop(1).forEach { engine.selectVectorGuide(it, additive = true) }
    ctrl.refineSettings = savedRefineSettings
    command("guideBrush")
}

/** Exercises shared managers, contextual controls, numeric editing and scrollable swatches. */
internal suspend fun exerciseCompactBars(window: Window, name: String) {
    val view = checkNotNull(desktopUiTestCanvas)
    val engine = checkNotNull(view.engine)
    val command = checkNotNull(desktopUiTestCommand)
    engine.createDocument(320, 240)
    engine.selectPreset(engine.presetCatalog.first())
    command("shelfShow")
    command("shelfFill")
    command("pinnedParams")
    delay(600)

    val familyBounds = listOf("Raster:", "Guia:", "Seleção:", "Formas:").map { family ->
        assertBarVisible(window, family, true)
        checkNotNull(compactBarLabelBounds(window, checkNotNull(compactBarFamilyName(window, family))))
    }
    check(familyBounds.zipWithNext().all { (left, right) -> left.x < right.x }) {
        "Tool families are out of order: $familyBounds"
    }
    assertUniformBar(window, "Barra de ferramentas", listOf("Raster:", "Guia:", "Seleção:", "Formas:")
        .map { checkNotNull(compactBarFamilyName(window, it)) })
    assertBarVisible(window, "Pincéis e presets")
    val presetBounds = checkNotNull(compactBarLabelBounds(window, "Pincéis e presets"))
    val sizeLabel = checkNotNull(compactBarFamilyName(window, "Tamanho (Diâmetro); arraste para ajustar"))
    check(presetBounds.x < checkNotNull(compactBarLabelBounds(window, sizeLabel)).x) {
        "Brush/preset button must precede pinned parameters"
    }
    assertUniformBar(window, "Barra de parâmetros", listOf("Pincéis e presets", sizeLabel))
    clickBarControl(window, "Raster:", true)
    clickBarControl(window, "Borracha")
    check(engine.currentTool == ToolMode.ERASER)
    clickBarControl(window, "Raster:", true)
    clickBarControl(window, "Pincel")
    check(engine.currentTool == ToolMode.BRUSH)
    clickBarControl(window, "Formas:", true)
    clickBarControl(window, "Elipse")
    check(engine.currentTool == ToolMode.ELLIPSE)
    clickBarControl(window, "Seleção:", true)
    clickBarControl(window, "Varinha Mágica")
    check(engine.currentTool == ToolMode.SELECT_WAND)
    command("selectionBar")
    delay(300)
    assertBarVisible(window, "Opções da varinha mágica")
    assertUniformBar(window, "Barra de seleção", listOf("Modo e ações de seleção", "Opções da varinha mágica", "Deselecionar"))
    clickBarControl(window, "Seleção:", true)
    clickBarControl(window, "Seleção Retangular")
    check(engine.currentTool == ToolMode.SELECT_RECT)
    check(barControl(window) { it == "Opções da varinha mágica" } == null) { "Wand options stayed visible for rectangle selection" }
    for (control in listOf("Modo e ações de seleção", "Copiar seleção", "Colar seleção", "Transformar seleção", "Editar pixels da seleção", "Deselecionar")) {
        assertBarVisible(window, control)
    }
    assertUniformBar(window, "Barra de seleção", listOf("Modo e ações de seleção", "Copiar seleção", "Editar pixels da seleção", "Deselecionar"))
    captureEditor(window, File("desktop/build/ui-compact-selection-$name.png"))
    clickBarControl(window, "Editar pixels da seleção")
    assertBarVisible(window, "Criar textura de grão")
    clickBarControl(window, "Copiar seleção")
    check(engine.hasSelectionClipboard)

    command("transform")
    delay(350)
    check(engine.transformState != null)
    for (control in listOf("Modo de transformação", "Ajustes de transformação", "Cancelar transformação", "Aplicar")) assertBarVisible(window, control)
    assertUniformBar(window, "Barra de transformação", listOf("Modo de transformação", "Ajustes de transformação", "Cancelar transformação", "Aplicar"))
    captureEditor(window, File("desktop/build/ui-compact-transform-$name.png"))
    clickBarControl(window, "Ajustes de transformação")
    clickBarControl(window, "Girar 180°")
    clickBarControl(window, "Cancelar transformação")
    check(engine.transformState == null)

    command("pinnedParams")
    exercisePinnedNumericValue(window, name)
    check(barControl(window) { it == "Todos os parâmetros do pincel" } == null)
    clickBarControl(window, "Pincéis e presets")
    assertBarVisible(window, "Pincel & Parâmetros")
    assertBarVisible(window, "Buscar...")
    clickBarControl(window, "Rápidos")
    assertBarVisible(window, "Completo")

    command("compact")
    delay(250)

    repeat(11) { engine.addLayer() }
    engine.addVectorGuide(VectorGuideObject.rectangle(160f, 120f, 120f, 80f))
    val targetLayer = engine.layers.last()
    command("managersBar")
    delay(350)
    assertBarVisible(window, "Todas as camadas")
    assertBarVisible(window, "Abrir grade de guias")
    val layerBounds = checkNotNull(compactBarLabelBounds(window, "Todas as camadas"))
    val guideBounds = checkNotNull(compactBarLabelBounds(window, "Abrir grade de guias"))
    check(kotlin.math.abs(layerBounds.centerY - guideBounds.centerY) <= 2.0) {
        "Layers and guides did not share one row: $layerBounds / $guideBounds"
    }
    check(!layerBounds.intersects(guideBounds)) { "Layers and guides overlap" }
    check(layerBounds.width <= 197 && layerBounds.x < guideBounds.x &&
        kotlin.math.abs(layerBounds.width - guideBounds.width) <= 1 && layerBounds.height == guideBounds.height) {
        "Layer and guide selectors must stay compact and balanced: $layerBounds / $guideBounds"
    }
    assertUniformBar(window, "Barra de camadas e guias", listOf("Todas as camadas", "Abrir grade de guias"))
    clickBarControl(window, "Abrir grade de guias")
    assertBarVisible(window, "Nova guia")
    clickBarControl(window, "Opções de guias")
    assertBarVisible(window, "Selecionar várias guias (grade e canvas)")
    assertBarVisible(window, "Ocultar todas as guias")
    clickEditor(window, 2, 45)
    clickBarControl(window, "Todas as camadas")
    clickBarControl(window, "Ocultar camada ${targetLayer.name}")
    check(!engine.layers.first { it.id == targetLayer.id }.visible)
    clickBarControl(window, "Mostrar camada ${targetLayer.name}")
    check(engine.layers.first { it.id == targetLayer.id }.visible)
    clickBarControl(window, targetLayer.name)
    check(engine.activeLayerIndex == targetLayer.id)
    assertBarVisible(window, targetLayer.name)
    captureEditor(window, File("desktop/build/ui-compact-layers-$name.png"))
    exerciseLayerReordering(window)
    command("shelfShow")
    delay(300)
    val targetPreset = engine.presetCatalog.take(6).last()
    clickCompactShelfBrush(window, targetPreset.name)
    check(engine.selectedPreset?.id == targetPreset.id) {
        "Picker selected ${engine.selectedPreset?.id}; expected ${targetPreset.id}"
    }
    exerciseScrollableSwatches(window, name)

    repeat(13) { engine.addAnimationFrame() }
    command("timeline")
    delay(400)
    for (control in listOf("Quadro anterior", "Reproduzir", "Próximo quadro", "Todos os quadros", "Ajustes de animação")) assertBarVisible(window, control)
    assertUniformBar(window, "Barra de animação", listOf("Quadro anterior", "Reproduzir", "Próximo quadro", "Todos os quadros", "Ajustes de animação"))
    clickBarControl(window, "Todos os quadros")
    clickBarControl(window, "Quadro 1")
    check(engine.currentFrameIndex == 0)
    assertBarVisible(window, "Quadro 1, duração 1x")
    assertUniformBar(window, "Barra de animação", listOf("Todos os quadros", "Quadro 1, duração 1x", "Ajustes de animação"))
    clickBarControl(window, "Ajustes de animação")
    clickBarControl(window, "Velocidade: ${engine.animationFps} fps")
    clickBarControl(window, "12 fps")
    check(engine.animationFps == 12)
    captureEditor(window, File("desktop/build/ui-compact-animation-$name.png"))
    command("compact")

    clickBarControl(window, "Guia:", true)
    val guideMenuOrder = listOf("Caneta", "Traço vetorial", "Editar nós", "Refinar", "Mover/escalar", "Texto", "Guia: Formas")
        .map { label ->
            val component = checkNotNull(assertBarVisible(window, label).context.accessibleComponent)
            component.locationOnScreen.y
        }
    check(guideMenuOrder.zipWithNext().all { (before, after) -> before < after }) {
        "Guide tools are out of order: $guideMenuOrder"
    }
    clickBarControl(window, "Guia: Formas")
    val guideShapes = listOf("Linha" to VectorGuideTool.LINE, "Retângulo" to VectorGuideTool.RECT,
        "Elipse" to VectorGuideTool.ELLIPSE, "Polígono" to VectorGuideTool.POLYGON, "Estrela" to VectorGuideTool.STAR)
    for ((index, shape) in guideShapes.withIndex()) {
        if (index > 0) {
            clickBarControl(window, "Guia:", true)
            assertBarVisible(window, "Caneta")
            clickBarControl(window, "Guia: Formas")
        }
        clickBarControl(window, shape.first)
        check(engine.vectorGuideController.tool == shape.second) { "Guide shape ${shape.first} did not activate" }
    }
    clickBarControl(window, "Guia:", true)
    clickBarControl(window, "Traço vetorial")
    check(engine.vectorGuideController.tool == VectorGuideTool.DRAW)
    assertBarVisible(window, "Propriedades do pincel vetorial")
    check(!engine.guideSnapConfig.snapEnabled) { "Edit snap unexpectedly started enabled" }
    clickBarControl(window, "Configurar Grid, Réguas e Snap")
    for (label in listOf("Grid, Réguas & Snap", "Snap nas guias", "Mostrar Grid", "Mostrar Réguas", "Snap de Edição")) {
        assertBarVisible(window, label)
    }
    captureEditor(window, File("desktop/build/ui-compact-grid-$name.png"))
    clickBarControl(window, "Mostrar Grid")
    check(engine.guideSnapConfig.showGrid)
    clickBarControl(window, "Snap de Edição")
    check(engine.guideSnapConfig.snapEnabled)
    for (label in listOf("Passo do Grid", "Subdivisões", "Snap no Grid", "Snap nas Réguas",
            "Smart Guides (outras guias)", "Snap Angular (15°)", "Tolerância")) {
        assertBarVisible(window, label)
    }
    captureEditor(window, File("desktop/build/ui-compact-grid-expanded-$name.png"))
    clickBarControl(window, "Snap de Edição")
    clickBarControl(window, "Mostrar Grid")
    clickEditor(window, 2, 45)
    captureEditor(window, File("desktop/build/ui-compact-guides-$name.png"))
    val guide = engine.addVectorGuide(VectorGuideObject.rectangle(160f, 120f, 180f, 120f))
    engine.clearSelection()
    check(!engine.selectionActive)
    command("guideBrush")
    delay(250)
    clickBarControl(window, "Parâmetros da guia")
    clickBarControl(window, "Modo de aplicação")
    clickBarControl(window, VectorGuideApplyMode.BRUSH_FILL.label)
    check(engine.selectedVectorGuide()?.applyMode == VectorGuideApplyMode.BRUSH_FILL)
    clickBarControl(window, "Padrão de preenchimento")
    clickBarControl(window, BrushFillPattern.CROSSHATCH.label)
    check(engine.selectedVectorGuide()?.fillConfig?.pattern == BrushFillPattern.CROSSHATCH)
    captureEditor(window, File("desktop/build/ui-compact-guide-paint-$name.png"))
    clickBarControl(window, "Modo de aplicação")
    clickBarControl(window, VectorGuideApplyMode.LENS_FILTER.label)
    check(engine.selectedVectorGuide()?.applyMode == VectorGuideApplyMode.LENS_FILTER)
    val filter = engine.filterCatalog.take(2).last()
    clickBarControl(window, "Filtro da lente")
    clickBarControl(window, filter.title)
    check(engine.selectedVectorGuide()?.lensConfig?.filterId == filter.id)
    clickBarControl(window, "Modo de aplicação")
    clickBarControl(window, VectorGuideApplyMode.SOLID_FILL.label)
    check(engine.selectedVectorGuide()?.applyMode == VectorGuideApplyMode.SOLID_FILL)
    clickEditor(window, 2, 45)
    clickBarControl(window, "Mais ações da guia")
    clickBarControl(window, "Selecionar área (Substituir)")
    check(engine.selectionActive) { "Guide area action did not create a selection" }
    check(engine.vectorGuides.any { it.id == guide.id }) { "Guide conversion removed the source guide" }
    captureEditor(window, File("desktop/build/ui-compact-guide-selection-$name.png"))
    exerciseGuideContextBar(window, name)
    command("brush")
    println("Desktop compact bars ($name): grouped tools, shared layer/guide row, layer dropdown, parameter-bar brush picker, scrollable swatches, numeric parameters and guide menus passed")
}
