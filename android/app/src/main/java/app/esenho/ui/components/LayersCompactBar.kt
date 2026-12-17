package app.esenho.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.esenho.nativeengine.EsenhoEngine

/** Ultra-compact single-row layer picker that lives above the tool strip. */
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
    var draggingId by remember { mutableStateOf<Int?>(null) }
    var dragVisibleLayerIds by remember { mutableStateOf<Set<Int>?>(null) }
    val defaultChipPixels =
        with(androidx.compose.ui.platform.LocalDensity.current) {
            48.dp.toPx()
        }

    LaunchedEffect(revision) {
        layers = engine.layers.toList().reversed()
        activeId = engine.activeLayerIndex
    }

    fun refresh() {
        layers = engine.layers.toList().reversed()
        activeId = engine.activeLayerIndex
        onChanged()
    }

    CompactBarSurface(modifier, dense = true) {
        IconButton(
            onClick = { engine.addLayer(); refresh() },
            modifier = Modifier.size(WorkspaceStyle.DenseButtonSize),
        ) {
            Icon(Icons.Default.Add, "Adicionar camada", Modifier.size(WorkspaceStyle.DenseIconSize))
        }
        BoxWithConstraints(Modifier.weight(1f)) {
            val capacity = ((maxWidth - 114.dp) / 96.dp).toInt().coerceAtLeast(0)
            val visible = compactCollectionRange(layers.size, layers.indexOfFirst { it.id == activeId }, capacity)
            // Keep the same members mounted until release. Selecting a neighbour at
            // long-press start or moving beyond this window must not cancel its gesture.
            val frozenIds = dragVisibleLayerIds
            val visibleLayers = if (frozenIds != null) layers.filter { it.id in frozenIds }
                else visible.map { layers[it] }
            val latestVisibleIds by rememberUpdatedState(visibleLayers.map { it.id }.toSet())
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(WorkspaceStyle.ItemGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                visibleLayers.forEach { layer ->
                    // Stable identity + root-space drag tracking keeps multi-step reordering smooth.
                    key(layer.id) {
                        val drag = remember(layer.id) { LayerReorderDrag() }
                        var chipCoordinates by remember(layer.id) { mutableStateOf<LayoutCoordinates?>(null) }
                        var reorderToken by remember(layer.id) { mutableLongStateOf(0L) }
                        Surface(
                            shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
                            color =
                                when {
                                    draggingId == layer.id ->
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                    layer.id == activeId ->
                                        MaterialTheme.colorScheme.primaryContainer
                                    else ->
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                },
                            modifier =
                                Modifier
                                    .height(WorkspaceStyle.DenseItemHeight)
                                    .width(94.dp)
                                    .onGloballyPositioned { chipCoordinates = it }
                                    .clip(RoundedCornerShape(WorkspaceStyle.ItemRadius))
                                    .pointerInput(layer.id, defaultChipPixels) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = { offset ->
                                                dragVisibleLayerIds = latestVisibleIds
                                                engine.selectLayer(layer.id)
                                                draggingId = layer.id
                                                reorderToken = engine.beginLayerOrderChange()
                                                val rootX = chipCoordinates?.takeIf { it.isAttached }?.localToRoot(offset)?.x ?: offset.x
                                                drag.start(rootX)
                                                refresh()
                                            },
                                            onDragEnd = {
                                                draggingId = null
                                                dragVisibleLayerIds = null
                                                reorderToken = 0L
                                            },
                                            onDragCancel = {
                                                draggingId = null
                                                dragVisibleLayerIds = null
                                                reorderToken = 0L
                                            },
                                            onDrag = { change, _ ->
                                                change.consume()
                                                val coords = chipCoordinates?.takeIf { it.isAttached } ?: return@detectDragGesturesAfterLongPress
                                                val stepWidth = coords.size.width.toFloat().coerceAtLeast(defaultChipPixels)
                                                val steps = drag.move(coords.localToRoot(change.position).x, stepWidth)
                                                if (steps != 0) {
                                                    engine.moveLayerByOrderDelta(
                                                        layer.id,
                                                        steps,
                                                        captureUndo = false,
                                                        orderHistoryToken = reorderToken,
                                                    )
                                                    refresh()
                                                }
                                            },
                                        )
                                    }
                                    .clickable {
                                        engine.selectLayer(layer.id)
                                        refresh()
                                    },
                        ) {
                            Row(
                                Modifier.padding(horizontal = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Box(
                                    Modifier.width(24.dp).fillMaxHeight().clickable {
                                        engine.setLayerVisible(layer.id, !layer.visible)
                                        refresh()
                                    },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        if (layer.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                        if (layer.visible) "Ocultar camada" else "Mostrar camada",
                                        Modifier.size(WorkspaceStyle.DenseIconSize),
                                    )
                                }
                                Text(
                                    layer.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                    color =
                                        if (layer.id == activeId) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                Box {
                    WorkspaceBarSelector("Todas (${layers.size})", "Todas as camadas", modifier = Modifier.width(112.dp), dense = true) { allLayers = true }
                    DropdownMenu(allLayers, { allLayers = false }) {
                        layers.forEach { layer ->
                            DropdownMenuItem(
                                text = { Text(layer.name) },
                                leadingIcon = { Icon(if (layer.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff, null) },
                                trailingIcon = if (layer.id == activeId) { { Icon(Icons.Default.Check, null) } } else null,
                                onClick = { engine.selectLayer(layer.id); allLayers = false; refresh() },
                            )
                        }
                    }
                }
            }
        }
        Box {
            IconButton(onClick = { menu = true }, modifier = Modifier.size(WorkspaceStyle.DenseButtonSize)) {
                Icon(Icons.Default.MoreVert, "Opções de camadas", Modifier.size(WorkspaceStyle.DenseIconSize))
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
