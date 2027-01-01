package app.esenho.ui.components

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.esenho.nativeengine.EsenhoEngine
import app.esenho.nativeengine.EsenhoNativeBridge

/** Non-modal panel: selecting a row arms canvas dragging without painting. */
@Composable
fun StrokeObjectPanel(engine: EsenhoEngine, revision: Int, onUpdated: () -> Unit, onDismiss: () -> Unit) {
    val layer = engine.activeLayerIndex
    val rows = remember(revision, layer) { engine.recordedStrokes() }
    val selected = rows.find { it.index == engine.selectedStrokeIndex }
    val context = LocalContext.current
    fun edit(remove: Boolean = false, dx: Float = 0f, dy: Float = 0f) {
        if (!engine.editSelectedStroke(remove, dx, dy))
            Toast.makeText(context, "Não foi possível editar. Remova a seleção ou transformação ativa.", Toast.LENGTH_SHORT).show()
        onUpdated()
    }
    DisposableEffect(layer) {
        engine.selectedStrokeIndex = null; engine.strokeMoveMode = false
        onDispose { engine.selectedStrokeIndex = null; engine.strokeMoveMode = false; onUpdated() }
    }
    Column(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
        EditorPanelHeader("Pinceladas · ${rows.size}", onDismiss)
        Text(engine.layers.find { it.id == layer }?.name ?: "Camada ativa", style = MaterialTheme.typography.labelMedium)
        engine.strokeObjectsLoadWarning?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        Text("Toque para selecionar; arraste na tela para mover. A moldura mostra a posição antes de soltar.",
            style = MaterialTheme.typography.bodySmall)
        if (rows.isEmpty()) Text("Nenhuma pincelada gravada nesta camada.")
        LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 240.dp)) {
            items(rows, key = { it.index }) { stroke ->
                Row(Modifier.fillMaxWidth()
                    .background(if (selected?.index == stroke.index) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                    .clickable {
                        engine.selectedStrokeIndex = stroke.index
                        engine.strokeMoveMode = stroke.flags == 0
                        onUpdated()
                    }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(22.dp).background(Color(stroke.color)))
                    Column(Modifier.weight(1f).padding(start = 8.dp)) {
                        Text(stroke.name, maxLines = 1, style = MaterialTheme.typography.bodyMedium)
                        if (stroke.flags != 0) Text("Consolidada na base · não editável", style = MaterialTheme.typography.labelSmall)
                    }
                    if (selected?.index == stroke.index) Icon(Icons.Default.Check, "Selecionada")
                }
            }
        }
        val editable = engine.editableStrokes && selected?.flags == 0
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { edit(remove = true) }, enabled = editable) { Icon(Icons.Default.Delete, "Excluir pincelada") }
            IconButton(onClick = { edit(dx = -1f) }, enabled = editable) { Icon(Icons.Default.ArrowBack, "Mover 1 px à esquerda") }
            IconButton(onClick = { edit(dy = -1f) }, enabled = editable) { Icon(Icons.Default.ArrowUpward, "Mover 1 px para cima") }
            IconButton(onClick = { edit(dy = 1f) }, enabled = editable) { Icon(Icons.Default.ArrowDownward, "Mover 1 px para baixo") }
            IconButton(onClick = { edit(dx = 1f) }, enabled = editable) { Icon(Icons.Default.ArrowForward, "Mover 1 px à direita") }
            IconButton(onClick = {
                engine.selectedStrokeIndex = null; engine.strokeMoveMode = false; onUpdated()
            }) { Icon(Icons.Default.Brush, "Voltar a pintar") }
        }
        if (EsenhoNativeBridge.nativeStrokeObjectsOverflowed()) Text("Limite de gravação atingido; novas marcas são raster.", style = MaterialTheme.typography.labelSmall)
        val millis = EsenhoNativeBridge.nativeStrokeReplayMillis()
        if (millis > 0) Text("Última atualização: ${"%.1f".format(millis)} ms", style = MaterialTheme.typography.labelSmall)
    }
}
