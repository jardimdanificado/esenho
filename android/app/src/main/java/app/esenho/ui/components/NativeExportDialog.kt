package app.esenho.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.esenho.nativeengine.EsenhoEngine
import app.esenho.nativeengine.ReplayExporter
import app.esenho.nativeengine.StrokeSvgExporter
import app.esenho.ui.NativeExportRequest
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NativeExportDialog(engine: EsenhoEngine, onExport: (NativeExportRequest) -> Unit, onDismiss: () -> Unit) {
    var selectedFormat by remember { mutableStateOf(NativeExportRequest.Format.PNG) }
    var svgSelectedOnly by remember { mutableStateOf(false) }
    var scale by remember { mutableStateOf(100) }
    var fps by remember { mutableStateOf(24) }
    var frames by remember { mutableStateOf(60) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val isSvg = selectedFormat == NativeExportRequest.Format.SVG
    val isReplay = selectedFormat == NativeExportRequest.Format.TIMELAPSE
    val dimensions = runCatching { ReplayExporter.dimensions(engine, scale) }
    val count = remember { runCatching { ReplayExporter.count(engine) } }
    val prefixes = ReplayExporter.prefixes(count.getOrDefault(0), frames)
    val pixels = dimensions.getOrNull()?.let { it.first.toLong() * it.second } ?: 0L
    val limitError = if (isSvg) null else dimensions.exceptionOrNull()?.message
        ?: count.exceptionOrNull()?.message
        ?: if (isReplay && pixels * prefixes.size > ReplayExporter.MAX_TOTAL_PIXELS)
            "Sequência muito grande. Reduza a escala ou o número de quadros." else null
    val svgPreview = remember(isSvg, svgSelectedOnly, engine.editableStrokeObjectsRevision, engine.selectedStrokeId) {
        if (isSvg) StrokeSvgExporter.export(engine, StrokeSvgExporter.ExportOptions(selectedOnly = svgSelectedOnly)) else null
    }
    fun label(format: NativeExportRequest.Format) = if (format == NativeExportRequest.Format.TIMELAPSE) "Timelapse" else format.name
    WorkspaceAlertDialog(
        onDismissRequest = { if (!busy) onDismiss() }, confirmButton = {},
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
                EditorPanelHeader("Exportar criação", onClose = { if (!busy) onDismiss() })
                Text(if (isSvg) "${svgPreview?.strokeCount ?: 0} pinceladas · ${svgPreview?.skippedCount ?: 0} ignoradas"
                    else "${dimensions.getOrNull()?.first ?: engine.width} × ${dimensions.getOrNull()?.second ?: engine.height} px · ${engine.layers.size} camadas",
                    style = MaterialTheme.typography.bodySmall)
                Text("Formato de saída", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NativeExportRequest.Format.entries.forEach { format ->
                        WorkspaceChoiceChip(selected = selectedFormat == format,
                            onClick = { if (!busy) { selectedFormat = format; error = null } }, label = { Text(label(format)) })
                    }
                }
                if (isSvg) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(false to "Todas visíveis", true to "Só selecionadas").forEach { (selected, text) ->
                            WorkspaceChoiceChip(selected = svgSelectedOnly == selected,
                                onClick = { if (!busy) svgSelectedOnly = selected }, label = { Text(text) })
                        }
                    }
                } else {
                    Text("Escala de saída", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReplayExporter.scales.forEach { value ->
                            WorkspaceChoiceChip(selected = scale == value,
                                onClick = { if (!busy) { scale = value; error = null } }, label = { Text("$value%") })
                        }
                    }
                }
                if (isReplay) {
                    Text("Quadros por segundo", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(12, 24, 30).forEach { value ->
                            WorkspaceChoiceChip(selected = fps == value,
                                onClick = { if (!busy) fps = value }, label = { Text("$value fps") })
                        }
                    }
                    Text("Limite de quadros", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(30, 60, 120).forEach { value ->
                            WorkspaceChoiceChip(selected = frames == value,
                                onClick = { if (!busy) frames = value }, label = { Text("$value quadros") })
                        }
                    }
                    Text("${count.getOrDefault(0)} operações · ${prefixes.size} quadros · %.2f s".format(java.util.Locale.ROOT, prefixes.size.toDouble() / fps),
                        style = MaterialTheme.typography.bodySmall)
                }
                Text(when (selectedFormat) {
                    NativeExportRequest.Format.PNG -> "Imagem sem perda de qualidade, com transparência."
                    NativeExportRequest.Format.JPEG -> "Imagem compacta com fundo branco."
                    NativeExportRequest.Format.WEBP -> "Imagem compacta com suporte a transparência."
                    NativeExportRequest.Format.SVG -> "Contornos, preenchimentos sólidos e hachuras editáveis."
                    NativeExportRequest.Format.TIMELAPSE -> "Sequência PNG em ZIP com manifesto e fps. Reproduz as operações retidas na ordem do log. Conteúdo consolidado aparece desde o primeiro quadro; não inclui ações desfeitas ou descartadas."
                }, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 8.dp))
                if (!isSvg) Text("Geometria e pincel são renderizados na escala escolhida. Conteúdo consolidado usa ampliação raster.", style = MaterialTheme.typography.bodySmall)
                (error ?: limitError)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Button(shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
                    enabled = !busy && limitError == null && (!isSvg || (svgPreview?.strokeCount ?: 0) > 0),
                    onClick = {
                        busy = true; error = null
                        scope.launch {
                            delay(32) // Present the busy state before work on the drawing thread.
                            var archive: File? = null
                            var bitmap: android.graphics.Bitmap? = null
                            try {
                                val request = when {
                                    isSvg -> NativeExportRequest(selectedFormat, svgContent = checkNotNull(svgPreview).svg)
                                    isReplay -> {
                                        archive = File.createTempFile("esenho-timelapse-", ".zip", context.cacheDir)
                                        archive!!.outputStream().use { ReplayExporter.sequence(engine, scale, fps, frames, it) }
                                        NativeExportRequest(selectedFormat, archive = archive)
                                    }
                                    else -> {
                                        bitmap = ReplayExporter.frame(engine, scale)
                                        NativeExportRequest(selectedFormat, bitmap = bitmap)
                                    }
                                }
                                onExport(request)
                                archive = null; bitmap = null
                                onDismiss()
                            } catch (failure: Exception) { error = failure.message ?: "Falha ao exportar" }
                            finally { archive?.delete(); bitmap?.recycle(); busy = false }
                        }
                    }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (busy) "Preparando…" else if (isReplay) "Exportar ZIP" else "Exportar ${label(selectedFormat)}")
                }
            }
        })
}
