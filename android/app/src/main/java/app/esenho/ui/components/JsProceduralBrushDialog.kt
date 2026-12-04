package app.esenho.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.esenho.nativeengine.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray

/**
 * Interactive JS Procedural Brush editor with live dab preview on Android & Desktop.
 */
@Composable
fun JsProceduralBrushDialog(
    engine: EsenhoEngine,
    initial: JsProceduralBrushDef? = null,
    onSaved: (JsProceduralBrushDef) -> Unit,
    onDismiss: () -> Unit,
) {
    var title by remember { mutableStateOf(initial?.title ?: "Pincel JS ${engine.jsBrushCatalog.size + 1}") }
    var code by remember { mutableStateOf(initial?.code ?: DEFAULT_JS_BRUSH_CODE) }
    var previewCmds by remember { mutableStateOf<List<JSONArray>>(emptyList()) }
    var previewError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(code) {
        delay(220L)
        val (cmds, err) = withContext(Dispatchers.Default) {
            engine.jsBrushRuntime.evaluatePreview(JsProceduralBrushDef(title = title, code = code), 200, 140)
        }
        previewCmds = cmds
        previewError = err
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.95f).widthIn(max = 620.dp).heightIn(max = 720.dp),
            shape = RoundedCornerShape(10.dp),
            tonalElevation = 6.dp,
        ) {
            Column(
                Modifier.padding(12.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Pincel Procedural (JS)", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, "Fechar")
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Nome do pincel") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    JS_BRUSH_PRESETS.forEach { (name, presetCode) ->
                        FilterChip(
                            selected = code.trim() == presetCode.trim(),
                            onClick = { code = presetCode },
                            label = { Text(name, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }

                Box(
                    Modifier.fillMaxWidth().height(140.dp).background(Color(0xFF141419), RoundedCornerShape(8.dp)),
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        val sx = size.width / 200f
                        val sy = size.height / 140f
                        previewCmds.forEach { cmd ->
                            when (cmd.optString(0)) {
                                "c" -> drawCircle(
                                    color = Color(0xFFFFD166).copy(alpha = cmd.optDouble(5, 1.0).toFloat().coerceIn(0f, 1f)),
                                    radius = (cmd.optDouble(3, 1.0).toFloat() * sx).coerceAtLeast(1f),
                                    center = Offset(cmd.optDouble(1, 0.0).toFloat() * sx, cmd.optDouble(2, 0.0).toFloat() * sy),
                                )
                                "l" -> drawLine(
                                    color = Color(0xFFFFD166).copy(alpha = cmd.optDouble(7, 1.0).toFloat().coerceIn(0f, 1f)),
                                    start = Offset(cmd.optDouble(1, 0.0).toFloat() * sx, cmd.optDouble(2, 0.0).toFloat() * sy),
                                    end = Offset(cmd.optDouble(3, 0.0).toFloat() * sx, cmd.optDouble(4, 0.0).toFloat() * sy),
                                    strokeWidth = (cmd.optDouble(5, 1.0).toFloat() * sx).coerceAtLeast(1f),
                                )
                                "p" -> drawCircle(
                                    color = Color(0xFFFFD166).copy(alpha = cmd.optDouble(4, 1.0).toFloat().coerceIn(0f, 1f)),
                                    radius = 1.5f,
                                    center = Offset(cmd.optDouble(1, 0.0).toFloat() * sx, cmd.optDouble(2, 0.0).toFloat() * sy),
                                )
                            }
                        }
                    }
                }

                previewError?.let { err ->
                    Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }

                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 240.dp),
                    textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                    visualTransformation = remember { JavaScriptHighlight() },
                )

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancelar") }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = {
                        val saved = (initial ?: JsProceduralBrushDef()).copy(
                            title = title.trim().ifBlank { "Pincel JS" },
                            code = code,
                        )
                        engine.saveJsBrush(saved)
                        engine.selectJsBrush(saved.id)
                        onSaved(saved)
                        onDismiss()
                    }) {
                        Text("Salvar e Usar")
                    }
                }
            }
        }
    }
}
