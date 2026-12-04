package app.esenho.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.esenho.nativeengine.*
import kotlin.math.roundToInt

/**
 * Full-featured Vector Guide compact bar shown above LayersCompactBar whenever a guide
 * is selected or a vector guide tool (Pen, Nodes, Transform, Draw, Shapes) is active.
 */
@Composable
fun VectorGuideCompactBar(
    engine: EsenhoEngine,
    guide: VectorGuideObject?,
    onChanged: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ctrl = engine.vectorGuideController
    var shapesMenu by remember { mutableStateOf(false) }
    var nodeTypeMenu by remember { mutableStateOf(false) }
    var modeMenu by remember { mutableStateOf(false) }
    var subMenu by remember { mutableStateOf(false) }
    var boolMenu by remember { mutableStateOf(false) }
    var showTextDialog by remember { mutableStateOf(false) }
    var textValue by remember { mutableStateOf("Texto") }
    var textSize by remember { mutableStateOf("64") }
    var keepGuide by remember { mutableStateOf(true) }

    if (showTextDialog) {
        AlertDialog(
            onDismissRequest = { showTextDialog = false },
            title = { Text("Texto → Guia Vetorial") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = textValue,
                        onValueChange = { textValue = it },
                        label = { Text("Texto") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = textSize,
                        onValueChange = { textSize = it },
                        label = { Text("Tamanho (px)") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showTextDialog = false
                    val sz = textSize.toFloatOrNull()?.coerceIn(8f, 400f) ?: 64f
                    if (textValue.isNotBlank()) {
                        engine.addTextVectorGuide(textValue, sz)
                        ctrl.tool = VectorGuideTool.TRANSFORM
                        onChanged()
                    }
                }) { Text("Criar Guia") }
            },
            dismissButton = {
                TextButton(onClick = { showTextDialog = false }) { Text("Cancelar") }
            },
        )
    }

    CompactBarSurface(modifier, scrollable = true) {
        // 1. Vector Guide Tools (Pen, Nodes, Transform, Draw, Shapes, Text, Trace)
        listOf(
            VectorGuideTool.PEN to "Caneta",
            VectorGuideTool.NODES to "Nós",
            VectorGuideTool.TRANSFORM to "Mover",
            VectorGuideTool.DRAW to "Desenhar",
        ).forEach { (t, lbl) ->
            FilterChip(
                selected = ctrl.tool == t,
                onClick = {
                    ctrl.tool = if (ctrl.tool == t) VectorGuideTool.NONE else t
                    if (ctrl.tool != VectorGuideTool.PEN) ctrl.penGuideId = null
                    onChanged()
                },
                label = { Text(lbl, style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier.height(WorkspaceStyle.ItemHeight),
            )
        }

        Box {
            val isShape = ctrl.tool in listOf(
                VectorGuideTool.LINE, VectorGuideTool.RECT, VectorGuideTool.ELLIPSE,
                VectorGuideTool.POLYGON, VectorGuideTool.STAR,
            )
            FilterChip(
                selected = isShape,
                onClick = { shapesMenu = true },
                label = { Text(if (isShape) ctrl.tool.label else "Formas ▾", style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier.height(WorkspaceStyle.ItemHeight),
            )
            DropdownMenu(expanded = shapesMenu, onDismissRequest = { shapesMenu = false }) {
                listOf(
                    VectorGuideTool.LINE, VectorGuideTool.RECT, VectorGuideTool.ELLIPSE,
                    VectorGuideTool.POLYGON, VectorGuideTool.STAR,
                ).forEach { st ->
                    DropdownMenuItem(
                        text = { Text(st.label) },
                        onClick = { shapesMenu = false; ctrl.tool = st; onChanged() },
                    )
                }
            }
        }

        OutlinedButton(
            onClick = { showTextDialog = true },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
            modifier = Modifier.height(WorkspaceStyle.ItemHeight),
        ) {
            Text("Texto", style = MaterialTheme.typography.labelSmall)
        }

        OutlinedButton(
            onClick = {
                engine.traceActiveLayerToVectorGuides()
                ctrl.tool = VectorGuideTool.NODES
                onChanged()
            },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
            modifier = Modifier.height(WorkspaceStyle.ItemHeight),
        ) {
            Text("Vetorizar", style = MaterialTheme.typography.labelSmall)
        }

        // 2. Pen / Node contextual actions
        if (ctrl.tool == VectorGuideTool.PEN && ctrl.penGuideId != null) {
            OutlinedButton(
                onClick = { ctrl.closePen(); onChanged() },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.height(WorkspaceStyle.ItemHeight),
            ) { Text("Fechar", style = MaterialTheme.typography.labelSmall) }
            OutlinedButton(
                onClick = { ctrl.finishPen(); onChanged() },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.height(WorkspaceStyle.ItemHeight),
            ) { Text("Concluir", style = MaterialTheme.typography.labelSmall) }
        }

        if (ctrl.tool == VectorGuideTool.NODES && guide != null) {
            Box {
                OutlinedButton(
                    onClick = { nodeTypeMenu = true },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(WorkspaceStyle.ItemHeight),
                ) { Text("Nó ▾", style = MaterialTheme.typography.labelSmall) }
                DropdownMenu(expanded = nodeTypeMenu, onDismissRequest = { nodeTypeMenu = false }) {
                    VectorGuideNodeType.entries.forEach { nt ->
                        DropdownMenuItem(
                            text = { Text(nt.label) },
                            onClick = { nodeTypeMenu = false; ctrl.setSelectedNodeType(nt); onChanged() },
                        )
                    }
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("+ Inserir nó no meio") },
                        onClick = { nodeTypeMenu = false; ctrl.insertMidpointNode(); onChanged() },
                    )
                    DropdownMenuItem(
                        text = { Text("- Remover nó") },
                        onClick = { nodeTypeMenu = false; ctrl.deleteSelectedNode(); onChanged() },
                    )
                }
            }
        }

        // 3. Apply controls when a guide is selected
        if (guide != null) {
            Box {
                OutlinedButton(
                    onClick = { modeMenu = true },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(WorkspaceStyle.ItemHeight),
                ) { Text(guide.applyMode.label, style = MaterialTheme.typography.labelSmall) }
                DropdownMenu(expanded = modeMenu, onDismissRequest = { modeMenu = false }) {
                    VectorGuideApplyMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = { Text(mode.label) },
                            onClick = {
                                modeMenu = false
                                engine.updateVectorGuide(guide.id) { it.applyMode = mode }
                                onChanged()
                            },
                        )
                    }
                }
            }

            if (guide.applyMode == VectorGuideApplyMode.BRUSH_FILL) {
                Box {
                    OutlinedButton(
                        onClick = { subMenu = true },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(WorkspaceStyle.ItemHeight),
                    ) { Text(guide.fillConfig.pattern.label, style = MaterialTheme.typography.labelSmall) }
                    DropdownMenu(expanded = subMenu, onDismissRequest = { subMenu = false }) {
                        BrushFillPattern.entries.forEach { pat ->
                            DropdownMenuItem(
                                text = { Text(pat.label) },
                                onClick = {
                                    subMenu = false
                                    engine.updateVectorGuide(guide.id) {
                                        it.fillConfig = it.fillConfig.copy(pattern = pat)
                                    }
                                    onChanged()
                                },
                            )
                        }
                    }
                }
                FilterChip(
                    selected = guide.previewEnabled,
                    onClick = {
                        engine.updateVectorGuide(guide.id) { it.previewEnabled = !it.previewEnabled }
                        onChanged()
                    },
                    label = { Text("Preview", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.height(WorkspaceStyle.ItemHeight),
                )
            } else if (guide.applyMode == VectorGuideApplyMode.LENS_FILTER) {
                val activeFilter = engine.filterCatalog.firstOrNull { it.id == guide.lensConfig.filterId }
                    ?: engine.filterCatalog.firstOrNull()
                Box {
                    OutlinedButton(
                        onClick = { subMenu = true },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(WorkspaceStyle.ItemHeight),
                    ) { Text(activeFilter?.title ?: guide.lensConfig.filterId, style = MaterialTheme.typography.labelSmall) }
                    DropdownMenu(expanded = subMenu, onDismissRequest = { subMenu = false }) {
                        engine.filterCatalog.take(30).forEach { f ->
                            DropdownMenuItem(
                                text = { Text(f.title) },
                                onClick = {
                                    subMenu = false
                                    engine.updateVectorGuide(guide.id) {
                                        it.lensConfig = it.lensConfig.copy(filterId = f.id)
                                    }
                                    onChanged()
                                },
                            )
                        }
                    }
                }
            }

            if (engine.vectorGuides.count { it.visible && it.closed } >= 2) {
                Box {
                    OutlinedButton(
                        onClick = { boolMenu = true },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(WorkspaceStyle.ItemHeight),
                    ) { Text("Booleana", style = MaterialTheme.typography.labelSmall) }
                    DropdownMenu(expanded = boolMenu, onDismissRequest = { boolMenu = false }) {
                        VectorGuideBooleanOp.entries.forEach { op ->
                            DropdownMenuItem(
                                text = { Text(op.label) },
                                onClick = {
                                    boolMenu = false
                                    val closedGuides = engine.vectorGuides.filter { it.visible && it.closed }
                                    val ordered = listOf(guide) + closedGuides.filter { it.id != guide.id }
                                    engine.combineVectorGuides(ordered.take(2).map { it.id }, op)
                                    onChanged()
                                },
                            )
                        }
                    }
                }
            }

            Button(
                onClick = {
                    engine.applyVectorGuide(guide.id, keepGuide = keepGuide)
                    if (!keepGuide) ctrl.tool = VectorGuideTool.NONE
                    onChanged()
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                modifier = Modifier.height(WorkspaceStyle.ItemHeight),
            ) { Text("Aplicar", style = MaterialTheme.typography.labelSmall) }

            IconButton(
                onClick = { engine.duplicateVectorGuide(guide.id); onChanged() },
                modifier = Modifier.size(32.dp),
            ) { Icon(Icons.Default.ContentCopy, "Duplicar guia", Modifier.size(16.dp)) }

            IconButton(
                onClick = { engine.removeVectorGuide(guide.id); onChanged() },
                modifier = Modifier.size(32.dp),
            ) { Icon(Icons.Default.Delete, "Excluir guia", Modifier.size(16.dp)) }
        }

        IconButton(
            onClick = {
                ctrl.tool = VectorGuideTool.NONE
                ctrl.penGuideId = null
                engine.selectVectorGuide(null)
                onChanged()
            },
            modifier = Modifier.size(32.dp),
        ) { Icon(Icons.Default.Close, "Sair do modo guia", Modifier.size(16.dp)) }
    }
}

/**
 * Full inspector inside LayerDrawer for fine-tuning fill spacing/angle/lens intensity.
 */
@Composable
fun VectorGuideInspector(
    engine: EsenhoEngine,
    guide: VectorGuideObject,
    onChanged: () -> Unit,
) {
    var keepGuide by remember { mutableStateOf(true) }
    var patternMenu by remember { mutableStateOf(false) }
    var filterMenu by remember { mutableStateOf(false) }
    var booleanMenu by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            "Guia: ${guide.name}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            VectorGuideApplyMode.entries.forEach { mode ->
                FilterChip(
                    selected = guide.applyMode == mode,
                    onClick = {
                        engine.updateVectorGuide(guide.id) { it.applyMode = mode }
                        onChanged()
                    },
                    label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                )
            }
        }

        when (guide.applyMode) {
            VectorGuideApplyMode.STROKE -> {
                Text(
                    "Traça o contorno da guia usando o pincel e cor atuais na camada ativa.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            VectorGuideApplyMode.BRUSH_FILL -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box {
                        OutlinedButton(onClick = { patternMenu = true }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                            Text(guide.fillConfig.pattern.label, style = MaterialTheme.typography.labelSmall)
                        }
                        DropdownMenu(expanded = patternMenu, onDismissRequest = { patternMenu = false }) {
                            BrushFillPattern.entries.forEach { pat ->
                                DropdownMenuItem(
                                    text = { Text(pat.label) },
                                    onClick = {
                                        patternMenu = false
                                        engine.updateVectorGuide(guide.id) {
                                            it.fillConfig = it.fillConfig.copy(pattern = pat)
                                        }
                                        onChanged()
                                    },
                                )
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = guide.previewEnabled,
                            onCheckedChange = { checked ->
                                engine.updateVectorGuide(guide.id) { it.previewEnabled = checked }
                                onChanged()
                            },
                        )
                        Text("Preview", style = MaterialTheme.typography.labelSmall)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Espaço ${guide.fillConfig.spacing.roundToInt()}px", Modifier.width(86.dp), style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = guide.fillConfig.spacing,
                        onValueChange = { v ->
                            engine.updateVectorGuide(guide.id) {
                                it.fillConfig = it.fillConfig.copy(spacing = v)
                            }
                            onChanged()
                        },
                        valueRange = 4f..60f,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Ângulo ${guide.fillConfig.angleDeg.roundToInt()}°", Modifier.width(86.dp), style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = guide.fillConfig.angleDeg,
                        onValueChange = { v ->
                            engine.updateVectorGuide(guide.id) {
                                it.fillConfig = it.fillConfig.copy(angleDeg = v)
                            }
                            onChanged()
                        },
                        valueRange = 0f..180f,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            VectorGuideApplyMode.LENS_FILTER -> {
                val activeFilter = engine.filterCatalog.firstOrNull { it.id == guide.lensConfig.filterId }
                    ?: engine.filterCatalog.firstOrNull()
                Box {
                    OutlinedButton(onClick = { filterMenu = true }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                        Text(activeFilter?.title ?: guide.lensConfig.filterId, style = MaterialTheme.typography.labelSmall)
                    }
                    DropdownMenu(expanded = filterMenu, onDismissRequest = { filterMenu = false }) {
                        engine.filterCatalog.take(30).forEach { f ->
                            DropdownMenuItem(
                                text = { Text(f.title) },
                                onClick = {
                                    filterMenu = false
                                    engine.updateVectorGuide(guide.id) {
                                        it.lensConfig = it.lensConfig.copy(filterId = f.id)
                                    }
                                    onChanged()
                                },
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Intens. ${guide.lensConfig.param1}", Modifier.width(78.dp), style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = guide.lensConfig.param1.toFloat(),
                        onValueChange = { v ->
                            engine.updateVectorGuide(guide.id) {
                                it.lensConfig = it.lensConfig.copy(param1 = v.roundToInt())
                            }
                            onChanged()
                        },
                        valueRange = 0f..100f,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Button(
                onClick = {
                    engine.applyVectorGuide(guide.id, keepGuide = keepGuide)
                    onChanged()
                },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text("Aplicar na Camada", style = MaterialTheme.typography.labelSmall)
            }
            if (engine.vectorGuides.count { it.visible && it.closed } >= 2) {
                Box {
                    OutlinedButton(onClick = { booleanMenu = true }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                        Text("Booleana", style = MaterialTheme.typography.labelSmall)
                    }
                    DropdownMenu(expanded = booleanMenu, onDismissRequest = { booleanMenu = false }) {
                        VectorGuideBooleanOp.entries.forEach { op ->
                            DropdownMenuItem(
                                text = { Text(op.label) },
                                onClick = {
                                    booleanMenu = false
                                    val closedGuides = engine.vectorGuides.filter { it.visible && it.closed }
                                    val ordered = listOf(guide) + closedGuides.filter { it.id != guide.id }
                                    engine.combineVectorGuides(ordered.take(2).map { it.id }, op)
                                    onChanged()
                                },
                            )
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = keepGuide, onCheckedChange = { keepGuide = it })
                Text("Manter", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
