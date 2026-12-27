package app.esenho.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val LocalUiScale = staticCompositionLocalOf { 1f }

/** When false, workspace panels stay open until an explicit close action. */
val LocalAutoClosePanels = staticCompositionLocalOf { true }

/**
 * Single source of truth for the editor chrome. Dense toolbars share one height,
 * one item height, one corner radius and one spacing scale. Selection is shown
 * with a filled surface plus text color, never with a colored outline.
 */
object WorkspaceStyle {
    var barScale by mutableFloatStateOf(1f)

    /** The document header keeps its own height above the canvas. */
    val HeaderHeight get() = (40f * barScale).dp
    /** Shared height of each bottom editor bar. */
    val BarHeight get() = (30f * barScale).dp
    val DenseBarHeight get() = BarHeight
    /** Height of compact rows and chips inside a bar. */
    val ItemHeight get() = (26f * barScale).dp
    /** Manager selectors use the same item height as other editor bars. */
    val DenseItemHeight get() = ItemHeight
    /** Square touch target inside a bar. */
    val ButtonSize get() = (26f * barScale).dp
    /** Square touch target inside dense manager strips. */
    val DenseButtonSize get() = ButtonSize
    /** Horizontal bar padding. */
    val BarPadding = 4.dp
    /** Horizontal padding inside dense manager strips. */
    val DenseBarPadding = 2.dp
    /** Icon size inside dense manager strips. */
    val DenseIconSize get() = (14f * barScale).dp
    /** Standard icon size inside compact bars. */
    val BarIconSize get() = (17f * barScale).dp
    /** Tool icon size inside main toolbar strip. */
    val ToolIconSize get() = (19f * barScale).dp
    /** Color swatch square size inside quick shelf. */
    val SwatchSize get() = (24f * barScale).dp
    /** Current color ring size inside quick shelf. */
    val CurrentColorDotSize get() = (20f * barScale).dp
    /** Gap between related items. */
    val ItemGap = 2.dp
    /** Gap between groups. */
    val GroupGap = 6.dp
    /** Radius for rows, chips, fields and swatches. */
    val ItemRadius = 3.dp
    /** Radius for floating panels and popups. */
    val PanelRadius = 6.dp
    /** Radius for dialogs and sheets. */
    val DialogRadius = 8.dp
    /** Quick parameters share the row down to the minimum before paging. */
    val MinParameterWidth get() = (70f * barScale).dp
    val ParameterWidth get() = (104f * barScale).dp
}

/** Compact segmented choice. Same radius and height everywhere, no colored outline. */
@Composable
fun WorkspaceChoiceChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
        color = if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
        contentColor =
            when {
                !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                selected -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
    ) {
        Box(
            Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center,
        ) {
            label()
        }
    }
}

/**
 * Compact slider used by every dense panel. It draws its own 3 dp track and a
 * small thumb, so the row keeps the same height as the rest of the editor
 * instead of the 48 dp Material slider.
 */
@Composable
fun WorkspaceSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChangeFinished: (() -> Unit)? = null,
    enabled: Boolean = true,
) {
    val span = (valueRange.endInclusive - valueRange.start).takeIf { it > 0f } ?: 1f
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    var width by remember { mutableFloatStateOf(1f) }
    val currentOnValueChange = rememberUpdatedState(onValueChange)
    val currentOnValueChangeFinished = rememberUpdatedState(onValueChangeFinished)
    val activeColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val thumbColor =
        if (enabled) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    fun valueAt(x: Float) = valueRange.start + (x / width).coerceIn(0f, 1f) * span
    Box(
        modifier
            .height(22.dp)
            .onSizeChanged { width = it.width.toFloat().coerceAtLeast(1f) }
            .then(
                if (!enabled) Modifier
                else
                    Modifier
                        // A tap anywhere on the track sets the value.
                        .pointerInput(valueRange.start, valueRange.endInclusive) {
                            detectTapGestures { position ->
                                currentOnValueChange.value(valueAt(position.x))
                                currentOnValueChangeFinished.value?.invoke()
                            }
                        }
                        // A horizontal drag only owns the gesture after horizontal touch slop.
                        // The detector consumes the change that crosses slop, which cancels the
                        // parent scroll container and keeps the pointer captured until release,
                        // even if the finger drifts vertically or leaves this compact 22dp strip.
                        // Clearly vertical drags stay with the parent scroll container instead.
                        .pointerInput(valueRange.start, valueRange.endInclusive) {
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    currentOnValueChange.value(valueAt(offset.x))
                                },
                                onDragEnd = { currentOnValueChangeFinished.value?.invoke() },
                                onDragCancel = { currentOnValueChangeFinished.value?.invoke() },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    currentOnValueChange.value(valueAt(change.position.x))
                                },
                            )
                        }
            )
            .semantics {
                progressBarRangeInfo =
                    androidx.compose.ui.semantics.ProgressBarRangeInfo(
                        value.coerceIn(valueRange.start, valueRange.endInclusive),
                        valueRange,
                    )
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(22.dp)) {
            val centerY = size.height / 2f
            val trackHeight = 3.dp.toPx()
            val radius = trackHeight / 2f
            drawRoundRect(
                color = trackColor,
                topLeft = androidx.compose.ui.geometry.Offset(0f, centerY - radius),
                size = androidx.compose.ui.geometry.Size(size.width, trackHeight),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius),
            )
            drawRoundRect(
                color = activeColor,
                topLeft = androidx.compose.ui.geometry.Offset(0f, centerY - radius),
                size = androidx.compose.ui.geometry.Size(size.width * fraction, trackHeight),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius),
            )
            val thumbRadius = 6.dp.toPx()
            drawCircle(
                color = thumbColor,
                radius = thumbRadius,
                center =
                    androidx.compose.ui.geometry.Offset(
                        (size.width * fraction).coerceIn(thumbRadius, (size.width - thumbRadius).coerceAtLeast(thumbRadius)),
                        centerY,
                    ),
            )
        }
    }
}

/** Compact search field with square corners and no floating label. */
@Composable
fun WorkspaceSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.height(WorkspaceStyle.ItemHeight),
        shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                Icons.Default.Search,
                contentDescription = null,
                modifier = Modifier.size(15.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            androidx.compose.foundation.text.BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle =
                    androidx.compose.ui.text.TextStyle(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 12.sp,
                    ),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    if (value.isEmpty())
                        Text(
                            placeholder,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    inner()
                },
            )
            if (value.isNotEmpty())
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Limpar busca",
                    modifier =
                        Modifier.size(14.dp).clickable { onValueChange("") },
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
        }
    }
}
