package app.esenho.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Deselect
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.InvertColors
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.esenho.nativeengine.EsenhoEngine
import app.esenho.nativeengine.SelectionOp
import app.esenho.nativeengine.ToolMode

/** Dense selection bar with mode, wand options, core actions with tooltips, and grouped dropdown actions. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectionCompactBar(
    engine: EsenhoEngine,
    selectionActive: Boolean,
    canPasteSelection: Boolean,
    currentColor: Int,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onFill: () -> Unit,
    onCrop: () -> Unit,
    onPaste: () -> Unit,
    onSelectAll: () -> Unit,
    onInvert: () -> Unit,
    onFeather: () -> Unit,
    onDeselect: () -> Unit,
    onDeletePixels: () -> Unit,
    onTransform: () -> Unit,
    onCreateTip: () -> Unit,
    onCreateGrain: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onChanged: () -> Unit = {},
) {
    @Suppress("UNUSED_EXPRESSION")
    currentColor
    var opMenu by remember { mutableStateOf(false) }
    var wandPopup by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var tolerance by remember(engine.wandTolerance) { mutableFloatStateOf(engine.wandTolerance.toFloat()) }

    @Composable
    fun SelectionIconButton(
        icon: ImageVector,
        desc: String,
        enabled: Boolean = true,
        tint: Color = LocalContentColor.current,
        onClick: () -> Unit,
    ) {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
            tooltip = { PlainTooltip { Text(desc) } },
            state = rememberTooltipState(),
        ) {
            IconButton(
                onClick = onClick,
                enabled = enabled,
                modifier = Modifier.size(WorkspaceStyle.ButtonSize),
            ) {
                Icon(icon, desc, Modifier.size(WorkspaceStyle.BarIconSize), tint = tint)
            }
        }
    }

    CompactBarSurface(
        modifier.semantics { contentDescription = "Barra de seleção" },
    ) {
        val selected = engine.selectedStroke()
        if (selected != null) {
            SelectedContentActions(engine, selected, onChanged, onClose)
            return@CompactBarSurface
        }
        Row(
            Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(WorkspaceStyle.ItemGap),
        ) {
            Box {
                TooltipBox(
                    positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                    tooltip = { PlainTooltip { Text("Modo de seleção") } },
                    state = rememberTooltipState(),
                ) {
                    WorkspaceBarSelector(engine.selectionOp.displayName, "Modo de seleção") { opMenu = true }
                }
                WorkspaceContextMenu(opMenu, { opMenu = false }) {
                    SelectionOp.values().forEach { operation ->
                        DropdownMenuItem(
                            text = { Text(operation.displayName) },
                            trailingIcon = if (engine.selectionOp == operation) { { Icon(Icons.Default.Check, null) } } else null,
                            onClick = { engine.selectionOp = operation; opMenu = false },
                        )
                    }
                }
            }
            Box {
                TooltipBox(
                    positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                    tooltip = { PlainTooltip { Text("Opções da varinha mágica") } },
                    state = rememberTooltipState(),
                ) {
                    if (engine.currentTool == ToolMode.SELECT_WAND) {
                        WorkspaceBarSelector(
                            "Tol. ${tolerance.toInt()}",
                            "Opções da varinha mágica",
                            icon = Icons.Default.AutoFixHigh,
                        ) { wandPopup = !wandPopup }
                    } else {
                        IconButton(onClick = { wandPopup = !wandPopup }, modifier = Modifier.size(WorkspaceStyle.ButtonSize)) {
                            Icon(
                                Icons.Default.AutoFixHigh,
                                "Opções da varinha mágica",
                                Modifier.size(WorkspaceStyle.BarIconSize),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                AnchoredWorkspacePopup(wandPopup, { wandPopup = false }, modifier = Modifier.width(260.dp)) {
                    Text("Tolerância: ${tolerance.toInt()}", style = MaterialTheme.typography.labelSmall)
                    WorkspaceSlider(
                        value = tolerance,
                        valueRange = 0f..255f,
                        onValueChange = { tolerance = it; engine.wandTolerance = it.toInt() },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        var contiguous by remember(engine.wandContiguous) { mutableStateOf(engine.wandContiguous) }
                        Text("Apenas pixels conectados", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                        Switch(contiguous, { contiguous = it; engine.wandContiguous = it })
                    }
                }
            }
            SelectionIconButton(Icons.Default.Deselect, "Deselecionar", enabled = selectionActive, onClick = onDeselect)
            SelectionIconButton(Icons.Default.InvertColors, "Inverter seleção", enabled = selectionActive, onClick = onInvert)
            SelectionIconButton(Icons.Default.OpenWith, "Transformar seleção", enabled = selectionActive, onClick = onTransform)
            SelectionIconButton(
                Icons.Default.DeleteOutline,
                "Apagar pixels selecionados",
                enabled = selectionActive,
                tint = MaterialTheme.colorScheme.error,
                onClick = onDeletePixels,
            )
        }
        Box {
            SelectionIconButton(Icons.Default.MoreVert, "Mais ações de seleção") { moreMenu = true }
            WorkspaceContextMenu(moreMenu, { moreMenu = false }) {
                DropdownMenuItem(
                    text = { Text("Selecionar tudo") },
                    leadingIcon = { Icon(Icons.Default.SelectAll, null) },
                    onClick = { moreMenu = false; onSelectAll() },
                )
                DropdownMenuItem(
                    text = { Text("Suavizar borda") },
                    leadingIcon = { Icon(Icons.Default.BlurOn, null) },
                    enabled = selectionActive,
                    onClick = { moreMenu = false; onFeather() },
                )
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("Copiar seleção") },
                    leadingIcon = { Icon(Icons.Default.ContentCopy, null) },
                    enabled = selectionActive,
                    onClick = { moreMenu = false; onCopy() },
                )
                DropdownMenuItem(
                    text = { Text("Recortar seleção") },
                    leadingIcon = { Icon(Icons.Default.ContentCut, null) },
                    enabled = selectionActive,
                    onClick = { moreMenu = false; onCut() },
                )
                DropdownMenuItem(
                    text = { Text("Colar seleção") },
                    leadingIcon = { Icon(Icons.Default.ContentPaste, null) },
                    enabled = canPasteSelection,
                    onClick = { moreMenu = false; onPaste() },
                )
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("Preencher seleção") },
                    leadingIcon = { Icon(Icons.Default.FormatColorFill, null) },
                    enabled = selectionActive,
                    onClick = { moreMenu = false; onFill() },
                )
                DropdownMenuItem(
                    text = { Text("Cortar tela para seleção") },
                    leadingIcon = { Icon(Icons.Default.Crop, null) },
                    enabled = selectionActive,
                    onClick = { moreMenu = false; onCrop() },
                )
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("Criar ponta de pincel") },
                    enabled = selectionActive,
                    onClick = { moreMenu = false; onCreateTip() },
                )
                DropdownMenuItem(
                    text = { Text("Criar textura de grão") },
                    enabled = selectionActive,
                    onClick = { moreMenu = false; onCreateGrain() },
                )
                DropdownMenuItem(
                    text = { Text("Fechar barra de seleção") },
                    onClick = { moreMenu = false; onClose() },
                )
            }
        }
    }
}

/** Context actions occupy the existing selection bar after picking on the canvas. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun androidx.compose.foundation.layout.RowScope.SelectedContentActions(
    engine: EsenhoEngine,
    stroke: app.esenho.nativeengine.EditableStroke,
    onChanged: () -> Unit,
    onClose: () -> Unit,
) {
    val ctrl = engine.strokeController
    val targets = engine.selectedEditableStrokes()
    var more by remember { mutableStateOf(false) }
    var properties by remember { mutableStateOf(false) }
    var nodes by remember { mutableStateOf(false) }
    var colors by remember { mutableStateOf(false) }
    var patternCode by remember { mutableStateOf(false) }
    fun changed() { more = false; onChanged() }
    @Composable
    fun Action(icon: ImageVector, label: String, enabled: Boolean = true, action: () -> Unit) {
        TooltipBox(TooltipDefaults.rememberPlainTooltipPositionProvider(),
            { PlainTooltip { Text(label) } }, rememberTooltipState()) {
            IconButton(action, enabled = enabled, modifier = Modifier.size(WorkspaceStyle.ButtonSize)) {
                Icon(icon, label, Modifier.size(WorkspaceStyle.BarIconSize))
            }
        }
    }
    Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WorkspaceStyle.ItemGap)) {
        if (ctrl.tool == app.esenho.nativeengine.StrokeTool.PEN && ctrl.penStrokeId != null) {
            Action(Icons.Default.Check, "Concluir caminho aberto") { ctrl.finishPen(); onChanged() }
            Action(Icons.Default.Crop, "Fechar caminho da caneta", stroke.geometryEditable) { ctrl.closePen(); onChanged() }
        }
        if (ctrl.tool == app.esenho.nativeengine.StrokeTool.REFINE) {
            if (ctrl.hasPendingTopology) {
                Action(Icons.Default.Check, "Confirmar alteração") { ctrl.finishTopology(true); onChanged() }
                Action(Icons.Default.Close, "Cancelar alteração") { ctrl.finishTopology(false); onChanged() }
            } else if (ctrl.hasPendingRedraw) {
                Action(Icons.Default.Check, "Confirmar trecho") { ctrl.finishRedraw(true); onChanged() }
                Action(Icons.Default.Close, "Cancelar trecho") { ctrl.finishRedraw(false); onChanged() }
            }
        }
        Action(Icons.Default.OpenWith, "Mover, escalar ou girar", targets.any { it.geometryEditable }) {
            ctrl.tool = app.esenho.nativeengine.StrokeTool.TRANSFORM
            ctrl.showAuxiliaries = true
            onChanged()
        }
        Box {
            Action(NodeEditIcon, "Editar nós", stroke.geometryEditable) {
                ctrl.tool = app.esenho.nativeengine.StrokeTool.NODES
                ctrl.showAuxiliaries = true
                nodes = !nodes
                onChanged()
            }
            WorkspaceContextMenu(nodes, { nodes = false }) {
                Text("Arraste os nós na tela. Dois toques no contorno inserem um nó.",
                    style = MaterialTheme.typography.bodySmall)
                app.esenho.nativeengine.StrokeNodeType.entries.forEach { type ->
                    DropdownMenuItem({ Text(type.label) }, { ctrl.setSelectedNodeType(type); nodes = false; onChanged() },
                        enabled = stroke.geometryEditable)
                }
                DropdownMenuItem({ Text("Selecionar todos os nós") }, { ctrl.selectAllNodes(); nodes = false; onChanged() })
                DropdownMenuItem({ Text("Inserir nó no meio") }, { ctrl.insertMidpointNode(); nodes = false; onChanged() }, enabled = stroke.geometryEditable)
                DropdownMenuItem({ Text("Remover nó(s)") }, { ctrl.deleteSelectedNode(); nodes = false; onChanged() }, enabled = stroke.geometryEditable)
            }
        }
        Box {
            Action(Icons.Default.FormatColorFill, "Recolorir seleção", targets.any { !it.locked && it.appearance?.eraser != true }) { colors = true }
            if (colors) {
                ColorStudioModal(engine, initialColor = stroke.appearance?.color ?: engine.currentColor,
                    recentColors = engine.recentColors,
                    onColorChanged = { color ->
                        // Erasing keeps its meaning; color edits do not turn an eraser into ink.
                        engine.updateSelectedStrokeAppearance(app.esenho.nativeengine.StrokeAppearanceChange(color = color))
                        onChanged()
                    }, onDismiss = { colors = false })
            }
        }
        Action(Icons.Default.ContentCopy, "Duplicar seleção", targets.any { !it.locked }) {
            val copies = targets.filter { !it.locked }.mapNotNull { engine.duplicateStroke(it.id)?.id }
            engine.selectEditableStrokes(copies)
            changed()
        }
        Action(Icons.Default.DeleteOutline, "Apagar seleção", targets.any { !it.locked }) {
            ctrl.onCancel()
            targets.filter { !it.locked }.forEach { engine.removeStroke(it.id) }
            changed()
        }
        Box {
            Action(Icons.Default.AutoFixHigh, "Aparência da seleção") { properties = !properties }
            AnchoredWorkspacePopup(properties, { properties = false }, modifier = Modifier.width(304.dp)) {
                SelectionAppearanceSettings(engine, stroke, onChanged)
                if (stroke.fillConfig.pattern == app.esenho.nativeengine.BrushFillPattern.CUSTOM_JS) {
                    DropdownMenuItem({ Text("Editar cálculo JS") }, { properties = false; patternCode = true })
                }
            }
        }
        Action(Icons.Default.Deselect, "Deselecionar") { engine.exitStrokeMode(); onClose(); onChanged() }
    }
    Box {
        Action(Icons.Default.MoreVert, "Mais ações de seleção") { more = true }
        WorkspaceContextMenu(more, { more = false }) {
            if (targets.size == 1) {
                StrokeQuickActionItems(engine, stroke, { more = false }, onChanged)
                DropdownMenuItem({ Text("Continuar desenhando") }, {
                    ctrl.penStrokeId = stroke.id
                    ctrl.tool = app.esenho.nativeengine.StrokeTool.PEN
                    ctrl.selectedNodeIndex = stroke.nodes.lastIndex
                    changed()
                }, enabled = stroke.geometryEditable && !stroke.closed)
                DropdownMenuItem({ Text("Antes") }, {
                    engine.selectedStrokeIndex = engine.recordedStrokes().find { it.objectId == stroke.id }?.index
                    engine.modifySelectedStroke(EsenhoEngine.StrokeEdit.ORDER, -1f); changed()
                }, enabled = !stroke.locked)
                DropdownMenuItem({ Text("Depois") }, {
                    engine.selectedStrokeIndex = engine.recordedStrokes().find { it.objectId == stroke.id }?.index
                    engine.modifySelectedStroke(EsenhoEngine.StrokeEdit.ORDER, 1f); changed()
                }, enabled = !stroke.locked)
                if (stroke.closed) DropdownMenuItem({ Text("Selecionar área") }, {
                    if (engine.selectStrokeArea(stroke.id, SelectionOp.REPLACE)) engine.exitStrokeMode()
                    changed()
                })
            } else DropdownMenuItem({ Text("Combinar seleção") }, { engine.combineSelectedStrokesCompound(); changed() })
            DropdownMenuItem({ Text("Voltar a pintar") }, { engine.exitStrokeMode(); onClose(); changed() })
        }
    }
    if (patternCode) StrokeJsPatternDialog(engine, stroke, onChanged) { patternCode = false }
}
