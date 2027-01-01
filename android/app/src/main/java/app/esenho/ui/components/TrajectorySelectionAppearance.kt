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
internal fun TrajectorySelectionAppearance(engine: EsenhoEngine, onChanged: () -> Unit) {
    val selected = engine.selectedVectorTrajectories()
    Text(
        "Trajetórias usam o pincel, a cor e a ferramenta atuais do editor ao aplicar.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
