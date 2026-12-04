package app.esenho.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import app.esenho.nativeengine.EsenhoEngine

/** Single-row layer picker that lives above the tool strip. */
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
    var draggingId by remember { mutableStateOf<Int?>(null) }
    var dragRemainder by remember { mutableFloatStateOf(0f) }
    val chipPixels =
        with(androidx.compose.ui.platform.LocalDensity.current) {
            (WorkspaceStyle.ItemHeight + WorkspaceStyle.ItemGap + 3.dp).toPx()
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

    CompactBarSurface(modifier) {
            IconButton(
                onClick = { engine.addLayer(); refresh() },
                modifier = Modifier.size(36.dp),
            ) {
                Icon(Icons.Default.Add, "Adicionar camada", Modifier.size(18.dp))
            }
            Row(
                Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                layers.forEach { layer ->
                    // Stable identity keeps the in-flight drag alive while the stack reorders.
                    key(layer.id) {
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
                            Modifier.height(WorkspaceStyle.ItemHeight)
                                .clip(RoundedCornerShape(WorkspaceStyle.ItemRadius))
                                .pointerInput(layer.id, chipPixels) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            engine.selectLayer(layer.id)
                                            draggingId = layer.id
                                            dragRemainder = 0f
                                            refresh()
                                        },
                                        onDragEnd = {
                                            draggingId = null
                                            dragRemainder = 0f
                                        },
                                        onDragCancel = {
                                            draggingId = null
                                            dragRemainder = 0f
                                        },
                                        onDrag = { change, amount ->
                                            change.consume()
                                            dragRemainder += amount.x
                                            val steps = (dragRemainder / chipPixels).toInt()
                                            if (steps != 0) {
                                                repeat(kotlin.math.abs(steps)) {
                                                    if (steps > 0) engine.moveLayerDown(layer.id)
                                                    else engine.moveLayerUp(layer.id)
                                                }
                                                dragRemainder -= steps * chipPixels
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
                            Modifier.padding(horizontal = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                if (layer.visible) Icons.Default.Visibility
                                else Icons.Default.VisibilityOff,
                                if (layer.visible) "Ocultar camada" else "Mostrar camada",
                                Modifier
                                    .size(14.dp)
                                    .clickable {
                                        engine.setLayerVisible(layer.id, !layer.visible)
                                        refresh()
                                    },
                            )
                            Text(
                                layer.name,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                color =
                                    if (layer.id == activeId) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    }
                }
                engine.vectorGuides.toList().forEach { guide ->
                    key("vg:${guide.id}") {
                        val isSel = guide.id == engine.selectedVectorGuideId
                        Surface(
                            shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
                            color =
                                if (isSel) MaterialTheme.colorScheme.tertiaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (isSel) MaterialTheme.colorScheme.tertiary
                                else MaterialTheme.colorScheme.outlineVariant,
                            ),
                            modifier =
                                Modifier.height(WorkspaceStyle.ItemHeight)
                                    .clip(RoundedCornerShape(WorkspaceStyle.ItemRadius))
                                    .clickable {
                                        engine.selectVectorGuide(if (isSel) null else guide.id)
                                        refresh()
                                    },
                        ) {
                            Row(
                                Modifier.padding(horizontal = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    if (guide.visible) Icons.Default.Visibility
                                    else Icons.Default.VisibilityOff,
                                    if (guide.visible) "Ocultar guia" else "Mostrar guia",
                                    Modifier.size(14.dp).clickable {
                                        engine.toggleVectorGuideVisible(guide.id)
                                        refresh()
                                    },
                                )
                                Text(
                                    "◇ ${guide.name}",
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    color =
                                        if (isSel) MaterialTheme.colorScheme.onTertiaryContainer
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.MoreVert, "Opções de camadas", Modifier.size(18.dp))
                }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("Adicionar camada") },
                        onClick = { engine.addLayer(); menu = false; refresh() },
                    )
                    DropdownMenuItem(
                        text = { Text("Caneta Bézier (Guia)") },
                        onClick = {
                            engine.vectorGuideController.tool = app.esenho.nativeengine.VectorGuideTool.PEN
                            menu = false; refresh()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Traço Vetorial Livre (Guia)") },
                        onClick = {
                            engine.vectorGuideController.tool = app.esenho.nativeengine.VectorGuideTool.DRAW
                            menu = false; refresh()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Vetorizar Camada (Trace)") },
                        onClick = {
                            engine.traceActiveLayerToVectorGuides()
                            engine.vectorGuideController.tool = app.esenho.nativeengine.VectorGuideTool.NODES
                            menu = false; refresh()
                        },
                    )
                    val cx = engine.width / 2f
                    val cy = engine.height / 2f
                    val sz = minOf(engine.width, engine.height) * 0.35f
                    DropdownMenuItem(
                        text = { Text("+ Guia: Retângulo") },
                        onClick = {
                            engine.addVectorGuide(app.esenho.nativeengine.VectorGuideObject.rectangle(cx, cy, sz, sz * 0.7f))
                            menu = false; refresh()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("+ Guia: Elipse") },
                        onClick = {
                            engine.addVectorGuide(app.esenho.nativeengine.VectorGuideObject.ellipse(cx, cy, sz * 0.5f, sz * 0.38f))
                            menu = false; refresh()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("+ Guia: Polígono") },
                        onClick = {
                            engine.addVectorGuide(app.esenho.nativeengine.VectorGuideObject.polygon(cx, cy, sz * 0.48f, 6))
                            menu = false; refresh()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("+ Guia: Estrela") },
                        onClick = {
                            engine.addVectorGuide(app.esenho.nativeengine.VectorGuideObject.star(cx, cy, sz * 0.5f, sz * 0.22f, 5))
                            menu = false; refresh()
                        },
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Duplicar camada") },
                        enabled = layers.isNotEmpty(),
                        onClick = { engine.duplicateLayer(activeId); menu = false; refresh() },
                    )
                    DropdownMenuItem(
                        text = { Text("Novo grupo") },
                        onClick = {
                            engine.editRasterGroups { engine.createRasterLayerGroup() }
                            menu = false
                            refresh()
                        },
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
}
