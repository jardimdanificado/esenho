package app.esenho.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.esenho.nativeengine.*
import java.util.Locale

@Composable
internal fun VectorSelectionPanel(engine: EsenhoEngine, revision: Int, onChanged: () -> Unit) {
    val selection = engine.vectors.selection
    val objects = selection.objects
    val editable = objects.isNotEmpty() && objects.none { it.locked || !it.visible }
    fun addGuide(vertical: Boolean) {
        val b = selection.bounds()
        val position = if (vertical) (b?.cx ?: engine.width / 2f) else (b?.cy ?: engine.height / 2f)
        val path =
            if (vertical)
                listOf(GuidePoint(position, 0f), GuidePoint(position, engine.height.toFloat()))
            else
                listOf(GuidePoint(0f, position), GuidePoint(engine.width.toFloat(), position))
        engine.canvasGuides.add(CanvasGuide(DrawingGuideType.LINE, listOf(path)))
        engine.activeCanvasGuideIndex = engine.canvasGuides.lastIndex
        engine.guideSnapEnabled = true
        if (!engine.snapToAllVisibleGuides) engine.snapGuideIndices.add(engine.canvasGuides.lastIndex)
    }

    VectorCheckboxRow(
        checked = selection.additive,
        onCheckedChange = {
            selection.additive = it
            onChanged()
        },
        label = "Adicionar/remover da seleção",
    )
    Text(
        "Arraste uma área vazia para selecionar; alças para escalar; círculo para girar.",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        VectorCompactButton(
            text = "Todos",
            onClick = {
                selection.all()
                onChanged()
            },
            modifier = Modifier.weight(1f),
        )
        VectorCompactButton(
            text = "Limpar",
            onClick = {
                selection.clear()
                onChanged()
            },
            modifier = Modifier.weight(1f),
        )
        VectorCompactButton(
            text = "Copiar",
            enabled = objects.isNotEmpty(),
            onClick = {
                selection.copy()
                onChanged()
            },
            modifier = Modifier.weight(1f),
        )
        VectorCompactButton(
            text = "Colar",
            onClick = {
                selection.paste()
                onChanged()
            },
            modifier = Modifier.weight(1f),
        )
        VectorCompactButton(
            text = "Excluir",
            enabled = editable,
            onClick = {
                selection.delete()
                onChanged()
            },
            modifier = Modifier.weight(1f),
        )
    }
    VectorCheckboxRow(
        checked = selection.snapEnabled,
        onCheckedChange = {
            selection.snapEnabled = it
            onChanged()
        },
        label = "Encaixar (objetos, canvas e grade)",
    )
    if (selection.snapEnabled) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf(8f, 16f, 32f).forEach { size ->
                WorkspaceChoiceChip(
                    selected = selection.gridSize == size,
                    onClick = {
                        selection.gridSize = size
                        onChanged()
                    },
                    label = { Text("${size.toInt()} px", style = MaterialTheme.typography.labelSmall) },
                )
            }
        }
    }
    VectorCheckboxRow(
        checked = engine.vectors.rulersVisible,
        onCheckedChange = {
            engine.vectors.rulersVisible = it
            onChanged()
        },
        label = "Réguas",
    )
    VectorSectionLabel("Guias")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        VectorCompactButton(
            text = "Guia V",
            onClick = {
                addGuide(true)
                onChanged()
            },
            modifier = Modifier.weight(1f),
        )
        VectorCompactButton(
            text = "Guia H",
            onClick = {
                addGuide(false)
                onChanged()
            },
            modifier = Modifier.weight(1f),
        )
        VectorCompactButton(
            text = "Limpar guias",
            onClick = {
                engine.canvasGuides.clear()
                engine.snapGuideIndices.clear()
                engine.snapToAllVisibleGuides = false
                engine.activeCanvasGuideIndex = -1
                onChanged()
            },
            modifier = Modifier.weight(1f),
        )
    }
    VectorSectionLabel("${objects.size} selecionado(s)")
    if (objects.size > 1) {
        VectorSectionLabel("Operações de área")
        VectorBooleanOperation.values().toList().chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { operation ->
                    VectorCompactButton(
                        text = operation.label,
                        enabled = VectorBoolean.eligible(objects),
                        onClick = {
                            selection.boolean(operation)
                            onChanged()
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        if (!VectorBoolean.eligible(objects))
            Text(
                "Feche os caminhos e desbloqueie os objetos para combinar áreas.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
    }
    if (objects.size > 1 || objects.any { it.isClip }) {
        VectorSectionLabel("Recortes vetoriais")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            VectorCompactButton(
                text = "Criar recorte",
                enabled = editable && objects.size > 1,
                onClick = {
                    selection.createClip()
                    onChanged()
                },
                modifier = Modifier.weight(1f),
            )
            VectorCompactButton(
                text = "Liberar recorte",
                enabled = editable && objects.any { it.isClip },
                onClick = {
                    selection.releaseClip()
                    onChanged()
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
    val bounds = selection.bounds()
    if (bounds != null) {
        fun number(value: Float) = String.format(Locale.ROOT, "%.2f", value)
        var x by remember(bounds, selection.selectedIds) { mutableStateOf(number(bounds.left)) }
        var y by remember(bounds, selection.selectedIds) { mutableStateOf(number(bounds.top)) }
        var width by
            remember(bounds, selection.selectedIds) { mutableStateOf(number(bounds.width)) }
        var height by
            remember(bounds, selection.selectedIds) { mutableStateOf(number(bounds.height)) }
        var angle by remember(bounds, selection.selectedIds) { mutableStateOf("0") }
        var skewX by remember(bounds, selection.selectedIds) { mutableStateOf("0") }
        var skewY by remember(bounds, selection.selectedIds) { mutableStateOf("0") }
        var pivotX by remember { mutableStateOf("50") }
        var pivotY by remember { mutableStateOf("50") }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            VectorNumber("X", x, { x = it }, Modifier.weight(1f))
            VectorNumber("Y", y, { y = it }, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            VectorNumber("Largura", width, { width = it }, Modifier.weight(1f))
            VectorNumber("Altura", height, { height = it }, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            VectorNumber("Girar (°)", angle, { angle = it }, Modifier.weight(1f))
            VectorNumber("Pivô X (%)", pivotX, { pivotX = it }, Modifier.weight(1f))
            VectorNumber("Pivô Y (%)", pivotY, { pivotY = it }, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            VectorNumber("Inclinar X (°)", skewX, { skewX = it }, Modifier.weight(1f))
            VectorNumber("Inclinar Y (°)", skewY, { skewY = it }, Modifier.weight(1f))
        }
        val values =
            listOf(x, y, width, height, angle, pivotX, pivotY, skewX, skewY).map {
                it.replace(',', '.').toFloatOrNull()?.takeIf(Float::isFinite)
            }
        VectorCompactButton(
            text = "Aplicar transformação",
            emphasized = true,
            enabled =
                editable &&
                    values.all { it != null } &&
                    (values[2] ?: -1f) >= 0 &&
                    (values[3] ?: -1f) >= 0,
            onClick = {
                selection.transform(
                    values[0]!!,
                    values[1]!!,
                    values[2]!!,
                    values[3]!!,
                    values[4]!!,
                    values[5]!! / 100f,
                    values[6]!! / 100f,
                    values[7]!!,
                    values[8]!!,
                )
                onChanged()
            },
            modifier = Modifier.fillMaxWidth(),
        )
        if (objects.size == 1) {
            var name by
                remember(objects.first().id, objects.first().name) {
                    mutableStateOf(objects.first().name)
                }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                VectorTextField(
                    label = "Nome",
                    value = name,
                    onChange = { name = it },
                    modifier = Modifier.weight(1f),
                )
                VectorCompactButton(
                    text = "Renomear",
                    enabled = editable,
                    onClick = {
                        selection.rename(name)
                        onChanged()
                    },
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            VectorCompactButton(
                text = "Agrupar",
                enabled = editable && objects.size > 1,
                onClick = {
                    selection.group()
                    onChanged()
                },
                modifier = Modifier.weight(1f),
            )
            VectorCompactButton(
                text = "Desagrupar",
                enabled = editable && objects.any { it.groupId != null },
                onClick = {
                    selection.ungroup()
                    onChanged()
                },
                modifier = Modifier.weight(1f),
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            VectorCompactButton(
                text = "Ao fundo",
                enabled = editable,
                onClick = {
                    selection.reorder(false)
                    onChanged()
                },
                modifier = Modifier.weight(1f),
            )
            VectorCompactButton(
                text = "À frente",
                enabled = editable,
                onClick = {
                    selection.reorder(true)
                    onChanged()
                },
                modifier = Modifier.weight(1f),
            )
            VectorCompactButton(
                text = "Recuar",
                enabled = editable,
                onClick = {
                    selection.reorderRelative(false)
                    onChanged()
                },
                modifier = Modifier.weight(1f),
            )
            VectorCompactButton(
                text = "Avançar",
                enabled = editable,
                onClick = {
                    selection.reorderRelative(true)
                    onChanged()
                },
                modifier = Modifier.weight(1f),
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            VectorCompactButton(
                text = "Espelhar H",
                enabled = editable,
                onClick = {
                    selection.flip(true)
                    onChanged()
                },
                modifier = Modifier.weight(1f),
            )
            VectorCompactButton(
                text = "Espelhar V",
                enabled = editable,
                onClick = {
                    selection.flip(false)
                    onChanged()
                },
                modifier = Modifier.weight(1f),
            )
        }
        if (objects.size > 1) {
            VectorSectionLabel("Alinhar seleção")
            listOf(
                    listOf("left" to "Esquerda", "center" to "Centro H", "right" to "Direita"),
                    listOf("top" to "Topo", "middle" to "Centro V", "bottom" to "Base"),
                )
                .forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        row.forEach { (axis, label) ->
                            VectorCompactButton(
                                text = label,
                                enabled = editable,
                                onClick = {
                                    selection.align(axis)
                                    onChanged()
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                VectorCompactButton(
                    text = "Distribuir H",
                    enabled = editable && objects.size > 2,
                    onClick = {
                        selection.distribute(true)
                        onChanged()
                    },
                    modifier = Modifier.weight(1f),
                )
                VectorCompactButton(
                    text = "Distribuir V",
                    enabled = editable && objects.size > 2,
                    onClick = {
                        selection.distribute(false)
                        onChanged()
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
internal fun VectorSectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.padding(top = 2.dp),
    )
}

@Composable
internal fun VectorCheckboxRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = WorkspaceStyle.ItemHeight)
                .clip(RoundedCornerShape(WorkspaceStyle.ItemRadius))
                .clickable { onCheckedChange(!checked) }
                .padding(horizontal = 2.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.size(16.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(
                    if (checked) MaterialTheme.colorScheme.primary
                    else Color.Transparent
                )
                .border(
                    1.5.dp,
                    if (checked) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outline,
                    RoundedCornerShape(3.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                    tint = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun VectorCompactButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    emphasized: Boolean = false,
    leadingContent: (@Composable RowScope.() -> Unit)? = null,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = WorkspaceStyle.ItemHeight),
        shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
        color =
            when {
                emphasized && enabled -> MaterialTheme.colorScheme.primary
                emphasized -> MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                enabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f)
                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
            },
        contentColor =
            when {
                emphasized -> MaterialTheme.colorScheme.onPrimary
                enabled -> MaterialTheme.colorScheme.onSurface
                else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            },
    ) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (leadingContent != null) {
                leadingContent()
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun VectorDropdownButton(
    label: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier) {
        Surface(
            onClick = { onExpandedChange(true) },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().heightIn(min = WorkspaceStyle.ItemHeight),
            shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (enabled) 0.75f else 0.3f),
            contentColor =
                if (enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    Icons.Default.ArrowDropDown,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) },
            content = content,
        )
    }
}

@Composable
internal fun VectorDropdownItem(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    DropdownMenuItem(
        text = {
            Text(
                text,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        enabled = enabled,
        onClick = onClick,
        modifier = Modifier.heightIn(min = 32.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
internal fun VectorTextField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    minLines: Int = 1,
    isError: Boolean = false,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color =
                if (isError) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Surface(
            modifier =
                Modifier.fillMaxWidth()
                    .heightIn(min = if (minLines > 1) (22 * minLines).dp else WorkspaceStyle.ItemHeight),
            shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
            border =
                if (isError) BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        ) {
            Box(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                contentAlignment = if (minLines > 1) Alignment.TopStart else Alignment.CenterStart,
            ) {
                BasicTextField(
                    value = value,
                    onValueChange = onChange,
                    singleLine = minLines == 1,
                    minLines = minLines,
                    textStyle =
                        TextStyle(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 12.sp,
                        ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
internal fun VectorNumber(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier,
) {
    val valid = value.replace(',', '.').toFloatOrNull()?.isFinite() == true
    VectorTextField(
        label = label,
        value = value,
        onChange = onChange,
        modifier = modifier,
        minLines = 1,
        isError = !valid,
    )
}
