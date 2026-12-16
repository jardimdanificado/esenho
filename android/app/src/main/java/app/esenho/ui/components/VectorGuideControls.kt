package app.esenho.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import app.esenho.nativeengine.*
import kotlin.math.roundToInt

internal val NodeEditIcon: ImageVector by lazy {
    ImageVector.Builder("NodeEdit", 24.dp, 24.dp, 24f, 24f).apply {
        val stroke = SolidColor(Color.White)
        listOf(
            "M4 18C4 11 9 6 16 6",
            "M9 4h6v6H9z",
            "M3 16h4v4H3z",
            "M17 4h4v4h-4z",
        ).forEach { p ->
            addPath(
                pathData = addPathNodes(p),
                stroke = stroke,
                strokeLineWidth = 2f,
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

private val SnapGuideIcon: ImageVector by lazy {
    ImageVector.Builder("SnapGuide", 24.dp, 24.dp, 24f, 24f).apply {
        val stroke = SolidColor(Color.White)
        listOf(
            "M4 19C7 12 17 12 20 19",
            "M9 5v4a3 3 0 0 0 6 0V5",
            "M8 5h2",
            "M14 5h2",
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

private val ApplyGuideIcon: ImageVector by lazy {
    ImageVector.Builder("ApplyGuide", 24.dp, 24.dp, 24f, 24f).apply {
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
private fun CompactPillSelector(
    label: String,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            Modifier.padding(start = 8.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            Icon(Icons.Default.ExpandMore, contentDescription, Modifier.size(14.dp))
        }
    }
}

@Composable
private fun GuideOption(label: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
        Switch(checked = checked, enabled = enabled, onCheckedChange = null)
    }
}

@Composable
private fun GuideSectionHeader(title: String, expanded: Boolean, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = Modifier.fillMaxWidth().semantics {
        stateDescription = if (expanded) "Expandido" else "Recolhido"
    }, color = Color.Transparent) {
        Row(Modifier.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
                color = if (expanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            Icon(Icons.Default.ExpandMore, null, Modifier.size(16.dp).rotate(if (expanded) 180f else 0f))
        }
    }
}

@Composable
private fun GuideAdvanced(content: @Composable ColumnScope.() -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    GuideSectionHeader("Avançados", expanded) { expanded = !expanded }
    if (expanded) Column(Modifier.fillMaxWidth().padding(start = 6.dp), content = content)
}

@Composable
private fun GuideHatchControls(engine: EsenhoEngine, guide: VectorGuideObject, onChanged: () -> Unit) {
    val config = guide.fillConfig
    fun update(next: VectorGuideFillConfig) {
        engine.setGuidePaint(guide, fill = next)
        onChanged()
    }
    @Composable
    fun parameter(label: String, initial: Float, range: ClosedFloatingPointRange<Float>, unit: String,
        commit: (Float) -> VectorGuideFillConfig) {
        key(guide.id, config, label) {
            var value by remember { mutableFloatStateOf(initial) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
                Text("${value.roundToInt()}$unit", style = MaterialTheme.typography.labelSmall)
            }
            WorkspaceSlider(value, { value = it }, Modifier.fillMaxWidth(), range,
                onValueChangeFinished = { update(commit(value)) }, enabled = !guide.locked)
        }
    }
    parameter("Espaçamento", config.spacing, 4f..60f, " px") { config.copy(spacing = it) }
    parameter("Ângulo", config.angleDeg, 0f..180f, "°") { config.copy(angleDeg = it) }
    parameter("Variação", config.jitter * 100, 0f..100f, "%") { config.copy(jitter = it / 100f) }
    GuideOption("Recortar a pintura na guia", config.autoClip, !guide.locked) { update(config.copy(autoClip = it)) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Semente ${config.seed}", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
        TextButton(enabled = !guide.locked, onClick = { update(config.copy(seed = kotlin.random.Random.nextInt(1000000))) }) {
            Text("Sortear", style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
internal fun GuideQuickActionItems(engine: EsenhoEngine, guide: VectorGuideObject, close: () -> Unit, onChanged: () -> Unit) {
    val ctrl = engine.vectorGuideController
    fun act(action: () -> Unit) { close(); action(); onChanged() }
    DropdownMenuItem(text = { Text("Copiar aparência") }, leadingIcon = { Icon(Icons.Default.ContentCopy, null) },
        enabled = guide.appearance != null && guide.applyMode in listOf(VectorGuideApplyMode.STROKE, VectorGuideApplyMode.BRUSH_FILL, VectorGuideApplyMode.SOLID_FILL),
        onClick = { act { engine.copyGuideAppearance(guide.id) } })
    DropdownMenuItem(text = { Text("Colar aparência") }, leadingIcon = { Icon(Icons.Default.ContentPaste, null) },
        enabled = engine.hasCopiedGuideAppearance && !guide.locked,
        onClick = { act { engine.pasteGuideAppearance(guide.id) } })
    DropdownMenuItem(text = { Text("Reaplicar último pincel") }, leadingIcon = { Icon(Icons.Default.Refresh, null) },
        enabled = engine.lastGuideBrush != null && !guide.locked && guide.applyMode in listOf(VectorGuideApplyMode.STROKE, VectorGuideApplyMode.BRUSH_FILL),
        onClick = { act { engine.reapplyLastGuideBrush(guide.id) } })
    DropdownMenuItem(text = { Text("Repetir simplificação") }, leadingIcon = { Icon(Icons.Default.Replay, null) },
        enabled = ctrl.canRepeatSimplification, onClick = { act { ctrl.repeatSimplification() } })
    HorizontalDivider()
    DropdownMenuItem(text = { Text(if (guide.geometryLocked) "Desbloquear geometria" else "Bloquear geometria") },
        leadingIcon = { Icon(if (guide.geometryLocked) Icons.Default.LockOpen else Icons.Default.Lock, null) },
        enabled = !guide.locked, onClick = { act { engine.toggleVectorGuideGeometryLocked(guide.id) } })
    DropdownMenuItem(text = { Text(if (guide.locked) "Desbloquear guia" else "Bloquear guia") },
        onClick = { act { engine.toggleVectorGuideLocked(guide.id) } })
    HorizontalDivider()
}

@Composable
private fun GuideAppearanceControls(engine: EsenhoEngine, guide: VectorGuideObject, onChanged: () -> Unit) {
    val solid = guide.applyMode == VectorGuideApplyMode.SOLID_FILL
    val appearance = guide.appearance?.takeIf { solid || it.hasBrush }
    val supported = solid || GuideAppearance.supported(engine)
    val renderLabel = when (guide.applyMode) {
        VectorGuideApplyMode.SOLID_FILL -> "Renderizar preenchimento"
        VectorGuideApplyMode.BRUSH_FILL -> "Renderizar hachura"
        else -> "Renderizar traço"
    }
    fun update(style: GuideAppearance?) {
        if (style != null) engine.setGuideAppearance(guide, style)
        onChanged()
    }
    GuideOption(renderLabel, guide.rendersAppearance, !guide.locked && (appearance != null || supported)) { enabled ->
        update(appearance?.copy(enabled = enabled) ?: if (solid) GuideAppearance.solid(engine) else GuideAppearance.capture(engine))
    }
    if (!supported) Text("Só pincéis paramétricos podem ser guardados na guia.", style = MaterialTheme.typography.labelSmall)
    if (appearance == null || !appearance.enabled) return
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(18.dp).background(Color(appearance.color), CircleShape))
        Text(if (solid) "Sólido" else appearance.name, Modifier.weight(1f).padding(start = 6.dp), style = MaterialTheme.typography.labelMedium)
        TextButton(enabled = !guide.locked, onClick = { update(appearance.copy(color = engine.currentColor)) }) {
            Text("Usar cor atual", style = MaterialTheme.typography.labelSmall)
        }
    }
    for ((id, label) in listOf(1 to "Tamanho", 2 to "Opacidade", 4 to "Fluxo")) {
        if (solid && id != 2) continue
        var value by remember(guide.id, appearance, id) { mutableFloatStateOf(appearance.params[id].toFloat()) }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
            Text("${value.roundToInt()}" + if (id == 1) " px" else "%", style = MaterialTheme.typography.labelSmall)
        }
        // The slider retains gesture callbacks until it leaves composition.
        key(guide.id, appearance, id) {
            WorkspaceSlider(value, { value = it }, Modifier.fillMaxWidth(), if (id == 1) 1f..100f else 0f..100f,
                onValueChangeFinished = {
                    update(appearance.copy(params = appearance.params.toMutableList().apply { set(id, value.roundToInt()) }))
                }, enabled = !guide.locked)
        }
    }
    if (solid) return
    GuideOption("Inverter direção", appearance.reversed, !guide.locked) { update(appearance.copy(reversed = it)) }
    GuideOption("Escalar espessura", appearance.scaleWidth, !guide.locked) { update(appearance.copy(scaleWidth = it)) }
    TextButton(enabled = supported && !guide.locked, onClick = {
        update(GuideAppearance.capture(engine)?.copy(reversed = appearance.reversed, scaleWidth = appearance.scaleWidth))
    }) {
        Text("Atualizar do pincel atual")
    }
}

@Composable
private fun GuidePressureControls(settings: GuideStrokeSettings, update: (GuideStrokeSettings) -> Unit) {
    val latest by rememberUpdatedState(settings)
    val change by rememberUpdatedState(update)
    val d = settings.dynamics
    fun adjust(set: GuideDynamics.() -> GuideDynamics) = change(latest.copy(dynamics = latest.dynamics.set()))
    @Composable
    fun percent(label: String, value: Float, set: GuideDynamics.(Float) -> GuideDynamics) {
        LabeledWorkspaceSlider(label, "${(value * 100).roundToInt()}%", value, 0f..1f) { adjust { set(it) } }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        GuidePressure.entries.forEach { mode ->
            WorkspaceChoiceChip(d.pressure == mode, { adjust { copy(pressure = mode) } },
                { Text(mode.label, style = MaterialTheme.typography.labelMedium) })
        }
    }
    if (d.pressure == GuidePressure.FIXED) percent("Pressão fixa", d.fixed) { copy(fixed = it) }
    else percent("Suavizar pressão", d.smoothing) { copy(smoothing = it) }
    if (!settings.closed) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Perfil", style = MaterialTheme.typography.labelMedium)
        Box {
            var expanded by remember { mutableStateOf(false) }
            CompactPillSelector(d.profile.label, "Perfil de espessura") { expanded = true }
            DropdownMenu(expanded, { expanded = false }) {
                GuideProfile.entries.forEach { profile ->
                    DropdownMenuItem(text = { Text(profile.label) }, onClick = {
                        expanded = false
                        adjust { copy(profile = profile) }
                    })
                }
            }
        }
    }
    GuideAdvanced {
        percent("Mínimo", d.minimum) { copy(minimum = it.coerceAtMost(maximum)) }
        percent("Máximo", d.maximum) { copy(maximum = it.coerceAtLeast(minimum)) }
        percent("Influência", d.influence) { copy(influence = it) }
        GuideOption("Inverter pressão", d.inverted, true) { adjust { copy(inverted = it) } }
    }
}

@Composable
private fun GuideEndControls(settings: GuideStrokeSettings, update: (GuideStrokeSettings) -> Unit) {
    val latest by rememberUpdatedState(settings)
    val change by rememberUpdatedState(update)
    val d = settings.dynamics
    @Composable
    fun percent(label: String, value: Float, set: GuideDynamics.(Float) -> GuideDynamics) {
        LabeledWorkspaceSlider(label, "${(value * 100).roundToInt()}%", value, 0f..1f) {
            change(latest.copy(dynamics = latest.dynamics.set(it)))
        }
    }
    percent("Comprimento inicial", d.startLength) { copy(startLength = it) }
    percent("Comprimento final", d.endLength) { copy(endLength = it) }
    GuideOption("Corrigir extremidades", settings.correctEnds, true) { update(settings.copy(correctEnds = it)) }
    if (d.startLength > 0f || d.endLength > 0f) GuideAdvanced {
        if (d.startLength > 0f) percent("Afinamento inicial", d.startAmount) { copy(startAmount = it) }
        if (d.endLength > 0f) percent("Afinamento final", d.endAmount) { copy(endAmount = it) }
    }
}

@Composable
private fun GuideDrawingControls(settings: GuideStrokeSettings, update: (GuideStrokeSettings) -> Unit,
    advanced: @Composable ColumnScope.() -> Unit) {
    val latest by rememberUpdatedState(settings)
    val change by rememberUpdatedState(update)
    @Composable
    fun amount(label: String, value: Float, max: Float = 1f, set: GuideStrokeSettings.(Float) -> GuideStrokeSettings) {
        LabeledWorkspaceSlider(label, "${(value * 100 / max).roundToInt()}%", value, 0f..max) { change(latest.set(it)) }
    }
    amount("Estabilizador", settings.stabilization, .95f) { copy(stabilization = it) }
    amount("Suavização final", settings.smoothing) { copy(smoothing = it) }
    amount("Simplificação", settings.simplification) { copy(simplification = it) }
    GuideAdvanced {
        amount("Tensão", settings.tension, .35f) { copy(tension = it) }
        GuideOption("Amostragem adaptativa", settings.adaptive, true) { update(settings.copy(adaptive = it)) }
        GuideOption("Preservar cantos", settings.preserveCorners, true) { update(settings.copy(preserveCorners = it)) }
        GuideOption("Espaçamento manual", settings.manualSpacing, true) { update(settings.copy(manualSpacing = it)) }
        if (settings.manualSpacing) {
            LabeledWorkspaceSlider("Distância entre nós", "${settings.spacing.roundToInt()} px", settings.spacing, 4f..250f) {
                change(latest.copy(spacing = it))
            }
        }
        advanced()
    }
}

@Composable
private fun GuideRefinePopup(engine: EsenhoEngine, onChanged: () -> Unit) {
    val ctrl = engine.vectorGuideController
    var settings by remember { mutableStateOf(ctrl.refineSettings) }
    fun update(next: GuideRefineSettings) {
        settings = next
        ctrl.refineSettings = next
        onChanged()
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
        Text("Refino local", style = MaterialTheme.typography.titleSmall)
        GuideRefineMode.entries.chunked(2).forEach { modes ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                modes.forEach { mode ->
                    WorkspaceChoiceChip(settings.mode == mode, { update(settings.copy(mode = mode)) },
                        { Text(mode.label, style = MaterialTheme.typography.labelMedium) })
                }
            }
        }
        LabeledWorkspaceSlider(if (settings.mode == GuideRefineMode.REDRAW || settings.mode.editsTopology) "Encaixe" else "Raio",
            "${settings.radius.roundToInt()} dp", settings.radius, 8f..160f) {
            update(settings.copy(radius = it))
        }
        if (settings.mode == GuideRefineMode.REDRAW || settings.mode.editsTopology) {
            Text(when (settings.mode) {
                GuideRefineMode.CUT -> "Arraste entre dois pontos da guia e confirme o corte na barra. Em contornos fechados, será removido o menor trecho."
                GuideRefineMode.JOIN -> "Selecione um ou dois traços abertos. Arraste de uma ponta à outra, confira a aparência e confirme na barra."
                else -> "Comece e termine sobre um traço aberto. Confira o trecho destacado e confirme na barra."
            },
                style = MaterialTheme.typography.bodySmall)
        } else {
            LabeledWorkspaceSlider("Intensidade", "${(settings.strength * 100).roundToInt()}%", settings.strength, 0f..1f) {
                update(settings.copy(strength = it))
            }
            key(settings.mode) {
                GuideAdvanced {
                    LabeledWorkspaceSlider("Influência da pressão", "${(settings.pressureInfluence * 100).roundToInt()}%",
                        settings.pressureInfluence, 0f..1f) { update(settings.copy(pressureInfluence = it)) }
                    if (!settings.mode.editsWidth) {
                        GuideOption("Proteger cantos", settings.protectCorners, true) { update(settings.copy(protectCorners = it)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideBrushPopup(engine: EsenhoEngine, onChanged: () -> Unit, close: () -> Unit) {
    val ctrl = engine.vectorGuideController
    var edit by remember { mutableStateOf<GuideStrokeAdjustment?>(null) }
    var settings by remember { mutableStateOf(ctrl.drawSettings) }
    var render by remember { mutableStateOf(ctrl.drawWithAppearance) }
    var join by remember { mutableStateOf(ctrl.continueStroke) }
    var radius by remember { mutableFloatStateOf(ctrl.joinRadius) }
    var hide by remember { mutableStateOf(ctrl.hideWhileDrawing) }
    var auxiliaries by remember { mutableStateOf(ctrl.showAuxiliaries) }
    var useAsDefault by remember { mutableStateOf(false) }
    val session = edit
    var restore by remember(session) { mutableStateOf(false) }
    fun update(next: GuideStrokeSettings) {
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
    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
        if (session == null) {
            Text("Pincel vetorial", style = MaterialTheme.typography.titleSmall)
            GuideBehaviorPresets(ctrl) {
                settings = ctrl.drawSettings
                join = ctrl.continueStroke
                radius = ctrl.joinRadius
                onChanged()
            }
            val target = ctrl.adjustableGuide()
            if (target != null) {
                TextButton(onClick = {
                    ctrl.beginAdjustment()?.let { edit = it; settings = it.initial }
                }) {
                    Text(if (target === engine.vectorGuides.lastOrNull { it.stroke != null }) "Ajustar último traço" else "Ajustar traço selecionado")
                }
            }
        } else {
            Text(session.guide.name, style = MaterialTheme.typography.titleSmall, maxLines = 1)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { ctrl.finishAdjustment(false); close(); onChanged() }) { Text("Cancelar") }
                Button(onClick = { ctrl.finishAdjustment(true, useAsDefault); close(); onChanged() }) { Text("Confirmar") }
            }
            Text("${session.preview.nodes.size} nós", style = MaterialTheme.typography.labelSmall)
        }
        key(session) {
            var section by remember { mutableStateOf<String?>("Desenho") }
            val sections = listOf("Desenho", "Pressão e espessura") +
                (if (!settings.closed) listOf("Extremidades") else emptyList()) +
                listOf("Comportamento") + (if (session == null) listOf("Aparência") else emptyList()) + listOf("Visualização")
            for (title in sections) key(title) {
                GuideSectionHeader(title, section == title) { section = if (section == title) null else title }
                if (section == title) when (title) {
                    "Desenho" -> GuideDrawingControls(settings, ::update) {
                        if (session != null) {
                            if (session.canRestore) GuideOption("Retomar gesto original", restore, true) {
                                restore = it
                                settings = if (it) session.originalSettings else session.initial
                                session.update(settings, it)
                                onChanged()
                            }
                            GuideOption("Usar como padrão", useAsDefault, true) { useAsDefault = it }
                        }
                    }
                    "Pressão e espessura" -> GuidePressureControls(settings, ::update)
                    "Extremidades" -> GuideEndControls(settings, ::update)
                    "Comportamento" -> {
                        if (session == null) {
                            Row(Modifier.fillMaxWidth()) {
                                listOf("Novo traço", "Continuar").forEachIndexed { i, label ->
                                    WorkspaceChoiceChip(join == (i == 1), {
                                        join = i == 1
                                        ctrl.continueStroke = join
                                        onChanged()
                                    }, { Text(label, style = MaterialTheme.typography.labelMedium) }, Modifier.weight(1f))
                                }
                            }
                            if (join) LabeledWorkspaceSlider("Raio de união", "${radius.roundToInt()} dp", radius, 2f..48f,
                                finished = { ctrl.joinRadius = radius }) { radius = it }
                        }
                        GuideOption("Fechar caminho", settings.closed, true) { update(settings.copy(closed = it)) }
                    }
                    "Aparência" -> {
                        GuideOption("Renderizar novos traços", render, GuideAppearance.supported(engine) || render) {
                            render = it; ctrl.drawWithAppearance = it; onChanged()
                        }
                        if (GuideAppearance.supported(engine)) Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.size(16.dp).background(Color(engine.currentColor), CircleShape))
                            Text(engine.activeBrushDisplayName, style = MaterialTheme.typography.labelMedium)
                        } else Text("Captura disponível com pincéis paramétricos.", style = MaterialTheme.typography.labelSmall)
                    }
                    "Visualização" -> {
                        GuideOption("Linhas e nós visíveis", auxiliaries, true) {
                            auxiliaries = it; ctrl.showAuxiliaries = it; onChanged()
                        }
                        if (session == null) GuideOption("Ocultar guias ao pintar", hide, true) {
                            hide = it; ctrl.hideWhileDrawing = it; onChanged()
                        }
                    }
                }
            }
        }
    }
}

/** Dense single-row bar for the active vector guide. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VectorGuideCompactBar(
    engine: EsenhoEngine,
    guide: VectorGuideObject?,
    onChanged: () -> Unit,
    onClose: () -> Unit = {},
    onConvertedToSelection: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val ctrl = engine.vectorGuideController
    var modeMenu by remember { mutableStateOf(false) }
    val multiple = engine.selectedVectorGuides().size > 1
    var subMenu by remember { mutableStateOf(false) }
    var optionsPopup by remember { mutableStateOf(false) }
    var nodeMenu by remember { mutableStateOf(false) }
    var selMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var showJsDialog by remember { mutableStateOf(false) }

    if (showJsDialog && guide != null) {
        VectorGuideJsPatternDialog(
            engine = engine,
            guide = guide,
            onApplied = onChanged,
            onDismiss = { showJsDialog = false },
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
        TooltipBox(
            positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
            tooltip = { PlainTooltip { Text(desc) } },
            state = rememberTooltipState(),
        ) {
            IconButton(
                enabled = enabled,
                onClick = onClick,
                modifier = Modifier.size(WorkspaceStyle.ButtonSize),
            ) {
                Icon(icon, desc, Modifier.size(17.dp), tint = tint)
            }
        }
    }

    CompactBarSurface(modifier, scrollable = true) {
        Text(
            "Guia",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(end = 2.dp),
            maxLines = 1,
        )

        // Manual Vector Guide Snap toggle (works with any tool)
        TooltipBox(
            positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
            tooltip = { PlainTooltip { Text("Snap nas guias vetoriais (qualquer ferramenta)") } },
            state = rememberTooltipState(),
        ) {
            FilledIconToggleButton(
                checked = engine.vectorGuideSnapEnabled,
                onCheckedChange = {
                    engine.vectorGuideSnapEnabled = !engine.vectorGuideSnapEnabled
                    engine.notifyVectorGuidesChanged()
                    onChanged()
                },
                modifier = Modifier.size(WorkspaceStyle.ButtonSize),
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconToggleButtonColors(
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
            ) {
                Icon(SnapGuideIcon, "Snap nas guias", Modifier.size(17.dp))
            }
        }

        // Grid, Rulers & Edit Snap popover
        run {
            var snapGridPopup by remember { mutableStateOf(false) }
            val cfg = engine.guideSnapConfig
            val activeCount = (if (cfg.showGrid) 1 else 0) + (if (cfg.showRulers) 1 else 0)
            Box {
                CompactPillSelector(
                    if (activeCount > 0) "Grid/Régua ($activeCount)" else "Grid/Régua",
                    "Configurar Grid, Réguas e Snap",
                ) { snapGridPopup = true }
                AnchoredWorkspacePopup(
                    snapGridPopup,
                    { snapGridPopup = false },
                    modifier = Modifier.width(276.dp),
                ) {
                    Column(
                        Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            "Grid, Réguas & Snap",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Mostrar Grid", style = MaterialTheme.typography.labelSmall)
                            Switch(
                                checked = cfg.showGrid,
                                onCheckedChange = { cfg.showGrid = it; engine.notifyGuideOverlayChanged(); onChanged() },
                            )
                        }
                        if (cfg.showGrid || cfg.snapToGrid) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                CanvasGridType.entries.forEach { gt ->
                                    FilterChip(
                                        selected = cfg.gridType == gt,
                                        onClick = { cfg.gridType = gt; engine.notifyGuideOverlayChanged(); onChanged() },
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
                                onValueChange = { cfg.gridStep = it.roundToInt().toFloat(); engine.notifyGuideOverlayChanged(); onChanged() },
                            )
                            LabeledWorkspaceSlider(
                                label = "Subdivisões",
                                valueText = "${cfg.gridSubdivisions}x",
                                value = cfg.gridSubdivisions.toFloat(),
                                valueRange = 1f..4f,
                                onValueChange = {
                                    cfg.gridSubdivisions = it.roundToInt().coerceIn(1, 4)
                                    engine.notifyGuideOverlayChanged()
                                    onChanged()
                                },
                            )
                        }
                        HorizontalDivider()
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Mostrar Réguas", style = MaterialTheme.typography.labelSmall)
                            Switch(
                                checked = cfg.showRulers,
                                onCheckedChange = { cfg.showRulers = it; engine.notifyGuideOverlayChanged(); onChanged() },
                            )
                        }
                        if (engine.rulerGuides.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { engine.clearRulerGuides(); onChanged() },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Limpar réguas (${engine.rulerGuides.size})", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        HorizontalDivider()
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Snap de Edição", style = MaterialTheme.typography.labelSmall)
                            Switch(
                                checked = cfg.snapEnabled,
                                onCheckedChange = { cfg.snapEnabled = it; engine.notifyGuideOverlayChanged(); onChanged() },
                            )
                        }
                        if (cfg.snapEnabled) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Snap no Grid", style = MaterialTheme.typography.labelSmall)
                                Switch(
                                    checked = cfg.snapToGrid,
                                    onCheckedChange = { cfg.snapToGrid = it; engine.notifyGuideOverlayChanged(); onChanged() },
                                )
                            }
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Snap nas Réguas", style = MaterialTheme.typography.labelSmall)
                                Switch(
                                    checked = cfg.snapToRulerGuides,
                                    onCheckedChange = { cfg.snapToRulerGuides = it; engine.notifyGuideOverlayChanged(); onChanged() },
                                )
                            }
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Snap Bordas/Centro", style = MaterialTheme.typography.labelSmall)
                                Switch(
                                    checked = cfg.snapToCanvasBounds,
                                    onCheckedChange = { cfg.snapToCanvasBounds = it; engine.notifyGuideOverlayChanged(); onChanged() },
                                )
                            }
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Smart Guides (outras guias)", style = MaterialTheme.typography.labelSmall)
                                Switch(
                                    checked = cfg.snapToSmartGuides,
                                    onCheckedChange = { cfg.snapToSmartGuides = it; engine.notifyGuideOverlayChanged(); onChanged() },
                                )
                            }
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Snap Angular (15°)", style = MaterialTheme.typography.labelSmall)
                                Switch(
                                    checked = cfg.snapAngle,
                                    onCheckedChange = { cfg.snapAngle = it; engine.notifyGuideOverlayChanged(); onChanged() },
                                )
                            }
                            LabeledWorkspaceSlider(
                                label = "Tolerância",
                                valueText = "${cfg.snapToleranceDp.roundToInt()}dp",
                                value = cfg.snapToleranceDp,
                                valueRange = 4f..24f,
                                onValueChange = { cfg.snapToleranceDp = it.roundToInt().toFloat(); engine.notifyGuideOverlayChanged(); onChanged() },
                            )
                        }
                    }
                }
            }
        }

        // Pen active path controls
        if (ctrl.tool == VectorGuideTool.PEN && ctrl.penGuideId != null) {
            BarIconButton(
                ClosePathIcon,
                "Fechar caminho da caneta",
                enabled = guide?.geometryEditable == true,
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
        } else if (guide != null && !guide.closed && guide.nodes.isNotEmpty()) {
            BarIconButton(
                ContinuePathIcon,
                "Continuar desenhando path a partir do último nó",
                enabled = guide.geometryEditable,
                tint = MaterialTheme.colorScheme.primary,
            ) {
                ctrl.penGuideId = guide.id
                ctrl.tool = VectorGuideTool.PEN
                ctrl.selectedNodeIndex = guide.nodes.lastIndex
                onChanged()
            }
        }

        // Node tool multi-select & node actions
        if (ctrl.tool == VectorGuideTool.NODES) {
            TooltipBox(
                positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                tooltip = { PlainTooltip { Text("Somar/Alternar múltiplos nós na seleção") } },
                state = rememberTooltipState(),
            ) {
                FilledIconToggleButton(
                    checked = ctrl.nodeAdditiveSelect,
                    onCheckedChange = { ctrl.nodeAdditiveSelect = !ctrl.nodeAdditiveSelect; onChanged() },
                    modifier = Modifier.size(WorkspaceStyle.ButtonSize),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconToggleButtonColors(
                        containerColor = Color.Transparent,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                ) {
                    Icon(SelectRectIcon, "Somar nós", Modifier.size(17.dp))
                }
            }
            if (guide != null) {
                Box {
                    val selCount = ctrl.selectedNodeIndices.size
                    val nodeLabel = if (selCount > 1) "Nós ($selCount)" else "Nós"
                    CompactPillSelector(nodeLabel, "Opções dos nós") { nodeMenu = true }
                    DropdownMenu(nodeMenu, { nodeMenu = false }) {
                        VectorGuideNodeType.entries.forEach { nt ->
                            DropdownMenuItem(
                                enabled = guide.geometryEditable,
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
                            enabled = guide.geometryEditable,
                            text = { Text("Inserir nó no meio") },
                            onClick = { nodeMenu = false; ctrl.insertMidpointNode(); onChanged() },
                        )
                        DropdownMenuItem(
                            enabled = guide.geometryEditable,
                            text = { Text("Remover nó(s)") },
                            onClick = { nodeMenu = false; ctrl.deleteSelectedNode(); onChanged() },
                        )
                    }
                }
            }
        }

        if (ctrl.tool == VectorGuideTool.REFINE) {
            if (ctrl.hasPendingTopology) {
                val joining = ctrl.refineSettings.mode == GuideRefineMode.JOIN
                BarIconButton(Icons.Default.Check, if (joining) "Confirmar união" else "Confirmar corte") { ctrl.finishTopology(true); onChanged() }
                BarIconButton(Icons.Default.Close, if (joining) "Cancelar união" else "Cancelar corte") { ctrl.finishTopology(false); onChanged() }
                if (joining) {
                    val sources = ctrl.topologyAppearanceSources
                    var appearancePopup by remember { mutableStateOf(false) }
                    Box {
                        CompactPillSelector("Aparência: ${sources[ctrl.topologyAppearanceIndex].name.take(16)}", "Escolher aparência da união") { appearancePopup = true }
                        AnchoredWorkspacePopup(appearancePopup, { appearancePopup = false }, modifier = Modifier.width(264.dp)) {
                            Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
                                Text("Aparência da união", style = MaterialTheme.typography.titleSmall)
                                sources.forEachIndexed { i, source ->
                                    WorkspaceChoiceChip(ctrl.topologyAppearanceIndex == i, { ctrl.chooseTopologyAppearance(i); onChanged() }, {
                                        Text("${i + 1}: ${source.name}", style = MaterialTheme.typography.labelMedium)
                                    })
                                }
                                val style = sources[ctrl.topologyAppearanceIndex].appearance
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (style != null) Box(Modifier.size(16.dp).background(Color(style.color), CircleShape))
                                    Text(style?.name ?: "Sem pintura", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            } else if (ctrl.hasPendingRedraw) {
                BarIconButton(Icons.Default.Check, "Confirmar trecho") { ctrl.finishRedraw(true); onChanged() }
                BarIconButton(Icons.Default.Close, "Cancelar trecho") { ctrl.finishRedraw(false); onChanged() }
            } else {
                var refinePopup by remember { mutableStateOf(false) }
                Box {
                    CompactPillSelector(ctrl.refineSettings.mode.label, "Propriedades do refino local") { refinePopup = true }
                    AnchoredWorkspacePopup(refinePopup, { refinePopup = false }, modifier = Modifier.width(264.dp)) {
                        GuideRefinePopup(engine, onChanged)
                    }
                }
            }
        }

        if (ctrl.tool == VectorGuideTool.DRAW) {
            var drawPropsPopup by remember { mutableStateOf(false) }
            Box {
                CompactPillSelector(
                    if (ctrl.drawSettings.manualSpacing) "Traço (${ctrl.drawSettings.spacing.roundToInt()}px)" else "Traço",
                    "Propriedades do pincel vetorial",
                ) { drawPropsPopup = true }
                AnchoredWorkspacePopup(
                    drawPropsPopup,
                    { drawPropsPopup = false },
                    modifier = Modifier.width(264.dp),
                ) {
                    GuideBrushPopup(engine, onChanged) { drawPropsPopup = false }
                }
            }
        }

        BarIconButton(if (ctrl.showAuxiliaries) Icons.Default.Visibility else Icons.Default.VisibilityOff,
            if (ctrl.showAuxiliaries) "Ocultar linhas e nós" else "Mostrar linhas e nós") {
            ctrl.showAuxiliaries = !ctrl.showAuxiliaries
            onChanged()
        }
        if (guide != null) {
            // Apply mode selector pill (matching SelectionOp pill)
            if (!multiple) Box {
                CompactPillSelector(guide.applyMode.label, "Modo de aplicação") { modeMenu = true }
                DropdownMenu(modeMenu, { modeMenu = false }) {
                    VectorGuideApplyMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            enabled = !guide.locked,
                            text = { Text(mode.label) },
                            trailingIcon = if (guide.applyMode == mode) {
                                { Icon(Icons.Default.Check, null) }
                            } else null,
                            onClick = {
                                modeMenu = false
                                engine.setGuidePaint(guide, mode = mode)
                                onChanged()
                            },
                        )
                    }
                }
            }

            // Secondary selector pill (Pattern for Fill, Filter for Lens)
            if (!multiple && guide.applyMode == VectorGuideApplyMode.BRUSH_FILL) {
                Box {
                    CompactPillSelector(guide.fillConfig.pattern.label, "Padrão de preenchimento") { subMenu = true }
                    DropdownMenu(subMenu, { subMenu = false }) {
                        BrushFillPattern.entries.forEach { pat ->
                            DropdownMenuItem(
                                enabled = !guide.locked,
                                text = { Text(pat.label) },
                                trailingIcon = if (guide.fillConfig.pattern == pat) {
                                    { Icon(Icons.Default.Check, null) }
                                } else null,
                                onClick = {
                                    subMenu = false
                                    if (pat == BrushFillPattern.CUSTOM_JS) showJsDialog = true
                                    else engine.setGuidePaint(guide, fill = guide.fillConfig.copy(pattern = pat))
                                    onChanged()
                                },
                            )
                        }
                    }
                }
                if (guide.fillConfig.pattern == BrushFillPattern.CUSTOM_JS) {
                    BarIconButton(Icons.Default.Code, "Editar cálculo JS") { showJsDialog = true }
                }
            } else if (!multiple && guide.applyMode == VectorGuideApplyMode.LENS_FILTER) {
                val activeFilter = engine.filterCatalog.firstOrNull { it.id == guide.lensConfig.filterId }
                    ?: engine.filterCatalog.firstOrNull()
                Box {
                    CompactPillSelector(activeFilter?.title ?: guide.lensConfig.filterId, "Filtro da lente") { subMenu = true }
                    DropdownMenu(subMenu, { subMenu = false }) {
                        engine.filterCatalog.take(30).forEach { f ->
                            DropdownMenuItem(
                                text = { Text(f.title) },
                                trailingIcon = if (guide.lensConfig.filterId == f.id) {
                                    { Icon(Icons.Default.Check, null) }
                                } else null,
                                onClick = {
                                    subMenu = false
                                    engine.updateVectorGuide(guide.id) {
                                        it.lensConfig = it.lensConfig.copy(filterId = f.id)
                                    }
                                    onChanged()
                                },
                            )
                        }
                    }
                }
            }

            // Options popup matching QuickParameterSliders ("Parâmetros rápidos")
            Box {
                BarIconButton(Icons.Default.Tune, "Parâmetros da guia") { optionsPopup = true }
                AnchoredWorkspacePopup(
                    optionsPopup,
                    { optionsPopup = false },
                    modifier = Modifier.width(264.dp),
                ) {
                    Text(
                        "Parâmetros da guia",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (multiple) {
                        GuideSelectionAppearance(engine, onChanged)
                    } else if (guide.applyMode == VectorGuideApplyMode.BRUSH_FILL) {
                        var popupTab by remember { mutableIntStateOf(0) }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("Parâmetros", "Cálculo JS").forEachIndexed { idx, tabTitle ->
                                val selected = popupTab == idx
                                Surface(
                                    onClick = {
                                        if (idx == 1) {
                                            optionsPopup = false
                                            showJsDialog = true
                                        } else {
                                            popupTab = idx
                                        }
                                    },
                                    shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
                                    color = if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
                                ) {
                                    Text(
                                        tabTitle,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }
                        GuideHatchControls(engine, guide, onChanged)
                        GuideAppearanceControls(engine, guide, onChanged)
                    } else if (guide.applyMode == VectorGuideApplyMode.LENS_FILTER) {
                        LabeledWorkspaceSlider(
                            label = "Intensidade",
                            valueText = "${guide.lensConfig.param1}",
                            value = guide.lensConfig.param1.toFloat(),
                            valueRange = 0f..100f,
                            onValueChange = { v ->
                                engine.updateVectorGuide(guide.id) { it.lensConfig = it.lensConfig.copy(param1 = v.roundToInt()) }
                                onChanged()
                            },
                        )
                    } else if (guide.applyMode == VectorGuideApplyMode.STROKE || guide.applyMode == VectorGuideApplyMode.SOLID_FILL) {
                        GuideAppearanceControls(engine, guide, onChanged)
                    } else {
                        Text(
                            "Traça o contorno da guia usando o pincel e cor atuais.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (guide.applyMode == VectorGuideApplyMode.BRUSH_FILL) {
                BarIconButton(
                    if (guide.previewEnabled) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                    if (guide.previewEnabled) "Ocultar preview" else "Mostrar preview",
                    tint = if (guide.previewEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                ) {
                    engine.updateVectorGuide(guide.id) { it.previewEnabled = !it.previewEnabled }
                    onChanged()
                }
            }

            BarIconButton(
                ApplyGuideIcon,
                "Aplicar na camada ativa",
                tint = MaterialTheme.colorScheme.primary,
            ) {
                if (engine.selectedVectorGuides().size > 1) {
                    engine.applySelectedVectorGuides(keepGuide = true)
                } else {
                    engine.applyVectorGuide(guide.id, keepGuide = true)
                }
                onChanged()
            }

            if (guide.closed) {
                Box {
                    CompactPillSelector("Seleção", "Criar ou editar seleção a partir da área da guia") { selMenu = true }
                    DropdownMenu(selMenu, { selMenu = false }) {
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
                                    if (engine.selectVectorGuideArea(guide.id, op)) {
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

        Box(Modifier.weight(1f))

        if (guide != null) {
            BarIconButton(Icons.Default.ContentCopy, "Duplicar guia") {
                engine.duplicateVectorGuide(guide.id); onChanged()
            }
            BarIconButton(Icons.Default.DeleteOutline, "Excluir guia") {
                engine.removeVectorGuide(guide.id); onChanged()
            }
        }

        Box {
            BarIconButton(Icons.Default.MoreVert, "Mais ações da guia") { moreMenu = true }
            DropdownMenu(moreMenu, { moreMenu = false }) {
                if (guide != null && engine.selectedVectorGuides().size == 1)
                    GuideQuickActionItems(engine, guide, { moreMenu = false }, onChanged)
                if (guide != null && engine.vectorGuides.count { it.visible && it.closed } >= 2) {
                    VectorGuideBooleanOp.entries.forEach { op ->
                        DropdownMenuItem(
                            text = { Text("Booleana: ${op.label}") },
                            onClick = {
                                moreMenu = false
                                val closedGuides = engine.vectorGuides.filter { it.visible && it.closed }
                                val ordered = listOf(guide) + closedGuides.filter { it.id != guide.id }
                                engine.combineVectorGuides(ordered.take(2).map { it.id }, op)
                                onChanged()
                            },
                        )
                    }
                    HorizontalDivider()
                }
                DropdownMenuItem(
                    text = { Text("Fechar barra de guias") },
                    onClick = {
                        moreMenu = false
                        onClose()
                    },
                )
            }
        }
    }
}

@Composable
fun VectorGuideInspector(
    engine: EsenhoEngine,
    guide: VectorGuideObject,
    onChanged: () -> Unit,
) {
    if (engine.selectedVectorGuides().size > 1) {
        GuideSelectionAppearance(engine, onChanged)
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
            "Guia: ${guide.name}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            VectorGuideApplyMode.entries.forEach { mode ->
                FilterChip(
                    selected = guide.applyMode == mode,
                    enabled = !guide.locked,
                    onClick = { engine.setGuidePaint(guide, mode = mode); onChanged() },
                    label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                )
            }
        }
        when (guide.applyMode) {
            VectorGuideApplyMode.STROKE, VectorGuideApplyMode.SOLID_FILL -> GuideAppearanceControls(engine, guide, onChanged)
            VectorGuideApplyMode.ERASER_STROKE,
            VectorGuideApplyMode.SMUDGE_STROKE -> {
                Text(
                    "Traça o contorno da guia usando o pincel e modo atuais na camada ativa.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            VectorGuideApplyMode.BRUSH_FILL -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.weight(1f)) {
                        OutlinedButton(enabled = !guide.locked, onClick = { patternMenu = true }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                            Text(guide.fillConfig.pattern.label, style = MaterialTheme.typography.labelSmall)
                        }
                        DropdownMenu(expanded = patternMenu, onDismissRequest = { patternMenu = false }) {
                            BrushFillPattern.entries.forEach { pat ->
                                DropdownMenuItem(
                                    text = { Text(pat.label) },
                                    onClick = {
                                        patternMenu = false
                                        engine.setGuidePaint(guide, fill = guide.fillConfig.copy(pattern = pat))
                                        onChanged()
                                    },
                                )
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = guide.previewEnabled,
                            onCheckedChange = { checked ->
                                engine.updateVectorGuide(guide.id) { it.previewEnabled = checked }
                                onChanged()
                            },
                        )
                        Text("Preview", style = MaterialTheme.typography.labelSmall)
                    }
                }
                GuideHatchControls(engine, guide, onChanged)
                GuideAppearanceControls(engine, guide, onChanged)
            }
            VectorGuideApplyMode.LENS_FILTER -> {
                val activeFilter = engine.filterCatalog.firstOrNull { it.id == guide.lensConfig.filterId } ?: engine.filterCatalog.firstOrNull()
                Box {
                    OutlinedButton(onClick = { filterMenu = true }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                        Text(activeFilter?.title ?: guide.lensConfig.filterId, style = MaterialTheme.typography.labelSmall)
                    }
                    DropdownMenu(expanded = filterMenu, onDismissRequest = { filterMenu = false }) {
                        engine.filterCatalog.take(30).forEach { f ->
                            DropdownMenuItem(
                                text = { Text(f.title) },
                                onClick = {
                                    filterMenu = false
                                    engine.updateVectorGuide(guide.id) { it.lensConfig = it.lensConfig.copy(filterId = f.id) }
                                    onChanged()
                                },
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Intens. ${guide.lensConfig.param1}", Modifier.width(78.dp), style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = guide.lensConfig.param1.toFloat(),
                        onValueChange = { v -> engine.updateVectorGuide(guide.id) { it.lensConfig = it.lensConfig.copy(param1 = v.roundToInt()) }; onChanged() },
                        valueRange = 0f..100f,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(
                onClick = { engine.applyVectorGuide(guide.id, keepGuide = true); onChanged() },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            ) { Text("Aplicar na Camada", style = MaterialTheme.typography.labelSmall) }
            if (engine.vectorGuides.count { it.visible && it.closed } >= 2) {
                Box {
                    OutlinedButton(onClick = { booleanMenu = true }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                        Text("Booleana", style = MaterialTheme.typography.labelSmall)
                    }
                    DropdownMenu(expanded = booleanMenu, onDismissRequest = { booleanMenu = false }) {
                        VectorGuideBooleanOp.entries.forEach { op ->
                            DropdownMenuItem(
                                text = { Text(op.label) },
                                onClick = {
                                    booleanMenu = false
                                    val closedGuides = engine.vectorGuides.filter { it.visible && it.closed }
                                    val ordered = listOf(guide) + closedGuides.filter { it.id != guide.id }
                                    engine.combineVectorGuides(ordered.take(2).map { it.id }, op)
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
