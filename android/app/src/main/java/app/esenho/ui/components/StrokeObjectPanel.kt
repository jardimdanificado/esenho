package app.esenho.ui.components

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import kotlin.math.roundToInt

/** Non-modal panel: sliders preview bounds only; one replay/history entry on release. */
@Composable
fun StrokeObjectPanel(engine: EsenhoEngine, revision: Int, onUpdated: () -> Unit,
                      onDismiss: () -> Unit, onPreview: () -> Unit = {}) {
    val layer = engine.activeLayerIndex
    val rows = remember(revision, layer) { engine.recordedStrokes() }
    val selected = rows.find { it.index == engine.selectedStrokeIndex }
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
        EditorPanelHeader("Pinceladas · ${rows.size}", onDismiss)
        Text(engine.layers.find { it.id == layer }?.name ?: "Camada ativa", style = MaterialTheme.typography.labelMedium)
        engine.strokeObjectsLoadWarning?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        Text("Selecione e arraste na tela para mover. Ordem: primeira → última no replay.",
            style = MaterialTheme.typography.bodySmall)
        if (rows.isEmpty()) Text("Nenhuma pincelada gravada nesta camada.")
        LazyColumn(Modifier.heightIn(max = 144.dp).weight(1f, fill = false)) {
            itemsIndexed(rows, key = { _, stroke -> stroke.index }) { rowIndex, stroke ->
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .background(if (selected?.index == stroke.index) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                    .clickable(enabled = stroke.flags == 0 && engine.editableStrokes) {
                        engine.selectedStrokeIndex = stroke.index
                        engine.strokeMoveMode = true
                        onUpdated()
                    }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (stroke.eraser) Icon(Icons.Default.CleaningServices, "Borracha", Modifier.size(24.dp))
                    else Box(Modifier.size(24.dp).background(Color(stroke.color)))
                    Column(Modifier.weight(1f).padding(start = 8.dp)) {
                        Text("${rowIndex + 1}. ${stroke.name}", maxLines = 1, style = MaterialTheme.typography.bodyMedium)
                        if (stroke.flags != 0) Text("Consolidada na base · não editável", style = MaterialTheme.typography.labelSmall)
                    }
                    if (selected?.index == stroke.index) Icon(Icons.Default.Check, "Selecionada")
                }
            }
        }
        val editable = engine.editableStrokes && selected?.flags == 0
        val editableRows = rows.filter { it.flags == 0 }
        val position = editableRows.indexOfFirst { it.index == selected?.index }
        Column(Modifier.weight(2f, fill = false).verticalScroll(rememberScrollState())) {
            if (selected != null) Text(selected.name, style = MaterialTheme.typography.titleSmall)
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
