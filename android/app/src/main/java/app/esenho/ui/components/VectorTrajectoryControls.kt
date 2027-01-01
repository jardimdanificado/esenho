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

private val ClosePathIcon: ImageVector by lazy {
    ImageVector.Builder("ClosePath", 24.dp, 24.dp, 24f, 24f).apply {
        val stroke = SolidColor(Color.White)
        listOf(
            "M6 17L12 6L18 17Z",
            "M10.5 4.5h3v3h-3z",
            "M4.5 15.5h3v3h-3z",
            "M16.5 15.5h3v3h-3z",
        ).forEach { p ->
            addPath(
                pathData = addPathNodes(p),
                stroke = stroke,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()
}

private val ContinuePathIcon: ImageVector by lazy {
    ImageVector.Builder("ContinuePath", 24.dp, 24.dp, 24f, 24f).apply {
        val stroke = SolidColor(Color.White)
        listOf(
            "M4 17C5.5 11.5 9 9 13 9",
            "M2.5 15.5h3v3h-3z",
            "M11.5 7.5h3v3h-3z",
            "M16.5 9h5",
            "M19 6.5v5",
        ).forEach { p ->
            addPath(
                pathData = addPathNodes(p),
                stroke = stroke,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()
}

private val ApplyTrajectoryIcon: ImageVector by lazy {
    ImageVector.Builder("ApplyTrajectory", 24.dp, 24.dp, 24f, 24f).apply {
        val stroke = SolidColor(Color.White)
        listOf(
            "M6 4h12v6H6z",
            "M12 10v6",
            "M9.5 13.5L12 16l2.5-2.5",
            "M4 19h16",
        ).forEach { p ->
            addPath(
                pathData = addPathNodes(p),
                stroke = stroke,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()
}

private val TrajectoryToSelectionIcon: ImageVector by lazy {
    ImageVector.Builder("TrajectoryToSelection", 24.dp, 24.dp, 24f, 24f).apply {
        val white = SolidColor(Color.White)
        addPath(
            pathData = addPathNodes("M8 8h8v8H8z"),
            fill = white,
            fillAlpha = 0.28f,
        )
        listOf(
            "M4 7.5V5.5A1.5 1.5 0 0 1 5.5 4H7.5",
            "M10.5 4H13.5",
            "M16.5 4H18.5A1.5 1.5 0 0 1 20 5.5V7.5",
            "M20 10.5V13.5",
            "M20 16.5V18.5A1.5 1.5 0 0 1 18.5 20H16.5",
            "M13.5 20H10.5",
            "M7.5 20H5.5A1.5 1.5 0 0 1 4 18.5V16.5",
            "M4 13.5V10.5",
        ).forEach { p ->
            addPath(
                pathData = addPathNodes(p),
                stroke = white,
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()
}

private val TrajectoryNodeIcon: ImageVector by lazy {
    ImageVector.Builder("TrajectoryNode", 24.dp, 24.dp, 24f, 24f).apply {
        val stroke = SolidColor(Color.White)
        listOf(
            "M4 18Q7 11.5 12 11.5Q17 11.5 20 18",
            "M9.5 6.5h5v5h-5Z",
            "M5 9h4.5",
            "M14.5 9H19",
            "M3 9a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
            "M19 9a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
        ).forEach { p ->
            addPath(
                pathData = addPathNodes(p),
                stroke = stroke,
                strokeLineWidth = 1.75f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()
}

/** Established Material chart icon for the stroke-settings popup. */
private val TrajectoryStrokeSettingsIcon: ImageVector = Icons.AutoMirrored.Filled.ShowChart

/** Established Material line-weight icon for the pressure-settings popup. */
private val TrajectoryPressureSettingsIcon: ImageVector = Icons.Default.LineWeight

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
private fun TrajectoryOption(label: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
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
private fun <T> TrajectorySegmentedRow(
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
private fun TrajectorySectionHeader(title: String, expanded: Boolean, onClick: () -> Unit) {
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
private fun TrajectoryAdvanced(content: @Composable ColumnScope.() -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    TrajectorySectionHeader("Avançados", expanded) { expanded = !expanded }
    if (expanded) Column(Modifier.fillMaxWidth().padding(start = 6.dp), content = content)
}

@Composable
private fun TrajectoryHatchControls(engine: EsenhoEngine, trajectory: VectorTrajectoryObject, onChanged: () -> Unit) {
    val config = trajectory.fillConfig
    fun update(next: VectorTrajectoryFillConfig) {
        engine.setTrajectoryPaint(trajectory, fill = next)
        onChanged()
    }
    @Composable
    fun parameter(label: String, initial: Float, range: ClosedFloatingPointRange<Float>, unit: String,
        commit: (Float) -> VectorTrajectoryFillConfig) {
        key(trajectory.id, config, label) {
            var value by remember { mutableFloatStateOf(initial) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
                Text("${value.roundToInt()}$unit", style = MaterialTheme.typography.labelSmall)
            }
            WorkspaceSlider(value, { value = it }, Modifier.fillMaxWidth(), range,
                onValueChangeFinished = { update(commit(value)) }, enabled = !trajectory.locked)
        }
    }
    if (config.pattern == BrushFillPattern.CUSTOM_WASM) {
        val context = LocalContext.current
        val wasmLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Não foi possível ler o arquivo")
                    if (bytes.isEmpty() || bytes.size > VectorTrajectoryWasmPattern.MAX_WASM_BYTES) {
                        error("Módulo WASM vazio ou grande demais")
                    }
                    val info = VectorTrajectoryWasmPattern.inspect(bytes)
                    if (info.has("error")) error(info.getString("error"))
                    val name = info.optString("title").takeIf { it.isNotBlank() }
                        ?: info.optString("id").takeIf { it.isNotBlank() }
                        ?: uri.toString().substringAfterLast('/').substringBefore('?').ifBlank { "pattern.wasm" }
                    update(config.copy(
                        pattern = BrushFillPattern.CUSTOM_WASM,
                        customWasmBase64 = VectorTrajectoryWasmPattern.encodeBase64(bytes),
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
            TextButton(enabled = !trajectory.locked, onClick = { wasmLauncher.launch(arrayOf("application/wasm", "application/octet-stream", "*/*")) }) {
                Text("Carregar .wasm", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
    parameter("Espaçamento", config.spacing, 4f..60f, " px") { config.copy(spacing = it) }
    parameter("Ângulo", config.angleDeg, 0f..180f, "°") { config.copy(angleDeg = it) }
    parameter("Variação", config.jitter * 100, 0f..100f, "%") { config.copy(jitter = it / 100f) }
    TrajectoryOption("Recortar a pintura na trajetória", config.autoClip, !trajectory.locked) { update(config.copy(autoClip = it)) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Semente ${config.seed}", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
        TextButton(enabled = !trajectory.locked, onClick = { update(config.copy(seed = kotlin.random.Random.nextInt(1000000))) }) {
            Text("Sortear", style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
internal fun TrajectoryQuickActionItems(engine: EsenhoEngine, trajectory: VectorTrajectoryObject, close: () -> Unit, onChanged: () -> Unit) {
    val ctrl = engine.vectorTrajectoryController
    fun act(action: () -> Unit) { close(); action(); onChanged() }
    DropdownMenuItem(text = { Text("Repetir simplificação") }, leadingIcon = { Icon(Icons.Default.Replay, null) },
        enabled = ctrl.canRepeatSimplification, onClick = { act { ctrl.repeatSimplification() } })
    HorizontalDivider()
    DropdownMenuItem(text = { Text(if (trajectory.geometryLocked) "Desbloquear geometria" else "Bloquear geometria") },
        leadingIcon = { Icon(if (trajectory.geometryLocked) Icons.Default.LockOpen else Icons.Default.Lock, null) },
        enabled = !trajectory.locked, onClick = { act { engine.toggleVectorTrajectoryGeometryLocked(trajectory.id) } })
    DropdownMenuItem(text = { Text(if (trajectory.locked) "Desbloquear trajetória" else "Bloquear trajetória") },
        onClick = { act { engine.toggleVectorTrajectoryLocked(trajectory.id) } })
    HorizontalDivider()
}

@Composable
private fun TrajectoryAppearanceControls(engine: EsenhoEngine, trajectory: VectorTrajectoryObject, onChanged: () -> Unit) {
    val statusText = when {
        trajectory.locked -> "Bloqueada"
        trajectory.applyMode == VectorTrajectoryApplyMode.SOLID_FILL ->
            "Usa a cor e a opacidade atuais do editor ao aplicar."
        else -> "Usa o pincel, a cor e a ferramenta atuais do editor ao aplicar."
    }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.size(14.dp).background(Color(engine.currentColor), CircleShape),
        )
        Text(statusText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun previewRawSamples(closed: Boolean): TrajectorySamples {
    val count = 33
    val points = ArrayList<TrajectorySample>(count)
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
        points.add(TrajectorySample(x, y, pressure, ms))
    }
    return TrajectorySamples(points)
}

private fun sampleFittedCurve(nodes: List<VectorTrajectoryNode>, closed: Boolean): List<Offset> {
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
private fun TrajectoryStrokePreview(settings: TrajectoryStrokeSettings, modifier: Modifier = Modifier) {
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
                TrajectorySample(fittedPts[i].x, fittedPts[i].y, pressure, ms)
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
private fun TrajectoryProfilePicker(
    selectedProfile: TrajectoryProfile,
    onSelect: (TrajectoryProfile) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text("Perfil de espessura", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TrajectoryProfile.entries.chunked(3).forEach { row ->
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
                                val dynamics = TrajectoryDynamics(profile = profile)
                                val path = Path()
                                for (i in 0..steps) {
                                    val t = i.toFloat() / steps
                                    val w = if (profile == TrajectoryProfile.NATURAL) {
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
                                    val w = if (profile == TrajectoryProfile.NATURAL) {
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
private fun TrajectoryPressureControls(
    engine: EsenhoEngine,
    settings: TrajectoryStrokeSettings,
    update: (TrajectoryStrokeSettings) -> Unit,
    onChanged: () -> Unit,
) {
    val ctrl = engine.vectorTrajectoryController
    val latest by rememberUpdatedState(settings)
    val change by rememberUpdatedState(update)
    val d = settings.dynamics
    fun adjust(set: TrajectoryDynamics.() -> TrajectoryDynamics) = change(latest.copy(dynamics = latest.dynamics.set()))
    @Composable
    fun percent(label: String, value: Float, set: TrajectoryDynamics.(Float) -> TrajectoryDynamics) {
        InlineWorkspaceSlider(label, "${(value * 100).roundToInt()}%", value, 0f..1f) { adjust { set(it) } }
    }
    TrajectoryOption("Inverter direção", ctrl.applyReversed, true) {
        ctrl.applyReversed = it
        onChanged()
    }
    TrajectoryOption("Escalar espessura", ctrl.applyScaleWidth, true) {
        ctrl.applyScaleWidth = it
        onChanged()
    }
    HorizontalDivider()
    TrajectorySegmentedRow(
        items = TrajectoryPressure.entries.map { it to it.label },
        selected = d.pressure,
    ) { mode -> adjust { copy(pressure = mode) } }
    if (d.pressure == TrajectoryPressure.FIXED) percent("Pressão fixa", d.fixed) { copy(fixed = it) }
    else percent("Suavizar pressão", d.smoothing) { copy(smoothing = it) }
    if (!settings.closed) {
        TrajectoryProfilePicker(d.profile) { profile -> adjust { copy(profile = profile) } }
        var endsExpanded by remember { mutableStateOf(false) }
        TrajectorySectionHeader("Extremidades", endsExpanded) { endsExpanded = !endsExpanded }
        if (endsExpanded) Column(Modifier.fillMaxWidth().padding(start = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            TrajectoryEndControls(settings, update)
        }
    }
    TrajectoryAdvanced {
        percent("Mínimo", d.minimum) { copy(minimum = it.coerceAtMost(maximum)) }
        percent("Máximo", d.maximum) { copy(maximum = it.coerceAtLeast(minimum)) }
        percent("Influência", d.influence) { copy(influence = it) }
        TrajectoryOption("Inverter pressão", d.inverted, true) { adjust { copy(inverted = it) } }
    }
}

@Composable
private fun TrajectoryEndControls(settings: TrajectoryStrokeSettings, update: (TrajectoryStrokeSettings) -> Unit) {
    val latest by rememberUpdatedState(settings)
    val change by rememberUpdatedState(update)
    val d = settings.dynamics
    @Composable
    fun percent(label: String, value: Float, set: TrajectoryDynamics.(Float) -> TrajectoryDynamics) {
        InlineWorkspaceSlider(label, "${(value * 100).roundToInt()}%", value, 0f..1f) {
            change(latest.copy(dynamics = latest.dynamics.set(it)))
        }
    }
    percent("Comprimento inicial", d.startLength) { copy(startLength = it) }
    percent("Comprimento final", d.endLength) { copy(endLength = it) }
    TrajectoryOption("Corrigir extremidades", settings.correctEnds, true) { update(settings.copy(correctEnds = it)) }
    if (d.startLength > 0f || d.endLength > 0f) TrajectoryAdvanced {
        if (d.startLength > 0f) percent("Afinamento inicial", d.startAmount) { copy(startAmount = it) }
        if (d.endLength > 0f) percent("Afinamento final", d.endAmount) { copy(endAmount = it) }
    }
}

@Composable
private fun TrajectoryDrawingControls(
    settings: TrajectoryStrokeSettings,
    update: (TrajectoryStrokeSettings) -> Unit,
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
        set: TrajectoryStrokeSettings.(Float) -> TrajectoryStrokeSettings,
    ) {
        val displayed = if (relativePercent) (value * 100 / max).roundToInt() else (value * 100).roundToInt()
        InlineWorkspaceSlider(label, "$displayed%", value, 0f..max) { change(latest.set(it)) }
    }
    amount("Estabilizador", settings.stabilization, .95f, relativePercent = false) { copy(stabilization = it) }
    amount("Suavização final", settings.smoothing) { copy(smoothing = it) }
    amount("Simplificação", settings.simplification) { copy(simplification = it) }
    inlineExtras()
    TrajectoryAdvanced {
        amount("Tensão", settings.tension, .35f) { copy(tension = it) }
        TrajectoryOption("Amostragem adaptativa", settings.adaptive, true) { update(settings.copy(adaptive = it)) }
        TrajectoryOption("Preservar cantos", settings.preserveCorners, true) { update(settings.copy(preserveCorners = it)) }
        TrajectoryOption("Espaçamento manual", settings.manualSpacing, true) { update(settings.copy(manualSpacing = it)) }
        if (settings.manualSpacing) {
            InlineWorkspaceSlider("Distância entre nós", "${settings.spacing.roundToInt()} px", settings.spacing, 4f..250f) {
                change(latest.copy(spacing = it))
            }
        }
        advanced()
    }
}

@Composable
private fun TrajectoryRefinePopup(engine: EsenhoEngine, onChanged: () -> Unit) {
    val ctrl = engine.vectorTrajectoryController
    var settings by remember { mutableStateOf(ctrl.refineSettings) }
    fun update(next: TrajectoryRefineSettings) {
        settings = next
        ctrl.refineSettings = next
        onChanged()
    }
    Column(Modifier.fillMaxWidth()) {
        Text("Refino local", style = MaterialTheme.typography.titleSmall)
        TrajectoryRefineMode.entries.chunked(2).forEach { modes ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                modes.forEach { mode ->
                    WorkspaceChoiceChip(settings.mode == mode, { update(settings.copy(mode = mode)) },
                        { Text(mode.label, style = MaterialTheme.typography.labelMedium) })
                }
            }
        }
        LabeledWorkspaceSlider(if (settings.mode == TrajectoryRefineMode.REDRAW || settings.mode.editsTopology) "Encaixe" else "Raio",
            "${settings.radius.roundToInt()} dp", settings.radius, 8f..160f) {
            update(settings.copy(radius = it))
        }
        if (settings.mode == TrajectoryRefineMode.REDRAW || settings.mode.editsTopology) {
            Text(when (settings.mode) {
                TrajectoryRefineMode.CUT -> "Arraste entre dois pontos da trajetória e confirme o corte na barra. Em contornos fechados, será removido o menor trecho."
                TrajectoryRefineMode.JOIN -> "Selecione um ou dois traços abertos. Arraste de uma ponta à outra, confira a aparência e confirme na barra."
                else -> "Comece e termine sobre um traço aberto. Confira o trecho destacado e confirme na barra."
            },
                style = MaterialTheme.typography.bodySmall)
        } else {
            LabeledWorkspaceSlider("Intensidade", "${(settings.strength * 100).roundToInt()}%", settings.strength, 0f..1f) {
                update(settings.copy(strength = it))
            }
            key(settings.mode) {
                TrajectoryAdvanced {
                    LabeledWorkspaceSlider("Influência da pressão", "${(settings.pressureInfluence * 100).roundToInt()}%",
                        settings.pressureInfluence, 0f..1f) { update(settings.copy(pressureInfluence = it)) }
                    if (!settings.mode.editsWidth) {
                        TrajectoryOption("Proteger cantos", settings.protectCorners, true) { update(settings.copy(protectCorners = it)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrajectoryModeControls(
    engine: EsenhoEngine,
    trajectory: VectorTrajectoryObject?,
    multiple: Boolean,
    onChanged: () -> Unit,
    onOpenJsDialog: () -> Unit,
) {
    if (trajectory == null) return
    if (multiple) {
        TrajectorySelectionAppearance(engine, onChanged)
        return
    }
    TrajectoryShapeParameters(engine, trajectory, onChanged)
    var subMenu by remember { mutableStateOf(false) }
    when (trajectory.applyMode) {
        VectorTrajectoryApplyMode.BRUSH_FILL -> {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Padrão", style = MaterialTheme.typography.labelMedium)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box {
                        CompactPillSelector(trajectory.fillConfig.pattern.label, "Padrão de preenchimento") { subMenu = true }
                        DropdownMenu(subMenu, { subMenu = false }) {
                            BrushFillPattern.entries.forEach { pat ->
                                DropdownMenuItem(
                                    enabled = !trajectory.locked,
                                    text = { Text(pat.label) },
                                    trailingIcon = if (trajectory.fillConfig.pattern == pat) {
                                        { Icon(Icons.Default.Check, null) }
                                    } else null,
                                    onClick = {
                                        subMenu = false
                                        if (pat == BrushFillPattern.CUSTOM_JS) onOpenJsDialog()
                                        else engine.setTrajectoryPaint(trajectory, fill = trajectory.fillConfig.copy(pattern = pat))
                                        onChanged()
                                    },
                                )
                            }
                        }
                    }
                    if (trajectory.fillConfig.pattern == BrushFillPattern.CUSTOM_JS) {
                        IconButton(
                            onClick = onOpenJsDialog,
                            modifier = Modifier.size(WorkspaceStyle.ButtonSize),
                        ) {
                            Icon(Icons.Default.Code, "Editar cálculo JS", Modifier.size(WorkspaceStyle.BarIconSize))
                        }
                    }
                }
            }
            TrajectoryHatchControls(engine, trajectory, onChanged)
            TrajectoryAppearanceControls(engine, trajectory, onChanged)
        }
        VectorTrajectoryApplyMode.LENS_FILTER -> {
            val activeFilter = engine.filterCatalog.firstOrNull { it.id == trajectory.lensConfig.filterId }
                ?: engine.filterCatalog.firstOrNull()
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Filtro", style = MaterialTheme.typography.labelMedium)
                Box {
                    CompactPillSelector(activeFilter?.title ?: trajectory.lensConfig.filterId, "Filtro da lente") { subMenu = true }
                    DropdownMenu(subMenu, { subMenu = false }) {
                        engine.filterCatalog.take(30).forEach { f ->
                            DropdownMenuItem(
                                text = { Text(f.title) },
                                trailingIcon = if (trajectory.lensConfig.filterId == f.id) {
                                    { Icon(Icons.Default.Check, null) }
                                } else null,
                                onClick = {
                                    subMenu = false
                                    engine.updateVectorTrajectory(trajectory.id) {
                                        it.lensConfig = it.lensConfig.copy(filterId = f.id)
                                    }
                                    onChanged()
                                },
                            )
                        }
                    }
                }
            }
            TrajectoryLensParameters(engine, trajectory, onChanged)
        }
        VectorTrajectoryApplyMode.STROKE, VectorTrajectoryApplyMode.SOLID_FILL -> {
            TrajectoryAppearanceControls(engine, trajectory, onChanged)
        }
    }
}

/** Filter parameters follow their catalog ranges and commit once when released. */
@Composable
private fun TrajectoryLensParameters(engine: EsenhoEngine, trajectory: VectorTrajectoryObject, onChanged: () -> Unit) {
    val config = trajectory.lensConfig
    val filter = engine.filterCatalog.firstOrNull { it.id == config.filterId } ?: return
    var first by remember(trajectory.id, config) { mutableIntStateOf(config.param1) }
    var second by remember(trajectory.id, config) { mutableIntStateOf(config.param2) }
    fun apply() {
        if (!trajectory.locked && (first != config.param1 || second != config.param2)) {
            engine.updateVectorTrajectory(trajectory.id) { it.lensConfig = config.copy(param1 = first, param2 = second) }
            onChanged()
        }
    }
    if (!trajectory.locked) filter.params.take(2).forEachIndexed { index, parameter ->
        val value = if (index == 0) first else second
        LabeledWorkspaceSlider(parameter.name, "$value ${parameter.unit}",
            value.coerceIn(parameter.min, parameter.max).toFloat(), parameter.min.toFloat()..parameter.max.toFloat(),
            finished = ::apply) { if (index == 0) first = it.roundToInt() else second = it.roundToInt() }
    }
}

/** Retained geometric parameters; a completed slider gesture is one object edit. */
@Composable
internal fun TrajectoryShapeParameters(
    engine: EsenhoEngine,
    trajectory: VectorTrajectoryObject,
    onChanged: () -> Unit,
) {
    val shape = trajectory.shapeConfig ?: return
    var draft by remember(trajectory.id, shape) { mutableStateOf(shape) }
    fun apply() {
        if (draft != shape && !trajectory.locked && !trajectory.geometryLocked) {
            engine.updateVectorTrajectory(trajectory.id) { it.updateShape(draft) }
            onChanged()
        }
    }
    Text("Parâmetros da forma", style = MaterialTheme.typography.labelMedium)
    if (!trajectory.locked && !trajectory.geometryLocked) {
        LabeledWorkspaceSlider("Largura", "${draft.width.roundToInt()} px", draft.width,
            1f..maxOf(4096f, shape.width), finished = ::apply) { draft = draft.copy(width = it) }
        LabeledWorkspaceSlider("Altura", "${draft.height.roundToInt()} px", draft.height,
            1f..maxOf(4096f, shape.height), finished = ::apply) { draft = draft.copy(height = it) }
        if (shape.kind == TrajectoryShapeKind.POLYGON || shape.kind == TrajectoryShapeKind.STAR) {
            LabeledWorkspaceSlider(if (shape.kind == TrajectoryShapeKind.STAR) "Pontas" else "Lados",
                "${draft.sides}", draft.sides.toFloat(), 3f..24f, finished = ::apply) {
                draft = draft.copy(sides = it.roundToInt())
            }
        }
        if (shape.kind == TrajectoryShapeKind.STAR) {
            LabeledWorkspaceSlider("Raio interno", "${(draft.innerRatio * 100).roundToInt()}%",
                draft.innerRatio, 0.05f..0.95f, finished = ::apply) { draft = draft.copy(innerRatio = it) }
        }
    }
}

@Composable
private fun TrajectoryStrokePopup(
    engine: EsenhoEngine,
    trajectory: VectorTrajectoryObject?,
    multiple: Boolean,
    onChanged: () -> Unit,
    onOpenJsDialog: () -> Unit,
    close: () -> Unit,
) {
    val ctrl = engine.vectorTrajectoryController
    val autoClose = LocalAutoClosePanels.current
    var edit by remember { mutableStateOf<TrajectoryStrokeAdjustment?>(null) }
    var settings by remember { mutableStateOf(ctrl.drawSettings) }
    var join by remember { mutableStateOf(ctrl.continueStroke) }
    var radius by remember { mutableFloatStateOf(ctrl.joinRadius) }
    var hide by remember { mutableStateOf(ctrl.hideWhileDrawing) }
    var useAsDefault by remember { mutableStateOf(false) }
    var presetError by remember { mutableStateOf<String?>(null) }
    val session = edit
    var restore by remember(session) { mutableStateOf(false) }
    fun update(next: TrajectoryStrokeSettings) {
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
                        Text(session.trajectory.name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            val target = ctrl.adjustableTrajectory()
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TrajectoryBehaviorPresets(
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
                    val adjustLabel = if (target.stroke != null && target === engine.vectorTrajectories.lastOrNull { it.stroke != null }) {
                        "Ajustar último traço"
                    } else {
                        "Ajustar trajetória selecionada"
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
        TrajectoryStrokePreview(settings)
        key(session, trajectory?.id, multiple) {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TrajectoryDrawingControls(
                    settings = settings,
                    update = ::update,
                    inlineExtras = {
                        if (session == null) {
                            Spacer(Modifier.height(2.dp))
                            TrajectorySegmentedRow(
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
                        TrajectoryOption("Fechar caminho", settings.closed, true) { update(settings.copy(closed = it)) }
                        if (session == null) TrajectoryOption("Ocultar trajetórias ao pintar", hide, true) {
                            hide = it; ctrl.hideWhileDrawing = it; onChanged()
                        }
                    },
                ) {
                    if (session != null) {
                        if (session.canRestore) TrajectoryOption("Retomar gesto original", restore, true) {
                            restore = it
                            settings = if (it) session.originalSettings else session.initial
                            session.update(settings, it)
                            onChanged()
                        }
                        TrajectoryOption("Usar como padrão", useAsDefault, true) { useAsDefault = it }
                    }
                }
                if (session == null && trajectory != null) {
                    HorizontalDivider()
                    TrajectoryModeControls(engine, trajectory, multiple, onChanged, onOpenJsDialog)
                }
            }
        }
    }
}

@Composable
private fun TrajectoryPressurePopup(
    engine: EsenhoEngine,
    onChanged: () -> Unit,
) {
    val ctrl = engine.vectorTrajectoryController
    var settings by remember { mutableStateOf(ctrl.drawSettings) }
    fun update(next: TrajectoryStrokeSettings) {
        settings = next
        ctrl.drawSettings = next
        onChanged()
    }
    Column(
        Modifier.fillMaxWidth().semantics { contentDescription = "Parâmetros de pressão" }
            .heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        TrajectoryStrokePreview(settings)
        TrajectoryPressureControls(engine, settings, ::update, onChanged)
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
    val cfg = engine.trajectorySnapConfig
    val active = cfg.showGrid || cfg.snapEnabled || engine.vectorTrajectorySnapEnabled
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
                TrajectoryOption("Snap nas trajetórias", engine.vectorTrajectorySnapEnabled, true) {
                    engine.vectorTrajectorySnapEnabled = it
                    engine.notifyVectorTrajectoriesChanged()
                    onChanged()
                }
                TrajectoryOption("Nós e alças grandes", largeHandles, true) {
                    onLargeHandlesChange(it)
                    onChanged()
                }
                HorizontalDivider()
                TrajectoryOption("Mostrar Grid", cfg.showGrid, true) {
                    cfg.showGrid = it; engine.notifyTrajectoryOverlayChanged(); onChanged()
                }
                if (cfg.showGrid || cfg.snapToGrid) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CanvasGridType.entries.forEach { gt ->
                            WorkspaceChoiceChip(
                                selected = cfg.gridType == gt,
                                onClick = { cfg.gridType = gt; engine.notifyTrajectoryOverlayChanged(); onChanged() },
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
                        onValueChange = { cfg.gridStep = it.roundToInt().toFloat(); engine.notifyTrajectoryOverlayChanged(); onChanged() },
                    )
                    LabeledWorkspaceSlider(
                        label = "Subdivisões",
                        valueText = "${cfg.gridSubdivisions}x",
                        value = cfg.gridSubdivisions.toFloat(),
                        valueRange = 1f..4f,
                        onValueChange = {
                            cfg.gridSubdivisions = it.roundToInt().coerceIn(1, 4)
                            engine.notifyTrajectoryOverlayChanged()
                            onChanged()
                        },
                    )
                }
                HorizontalDivider()
                TrajectoryOption("Snap de Edição", cfg.snapEnabled, true) {
                    cfg.snapEnabled = it; engine.notifyTrajectoryOverlayChanged(); onChanged()
                }
                if (cfg.snapEnabled) {
                    TrajectoryOption("Snap no Grid", cfg.snapToGrid, true) {
                        cfg.snapToGrid = it; engine.notifyTrajectoryOverlayChanged(); onChanged()
                    }
                    TrajectoryOption("Snap Bordas/Centro", cfg.snapToCanvasBounds, true) {
                        cfg.snapToCanvasBounds = it; engine.notifyTrajectoryOverlayChanged(); onChanged()
                    }
                    TrajectoryOption("Smart Trajectories (outras trajetórias)", cfg.snapToSmartTrajectories, true) {
                        cfg.snapToSmartTrajectories = it; engine.notifyTrajectoryOverlayChanged(); onChanged()
                    }
                    TrajectoryOption("Snap Angular (15°)", cfg.snapAngle, true) {
                        cfg.snapAngle = it; engine.notifyTrajectoryOverlayChanged(); onChanged()
                    }
                    LabeledWorkspaceSlider(
                        label = "Tolerância",
                        valueText = "${cfg.snapToleranceDp.roundToInt()}dp",
                        value = cfg.snapToleranceDp,
                        valueRange = 4f..24f,
                        onValueChange = { cfg.snapToleranceDp = it.roundToInt().toFloat(); engine.notifyTrajectoryOverlayChanged(); onChanged() },
                    )
                }
            }
        }
    }
}

/** Unified single-row trajectory management and properties bar with pinned overflow actions. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VectorTrajectoryCompactBar(
    engine: EsenhoEngine,
    trajectory: VectorTrajectoryObject?,
    onChanged: () -> Unit,
    onClose: () -> Unit,
    onConvertedToSelection: () -> Unit,
    modifier: Modifier = Modifier,
    revision: Int = 0,
    optionsRequest: Int = 0,
) {
    val ctrl = engine.vectorTrajectoryController
    val autoClose = LocalAutoClosePanels.current
    val trajectories = remember(revision, engine.vectorTrajectoriesRevision, engine.vectorTrajectories.size) {
        engine.vectorTrajectories.toList()
    }
    val selectedTrajectories = remember(
        revision,
        engine.vectorTrajectoriesRevision,
        engine.selectedVectorTrajectoryId,
        engine.selectedVectorTrajectoryIds.size,
    ) {
        engine.selectedVectorTrajectories()
    }
    val multiple = selectedTrajectories.size > 1
    var strokeMenuOpen by remember { mutableStateOf(false) }
    var pressureMenuOpen by remember { mutableStateOf(false) }
    var modeMenu by remember { mutableStateOf(false) }
    var refinePopup by remember { mutableStateOf(false) }
    var nodeMenu by remember { mutableStateOf(false) }
    var selMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var showJsDialog by remember { mutableStateOf(false) }
    var renamingTrajectoryId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(optionsRequest) {
        if (optionsRequest > 0) {
            if (autoClose) {
                strokeMenuOpen = false
                pressureMenuOpen = false
                refinePopup = false
            }
            nodeMenu = false
            selMenu = false
            moreMenu = false
            when (ctrl.tool) {
                VectorTrajectoryTool.REFINE -> if (!ctrl.hasPendingTopology && !ctrl.hasPendingRedraw) {
                    refinePopup = true
                }
                VectorTrajectoryTool.NODES -> if (trajectory != null) nodeMenu = true else moreMenu = true
                else -> {
                    strokeMenuOpen = true
                }
            }
        }
    }

    if (showJsDialog && trajectory != null) {
        VectorTrajectoryJsPatternDialog(
            engine = engine,
            trajectory = trajectory,
            onApplied = onChanged,
            onDismiss = { showJsDialog = false },
        )
    }

    @Composable
    fun BarTooltip(desc: String, content: @Composable () -> Unit) {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
            tooltip = { PlainTooltip { Text(desc) } },
            state = rememberTooltipState(),
            content = content,
        )
    }

    @Composable
    fun BarIconButton(
        icon: ImageVector,
        desc: String,
        enabled: Boolean = true,
        tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
        onClick: () -> Unit,
    ) {
        BarTooltip(desc) {
            IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(WorkspaceStyle.ButtonSize)) {
                Icon(icon, desc, Modifier.size(WorkspaceStyle.BarIconSize), tint = tint)
            }
        }
    }

    @Composable
    fun TrajectoryActions() {
        // Pen active path controls
        if (ctrl.tool == VectorTrajectoryTool.PEN && ctrl.penTrajectoryId != null) {
            BarIconButton(
                ClosePathIcon,
                "Fechar caminho da caneta",
                enabled = trajectory?.geometryEditable == true,
                tint = MaterialTheme.colorScheme.primary,
            ) {
                ctrl.closePen(); onChanged()
            }
            BarIconButton(
                Icons.Default.Check,
                "Concluir caminho aberto",
                tint = MaterialTheme.colorScheme.primary,
            ) {
                ctrl.finishPen(); onChanged()
            }
        } else if (trajectory != null && !trajectory.closed && trajectory.nodes.isNotEmpty()) {
            BarIconButton(
                ContinuePathIcon,
                "Continuar desenhando path a partir do último nó",
                enabled = trajectory.geometryEditable,
                tint = MaterialTheme.colorScheme.primary,
            ) {
                ctrl.penTrajectoryId = trajectory.id
                ctrl.tool = VectorTrajectoryTool.PEN
                ctrl.selectedNodeIndex = trajectory.nodes.lastIndex
                onChanged()
            }
        }

        // Node actions and multi-node selection mode
        if (ctrl.tool == VectorTrajectoryTool.NODES && trajectory != null) {
            Box {
                TooltipBox(
                    positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                    tooltip = { PlainTooltip { Text("Opções dos nós (${trajectory.nodes.size}). Dois toques ou cliques no traçado inserem um nó") } },
                    state = rememberTooltipState(),
                ) {
                    WorkspaceBarSelector(
                        trajectory.nodes.size.toString(), "Opções dos nós",
                        icon = TrajectoryNodeIcon, selected = ctrl.nodeAdditiveSelect,
                    ) { nodeMenu = true }
                }
                TrajectoryBarMenu(nodeMenu, { nodeMenu = false }) {
                    DropdownMenuItem(
                        text = { Text("Seleção múltipla de nós") },
                        leadingIcon = { Icon(SelectRectIcon, null) },
                        trailingIcon = if (ctrl.nodeAdditiveSelect) {
                            { Icon(Icons.Default.Check, null) }
                        } else null,
                        onClick = { nodeMenu = false; ctrl.nodeAdditiveSelect = !ctrl.nodeAdditiveSelect; onChanged() },
                    )
                    HorizontalDivider()
                    VectorTrajectoryNodeType.entries.forEach { nt ->
                        DropdownMenuItem(
                            enabled = trajectory.geometryEditable,
                            text = { Text(nt.label) },
                            onClick = { nodeMenu = false; ctrl.setSelectedNodeType(nt); onChanged() },
                        )
                    }
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Selecionar todos os nós") },
                        onClick = { nodeMenu = false; ctrl.selectAllNodes(); onChanged() },
                    )
                    DropdownMenuItem(
                        text = { Text("Limpar seleção de nós") },
                        onClick = { nodeMenu = false; ctrl.clearNodeSelection(); onChanged() },
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        enabled = trajectory.geometryEditable,
                        text = { Text("Inserir nó no meio") },
                        onClick = { nodeMenu = false; ctrl.insertMidpointNode(); onChanged() },
                    )
                    DropdownMenuItem(
                        enabled = trajectory.geometryEditable,
                        text = { Text("Remover nó(s)") },
                        onClick = { nodeMenu = false; ctrl.deleteSelectedNode(); onChanged() },
                    )
                }
            }
        }

        if (ctrl.tool == VectorTrajectoryTool.REFINE) {
            if (ctrl.hasPendingTopology) {
                val joining = ctrl.refineSettings.mode == TrajectoryRefineMode.JOIN
                BarIconButton(Icons.Default.Check, if (joining) "Confirmar união" else "Confirmar corte") { ctrl.finishTopology(true); onChanged() }
                BarIconButton(Icons.Default.Close, if (joining) "Cancelar união" else "Cancelar corte") { ctrl.finishTopology(false); onChanged() }
            } else if (ctrl.hasPendingRedraw) {
                BarIconButton(Icons.Default.Check, "Confirmar trecho") { ctrl.finishRedraw(true); onChanged() }
                BarIconButton(Icons.Default.Close, "Cancelar trecho") { ctrl.finishRedraw(false); onChanged() }
            } else {
                Box {
                    WorkspaceBarSelector(ctrl.refineSettings.mode.label, "Propriedades do refino local") { refinePopup = !refinePopup }
                    AnchoredWorkspacePopup(refinePopup, { refinePopup = false }, modifier = Modifier.width(304.dp)) {
                        TrajectoryRefinePopup(engine, onChanged)
                    }
                }
            }
        }

        Box {
            BarIconButton(
                TrajectoryStrokeSettingsIcon,
                "Parâmetros do traço",
                tint = if (strokeMenuOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            ) {
                strokeMenuOpen = !strokeMenuOpen
                if (autoClose) pressureMenuOpen = false
            }
            AnchoredWorkspacePopup(
                strokeMenuOpen,
                { strokeMenuOpen = false },
                scrollContent = false,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier.width(304.dp).heightIn(max = 480.dp),
            ) {
                TrajectoryStrokePopup(
                    engine = engine,
                    trajectory = trajectory,
                    multiple = multiple,
                    onChanged = onChanged,
                    onOpenJsDialog = {
                        if (autoClose) strokeMenuOpen = false
                        showJsDialog = true
                    },
                    close = { strokeMenuOpen = false },
                )
            }
        }

        Box {
            BarIconButton(
                TrajectoryPressureSettingsIcon,
                "Parâmetros de pressão",
                tint = if (pressureMenuOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            ) {
                pressureMenuOpen = !pressureMenuOpen
                if (autoClose) strokeMenuOpen = false
            }
            AnchoredWorkspacePopup(
                pressureMenuOpen,
                { pressureMenuOpen = false },
                scrollContent = false,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier.width(304.dp).heightIn(max = 480.dp),
            ) {
                TrajectoryPressurePopup(engine, onChanged)
            }
        }

        if (trajectory != null) {
            BarIconButton(
                ApplyTrajectoryIcon,
                "Aplicar na camada ativa",
                enabled = selectedTrajectories.any { !it.locked },
                tint = MaterialTheme.colorScheme.primary,
            ) {
                engine.applySelectedVectorTrajectories(keepTrajectory = true)
                onChanged()
            }
            BarIconButton(Icons.Default.ContentCopy, "Duplicar trajetória") {
                engine.duplicateVectorTrajectory(trajectory.id)
                onChanged()
            }
            BarIconButton(
                if (trajectory.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                if (trajectory.visible) "Ocultar trajetória" else "Mostrar trajetória",
            ) {
                engine.toggleVectorTrajectoryVisible(trajectory.id)
                onChanged()
            }
            BarIconButton(Icons.Default.DeleteOutline, "Excluir trajetória", tint = MaterialTheme.colorScheme.error) {
                if (ctrl.penTrajectoryId == trajectory.id) ctrl.finishPen()
                ctrl.cancelPendingEdit()
                ctrl.clearNodeSelection()
                engine.removeVectorTrajectory(trajectory.id)
                onChanged()
            }

            if (trajectory.closed) {
                Box {
                    BarIconButton(TrajectoryToSelectionIcon, "Criar ou editar seleção a partir da área da trajetória") { selMenu = true }
                    TrajectoryBarMenu(selMenu, { selMenu = false }) {
                        listOf(
                            SelectionOp.REPLACE to "Selecionar área (Substituir)",
                            SelectionOp.ADD to "Adicionar à seleção (+)",
                            SelectionOp.SUB to "Subtrair da seleção (−)",
                            SelectionOp.INTERSECT to "Interseção com seleção",
                        ).forEach { (op, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    selMenu = false
                                    if (engine.selectVectorTrajectoryArea(trajectory.id, op)) {
                                        onConvertedToSelection()
                                    } else {
                                        onChanged()
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable
    fun MoreActions() {
        fun changed() {
            moreMenu = false
            onChanged()
        }
        if (trajectories.isNotEmpty()) {
            val anyVisible = trajectories.any { it.visible }
            DropdownMenuItem(
                text = { Text(if (anyVisible) "Ocultar todas as trajetórias" else "Mostrar todas as trajetórias") },
                leadingIcon = { Icon(if (anyVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility, null) },
                onClick = { engine.toggleAllVectorTrajectoriesVisible(); changed() },
            )
        }
        DropdownMenuItem(
            text = { Text(if (ctrl.showAuxiliaries) "Ocultar linhas e nós" else "Mostrar linhas e nós") },
            leadingIcon = { Icon(if (ctrl.showAuxiliaries) Icons.Default.Visibility else Icons.Default.VisibilityOff, null) },
            onClick = { ctrl.showAuxiliaries = !ctrl.showAuxiliaries; changed() },
        )
        if (multiple) {
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text("Combinar em 1 trajetória") },
                onClick = { engine.combineSelectedTrajectoriesCompound(); changed() },
            )
            DropdownMenuItem(
                text = { Text("Excluir (${selectedTrajectories.size}) trajetórias") },
                onClick = {
                    selectedTrajectories.forEach { engine.removeVectorTrajectory(it.id) }
                    changed()
                },
            )
        }
        if (trajectory != null) {
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text("Renomear trajetória") },
                leadingIcon = { Icon(Icons.Default.Edit, null) },
                onClick = { moreMenu = false; renamingTrajectoryId = trajectory.id },
            )
            HorizontalDivider()
        }
        if (trajectory != null && selectedTrajectories.size == 1)
            TrajectoryQuickActionItems(engine, trajectory, { moreMenu = false }, onChanged)
        val isBooleanEligible: (VectorTrajectoryObject) -> Boolean = { g ->
            g.visible && g.contours().all { c -> c.closed && c.nodes.size >= 3 }
        }
        val booleanTargets = if (multiple) {
            selectedTrajectories.filter(isBooleanEligible).takeIf { it.size >= 2 } ?: emptyList()
        } else if (trajectory != null && isBooleanEligible(trajectory)) {
            val other = trajectories.firstOrNull { it.id != trajectory.id && isBooleanEligible(it) }
            if (other != null) listOf(trajectory, other) else emptyList()
        } else emptyList()
        if (booleanTargets.size >= 2) {
            VectorTrajectoryBooleanOp.entries.forEach { op ->
                DropdownMenuItem(
                    text = { Text("Booleana: ${op.label}") },
                    onClick = {
                        engine.combineVectorTrajectories(booleanTargets.map { it.id }, op)
                        changed()
                    },
                )
            }
            HorizontalDivider()
        }
        DropdownMenuItem(
            text = { Text("Fechar barra de trajetórias") },
            onClick = { moreMenu = false; onClose() },
        )
    }

    CompactBarSurface(modifier.semantics { contentDescription = "Barra de propriedades da trajetória" }) {
        Row(
            Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(WorkspaceStyle.ItemGap),
        ) {
            TrajectoryShapePickerButton(engine, trajectories, selectedTrajectories, trajectory, onChanged)
            if (trajectory != null && !multiple) {
                Box {
                    WorkspaceBarSelector(
                        label = "",
                        description = "Modo de aplicação: ${trajectory.applyMode.label}",
                        icon = vectorTrajectoryApplyModeIcon(trajectory.applyMode),
                    ) { modeMenu = true }
                    DropdownMenu(modeMenu, { modeMenu = false }) {
                        VectorTrajectoryApplyMode.entries.forEach { mode ->
                            DropdownMenuItem(
                                enabled = !trajectory.locked,
                                text = { Text(mode.label) },
                                leadingIcon = { Icon(vectorTrajectoryApplyModeIcon(mode), null) },
                                trailingIcon = if (trajectory.applyMode == mode) {
                                    { Icon(Icons.Default.Check, null) }
                                } else null,
                                onClick = {
                                    modeMenu = false
                                    engine.setTrajectoryPaint(trajectory, mode = mode)
                                    onChanged()
                                },
                            )
                        }
                    }
                }
            }
            TrajectoryActions()
        }
        Box {
            val description = "Mais ações da trajetória"
            BarTooltip(description) {
                WorkspaceBarOverflowButton(description) { moreMenu = true }
            }
            TrajectoryBarMenu(moreMenu, { moreMenu = false }) { MoreActions() }
        }
    }

    renamingTrajectoryId?.let { id ->
        trajectories.firstOrNull { it.id == id }?.let { target ->
            RenameDialog(
                title = "Renomear trajetória",
                initialName = target.name,
                onConfirm = { name ->
                    engine.renameVectorTrajectory(id, name)
                    renamingTrajectoryId = null
                    onChanged()
                },
                onDismiss = { renamingTrajectoryId = null },
            )
        }
    }
}

@Composable
fun VectorTrajectoryInspector(
    engine: EsenhoEngine,
    trajectory: VectorTrajectoryObject,
    onChanged: () -> Unit,
) {
    if (engine.selectedVectorTrajectories().size > 1) {
        TrajectorySelectionAppearance(engine, onChanged)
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
            "Trajetória: ${trajectory.name}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        TrajectoryShapeParameters(engine, trajectory, onChanged)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            VectorTrajectoryApplyMode.entries.forEach { mode ->
                WorkspaceChoiceChip(
                    selected = trajectory.applyMode == mode,
                    enabled = !trajectory.locked,
                    onClick = { engine.setTrajectoryPaint(trajectory, mode = mode); onChanged() },
                    label = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                vectorTrajectoryApplyModeIcon(mode),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(mode.label, style = MaterialTheme.typography.labelSmall)
                        }
                    },
                )
            }
        }
        when (trajectory.applyMode) {
            VectorTrajectoryApplyMode.STROKE, VectorTrajectoryApplyMode.SOLID_FILL -> TrajectoryAppearanceControls(engine, trajectory, onChanged)
            VectorTrajectoryApplyMode.BRUSH_FILL -> {
                Box {
                    WorkspaceBarSelector(trajectory.fillConfig.pattern.label, "Padrão de preenchimento") {
                        if (!trajectory.locked) patternMenu = true
                    }
                    DropdownMenu(expanded = patternMenu, onDismissRequest = { patternMenu = false }) {
                        BrushFillPattern.entries.forEach { pat ->
                            DropdownMenuItem(
                                text = { Text(pat.label) },
                                onClick = {
                                    patternMenu = false
                                    engine.setTrajectoryPaint(trajectory, fill = trajectory.fillConfig.copy(pattern = pat))
                                    onChanged()
                                },
                            )
                        }
                    }
                }
                TrajectoryHatchControls(engine, trajectory, onChanged)
                TrajectoryAppearanceControls(engine, trajectory, onChanged)
            }
            VectorTrajectoryApplyMode.LENS_FILTER -> {
                val activeFilter = engine.filterCatalog.firstOrNull { it.id == trajectory.lensConfig.filterId } ?: engine.filterCatalog.firstOrNull()
                Box {
                    WorkspaceBarSelector(activeFilter?.title ?: trajectory.lensConfig.filterId, "Filtro da lente") { filterMenu = true }
                    DropdownMenu(expanded = filterMenu, onDismissRequest = { filterMenu = false }) {
                        engine.filterCatalog.take(30).forEach { f ->
                            DropdownMenuItem(
                                text = { Text(f.title) },
                                onClick = {
                                    filterMenu = false
                                    engine.updateVectorTrajectory(trajectory.id) { it.lensConfig = it.lensConfig.copy(filterId = f.id) }
                                    onChanged()
                                },
                            )
                        }
                    }
                }
                TrajectoryLensParameters(engine, trajectory, onChanged)
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(
                onClick = { engine.applyVectorTrajectory(trajectory.id, keepTrajectory = true); onChanged() },
                shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            ) { Text("Aplicar na Camada", style = MaterialTheme.typography.labelSmall) }
            val isBooleanEligible: (VectorTrajectoryObject) -> Boolean = { g ->
                g.visible && g.contours().all { c -> c.closed && c.nodes.size >= 3 }
            }
            val otherClosed = if (isBooleanEligible(trajectory)) {
                engine.vectorTrajectories.firstOrNull { it.id != trajectory.id && isBooleanEligible(it) }
            } else null
            if (otherClosed != null) {
                Box {
                    WorkspaceBarSelector("Booleana", "Operação booleana") { booleanMenu = true }
                    DropdownMenu(expanded = booleanMenu, onDismissRequest = { booleanMenu = false }) {
                        VectorTrajectoryBooleanOp.entries.forEach { op ->
                            DropdownMenuItem(
                                text = { Text(op.label) },
                                onClick = {
                                    booleanMenu = false
                                    engine.combineVectorTrajectories(listOf(trajectory.id, otherClosed.id), op)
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
