package app.esenho.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.esenho.nativeengine.*
import java.util.Locale

enum class VectorPanelTab(val label: String) {
    OBJETOS("Objetos"),
    APARENCIA("Aparência"),
    NOS("Nós"),
    ANIMAR("Animar"),
    RIG("Rig"),
    AVANCADO("Avançado"),
}

private fun initialVectorTab(tool: VectorTool): VectorPanelTab =
    if (tool == VectorTool.PEN || tool == VectorTool.NODES) VectorPanelTab.NOS
    else VectorPanelTab.OBJETOS

@Composable
private fun NoVectorSelection() {
    Text(
        "Selecione um objeto no canvas ou na lista para editar suas propriedades.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * Slider that keeps its own draft value while dragged. Each tick repaints only the
 * canvas preview; the editor recomposes and renders the real layer on release.
 */
@Composable
private fun VectorLiveSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    label: ((Float) -> String)? = null,
    onPreview: (Float) -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var draft by remember(value, valueRange) {
        androidx.compose.runtime.mutableFloatStateOf(value.coerceIn(valueRange))
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (label != null) {
            Text(
                label(draft),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        WorkspaceSlider(
            value = draft.coerceIn(valueRange),
            valueRange = valueRange,
            onValueChange = {
                draft = it
                onPreview(it)
            },
            onValueChangeFinished = onFinished,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun vectorIcon(tool: VectorTool): ImageVector =
    when (tool) {
        VectorTool.DRAW -> Icons.Default.Brush
        VectorTool.PEN -> PenToolIcon
        VectorTool.SELECT -> Icons.Default.NearMe
        VectorTool.NODES -> Icons.Default.Polyline
        VectorTool.LINE -> Icons.Default.HorizontalRule
        VectorTool.RECT -> Icons.Default.CropSquare
        VectorTool.ELLIPSE -> Icons.Default.RadioButtonUnchecked
        VectorTool.ERASER -> EraserIcon
        VectorTool.TEXT -> Icons.Default.TextFields
    }

private data class ToolbarTool(
    val label: String,
    val icon: ImageVector,
    val selected: Boolean,
    val onClick: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VectorToolButton(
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
            modifier = Modifier.size(36.dp),
            shape = CircleShape,
            colors =
                IconButtonDefaults.filledIconToggleButtonColors(
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
        ) {
            Icon(icon, label, Modifier.size(19.dp))
        }
    }
}

/** Tools occupy the existing bottom dock; visibility is toggled from the overflow menu. */
@Composable
fun EditorToolStrip(
    engine: EsenhoEngine,
    revision: Int,
    onTool: (ToolMode) -> Unit,
    onChanged: () -> Unit,
) {
    val groups: List<List<ToolbarTool>> =
        when {
            engine.vectors.enabled -> {
                val vectorTool = { tool: VectorTool ->
                    ToolbarTool(
                        tool.label,
                        vectorIcon(tool),
                        engine.vectors.tool == tool && engine.currentTool == ToolMode.BRUSH,
                    ) {
                        engine.cancelActiveStroke()
                        engine.vectors.finishPen()
                        engine.vectors.tool = tool
                        engine.currentTool = ToolMode.BRUSH
                        onChanged()
                    }
                }
                val navTool = { tool: ToolMode, icon: ImageVector ->
                    ToolbarTool(tool.displayName, icon, engine.currentTool == tool) {
                        engine.cancelActiveStroke()
                        engine.currentTool = tool
                        onChanged()
                    }
                }
                listOf(
                    listOf(VectorTool.DRAW, VectorTool.PEN, VectorTool.ERASER, VectorTool.SELECT, VectorTool.NODES, VectorTool.TEXT).map(vectorTool),
                    listOf(VectorTool.LINE, VectorTool.RECT, VectorTool.ELLIPSE).map(vectorTool),
                    listOf(
                        navTool(ToolMode.EYEDROPPER, Icons.Default.Colorize),
                        navTool(ToolMode.PAN, Icons.Default.PanTool),
                    ),
                )
            }
            else -> {
                val rasterTool = { tool: ToolMode ->
                    ToolbarTool(tool.displayName, workspaceToolIcon(tool), engine.currentTool == tool) {
                        onTool(tool)
                    }
                }
                listOf(
                    listOf(ToolMode.BRUSH, ToolMode.ERASER, ToolMode.SMUDGE, ToolMode.BLEND, ToolMode.FILL, ToolMode.LASSO_FILL).map(rasterTool),
                    listOf(ToolMode.SELECT_RECT, ToolMode.SELECT_ELLIPSE, ToolMode.SELECT_LASSO, ToolMode.SELECT_BRUSH_MASK, ToolMode.SELECT_WAND).map(rasterTool),
                    listOf(ToolMode.LINE, ToolMode.RECTANGLE, ToolMode.ELLIPSE, ToolMode.ERASE_RECTANGLE, ToolMode.ERASE_ELLIPSE).map(rasterTool),
                    listOf(ToolMode.EYEDROPPER, ToolMode.TRANSFORM, ToolMode.PAN).map(rasterTool),
                )
            }
        }
    Surface(color = MaterialTheme.colorScheme.surface) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            CompactBarSurface(Modifier.weight(1f), scrollable = true) {
                groups.forEachIndexed { index, group ->
                    if (index > 0)
                        VerticalDivider(
                            Modifier.height(20.dp).padding(horizontal = 2.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                    group.forEach { tool ->
                        VectorToolButton(tool.selected, tool.label, tool.icon, tool.onClick)
                    }
                }
            }
        }
    }
}

@Composable
fun VectorObjectPanel(
    engine: EsenhoEngine,
    revision: Int,
    onChanged: () -> Unit,
    onColor: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    tabRequest: VectorPanelTab? = null,
) {
    val vector = engine.vectors
    val selected = vector.selected
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        EditorPanelHeader("Objetos vetoriais", onDismiss)
        Text(
            "${vector.tool.label} · ${vector.layers.values.sumOf { it.size }} objetos",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        var tab by remember { mutableStateOf(tabRequest ?: initialVectorTab(vector.tool)) }
        var lastTool by remember { mutableStateOf(vector.tool) }
        LaunchedEffect(tabRequest) { tabRequest?.let { tab = it } }
        LaunchedEffect(vector.tool) {
            if (vector.tool != lastTool) {
                tab = initialVectorTab(vector.tool)
                lastTool = vector.tool
            }
        }
        WorkspaceSectionTabs(
            labels = VectorPanelTab.entries.map { it.label },
            active = tab.ordinal,
            onSelect = { tab = VectorPanelTab.entries[it] },
        )
        when (tab) {
            VectorPanelTab.APARENCIA -> {
                if (selected == null || selected.locked || !selected.visible) {
                    NoVectorSelection()
                } else {
                    VectorSectionLabel("Aparência do objeto")
                    if (selected.text != null) {
                        VectorSectionLabel("Texto vetorial")
                        VectorTextField(
                            label = "Conteúdo",
                            value = selected.text!!,
                            onChange = {
                                vector.setTextContent(it)
                                onChanged()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 2,
                        )
                        Text("Fonte", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            listOf(
                                    "sans-serif" to "Sem serifa",
                                    "serif" to "Serifa",
                                    "monospace" to "Monoespaçada",
                                )
                                .forEach { (value, label) ->
                                    WorkspaceChoiceChip(
                                        selected = selected.fontFamily == value,
                                        onClick = {
                                            vector.setFontFamily(value)
                                            onChanged()
                                        },
                                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                    )
                                }
                        }
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            WorkspaceChoiceChip(
                                selected = selected.fontWeight == "bold",
                                onClick = {
                                    vector.setFontWeight(if (selected.fontWeight == "bold") "normal" else "bold")
                                    onChanged()
                                },
                                label = { Text("Negrito", style = MaterialTheme.typography.labelSmall) },
                            )
                            WorkspaceChoiceChip(
                                selected = selected.fontStyle == "italic",
                                onClick = {
                                    vector.setFontStyle(if (selected.fontStyle == "italic") "normal" else "italic")
                                    onChanged()
                                },
                                label = { Text("Itálico", style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                        VectorLiveSlider(
                            value = selected.fontSize,
                            valueRange = 4f..200f,
                            label = { "Tamanho: ${it.toInt()} px" },
                            onPreview = { value ->
                                vector.beginInteractiveEdit()
                                vector.setFontSize(value)
                            },
                            onFinished = {
                                vector.endInteractiveEdit()
                                onChanged()
                            },
                        )
                        var spacing by
                            remember(selected.id) {
                                mutableStateOf(String.format(Locale.ROOT, "%.1f", selected.letterSpacing))
                            }
                        val spacingValue = spacing.replace(',', '.').toFloatOrNull()
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            VectorNumber("Espaçamento", spacing, { spacing = it }, Modifier.weight(1f))
                            VectorCompactButton(
                                text = "Aplicar",
                                enabled = spacingValue != null && spacingValue.isFinite(),
                                onClick = {
                                    vector.setLetterSpacing(spacingValue!!)
                                    onChanged()
                                },
                            )
                        }
                        Text("Alinhamento", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            listOf("left" to "Esquerda", "center" to "Centro", "right" to "Direita")
                                .forEach { (value, label) ->
                                    WorkspaceChoiceChip(
                                        selected = selected.textAlign == value,
                                        onClick = {
                                            vector.setTextAlign(value)
                                            onChanged()
                                        },
                                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                    )
                                }
                        }
                        val paths =
                            vector.layers.values.flatten().filter {
                                it.id != selected.id && it.text == null && it.nodes.size > 1
                            }
                        var pathMenu by remember { mutableStateOf(false) }
                        val pathLabel =
                            selected.pathId?.let { id ->
                                paths.firstOrNull { it.id == id }?.name?.ifBlank { "Caminho" } ?: id
                            } ?: "Nenhum"
                        VectorDropdownButton(
                            label = "Texto sobre caminho: $pathLabel",
                            expanded = pathMenu,
                            onExpandedChange = { pathMenu = it },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            VectorDropdownItem(
                                text = "Nenhum",
                                onClick = {
                                    vector.setTextPath(null)
                                    pathMenu = false
                                    onChanged()
                                },
                            )
                            paths.forEach { path ->
                                VectorDropdownItem(
                                    text = path.name.ifBlank { "Caminho" },
                                    onClick = {
                                        vector.setTextPath(path.id)
                                        pathMenu = false
                                        onChanged()
                                    },
                                )
                            }
                        }
                        VectorCompactButton(
                            text = "Converter em curvas",
                            onClick = {
                                vector.convertTextToCurves()
                                onChanged()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    VectorCheckboxRow(
                        checked = selected.style.optBoolean("strokeEnabled", true),
                        onCheckedChange = { value ->
                            vector.changeAppearance { it.style.put("strokeEnabled", value) }
                            onChanged()
                        },
                        label = "Contorno",
                    )
                    if (selected.subPaths.isNotEmpty())
                        Text(
                            "${selected.geometry().size} contornos no mesmo objeto",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        VectorCompactButton(
                            text = "Cor contorno",
                            onClick = {
                                vector.editFillColor = false
                                onColor(false)
                            },
                            modifier = Modifier.weight(1f),
                            leadingContent = {
                                Box(
                                    Modifier.size(14.dp)
                                        .background(
                                            Color(selected.style.optInt("color", engine.currentColor)),
                                            CircleShape,
                                        )
                                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                )
                            },
                        )
                        VectorCompactButton(
                            text = "Cor preench.",
                            enabled = selected.closed || selected.style.optBoolean("svgStroke", false),
                            onClick = { onColor(true) },
                            modifier = Modifier.weight(1f),
                            leadingContent = {
                                Box(
                                    Modifier.size(14.dp)
                                        .background(Color(selected.fill ?: 0), CircleShape)
                                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                )
                            },
                        )
                    }
                    VectorLiveSlider(
                        value = selected.style.optDouble("size", 14.0).toFloat(),
                        valueRange = 1f..100f,
                        label = { "Espessura: ${it.toInt()} px" },
                        onPreview = { value ->
                            vector.beginInteractiveEdit()
                            vector.setObjectSize(value)
                        },
                        onFinished = {
                            vector.endInteractiveEdit()
                            onChanged()
                        },
                    )
                    VectorLiveSlider(
                        value = selected.style.optDouble("opacity", 1.0).toFloat(),
                        valueRange = 0f..1f,
                        label = { "Opacidade: ${(it * 100).toInt()}%" },
                        onPreview = { value ->
                            vector.beginInteractiveEdit()
                            vector.setObjectOpacity(value)
                        },
                        onFinished = {
                            vector.endInteractiveEdit()
                            onChanged()
                        },
                    )
                    VectorCheckboxRow(
                        checked = selected.closed,
                        onCheckedChange = { value ->
                            vector.changeAppearance {
                                it.closed = value
                                it.subPaths.forEach { c -> c.closed = value }
                            }
                            onChanged()
                        },
                        label = "Caminho fechado",
                    )
                    if (selected.closed || selected.style.optBoolean("svgStroke", false)) {
                        VectorCheckboxRow(
                            checked = selected.fill != null,
                            onCheckedChange = { value ->
                                vector.changeAppearance {
                                    it.fill = if (value) engine.currentColor else null
                                }
                                onChanged()
                            },
                            label = "Preenchimento",
                        )
                        VectorCheckboxRow(
                            checked = selected.fillBrush,
                            onCheckedChange = {
                                vector.setBrushFill(it)
                                onChanged()
                            },
                            label = "Preenchimento com pincel",
                        )
                        VectorCheckboxRow(
                            checked = selected.fillGradient != null,
                            onCheckedChange = {
                                vector.setGradientEnabled(it)
                                onChanged()
                            },
                            label = "Preenchimento gradiente",
                        )
                        selected.fillGradient?.let { gradient ->
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                listOf("linear" to "Linear", "radial" to "Radial").forEach { (value, label) ->
                                    WorkspaceChoiceChip(
                                        selected = gradient.type == value,
                                        onClick = {
                                            vector.updateGradient { it.type = value }
                                            onChanged()
                                        },
                                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                    )
                                }
                            }
                            gradient.stops.sortedBy { it.offset }.forEach { stop ->
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        Modifier.size(14.dp)
                                            .background(Color(stop.color), CircleShape)
                                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                    )
                                    VectorLiveSlider(
                                        value = stop.offset,
                                        valueRange = 0f..1f,
                                        onPreview = { value ->
                                            vector.beginInteractiveEdit()
                                            vector.updateGradient { g ->
                                                g.stops.firstOrNull { it === stop }?.offset = value
                                            }
                                        },
                                        onFinished = {
                                            vector.endInteractiveEdit()
                                            onChanged()
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(
                                        onClick = {
                                            vector.updateGradient { g ->
                                                if (g.stops.size > 2) g.stops.removeAll { it === stop }
                                            }
                                            onChanged()
                                        },
                                        modifier = Modifier.size(28.dp),
                                    ) {
                                        Icon(Icons.Default.Delete, "Remover parada", Modifier.size(15.dp))
                                    }
                                }
                            }
                            VectorCompactButton(
                                text = "+ Parada com a cor atual",
                                onClick = {
                                    vector.updateGradient { g ->
                                        val last = g.stops.maxOfOrNull { it.offset } ?: 0f
                                        g.stops += VectorGradientStop((last + .25f).coerceAtMost(1f), engine.currentColor)
                                    }
                                    onChanged()
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            VectorCheckboxRow(
                                checked = gradient.userSpace,
                                onCheckedChange = {
                                    vector.updateGradient { g -> g.userSpace = it }
                                    onChanged()
                                },
                                label = "Coordenadas em pixels",
                            )
                        }
                        @Composable
                        fun FilterPicker(label: String, current: VectorFilter?, apply: (VectorFilter?) -> Unit) {
                            var expanded by remember { mutableStateOf(false) }
                            VectorDropdownButton(
                                label = "$label: ${current?.id ?: "Nenhum"}",
                                expanded = expanded,
                                onExpandedChange = { expanded = it },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                VectorDropdownItem(
                                    text = "Nenhum",
                                    onClick = {
                                        apply(null)
                                        expanded = false
                                        onChanged()
                                    },
                                )
                                engine.filterCatalog.forEach { filter ->
                                    VectorDropdownItem(
                                        text = filter.title,
                                        onClick = {
                                            apply(
                                                VectorFilter(
                                                    filter.id,
                                                    filter.params.getOrNull(0)?.currentVal ?: 0,
                                                    filter.params.getOrNull(1)?.currentVal ?: 0,
                                                )
                                            )
                                            expanded = false
                                            onChanged()
                                        },
                                    )
                                }
                            }
                        }
                        FilterPicker("Filtro preench.", selected.fillFilter) {
                            vector.setObjectFilter("fill", it)
                        }
                        FilterPicker("Filtro contorno", selected.strokeFilter) {
                            vector.setObjectFilter("stroke", it)
                        }
                    }
                    if (selected.style.optBoolean("svgStroke", false)) {
                        VectorSectionLabel("Terminações e junções")
                        Text("Terminação", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            listOf("butt" to "Butt", "round" to "Redonda", "square" to "Quadrada")
                                .forEach { (value, label) ->
                                    WorkspaceChoiceChip(
                                        selected = selected.style.optString("cap", "round") == value,
                                        onClick = {
                                            vector.setObjectCap(value)
                                            onChanged()
                                        },
                                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                    )
                                }
                        }
                        Text("Junção", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            listOf("miter" to "Mitre", "round" to "Redonda", "bevel" to "Chanfro")
                                .forEach { (value, label) ->
                                    WorkspaceChoiceChip(
                                        selected = selected.style.optString("join", "round") == value,
                                        onClick = {
                                            vector.setObjectJoin(value)
                                            onChanged()
                                        },
                                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                    )
                                }
                        }
                        if (selected.style.optString("join", "round") == "miter") {
                            var miter by
                                remember(selected.id) {
                                    mutableStateOf(
                                        String.format(
                                            Locale.ROOT,
                                            "%.1f",
                                            selected.style.optDouble("miter", 4.0),
                                        )
                                    )
                                }
                            val miterValue = miter.replace(',', '.').toFloatOrNull()
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                VectorNumber("Limite do mitre", miter, { miter = it }, Modifier.weight(1f))
                                VectorCompactButton(
                                    text = "Aplicar",
                                    enabled =
                                        miterValue != null && miterValue.isFinite() && miterValue >= 1f,
                                    onClick = {
                                        vector.setObjectMiter(miterValue!!)
                                        onChanged()
                                    },
                                )
                            }
                        }
                    }
                    VectorCompactButton(
                        text = "Aplicar pincel atual ao contorno",
                        onClick = {
                            vector.applyStyle()
                            onChanged()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            VectorPanelTab.AVANCADO -> {
                if (selected == null || selected.locked || !selected.visible) {
                    NoVectorSelection()
                } else {
                    VectorSectionLabel("Conversões")
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        VectorCompactButton(
                            text = "Contorno em área",
                            onClick = {
                                vector.outlineStroke()
                                onChanged()
                            },
                            modifier = Modifier.weight(1f),
                        )
                        VectorCompactButton(
                            text = "Simplificar",
                            onClick = {
                                vector.simplify()
                                onChanged()
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    var traceMode by remember { mutableStateOf("threshold") }
                    VectorSectionLabel("Modo da vetorização")
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf("threshold" to "Limiar", "silhouette" to "Silhueta", "color" to "Cores").forEach { (value, label) ->
                            WorkspaceChoiceChip(
                                selected = traceMode == value,
                                onClick = { traceMode = value },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }
                    var threshold by remember { mutableStateOf("128") }
                    var colorCount by remember { mutableStateOf("4") }
                    var minArea by remember { mutableStateOf("0") }
                    var smoothness by remember { mutableStateOf("1") }
                    var bezierFit by remember { mutableStateOf(true) }
                    val thresholdValue = threshold.toIntOrNull()
                    val colorCountValue = colorCount.toIntOrNull()
                    val minAreaValue = minArea.toFloatOrNull()
                    val smoothnessValue = smoothness.toFloatOrNull()
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        VectorNumber("Limiar", threshold, { threshold = it }, Modifier.weight(1f))
                        VectorNumber("Cores", colorCount, { colorCount = it }, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        VectorNumber("Área mínima", minArea, { minArea = it }, Modifier.weight(1f))
                        VectorNumber("Suavização", smoothness, { smoothness = it }, Modifier.weight(1f))
                    }
                    VectorCheckboxRow(
                        checked = bezierFit,
                        onCheckedChange = { bezierFit = it },
                        label = "Ajustar curvas Bézier",
                    )
                    VectorCompactButton(
                        text = "Vetorizar camada",
                        emphasized = true,
                        enabled =
                            thresholdValue != null && thresholdValue in 1..255 &&
                                colorCountValue != null && colorCountValue in 2..16 &&
                                minAreaValue != null && minAreaValue >= 0 &&
                                smoothnessValue != null && smoothnessValue > 0,
                        onClick = {
                            vector.traceLayer(
                                VectorTraceOptions(
                                    mode = traceMode,
                                    threshold = thresholdValue!!,
                                    colorCount = colorCountValue!!,
                                    minArea = minAreaValue!!,
                                    smoothness = smoothnessValue!!,
                                    bezierFit = bezierFit,
                                ),
                            )
                            onChanged()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "Limiar e silhueta usam o alfa/cor da camada ativa; cores quantiza até 16 cores.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            VectorPanelTab.ANIMAR -> {
                if (selected == null || selected.locked || !selected.visible) {
                    NoVectorSelection()
                } else {
                    VectorSectionLabel("Animação vetorial")
                    val animation = vector.animation
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        VectorCompactButton(
                            text = if (animation.playing) "Pausar" else "Reproduzir",
                            emphasized = animation.playing,
                            onClick = {
                                animation.playing = !animation.playing
                                onChanged()
                            },
                        )
                        Text(
                            "Quadro ${animation.currentFrame + 1} / ${animation.duration}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    VectorLiveSlider(
                        value = animation.currentFrame.toFloat(),
                        valueRange = 0f..(animation.duration - 1).toFloat().coerceAtLeast(1f),
                        onPreview = { value ->
                            vector.beginInteractiveEdit()
                            vector.setAnimationFrame(value.toInt())
                        },
                        onFinished = {
                            vector.endInteractiveEdit()
                            onChanged()
                        },
                    )
                    var rotation by remember(selected.id) { mutableStateOf("0") }
                    var scale by remember(selected.id) { mutableStateOf("1") }
                    var opacity by remember(selected.id) { mutableStateOf("100") }
                    var keyframeFill by remember(selected.id) { mutableStateOf<Int?>(null) }
                    var keyframeFont by remember(selected.id) { mutableStateOf("") }
                    var easing by remember(selected.id) { mutableStateOf("linear") }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        VectorNumber("Rotação (°)", rotation, { rotation = it }, Modifier.weight(1f))
                        VectorNumber("Escala", scale, { scale = it }, Modifier.weight(1f))
                        VectorNumber("Opacidade %", opacity, { opacity = it }, Modifier.weight(1f))
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        VectorCompactButton(
                            text = "Cor keyframe",
                            onClick = { keyframeFill = engine.currentColor },
                            modifier = Modifier.weight(1f),
                            leadingContent =
                                keyframeFill?.let { c ->
                                    {
                                        Box(
                                            Modifier.size(14.dp)
                                                .background(Color(c), CircleShape)
                                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                        )
                                    }
                                },
                        )
                        VectorCompactButton(
                            text = "Sem cor",
                            enabled = keyframeFill != null,
                            onClick = { keyframeFill = null },
                        )
                    }
                    if (selected.text != null)
                        VectorNumber("Tamanho da fonte", keyframeFont, { keyframeFont = it }, Modifier.fillMaxWidth())
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        (listOf("linear", "ease-in", "ease-out", "ease-in-out") + animation.customEasings.map { it.name }).forEach { type ->
                            WorkspaceChoiceChip(
                                selected = easing == type,
                                onClick = { easing = type },
                                label = { Text(type, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }
                    val rotationValue = rotation.replace(',', '.').toFloatOrNull()
                    val scaleValue = scale.replace(',', '.').toFloatOrNull()
                    val opacityValue = opacity.replace(',', '.').toFloatOrNull()
                    val fontValue = keyframeFont.replace(',', '.').toFloatOrNull()
                    VectorCompactButton(
                        text = "Adicionar keyframe no quadro atual",
                        emphasized = true,
                        enabled = rotationValue != null && scaleValue != null && opacityValue != null,
                        onClick = {
                            val bounds = VectorSelection.VectorBounds.of(listOf(selected)) ?: return@VectorCompactButton
                            animation.addKeyframe(
                                selected.id,
                                animation.currentFrame,
                                bounds.left,
                                bounds.top,
                                rotationValue!!,
                                scaleValue!!,
                                opacityValue!! / 100f,
                                easing,
                                keyframeFill,
                                fontValue,
                            )
                            vector.render()
                            onChanged()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    animation.tracks[selected.id]?.keyframes?.sortedBy { it.frame }?.forEach { keyframe ->
                        Surface(
                            shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
                            color =
                                if (keyframe.frame == animation.currentFrame)
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                Modifier.heightIn(min = 28.dp).padding(horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "Quadro ${keyframe.frame + 1} · ${keyframe.easing}",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier =
                                        Modifier.weight(1f).clickable {
                                            animation.currentFrame = keyframe.frame
                                            vector.render()
                                            onChanged()
                                        },
                                )
                                IconButton(
                                    onClick = {
                                        animation.removeKeyframe(selected.id, keyframe.frame)
                                        vector.render()
                                        onChanged()
                                    },
                                    modifier = Modifier.size(26.dp),
                                ) {
                                    Icon(Icons.Default.Delete, "Remover keyframe", Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                    HorizontalDivider()
                    VectorSectionLabel("Curvas de easing")
                    var easingName by remember { mutableStateOf("suave") }
                    var ex1 by remember { mutableStateOf("0.25") }
                    var ey1 by remember { mutableStateOf("0.10") }
                    var ex2 by remember { mutableStateOf("0.25") }
                    var ey2 by remember { mutableStateOf("1.00") }
                    VectorTextField(
                        label = "Nome da curva",
                        value = easingName,
                        onChange = { easingName = it },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        VectorNumber("X1", ex1, { ex1 = it }, Modifier.weight(1f))
                        VectorNumber("Y1", ey1, { ey1 = it }, Modifier.weight(1f))
                        VectorNumber("X2", ex2, { ex2 = it }, Modifier.weight(1f))
                        VectorNumber("Y2", ey2, { ey2 = it }, Modifier.weight(1f))
                    }
                    val easingValues = listOf(ex1, ey1, ex2, ey2).map { it.replace(',', '.').toFloatOrNull() }
                    VectorCompactButton(
                        text = "Salvar curva",
                        enabled = easingName.isNotBlank() && easingValues.all { it != null && it.isFinite() },
                        onClick = {
                            animation.customEasings.removeAll { it.name == easingName }
                            animation.customEasings +=
                                VectorEasingCurve(
                                    easingName.trim(),
                                    easingValues[0]!!,
                                    easingValues[1]!!,
                                    easingValues[2]!!,
                                    easingValues[3]!!,
                                )
                            easing = easingName.trim()
                            onChanged()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    HorizontalDivider()
                    VectorSectionLabel("Clipes")
                    var clipName by remember { mutableStateOf("Clipe") }
                    var clipStart by remember { mutableStateOf("1") }
                    var clipEnd by remember { mutableStateOf(animation.duration.toString()) }
                    VectorTextField(
                        label = "Nome do clipe",
                        value = clipName,
                        onChange = { clipName = it },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        VectorNumber("Início", clipStart, { clipStart = it }, Modifier.weight(1f))
                        VectorNumber("Fim", clipEnd, { clipEnd = it }, Modifier.weight(1f))
                    }
                    VectorCompactButton(
                        text = "Criar clipe",
                        enabled = clipStart.toIntOrNull() != null && clipEnd.toIntOrNull() != null,
                        onClick = {
                            val start = (clipStart.toInt() - 1).coerceAtLeast(0)
                            val end = (clipEnd.toInt() - 1).coerceAtLeast(start)
                            animation.clips.add(VectorAnimationClip(clipName, start, end))
                            onChanged()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (animation.clips.isNotEmpty()) {
                        var clipMenu by remember { mutableStateOf(false) }
                        VectorDropdownButton(
                            label = "Clipe ativo: ${animation.activeClip ?: "Nenhum"}",
                            expanded = clipMenu,
                            onExpandedChange = { clipMenu = it },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            VectorDropdownItem(
                                text = "Nenhum",
                                onClick = {
                                    animation.activeClip = null
                                    clipMenu = false
                                    onChanged()
                                },
                            )
                            animation.clips.forEach { clip ->
                                VectorDropdownItem(
                                    text = "${clip.name} (${clip.start + 1}-${clip.end + 1})",
                                    onClick = {
                                        animation.activeClip = clip.name
                                        clipMenu = false
                                        onChanged()
                                    },
                                )
                            }
                        }
                    }
                }
            }
            VectorPanelTab.RIG -> {
                VectorRigSection(engine, vector, selected, revision, onChanged)
            }
            VectorPanelTab.NOS -> {
                if (vector.tool == VectorTool.PEN) {
                    Text(
                        "Clique para adicionar nós. Arraste para orientar as alças.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    VectorCompactButton(
                        text = "Novo caminho",
                        onClick = {
                            vector.finishPen()
                            vector.selectedId = null
                            onChanged()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (selected == null || selected.locked || !selected.visible) {
                    NoVectorSelection()
                } else {
                    if (vector.tool == VectorTool.NODES || vector.tool == VectorTool.PEN) {
                        VectorSectionLabel("Nós e alças")
                        Text(
                            "Selecione uma âncora ou alça no canvas.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            VectorCompactButton(
                                text = "Inserir nó",
                                onClick = {
                                    vector.splitSegment()
                                    onChanged()
                                },
                                modifier = Modifier.weight(1f),
                            )
                            VectorCompactButton(
                                text = "Excluir nó",
                                enabled = vector.selectedNode != null,
                                onClick = {
                                    vector.removeNode()
                                    onChanged()
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Text("Tipo do nó", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            VectorNodeType.values().forEach { type ->
                                WorkspaceChoiceChip(
                                    enabled = vector.selectedNode != null,
                                    selected = vector.selectedNode?.type == type,
                                    onClick = {
                                        vector.setNodeType(type)
                                        onChanged()
                                    },
                                    label = { Text(type.label, style = MaterialTheme.typography.labelSmall) },
                                )
                            }
                        }
                        vector.selectedNode?.let { node ->
                            var nodeX by
                                remember(vector.selected?.id, vector.selectedNodeIndex) {
                                    mutableStateOf(String.format(Locale.ROOT, "%.2f", node.x))
                                }
                            var nodeY by
                                remember(vector.selected?.id, vector.selectedNodeIndex) {
                                    mutableStateOf(String.format(Locale.ROOT, "%.2f", node.y))
                                }
                            val xValue = nodeX.replace(',', '.').toFloatOrNull()
                            val yValue = nodeY.replace(',', '.').toFloatOrNull()
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                VectorNumber("X", nodeX, { nodeX = it }, Modifier.weight(1f))
                                VectorNumber("Y", nodeY, { nodeY = it }, Modifier.weight(1f))
                                VectorCompactButton(
                                    text = "Mover",
                                    enabled =
                                        xValue != null && yValue != null && xValue.isFinite() && yValue.isFinite(),
                                    onClick = {
                                        vector.moveNode(xValue!!, yValue!!)
                                        onChanged()
                                    },
                                )
                            }
                            VectorLiveSlider(
                                value = node.pressure,
                                valueRange = .01f..1f,
                                label = { "Pressão do nó: ${(it * 100).toInt()}%" },
                                onPreview = { value ->
                                    vector.beginInteractiveEdit()
                                    vector.changeSelected { node.pressure = value }
                                },
                                onFinished = {
                                    vector.endInteractiveEdit()
                                    onChanged()
                                },
                            )
                            VectorLiveSlider(
                                value = node.width,
                                valueRange = .05f..4f,
                                label = { "Largura do nó: ${String.format(Locale.ROOT, "%.2f", it)}×" },
                                onPreview = { value ->
                                    vector.beginInteractiveEdit()
                                    vector.changeSelected { node.width = value }
                                },
                                onFinished = {
                                    vector.endInteractiveEdit()
                                    onChanged()
                                },
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        VectorCompactButton(
                            text = "Duplicar",
                            onClick = {
                                vector.duplicateSelected()
                                onChanged()
                            },
                            modifier = Modifier.weight(1f),
                        )
                        VectorCompactButton(
                            text = "Excluir",
                            onClick = {
                                vector.deleteSelected()
                                onChanged()
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            VectorPanelTab.OBJETOS -> {
                if (vector.tool == VectorTool.SELECT) VectorSelectionPanel(engine, revision, onChanged)
                HorizontalDivider()
                VectorSectionLabel("Objetos")
                vector.layers.forEach { (_, objects) ->
                    objects.asReversed().forEachIndexed { index, obj ->
                        Surface(
                            onClick = {
                                vector.selectObject(obj.id)
                                onChanged()
                            },
                            shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
                            color =
                                if (obj.id in vector.selection.selectedIds)
                                    MaterialTheme.colorScheme.secondaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                Modifier.heightIn(min = 30.dp).padding(horizontal = 6.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Default.Polyline, null, Modifier.size(14.dp))
                                Text(
                                    "${obj.name.ifBlank { if (obj.text != null) "Texto ${index + 1}" else "Caminho ${index + 1}" }}${obj.groupId?.let { id -> " · ${vector.groups[id]?.name?.ifBlank { "grupo" } ?: "grupo"}" } ?: ""}${if (obj.isClip) " · recorte" else ""}${if (obj.clipOf != null) " · recortado" else ""} · ${obj.allNodes().size}n",
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = {
                                        vector.selection.toggleVisibility(obj)
                                        onChanged()
                                    },
                                    modifier = Modifier.size(26.dp),
                                ) {
                                    Icon(
                                        if (obj.visible) Icons.Default.Visibility
                                        else Icons.Default.VisibilityOff,
                                        if (obj.visible) "Ocultar objeto" else "Mostrar objeto",
                                        Modifier.size(15.dp),
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        vector.selection.toggleLock(obj)
                                        onChanged()
                                    },
                                    modifier = Modifier.size(26.dp),
                                ) {
                                    Icon(
                                        if (obj.locked) Icons.Default.Lock else Icons.Default.LockOpen,
                                        if (obj.locked) "Desbloquear objeto" else "Bloquear objeto",
                                        Modifier.size(15.dp),
                                    )
                                }
                                IconButton(
                                    enabled = !obj.locked,
                                    onClick = {
                                        vector.selectObject(obj.id)
                                        vector.deleteSelected()
                                        onChanged()
                                    },
                                    modifier = Modifier.size(26.dp),
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        "Excluir objeto",
                                        Modifier.size(15.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                VectorCompactButton(
                    text = "Rasterizar camada",
                    onClick = {
                        vector.rasterize()
                        onChanged()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun VectorRigSection(
    engine: EsenhoEngine,
    vector: VectorWorkspace,
    selected: VectorObject?,
    revision: Int,
    onChanged: () -> Unit,
) {
    val rig = vector.skeleton
    VectorSectionLabel("Rigging 2D")
    if (rig == null) {
        Text(
            "Crie um esqueleto no centro do canvas ou na posição desejada.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        var rootName by remember { mutableStateOf("Raiz") }
        var rootX by remember { mutableStateOf((engine.width / 2f).toInt().toString()) }
        var rootY by remember { mutableStateOf((engine.height / 2f).toInt().toString()) }
        var rootLen by remember { mutableStateOf("80") }
        VectorTextField("Nome do osso raiz", rootName, { rootName = it }, Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            VectorNumber("X", rootX, { rootX = it }, Modifier.weight(1f))
            VectorNumber("Y", rootY, { rootY = it }, Modifier.weight(1f))
            VectorNumber("Comp.", rootLen, { rootLen = it }, Modifier.weight(1f))
        }
        val rx = rootX.replace(',', '.').toFloatOrNull()
        val ry = rootY.replace(',', '.').toFloatOrNull()
        val rl = rootLen.replace(',', '.').toFloatOrNull()
        VectorCompactButton(
            text = "Criar esqueleto",
            emphasized = true,
            enabled = rx != null && ry != null && rl != null && rl >= 1f,
            onClick = {
                vector.createBone(rootName.ifBlank { "Raiz" }, null, rl!!, 0f)
                vector.setSkeletonOrigin(rx!!, ry!!)
                onChanged()
            },
            modifier = Modifier.fillMaxWidth(),
        )
        return
    }

    val activeBone =
        rig.bone(vector.activeBoneId ?: "")
            ?: rig.bones.firstOrNull()?.also { vector.activeBoneId = it.id }

    // Skeleton Origin
    var origX by remember(rig, revision) { mutableStateOf(String.format(Locale.ROOT, "%.0f", rig.rootX)) }
    var origY by remember(rig, revision) { mutableStateOf(String.format(Locale.ROOT, "%.0f", rig.rootY)) }
    var origRot by remember(rig, revision) { mutableStateOf(String.format(Locale.ROOT, "%.0f", rig.rotation)) }
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        VectorNumber("Origem X", origX, { origX = it }, Modifier.weight(1f))
        VectorNumber("Origem Y", origY, { origY = it }, Modifier.weight(1f))
        VectorNumber("Rot. (°)", origRot, { origRot = it }, Modifier.weight(1f))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        val ox = origX.replace(',', '.').toFloatOrNull()
        val oy = origY.replace(',', '.').toFloatOrNull()
        val orot = origRot.replace(',', '.').toFloatOrNull()
        VectorCompactButton(
            text = "Mover origem",
            enabled = ox != null && oy != null && orot != null,
            onClick = {
                vector.setSkeletonOrigin(ox!!, oy!!, orot)
                onChanged()
            },
            modifier = Modifier.weight(1f),
        )
        VectorCompactButton(
            text = "Centralizar",
            onClick = {
                vector.setSkeletonOrigin(engine.width / 2f, engine.height / 2f, rig.rotation)
                onChanged()
            },
            modifier = Modifier.weight(1f),
        )
    }

    HorizontalDivider()
    VectorSectionLabel("Hierarquia (${rig.bones.size} ossos)")
    fun boneDepth(bone: VectorBone): Int {
        var d = 0
        var cur: VectorBone? = bone
        val seen = mutableSetOf<String>()
        while (cur?.parentId != null && seen.add(cur.id)) {
            d++
            cur = rig.bone(cur.parentId!!)
        }
        return d.coerceAtMost(6)
    }
    rig.bones.forEach { bone ->
        val isSelected = bone.id == activeBone?.id
        val depth = boneDepth(bone)
        Surface(
            onClick = {
                vector.activeBoneId = bone.id
                vector.render()
                onChanged()
            },
            shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
            color =
                if (isSelected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth().padding(start = (depth * 10).dp),
        ) {
            Row(
                Modifier.heightIn(min = 28.dp).padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    Icons.Default.LinearScale,
                    null,
                    Modifier.size(13.dp),
                    tint =
                        if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    bone.name,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "${bone.localAngle.toInt()}°",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                IconButton(
                    onClick = {
                        vector.deleteBone(bone.id)
                        onChanged()
                    },
                    modifier = Modifier.size(22.dp),
                ) {
                    Icon(Icons.Default.Close, "Remover osso", Modifier.size(13.dp))
                }
            }
        }
    }

    // Add child bone attached to activeBone
    var newChildName by remember { mutableStateOf("") }
    var newChildLen by remember { mutableStateOf("60") }
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        VectorTextField(
            label = "Novo filho",
            value = newChildName,
            onChange = { newChildName = it },
            modifier = Modifier.weight(1.2f),
        )
        VectorNumber("Comp.", newChildLen, { newChildLen = it }, Modifier.weight(0.7f))
        val childLenVal = newChildLen.replace(',', '.').toFloatOrNull()
        VectorCompactButton(
            text = "+ Filho",
            emphasized = true,
            enabled = childLenVal != null && childLenVal >= 1f,
            onClick = {
                val label = newChildName.ifBlank { "Osso ${rig.bones.size + 1}" }
                vector.createBone(label, activeBone?.id, childLenVal!!, 0f)
                newChildName = ""
                onChanged()
            },
        )
    }

    if (activeBone != null) {
        HorizontalDivider()
        var boneMenu by remember { mutableStateOf(false) }
        VectorDropdownButton(
            label = "Osso ativo: ${activeBone.name}",
            expanded = boneMenu,
            onExpandedChange = { boneMenu = it },
            modifier = Modifier.fillMaxWidth(),
        ) {
            rig.bones.forEach { bone ->
                VectorDropdownItem(
                    text = bone.name,
                    onClick = {
                        vector.activeBoneId = bone.id
                        boneMenu = false
                        vector.render()
                        onChanged()
                    },
                )
            }
        }

        var boneName by remember(activeBone.id, revision) { mutableStateOf(activeBone.name) }
        var boneLen by remember(activeBone.id, revision) {
            mutableStateOf(String.format(Locale.ROOT, "%.0f", activeBone.length))
        }
        val lenVal = boneLen.replace(',', '.').toFloatOrNull()
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            VectorTextField("Nome", boneName, { boneName = it }, Modifier.weight(1.2f))
            VectorNumber("Comp.", boneLen, { boneLen = it }, Modifier.weight(0.7f))
            VectorCompactButton(
                text = "Ok",
                enabled = boneName.isNotBlank() && lenVal != null && lenVal >= 1f,
                onClick = {
                    vector.updateBone(activeBone.id, name = boneName, length = lenVal)
                    onChanged()
                },
            )
        }
        if (activeBone.parentId != null) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("Anexar em:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                listOf("tip" to "Ponta", "base" to "Base").forEach { (mode, label) ->
                    WorkspaceChoiceChip(
                        selected = activeBone.attachTo == mode,
                        onClick = {
                            vector.updateBone(activeBone.id, attachTo = mode)
                            onChanged()
                        },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }
        }
        VectorLiveSlider(
            value = activeBone.localAngle,
            valueRange = -180f..180f,
            label = { "Ângulo (${activeBone.name}): ${it.toInt()}°" },
            onPreview = { angle ->
                vector.beginInteractiveEdit()
                vector.poseBone(activeBone.id, angle)
            },
            onFinished = {
                vector.endInteractiveEdit()
                onChanged()
            },
        )

        HorizontalDivider()
        VectorSectionLabel("Vínculo de objetos")
        var bindType by remember { mutableStateOf("cutout") }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf("cutout" to "Rígido", "path" to "Caminho", "smooth_path" to "Suave").forEach { (value, label) ->
                WorkspaceChoiceChip(
                    selected = bindType == value,
                    onClick = { bindType = value },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                )
            }
        }
        VectorCompactButton(
            text =
                if (selected != null) "Vincular: ${selected.name.ifBlank { "Objeto" }}"
                else "Selecione um objeto para vincular",
            emphasized = selected != null,
            enabled = selected != null,
            onClick = {
                vector.bindSelected(activeBone.id, bindType)
                onChanged()
            },
            modifier = Modifier.fillMaxWidth(),
        )
        val bound = rig.bindings.filter { it.boneId == activeBone.id }
        bound.forEach { binding ->
            val objName = vector.objectById(binding.targetId)?.name?.ifBlank { "Objeto" } ?: binding.targetId
            Surface(
                shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier.heightIn(min = 26.dp).padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "$objName · ${binding.type}",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            vector.unbindObject(binding.targetId)
                            onChanged()
                        },
                        modifier = Modifier.size(22.dp),
                    ) {
                        Icon(Icons.Default.LinkOff, "Desvincular", Modifier.size(13.dp))
                    }
                }
            }
        }

        HorizontalDivider()
        VectorSectionLabel("IK & Alvo")
        var ikX by remember(activeBone.id, revision) {
            mutableStateOf(String.format(Locale.ROOT, "%.0f", activeBone.worldX1))
        }
        var ikY by remember(activeBone.id, revision) {
            mutableStateOf(String.format(Locale.ROOT, "%.0f", activeBone.worldY1))
        }
        val xValue = ikX.replace(',', '.').toFloatOrNull()
        val yValue = ikY.replace(',', '.').toFloatOrNull()
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            VectorNumber("IK X", ikX, { ikX = it }, Modifier.weight(1f))
            VectorNumber("IK Y", ikY, { ikY = it }, Modifier.weight(1f))
            VectorCompactButton(
                text = "IK",
                enabled = xValue != null && yValue != null,
                onClick = {
                    vector.solveRigIk(activeBone.id, xValue!!, yValue!!)
                    onChanged()
                },
            )
        }
        var aimX by remember(activeBone.id, revision) {
            mutableStateOf(String.format(Locale.ROOT, "%.0f", activeBone.aimX))
        }
        var aimY by remember(activeBone.id, revision) {
            mutableStateOf(String.format(Locale.ROOT, "%.0f", activeBone.aimY))
        }
        val aimXValue = aimX.replace(',', '.').toFloatOrNull()
        val aimYValue = aimY.replace(',', '.').toFloatOrNull()
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            VectorNumber("Alvo X", aimX, { aimX = it }, Modifier.weight(1f))
            VectorNumber("Alvo Y", aimY, { aimY = it }, Modifier.weight(1f))
            VectorCompactButton(
                text = "Apontar",
                enabled = aimXValue != null && aimYValue != null,
                onClick = {
                    vector.setAim(activeBone.id, aimXValue!!, aimYValue!!)
                    onChanged()
                },
            )
            VectorCompactButton(
                text = "Livre",
                enabled = activeBone.constraint != "none",
                onClick = {
                    vector.clearConstraint(activeBone.id)
                    onChanged()
                },
            )
        }

        HorizontalDivider()
        VectorSectionLabel("Física do osso")
        var physicsMode by remember(activeBone.id, revision) { mutableStateOf(activeBone.physicsMode) }
        var restAngle by remember(activeBone.id, revision) {
            mutableStateOf(String.format(Locale.ROOT, "%.0f", activeBone.restAngle))
        }
        var stiffness by remember(activeBone.id, revision) {
            mutableStateOf(String.format(Locale.ROOT, "%.2f", activeBone.stiffness))
        }
        var mass by remember(activeBone.id, revision) {
            mutableStateOf(String.format(Locale.ROOT, "%.1f", activeBone.mass))
        }
        var minAngle by remember(activeBone.id, revision) {
            mutableStateOf(String.format(Locale.ROOT, "%.0f", activeBone.minAngle))
        }
        var maxAngle by remember(activeBone.id, revision) {
            mutableStateOf(String.format(Locale.ROOT, "%.0f", activeBone.maxAngle))
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf("kinematic" to "Cinemático", "ragdoll" to "Ragdoll", "secondary" to "Secundário").forEach { (value, label) ->
                WorkspaceChoiceChip(
                    selected = physicsMode == value,
                    onClick = { physicsMode = value },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            VectorNumber("Repouso°", restAngle, { restAngle = it }, Modifier.weight(1f))
            VectorNumber("Rigidez", stiffness, { stiffness = it }, Modifier.weight(1f))
            VectorNumber("Massa", mass, { mass = it }, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            VectorNumber("Mín°", minAngle, { minAngle = it }, Modifier.weight(1f))
            VectorNumber("Máx°", maxAngle, { maxAngle = it }, Modifier.weight(1f))
        }
        VectorCompactButton(
            text = "Aplicar física ao osso",
            onClick = {
                vector.configureBonePhysics(
                    activeBone.id,
                    physicsMode,
                    restAngle.replace(',', '.').toFloatOrNull() ?: 0f,
                    stiffness.replace(',', '.').toFloatOrNull() ?: .5f,
                    minAngle.replace(',', '.').toFloatOrNull() ?: -180f,
                    maxAngle.replace(',', '.').toFloatOrNull() ?: 180f,
                    mass.replace(',', '.').toFloatOrNull() ?: 1f,
                )
                onChanged()
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }

    HorizontalDivider()
    VectorSectionLabel("Simulação e bake")
    var gravity by remember { mutableStateOf("1") }
    var ragdollSteps by remember { mutableStateOf("12") }
    val gravityValue = gravity.replace(',', '.').toFloatOrNull()
    val stepsValue = ragdollSteps.toIntOrNull()
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        VectorNumber("Gravidade", gravity, { gravity = it }, Modifier.weight(1f))
        VectorNumber("Passos", ragdollSteps, { ragdollSteps = it }, Modifier.weight(1f))
        VectorCompactButton(
            text = "Simular",
            enabled = gravityValue != null && stepsValue != null && stepsValue in 1..120,
            onClick = {
                vector.stepRagdoll(gravityValue!!, .98f, stepsValue!!)
                onChanged()
            },
        )
    }
    var bakeFrames by remember { mutableStateOf("60") }
    val framesValue = bakeFrames.toIntOrNull()
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        VectorNumber("Quadros p/ bake", bakeFrames, { bakeFrames = it }, Modifier.weight(1f))
        VectorCompactButton(
            text = "Bakear",
            enabled = framesValue != null && framesValue in 1..600,
            onClick = {
                vector.bakeRig(framesValue!!, 2)
                onChanged()
            },
        )
    }
    VectorCompactButton(
        text = "Remover esqueleto",
        onClick = {
            vector.clearSkeleton()
            onChanged()
        },
        modifier = Modifier.fillMaxWidth(),
    )
}
