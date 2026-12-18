package app.esenho.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.esenho.nativeengine.TransformState

/** Transform controls with exposed interpolation on a scrollable dense bar and pinned Apply/Cancel. */
@Composable
fun TransformCompactBar(
    mode: TransformState.Mode,
    onModeChange: (TransformState.Mode) -> Unit,
    lockAspect: Boolean,
    onToggleLockAspect: () -> Unit,
    interpolation: TransformState.Interpolation,
    onToggleInterpolation: () -> Unit,
    onFlipH: () -> Unit,
    onRotate: (Float) -> Unit,
    onCenter: () -> Unit,
    onFit: () -> Unit,
    onReset: () -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var modeMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    CompactBarSurface(modifier.semantics { contentDescription = "Barra de transformação" }) {
        Row(
            Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(WorkspaceStyle.ItemGap),
        ) {
            Text(
                "Transformar",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 2.dp, end = 2.dp),
                maxLines = 1,
            )
            Box {
                WorkspaceBarSelector(mode.title, "Modo de transformação") { modeMenu = true }
                DropdownMenu(modeMenu, { modeMenu = false }) {
                    TransformState.Mode.values().forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option.title) },
                            trailingIcon = if (mode == option) { { Icon(Icons.Default.Check, null) } } else null,
                            onClick = { modeMenu = false; onModeChange(option) },
                        )
                    }
                }
            }
            Surface(
                onClick = onToggleInterpolation,
                modifier = Modifier.height(WorkspaceStyle.ButtonSize)
                    .semantics { contentDescription = "Interpolação da transformação" },
                shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
                color = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ) {
                Box(Modifier.padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                    Text(
                        if (interpolation == TransformState.Interpolation.NEAREST) "Nítido" else "Suave",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                }
            }
            IconButton(onClick = onToggleLockAspect, modifier = Modifier.size(WorkspaceStyle.ButtonSize)) {
                Icon(
                    if (lockAspect) Icons.Default.Lock else Icons.Default.LockOpen,
                    if (lockAspect) "Proporção bloqueada" else "Proporção livre",
                    Modifier.size(17.dp),
                    tint = if (lockAspect) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onFlipH, modifier = Modifier.size(WorkspaceStyle.ButtonSize)) {
                Icon(Icons.Default.Flip, "Espelhar horizontal", Modifier.size(17.dp))
            }
            IconButton(onClick = { onRotate(90f) }, modifier = Modifier.size(WorkspaceStyle.ButtonSize)) {
                Icon(Icons.Default.RotateRight, "Girar 90°", Modifier.size(17.dp))
            }
            Box {
                IconButton(onClick = { moreMenu = true }, modifier = Modifier.size(WorkspaceStyle.ButtonSize)) {
                    Icon(Icons.Default.MoreVert, "Mais ações de transformação", Modifier.size(17.dp))
                }
                DropdownMenu(moreMenu, { moreMenu = false }) {
                    DropdownMenuItem(text = { Text("Girar 90° anti-horário") }, onClick = { moreMenu = false; onRotate(-90f) })
                    DropdownMenuItem(text = { Text("Girar 180°") }, onClick = { moreMenu = false; onRotate(180f) })
                    DropdownMenuItem(text = { Text("Centralizar no canvas") }, onClick = { moreMenu = false; onCenter() })
                    DropdownMenuItem(text = { Text("Ajustar ao canvas") }, onClick = { moreMenu = false; onFit() })
                    DropdownMenuItem(text = { Text("Redefinir transformação") }, onClick = { moreMenu = false; onReset() })
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onCancel, modifier = Modifier.size(WorkspaceStyle.ButtonSize)) {
                Icon(Icons.Default.Close, "Cancelar transformação", Modifier.size(17.dp), tint = MaterialTheme.colorScheme.error)
            }
            Surface(
                onClick = onConfirm,
                modifier = Modifier.height(WorkspaceStyle.ButtonSize),
                shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Row(
                    Modifier.padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.Default.Check, null, Modifier.size(15.dp))
                    Text("Aplicar", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }
        }
    }
}
