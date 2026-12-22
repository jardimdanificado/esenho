package app.esenho.ui

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.util.AtomicFile
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import app.esenho.R
import app.esenho.nativeengine.*
import app.esenho.ui.components.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class NativePainterActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        setContent {
            EsenhoNativeTheme(
                onThemeChanged = { theme ->
                    val bg = theme.colors.background
                    window.statusBarColor = bg
                    window.navigationBarColor = bg
                    window.decorView.setBackgroundColor(bg)
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !theme.isDark
                        isAppearanceLightNavigationBars = !theme.isDark
                    }
                }
            ) {
                EsenhoMainScreen(onExport = ::export)
            }
        }
        PerfTrace.attach(window)
    }

    private fun export(request: NativeExportRequest) {
        when (request.format) {
            NativeExportRequest.Format.PNG ->
                request.bitmap?.let { exportBitmapToGallery(it, Bitmap.CompressFormat.PNG) }
            NativeExportRequest.Format.JPEG ->
                request.bitmap?.let { exportBitmapToGallery(it, Bitmap.CompressFormat.JPEG) }
            NativeExportRequest.Format.WEBP ->
                request.bitmap?.let {
                    val format =
                        if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY
                        else Bitmap.CompressFormat.WEBP
                    exportBitmapToGallery(it, format)
                }
            NativeExportRequest.Format.SVG -> Unit
        }
    }

    private fun exportBitmapToGallery(
        bitmap: Bitmap,
        format: Bitmap.CompressFormat = Bitmap.CompressFormat.PNG,
    ) {
        val isJpeg = format == Bitmap.CompressFormat.JPEG
        val isWebp =
            format == Bitmap.CompressFormat.WEBP ||
                (Build.VERSION.SDK_INT >= 30 && format == Bitmap.CompressFormat.WEBP_LOSSY)
        val ext =
            when {
                isJpeg -> "jpg"
                isWebp -> "webp"
                else -> "png"
            }
        val mime =
            when {
                isJpeg -> "image/jpeg"
                isWebp -> "image/webp"
                else -> "image/png"
            }
        val filename = "esenho_${System.currentTimeMillis()}.$ext"
        val fos: OutputStream?

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val contentValues =
                ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
                    put(MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(
                        MediaStore.MediaColumns.RELATIVE_PATH,
                        Environment.DIRECTORY_PICTURES + "/Esenho",
                    )
                }
            val uri =
                contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
            fos = uri?.let { contentResolver.openOutputStream(it) }
        } else {
            val imagesDir =
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                    .toString()
            val image = java.io.File(imagesDir, filename)
            fos = java.io.FileOutputStream(image)
        }

        fos?.use {
            val quality = if (isJpeg) 95 else 100
            bitmap.compress(format, quality, it)
            Toast.makeText(this, "Desenho salvo com sucesso na Galeria ($ext)!", Toast.LENGTH_SHORT)
                .show()
        } ?: run { Toast.makeText(this, "Falha ao exportar imagem", Toast.LENGTH_SHORT).show() }
    }
}

@Composable
fun EsenhoNativeTheme(
    onThemeChanged: ((EditorTheme) -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val themeController = remember(context) { EditorThemeController(context) }
    val activeTheme = themeController.activeTheme
    SideEffect {
        ActiveEditorThemeState.current = activeTheme
        onThemeChanged?.invoke(activeTheme)
    }
    CompositionLocalProvider(
        LocalEditorTheme provides activeTheme,
        LocalEditorThemeController provides themeController,
    ) {
        val colorScheme = remember(activeTheme) { activeTheme.toMaterialColorScheme() }
        val typography = remember {
            Typography(
                titleLarge =
                    TextStyle(
                        fontSize = 20.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                titleMedium =
                    TextStyle(
                        fontSize = 16.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                titleSmall =
                    TextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                bodyLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
                bodyMedium = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
                bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
                labelLarge =
                    TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
                labelMedium =
                    TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
                labelSmall =
                    TextStyle(fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium),
            )
        }
        val shapes = remember {
            Shapes(
                extraSmall = RoundedCornerShape(2.dp),
                small = RoundedCornerShape(3.dp),
                medium = RoundedCornerShape(6.dp),
                large = RoundedCornerShape(8.dp),
                extraLarge = RoundedCornerShape(8.dp),
            )
        }
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = shapes,
            content = content,
        )
    }
}

private enum class WorkspacePopup { COLOR, LAYERS, GUIDES, GRID, EFFECTS }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EsenhoMainScreen(onExport: (NativeExportRequest) -> Unit) {
    val context = LocalContext.current
    var canvasViewRef by remember { mutableStateOf<EsenhoCanvasView?>(null) }
    val engine = remember { EsenhoEngine(context, 1080, 1920) }
    val storageManager = remember { EsenhoStorageManager(context) }
    var sideSliderSettings by remember { mutableStateOf(storageManager.loadSideSliders()) }
    var favoriteBrushIds by remember { mutableStateOf(storageManager.loadFavoriteBrushes()) }
    fun toggleQuickParameterPin(id: String) {
        sideSliderSettings = sideSliderSettings.map {
            if (it.id == id) it.copy(pinned = !it.pinned) else it
        }
        storageManager.saveSideSliders(sideSliderSettings)
    }
    fun moveQuickParameter(id: String, steps: Int) {
        val visible = relevantQuickSliders(engine, sideSliderSettings)
        val from = visible.indexOfFirst { it.id == id }
        if (from < 0) return
        val to = (from + steps).coerceIn(0, visible.lastIndex)
        if (from == to) return
        val sourceIndex = sideSliderSettings.indexOfFirst { it.id == id }
        val targetIndex = sideSliderSettings.indexOfFirst { it.id == visible[to].id }
        sideSliderSettings = sideSliderSettings.toMutableList().apply {
            add(targetIndex, removeAt(sourceIndex))
        }
    }

    val workspacePreferences = remember {
        context.getSharedPreferences("esenho_workspace", android.content.Context.MODE_PRIVATE)
    }
    var rasterToolsVisible by remember { mutableStateOf(workspacePreferences.getBoolean("raster_tools_visible",true)) }
    fun toggleTools() {
        rasterToolsVisible = !rasterToolsVisible
        workspacePreferences.edit().putBoolean("raster_tools_visible",rasterToolsVisible).apply()
    }
    // Default to the compact layout: the canvas keeps the space, the bars open on demand.
    var selectionBarVisible by remember { mutableStateOf(false) }
    var guideOptionsRequest by remember { mutableIntStateOf(0) }
    var brushSectionRequest by remember { mutableStateOf<BrushSection?>(null) }
    // Keep the legacy shelf preference as the default for the color strip.
    var swatchesBarVisible by remember {
        mutableStateOf(
            workspacePreferences.getBoolean(
                "swatches_bar_visible",
                workspacePreferences.getBoolean("quick_shelf_visible", true),
            )
        )
    }
    var colorShelfRecent by remember {
        mutableStateOf(workspacePreferences.getBoolean("color_shelf_recent", false))
    }
    fun persistShelfVisibility() {
        workspacePreferences.edit()
            .putBoolean("swatches_bar_visible", swatchesBarVisible)
            .putBoolean("color_shelf_recent", colorShelfRecent)
            .apply()
    }
    var largeHandles by remember {
        mutableStateOf(workspacePreferences.getBoolean("large_handles", false))
    }
    var uiScale by remember {
        mutableFloatStateOf(workspacePreferences.getFloat("ui_scale", 1f).coerceIn(0.75f, 1.5f))
    }
    var barScale by remember {
        mutableFloatStateOf(workspacePreferences.getFloat("bar_scale", 1f).coerceIn(0.85f, 1.5f))
    }
    LaunchedEffect(largeHandles) {
        HandleMetrics.largeHandles = largeHandles
        canvasViewRef?.invalidate()
    }
    LaunchedEffect(barScale) {
        WorkspaceStyle.barScale = barScale
    }

    var quickSlidersOpen by remember { mutableStateOf(false) }
    var quickSlidersTab by remember { mutableIntStateOf(1) }
    var quickSlidersCurveParamId by remember { mutableStateOf<Int?>(null) }
    var virtualMouseEnabled by remember { mutableStateOf(false) }
    var activePopup by remember { mutableStateOf<WorkspacePopup?>(null) }
    var showWorkspaceActions by remember { mutableStateOf(false) }
    var documentTab by remember { mutableIntStateOf(0) }
    var showAssistMenu by remember { mutableStateOf(false) }

    // UI Dialog & Drawer States
    var showExportDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    val themeController = LocalEditorThemeController.current
    val activeTheme = LocalEditorTheme.current
    val canvasThemeColors = remember(activeTheme) { activeTheme.toCanvasThemeColors() }
    var showNewProjectDialog by remember { mutableStateOf(false) }
    var showProjectManager by remember { mutableStateOf(false) }
    var showClearLayerConfirm by remember { mutableStateOf(false) }
    var showCanvasResizeDialog by remember { mutableStateOf(false) }

    // Floating Tool Dropdowns
    var showSelectMenu by remember { mutableStateOf(false) }
    var toolMenuCategory by remember { mutableStateOf<String?>(null) }
    var showSelectionOpMenu by remember { mutableStateOf(false) }
    var showSelectionFeatherDialog by remember { mutableStateOf(false) }
    var selectionFeatherRadius by remember { mutableFloatStateOf(4f) }
    var showCreateBrushTipDialog by remember { mutableStateOf(false) }
    var customBrushTipName by remember { mutableStateOf("") }
    var showCreateGrainDialog by remember { mutableStateOf(false) }
    var customGrainName by remember { mutableStateOf("") }
    var showTransformModeMenu by remember { mutableStateOf(false) }
    var showTransformActions by remember { mutableStateOf(false) }
    var activeTransformMode by remember { mutableStateOf(engine.transformModePreference) }
    var activeTransformInterpolation by remember { mutableStateOf(engine.transformInterpolation) }
    var transformLockAspect by remember { mutableStateOf(engine.transformLockAspect) }
    var showSymmetryMenu by remember { mutableStateOf(false) }
    var showGuidesMenu by remember { mutableStateOf(false) }
    var guideMenuRevision by remember { mutableIntStateOf(0) }

    // Reactive State
    var canUndo by remember { mutableStateOf(false) }
    var canRedo by remember { mutableStateOf(false) }
    var currentTool by remember { mutableStateOf(engine.currentTool) }
    var currentColor by remember { mutableIntStateOf(engine.currentColor) }
    var previousColor by remember { mutableIntStateOf(android.graphics.Color.WHITE) }
    var brushSize by remember { mutableFloatStateOf(engine.brushSize) }
    var brushOpacity by remember { mutableFloatStateOf(engine.brushOpacity) }
    var activeLayerCount by remember { mutableIntStateOf(engine.layers.size) }
    var selectionActive by remember { mutableStateOf(engine.selectionActive) }
    var canPasteSelection by remember { mutableStateOf(engine.hasSelectionClipboard) }
    var symmetryMode by remember { mutableStateOf(engine.symmetryMode) }
    var pixelArtGrid by remember { mutableStateOf(engine.pixelArtGrid) }
    var isTransformActive by remember { mutableStateOf(engine.transformState != null) }
    var activeBrushName by remember { mutableStateOf(engine.activeBrushDisplayName) }

    var engineRevision by remember { mutableIntStateOf(0) }
    fun refreshState(persistFavoriteTool: Boolean = true) {
        engineRevision++
        canUndo = engine.canUndo
        canRedo = engine.canRedo
        currentTool = engine.currentTool
        if (engine.currentColor != currentColor) previousColor = currentColor
        currentColor = engine.currentColor
        brushSize = engine.brushSize
        brushOpacity = engine.brushOpacity
        activeLayerCount = engine.layers.size
        selectionActive = engine.selectionActive
        canPasteSelection = engine.hasSelectionClipboard
        symmetryMode = engine.symmetryMode
        pixelArtGrid = engine.pixelArtGrid
        isTransformActive = engine.transformState != null
        engine.transformState?.let { activeTransformMode = it.mode }
        activeTransformInterpolation =
            engine.transformState?.interpolation ?: engine.transformInterpolation
        activeBrushName = engine.activeBrushDisplayName
        if (persistFavoriteTool) {
            engine.snapshotSelectedFavoriteTool()?.let { (id, state) ->
                storageManager.saveFavoriteToolState(id, state)
            }
        }
        canvasViewRef?.invalidate()
    }

    fun chooseTool(mode: ToolMode) {
        showSelectMenu = false
        toolMenuCategory = null
        engine.vectorGuideController.tool = VectorGuideTool.NONE
        engine.vectorGuideController.penGuideId = null
        if (mode.name.startsWith("SELECT_") || mode == ToolMode.LASSO_FILL) {
            activePopup = null
            selectionBarVisible = true
        }
        if (mode == ToolMode.SELECT_WAND) {
            if (isTransformActive) engine.cancelTransform()
            isTransformActive = false
            currentTool = mode
            engine.currentTool = mode
        } else if (mode == ToolMode.TRANSFORM) {
            if (engine.beginTransform(selectionOnly = engine.selectionActive)) {
                isTransformActive = true
                transformLockAspect = engine.transformState?.lockAspect ?: false
                activePopup = null
                currentTool = mode
            }
        } else {
            if (isTransformActive) engine.cancelTransform()
            isTransformActive = false
            currentTool = mode
            engine.currentTool = mode
        }
        refreshState()
    }

    fun togglePopup(target: WorkspacePopup) {
        quickSlidersOpen = false
        canvasViewRef?.previewBrushSize = 0f
        activePopup = if (activePopup == target) null else target
    }

    fun openPopup(target: WorkspacePopup) {
        quickSlidersOpen = false
        canvasViewRef?.previewBrushSize = 0f
        activePopup = target
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        onDispose {}
    }

    val saveProjectLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/x-esenho")
        ) { uri ->
            if (uri != null)
                runCatching {
                        context.contentResolver.openOutputStream(uri)?.use {
                            EsenhoProjectIO.save(engine, it)
                        } ?: error("Não foi possível criar o arquivo")
                    }
                    .onSuccess {
                        Toast.makeText(context, "Projeto salvo", Toast.LENGTH_SHORT).show()
                    }
                    .onFailure {
                        Toast.makeText(
                                context,
                                "Falha ao salvar projeto: ${it.message}",
                                Toast.LENGTH_LONG,
                            )
                            .show()
                    }
        }
    val openProjectLauncher =
        rememberLauncherForActivityResult(contract = ActivityResultContracts.OpenDocument()) { uri
            ->
            if (uri != null)
                runCatching {
                        context.contentResolver.openInputStream(uri)?.use {
                            EsenhoProjectIO.load(engine, it)
                        } ?: error("Não foi possível abrir o arquivo")
                    }
                    .onSuccess {
                        refreshState()
                        Toast.makeText(context, "Projeto aberto", Toast.LENGTH_SHORT).show()
                    }
                    .onFailure {
                        Toast.makeText(
                                context,
                                "Falha ao abrir projeto: ${it.message}",
                                Toast.LENGTH_LONG,
                            )
                            .show()
                    }
        }
    var pendingSvgExport by remember { mutableStateOf<String?>(null) }
    val saveSvgLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("image/svg+xml")
        ) { uri ->
            val svg = pendingSvgExport
            pendingSvgExport = null
            if (uri != null && svg != null) {
                runCatching {
                        context.contentResolver.openOutputStream(uri)?.use {
                            it.write(svg.toByteArray(Charsets.UTF_8))
                        } ?: error("Não foi possível criar o arquivo")
                    }
                    .onSuccess {
                        Toast.makeText(context, "SVG exportado", Toast.LENGTH_SHORT).show()
                    }
                    .onFailure {
                        Toast.makeText(
                                context,
                                "Falha ao exportar SVG: ${it.message}",
                                Toast.LENGTH_LONG,
                            )
                            .show()
                    }
            }
        }

    fun handleEditorShortcut(command: String): Boolean {
        when (command) {
            "save" -> saveProjectLauncher.launch("projeto.esenho")
            "open" -> openProjectLauncher.launch(arrayOf("application/x-esenho", "application/octet-stream"))
            "new" -> showNewProjectDialog = true
            "export" -> showExportDialog = true
            "undo" -> {
                engine.undo()
                refreshState()
            }
            "redo" -> {
                engine.redo()
                refreshState()
            }
            "toggleTools" -> toggleTools()
            "color" -> togglePopup(WorkspacePopup.COLOR)
            "layers" -> togglePopup(WorkspacePopup.LAYERS)
            "filters" -> togglePopup(WorkspacePopup.EFFECTS)
            "brushes" -> {
                activePopup = null
                quickSlidersTab = 0
                quickSlidersOpen = !quickSlidersOpen
                refreshState(false)
            }
            "brush" -> chooseTool(ToolMode.BRUSH)
            "eraser" -> chooseTool(ToolMode.ERASER)
            "smudge" -> chooseTool(ToolMode.SMUDGE)
            "fill" -> chooseTool(ToolMode.FILL)
            "lassoFill" -> chooseTool(ToolMode.LASSO_FILL)
            "eyedropper" -> chooseTool(ToolMode.EYEDROPPER)
            "line" -> chooseTool(ToolMode.LINE)
            "rectangle" -> chooseTool(ToolMode.RECTANGLE)
            "ellipse" -> chooseTool(ToolMode.ELLIPSE)
            "selectRect" -> chooseTool(ToolMode.SELECT_RECT)
            "selectWand" -> chooseTool(ToolMode.SELECT_WAND)
            "transform" -> chooseTool(ToolMode.TRANSFORM)
            "pan" -> chooseTool(ToolMode.PAN)
            "brushSizeDown" -> {
                engine.brushSize = (engine.brushSize - 2f).coerceIn(1f, 100f)
                refreshState()
            }
            "brushSizeUp" -> {
                engine.brushSize = (engine.brushSize + 2f).coerceIn(1f, 100f)
                refreshState()
            }
            "brushOpacityDown" -> {
                engine.brushOpacity = (engine.brushOpacity - 0.1f).coerceIn(0f, 1f)
                refreshState()
            }
            "brushOpacityUp" -> {
                engine.brushOpacity = (engine.brushOpacity + 0.1f).coerceIn(0f, 1f)
                refreshState()
            }
            "swapColor" -> {
                val next = previousColor
                previousColor = engine.currentColor
                engine.currentColor = next
                refreshState()
            }
            "selectAll" -> {
                val vg = engine.vectorGuideController
                if (vg.tool == VectorGuideTool.NODES && vg.activeGuide() != null) {
                    vg.selectAllNodes()
                } else {
                    engine.selectAll()
                    selectionBarVisible = true
                }
                refreshState(false)
            }
            "clearSelection" -> {
                val vg = engine.vectorGuideController
                if (vg.tool == VectorGuideTool.NODES && (vg.selectedNodeIndices.isNotEmpty() || vg.selectedNodeIndex >= 0)) {
                    vg.clearNodeSelection()
                } else {
                    engine.clearSelection()
                }
                refreshState(false)
            }
            "invertSelection" -> {
                engine.invertSelection()
                refreshState(false)
            }
            "deleteSelected" -> {
                val vg = engine.vectorGuideController
                val hasSelectedNode =
                    (vg.tool == VectorGuideTool.NODES || vg.tool == VectorGuideTool.PEN) &&
                        vg.activeGuide() != null &&
                        (vg.selectedNodeIndices.isNotEmpty() || vg.selectedNodeIndex >= 0)
                when {
                    hasSelectedNode -> {
                        if (vg.deleteSelectedNode()) refreshState(false)
                        else return false
                    }
                    engine.selectionActive -> {
                        engine.clearSelectedPixels()
                        refreshState(false)
                    }
                    else -> return false
                }
            }
            "layerNew" -> {
                engine.addLayer()
                refreshState(false)
            }
            "layerDuplicate" -> {
                engine.duplicateLayer(engine.activeLayerIndex)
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
            "zoomIn" -> canvasViewRef?.zoomBy(1.25f)
            "zoomOut" -> canvasViewRef?.zoomBy(0.8f)
            "resetView" -> canvasViewRef?.resetView()
            else -> return false
        }
        return true
    }

    // Keep an editable layered recovery copy in private app storage.
    LaunchedEffect(engine) {
        while (true) {
            delay(5 * 60 * 1000L)
            val snapshot = runCatching { EsenhoProjectIO.capture(engine) }.getOrNull() ?: continue
            withContext(Dispatchers.IO) {
                val atomic = AtomicFile(context.filesDir.resolve("autosave.esenho"))
                var stream: java.io.FileOutputStream? = null
                try {
                    stream = atomic.startWrite()
                    EsenhoProjectIO.write(snapshot, stream)
                    atomic.finishWrite(stream)
                } catch (failure: Throwable) {
                    stream?.let { atomic.failWrite(it) }
                } finally {
                    EsenhoProjectIO.recycle(snapshot)
                }
            }
        }
    }

    // Image Picker Launcher (Import image from Android Gallery to Layer)
    val imagePickerLauncher =
        rememberLauncherForActivityResult(contract = ActivityResultContracts.GetContent()) {
            uri: Uri? ->
            if (uri != null) {
                var bitmap: Bitmap? = null
                try {
                    bitmap =
                        context.contentResolver.openInputStream(uri)?.use {
                            BitmapFactory.decodeStream(it)
                        }
                    if (bitmap != null) {
                        engine.importImageToLayer(bitmap)
                        engine.clearSelection()
                        val transforming = engine.beginTransform()
                        isTransformActive = transforming
                        if (transforming) transformLockAspect = engine.transformState?.lockAspect ?: false
                        if (transforming) currentTool = ToolMode.TRANSFORM
                        refreshState()
                        Toast.makeText(
                                context,
                                "Imagem importada para nova camada!",
                                Toast.LENGTH_SHORT,
                            )
                            .show()
                    }
                } catch (e: Exception) {
                    Toast.makeText(context, "Erro ao importar imagem", Toast.LENGTH_SHORT).show()
                } finally {
                    bitmap?.takeUnless { it.isRecycled }?.recycle()
                }
            }
        }

    @Composable
    fun ColorPopupAnchor(expanded: Boolean) {
        AnchoredWorkspacePopup(
            expanded = expanded,
            onDismiss = { activePopup = null },
            modifier = Modifier.width(320.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        ) {
            ColorStudioContent(
                engine = engine,
                initialColor = currentColor,
                recentColors = engine.recentColors,
                onPaletteChanged = { refreshState() },
                onColorChanged = { c ->
                    currentColor = c
                    engine.currentColor = c
                    refreshState()
                },
                onDismiss = { activePopup = null },
            )
        }
    }

    @Composable
    fun LayersPopupAnchor(expanded: Boolean) {
        AnchoredWorkspacePopup(
            expanded = expanded,
            onDismiss = { activePopup = null },
            modifier = Modifier.width(320.dp).heightIn(max = 440.dp),
            scrollContent = false,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        ) {
            LayerDrawer(
                engine = engine,
                revision = engineRevision,
                onLayersUpdated = { refreshState(persistFavoriteTool = false) },
                onDismiss = { activePopup = null },
            )
        }
    }

    @Composable
    fun EffectsPopupAnchor(expanded: Boolean) {
        AnchoredWorkspacePopup(
            expanded = expanded,
            onDismiss = { activePopup = null },
            modifier = Modifier.width(320.dp).heightIn(max = 460.dp),
            scrollContent = false,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        ) {
            FilterModal(
                engine = engine,
                onFilterApplied = { refreshState() },
                onDismiss = { activePopup = null },
            )
        }
    }

    BackHandler(enabled = activePopup != null) { activePopup = null }
    LaunchedEffect(showSelectMenu, showWorkspaceActions) {
        if (showSelectMenu || showWorkspaceActions) {
            quickSlidersOpen = false
            activePopup = null
            canvasViewRef?.previewBrushSize = 0f
        }
    }

    val baseDensity = LocalDensity.current
    val imeBottomPx = WindowInsets.ime.getBottom(baseDensity)
    val scaledDensity = remember(baseDensity, uiScale) {
        androidx.compose.ui.unit.Density(baseDensity.density * uiScale, baseDensity.fontScale)
    }

    fun openActiveToolOptions() {
        val activeGuideTool = engine.vectorGuideController.tool
        when {
            activeGuideTool != VectorGuideTool.NONE -> {
                activePopup = WorkspacePopup.GUIDES
                guideOptionsRequest++
            }
            isTransformActive || currentTool == ToolMode.TRANSFORM -> {
                if (!isTransformActive) chooseTool(ToolMode.TRANSFORM)
            }
            currentTool == ToolMode.EYEDROPPER -> {
                openPopup(WorkspacePopup.COLOR)
            }
            currentTool == ToolMode.PAN -> Unit
            currentTool.name.startsWith("SELECT_") || currentTool == ToolMode.LASSO_FILL -> {
                selectionBarVisible = true
            }
            currentTool == ToolMode.BRUSH ||
                currentTool == ToolMode.ERASER ||
                currentTool == ToolMode.SMUDGE ||
                currentTool == ToolMode.BLEND ||
                currentTool == ToolMode.LINE ||
                currentTool == ToolMode.RECTANGLE ||
                currentTool == ToolMode.ELLIPSE ||
                currentTool == ToolMode.ERASE_RECTANGLE ||
                currentTool == ToolMode.ERASE_ELLIPSE -> {
                activePopup = null
                quickSlidersTab = 2
                quickSlidersOpen = true
            }
            else -> {
                activePopup = null
                quickSlidersTab = 1
                quickSlidersOpen = true
            }
        }
    }

    CompositionLocalProvider(
        LocalDensity provides scaledDensity,
        LocalUiScale provides uiScale,
        LocalImeBottomPx provides imeBottomPx,
    ) {
    Scaffold(
        modifier = Modifier
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .onPreviewKeyEvent {
                EditorShortcuts.dispatchComposeGlobal(it) { cmd -> handleEditorShortcut(cmd) }
            }
            .onKeyEvent {
                EditorShortcuts.dispatchComposeEditor(it) { cmd -> handleEditorShortcut(cmd) }
            },
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            @Suppress("UNUSED_EXPRESSION")
            engineRevision
            Box {
                WorkspaceHeader(
                    dimensions = "${engine.width} × ${engine.height} px",
                    canUndo = canUndo,
                    canRedo = canRedo,
                    onUndo = {
                        engine.undo()
                        refreshState()
                    },
                    onRedo = {
                        engine.redo()
                        refreshState()
                    },
                    onDocument = { showWorkspaceActions = true },
                    actions = {
                        val activeGuideTool = engine.vectorGuideController.tool
                        val activeToolName = when {
                            isTransformActive -> ToolMode.TRANSFORM.displayName
                            activeGuideTool != app.esenho.nativeengine.VectorGuideTool.NONE -> "Guia: ${activeGuideTool.label}"
                            else -> currentTool.displayName
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box {
                                WorkspaceOverflowMenu(
                                    toolName = activeToolName,
                                    toolsVisible = rasterToolsVisible,
                                    onToggleTools = { toggleTools() },
                                    swatchesBarVisible = swatchesBarVisible,
                                    onToggleSwatchesBar = {
                                        swatchesBarVisible = !swatchesBarVisible
                                        persistShelfVisibility()
                                    },
                                    onToolOptions = ::openActiveToolOptions,
                                    onColor = { togglePopup(WorkspacePopup.COLOR) },
                                    onBrush = {
                                        activePopup = null
                                        if (quickSlidersOpen && quickSlidersTab == 0) {
                                            quickSlidersOpen = false
                                        } else {
                                            quickSlidersTab = 0
                                            quickSlidersOpen = true
                                        }
                                    },
                                    onEffects = { togglePopup(WorkspacePopup.EFFECTS) },
                                    selectionBarVisible = selectionBarVisible,
                                    onToggleSelectionBar = { selectionBarVisible = !selectionBarVisible },
                                    virtualMouseEnabled = virtualMouseEnabled,
                                    onToggleVirtualMouse = {
                                        virtualMouseEnabled = !virtualMouseEnabled
                                        canvasViewRef?.virtualMouseEnabled = virtualMouseEnabled
                                    },
                                    largeHandles = largeHandles,
                                    onToggleLargeHandles = {
                                        largeHandles = !largeHandles
                                        HandleMetrics.largeHandles = largeHandles
                                        workspacePreferences.edit().putBoolean("large_handles", largeHandles).apply()
                                        canvasViewRef?.invalidate()
                                    },
                                    themeName = activeTheme.name,
                                    onTheme = { showThemeDialog = true },
                                    uiScale = uiScale,
                                    onUiScaleChange = { next ->
                                        uiScale = next.coerceIn(0.75f, 1.5f)
                                        workspacePreferences.edit().putFloat("ui_scale", uiScale).apply()
                                    },
                                    barScale = barScale,
                                    onBarScaleChange = { next ->
                                        barScale = next.coerceIn(0.85f, 1.5f)
                                        WorkspaceStyle.barScale = barScale
                                        workspacePreferences.edit().putFloat("bar_scale", barScale).apply()
                                    },
                                )
                                EffectsPopupAnchor(activePopup == WorkspacePopup.EFFECTS)
                                ColorPopupAnchor(activePopup == WorkspacePopup.COLOR && !swatchesBarVisible)
                            }
                            Box {
                                IconButton(
                                    onClick = { togglePopup(WorkspacePopup.LAYERS) },
                                    modifier = Modifier.size(WorkspaceStyle.ButtonSize),
                                ) {
                                    Icon(Icons.Default.Layers, "Gerenciador de camadas", Modifier.size(WorkspaceStyle.BarIconSize))
                                }
                                LayersPopupAnchor(activePopup == WorkspacePopup.LAYERS)
                            }
                            Box {
                                IconButton(
                                    onClick = { togglePopup(WorkspacePopup.GUIDES) },
                                    modifier = Modifier.size(WorkspaceStyle.ButtonSize),
                                ) {
                                    Icon(Icons.Default.Straighten, "Gerenciador de guias", Modifier.size(WorkspaceStyle.BarIconSize))
                                }
                                AnchoredWorkspacePopup(
                                    expanded = activePopup == WorkspacePopup.GUIDES,
                                    onDismiss = { activePopup = null },
                                    modifier = Modifier.width(360.dp).heightIn(max = 480.dp),
                                    scrollContent = false,
                                    contentPadding = PaddingValues(6.dp),
                                ) {
                                    VectorGuideCompactBar(
                                        engine,
                                        engine.selectedVectorGuide(),
                                        onChanged = { refreshState(false) },
                                        onClose = { activePopup = null },
                                        onConvertedToSelection = {
                                            engine.vectorGuideController.tool = VectorGuideTool.NONE
                                            engine.selectVectorGuide(null)
                                            activePopup = null
                                            selectionBarVisible = true
                                            refreshState(false)
                                        },
                                        revision = engineRevision,
                                        optionsRequest = guideOptionsRequest,
                                    )
                                }
                            }
                            GridSnapButton(
                                engine = engine,
                                expanded = activePopup == WorkspacePopup.GRID,
                                onExpandedChange = { active ->
                                    activePopup = if (active) WorkspacePopup.GRID else null
                                },
                                largeHandles = largeHandles,
                                onLargeHandlesChange = { enabled ->
                                    largeHandles = enabled
                                    HandleMetrics.largeHandles = enabled
                                    workspacePreferences.edit().putBoolean("large_handles", enabled).apply()
                                    canvasViewRef?.invalidate()
                                },
                                onChanged = { refreshState(false) },
                            )
                        }
                    },
                )
            }
        },
        bottomBar = {
            Column {
                    if (isTransformActive) {
                        TransformCompactBar(
                            mode = activeTransformMode,
                            onModeChange = { mode ->
                                activeTransformMode = mode
                                engine.transformModePreference = mode
                                engine.transformState?.mode = mode
                                canvasViewRef?.invalidate()
                            },
                            lockAspect = transformLockAspect,
                            onToggleLockAspect = {
                                transformLockAspect = !transformLockAspect
                                engine.transformLockAspect = transformLockAspect
                                engine.transformState?.lockAspect = transformLockAspect
                                canvasViewRef?.invalidate()
                            },
                            interpolation = activeTransformInterpolation,
                            onToggleInterpolation = {
                                activeTransformInterpolation =
                                    if (
                                        activeTransformInterpolation ==
                                            TransformState.Interpolation.NEAREST
                                    )
                                        TransformState.Interpolation.BILINEAR
                                    else TransformState.Interpolation.NEAREST
                                engine.transformInterpolation = activeTransformInterpolation
                                engine.transformState?.interpolation =
                                    activeTransformInterpolation
                                canvasViewRef?.invalidate()
                            },
                            onFlipH = {
                                engine.flipTransformH()
                                refreshState()
                            },
                            onRotate = {
                                engine.rotateTransformBy(it)
                                refreshState()
                            },
                            onCenter = {
                                engine.centerTransform()
                                refreshState()
                            },
                            onFit = {
                                engine.fitTransformToCanvas()
                                refreshState()
                            },
                            onReset = {
                                engine.resetTransform()
                                refreshState()
                            },
                            onCancel = {
                                isTransformActive = false
                                engine.cancelTransform()
                                currentTool = ToolMode.BRUSH
                                refreshState()
                            },
                            onConfirm = {
                                isTransformActive = false
                                engine.commitTransform()
                                currentTool = ToolMode.BRUSH
                                refreshState()
                            },
                        )
                    }
                    if (selectionBarVisible) {
                        SelectionCompactBar(
                            engine = engine,
                            selectionActive = selectionActive,
                            canPasteSelection = canPasteSelection,
                            currentColor = currentColor,
                            onCopy = {
                                if (engine.copySelectionToClipboard()) canPasteSelection = true
                                refreshState()
                            },
                            onCut = {
                                if (engine.cutSelectionToClipboard()) canPasteSelection = true
                                refreshState()
                            },
                            onFill = {
                                engine.fillSelection(currentColor)
                                refreshState()
                            },
                            onCrop = {
                                engine.cropCanvasToSelection()
                                refreshState()
                            },
                            onPaste = {
                                engine.pasteSelectionClipboard()
                                refreshState()
                            },
                            onSelectAll = {
                                engine.selectAll()
                                refreshState()
                            },
                            onInvert = {
                                engine.invertSelection()
                                refreshState()
                            },
                            onFeather = {
                                selectionFeatherRadius = 4f
                                showSelectionFeatherDialog = true
                            },
                            onDeselect = {
                                engine.clearSelection()
                                refreshState()
                            },
                            onDeletePixels = {
                                engine.clearSelectedPixels()
                                refreshState()
                            },
                            onTransform = {
                                if (engine.beginTransform(selectionOnly = true)) {
                                    isTransformActive = true
                                    transformLockAspect =
                                        engine.transformState?.lockAspect ?: true
                                    selectionBarVisible = false
                                    activePopup = null
                                    currentTool = ToolMode.TRANSFORM
                                    refreshState()
                                }
                            },
                            onCreateTip = {
                                customBrushTipName =
                                    "Ponta ${engine.presetCatalog.count { it.isCustom } + 1}"
                                showCreateBrushTipDialog = true
                            },
                            onCreateGrain = {
                                customGrainName =
                                    "Textura ${engine.presetCatalog.count { it.isCustom } + 1}"
                                showCreateGrainDialog = true
                            },
                            onClose = { selectionBarVisible = false },
                        )
                    }
                    CompositionLocalProvider(LocalBrushTracking provides BrushTrackingContext(
                        engine = engine,
                        settings = sideSliderSettings,
                        onBrushUpdated = { refreshState() },
                        onOpenCurve = { paramId ->
                            quickSlidersCurveParamId = paramId
                            quickSlidersTab = 3
                            quickSlidersOpen = true
                        },
                    ) { settings ->
                        sideSliderSettings = settings
                        storageManager.saveSideSliders(settings)
                        engineRevision++
                    }) {
                    WorkspaceProperties(
                        engine = engine,
                        configuredSliders = sideSliderSettings,
                        revision = engineRevision,
                        quickSlidersOpen = quickSlidersOpen,
                        onDismissQuickSliders = {
                            quickSlidersOpen = false
                            canvasViewRef?.previewBrushSize = 0f
                        },
                        onParameterChanged = { paramId, active ->
                            if (paramId == 1)
                                canvasViewRef?.previewBrushSize =
                                    if (active) engine.brushSize else 0f
                            if (!active) {
                                brushSize = engine.brushSize
                                brushOpacity = engine.brushOpacity
                                refreshState()
                            }
                        },
                        onMoveParameter = { id, steps -> moveQuickParameter(id, steps) },
                        onReorderFinished = { storageManager.saveSideSliders(sideSliderSettings) },
                        onTogglePin = { id -> toggleQuickParameterPin(id) },
                        onBrush = {
                            activePopup = null
                            if (quickSlidersOpen && quickSlidersTab == 0) {
                                quickSlidersOpen = false
                                canvasViewRef?.previewBrushSize = 0f
                            } else {
                                quickSlidersTab = 0
                                quickSlidersOpen = true
                            }
                        },
                        quickSlidersTab = quickSlidersTab,
                        onQuickSlidersTabChange = { quickSlidersTab = it },
                        favoriteBrushIds = favoriteBrushIds,
                        requestedBrushSection = brushSectionRequest,
                        onToggleFavorite = { id ->
                            val updated = favoriteBrushIds.toMutableSet().apply { if (!add(id)) remove(id) }
                            favoriteBrushIds = updated
                            storageManager.saveFavoriteBrushes(updated)
                        },
                        quickSlidersCurveParamId = quickSlidersCurveParamId,
                    )
                    }
                    if (rasterToolsVisible) EditorToolStrip(
                        engine,
                        engineRevision,
                        onTool = { chooseTool(it) },
                        onActiveToolClick = ::openActiveToolOptions,
                    ) { refreshState(false) }
                    if (swatchesBarVisible) WorkspaceQuickShelf(
                        engine = engine,
                        revision = engineRevision,
                        onChanged = { refreshState() },
                        onColor = { togglePopup(WorkspacePopup.COLOR) },
                        colorsRecent = colorShelfRecent,
                        onToggleColorsRecent = {
                            colorShelfRecent = !colorShelfRecent
                            persistShelfVisibility()
                        },
                        colorPopup = {
                            ColorPopupAnchor(activePopup == WorkspacePopup.COLOR)
                        },
                    )
                }
        },
    ) { paddingValues ->
        Box(
            Modifier.fillMaxSize()
                .padding(paddingValues)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.background)
        ) {
                        LaunchedEffect(virtualMouseEnabled) {
                            canvasViewRef?.virtualMouseEnabled = virtualMouseEnabled
                        }
                        LaunchedEffect(canvasThemeColors, canvasViewRef) {
                            canvasViewRef?.canvasThemeColors = canvasThemeColors
                        }
                        AndroidView(
                            factory = { ctx ->
                                EsenhoCanvasView(ctx).apply {
                                    this.engine = engine
                                    this.virtualMouseEnabled = virtualMouseEnabled
                                    this.canvasThemeColors = canvasThemeColors
                                    this.onStateChanged = { refreshState() }
                                    this.onColorPicked = { c ->
                                        currentColor = c
                                        engine.currentColor = c
                                    }
                                    canvasViewRef = this
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (virtualMouseEnabled) {
                            var padHeld by remember { mutableStateOf(false) }
                            // While the hold button is pressed, Compose owns the multi-pointer
                            // gesture stream; this overlay forwards secondary-finger drags to the
                            // virtual cursor so real click-and-hold drag works smoothly.
                            if (padHeld) {
                                Box(
                                    modifier = Modifier.fillMaxSize().pointerInput(Unit) {
                                        awaitPointerEventScope {
                                            while (true) {
                                                val ev = awaitPointerEvent()
                                                for (change in ev.changes) {
                                                    if (change.pressed) {
                                                        val delta = change.positionChange()
                                                        if (delta != Offset.Zero) {
                                                            canvasViewRef?.moveVirtualMouseBy(delta.x, delta.y, eventTime = change.uptimeMillis)
                                                            change.consume()
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                )
                            }
                            Surface(
                                modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                                tonalElevation = 4.dp,
                                shadowElevation = 4.dp,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (padHeld) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = if (padHeld) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.pointerInput(Unit) {
                                            awaitPointerEventScope {
                                                while (true) {
                                                    val ev = awaitPointerEvent()
                                                    val anyDown = ev.changes.any { it.pressed }
                                                    if (anyDown && !padHeld) {
                                                        padHeld = true
                                                        canvasViewRef?.setVirtualMouseButton(true)
                                                    } else if (!anyDown && padHeld) {
                                                        padHeld = false
                                                        canvasViewRef?.setVirtualMouseButton(false)
                                                    }
                                                }
                                            }
                                        },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(Icons.Default.Mouse, null, Modifier.size(16.dp))
                                            Text(
                                                if (padHeld) "Pressionando" else "Segurar / Clicar",
                                                style = MaterialTheme.typography.labelMedium,
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            if (padHeld) {
                                                padHeld = false
                                                canvasViewRef?.setVirtualMouseButton(false)
                                            }
                                            virtualMouseEnabled = false
                                            canvasViewRef?.virtualMouseEnabled = false
                                        },
                                        modifier = Modifier.size(30.dp),
                                    ) {
                                        Icon(Icons.Default.Close, "Sair do modo Trackpad", Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
        }


        if (showWorkspaceActions) {
            AlertDialog(
                onDismissRequest = { showWorkspaceActions = false },
                confirmButton = {},
                text = {
                Column(
                    Modifier.widthIn(max = 440.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 4.dp)
                ) {
                    EditorPanelHeader(
                        "Documento e espaço de trabalho",
                        { showWorkspaceActions = false },
                    )
                    WorkspaceSectionTabs(
                        listOf("Projeto", "Tela", "Seleção"),
                        documentTab,
                        { documentTab = it },
                    )
                    when (documentTab) {
                        0 -> {
                            DropdownMenuItem(
                                text = { Text("Nova tela") },
                                leadingIcon = { Icon(Icons.Default.AddBox, null) },
                                onClick = {
                                    showWorkspaceActions = false
                                    showNewProjectDialog = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Salvar e abrir projetos") },
                                leadingIcon = { Icon(Icons.Default.FolderOpen, null) },
                                onClick = {
                                    showWorkspaceActions = false
                                    showProjectManager = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Importar imagem") },
                                leadingIcon = { Icon(Icons.Default.Image, null) },
                                onClick = {
                                    showWorkspaceActions = false
                                    imagePickerLauncher.launch("image/*")
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Exportar…") },
                                leadingIcon = { Icon(Icons.Default.Share, null) },
                                onClick = {
                                    showWorkspaceActions = false
                                    showExportDialog = true
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "esenho v${context.getString(R.string.app_version).substringBefore('-')}"
                                    )
                                },
                                leadingIcon = { Icon(Icons.Default.Info, null) },
                                enabled = false,
                                onClick = {},
                            )
                        }
                        1 -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "Guias, grade e simetria",
                                    Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Box {
                                    TooltipIconButton(
                                        onClick = { showAssistMenu = true },
                                        description = "Auxiliares: guias, grade e simetria",
                                        modifier = Modifier.size(40.dp),
                                    ) {
                                        Icon(
                                            Icons.Default.Tune,
                                            "Auxiliares",
                                            modifier = Modifier.size(20.dp),
                                            tint =
                                                if (
                                                    pixelArtGrid ||
                                                        symmetryMode != SymmetryMode.OFF ||
                                                        engine.guideSnapEnabled
                                                )
                                                    MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showAssistMenu,
                                        onDismissRequest = { showAssistMenu = false },
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Guias de traçado") },
                                            leadingIcon = { Icon(Icons.Default.Straighten, null) },
                                            onClick = {
                                                showAssistMenu = false
                                                showGuidesMenu = true
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Grade Pixel Art") },
                                            leadingIcon = { Icon(Icons.Default.GridOn, null) },
                                            trailingIcon =
                                                if (pixelArtGrid) {
                                                    { Icon(Icons.Default.Check, null) }
                                                } else null,
                                            onClick = {
                                                engine.pixelArtGrid = !engine.pixelArtGrid
                                                refreshState()
                                                showAssistMenu = false
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = {
                                                Text("Simetria · ${symmetryMode.displayName}")
                                            },
                                            leadingIcon = { Icon(Icons.Default.Stream, null) },
                                            onClick = {
                                                showAssistMenu = false
                                                showSymmetryMenu = true
                                            },
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showGuidesMenu,
                                        onDismissRequest = { showGuidesMenu = false },
                                    ) {
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    if (engine.guideSnapEnabled)
                                                        "Desativar aderência"
                                                    else "Ativar aderência"
                                                )
                                            },
                                            onClick = {
                                                engine.guideSnapEnabled = !engine.guideSnapEnabled
                                                showGuidesMenu = false
                                                canvasViewRef?.invalidate()
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Aderir a todas as guias visíveis") },
                                            leadingIcon = {
                                                Icon(
                                                    if (engine.snapToAllVisibleGuides)
                                                        Icons.Default.CheckBox
                                                    else Icons.Default.CheckBoxOutlineBlank,
                                                    null,
                                                )
                                            },
                                            onClick = {
                                                engine.snapToAllVisibleGuides =
                                                    !engine.snapToAllVisibleGuides
                                                engine.guideSnapEnabled = true
                                                showGuidesMenu = false
                                                canvasViewRef?.invalidate()
                                            },
                                        )
                                        HorizontalDivider()
                                        listOf(
                                                DrawingGuideType.LINE to "Criar linha",
                                                DrawingGuideType.CURVE to "Criar curva livre",
                                                DrawingGuideType.ELLIPSE to "Criar elipse",
                                                DrawingGuideType.SPHERE to "Criar esfera",
                                            )
                                            .forEach { (type, label) ->
                                                DropdownMenuItem(
                                                    text = { Text(label) },
                                                    onClick = {
                                                        engine.guideCreationType = type
                                                        engine.guideSnapEnabled = true
                                                        showGuidesMenu = false
                                                        canvasViewRef?.invalidate()
                                                    },
                                                )
                                            }
                                        key(guideMenuRevision) {
                                            if (engine.canvasGuides.isNotEmpty()) {
                                                HorizontalDivider()
                                                engine.canvasGuides.indices.forEach { index ->
                                                    val isGuideSelected =
                                                        engine.snapToAllVisibleGuides ||
                                                            index in engine.snapGuideIndices
                                                    val guideTypeName =
                                                        when (engine.canvasGuides[index].type) {
                                                            DrawingGuideType.LINE -> "Linha"
                                                            DrawingGuideType.CURVE -> "Curva"
                                                            DrawingGuideType.ELLIPSE -> "Elipse"
                                                            DrawingGuideType.SPHERE -> "Esfera"
                                                        }
                                                    DropdownMenuItem(
                                                        text = {
                                                            Text(
                                                                "Guia ${index + 1} · $guideTypeName"
                                                            )
                                                        },
                                                        leadingIcon = {
                                                            Icon(
                                                                if (isGuideSelected)
                                                                    Icons.Default.CheckBox
                                                                else
                                                                    Icons.Default
                                                                        .CheckBoxOutlineBlank,
                                                                contentDescription =
                                                                    if (isGuideSelected)
                                                                        "Aderência ativada"
                                                                    else "Aderência desativada",
                                                            )
                                                        },
                                                        trailingIcon = {
                                                            IconButton(
                                                                onClick = {
                                                                    engine.removeCanvasGuide(index)
                                                                    guideMenuRevision++
                                                                    canvasViewRef?.invalidate()
                                                                },
                                                                modifier = Modifier.size(32.dp),
                                                            ) {
                                                                Icon(
                                                                    Icons.Default.DeleteOutline,
                                                                    contentDescription =
                                                                        "Apagar guia",
                                                                    modifier = Modifier.size(18.dp),
                                                                    tint =
                                                                        MaterialTheme.colorScheme
                                                                            .error,
                                                                )
                                                            }
                                                        },
                                                        onClick = {
                                                            if (engine.snapToAllVisibleGuides) {
                                                                engine.snapToAllVisibleGuides =
                                                                    false
                                                                engine.snapGuideIndices.clear()
                                                                engine.snapGuideIndices.addAll(
                                                                    engine.canvasGuides.indices
                                                                )
                                                            }
                                                            if (isGuideSelected)
                                                                engine.snapGuideIndices.remove(
                                                                    index
                                                                )
                                                            else engine.snapGuideIndices.add(index)
                                                            engine.activeCanvasGuideIndex = index
                                                            engine.guideSnapEnabled = true
                                                            guideMenuRevision++
                                                            canvasViewRef?.invalidate()
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    DropdownMenu(
                                        expanded = showSymmetryMenu,
                                        onDismissRequest = { showSymmetryMenu = false },
                                    ) {
                                        SymmetryMode.values().forEach { mode ->
                                            DropdownMenuItem(
                                                text = { Text(mode.displayName) },
                                                trailingIcon =
                                                    if (symmetryMode == mode) {
                                                        { Icon(Icons.Default.Check, null) }
                                                    } else null,
                                                onClick = {
                                                    showSymmetryMenu = false
                                                    engine.symmetryMode = mode
                                                    refreshState()
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                            DropdownMenuItem(
                                text = { Text("Redimensionar Tela...") },
                                leadingIcon = { Icon(Icons.Default.AspectRatio, null) },
                                onClick = {
                                    showWorkspaceActions = false
                                    showCanvasResizeDialog = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Resetar Zoom & Posição") },
                                leadingIcon = { Icon(Icons.Default.CenterFocusStrong, null) },
                                onClick = {
                                    showWorkspaceActions = false
                                    canvasViewRef?.resetView()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Espelhar Tela Horizontal") },
                                leadingIcon = { Icon(Icons.Default.Flip, null) },
                                onClick = {
                                    showWorkspaceActions = false
                                    engine.flipCanvasH()
                                    refreshState()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Espelhar Tela Vertical") },
                                leadingIcon = { Icon(Icons.Default.FlipCameraAndroid, null) },
                                onClick = {
                                    showWorkspaceActions = false
                                    engine.flipCanvasV()
                                    refreshState()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Remover todas as guias") },
                                leadingIcon = { Icon(Icons.Default.DeleteOutline, null) },
                                enabled = engine.canvasGuides.isNotEmpty(),
                                onClick = {
                                    showWorkspaceActions = false
                                    engine.canvasGuides.clear()
                                    engine.snapGuideIndices.clear()
                                    engine.snapToAllVisibleGuides = false
                                    engine.activeCanvasGuideIndex = -1
                                    canvasViewRef?.invalidate()
                                },
                            )
                        }
                        else -> {
                            DropdownMenuItem(
                                text = { Text("Selecionar Tudo") },
                                leadingIcon = { Icon(Icons.Default.SelectAll, null) },
                                onClick = {
                                    showWorkspaceActions = false
                                    engine.selectAll()
                                    refreshState()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Inverter Seleção") },
                                leadingIcon = { Icon(Icons.Default.InvertColors, null) },
                                onClick = {
                                    showWorkspaceActions = false
                                    engine.invertSelection()
                                    refreshState()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Colar seleção") },
                                leadingIcon = { Icon(Icons.Default.ContentPaste, null) },
                                enabled = canPasteSelection,
                                onClick = {
                                    showWorkspaceActions = false
                                    engine.pasteSelectionClipboard()
                                    refreshState()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Limpar Camada Atual") },
                                leadingIcon = { Icon(Icons.Default.DeleteSweep, null) },
                                onClick = {
                                    showWorkspaceActions = false
                                    showClearLayerConfirm = true
                                },
                            )
                        }
                    }
                }
                }
            )
        }
        }

        // Modals & Drawers
        if (showClearLayerConfirm) {
            AlertDialog(
                onDismissRequest = { showClearLayerConfirm = false },
                title = { Text("Limpar camada?") },
                text = { Text("Todo o conteúdo da camada atual será removido.") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            engine.clearActiveLayer()
                            showClearLayerConfirm = false
                            refreshState()
                        }
                    ) {
                        Text("Limpar", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showClearLayerConfirm = false }) { Text("Cancelar") }
                },
            )
        }
        if (showCreateBrushTipDialog) {
            AlertDialog(
                onDismissRequest = { showCreateBrushTipDialog = false },
                title = { Text("Criar ponta de pincel") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("A área selecionada será salva como um preset personalizado.")
                        OutlinedTextField(
                            value = customBrushTipName,
                            onValueChange = { customBrushTipName = it.take(40) },
                            label = { Text("Nome da ponta") },
                            singleLine = true,
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = customBrushTipName.isNotBlank(),
                        onClick = {
                            val created = engine.createBrushTipFromSelection(customBrushTipName)
                            showCreateBrushTipDialog = false
                            if (created) {
                                currentTool = ToolMode.BRUSH
                                engine.currentTool = ToolMode.BRUSH
                                Toast.makeText(
                                        context,
                                        "Ponta criada e salva nos presets",
                                        Toast.LENGTH_SHORT,
                                    )
                                    .show()
                            } else {
                                Toast.makeText(
                                        context,
                                        "Não foi possível criar a ponta (limite de 2048 px por lado)",
                                        Toast.LENGTH_LONG,
                                    )
                                    .show()
                            }
                            refreshState()
                        },
                    ) {
                        Text("Criar")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showCreateBrushTipDialog = false }) { Text("Cancelar") }
                },
            )
        }
        if (showSelectionFeatherDialog) {
            AlertDialog(
                onDismissRequest = { showSelectionFeatherDialog = false },
                title = { Text("Suavizar borda da seleção") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Raio: ${selectionFeatherRadius.toInt()} px",
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Slider(
                            value = selectionFeatherRadius,
                            onValueChange = { selectionFeatherRadius = it },
                            valueRange = 1f..16f,
                            steps = 14,
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            engine.featherSelection(selectionFeatherRadius.toInt())
                            showSelectionFeatherDialog = false
                            refreshState()
                        }
                    ) {
                        Text("Aplicar")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showSelectionFeatherDialog = false }) {
                        Text("Cancelar")
                    }
                },
            )
        }
        if (showCreateGrainDialog) {
            AlertDialog(
                onDismissRequest = { showCreateGrainDialog = false },
                title = { Text("Criar textura de grão") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("A seleção será salva como textura do preset personalizado.")
                        OutlinedTextField(
                            value = customGrainName,
                            onValueChange = { customGrainName = it.take(40) },
                            label = { Text("Nome da textura") },
                            singleLine = true,
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = customGrainName.isNotBlank(),
                        onClick = {
                            val created = engine.createGrainTextureFromSelection(customGrainName)
                            showCreateGrainDialog = false
                            if (created) {
                                currentTool = ToolMode.BRUSH
                                engine.currentTool = ToolMode.BRUSH
                                Toast.makeText(
                                        context,
                                        "Textura criada e salva nos presets",
                                        Toast.LENGTH_SHORT,
                                    )
                                    .show()
                            } else {
                                Toast.makeText(
                                        context,
                                        "Não foi possível criar a textura (limite de 2048 px por lado)",
                                        Toast.LENGTH_LONG,
                                    )
                                    .show()
                            }
                            refreshState()
                        },
                    ) {
                        Text("Criar")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showCreateGrainDialog = false }) { Text("Cancelar") }
                },
            )
        }
        if (showCanvasResizeDialog) {
            CanvasResizeDialog(
                currentWidth = engine.width,
                currentHeight = engine.height,
                onConfirm = { newWidth, newHeight, resample ->
                    val ok = engine.resizeCanvas(newWidth, newHeight, resample)
                    if (ok) {
                        canvasViewRef?.resetView()
                        refreshState()
                    }
                    ok
                },
                onDismiss = { showCanvasResizeDialog = false },
            )
        }
        if (showProjectManager) {
            AlertDialog(
                onDismissRequest = { showProjectManager = false },
                confirmButton = {},
                text = {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    EditorPanelHeader("Seus projetos", { showProjectManager = false })
                    Text(
                        "Continue uma criação ou guarde uma cópia editável com camadas e animação.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    WorkspaceActionButton(
                        description = "Salvar projeto editável",
                        emphasized = true,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            showProjectManager = false
                            saveProjectLauncher.launch("esenho.esenho")
                        },
                    ) {
                        Icon(Icons.Default.Save, null)
                    }
                    WorkspaceActionButton(
                        description = "Abrir um projeto",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            showProjectManager = false
                            openProjectLauncher.launch(
                                arrayOf("application/x-esenho", "application/octet-stream", "*/*")
                            )
                        },
                    ) {
                        Icon(Icons.Default.FolderOpen, null)
                    }
                    WorkspaceActionButton(
                        description = "Restaurar cópia automática",
                        modifier = Modifier.fillMaxWidth(),
                        enabled = context.filesDir.resolve("autosave.esenho").exists(),
                        onClick = {
                            showProjectManager = false
                            runCatching {
                                    context.filesDir.resolve("autosave.esenho").inputStream().use {
                                        EsenhoProjectIO.load(engine, it)
                                    }
                                }
                                .onSuccess {
                                    refreshState()
                                    Toast.makeText(
                                            context,
                                            "Autosave restaurado",
                                            Toast.LENGTH_SHORT,
                                        )
                                        .show()
                                }
                                .onFailure {
                                    Toast.makeText(
                                            context,
                                            "Falha ao restaurar autosave: ${it.message}",
                                            Toast.LENGTH_LONG,
                                        )
                                        .show()
                                }
                        },
                    ) {
                        Icon(Icons.Default.History, null)
                    }
                    Text(
                        "Uma cópia de recuperação é salva a cada 5 minutos.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                }
            )
        }
        if (showNewProjectDialog) {
            NewProjectDialog(
                currentW = engine.width,
                currentH = engine.height,
                onConfirm = { w, h, bg ->
                    showNewProjectDialog = false
                    engine.createDocument(w,h,bg)
                    canvasViewRef?.centerCanvas()
                    refreshState()
                },
                onDismiss = { showNewProjectDialog = false },
            )
        }


        if (showExportDialog) {
            NativeExportDialog(
                engine = engine,
                onExport = { req ->
                    if (req.format == NativeExportRequest.Format.SVG && req.svgContent != null) {
                        pendingSvgExport = req.svgContent
                        saveSvgLauncher.launch("esenho_${System.currentTimeMillis()}.svg")
                    } else {
                        onExport(req)
                    }
                },
                onDismiss = { showExportDialog = false },
            )
        }

        if (showThemeDialog && themeController != null) {
            ThemeSettingsDialog(
                controller = themeController,
                onDismiss = { showThemeDialog = false },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TooltipIconButton(
    onClick: () -> Unit,
    description: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconButtonColors = IconButtonDefaults.iconButtonColors(),
    content: @Composable () -> Unit,
) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(description, fontSize = 11.sp) } },
        state = rememberTooltipState(),
    ) {
        IconButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            colors = colors,
            content = content,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolNavButton(
    icon: ImageVector? = null,
    painter: Painter? = null,
    isSelected: Boolean,
    description: String,
    onClick: () -> Unit,
) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(description, fontSize = 11.sp) } },
        state = rememberTooltipState(),
    ) {
        IconButton(
            onClick = onClick,
            colors =
                IconButtonDefaults.iconButtonColors(
                    containerColor =
                        if (isSelected) MaterialTheme.colorScheme.primaryContainer
                        else Color.Transparent,
                    contentColor =
                        if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurface,
                ),
            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(6.dp)),
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = description, modifier = Modifier.size(19.dp))
            } else if (painter != null) {
                Icon(painter, contentDescription = description, modifier = Modifier.size(19.dp))
            }
        }
    }
}
