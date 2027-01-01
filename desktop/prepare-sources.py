#!/usr/bin/env python3
"""Adapt Android editor sources for the JVM without maintaining a second editor."""
from pathlib import Path
import re, shutil, json
root = Path(__file__).resolve().parent.parent
out = root / 'desktop/build/generated/editor'
if out.exists(): shutil.rmtree(out)
base = root / 'android/app/src/main/java'
for src in base.rglob('*'):
    if src.suffix not in ('.kt', '.java') or src.name in ('WebmWriter.kt', 'VectorFont.kt', 'CanvasHost.kt'): continue
    text = src.read_text()
    if src.name == 'NativePainterActivity.kt':
        start = text.index('@Composable\nfun EsenhoNativeTheme')
        imports = text[:text.index('class NativePainterActivity')]
        imports = '\n'.join(line for line in imports.splitlines() if not any(x in line for x in ('ContentValues','android.os.Build','android.os.Bundle','android.os.Environment','MediaStore','ComponentActivity','setContent','WindowCompat','androidx.lifecycle','LocalLifecycleOwner')))
        text = imports + '\n' + text[start:]
        a = text.index('    val lifecycleOwner =')
        b = text.index('    val saveProjectLauncher =', a)
        text = text[:a] + '    DisposableEffect(Unit) { onDispose {} }\n\n' + text[b:]
    text = text.replace('import androidx.compose.ui.res.vectorResource', '')
    text = text.replace('import androidx.compose.ui.res.painterResource', 'import androidx.compose.ui.graphics.vector.rememberVectorPainter')
    text = text.replace('import androidx.compose.ui.graphics.asComposePath', 'import app.esenho.desktop.graphics.asComposePath')
    text = text.replace('import androidx.compose.ui.graphics.asImageBitmap', 'import app.esenho.desktop.graphics.asImageBitmap')
    text = text.replace('ImageVector.vectorResource(R.drawable.ic_eraser)', 'app.esenho.desktop.DesktopIcons.Eraser')
    text = text.replace('painterResource(R.drawable.ic_eraser)', 'rememberVectorPainter(app.esenho.desktop.DesktopIcons.Eraser)')
    text = text.replace('ImageVector.vectorResource(R.drawable.ic_esenho_logo)', 'app.esenho.desktop.DesktopIcons.EsenhoLogo')
    text = text.replace('System.loadLibrary("esenho_core")', 'app.esenho.desktop.NativeLibraries.load("esenho_core")')
    text = text.replace('System.loadLibrary("esenho_script")', 'app.esenho.desktop.NativeLibraries.load("esenho_script")')
    text = text.replace('path.startsWith("content://")', '(path.startsWith("content://") || path.startsWith("file:"))')
    if src.name == 'NativePainterActivity.kt':
        text = text.replace('    @Composable\n    fun ColorPopupAnchor(expanded: Boolean)', """    app.esenho.desktop.DesktopShortcuts(canvasViewRef) { command ->
        when(command) {
            "save" -> saveProjectLauncher.launch("projeto.esenho")
            "open" -> openProjectLauncher.launch(arrayOf("application/x-esenho", "application/octet-stream"))
            "new" -> showNewProjectDialog = true
            "export" -> showExportDialog = true
            "undo" -> { engine.undo(); refreshState() }
            "redo" -> { engine.redo(); refreshState() }
            "toggleTools" -> { toggleTools() }
            "color" -> {
                openPopup(WorkspacePopup.COLOR)
                refreshState(false)
            }
            "layers" -> openPopup(WorkspacePopup.LAYERS)
            "trajectoryBrush" -> {
                engine.vectorTrajectoryController.tool = VectorTrajectoryTool.DRAW
                if (autoClosePanels) activePopups = emptySet()
                showTrajectoriesBar(true)
                refreshState(false)
            }
            "trajectoryRefine" -> {
                engine.vectorTrajectoryController.tool = VectorTrajectoryTool.REFINE
                if (autoClosePanels) activePopups = emptySet()
                showTrajectoriesBar(true)
                refreshState(false)
            }
            "layersBar" -> {
                openPopup(WorkspacePopup.LAYERS)
                refreshState(false)
            }
            "managersBar" -> {
                if (autoClosePanels) {
                    activePopups = emptySet()
                    quickSlidersOpen = false
                }
                showTrajectoriesBar(true)
                refreshState(false)
            }
            "selectionBar" -> {
                if (autoClosePanels) activePopups = emptySet()
                selectionBarVisible = true
                engine.selectAll()
                refreshState(false)
            }
            "pinnedParams" -> {
                if (autoClosePanels) {
                    activePopups = emptySet()
                    selectionBarVisible = false
                    quickSlidersOpen = false
                }
                val pinned = sideSliderSettings.filter { it.pinned }
                if (pinned.size < 2) {
                    sideSliderSettings =
                        sideSliderSettings.map { it.copy(pinned = true) }
                    storageManager.saveSideSliders(sideSliderSettings)
                }
                refreshState(false)
            }
            "transform" -> {
                if (engine.beginTransform(selectionOnly = engine.selectionActive)) {
                    isTransformActive = true
                    transformLockAspect = engine.transformState?.lockAspect ?: false
                    if (autoClosePanels) activePopups = emptySet()
                    currentTool = ToolMode.TRANSFORM
                    refreshState(false)
                }
            }
            "layerDuplicate" -> {
                engine.duplicateLayer(engine.activeLayerIndex)
                refreshState(false)
            }
            "layerMergeDown" -> {
                engine.mergeDown(engine.activeLayerIndex)
                refreshState(false)
            }
            "layerMoveUp" -> {
                engine.moveLayerUp(engine.activeLayerIndex)
                refreshState(false)
            }
            "layerMoveDown" -> {
                engine.moveLayerDown(engine.activeLayerIndex)
                refreshState(false)
            }
            "layersSelfTest" -> {
                val raster = engine.layers.lastOrNull()
                check(raster != null) { "no raster layer" }
                engine.selectLayer(raster.id)
                val startCount = engine.layers.size
                engine.duplicateLayer(engine.activeLayerIndex)
                check(engine.layers.size == startCount + 1) { "duplicate failed" }
                engine.moveLayerDown(engine.activeLayerIndex)
                engine.moveLayerUp(engine.activeLayerIndex)
                engine.mergeDown(engine.activeLayerIndex)
                check(engine.layers.size == startCount) {
                    "merge down failed: ${engine.layers.size} != $startCount"
                }
                refreshState(false)
            }
            "compact" -> { if (autoClosePanels) { activePopups = emptySet(); quickSlidersOpen = false }; showTrajectoriesBar(false); refreshState(false) }
            "quickParams" -> { if (autoClosePanels) activePopups = emptySet(); quickSlidersOpen = true; refreshState(false) }
            "brushes" -> { if (autoClosePanels) activePopups = emptySet(); quickSlidersTab = 0; quickSlidersOpen = true; refreshState(false) }
            "brushProperties" -> {
                if (autoClosePanels) activePopups = emptySet()
                quickSlidersTab = 2
                quickSlidersOpen = true
                brushSectionRequest = null
                refreshState(false)
            }
            "brushBasico", "brushForma", "brushDinamica", "brushTextura", "brushTinta", "brushCurvas" -> {
                val section = when (command) {
                    "brushForma" -> BrushSection.SHAPE
                    "brushDinamica" -> BrushSection.DYNAMICS
                    "brushTextura" -> BrushSection.TEXTURE
                    "brushTinta" -> BrushSection.PAINT
                    "brushCurvas" -> BrushSection.CURVES
                    else -> BrushSection.BASIC
                }
                if (autoClosePanels) activePopups = emptySet()
                quickSlidersTab = if (section == BrushSection.CURVES) 3 else 2
                quickSlidersOpen = true
                brushSectionRequest = section
                refreshState(false)
            }
            "newProject" -> { showNewProjectDialog = true }
            "exportDialog" -> { showExportDialog = true }
            "themeDialog" -> { showThemeDialog = true }
            "dismissDialogs" -> { showNewProjectDialog = false; showExportDialog = false; showThemeDialog = false; refreshState(false) }
            "filters" -> openPopup(WorkspacePopup.EFFECTS)
            "brush" -> chooseTool(ToolMode.BRUSH)
            "eraser" -> chooseTool(ToolMode.ERASER)
            "eyedropper" -> chooseTool(ToolMode.EYEDROPPER)
            "pan" -> chooseTool(ToolMode.PAN)
            "resetView" -> canvasViewRef?.resetView()
            "shelfShow" -> {
                if (autoClosePanels) activePopups = emptySet()
                rasterToolsVisible = true
                swatchesBarVisible = true
                 quickShelfMode = 1
                persistShelfVisibility()
                refreshState(false)
            }
            "swatchesOnly" -> {
                if (autoClosePanels) activePopups = emptySet()
                swatchesBarVisible = true
                refreshState(false)
            }
            "brushesOnly" -> {
                if (autoClosePanels) activePopups = emptySet()
                swatchesBarVisible = false
                quickSlidersTab = 0
                quickSlidersOpen = true
                refreshState(false)
            }
            "shelfHidden" -> {
                if (autoClosePanels) activePopups = emptySet()
                swatchesBarVisible = false
                refreshState(false)
            }
            "shelfFill" -> {
                favoriteBrushIds =
                    (engine.presetCatalog.take(6).map { "preset:" + it.id } +
                        engine.brushCatalog.take(3).map { "brush:" + it.id }).toSet()
                storageManager.saveFavoriteBrushes(favoriteBrushIds)
                engine.selectPreset(engine.presetCatalog.last())
                refreshState(false)
            }
            else -> handleEditorShortcut(command)
        }
    }

    @Composable
    fun ColorPopupAnchor(expanded: Boolean)""")
    text = text.replace('VectorFont.', 'app.esenho.desktop.graphics.VectorFont.')
    text = text.replace('android.graphics', 'app.esenho.desktop.graphics')
    text = text.replace('android.content', 'app.esenho.desktop.platform')
    text = text.replace('android.net', 'app.esenho.desktop.platform')
    text = text.replace('android.os', 'app.esenho.desktop.platform')
    text = text.replace('android.util', 'app.esenho.desktop.platform')
    text = text.replace('android.widget', 'app.esenho.desktop.platform')
    text = text.replace('android.view', 'app.esenho.desktop.platform')
    text = text.replace('import androidx.annotation.Keep', 'import app.esenho.desktop.platform.Keep')
    text = text.replace('import androidx.compose.ui.platform.LocalContext', 'import app.esenho.desktop.platform.LocalContext')
    text = text.replace('import androidx.compose.ui.platform.LocalConfiguration', 'import app.esenho.desktop.platform.LocalConfiguration')
    text = text.replace('import androidx.activity.compose.', 'import app.esenho.desktop.platform.')
    text = text.replace('import androidx.activity.result.contract.ActivityResultContracts', 'import app.esenho.desktop.platform.ActivityResultContracts')
    text = text.replace('import androidx.compose.ui.viewinterop.AndroidView', 'import app.esenho.desktop.platform.DesktopCanvasView')
    text = text.replace('AndroidView(', 'DesktopCanvasView(')
    target = out / src.relative_to(base)
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(text)

shutil.copyfile(root / 'desktop/EsenhoDesktop.kt', out / 'EsenhoDesktop.kt')

version = json.loads((root / 'package.json').read_text())['version']
target = out / 'app/esenho/desktop/BuildVersion.kt'
target.parent.mkdir(parents=True, exist_ok=True)
target.write_text('package app.esenho.desktop\nobject BuildVersion { const val VERSION = ' + json.dumps(version) + ' }\n')
