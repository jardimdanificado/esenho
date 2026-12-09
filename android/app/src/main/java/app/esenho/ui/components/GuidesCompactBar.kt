package app.esenho.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.esenho.nativeengine.EsenhoEngine
import app.esenho.nativeengine.VectorGuideObject
import app.esenho.nativeengine.VectorGuideTool
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Ultra-compact single-row vector guide bar with an Instagram-style horizontal scroll wheel. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GuidesCompactBar(
    engine: EsenhoEngine,
    revision: Int,
    onChanged: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var addMenu by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var multiSelect by remember { mutableStateOf(false) }
    var renamingGuideId by remember { mutableStateOf<String?>(null) }

    val guides = remember(revision, engine.vectorGuidesRevision, engine.vectorGuides.size) {
        engine.vectorGuides.toList()
    }
    val selectedGuides = remember(revision, engine.vectorGuidesRevision, engine.selectedVectorGuideId, engine.selectedVectorGuideIds.size) {
        engine.selectedVectorGuides()
    }
    val selectedGuide = engine.selectedVectorGuide()
    val selectedIndex = guides.indexOfFirst { it.id == engine.selectedVectorGuideId }
    val anyVisible = guides.any { it.visible }

    val listState = rememberLazyListState()
    val snapFling = rememberSnapFlingBehavior(listState)
    val scope = rememberCoroutineScope()
    var userScrollActive by remember { mutableStateOf(false) }
    val currentGuides by rememberUpdatedState(guides)
    val currentMultiSelect by rememberUpdatedState(multiSelect)

    LaunchedEffect(listState.interactionSource) {
        listState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start) {
                userScrollActive = true
            }
        }
    }

    LaunchedEffect(listState.isScrollInProgress) {
        if (!listState.isScrollInProgress) {
            userScrollActive = false
        }
    }

    // Keep wheel centered on externally selected guide (canvas tap, add, undo) without triggering userScrollActive.
    LaunchedEffect(selectedIndex, guides.size) {
        if (selectedIndex in guides.indices && !userScrollActive && !listState.isScrollInProgress) {
            val centerIdx = listState.layoutInfo.visibleItemsInfo.minByOrNull { info ->
                val viewportCenter = (listState.layoutInfo.viewportStartOffset + listState.layoutInfo.viewportEndOffset) / 2
                abs((info.offset + info.size / 2) - viewportCenter)
            }?.index
            if (centerIdx != selectedIndex) {
                listState.scrollToItem(selectedIndex)
            }
        }
    }

    // Select guide closest to the center ONLY during user-initiated scroll/fling.
    LaunchedEffect(listState) {
        snapshotFlow {
            if (!userScrollActive || !listState.isScrollInProgress || currentMultiSelect) return@snapshotFlow -1
            val info = listState.layoutInfo
            if (info.visibleItemsInfo.isEmpty()) return@snapshotFlow -1
            val viewportCenter = (info.viewportStartOffset + info.viewportEndOffset) / 2
            info.visibleItemsInfo.minByOrNull { item ->
                abs((item.offset + item.size / 2) - viewportCenter)
            }?.index ?: -1
        }
            .distinctUntilChanged()
            .map { idx -> idx.takeIf { it in currentGuides.indices } }
            .collect { centerIdx ->
                if (centerIdx != null && userScrollActive) {
                    val target = currentGuides[centerIdx]
                    if (engine.selectedVectorGuideId != target.id) {
                        engine.selectVectorGuide(target.id, additive = false)
                        onChanged()
                    }
                }
            }
    }

    CompactBarSurface(modifier, dense = true) {
        Box {
            IconButton(
                onClick = { addMenu = true },
                modifier = Modifier.size(WorkspaceStyle.DenseButtonSize),
            ) {
                Icon(Icons.Default.Add, "Nova guia", Modifier.size(WorkspaceStyle.DenseIconSize))
            }
            DropdownMenu(addMenu, { addMenu = false }) {
                val cx = engine.width * 0.5f
                val cy = engine.height * 0.5f
                val sz = (minOf(engine.width, engine.height) * 0.25f).coerceAtLeast(48f)
                DropdownMenuItem(
                    text = { Text("Retângulo") },
                    onClick = {
                        engine.addVectorGuide(VectorGuideObject.rectangle(cx, cy, sz * 1.4f, sz))
                        addMenu = false
                        onChanged()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Elipse") },
                    onClick = {
                        engine.addVectorGuide(VectorGuideObject.ellipse(cx, cy, sz * 0.65f, sz * 0.5f))
                        addMenu = false
                        onChanged()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Polígono") },
                    onClick = {
                        engine.addVectorGuide(VectorGuideObject.polygon(cx, cy, sz * 0.6f, 6))
                        addMenu = false
                        onChanged()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Estrela") },
                    onClick = {
                        engine.addVectorGuide(VectorGuideObject.star(cx, cy, sz * 0.65f, sz * 0.3f, 5))
                        addMenu = false
                        onChanged()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Caneta Bézier") },
                    onClick = {
                        engine.vectorGuideController.tool = VectorGuideTool.PEN
                        addMenu = false
                        onChanged()
                    },
                )
            }
        }
        IconButton(
            onClick = {
                if (selectedGuide != null) {
                    engine.toggleVectorGuideVisible(selectedGuide.id)
                } else {
                    engine.toggleAllVectorGuidesVisible()
                }
                onChanged()
            },
            enabled = guides.isNotEmpty(),
            modifier = Modifier.size(WorkspaceStyle.DenseButtonSize),
        ) {
            val eyeOn = selectedGuide?.visible ?: anyVisible
            Icon(
                if (eyeOn) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                if (selectedGuide != null) "Visibilidade da guia" else "Visibilidade de todas",
                Modifier.size(WorkspaceStyle.DenseIconSize),
            )
        }
        Surface(
            shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
            color = if (multiSelect) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .size(WorkspaceStyle.DenseButtonSize)
                .clip(RoundedCornerShape(WorkspaceStyle.ItemRadius))
                .clickable { multiSelect = !multiSelect },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Default.SelectAll,
                    if (multiSelect) "Desativar multi-seleção" else "Selecionar várias guias",
                    Modifier.size(WorkspaceStyle.DenseIconSize),
                    tint = if (multiSelect) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (guides.isEmpty()) {
            Box(
                Modifier.weight(1f).height(WorkspaceStyle.DenseItemHeight),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "Sem guias",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                )
            }
        } else {
            val counterText = if (selectedGuides.size > 1) {
                "${selectedGuides.size}/${guides.size}"
            } else if (selectedIndex >= 0) {
                "${selectedIndex + 1}/${guides.size}"
            } else {
                "0/${guides.size}"
            }
            Text(
                counterText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.padding(horizontal = 3.dp),
            )
            BoxWithConstraints(
                Modifier.weight(1f).height(WorkspaceStyle.DenseItemHeight),
                contentAlignment = Alignment.Center,
            ) {
                val slotWidth = 14.dp
                val sidePad = ((maxWidth - slotWidth) / 2f).coerceAtLeast(0.dp)
                LazyRow(
                    state = listState,
                    flingBehavior = snapFling,
                    contentPadding = PaddingValues(horizontal = sidePad),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(guides.size, key = { guides[it].id }) { idx ->
                        val guide = guides[idx]
                        val isSel = engine.isVectorGuideSelected(guide.id)
                        val barHeight = when {
                            isSel -> 18.dp
                            !guide.visible -> 6.dp
                            idx % 2 == 0 -> 13.dp
                            else -> 10.dp
                        }
                        val barColor = when {
                            isSel -> MaterialTheme.colorScheme.tertiary
                            guide.visible -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
                        }
                        Box(
                            modifier = Modifier
                                .width(slotWidth)
                                .fillMaxHeight()
                                .clickable {
                                    userScrollActive = false
                                    engine.selectVectorGuide(
                                        if (!multiSelect && isSel) null else guide.id,
                                        additive = multiSelect,
                                    )
                                    scope.launch { listState.scrollToItem(idx) }
                                    onChanged()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                if (guide.locked) {
                                    Box(
                                        Modifier
                                            .size(3.dp)
                                            .background(MaterialTheme.colorScheme.error, CircleShape),
                                    )
                                    Spacer(Modifier.height(1.dp))
                                }
                                Box(
                                    Modifier
                                        .width(if (isSel) 3.dp else 2.dp)
                                        .height(barHeight)
                                        .background(barColor, RoundedCornerShape(1.dp)),
                                )
                            }
                        }
                    }
                }
                // Subtle center indicator line (Instagram Stories scrubber style)
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .width(4.dp)
                        .height(2.dp)
                        .background(MaterialTheme.colorScheme.tertiary, RoundedCornerShape(1.dp)),
                )
            }
        }
        Box {
            IconButton(onClick = { menu = true }, modifier = Modifier.size(WorkspaceStyle.DenseButtonSize)) {
                Icon(Icons.Default.MoreVert, "Opções de guias", Modifier.size(WorkspaceStyle.DenseIconSize))
            }
            DropdownMenu(menu, { menu = false }) {
                if (guides.isNotEmpty()) {
                    DropdownMenuItem(
                        text = { Text(if (anyVisible) "Ocultar todas as guias" else "Mostrar todas as guias") },
                        leadingIcon = {
                            Icon(if (anyVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility, null)
                        },
                        onClick = { engine.toggleAllVectorGuidesVisible(); menu = false; onChanged() },
                    )
                }
                if (selectedGuides.size >= 2) {
                    DropdownMenuItem(
                        text = { Text("Aplicar (${selectedGuides.size}) na camada") },
                        onClick = { engine.applySelectedVectorGuides(keepGuide = true); menu = false; onChanged() },
                    )
                    DropdownMenuItem(
                        text = { Text("Combinar em 1 guia") },
                        onClick = { engine.combineSelectedGuidesCompound(); menu = false; onChanged() },
                    )
                    DropdownMenuItem(
                        text = { Text("Excluir (${selectedGuides.size}) guias") },
                        onClick = {
                            selectedGuides.forEach { engine.removeVectorGuide(it.id) }
                            menu = false
                            onChanged()
                        },
                    )
                    HorizontalDivider()
                }
                if (selectedGuide != null) {
                    DropdownMenuItem(
                        text = { Text("Aplicar na camada") },
                        onClick = { engine.applyVectorGuide(selectedGuide.id, keepGuide = true); menu = false; onChanged() },
                    )
                    DropdownMenuItem(
                        text = { Text("Duplicar guia") },
                        onClick = { engine.duplicateVectorGuide(selectedGuide.id); menu = false; onChanged() },
                    )
                    DropdownMenuItem(
                        text = { Text(if (selectedGuide.locked) "Desbloquear guia" else "Bloquear guia") },
                        onClick = { engine.toggleVectorGuideLocked(selectedGuide.id); menu = false; onChanged() },
                    )
                    DropdownMenuItem(
                        text = { Text("Renomear guia") },
                        leadingIcon = { Icon(Icons.Default.Edit, null) },
                        onClick = { renamingGuideId = selectedGuide.id; menu = false },
                    )
                    DropdownMenuItem(
                        text = { Text("Excluir guia") },
                        onClick = { engine.removeVectorGuide(selectedGuide.id); menu = false; onChanged() },
                    )
                }
            }
        }
    }

    renamingGuideId?.let { id ->
        engine.vectorGuides.firstOrNull { it.id == id }?.let { guide ->
            RenameDialog(
                title = "Renomear guia",
                initialName = guide.name,
                onConfirm = { name ->
                    engine.renameVectorGuide(id, name)
                    renamingGuideId = null
                    onChanged()
                },
                onDismiss = { renamingGuideId = null },
            )
        }
    }
}
