package app.esenho.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.ui.res.vectorResource
import app.esenho.R
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.esenho.nativeengine.DEFAULT_UNDO_HISTORY_STEPS
import app.esenho.nativeengine.EsenhoEngine
import app.esenho.nativeengine.EsenhoStorageManager.SideSliderSetting
import app.esenho.nativeengine.MAX_UNDO_HISTORY_STEPS
import app.esenho.nativeengine.MIN_UNDO_HISTORY_STEPS
import app.esenho.nativeengine.ToolMode
import app.esenho.nativeengine.StrokeTool
import app.esenho.nativeengine.StrokeRefineMode
import kotlinx.coroutines.launch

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
internal fun WorkspaceBarOverflowButton(description: String, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(WorkspaceStyle.ButtonSize),
        colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
    ) {
        Icon(Icons.Default.MoreVert, description, Modifier.size(WorkspaceStyle.BarIconSize))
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
                        ImageVector.vectorResource(R.drawable.ic_esenho_logo),
                        "Documento",
                        Modifier.size(width = 13.dp, height = 22.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        dimensions,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                actions()
                IconButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.size((36f * WorkspaceStyle.barScale).dp)) {
                    Icon(Icons.AutoMirrored.Filled.Undo, "Desfazer", Modifier.size(WorkspaceStyle.BarIconSize))
                }
                IconButton(onClick = onRedo, enabled = canRedo, modifier = Modifier.size((36f * WorkspaceStyle.barScale).dp)) {
                    Icon(Icons.AutoMirrored.Filled.Redo, "Refazer", Modifier.size(WorkspaceStyle.BarIconSize))
                }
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
    quickSlidersTab: Int = 1,
    onQuickSlidersTabChange: (Int) -> Unit = {},
    favoriteBrushIds: Set<String> = emptySet(),
    requestedBrushSection: BrushSection? = null,
    onToggleFavorite: (String) -> Unit = {},
    quickSlidersCurveParamId: Int? = null,
    trailingActions: @Composable RowScope.() -> Unit = {},
) {
    val relevantSliders = relevantQuickSliders(engine, configuredSliders)
    val pinnedSliders = relevantSliders.filter { it.pinned }
    CompactControls {
        CompactBarSurface(Modifier.semantics { contentDescription = "Barra de parâmetros" }) {
            Row(
                Modifier.fillMaxWidth().height(WorkspaceStyle.ItemHeight),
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
                            quickSlidersTab,
                            onQuickSlidersTabChange,
                            favoriteBrushIds,
                            onToggleFavorite,
                            quickSlidersCurveParamId,
                            requestedBrushSection,
                        )
                    }
                }
                PinnedParameterRow(pinnedSliders, Modifier.weight(1f).fillMaxHeight()) { setting ->
                    QuickParameterTrigger(engine, setting, revision, onParameterChanged)
                }
                trailingActions()
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PinnedParameterRow(
    settings: List<SideSliderSetting>,
    modifier: Modifier,
    content: @Composable (SideSliderSetting) -> Unit,
) {
    val gap = WorkspaceStyle.ItemGap
    fun capacity(width: Dp) =
        ((width + gap) / (WorkspaceStyle.MinParameterWidth + gap)).toInt().coerceAtLeast(1)

    @Composable
    fun Chips(items: List<SideSliderSetting>, rowModifier: Modifier) {
        Row(rowModifier, horizontalArrangement = Arrangement.spacedBy(gap)) {
            items.forEach { setting ->
                Box(Modifier.weight(1f, fill = false).widthIn(max = WorkspaceStyle.ParameterWidth).fillMaxHeight()) {
                    content(setting)
                }
            }
        }
    }

    BoxWithConstraints(modifier) {
        if (settings.size <= capacity(maxWidth)) {
            Chips(settings, Modifier.fillMaxSize())
            return@BoxWithConstraints
        }

        // Sliders own horizontal drags. Keep the arrows inside the pager so they
        // provide both a tap target and a place to start a swipe on every page.
        val arrowWidth = ((maxWidth - WorkspaceStyle.MinParameterWidth) / 2 - gap)
            .coerceIn(WorkspaceStyle.BarIconSize, WorkspaceStyle.ButtonSize)
            .coerceAtMost(maxWidth / 4)
        val chipSpace = maxWidth - (arrowWidth + gap) * 2
        val pages = settings.chunked(capacity(chipSpace))
        val pager = rememberPagerState { pages.size }
        val scope = rememberCoroutineScope()
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                IconButton(
                    onClick = { scope.launch { pager.animateScrollToPage(page - 1) } },
                    enabled = page > 0,
                    modifier = Modifier.width(arrowWidth).fillMaxHeight(),
                ) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Parâmetros anteriores", Modifier.size(WorkspaceStyle.BarIconSize))
                }
                Chips(pages[page], Modifier.weight(1f).fillMaxHeight())
                IconButton(
                    onClick = { scope.launch { pager.animateScrollToPage(page + 1) } },
                    enabled = page < pages.lastIndex,
                    modifier = Modifier.width(arrowWidth).fillMaxHeight(),
                ) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Próximos parâmetros", Modifier.size(WorkspaceStyle.BarIconSize))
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
    swatchesBarVisible: Boolean,
    onToggleSwatchesBar: () -> Unit,
    onToolOptions: () -> Unit,
    onColor: () -> Unit,
    onBrush: () -> Unit,
    onEffects: () -> Unit,
    selectionBarVisible: Boolean = false,
    onToggleSelectionBar: () -> Unit = {},
    virtualMouseEnabled: Boolean = false,
    onToggleVirtualMouse: () -> Unit = {},
    largeHandles: Boolean = false,
    onToggleLargeHandles: () -> Unit = {},
    autoClosePanels: Boolean = true,
    onToggleAutoClosePanels: () -> Unit = {},
    fingerContactPressure: Boolean = true,
    onToggleFingerContactPressure: () -> Unit = {},
    fingerContactPressureSensitivity: Float = 1f,
    onFingerContactPressureSensitivityChange: (Float) -> Unit = {},
    historySteps: Int = DEFAULT_UNDO_HISTORY_STEPS,
    onHistoryStepsChange: (Int) -> Unit = {},
    themeName: String = "Gruvbox Dark",
    onTheme: () -> Unit = {},
    uiScale: Float = 1f,
    onUiScaleChange: (Float) -> Unit = {},
    barScale: Float = 1f,
    onBarScaleChange: (Float) -> Unit = {},
) {
    var more by remember { mutableStateOf(false) }
    var uiScaleDraft by remember(uiScale) { mutableFloatStateOf(uiScale) }
    var barScaleDraft by remember(barScale) { mutableFloatStateOf(barScale) }
    var historyStepsDraft by remember(historySteps) { mutableFloatStateOf(historySteps.toFloat()) }
    var fingerSensitivityDraft by remember(fingerContactPressureSensitivity) {
        mutableFloatStateOf(fingerContactPressureSensitivity)
    }
    Box {
    WorkspaceBarOverflowButton("Opções da interface") { more = true }
    AnchoredWorkspacePopup(more, { more = false }, modifier = Modifier.width(272.dp), respectAutoClose = false) {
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
        DropdownMenuItem(
            text = { Text("Auto-fechar painéis") },
            onClick = { onToggleAutoClosePanels() },
            leadingIcon = { Icon(Icons.Default.Visibility, null) },
            trailingIcon = if (autoClosePanels) {
                { Icon(Icons.Default.Check, null) }
            } else null,
            modifier = Modifier.semantics { contentDescription = "Fechar painéis automaticamente" },
        )
        DropdownMenuItem(
            text = { Text("Pressão do dedo por contato") },
            onClick = { onToggleFingerContactPressure() },
            leadingIcon = { Icon(Icons.Default.TouchApp, null) },
            trailingIcon = if (fingerContactPressure) {
                { Icon(Icons.Default.Check, null) }
            } else null,
            modifier = Modifier.semantics { contentDescription = "Usar pressão do dedo pelo contato" },
        )
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Sensibilidade da pressão do dedo",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                )
                if (kotlin.math.abs(fingerContactPressureSensitivity - 1f) > 0.001f) {
                    Text(
                        "100%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.clickable {
                            fingerSensitivityDraft = 1f
                            onFingerContactPressureSensitivityChange(1f)
                        }.padding(end = 8.dp),
                    )
                }
                Text(
                    "${kotlin.math.round(fingerSensitivityDraft * 100f).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            WorkspaceSlider(
                value = fingerSensitivityDraft,
                onValueChange = { fingerSensitivityDraft = it },
                valueRange = 0.25f..2.0f,
                onValueChangeFinished = {
                    val snapped = (kotlin.math.round(fingerSensitivityDraft * 20f) / 20f)
                        .coerceIn(0.25f, 2.0f)
                    fingerSensitivityDraft = snapped
                    onFingerContactPressureSensitivityChange(snapped)
                },
                enabled = fingerContactPressure,
                modifier = Modifier.semantics {
                    contentDescription = "Sensibilidade da pressão do dedo por contato"
                },
            )
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Tamanho do histórico", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
                if (historySteps != DEFAULT_UNDO_HISTORY_STEPS) {
                    Text(
                        "$DEFAULT_UNDO_HISTORY_STEPS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.clickable {
                            historyStepsDraft = DEFAULT_UNDO_HISTORY_STEPS.toFloat()
                            onHistoryStepsChange(DEFAULT_UNDO_HISTORY_STEPS)
                        }.padding(end = 8.dp),
                    )
                }
                Text(
                    "${kotlin.math.round(historyStepsDraft).toInt()} etapas",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            WorkspaceSlider(
                value = historyStepsDraft,
                onValueChange = { historyStepsDraft = it },
                valueRange = MIN_UNDO_HISTORY_STEPS.toFloat()..MAX_UNDO_HISTORY_STEPS.toFloat(),
                onValueChangeFinished = {
                    val snapped = kotlin.math.round(historyStepsDraft).toInt()
                        .coerceIn(MIN_UNDO_HISTORY_STEPS, MAX_UNDO_HISTORY_STEPS)
                    historyStepsDraft = snapped.toFloat()
                    onHistoryStepsChange(snapped)
                },
                modifier = Modifier.semantics {
                    contentDescription = "Passos do histórico de desfazer e refazer"
                },
            )
        }
        DropdownMenuItem(
            text = { Text("Tema · $themeName") },
            onClick = { more = false; onTheme() },
            leadingIcon = { Icon(Icons.Default.ColorLens, null) },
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
    onActiveToolClick: () -> Unit = {},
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
    var textError by remember { mutableStateOf<String?>(null) }
    var fontMenu by remember { mutableStateOf(false) }
    var correctionSettings by remember { mutableStateOf(false) }
    var patternCode by remember { mutableStateOf(false) }
    val fontFamilies = remember { engine.availableTextFonts() }

    val vgCtrl = engine.strokeController
    val vgActive = vgCtrl.tool != StrokeTool.NONE && vgCtrl.tool != StrokeTool.DRAW
    val rasterTool = { tool: ToolMode ->
        ToolbarTool(tool.displayName, workspaceToolIcon(tool), !vgActive && engine.currentTool == tool) {
            if (!vgActive && engine.currentTool == tool) {
                onActiveToolClick()
            } else {
                engine.exitStrokeMode()
                vgCtrl.penStrokeId = null
                onTool(tool)
            }
            onChanged()
        }
    }
    fun toggleStrokeTool(t: StrokeTool) {
        if (vgCtrl.tool == t) {
            onActiveToolClick()
        } else {
            vgCtrl.tool = t
            if (t != StrokeTool.PEN) vgCtrl.penStrokeId = null
        }
        onChanged()
    }
    if (showTextDialog) {
        WorkspaceAlertDialog(
            onDismissRequest = {
                showTextDialog = false
                textError = null
            },
            title = { Text("Texto com pincel") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = textValue,
                        onValueChange = {
                            textValue = it
                            textError = null
                        },
                        label = { Text("Texto") },
                        singleLine = true,
                    )
                    OutlinedTextField(value = textSize, onValueChange = { textSize = it }, label = { Text("Tamanho (px)") }, singleLine = true)
                    Box {
                        OutlinedButton(onClick = { fontMenu = true }) {
                            Text("Fonte: $textFamily ▾", style = MaterialTheme.typography.labelSmall)
                        }
                        DropdownMenu(expanded = fontMenu, onDismissRequest = { fontMenu = false }, modifier = Modifier.heightIn(max = 280.dp)) {
                            fontFamilies.forEach { fam ->
                                DropdownMenuItem(
                                    text = { Text(fam) },
                                    onClick = {
                                        textFamily = fam
                                        textError = null
                                        fontMenu = false
                                    },
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = textBold, onClick = { textBold = !textBold }, label = { Text("Negrito") })
                        FilterChip(selected = textItalic, onClick = { textItalic = !textItalic }, label = { Text("Itálico") })
                    }
                    textError?.let { msg ->
                        Text(
                            msg,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (textValue.isBlank()) {
                        textError = "Digite um texto."
                        return@TextButton
                    }
                    val sz = textSize.toFloatOrNull()?.coerceIn(8f, 400f) ?: 64f
                    val created = engine.addTextStroke(
                        textValue,
                        sz,
                        family = textFamily,
                        weight = if (textBold) "bold" else "normal",
                        style = if (textItalic) "italic" else "normal",
                    )
                    if (created == null) {
                        textError = "Não foi possível gerar o contorno desse texto com a fonte selecionada."
                        return@TextButton
                    }
                    textError = null
                    showTextDialog = false
                    vgCtrl.tool = StrokeTool.TRANSFORM
                    onChanged()
                }) { Text("Criar Pincelada") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showTextDialog = false
                    textError = null
                }) { Text("Cancelar") }
            },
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
    val utilityTools = listOf(
        ToolMode.EYEDROPPER,
        ToolMode.TRANSFORM,
        ToolMode.PAN,
    ).map(rasterTool)
    val shapeTools = listOf(
        StrokeTool.LINE to Icons.Default.HorizontalRule,
        StrokeTool.RECT to Icons.Default.CropSquare,
        StrokeTool.ELLIPSE to Icons.Default.Circle,
        StrokeTool.POLYGON to Icons.Default.Hexagon,
        StrokeTool.STAR to Icons.Default.Star,
    ).map { (tool, icon) ->
        ToolbarTool(tool.label, icon, vgCtrl.tool == tool) { toggleStrokeTool(tool) }
    } + listOf(ToolMode.ERASE_RECTANGLE, ToolMode.ERASE_ELLIPSE).map(rasterTool)
    CompactBarSurface(
        Modifier.semantics { contentDescription = "Barra de ferramentas" },
        scrollable = true,
    ) {
        rasterTools.take(2).forEach { tool ->
            EditorToolButton(tool.selected, tool.label, tool.icon, tool.onClick)
        }
        EditorToolButton(vgCtrl.tool == StrokeTool.TRANSFORM, "Mover no canvas", StrokeMoveIcon) {
            vgCtrl.showAuxiliaries = true
            vgCtrl.tool = StrokeTool.TRANSFORM
            vgCtrl.penStrokeId = null
            onChanged()
        }
        EditorToolButton(vgCtrl.tool == StrokeTool.NODES, "Editar nós no canvas", NodeEditIcon) {
            vgCtrl.showAuxiliaries = true
            vgCtrl.tool = StrokeTool.NODES
            vgCtrl.penStrokeId = null
            onChanged()
        }
        fun correction(mode: StrokeRefineMode) {
            // Changing correction mode must not trigger the active-tool panel.
            // Clear any preview from the previous mode before starting another.
            if (vgCtrl.tool == StrokeTool.REFINE && vgCtrl.refineSettings.mode != mode) vgCtrl.tool = StrokeTool.NONE
            vgCtrl.refineSettings = vgCtrl.refineSettings.copy(mode = mode)
            vgCtrl.tool = StrokeTool.REFINE
            vgCtrl.penStrokeId = null
            onChanged()
        }
        @Composable
        fun CorrectionButton(mode: StrokeRefineMode, icon: ImageVector) {
            EditorToolButton(vgCtrl.tool == StrokeTool.REFINE && vgCtrl.refineSettings.mode == mode,
                mode.label, icon) { correction(mode) }
        }
        CorrectionButton(StrokeRefineMode.SMOOTH, Icons.Default.Waves)
        CorrectionButton(StrokeRefineMode.SIMPLIFY, Icons.Default.AutoFixHigh)
        CorrectionButton(StrokeRefineMode.REDRAW, Icons.Default.Edit)
        Box {
            EditorToolButton(correctionSettings, "Suavização e correção do traço", Icons.Default.Tune) {
                correctionSettings = !correctionSettings
            }
            AnchoredWorkspacePopup(correctionSettings, { correctionSettings = false },
                modifier = Modifier.width(304.dp).heightIn(max = 480.dp)) {
                if (vgCtrl.tool == StrokeTool.REFINE) BrushRefineSettings(engine, onChanged)
                else BrushGeometrySettings(engine, engine.selectedStroke(), engine.selectedEditableStrokes().size > 1,
                    onChanged, { patternCode = true }, { correctionSettings = false })
            }
        }
        rasterTools.drop(2).forEach { tool ->
            EditorToolButton(tool.selected, tool.label, tool.icon, tool.onClick)
        }
        VerticalDivider(
            Modifier.height(18.dp).padding(horizontal = 2.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
        )
        EditorToolButton(false, "Texto", Icons.Default.Title) {
            textError = null
            showTextDialog = true
        }
        EditorToolButton(vgCtrl.tool == StrokeTool.PEN, "Caneta Bézier", PenToolIcon) {
            toggleStrokeTool(StrokeTool.PEN)
        }
        CorrectionButton(StrokeRefineMode.PUSH, Icons.Default.OpenWith)
        CorrectionButton(StrokeRefineMode.THICKEN, Icons.Default.Add)
        CorrectionButton(StrokeRefineMode.THIN, Icons.Default.Remove)
        CorrectionButton(StrokeRefineMode.CUT, Icons.Default.ContentCut)
        CorrectionButton(StrokeRefineMode.JOIN, Icons.Default.Link)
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
    if (patternCode) engine.selectedStroke()?.let { selected ->
        StrokeJsPatternDialog(engine, selected, onChanged) { patternCode = false }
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
