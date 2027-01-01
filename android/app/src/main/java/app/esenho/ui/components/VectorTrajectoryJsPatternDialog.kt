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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.esenho.nativeengine.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Interactive JS mathematical fill-pattern editor with live debounced QuickJS preview.
 */
@Composable
fun VectorTrajectoryJsPatternDialog(
    engine: EsenhoEngine,
    trajectory: VectorTrajectoryObject,
    onApplied: () -> Unit,
    onDismiss: () -> Unit,
) {
    var code by remember(trajectory.id) { mutableStateOf(trajectory.fillConfig.customScript) }
    var autoClip by remember(trajectory.id) { mutableStateOf(trajectory.fillConfig.autoClip) }
    var previewResult by remember { mutableStateOf(VectorTrajectoryJsPattern.EvalResult(emptyList())) }
    var evaluating by remember { mutableStateOf(false) }

    LaunchedEffect(trajectory.id, code, autoClip) {
        delay(220L)
        evaluating = true
        val res = withContext(Dispatchers.Default) {
            VectorTrajectoryJsPattern.evaluate(trajectory, scriptOverride = code, autoClipOverride = autoClip)
        }
        previewResult = res
        evaluating = false
    }

    WorkspaceDialog(onDismiss) {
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
                    Text(
                        "Padrão Matemático (JS)",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, "Fechar")
                    }
                }

                // Preset formula chips
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    JS_PATTERN_PRESETS.forEach { preset ->
                        FilterChip(
                            selected = code.trim() == preset.code.trim(),
                            onClick = { code = preset.code },
                            label = { Text(preset.name, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }

                // Live Preview Canvas
                val outlineContours = remember(trajectory.id, trajectory.nodes.size) { trajectory.sampleContours(3f) }
                val trajectoryBounds = remember(trajectory.id, trajectory.nodes.size) { trajectory.bounds() }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .background(Color(0xFF141419), RoundedCornerShape(8.dp)),
                ) {
                    Canvas(Modifier.fillMaxSize().padding(10.dp)) {
                        val bw = trajectoryBounds.width().coerceAtLeast(1f)
                        val bh = trajectoryBounds.height().coerceAtLeast(1f)
                        val scale = minOf(size.width / bw, size.height / bh) * 0.9f
                        val ox = (size.width - bw * scale) * 0.5f - trajectoryBounds.left * scale
                        val oy = (size.height - bh * scale) * 0.5f - trajectoryBounds.top * scale

                        fun mapPt(x: Float, y: Float) = Offset(ox + x * scale, oy + y * scale)

                        // Trajectory outline
                        val outlinePath = Path()
                        outlineContours.forEach { poly ->
                            if (poly.isNotEmpty()) {
                                val p0 = mapPt(poly[0].first, poly[0].second)
                                outlinePath.moveTo(p0.x, p0.y)
                                for (i in 1 until poly.size) {
                                    val p = mapPt(poly[i].first, poly[i].second)
                                    outlinePath.lineTo(p.x, p.y)
                                }
                                if (trajectory.closed) outlinePath.close()
                            }
                        }
                        drawPath(
                            outlinePath,
                            color = Color(0xFFD500F9),
                            style = Stroke(width = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f))),
                        )

                        // Evaluated JS pattern strokes
                        previewResult.polylines.forEach { poly ->
                            if (poly.size == 1) {
                                val p = mapPt(poly[0].x, poly[0].y)
                                drawCircle(Color(0xFF0091EA), radius = 2.5f, center = p)
                            } else if (poly.size >= 2) {
                                val p = Path()
                                val p0 = mapPt(poly[0].x, poly[0].y)
                                p.moveTo(p0.x, p0.y)
                                for (i in 1 until poly.size) {
                                    val pt = mapPt(poly[i].x, poly[i].y)
                                    p.lineTo(pt.x, pt.y)
                                }
                                drawPath(p, color = Color(0xFF00B0FF), style = Stroke(width = 2f))
                            }
                        }
                    }
                    Text(
                        if (evaluating) "Calculando…" else "${previewResult.polylines.size} traços",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFB0BEC5),
                        modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
                    )
                }

                previewResult.error?.let { err ->
                    Text(
                        err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Text(
                    "Disponível: bounds {left,top,right,bottom,width,height,cx,cy}, params {spacing,angle,jitter,seed}. Retorne [[[x,y],...]].",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                val syntaxColors = LocalEditorTheme.current.syntax
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 150.dp, max = 240.dp),
                    textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                    visualTransformation = remember(syntaxColors) { JavaScriptHighlight(syntaxColors) },
                )

                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Switch(checked = autoClip, onCheckedChange = { autoClip = it })
                    Text("Recortar dentro da trajetória", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("Cancelar") }
                    Button(enabled = !trajectory.locked, onClick = {
                        engine.setTrajectoryPaint(trajectory, mode = VectorTrajectoryApplyMode.BRUSH_FILL,
                            fill = trajectory.fillConfig.copy(
                                pattern = BrushFillPattern.CUSTOM_JS,
                                customScript = code,
                                autoClip = autoClip,
                            ))
                        onApplied()
                        onDismiss()
                    }) {
                        Text("Salvar na Trajetória")
                    }
                }
            }
        }
    }
}
