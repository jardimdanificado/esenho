package app.esenho.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import app.esenho.nativeengine.EsenhoNativeBridge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.esenho.R
import app.esenho.nativeengine.BrushPresetModel
import app.esenho.nativeengine.EsenhoEngine
import app.esenho.nativeengine.JsProceduralBrushDef

@Composable
internal fun brushIcon(brush: LibraryBrush): ImageVector {
    if (brush.script != null) return Icons.Default.Code
    return when (brush.group) {
        CUSTOM_BRUSHES -> Icons.Default.Brush
        "Esboço & Lápis" -> Icons.Default.Edit
        "Tinta & Caneta" -> Icons.Default.Draw
        "Pintura & Óleo" -> Icons.Default.Palette
        "Marcadores" -> Icons.Default.Highlight
        "Carvão & Pastel" -> Icons.Default.Brush
        "Aerógrafo" -> Icons.Default.Air
        "Aquarela" -> Icons.Default.WaterDrop
        "Luz & FX" -> Icons.Default.AutoAwesome
        "Física & Fluidos" -> Icons.Default.Waves
        "Biológico & Orgânico" -> Icons.Default.Spa
        "Cosmos & Ciência" -> Icons.Default.Psychology
        "Texturas" -> Icons.Default.Grain
        "Mistura & Smudge" -> Icons.Default.BlurOn
        "Borrachas" -> ImageVector.vectorResource(R.drawable.ic_eraser)
        else -> Icons.Default.Brush
    }
}

@Composable
fun CompactBrushPicker(
    engine: EsenhoEngine,
    favoriteBrushIds: Set<String>,
    revision: Int,
    onToggleFavorite: (String) -> Unit,
    onBrushUpdated: () -> Unit,
    onTune: () -> Unit,
) {
    var searchQuery by remember { mutableStateOf("") }
    var favoritesOnly by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var categoryMenuExpanded by remember { mutableStateOf(false) }
    var showJsBrushEditor by remember { mutableStateOf(false) }
    var editingJsBrush by remember { mutableStateOf<JsProceduralBrushDef?>(null) }
    val library = remember(engine, revision, engine.jsBrushesRevision) {
        engine.brushLibrary().sortedWith(compareBy<LibraryBrush> { it.group != CUSTOM_BRUSHES }
            .thenBy { it.group }.thenBy { it.name.lowercase() })
    }
    val categories = remember(library) { listOf(null) + library.map { it.group }.distinct() }
    val category = selectedCategory?.takeIf { it in categories }
    val filtered = remember(library, searchQuery, category, favoritesOnly, favoriteBrushIds) {
        val query = searchQuery.trim()
        library.filter { it.matches(query, category, if (favoritesOnly) favoriteBrushIds else null) }
    }
    val listState = rememberLazyListState()
    LaunchedEffect(searchQuery, category, favoritesOnly) {
        val activeIndex = if (searchQuery.isBlank() && category == null && !favoritesOnly) {
            filtered.indexOfFirst { it.id == engine.activeBrushId }
        } else 0
        listState.scrollToItem((activeIndex - 2).coerceAtLeast(0))
    }
    Column(Modifier.fillMaxWidth().heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Surface(
                modifier = Modifier.weight(1f).height(28.dp),
                shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            ) {
                Row(
                    Modifier.fillMaxSize().padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.Default.Search, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (searchQuery.isEmpty()) {
                            Text("Buscar...", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurface),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        Icon(
                            Icons.Default.Close,
                            "Limpar",
                            Modifier.size(13.dp).clickable { searchQuery = "" },
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Box(Modifier.widthIn(max = 128.dp)) {
                Surface(
                    shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.height(28.dp).clickable { categoryMenuExpanded = true },
                ) {
                    Row(
                        Modifier.padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(category ?: "Todos", Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Icon(Icons.Default.ArrowDropDown, null, Modifier.size(14.dp))
                    }
                }
                DropdownMenu(expanded = categoryMenuExpanded, onDismissRequest = { categoryMenuExpanded = false }) {
                    categories.forEach { cat ->
                        DropdownMenuItem(
                            text = { Text(cat ?: "Todos", style = MaterialTheme.typography.labelMedium) },
                            onClick = {
                                selectedCategory = cat
                                categoryMenuExpanded = false
                            },
                        )
                    }
                }
            }
            IconButton(onClick = { favoritesOnly = !favoritesOnly }, modifier = Modifier.size(28.dp)) {
                Icon(
                    if (favoritesOnly) Icons.Default.Star else Icons.Default.StarBorder,
                    "Favoritos",
                    Modifier.size(16.dp),
                    tint = if (favoritesOnly) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = {
                editingJsBrush = null
                showJsBrushEditor = true
            }, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.Code, "Novo pincel JS", Modifier.size(18.dp))
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            if (filtered.isEmpty()) item {
                Text("Nenhum pincel encontrado.", Modifier.padding(vertical = 12.dp),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(filtered, key = { it.id }) { brush ->
                BrushItemCard(
                    brush = brush,
                    isSelected = engine.activeBrushId == brush.id,
                    isFavorite = brush.id in favoriteBrushIds,
                    onFavoriteClick = { onToggleFavorite(brush.id) },
                    onClick = { if (brush.select(engine)) onBrushUpdated() },
                    onTuneClick = onTune,
                    onEdit = { editingJsBrush = it; showJsBrushEditor = true },
                    onDelete = {
                        engine.deleteJsBrush(it.id)
                        if (brush.id in favoriteBrushIds && it !in engine.jsBrushCatalog) onToggleFavorite(brush.id)
                        onBrushUpdated()
                    },
                )
            }
        }
    }
    if (showJsBrushEditor) {
        JsProceduralBrushDialog(
            engine = engine,
            initial = editingJsBrush,
            onSaved = {
                selectedCategory = CUSTOM_BRUSHES
                searchQuery = ""
                favoritesOnly = false
                onBrushUpdated()
                showJsBrushEditor = false
            },
            onDismiss = { showJsBrushEditor = false },
        )
    }
}

@Composable
private fun BrushItemCard(
    brush: LibraryBrush,
    isSelected: Boolean,
    isFavorite: Boolean,
    onFavoriteClick: () -> Unit,
    onClick: () -> Unit,
    onTuneClick: () -> Unit,
    onEdit: (JsProceduralBrushDef) -> Unit,
    onDelete: (JsProceduralBrushDef) -> Unit,
) {
    Surface(
        modifier =
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(WorkspaceStyle.ItemRadius))
                .clickable { onClick() },
        color =
            if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier.size(22.dp)
                        .clip(CircleShape)
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant
                        ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = brushIcon(brush),
                    contentDescription = null,
                    tint =
                        if (isSelected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(13.dp),
                )
            }

            Spacer(modifier = Modifier.width(5.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = brush.name,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color =
                        if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = brush.group,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }

            brush.script?.let { js ->
                IconButton(onClick = { onEdit(js) }, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Default.Edit, "Editar pincel JS", Modifier.size(16.dp))
                }
                IconButton(onClick = { onDelete(js) }, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Default.Delete, "Excluir pincel JS", Modifier.size(16.dp))
                }
            }
            IconButton(onClick = onFavoriteClick, modifier = Modifier.size(24.dp)) {
                Icon(
                    imageVector = if (isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                    contentDescription =
                        if (isFavorite) "Remover dos favoritos" else "Adicionar aos favoritos",
                    tint =
                        if (isFavorite) Color(0xFFFFC107)
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }

            if (isSelected) {
                IconButton(onClick = onTuneClick, modifier = Modifier.size(24.dp)) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = "Ajustar",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

enum class PresetTunerTab(val title: String) {
    COMMON("Geral"),
    SPECIFIC("Pincel"),
    CURVES("Curvas"),
    TIP("Ponta"),
    DYNAMICS("Dinâmica"),
    TEXTURE("Textura"),
    PHYSICS("Física"),
    REALISM("Realismo"),
    JITTER("Jitter"),
}

/** Grouped sections of the brush properties editor. */
enum class BrushSection(val title: String) {
    BASIC("Básico"),
    SHAPE("Forma"),
    DYNAMICS("Dinâmica"),
    TEXTURE("Textura"),
    PAINT("Tinta"),
    CURVES("Curvas"),
}

val BUILTIN_SHAPES =
    listOf(
        "circle" to "Círculo",
        "soft_round" to "Redondo Suave",
        "square" to "Quadrado",
        "chisel" to "Cinzel",
        "calligraphy" to "Caligrafia",
        "charcoal" to "Carvão",
        "bristle" to "Cerdas",
        "dry_brush" to "Pincel Seco",
        "fan" to "Leque (Fan)",
        "rake" to "Rake",
        "dagger" to "Adaga / Dagger",
        "oval" to "Oval",
        "pixel" to "Pixel",
        "splatter" to "Splatter",
        "stipple" to "Pontilhado",
        "cloud" to "Nuvem",
        "star" to "Estrela",
        "triangle" to "Triângulo",
        "diamond" to "Diamante",
    )

val BUILTIN_TEXTURES =
    listOf(
        "none" to "Nenhuma",
        "paper" to "Papel Natural",
        "canvas" to "Tela / Canvas",
        "watercolor" to "Papel Aquarela",
        "charcoal_tooth" to "Dente Carvão",
        "pastel_board" to "Pastel Board",
        "washi" to "Papel Washi",
        "rough_plaster" to "Gesso Áspero",
        "sandpaper" to "Lixa de Papel",
        "sponge" to "Esponja",
        "bark" to "Casca de Árvore",
        "wood" to "Madeira",
        "marble" to "Mármore",
        "cracked_earth" to "Terra Rachada",
        "crackle" to "Craquelado",
        "crosshatch_fine" to "Hachura Fina",
        "engraving_lines" to "Linhas Gravura",
        "manga_dots" to "Pontos Mangá",
        "grunge" to "Grunge Distress",
        "linen" to "Linho",
        "denim" to "Jeans Denim",
        "stipple_noise" to "Ruído Orgânico",
        "spatter_drops" to "Gotas Salpicos",
        "salt_bloom" to "Efeito Sal",
    )

val DAB_BLEND_NAMES =
    listOf("Normal", "Multiplicar", "Tela", "Sobrepor", "Subexposição", "Adicionar")

@Composable
internal fun CompactOptionDropdown(
    title: String,
    selectedKey: String,
    options: List<Pair<String, String>>,
    trackingId: Int? = null,
    onSelected: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxWidth()) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
            modifier = Modifier.fillMaxWidth().height(28.dp).clickable { expanded = true },
        ) {
            Row(
                Modifier.fillMaxHeight().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(title, modifier = Modifier.weight(1f), fontSize = 11.sp, maxLines = 1)
                Text(
                    options.firstOrNull { it.first == selectedKey }?.second ?: selectedKey,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
                TrackParameterButton(trackingId)
                Icon(Icons.Default.ArrowDropDown, null, Modifier.size(16.dp))
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (key, label) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    trailingIcon =
                        if (key == selectedKey) {
                            { Icon(Icons.Default.Check, null) }
                        } else null,
                    onClick = {
                        onSelected(key)
                        expanded = false
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BrushPropertiesPanel(
    engine: EsenhoEngine,
    preset: BrushPresetModel?,
    onBrushUpdated: () -> Unit,
    onBack: () -> Unit,
    requestedSection: BrushSection? = null,
) {
    val brush = engine.selectedBrush
    val brushKey = engine.activeBrushId
    var section by remember(brushKey) { mutableStateOf(BrushSection.BASIC) }
    LaunchedEffect(requestedSection) {
        if (requestedSection != null) section = requestedSection
    }
    // Only the parametric kernel consumes the tip, dynamics, texture and paint settings.
    val sections =
        when {
            brush != null -> listOf(BrushSection.BASIC)
            preset != null ->
                listOf(
                    BrushSection.BASIC,
                    BrushSection.SHAPE,
                    BrushSection.DYNAMICS,
                    BrushSection.TEXTURE,
                    BrushSection.PAINT,
                )
            else -> listOf(BrushSection.BASIC)
        }
    val sectionTabs =
        when (section) {
            BrushSection.BASIC -> listOf(PresetTunerTab.COMMON)
            BrushSection.SHAPE -> listOf(PresetTunerTab.TIP)
            BrushSection.DYNAMICS -> listOf(PresetTunerTab.DYNAMICS, PresetTunerTab.JITTER)
            BrushSection.TEXTURE -> listOf(PresetTunerTab.TEXTURE)
            BrushSection.PAINT -> listOf(PresetTunerTab.PHYSICS, PresetTunerTab.REALISM)
            BrushSection.CURVES -> listOf(PresetTunerTab.CURVES)
        }
    var tunerVersion by remember(brushKey) { mutableIntStateOf(0) }
    val currentSpecificValues = brush?.params?.map { it.currentVal }.orEmpty()
    val specificValues = remember(brushKey, tunerVersion, currentSpecificValues) { currentSpecificValues }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var presetNameInput by remember { mutableStateOf("") }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var saveErrorMessage by remember { mutableStateOf<String?>(null) }

    val updateParam: (Int, Int) -> Unit = { id, value ->
        engine.setPresetParam(id, value)
        tunerVersion++
        onBrushUpdated()
    }

    Column(Modifier.fillMaxWidth().heightIn(max = 380.dp)) {
        Row(Modifier.fillMaxWidth().height(32.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(32.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar à lista", Modifier.size(18.dp))
            }
            Text(engine.activeBrushDisplayName, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            key(brushKey) {
                if (preset != null || brush != null) {
                    var actionsMenu by remember { mutableStateOf(false) }
                    Box {
                        IconButton(
                            onClick = { actionsMenu = true },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(Icons.Default.MoreVert, "Ações do pincel", Modifier.size(18.dp))
                        }
                        DropdownMenu(actionsMenu, { actionsMenu = false }) {
                            if (preset != null) DropdownMenuItem(
                                text = { Text("Restaurar padrão") },
                                onClick = {
                                    actionsMenu = false
                                    engine.resetPresetToDefaults()
                                    tunerVersion++
                                    onBrushUpdated()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Salvar como preset...") },
                                onClick = {
                                    actionsMenu = false
                                    presetNameInput = "${preset?.name ?: brush?.title} (Cópia)"
                                    saveErrorMessage = null
                                    showSavePresetDialog = true
                                },
                            )
                            if (preset?.isCustom == true)
                                DropdownMenuItem(
                                    text = { Text("Excluir preset", color = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        actionsMenu = false
                                        showDeleteConfirmDialog = true
                                    },
                                )
                        }
                    }
                }
            }
        }

        if (showSavePresetDialog) {
            AlertDialog(
                onDismissRequest = { showSavePresetDialog = false },
                title = { Text("Salvar Preset", fontSize = 16.sp, fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        Text(
                            text = "Digite um nome para o preset com as configurações atuais:",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = presetNameInput,
                            onValueChange = {
                                presetNameInput = it
                                saveErrorMessage = null
                            },
                            label = { Text("Nome do Preset") },
                            isError = saveErrorMessage != null,
                            supportingText =
                                if (saveErrorMessage != null) {
                                    {
                                        Text(
                                            saveErrorMessage!!,
                                            color = MaterialTheme.colorScheme.error,
                                            fontSize = 11.sp,
                                        )
                                    }
                                } else null,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                },
                confirmButton = {
                    Button(shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
                        onClick = {
                            val trimmed = presetNameInput.trim()
                            if (trimmed.isEmpty()) {
                                saveErrorMessage = "O nome do preset não pode ser vazio"
                                return@Button
                            }
                            try {
                                engine.saveCurrentPresetAsCustom(trimmed)
                                tunerVersion++
                                onBrushUpdated()
                                showSavePresetDialog = false
                            } catch (e: Exception) {
                                saveErrorMessage = e.message ?: "Erro ao salvar preset"
                            }
                        }
                    ) {
                        Text("Salvar")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showSavePresetDialog = false }) { Text("Cancelar") }
                },
            )
        }

        if (preset != null && showDeleteConfirmDialog) {
            AlertDialog(
                onDismissRequest = { showDeleteConfirmDialog = false },
                title = { Text("Excluir Preset?", fontSize = 16.sp, fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        text =
                            "Deseja realmente excluir o preset '${preset.name}'? Esta ação removerá o arquivo salvo.",
                        fontSize = 13.sp,
                    )
                },
                confirmButton = {
                    Button(shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
                        onClick = {
                            engine.deleteCustomPreset(preset.id)
                            tunerVersion++
                            onBrushUpdated()
                            showDeleteConfirmDialog = false
                        },
                        colors =
                            ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error
                            ),
                    ) {
                        Text("Excluir")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteConfirmDialog = false }) { Text("Cancelar") }
                },
            )
        }

        val sectionIndex = sections.indexOf(section).coerceAtLeast(0)
        WorkspaceSectionTabs(
            labels = sections.map { it.title },
            active = sectionIndex,
            onSelect = { idx -> section = sections[idx] },
        )

        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (section == BrushSection.CURVES) {
                item { BrushCurvesPanel(engine, onBrushUpdated) }
            } else if (section == BrushSection.BASIC) {
                item { CommonBrushControls(engine, onBrushUpdated) }
                if (brush != null) {
                    item {
                        val ink = MaterialTheme.colorScheme.onSurface
                        val preview = remember(brushKey, tunerVersion, currentSpecificValues, engine.brushSize,
                            engine.brushOpacity, engine.getPresetParam(4), engine.getPresetParam(5), ink) {
                            val color = (255 shl 24) or ((ink.blue * 255).toInt() shl 16) or
                                ((ink.green * 255).toInt() shl 8) or (ink.red * 255).toInt()
                            if (engine.isStrokeActive) null else EsenhoNativeBridge.nativeBrushPreview(color)?.let {
                                Bitmap.createBitmap(it, 320, 88, Bitmap.Config.ARGB_8888).asImageBitmap()
                            }
                        }
                        preview?.let { Image(it, "Prévia do pincel", Modifier.fillMaxWidth().height(72.dp)) }
                    }
                    if (brush.params.isEmpty()) {
                        item {
                            Text(
                                "Este pincel não possui ajustes específicos.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    items(brush.params.size, key = { "$brushKey:$it" }) { index ->
                        val param = brush.params[index]
                        TunerSliderCard(
                            trackingId = PROCEDURAL_PARAM_BASE + index,
                            label = param.name,
                            value = specificValues[index].toFloat(),
                            range = param.min.toFloat()..param.max.toFloat(),
                            unit = param.unit,
                            onValueChange = {
                                engine.setBrushCustomParam(index, it.toInt())
                                tunerVersion++
                                onBrushUpdated()
                            },
                        )
                    }
                }
            } else if (preset != null) {
                sectionTabs.forEach { tunerTab ->
                when (tunerTab) {
                    PresetTunerTab.COMMON, PresetTunerTab.SPECIFIC, PresetTunerTab.CURVES -> Unit
                    PresetTunerTab.REALISM -> {
                        engine.realismParameters.groupBy { it.group }.forEach { (group, parameters) ->
                            item { Text(group, style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp)) }
                            parameters.forEach { param ->
                                item(key = "realism_${param.id}") {
                                    val value = engine.getPresetParam(param.id)
                                    when {
                                        param.isSwitch -> TunerSwitchCard(param.label, value != 0,
                                            { updateParam(param.id, if (it) 1 else 0) }, trackingId = param.id)
                                        param.options.isNotEmpty() -> CompactOptionDropdown(param.label, value.toString(),
                                            param.options.mapIndexed { index, name -> index.toString() to name }, trackingId = param.id) {
                                                updateParam(param.id, it.toInt())
                                            }
                                        else -> TunerSliderCard(label = param.label, value = value.toFloat(),
                                            range = param.min.toFloat()..param.max.toFloat(), unit = param.unit,
                                            trackingId = param.id, onValueChange = { updateParam(param.id, it.toInt()) })
                                    }
                                }
                            }
                        }
                    }
                    PresetTunerTab.TIP -> {
                        item {
                            TunerSliderCard(
                                trackingId = 3,
                                label = "Dureza da Borda",
                                value = preset.hardness.toFloat(),
                                range = 0f..100f,
                                unit = "%",
                                onValueChange = { updateParam(3, it.toInt()) },
                            )
                        }
                        item {
                            TunerSliderCard(
                                trackingId = 7,
                                label = "Arredondamento / Aspecto",
                                value = preset.roundness.toFloat(),
                                range = 1f..100f,
                                unit = "%",
                                onValueChange = { updateParam(7, it.toInt()) },
                            )
                        }
                        item {
                            TunerSliderCard(
                                trackingId = 6,
                                label = "Ângulo de Rotação",
                                value = preset.angle.toFloat(),
                                range = 0f..360f,
                                unit = "°",
                                onValueChange = { updateParam(6, it.toInt()) },
                            )
                        }
                        item {
                            val currentShape =
                                preset.shape.ifBlank {
                                    when (preset.shapeId) {
                                        1 -> "square"
                                        2 -> "chisel"
                                        else -> "circle"
                                    }
                                }
                            CompactOptionDropdown(
                                trackingId = SHAPE_PARAMETER,
                                title = "Formato da ponta",
                                selectedKey = currentShape,
                                options = BUILTIN_SHAPES,
                                onSelected = { key ->
                                    engine.setPresetShape(key)
                                    tunerVersion++
                                    onBrushUpdated()
                                },
                            )
                        }
                        item {
                            TunerSwitchCard(
                                trackingId = 32,
                                label = "Anti-Aliasing Subpixel",
                                checked = preset.subpixel == 1,
                                onCheckedChange = { updateParam(32, if (it) 1 else 0) },
                            )
                        }
                        item {
                            CompactOptionDropdown(
                                trackingId = 31,
                                title = "Mesclagem dos dabs",
                                selectedKey = preset.dabBlend.toString(),
                                options =
                                    DAB_BLEND_NAMES.mapIndexed { index, name ->
                                        index.toString() to name
                                    },
                                onSelected = { key -> updateParam(31, key.toInt()) },
                            )
                        }
                    }

                    PresetTunerTab.DYNAMICS -> {
                        item { DynamicPressureControls(preset, engine, onBrushUpdated) }
                        item {
                            TunerSwitchCard(
                                trackingId = 22,
                                label = "Auto-rotação na trajetória",
                                checked = preset.autoRotate == 1,
                                onCheckedChange = { updateParam(22, if (it) 1 else 0) },
                            )
                        }
                        item {
                            TunerSwitchCard(
                                trackingId = 39,
                                label = "Pressão controla tamanho",
                                checked = preset.pressureSize == 1,
                                onCheckedChange = { updateParam(39, if (it) 1 else 0) },
                            )
                        }
                        item {
                            TunerSwitchCard(
                                trackingId = 40,
                                label = "Pressão controla fluxo",
                                checked = preset.pressureFlow == 1,
                                onCheckedChange = { updateParam(40, if (it) 1 else 0) },
                            )
                        }
                        item {
                            TunerSwitchCard(
                                trackingId = 41,
                                label = "Inclinação controla ângulo",
                                checked = preset.tiltAngle == 1,
                                onCheckedChange = { updateParam(41, if (it) 1 else 0) },
                            )
                        }
                        item {
                            TunerSwitchCard(
                                trackingId = 42,
                                label = "Acúmulo contínuo",
                                checked = preset.buildup == 1,
                                onCheckedChange = { updateParam(42, if (it) 1 else 0) },
                            )
                        }
                        item {
                            TunerSliderCard(
                                trackingId = 23,
                                label = "Sensibilidade à velocidade",
                                value = preset.velocity.toFloat(),
                                range = 0f..100f,
                                unit = "%",
                                onValueChange = { updateParam(23, it.toInt()) },
                            )
                        }
                        item {
                            TunerSliderCard(
                                trackingId = 24,
                                label = "Afilamento de entrada",
                                value = preset.taperIn.toFloat(),
                                range = 0f..200f,
                                unit = "px",
                                onValueChange = { updateParam(24, it.toInt()) },
                            )
                        }
                        item {
                            TunerSliderCard(
                                trackingId = 25,
                                label = "Afilamento de saída",
                                value = preset.taperOut.toFloat(),
                                range = 0f..200f,
                                unit = "px",
                                onValueChange = { updateParam(25, it.toInt()) },
                            )
                        }
                        item {
                            TunerSliderCard(
                                trackingId = 26,
                                label = "Desvanecimento",
                                value = preset.fade.toFloat(),
                                range = 0f..2000f,
                                unit = "px",
                                onValueChange = { updateParam(26, it.toInt()) },
                            )
                        }
                    }

                    PresetTunerTab.TEXTURE -> {
                        item {
                            val selectedTexture =
                                if (preset.texMode == 0) "none" else preset.texture.ifBlank { "none" }
                            CompactOptionDropdown(
                                trackingId = TEXTURE_PARAMETER,
                                title = "Textura",
                                selectedKey = selectedTexture,
                                options = BUILTIN_TEXTURES,
                                onSelected = { key ->
                                    engine.setPresetTexture(key)
                                    tunerVersion++
                                    onBrushUpdated()
                                },
                            )
                        }
                        item {
                            TunerSliderCard(
                                trackingId = 12,
                                label = "Intensidade do Grão",
                                value = preset.grain.toFloat(),
                                range = 0f..100f,
                                unit = "%",
                                onValueChange = { updateParam(12, it.toInt()) },
                            )
                        }
                        item {
                            TunerSliderCard(
                                trackingId = 17,
                                label = "Escala da Textura",
                                value = preset.textureScale.toFloat(),
                                range = 10f..300f,
                                unit = "%",
                                onValueChange = { updateParam(17, it.toInt()) },
                            )
                        }
                        item {
                            TunerSliderCard(
                                trackingId = 21,
                                label = "Contraste da Textura",
                                value = preset.textureContrast.toFloat(),
                                range = 0f..200f,
                                unit = "%",
                                onValueChange = { updateParam(21, it.toInt()) },
                            )
                        }
                        item {
                            TunerSliderCard(
                                trackingId = 16,
                                label = "Ângulo da Textura",
                                value = preset.texAngle.toFloat(),
                                range = 0f..360f,
                                unit = "°",
                                onValueChange = { updateParam(16, it.toInt()) },
                            )
                        }
                        item {
                            TunerSwitchCard(
                                trackingId = 57,
                                label = "Escalar textura com o tamanho",
                                checked = preset.texScaleWithSize == 1,
                                onCheckedChange = { updateParam(57, if (it) 1 else 0) },
                            )
                        }
                    }

                    PresetTunerTab.PHYSICS -> {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        engine.dryPaintWater()
                                        onBrushUpdated()
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier.weight(1f).height(28.dp),
                                ) {
                                    Icon(
                                        Icons.Default.WbSunny,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Secar", fontSize = 11.sp)
                                }
                                OutlinedButton(
                                    onClick = {
                                        engine.diffusePaintWater()
                                        onBrushUpdated()
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier.weight(1f).height(28.dp),
                                ) {
                                    Icon(
                                        Icons.Default.WaterDrop,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Difundir", fontSize = 11.sp)
                                }
                            }
                        }
                        item {
                            TunerSliderCard(
                                trackingId = 50,
                                label = "Carga de água",
                                value = preset.water.toFloat(),
                                range = 0f..100f,
                                unit = "%",
                                onValueChange = { updateParam(50, it.toInt()) },
                            )
                        }
                        item {
                            TunerSliderCard(
                                trackingId = 51,
                                label = "Sangria / difusão",
                                value = preset.bleed.toFloat(),
                                range = 0f..100f,
                                unit = "%",
                                onValueChange = { updateParam(51, it.toInt()) },
                            )
                        }
                        item {
                            TunerSliderCard(
                                trackingId = 52,
                                label = "Granulação de Pigmento",
                                value = preset.granulation.toFloat(),
                                range = 0f..100f,
                                unit = "%",
                                onValueChange = { updateParam(52, it.toInt()) },
                            )
                        }
                        item {
                            TunerSliderCard(
                                trackingId = 53,
                                label = "Borda escura (fringe)",
                                value = preset.fringe.toFloat(),
                                range = 0f..100f,
                                unit = "%",
                                onValueChange = { updateParam(53, it.toInt()) },
                            )
                        }
                        item {
                            TunerSliderCard(
                                trackingId = 11,
                                label = "Umidade",
                                value = preset.wetness.toFloat(),
                                range = 0f..100f,
                                unit = "%",
                                onValueChange = { updateParam(11, it.toInt()) },
                            )
                        }
                        item {
                            TunerSliderCard(
                                trackingId = 10,
                                label = "Força do esfregaço",
                                value = preset.smudge.toFloat(),
                                range = 0f..100f,
                                unit = "%",
                                onValueChange = { updateParam(10, it.toInt()) },
                            )
                        }
                        item {
                            TunerSliderCard(
                                trackingId = 33,
                                label = "Desgaste de tinta",
                                value = preset.depletion.toFloat(),
                                range = 0f..100f,
                                unit = "%",
                                onValueChange = { updateParam(33, it.toInt()) },
                            )
                        }
                        item {
                            TunerSliderCard(
                                trackingId = 34,
                                label = "Coleta de cor",
                                value = preset.colorPickup.toFloat(),
                                range = 0f..100f,
                                unit = "%",
                                onValueChange = { updateParam(34, it.toInt()) },
                            )
                        }
                        item {
                            TunerSliderCard(
                                trackingId = 55,
                                label = "Relevo / Impasto",
                                value = preset.impasto.toFloat(),
                                range = 0f..100f,
                                unit = "%",
                                onValueChange = { updateParam(55, it.toInt()) },
                            )
                        }
                        item {
                            TunerSwitchCard(
                                trackingId = 54,
                                label = "Mistura subtrativa de pigmento",
                                checked = preset.pigmentMode == 1,
                                onCheckedChange = { updateParam(54, if (it) 1 else 0) },
                            )
                        }
                        item {
                            TunerSliderCard(
                                trackingId = 56,
                                label = "Evaporação / secagem",
                                value = preset.dryingRate.toFloat(),
                                range = 0f..100f,
                                unit = "%",
                                onValueChange = { updateParam(56, it.toInt()) },
                            )
                        }
                    }

                    PresetTunerTab.JITTER -> {
                        item {
                            TunerSliderCard(
                                trackingId = 8,
                                label = "Dispersão de dabs",
                                value = preset.scatter.toFloat(),
                                range = 0f..100f,
                                unit = "",
                                onValueChange = { updateParam(8, it.toInt()) },
                            )
                        }
                        item {
                            TunerSliderCard(
                                trackingId = 27,
                                label = "Variação de tamanho",
                                value = preset.sizeJitter.toFloat(),
                                range = 0f..100f,
                                unit = "%",
                                onValueChange = { updateParam(27, it.toInt()) },
                            )
                        }
                        item {
                            TunerSliderCard(
                                trackingId = 28,
                                label = "Variação de ângulo",
                                value = preset.angleJitter.toFloat(),
                                range = 0f..360f,
                                unit = "°",
                                onValueChange = { updateParam(28, it.toInt()) },
                            )
                        }
                        item {
                            TunerSliderCard(
                                trackingId = 29,
                                label = "Variação de opacidade",
                                value = preset.opacityJitter.toFloat(),
                                range = 0f..100f,
                                unit = "%",
                                onValueChange = { updateParam(29, it.toInt()) },
                            )
                        }
                        item {
                            TunerSliderCard(
                                trackingId = 30,
                                label = "Variação de cor",
                                value = preset.colorJitter.toFloat(),
                                range = 0f..100f,
                                unit = "%",
                                onValueChange = { updateParam(30, it.toInt()) },
                            )
                        }
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun CommonBrushControls(engine: EsenhoEngine, onBrushUpdated: () -> Unit) {
    var version by remember(engine.selectedPreset?.id, engine.selectedBrush?.id) { mutableIntStateOf(0) }
    val controls = listOf(
        Triple(1, "Tamanho", "px"),
        Triple(2, "Opacidade", "%"),
        Triple(4, "Fluxo", "%"),
        Triple(19, "Estabilização", "%"),
        Triple(5, "Espaçamento", "%"),
        Triple(20, "Curvatura do traço", "%"),
    )
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        val surface = remember(version, engine.drawingSurface) { engine.drawingSurface }
        CompactOptionDropdown("Superfície", surface.toString(),
            engine.surfaceNames.mapIndexed { index, name -> index.toString() to name }) {
            engine.selectSurface(it.toInt())
            version++
            onBrushUpdated()
        }
        controls.forEach { (id, label, unit) ->
            val value = remember(version, engine.getPresetParam(id)) {
                engine.getPresetParam(id).toFloat()
            }
            TunerSliderCard(
                trackingId = id,
                label = label,
                value = value,
                range = when (id) {
                    1 -> 1f..100f
                    5 -> (if (engine.selectedBrush != null) 2f else 1f)..100f
                    else -> 0f..100f
                },
                unit = unit,
                onValueChange = {
                    engine.setPresetParam(id, it.toInt())
                    version++
                    onBrushUpdated()
                },
            )
        }
    }
}

@Composable
fun TunerSliderCard(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    unit: String = "",
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (() -> Unit)? = null,
    trackingId: Int? = null,
) {
    var localValue by remember(value) { mutableFloatStateOf(value) }

    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        TrackParameterButton(trackingId)
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    label,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${localValue.toInt()}$unit".trim(),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            WorkspaceSlider(
                value = localValue.coerceIn(range.start, range.endInclusive),
                onValueChange = {
                    localValue = it
                    onValueChange(it)
                },
                onValueChangeFinished = onValueChangeFinished,
                valueRange = range,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun DynamicPressureControls(
    preset: BrushPresetModel,
    engine: EsenhoEngine,
    onBrushUpdated: () -> Unit,
) {
    val options =
        listOf(
            "linear" to "Linear",
            "soft" to "Suave",
            "hard" to "Firme",
            "s-curve" to "Curva S",
            "0.5" to "Gamma 0,5",
            "0.75" to "Gamma 0,75",
            "1.25" to "Gamma 1,25",
            "1.5" to "Gamma 1,5",
            "2" to "Gamma 2",
        )
    var curve by
        remember(preset.id, preset.dynamicConfig.optString("pressure_curve", "linear")) {
            mutableStateOf(preset.dynamicConfig.optString("pressure_curve", "linear"))
        }
    var minimum by
        remember(preset.id, preset.dynamicConfig.optInt("pressure_min", 0)) {
            mutableFloatStateOf(preset.dynamicConfig.optInt("pressure_min", 0).toFloat())
        }
    var maximum by
        remember(preset.id, preset.dynamicConfig.optInt("pressure_max", 100)) {
            mutableFloatStateOf(preset.dynamicConfig.optInt("pressure_max", 100).toFloat())
        }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text("Resposta da pressão", style = MaterialTheme.typography.titleSmall)
        CompactOptionDropdown("Curva", curve, options, trackingId = PRESSURE_CURVE_PARAMETER) {
            curve = it
            engine.setPressureResponse(curve, minimum.toInt(), maximum.toInt())
            onBrushUpdated()
        }
        TunerSliderCard(
            "Pressão mínima",
            minimum,
            0f..99f,
            "%",
            {
                minimum = it.coerceAtMost(maximum - 1f)
                engine.setPressureResponse(curve, minimum.toInt(), maximum.toInt())
                onBrushUpdated()
            },
            trackingId = -2001,
        )
        TunerSliderCard(
            "Pressão máxima",
            maximum,
            1f..100f,
            "%",
            {
                maximum = it.coerceAtLeast(minimum + 1f)
                engine.setPressureResponse(curve, minimum.toInt(), maximum.toInt())
                onBrushUpdated()
            },
            trackingId = -2002,
        )
    }
}

/** Text action sized like the editor bars, without Material's 40 dp padding. */
@Composable
internal fun CompactTextButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    emphasized: Boolean = false,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(WorkspaceStyle.ItemRadius),
        color =
            when {
                emphasized && enabled -> MaterialTheme.colorScheme.primary
                !enabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
            },
        contentColor =
            when {
                emphasized && enabled -> MaterialTheme.colorScheme.onPrimary
                !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                else -> MaterialTheme.colorScheme.onSurface
            },
        modifier = modifier.height(26.dp),
    ) {
        Box(Modifier.padding(horizontal = 9.dp), contentAlignment = Alignment.Center) {
            Text(text, fontSize = 11.sp, maxLines = 1)
        }
    }
}

/** Small 34x18 switch so dense rows keep a compact rhythm. */
@Composable
internal fun CompactSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = { onCheckedChange(!checked) },
        shape = RoundedCornerShape(9.dp),
        color =
            if (checked) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier.size(width = 34.dp, height = 18.dp),
    ) {
        Row(
            Modifier.fillMaxSize().padding(2.dp),
            horizontalArrangement = if (checked) Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(14.dp).clip(CircleShape).background(
                    if (checked) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
    }
}

@Composable
fun TunerSwitchCard(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, trackingId: Int? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().height(30.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            label,
            Modifier.weight(1f),
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        TrackParameterButton(trackingId)
        CompactSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
