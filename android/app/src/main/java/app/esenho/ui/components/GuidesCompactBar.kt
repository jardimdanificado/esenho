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

/** Shape thumbnail + index/total pill opening the multi-guide selector grid, without a "Guia" word prefix. */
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
    val selectedIndex = guides.indexOfFirst { it.id == engine.selectedVectorGuideId }
    val summaryText = when {
        guides.isEmpty() -> "0/0"
        selectedGuides.size > 1 -> "${selectedGuides.size} sel. / ${guides.size}"
        selectedIndex >= 0 -> "${selectedIndex + 1}/${guides.size}"
        else -> "0/${guides.size}"
    }
    val summaryTint = if (selectedGuides.isNotEmpty()) {
        MaterialTheme.colorScheme.onTertiaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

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
                color = if (gridOpen || selectedGuides.isNotEmpty()) {
                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = if (gridOpen) 1f else 0.7f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                },
                modifier = Modifier
                    .height(WorkspaceStyle.ItemHeight)
                    .clip(RoundedCornerShape(WorkspaceStyle.ItemRadius))
                    .clickable(enabled = guides.isNotEmpty()) { gridOpen = !gridOpen }
                    .semantics { contentDescription = "Abrir grade de guias" },
            ) {
                Row(
                    Modifier.padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    if (selectedGuide != null && selectedGuides.size <= 1) {
                        GuideShapeThumbnail(selectedGuide, summaryTint, Modifier.size((16f * WorkspaceStyle.barScale).dp))
                    }
                    Text(
                        summaryText,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        color = summaryTint,
                    )
                    if (guides.isNotEmpty()) {
                        Icon(
                            Icons.Default.ExpandMore,
                            null,
                            Modifier.size((13f * WorkspaceStyle.barScale).dp),
                            tint = summaryTint,
                        )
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
                                        GuideShapeThumbnail(
                                            guide,
                                            guide.appearance?.color?.let { Color(it) } ?: cellTint,
                                            Modifier.size(20.dp),
                                        )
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

/** Direct selection list for the top-bar guide menu. */
@Composable
internal fun GuideManagerList(
    engine: EsenhoEngine,
    guides: List<VectorGuideObject>,
    onChanged: () -> Unit,
) {
    val multi = engine.vectorGuideController.guideAdditiveSelect
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Seleção múltipla", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
        Switch(checked = multi, onCheckedChange = {
            engine.vectorGuideController.guideAdditiveSelect = it
            onChanged()
        })
    }
    if (guides.isEmpty()) {
        Text("Nenhuma guia criada", Modifier.padding(8.dp), style = MaterialTheme.typography.bodySmall)
    }
    Column(Modifier.fillMaxWidth().heightIn(max = 160.dp).verticalScroll(rememberScrollState())) {
        guides.forEach { guide ->
            val selected = engine.isVectorGuideSelected(guide.id)
            DropdownMenuItem(
                text = { Text(guide.name, maxLines = 1, style = MaterialTheme.typography.bodySmall) },
                leadingIcon = {
                    GuideShapeThumbnail(guide, MaterialTheme.colorScheme.onSurfaceVariant, Modifier.size(22.dp))
                },
                trailingIcon = {
                    if (selected) Icon(Icons.Default.Check, "Guia selecionada", Modifier.size(18.dp))
                },
                onClick = {
                    engine.selectVectorGuide(if (selected && !multi) null else guide.id, additive = multi)
                    onChanged()
                },
                contentPadding = PaddingValues(horizontal = 8.dp),
            )
        }
    }
}

private class ThumbnailPathCache {
    var width = -1f
    var height = -1f
    var pad = -1f
    var path: androidx.compose.ui.graphics.Path? = null
}

@Composable
private fun GuideShapeThumbnail(
    guide: VectorGuideObject,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val composeData = remember(guide.id, guide.geometryVersion, guide.closed) {
        val raw = guide.toPath()
        val bounds = android.graphics.RectF()
        raw.computeBounds(bounds, true)
        Triple(raw, bounds, ThumbnailPathCache())
    }
    Canvas(modifier) {
        val (raw, bounds, cache) = composeData
        val pad = 2.dp.toPx()
        val availW = (size.width - pad * 2f).coerceAtLeast(1f)
        val availH = (size.height - pad * 2f).coerceAtLeast(1f)
        val bw = bounds.width()
        val bh = bounds.height()
        if (bw < 0.5f && bh < 0.5f) {
            drawCircle(tint, radius = 2.dp.toPx(), center = center)
            return@Canvas
        }
        val cached = if (cache.width == size.width && cache.height == size.height && cache.pad == pad) cache.path else null
        val path = cached ?: run {
            val scale = minOf(
                if (bw > 0.5f) availW / bw else Float.MAX_VALUE,
                if (bh > 0.5f) availH / bh else Float.MAX_VALUE,
            ).coerceAtMost(10f)
            val matrix = android.graphics.Matrix().apply {
                postTranslate(-bounds.centerX(), -bounds.centerY())
                postScale(scale, scale)
                postTranslate(size.width * 0.5f, size.height * 0.5f)
            }
            android.graphics.Path(raw).apply { transform(matrix) }.asComposePath().also {
                cache.width = size.width
                cache.height = size.height
                cache.pad = pad
                cache.path = it
            }
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(
                width = 1.4.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}
