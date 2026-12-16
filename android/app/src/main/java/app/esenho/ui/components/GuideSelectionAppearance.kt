package app.esenho.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import app.esenho.nativeengine.*
import kotlin.math.roundToInt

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
            Row(Modifier.fillMaxWidth().triStateToggleable(state, enabled = enabled, role = Role.Checkbox,
                onClick = { update(change(state != ToggleableState.On)) }).semantics { contentDescription = label },
                verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
                if (state == ToggleableState.Indeterminate) Text("Misto", style = MaterialTheme.typography.labelSmall)
                TriStateCheckbox(state, onClick = null, enabled = enabled)
            }
        }
        flag("Renderizar seleção", paint.map { it.rendersAppearance }, paint.isNotEmpty()) { GuideAppearanceChange(enabled = it) }
        val colors = styled.map { it.appearance!!.color }.distinct()
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            colors.take(5).forEach { Box(Modifier.size(14.dp).background(Color(it), CircleShape)) }
            Text(if (colors.size > 1) "Cores mistas" else "Cor", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
            TextButton(enabled = styled.isNotEmpty(), onClick = { update(GuideAppearanceChange(color = engine.currentColor)) }) { Text("Usar cor atual") }
        }
        @Composable
        fun parameter(label: String, guides: List<VectorGuideObject>, id: Int) {
            val values = guides.map { it.appearance!!.params[id] }
            var touched by remember(guides.map { it.id to it.appearance }, id) { mutableStateOf(false) }
            var value by remember(guides.map { it.id to it.appearance }, id) { mutableFloatStateOf(values.average().takeIf { it.isFinite() }?.toFloat() ?: 0f) }
            val mixed = !touched && values.distinct().size > 1
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(label, style = MaterialTheme.typography.labelSmall)
                Text(if (mixed) "Misto" else "${value.roundToInt()}" + if (id == 1) " px" else "%", style = MaterialTheme.typography.labelSmall)
            }
            key(guides.map { it.id to it.appearance }, id) {
                WorkspaceSlider(value, { touched = true; value = it }, Modifier.fillMaxWidth().semantics {
                    contentDescription = "$label da seleção"
                    if (mixed) stateDescription = "Misto"
                }, if (id == 1) 1f..100f else 0f..100f, enabled = guides.isNotEmpty(), onValueChangeFinished = {
                    if (touched) update(when (id) {
                        1 -> GuideAppearanceChange(size = value.roundToInt())
                        2 -> GuideAppearanceChange(opacity = value.roundToInt())
                        else -> GuideAppearanceChange(flow = value.roundToInt())
                    })
                })
            }
        }
        parameter("Tamanho", brushes, 1)
        parameter("Opacidade", styled, 2)
        parameter("Fluxo", brushes, 4)
        flag("Inverter direção", brushes.map { it.appearance!!.reversed }, brushes.isNotEmpty()) { GuideAppearanceChange(reversed = it) }
        flag("Escalar espessura", brushes.map { it.appearance!!.scaleWidth }, brushes.isNotEmpty()) { GuideAppearanceChange(scaleWidth = it) }
    }
}
