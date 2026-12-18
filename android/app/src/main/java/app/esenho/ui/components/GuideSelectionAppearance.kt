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
    val paint = selected.filter { !it.locked && it.applyMode in listOf(VectorGuideApplyMode.STROKE,
        VectorGuideApplyMode.BRUSH_FILL, VectorGuideApplyMode.SOLID_FILL) }
    val styled = paint.filter { it.appearance != null && (it.applyMode == VectorGuideApplyMode.SOLID_FILL || it.appearance!!.hasBrush) }
    val brushes = styled.filter { it.applyMode != VectorGuideApplyMode.SOLID_FILL }
    fun update(change: GuideAppearanceChange) { engine.updateSelectedGuideAppearance(change); onChanged() }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Aparência (${selected.size} guias)", style = MaterialTheme.typography.titleSmall)
        if (selected.any { it.locked }) Text("${selected.count { it.locked }} bloqueadas", style = MaterialTheme.typography.labelSmall)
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
        flag("Renderizar seleção", paint.map { it.rendersAppearance }, paint.isNotEmpty()) { GuideAppearanceChange(enabled = it) }
        flag("Inverter direção", brushes.map { it.appearance!!.reversed }, brushes.isNotEmpty()) { GuideAppearanceChange(reversed = it) }
        flag("Escalar espessura", brushes.map { it.appearance!!.scaleWidth }, brushes.isNotEmpty()) { GuideAppearanceChange(scaleWidth = it) }
    }
}
