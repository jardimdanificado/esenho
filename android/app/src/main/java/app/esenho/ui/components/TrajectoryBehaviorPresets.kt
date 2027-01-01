package app.esenho.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.esenho.nativeengine.VectorTrajectoryController

@Composable
internal fun TrajectoryBehaviorPresets(
    ctrl: VectorTrajectoryController,
    modifier: Modifier = Modifier,
    onError: ((String?) -> Unit)? = null,
    onChanged: () -> Unit,
) {
    val presets = ctrl.behaviorPresets
    val selected = presets.firstOrNull { it.id == ctrl.activeBehaviorPresetId }
    val modified = selected != null && (selected.settings != ctrl.drawSettings ||
        selected.continueStroke != ctrl.continueStroke || selected.joinRadius != ctrl.joinRadius)
    var menu by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf(false) }
    var replaceId by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    fun setError(message: String?) {
        error = message
        onError?.invoke(message)
    }
    fun edit(id: String?, title: String) {
        menu = false
        replaceId = id
        name = title
        setError(null)
        dialog = true
    }
    Box(modifier) {
        Surface(
            onClick = { menu = true },
            shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth().height(28.dp).semantics {
                contentDescription = "Presets de comportamento"
                if (modified) stateDescription = "Modificado"
            },
        ) {
            Row(
                Modifier.fillMaxSize().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    selected?.let { it.name + if (modified) " *" else "" } ?: "Presets",
                    Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (modified) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
                Icon(Icons.Default.ExpandMore, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        DropdownMenu(menu, { menu = false }, Modifier.heightIn(max = 280.dp).widthIn(max = 264.dp)) {
            DropdownMenuItem(text = { Text(if (selected?.isBuiltIn == true) "Salvar cópia…" else "Salvar comportamento…") },
                onClick = { edit(null, if (selected?.isBuiltIn == true) "${selected.name} (cópia)" else "") })
            if (selected != null && !selected.isBuiltIn) {
                DropdownMenuItem(text = { Text("Atualizar preset…") }, onClick = { edit(selected.id, selected.name) })
                DropdownMenuItem(text = { Text("Excluir preset") }, onClick = {
                    menu = false
                    if (ctrl.removeBehaviorPreset(selected.id)) { setError(null); onChanged() }
                    else setError("Não foi possível excluir o preset.")
                })
            }
            for ((title, items) in listOf("Personalizados" to presets.filterNot { it.isBuiltIn },
                "Prontos do Esenho" to presets.filter { it.isBuiltIn })) {
                if (items.isEmpty()) continue
                HorizontalDivider()
                Text(title, Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                items.forEach { preset ->
                    DropdownMenuItem(
                        modifier = Modifier.semantics { contentDescription = preset.name },
                        text = {
                            Column {
                                Text(preset.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (preset.description.isNotBlank()) {
                                    Text(
                                        preset.description,
                                        fontSize = 11.sp,
                                        lineHeight = 14.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        },
                        onClick = {
                            menu = false
                            if (ctrl.applyBehaviorPreset(preset.id)) onChanged()
                        },
                    )
                }
            }
        }
    }
    if (onError == null && !dialog && error != null) Text(error!!, color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.labelSmall)
    if (dialog) {
        val duplicate = presets.any { it.id != replaceId && it.name.equals(name.trim(), ignoreCase = true) }
        WorkspaceAlertDialog(onDismissRequest = { dialog = false; setError(null) },
            title = { Text(if (replaceId == null) "Salvar comportamento" else "Atualizar comportamento") },
            text = {
                Column {
                    OutlinedTextField(name, { name = it.take(60); setError(null) }, singleLine = true,
                        label = { Text("Nome do comportamento") }, modifier = Modifier.fillMaxWidth().semantics {
                            contentDescription = "Nome do comportamento"
                        },
                        isError = duplicate || error != null)
                    Text(error ?: if (duplicate) "Já existe um preset com esse nome." else "Conserva a cor e o pincel atuais.",
                        style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank() && !duplicate, onClick = {
                    if (ctrl.saveBehaviorPreset(name, replaceId) != null) {
                        dialog = false
                        setError(null)
                        onChanged()
                    } else setError("Não foi possível salvar o preset.")
                }) { Text("Salvar") }
            },
            dismissButton = { TextButton(onClick = { dialog = false; setError(null) }) { Text("Cancelar") } })
    }
}
