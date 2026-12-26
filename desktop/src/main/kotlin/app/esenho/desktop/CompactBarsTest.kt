package app.esenho.desktop

import app.esenho.nativeengine.ToolMode
import app.esenho.nativeengine.HandleMetrics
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

/** Focused regression for the guide bar and the quick parameter strip. */
internal suspend fun exerciseGuideMenu(window: Window, name: String) {
    val engine = checkNotNull(desktopUiTestCanvas?.engine)
    val command = checkNotNull(desktopUiTestCommand)
    val canvas = barChildren(window).filterIsInstance<SkiaLayer>().first { it.isShowing }.canvas
    // Leave the strip between clicks so hover tooltips don't intercept the next press.
    fun leaveTools() = canvas.dispatchEvent(MouseEvent(canvas, MouseEvent.MOUSE_MOVED,
        System.currentTimeMillis(), 0, 2, 45, 0, false, MouseEvent.NOBUTTON))
    engine.createDocument(320, 240)
    command("compact")
    delay(300)
    val undo = checkNotNull(compactBarLabelBounds(window, "Desfazer"))
    val redo = checkNotNull(compactBarLabelBounds(window, "Refazer"))
    for (label in listOf("Configurar Grid e Snap")) {
        val bounds = checkNotNull(compactBarLabelBounds(window, label))
        check(bounds.maxX <= undo.x) { "$label must precede undo/redo: $bounds, $undo" }
    }
    check(undo.maxX <= redo.x) { "Redo must be the rightmost control" }
    check(barControl(window) { it == "Gerenciador de guias" } == null) {
        "Quick parameters must not include the guide menu button"
    }
    val layers = checkNotNull(compactBarLabelBounds(window, "Gerenciador de camadas"))
    val moreButton = checkNotNull(compactBarLabelBounds(window, "Opções da interface"))
    check(layers.maxX <= moreButton.x && layers.y > undo.maxY) {
        "Layer manager must precede overflow in the quick parameter strip"
    }
    clickBarControl(window, "Gerenciador de camadas")
    assertBarVisible(window, "Adicionar camada")
    check(barControl(window) { it == "Nova guia vetorial" } == null) {
        "Layer manager must not contain guide controls"
    }
    clickBarControl(window, "Gerenciador de camadas")
    command("compact")
    val first = engine.addVectorGuide(VectorGuideObject.rectangle(60f, 60f, 80f, 60f).apply {
        this.name = "Guia teste A"
        applyMode = VectorGuideApplyMode.SOLID_FILL
        appearance = GuideAppearance.solid(engine).copy(color = 0xff185399.toInt())
    })
    engine.addVectorGuide(VectorGuideObject.rectangle(120f, 20f, 80f, 60f).apply { this.name = "Guia teste B" })
    command("compact")
    val bar = "Barra de propriedades da guia"
    assertBarVisible(window, bar)
    check(barControl(window) { it == "Gerenciador de guias" } == null)
    clickBarControl(window, "Abrir grade de guias")
    assertBarVisible(window, "Guias (2)")
    clickBarControl(window, "1")
    check(engine.selectedVectorGuideId == first.id)
    assertBarVisible(window, "1/2")
    captureEditor(window, File("desktop/build/ui-guide-bar-$name.png"))
    assertUniformBar(window, bar, listOf(
        "Abrir grade de guias", "Parâmetros da guia", "Aplicar na camada ativa", "Duplicar guia",
        "Ocultar guia", "Excluir guia", "Mais ações da guia",
    ))
    assertUniformBar(window, "Barra de parâmetros", listOf("Opções da interface"))
    val guideOverflow = checkNotNull(compactBarLabelBounds(window, "Mais ações da guia"))
    val parameterOverflow = checkNotNull(compactBarLabelBounds(window, "Opções da interface"))
    check(guideOverflow.x == parameterOverflow.x && guideOverflow.size == parameterOverflow.size) {
        "Overflow buttons must align and have equal sizes. Guide=$guideOverflow parameters=$parameterOverflow"
    }
    check(barControl(window) { it.contains("alternar visualização") } == null)
    val before = engine.rasterBitmap()!!.getPixel(60, 60)
    clickBarControl(window, "Aplicar na camada ativa")
    check(engine.rasterBitmap()!!.getPixel(60, 60) != before && engine.selectedVectorGuideId == first.id)
    clickBarControl(window, "Ocultar guia")
    check(!first.visible)
    leaveTools()
    clickBarControl(window, "Mostrar guia")
    check(first.visible)
    leaveTools()
    clickBarControl(window, "Duplicar guia")
    val copy = checkNotNull(engine.selectedVectorGuide())
    check(copy.id != first.id && engine.vectorGuides.size == 3)
    leaveTools()
    clickBarControl(window, "Excluir guia")
    check(engine.vectorGuides.size == 2 && engine.vectorGuides.none { it.id == copy.id })
    clickBarControl(window, "Abrir grade de guias")
    clickBarControl(window, "1")
    check(engine.selectedVectorGuideId == first.id)
    clickBarControl(window, "Parâmetros da guia")
    assertBarVisible(window, "Modo de aplicação")
    clickEditor(window, 2, 45)
    clickBarControl(window, "Opções da interface")
    clickBarControl(window, "Ocultar barra de guias")
    check(barControl(window) { it == bar } == null)
    clickBarControl(window, "Opções da interface")
    clickBarControl(window, "Mostrar barra de guias")
    clickBarControl(window, "Abrir grade de guias")
    assertBarVisible(window, "Multi")
    clickEditor(window, 2, 45)
    clickBarControl(window, "Mais ações da guia")
    val menu = assertBarVisible(window, "Ocultar todas as guias")
    val anchor = checkNotNull(compactBarLabelBounds(window, "Ocultar todas as guias"))
    val target = barChildren(menu.owner).filterIsInstance<SkiaLayer>().first { it.isShowing }.canvas
    target.dispatchEvent(MouseWheelEvent(target, MouseEvent.MOUSE_WHEEL, System.currentTimeMillis(), 0,
        anchor.centerX.toInt(), anchor.centerY.toInt(), 0, false, MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, 20))
    delay(300)
    clickBarControl(window, "Fechar barra de guias")
    check(engine.selectedVectorGuideId == null && barControl(window) { it == bar } == null)
    leaveTools()
    clickBarControl(window, "Guia: Traço Vetorial")
    leaveTools()
    check(engine.vectorGuideController.tool == VectorGuideTool.DRAW) { "Vector stroke tool did not activate" }
    assertBarVisible(window, bar)
    check(barControl(window) { it == "Menu de guias" } == null)
    clickBarControl(window, "Guia: Traço Vetorial")
    assertBarVisible(window, "Pincel vetorial")
    clickEditor(window, 2, 45)
    exerciseGuideContextBar(window, name)
    engine.exitGuideMode()
    command("compact")
    println("Guide controls ($name): quick parameters, guide grid, visibility, nodes and refinement passed")
}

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

internal fun compactBarFamilyName(window: Window, prefix: String): String? =
    barControl(window) { it.startsWith(prefix) }?.context?.let { it.accessibleDescription ?: it.accessibleName }

/** Visible control bounds relative to the main framebuffer. */
internal fun compactBarLabelBounds(window: Window, label: String): Rectangle? {
    val control = barControl(window) { it == label } ?: return null
    val component = control.context.accessibleComponent ?: return null
    val layer = barChildren(control.owner).filterIsInstance<SkiaLayer>().first { it.isShowing }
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
    val visible = mutableListOf<String>()
    fun collect(accessible: Accessible) {
        val ctx = accessible.accessibleContext ?: return
        listOfNotNull(ctx.accessibleName, ctx.accessibleDescription).forEach { visible.add(it) }
        for (i in 0 until ctx.accessibleChildrenCount) ctx.getAccessibleChild(i)?.let(::collect)
    }
    barWindows(window).forEach(::collect)
    error("Compact bar did not expose '$label'; visible=$visible")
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

/** Scrolls a horizontal bar via Shift+wheel until the target control sits inside its bounds. */
internal suspend fun scrollBarToControl(
    window: Window,
    barLabel: String,
    controlLabel: String,
    prefix: Boolean = false,
    leftBoundaryLabel: String? = null,
    rightBoundaryLabel: String? = null,
) {
    val bar = awaitBarControl(window, barLabel)
    val barComp = checkNotNull(bar.context.accessibleComponent)
    val target = barChildren(bar.owner).filterIsInstance<SkiaLayer>().first { it.isShowing }.canvas
    val origin = target.locationOnScreen
    val barBounds = Rectangle(barComp.locationOnScreen, barComp.size).apply { translate(-origin.x, -origin.y) }
        .intersection(Rectangle(0, 0, target.width, target.height))
    leftBoundaryLabel?.let { label ->
        val comp = checkNotNull(awaitBarControl(window, label).context.accessibleComponent)
        val rightEdge = comp.locationOnScreen.x - origin.x + comp.size.width
        if (rightEdge > barBounds.x) {
            barBounds.width = (barBounds.x + barBounds.width) - rightEdge
            barBounds.x = rightEdge
        }
    }
    rightBoundaryLabel?.let { label ->
        val comp = checkNotNull(awaitBarControl(window, label).context.accessibleComponent)
        val leftEdge = comp.locationOnScreen.x - origin.x
        barBounds.width = minOf(barBounds.width, leftEdge - barBounds.x)
    }
    val scrollY = barBounds.y + barBounds.height / 2
    var probeX = barBounds.x + barBounds.width / 2
    var firstBounds: Rectangle? = null
    var lastBounds: Rectangle? = null
    for (attempt in 0 until 40) {
        val ctrl = awaitBarControl(window, controlLabel, prefix)
        val comp = checkNotNull(ctrl.context.accessibleComponent)
        val point = comp.locationOnScreen
        val ctrlBounds = Rectangle(point.x - origin.x, point.y - origin.y, comp.size.width, comp.size.height)
        if (firstBounds == null) firstBounds = ctrlBounds
        if (ctrlBounds.width > 0 && ctrlBounds.height > 0 && barBounds.contains(ctrlBounds)) return
        if (lastBounds == ctrlBounds && attempt >= 2) {
            probeX = if (attempt % 2 == 0) barBounds.x + 16 else barBounds.x + barBounds.width - 16
        }
        lastBounds = ctrlBounds
        target.dispatchEvent(MouseEvent(target, MouseEvent.MOUSE_MOVED, System.currentTimeMillis(),
            0, probeX, scrollY, 0, false, MouseEvent.NOBUTTON))
        val overshoot = if (ctrlBounds.x < barBounds.x) {
            barBounds.x - ctrlBounds.x
        } else {
            (ctrlBounds.x + ctrlBounds.width) - (barBounds.x + barBounds.width)
        }
        val magnitude = maxOf(1, minOf(4, overshoot / 48))
        val delta = if (ctrlBounds.x < barBounds.x) -magnitude else magnitude
        target.dispatchEvent(MouseWheelEvent(target, MouseEvent.MOUSE_WHEEL,
            System.currentTimeMillis(), InputEvent.SHIFT_DOWN_MASK, probeX, scrollY, 0, false,
            MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, delta))
        target.dispatchEvent(MouseEvent(target, MouseEvent.MOUSE_MOVED, System.currentTimeMillis(),
            0, 2, 45, 0, false, MouseEvent.NOBUTTON))
        delay(120)
    }
    error("scrollBarToControl did not reveal '$controlLabel' in '$barLabel': barBounds=$barBounds first=$firstBounds last=$lastBounds")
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

/** Guide property bar exposes controls directly and scrolls horizontally when narrow. */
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
    ctrl.tool = VectorGuideTool.NODES
    check(ctrl.tool == VectorGuideTool.NODES)
    scrollBarToControl(
        window,
        "Barra de propriedades da guia",
        "Abrir grade de guias",
        rightBoundaryLabel = "Mais ações da guia",
    )
    check(barControl(window) { it == "Nova guia" } == null) { "Guide '+' button must be removed" }
    check(barControl(window) { it == "Barra de guias" } == null) { "Guide manager and properties bars must be unified into one bar" }
    check(barControl(window) { it == "Grade" || it.startsWith("Grade (") } == null) { "Grid button must be an icon without 'Grade' text" }
    check(compactBarFamilyName(window, "Nós") == null) { "Nodes button must show icon + count, without 'Nós' text" }
    check(barControl(window) { it == "Selecionar várias guias (grade e canvas)" || it == "Desativar multi-seleção" } == null) {
        "Multi-guide toggle belongs inside guide grid window, not on bar"
    }
    check(barControl(window) { it == "Snap nas guias" } == null) { "Snap nas guias must live inside Grid & Snap popup" }
    check(barControl(window) { it == "Somar nós" } == null) { "Multi-node toggle must live inside Opções dos nós" }
    check(barControl(window) { it == "Ocultar linhas e nós" || it == "Mostrar linhas e nós" } == null)
    awaitBarControl(window, "Duplicar guia")
    awaitBarControl(window, "Excluir guia")
    assertUniformBar(window, "Barra de propriedades da guia", listOf(
        "Abrir grade de guias",
        "Continuar desenhando path a partir do último nó",
        "Opções dos nós",
        "Mais ações da guia",
    ))
    val nodesButton = checkNotNull(barControl(window) { it == "Opções dos nós" })
    val expectedCount = first.nodes.size.toString()
    val hasNodeCount = nodesButton.context.accessibleName?.contains(expectedCount) == true ||
        (0 until nodesButton.context.accessibleChildrenCount).any {
            nodesButton.context.getAccessibleChild(it)?.accessibleContext?.accessibleName == expectedCount
        } ||
        barControl(window) { it == expectedCount } != null
    check(hasNodeCount) {
        "Nodes button must show node count '$expectedCount', name='${nodesButton.context.accessibleName}'"
    }
    val guideBarBounds = checkNotNull(compactBarLabelBounds(window, "Barra de propriedades da guia"))
    val pinnedMoreBounds = checkNotNull(compactBarLabelBounds(window, "Mais ações da guia"))
    check(pinnedMoreBounds.x + pinnedMoreBounds.width >= guideBarBounds.x + guideBarBounds.width - 16) {
        "Guide overflow menu must stay pinned to right edge: more=$pinnedMoreBounds bar=$guideBarBounds"
    }
    scrollBarToControl(window, "Barra de propriedades da guia", "Opções dos nós", rightBoundaryLabel = "Mais ações da guia")
    clickBarControl(window, "Opções dos nós")
    assertBarVisible(window, "Seleção múltipla de nós")
    clickBarControl(window, "Selecionar todos os nós")
    check(ctrl.selectedNodeIndices.size == first.nodes.size)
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
    command("guideRefine")
    assertUniformBar(window, "Barra de propriedades da guia", listOf(
        "Confirmar união", "Cancelar união",
    ))
    scrollBarToControl(
        window,
        "Barra de propriedades da guia",
        "Escolher aparência da união",
        rightBoundaryLabel = "Mais ações da guia",
    )
    assertUniformBar(window, "Barra de propriedades da guia", listOf("Escolher aparência da união"))
    scrollBarToControl(
        window,
        "Barra de propriedades da guia",
        "Parâmetros da seleção",
        rightBoundaryLabel = "Mais ações da guia",
    )
    scrollBarToControl(
        window,
        "Barra de propriedades da guia",
        "Aplicar na camada ativa",
        rightBoundaryLabel = "Mais ações da guia",
    )
    for (control in listOf("Parâmetros da seleção", "Aplicar na camada ativa", "Mais ações da guia")) {
        assertBarVisible(window, control)
    }
    check(compactBarLabelBounds(window, "Mais ações da guia")?.x == pinnedMoreBounds.x) {
        "Guide overflow menu moved while scrolling bar: before=$pinnedMoreBounds after=${compactBarLabelBounds(window, "Mais ações da guia")}"
    }
    captureEditor(window, File("desktop/build/ui-compact-guide-join-$name.png"))
    clickBarControl(window, "Mais ações da guia")
    for (item in listOf("Ocultar linhas e nós", "Combinar em 1 guia", "Excluir (2) guias")) {
        assertBarVisible(window, item)
    }
    clickEditor(window, 2, 45)
    scrollBarToControl(
        window,
        "Barra de propriedades da guia",
        "Cancelar união",
        rightBoundaryLabel = "Mais ações da guia",
    )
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

/** Exercises scrollable tool strip, exposed controls, top-bar manager popups, and swatches. */
internal suspend fun exerciseCompactBars(window: Window, name: String) {
    val view = checkNotNull(desktopUiTestCanvas)
    val engine = checkNotNull(view.engine)
    val command = checkNotNull(desktopUiTestCommand)
    engine.createDocument(320, 240)
    engine.selectPreset(engine.presetCatalog.first())
    command("compact")
    command("shelfShow")
    command("shelfFill")
    command("pinnedParams")
    delay(600)

    // Exposed raster tools + guide tools sit immediately after raster; Selection/Shapes/utilities follow.
    assertUniformBar(window, "Barra de ferramentas", listOf(
        "Pincel", "Borracha", "Borrar (Smudge)", "Mesclar (Blend)", "Balde de Tinta", "Laço Preenchido",
        "Guia: Mover/Escalar/Rotacionar", "Guia: Editar Nós",
    ))
    scrollBarToControl(window, "Barra de ferramentas", "Guia: Texto")
    for (tool in listOf(
        "Guia: Mover/Escalar/Rotacionar", "Guia: Editar Nós", "Guia: Caneta Bézier",
        "Guia: Traço Vetorial", "Guia: Texto", "Guia: Refinar",
    )) {
        assertBarVisible(window, tool)
    }
    scrollBarToControl(window, "Barra de ferramentas", "Guia: Formas:", prefix = true)
    assertBarVisible(window, "Guia: Formas:", prefix = true)
    scrollBarToControl(window, "Barra de ferramentas", "Mover Tela")
    for (tool in listOf(
        checkNotNull(compactBarFamilyName(window, "Seleção:")),
        checkNotNull(compactBarFamilyName(window, "Formas:")),
        "Conta-gotas", "Transformar", "Mover Tela",
    )) {
        assertBarVisible(window, tool)
    }
    scrollBarToControl(window, "Barra de ferramentas", "Pincel")

    assertBarVisible(window, "Pincéis e presets")
    val presetBounds = checkNotNull(compactBarLabelBounds(window, "Pincéis e presets"))
    val sizeLabel = checkNotNull(compactBarFamilyName(window, "Tamanho (Diâmetro); arraste para ajustar"))
    check(presetBounds.x < checkNotNull(compactBarLabelBounds(window, sizeLabel)).x) {
        "Brush/preset button must precede pinned parameters"
    }
    assertUniformBar(window, "Barra de parâmetros", listOf("Pincéis e presets", sizeLabel))

    clickBarControl(window, "Borracha")
    check(engine.currentTool == ToolMode.ERASER)
    clickBarControl(window, "Pincel")
    check(engine.currentTool == ToolMode.BRUSH)
    clickBarControl(window, "Opções da interface")
    clickBarControl(window, "Opções: Pincel")
    assertBarVisible(window, "Pincel & Parâmetros")
    assertBarVisible(window, "Completo")
    check(barControl(window) { it == "Barra de seleção" } == null) {
        "Tool options for Brush unexpectedly opened selection bar"
    }
    clickEditor(window, 2, 45)
    delay(150)
    scrollBarToControl(window, "Barra de ferramentas", "Formas:", prefix = true)
    clickBarControl(window, "Formas:", true)
    clickBarControl(window, "Elipse")
    check(engine.currentTool == ToolMode.ELLIPSE)
    scrollBarToControl(window, "Barra de ferramentas", "Seleção:", prefix = true)
    clickBarControl(window, "Seleção:", true)
    clickBarControl(window, "Varinha Mágica")
    check(engine.currentTool == ToolMode.SELECT_WAND)
    command("selectionBar")
    delay(300)
    check(barControl(window) { it == "Seleção" } == null) { "Selection bar must not show redundant 'Seleção' prefix" }
    check(barControl(window) { it == "Suavizar borda" } == null) { "Feather belongs inside selection dropdown" }
    check(barControl(window) { it == "Cortar tela para seleção" } == null) { "Crop belongs inside selection dropdown" }
    assertBarVisible(window, "Opções da varinha mágica")
    assertUniformBar(
        window,
        "Barra de seleção",
        listOf("Modo de seleção", "Opções da varinha mágica", "Deselecionar", "Inverter seleção"),
    )
    clickBarControl(window, "Seleção:", true)
    clickBarControl(window, "Seleção Retangular")
    check(engine.currentTool == ToolMode.SELECT_RECT)
    assertUniformBar(
        window,
        "Barra de seleção",
        listOf(
            "Modo de seleção", "Opções da varinha mágica",
            "Deselecionar", "Inverter seleção", "Transformar seleção",
            "Apagar pixels selecionados", "Mais ações de seleção",
        ),
    )
    captureEditor(window, File("desktop/build/ui-compact-selection-$name.png"))
    clickBarControl(window, "Mais ações de seleção")
    for (item in listOf(
        "Selecionar tudo", "Suavizar borda", "Copiar seleção", "Recortar seleção",
        "Colar seleção", "Preencher seleção", "Cortar tela para seleção",
        "Criar ponta de pincel", "Criar textura de grão",
    )) {
        assertBarVisible(window, item)
    }
    clickBarControl(window, "Copiar seleção")
    check(engine.hasSelectionClipboard)

    command("transform")
    delay(350)
    check(engine.transformState != null)
    for (control in listOf("Modo de transformação", "Interpolação da transformação", "Proporção")) {
        assertBarVisible(window, control, prefix = control == "Proporção")
    }
    assertUniformBar(window, "Barra de transformação", listOf(
        "Modo de transformação", "Interpolação da transformação",
        "Cancelar transformação", "Aplicar",
    ))
    captureEditor(window, File("desktop/build/ui-compact-transform-$name.png"))
    for (control in listOf("Espelhar horizontal", "Girar 90°", "Mais ações de transformação")) {
        scrollBarToControl(window, "Barra de transformação", control, rightBoundaryLabel = "Cancelar transformação")
        assertBarVisible(window, control)
    }
    clickBarControl(window, "Mais ações de transformação")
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
    check(barControl(window) { it == "Barra de guias" } == null) { "Separate guide manager bar must be unified with guide bar" }
    assertBarVisible(window, "Barra de propriedades da guia")
    assertUniformBar(
        window,
        "Barra de propriedades da guia",
        listOf("Abrir grade de guias", "Mais ações da guia"),
    )
    check(barControl(window) { it == "Nova guia" } == null) { "Guide '+' button must be removed" }
    check(barControl(window) { it == "Selecionar várias guias (grade e canvas)" || it == "Desativar multi-seleção" } == null) {
        "Multi-guide button must stay inside guide selection grid window"
    }
    val guidePicker = checkNotNull(barControl(window) { it == "Abrir grade de guias" })
    val hasFraction = guidePicker.context.accessibleName?.contains("1/1") == true ||
        (0 until guidePicker.context.accessibleChildrenCount).any {
            guidePicker.context.getAccessibleChild(it)?.accessibleContext?.accessibleName == "1/1"
        } ||
        barControl(window) { it == "1/1" } != null
    check(hasFraction) {
        "Guide picker must show fraction '1/1', name='${guidePicker.context.accessibleName}'"
    }
    check(guidePicker.context.accessibleName?.startsWith("Guia ") != true) {
        "Guide picker must not show a 'Guia' prefix, name='${guidePicker.context.accessibleName}'"
    }
    clickBarControl(window, "Abrir grade de guias")
    assertBarVisible(window, "Ocultar todas")
    assertBarVisible(window, "Multi")
    clickEditor(window, 2, 45)
    clickBarControl(window, "Mais ações da guia")
    for (item in listOf("Ocultar todas as guias", "Ocultar linhas e nós", "Renomear guia")) {
        assertBarVisible(window, item)
    }
    clickEditor(window, 2, 45)
    clickBarControl(window, "Mais ações da guia")
    for (item in listOf("Ocultar todas as guias", "Ocultar linhas e nós", "Renomear guia")) {
        assertBarVisible(window, item)
    }
    command("compact")
    delay(250)
    command("layersBar")
    delay(350)
    assertBarVisible(window, "Camadas e guias · ", prefix = true)
    assertBarVisible(window, "Adicionar camada")
    assertBarVisible(window, "Duplicar camada")
    clickBarControl(window, "Ocultar ${targetLayer.name}")
    check(!engine.layers.first { it.id == targetLayer.id }.visible)
    clickBarControl(window, "Mostrar ${targetLayer.name}")
    check(engine.layers.first { it.id == targetLayer.id }.visible)
    clickBarControl(window, targetLayer.name)
    check(engine.activeLayerIndex == targetLayer.id)
    captureEditor(window, File("desktop/build/ui-compact-layers-$name.png"))
    command("compact")
    delay(250)
    command("shelfShow")
    delay(300)
    val targetPreset = engine.presetCatalog.take(6).last()
    clickCompactShelfBrush(window, targetPreset.name)
    check(engine.selectedPreset?.id == targetPreset.id) {
        "Picker selected ${engine.selectedPreset?.id}; expected ${targetPreset.id}"
    }
    exerciseScrollableSwatches(window, name)
    exerciseWorkspacePopups(window, name)

    scrollBarToControl(window, "Barra de ferramentas", "Guia: Formas:", prefix = true)
    val guideShapes = listOf("Linha" to VectorGuideTool.LINE, "Retângulo" to VectorGuideTool.RECT,
        "Elipse" to VectorGuideTool.ELLIPSE, "Polígono" to VectorGuideTool.POLYGON, "Estrela" to VectorGuideTool.STAR)
    for (shape in guideShapes) {
        clickBarControl(window, "Guia: Formas:", prefix = true)
        clickBarControl(window, shape.first)
        check(engine.vectorGuideController.tool == shape.second) { "Guide shape ${shape.first} did not activate" }
    }
    scrollBarToControl(window, "Barra de ferramentas", "Guia: Traço Vetorial")
    clickBarControl(window, "Guia: Traço Vetorial")
    check(engine.vectorGuideController.tool == VectorGuideTool.DRAW) {
        "Expected DRAW after clicking Guia: Traço Vetorial, got ${engine.vectorGuideController.tool}"
    }
    command("guideBrush")
    delay(250)
    assertBarVisible(window, "Parâmetros da guia")
    check(barControl(window) { it == "Snap nas guias" } == null) { "Snap nas guias must live inside Grid & Snap popup" }
    check(barControl(window) { it == "Ocultar linhas e nós" || it == "Mostrar linhas e nós" } == null)
    check(!engine.guideSnapConfig.snapEnabled) { "Edit snap unexpectedly started enabled" }
    command("compact")
    delay(250)
    clickBarControl(window, "Configurar Grid, Réguas e Snap")
    for (label in listOf("Grid, Réguas & Snap", "Snap nas guias", "Nós e alças grandes", "Mostrar Grid", "Mostrar Réguas", "Snap de Edição")) {
        assertBarVisible(window, label)
    }
    check(!HandleMetrics.largeHandles)
    clickBarControl(window, "Nós e alças grandes")
    check(HandleMetrics.largeHandles) { "Grid popup toggle did not enable large handles" }
    clickBarControl(window, "Nós e alças grandes")
    check(!HandleMetrics.largeHandles) { "Grid popup toggle did not disable large handles" }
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
    command("compact")
    delay(250)
    captureEditor(window, File("desktop/build/ui-compact-guides-$name.png"))
    val guide = engine.addVectorGuide(VectorGuideObject.rectangle(160f, 120f, 180f, 120f))
    engine.clearSelection()
    check(!engine.selectionActive)
    command("guideBrush")
    delay(250)
    // Apply mode, hatch pattern and filter live inside Parâmetros da guia; apply and selection remain on bar.
    check(barControl(window) { it == "Modo de aplicação" } == null) { "Apply mode must live inside Parâmetros da guia" }
    scrollBarToControl(
        window,
        "Barra de propriedades da guia",
        "Parâmetros da guia",
        rightBoundaryLabel = "Mais ações da guia",
    )
    clickBarControl(window, "Parâmetros da guia")
    clickBarControl(window, "Modo de aplicação")
    clickBarControl(window, VectorGuideApplyMode.BRUSH_FILL.label)
    check(engine.selectedVectorGuide()?.applyMode == VectorGuideApplyMode.BRUSH_FILL)
    clickBarControl(window, "Padrão de preenchimento")
    clickBarControl(window, BrushFillPattern.CROSSHATCH.label)
    check(engine.selectedVectorGuide()?.fillConfig?.pattern == BrushFillPattern.CROSSHATCH)
    captureEditor(window, File("desktop/build/ui-compact-guide-paint-$name.png"))
    command("compact")
    delay(250)
    command("guideBrush")
    delay(250)
    scrollBarToControl(
        window,
        "Barra de propriedades da guia",
        "Parâmetros da guia",
        rightBoundaryLabel = "Mais ações da guia",
    )
    clickBarControl(window, "Parâmetros da guia")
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
    command("compact")
    delay(250)
    command("guideBrush")
    delay(250)
    check(barControl(window) { it == "Seleção" } == null) { "Guide area selection button must be an icon without 'Seleção' text" }
    scrollBarToControl(
        window,
        "Barra de propriedades da guia",
        "Criar ou editar seleção a partir da área da guia",
        rightBoundaryLabel = "Mais ações da guia",
    )
    clickBarControl(window, "Criar ou editar seleção a partir da área da guia")
    clickBarControl(window, "Selecionar área (Substituir)")
    check(engine.selectionActive) { "Guide area action did not create a selection" }
    check(engine.vectorGuides.any { it.id == guide.id }) { "Guide conversion removed the source guide" }
    captureEditor(window, File("desktop/build/ui-compact-guide-selection-$name.png"))
    exerciseGuideContextBar(window, name)
    command("brush")
    println("Desktop compact bars ($name): scrollable tools, exposed controls, top-bar manager popups, scrollable swatches and numeric parameters passed")
}

private suspend fun exerciseWorkspacePopups(window: Window, name: String) {
    clickBarControl(window, "Cor atual #", prefix = true)
    assertBarVisible(window, "Saturação e valor")
    for (bar in listOf("Barra de parâmetros", "Barra de ferramentas", "Barra de amostras de cor")) {
        assertBarVisible(window, bar)
    }
    captureEditor(window, File("desktop/build/ui-compact-popup-color-$name.png"))
    clickEditor(window, 2, 45)
    delay(150)
    check(barControl(window) { it == "Saturação e valor" } == null) { "Color popup did not dismiss" }

    desktopUiTestCommand?.invoke("shelfHidden")
    delay(250)
    clickBarControl(window, "Opções da interface")
    clickBarControl(window, "Cores")
    assertBarVisible(window, "Saturação e valor")
    assertBarVisible(window, "Barra de parâmetros")
    assertBarVisible(window, "Barra de ferramentas")
    clickEditor(window, 2, 45)
    delay(150)
    check(barControl(window) { it == "Saturação e valor" } == null) { "Overflow color popup did not dismiss" }

    clickBarControl(window, "Opções da interface")
    clickBarControl(window, "Efeitos")
    assertBarVisible(window, "Filtros · ", prefix = true)
    assertBarVisible(window, "Barra de parâmetros")
    assertBarVisible(window, "Barra de ferramentas")
    captureEditor(window, File("desktop/build/ui-compact-popup-effects-$name.png"))
    clickEditor(window, 2, 45)
    delay(150)
    check(compactBarFamilyName(window, "Filtros · ") == null) { "Effects popup did not dismiss" }

    desktopUiTestCommand?.invoke("layersBar")
    delay(250)
    assertBarVisible(window, "Camadas e guias · ", prefix = true)
    assertBarVisible(window, "Barra de parâmetros")
    captureEditor(window, File("desktop/build/ui-compact-popup-layers-$name.png"))
    desktopUiTestCommand?.invoke("compact")
    delay(150)
    check(compactBarFamilyName(window, "Camadas e guias · ") == null) { "Layers popup did not dismiss" }

    desktopUiTestCommand?.invoke("compact")
    delay(200)
}
