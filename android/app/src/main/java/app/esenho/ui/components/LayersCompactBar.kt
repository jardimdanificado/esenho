package app.esenho.ui.components

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.esenho.nativeengine.EsenhoEngine

/** Layer selection and management share one dropdown in the guides/layers bar. */
@Composable
fun LayersCompactBar(
    engine: EsenhoEngine,
    revision: Int,
    onChanged: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var layers by remember { mutableStateOf(engine.layers.toList().reversed()) }
    var activeId by remember { mutableIntStateOf(engine.activeLayerIndex) }
    var menu by remember { mutableStateOf(false) }
    var allLayers by remember { mutableStateOf(false) }
    var renamingLayerId by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(revision) {
        layers = engine.layers.toList().reversed()
        activeId = engine.activeLayerIndex
    }

    fun refresh() {
        layers = engine.layers.toList().reversed()
        activeId = engine.activeLayerIndex
        onChanged()
    }

    CompactBarSurface(modifier.widthIn(max = 160.dp), dense = true) {
        Box(Modifier.fillMaxWidth()) {
            WorkspaceBarSelector(
                layers.firstOrNull { it.id == activeId }?.name ?: "Camadas",
                "Todas as camadas",
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Default.Layers,
                selected = allLayers || menu,
                dense = true,
            ) { allLayers = true }
            DropdownMenu(allLayers, { allLayers = false }, modifier = Modifier.width(260.dp)) {
                Column(Modifier.heightIn(max = 200.dp).verticalScroll(rememberScrollState())) {
                    layers.forEach { layer ->
                        DropdownMenuItem(
                            text = { Text(layer.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            leadingIcon = {
                                IconButton(
                                    onClick = { engine.setLayerVisible(layer.id, !layer.visible); refresh() },
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Icon(
                                        if (layer.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                        if (layer.visible) "Ocultar camada ${layer.name}" else "Mostrar camada ${layer.name}",
                                        Modifier.size(18.dp),
                                    )
                                }
                            },
                            trailingIcon = if (layer.id == activeId) { { Icon(Icons.Default.Check, null) } } else null,
                            onClick = { engine.selectLayer(layer.id); allLayers = false; refresh() },
                        )
                    }
                }
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("Adicionar camada") },
                    leadingIcon = { Icon(Icons.Default.Add, null) },
                    onClick = { engine.addLayer(); allLayers = false; refresh() },
                )
                DropdownMenuItem(
                    text = { Text("Opções de camadas") },
                    leadingIcon = { Icon(Icons.Default.Settings, null) },
                    onClick = { allLayers = false; menu = true },
                )
            }
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem(
                    text = { Text("Adicionar camada") },
                    onClick = { engine.addLayer(); menu = false; refresh() },
                )
                DropdownMenuItem(
                    text = { Text("Renomear camada") },
                    leadingIcon = { Icon(Icons.Default.Edit, null) },
                    enabled = layers.any { it.id == activeId },
                    onClick = { renamingLayerId = activeId; menu = false },
                )
                DropdownMenuItem(
                    text = { Text("Duplicar camada") },
                    enabled = layers.isNotEmpty(),
                    onClick = { engine.duplicateLayer(activeId); menu = false; refresh() },
                )
                DropdownMenuItem(
                    text = { Text("Mover para cima") },
                    enabled = layers.firstOrNull()?.id != activeId,
                    onClick = { engine.moveLayerUp(activeId); menu = false; refresh() },
                )
                DropdownMenuItem(
                    text = { Text("Mover para baixo") },
                    enabled = layers.lastOrNull()?.id != activeId,
                    onClick = { engine.moveLayerDown(activeId); menu = false; refresh() },
                )
                DropdownMenuItem(
                    text = { Text("Mesclar com a de baixo") },
                    enabled = layers.size > 1 && layers.lastOrNull()?.id != activeId,
                    onClick = { engine.mergeDown(activeId); menu = false; refresh() },
                )
                DropdownMenuItem(
                    text = { Text("Excluir camada") },
                    enabled = layers.isNotEmpty(),
                    onClick = { engine.deleteLayer(activeId); menu = false; refresh() },
                )
                HorizontalDivider()
                val active = layers.firstOrNull { it.id == activeId }
                if (active != null) {
                    var localOpacity by remember(active.id) { mutableFloatStateOf(active.opacity.toFloat()) }
                    var isDraggingOpacity by remember(active.id) { mutableStateOf(false) }
                    LaunchedEffect(active.id, active.opacity) {
                        if (!isDraggingOpacity) localOpacity = active.opacity.toFloat()
                    }
                    Text(
                        "Opacidade: ${(localOpacity * 100 / 255).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                    Slider(
                        value = localOpacity.coerceIn(0f, 255f),
                        onValueChange = {
                            isDraggingOpacity = true
                            localOpacity = it
                            engine.setLayerOpacity(activeId, it.toInt(), commitUndo = false)
                            onChanged()
                        },
                        onValueChangeFinished = {
                            isDraggingOpacity = false
                            engine.setLayerOpacity(activeId, localOpacity.toInt(), commitUndo = true)
                            refresh()
                        },
                        valueRange = 0f..255f,
                        modifier = Modifier.widthIn(min = 200.dp).padding(horizontal = 12.dp),
                    )
                }
            }
        }
    }
    renamingLayerId?.let { id ->
        engine.layers.firstOrNull { it.id == id }?.let { layer ->
            RenameDialog(
                title = "Renomear camada",
                initialName = layer.name,
                onConfirm = { name ->
                    engine.renameLayer(id, name)
                    renamingLayerId = null
                    refresh()
                },
                onDismiss = { renamingLayerId = null },
            )
        }
    }
}
