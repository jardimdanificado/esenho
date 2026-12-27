package app.esenho.ui.components

import app.esenho.nativeengine.BrushModel
import app.esenho.nativeengine.EsenhoEngine
import app.esenho.nativeengine.JsProceduralBrushDef

internal const val CUSTOM_BRUSHES = "Personalizados"

internal fun List<LibraryBrush>.selectedId(engine: EsenhoEngine): String? =
    engine.activeBrushId?.takeIf { active -> any { it.id == active } } ?: engine.activeLibraryId

internal data class LibraryBrush(
    val id: String,
    val name: String,
    val group: String,
    val category: String,
    val script: JsProceduralBrushDef? = null,
) {
    fun matches(query: String, selectedGroup: String?, favorites: Set<String>?): Boolean =
        (selectedGroup == null || group == selectedGroup) &&
            (favorites == null || id in favorites) &&
            (query.isBlank() || name.contains(query, true) || group.contains(query, true) ||
                category.contains(query, true) || id.substringAfter(':').contains(query, true))

    fun onTap(engine: EsenhoEngine, visible: List<LibraryBrush>, onSelected: () -> Unit, onTune: () -> Unit) {
        if (id == visible.selectedId(engine)) onTune()
        else if (select(engine)) onSelected()
    }

    fun select(engine: EsenhoEngine): Boolean {
        val key = id.substringAfter(':')
        return when (id.substringBefore(':')) {
            "preset" -> engine.selectPresetById(key)
            "brush" -> engine.selectBrushById(key)
            "js" -> engine.selectJsBrush(key)
            else -> false
        }
    }
}

// Keep qualified IDs and shelf order stable even when two engines use the same name.
internal fun EsenhoEngine.presetEntries(owner: String? = null): List<LibraryBrush> = buildList {
    for (p in presetCatalog) {
        if (owner != null && p.engine != owner) continue
        val group = if (p.isCustom) CUSTOM_BRUSHES else brushGroup(p.id, p.category)
        add(LibraryBrush("preset:${p.id}", p.name, group, p.category))
    }
}

internal fun BrushModel.basePresetEntry(): LibraryBrush? {
    if (editor.curated) return null
    val isScript = id.startsWith("js:")
    return LibraryBrush(
        id = if (isScript) id else "brush:$id",
        name = "Padrão",
        group = if (isScript) CUSTOM_BRUSHES else brushGroup(id, category),
        category = category,
    )
}

internal fun EsenhoEngine.brushLibrary(): List<LibraryBrush> = buildList {
    for (b in brushCatalog) {
        add(LibraryBrush("brush:${b.id}", b.title, brushGroup(b.id, b.category), b.category))
    }
    for (js in jsBrushCatalog) add(LibraryBrush("js:${js.id}", js.title, CUSTOM_BRUSHES, "JS", js))
}

private fun brushGroup(id: String, category: String): String {
    // Some plugins report the broader medium instead of their drawing tool.
    when (id) {
        "kneaded_eraser" -> return "Borrachas"
        "blending_stump" -> return "Mistura & Smudge"
        "charcoal_chalk", "soft_pastel", "powder_pastel", "real_charcoal_worn", "curves_tilt_charcoal" -> return "Carvão & Pastel"
        "chisel_marker", "dry_marker", "felt_marker", "poster_marker", "real_edge_marker" -> return "Marcadores"
        "technical_pen", "tech_pen" -> return "Tinta & Caneta"
        "silverpoint" -> return "Esboço & Lápis"
        "watercolor", "watercolor_granulating", "wet_on_wet_bloom", "sumie_wash",
        "clear_water_wash", "salt_bloom_wash", "real_sable_wash" -> return "Aquarela"
    }
    return when (category.trim().lowercase()) {
        "personalizado", "personalizados", "custom" -> CUSTOM_BRUSHES
        "sketch" -> "Esboço & Lápis"
        "ink", "inking" -> "Tinta & Caneta"
        "paint", "impasto" -> "Pintura & Óleo"
        "watercolor" -> "Aquarela"
        "marker" -> "Marcadores"
        "charcoal" -> "Carvão & Pastel"
        "airbrush" -> "Aerógrafo"
        "texture", "textiles" -> "Texturas"
        "blend" -> "Mistura & Smudge"
        "eraser" -> "Borrachas"
        "fluid dynamics", "thermodynamics", "fluid metal", "quantum fluid", "magnetic physics",
        "physical simulation", "sedimentary", "geophysics", "geology", "paint physics",
        "electrical", "acoustics" -> "Física & Fluidos"
        "fx", "digital fx", "special fx", "optics", "optics & liquid", "mineral optics",
        "holography", "geometric optics", "acousto-optics", "atmospheric", "cyberpunk",
        "pixel art", "distort" -> "Luz & FX"
        "living simulation", "biomimetics", "bio-simulation", "bio-electrical", "botanical",
        "aquatic", "abyssal bio", "photonic bio", "creature fx", "medical fx",
        "organic simulation" -> "Biológico & Orgânico"
        "sacred geometry", "cellular geometry", "complexity", "astronomy", "astrophysics",
        "astrophysics vfx", "cosmic", "heliophysics", "quantum physics", "nuclear physics",
        "relativity", "solid state", "metamaterials", "crystalline", "cartography" -> "Cosmos & Ciência"
        else -> "Outros"
    }
}
