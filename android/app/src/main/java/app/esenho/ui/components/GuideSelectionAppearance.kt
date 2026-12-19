package app.esenho.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import app.esenho.nativeengine.*

@Composable
internal fun GuideSelectionAppearance(engine: EsenhoEngine, onChanged: () -> Unit) {
    val selected = engine.selectedVectorGuides()
    val lockedCount = selected.count { it.locked }
    val incompatibleCount = selected.count { !it.locked && !it.supportsAppearance }
    val brushes = selected.filter { !it.locked && it.usesBrushAppearance && it.appearance?.hasBrush == true }
    val engineSummary = brushes.map { it.appearance!!.engineId }.distinct().let { engines ->
        when {
            engines.isEmpty() -> null
            engines.size == 1 -> "Motor: ${brushes.first().appearance!!.name}"
            else -> "Motores: Misto (${engines.size})"
        }
    }
    fun update(change: GuideAppearanceChange) { engine.updateSelectedGuideAppearance(change); onChanged() }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Editando ${selected.size} guias", style = MaterialTheme.typography.titleSmall)
        if (lockedCount > 0) Text("$lockedCount bloqueadas", style = MaterialTheme.typography.labelSmall)
        if (incompatibleCount > 0) Text("$incompatibleCount incompatíveis (lente)", style = MaterialTheme.typography.labelSmall)
        engineSummary?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Text(
            "Ajustes raster alteram só a propriedade tocada. Trocar de pincel preserva cor, semente, direção e escala.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        @Composable
        fun flag(label: String, values: List<Boolean>, enabled: Boolean, change: (Boolean) -> GuideAppearanceChange) {
            val state = if (values.distinct().size > 1) ToggleableState.Indeterminate
                else if (values.firstOrNull() == true) ToggleableState.On else ToggleableState.Off
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).triStateToggleable(state, enabled = enabled, role = Role.Checkbox,
                onClick = { update(change(state != ToggleableState.On)) }).semantics { contentDescription = label },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
                if (state == ToggleableState.Indeterminate) Text("Misto", style = MaterialTheme.typography.labelSmall)
                TriStateCheckbox(state, onClick = null, enabled = enabled)
            }
        }
        flag("Inverter direção", brushes.map { it.appearance!!.reversed }, brushes.isNotEmpty()) { GuideAppearanceChange(reversed = it) }
        flag("Escalar espessura", brushes.map { it.appearance!!.scaleWidth }, brushes.isNotEmpty()) { GuideAppearanceChange(scaleWidth = it) }
    }
}
