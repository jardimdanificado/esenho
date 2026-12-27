package app.esenho.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toRect
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
private fun workspaceDialogProperties() = DialogProperties(
    usePlatformDefaultWidth = false,
    dismissOnClickOutside = LocalAutoClosePanels.current,
)

// The dimmed area can be inside the dialog window. Measure the centered panel
// separately so blank space inside it and gestures on its controls stay local.
@Composable
private fun dialogBackdrop(onDismissRequest: () -> Unit): Modifier {
    val autoClose = LocalAutoClosePanels.current
    val dismiss by rememberUpdatedState(onDismissRequest)
    val direction = LocalLayoutDirection.current
    var panelSize by remember { mutableStateOf(IntSize.Zero) }
    return Modifier.fillMaxSize()
        .pointerInput(autoClose, direction) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val offset = Alignment.Center.align(panelSize, size, direction)
                val panel = IntRect(offset, panelSize).toRect()
                if (down.position !in panel) {
                    down.consume()
                    val up = waitForUpOrCancellation() ?: return@awaitEachGesture
                    up.consume()
                    if (autoClose && up.position !in panel) dismiss()
                }
            }
        }
        .padding(12.dp)
        .wrapContentSize(Alignment.Center)
        .onSizeChanged { panelSize = it }
}

@Composable
internal fun WorkspaceDialog(onDismissRequest: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest, properties = workspaceDialogProperties()) {
        Box(dialogBackdrop(onDismissRequest)) { content() }
    }
}

@Composable
internal fun WorkspaceAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: @Composable () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        properties = workspaceDialogProperties(),
        modifier = dialogBackdrop(onDismissRequest),
        title = title,
        text = text,
        confirmButton = confirmButton,
        dismissButton = dismissButton,
    )
}
