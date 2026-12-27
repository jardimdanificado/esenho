package app.esenho.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.roundToInt

@Composable
fun ThemeSettingsDialog(
    controller: EditorThemeController,
    onDismiss: () -> Unit,
) {
    var tab by remember {
        mutableIntStateOf(if (controller.selectedThemeId == EditorThemes.CUSTOM_ID) 1 else 0)
    }
    var editingRole by remember { mutableStateOf<ThemeColorRole?>(null) }

    DisposableEffect(controller) {
        onDispose { controller.setPreview(null) }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = LocalAutoClosePanels.current,
        ),
    ) {
        Surface(
            modifier =
                Modifier.fillMaxWidth(0.94f)
                    .widthIn(max = 520.dp)
                    .heightIn(max = 680.dp),
            shape = RoundedCornerShape(WorkspaceStyle.DialogRadius),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EditorPanelHeader("Tema da interface", onDismiss)
                WorkspaceSectionTabs(listOf("Paletas", "Personalizado"), tab) { tab = it }
                if (tab == 0) {
                    ThemePresetsTab(
                        controller = controller,
                        onOpenCustom = { tab = 1 },
                    )
                } else {
                    CustomThemeEditorTab(
                        controller = controller,
                        onEditRole = { role -> editingRole = role },
                    )
                }
            }
        }
    }

    editingRole?.let { role ->
        val baseColors = controller.customColors
        ThemeColorPickerDialog(
            role = role,
            initialColor = baseColors[role],
            paletteColors = baseColors,
            onPreview = { nextColor ->
                controller.setPreview(baseColors.withColor(role, nextColor))
            },
            onConfirm = { nextColor ->
                controller.updateCustomColor(role, nextColor, activate = true)
                editingRole = null
            },
            onDismiss = {
                controller.setPreview(null)
                editingRole = null
            },
        )
    }
}

@Composable
private fun ColumnScope.ThemePresetsTab(
    controller: EditorThemeController,
    onOpenCustom: () -> Unit,
) {
    val activeId = controller.selectedThemeId
    val customTheme = EditorThemes.customTheme(controller.customColors)
    Column(
        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        EditorThemes.builtInPresets.forEach { preset ->
            val selected = activeId == preset.id
            val subtitle =
                buildString {
                    append(if (preset.isDark) "Escuro" else "Claro")
                    if (preset.id == EditorThemes.GRUVBOX_DARK_ID) append(" · Padrão")
                }
            ThemePresetCard(
                theme = preset,
                subtitle = subtitle,
                selected = selected,
                onSelect = { controller.selectTheme(preset.id) },
                actionLabel = "Personalizar ${preset.name}",
                onAction = {
                    controller.copyPresetToCustom(preset, activate = true)
                    onOpenCustom()
                },
            )
        }
        ThemePresetCard(
            theme = customTheme,
            subtitle = "${if (customTheme.isDark) "Escuro" else "Claro"} · Cores escolhidas por você",
            selected = activeId == EditorThemes.CUSTOM_ID,
            onSelect = { controller.selectTheme(EditorThemes.CUSTOM_ID) },
            actionLabel = "Editar tema personalizado",
            onAction = {
                controller.selectTheme(EditorThemes.CUSTOM_ID)
                onOpenCustom()
            },
        )
    }
}

@Composable
private fun ThemePresetCard(
    theme: EditorTheme,
    subtitle: String,
    selected: Boolean,
    onSelect: () -> Unit,
    actionLabel: String,
    onAction: () -> Unit,
) {
    val c = theme.colors
    Surface(
        onClick = onSelect,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Tema ${theme.name}" },
        shape = RoundedCornerShape(WorkspaceStyle.PanelRadius),
        color =
            if (selected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border =
            BorderStroke(
                if (selected) 1.5.dp else 1.dp,
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outlineVariant,
            ),
    ) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ThemeMiniBadge(c)
            Column(Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        theme.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color =
                            if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (selected) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = "Selecionado",
                            modifier = Modifier.size(15.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color =
                        if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = onAction,
                modifier = Modifier.size(30.dp).semantics { contentDescription = actionLabel },
            ) {
                Icon(
                    Icons.Default.Tune,
                    contentDescription = actionLabel,
                    modifier = Modifier.size(17.dp),
                    tint =
                        if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ThemeMiniBadge(colors: EditorThemeColors) {
    Column(
        Modifier.width(56.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Color(colors.canvasBackground))
            .border(1.dp, Color(colors.outline), RoundedCornerShape(4.dp))
            .padding(3.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            Modifier.fillMaxWidth()
                .height(14.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color(colors.surface))
                .padding(horizontal = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(Color(colors.primary)))
            Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(1.dp)).background(Color(colors.onSurface)))
        }
        Row(
            Modifier.fillMaxWidth().height(10.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            listOf(colors.primary, colors.secondary, colors.tertiary, colors.error).forEach { swatch ->
                Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(Color(swatch)))
            }
        }
    }
}

@Composable
private fun ColumnScope.CustomThemeEditorTab(
    controller: EditorThemeController,
    onEditRole: (ThemeColorRole) -> Unit,
) {
    val customColors = controller.customColors
    val isCustomActive = controller.selectedThemeId == EditorThemes.CUSTOM_ID

    Column(
        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (!isCustomActive) {
            Surface(
                shape = RoundedCornerShape(WorkspaceStyle.PanelRadius),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "Ative ou edite qualquer cor para usar o tema personalizado.",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(
                        onClick = { controller.selectTheme(EditorThemes.CUSTOM_ID) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text("Ativar", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        ThemeLivePreviewStrip(controller.previewColors ?: customColors)

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Copiar paleta base",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(
                    onClick = {
                        controller.updateCustomColors(customColors.withAutoContrast(), activate = true)
                    },
                    modifier = Modifier.height(28.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp),
                ) {
                    Icon(Icons.Default.AutoFixHigh, null, Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Contraste auto", style = MaterialTheme.typography.labelSmall)
                }
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                EditorThemes.builtInPresets.forEach { preset ->
                    WorkspaceChoiceChip(
                        selected = isCustomActive && customColors == preset.colors,
                        onClick = { controller.copyPresetToCustom(preset, activate = true) },
                        label = { Text(preset.name, style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }
        }

        ThemeColorGroup.values().forEach { group ->
            Text(
                group.title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 2.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ThemeColorRole.values().filter { it.group == group }.forEach { role ->
                    ThemeColorRoleRow(
                        role = role,
                        argb = customColors[role],
                        onClick = { onEditRole(role) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemeLivePreviewStrip(colors: EditorThemeColors) {
    Surface(
        shape = RoundedCornerShape(WorkspaceStyle.PanelRadius),
        color = Color(colors.canvasBackground),
        border = BorderStroke(1.dp, Color(colors.outline)),
    ) {
        Column(Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(colors.surface))
                    .border(1.dp, Color(colors.outlineVariant), RoundedCornerShape(4.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    Modifier.clip(RoundedCornerShape(3.dp))
                        .background(Color(colors.primaryContainer))
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                ) {
                    Text(
                        "Ativo",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(colors.onPrimaryContainer),
                    )
                }
                Box(
                    Modifier.clip(RoundedCornerShape(3.dp))
                        .background(Color(colors.surfaceVariant))
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                ) {
                    Text(
                        "Painel",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(colors.onSurfaceVariant),
                    )
                }
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier.clip(RoundedCornerShape(3.dp))
                        .background(Color(colors.primary))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        "Ação",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(colors.onPrimary),
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    Modifier.size(width = 36.dp, height = 22.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White)
                        .border(1.dp, Color(colors.outline), RoundedCornerShape(2.dp))
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        "Prévia do espaço de trabalho",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(colors.onSurface),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "Fundo do canvas · barras · destaques",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(colors.onSurfaceVariant),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                listOf(colors.secondary, colors.tertiary, colors.error).forEach { dot ->
                    Box(Modifier.size(10.dp).clip(CircleShape).background(Color(dot)))
                }
            }
        }
    }
}

@Composable
private fun ThemeColorRoleRow(
    role: ThemeColorRole,
    argb: Int,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Editar ${role.label}" },
        shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                Modifier.size(26.dp)
                    .clip(RoundedCornerShape(WorkspaceStyle.ItemRadius))
                    .background(Color(argb))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(WorkspaceStyle.ItemRadius))
            )
            Column(Modifier.weight(1f)) {
                Text(
                    role.label,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    role.description,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                formatHexColor(argb),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ThemeColorPickerDialog(
    role: ThemeColorRole,
    initialColor: Int,
    paletteColors: EditorThemeColors,
    onPreview: (Int) -> Unit,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val initialHsv = remember(role, initialColor) {
        FloatArray(3).also { AndroidColor.colorToHSV(initialColor, it) }
    }
    var hue by remember(role, initialColor) { mutableFloatStateOf(initialHsv[0]) }
    var sat by remember(role, initialColor) { mutableFloatStateOf(initialHsv[1]) }
    var value by remember(role, initialColor) { mutableFloatStateOf(initialHsv[2]) }
    var currentArgb by remember(role, initialColor) { mutableIntStateOf(initialColor or 0xFF000000.toInt()) }
    var hexText by remember(role, initialColor) { mutableStateOf(formatHexColor(initialColor)) }

    fun applyArgb(argb: Int, updateHex: Boolean = true) {
        val opaque = argb or 0xFF000000.toInt()
        currentArgb = opaque
        val sample = FloatArray(3).also { AndroidColor.colorToHSV(opaque, it) }
        if (sample[1] > 0f) hue = sample[0]
        sat = sample[1]
        value = sample[2]
        if (updateHex) hexText = formatHexColor(opaque)
        onPreview(opaque)
    }

    fun applyHsv(h: Float = hue, s: Float = sat, v: Float = value) {
        hue = h
        sat = s
        value = v
        val argb = AndroidColor.HSVToColor(floatArrayOf(h, s, v)) or 0xFF000000.toInt()
        currentArgb = argb
        hexText = formatHexColor(argb)
        onPreview(argb)
    }

    val quickSwatches = remember(paletteColors) {
        (ThemeColorRole.values().map { paletteColors[it] } +
            listOf(0xFFFFFFFF.toInt(), 0xFF808080.toInt(), 0xFF000000.toInt()))
            .distinct()
    }
    val parsedHex = parseHexColor(hexText)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = LocalAutoClosePanels.current,
        ),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 400.dp),
            shape = RoundedCornerShape(WorkspaceStyle.DialogRadius),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                Modifier.padding(12.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EditorPanelHeader(role.label, onDismiss)
                Text(
                    role.description,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Atual", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Box(
                            Modifier.fillMaxWidth()
                                .height(24.dp)
                                .clip(RoundedCornerShape(WorkspaceStyle.ItemRadius))
                                .background(Color(initialColor))
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(WorkspaceStyle.ItemRadius))
                        )
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Nova", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Box(
                            Modifier.fillMaxWidth()
                                .height(24.dp)
                                .clip(RoundedCornerShape(WorkspaceStyle.ItemRadius))
                                .background(Color(currentArgb))
                                .border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(WorkspaceStyle.ItemRadius))
                        )
                    }
                }

                Row(
                    Modifier.fillMaxWidth().height(124.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SaturationValuePlane(
                        hue = hue,
                        sat = sat,
                        value = value,
                        onChange = { s, v -> applyHsv(s = s, v = v) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                    ColorTrack(
                        value = hue / 360f,
                        colors =
                            listOf(
                                Color.Red,
                                Color.Yellow,
                                Color.Green,
                                Color.Cyan,
                                Color.Blue,
                                Color.Magenta,
                                Color.Red,
                            ),
                        onChange = { applyHsv(h = it * 359.999f) },
                        label = "Matiz",
                        modifier = Modifier.width(24.dp).fillMaxHeight(),
                        vertical = true,
                    )
                }

                val channels =
                    listOf(
                        AndroidColor.red(currentArgb),
                        AndroidColor.green(currentArgb),
                        AndroidColor.blue(currentArgb),
                    )
                listOf("R", "G", "B").forEachIndexed { idx, label ->
                    fun rgbWith(channelValue: Int): Int {
                        val next = channels.toMutableList()
                        next[idx] = channelValue
                        return AndroidColor.rgb(next[0], next[1], next[2])
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(label, Modifier.width(14.dp), style = MaterialTheme.typography.labelSmall)
                        ColorTrack(
                            value = channels[idx] / 255f,
                            colors = listOf(Color(rgbWith(0)), Color(rgbWith(255))),
                            onChange = { applyArgb(rgbWith((it * 255f).roundToInt())) },
                            label = label,
                            modifier = Modifier.weight(1f).height(22.dp),
                        )
                        Text(
                            channels[idx].toString(),
                            Modifier.width(28.dp),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        )
                    }
                }

                OutlinedTextField(
                    value = hexText,
                    onValueChange = { raw ->
                        val filtered = raw.filter { ch -> ch in "0123456789abcdefABCDEF#" }.take(7)
                        hexText = filtered
                        parseHexColor(filtered)?.let { parsed ->
                            applyArgb(parsed, updateHex = false)
                        }
                    },
                    label = { Text("Código hexadecimal (#RRGGBB)") },
                    singleLine = true,
                    isError = parsedHex == null,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Cores do tema e neutras",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        quickSwatches.forEach { swatch ->
                            Box(
                                Modifier.size(24.dp)
                                    .clip(RoundedCornerShape(WorkspaceStyle.ItemRadius))
                                    .background(Color(swatch))
                                    .border(
                                        if (swatch == currentArgb) 2.dp else 1.dp,
                                        if (swatch == currentArgb) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outline,
                                        RoundedCornerShape(WorkspaceStyle.ItemRadius),
                                    )
                                    .clickable { applyArgb(swatch) }
                            )
                        }
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancelar") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onConfirm(currentArgb) },
                        shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
                    ) {
                        Text("Aplicar")
                    }
                }
            }
        }
    }
}
