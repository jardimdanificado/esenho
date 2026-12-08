package app.esenho.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.esenho.nativeengine.EsenhoEngine
import app.esenho.nativeengine.VectorGuideObject
import app.esenho.nativeengine.VectorGuideTool

/** Ultra-compact single-row vector guide manager bar. */
@Composable
fun GuidesCompactBar(
    engine: EsenhoEngine,
    revision: Int,
    onChanged: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var addMenu by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var renamingGuideId by remember { mutableStateOf<String?>(null) }

    val guides = remember(revision, engine.vectorGuidesRevision, engine.vectorGuides.size) {
        engine.vectorGuides.toList()
    }
    val selectedGuide = engine.selectedVectorGuide()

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
        Row(
            Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(WorkspaceStyle.ItemGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (guides.isEmpty()) {
                Text(
                    "Sem guias",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            guides.forEach { guide ->
                key("vg:${guide.id}") {
                    val isSel = guide.id == engine.selectedVectorGuideId
                    Surface(
                        shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
                        color =
                            if (isSel) MaterialTheme.colorScheme.tertiaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        border = BorderStroke(
                            1.dp,
                            if (isSel) MaterialTheme.colorScheme.tertiary
                            else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier
                            .height(WorkspaceStyle.DenseItemHeight)
                            .clip(RoundedCornerShape(WorkspaceStyle.ItemRadius))
                            .clickable {
                                engine.selectVectorGuide(if (isSel) null else guide.id)
                                onChanged()
                            },
                    ) {
                        Row(
                            Modifier.padding(horizontal = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Icon(
                                if (guide.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                if (guide.visible) "Ocultar guia" else "Mostrar guia",
                                Modifier.size(11.dp).clickable {
                                    engine.toggleVectorGuideVisible(guide.id)
                                    onChanged()
                                },
                            )
                            if (guide.locked) {
                                Icon(Icons.Default.Lock, "Bloqueada", Modifier.size(10.dp))
                            }
                            Text(
                                guide.name,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 64.dp),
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
            IconButton(onClick = { menu = true }, modifier = Modifier.size(WorkspaceStyle.DenseButtonSize)) {
                Icon(Icons.Default.MoreVert, "Opções de guias", Modifier.size(WorkspaceStyle.DenseIconSize))
            }
            DropdownMenu(menu, { menu = false }) {
                if (selectedGuide != null) {
                    DropdownMenuItem(
                        text = { Text("Renomear guia") },
                        leadingIcon = { Icon(Icons.Default.Edit, null) },
                        onClick = { renamingGuideId = selectedGuide.id; menu = false },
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
