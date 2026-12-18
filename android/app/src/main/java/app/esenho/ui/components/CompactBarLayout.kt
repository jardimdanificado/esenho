package app.esenho.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** A bounded window of a collection, always containing the active entry. */
internal fun compactCollectionRange(count: Int, active: Int, capacity: Int): IntRange {
    val size = capacity.coerceAtLeast(0).coerceAtMost(count.coerceAtLeast(0))
    if (size == 0) return IntRange.EMPTY
    val start = (active.coerceIn(0, count - 1) - size / 2).coerceIn(0, count - size)
    return start until start + size
}

/** One-line selectors share the same height across every bottom editor bar. */
@Composable
internal fun WorkspaceBarSelector(
    label: String,
    description: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    selected: Boolean = false,
    dense: Boolean = false,
    leadingContent: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(if (dense) WorkspaceStyle.DenseButtonSize else WorkspaceStyle.ButtonSize)
            .semantics { contentDescription = description },
        shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Row(
            Modifier.padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (leadingContent != null) leadingContent()
            else if (icon != null) Icon(icon, null, Modifier.size(18.dp))
            if (label.isNotEmpty()) Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false).widthIn(max = 156.dp))
            Icon(Icons.Default.ExpandMore, null, Modifier.size(14.dp))
        }
    }
}
