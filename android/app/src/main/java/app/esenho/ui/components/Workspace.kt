package app.esenho.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.esenho.nativeengine.EsenhoEngine
import app.esenho.nativeengine.EsenhoStorageManager.SideSliderSetting
import app.esenho.nativeengine.ToolMode
import app.esenho.nativeengine.VectorGuideTool

enum class WorkspacePanel(val title: String, val icon: ImageVector) {
    BRUSHES("Pincéis", Icons.Default.Brush),
    COLOR("Cores", Icons.Default.Palette),
    LAYERS("Camadas", Icons.Default.Layers),
    EFFECTS("Efeitos", Icons.Default.AutoAwesome),
    SCRIPTS("Scripts", Icons.Default.Code),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CompactControls(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalMinimumInteractiveComponentEnforcement provides false,
        content = content,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CompactBarSurface(
    modifier: Modifier = Modifier,
    scrollable: Boolean = false,
    dense: Boolean = false,
    wrapContent: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val barHeight = if (dense) WorkspaceStyle.DenseBarHeight else WorkspaceStyle.BarHeight
    val barPadding = if (dense) WorkspaceStyle.DenseBarPadding else WorkspaceStyle.BarPadding
    CompactControls {
        Surface(color = MaterialTheme.colorScheme.surface, modifier = modifier.fillMaxWidth()) {
            if (wrapContent) {
                FlowRow(
                    Modifier.fillMaxWidth().heightIn(min = barHeight).padding(horizontal = barPadding, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(WorkspaceStyle.ItemGap),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) { content() }
            } else Row(
                Modifier.fillMaxWidth().height(barHeight).padding(horizontal = barPadding)
                    .then(if (scrollable) Modifier.horizontalScroll(rememberScrollState()) else Modifier),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(WorkspaceStyle.ItemGap),
                content = content,
            )
        }
    }
}

@Composable
fun WorkspaceHeader(
    dimensions: String,
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onDocument: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
) {
    CompactControls {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Row(
                Modifier.fillMaxWidth().height(WorkspaceStyle.HeaderHeight).padding(horizontal = WorkspaceStyle.BarPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier.weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onDocument)
                        .padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        Icons.Default.FolderOpen,
                        "Documento",
                        Modifier.size(17.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        dimensions,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.size((36f * WorkspaceStyle.barScale).dp)) {
                    Icon(Icons.AutoMirrored.Filled.Undo, "Desfazer", Modifier.size(WorkspaceStyle.BarIconSize))
                }
                IconButton(onClick = onRedo, enabled = canRedo, modifier = Modifier.size((36f * WorkspaceStyle.barScale).dp)) {
                    Icon(Icons.AutoMirrored.Filled.Redo, "Refazer", Modifier.size(WorkspaceStyle.BarIconSize))
                }
                actions()
            }
        }
    }
}

internal fun workspaceToolIcon(mode: ToolMode): ImageVector =
    when (mode) {
        ToolMode.BRUSH -> Icons.Default.Brush
        ToolMode.ERASER -> EraserIcon
        ToolMode.SMUDGE -> SmudgeIcon
        ToolMode.BLEND -> BlendIcon
        ToolMode.FILL -> Icons.Default.FormatColorFill
        ToolMode.LASSO_FILL -> LassoFillIcon
        ToolMode.EYEDROPPER -> Icons.Default.Colorize
        ToolMode.TRANSFORM -> Icons.Default.OpenWith
        ToolMode.PAN -> Icons.Default.PanTool
        ToolMode.LINE -> Icons.Default.HorizontalRule
        ToolMode.RECTANGLE -> Icons.Default.CropSquare
        ToolMode.ELLIPSE -> Icons.Default.Circle
        ToolMode.SELECT_RECT -> SelectRectIcon
        ToolMode.SELECT_ELLIPSE -> SelectEllipseIcon
        ToolMode.SELECT_LASSO -> SelectLassoIcon
        ToolMode.SELECT_BRUSH_MASK -> SelectBrushIcon
        ToolMode.SELECT_WAND -> SelectWandIcon
        ToolMode.ERASE_RECTANGLE -> EraseRectIcon
        ToolMode.ERASE_ELLIPSE -> EraseEllipseIcon
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkspaceToolPicker(
    current: ToolMode,
    expanded: Boolean,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    onTool: (ToolMode) -> Unit,
) {
    val groups =
        listOf(
            "Pintura" to
                listOf(
                    ToolMode.BRUSH,
                    ToolMode.ERASER,
                    ToolMode.FILL,
                    ToolMode.SMUDGE,
                    ToolMode.BLEND,
                ),
            "Seleção" to
                listOf(
                    ToolMode.SELECT_RECT,
                    ToolMode.SELECT_ELLIPSE,
                    ToolMode.SELECT_LASSO,
                    ToolMode.SELECT_BRUSH_MASK,
                    ToolMode.SELECT_WAND,
                    ToolMode.LASSO_FILL,
                ),
            "Formas" to
                listOf(
                    ToolMode.LINE,
                    ToolMode.RECTANGLE,
                    ToolMode.ELLIPSE,
                    ToolMode.ERASE_RECTANGLE,
                    ToolMode.ERASE_ELLIPSE,
                ),
            "Navegação" to listOf(ToolMode.TRANSFORM, ToolMode.EYEDROPPER, ToolMode.PAN),
        )
    Box {
        IconButton(onClick = onOpen, modifier = Modifier.size(36.dp)) {
            Icon(
                workspaceToolIcon(current),
                "Ferramentas: ${current.displayName}",
                Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        AnchoredWorkspacePopup(
            expanded,
            onDismiss,
            modifier = Modifier.width(312.dp).heightIn(max = 420.dp),
            contentPadding = PaddingValues(vertical = 8.dp),
        ) {
            groups.forEach { (title, modes) ->
                Text(
                    title,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
                FlowRow(
                    Modifier.padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    modes.forEach { mode ->
                        Surface(
                            onClick = { onTool(mode) },
                            modifier = Modifier.width(96.dp).heightIn(min = 40.dp),
                            shape = RoundedCornerShape(3.dp),
                            color =
                                if (mode == current) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Row(
                                Modifier.padding(5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(workspaceToolIcon(mode), null, Modifier.size(16.dp))
                                Text(
                                    mode.displayName,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WorkspaceProperties(
    toolName: String,
    onToolOptions: () -> Unit,
    brushName: String,
    color: Int,
    engine: EsenhoEngine,
    configuredSliders: List<SideSliderSetting>,
    revision: Int,
    quickSlidersOpen: Boolean,
    onDismissQuickSliders: () -> Unit,
    onParameterChanged: (Int, Boolean) -> Unit,
    onMoveParameter: (String, Int) -> Unit,
    onReorderFinished: () -> Unit,
    onTogglePin: (String) -> Unit,
    onBrush: () -> Unit,
    onColor: () -> Unit,
    onBrushProperties: () -> Unit,
    activePanel: WorkspacePanel?,
    onLayers: () -> Unit,
    onAnimation: () -> Unit,
    onEffects: () -> Unit,
    onScripts: () -> Unit,
    quickScripts: List<app.esenho.scripting.NativeScriptPreset> = emptyList(),
    onRunQuickScript: (app.esenho.scripting.NativeScriptPreset) -> Unit = {},
    onOpenScripts: () -> Unit = onScripts,
    quickSlidersTab: Int = 1,
    onQuickSlidersTabChange: (Int) -> Unit = {},
    favoriteBrushIds: Set<String> = emptySet(),
    requestedBrushSection: BrushSection? = null,
    onToggleFavorite: (String) -> Unit = {},
    quickSlidersCurveParamId: Int? = null,
    toolsVisible: Boolean = true,
    onToggleTools: () -> Unit = {},
    animationBarVisible: Boolean = false,
    onToggleAnimationBar: () -> Unit = {},
    layersBarVisible: Boolean = false,
    onToggleLayersBar: () -> Unit = {},
) {
    val relevantSliders = relevantQuickSliders(engine, configuredSliders)
    val pinnedSliders = relevantSliders.filter { it.pinned }
    CompactControls {
        CompactBarSurface(Modifier.semantics { contentDescription = "Barra de parâmetros" }) {
            Row(
                Modifier.weight(1f).height(WorkspaceStyle.ItemHeight),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(WorkspaceStyle.ItemGap),
            ) {
                Box {
                    IconButton(onClick = onBrush, modifier = Modifier.size(WorkspaceStyle.ButtonSize)) {
                        Icon(Icons.Default.Brush, "Pincéis e presets", Modifier.size(18.dp))
                    }
                    AnchoredWorkspacePopup(
                        quickSlidersOpen,
                        onDismissQuickSliders,
                        modifier = Modifier.width(300.dp),
                        focusable = true,
                        scrollContent = false,
                        contentPadding = PaddingValues(vertical = 8.dp),
                    ) {
                        QuickParameterSliders(
                            engine,
                            relevantSliders,
                            revision,
                            onParameterChanged,
                            onMoveParameter,
                            onReorderFinished,
                            onTogglePin,
                            quickScripts,
                            onRunQuickScript,
                            onOpenScripts,
                            quickSlidersTab,
                            onQuickSlidersTabChange,
                            favoriteBrushIds,
                            onToggleFavorite,
                            quickSlidersCurveParamId,
                            requestedBrushSection,
                        )
                    }
                }
                Row(
                    Modifier.weight(1f).height(WorkspaceStyle.ItemHeight).horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(WorkspaceStyle.ItemGap),
                ) {
                    pinnedSliders.forEach { setting ->
                        Box(
                            Modifier.width(WorkspaceStyle.ParameterWidth)
                                .height(WorkspaceStyle.ItemHeight)
                        ) {
                            QuickParameterTrigger(
                                engine,
                                setting,
                                revision,
                                onParameterChanged,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WorkspaceOverflowMenu(
    toolName: String,
    toolsVisible: Boolean,
    onToggleTools: () -> Unit,
    animationBarVisible: Boolean,
    onToggleAnimationBar: () -> Unit,
    layersBarVisible: Boolean,
    onToggleLayersBar: () -> Unit,
    swatchesBarVisible: Boolean,
    onToggleSwatchesBar: () -> Unit,
    onToolOptions: () -> Unit,
    onColor: () -> Unit,
    onBrush: () -> Unit,
    onEffects: () -> Unit,
    selectionBarVisible: Boolean = false,
    onToggleSelectionBar: () -> Unit = {},
    vectorGuideBarVisible: Boolean = false,
    onToggleVectorGuideBar: () -> Unit = {},
    guidesBarVisible: Boolean = false,
    onToggleGuidesBar: () -> Unit = {},
    virtualMouseEnabled: Boolean = false,
    onToggleVirtualMouse: () -> Unit = {},
    largeHandles: Boolean = false,
    onToggleLargeHandles: () -> Unit = {},
    uiScale: Float = 1f,
    onUiScaleChange: (Float) -> Unit = {},
    barScale: Float = 1f,
    onBarScaleChange: (Float) -> Unit = {},
) {
    var more by remember { mutableStateOf(false) }
    var uiScaleDraft by remember(uiScale) { mutableFloatStateOf(uiScale) }
    var barScaleDraft by remember(barScale) { mutableFloatStateOf(barScale) }
    Box {
    IconButton(onClick = { more = true }, modifier = Modifier.size((36f * WorkspaceStyle.barScale).dp)) {
        Icon(Icons.Default.MoreHoriz, "Opções da interface", Modifier.size(WorkspaceStyle.ToolIconSize))
    }
    AnchoredWorkspacePopup(more, { more = false }, modifier = Modifier.width(272.dp)) {
        DropdownMenuItem(
            text = { Text("Opções: $toolName") },
            onClick = { more = false; onToolOptions() },
            leadingIcon = { Icon(Icons.Default.Settings, null) },
        )
        DropdownMenuItem(
            text = { Text("Cores") },
            onClick = { more = false; onColor() },
            leadingIcon = { Icon(Icons.Default.Palette, null) },
        )
        DropdownMenuItem(
            text = { Text("Pincéis e presets") },
            onClick = { more = false; onBrush() },
            leadingIcon = { Icon(Icons.Default.Brush, null) },
        )
        DropdownMenuItem(
            text = { Text("Efeitos") },
            onClick = { more = false; onEffects() },
            leadingIcon = { Icon(Icons.Default.AutoAwesome, null) },
        )
        DropdownMenuItem(
            text = { Text(if (virtualMouseEnabled) "Modo Normal (Toque direto)" else "Modo Trackpad (Mouse Virtual)") },
            onClick = { more = false; onToggleVirtualMouse() },
            leadingIcon = { Icon(Icons.Default.Mouse, null) },
            trailingIcon = if (virtualMouseEnabled) {
                { Icon(Icons.Default.Check, null) }
            } else null,
        )
        HorizontalDivider()
        DropdownMenuItem(
            text = { Text("Nós e alças grandes") },
            onClick = { onToggleLargeHandles() },
            leadingIcon = { Icon(Icons.Default.CenterFocusStrong, null) },
            trailingIcon = if (largeHandles) {
                { Icon(Icons.Default.Check, null) }
            } else null,
        )
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Escala da interface", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
                if (kotlin.math.abs(uiScale - 1f) > 0.02f) {
                    Text(
                        "100%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.clickable { uiScaleDraft = 1f; onUiScaleChange(1f) }.padding(end = 8.dp),
                    )
                }
                Text(
                    "${(kotlin.math.round(uiScaleDraft * 20f) * 5f).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            WorkspaceSlider(
                value = uiScaleDraft,
                onValueChange = { uiScaleDraft = it },
                valueRange = 0.75f..1.5f,
                onValueChangeFinished = {
                    val snapped = (kotlin.math.round(uiScaleDraft * 20f) / 20f).coerceIn(0.75f, 1.5f)
                    uiScaleDraft = snapped
                    onUiScaleChange(snapped)
                },
            )
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Tamanho das barras", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
                if (kotlin.math.abs(barScale - 1f) > 0.02f) {
                    Text(
                        "100%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.clickable { barScaleDraft = 1f; onBarScaleChange(1f) }.padding(end = 8.dp),
                    )
                }
                Text(
                    "${(kotlin.math.round(barScaleDraft * 20f) * 5f).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            WorkspaceSlider(
                value = barScaleDraft,
                onValueChange = {
                    barScaleDraft = it
                    val snapped = (kotlin.math.round(it * 20f) / 20f).coerceIn(0.85f, 1.5f)
                    if (kotlin.math.abs(snapped - barScale) >= 0.04f) onBarScaleChange(snapped)
                },
                valueRange = 0.85f..1.5f,
                onValueChangeFinished = {
                    val snapped = (kotlin.math.round(barScaleDraft * 20f) / 20f).coerceIn(0.85f, 1.5f)
                    barScaleDraft = snapped
                    onBarScaleChange(snapped)
                },
            )
        }
        HorizontalDivider()
        listOf(
            Triple(if (selectionBarVisible) "Ocultar barra de seleção" else "Mostrar barra de seleção", selectionBarVisible, onToggleSelectionBar),
            Triple(if (vectorGuideBarVisible) "Ocultar ferramentas de guia" else "Mostrar ferramentas de guia", vectorGuideBarVisible, onToggleVectorGuideBar),
            Triple(if (guidesBarVisible) "Ocultar lista de guias" else "Mostrar lista de guias", guidesBarVisible, onToggleGuidesBar),
            Triple(if (animationBarVisible) "Ocultar barra de animação" else "Mostrar barra de animação", animationBarVisible, onToggleAnimationBar),
            Triple(if (layersBarVisible) "Ocultar barra de camadas" else "Mostrar barra de camadas", layersBarVisible, onToggleLayersBar),
            Triple(if (toolsVisible) "Ocultar ferramentas" else "Mostrar ferramentas", toolsVisible, onToggleTools),
            Triple(if (swatchesBarVisible) "Ocultar barra de cores" else "Mostrar barra de cores", swatchesBarVisible, onToggleSwatchesBar),
        ).forEach { (label, visible, toggle) ->
            DropdownMenuItem(
                text = { Text(label) },
                onClick = { toggle(); more = false },
                leadingIcon = {
                    Icon(
                        if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        null,
                    )
                },
            )
        }
    }
    }
}

@Composable
private fun CompactPanelButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(36.dp),
        colors =
            IconButtonDefaults.iconButtonColors(
                containerColor =
                    if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                contentColor =
                    if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
            ),
    ) {
        Icon(icon, label, Modifier.size(19.dp))
    }
}

@Composable
fun WorkspaceInspector(
    panel: WorkspacePanel,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
    onResize: ((Float) -> Unit)? = null,
    sideDock: Boolean = false,
    onToggleResize: (() -> Unit)? = null,
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp),
        border =
            androidx.compose.foundation.BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            ),
    ) {
        CompactControls {
            if (sideDock) {
                Row(Modifier.fillMaxSize()) {
                    if (onResize != null) DockResizeHandle(true, onResize, onToggleResize)
                    Box(Modifier.weight(1f).fillMaxHeight()) { key(panel) { content() } }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    if (onResize != null) DockResizeHandle(false, onResize, onToggleResize)
                    Box(Modifier.weight(1f)) { key(panel) { content() } }
                }
            }
        }
    }
}

@Composable
private fun DockResizeHandle(
    sideDock: Boolean,
    onResize: (Float) -> Unit,
    onToggle: (() -> Unit)?,
) {
    // Size changes recompose this handle during a drag. Keep the gesture coroutine
    // alive and use fresh callbacks so every delta reaches the current size state.
    val latestResize by rememberUpdatedState(onResize)
    val latestToggle by rememberUpdatedState(onToggle)
    val step = with(LocalDensity.current) { 32.dp.toPx() }
    Box(
        Modifier.then(
                if (sideDock) Modifier.width(16.dp).fillMaxHeight()
                else Modifier.fillMaxWidth().height(20.dp)
            )
            .pointerInput(sideDock) {
                if (sideDock)
                    detectHorizontalDragGestures { change, amount ->
                        change.consume()
                        latestResize(amount)
                    }
                else
                    detectVerticalDragGestures { change, amount ->
                        change.consume()
                        latestResize(amount)
                    }
            }
            .then(if (onToggle != null) Modifier.clickable { latestToggle?.invoke() } else Modifier)
            .semantics {
                contentDescription =
                    if (sideDock) "Arraste para ajustar a largura do painel"
                    else "Arraste para ajustar a altura do painel"
                customActions =
                    listOf(
                        CustomAccessibilityAction("Aumentar painel") {
                            latestResize(-step)
                            true
                        },
                        CustomAccessibilityAction("Diminuir painel") {
                            latestResize(step)
                            true
                        },
                    )
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.then(
                    if (sideDock) Modifier.width(3.dp).height(32.dp)
                    else Modifier.width(32.dp).height(3.dp)
                )
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.outline)
        )
    }
}

/** All workspace panels can live in the same inspector without opening another modal. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkspacePanelContainer(
    embedded: Boolean,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (embedded)
        Column(
            Modifier.fillMaxSize().padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            content = content,
        )
    else
        androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(8.dp),
                    content = content,
                )
            }
        }
}

@Composable
fun WorkspaceDialogContainer(
    embedded: Boolean,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    if (embedded) content() else Dialog(onDismissRequest = onDismiss, content = content)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkspaceSectionTabs(labels: List<String>, active: Int, onSelect: (Int) -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(WorkspaceStyle.ItemGap),
        verticalArrangement = Arrangement.spacedBy(WorkspaceStyle.ItemGap),
    ) {
        labels.forEachIndexed { index, label ->
            val selected = active == index
            Surface(
                onClick = { onSelect(index) },
                shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
                color =
                    if (selected) MaterialTheme.colorScheme.surfaceVariant
                    else Color.Transparent,
                contentColor =
                    if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
            ) {
                Text(
                    label,
                    Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun WorkspaceActionButton(
    onClick: () -> Unit,
    description: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    emphasized: Boolean = false,
    content: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 36.dp),
        shape = RoundedCornerShape(3.dp),
        color =
            if (emphasized) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (enabled) 0.7f else 0.3f),
        contentColor =
            if (emphasized) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.38f),
    ) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            content()
            Text(
                description,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private class ToolbarTool(
    val label: String,
    val icon: ImageVector,
    val selected: Boolean,
    val onClick: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorToolButton(
    checked: Boolean,
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
    ) {
        FilledIconToggleButton(
            checked = checked,
            onCheckedChange = { onClick() },
            modifier = Modifier.size(WorkspaceStyle.ButtonSize),
            shape = CircleShape,
            colors =
                IconButtonDefaults.filledIconToggleButtonColors(
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
        ) {
            Icon(icon, label, Modifier.size(WorkspaceStyle.ToolIconSize))
        }
    }
}

/** Tools occupy the bottom dock with horizontal scroll; shapes and selections use compact dropdowns. */
@Composable
fun EditorToolStrip(
    engine: EsenhoEngine,
    revision: Int,
    onTool: (ToolMode) -> Unit,
    onGuideToolActivated: () -> Unit = {},
    onChanged: () -> Unit,
) {
    @Suppress("UNUSED_EXPRESSION")
    revision
    var showTextDialog by remember { mutableStateOf(false) }
    var textValue by remember { mutableStateOf("Texto") }
    var textSize by remember { mutableStateOf("64") }
    var textFamily by remember { mutableStateOf("sans") }
    var textBold by remember { mutableStateOf(false) }
    var textItalic by remember { mutableStateOf(false) }
    var fontMenu by remember { mutableStateOf(false) }
    val fontFamilies = remember { engine.availableTextFonts() }

    val vgCtrl = engine.vectorGuideController
    val vgActive = vgCtrl.tool != VectorGuideTool.NONE
    val rasterTool = { tool: ToolMode ->
        ToolbarTool(tool.displayName, workspaceToolIcon(tool), !vgActive && engine.currentTool == tool) {
            vgCtrl.tool = VectorGuideTool.NONE
            vgCtrl.penGuideId = null
            onTool(tool)
            onChanged()
        }
    }
    fun toggleGuideTool(t: VectorGuideTool) {
        vgCtrl.tool = if (vgCtrl.tool == t) VectorGuideTool.NONE else t
        if (vgCtrl.tool != VectorGuideTool.PEN) vgCtrl.penGuideId = null
        if (vgCtrl.tool != VectorGuideTool.NONE) onGuideToolActivated()
        onChanged()
    }
    if (showTextDialog) {
        AlertDialog(
            onDismissRequest = { showTextDialog = false },
            title = { Text("Texto → Guia Vetorial") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = textValue, onValueChange = { textValue = it }, label = { Text("Texto") }, singleLine = true)
                    OutlinedTextField(value = textSize, onValueChange = { textSize = it }, label = { Text("Tamanho (px)") }, singleLine = true)
                    Box {
                        OutlinedButton(onClick = { fontMenu = true }) {
                            Text("Fonte: $textFamily ▾", style = MaterialTheme.typography.labelSmall)
                        }
                        DropdownMenu(expanded = fontMenu, onDismissRequest = { fontMenu = false }, modifier = Modifier.heightIn(max = 280.dp)) {
                            fontFamilies.forEach { fam ->
                                DropdownMenuItem(
                                    text = { Text(fam) },
                                    onClick = { textFamily = fam; fontMenu = false },
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = textBold, onClick = { textBold = !textBold }, label = { Text("Negrito") })
                        FilterChip(selected = textItalic, onClick = { textItalic = !textItalic }, label = { Text("Itálico") })
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showTextDialog = false
                    val sz = textSize.toFloatOrNull()?.coerceIn(8f, 400f) ?: 64f
                    if (textValue.isNotBlank()) {
                        engine.addTextVectorGuide(
                            textValue,
                            sz,
                            family = textFamily,
                            weight = if (textBold) "bold" else "normal",
                            style = if (textItalic) "italic" else "normal",
                        )
                        vgCtrl.tool = VectorGuideTool.TRANSFORM
                        onGuideToolActivated()
                        onChanged()
                    }
                }) { Text("Criar Guia") }
            },
            dismissButton = { TextButton(onClick = { showTextDialog = false }) { Text("Cancelar") } },
        )
    }
    val rasterTools = listOf(
        ToolMode.BRUSH,
        ToolMode.ERASER,
        ToolMode.SMUDGE,
        ToolMode.BLEND,
        ToolMode.FILL,
        ToolMode.LASSO_FILL,
    ).map(rasterTool)
    val selectionTools = listOf(
        ToolMode.SELECT_RECT,
        ToolMode.SELECT_ELLIPSE,
        ToolMode.SELECT_LASSO,
        ToolMode.SELECT_BRUSH_MASK,
        ToolMode.SELECT_WAND,
    ).map(rasterTool)
    val shapeTools = listOf(
        ToolMode.LINE,
        ToolMode.RECTANGLE,
        ToolMode.ELLIPSE,
        ToolMode.ERASE_RECTANGLE,
        ToolMode.ERASE_ELLIPSE,
    ).map(rasterTool)
    val utilityTools = listOf(
        ToolMode.EYEDROPPER,
        ToolMode.TRANSFORM,
        ToolMode.PAN,
    ).map(rasterTool)
    val guideShapes = listOf(
        VectorGuideTool.LINE to Icons.Default.HorizontalRule,
        VectorGuideTool.RECT to Icons.Default.CropSquare,
        VectorGuideTool.ELLIPSE to Icons.Default.Circle,
        VectorGuideTool.POLYGON to Icons.Default.Hexagon,
        VectorGuideTool.STAR to Icons.Default.Star,
    ).map { (tool, icon) ->
        ToolbarTool(tool.label, icon, vgCtrl.tool == tool) {
            vgCtrl.tool = tool
            vgCtrl.penGuideId = null
            onGuideToolActivated()
            onChanged()
        }
    }
    val guideTools = listOf(
        Triple(VectorGuideTool.PEN, "Guia: Caneta Bézier", PenToolIcon),
        Triple(VectorGuideTool.DRAW, "Guia: Traço Vetorial", Icons.Default.Brush),
        Triple(VectorGuideTool.NODES, "Guia: Editar Nós", NodeEditIcon),
        Triple(VectorGuideTool.REFINE, "Guia: Refinar", NodeRefineIcon),
        Triple(VectorGuideTool.TRANSFORM, "Guia: Mover/Escalar/Rotacionar", Icons.Default.OpenWith),
    ).map { (tool, label, icon) ->
        ToolbarTool(label, icon, vgCtrl.tool == tool) { toggleGuideTool(tool) }
    }
    CompactBarSurface(
        Modifier.semantics { contentDescription = "Barra de ferramentas" },
        scrollable = true,
    ) {
        rasterTools.forEach { tool ->
            EditorToolButton(tool.selected, tool.label, tool.icon, tool.onClick)
        }
        VerticalDivider(
            Modifier.height(18.dp).padding(horizontal = 2.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
        )
        guideTools.forEach { tool ->
            EditorToolButton(tool.selected, tool.label, tool.icon, tool.onClick)
        }
        EditorToolDropdown("Guia: Formas", guideShapes, defaultLabel = VectorGuideTool.RECT.label)
        EditorToolButton(false, "Guia: Texto", Icons.Default.Title) { showTextDialog = true }
        VerticalDivider(
            Modifier.height(18.dp).padding(horizontal = 2.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
        )
        EditorToolDropdown("Seleção", selectionTools)
        EditorToolDropdown("Formas", shapeTools, defaultLabel = ToolMode.RECTANGLE.displayName)
        VerticalDivider(
            Modifier.height(18.dp).padding(horizontal = 2.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
        )
        utilityTools.forEach { tool ->
            EditorToolButton(tool.selected, tool.label, tool.icon, tool.onClick)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorToolDropdown(
    familyLabel: String,
    tools: List<ToolbarTool>,
    defaultLabel: String = tools.first().label,
) {
    var expanded by remember { mutableStateOf(false) }
    var lastLabel by remember { mutableStateOf(defaultLabel) }
    val active = tools.firstOrNull { it.selected }
    LaunchedEffect(active?.label) { active?.let { lastLabel = it.label } }
    val last = active ?: tools.firstOrNull { it.label == lastLabel } ?: tools.first()
    val description = "$familyLabel: ${last.label}"
    Box {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
            tooltip = { PlainTooltip { Text(description) } },
            state = rememberTooltipState(),
        ) {
            Surface(
                onClick = { expanded = true },
                modifier = Modifier.height(WorkspaceStyle.ButtonSize)
                    .semantics { contentDescription = description },
                shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
                color =
                    if (active != null) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant,
                contentColor =
                    if (active != null) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
            ) {
                Row(
                    Modifier.padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    Icon(last.icon, null, Modifier.size(WorkspaceStyle.BarIconSize))
                    Icon(Icons.Default.ExpandMore, null, Modifier.size(WorkspaceStyle.DenseIconSize))
                }
            }
        }
        DropdownMenu(expanded, { expanded = false }) {
            tools.forEach { tool ->
                DropdownMenuItem(
                    text = { Text(tool.label) },
                    leadingIcon = { Icon(tool.icon, null, Modifier.size(20.dp)) },
                    trailingIcon = if (tool.selected) { { Icon(Icons.Default.Check, null) } } else null,
                    onClick = { expanded = false; lastLabel = tool.label; tool.onClick() },
                )
            }
        }
    }
}
