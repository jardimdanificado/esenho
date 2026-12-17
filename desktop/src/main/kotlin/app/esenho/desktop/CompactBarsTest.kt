package app.esenho.desktop

import app.esenho.nativeengine.ToolMode
import app.esenho.nativeengine.VectorGuideTool
import app.esenho.nativeengine.VectorGuideObject
import app.esenho.nativeengine.VectorGuideApplyMode
import app.esenho.nativeengine.BrushFillPattern
import java.awt.Component
import java.awt.Container
import java.awt.Rectangle
import java.awt.Window
import java.awt.event.KeyEvent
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

/** Visible label bounds in the main framebuffer, also used for drag regression tests. */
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

private suspend fun clickBarControl(window: Window, label: String, prefix: Boolean = false) {
    delay(100)
    val control = assertBarVisible(window, label, prefix)
    val component = checkNotNull(control.context.accessibleComponent)
    val target = barChildren(control.owner).filterIsInstance<SkiaLayer>().first { it.isShowing }.canvas
    val point = component.locationOnScreen
    val origin = target.locationOnScreen
    clickEditor(control.owner, point.x - origin.x + component.size.width / 2,
        point.y - origin.y + component.size.height / 2)
}

internal suspend fun clickCompactShelfBrush(window: Window, name: String) {
    val label = "Usar pincel $name"
    if (barControl(window) { it == label } != null) clickBarControl(window, label)
    else {
        clickBarControl(window, "Todos os pincéis da barra")
        clickBarControl(window, name)
    }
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

/** Exercises the actual menus and collection overflow without scrolling the bars. */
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

    for (family in listOf("Pintura:", "Seleção:", "Formas:", "Guias:")) assertBarVisible(window, family, true)
    assertBarVisible(window, "Todos os parâmetros do pincel")
    clickBarControl(window, "Pintura:", true)
    clickBarControl(window, "Borracha")
    check(engine.currentTool == ToolMode.ERASER)
    clickBarControl(window, "Pintura:", true)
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
    clickBarControl(window, "Seleção:", true)
    clickBarControl(window, "Seleção Retangular")
    check(engine.currentTool == ToolMode.SELECT_RECT)
    check(barControl(window) { it == "Opções da varinha mágica" } == null) { "Wand options stayed visible for rectangle selection" }
    for (control in listOf("Modo e ações de seleção", "Copiar seleção", "Colar seleção", "Transformar seleção", "Editar pixels da seleção", "Deselecionar")) {
        assertBarVisible(window, control)
    }
    captureEditor(window, File("desktop/build/ui-compact-selection-$name.png"))
    clickBarControl(window, "Editar pixels da seleção")
    assertBarVisible(window, "Criar textura de grão")
    clickBarControl(window, "Copiar seleção")
    check(engine.hasSelectionClipboard)

    command("transform")
    delay(350)
    check(engine.transformState != null)
    for (control in listOf("Modo de transformação", "Ajustes de transformação", "Cancelar transformação", "Aplicar")) assertBarVisible(window, control)
    captureEditor(window, File("desktop/build/ui-compact-transform-$name.png"))
    clickBarControl(window, "Ajustes de transformação")
    clickBarControl(window, "Girar 180°")
    clickBarControl(window, "Cancelar transformação")
    check(engine.transformState == null)

    command("pinnedParams")
    exercisePinnedNumericValue(window, name)
    clickBarControl(window, "Todos os parâmetros do pincel")
    assertBarVisible(window, "Pincel & Parâmetros")
    command("compact")
    delay(250)

    repeat(11) { engine.addLayer() }
    val targetLayer = engine.layers.first()
    command("layersBar")
    delay(350)
    assertBarVisible(window, "Todas as camadas")
    clickBarControl(window, "Todas as camadas")
    clickBarControl(window, targetLayer.name)
    check(engine.activeLayerIndex == targetLayer.id)
    assertBarVisible(window, targetLayer.name)
    captureEditor(window, File("desktop/build/ui-compact-layers-$name.png"))
    if (name == "wide") exerciseLayerReordering(window)
    command("shelfShow")
    delay(300)
    assertBarVisible(window, "Todos os pincéis da barra")
    clickBarControl(window, "Todos os pincéis da barra")
    val targetPreset = engine.presetCatalog.take(6).last()
    clickBarControl(window, targetPreset.name)
    check(engine.selectedPreset?.id == targetPreset.id)
    assertBarVisible(window, "Usar pincel ${targetPreset.name}")
    assertBarVisible(window, "Todas as cores")
    clickBarControl(window, "Todas as cores")
    captureEditor(window, File("desktop/build/ui-compact-colors-$name.png"))
    // A click outside the collection dismisses it before using another bar.
    clickEditor(window, 2, 45)

    repeat(13) { engine.addAnimationFrame() }
    command("timeline")
    delay(400)
    for (control in listOf("Quadro anterior", "Reproduzir", "Próximo quadro", "Todos os quadros", "Ajustes de animação")) assertBarVisible(window, control)
    clickBarControl(window, "Todos os quadros")
    clickBarControl(window, "Quadro 1")
    check(engine.currentFrameIndex == 0)
    assertBarVisible(window, "Quadro 1, duração 1x")
    captureEditor(window, File("desktop/build/ui-compact-animation-$name.png"))
    command("compact")

    clickBarControl(window, "Guias:", true)
    clickBarControl(window, "Guia: Traço Vetorial")
    check(engine.vectorGuideController.tool == VectorGuideTool.DRAW)
    assertBarVisible(window, "Propriedades do pincel vetorial")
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
    command("brush")
    println("Desktop compact bars ($name): grouped tools, contextual selection, transform actions, numeric parameters, collection overflow and guide painting/area menus passed")
}
