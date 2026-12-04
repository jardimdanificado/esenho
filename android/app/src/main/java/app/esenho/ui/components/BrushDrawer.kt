package app.esenho.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.esenho.R
import app.esenho.nativeengine.BrushPresetModel
import app.esenho.nativeengine.DYNAMIC_SETTING_KEYS
import app.esenho.nativeengine.EsenhoEngine
import app.esenho.nativeengine.JsProceduralBrushDef

fun mapWasmCategory(cat: String): String {
    return when (cat.trim().lowercase()) {
        "paint",
        "watercolor",
        "inking",
        "sketch",
        "airbrush",
        "pixel art",
        "textiles" -> "Pintura & Traço"
        "fluid dynamics",
        "thermodynamics",
        "fluid metal",
        "quantum fluid",
        "magnetic physics",
        "physical simulation",
        "sedimentary",
        "geophysics",
        "geology" -> "Física & Fluídos"
        "optics",
        "optics & liquid",
        "mineral optics",
        "holography",
        "geometric optics",
        "acousto-optics",
        "atmospheric",
        "cyberpunk",
        "digital fx",
        "special fx" -> "Luz & FX"
        "living simulation",
        "biomimetics",
        "bio-simulation",
        "bio-electrical",
        "botanical",
        "aquatic",
        "abyssal bio",
        "photonic bio",
        "creature fx",
        "medical fx" -> "Biológico & Orgânico"
        "sacred geometry",
        "cellular geometry",
        "complexity",
        "astronomy",
        "astrophysics",
        "astrophysics vfx",
        "cosmic",
        "heliophysics",
        "quantum physics",
        "nuclear physics",
        "relativity",
        "solid state",
        "metamaterials",
        "crystalline",
        "cartography" -> "Cosmos & Ciência"
        else -> "Outros"
    }
}

fun mapPresetCategory(cat: String): String {
    return when (cat.trim().lowercase()) {
        "personalizado",
        "personalizados",
        "custom" -> "Personalizados"
        "sketch" -> "Esboço & Lápis"
        "ink" -> "Tinta & Caneta"
        "paint" -> "Pintura & Óleo"
        "marker" -> "Marcadores"
        "charcoal" -> "Carvão & Pastel"
        "airbrush" -> "Aerógrafo"
        "fx" -> "Efeitos (FX)"
        "texture" -> "Texturas"
        "blend" -> "Mistura & Smudge"
        "eraser" -> "Borrachas"
        else -> "Geral"
    }
}

@Composable
fun getPresetIcon(group: String): ImageVector {
    return when (group) {
        "Personalizados" -> Icons.Default.Star
        "Esboço & Lápis" -> Icons.Default.Edit
        "Tinta & Caneta" -> Icons.Default.Draw
        "Pintura & Óleo" -> Icons.Default.Palette
        "Marcadores" -> Icons.Default.Highlight
        "Carvão & Pastel" -> Icons.Default.Brush
        "Aerógrafo" -> Icons.Default.Air
        "Efeitos (FX)" -> Icons.Default.AutoAwesome
        "Texturas" -> Icons.Default.Grain
        "Mistura & Smudge" -> Icons.Default.BlurOn
        "Borrachas" -> ImageVector.vectorResource(R.drawable.ic_eraser)
        else -> Icons.Default.Brush
    }
}

fun getWasmIcon(group: String): ImageVector {
    return when (group) {
        "Pintura & Traço" -> Icons.Default.Palette
        "Física & Fluídos" -> Icons.Default.Waves
        "Luz & FX" -> Icons.Default.AutoAwesome
        "Biológico & Orgânico" -> Icons.Default.Spa
        "Cosmos & Ciência" -> Icons.Default.Psychology
        else -> Icons.Default.Category
    }
}

enum class BrushDrawerTab {
    PRESETS,
    WASM_PROCEDURAL,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrushDrawer(
    engine: EsenhoEngine,
    favoriteBrushIds: Set<String>,
    onToggleFavorite: (String) -> Unit,
    onBrushUpdated: () -> Unit,
    onDismiss: () -> Unit,
    embedded: Boolean = false,
    presetRequest: Int = 0,
    propertiesRequest: Int = 0,
    revision: Int = 0,
    requestedSection: BrushSection? = null,
) {
    var activeTab by remember {
        mutableStateOf(
            if (engine.selectedBrush != null) BrushDrawerTab.WASM_PROCEDURAL
            else BrushDrawerTab.PRESETS
        )
    }
    var searchQuery by remember { mutableStateOf("") }
    var favoritesOnly by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf("Todos") }
    var showTuner by remember { mutableStateOf(false) }
    var catalogVersion by remember { mutableIntStateOf(0) }
    var categoryMenuExpanded by remember { mutableStateOf(false) }
    var showJsBrushEditor by remember { mutableStateOf(false) }
    var editingJsBrush by remember { mutableStateOf<JsProceduralBrushDef?>(null) }

    LaunchedEffect(presetRequest) {
        if (presetRequest > 0) {
            activeTab = BrushDrawerTab.PRESETS
            showTuner = false
            favoritesOnly = false
            searchQuery = ""
            selectedCategory = "Todos"
        }
    }

    LaunchedEffect(propertiesRequest) {
        if (propertiesRequest > 0) showTuner = true
    }
    val selectedBrushId = remember(revision, catalogVersion, engine.jsBrushesRevision) {
        engine.selectedJsBrush?.let { "js:${it.id}" }
            ?: engine.selectedPreset?.let { "preset:${it.id}" }
            ?: engine.selectedBrush?.let { "brush:${it.id}" }
    }

    // When tab changes, reset category filter
    LaunchedEffect(activeTab) { selectedCategory = "Todos" }

    val filteredPresets =
        remember(
            selectedCategory,
            searchQuery,
            engine.presetCatalog.size,
            catalogVersion,
            favoritesOnly,
            favoriteBrushIds,
        ) {
            engine.presetCatalog.filter { p ->
                val matchCategory =
                    when (selectedCategory) {
                        "Todos" -> true
                        "Personalizados" ->
                            p.isCustom || mapPresetCategory(p.category) == "Personalizados"
                        else -> mapPresetCategory(p.category) == selectedCategory
                    }
                val matchSearch =
                    if (searchQuery.isBlank()) true
                    else {
                        p.name.contains(searchQuery, ignoreCase = true) ||
                            p.desc.contains(searchQuery, ignoreCase = true) ||
                            p.category.contains(searchQuery, ignoreCase = true) ||
                            p.id.contains(searchQuery, ignoreCase = true)
                    }
                matchCategory &&
                    matchSearch &&
                    (!favoritesOnly || "preset:${p.id}" in favoriteBrushIds)
            }
        }

    val filteredWasmBrushes =
        remember(
            selectedCategory,
            searchQuery,
            engine.brushCatalog.size,
            favoritesOnly,
            favoriteBrushIds,
        ) {
            engine.brushCatalog.filter { b ->
                val matchCategory =
                    if (selectedCategory == "Todos") true
                    else mapWasmCategory(b.category) == selectedCategory
                val matchSearch =
                    if (searchQuery.isBlank()) true
                    else {
                        b.title.contains(searchQuery, ignoreCase = true) ||
                            b.category.contains(searchQuery, ignoreCase = true) ||
                            b.id.contains(searchQuery, ignoreCase = true)
                    }
                matchCategory &&
                    matchSearch &&
                    (!favoritesOnly || "brush:${b.id}" in favoriteBrushIds)
            }
        }

    val presetCategories =
        remember(engine.presetCatalog.size, catalogVersion) {
            val cats = mutableListOf("Todos")
            if (engine.presetCatalog.any { it.isCustom }) {
                cats.add("Personalizados")
            }
            val groups =
                engine.presetCatalog
                    .map { mapPresetCategory(it.category) }
                    .filter { it != "Personalizados" }
                    .distinct()
            cats.addAll(groups)
            cats
        }

    val wasmCategories =
        listOf(
            "Todos",
            "Pintura & Traço",
            "Física & Fluídos",
            "Luz & FX",
            "Biológico & Orgânico",
            "Cosmos & Ciência",
        )

    WorkspacePanelContainer(embedded = embedded, onDismiss = onDismiss) {
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .then(if (embedded) Modifier.fillMaxSize() else Modifier.heightIn(max = 620.dp))
        ) {
            if (!showTuner) EditorPanelHeader("Pincéis", onDismiss)
            if (showTuner) {
                BrushPropertiesPanel(
                    engine = engine,
                    preset = engine.selectedPreset,
                    onBack = { showTuner = false },
                    onClose = onDismiss,
                    requestedSection = requestedSection,
                    onBrushUpdated = {
                        catalogVersion++
                        onBrushUpdated()
                    },
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().height(28.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WorkspaceChoiceChip(
                        selected = activeTab == BrushDrawerTab.PRESETS,
                        onClick = { activeTab = BrushDrawerTab.PRESETS },
                        label = { Text("Biblioteca", fontSize = 11.sp) },
                        modifier = Modifier.weight(1f).height(26.dp),
                    )
                    WorkspaceChoiceChip(
                        selected = activeTab == BrushDrawerTab.WASM_PROCEDURAL,
                        onClick = { activeTab = BrushDrawerTab.WASM_PROCEDURAL },
                        label = { Text("Procedurais", fontSize = 11.sp) },
                        modifier = Modifier.weight(1f).height(26.dp),
                    )
                    IconButton(onClick = { showTuner = true }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Tune, "Propriedades do pincel", Modifier.size(16.dp))
                    }
                }

                Row(
                    Modifier.fillMaxWidth().height(32.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Box {
                        IconButton(
                            onClick = { categoryMenuExpanded = true },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                Icons.Default.FilterList,
                                "Categoria: $selectedCategory",
                                Modifier.size(16.dp),
                            )
                        }
                        DropdownMenu(categoryMenuExpanded, { categoryMenuExpanded = false }) {
                            (if (activeTab == BrushDrawerTab.PRESETS) presetCategories
                                else wasmCategories)
                                .forEach { category ->
                                    DropdownMenuItem(
                                        text = { Text(category) },
                                        trailingIcon =
                                            if (selectedCategory == category) {
                                                { Icon(Icons.Default.Check, null) }
                                            } else null,
                                        onClick = {
                                            selectedCategory = category
                                            categoryMenuExpanded = false
                                        },
                                    )
                                }
                        }
                    }
                    WorkspaceSearchField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = "Buscar pincel",
                        modifier = Modifier.weight(1f),
                    )
                    IconToggleButton(
                        checked = favoritesOnly,
                        onCheckedChange = { favoritesOnly = it },
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            if (favoritesOnly) Icons.Default.Star else Icons.Default.StarBorder,
                            "Filtrar favoritos",
                            Modifier.size(16.dp),
                        )
                    }
                }

                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 170.dp),
                    modifier =
                        Modifier.fillMaxWidth()
                            .then(
                                if (embedded) Modifier.weight(1f)
                                else Modifier.heightIn(min = 40.dp, max = 470.dp)
                            ),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (
                        (activeTab == BrushDrawerTab.PRESETS && filteredPresets.isEmpty()) ||
                            (activeTab == BrushDrawerTab.WASM_PROCEDURAL &&
                                filteredWasmBrushes.isEmpty() &&
                                engine.jsBrushCatalog.isEmpty())
                    ) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                "Nenhum pincel encontrado. Tente outra busca ou categoria.",
                                modifier = Modifier.padding(vertical = 24.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (activeTab == BrushDrawerTab.PRESETS) {
                        items(filteredPresets, key = { it.id }) { preset ->
                            val selected = selectedBrushId == "preset:${preset.id}"
                            PresetItemCard(
                                preset = preset,
                                isSelected = selected,
                                isFavorite = "preset:${preset.id}" in favoriteBrushIds,
                                onFavoriteClick = { onToggleFavorite("preset:${preset.id}") },
                                onClick = {
                                    engine.selectPreset(preset)
                                    catalogVersion++
                                    onBrushUpdated()
                                    if (!embedded) onDismiss()
                                },
                                onTuneClick = {
                                    if (!selected) {
                                        engine.selectPreset(preset)
                                        catalogVersion++
                                        onBrushUpdated()
                                    }
                                    showTuner = true
                                },
                            )
                        }
                    } else {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "Pincéis JS (${engine.jsBrushCatalog.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                FilledTonalButton(
                                    onClick = {
                                        editingJsBrush = null
                                        showJsBrushEditor = true
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Novo Pincel JS", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                        items(engine.jsBrushCatalog, key = { "js:${it.id}" }) { jsBrush ->
                            val selected = selectedBrushId == "js:${jsBrush.id}"
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(WorkspaceStyle.ItemRadius))
                                    .clickable {
                                        engine.selectJsBrush(jsBrush.id)
                                        catalogVersion++
                                        onBrushUpdated()
                                        if (!embedded) onDismiss()
                                    },
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        Icons.Default.Code,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            jsBrush.title,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            "JS Procedural",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            editingJsBrush = jsBrush
                                            showJsBrushEditor = true
                                        },
                                        modifier = Modifier.size(28.dp),
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = "Editar", modifier = Modifier.size(15.dp))
                                    }
                                    IconButton(
                                        onClick = {
                                            engine.deleteJsBrush(jsBrush.id)
                                            catalogVersion++
                                            onBrushUpdated()
                                        },
                                        modifier = Modifier.size(28.dp),
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Excluir", modifier = Modifier.size(15.dp))
                                    }
                                }
                            }
                        }
                        items(filteredWasmBrushes, key = { it.id }) { brush ->
                            val selected = selectedBrushId == "brush:${brush.id}"
                            BrushItemCard(
                                title = brush.title,
                                categoryTag = brush.category,
                                paramCount = brush.params.size,
                                icon = getWasmIcon(mapWasmCategory(brush.category)),
                                isSelected = selected,
                                isFavorite = "brush:${brush.id}" in favoriteBrushIds,
                                onFavoriteClick = { onToggleFavorite("brush:${brush.id}") },
                                onClick = {
                                    engine.selectBrush(brush)
                                    catalogVersion++
                                    onBrushUpdated()
                                    if (!embedded) onDismiss()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
    if (showJsBrushEditor) {
        JsProceduralBrushDialog(
            engine = engine,
            initial = editingJsBrush,
            onSaved = {
                catalogVersion++
                onBrushUpdated()
                showJsBrushEditor = false
            },
            onDismiss = { showJsBrushEditor = false },
        )
    }
}

@Composable
private fun JsBrushItemCard(
    jsBrush: JsProceduralBrushDef,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(WorkspaceStyle.ItemRadius))
            .clickable(onClick = onSelect),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                Icons.Default.Code,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    jsBrush.title,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "JS Procedural",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onEdit, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.Edit, contentDescription = "Editar", modifier = Modifier.size(15.dp))
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.Delete, contentDescription = "Excluir", modifier = Modifier.size(15.dp))
            }
        }
    }
}

@Composable
fun CompactBrushPicker(
    engine: EsenhoEngine,
    favoriteBrushIds: Set<String>,
    revision: Int,
    onToggleFavorite: (String) -> Unit,
    onBrushUpdated: () -> Unit,
) {
    var activeTab by remember {
        mutableStateOf(
            if (engine.selectedBrush != null || engine.selectedJsBrush != null) BrushDrawerTab.WASM_PROCEDURAL
            else BrushDrawerTab.PRESETS
        )
    }
    var searchQuery by remember { mutableStateOf("") }
    var favoritesOnly by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf("Todos") }
    var categoryMenuExpanded by remember { mutableStateOf(false) }
    var catalogVersion by remember { mutableIntStateOf(0) }
    var showJsBrushEditor by remember { mutableStateOf(false) }
    var editingJsBrush by remember { mutableStateOf<JsProceduralBrushDef?>(null) }

    LaunchedEffect(activeTab) { selectedCategory = "Todos" }

    val selectedBrushId = remember(revision, catalogVersion, engine.jsBrushesRevision) {
        engine.selectedJsBrush?.let { "js:${it.id}" }
            ?: engine.selectedPreset?.let { "preset:${it.id}" }
            ?: engine.selectedBrush?.let { "brush:${it.id}" }
    }

    val filteredPresets = remember(selectedCategory, searchQuery, engine.presetCatalog.size, catalogVersion, favoritesOnly, favoriteBrushIds) {
        engine.presetCatalog.filter { p ->
            val matchCat = when (selectedCategory) {
                "Todos" -> true
                "Personalizados" -> p.isCustom || mapPresetCategory(p.category) == "Personalizados"
                else -> mapPresetCategory(p.category) == selectedCategory
            }
            val matchSearch = searchQuery.isBlank() ||
                p.name.contains(searchQuery, ignoreCase = true) ||
                p.category.contains(searchQuery, ignoreCase = true)
            matchCat && matchSearch && (!favoritesOnly || "preset:${p.id}" in favoriteBrushIds)
        }
    }

    val filteredWasmBrushes = remember(selectedCategory, searchQuery, engine.brushCatalog.size, favoritesOnly, favoriteBrushIds) {
        engine.brushCatalog.filter { b ->
            val matchCat = selectedCategory == "Todos" || mapWasmCategory(b.category) == selectedCategory
            val matchSearch = searchQuery.isBlank() ||
                b.title.contains(searchQuery, ignoreCase = true) ||
                b.category.contains(searchQuery, ignoreCase = true)
            matchCat && matchSearch && (!favoritesOnly || "brush:${b.id}" in favoriteBrushIds)
        }
    }

    val categories = remember(activeTab, engine.presetCatalog.size, catalogVersion) {
        if (activeTab == BrushDrawerTab.PRESETS) {
            buildList {
                add("Todos")
                if (engine.presetCatalog.any { it.isCustom }) add("Personalizados")
                addAll(engine.presetCatalog.map { mapPresetCategory(it.category) }.filter { it != "Personalizados" }.distinct())
            }
        } else {
            listOf("Todos", "Pintura & Traço", "Física & Fluídos", "Luz & FX", "Biológico & Orgânico", "Cosmos & Ciência")
        }
    }

    Column(Modifier.fillMaxWidth().heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        WorkspaceSectionTabs(
            labels = listOf("Clássicos", "Procedurais"),
            active = if (activeTab == BrushDrawerTab.PRESETS) 0 else 1,
            onSelect = { activeTab = if (it == 0) BrushDrawerTab.PRESETS else BrushDrawerTab.WASM_PROCEDURAL },
        )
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
            Box {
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
                        Text(selectedCategory, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Icon(Icons.Default.ArrowDropDown, null, Modifier.size(14.dp))
                    }
                }
                DropdownMenu(expanded = categoryMenuExpanded, onDismissRequest = { categoryMenuExpanded = false }) {
                    categories.forEach { cat ->
                        DropdownMenuItem(
                            text = { Text(cat, style = MaterialTheme.typography.labelMedium) },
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
        }
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            if (activeTab == BrushDrawerTab.PRESETS) {
                if (filteredPresets.isEmpty()) {
                    item {
                        Text(
                            "Nenhum pincel encontrado.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    }
                } else {
                    items(filteredPresets, key = { it.id }) { preset ->
                        val selected = selectedBrushId == "preset:${preset.id}"
                        PresetItemCard(
                            preset = preset,
                            isSelected = selected,
                            isFavorite = "preset:${preset.id}" in favoriteBrushIds,
                            onFavoriteClick = { onToggleFavorite("preset:${preset.id}") },
                            onClick = {
                                engine.selectPreset(preset)
                                catalogVersion++
                                onBrushUpdated()
                            },
                            onTuneClick = {
                                if (!selected) {
                                    engine.selectPreset(preset)
                                    catalogVersion++
                                    onBrushUpdated()
                                }
                            },
                        )
                    }
                }
            } else {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Pincéis JS (${engine.jsBrushCatalog.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FilledTonalButton(
                            onClick = {
                                editingJsBrush = null
                                showJsBrushEditor = true
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Novo Pincel JS", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                items(engine.jsBrushCatalog, key = { "js:${it.id}" }) { jsBrush ->
                    JsBrushItemCard(
                        jsBrush = jsBrush,
                        isSelected = selectedBrushId == "js:${jsBrush.id}",
                        onSelect = {
                            engine.selectJsBrush(jsBrush.id)
                            catalogVersion++
                            onBrushUpdated()
                        },
                        onEdit = {
                            editingJsBrush = jsBrush
                            showJsBrushEditor = true
                        },
                        onDelete = {
                            engine.deleteJsBrush(jsBrush.id)
                            catalogVersion++
                            onBrushUpdated()
                        },
                    )
                }
                items(filteredWasmBrushes, key = { it.id }) { brush ->
                    BrushItemCard(
                        title = brush.title,
                        categoryTag = brush.category,
                        paramCount = brush.params.size,
                        icon = getWasmIcon(mapWasmCategory(brush.category)),
                        isSelected = selectedBrushId == "brush:${brush.id}",
                        isFavorite = "brush:${brush.id}" in favoriteBrushIds,
                        onFavoriteClick = { onToggleFavorite("brush:${brush.id}") },
                        onClick = {
                            engine.selectBrush(brush)
                            catalogVersion++
                            onBrushUpdated()
                        },
                    )
                }
            }
        }
    }
    if (showJsBrushEditor) {
        JsProceduralBrushDialog(
            engine = engine,
            initial = editingJsBrush,
            onSaved = {
                catalogVersion++
                onBrushUpdated()
                showJsBrushEditor = false
            },
            onDismiss = { showJsBrushEditor = false },
        )
    }
}

@Composable
fun PresetItemCard(
    preset: BrushPresetModel,
    isSelected: Boolean,
    isFavorite: Boolean,
    onFavoriteClick: () -> Unit,
    onClick: () -> Unit,
    onTuneClick: () -> Unit,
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
                    imageVector = getPresetIcon(mapPresetCategory(preset.category)),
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
                    text = preset.name,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color =
                        if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Text(
                    text = "${preset.size}px • ${preset.opacity}%",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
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

@Composable
fun BrushItemCard(
    title: String,
    categoryTag: String,
    paramCount: Int,
    icon: ImageVector,
    isSelected: Boolean,
    isFavorite: Boolean,
    onFavoriteClick: () -> Unit,
    onClick: () -> Unit,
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
                    imageVector = icon,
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
                    text = title,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color =
                        if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(3.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    ) {
                        Text(
                            text = categoryTag,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    if (paramCount > 0) {
                        Text(
                            text = "$paramCount ajustes",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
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
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Selecionado",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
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
    onClose: () -> Unit,
    requestedSection: BrushSection? = null,
    showHeader: Boolean = true,
) {
    val brush = engine.selectedBrush
    val brushKey = preset?.let { "preset:${it.id}" } ?: brush?.let { "brush:${it.id}" } ?: "classic"
    var section by remember(brushKey) { mutableStateOf(BrushSection.BASIC) }
    LaunchedEffect(requestedSection) {
        if (requestedSection != null) section = requestedSection
    }
    // Which property groups this brush exposes. Procedural brushes only own their
    // common values, specific parameters and curves; the classic preset opens everything.
    val sections =
        when {
            brush != null -> listOf(BrushSection.BASIC, BrushSection.CURVES)
            preset != null ->
                listOf(
                    BrushSection.BASIC,
                    BrushSection.CURVES,
                    BrushSection.SHAPE,
                    BrushSection.DYNAMICS,
                    BrushSection.TEXTURE,
                    BrushSection.PAINT,
                )
            else -> listOf(BrushSection.BASIC, BrushSection.CURVES)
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

    Column(
        modifier =
            if (showHeader) Modifier.fillMaxWidth().fillMaxHeight()
            else Modifier.fillMaxWidth().heightIn(max = 380.dp)
    ) {
        if (showHeader) {
            EditorPanelHeader(
            title = engine.activeBrushDisplayName,
            onClose = onClose,
            onBack = onBack,
            actions = {
                if (preset != null) {
                    var actionsMenu by remember { mutableStateOf(false) }
                    Box {
                        IconButton(
                            onClick = { actionsMenu = true },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(Icons.Default.MoreVert, "Ações do pincel", Modifier.size(18.dp))
                        }
                        DropdownMenu(actionsMenu, { actionsMenu = false }) {
                            DropdownMenuItem(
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
                                    presetNameInput = "${preset.name} (Cópia)"
                                    saveErrorMessage = null
                                    showSavePresetDialog = true
                                },
                            )
                            if (preset.isCustom)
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
            },
        )
        }

        if (preset != null && showSavePresetDialog) {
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
                        if (
                            preset.engine.equals("dynamic", true) ||
                                preset.engine.equals("mypaint", true) ||
                                preset.dynamicConfig.optBoolean("dyn_continuous", false)
                        ) {
                            item { DynamicCurveEditor(preset, engine, onBrushUpdated) }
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
private fun DynamicCurveEditor(
    preset: BrushPresetModel,
    engine: EsenhoEngine,
    onBrushUpdated: () -> Unit,
) {
    val sensors =
        listOf(
            "Pressão",
            "Velocidade fina",
            "Velocidade",
            "Aleatório",
            "Distância do traço",
            "Direção",
            "Inclinação",
            "Ascensão",
            "Entrada customizada",
            "Ângulo de ataque",
            "Inclinação X",
            "Inclinação Y",
            "Mapa X",
            "Mapa Y",
            "Zoom",
            "Duração do traço",
        )
    var setting by remember(preset.id) { mutableIntStateOf(0) }
    var input by remember(preset.id) { mutableIntStateOf(0) }
    val settingName = DYNAMIC_SETTING_KEYS[setting]
    val (baseMin, baseMax, curveMin, curveMax) = dynamicRanges(settingName)
    val points =
        remember(preset.id, setting, input) {
            val curves = preset.dynamicConfig.optJSONObject("dyn_curves")
            val name = DYNAMIC_SETTING_KEYS[setting]
            val inputs =
                curves?.optJSONObject(name)
                    ?: curves?.optJSONObject("dyn_$name")
                    ?: curves?.optJSONObject(setting.toString())
            val arr = inputs?.optJSONArray(input.toString())
            if (arr == null)
                mutableStateListOf(
                    sensorRange(input).start to 0f,
                    sensorRange(input).endInclusive to 0f,
                )
            else
                mutableStateListOf<Pair<Float, Float>>().also { out ->
                    for (i in 0 until arr.length()) arr.optJSONArray(i)?.let {
                        out.add(it.optDouble(0).toFloat() to it.optDouble(1).toFloat())
                    }
                    if (out.size < 2) {
                        out.clear()
                        out.add(sensorRange(input).start to 0f)
                        out.add(sensorRange(input).endInclusive to 0f)
                    }
                }
        }
    val curveColor = MaterialTheme.colorScheme.primary
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        CompactOptionDropdown(
            "Parâmetro",
            settingName,
            DYNAMIC_SETTING_KEYS.map {
                it to it.replace('_', ' ').replaceFirstChar(Char::uppercase)
            },
        ) { key ->
            setting = DYNAMIC_SETTING_KEYS.indexOf(key).coerceAtLeast(0)
        }
        var baseValue by
            remember(preset.id, setting, engine.dynamicBaseValue(setting)) { mutableFloatStateOf(engine.dynamicBaseValue(setting)) }
        DynamicBaseSlider(
            baseValue,
            baseMin..baseMax,
            trackingId = -1000 - setting,
            onValueChange = {
                baseValue = it
                engine.setDynamicBase(setting, it)
                onBrushUpdated()
            },
        )
        CompactOptionDropdown(
            "Entrada",
            input.toString(),
            sensors.mapIndexed { i, label -> i.toString() to label },
        ) { key ->
            input = key.toIntOrNull() ?: 0
        }
        var dragging by remember { mutableIntStateOf(-1) }
        Canvas(
            Modifier.fillMaxWidth().height(132.dp).padding(8.dp).pointerInput(
                setting,
                input,
                points.size,
            ) {
                detectDragGestures(
                    onDragStart = { pos ->
                        val nearest =
                            points.indices.minByOrNull { i ->
                                val px =
                                    (points[i].first - sensorRange(input).start) /
                                        (sensorRange(input).endInclusive -
                                            sensorRange(input).start) * size.width
                                val py =
                                    (1f - (points[i].second - curveMin) / (curveMax - curveMin)) *
                                        size.height
                                (px - pos.x) * (px - pos.x) + (py - pos.y) * (py - pos.y)
                            } ?: 0
                        if (
                            nearest in 0 until points.size &&
                                (pos.x -
                                        (points[nearest].first - sensorRange(input).start) /
                                            (sensorRange(input).endInclusive -
                                                sensorRange(input).start) * size.width)
                                    .let { it * it } +
                                    (pos.y -
                                            (1f -
                                                (points[nearest].second - curveMin) /
                                                    (curveMax - curveMin)) * size.height)
                                        .let { it * it } < 32f * 32f
                        )
                            dragging = nearest
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val idx = dragging
                        if (idx in points.indices) {
                            val xr = sensorRange(input)
                            val x =
                                xr.start +
                                    (change.position.x / size.width).coerceIn(0f, 1f) *
                                        (xr.endInclusive - xr.start)
                            val y =
                                curveMin +
                                    (1f - change.position.y / size.height).coerceIn(0f, 1f) *
                                        (curveMax - curveMin)
                            val gap = (xr.endInclusive - xr.start) * .01f
                            val left = if (idx == 0) xr.start else points[idx - 1].first + gap
                            val right =
                                if (idx == points.lastIndex) xr.endInclusive
                                else points[idx + 1].first - gap
                            val boundedX = x.coerceIn(left, right)
                            points[idx] = boundedX to y
                            engine.setDynamicCurve(setting, input, points.toList())
                            onBrushUpdated()
                        }
                    },
                    onDragEnd = { dragging = -1 },
                )
            }
        ) {
            val pad = 4.dp.toPx()
            val w = size.width - 2 * pad
            val h = size.height - 2 * pad
            for (i in 0..4) {
                val x = pad + w * i / 4f
                val y = pad + h * i / 4f
                drawLine(
                    Color.Gray.copy(alpha = .35f),
                    Offset(x, pad),
                    Offset(x, pad + h),
                    1.dp.toPx(),
                )
                drawLine(
                    Color.Gray.copy(alpha = .35f),
                    Offset(pad, y),
                    Offset(pad + w, y),
                    1.dp.toPx(),
                )
            }
            for (i in 0 until points.lastIndex) {
                val a = points[i]
                val b = points[i + 1]
                val xr = sensorRange(input)
                val ax = (a.first - xr.start) / (xr.endInclusive - xr.start)
                val bx = (b.first - xr.start) / (xr.endInclusive - xr.start)
                val ay = (a.second - curveMin) / (curveMax - curveMin)
                val by = (b.second - curveMin) / (curveMax - curveMin)
                drawLine(
                    curveColor,
                    Offset(pad + ax * w, pad + (1f - ay) * h),
                    Offset(pad + bx * w, pad + (1f - by) * h),
                    3.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            points.forEach { (x, y) ->
                val xr = sensorRange(input)
                drawCircle(
                    curveColor,
                    6.dp.toPx(),
                    Offset(
                        pad + (x - xr.start) / (xr.endInclusive - xr.start) * w,
                        pad + (1f - (y - curveMin) / (curveMax - curveMin)) * h,
                    ),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(
                modifier = Modifier.height(28.dp),
                onClick = {
                    if (points.size < 16) {
                        val segment =
                            (0 until points.lastIndex).maxByOrNull {
                                points[it + 1].first - points[it].first
                            } ?: 0
                        val a = points[segment]
                        val b = points[segment + 1]
                        points.add(
                            segment + 1,
                            ((a.first + b.first) / 2f) to ((a.second + b.second) / 2f),
                        )
                        engine.setDynamicCurve(setting, input, points.toList())
                        onBrushUpdated()
                    }
                }
            ) {
                Text("Adicionar ponto")
            }
            TextButton(
                modifier = Modifier.height(28.dp),
                onClick = {
                    engine.setDynamicCurve(setting, input, null)
                    points.clear()
                    points.add(sensorRange(input).start to 0f)
                    points.add(sensorRange(input).endInclusive to 0f)
                    onBrushUpdated()
                }
            ) {
                Text("Sem ajuste")
            }
        }
    }
}

@Composable
private fun DynamicBaseSlider(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    trackingId: Int,
    onValueChange: (Float) -> Unit,
) {
    var local by remember(value) { mutableFloatStateOf(value) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        TrackParameterButton(trackingId)
        Column(Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Valor base", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
                Text(
                    "%.2f".format(local),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            WorkspaceSlider(
                value = local.coerceIn(range.start, range.endInclusive),
                valueRange = range,
                onValueChange = {
                    local = it
                    onValueChange(it)
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

internal fun dynamicRanges(key: String): List<Float> {
    val base =
        when (key) {
            "radius_log" -> -0.6931472f..3.912023f
            "smudge_radius_log",
            "smudge_length_log" -> -5f..8f
            "ellipse_angle" -> -360f..360f
            "color_h" -> 0f..1f
            "change_color_h" -> -1f..1f
            "dabs_per_basic_radius",
            "dabs_per_actual_radius",
            "dabs_per_second",
            "smudge_length",
            "smudge_bucket",
            "posterize_num" -> -10f..20f
            "speed_fine_slowness",
            "speed_coarse_slowness",
            "offset_by_speed_slowness",
            "lazy_tracking",
            "stroke_duration_log",
            "stroke_holdtime" -> -2f..2f
            "offset_by_speed",
            "offset_by_random",
            "tracking_noise",
            "lazy_tracking_per_dab",
            "custom_input",
            "custom_input_slowness" -> -2f..2f
            "change_color_l",
            "change_color_hsl_s",
            "change_color_vrx",
            "pressure_gain_log" -> -2f..2f
            "color_s",
            "color_v",
            "hardness",
            "opaque",
            "opaque_multiply",
            "opaque_linearize",
            "radius_by_random",
            "smudge",
            "smudge_transparency",
            "stroke_threshold",
            "ellipse_ratio" -> -1f..2f
            else -> -1f..1f
        }
    val curve =
        when (key) {
            "radius_log",
            "smudge_radius_log",
            "smudge_length_log" -> 5f
            "ellipse_angle" -> 360f
            "dabs_per_basic_radius",
            "dabs_per_actual_radius",
            "dabs_per_second",
            "smudge_length",
            "smudge_bucket",
            "posterize_num" -> 10f
            else -> maxOf(kotlin.math.abs(base.start), kotlin.math.abs(base.endInclusive))
        }
    return listOf(base.start, base.endInclusive, -curve, curve)
}

private fun sensorRange(input: Int): ClosedFloatingPointRange<Float> =
    when (input) {
        1,
        2 -> 0f..8f // log speed
        4 -> 0f..1000f // distance in project pixels
        5 -> 0f..1f // normalized direction
        7,
        10,
        11 -> -1f..1f
        12,
        13 -> 0f..2048f
        14 -> .1f..8f
        15 -> 0f..60f
        else -> 0f..1f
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
