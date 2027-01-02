@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class, androidx.compose.ui.InternalComposeUiApi::class)

package app.esenho.desktop

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.platform.PlatformContext
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.scene.ComposeSceneContext
import androidx.compose.ui.scene.MultiLayerComposeScene
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.IntSize
import app.esenho.desktop.platform.*
import app.esenho.nativeengine.*
import app.esenho.ui.*
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.swing.Swing
import org.jetbrains.skia.Surface

/** Real editor composition and pointer routing, with software rendering and no native window. */
internal fun selectedBrushUiTest() {
    System.setProperty("esenho.uiSmoke", "true")
    runBlocking(Dispatchers.Swing) {
        val failures = mutableListOf<Throwable>()
        for (width in listOf(1000, 360)) {
            val context = Context()
            // Each width starts with the same defaults, independently of previous smoke runs.
            File(context.filesDir, "esenho_workspace.json").delete()
            File(context.filesDir, "esenho_session_state.json").delete()
            try {
                SelectedBrushEditor(width, context).use { it.exercise() }
            } catch (failure: Throwable) {
                failure.printStackTrace()
                failures += failure
            }
        }
        check(failures.isEmpty()) { "Headless Compose UI: ${failures.size} width(s) failed; see errors above" }
    }
    println("Headless Compose UI: both widths passed (native windows/Android device remain separate checks)")
}

private class SelectedBrushEditor(private val width: Int, context: Context) : AutoCloseable {
    private val owners = mutableListOf<SemanticsOwner>()
    private val platform = object : PlatformContext by PlatformContext.Empty {
        override val windowInfo = object : WindowInfo {
            override val isWindowFocused = true
            override val containerSize = IntSize(width, 900)
        }
        override val semanticsOwnerListener = object : PlatformContext.SemanticsOwnerListener {
            override fun onSemanticsOwnerAppended(semanticsOwner: SemanticsOwner) { owners.add(semanticsOwner) }
            override fun onSemanticsOwnerRemoved(semanticsOwner: SemanticsOwner) { owners.remove(semanticsOwner) }
            override fun onSemanticsChange(semanticsOwner: SemanticsOwner) {}
            override fun onLayoutChange(semanticsOwner: SemanticsOwner, semanticsNodeId: Int) {}
        }
    }
    private val scene = MultiLayerComposeScene(
        size = IntSize(width, 900), coroutineContext = Dispatchers.Swing,
        composeSceneContext = object : ComposeSceneContext { override val platformContext = platform },
    )
    private val surface = Surface.makeRasterN32Premul(width, 900)
    private val output = File(System.getProperty("esenho.uiOutput", "desktop/build/headless-ui")).apply { mkdirs() }

    init {
        scene.setContent {
            CompositionLocalProvider(LocalContext provides context,
                LocalConfiguration provides Configuration(width, 900)) {
                EsenhoNativeTheme { EsenhoMainScreen(onExport = { error("Unexpected export in UI smoke") }) }
            }
        }
    }

    private suspend fun settle(millis: Long = 200) {
        repeat(3) {
            scene.render(surface.canvas.asComposeCanvas(), System.nanoTime())
            delay(millis / 3)
        }
    }

    private fun nodes(): List<SemanticsNode> {
        fun walk(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::walk)
        return owners.flatMap { walk(it.rootSemanticsNode) }
    }

    private fun labels(node: SemanticsNode): List<String> =
        node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }

    private fun control(label: String): SemanticsNode = nodes().lastOrNull { label in labels(it) }
        ?: error("$width: missing '$label'; exposed=${nodes().flatMap(::labels)}")

    private suspend fun pointer(type: PointerEventType, point: Offset) {
        scene.sendPointerEvent(type, point)
        settle(60)
    }

    private suspend fun click(label: String) {
        val node = control(label)
        check(!node.config.contains(SemanticsProperties.Disabled)) { "$width: disabled '$label'" }
        val bounds = node.boundsInRoot
        check(bounds.width > 0 && bounds.height > 0 && bounds.left >= 0 && bounds.right <= width &&
            bounds.top >= 0 && bounds.bottom <= 900) {
            capture("clipped-control")
            "$width: clipped '$label': $bounds"
        }
        pointer(PointerEventType.Press, bounds.center)
        pointer(PointerEventType.Release, bounds.center)
        settle()
    }

    private suspend fun selectionAction(label: String) {
        repeat(30) {
            val node = control(label)
            val bounds = node.boundsInRoot
            val more = control("Mais ações de seleção").boundsInRoot
            if (bounds.width >= node.size.width && bounds.left >= 0 && bounds.right <= more.left) {
                click(label)
                return
            }
            val bar = control("Barra de seleção")
            val scroll = (listOf(bar) + descendants(bar)).firstOrNull {
                it.config.contains(SemanticsActions.ScrollBy)
            } ?: error("$width: selection bar has no scroll action")
            val step = if (node.positionInRoot.x < 0) -100f else 100f
            check(scroll.config[SemanticsActions.ScrollBy].action?.invoke(step, 0f) == true)
            settle()
        }
        error("$width: could not reveal selection action '$label'")
    }

    private suspend fun mainTool(label: String) {
        val bar = control("Barra de ferramentas")
        check(descendants(bar).any { label in labels(it) }) { "$width: '$label' is outside the main toolbar" }
        repeat(30) {
            val node = control(label)
            val bounds = node.boundsInRoot
            if (bounds.width >= node.size.width && bounds.left >= 0 && bounds.right <= width) {
                click(label)
                return
            }
            val scroll = descendants(bar).first { it.config.contains(SemanticsActions.ScrollBy) }
            check(scroll.config[SemanticsActions.ScrollBy].action?.invoke(
                if (node.positionInRoot.x < 0) -100f else 100f, 0f) == true)
            settle()
        }
        error("$width: could not reveal main tool '$label'")
    }

    private fun descendants(node: SemanticsNode): List<SemanticsNode> =
        node.children.flatMap { listOf(it) + descendants(it) }

    private fun capture(name: String) {
        scene.render(surface.canvas.asComposeCanvas(), System.nanoTime())
        surface.makeImageSnapshot().use { image -> image.encodeToData()!!.use {
            File(output, "$name-$width.png").writeBytes(it.bytes)
        } }
        println("Headless Compose capture: $name-$width.png")
    }

    suspend fun exercise() {
        settle(1000)
        val view = checkNotNull(desktopUiTestCanvas)
        val engine = checkNotNull(view.engine)
        val command = checkNotNull(desktopUiTestCommand)
        engine.createDocument(320, 240)
        engine.selectPreset(engine.presetCatalog.take(6).last())
        command("brush"); command("compact")
        settle()
        command("resetView")
        settle()
        check(nodes().count { "Pincel" in labels(it) && it.config.contains(SemanticsActions.OnClick) } == 1)
        check(nodes().flatMap(::labels).none { it == "Barra de propriedades da pincelada" || it.startsWith("Pincelada:") })
        capture("brush")
        // Local modes exist only inside Refino local; paint tools precede vector editing.
        val toolbar = descendants(control("Barra de ferramentas"))
        check(toolbar.flatMap(::labels).none { label -> StrokeRefineMode.entries.any { it.label == label } })
        val order = toolbar.flatMap(::labels)
        check(order.indexOf(ToolMode.SMUDGE.displayName) < order.indexOf("Mover no canvas"))
        check(order.indexOf(ToolMode.BLEND.displayName) < order.indexOf("Editar nós no canvas"))
        mainTool("Refino local")
        for (mode in StrokeRefineMode.entries) {
            click(mode.label)
            check(engine.strokeController.tool == StrokeTool.REFINE && engine.strokeController.refineSettings.mode == mode)
        }
        capture("local-refinement")
        pointer(PointerEventType.Press, Offset(width - 2f, 45f))
        pointer(PointerEventType.Release, Offset(width - 2f, 45f))
        mainTool("Editar nós no canvas")
        check(engine.strokeController.tool == StrokeTool.NODES)
        mainTool("Mover no canvas")
        check(engine.strokeController.tool == StrokeTool.TRANSFORM)
        mainTool("Pincel")
        check(engine.strokeController.tool == StrokeTool.NONE)
        mainTool("Suavização e correção do traço")
        control("Estabilizador")
        control("Suavização final")
        capture("toolbar-smoothing")
        pointer(PointerEventType.Press, Offset(width - 2f, 45f))
        pointer(PointerEventType.Release, Offset(width - 2f, 45f))
        click("Opções da interface")
        capture("interface")
        pointer(PointerEventType.Press, Offset(width - 2f, 45f))
        pointer(PointerEventType.Release, Offset(width - 2f, 45f))
        engine.currentColor = 0xff185399.toInt()
        engine.brushSize = 12f
        suspend fun documentPointer(type: PointerEventType, x: Float, y: Float) {
            val p = floatArrayOf(x, y).also(view.transformMatrix::mapPoints)
            check(p[0] in 0f..view.width.toFloat() && p[1] in 0f..view.height.toFloat())
            pointer(type, Offset(view.editorBounds.left + p[0], view.editorBounds.top + p[1]))
        }
        documentPointer(PointerEventType.Press, 80f, 70f)
        for (i in 1..12) documentPointer(PointerEventType.Move, 80f + i * 12, 70f + i * 5)
        documentPointer(PointerEventType.Release, 224f, 130f)
        check(engine.recordedStrokes().size == 1) { capture("draw-failure"); "$width: expected one stroke, got ${engine.recordedStrokes()}, tool=${engine.currentTool}, controller=${engine.strokeController.tool}" }
        val token = EsenhoNativeBridge.nativePeekUndoToken()
        fun pixels() = engine.getRenderBitmap()!!.toImage().getRGB(0, 0, 320, 240, null, 0, 320)
        val beforePick = pixels()
        documentPointer(PointerEventType.Press, 152f, 100f)
        settle(700)
        documentPointer(PointerEventType.Release, 152f, 100f)
        check(engine.strokeController.tool == StrokeTool.TRANSFORM)
        check(EsenhoNativeBridge.nativePeekUndoToken() == token && pixels().contentEquals(beforePick))
        var original = checkNotNull(engine.selectedStroke())
        check(engine.selectedStrokeBounds == null) { "Stale recorded-stroke rectangle survived object selection" }
        fun canvasPixels(name: String): IntArray {
            val image = java.awt.image.BufferedImage(view.width, view.height, java.awt.image.BufferedImage.TYPE_INT_ARGB)
            val graphics = image.createGraphics()
            try { view.drawTo(graphics) } finally { graphics.dispose() }
            javax.imageio.ImageIO.write(image, "png", File(output, "$name-canvas-$width.png"))
            return image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
        }
        val selectedCanvas = canvasPixels("selected")
        capture("selected")
        engine.strokeController.showAuxiliaries = false
        view.invalidate(); settle()
        capture("selection-hidden")
        val hiddenCanvas = canvasPixels("selection-hidden")
        check(!selectedCanvas.contentEquals(hiddenCanvas)) { "Selection handles were not visible" }
        check(pixels().contentEquals(beforePick))
        engine.strokeController.showAuxiliaries = true
        val selectedId = original.id
        engine.selectStroke(null)
        check(canvasPixels("deselected").contentEquals(hiddenCanvas)) { "Selection overlay persisted after deselection" }
        view.invalidate(); settle()
        check(engine.selectedStrokeBounds == null && engine.selectedStrokeSamples == null && engine.selectedStrokeIds.isEmpty())
        check(pixels().contentEquals(beforePick))
        capture("deselected")
        engine.selectStroke(selectedId)
        view.invalidate(); settle()
        val priorPixels = pixels()
        engine.brushSize = 25f
        command("compact"); settle()
        check(engine.selectedStroke()!!.appearance!!.params[1] == 25)
        check(!pixels().contentEquals(priorPixels))
        capture("selected-brush-edited")
        mainTool("Mover no canvas")
        original = checkNotNull(engine.selectedStroke())
        val bounds = app.esenho.desktop.graphics.RectF(original.bounds())
        documentPointer(PointerEventType.Press, bounds.centerX(), bounds.centerY())
        documentPointer(PointerEventType.Move, bounds.centerX() + 20, bounds.centerY() + 15)
        documentPointer(PointerEventType.Release, bounds.centerX() + 20, bounds.centerY() + 15)
        original = checkNotNull(engine.selectedStroke())
        check(kotlin.math.abs(original.bounds().centerX() - bounds.centerX() - 20) < 2) {
            "$width: move failed: before=${bounds.centerX()},${bounds.centerY()}, after=${original.bounds().centerX()},${original.bounds().centerY()}"
        }
        val scale = app.esenho.desktop.graphics.RectF(original.bounds())
        documentPointer(PointerEventType.Press, scale.right, scale.bottom)
        documentPointer(PointerEventType.Move, scale.right + 35, scale.bottom + 20)
        documentPointer(PointerEventType.Release, scale.right + 35, scale.bottom + 20)
        original = checkNotNull(engine.selectedStroke())
        check(original.bounds().width() > scale.width() + 10)
        capture("scaled")
        selectionAction("Recolorir seleção")
        click(" #%06X".format(original.appearance!!.color and 0xffffff))
        val field = nodes().single { it.config.contains(SemanticsActions.SetText) }
        check(field.config[SemanticsActions.SetText].action!!.invoke(AnnotatedString("D13B50")))
        settle()
        click("Aplicar")
        check(engine.selectedStroke()!!.appearance!!.color == 0xffd13b50.toInt())
        capture("color")
        click("Fechar Cores")
        selectionAction("Duplicar seleção")
        check(engine.recordedStrokes().size == 2)
        mainTool("Editar nós no canvas")
        check(engine.strokeController.tool == StrokeTool.NODES)
        capture("nodes")
        selectionAction("Aparência da seleção")
        control("Dinâmica desta pincelada")
        capture("appearance")
        pointer(PointerEventType.Press, Offset(width - 2f, 45f))
        pointer(PointerEventType.Release, Offset(width - 2f, 45f))
        selectionAction("Apagar seleção")
        check(engine.recordedStrokes().size == 1)
        val afterDelete = pixels()
        command("undo"); settle()
        check(engine.recordedStrokes().size == 2)
        command("redo"); settle()
        check(engine.recordedStrokes().size == 1 && pixels().contentEquals(afterDelete))
        val project = File(output, "workflow-$width.esenho")
        fun documentSnapshot(name: String): IntArray {
            val bitmap = checkNotNull(engine.getRenderBitmap())
            File(output, "$name-display-$width.png").outputStream().use {
                bitmap.compress(app.esenho.desktop.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
            val activeLayer = EsenhoNativeBridge.nativeLayerGetActive()
            engine.layers.forEachIndexed { index, layer ->
                val copy = app.esenho.desktop.graphics.Bitmap(engine.width, engine.height)
                try {
                    check(EsenhoNativeBridge.nativeLayerGetBitmap(layer.id, copy))
                    File(output, "$name-layer-$index-$width.png").outputStream().use {
                        copy.compress(app.esenho.desktop.graphics.Bitmap.CompressFormat.PNG, 100, it)
                    }
                    // Bitmap conversion premultiplies RGB and can hide changes in straight RGBA.
                    // Opt in to reading native pixels directly when diagnosing a reopen failure.
                    if (java.lang.Boolean.getBoolean("esenho.uiPixelDiagnostics")) {
                        EsenhoNativeBridge.nativeLayerSelect(layer.id)
                        try {
                            java.io.DataOutputStream(File(output, "$name-layer-$index-$width.argb").outputStream().buffered()).use { raw ->
                                for (y in 0 until engine.height) for (x in 0 until engine.width) {
                                    raw.writeInt(EsenhoNativeBridge.nativePickColor(x, y, 0))
                                }
                            }
                        } finally { EsenhoNativeBridge.nativeLayerSelect(activeLayer) }
                    }
                } finally { copy.recycle() }
            }
            return pixels()
        }
        documentSnapshot("before-save")
        val json = engine.editableStrokeObjects.map { it.toJson().toString() }
        File(output, "before-reopen-$width.json").writeText(json.joinToString(",", "[", "]"))
        project.outputStream().use { EsenhoProjectIO.save(engine, it) }
        check(documentSnapshot("after-save").contentEquals(afterDelete)) { "$width: saving changed pixels" }
        engine.createDocument(64, 64)
        project.inputStream().use { EsenhoProjectIO.load(engine, it) }
        check(engine.width == 320 && engine.height == 240)
        val reopened = engine.editableStrokeObjects.map { it.toJson().toString() }
        File(output, "after-reopen-$width.json").writeText(reopened.joinToString(",", "[", "]"))
        check(reopened == json) { "$width: stroke metadata changed on reopen (before/after JSON saved)" }
        val reopenedPixels = documentSnapshot("after-reopen")
        val changedPixels = reopenedPixels.indices.count { reopenedPixels[it] != afterDelete[it] }
        check(changedPixels == 0) { "$width: $changedPixels pixels changed on reopen; see before-save/after-save/after-reopen images" }
        command("brush"); command("compact"); command("resetView")
        settle()
        capture("reopened")
        command("exportDialog")
        settle()
        click("200%")
        control("640 × 480 px · ${engine.layers.size} camadas")
        capture("export-scaled")
        click("Timelapse")
        click("12 fps")
        click("30 quadros")
        capture("export-timelapse")
        // The compact dialog scrolls; every action remains reachable at 360 px.
        repeat(8) {
            val button = control("Exportar ZIP")
            if (button.boundsInRoot.bottom > 870 || button.boundsInRoot.height < button.size.height) {
                nodes().lastOrNull { it.config.contains(SemanticsActions.ScrollBy) }
                    ?.config?.get(SemanticsActions.ScrollBy)?.action?.invoke(0f, 180f)
                settle()
            }
        }
        capture("export-timelapse-action")
        val action = control("Exportar ZIP")
        check(action.boundsInRoot.height > 0 && action.boundsInRoot.bottom <= 900)
        check(!action.config.contains(SemanticsProperties.Disabled))
        command("dismissDialogs")
        settle()
        println("Headless Compose UI ($width): draw, pick without ink, move, scale, color, duplicate, nodes, appearance, delete, undo/redo and save/reopen passed")
    }

    override fun close() { scene.close(); surface.close() }
}

object SelectedBrushUiTestRunner {
@JvmStatic fun main(args: Array<String>) {
    System.setProperty("java.awt.headless", "true")
    Thread.setDefaultUncaughtExceptionHandler { _, failure -> failure.printStackTrace(); kotlin.system.exitProcess(1) }
    selectedBrushUiTest()
    kotlin.system.exitProcess(0)
}
}
