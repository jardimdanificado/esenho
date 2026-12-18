package app.esenho.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.esenho.nativeengine.EsenhoEngine
import app.esenho.nativeengine.VectorGuideObject
import app.esenho.nativeengine.VectorGuideTool

/** Guide picker sized to share a row with the layer dropdown. */
@Composable
fun GuidesCompactBar(
    engine: EsenhoEngine,
    revision: Int,
    onChanged: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var addMenu by remember { mutableStateOf(false) }
    var gridOpen by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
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
    val multiSelect = engine.vectorGuideController.guideAdditiveSelect

    Box(modifier) {
        val summaryText = when {
            guides.isEmpty() -> "Guias"
            selectedGuides.size > 1 -> "${selectedGuides.size}/${guides.size} guias"
            selectedIndex >= 0 -> "Guia ${selectedIndex + 1}/${guides.size}"
            else -> "Guias (${guides.size})"
        }
        WorkspaceBarSelector(
            summaryText,
            "Abrir grade de guias",
            modifier = Modifier.fillMaxWidth(),
            leadingContent = {
                if (selectedGuide != null && selectedGuides.size <= 1) {
                    GuideShapeThumbnail(selectedGuide, LocalContentColor.current, Modifier.size(18.dp))
                } else {
                    Icon(Icons.Default.Polyline, null, Modifier.size(18.dp))
                }
            },
            selected = gridOpen || menu || addMenu,
            dense = true,
        ) { gridOpen = !gridOpen }

        AnchoredWorkspacePopup(
            expanded = gridOpen,
            onDismiss = { gridOpen = false },
            modifier = Modifier.width(248.dp),
        ) {
            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        "Guias (${guides.size})",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = { gridOpen = false; addMenu = true },
                        modifier = Modifier.size(WorkspaceStyle.ButtonSize),
                    ) {
                        Icon(Icons.Default.Add, "Nova guia", Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = { gridOpen = false; menu = true },
                        modifier = Modifier.size(WorkspaceStyle.ButtonSize),
                    ) {
                        Icon(Icons.Default.MoreHoriz, "Opções de guias", Modifier.size(18.dp))
                    }
                }

                if (guides.isEmpty()) {
                    Text(
                        "Adicione uma guia para começar",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val columns = 4
                Column(
                    Modifier.heightIn(max = 200.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    guides.chunked(columns).forEachIndexed { rowIdx, rowGuides ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            rowGuides.forEachIndexed { colIdx, guide ->
                                val idx = rowIdx * columns + colIdx
                                val isSel = engine.isVectorGuideSelected(guide.id)
                                val cellTint = if (isSel) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                Surface(
                                    shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
                                    color = if (isSel) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSel) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outlineVariant,
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(34.dp)
                                        .alpha(if (guide.visible) 1f else 0.45f)
                                        .clip(RoundedCornerShape(WorkspaceStyle.ItemRadius))
                                        .clickable {
                                            engine.selectVectorGuide(
                                                if (!multiSelect && isSel) null else guide.id,
                                                additive = multiSelect,
                                            )
                                            onChanged()
                                            if (!multiSelect) gridOpen = false
                                        },
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                    ) {
                                        GuideShapeThumbnail(guide, cellTint, Modifier.size(20.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text(
                                            "${idx + 1}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = cellTint,
                                        )
                                        if (guide.locked) {
                                            Spacer(Modifier.width(2.dp))
                                            Icon(Icons.Default.Lock, null, Modifier.size(10.dp), tint = cellTint)
                                        }
                                    }
                                }
                            }
                            repeat(columns - rowGuides.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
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
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem(
                text = { Text(if (multiSelect) "Desativar multi-seleção" else "Selecionar várias guias (grade e canvas)") },
                leadingIcon = { Icon(Icons.Default.SelectAll, null) },
                trailingIcon = if (multiSelect) { { Icon(Icons.Default.Check, null) } } else null,
                onClick = {
                    engine.vectorGuideController.guideAdditiveSelect = !multiSelect
                    menu = false
                    onChanged()
                },
            )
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
                    text = { Text(if (selectedGuide.visible) "Ocultar guia" else "Mostrar guia") },
                    leadingIcon = { Icon(if (selectedGuide.visible) Icons.Default.VisibilityOff else Icons.Default.Visibility, null) },
                    onClick = { engine.toggleVectorGuideVisible(selectedGuide.id); menu = false; onChanged() },
                )
                DropdownMenuItem(
                    text = { Text("Aplicar na camada") },
                    onClick = { engine.applyVectorGuide(selectedGuide.id, keepGuide = true); menu = false; onChanged() },
                )
                DropdownMenuItem(
                    text = { Text("Duplicar guia") },
                    onClick = { engine.duplicateVectorGuide(selectedGuide.id); menu = false; onChanged() },
                )
                if (selectedGuides.size == 1) GuideQuickActionItems(engine, selectedGuide, { menu = false }, onChanged)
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

@Composable
private fun GuideShapeThumbnail(
    guide: VectorGuideObject,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val composePath = remember(guide.id, guide.nodes.size, guide.subPaths.size, guide.closed, guide.nodes.hashCode()) {
        val raw = guide.toPath()
        val bounds = android.graphics.RectF()
        raw.computeBounds(bounds, true)
        raw to bounds
    }
    Canvas(modifier) {
        val (raw, bounds) = composePath
        val pad = 2.dp.toPx()
        val availW = (size.width - pad * 2f).coerceAtLeast(1f)
        val availH = (size.height - pad * 2f).coerceAtLeast(1f)
        val bw = bounds.width()
        val bh = bounds.height()
        if (bw < 0.5f && bh < 0.5f) {
            drawCircle(tint, radius = 2.dp.toPx(), center = center)
            return@Canvas
        }
        val scale = minOf(
            if (bw > 0.5f) availW / bw else Float.MAX_VALUE,
            if (bh > 0.5f) availH / bh else Float.MAX_VALUE,
        ).coerceAtMost(10f)
        val matrix = android.graphics.Matrix().apply {
            postTranslate(-bounds.centerX(), -bounds.centerY())
            postScale(scale, scale)
            postTranslate(size.width * 0.5f, size.height * 0.5f)
        }
        val transformed = android.graphics.Path(raw).apply { transform(matrix) }
        drawPath(
            path = transformed.asComposePath(),
            color = tint,
            style = Stroke(
                width = 1.4.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}
