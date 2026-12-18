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
    colorsRecent: Boolean,
    onToggleColorsRecent: () -> Unit,
    colorPopup: @Composable () -> Unit = {},
) {
    val colors = remember(engine, revision, colorsRecent) {
        (if (colorsRecent) engine.recentColors
        else
            engine.palettes.firstOrNull { it.id == engine.activePaletteId }?.colors
                ?: engine.palettes.firstOrNull()?.colors.orEmpty()).toList()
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
            if (colors.isEmpty()) {
                Text(
                    if (colorsRecent) "Cores recentes" else "Cores favoritas",
                    Modifier.weight(1f).clickable(onClick = onColor),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            } else {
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
            }
            Box(
                Modifier.size(WorkspaceStyle.ButtonSize).clickable(onClick = onToggleColorsRecent).semantics {
                    contentDescription =
                        if (colorsRecent) "Mostrar cores favoritas"
                        else "Mostrar cores recentes"
                },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (colorsRecent) Icons.Default.History else Icons.Default.Star,
                    null,
                    Modifier.size(WorkspaceStyle.BarIconSize),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
