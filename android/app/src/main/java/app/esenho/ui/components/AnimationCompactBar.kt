package app.esenho.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.esenho.nativeengine.EsenhoEngine

/** Transport stays visible; a bounded frame window follows the current frame. */
@Composable
fun AnimationCompactBar(
    engine: EsenhoEngine,
    revision: Int,
    onChanged: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var currentIdx by remember { mutableIntStateOf(engine.currentFrameIndex) }
    var frameCount by remember { mutableIntStateOf(engine.animationFrames.size) }
    var playing by remember { mutableStateOf(engine.isAnimationPlaying) }
    var fps by remember { mutableIntStateOf(engine.animationFps) }
    var onionSkin by remember { mutableStateOf(engine.onionSkinEnabled) }
    var loop by remember { mutableStateOf(engine.animationLoop) }
    var fpsMenu by remember { mutableStateOf(false) }
    var frameMenuIdx by remember { mutableIntStateOf(-1) }
    var settingsMenu by remember { mutableStateOf(false) }
    var allFrames by remember { mutableStateOf(false) }

    fun sync() {
        currentIdx = engine.currentFrameIndex
        frameCount = engine.animationFrames.size
        playing = engine.isAnimationPlaying
        fps = engine.animationFps
        onionSkin = engine.onionSkinEnabled
        loop = engine.animationLoop
        onChanged()
    }

    LaunchedEffect(revision) {
        currentIdx = engine.currentFrameIndex
        frameCount = engine.animationFrames.size
        playing = engine.isAnimationPlaying
        fps = engine.animationFps
        onionSkin = engine.onionSkinEnabled
        loop = engine.animationLoop
    }

    fun goTo(index: Int) {
        engine.isAnimationPlaying = false
        if (frameCount > 0) engine.restoreFrame((index % frameCount + frameCount) % frameCount)
        sync()
    }

    val currentDuration = engine.animationFrames.getOrNull(currentIdx)?.duration?.coerceAtLeast(1) ?: 1

    Surface(modifier = modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface) {
        Column {
            CompactBarSurface(wrapContent = true) {
                // Keep the three transport buttons together when the bar wraps.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { goTo(currentIdx - 1) }, enabled = frameCount > 0,
                        modifier = Modifier.size(WorkspaceStyle.ButtonSize)) {
                        Icon(Icons.Default.SkipPrevious, "Quadro anterior", Modifier.size(18.dp))
                    }
                    FilledIconButton(
                        onClick = {
                            if (playing) engine.isAnimationPlaying = false else engine.startAnimationPlayback()
                            sync()
                        },
                        enabled = frameCount > 0,
                        modifier = Modifier.size(WorkspaceStyle.ButtonSize),
                    ) {
                        Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                            if (playing) "Pausar" else "Reproduzir", Modifier.size(18.dp))
                    }
                    IconButton(onClick = { goTo(currentIdx + 1) }, enabled = frameCount > 0,
                        modifier = Modifier.size(WorkspaceStyle.ButtonSize)) {
                        Icon(Icons.Default.SkipNext, "Próximo quadro", Modifier.size(18.dp))
                    }
                }
                IconButton(onClick = { engine.addAnimationFrame(); sync() }, modifier = Modifier.size(WorkspaceStyle.ButtonSize)) {
                    Icon(Icons.Default.Add, "Novo quadro", Modifier.size(18.dp))
                }
                Box {
                    WorkspaceBarSelector("$fps fps", "Velocidade da animação") { fpsMenu = true }
                    DropdownMenu(fpsMenu, { fpsMenu = false }) {
                        listOf(4, 6, 8, 12, 15, 24, 30, 48, 60).forEach { rate ->
                            DropdownMenuItem(
                                text = { Text("$rate fps") },
                                trailingIcon = if (fps == rate) { { Icon(Icons.Default.Check, null) } } else null,
                                onClick = { engine.animationFps = rate; fpsMenu = false; sync() },
                            )
                        }
                    }
                }
                Box {
                    WorkspaceBarSelector("Ajustes", "Ajustes de animação") { settingsMenu = true }
                    DropdownMenu(settingsMenu, { settingsMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Onion Skin (transparência de quadros)") },
                            trailingIcon = if (onionSkin) { { Icon(Icons.Default.Check, null) } } else null,
                            onClick = { engine.onionSkinEnabled = !onionSkin; sync() },
                        )
                        DropdownMenuItem(
                            text = { Text("Repetir em loop") },
                            trailingIcon = if (loop) { { Icon(Icons.Default.Check, null) } } else null,
                            onClick = { engine.animationLoop = !loop; sync() },
                        )
                        HorizontalDivider()
                        FrameDurationControl(currentDuration, frameCount > 0) { duration ->
                            engine.setCurrentFrameDuration(duration)
                            sync()
                        }
                        DropdownMenuItem(text = { Text("Duplicar quadro") }, enabled = frameCount > 0,
                            onClick = { settingsMenu = false; engine.duplicateAnimationFrame(); sync() })
                        DropdownMenuItem(text = { Text("Mover quadro para esquerda") }, enabled = currentIdx > 0,
                            onClick = { settingsMenu = false; engine.moveAnimationFrame(currentIdx, currentIdx - 1); sync() })
                        DropdownMenuItem(text = { Text("Mover quadro para direita") }, enabled = currentIdx < frameCount - 1,
                            onClick = { settingsMenu = false; engine.moveAnimationFrame(currentIdx, currentIdx + 1); sync() })
                        DropdownMenuItem(text = { Text("Limpar quadro atual") }, enabled = frameCount > 0,
                            onClick = { settingsMenu = false; engine.clearCurrentAnimationFrame(); sync() })
                        DropdownMenuItem(text = { Text("Excluir quadro") }, enabled = frameCount > 1,
                            onClick = { settingsMenu = false; engine.deleteAnimationFrame(); sync() })
                    }
                }
            }

            BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp)) {
                val capacity = ((maxWidth - 120.dp) / 66.dp).toInt().coerceAtLeast(0)
                val visible = compactCollectionRange(frameCount, currentIdx, capacity)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Box {
                        WorkspaceBarSelector(
                            if (frameCount > 0) "Todos ($frameCount)" else "Sem quadros",
                            "Todos os quadros",
                            modifier = Modifier.width(116.dp),
                            icon = Icons.Default.Movie,
                        ) { allFrames = true }
                        DropdownMenu(allFrames, { allFrames = false }) {
                            Text("Todos os quadros ($frameCount)", Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.labelMedium)
                            repeat(frameCount) { index ->
                                val duration = engine.animationFrames.getOrNull(index)?.duration?.coerceAtLeast(1) ?: 1
                                DropdownMenuItem(
                                    text = { Text("Quadro ${index + 1}${if (duration > 1) " · ${duration}x" else ""}") },
                                    trailingIcon = if (index == currentIdx) { { Icon(Icons.Default.Check, null) } } else null,
                                    onClick = { allFrames = false; frameMenuIdx = -1; goTo(index) },
                                )
                            }
                        }
                    }
                    visible.forEach { index ->
                        val isCurrent = index == currentIdx
                        val duration = engine.animationFrames.getOrNull(index)?.duration?.coerceAtLeast(1) ?: 1
                        Box {
                            Box(
                                Modifier.width(64.dp).height(32.dp).clip(RoundedCornerShape(WorkspaceStyle.ItemRadius))
                                    .background(if (isCurrent) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable { if (isCurrent) frameMenuIdx = index else goTo(index) }
                                    .semantics { contentDescription = "Quadro ${index + 1}, duração ${duration}x" },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("${index + 1}${if (duration > 1) " · ${duration}x" else ""}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal),
                                    color = if (isCurrent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            DropdownMenu(frameMenuIdx == index, { frameMenuIdx = -1 }) {
                                FrameDurationControl(duration, isCurrent) { value -> engine.setCurrentFrameDuration(value); sync() }
                                HorizontalDivider()
                                DropdownMenuItem(text = { Text("Duplicar quadro") },
                                    onClick = { frameMenuIdx = -1; engine.duplicateAnimationFrame(); sync() })
                                DropdownMenuItem(text = { Text("Limpar quadro") },
                                    onClick = { frameMenuIdx = -1; engine.clearCurrentAnimationFrame(); sync() })
                                DropdownMenuItem(text = { Text("Excluir quadro") }, enabled = frameCount > 1,
                                    onClick = { frameMenuIdx = -1; engine.deleteAnimationFrame(); sync() })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FrameDurationControl(duration: Int, enabled: Boolean, onDuration: (Int) -> Unit) {
    Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Duração: ${duration}x", style = MaterialTheme.typography.labelMedium)
        IconButton(onClick = { onDuration((duration - 1).coerceAtLeast(1)) }, enabled = enabled && duration > 1,
            modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Remove, "Diminuir duração do quadro", Modifier.size(18.dp))
        }
        IconButton(onClick = { onDuration((duration + 1).coerceAtMost(16)) }, enabled = enabled && duration < 16,
            modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Add, "Aumentar duração do quadro", Modifier.size(18.dp))
        }
    }
}
