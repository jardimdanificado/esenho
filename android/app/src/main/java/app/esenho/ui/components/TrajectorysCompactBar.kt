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
import app.esenho.nativeengine.VectorTrajectoryObject

@Composable
internal fun TrajectoryBarMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    AnchoredWorkspacePopup(
        expanded = expanded,
        onDismiss = onDismiss,
        modifier = Modifier.width(240.dp),
        respectAutoClose = false,
        contentPadding = PaddingValues(vertical = 4.dp),
        content = content,
    )
}

/** Shape thumbnail + index/total pill opening the multi-trajectory selector grid, without a "Trajetória" word prefix. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TrajectoryShapePickerButton(
    engine: EsenhoEngine,
    trajectories: List<VectorTrajectoryObject>,
    selectedTrajectories: List<VectorTrajectoryObject>,
    selectedTrajectory: VectorTrajectoryObject?,
    onChanged: () -> Unit,
) {
    var gridOpen by remember { mutableStateOf(false) }
    val autoClose = LocalAutoClosePanels.current
    val anyVisible = trajectories.any { it.visible }
    val multiSelect = engine.vectorTrajectoryController.trajectoryAdditiveSelect
    val selectedIndex = trajectories.indexOfFirst { it.id == engine.selectedVectorTrajectoryId }
    val summaryText = when {
        trajectories.isEmpty() -> "0/0"
        selectedTrajectories.size > 1 -> "${selectedTrajectories.size} sel. / ${trajectories.size}"
        selectedIndex >= 0 -> "${selectedIndex + 1}/${trajectories.size}"
        else -> "0/${trajectories.size}"
    }
    val summaryTint = if (selectedTrajectories.isNotEmpty()) {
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
                        if (trajectories.isEmpty()) "Nenhuma trajetória criada" else "Selecionar trajetória (${trajectories.size})",
                    )
                }
            },
            state = rememberTooltipState(),
        ) {
            Surface(
                shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
                color = if (gridOpen || selectedTrajectories.isNotEmpty()) {
                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = if (gridOpen) 1f else 0.7f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                },
                modifier = Modifier
                    .height(WorkspaceStyle.ItemHeight)
                    .clip(RoundedCornerShape(WorkspaceStyle.ItemRadius))
                    .clickable(enabled = trajectories.isNotEmpty()) { gridOpen = !gridOpen }
                    .semantics { contentDescription = "Abrir grade de trajetórias" },
            ) {
                Row(
                    Modifier.padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    if (selectedTrajectory != null && selectedTrajectories.size <= 1) {
                        TrajectoryShapeThumbnail(selectedTrajectory, summaryTint, Modifier.size((16f * WorkspaceStyle.barScale).dp))
                    }
                    Text(
                        summaryText,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        color = summaryTint,
                    )
                    if (trajectories.isNotEmpty()) {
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
            expanded = gridOpen && trajectories.isNotEmpty(),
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
                        "Trajetórias (${trajectories.size})",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = { engine.toggleAllVectorTrajectoriesVisible(); onChanged() },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                        modifier = Modifier.height(26.dp),
                    ) {
                        Text(if (anyVisible) "Ocultar todas" else "Mostrar todas", style = MaterialTheme.typography.labelSmall)
                    }
                    WorkspaceChoiceChip(
                        selected = multiSelect,
                        onClick = {
                            engine.vectorTrajectoryController.trajectoryAdditiveSelect = !multiSelect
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
                    trajectories.chunked(columns).forEachIndexed { rowIdx, rowTrajectories ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            rowTrajectories.forEachIndexed { colIdx, trajectory ->
                                val idx = rowIdx * columns + colIdx
                                val isSel = engine.isVectorTrajectorySelected(trajectory.id)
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
                                        .alpha(if (trajectory.visible) 1f else 0.45f)
                                        .clip(RoundedCornerShape(WorkspaceStyle.ItemRadius))
                                        .clickable {
                                            engine.selectVectorTrajectory(
                                                if (!multiSelect && isSel) null else trajectory.id,
                                                additive = multiSelect,
                                            )
                                            onChanged()
                                            if (!multiSelect && autoClose) gridOpen = false
                                        },
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                    ) {
                                        TrajectoryShapeThumbnail(
                                            trajectory,
                                            Color(engine.currentColor),
                                            Modifier.size(20.dp),
                                        )
                                        Spacer(Modifier.width(3.dp))
                                        Text(
                                            "${idx + 1}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = cellTint,
                                        )
                                        if (trajectory.locked) {
                                            Spacer(Modifier.width(2.dp))
                                            Icon(Icons.Default.Lock, null, Modifier.size(10.dp), tint = cellTint)
                                        }
                                    }
                                }
                            }
                            repeat(columns - rowTrajectories.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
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
private fun TrajectoryShapeThumbnail(
    trajectory: VectorTrajectoryObject,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val composeData = remember(trajectory.id, trajectory.geometryVersion, trajectory.closed) {
        val raw = trajectory.toPath()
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
