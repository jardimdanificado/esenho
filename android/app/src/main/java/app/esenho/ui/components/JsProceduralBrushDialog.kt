package app.esenho.ui.components

import androidx.compose.foundation.Image
import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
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
import org.json.JSONObject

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
    var preview by remember { mutableStateOf<ImageBitmap?>(null) }
    var parameters by remember { mutableStateOf(initial?.params?.toString() ?:
        """{"${'$'}brush":{"params":[{"id":"count","label":"Partículas","min":1,"max":32,"default":6,"unit":""}]}}""") }
    var previewError by remember(code, parameters) { mutableStateOf<String?>(null) }
    var validatedParams by remember(code, parameters) { mutableStateOf<JSONObject?>(null) }

    LaunchedEffect(code, parameters) {
        delay(220L)
        val params = runCatching { JSONObject(parameters) }.getOrNull()
        if (params == null) {
            previewError = "Parâmetros JSON inválidos"
            preview = null
            return@LaunchedEffect
        }
        val def = JsProceduralBrushDef(title = title, code = code, params = params)
        try {
            def.model().builtinPresets()
        } catch (e: Exception) {
            previewError = e.message ?: "Declaração de pincel inválida"
            preview = null
            return@LaunchedEffect
        }
        val (pixels, err) = withContext(Dispatchers.Default) {
            engine.jsBrushRuntime.evaluatePreview(def)
        }
        preview = Bitmap.createBitmap(pixels, 200, 140, Bitmap.Config.ARGB_8888).asImageBitmap()
        previewError = err
        if (err == null) validatedParams = params
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = LocalAutoClosePanels.current,
        ),
    ) {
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
                    preview?.let { Image(it, null, Modifier.fillMaxSize()) }
                }

                previewError?.let { err ->
                    Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }

                OutlinedTextField(parameters, { parameters = it }, label = { Text("Parâmetros JSON") },
                    modifier = Modifier.fillMaxWidth(), maxLines = 3)

                val syntaxColors = LocalEditorTheme.current.syntax
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 240.dp),
                    textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                    visualTransformation = remember(syntaxColors) { JavaScriptHighlight(syntaxColors) },
                )

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancelar") }
                    Spacer(Modifier.width(8.dp))
                    Button(enabled = validatedParams != null, onClick = {
                        val params = validatedParams ?: return@Button
                        val saved = (initial ?: JsProceduralBrushDef()).copy(
                            title = title.trim().ifBlank { "Pincel JS" },
                            code = code,
                            params = params,
                        )
                        if (!engine.saveJsBrush(saved)) {
                            previewError = "Não foi possível salvar o pincel"
                            return@Button
                        }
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
