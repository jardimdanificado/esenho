package app.esenho.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import app.esenho.nativeengine.EsenhoEngine

@Composable
internal fun StrokeSelectionAppearance(engine: EsenhoEngine, onChanged: () -> Unit) {
    Text(
        "Edite o pincel e os parâmetros na barra para atualizar os traços selecionados. Objetos bloqueados são preservados.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
