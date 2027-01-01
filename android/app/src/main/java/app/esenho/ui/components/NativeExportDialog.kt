package app.esenho.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.esenho.nativeengine.EsenhoEngine
import app.esenho.nativeengine.VectorTrajectorySvgExporter
import app.esenho.ui.NativeExportRequest

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NativeExportDialog(
    engine: EsenhoEngine,
    onExport: (NativeExportRequest) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedFormat by remember { mutableStateOf(NativeExportRequest.Format.PNG) }
    var svgSelectedOnly by remember { mutableStateOf(false) }
    val formats =
        listOf(
            NativeExportRequest.Format.PNG,
            NativeExportRequest.Format.JPEG,
            NativeExportRequest.Format.WEBP,
            NativeExportRequest.Format.SVG,
        )
    val isSvg = selectedFormat == NativeExportRequest.Format.SVG
    val svgOptions = VectorTrajectorySvgExporter.ExportOptions(selectedOnly = svgSelectedOnly)
    val svgPreview = remember(isSvg, svgSelectedOnly, engine.vectorTrajectoriesRevision, engine.selectedVectorTrajectoryId) {
        if (isSvg) VectorTrajectorySvgExporter.export(engine, svgOptions) else null
    }

    WorkspaceAlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        text = {
            Column(
                Modifier.fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp)
            ) {
                EditorPanelHeader("Exportar criação", onDismiss)
                Text(
                    if (isSvg) {
                        val exported = svgPreview?.trajectoryCount ?: 0
                        val skipped = svgPreview?.skippedCount ?: 0
                        val skippedLabel = if (skipped > 0) " · $skipped ignoradas" else ""
                        "${engine.width} × ${engine.height} px · $exported trajetórias$skippedLabel"
                    } else {
                        "${engine.width} × ${engine.height} px · ${engine.layers.size} camadas"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text("Formato de saída", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    formats.forEach { format ->
                        WorkspaceChoiceChip(
                            selected = selectedFormat == format,
                            onClick = { selectedFormat = format },
                            label = { Text(format.name) },
                        )
                    }
                }
                if (isSvg) {
                    Spacer(Modifier.height(8.dp))
                    Text("Trajetórias incluídas", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WorkspaceChoiceChip(
                            selected = !svgSelectedOnly,
                            onClick = { svgSelectedOnly = false },
                            label = { Text("Todas visíveis") },
                        )
                        WorkspaceChoiceChip(
                            selected = svgSelectedOnly,
                            onClick = { svgSelectedOnly = true },
                            label = { Text("Só selecionadas") },
                        )
                    }
                }
                Text(
                    when (selectedFormat) {
                        NativeExportRequest.Format.PNG ->
                            "Imagem sem perda de qualidade, com transparência."
                        NativeExportRequest.Format.JPEG ->
                            "Arquivo menor para compartilhar imagens com fundo."
                        NativeExportRequest.Format.WEBP ->
                            "Imagem compacta com suporte a transparência."
                        NativeExportRequest.Format.SVG ->
                            "Exporta apenas as linhas das trajetórias vetoriais (curvas, preenchimentos sólidos e hachuras)."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
                Button(
                    shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
                    enabled = !isSvg || (svgPreview?.trajectoryCount ?: 0) > 0,
                    onClick = {
                        if (isSvg) {
                            val result = svgPreview ?: return@Button
                            if (result.trajectoryCount <= 0) return@Button
                            onExport(NativeExportRequest(NativeExportRequest.Format.SVG, svgContent = result.svg))
                            onDismiss()
                        } else {
                            engine.getRenderBitmap()?.let {
                                onExport(NativeExportRequest(selectedFormat, bitmap = it))
                                onDismiss()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Exportar ${selectedFormat.name}")
                }
            }
        },
    )
}
