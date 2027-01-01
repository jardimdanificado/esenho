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
                TrajectoryBarMenu(opMenu, { opMenu = false }) {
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
            TrajectoryBarMenu(moreMenu, { moreMenu = false }) {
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
