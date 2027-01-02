package app.esenho.ui.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun WorkspaceContextMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    AnchoredWorkspacePopup(
        expanded = expanded,
        onDismiss = onDismiss,
        modifier = Modifier.width(240.dp),
        respectAutoClose = false,
        contentPadding = PaddingValues(vertical = 4.dp),
        content = content,
    )
}
