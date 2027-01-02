package app.esenho.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import app.esenho.nativeengine.EsenhoNativeBridge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.esenho.R
import app.esenho.nativeengine.BrushPresetModel
import app.esenho.nativeengine.BrushModel
import app.esenho.nativeengine.EsenhoEngine
import app.esenho.nativeengine.JsProceduralBrushDef
import app.esenho.nativeengine.editableParameters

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

private val brushGroupOrder = compareBy<LibraryBrush> { it.group != CUSTOM_BRUSHES }
    .thenBy { it.group }.thenBy { it.name.lowercase() }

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
    var showParametricPresets by remember { mutableStateOf(false) }
    var showJsBrushEditor by remember { mutableStateOf(false) }
    var editingJsBrush by remember { mutableStateOf<JsProceduralBrushDef?>(null) }
    var deletingJsBrush by remember { mutableStateOf<JsProceduralBrushDef?>(null) }
    val library = remember(engine, revision, engine.jsBrushesRevision) {
        val curated = engine.brushCatalog.filter { it.editor.curated }.map { "brush:${it.id}" }.toSet()
        engine.brushLibrary().sortedWith(compareBy<LibraryBrush> { it.id !in curated }.then(brushGroupOrder))
    }
    val categories = remember(library) { listOf(null) + library.map { it.group }.distinct() }
    val category = selectedCategory?.takeIf { it in categories }
    val filtered = remember(library, revision, engine.jsBrushesRevision, searchQuery, category, favoritesOnly, favoriteBrushIds) {
        val query = searchQuery.trim()
        val entries = if (favoritesOnly || query.isNotBlank()) library + engine.presetEntries() else library
        entries.filter { it.matches(query, category, if (favoritesOnly) favoriteBrushIds else null) }
    }
    val highlighted = filtered.selectedId(engine)
    val listState = rememberLazyListState()
    LaunchedEffect(searchQuery, category, favoritesOnly) {
        val activeIndex = if (searchQuery.isBlank() && category == null && !favoritesOnly) {
            filtered.indexOfFirst { it.id == engine.activeLibraryId }
        } else 0
        listState.scrollToItem((activeIndex - 2).coerceAtLeast(0))
    }
    val parametric = engine.brushCatalog.firstOrNull { it.id == "parametric" }
    Column(Modifier.fillMaxWidth().heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BrushPickerFilters(
            query = searchQuery,
            onQueryChange = { searchQuery = it },
            searchHint = "Buscar...",
            categories = categories,
            category = category,
            onCategoryChange = { selectedCategory = it },
            favoritesOnly = favoritesOnly,
            onToggleFavorites = { favoritesOnly = !favoritesOnly },
        ) {
            IconButton(onClick = {
                editingJsBrush = null
                showJsBrushEditor = true
            }, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.Code, "Novo pincel JS", Modifier.size(18.dp))
            }
        }
        BrushPickerResults(
            brushes = filtered,
            state = listState,
            emptyMessage = "Nenhum pincel encontrado.",
            modifier = Modifier.weight(1f, fill = false),
        ) { brush ->
            val isSelected = brush.id == highlighted
            BrushItemCard(
                brush = brush,
                isSelected = isSelected,
                isFavorite = brush.id in favoriteBrushIds,
                onFavoriteClick = { onToggleFavorite(brush.id) },
                onClick = { brush.onTap(engine, filtered, onBrushUpdated, onTune) },
                leadingActions = {
                    brush.script?.let { js ->
                        IconButton(onClick = { editingJsBrush = js; showJsBrushEditor = true }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Default.Edit, "Editar pincel JS", Modifier.size(16.dp))
                        }
                        IconButton(onClick = { deletingJsBrush = js }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Default.Delete, "Excluir pincel JS", Modifier.size(16.dp))
                        }
                    }
                },
            ) {
                if (brush.id == "brush:parametric" && parametric?.editor?.enabled == true) {
                    CompactTextButton("Presets", onClick = { showParametricPresets = true })
                }
                if (isSelected) {
                    IconButton(onClick = onTune, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Default.Tune, "Ajustar", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
    if (showParametricPresets && parametric != null) {
        PresetPicker(
            engine = engine,
            model = parametric,
            revision = revision,
            favorites = favoriteBrushIds,
            onFavorite = onToggleFavorite,
            dismiss = { showParametricPresets = false },
            update = onBrushUpdated,
        )
    }
    deletingJsBrush?.let { script ->
        val owner = "js:${script.id}"
        val presets = engine.presetEntries(owner)
        var failed by remember(script.id) { mutableStateOf(false) }
        WorkspaceAlertDialog(onDismissRequest = { deletingJsBrush = null }, title = { Text("Excluir ${script.title}?") }, text = {
            Text(when {
                failed -> "Não foi possível excluir o pincel."
                presets.isEmpty() -> "Esta ação não pode ser desfeita."
                presets.size == 1 -> "O preset deste pincel também será excluído."
                else -> "Os ${presets.size} presets deste pincel também serão excluídos."
            })
        }, confirmButton = {
            TextButton(onClick = {
                if (engine.deleteJsBrush(script.id)) {
                    (presets.map { it.id } + owner).filter { it in favoriteBrushIds }.forEach(onToggleFavorite)
                    deletingJsBrush = null
                    onBrushUpdated()
                } else failed = true
            }) { Text("Excluir") }
        }, dismissButton = { TextButton(onClick = { deletingJsBrush = null }) { Text("Cancelar") } })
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
private fun BrushPickerFilters(
    query: String,
    onQueryChange: (String) -> Unit,
    searchHint: String,
    categories: List<String?>,
    category: String?,
    onCategoryChange: (String?) -> Unit,
    favoritesOnly: Boolean,
    onToggleFavorites: () -> Unit,
    actions: @Composable () -> Unit = {},
) {
    var categoryMenuExpanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        WorkspaceSearchField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = searchHint,
            modifier = Modifier.weight(1f),
        )
        if (categories.size > 1) Box(Modifier.widthIn(max = 128.dp)) {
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
                    Text(category ?: "Todos", Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelSmall,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(Icons.Default.ArrowDropDown, null, Modifier.size(14.dp))
                }
            }
            DropdownMenu(expanded = categoryMenuExpanded, onDismissRequest = { categoryMenuExpanded = false }) {
                categories.forEach { cat ->
                    DropdownMenuItem(
                        text = { Text(cat ?: "Todos", style = MaterialTheme.typography.labelMedium) },
                        onClick = {
                            onCategoryChange(cat)
                            categoryMenuExpanded = false
                        },
                    )
                }
            }
        }
        IconToggleButton(checked = favoritesOnly, onCheckedChange = { onToggleFavorites() }, modifier = Modifier.size(28.dp)) {
            Icon(
                if (favoritesOnly) Icons.Default.Star else Icons.Default.StarBorder,
                "Somente favoritos",
                Modifier.size(16.dp),
                tint = if (favoritesOnly) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        actions()
    }
}

@Composable
private fun BrushPickerResults(
    brushes: List<LibraryBrush>,
    state: LazyListState,
    emptyMessage: String,
    modifier: Modifier = Modifier,
    itemContent: @Composable (LibraryBrush) -> Unit,
) {
    LazyColumn(
        state = state,
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (brushes.isEmpty()) item {
            Text(emptyMessage, Modifier.padding(vertical = 12.dp),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(brushes, key = { it.id }) { itemContent(it) }
    }
}

@Composable
private fun BrushItemCard(
    brush: LibraryBrush,
    isSelected: Boolean,
    isFavorite: Boolean,
    onFavoriteClick: () -> Unit,
    onClick: () -> Unit,
    leadingActions: @Composable () -> Unit = {},
    trailingActions: @Composable () -> Unit = {},
) {
    Surface(
        modifier =
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(WorkspaceStyle.ItemRadius))
                .clickable(onClick = onClick)
                .semantics { selected = isSelected },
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

            leadingActions()
            IconButton(onClick = onFavoriteClick, modifier = Modifier.size(24.dp)) {
                Icon(
                    imageVector = if (isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                    contentDescription =
                        if (isFavorite) "Remover dos favoritos" else "Adicionar aos favoritos",
                    tint =
                        if (isFavorite) {
                            val editorTheme = LocalEditorTheme.current
                            when {
                                editorTheme.isMonochrome -> MaterialTheme.colorScheme.primary
                                editorTheme.isDark -> Color(0xFFFFC107)
                                else -> Color(0xFFD97706)
                            }
                        } else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }

            trailingActions()
        }
    }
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

@Composable
fun BrushPropertiesPanel(
    engine: EsenhoEngine,
    preset: BrushPresetModel?,
    onBrushUpdated: () -> Unit,
    onBack: () -> Unit,
    requestedSection: BrushSection? = null,
    favoriteBrushIds: Set<String>,
    onToggleFavorite: (String) -> Unit,
) {
    val model = engine.activeModel ?: return
    val groups = model.editor.groups
    var selected by remember(model.id, requestedSection) { mutableStateOf(requestedSection?.name?.lowercase()) }
    val group = groups.find { it.id == selected } ?: groups.first()
    var revision by remember { mutableIntStateOf(0) }
    val update = { revision++; onBrushUpdated() }
    val configs = availableSliderParameters(engine).associateBy { it.paramId }
    val state = key(model.id, group.id) { rememberLazyListState() }
    Column(Modifier.fillMaxWidth().heightIn(max = 380.dp)) {
        key(model.id) {
            PresetToolbar(engine, model, preset, favoriteBrushIds, onToggleFavorite, onBack, revision, update)
        }
        if (groups.size > 1) WorkspaceSectionTabs(groups.map { it.label }, groups.indexOf(group)) {
            selected = groups[it].id
        }
        LazyColumn(state = state, modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (group.id == "dynamics" || (groups.none { it.id == "dynamics" } && group == groups.first())) item {
                BrushGestureOptions(engine, update)
            }
            if (group == groups.first() && engine.selectedJsBrush == null) item {
                BrushStrokePreview(engine, revision, Modifier.fillMaxWidth().height(64.dp))
            }
            for (control in group.controls) {
                when (control) {
                    "surface" -> item {
                        CompactOptionDropdown("Superfície", engine.drawingSurface.toString(),
                            engine.surfaceNames.mapIndexed { i, name -> i.toString() to name }) {
                            engine.selectSurface(it.toInt()); update()
                        }
                    }
                    "dry", "diffuse" -> item {
                        val dry = control == "dry"
                        TextButton(onClick = {
                            if (dry) engine.dryPaintWater() else engine.diffusePaintWater()
                            update()
                        }, modifier = Modifier.fillMaxWidth().height(32.dp), contentPadding = PaddingValues(0.dp)) {
                            Icon(if (dry) Icons.Default.WbSunny else Icons.Default.WaterDrop, null, Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (dry) "Secar" else "Difundir")
                        }
                    }
                    "realism" -> engine.realismParameters.groupBy { it.group }.forEach { (title, params) ->
                        item { Text(title, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleSmall) }
                        for (p in params) configs[p.id]?.let { config -> item { ParameterEditor(engine, config, update) } }
                    }
                    "curves" -> item { BrushCurvesPanel(engine, update) }
                    "color" -> item { BrushColor("Cor", engine.currentColor) { engine.currentColor = it; update() } }
                    else -> {
                        val id = when (control) {
                            "tip" -> SHAPE_PARAMETER
                            "texture" -> TEXTURE_PARAMETER
                            "pressureCurve" -> PRESSURE_CURVE_PARAMETER
                            else -> control.toIntOrNull()
                        }
                        configs[id]?.let { config -> item { ParameterEditor(engine, config, update) } }
                    }
                }
            }
            model.editableParameters().forEach { (index, param) ->
                if (param.group == group.id) item {
                    if (param.type == "color") BrushColor(param.label, param.currentVal or 0xff000000.toInt()) {
                        engine.setBrushCustomParam(index, it and 0xffffff); update()
                    } else configs[PROCEDURAL_PARAM_BASE + index]?.let { ParameterEditor(engine, it, update) }
                }
            }
        }
    }
}

@Composable
private fun BrushColor(label: String, value: Int, onChange: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable { open = true }.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
        Box(Modifier.size(24.dp).background(Color(value), CircleShape))
    }
    if (open) ColorStudioModal(initialColor = value, recentColors = emptyList(), onColorChanged = onChange, onDismiss = { open = false })
}

@Composable
private fun ParameterEditor(engine: EsenhoEngine, config: SliderParamConfig, update: () -> Unit) {
    val id = config.paramId
    when (config.kind) {
        QuickParameterKind.CHOICE -> CompactOptionDropdown(config.label, quickChoiceValue(engine, id), config.options, id) {
            writeQuickChoice(engine, id, it); update()
        }
        QuickParameterKind.SWITCH -> TunerSwitchCard(config.label, readSliderParameter(engine, id) != 0f, {
            writeSliderParameter(engine, id, if (it) 1f else 0f); update()
        }, id)
        QuickParameterKind.SLIDER -> TunerSliderCard(config.label, readSliderParameter(engine, id),
            config.minVal..config.maxVal, config.unit, { writeSliderParameter(engine, id, it); update() }, trackingId = id)
    }
}

private enum class PresetAction { NEW, COPY, UPDATE, DELETE, IMPORT, EXPORT }

@Composable
private fun PresetToolbar(
    engine: EsenhoEngine,
    model: BrushModel,
    preset: BrushPresetModel?,
    favorites: Set<String>,
    onFavorite: (String) -> Unit,
    onBack: () -> Unit,
    revision: Int,
    update: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf(false) }
    var action by remember { mutableStateOf<PresetAction?>(null) }
    val policy = model.editor
    Row(Modifier.fillMaxWidth().height(32.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, modifier = Modifier.size(32.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar à lista", Modifier.size(18.dp))
        }
        Text(model.title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (policy.canCreate) IconButton(onClick = { action = PresetAction.NEW }, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Add, "Novo preset", Modifier.size(18.dp))
        }
        Box {
            IconButton(onClick = { menu = true }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.MoreVert, "Ações do pincel", Modifier.size(18.dp))
            }
            DropdownMenu(menu, { menu = false }) {
                if (policy.canCreate) DropdownMenuItem(text = { Text("Novo preset...") }, onClick = { menu = false; action = PresetAction.NEW })
                if (policy.canDuplicate) DropdownMenuItem(text = { Text("Salvar como preset...") }, onClick = { menu = false; action = PresetAction.COPY })
                if (preset?.isCustom == true) DropdownMenuItem(text = { Text("Salvar alterações") }, onClick = { menu = false; action = PresetAction.UPDATE })
                DropdownMenuItem(text = { Text(if (preset?.isCustom == true) "Reverter alterações" else "Restaurar padrão") },
                    onClick = { menu = false; engine.resetPresetToDefaults(); update() })
                if (policy.enabled && policy.presets.optBoolean("allowImport", true)) {
                    DropdownMenuItem(text = { Text("Importar JSON...") }, onClick = { menu = false; action = PresetAction.IMPORT })
                    DropdownMenuItem(text = { Text("Exportar JSON...") }, onClick = { menu = false; action = PresetAction.EXPORT })
                }
                if (preset?.isCustom == true) DropdownMenuItem(text = { Text("Excluir preset", color = MaterialTheme.colorScheme.error) },
                    onClick = { menu = false; action = PresetAction.DELETE })
            }
        }
    }
    if (policy.enabled) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).height(34.dp).background(MaterialTheme.colorScheme.surfaceVariant,
            RoundedCornerShape(WorkspaceStyle.ItemRadius)).clickable { picker = true }.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(preset?.name ?: "Padrão", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Default.ArrowDropDown, "Escolher preset", Modifier.size(18.dp))
        }
        engine.activeBrushId?.let { id ->
            IconButton(onClick = { onFavorite(id) }, modifier = Modifier.size(34.dp)) {
                Icon(if (id in favorites) Icons.Default.Star else Icons.Default.StarBorder, "Favoritar preset", Modifier.size(18.dp))
            }
        }
    }
    if (picker) {
        PresetPicker(
            engine = engine,
            model = model,
            revision = revision,
            favorites = favorites,
            onFavorite = onFavorite,
            dismiss = { picker = false },
            update = update,
        )
    }
    action?.let { op ->
        val title = when (op) {
            PresetAction.NEW -> "Novo preset"
            PresetAction.COPY -> "Salvar Preset"
            PresetAction.UPDATE -> "Salvar alterações?"
            PresetAction.DELETE -> "Excluir preset?"
            PresetAction.IMPORT -> "Importar preset"
            PresetAction.EXPORT -> "Exportar preset"
        }
        var input by remember(op) { mutableStateOf(when (op) {
            PresetAction.COPY -> "${preset?.name ?: model.title} (Cópia)"
            PresetAction.EXPORT -> engine.exportPresetJson()
            else -> ""
        }) }
        var error by remember(op) { mutableStateOf<String?>(null) }
        WorkspaceAlertDialog(onDismissRequest = { action = null }, title = { Text(title) }, text = {
            Column {
                when (op) {
                    PresetAction.DELETE, PresetAction.UPDATE -> Text(preset?.name.orEmpty())
                    PresetAction.IMPORT, PresetAction.EXPORT -> OutlinedTextField(input, { input = it; error = null },
                        readOnly = op == PresetAction.EXPORT, label = { Text("JSON") }, maxLines = 9)
                    else -> OutlinedTextField(input, { input = it; error = null }, singleLine = true, label = { Text("Nome do preset") })
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        }, confirmButton = {
            TextButton(onClick = {
                try {
                    when (op) {
                        PresetAction.NEW -> engine.createPreset(input)
                        PresetAction.COPY -> engine.saveCurrentPresetAsCustom(input)
                        PresetAction.UPDATE -> engine.saveCurrentPresetAsCustom(preset!!.name, preset.category, replace = true)
                        PresetAction.DELETE -> {
                            check(engine.deleteCustomPreset(preset!!.id)) { "Não foi possível excluir o preset" }
                            if ("preset:${preset.id}" in favorites) onFavorite("preset:${preset.id}")
                        }
                        PresetAction.IMPORT -> engine.importPresetJson(input)
                        PresetAction.EXPORT -> Unit
                    }
                    action = null
                    update()
                } catch (e: Exception) { error = e.message ?: "Não foi possível salvar" }
            }) { Text(when (op) {
                PresetAction.DELETE -> "Excluir"
                PresetAction.EXPORT -> "Fechar"
                PresetAction.IMPORT -> "Importar"
                else -> "Salvar"
            }) }
        }, dismissButton = { if (op != PresetAction.EXPORT) TextButton(onClick = { action = null }) { Text("Cancelar") } })
    }
}

@Composable
private fun BrushStrokePreview(engine: EsenhoEngine, revision: Int, modifier: Modifier) {
    val ink = MaterialTheme.colorScheme.onSurface
    val strokeActive = engine.isStrokeActive
    val preview = remember(engine, engine.activeBrushId, revision, engine.brushSize, engine.brushOpacity, strokeActive, ink) {
        val color = (255 shl 24) or ((ink.blue * 255).toInt() shl 16) or
            ((ink.green * 255).toInt() shl 8) or (ink.red * 255).toInt()
        if (strokeActive) null else EsenhoNativeBridge.nativeBrushPreview(color)?.let {
            Bitmap.createBitmap(it, 320, 88, Bitmap.Config.ARGB_8888).asImageBitmap()
        }
    }
    preview?.let { Image(it, "Prévia do traço ativo", modifier) }
}

@Composable
private fun PresetPicker(
    engine: EsenhoEngine,
    model: BrushModel,
    revision: Int,
    favorites: Set<String>,
    onFavorite: (String) -> Unit,
    dismiss: () -> Unit,
    update: () -> Unit,
) {
    val autoClose = LocalAutoClosePanels.current
    var query by remember { mutableStateOf("") }
    var selectedGroup by remember { mutableStateOf<String?>(null) }
    var favoritesOnly by remember { mutableStateOf(false) }
    val base = model.basePresetEntry()
    val entries = remember(engine, model.id, base, revision) {
        listOfNotNull(base) + engine.presetEntries(model.id).sortedWith(brushGroupOrder)
    }
    val groups = remember(entries) { listOf(null) + entries.map { it.group }.distinct() }
    val group = selectedGroup?.takeIf { it in groups }
    val results = remember(entries, query, group, favoritesOnly, favorites) {
        val trimmed = query.trim()
        entries.filter { it.matches(trimmed, group, if (favoritesOnly) favorites else null) }
    }
    val activeId = engine.activeBrushId
    val state = rememberLazyListState()
    LaunchedEffect(query, group, favoritesOnly) {
        val index = if (query.isBlank() && group == null && !favoritesOnly) {
            results.indexOfFirst { it.id == activeId }
        } else 0
        state.scrollToItem((index - 2).coerceAtLeast(0))
    }

    WorkspaceAlertDialog(
        onDismissRequest = dismiss,
        title = { Text("Presets · ${model.title}") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                BrushPickerFilters(
                    query = query,
                    onQueryChange = { query = it },
                    searchHint = "Buscar preset...",
                    categories = groups,
                    category = group,
                    onCategoryChange = { selectedGroup = it },
                    favoritesOnly = favoritesOnly,
                    onToggleFavorites = { favoritesOnly = !favoritesOnly },
                )
                if (engine.activeModel?.id == model.id && engine.selectedJsBrush == null) {
                    BrushStrokePreview(engine, revision, Modifier.fillMaxWidth().height(48.dp))
                }
                BrushPickerResults(
                    brushes = results,
                    state = state,
                    emptyMessage = "Nenhum preset encontrado.",
                    modifier = Modifier.weight(1f, fill = false),
                ) { entry ->
                    BrushItemCard(
                        brush = entry,
                        isSelected = entry.id == activeId,
                        isFavorite = entry.id in favorites,
                        onFavoriteClick = { onFavorite(entry.id) },
                        onClick = {
                            val alreadyActive = entry.id == engine.activeBrushId
                            val applied = when {
                                alreadyActive -> true
                                entry == base -> {
                                    engine.selectBaseBrush()
                                    engine.activeBrushId == entry.id
                                }
                                else -> entry.select(engine)
                            }
                            if (applied) {
                                if (!alreadyActive) update()
                                if (autoClose) dismiss()
                            }
                        },
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text("Fechar") } },
    )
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

/** Visual-only 34x18 switch track reused by clickable switch rows. */
@Composable
internal fun CompactSwitchTrack(
    checked: Boolean,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val alpha = if (enabled) 1f else 0.38f
    Surface(
        shape = RoundedCornerShape(9.dp),
        color =
            (if (checked) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.surfaceVariant).copy(alpha = alpha),
        modifier = modifier.size(width = 34.dp, height = 18.dp),
    ) {
        Row(
            Modifier.fillMaxSize().padding(2.dp),
            horizontalArrangement = if (checked) Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(14.dp).clip(CircleShape).background(
                    (if (checked) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant).copy(alpha = alpha)
                )
            )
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
    Box(modifier.clickable { onCheckedChange(!checked) }) {
        CompactSwitchTrack(checked = checked)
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
