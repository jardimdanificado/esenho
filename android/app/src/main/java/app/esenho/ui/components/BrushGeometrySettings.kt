package app.esenho.ui.components

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.LineWeight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.esenho.nativeengine.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

internal val NodeEditIcon: ImageVector by lazy {
    ImageVector.Builder("NodeEdit", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = addPathNodes("M5 3L19 14H12.5L16 20.5L13 22L9.5 15.5L5 20Z"),
            stroke = SolidColor(Color.White),
            strokeLineWidth = 1.8f,
            strokeLineJoin = StrokeJoin.Round,
        )
    }.build()
}

internal val NodeRefineIcon: ImageVector by lazy {
    ImageVector.Builder("NodeRefine", 24.dp, 24.dp, 24f, 24f).apply {
        listOf(
            "M4 18C11 18 7 8 14 8",
            "M2.5 16.5h3v3h-3Z",
            "M12.5 6.5h3v3h-3Z",
            "M19 2L20 5L23 6L20 7L19 10L18 7L15 6L18 5Z",
        ).forEach { path ->
            addPath(
                pathData = addPathNodes(path),
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()
}

@Composable
private fun LabeledWorkspaceSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    finished: (() -> Unit)? = null,
    onValueChange: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
            Text(valueText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
        WorkspaceSlider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            onValueChangeFinished = finished,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun InlineWorkspaceSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    finished: (() -> Unit)? = null,
    onValueChange: (Float) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().height(24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            label,
            Modifier.width(116.dp),
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        WorkspaceSlider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            onValueChangeFinished = finished,
            modifier = Modifier.weight(1f),
        )
        Text(
            valueText,
            Modifier.width(36.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.End,
            maxLines = 1,
        )
    }
}

@Composable
private fun CompactPillSelector(
    label: String,
    contentDescription: String,
    onClick: () -> Unit,
) {
    WorkspaceBarSelector(label, contentDescription, onClick = onClick)
}

@Composable
private fun StrokeOption(label: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 28.dp)
            .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 2.dp, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            label,
            Modifier.weight(1f),
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
        )
        CompactSwitchTrack(checked = checked, enabled = enabled)
    }
}

@Composable
private fun <T> StrokeSegmentedRow(
    items: List<Pair<T, String>>,
    selected: T,
    modifier: Modifier = Modifier,
    onSelect: (T) -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
    ) {
        Row(Modifier.fillMaxWidth().padding(2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            items.forEach { (value, label) ->
                val isSelected = selected == value
                Surface(
                    onClick = { onSelect(value) },
                    shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                    contentColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).height(26.dp).semantics {
                        this.selected = isSelected
                    },
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun StrokeSectionHeader(title: String, expanded: Boolean, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = Modifier.fillMaxWidth().semantics {
        stateDescription = if (expanded) "Expandido" else "Recolhido"
    }, color = Color.Transparent) {
        Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
                color = if (expanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            Icon(Icons.Default.ExpandMore, null, Modifier.size(16.dp).rotate(if (expanded) 180f else 0f))
        }
    }
}

@Composable
private fun StrokeAdvanced(content: @Composable ColumnScope.() -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    StrokeSectionHeader("Avançados", expanded) { expanded = !expanded }
    if (expanded) Column(Modifier.fillMaxWidth().padding(start = 6.dp), content = content)
}

@Composable
private fun StrokeHatchControls(engine: EsenhoEngine, stroke: EditableStroke, onChanged: () -> Unit) {
    val config = stroke.fillConfig
    fun update(next: StrokeFillConfig) {
        engine.setStrokePaint(stroke, fill = next)
        onChanged()
    }
    @Composable
    fun parameter(label: String, initial: Float, range: ClosedFloatingPointRange<Float>, unit: String,
        commit: (Float) -> StrokeFillConfig) {
        key(stroke.id, config, label) {
            var value by remember { mutableFloatStateOf(initial) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
                Text("${value.roundToInt()}$unit", style = MaterialTheme.typography.labelSmall)
            }
            WorkspaceSlider(value, { value = it }, Modifier.fillMaxWidth(), range,
                onValueChangeFinished = { update(commit(value)) }, enabled = !stroke.locked)
        }
    }
    if (config.pattern == BrushFillPattern.CUSTOM_WASM) {
        val context = LocalContext.current
        val wasmLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Não foi possível ler o arquivo")
                    if (bytes.isEmpty() || bytes.size > StrokeWasmPattern.MAX_WASM_BYTES) {
                        error("Módulo WASM vazio ou grande demais")
                    }
                    val info = StrokeWasmPattern.inspect(bytes)
                    if (info.has("error")) error(info.getString("error"))
                    val name = info.optString("title").takeIf { it.isNotBlank() }
                        ?: info.optString("id").takeIf { it.isNotBlank() }
                        ?: uri.toString().substringAfterLast('/').substringBefore('?').ifBlank { "pattern.wasm" }
                    update(config.copy(
                        pattern = BrushFillPattern.CUSTOM_WASM,
                        customWasmBase64 = StrokeWasmPattern.encodeBase64(bytes),
                        customWasmName = name,
                    ))
                }.onFailure {
                    Toast.makeText(context, "Falha ao carregar padrão WASM: ${it.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                config.customWasmName.ifBlank { if (config.customWasmBase64.isNotBlank()) "Módulo carregado" else "Nenhum .wasm" },
                Modifier.weight(1f),
                style = MaterialTheme.typography.labelSmall,
            )
            TextButton(enabled = !stroke.locked, onClick = { wasmLauncher.launch(arrayOf("application/wasm", "application/octet-stream", "*/*")) }) {
                Text("Carregar .wasm", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
    parameter("Espaçamento", config.spacing, 4f..60f, " px") { config.copy(spacing = it) }
    parameter("Ângulo", config.angleDeg, 0f..180f, "°") { config.copy(angleDeg = it) }
    parameter("Variação", config.jitter * 100, 0f..100f, "%") { config.copy(jitter = it / 100f) }
    StrokeOption("Recortar a pintura na pincelada", config.autoClip, !stroke.locked) { update(config.copy(autoClip = it)) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Semente ${config.seed}", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
        TextButton(enabled = !stroke.locked, onClick = { update(config.copy(seed = kotlin.random.Random.nextInt(1000000))) }) {
            Text("Sortear", style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
internal fun StrokeQuickActionItems(engine: EsenhoEngine, stroke: EditableStroke, close: () -> Unit, onChanged: () -> Unit) {
    val ctrl = engine.strokeController
    fun act(action: () -> Unit) { close(); action(); onChanged() }
    DropdownMenuItem(text = { Text("Repetir simplificação") }, leadingIcon = { Icon(Icons.Default.Replay, null) },
        enabled = ctrl.canRepeatSimplification, onClick = { act { ctrl.repeatSimplification() } })
    HorizontalDivider()
    DropdownMenuItem(text = { Text(if (stroke.geometryLocked) "Desbloquear geometria" else "Bloquear geometria") },
        leadingIcon = { Icon(if (stroke.geometryLocked) Icons.Default.LockOpen else Icons.Default.Lock, null) },
        enabled = !stroke.locked, onClick = { act { engine.toggleStrokeGeometryLocked(stroke.id) } })
    DropdownMenuItem(text = { Text(if (stroke.locked) "Desbloquear pincelada" else "Bloquear pincelada") },
        onClick = { act { engine.toggleStrokeLocked(stroke.id) } })
    HorizontalDivider()
}

@Composable
private fun StrokeAppearanceControls(engine: EsenhoEngine, stroke: EditableStroke, onChanged: () -> Unit) {
    val statusText = when {
        stroke.locked -> "Bloqueada"
        stroke.applyMode == StrokeOperation.SOLID_FILL ->
            "Cor e opacidade gravadas neste preenchimento."
        else -> "Pincel e cor gravados neste traço; edições atualizam a pincelada."
    }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.size(14.dp).background(Color(stroke.appearance?.color ?: engine.currentColor), CircleShape),
        )
        Text(statusText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun previewRawSamples(closed: Boolean): StrokeSamples {
    val count = 33
    val points = ArrayList<StrokeSample>(count)
    var ms = 0L
    for (i in 0 until count) {
        val t = i.toFloat() / (count - 1)
        val envelope = sin(t * PI).toFloat()
        val x: Float
        val y: Float
        val wobble = 2.4f * sin(t * 24f) + 1.1f * cos(t * 38f)
        if (closed) {
            val angle = t * (2f * PI.toFloat())
            val rWobble = wobble * 0.65f
            x = 120f + (86f + rWobble) * cos(angle)
            y = 50f + (26f + rWobble * 0.45f) * sin(angle)
        } else {
            x = 10f + t * 220f
            y = 50f - 28f * sin(t * 2f * PI.toFloat()) + wobble * envelope
        }
        val pressure = if (closed) {
            (0.32f + 0.68f * (0.5f + 0.5f * sin(t * 2f * PI.toFloat() - 0.6f))).coerceIn(0.18f, 1f)
        } else {
            ((0.3f + 0.7f * (0.5f + 0.5f * sin(t * 1.35f * PI.toFloat() - 0.5f))) * (0.65f + 0.35f * envelope))
                .coerceIn(0.15f, 1f)
        }
        if (i > 0) ms += (8f + 22f * (0.5f + 0.5f * sin(t * PI.toFloat()))).toLong()
        points.add(StrokeSample(x, y, pressure, ms))
    }
    return StrokeSamples(points)
}

private fun sampleFittedCurve(nodes: List<StrokeNode>, closed: Boolean): List<Offset> {
    if (nodes.size < 2) return nodes.map { Offset(it.x, it.y) }
    val loop = closed && nodes.size >= 3
    val segments = if (loop) nodes.size else nodes.lastIndex
    val steps = 6
    val out = ArrayList<Offset>(segments * steps + 1)
    for (i in 0 until segments) {
        val a = nodes[i]
        val b = nodes[(i + 1) % nodes.size]
        val lastStep = if (i == segments - 1 && !loop) steps else steps - 1
        for (s in 0..lastStep) {
            val t = s.toFloat() / steps
            val u = 1f - t
            val x = u * u * u * a.x + 3f * u * u * t * a.outX + 3f * u * t * t * b.inX + t * t * t * b.x
            val y = u * u * u * a.y + 3f * u * u * t * a.outY + 3f * u * t * t * b.inY + t * t * t * b.y
            out.add(Offset(x, y))
        }
    }
    return out
}

private fun buildRibbonPath(
    points: List<Offset>,
    widths: FloatArray,
    maxHalfWidth: Float,
    closed: Boolean,
): Path {
    val path = Path()
    if (points.size < 2 || widths.size != points.size) return path
    val left = ArrayList<Offset>(points.size)
    val right = ArrayList<Offset>(points.size)
    var lastNx = 0f
    var lastNy = -1f
    for (i in points.indices) {
        val prev = when {
            i > 0 -> points[i - 1]
            closed -> points.last()
            else -> points[i]
        }
        val next = when {
            i < points.lastIndex -> points[i + 1]
            closed -> points.first()
            else -> points[i]
        }
        val dx = next.x - prev.x
        val dy = next.y - prev.y
        val len = hypot(dx, dy)
        val nx = if (len > 0.001f) -dy / len else lastNx
        val ny = if (len > 0.001f) dx / len else lastNy
        lastNx = nx
        lastNy = ny
        val hw = (widths[i].coerceIn(0f, 1.2f) * maxHalfWidth).coerceAtLeast(0.45f)
        left.add(Offset(points[i].x + nx * hw, points[i].y + ny * hw))
        right.add(Offset(points[i].x - nx * hw, points[i].y - ny * hw))
    }
    if (closed) {
        path.moveTo(left[0].x, left[0].y)
        for (i in 1 until left.size) path.lineTo(left[i].x, left[i].y)
        path.close()
        path.moveTo(right.last().x, right.last().y)
        for (i in right.lastIndex - 1 downTo 0) path.lineTo(right[i].x, right[i].y)
        path.close()
    } else {
        path.moveTo(left[0].x, left[0].y)
        for (i in 1 until left.size) path.lineTo(left[i].x, left[i].y)
        for (i in right.lastIndex downTo 0) path.lineTo(right[i].x, right[i].y)
        path.close()
    }
    return path
}

@Composable
private fun StrokeSourcePreview(settings: StrokeSourceSettings, modifier: Modifier = Modifier) {
    val d = settings.dynamics
    val raw = remember(settings.closed) { previewRawSamples(settings.closed) }
    val computed = remember(settings, raw) {
        val fittedNodes = raw.fit(settings)
        val fittedPts = sampleFittedCurve(fittedNodes, settings.closed)
        val samples = if (fittedPts.size >= 2) {
            var ms = 0L
            List(fittedPts.size) { i ->
                val t = i.toFloat() / (fittedPts.size - 1)
                val envelope = sin(t * PI).toFloat()
                val pressure = if (settings.closed) {
                    (0.32f + 0.68f * (0.5f + 0.5f * sin(t * 2f * PI.toFloat() - 0.6f))).coerceIn(0.18f, 1f)
                } else {
                    ((0.3f + 0.7f * (0.5f + 0.5f * sin(t * 1.35f * PI.toFloat() - 0.5f))) * (0.65f + 0.35f * envelope))
                        .coerceIn(0.15f, 1f)
                }
                if (i > 0) ms += (8f + 22f * (0.5f + 0.5f * sin(t * PI.toFloat()))).toLong()
                StrokeSample(fittedPts[i].x, fittedPts[i].y, pressure, ms)
            }
        } else emptyList()
        Triple(fittedNodes, fittedPts, d.previewWidths(samples, settings.closed))
    }
    val inkColor = MaterialTheme.colorScheme.onSurface
    val rawColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.32f)
    val nodeColor = MaterialTheme.colorScheme.primary
    val bgColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f)
    val showRaw = settings.stabilization > 0f || settings.smoothing > 0f || settings.simplification > 0f
    val summary = buildString {
        if (settings.closed) append("Fechado · ")
        append("Estab ${(settings.stabilization * 100).roundToInt()}% · ")
        append(d.pressure.label)
        if (!settings.closed) append(" · ${d.profile.label}")
    }
    Box(
        modifier.fillMaxWidth()
            .background(bgColor, RoundedCornerShape(WorkspaceStyle.ItemRadius))
            .padding(horizontal = 8.dp, vertical = 3.dp)
            .clearAndSetSemantics { contentDescription = "Prévia do traço: $summary" },
    ) {
        Canvas(Modifier.fillMaxWidth().height(26.dp).padding(horizontal = 2.dp)) {
            val sx = size.width / 240f
            val sy = size.height / 100f
            fun map(p: Offset) = Offset(p.x * sx, p.y * sy)
            if (showRaw && raw.points.size >= 2) {
                val rawPath = Path().apply {
                    val first = map(Offset(raw.points[0].x, raw.points[0].y))
                    moveTo(first.x, first.y)
                    for (i in 1 until raw.points.size) {
                        val pt = map(Offset(raw.points[i].x, raw.points[i].y))
                        lineTo(pt.x, pt.y)
                    }
                    if (settings.closed) close()
                }
                drawPath(
                    rawPath,
                    rawColor,
                    style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f))),
                )
            }
            val (nodes, pts, widths) = computed
            if (pts.size >= 2) {
                val mapped = pts.map(::map)
                val ribbon = buildRibbonPath(mapped, widths, 4.2.dp.toPx(), settings.closed)
                drawPath(ribbon, inkColor)
            }
            if (settings.manualSpacing) {
                nodes.forEach { n ->
                    drawCircle(nodeColor, radius = 1.7.dp.toPx(), center = map(Offset(n.x, n.y)))
                }
            }
        }
    }
}

@Composable
private fun StrokeWidthCurvePicker(
    selectedProfile: StrokeWidthCurve,
    onSelect: (StrokeWidthCurve) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text("Perfil de espessura", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        StrokeWidthCurve.entries.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                row.forEach { profile ->
                    val isSelected = selectedProfile == profile
                    val tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    Surface(
                        onClick = { onSelect(profile) },
                        shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
                        color = if (isSelected) MaterialTheme.colorScheme.surfaceVariant
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                        contentColor = tint,
                        modifier = Modifier.weight(1f).height(40.dp).semantics {
                            contentDescription = profile.label
                            this.selected = isSelected
                        },
                    ) {
                        Column(
                            Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 3.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Canvas(Modifier.fillMaxWidth().height(16.dp).padding(horizontal = 4.dp)) {
                                val steps = 20
                                val cy = size.height / 2f
                                val maxHw = size.height * 0.44f
                                val dynamics = StrokeInputDynamics(profile = profile)
                                val path = Path()
                                for (i in 0..steps) {
                                    val t = i.toFloat() / steps
                                    val w = if (profile == StrokeWidthCurve.NATURAL) {
                                        0.28f + 0.72f * sin(t * PI).toFloat()
                                    } else {
                                        dynamics.widthAt(t)
                                    }
                                    val x = t * size.width
                                    val hw = (w * maxHw).coerceAtLeast(0.45f)
                                    if (i == 0) path.moveTo(x, cy - hw) else path.lineTo(x, cy - hw)
                                }
                                for (i in steps downTo 0) {
                                    val t = i.toFloat() / steps
                                    val w = if (profile == StrokeWidthCurve.NATURAL) {
                                        0.28f + 0.72f * sin(t * PI).toFloat()
                                    } else {
                                        dynamics.widthAt(t)
                                    }
                                    val x = t * size.width
                                    val hw = (w * maxHw).coerceAtLeast(0.45f)
                                    path.lineTo(x, cy + hw)
                                }
                                path.close()
                                drawPath(path, tint)
                            }
                            Text(
                                profile.label,
                                fontSize = 10.sp,
                                lineHeight = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StrokeInputPressureControls(
    engine: EsenhoEngine,
    settings: StrokeSourceSettings,
    update: (StrokeSourceSettings) -> Unit,
    onChanged: () -> Unit,
) {
    val ctrl = engine.strokeController
    val latest by rememberUpdatedState(settings)
    val change by rememberUpdatedState(update)
    val d = settings.dynamics
    fun adjust(set: StrokeInputDynamics.() -> StrokeInputDynamics) = change(latest.copy(dynamics = latest.dynamics.set()))
    @Composable
    fun percent(label: String, value: Float, set: StrokeInputDynamics.(Float) -> StrokeInputDynamics) {
        InlineWorkspaceSlider(label, "${(value * 100).roundToInt()}%", value, 0f..1f) { adjust { set(it) } }
    }
    StrokeSegmentedRow(
        items = StrokeInputPressure.entries.map { it to it.label },
        selected = d.pressure,
    ) { mode -> adjust { copy(pressure = mode) } }
    if (d.pressure == StrokeInputPressure.FIXED) percent("Pressão fixa", d.fixed) { copy(fixed = it) }
    else percent("Suavizar pressão", d.smoothing) { copy(smoothing = it) }
    if (!settings.closed) {
        StrokeWidthCurvePicker(d.profile) { profile -> adjust { copy(profile = profile) } }
        var endsExpanded by remember { mutableStateOf(false) }
        StrokeSectionHeader("Extremidades", endsExpanded) { endsExpanded = !endsExpanded }
        if (endsExpanded) Column(Modifier.fillMaxWidth().padding(start = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            StrokeEndControls(settings, update)
        }
    }
    StrokeAdvanced {
        percent("Mínimo", d.minimum) { copy(minimum = it.coerceAtMost(maximum)) }
        percent("Máximo", d.maximum) { copy(maximum = it.coerceAtLeast(minimum)) }
        percent("Influência", d.influence) { copy(influence = it) }
        StrokeOption("Inverter pressão", d.inverted, true) { adjust { copy(inverted = it) } }
    }
}

@Composable
private fun StrokeEndControls(settings: StrokeSourceSettings, update: (StrokeSourceSettings) -> Unit) {
    val latest by rememberUpdatedState(settings)
    val change by rememberUpdatedState(update)
    val d = settings.dynamics
    @Composable
    fun percent(label: String, value: Float, set: StrokeInputDynamics.(Float) -> StrokeInputDynamics) {
        InlineWorkspaceSlider(label, "${(value * 100).roundToInt()}%", value, 0f..1f) {
            change(latest.copy(dynamics = latest.dynamics.set(it)))
        }
    }
    percent("Comprimento inicial", d.startLength) { copy(startLength = it) }
    percent("Comprimento final", d.endLength) { copy(endLength = it) }
    StrokeOption("Corrigir extremidades", settings.correctEnds, true) { update(settings.copy(correctEnds = it)) }
    if (d.startLength > 0f || d.endLength > 0f) StrokeAdvanced {
        if (d.startLength > 0f) percent("Afinamento inicial", d.startAmount) { copy(startAmount = it) }
        if (d.endLength > 0f) percent("Afinamento final", d.endAmount) { copy(endAmount = it) }
    }
}

@Composable
private fun StrokeDrawingControls(
    settings: StrokeSourceSettings,
    update: (StrokeSourceSettings) -> Unit,
    inlineExtras: @Composable () -> Unit = {},
    advanced: @Composable ColumnScope.() -> Unit,
) {
    val latest by rememberUpdatedState(settings)
    val change by rememberUpdatedState(update)
    @Composable
    fun amount(
        label: String,
        value: Float,
        max: Float = 1f,
        relativePercent: Boolean = true,
        set: StrokeSourceSettings.(Float) -> StrokeSourceSettings,
    ) {
        val displayed = if (relativePercent) (value * 100 / max).roundToInt() else (value * 100).roundToInt()
        InlineWorkspaceSlider(label, "$displayed%", value, 0f..max) { change(latest.set(it)) }
    }
    amount("Estabilizador", settings.stabilization, .95f, relativePercent = false) { copy(stabilization = it) }
    amount("Suavização final", settings.smoothing) { copy(smoothing = it) }
    amount("Simplificação", settings.simplification) { copy(simplification = it) }
    inlineExtras()
    StrokeAdvanced {
        amount("Tensão", settings.tension, .35f) { copy(tension = it) }
        StrokeOption("Amostragem adaptativa", settings.adaptive, true) { update(settings.copy(adaptive = it)) }
        StrokeOption("Preservar cantos", settings.preserveCorners, true) { update(settings.copy(preserveCorners = it)) }
        StrokeOption("Espaçamento manual", settings.manualSpacing, true) { update(settings.copy(manualSpacing = it)) }
        if (settings.manualSpacing) {
            InlineWorkspaceSlider("Distância entre nós", "${settings.spacing.roundToInt()} px", settings.spacing, 4f..250f) {
                change(latest.copy(spacing = it))
            }
        }
        advanced()
    }
}

@Composable
internal fun BrushRefineSettings(engine: EsenhoEngine, onChanged: () -> Unit) {
    val ctrl = engine.strokeController
    var settings by remember { mutableStateOf(ctrl.refineSettings) }
    fun update(next: StrokeRefineSettings) {
        settings = next
        ctrl.refineSettings = next
        onChanged()
    }
    Column(Modifier.fillMaxWidth()) {
        Text("Refino local", style = MaterialTheme.typography.titleSmall)
        StrokeRefineMode.entries.chunked(2).forEach { modes ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                modes.forEach { mode ->
                    WorkspaceChoiceChip(settings.mode == mode, { update(settings.copy(mode = mode)) },
                        { Text(mode.label, style = MaterialTheme.typography.labelMedium) })
                }
            }
        }
        LabeledWorkspaceSlider(if (settings.mode == StrokeRefineMode.REDRAW || settings.mode.editsTopology) "Encaixe" else "Raio",
            "${settings.radius.roundToInt()} dp", settings.radius, 8f..160f) {
            update(settings.copy(radius = it))
        }
        if (settings.mode == StrokeRefineMode.REDRAW || settings.mode.editsTopology) {
            Text(when (settings.mode) {
                StrokeRefineMode.CUT -> "Arraste entre dois pontos da pincelada e confirme o corte na barra. Em contornos fechados, será removido o menor trecho."
                StrokeRefineMode.JOIN -> "Selecione um ou dois traços abertos. Arraste de uma ponta à outra, confira a aparência e confirme na barra."
                else -> "Comece e termine sobre um traço aberto. Confira o trecho destacado e confirme na barra."
            },
                style = MaterialTheme.typography.bodySmall)
        } else {
            LabeledWorkspaceSlider("Intensidade", "${(settings.strength * 100).roundToInt()}%", settings.strength, 0f..1f) {
                update(settings.copy(strength = it))
            }
            key(settings.mode) {
                StrokeAdvanced {
                    LabeledWorkspaceSlider("Influência da pressão", "${(settings.pressureInfluence * 100).roundToInt()}%",
                        settings.pressureInfluence, 0f..1f) { update(settings.copy(pressureInfluence = it)) }
                    if (!settings.mode.editsWidth) {
                        StrokeOption("Proteger cantos", settings.protectCorners, true) { update(settings.copy(protectCorners = it)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun StrokeModeControls(
    engine: EsenhoEngine,
    stroke: EditableStroke?,
    multiple: Boolean,
    onChanged: () -> Unit,
    onOpenJsDialog: () -> Unit,
) {
    if (stroke == null) return
    if (multiple) {
        StrokeSelectionAppearance(engine, onChanged)
        return
    }
    StrokeShapeParameters(engine, stroke, onChanged)
    var subMenu by remember { mutableStateOf(false) }
    when (stroke.applyMode) {
        StrokeOperation.BRUSH_FILL -> {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Padrão", style = MaterialTheme.typography.labelMedium)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box {
                        CompactPillSelector(stroke.fillConfig.pattern.label, "Padrão de preenchimento") { subMenu = true }
                        DropdownMenu(subMenu, { subMenu = false }) {
                            BrushFillPattern.entries.forEach { pat ->
                                DropdownMenuItem(
                                    enabled = !stroke.locked,
                                    text = { Text(pat.label) },
                                    trailingIcon = if (stroke.fillConfig.pattern == pat) {
                                        { Icon(Icons.Default.Check, null) }
                                    } else null,
                                    onClick = {
                                        subMenu = false
                                        if (pat == BrushFillPattern.CUSTOM_JS) onOpenJsDialog()
                                        else engine.setStrokePaint(stroke, fill = stroke.fillConfig.copy(pattern = pat))
                                        onChanged()
                                    },
                                )
                            }
                        }
                    }
                    if (stroke.fillConfig.pattern == BrushFillPattern.CUSTOM_JS) {
                        IconButton(
                            onClick = onOpenJsDialog,
                            modifier = Modifier.size(WorkspaceStyle.ButtonSize),
                        ) {
                            Icon(Icons.Default.Code, "Editar cálculo JS", Modifier.size(WorkspaceStyle.BarIconSize))
                        }
                    }
                }
            }
            StrokeHatchControls(engine, stroke, onChanged)
            StrokeAppearanceControls(engine, stroke, onChanged)
        }
        StrokeOperation.LENS_FILTER -> {
            val activeFilter = engine.filterCatalog.firstOrNull { it.id == stroke.lensConfig.filterId }
                ?: engine.filterCatalog.firstOrNull()
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Filtro", style = MaterialTheme.typography.labelMedium)
                Box {
                    CompactPillSelector(activeFilter?.title ?: stroke.lensConfig.filterId, "Filtro da lente") { subMenu = true }
                    DropdownMenu(subMenu, { subMenu = false }) {
                        engine.filterCatalog.take(30).forEach { f ->
                            DropdownMenuItem(
                                text = { Text(f.title) },
                                trailingIcon = if (stroke.lensConfig.filterId == f.id) {
                                    { Icon(Icons.Default.Check, null) }
                                } else null,
                                onClick = {
                                    subMenu = false
                                    engine.editStroke(stroke.id) {
                                        it.lensConfig = it.lensConfig.copy(filterId = f.id)
                                    }
                                    onChanged()
                                },
                            )
                        }
                    }
                }
            }
            StrokeLensParameters(engine, stroke, onChanged)
        }
        StrokeOperation.STROKE, StrokeOperation.SOLID_FILL -> {
            StrokeAppearanceControls(engine, stroke, onChanged)
        }
    }
}

/** Filter parameters follow their catalog ranges and commit once when released. */
@Composable
private fun StrokeLensParameters(engine: EsenhoEngine, stroke: EditableStroke, onChanged: () -> Unit) {
    val config = stroke.lensConfig
    val filter = engine.filterCatalog.firstOrNull { it.id == config.filterId } ?: return
    var first by remember(stroke.id, config) { mutableIntStateOf(config.param1) }
    var second by remember(stroke.id, config) { mutableIntStateOf(config.param2) }
    fun apply() {
        if (!stroke.locked && (first != config.param1 || second != config.param2)) {
            engine.editStroke(stroke.id) { it.lensConfig = config.copy(param1 = first, param2 = second) }
            onChanged()
        }
    }
    if (!stroke.locked) filter.params.take(2).forEachIndexed { index, parameter ->
        val value = if (index == 0) first else second
        LabeledWorkspaceSlider(parameter.name, "$value ${parameter.unit}",
            value.coerceIn(parameter.min, parameter.max).toFloat(), parameter.min.toFloat()..parameter.max.toFloat(),
            finished = ::apply) { if (index == 0) first = it.roundToInt() else second = it.roundToInt() }
    }
}

/** Retained geometric parameters; a completed slider gesture is one object edit. */
@Composable
internal fun StrokeShapeParameters(
    engine: EsenhoEngine,
    stroke: EditableStroke,
    onChanged: () -> Unit,
) {
    val shape = stroke.shapeConfig ?: return
    var draft by remember(stroke.id, shape) { mutableStateOf(shape) }
    fun apply() {
        if (draft != shape && !stroke.locked && !stroke.geometryLocked) {
            engine.editStroke(stroke.id) { it.updateShape(draft) }
            onChanged()
        }
    }
    Text("Parâmetros da forma", style = MaterialTheme.typography.labelMedium)
    if (!stroke.locked && !stroke.geometryLocked) {
        LabeledWorkspaceSlider("Largura", "${draft.width.roundToInt()} px", draft.width,
            1f..maxOf(4096f, shape.width), finished = ::apply) { draft = draft.copy(width = it) }
        LabeledWorkspaceSlider("Altura", "${draft.height.roundToInt()} px", draft.height,
            1f..maxOf(4096f, shape.height), finished = ::apply) { draft = draft.copy(height = it) }
        if (shape.kind == StrokeShapeKind.POLYGON || shape.kind == StrokeShapeKind.STAR) {
            LabeledWorkspaceSlider(if (shape.kind == StrokeShapeKind.STAR) "Pontas" else "Lados",
                "${draft.sides}", draft.sides.toFloat(), 3f..24f, finished = ::apply) {
                draft = draft.copy(sides = it.roundToInt())
            }
        }
        if (shape.kind == StrokeShapeKind.STAR) {
            LabeledWorkspaceSlider("Raio interno", "${(draft.innerRatio * 100).roundToInt()}%",
                draft.innerRatio, 0.05f..0.95f, finished = ::apply) { draft = draft.copy(innerRatio = it) }
        }
    }
}

@Composable
internal fun BrushGeometrySettings(
    engine: EsenhoEngine,
    stroke: EditableStroke?,
    multiple: Boolean,
    onChanged: () -> Unit,
    onOpenJsDialog: () -> Unit,
    close: () -> Unit,
) {
    val ctrl = engine.strokeController
    val autoClose = LocalAutoClosePanels.current
    var edit by remember { mutableStateOf<StrokeSourceAdjustment?>(null) }
    var settings by remember { mutableStateOf(ctrl.drawSettings) }
    var join by remember { mutableStateOf(ctrl.continueStroke) }
    var radius by remember { mutableFloatStateOf(ctrl.joinRadius) }
    var hide by remember { mutableStateOf(ctrl.hideWhileDrawing) }
    var useAsDefault by remember { mutableStateOf(false) }
    var presetError by remember { mutableStateOf<String?>(null) }
    val session = edit
    var restore by remember(session) { mutableStateOf(false) }
    fun update(next: StrokeSourceSettings) {
        settings = next
        if (session == null) ctrl.drawSettings = next else session.update(next)
        onChanged()
    }
    DisposableEffect(ctrl) {
        onDispose {
            if (ctrl.adjustment != null) {
                ctrl.finishAdjustment(false)
                onChanged()
            }
        }
    }
    Column(
        Modifier.fillMaxWidth().semantics { contentDescription = "Parâmetros do traço" },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (session != null) {
            Surface(
                shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(session.stroke.name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${session.preview.nodes.size} nós · edição", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Surface(
                        onClick = { ctrl.finishAdjustment(false); if (autoClose) close(); onChanged() },
                        shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.height(26.dp),
                    ) {
                        Box(Modifier.padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                            Text("Cancelar", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Surface(
                        onClick = { ctrl.finishAdjustment(true, useAsDefault); if (autoClose) close(); onChanged() },
                        shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.height(26.dp),
                    ) {
                        Box(Modifier.padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                            Text("Confirmar", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
        if (session == null) {
            val target = ctrl.adjustableStroke()
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                StrokeBehaviorPresets(
                    ctrl = ctrl,
                    modifier = Modifier.weight(1f),
                    onError = { presetError = it },
                ) {
                    settings = ctrl.drawSettings
                    join = ctrl.continueStroke
                    radius = ctrl.joinRadius
                    onChanged()
                }
                if (target != null) {
                    val adjustLabel = if (target.stroke != null && target === engine.editableStrokeObjects.lastOrNull { it.stroke != null }) {
                        "Ajustar último traço"
                    } else {
                        "Ajustar pincelada selecionada"
                    }
                    Surface(
                        onClick = {
                            ctrl.beginAdjustment()?.let {
                                edit = it
                                settings = it.initial
                            }
                        },
                        shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        contentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.height(28.dp).semantics { contentDescription = adjustLabel },
                    ) {
                        Row(
                            Modifier.padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Default.Edit, null, Modifier.size(13.dp))
                            Text("Ajustar", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                    }
                }
            }
            if (presetError != null) {
                Text(presetError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
            }
        }
        StrokeSourcePreview(settings)
        key(session, stroke?.id, multiple) {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                StrokeDrawingControls(
                    settings = settings,
                    update = ::update,
                    inlineExtras = {
                        if (session == null) {
                            Spacer(Modifier.height(2.dp))
                            StrokeSegmentedRow(
                                items = listOf(false to "Novo traço", true to "Continuar"),
                                selected = join,
                            ) { next ->
                                join = next
                                ctrl.continueStroke = join
                                onChanged()
                            }
                            if (join) InlineWorkspaceSlider(
                                "Raio de união",
                                "${radius.roundToInt()} dp",
                                radius,
                                2f..48f,
                                finished = { ctrl.joinRadius = radius },
                            ) { radius = it }
                        }
                        StrokeOption("Fechar caminho", settings.closed, true) { update(settings.copy(closed = it)) }
                        if (session == null) StrokeOption("Ocultar nós ao pintar", hide, true) {
                            hide = it; ctrl.hideWhileDrawing = it; onChanged()
                        }
                    },
                ) {
                    if (session != null) {
                        if (session.canRestore) StrokeOption("Retomar gesto original", restore, true) {
                            restore = it
                            settings = if (it) session.originalSettings else session.initial
                            session.update(settings, it)
                            onChanged()
                        }
                        StrokeOption("Usar como padrão", useAsDefault, true) { useAsDefault = it }
                    }
                }
                if (session == null && stroke != null) {
                    HorizontalDivider()
                    StrokeModeControls(engine, stroke, multiple, onChanged, onOpenJsDialog)
                }
            }
        }
    }
}

@Composable
private fun StrokeObjectDynamics(
    engine: EsenhoEngine,
    stroke: EditableStroke,
    onChanged: () -> Unit,
) {
    val settings = stroke.stroke?.settings ?: StrokeSourceSettings(closed = stroke.closed)
    val dynamics = settings.dynamics
    var pressureMenu by remember(stroke.id) { mutableStateOf(false) }
    var profileMenu by remember(stroke.id) { mutableStateOf(false) }
    var fixed by remember(stroke.id, dynamics.fixed) { mutableFloatStateOf(dynamics.fixed) }
    fun update(next: StrokeInputDynamics) {
        if (stroke.locked) return
        val before = engine.beginStrokeUndoSnapshot()
        engine.updateStroke(stroke.id) { target ->
            val nextSettings = settings.copy(dynamics = next)
            target.stroke = target.stroke?.copy(settings = nextSettings) ?: run {
                val points = target.sampleContours(rawPressure = true).firstOrNull().orEmpty()
                val samples = StrokeSamples(points.mapIndexed { i, point ->
                    StrokeSample(point.first, point.second, point.third, i * 8L)
                })
                StrokeSource(samples, nextSettings, edited = true)
            }
        }
        engine.recordStrokeEdit(before)
        onChanged()
    }
    Text("Dinâmica desta pincelada", style = MaterialTheme.typography.labelMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box {
            WorkspaceBarSelector(dynamics.pressure.label, "Pressão desta pincelada") { pressureMenu = true }
            DropdownMenu(pressureMenu, { pressureMenu = false }) {
                StrokeInputPressure.entries.forEach { mode ->
                    DropdownMenuItem({ Text(mode.label) }, {
                        pressureMenu = false
                        update(dynamics.copy(pressure = mode))
                    }, enabled = !stroke.locked)
                }
            }
        }
        if (!stroke.closed) Box {
            WorkspaceBarSelector(dynamics.profile.label, "Perfil de largura desta pincelada") { profileMenu = true }
            DropdownMenu(profileMenu, { profileMenu = false }) {
                StrokeWidthCurve.entries.forEach { profile ->
                    DropdownMenuItem({ Text(profile.label) }, {
                        profileMenu = false
                        update(dynamics.copy(profile = profile))
                    }, enabled = !stroke.locked)
                }
            }
        }
    }
    if (dynamics.pressure == StrokeInputPressure.FIXED) {
        Text("Pressão fixa: ${(fixed * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall)
        WorkspaceSlider(fixed, { fixed = it }, Modifier.fillMaxWidth(), 0f..1f,
            onValueChangeFinished = { update(dynamics.copy(fixed = fixed)) }, enabled = !stroke.locked)
    }
}

@Composable
internal fun BrushInputPressureSettings(
    engine: EsenhoEngine,
    onChanged: () -> Unit,
) {
    val selected = engine.selectedStroke()
    if (selected != null) {
        StrokeObjectDynamics(engine, selected, onChanged)
        return
    }
    val ctrl = engine.strokeController
    var settings by remember { mutableStateOf(ctrl.drawSettings) }
    fun update(next: StrokeSourceSettings) {
        settings = next
        ctrl.drawSettings = next
        onChanged()
    }
    Column(
        Modifier.fillMaxWidth().semantics { contentDescription = "Parâmetros de pressão" }
            .heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        StrokeSourcePreview(settings)
        StrokeInputPressureControls(engine, settings, ::update, onChanged)
    }
}

/** Top-bar button opening the Grid, Rulers & Snap menu. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GridSnapButton(
    engine: EsenhoEngine,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    largeHandles: Boolean,
    onLargeHandlesChange: (Boolean) -> Unit,
    onChanged: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cfg = engine.strokeSnapConfig
    val active = cfg.showGrid || cfg.snapEnabled || engine.strokeSnapEnabled
    Box(modifier) {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
            tooltip = { PlainTooltip { Text("Configurar Grid e Snap") } },
            state = rememberTooltipState(),
        ) {
            IconButton(
                onClick = { onExpandedChange(!expanded) },
                modifier = Modifier
                    .size(WorkspaceStyle.ButtonSize)
                    .then(
                        if (active) {
                            Modifier.background(
                                MaterialTheme.colorScheme.primaryContainer,
                                RoundedCornerShape(WorkspaceStyle.ItemRadius),
                            )
                        } else {
                            Modifier
                        },
                    ),
            ) {
                Icon(
                    Icons.Default.GridOn,
                    "Configurar Grid e Snap",
                    Modifier.size(WorkspaceStyle.BarIconSize),
                    tint = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        AnchoredWorkspacePopup(
            expanded,
            { onExpandedChange(false) },
            modifier = Modifier.width(304.dp),
        ) {
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    "Grid & Snap",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                StrokeOption("Encaixar ao desenhar", engine.strokeSnapEnabled, true) {
                    engine.strokeSnapEnabled = it
                    engine.notifyEditableStrokesChanged()
                    onChanged()
                }
                StrokeOption("Nós e alças grandes", largeHandles, true) {
                    onLargeHandlesChange(it)
                    onChanged()
                }
                HorizontalDivider()
                StrokeOption("Mostrar Grid", cfg.showGrid, true) {
                    cfg.showGrid = it; engine.notifyStrokeOverlayChanged(); onChanged()
                }
                if (cfg.showGrid || cfg.snapToGrid) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CanvasGridType.entries.forEach { gt ->
                            WorkspaceChoiceChip(
                                selected = cfg.gridType == gt,
                                onClick = { cfg.gridType = gt; engine.notifyStrokeOverlayChanged(); onChanged() },
                                label = { Text(gt.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    LabeledWorkspaceSlider(
                        label = "Passo do Grid",
                        valueText = "${cfg.gridStep.roundToInt()}px",
                        value = cfg.gridStep,
                        valueRange = 8f..128f,
                        onValueChange = { cfg.gridStep = it.roundToInt().toFloat(); engine.notifyStrokeOverlayChanged(); onChanged() },
                    )
                    LabeledWorkspaceSlider(
                        label = "Subdivisões",
                        valueText = "${cfg.gridSubdivisions}x",
                        value = cfg.gridSubdivisions.toFloat(),
                        valueRange = 1f..4f,
                        onValueChange = {
                            cfg.gridSubdivisions = it.roundToInt().coerceIn(1, 4)
                            engine.notifyStrokeOverlayChanged()
                            onChanged()
                        },
                    )
                }
                HorizontalDivider()
                StrokeOption("Encaixar ao editar", cfg.snapEnabled, true) {
                    cfg.snapEnabled = it; engine.notifyStrokeOverlayChanged(); onChanged()
                }
                if (cfg.snapEnabled) {
                    StrokeOption("Snap no Grid", cfg.snapToGrid, true) {
                        cfg.snapToGrid = it; engine.notifyStrokeOverlayChanged(); onChanged()
                    }
                    StrokeOption("Snap Bordas/Centro", cfg.snapToCanvasBounds, true) {
                        cfg.snapToCanvasBounds = it; engine.notifyStrokeOverlayChanged(); onChanged()
                    }
                    StrokeOption("Alinhar ao conteúdo", cfg.snapToSmartStrokes, true) {
                        cfg.snapToSmartStrokes = it; engine.notifyStrokeOverlayChanged(); onChanged()
                    }
                    StrokeOption("Snap Angular (15°)", cfg.snapAngle, true) {
                        cfg.snapAngle = it; engine.notifyStrokeOverlayChanged(); onChanged()
                    }
                    LabeledWorkspaceSlider(
                        label = "Tolerância",
                        valueText = "${cfg.snapToleranceDp.roundToInt()}dp",
                        value = cfg.snapToleranceDp,
                        valueRange = 4f..24f,
                        onValueChange = { cfg.snapToleranceDp = it.roundToInt().toFloat(); engine.notifyStrokeOverlayChanged(); onChanged() },
                    )
                }
            }
        }
    }
}

@Composable
internal fun SelectionAppearanceSettings(
    engine: EsenhoEngine,
    stroke: EditableStroke,
    onChanged: () -> Unit,
) {
    if (engine.selectedEditableStrokes().size > 1) {
        StrokeSelectionAppearance(engine, onChanged)
        return
    }
    var patternMenu by remember { mutableStateOf(false) }
    var filterMenu by remember { mutableStateOf(false) }
    var booleanMenu by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            "Pincelada: ${stroke.name}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        StrokeShapeParameters(engine, stroke, onChanged)
        StrokeObjectDynamics(engine, stroke, onChanged)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            StrokeOperation.entries.forEach { mode ->
                WorkspaceChoiceChip(
                    selected = stroke.applyMode == mode,
                    enabled = !stroke.locked && (mode == StrokeOperation.STROKE || stroke.closed),
                    onClick = { engine.setStrokePaint(stroke, mode = mode); onChanged() },
                    label = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                strokeApplyModeIcon(mode),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(mode.label, style = MaterialTheme.typography.labelSmall)
                        }
                    },
                )
            }
        }
        when (stroke.applyMode) {
            StrokeOperation.STROKE, StrokeOperation.SOLID_FILL -> StrokeAppearanceControls(engine, stroke, onChanged)
            StrokeOperation.BRUSH_FILL -> {
                Box {
                    WorkspaceBarSelector(stroke.fillConfig.pattern.label, "Padrão de preenchimento") {
                        if (!stroke.locked) patternMenu = true
                    }
                    DropdownMenu(expanded = patternMenu, onDismissRequest = { patternMenu = false }) {
                        BrushFillPattern.entries.forEach { pat ->
                            DropdownMenuItem(
                                text = { Text(pat.label) },
                                onClick = {
                                    patternMenu = false
                                    engine.setStrokePaint(stroke, fill = stroke.fillConfig.copy(pattern = pat))
                                    onChanged()
                                },
                            )
                        }
                    }
                }
                StrokeHatchControls(engine, stroke, onChanged)
                StrokeAppearanceControls(engine, stroke, onChanged)
            }
            StrokeOperation.LENS_FILTER -> {
                val activeFilter = engine.filterCatalog.firstOrNull { it.id == stroke.lensConfig.filterId } ?: engine.filterCatalog.firstOrNull()
                Box {
                    WorkspaceBarSelector(activeFilter?.title ?: stroke.lensConfig.filterId, "Filtro da lente") { filterMenu = true }
                    DropdownMenu(expanded = filterMenu, onDismissRequest = { filterMenu = false }) {
                        engine.filterCatalog.take(30).forEach { f ->
                            DropdownMenuItem(
                                text = { Text(f.title) },
                                onClick = {
                                    filterMenu = false
                                    engine.editStroke(stroke.id) { it.lensConfig = it.lensConfig.copy(filterId = f.id) }
                                    onChanged()
                                },
                            )
                        }
                    }
                }
                StrokeLensParameters(engine, stroke, onChanged)
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val isBooleanEligible: (EditableStroke) -> Boolean = { g ->
                g.visible && g.contours().all { c -> c.closed && c.nodes.size >= 3 }
            }
            val otherClosed = if (isBooleanEligible(stroke)) {
                engine.editableStrokeObjects.firstOrNull { it.id != stroke.id && isBooleanEligible(it) }
            } else null
            if (otherClosed != null) {
                Box {
                    WorkspaceBarSelector("Booleana", "Operação booleana") { booleanMenu = true }
                    DropdownMenu(expanded = booleanMenu, onDismissRequest = { booleanMenu = false }) {
                        StrokeBooleanOp.entries.forEach { op ->
                            DropdownMenuItem(
                                text = { Text(op.label) },
                                onClick = {
                                    booleanMenu = false
                                    engine.combineEditableStrokes(listOf(stroke.id, otherClosed.id), op)
                                    onChanged()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Gesture and pressure are brush dynamics, available for every brush engine. */
@Composable
internal fun BrushGestureOptions(engine: EsenhoEngine, onChanged: () -> Unit) {
    var geometry by remember { mutableStateOf(false) }
    var pressure by remember { mutableStateOf(false) }
    var patternCode by remember { mutableStateOf(false) }
    val autoClose = LocalAutoClosePanels.current
    if (patternCode) engine.selectedStroke()?.let { selected ->
        StrokeJsPatternDialog(engine, selected, onChanged) { patternCode = false }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box {
            TextButton({ geometry = !geometry; if (autoClose) pressure = false }) {
                Text("Parâmetros do traço", style = MaterialTheme.typography.labelSmall)
            }
            AnchoredWorkspacePopup(geometry, { geometry = false }, modifier = Modifier.width(304.dp).heightIn(max = 480.dp)) {
                if (engine.strokeController.tool == StrokeTool.REFINE) BrushRefineSettings(engine, onChanged)
                else BrushGeometrySettings(engine, engine.selectedStroke(), engine.selectedEditableStrokes().size > 1,
                    onChanged, { patternCode = true }, { geometry = false })
            }
        }
        Box {
            TextButton({ pressure = !pressure; if (autoClose) geometry = false }) {
                Text("Parâmetros de pressão", style = MaterialTheme.typography.labelSmall)
            }
            AnchoredWorkspacePopup(pressure, { pressure = false }, modifier = Modifier.width(304.dp).heightIn(max = 480.dp)) {
                BrushInputPressureSettings(engine, onChanged)
            }
        }
    }
}
