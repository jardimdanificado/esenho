package app.esenho.ui.components

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.esenho.nativeengine.EsenhoEngine
import app.esenho.nativeengine.EsenhoEngine.StrokeEdit
import app.esenho.nativeengine.EsenhoNativeBridge
import app.esenho.nativeengine.VectorTrajectoryTool
import kotlin.math.roundToInt

/** Non-modal panel: sliders preview bounds only; one replay/history entry on release. */
@Composable
fun StrokeObjectPanel(engine: EsenhoEngine, revision: Int, onUpdated: () -> Unit,
                      onDismiss: () -> Unit, onPreview: () -> Unit = {}) {
    val layer = engine.activeLayerIndex
    val rows = remember(revision, layer) { engine.recordedStrokes() }
    val selected = rows.find { it.index == engine.selectedStrokeIndex }
    val trajectory = engine.vectorTrajectories.find { it.id == selected?.objectId }
    val groups = engine.rasterLayerGroups.values.toList()
    var folderMenu by remember { mutableStateOf(false) }
    var folderFilter by remember(layer) { mutableStateOf<String?>(null) }
    val visibleRows = rows.filter { stroke -> folderFilter == null ||
        engine.rasterLayerGroups[folderFilter]?.vectorTrajectoryIds?.contains(stroke.objectId) == true }
    val context = LocalContext.current
    var showColors by remember { mutableStateOf(false) }
    var scale by remember(selected?.index, revision) { mutableFloatStateOf(1f) }
    var size by remember(selected?.index, revision) { mutableFloatStateOf(1f) }
    var opacity by remember(selected?.index, revision) { mutableFloatStateOf(1f) }
    fun edit(action: StrokeEdit, a: Float = 0f, b: Float = 0f) {
        engine.strokePreviewScale = 1f
        if (!engine.modifySelectedStroke(action, a, b))
            Toast.makeText(context, "Não foi possível editar. Verifique a seleção, transformação ou limite de gravação.", Toast.LENGTH_SHORT).show()
        onUpdated()
    }
    DisposableEffect(layer) {
        engine.selectedStrokeIndex = null; engine.strokeMoveMode = false
        onDispose { engine.selectedStrokeIndex = null; engine.strokeMoveMode = false; onUpdated() }
    }
    // Navigation/undo during a preview must not leave a stale canvas rectangle.
    DisposableEffect(selected?.index, revision) {
        onDispose { engine.strokePreviewScale = 1f; onPreview() }
    }
    if (showColors) ColorStudioModal(
        engine = engine, initialColor = engine.currentColor, recentColors = engine.recentColors,
        onColorChanged = { engine.currentColor = it },
        onDismiss = { showColors = false; onUpdated() },
    )
    Column(Modifier.fillMaxWidth().heightIn(max = 560.dp)) {
        EditorPanelHeader("Pinceladas da camada · ${rows.size}", onDismiss)
        Text(engine.layers.find { it.id == layer }?.name ?: "Camada ativa", style = MaterialTheme.typography.labelMedium)
        engine.strokeObjectsLoadWarning?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        Text("Selecione e arraste na tela para mover. Ordem: primeira → última no replay.",
            style = MaterialTheme.typography.bodySmall)
        if (rows.isEmpty()) Text("Nenhuma pincelada gravada nesta camada.")
        if (groups.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                FilterChip(folderFilter == null, { folderFilter = null }, { Text("Todas") })
                groups.forEach { group ->
                    FilterChip(folderFilter == group.id, { folderFilter = group.id }, { Text(group.name) },
                        leadingIcon = { Icon(Icons.Default.Folder, null, Modifier.size(16.dp)) })
                }
            }
        }
        LazyColumn(Modifier.heightIn(max = 144.dp).weight(1f, fill = false)) {
            itemsIndexed(visibleRows, key = { _, stroke -> stroke.index }) { _, stroke ->
                val rowIndex = rows.indexOfFirst { it.index == stroke.index }
                val objectPath = engine.vectorTrajectories.find { it.id == stroke.objectId }
                val folder = groups.firstOrNull { stroke.objectId in it.vectorTrajectoryIds }
                val rowSelected = selected?.index == stroke.index
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .background(if (rowSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                    .clickable(enabled = stroke.flags == 0 && engine.editableStrokes) {
                        engine.selectedStrokeIndex = stroke.index
                        engine.selectVectorTrajectory(objectPath?.id)
                        engine.strokeMoveMode = objectPath == null
                        if (objectPath != null) engine.vectorTrajectoryController.tool = VectorTrajectoryTool.TRANSFORM
                        onUpdated()
                    }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (stroke.inkless) Icon(Icons.Default.Timeline, "Trajetória sem tinta", Modifier.size(24.dp))
                    else if (stroke.eraser) Icon(Icons.Default.CleaningServices, "Borracha", Modifier.size(24.dp))
                    else Box(Modifier.size(24.dp).background(Color(stroke.color)))
                    Column(Modifier.weight(1f).padding(start = 8.dp)) {
                        Text("${rowIndex + 1}. ${objectPath?.name ?: stroke.name}", maxLines = 1, style = MaterialTheme.typography.bodyMedium)
                        folder?.let { Text("Pasta: ${it.name}", style = MaterialTheme.typography.labelSmall) }
                        if (stroke.operation == 2) Text("Preenchimento", style = MaterialTheme.typography.labelSmall)
                        if (stroke.operation == 3) Text("Lente", style = MaterialTheme.typography.labelSmall)
                        if (stroke.inkless) Text("Trajetória · sem tinta", style = MaterialTheme.typography.labelSmall)
                        if (stroke.flags != 0) Text("Consolidada na base · não editável", style = MaterialTheme.typography.labelSmall)
                    }
                    if (rowSelected) Icon(Icons.Default.Check, "Selecionada")
                }
            }
        }
        val editable = engine.editableStrokes && selected?.flags == 0
        val editableRows = rows.filter { it.flags == 0 }
        val position = editableRows.indexOfFirst { it.index == selected?.index }
        Column(Modifier.weight(2f, fill = false).verticalScroll(rememberScrollState())) {
            if (selected != null) Text(selected.name, style = MaterialTheme.typography.titleSmall)
            if (selected != null) {
                Row {
                    OutlinedButton(onClick = {
                        val path = engine.ensureStrokeTrajectory(selected.index)
                        if (path != null) {
                            engine.selectVectorTrajectory(path.id)
                            engine.strokeMoveMode = false
                            engine.vectorTrajectoryController.tool = VectorTrajectoryTool.NODES
                        }
                        onUpdated()
                    }, enabled = editable, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Icon(Icons.Default.Edit, null); Text("Trajetória e aparência")
                    }
                    Box {
                        IconButton(onClick = { folderMenu = true }, enabled = editable, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.CreateNewFolder, "Organizar em pasta")
                        }
                        DropdownMenu(folderMenu, { folderMenu = false }) {
                            fun move(groupId: String?) {
                                val path = engine.ensureStrokeTrajectory(selected.index)
                                if (path != null) engine.editRasterGroups { engine.moveVectorTrajectoryToRasterGroup(path.id, groupId) }
                                folderMenu = false; onUpdated()
                            }
                            DropdownMenuItem({ Text("Sem pasta") }, { move(null) })
                            groups.forEach { group -> DropdownMenuItem({ Text(group.name) }, { move(group.id) }) }
                            DropdownMenuItem({ Text("Nova pasta") }, {
                                val path = engine.ensureStrokeTrajectory(selected.index)
                                if (path != null) engine.editRasterGroups {
                                    val group = engine.createRasterLayerGroup()
                                    engine.moveVectorTrajectoryToRasterGroup(path.id, group.id)
                                }
                                folderMenu = false; onUpdated()
                            })
                        }
                    }
                }
            }
            if (trajectory != null) VectorTrajectoryInspector(engine, trajectory, onUpdated)
            OutlinedButton(onClick = {
                if (!engine.setSelectedStrokeInk(selected?.inkless == true))
                    Toast.makeText(context, "Não foi possível aplicar tinta. Use um pincel compatível e mantenha a camada de origem ativa.", Toast.LENGTH_LONG).show()
                onUpdated()
            }, enabled = editable, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Icon(Icons.Default.Brush, null); Spacer(Modifier.width(8.dp))
                Text(if (selected?.inkless == true) "Aplicar tinta com pincel atual" else "Sem tinta · usar como trajetória")
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(engine.vectorTrajectorySnapEnabled, { engine.vectorTrajectorySnapEnabled = it; onUpdated() })
                Text("Encaixar nas trajetórias visíveis")
            }
            if (selected?.inkless == true && trajectory == null) {
                Text("Dinâmica ao aplicar tinta", style = MaterialTheme.typography.titleSmall)
                OutlinedButton(onClick = {
                    val modes = app.esenho.nativeengine.StrokePressure.entries
                    engine.trajectoryDynamics = engine.trajectoryDynamics.copy(pressure = modes[(engine.trajectoryDynamics.pressure.ordinal + 1) % modes.size])
                    onUpdated()
                }) { Text("Pressão: ${engine.trajectoryDynamics.pressure.label}") }
                if (engine.trajectoryDynamics.pressure == app.esenho.nativeengine.StrokePressure.FIXED) {
                    Text("Pressão fixa: ${(engine.trajectoryDynamics.fixed * 100).roundToInt()}%")
                    Slider(engine.trajectoryDynamics.fixed, {
                        engine.trajectoryDynamics = engine.trajectoryDynamics.copy(fixed = it); onUpdated()
                    })
                }
                OutlinedButton(onClick = {
                    val profiles = app.esenho.nativeengine.StrokeProfile.entries
                    engine.trajectoryDynamics = engine.trajectoryDynamics.copy(profile = profiles[(engine.trajectoryDynamics.profile.ordinal + 1) % profiles.size])
                    onUpdated()
                }) { Text("Largura: ${engine.trajectoryDynamics.profile.label}") }
            }
            OutlinedButton(onClick = {
                if (trajectory != null) {
                    engine.selectVectorTrajectory(trajectory.id)
                    engine.strokeMoveMode = false
                    engine.vectorTrajectoryController.tool = VectorTrajectoryTool.NODES
                } else {
                    engine.strokeNodeMode = !engine.strokeNodeMode
                    engine.strokeMoveMode = true
                }
                onUpdated()
            }, enabled = editable, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Icon(Icons.Default.Edit, null); Spacer(Modifier.width(8.dp))
                Text(if (engine.strokeNodeMode) "Mover pincelada na tela" else "Editar nós da pincelada")
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { edit(StrokeEdit.DELETE) }, enabled = editable, modifier = Modifier.size(48.dp)) { Icon(Icons.Default.Delete, "Excluir pincelada") }
                IconButton(onClick = { edit(StrokeEdit.MOVE, -1f) }, enabled = editable, modifier = Modifier.size(48.dp)) { Icon(Icons.Default.ArrowBack, "Mover 1 px à esquerda") }
                IconButton(onClick = { edit(StrokeEdit.MOVE, 0f, -1f) }, enabled = editable, modifier = Modifier.size(48.dp)) { Icon(Icons.Default.ArrowUpward, "Mover 1 px para cima") }
                IconButton(onClick = { edit(StrokeEdit.MOVE, 0f, 1f) }, enabled = editable, modifier = Modifier.size(48.dp)) { Icon(Icons.Default.ArrowDownward, "Mover 1 px para baixo") }
                IconButton(onClick = { edit(StrokeEdit.MOVE, 1f) }, enabled = editable, modifier = Modifier.size(48.dp)) { Icon(Icons.Default.ArrowForward, "Mover 1 px à direita") }
                IconButton(onClick = {
                    engine.selectedStrokeIndex = null; engine.strokeMoveMode = false; onUpdated()
                }, modifier = Modifier.size(48.dp)) { Icon(Icons.Default.Brush, "Voltar a pintar") }
            }
            Row {
                OutlinedButton(onClick = { edit(StrokeEdit.ORDER, -1f) }, enabled = editable && position > 0,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp), contentPadding = PaddingValues(4.dp)) {
                    Icon(Icons.Default.KeyboardArrowUp, null); Text("Antes")
                }
                OutlinedButton(onClick = { edit(StrokeEdit.ORDER, 1f) }, enabled = editable && position < editableRows.lastIndex,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp), contentPadding = PaddingValues(4.dp)) {
                    Icon(Icons.Default.KeyboardArrowDown, null); Text("Depois")
                }
            }
            OutlinedButton(onClick = { edit(StrokeEdit.DUPLICATE) }, enabled = editable,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Icon(Icons.Default.ContentCopy, null); Spacer(Modifier.width(8.dp)); Text("Duplicar após original")
            }
            Row {
                Button(onClick = { edit(StrokeEdit.RECOLOR) }, enabled = editable && selected?.eraser == false,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Icon(Icons.Default.FormatColorFill, null); Spacer(Modifier.width(8.dp)); Text("Aplicar cor")
                }
                IconButton(onClick = { showColors = true }, enabled = editable && selected?.eraser == false,
                    modifier = Modifier.size(48.dp)) { Icon(Icons.Default.Palette, "Escolher cor atual") }
            }
            if (selected?.eraser == true) Text("Borracha: não recebe cor.", style = MaterialTheme.typography.bodySmall)
            StrokeMultiplier("Escala da trajetória", scale, .25f..4f, editable,
                onChange = { scale = it; engine.strokePreviewScale = it; onPreview() },
                onFinish = { edit(StrokeEdit.SCALE, scale) })
            Text("Centro da moldura; espessura mantida. A tinta atualiza ao soltar.", style = MaterialTheme.typography.bodySmall)
            StrokeMultiplier("Multiplicar tamanho", size, .25f..4f, editable,
                onChange = { size = it }, onFinish = { edit(StrokeEdit.PARAMS, size, 1f) })
            StrokeMultiplier("Multiplicar opacidade", opacity, 0f..4f, editable,
                onChange = { opacity = it }, onFinish = { edit(StrokeEdit.PARAMS, 1f, opacity) })
            Text("Multiplicadores sobre os valores atuais; voltam a 100% após aplicar. Tamanho: 1–100; opacidade: 0–100% por amostra.",
                style = MaterialTheme.typography.bodySmall)
            if (EsenhoNativeBridge.nativeStrokeObjectsOverflowed()) Text("Limite de gravação atingido; novas marcas são raster.", style = MaterialTheme.typography.labelSmall)
            val millis = EsenhoNativeBridge.nativeStrokeReplayMillis()
            if (millis > 0) Text("Última atualização: ${"%.1f".format(millis)} ms", style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun StrokeMultiplier(label: String, value: Float, range: ClosedFloatingPointRange<Float>,
                             enabled: Boolean, onChange: (Float) -> Unit, onFinish: () -> Unit) {
    Text("$label · ${(value * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge)
    Slider(value = value, onValueChange = onChange, onValueChangeFinished = onFinish,
        valueRange = range, enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { contentDescription = label })
}
