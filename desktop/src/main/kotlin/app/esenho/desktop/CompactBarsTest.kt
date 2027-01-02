package app.esenho.desktop

import app.esenho.nativeengine.ToolMode
import app.esenho.nativeengine.HandleMetrics
import app.esenho.nativeengine.StrokeTool
import app.esenho.nativeengine.EditableStroke
import app.esenho.nativeengine.StrokeNode
import app.esenho.nativeengine.StrokeAppearance
import app.esenho.nativeengine.StrokeRefineMode
import app.esenho.nativeengine.StrokeRefineSettings
import app.esenho.nativeengine.StrokeOperation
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
import javax.accessibility.AccessibleRole
import javax.accessibility.AccessibleState
import kotlinx.coroutines.delay
import org.jetbrains.skiko.SkiaLayer

/** Ordinary brush, canvas picking and the existing selection bar share one workflow. */
internal suspend fun exerciseStrokeMenu(window: Window, name: String) {
    val view = checkNotNull(desktopUiTestCanvas)
    val engine = checkNotNull(view.engine)
    val command = checkNotNull(desktopUiTestCommand)
    engine.createDocument(320, 240)
    command("brush")
    command("compact")
    delay(350)
    // Creating a document directly leaves the previous camera in place. Fit it
    // after layout settles so the narrow run receives the entire pointer gesture.
    command("resetView")
    delay(100)
    assertUnifiedBrushUi(window)
    captureEditor(window, File("desktop/build/ui-unified-brush-$name.png"))
    clickBarControl(window, "Opções da interface")
    assertRemovedStrokeUi(window)
    captureEditor(window, File("desktop/build/ui-unified-interface-$name.png"))
    clickEditor(window, 2, 45)
    engine.currentColor = 0xff185399.toInt()
    engine.brushSize = 12f
    val target = barChildren(window).filterIsInstance<SkiaLayer>().first { it.isShowing }.canvas
    suspend fun pointer(id: Int, x: Float, y: Float) {
        val point = floatArrayOf(x, y)
        view.transformMatrix.mapPoints(point)
        check(point[0] >= 0f && point[0] < view.width && point[1] >= 0f && point[1] < view.height) {
            "Stroke menu ($name): document point ($x, $y) maps outside the canvas view: " +
                "${point.toList()}, viewport=${view.width}x${view.height}"
        }
        val drag = id == MouseEvent.MOUSE_DRAGGED
        target.dispatchEvent(MouseEvent(target, id, System.currentTimeMillis(),
            if (id == MouseEvent.MOUSE_RELEASED) 0 else MouseEvent.BUTTON1_DOWN_MASK,
            (view.editorBounds.left + point[0]).toInt(), (view.editorBounds.top + point[1]).toInt(),
            if (drag) 0 else 1, false, if (drag) 0 else MouseEvent.BUTTON1))
        delay(45)
    }
    pointer(MouseEvent.MOUSE_PRESSED, 80f, 70f)
    for (i in 1..12) pointer(MouseEvent.MOUSE_DRAGGED, 80f + i * 12f, 70f + i * 5f)
    pointer(MouseEvent.MOUSE_RELEASED, 224f, 130f)
    check(engine.recordedStrokes().size == 1) {
        "Stroke menu ($name): expected one recorded stroke after the pointer gesture, got ${engine.recordedStrokes()}"
    }
    val history = app.esenho.nativeengine.EsenhoNativeBridge.nativePeekUndoToken()
    val bytes = engine.getRenderBitmap()!!.toImage().getRGB(0, 0, 320, 240, null, 0, 320)
    pointer(MouseEvent.MOUSE_PRESSED, 152f, 100f)
    delay(700)
    pointer(MouseEvent.MOUSE_RELEASED, 152f, 100f)
    check(engine.strokeController.tool == StrokeTool.TRANSFORM)
    val original = checkNotNull(engine.selectedStroke())
    check(app.esenho.nativeengine.EsenhoNativeBridge.nativePeekUndoToken() == history)
    check(bytes.contentEquals(engine.getRenderBitmap()!!.toImage().getRGB(0, 0, 320, 240, null, 0, 320)))
    assertBarVisible(window, "Barra de seleção")
    captureEditor(window, File("desktop/build/ui-unified-selected-$name.png"))
    suspend fun action(label: String) {
        scrollBarToControl(window, "Barra de seleção", label, rightBoundaryLabel = "Mais ações de seleção")
        clickBarControl(window, label)
    }
    action("Mover, escalar ou girar")
    val before = original.bounds()
    val beforeX = before.centerX(); val beforeY = before.centerY()
    pointer(MouseEvent.MOUSE_PRESSED, beforeX, beforeY)
    pointer(MouseEvent.MOUSE_DRAGGED, beforeX + 20, beforeY + 15)
    pointer(MouseEvent.MOUSE_RELEASED, beforeX + 20, beforeY + 15)
    check(kotlin.math.abs(original.bounds().centerX() - beforeX - 20) < 2)
    val scaleBounds = original.bounds()
    val oldWidth = scaleBounds.width()
    pointer(MouseEvent.MOUSE_PRESSED, scaleBounds.right, scaleBounds.bottom)
    pointer(MouseEvent.MOUSE_DRAGGED, scaleBounds.right + 35, scaleBounds.bottom + 20)
    pointer(MouseEvent.MOUSE_RELEASED, scaleBounds.right + 35, scaleBounds.bottom + 20)
    check(original.bounds().width() > oldWidth + 10)
    captureEditor(window, File("desktop/build/ui-unified-scaled-$name.png"))
    action("Recolorir seleção")
    clickBarControl(window, " #%06X".format(original.appearance!!.color and 0xffffff))
    checkNotNull(barEditableField(window)?.accessibleEditableText).setTextContents("D13B50")
    clickBarControl(window, "Aplicar")
    check(engine.selectedStroke()!!.appearance!!.color == 0xffd13b50.toInt())
    captureEditor(window, File("desktop/build/ui-unified-color-$name.png"))
    clickBarControl(window, "Fechar Cores")
    action("Duplicar seleção")
    check(engine.recordedStrokes().size == 2)
    action("Editar nós")
    check(engine.strokeController.tool == StrokeTool.NODES)
    assertBarVisible(window, "Inserir nó no meio")
    captureEditor(window, File("desktop/build/ui-unified-nodes-$name.png"))
    clickEditor(window, 2, 45)
    action("Aparência da seleção")
    assertBarVisible(window, "Dinâmica desta pincelada")
    captureEditor(window, File("desktop/build/ui-unified-appearance-$name.png"))
    clickEditor(window, 2, 45)
    action("Apagar seleção")
    check(engine.recordedStrokes().size == 1)
    command("brush")
    command("compact")
    clickBarControl(window, "Pincéis e presets")
    command("brushDinamica")
    delay(250)
    clickBarControl(window, "Parâmetros do traço")
    assertBarVisible(window, "Parâmetros do traço")
    captureEditor(window, File("desktop/build/ui-unified-gesture-$name.png"))
    command("compact")
    println("Unified brush UI ($name): brush, long press, move, recolor, duplicate, nodes, appearance and delete passed")
}

private data class BarControl(val owner: Window, val context: AccessibleContext)

private fun barWindows(window: Window): List<Window> = listOf(window) + Window.getWindows().filter {
    it !== window && it.isShowing && generateSequence(it.owner) { owner -> owner.owner }.any { owner -> owner === window }
}

private fun barChildren(component: Component): Sequence<Component> = sequence {
    yield(component)
    if (component is Container) component.components.forEach { yieldAll(barChildren(it)) }
}

/** Compose 1.6.11 incorrectly falls through to an auxiliary child for an unmapped semantic node. */
private fun barAccessibleChild(context: AccessibleContext, index: Int): Accessible? = try {
    context.getAccessibleChild(index)
} catch (failure: IndexOutOfBoundsException) {
    if (failure.stackTrace.none {
            it.className == "androidx.compose.ui.platform.a11y.ComposeAccessible\$ComposeAccessibleComponent" &&
                it.methodName == "getAccessibleChild"
        }) throw failure
    // Not-yet-placed or detached semantic children have no accessible mapping.
    // Treat that child as unavailable; awaitBarControl still requires the actual
    // requested control, and every bounds/alignment assertion runs unchanged.
    null
}

private fun barControl(window: Window, matches: (String) -> Boolean): BarControl? {
    fun find(accessible: Accessible): AccessibleContext? {
        val context = accessible.accessibleContext ?: return null
        if (listOfNotNull(context.accessibleName, context.accessibleDescription).any(matches)) return context
        for (index in 0 until context.accessibleChildrenCount) {
            barAccessibleChild(context, index)?.let(::find)?.let { return it }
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
        for (i in 0 until ctx.accessibleChildrenCount) barAccessibleChild(ctx, i)?.let(::collect)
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
            barAccessibleChild(context, index)?.let(::find)?.let { return it }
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
    clickBarControl(window, "Somente favoritos")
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
    assertUniformBar(window, "Barra de amostras de cor", listOf("Mostrar pincéis favoritos", "Amostras de cor"))
    // The mode button names its next destination. Walk the full cycle from
    // palette colors so each strip and action is checked in its actual mode.
    val recentColorsLabel = if (engine.recentColors.isEmpty()) "Cores recentes" else "Amostras de cor"
    for ((action, strip, next) in listOf(
        Triple("Mostrar pincéis favoritos", "Pincéis favoritos", "Mostrar pincéis recentes"),
        Triple("Mostrar pincéis recentes", "Pincéis recentes", "Mostrar cores recentes"),
        Triple("Mostrar cores recentes", recentColorsLabel, "Mostrar cores favoritas"),
        Triple("Mostrar cores favoritas", "Amostras de cor", "Mostrar pincéis favoritos"),
    )) {
        clickBarControl(window, action)
        assertUniformBar(window, "Barra de amostras de cor", listOf(next, strip))
        check(engine.currentColor == colors.last()) { "Shelf mode change altered the selected color" }
    }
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

/** Selected strokes use the existing selection bar, including on narrow windows. */
private suspend fun assertSelectedContentBar(window: Window) {
    val label = "Barra de seleção"
    val more = "Mais ações de seleção"
    assertUniformBar(window, label, listOf(more))
    val pinnedMore = checkNotNull(compactBarLabelBounds(window, more))
    val bar = checkNotNull(compactBarLabelBounds(window, label))
    check(pinnedMore.maxX >= bar.maxX - 16) { "Selection overflow must stay pinned to the right: $pinnedMore $bar" }
    for (control in listOf("Mover, escalar ou girar", "Editar nós", "Recolorir seleção",
            "Duplicar seleção", "Apagar seleção", "Aparência da seleção", "Deselecionar")) {
        scrollBarToControl(window, label, control, rightBoundaryLabel = more)
        assertUniformBar(window, label, listOf(control, more))
        check(compactBarLabelBounds(window, more) == pinnedMore) { "Selection overflow moved while scrolling" }
    }
}

private fun assertRemovedStrokeUi(window: Window) {
    check(barControl(window) {
        it == "Barra de propriedades da pincelada" || it.contains("barra de pinceladas", true) ||
            it.startsWith("Pinceladas da camada") || it == "Pincelada: Desenhar" || it.startsWith("Pincelada: Formas") ||
            it.contains("guia", true) || it.contains("vetor", true) || it.contains("vector", true)
    } == null) { "Removed stroke bar, panel or duplicate brush is still exposed" }
}

private suspend fun assertUnifiedBrushUi(window: Window) {
    val toolbar = awaitBarControl(window, "Barra de ferramentas")
    fun countBrushActions(context: AccessibleContext): Int {
        if (context.accessibleAction != null &&
            (context.accessibleName == "Pincel" || context.accessibleDescription == "Pincel")) return 1
        return (0 until context.accessibleChildrenCount).sumOf { index ->
            barAccessibleChild(context, index)?.accessibleContext?.let(::countBrushActions) ?: 0
        }
    }
    check(countBrushActions(toolbar.context) == 1) { "Toolbar must expose exactly one brush action" }
    assertRemovedStrokeUi(window)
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

    // Direct editing/correction tools share the ordinary brush toolbar.
    assertUnifiedBrushUi(window)
    assertUniformBar(window, "Barra de ferramentas", listOf(
        "Pincel", "Borracha", "Mover no canvas", "Editar nós no canvas", "Suavizar", "Simplificar",
    ))
    for (tool in listOf("Redesenhar", "Suavização e correção do traço", "Borrar (Smudge)",
        "Mesclar (Blend)", "Balde de Tinta", "Laço Preenchido", "Texto", "Caneta Bézier",
        "Empurrar", "Engrossar", "Afinar", "Cortar", "Unir pontas")) {
        scrollBarToControl(window, "Barra de ferramentas", tool)
        assertBarVisible(window, tool)
    }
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
    check(engine.strokeController.tool == StrokeTool.ELLIPSE)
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
    check(barEditableField(window) != null) { "Brush picker search field missing" }
    clickBarControl(window, "Rápidos")
    assertBarVisible(window, "Completo")

    command("compact")
    delay(250)

    // Canceling the pixel transform preserves its selection. Object recording
    // rejects an active pixel mask, so finish that flow before selecting content.
    engine.clearSelection()
    repeat(11) { engine.addLayer() }
    val selected = engine.addStroke(EditableStroke.rectangle(160f, 120f, 120f, 80f))
    check(engine.selectedStroke()?.id == selected.id) {
        "Selected-content fixture was not recorded: ${engine.strokeObjectsLoadWarning}"
    }
    val targetLayer = engine.layers.last()
    command("managersBar")
    delay(350)
    assertRemovedStrokeUi(window)
    assertSelectedContentBar(window)
    clickBarControl(window, "Opções da interface")
    assertRemovedStrokeUi(window)
    clickEditor(window, 2, 45)
    repeat(2) {
        clickBarControl(window, "Mais ações de seleção")
        for (item in listOf("Bloquear geometria", "Bloquear pincelada", "Continuar desenhando",
                "Antes", "Depois", "Selecionar área", "Voltar a pintar")) {
            assertBarVisible(window, item)
        }
        clickEditor(window, 2, 45)
    }
    command("compact")
    delay(250)
    command("layersBar")
    delay(350)
    assertBarVisible(window, "Camadas · ", prefix = true)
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

    scrollBarToControl(window, "Barra de ferramentas", "Formas:", prefix = true)
    val strokeShapes = listOf("Linha" to StrokeTool.LINE, "Retângulo" to StrokeTool.RECT,
        "Elipse" to StrokeTool.ELLIPSE, "Polígono" to StrokeTool.POLYGON, "Estrela" to StrokeTool.STAR)
    for (shape in strokeShapes) {
        clickBarControl(window, "Formas:", prefix = true)
        clickBarControl(window, shape.first)
        check(engine.strokeController.tool == shape.second) { "Shape ${shape.first} did not activate" }
    }
    scrollBarToControl(window, "Barra de ferramentas", "Pincel")
    clickBarControl(window, "Pincel")
    check(engine.currentTool == ToolMode.BRUSH && engine.strokeController.tool == StrokeTool.NONE)
    assertRemovedStrokeUi(window)
    check(!engine.strokeSnapConfig.snapEnabled) { "Edit snap unexpectedly started enabled" }
    command("compact")
    delay(250)
    clickBarControl(window, "Configurar Grid e Snap")
    for (label in listOf("Grid & Snap", "Encaixar ao desenhar", "Nós e alças grandes", "Mostrar Grid", "Encaixar ao editar")) {
        assertBarVisible(window, label)
    }
    check(!HandleMetrics.largeHandles)
    clickBarControl(window, "Nós e alças grandes")
    check(HandleMetrics.largeHandles) { "Grid popup toggle did not enable large handles" }
    clickBarControl(window, "Nós e alças grandes")
    check(!HandleMetrics.largeHandles) { "Grid popup toggle did not disable large handles" }
    captureEditor(window, File("desktop/build/ui-compact-grid-$name.png"))
    clickBarControl(window, "Mostrar Grid")
    check(engine.strokeSnapConfig.showGrid)
    clickBarControl(window, "Encaixar ao editar")
    check(engine.strokeSnapConfig.snapEnabled)
    for (label in listOf("Passo do Grid", "Subdivisões", "Snap no Grid",
            "Alinhar ao conteúdo", "Snap Angular (15°)", "Tolerância")) {
        assertBarVisible(window, label)
    }
    captureEditor(window, File("desktop/build/ui-compact-grid-expanded-$name.png"))
    clickBarControl(window, "Encaixar ao editar")
    clickBarControl(window, "Mostrar Grid")
    command("compact")
    delay(250)
    captureEditor(window, File("desktop/build/ui-compact-brush-$name.png"))
    exerciseSelectedAppearance(window, name)
    exerciseSelectedGeometry(window, name)
    command("brush")
    println("Desktop compact bars ($name): scrollable tools, exposed controls, top-bar manager popups, scrollable swatches and numeric parameters passed")
}

private suspend fun exerciseSelectedAppearance(window: Window, name: String) {
    val engine = checkNotNull(desktopUiTestCanvas?.engine)
    val command = checkNotNull(desktopUiTestCommand)
    engine.clearSelection()
    val stroke = engine.addStroke(EditableStroke.rectangle(160f, 120f, 180f, 120f))
    command("compact")
    assertSelectedContentBar(window)
    suspend fun appearance() {
        scrollBarToControl(window, "Barra de seleção", "Aparência da seleção",
            rightBoundaryLabel = "Mais ações de seleção")
        clickBarControl(window, "Aparência da seleção")
    }
    appearance()
    clickBarControl(window, StrokeOperation.BRUSH_FILL.label)
    check(engine.selectedStroke()?.applyMode == StrokeOperation.BRUSH_FILL)
    clickBarControl(window, "Padrão de preenchimento")
    clickBarControl(window, BrushFillPattern.CROSSHATCH.label)
    check(engine.selectedStroke()?.fillConfig?.pattern == BrushFillPattern.CROSSHATCH)
    captureEditor(window, File("desktop/build/ui-compact-selection-paint-$name.png"))
    // The operation chips scroll inside the appearance popup on narrow layouts.
    val lens = awaitBarControl(window, StrokeOperation.LENS_FILTER.label)
    val modesScroll = generateSequence(lens.context) { it.accessibleParent?.accessibleContext }.firstNotNullOfOrNull { context ->
        (0 until context.accessibleChildrenCount).firstNotNullOfOrNull { index ->
            barAccessibleChild(context, index)?.accessibleContext?.takeIf {
                it.accessibleRole == AccessibleRole.SCROLL_BAR &&
                    it.accessibleStateSet.contains(AccessibleState.HORIZONTAL)
            }?.accessibleValue
        }
    }
    checkNotNull(modesScroll) { "Appearance modes must expose their horizontal scroll range" }
    check(modesScroll.setCurrentAccessibleValue(modesScroll.maximumAccessibleValue))
    delay(200)
    clickBarControl(window, StrokeOperation.LENS_FILTER.label)
    check(engine.selectedStroke()?.applyMode == StrokeOperation.LENS_FILTER)
    val filter = engine.filterCatalog.take(2).last()
    clickBarControl(window, "Filtro da lente")
    clickBarControl(window, filter.title)
    check(engine.selectedStroke()?.lensConfig?.filterId == filter.id)
    clickBarControl(window, StrokeOperation.SOLID_FILL.label)
    check(engine.selectedStroke()?.applyMode == StrokeOperation.SOLID_FILL)
    clickEditor(window, 2, 45)
    clickBarControl(window, "Mais ações de seleção")
    clickBarControl(window, "Selecionar área")
    check(engine.selectionActive) { "Selected content action did not create a pixel selection" }
    check(engine.editableStrokeObjects.any { it.id == stroke.id }) { "Area selection removed the source stroke" }
    captureEditor(window, File("desktop/build/ui-compact-selection-area-$name.png"))
}

private suspend fun exerciseSelectedGeometry(window: Window, name: String) {
    val engine = checkNotNull(desktopUiTestCanvas?.engine)
    val ctrl = engine.strokeController
    val command = checkNotNull(desktopUiTestCommand)
    val savedStrokes = engine.editableStrokeObjects.toList()
    val savedSelection = engine.selectedEditableStrokes().map { it.id }
    val savedRefineSettings = ctrl.refineSettings
    val appearance = StrokeAppearance.capture(engine)
    fun segment(label: String, x0: Float, x1: Float) = EditableStroke(
        name = label,
        closed = false,
        appearance = appearance,
        nodes = mutableListOf(StrokeNode(x0, 100f, .6f), StrokeNode(x1, 100f, .6f)),
    )
    val first = segment("Primeiro traço aberto com nome comprido", 30f, 110f)
    val second = segment("Segundo traço aberto com nome comprido", 180f, 280f)
    ctrl.onCancel()
    engine.editableStrokeObjects.clear()
    engine.editableStrokeObjects.add(first)
    engine.selectStroke(first.id)
    command("compact")
    scrollBarToControl(window, "Barra de seleção", "Editar nós", rightBoundaryLabel = "Mais ações de seleção")
    clickBarControl(window, "Editar nós")
    check(ctrl.tool == StrokeTool.NODES)
    for (control in listOf("Inserir nó no meio", "Remover nó(s)", "Selecionar todos os nós")) {
        assertBarVisible(window, control)
    }
    clickBarControl(window, "Selecionar todos os nós")
    check(ctrl.selectedNodeIndices.size == first.nodes.size)
    captureEditor(window, File("desktop/build/ui-compact-selection-nodes-$name.png"))

    engine.editableStrokeObjects.add(second)
    engine.selectStroke(first.id)
    engine.selectStroke(second.id, additive = true)
    ctrl.refineSettings = StrokeRefineSettings(mode = StrokeRefineMode.JOIN, radius = 12f)
    command("strokeRefine")
    ctrl.onDown(110f, 100f, 1f, 1f)
    for (step in 1..12) ctrl.onMove(110f + 70f * step / 12f, 100f, 1f)
    ctrl.onUp(180f, 100f, 1f)
    check(ctrl.hasPendingTopology) { "Stroke join fixture did not produce a pending preview" }
    command("strokeRefine")
    for (control in listOf("Confirmar alteração", "Cancelar alteração")) {
        scrollBarToControl(window, "Barra de seleção", control, rightBoundaryLabel = "Mais ações de seleção")
        assertUniformBar(window, "Barra de seleção", listOf(control, "Mais ações de seleção"))
    }
    captureEditor(window, File("desktop/build/ui-compact-selection-join-$name.png"))
    clickBarControl(window, "Cancelar alteração")
    check(!ctrl.hasPendingTopology && engine.editableStrokeObjects.map { it.id } == listOf(first.id, second.id)) {
        "Canceling the selection bar join preview changed the source paths"
    }
    ctrl.onCancel()
    engine.editableStrokeObjects.clear()
    engine.editableStrokeObjects.addAll(savedStrokes)
    engine.selectStroke(savedSelection.firstOrNull())
    savedSelection.drop(1).forEach { engine.selectStroke(it, additive = true) }
    ctrl.refineSettings = savedRefineSettings
    command("brush")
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
    assertBarVisible(window, "Camadas · ", prefix = true)
    assertBarVisible(window, "Barra de parâmetros")
    captureEditor(window, File("desktop/build/ui-compact-popup-layers-$name.png"))
    desktopUiTestCommand?.invoke("compact")
    delay(150)
    check(compactBarFamilyName(window, "Camadas · ") == null) { "Layers popup did not dismiss" }

    desktopUiTestCommand?.invoke("compact")
    delay(200)
}
