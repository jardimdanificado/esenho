package app.esenho.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.esenho.nativeengine.EsenhoEngine

/** Compact, intuitive animation timeline & transport bar. */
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
    var moreMenu by remember { mutableStateOf(false) }
    val timelineState = rememberLazyListState()

    LaunchedEffect(revision) {
        currentIdx = engine.currentFrameIndex
        frameCount = engine.animationFrames.size
        playing = engine.isAnimationPlaying
        fps = engine.animationFps
        onionSkin = engine.onionSkinEnabled
        loop = engine.animationLoop
    }

    LaunchedEffect(currentIdx, frameCount) {
        if (currentIdx in 0 until frameCount) {
            timelineState.animateScrollToItem(currentIdx)
        }
    }

    fun sync() {
        currentIdx = engine.currentFrameIndex
        frameCount = engine.animationFrames.size
        onionSkin = engine.onionSkinEnabled
        loop = engine.animationLoop
        onChanged()
    }

    fun goTo(index: Int) {
        playing = false
        engine.isAnimationPlaying = false
        if (frameCount > 0) engine.restoreFrame((index % frameCount + frameCount) % frameCount)
        sync()
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            // Row 1: Transport, Frame ops, Onion Skin, Loop, FPS
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    if (frameCount > 0) "${currentIdx + 1}/$frameCount" else "—/0",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                IconButton(onClick = { goTo(currentIdx - 1) }, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Default.SkipPrevious, "Quadro anterior", Modifier.size(17.dp))
                }
                FilledIconButton(
                    onClick = {
                        playing = !playing
                        if (playing) engine.startAnimationPlayback()
                        else engine.isAnimationPlaying = false
                    },
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                        if (playing) "Pausar" else "Reproduzir",
                        Modifier.size(16.dp),
                    )
                }
                IconButton(onClick = { goTo(currentIdx + 1) }, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Default.SkipNext, "Próximo quadro", Modifier.size(17.dp))
                }

                VerticalDivider(Modifier.height(18.dp).padding(horizontal = 2.dp))

                IconButton(
                    onClick = { engine.addAnimationFrame(); sync() },
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(Icons.Default.Add, "Novo quadro", Modifier.size(17.dp))
                }
                IconButton(
                    onClick = { engine.duplicateAnimationFrame(); sync() },
                    enabled = frameCount > 0,
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(Icons.Default.ContentCopy, "Duplicar quadro", Modifier.size(15.dp))
                }
                IconButton(
                    onClick = { engine.deleteAnimationFrame(); sync() },
                    enabled = frameCount > 1,
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(Icons.Default.DeleteOutline, "Excluir quadro", Modifier.size(16.dp))
                }

                VerticalDivider(Modifier.height(18.dp).padding(horizontal = 2.dp))

                FilledIconToggleButton(
                    checked = onionSkin,
                    onCheckedChange = {
                        engine.onionSkinEnabled = it
                        sync()
                    },
                    modifier = Modifier.size(30.dp),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconToggleButtonColors(
                        containerColor = Color.Transparent,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                ) {
                    Icon(Icons.Default.Layers, "Onion Skin (transparência de quadros)", Modifier.size(16.dp))
                }

                FilledIconToggleButton(
                    checked = loop,
                    onCheckedChange = {
                        engine.animationLoop = it
                        sync()
                    },
                    modifier = Modifier.size(30.dp),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconToggleButtonColors(
                        containerColor = Color.Transparent,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                ) {
                    Icon(Icons.Default.Repeat, "Repetir em loop", Modifier.size(16.dp))
                }

                Box {
                    TextButton(
                        onClick = { fpsMenu = true },
                        contentPadding = PaddingValues(horizontal = 6.dp),
                        modifier = Modifier.height(28.dp),
                    ) {
                        Text("$fps fps ▾", style = MaterialTheme.typography.labelSmall)
                    }
                    DropdownMenu(fpsMenu, { fpsMenu = false }) {
                        listOf(4, 6, 8, 12, 15, 24, 30, 48, 60).forEach { rate ->
                            DropdownMenuItem(
                                text = { Text("$rate fps") },
                                trailingIcon = if (fps == rate) {
                                    { Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }
                                } else null,
                                onClick = {
                                    fps = rate
                                    engine.animationFps = rate
                                    fpsMenu = false
                                    onChanged()
                                },
                            )
                        }
                    }
                }

                Box {
                    IconButton(onClick = { moreMenu = true }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.MoreVert, "Mais opções de animação", Modifier.size(16.dp))
                    }
                    DropdownMenu(moreMenu, { moreMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Mover quadro para esquerda") },
                            enabled = currentIdx > 0,
                            onClick = {
                                engine.moveAnimationFrame(currentIdx, currentIdx - 1)
                                moreMenu = false
                                sync()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Mover quadro para direita") },
                            enabled = currentIdx < frameCount - 1,
                            onClick = {
                                engine.moveAnimationFrame(currentIdx, currentIdx + 1)
                                moreMenu = false
                                sync()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Limpar quadro atual") },
                            enabled = frameCount > 0,
                            onClick = {
                                engine.clearCurrentAnimationFrame()
                                moreMenu = false
                                sync()
                            },
                        )
                    }
                }
            }

            // Row 2: Frame Timeline Strip (tap active frame for duration & frame actions)
            LazyRow(
                state = timelineState,
                modifier = Modifier.fillMaxWidth().height(32.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(frameCount, key = { it }) { index ->
                    val isCurrent = index == currentIdx
                    val duration = engine.animationFrames.getOrNull(index)?.duration?.coerceAtLeast(1) ?: 1
                    Box {
                        Box(
                            Modifier
                                .widthIn(min = 34.dp)
                                .height(28.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    if (isCurrent) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                )
                                .then(
                                    if (isCurrent) Modifier.border(
                                        1.5.dp,
                                        MaterialTheme.colorScheme.primary,
                                        RoundedCornerShape(4.dp),
                                    ) else Modifier
                                )
                                .clickable {
                                    if (isCurrent) frameMenuIdx = index else goTo(index)
                                }
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    "${index + 1}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                    ),
                                    color = if (isCurrent) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (duration > 1) {
                                    Text(
                                        "${duration}x",
                                        fontSize = 9.sp,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                        DropdownMenu(
                            expanded = frameMenuIdx == index,
                            onDismissRequest = { frameMenuIdx = -1 },
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text("Duração: ${duration}x", style = MaterialTheme.typography.labelMedium)
                                        OutlinedButton(
                                            onClick = {
                                                engine.setCurrentFrameDuration((duration - 1).coerceAtLeast(1))
                                                sync()
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                            modifier = Modifier.height(26.dp),
                                        ) { Text("-") }
                                        OutlinedButton(
                                            onClick = {
                                                engine.setCurrentFrameDuration((duration + 1).coerceAtMost(16))
                                                sync()
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                            modifier = Modifier.height(26.dp),
                                        ) { Text("+") }
                                    }
                                },
                                onClick = {},
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Duplicar quadro") },
                                onClick = {
                                    frameMenuIdx = -1
                                    engine.duplicateAnimationFrame()
                                    sync()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Limpar quadro") },
                                onClick = {
                                    frameMenuIdx = -1
                                    engine.clearCurrentAnimationFrame()
                                    sync()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Excluir quadro") },
                                enabled = frameCount > 1,
                                onClick = {
                                    frameMenuIdx = -1
                                    engine.deleteAnimationFrame()
                                    sync()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
