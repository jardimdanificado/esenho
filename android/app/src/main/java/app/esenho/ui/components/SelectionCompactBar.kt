package app.esenho.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.esenho.nativeengine.EsenhoEngine
import app.esenho.nativeengine.SelectionOp
import app.esenho.nativeengine.ToolMode

/** Selection and magic-wand options with exposed controls on a scrollable dense bar. */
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
    var opMenu by remember { mutableStateOf(false) }
    var wandPopup by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var tolerance by remember(engine.wandTolerance) { mutableFloatStateOf(engine.wandTolerance.toFloat()) }

    CompactBarSurface(
        modifier.semantics { contentDescription = "Barra de seleção" },
        scrollable = true,
    ) {
        Text(
            "Seleção",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(end = 2.dp),
            maxLines = 1,
        )
        Box {
            WorkspaceBarSelector(engine.selectionOp.displayName, "Modo de seleção") { opMenu = true }
            DropdownMenu(opMenu, { opMenu = false }) {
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
            if (engine.currentTool == ToolMode.SELECT_WAND) {
                WorkspaceBarSelector(
                    "Tol. ${tolerance.toInt()}",
                    "Opções da varinha mágica",
                    icon = Icons.Default.AutoFixHigh,
                ) { wandPopup = true }
            } else {
                IconButton(onClick = { wandPopup = true }, modifier = Modifier.size(WorkspaceStyle.ButtonSize)) {
                    Icon(
                        Icons.Default.AutoFixHigh,
                        "Opções da varinha mágica",
                        Modifier.size(17.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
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
        IconButton(onClick = onInvert, enabled = selectionActive, modifier = Modifier.size(WorkspaceStyle.ButtonSize)) {
            Icon(Icons.Default.InvertColors, "Inverter seleção", Modifier.size(17.dp))
        }
        IconButton(onClick = onFeather, enabled = selectionActive, modifier = Modifier.size(WorkspaceStyle.ButtonSize)) {
            Icon(Icons.Default.BlurOn, "Suavizar borda", Modifier.size(17.dp))
        }
        IconButton(onClick = onDeselect, enabled = selectionActive, modifier = Modifier.size(WorkspaceStyle.ButtonSize)) {
            Icon(Icons.Default.Deselect, "Deselecionar", Modifier.size(17.dp))
        }
        IconButton(onClick = onSelectAll, modifier = Modifier.size(WorkspaceStyle.ButtonSize)) {
            Icon(Icons.Default.SelectAll, "Selecionar tudo", Modifier.size(17.dp))
        }
        IconButton(onClick = onCopy, enabled = selectionActive, modifier = Modifier.size(WorkspaceStyle.ButtonSize)) {
            Icon(Icons.Default.ContentCopy, "Copiar seleção", Modifier.size(17.dp))
        }
        IconButton(onClick = onCut, enabled = selectionActive, modifier = Modifier.size(WorkspaceStyle.ButtonSize)) {
            Icon(Icons.Default.ContentCut, "Recortar seleção", Modifier.size(17.dp))
        }
        IconButton(onClick = onPaste, enabled = canPasteSelection, modifier = Modifier.size(WorkspaceStyle.ButtonSize)) {
            Icon(Icons.Default.ContentPaste, "Colar seleção", Modifier.size(17.dp))
        }
        IconButton(onClick = onFill, enabled = selectionActive, modifier = Modifier.size(WorkspaceStyle.ButtonSize)) {
            Icon(Icons.Default.FormatColorFill, "Preencher seleção", Modifier.size(17.dp))
        }
        IconButton(onClick = onCrop, enabled = selectionActive, modifier = Modifier.size(WorkspaceStyle.ButtonSize)) {
            Icon(Icons.Default.Crop, "Cortar tela para seleção", Modifier.size(17.dp))
        }
        IconButton(onClick = onTransform, enabled = selectionActive, modifier = Modifier.size(WorkspaceStyle.ButtonSize)) {
            Icon(Icons.Default.OpenWith, "Transformar seleção", Modifier.size(17.dp))
        }
        IconButton(onClick = onDeletePixels, enabled = selectionActive, modifier = Modifier.size(WorkspaceStyle.ButtonSize)) {
            Icon(
                Icons.Default.DeleteOutline,
                "Apagar pixels selecionados",
                Modifier.size(17.dp),
                tint = MaterialTheme.colorScheme.error,
            )
        }
        Box {
            IconButton(onClick = { moreMenu = true }, modifier = Modifier.size(WorkspaceStyle.ButtonSize)) {
                Icon(Icons.Default.MoreVert, "Mais ações de seleção", Modifier.size(17.dp))
            }
            DropdownMenu(moreMenu, { moreMenu = false }) {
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
