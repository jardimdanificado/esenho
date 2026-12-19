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
import app.esenho.ui.NativeExportRequest

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NativeExportDialog(
    engine: EsenhoEngine,
    onExport: (NativeExportRequest) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedFormat by remember { mutableStateOf(NativeExportRequest.Format.PNG) }
    val formats =
        listOf(
            NativeExportRequest.Format.PNG,
            NativeExportRequest.Format.JPEG,
            NativeExportRequest.Format.WEBP,
        )

    AlertDialog(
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
                    "${engine.width} × ${engine.height} px · ${engine.layers.size} camadas",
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
                Text(
                    when (selectedFormat) {
                        NativeExportRequest.Format.PNG ->
                            "Imagem sem perda de qualidade, com transparência."
                        NativeExportRequest.Format.JPEG ->
                            "Arquivo menor para compartilhar imagens com fundo."
                        NativeExportRequest.Format.WEBP ->
                            "Imagem compacta com suporte a transparência."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
                Button(
                    shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
                    onClick = {
                        engine.getRenderBitmap()?.let {
                            onExport(NativeExportRequest(selectedFormat, bitmap = it))
                            onDismiss()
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
