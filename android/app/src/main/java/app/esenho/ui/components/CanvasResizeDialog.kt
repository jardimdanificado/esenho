package app.esenho.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Shared canvas/project resize dialog with proportional aspect-ratio locking,
 * quick scale presets, and scale-vs-center mode selection.
 */
@Composable
fun CanvasResizeDialog(
    currentWidth: Int,
    currentHeight: Int,
    onConfirm: (newWidth: Int, newHeight: Int, resample: Boolean) -> Boolean,
    onDismiss: () -> Unit,
) {
    val aspect = remember(currentWidth, currentHeight) {
        currentWidth.coerceAtLeast(1).toDouble() / currentHeight.coerceAtLeast(1).toDouble()
    }
    var widthText by remember(currentWidth, currentHeight) { mutableStateOf(currentWidth.toString()) }
    var heightText by remember(currentWidth, currentHeight) { mutableStateOf(currentHeight.toString()) }
    var lockAspect by remember { mutableStateOf(true) }
    var resample by remember { mutableStateOf(true) }
    var errorText by remember { mutableStateOf<String?>(null) }

    fun applyScaleFactor(factor: Double) {
        val nw = (currentWidth * factor).roundToInt().coerceIn(1, 8192)
        val nh = (currentHeight * factor).roundToInt().coerceIn(1, 8192)
        widthText = nw.toString()
        heightText = nh.toString()
        errorText = null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Redimensionar projeto") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "O novo tamanho é aplicado a todas as camadas, cels, vetores e guias.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = widthText,
                        onValueChange = { raw ->
                            val filtered = raw.filter(Char::isDigit).take(5)
                            widthText = filtered
                            errorText = null
                            if (lockAspect) {
                                filtered.toIntOrNull()?.takeIf { it > 0 }?.let { w ->
                                    heightText = (w / aspect).roundToInt().coerceIn(1, 8192).toString()
                                }
                            }
                        },
                        label = { Text("Largura") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            val nextLock = !lockAspect
                            lockAspect = nextLock
                            if (nextLock) {
                                widthText.toIntOrNull()?.takeIf { it > 0 }?.let { w ->
                                    heightText = (w / aspect).roundToInt().coerceIn(1, 8192).toString()
                                }
                            }
                        },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = if (lockAspect) Icons.Default.Lock else Icons.Default.LockOpen,
                            contentDescription = if (lockAspect) "Destravar proporção" else "Travar proporção",
                            tint = if (lockAspect) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    OutlinedTextField(
                        value = heightText,
                        onValueChange = { raw ->
                            val filtered = raw.filter(Char::isDigit).take(5)
                            heightText = filtered
                            errorText = null
                            if (lockAspect) {
                                filtered.toIntOrNull()?.takeIf { it > 0 }?.let { h ->
                                    widthText = (h * aspect).roundToInt().coerceIn(1, 8192).toString()
                                }
                            }
                        },
                        label = { Text("Altura") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0.5 to "50%", 1.5 to "150%", 2.0 to "200%").forEach { (factor, label) ->
                        val targetW = (currentWidth * factor).roundToInt().coerceIn(1, 8192)
                        val targetH = (currentHeight * factor).roundToInt().coerceIn(1, 8192)
                        WorkspaceChoiceChip(
                            selected = widthText.toIntOrNull() == targetW && heightText.toIntOrNull() == targetH,
                            onClick = { applyScaleFactor(factor) },
                            label = { Text(label) },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WorkspaceChoiceChip(
                        selected = resample,
                        onClick = { resample = true },
                        label = { Text("Escalar") },
                    )
                    WorkspaceChoiceChip(
                        selected = !resample,
                        onClick = { resample = false },
                        label = { Text("Centralizar") },
                    )
                }
                Text(
                    if (resample) "Redimensiona proporcionalmente camadas, cels, vetores e guias."
                    else "Mantém os pixels e centraliza o conteúdo no novo canvas.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                errorText?.let { err ->
                    Text(
                        err,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Text(
                    "Máximo: 8192 px por lado e 32 megapixels.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val newW = widthText.toIntOrNull()
                    val newH = heightText.toIntOrNull()
                    if (
                        newW == null ||
                            newH == null ||
                            newW !in 1..8192 ||
                            newH !in 1..8192 ||
                            newW.toLong() * newH > 32_000_000L
                    ) {
                        errorText = "Informe dimensões válidas dentro do limite."
                    } else if (newW == currentWidth && newH == currentHeight) {
                        onDismiss()
                    } else if (onConfirm(newW, newH, resample)) {
                        onDismiss()
                    } else {
                        errorText =
                            "Falha ao redimensionar. Feche a transformação ou tente dimensões menores."
                    }
                }
            ) {
                Text("Aplicar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        },
    )
}
