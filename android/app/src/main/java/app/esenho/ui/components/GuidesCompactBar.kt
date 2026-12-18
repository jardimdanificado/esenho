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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import app.esenho.nativeengine.EsenhoEngine
import app.esenho.nativeengine.VectorGuideObject
import app.esenho.nativeengine.VectorGuideTool

@Composable
internal fun GuideBarMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    AnchoredWorkspacePopup(
        expanded = expanded,
        onDismiss = onDismiss,
        modifier = Modifier.width(240.dp),
        contentPadding = PaddingValues(vertical = 4.dp),
        content = content,
    )
}

/** Plus button opening preset shape templates and Bézier pen mode for vector guides. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GuideAddButton(
    engine: EsenhoEngine,
    onChanged: () -> Unit,
) {
    var addMenu by remember { mutableStateOf(false) }
    Box {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
            tooltip = { PlainTooltip { Text("Nova guia") } },
            state = rememberTooltipState(),
        ) {
            IconButton(
                onClick = { addMenu = true },
                modifier = Modifier.size(WorkspaceStyle.ButtonSize),
            ) {
                Icon(Icons.Default.Add, "Nova guia", Modifier.size(WorkspaceStyle.BarIconSize))
            }
        }
        GuideBarMenu(addMenu, { addMenu = false }) {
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
}

/** Bordered shape thumbnail + 2x2 grid badge button opening the multi-guide selector grid. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GuideShapePickerButton(
    engine: EsenhoEngine,
    guides: List<VectorGuideObject>,
    selectedGuides: List<VectorGuideObject>,
    selectedGuide: VectorGuideObject?,
    onChanged: () -> Unit,
) {
    var gridOpen by remember { mutableStateOf(false) }
    val anyVisible = guides.any { it.visible }
    val multiSelect = engine.vectorGuideController.guideAdditiveSelect
    val active = gridOpen || selectedGuides.isNotEmpty()
    val tint = if (active) {
        MaterialTheme.colorScheme.onTertiaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val displayGuide = selectedGuide ?: guides.firstOrNull()

    Box {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
            tooltip = {
                PlainTooltip {
                    Text(
                        if (guides.isEmpty()) "Nenhuma guia criada" else "Selecionar guia (${guides.size})",
                    )
                }
            },
            state = rememberTooltipState(),
        ) {
            Surface(
                shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
                color = if (active) {
                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = if (gridOpen) 1f else 0.78f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (guides.isEmpty()) 0.45f else 0.8f)
                },
                border = BorderStroke(
                    1.dp,
                    if (active) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (guides.isEmpty()) 0.45f else 0.9f)
                    },
                ),
                modifier = Modifier
                    .height(WorkspaceStyle.ItemHeight)
                    .alpha(if (guides.isEmpty()) 0.55f else 1f)
                    .clip(RoundedCornerShape(WorkspaceStyle.ItemRadius))
                    .clickable(enabled = guides.isNotEmpty()) { gridOpen = !gridOpen }
                    .semantics {
                        contentDescription = "Abrir grade de guias"
                        stateDescription = "${guides.size} guias"
                    },
            ) {
                Row(
                    Modifier.padding(horizontal = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    if (displayGuide != null) {
                        GuideShapeThumbnail(
                            displayGuide,
                            tint,
                            Modifier.size((15f * WorkspaceStyle.barScale).dp),
                        )
                    } else {
                        Canvas(Modifier.size((13f * WorkspaceStyle.barScale).dp)) {
                            drawRoundRect(
                                color = tint,
                                cornerRadius = CornerRadius(2.dp.toPx()),
                                style = Stroke(
                                    width = 1.2.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx())),
                                ),
                            )
                        }
                    }
                    Canvas(Modifier.size((7f * WorkspaceStyle.barScale).dp)) {
                        val dot = size.width * 0.36f
                        val r = CornerRadius(dot * 0.3f)
                        val gap = size.width - dot
                        val badgeColor = tint.copy(alpha = 0.9f)
                        drawRoundRect(badgeColor, Offset.Zero, Size(dot, dot), r)
                        drawRoundRect(badgeColor, Offset(gap, 0f), Size(dot, dot), r)
                        drawRoundRect(badgeColor, Offset(0f, gap), Size(dot, dot), r)
                        drawRoundRect(badgeColor, Offset(gap, gap), Size(dot, dot), r)
                    }
                }
            }
        }

        AnchoredWorkspacePopup(
            expanded = gridOpen && guides.isNotEmpty(),
            onDismiss = { gridOpen = false },
            modifier = Modifier.width(248.dp),
            contentPadding = PaddingValues(8.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                    TextButton(
                        onClick = { engine.toggleAllVectorGuidesVisible(); onChanged() },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                        modifier = Modifier.height(26.dp),
                    ) {
                        Text(if (anyVisible) "Ocultar todas" else "Mostrar todas", style = MaterialTheme.typography.labelSmall)
                    }
                    WorkspaceChoiceChip(
                        selected = multiSelect,
                        onClick = {
                            engine.vectorGuideController.guideAdditiveSelect = !multiSelect
                            onChanged()
                        },
                        label = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(Icons.Default.SelectAll, null, Modifier.size(12.dp))
                                Text("Multi", style = MaterialTheme.typography.labelSmall)
                            }
                        },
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
