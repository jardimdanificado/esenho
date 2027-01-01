package app.esenho.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import app.esenho.nativeengine.EsenhoEngine

@Composable
internal fun StrokeSelectionAppearance(engine: EsenhoEngine, onChanged: () -> Unit) {
    Text(
        "Cada traço mantém seu pincel e sua cor. Edições atualizam os objetos selecionados.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
