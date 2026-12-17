package app.esenho.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.esenho.nativeengine.EsenhoEngine

/**
 * Two flat, independent strips: swatches and brush presets. Each strip keeps its
 * own favorites/history toggle. Entries select the
 * brush by catalog id, so a stale item can never swallow a tap.
 */
@Composable
fun WorkspaceQuickShelf(
    engine: EsenhoEngine,
    favoriteBrushIds: Set<String>,
    revision: Int,
    onChanged: () -> Unit,
    onOpenCurrentBrush: () -> Unit,
    onColor: () -> Unit,
    onPresets: () -> Unit,
    colorsRecent: Boolean,
    onToggleColorsRecent: () -> Unit,
    brushesRecent: Boolean,
    onToggleBrushesRecent: () -> Unit,
    showSwatches: Boolean = true,
    showBrushes: Boolean = true,
) {
    val brushes =
        remember(
            revision,
            favoriteBrushIds,
            brushesRecent,
            engine.presetCatalog.size,
            engine.brushCatalog.size,
            engine.jsBrushesRevision,
        ) {
            val catalog = engine.presetEntries() + engine.brushLibrary()
            if (brushesRecent) {
                val byId = catalog.associateBy { it.id }
                engine.recentBrushIds.mapNotNull { byId[it] }
            } else catalog.filter { it.id in favoriteBrushIds }
        }
    val colors =
        if (colorsRecent) engine.recentColors
        else
            engine.palettes.firstOrNull { it.id == engine.activePaletteId }?.colors
                ?: engine.palettes.firstOrNull()?.colors.orEmpty()
    val selected = brushes.selectedId(engine)
    var allColors by remember { mutableStateOf(false) }
    var allBrushes by remember { mutableStateOf(false) }

    val colorStrip: @Composable (Modifier) -> Unit = { modifier ->
        Row(
            modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Box(
                Modifier.size(32.dp).clickable(onClick = onColor).semantics {
                    contentDescription =
                        "Cor atual #%06X; abrir Color Studio"
                            .format(engine.currentColor and 0xFFFFFF)
                },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(20.dp)
                        .clip(CircleShape)
                        .background(Color(engine.currentColor))
                        .border(1.dp, MaterialTheme.colorScheme.onSurfaceVariant, CircleShape)
                )
            }
            if (colors.isEmpty())
                Text(
                    if (colorsRecent) "Cores recentes" else "Cores favoritas",
                    Modifier.weight(1f).clickable(onClick = onColor),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            else
                BoxWithConstraints(
                    Modifier.weight(1f),
                ) {
                    val capacity = ((maxWidth - 68.dp) / 28.dp).toInt().coerceAtLeast(0)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    compactCollectionRange(colors.size, colors.indexOf(engine.currentColor), capacity).forEach { index ->
                        val color = colors[index]
                        Box(
                            Modifier.size(24.dp)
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
                    Box {
                        WorkspaceBarSelector("${colors.size}", "Todas as cores", modifier = Modifier.width(64.dp), dense = true) { allColors = true }
                        AnchoredWorkspacePopup(allColors, { allColors = false }, Modifier.width(276.dp)) {
                            ColorShelfGrid(colors, engine.currentColor) { color ->
                                engine.currentColor = color; allColors = false; onChanged()
                            }
                        }
                    }
                    }
                }
            Box(
                Modifier.size(32.dp).clickable(onClick = onToggleColorsRecent).semantics {
                    contentDescription =
                        if (colorsRecent) "Mostrar cores favoritas"
                        else "Mostrar cores recentes"
                },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (colorsRecent) Icons.Default.History else Icons.Default.Star,
                    null,
                    Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    val brushStrip: @Composable (Modifier) -> Unit = { modifier ->
        Row(
            modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Box(
                Modifier.size(32.dp).clickable(onClick = onPresets).semantics {
                    contentDescription = "Abrir biblioteca de pincéis"
                },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.Brush,
                    null,
                    Modifier.size(19.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (brushes.isEmpty())
                Text(
                    if (brushesRecent) "Pincéis recentes" else "Pincéis favoritos",
                    Modifier.weight(1f).clickable(onClick = onPresets),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            else
                BoxWithConstraints(
                    Modifier.weight(1f),
                ) {
                    val capacity = ((maxWidth - 108.dp) / 120.dp).toInt().coerceAtLeast(0)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    compactCollectionRange(brushes.size, brushes.indexOfFirst { it.id == selected }, capacity).forEach { index ->
                        val brush = brushes[index]
                        Row(
                            Modifier.height(28.dp)
                                .width(116.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(
                                    if (brush.id == selected)
                                        MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                )
                                .clickable { brush.onTap(engine, brushes, onChanged, onOpenCurrentBrush) }
                                .semantics { contentDescription = "Usar pincel ${brush.name}" }
                                .padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                brushIcon(brush),
                                null,
                                Modifier.size(15.dp),
                            )
                            Text(
                                brush.name,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Box {
                        WorkspaceBarSelector("Todos (${brushes.size})", "Todos os pincéis da barra", modifier = Modifier.width(104.dp), dense = true) { allBrushes = true }
                        DropdownMenu(allBrushes, { allBrushes = false }) {
                            brushes.forEach { brush ->
                                DropdownMenuItem(
                                    text = { Text(brush.name) },
                                    leadingIcon = { Icon(brushIcon(brush), null, Modifier.size(18.dp)) },
                                    trailingIcon = if (brush.id == selected) { { Icon(Icons.Default.Check, null) } } else null,
                                    onClick = { allBrushes = false; brush.onTap(engine, brushes, onChanged, onOpenCurrentBrush) },
                                )
                            }
                        }
                    }
                    }
                }
            Box(
                Modifier.size(32.dp).clickable(onClick = onToggleBrushesRecent).semantics {
                    contentDescription =
                        if (brushesRecent) "Mostrar pincéis favoritos"
                        else "Mostrar pincéis recentes"
                },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (brushesRecent) Icons.Default.History else Icons.Default.Star,
                    null,
                    Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth()) {
            if (showSwatches) colorStrip(Modifier.fillMaxWidth().height(40.dp))
            if (showBrushes) brushStrip(Modifier.fillMaxWidth().height(40.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorShelfGrid(colors: List<Int>, selected: Int, onColor: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        colors.forEach { color ->
            Box(Modifier.size(32.dp).clip(RoundedCornerShape(3.dp)).background(Color(color))
                .border(if (color == selected) 2.dp else 1.dp, MaterialTheme.colorScheme.onSurfaceVariant, RoundedCornerShape(3.dp))
                .clickable { onColor(color) }.semantics { contentDescription = "Usar cor #%06X".format(color and 0xFFFFFF) })
        }
    }
}
