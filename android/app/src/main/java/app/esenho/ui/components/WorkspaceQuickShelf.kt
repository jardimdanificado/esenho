package app.esenho.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.esenho.nativeengine.EsenhoEngine

/** Scrollable color swatches with fixed current-color and favorites/history controls. */
@Composable
fun WorkspaceQuickShelf(
    engine: EsenhoEngine,
    revision: Int,
    onChanged: () -> Unit,
    onColor: () -> Unit,
    shelfMode: Int,
    onShelfModeChange: (Int) -> Unit,
    favoriteBrushIds: Set<String> = emptySet(),
    colorPopup: @Composable () -> Unit = {},
) {
    val colors = remember(engine, revision, shelfMode) {
        when (shelfMode) {
            0 -> engine.recentColors.toList()
            else -> engine.palettes.firstOrNull { it.id == engine.activePaletteId }?.colors
                ?: engine.palettes.firstOrNull()?.colors.orEmpty()
        }
    }
    val allBrushes = remember(engine, revision) { engine.brushLibrary() + engine.presetEntries() }
    val brushes = remember(engine, revision, shelfMode, favoriteBrushIds) {
        val ids = if (shelfMode == 2) favoriteBrushIds.toList() else engine.recentBrushIds.toList()
        ids.mapNotNull { id -> allBrushes.firstOrNull { it.id == id } }
    }
    val scrollState = rememberScrollState()

    Surface(color = MaterialTheme.colorScheme.surface) {
        Row(
            Modifier.fillMaxWidth().height(WorkspaceStyle.BarHeight)
                .padding(horizontal = WorkspaceStyle.BarPadding)
                .semantics { contentDescription = "Barra de amostras de cor" },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Box(
                Modifier.size(WorkspaceStyle.ButtonSize).clickable(onClick = onColor).semantics {
                    contentDescription =
                        "Cor atual #%06X; abrir Color Studio"
                            .format(engine.currentColor and 0xFFFFFF)
                },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(WorkspaceStyle.CurrentColorDotSize)
                        .clip(CircleShape)
                        .background(Color(engine.currentColor))
                        .border(1.dp, MaterialTheme.colorScheme.onSurfaceVariant, CircleShape)
                )
                colorPopup()
            }
            if (shelfMode < 2 && colors.isEmpty()) {
                Text(
                    if (shelfMode == 0) "Cores recentes" else "Cores favoritas",
                    Modifier.weight(1f).clickable(onClick = onColor),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            } else if (shelfMode < 2) {
                Row(
                    Modifier.weight(1f)
                        .horizontalScroll(scrollState)
                        .semantics { contentDescription = "Amostras de cor" },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    colors.forEach { color ->
                        Box(
                            Modifier.size(WorkspaceStyle.SwatchSize)
                                .clip(RoundedCornerShape(3.dp))
                                .background(Color(color))
                                .border(
                                    if (engine.currentColor == color) 2.dp else 1.dp,
                                    if (engine.currentColor == color)
                                        MaterialTheme.colorScheme.onSurface
                                    else
                                        MaterialTheme.colorScheme.outlineVariant,
                                    RoundedCornerShape(3.dp),
                                )
                                .clickable { engine.currentColor = color; onChanged() }
                                .semantics {
                                    contentDescription = "Usar cor #%06X".format(color and 0xFFFFFF)
                                }
                        )
                    }
                }
            } else {
                Row(
                    Modifier.weight(1f).horizontalScroll(scrollState)
                        .semantics { contentDescription = if (shelfMode == 2) "Pincéis favoritos" else "Pincéis recentes" },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    brushes.forEach { brush ->
                        Surface(
                            onClick = { if (brush.select(engine)) onChanged() },
                            shape = RoundedCornerShape(3.dp),
                            color = if (brush.id == engine.activeLibraryId || brush.id == engine.activeBrushId)
                                MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Row(Modifier.padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Brush, null, Modifier.size(14.dp))
                                Text(brush.name, Modifier.padding(start = 4.dp), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                        }
                    }
                    if (brushes.isEmpty()) Text(
                        if (shelfMode == 2) "Pincéis favoritos" else "Pincéis recentes",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Box(
                Modifier.size(WorkspaceStyle.ButtonSize).clickable {
                    onShelfModeChange((shelfMode + 1) % 4)
                }.semantics {
                    contentDescription = when (shelfMode) {
                        0 -> "Mostrar cores favoritas"
                        1 -> "Mostrar pincéis favoritos"
                        2 -> "Mostrar pincéis recentes"
                        else -> "Mostrar cores recentes"
                    }
                },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    when (shelfMode) {
                        0, 3 -> Icons.Default.History
                        1, 2 -> Icons.Default.Star
                        else -> Icons.Default.History
                    },
                    null,
                    Modifier.size(WorkspaceStyle.BarIconSize),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
