package app.esenho.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Deselect
import androidx.compose.material.icons.filled.OpenWith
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

/**
 * Selection and magic-wand options as a single dense bar, matching the other
 * editor bars. It replaces the former selection panel.
 */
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
    var editMenu by remember { mutableStateOf(false) }
    var tolerance by remember(engine.wandTolerance) { mutableFloatStateOf(engine.wandTolerance.toFloat()) }

    CompactBarSurface(modifier.semantics { contentDescription = "Barra de seleção" }) {
        Box {
            WorkspaceBarSelector(engine.selectionOp.displayName, "Modo e ações de seleção") { opMenu = true }
            DropdownMenu(opMenu, { opMenu = false }) {
                SelectionOp.values().forEach { operation ->
                    DropdownMenuItem(
                        text = { Text(operation.displayName) },
                        trailingIcon = if (engine.selectionOp == operation) { { Icon(Icons.Default.Check, null) } } else null,
                        onClick = { engine.selectionOp = operation; opMenu = false },
                    )
                }
                androidx.compose.material3.HorizontalDivider()
                DropdownMenuItem(text = { Text("Selecionar tudo") }, onClick = { opMenu = false; onSelectAll() })
                DropdownMenuItem(text = { Text("Inverter seleção") }, enabled = selectionActive,
                    onClick = { opMenu = false; onInvert() })
                DropdownMenuItem(text = { Text("Suavizar borda") }, enabled = selectionActive,
                    onClick = { opMenu = false; onFeather() })
                DropdownMenuItem(text = { Text("Deselecionar") }, enabled = selectionActive,
                    onClick = { opMenu = false; onDeselect() })
                DropdownMenuItem(text = { Text("Fechar barra de seleção") }, onClick = { opMenu = false; onClose() })
            }
        }
        if (engine.currentTool == app.esenho.nativeengine.ToolMode.SELECT_WAND) Box {
            WorkspaceBarSelector("Tol. ${tolerance.toInt()}", "Opções da varinha mágica", icon = Icons.Default.AutoFixHigh) { wandPopup = true }
            AnchoredWorkspacePopup(wandPopup, { wandPopup = false }, modifier = Modifier.width(260.dp)) {
                Text("Tolerância: ${tolerance.toInt()}", style = MaterialTheme.typography.labelSmall)
                WorkspaceSlider(value = tolerance, valueRange = 0f..255f,
                    onValueChange = { tolerance = it; engine.wandTolerance = it.toInt() }, modifier = Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    var contiguous by remember(engine.wandContiguous) { mutableStateOf(engine.wandContiguous) }
                    Text("Apenas pixels conectados", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                    Switch(contiguous, { contiguous = it; engine.wandContiguous = it })
                }
            }
        }
        IconButton(onClick = onCopy, enabled = selectionActive, modifier = Modifier.size(WorkspaceStyle.ButtonSize)) {
            Icon(Icons.Default.ContentCopy, "Copiar seleção", Modifier.size(17.dp))
        }
        IconButton(onClick = onPaste, enabled = canPasteSelection, modifier = Modifier.size(WorkspaceStyle.ButtonSize)) {
            Icon(Icons.Default.ContentPaste, "Colar seleção", Modifier.size(17.dp))
        }
        IconButton(onClick = onTransform, enabled = selectionActive, modifier = Modifier.size(WorkspaceStyle.ButtonSize)) {
            Icon(Icons.Default.OpenWith, "Transformar seleção", Modifier.size(17.dp))
        }
        Box {
            WorkspaceBarSelector("Editar", "Editar pixels da seleção") { editMenu = true }
            DropdownMenu(editMenu, { editMenu = false }) {
                listOf(
                    Triple("Copiar seleção", selectionActive, onCopy),
                    Triple("Recortar seleção", selectionActive, onCut),
                    Triple("Colar seleção", canPasteSelection, onPaste),
                    Triple("Preencher seleção", selectionActive, onFill),
                    Triple("Cortar tela para seleção", selectionActive, onCrop),
                    Triple("Transformar seleção", selectionActive, onTransform),
                    Triple("Apagar pixels selecionados", selectionActive, onDeletePixels),
                    Triple("Criar ponta de pincel", selectionActive, onCreateTip),
                    Triple("Criar textura de grão", selectionActive, onCreateGrain),
                ).forEach { (label, enabled, action) ->
                    DropdownMenuItem(text = { Text(label) }, enabled = enabled, onClick = { editMenu = false; action() })
                }
            }
        }
        IconButton(onClick = onDeselect, enabled = selectionActive, modifier = Modifier.size(WorkspaceStyle.ButtonSize)) {
            Icon(Icons.Default.Deselect, "Deselecionar", Modifier.size(17.dp))
        }
    }
}
