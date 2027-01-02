package app.esenho.desktop

import androidx.compose.runtime.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import app.esenho.desktop.platform.*
import app.esenho.ui.*
import java.io.File
import javax.swing.JFileChooser
import javax.swing.JOptionPane

private fun runCliScript(args: Array<String>) {
    var scriptPath: String? = null
    var evalCode: String? = null
    var width = 1080
    var height = 1920
    var timeoutMs = 120_000L
    var i = 0
    while (i < args.size) {
        when (args[i]) {
            "--script" -> {
                scriptPath = args.getOrNull(++i)
                if (scriptPath.isNullOrBlank()) {
                    System.err.println("Uso: --script <arquivo.js> [--width N] [--height N] [--timeout MS]")
                    kotlin.system.exitProcess(2)
                }
            }
            "--eval" -> {
                evalCode = args.getOrNull(++i)
                if (evalCode == null) {
                    System.err.println("Uso: --eval <codigo.js> [--width N] [--height N] [--timeout MS]")
                    kotlin.system.exitProcess(2)
                }
            }
            "--width" -> {
                width = args.getOrNull(++i)?.toIntOrNull()?.coerceAtLeast(1) ?: run {
                    System.err.println("Valor inválido para --width")
                    kotlin.system.exitProcess(2)
                }
            }
            "--height" -> {
                height = args.getOrNull(++i)?.toIntOrNull()?.coerceAtLeast(1) ?: run {
                    System.err.println("Valor inválido para --height")
                    kotlin.system.exitProcess(2)
                }
            }
            "--timeout" -> {
                timeoutMs = args.getOrNull(++i)?.toLongOrNull()?.takeIf { it > 0L } ?: run {
                    System.err.println("Valor inválido para --timeout")
                    kotlin.system.exitProcess(2)
                }
            }
        }
        i++
    }
    if (scriptPath != null && evalCode != null) {
        System.err.println("Use apenas --script ou --eval, não os dois juntos.")
        kotlin.system.exitProcess(2)
    }
    val source = if (scriptPath != null) {
        val file = File(scriptPath)
        if (!file.isFile) {
            System.err.println("Script não encontrado: $scriptPath")
            kotlin.system.exitProcess(2)
        }
        file.readText(Charsets.UTF_8)
    } else {
        evalCode.orEmpty()
    }
    val engine = app.esenho.nativeengine.EsenhoEngine(Context(), width, height)
    val result = app.esenho.scripting.EsenhoScriptEngine.execute(engine, source, timeoutMs = timeoutMs)
    if (!result.ok) {
        System.err.println(result.error ?: "Erro ao executar script")
        kotlin.system.exitProcess(1)
    }
    result.outputJson?.let { println(it) }
    kotlin.system.exitProcess(0)
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
fun main(args: Array<String>) {
    if (args.contains("--headless-ui-test")) {
        System.setProperty("java.awt.headless", "true")
        Thread.setDefaultUncaughtExceptionHandler { _, failure ->
            failure.printStackTrace()
            kotlin.system.exitProcess(1)
        }
        headlessUiTest()
        kotlin.system.exitProcess(0)
    }
    if (args.contains("--script") || args.contains("--eval")) {
        System.setProperty("java.awt.headless", "true")
        runCliScript(args)
        return
    }
    val automated = args.any { it in setOf("--smoke-test", "--ui-smoke-test", "--stroke-ui-test", "--shelf-test", "--compact-bars-test", "--stroke-menu-test", "--node-insertion-test", "--stroke-drag-benchmark") }
    if (automated) Thread.setDefaultUncaughtExceptionHandler { _, failure ->
        failure.printStackTrace()
        kotlin.system.exitProcess(1)
    }
    if (args.contains("--node-insertion-test")) {
        strokeNodeInsertionTest(Context())
        kotlin.system.exitProcess(0)
    }
    if (args.contains("--stroke-drag-benchmark")) {
        strokeDragBenchmark(Context())
        kotlin.system.exitProcess(0)
    }
    if (args.contains("--smoke-test")) {
        smokeTest()
        kotlin.system.exitProcess(0)
    }
    val strokeTest = args.contains("--stroke-ui-test")
    val strokeMenuTest = args.contains("--stroke-menu-test")
    val compactBarsTest = args.contains("--compact-bars-test")
    val uiTest = args.contains("--ui-smoke-test") || args.contains("--shelf-test") || strokeTest || compactBarsTest || strokeMenuTest
    System.setProperty("esenho.uiSmoke", uiTest.toString())
    if (uiTest && !strokeTest) {
        // Every run starts from the compact default layout, not from the previous test leftovers.
        File(Context().filesDir, "esenho_workspace.json").delete()
        File(Context().filesDir, "esenho_session_state.json").delete()
    }
    application {
        val state = rememberWindowState(width = 1440.dp, height = 960.dp)
        val defaultErrors = LocalWindowExceptionHandlerFactory.current
        val errors = remember {
            object : WindowExceptionHandlerFactory {
                override fun exceptionHandler(window: java.awt.Window) =
                    object : WindowExceptionHandler {
                        override fun onException(throwable: Throwable) {
                            throwable.printStackTrace()
                            if (uiTest)
                                kotlin.system.exitProcess(1)
                            defaultErrors.exceptionHandler(window).onException(throwable)
                        }
                    }
            }
        }
        CompositionLocalProvider(LocalWindowExceptionHandlerFactory provides errors) {
            Window(onCloseRequest = ::exitApplication, title = "Esenho", state = state) {
                if (strokeMenuTest) {
                    LaunchedEffect(Unit) {
                        kotlinx.coroutines.delay(3000)
                        for (width in listOf(1000, 360)) {
                            state.size = androidx.compose.ui.unit.DpSize(width.dp, 900.dp)
                            kotlinx.coroutines.delay(700)
                            exerciseStrokeMenu(window, width.toString())
                        }
                        exitApplication()
                    }
                } else if (compactBarsTest) {
                    LaunchedEffect(Unit) {
                        kotlinx.coroutines.delay(3000)
                        state.size = androidx.compose.ui.unit.DpSize(1000.dp, 900.dp)
                        kotlinx.coroutines.delay(700)
                        exerciseCompactBars(window, "wide")
                        state.size = androidx.compose.ui.unit.DpSize(360.dp, 900.dp)
                        kotlinx.coroutines.delay(700)
                        exerciseCompactBars(window, "narrow")
                        exitApplication()
                    }
                } else if (strokeTest) {
                    LaunchedEffect(Unit) {
                        kotlinx.coroutines.delay(3000)
                        exerciseStrokeBrush(window)
                        exerciseStrokePopupSections(window, "wide")
                        exerciseStrokeRefinement(window, "wide")
                        exerciseStrokeWidth(window, "wide")
                        exerciseStrokePush(window, "wide")
                        exerciseStrokeRedraw(window, "wide")
                        exerciseStrokeTopology(window, "wide")
                        exerciseStrokePicking(window, "wide")
                        exerciseStrokeDailyActions(window, "wide")
                        exerciseStrokeSelectionAppearance(window, "wide")
                        exerciseStrokeBehaviorPresets(window, "wide")
                        state.size = androidx.compose.ui.unit.DpSize(560.dp, 900.dp)
                        kotlinx.coroutines.delay(900)
                        exerciseStrokePopup(window, "narrow")
                        exerciseStrokePopupSections(window, "narrow")
                        exerciseStrokeRefinement(window, "narrow")
                        exerciseStrokeWidth(window, "narrow")
                        exerciseStrokePush(window, "narrow")
                        exerciseStrokeRedraw(window, "narrow")
                        exerciseStrokeTopology(window, "narrow")
                        exerciseStrokePicking(window, "narrow")
                        exerciseStrokeDailyActions(window, "narrow")
                        exerciseStrokeSelectionAppearance(window, "narrow")
                        exerciseStrokeBehaviorPresets(window, "narrow")
                        state.size = androidx.compose.ui.unit.DpSize(560.dp, 520.dp)
                        kotlinx.coroutines.delay(900)
                        exerciseStrokePopupSections(window, "short")
                        exitApplication()
                    }
                } else if (args.contains("--shelf-test")) {
                    LaunchedEffect(Unit) {
                        kotlinx.coroutines.delay(3000)
                        exerciseBrushShelf(window)
                        exitApplication()
                    }
                } else if (args.contains("--ui-smoke-test")) {
                    LaunchedEffect(Unit) {
                        kotlinx.coroutines.delay(3000)
                        exerciseDesktopCanvas(window)
                        exerciseWheelZoomMapping()
                        exerciseBrushShelf(window)
                        captureEditor(window, File("desktop/build/ui-smoke.png"))
                        exerciseProjectMenu(window)
                        for (panel in listOf("layers", "timeline", "scripts", "filters")) {
                            checkNotNull(desktopUiTestCommand)(panel)
                            kotlinx.coroutines.delay(500)
                            captureEditor(window, File("desktop/build/ui-$panel.png"))
                            checkNotNull(desktopUiTestCommand)("compact")
                            kotlinx.coroutines.delay(300)
                        }
                        for ((command, name) in
                            listOf(
                                "quickParams" to "ui-quick-params",
                                "brushes" to "ui-brushes",
                                "brushProperties" to "ui-brush-properties",
                                "color" to "ui-color",
                            )) {
                            checkNotNull(desktopUiTestCommand)(command)
                            kotlinx.coroutines.delay(500)
                            captureEditor(window, File("desktop/build/$name.png"))
                            checkNotNull(desktopUiTestCommand)("compact")
                            kotlinx.coroutines.delay(300)
                        }
                        for ((command, name) in
                            listOf(
                                "transform" to "ui-transform-bar",
                                "layersBar" to "ui-layers-bar",
                            )) {
                            checkNotNull(desktopUiTestCommand)(command)
                            kotlinx.coroutines.delay(500)
                            captureEditor(window, File("desktop/build/$name.png"))
                        }
                        // Layer management must survive duplicate, reorder and merge.
                        checkNotNull(desktopUiTestCommand)("layersSelfTest")
                        kotlinx.coroutines.delay(400)
                        captureEditor(window, File("desktop/build/ui-layers-after-ops.png"))
                        println("Desktop UI: layer duplicate, reorder and merge OK")
                        checkNotNull(desktopUiTestCommand)("layerDuplicate")
                        kotlinx.coroutines.delay(200)
                        checkNotNull(desktopUiTestCommand)("layerDuplicate")
                        kotlinx.coroutines.delay(300)
                        exerciseLayerReordering(window)
                        checkNotNull(desktopUiTestCommand)("compact")
                        kotlinx.coroutines.delay(300)
                        for ((command, name) in
                            listOf(
                                "brushBasico" to "ui-brush-basic",
                                "brushForma" to "ui-brush-shape",
                                "brushDinamica" to "ui-brush-dynamics",
                                "brushTextura" to "ui-brush-texture",
                                "brushTinta" to "ui-brush-paint",
                                "brushCurvas" to "ui-brush-curves",
                            )) {
                            checkNotNull(desktopUiTestCommand)(command)
                            kotlinx.coroutines.delay(500)
                            captureEditor(window, File("desktop/build/$name.png"))
                        }
                        exerciseBrushSliderScroll(window)
                        // Each shelf strip hides on its own. No divider between them.
                        for ((command, name) in
                            listOf(
                                "swatchesOnly" to "ui-shelf-swatches",
                                "brushesOnly" to "ui-shelf-brushes",
                                "shelfHidden" to "ui-shelf-hidden",
                            )) {
                            checkNotNull(desktopUiTestCommand)(command)
                            kotlinx.coroutines.delay(400)
                            captureEditor(window, File("desktop/build/$name.png"))
                        }
                        // Vertical layout: the bottom panel owns the bottom edge and
                        // covers the bar stack instead of shrinking above it.
                        state.size = androidx.compose.ui.unit.DpSize(560.dp, 900.dp)
                        kotlinx.coroutines.delay(900)
                        checkNotNull(desktopUiTestCommand)("shelfShow")
                        kotlinx.coroutines.delay(300)
                        captureEditor(window, File("desktop/build/ui-vertical-bars.png"))
                        checkNotNull(desktopUiTestCommand)("brushes")
                        kotlinx.coroutines.delay(700)
                        captureEditor(window, File("desktop/build/ui-vertical-panel.png"))
                        checkNotNull(desktopUiTestCommand)("compact")
                        state.size = androidx.compose.ui.unit.DpSize(1440.dp, 960.dp)
                        kotlinx.coroutines.delay(900)
                        checkNotNull(desktopUiTestCommand)("selectionBar")
                        kotlinx.coroutines.delay(500)
                        captureEditor(window, File("desktop/build/ui-selection-bar.png"))
                        checkNotNull(desktopUiTestCommand)("pinnedParams")
                        kotlinx.coroutines.delay(500)
                        captureEditor(window, File("desktop/build/ui-pinned-params.png"))
                        checkNotNull(desktopUiTestCommand)("newProject")
                        kotlinx.coroutines.delay(500)
                        captureEditor(window, File("desktop/build/ui-new-dialog.png"))
                        checkNotNull(desktopUiTestCommand)("dismissDialogs")
                        kotlinx.coroutines.delay(300)
                        checkNotNull(desktopUiTestCommand)("exportDialog")
                        kotlinx.coroutines.delay(500)
                        captureEditor(window, File("desktop/build/ui-export-dialog.png"))
                        checkNotNull(desktopUiTestCommand)("dismissDialogs")
                        kotlinx.coroutines.delay(300)
                        exerciseThemes(window)
                        for ((width, name) in listOf(1000 to "wide", 360 to "narrow")) {
                            state.size = androidx.compose.ui.unit.DpSize(width.dp, 900.dp)
                            kotlinx.coroutines.delay(700)
                            exerciseCompactBars(window, name)
                            exerciseStrokeMenu(window, name)
                        }
                        exitApplication()
                    }
                }
                val context = remember { Context() }
                CompositionLocalProvider(
                    LocalContext provides context,
                    LocalDesktopWindow provides window,
                    LocalConfiguration provides
                        Configuration(
                            state.size.width.value.toInt(),
                            state.size.height.value.toInt(),
                        ),
                ) {
                    EsenhoNativeTheme(
                        onThemeChanged = { theme ->
                            window.background = java.awt.Color(theme.colors.background)
                        }
                    ) { EsenhoMainScreen(onExport = ::export) }
                }
            }
        }
    }
}

private fun export(request: NativeExportRequest) {
    val extension = request.format.name.lowercase().let { if (it == "jpeg") "jpg" else if (it == "timelapse") "zip" else it }
    val chooser =
        JFileChooser().apply {
            selectedFile = File("esenho_${System.currentTimeMillis()}.$extension")
        }
    if (chooser.showSaveDialog(null) != JFileChooser.APPROVE_OPTION) {
        request.bitmap?.recycle(); request.archive?.delete()
        return
    }
    val file = chooser.selectedFile
    if (
        file.exists() &&
            JOptionPane.showConfirmDialog(
                null,
                "Substituir ${file.name}?",
                "Esenho",
                JOptionPane.YES_NO_OPTION,
            ) != JOptionPane.YES_OPTION
    ) {
        request.bitmap?.recycle(); request.archive?.delete()
        return
    }
    val isSvg = request.format == NativeExportRequest.Format.SVG
    // The live composite belongs to the editor. The encoder owns this snapshot.
    val snapshot =
        if (isSvg || request.archive != null) request
        else request.copy(
            bitmap =
                request.bitmap?.copy(app.esenho.desktop.graphics.Bitmap.Config.ARGB_8888, false)
        )
    if (snapshot !== request) request.bitmap?.recycle()
    Thread(
            {
                try {
                    file.outputStream().use {
                        if (isSvg) {
                            val svg = checkNotNull(snapshot.svgContent) { "Conteúdo SVG vazio" }
                            it.write(svg.toByteArray(Charsets.UTF_8))
                        } else if (snapshot.archive != null) {
                            snapshot.archive.inputStream().use { input -> input.copyTo(it) }
                        } else {
                            check(
                                snapshot.bitmap!!.compress(
                                    app.esenho.desktop.graphics.Bitmap.CompressFormat.valueOf(
                                        snapshot.format.name
                                    ),
                                    95,
                                    it,
                                )
                            ) {
                                "Falha ao exportar imagem"
                            }
                        }
                    }
                    javax.swing.SwingUtilities.invokeLater {
                        Toast.makeText(
                                Context(),
                                "Arquivo exportado: ${file.name}",
                                Toast.LENGTH_SHORT,
                            )
                            .show()
                    }
                } catch (failure: Exception) {
                    javax.swing.SwingUtilities.invokeLater {
                        JOptionPane.showMessageDialog(
                            null,
                            failure.message,
                            "Falha ao exportar",
                            JOptionPane.ERROR_MESSAGE,
                        )
                    }
                } finally {
                    snapshot.bitmap?.recycle()
                    snapshot.archive?.delete()
                }
            },
            "Esenho-Export",
        )
        .start()
}
