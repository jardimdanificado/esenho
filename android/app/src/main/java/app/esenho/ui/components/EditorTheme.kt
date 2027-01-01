package app.esenho.ui.components

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import kotlin.math.max
import kotlin.math.min
import org.json.JSONObject

enum class ThemeColorGroup(val title: String) {
    SURFACES("Fundo e superfícies"),
    TEXT_AND_BORDERS("Textos e bordas"),
    ACCENTS("Destaques e seleção"),
}

enum class ThemeColorRole(
    val key: String,
    val group: ThemeColorGroup,
    val label: String,
    val description: String,
) {
    BACKGROUND("background", ThemeColorGroup.SURFACES, "Fundo geral", "Fundo base da janela e da interface"),
    CANVAS_BACKGROUND("canvas_background", ThemeColorGroup.SURFACES, "Fundo do canvas", "Área externa ao redor da folha de desenho"),
    SURFACE("surface", ThemeColorGroup.SURFACES, "Superfície", "Barras, painéis, menus e pop-ups"),
    SURFACE_VARIANT("surface_variant", ThemeColorGroup.SURFACES, "Superfície elevada", "Botões secundários, campos e chips"),
    ON_SURFACE("on_surface", ThemeColorGroup.TEXT_AND_BORDERS, "Texto principal", "Títulos, rótulos e ícones principais"),
    ON_SURFACE_VARIANT("on_surface_variant", ThemeColorGroup.TEXT_AND_BORDERS, "Texto secundário", "Subtítulos e ícones discretos"),
    OUTLINE("outline", ThemeColorGroup.TEXT_AND_BORDERS, "Bordas principais", "Contornos e alças de redimensionamento"),
    OUTLINE_VARIANT("outline_variant", ThemeColorGroup.TEXT_AND_BORDERS, "Bordas sutis", "Divisores e contornos de painéis"),
    PRIMARY("primary", ThemeColorGroup.ACCENTS, "Destaque principal", "Controles ativos, sliders e abas"),
    ON_PRIMARY("on_primary", ThemeColorGroup.ACCENTS, "Texto no destaque", "Texto e ícones sobre o destaque"),
    PRIMARY_CONTAINER("primary_container", ThemeColorGroup.ACCENTS, "Fundo de seleção", "Ferramenta, camada ou item selecionado"),
    ON_PRIMARY_CONTAINER("on_primary_container", ThemeColorGroup.ACCENTS, "Texto na seleção", "Texto e ícones do item selecionado"),
    SECONDARY("secondary", ThemeColorGroup.ACCENTS, "Destaque secundário", "Realce secundário e strings no código"),
    TERTIARY("tertiary", ThemeColorGroup.ACCENTS, "Destaque terciário", "Trajetórias, grade e ações auxiliares"),
    ERROR("error", ThemeColorGroup.ACCENTS, "Erro e alerta", "Mensagens de erro e ações destrutivas"),
}

data class EditorThemeColors(
    val background: Int,
    val canvasBackground: Int,
    val surface: Int,
    val surfaceVariant: Int,
    val onSurface: Int,
    val onSurfaceVariant: Int,
    val primary: Int,
    val onPrimary: Int,
    val primaryContainer: Int,
    val onPrimaryContainer: Int,
    val secondary: Int,
    val tertiary: Int,
    val error: Int,
    val outline: Int,
    val outlineVariant: Int,
) {
    operator fun get(role: ThemeColorRole): Int =
        when (role) {
            ThemeColorRole.BACKGROUND -> background
            ThemeColorRole.CANVAS_BACKGROUND -> canvasBackground
            ThemeColorRole.SURFACE -> surface
            ThemeColorRole.SURFACE_VARIANT -> surfaceVariant
            ThemeColorRole.ON_SURFACE -> onSurface
            ThemeColorRole.ON_SURFACE_VARIANT -> onSurfaceVariant
            ThemeColorRole.OUTLINE -> outline
            ThemeColorRole.OUTLINE_VARIANT -> outlineVariant
            ThemeColorRole.PRIMARY -> primary
            ThemeColorRole.ON_PRIMARY -> onPrimary
            ThemeColorRole.PRIMARY_CONTAINER -> primaryContainer
            ThemeColorRole.ON_PRIMARY_CONTAINER -> onPrimaryContainer
            ThemeColorRole.SECONDARY -> secondary
            ThemeColorRole.TERTIARY -> tertiary
            ThemeColorRole.ERROR -> error
        }

    fun withColor(role: ThemeColorRole, argb: Int): EditorThemeColors {
        val opaque = argb or 0xFF000000.toInt()
        return when (role) {
            ThemeColorRole.BACKGROUND -> copy(background = opaque)
            ThemeColorRole.CANVAS_BACKGROUND -> copy(canvasBackground = opaque)
            ThemeColorRole.SURFACE -> copy(surface = opaque)
            ThemeColorRole.SURFACE_VARIANT -> copy(surfaceVariant = opaque)
            ThemeColorRole.ON_SURFACE -> copy(onSurface = opaque)
            ThemeColorRole.ON_SURFACE_VARIANT -> copy(onSurfaceVariant = opaque)
            ThemeColorRole.OUTLINE -> copy(outline = opaque)
            ThemeColorRole.OUTLINE_VARIANT -> copy(outlineVariant = opaque)
            ThemeColorRole.PRIMARY -> copy(primary = opaque)
            ThemeColorRole.ON_PRIMARY -> copy(onPrimary = opaque)
            ThemeColorRole.PRIMARY_CONTAINER -> copy(primaryContainer = opaque)
            ThemeColorRole.ON_PRIMARY_CONTAINER -> copy(onPrimaryContainer = opaque)
            ThemeColorRole.SECONDARY -> copy(secondary = opaque)
            ThemeColorRole.TERTIARY -> copy(tertiary = opaque)
            ThemeColorRole.ERROR -> copy(error = opaque)
        }
    }

    /** Adjusts foreground/border accents for legibility when the user picks custom surfaces or highlights. */
    fun withAutoContrast(): EditorThemeColors {
        val darkUi = Color(surface).luminance() < 0.45f
        val darkText = if (darkUi) background else onSurface
        val lightText = if (darkUi) onSurface else surface
        return copy(
            onPrimary = bestContrastColor(primary, darkText, lightText),
            onPrimaryContainer = bestContrastColor(primaryContainer, darkText, lightText),
        )
    }

    fun toJson(): JSONObject =
        JSONObject().apply {
            ThemeColorRole.values().forEach { role ->
                put(role.key, formatHexColor(get(role)))
            }
        }

    companion object {
        fun fromJson(obj: JSONObject, fallback: EditorThemeColors): EditorThemeColors {
            var result = fallback
            ThemeColorRole.values().forEach { role ->
                val raw = obj.opt(role.key)
                val parsed =
                    when (raw) {
                        is String -> parseHexColor(raw)
                        is Number -> raw.toInt() or 0xFF000000.toInt()
                        else -> null
                    }
                if (parsed != null) {
                    result = result.withColor(role, parsed)
                }
            }
            return result
        }
    }
}

data class JavaScriptSyntaxColors(
    val comment: Color,
    val string: Color,
    val literal: Color,
    val api: Color,
    val keyword: Color,
    val identifier: Color,
)

data class CanvasThemeColors(
    val canvasBackground: Int,
    val documentShadow: Int,
    val pixelGrid: Int,
    val designGridMajor: Int,
    val designGridMinor: Int,
    val rulerBackground: Int,
    val rulerBorder: Int,
    val rulerTick: Int,
    val rulerText: Int,
) {
    companion object {
        val DEFAULT = EditorThemes.gruvboxDark.toCanvasThemeColors()
    }
}

data class EditorTheme(
    val id: String,
    val name: String,
    val colors: EditorThemeColors,
    val syntax: JavaScriptSyntaxColors,
    val isBuiltIn: Boolean = true,
) {
    val isDark: Boolean
        get() = Color(colors.surface).luminance() < 0.45f

    val isMonochrome: Boolean
        get() =
            ThemeColorRole.values().all { isGrayscaleArgb(colors[it]) } &&
                listOf(
                    syntax.comment,
                    syntax.string,
                    syntax.literal,
                    syntax.api,
                    syntax.keyword,
                    syntax.identifier,
                ).all { isGrayscaleArgb(it.toArgb()) }

    fun toMaterialColorScheme(): ColorScheme {
        val bg = Color(colors.background)
        val surf = Color(colors.surface)
        val surfVar = Color(colors.surfaceVariant)
        val onSurf = Color(colors.onSurface)
        val onSurfVar = Color(colors.onSurfaceVariant)
        val prim = Color(colors.primary)
        val onPrim = Color(colors.onPrimary)
        val primCont = Color(colors.primaryContainer)
        val onPrimCont = Color(colors.onPrimaryContainer)
        val sec = Color(colors.secondary)
        val tert = Color(colors.tertiary)
        val err = Color(colors.error)
        val out = Color(colors.outline)
        val outVar = Color(colors.outlineVariant)

        val darkCand = if (isDark) colors.background else colors.onSurface
        val lightCand = if (isDark) colors.onSurface else colors.surface
        val onSec = Color(bestContrastColor(colors.secondary, darkCand, lightCand))
        val onTert = Color(bestContrastColor(colors.tertiary, darkCand, lightCand))
        val onErr = Color(bestContrastColor(colors.error, 0xFF1A1A1A.toInt(), 0xFFFFFFFF.toInt()))
        val errContainer =
            if (id == EditorThemes.GRUVBOX_DARK_ID) Color(0xFF9D0006)
            else lerp(surf, err, if (isDark) 0.34f else 0.18f)
        val onErrContainer =
            if (id == EditorThemes.GRUVBOX_DARK_ID) Color(0xFFFBF1C7)
            else Color(bestContrastColor(errContainer.toArgb(), 0xFF1A1A1A.toInt(), 0xFFFFFFFF.toInt()))
        val surfHigh =
            if (id == EditorThemes.GRUVBOX_DARK_ID) Color(0xFF32302F)
            else lerp(surf, surfVar, 0.5f)
        val invOnSurface =
            if (id == EditorThemes.GRUVBOX_DARK_ID) Color(0xFFFBF1C7)
            else onSurf

        return if (isDark) {
            darkColorScheme(
                primary = prim,
                onPrimary = onPrim,
                primaryContainer = primCont,
                onPrimaryContainer = onPrimCont,
                secondary = sec,
                onSecondary = onSec,
                secondaryContainer = surfVar,
                onSecondaryContainer = onSurf,
                tertiary = tert,
                onTertiary = onTert,
                tertiaryContainer = surfVar,
                onTertiaryContainer = onSurf,
                error = err,
                onError = onErr,
                errorContainer = errContainer,
                onErrorContainer = onErrContainer,
                surface = surf,
                surfaceBright = surfVar,
                surfaceDim = bg,
                surfaceVariant = surfVar,
                surfaceContainerLowest = bg,
                surfaceContainerLow = surf,
                surfaceContainer = surf,
                surfaceContainerHigh = surfHigh,
                surfaceContainerHighest = surfVar,
                background = bg,
                onBackground = onSurf,
                onSurface = onSurf,
                onSurfaceVariant = onSurfVar,
                inverseSurface = surfVar,
                inverseOnSurface = invOnSurface,
                outline = out,
                outlineVariant = outVar,
                scrim = Color(0x99000000),
                surfaceTint = Color.Transparent,
            )
        } else {
            lightColorScheme(
                primary = prim,
                onPrimary = onPrim,
                primaryContainer = primCont,
                onPrimaryContainer = onPrimCont,
                secondary = sec,
                onSecondary = onSec,
                secondaryContainer = surfVar,
                onSecondaryContainer = onSurf,
                tertiary = tert,
                onTertiary = onTert,
                tertiaryContainer = surfVar,
                onTertiaryContainer = onSurf,
                error = err,
                onError = onErr,
                errorContainer = errContainer,
                onErrorContainer = onErrContainer,
                surface = surf,
                surfaceBright = surf,
                surfaceDim = bg,
                surfaceVariant = surfVar,
                surfaceContainerLowest = surf,
                surfaceContainerLow = surf,
                surfaceContainer = surf,
                surfaceContainerHigh = surfHigh,
                surfaceContainerHighest = surfVar,
                background = bg,
                onBackground = onSurf,
                onSurface = onSurf,
                onSurfaceVariant = onSurfVar,
                inverseSurface = surfVar,
                inverseOnSurface = invOnSurface,
                outline = out,
                outlineVariant = outVar,
                scrim = Color(0x66000000),
                surfaceTint = Color.Transparent,
            )
        }
    }

    fun toCanvasThemeColors(): CanvasThemeColors {
        val isDefaultGruvbox = id == EditorThemes.GRUVBOX_DARK_ID
        val tert = Color(colors.tertiary)
        val lightDesk = Color(colors.canvasBackground).luminance() >= 0.45f
        return CanvasThemeColors(
            canvasBackground = colors.canvasBackground,
            documentShadow = if (lightDesk) 0x26000000 else 0x50000000,
            pixelGrid = if (isDefaultGruvbox) 0x2EEBDBB2 else 0x36808080,
            designGridMajor = tert.copy(alpha = 68f / 255f).toArgb(),
            designGridMinor = tert.copy(alpha = 30f / 255f).toArgb(),
            rulerBackground =
                if (isDefaultGruvbox) Color(24, 26, 31, 215).toArgb()
                else Color(colors.surface).copy(alpha = 0.88f).toArgb(),
            rulerBorder =
                if (isDefaultGruvbox) Color(255, 255, 255, 140).toArgb()
                else Color(colors.outline).copy(alpha = 0.65f).toArgb(),
            rulerTick =
                if (isDefaultGruvbox) Color(210, 214, 220, 165).toArgb()
                else Color(colors.onSurfaceVariant).copy(alpha = 0.78f).toArgb(),
            rulerText =
                if (isDefaultGruvbox) Color(220, 224, 230, 210).toArgb()
                else Color(colors.onSurface).copy(alpha = 0.88f).toArgb(),
        )
    }
}

object EditorThemes {
    const val GRUVBOX_DARK_ID = "gruvbox_dark"
    const val CUSTOM_ID = "custom"

    val gruvboxDark =
        EditorTheme(
            id = GRUVBOX_DARK_ID,
            name = "Gruvbox Dark",
            colors =
                EditorThemeColors(
                    background = 0xFF1D2021.toInt(),
                    canvasBackground = 0xFF1D2021.toInt(),
                    surface = 0xFF282828.toInt(),
                    surfaceVariant = 0xFF3C3836.toInt(),
                    onSurface = 0xFFEBDBB2.toInt(),
                    onSurfaceVariant = 0xFFA89984.toInt(),
                    primary = 0xFFFABD2F.toInt(),
                    onPrimary = 0xFF282828.toInt(),
                    primaryContainer = 0xFF504945.toInt(),
                    onPrimaryContainer = 0xFFFBF1C7.toInt(),
                    secondary = 0xFFB8BB26.toInt(),
                    tertiary = 0xFF83A598.toInt(),
                    error = 0xFFFB4934.toInt(),
                    outline = 0xFF928374.toInt(),
                    outlineVariant = 0xFF504945.toInt(),
                ),
            syntax =
                JavaScriptSyntaxColors(
                    comment = Color(0xFF928374),
                    string = Color(0xFFB8BB26),
                    literal = Color(0xFFD3869B),
                    api = Color(0xFF83A598),
                    keyword = Color(0xFFFB4934),
                    identifier = Color(0xFFFABD2F),
                ),
        )

    val inkLike =
        EditorTheme(
            id = "ink-like",
            name = "Ink-like",
            colors =
                EditorThemeColors(
                    background = 0xFFEAE6DC.toInt(),
                    canvasBackground = 0xFFE3DFD4.toInt(),
                    surface = 0xFFF6F3EC.toInt(),
                    surfaceVariant = 0xFFE5E0D5.toInt(),
                    onSurface = 0xFF1B1A18.toInt(),
                    onSurfaceVariant = 0xFF5D574E.toInt(),
                    primary = 0xFF1D4E89.toInt(),
                    onPrimary = 0xFFFBF9F5.toInt(),
                    primaryContainer = 0xFFD4DFEC.toInt(),
                    onPrimaryContainer = 0xFF102A4A.toInt(),
                    secondary = 0xFF2D6A4F.toInt(),
                    tertiary = 0xFF7C4D25.toInt(),
                    error = 0xFFB8332A.toInt(),
                    outline = 0xFF9E9689.toInt(),
                    outlineVariant = 0xFFD2CBC0.toInt(),
                ),
            syntax =
                JavaScriptSyntaxColors(
                    comment = Color(0xFF7A7367),
                    string = Color(0xFF2D6A4F),
                    literal = Color(0xFF6D28D9),
                    api = Color(0xFF1D4E89),
                    keyword = Color(0xFFB8332A),
                    identifier = Color(0xFF8A5A00),
                ),
        )

    val inked =
        EditorTheme(
            id = "inked",
            name = "Inked",
            colors =
                EditorThemeColors(
                    background = 0xFFF2F2F2.toInt(),
                    canvasBackground = 0xFFE0E0E0.toInt(),
                    surface = 0xFFFFFFFF.toInt(),
                    surfaceVariant = 0xFFEBEBEB.toInt(),
                    onSurface = 0xFF000000.toInt(),
                    onSurfaceVariant = 0xFF555555.toInt(),
                    primary = 0xFF000000.toInt(),
                    onPrimary = 0xFFFFFFFF.toInt(),
                    primaryContainer = 0xFFD4D4D4.toInt(),
                    onPrimaryContainer = 0xFF000000.toInt(),
                    secondary = 0xFF404040.toInt(),
                    tertiary = 0xFF6E6E6E.toInt(),
                    error = 0xFF262626.toInt(),
                    outline = 0xFF808080.toInt(),
                    outlineVariant = 0xFFCCCCCC.toInt(),
                ),
            syntax =
                JavaScriptSyntaxColors(
                    comment = Color(0xFF6B6B6B),
                    string = Color(0xFF404040),
                    literal = Color(0xFF525252),
                    api = Color(0xFF171717),
                    keyword = Color(0xFF000000),
                    identifier = Color(0xFF2B2B2B),
                ),
        )

    val monokai =
        EditorTheme(
            id = "monokai",
            name = "Monokai",
            colors =
                EditorThemeColors(
                    background = 0xFF1E1F1C.toInt(),
                    canvasBackground = 0xFF191A17.toInt(),
                    surface = 0xFF272822.toInt(),
                    surfaceVariant = 0xFF3E3D32.toInt(),
                    onSurface = 0xFFF8F8F2.toInt(),
                    onSurfaceVariant = 0xFFB0AA93.toInt(),
                    primary = 0xFFA6E22E.toInt(),
                    onPrimary = 0xFF1E1F1C.toInt(),
                    primaryContainer = 0xFF49483E.toInt(),
                    onPrimaryContainer = 0xFFF8F8F2.toInt(),
                    secondary = 0xFF66D9EF.toInt(),
                    tertiary = 0xFFFD971F.toInt(),
                    error = 0xFFF92672.toInt(),
                    outline = 0xFF75715E.toInt(),
                    outlineVariant = 0xFF49483E.toInt(),
                ),
            syntax =
                JavaScriptSyntaxColors(
                    comment = Color(0xFF75715E),
                    string = Color(0xFFE6DB74),
                    literal = Color(0xFFAE81FF),
                    api = Color(0xFF66D9EF),
                    keyword = Color(0xFFF92672),
                    identifier = Color(0xFFA6E22E),
                ),
        )

    val dracula =
        EditorTheme(
            id = "dracula",
            name = "Dracula",
            colors =
                EditorThemeColors(
                    background = 0xFF1E1F29.toInt(),
                    canvasBackground = 0xFF191A21.toInt(),
                    surface = 0xFF282A36.toInt(),
                    surfaceVariant = 0xFF44475A.toInt(),
                    onSurface = 0xFFF8F8F2.toInt(),
                    onSurfaceVariant = 0xFFB0B8D4.toInt(),
                    primary = 0xFFBD93F9.toInt(),
                    onPrimary = 0xFF1E1F29.toInt(),
                    primaryContainer = 0xFF4D426E.toInt(),
                    onPrimaryContainer = 0xFFF8F8F2.toInt(),
                    secondary = 0xFF50FA7B.toInt(),
                    tertiary = 0xFF8BE9FD.toInt(),
                    error = 0xFFFF5555.toInt(),
                    outline = 0xFF6272A4.toInt(),
                    outlineVariant = 0xFF44475A.toInt(),
                ),
            syntax =
                JavaScriptSyntaxColors(
                    comment = Color(0xFF6272A4),
                    string = Color(0xFFF1FA8C),
                    literal = Color(0xFFBD93F9),
                    api = Color(0xFF8BE9FD),
                    keyword = Color(0xFFFF79C6),
                    identifier = Color(0xFF50FA7B),
                ),
        )

    val nord =
        EditorTheme(
            id = "nord",
            name = "Nord",
            colors =
                EditorThemeColors(
                    background = 0xFF242933.toInt(),
                    canvasBackground = 0xFF20252E.toInt(),
                    surface = 0xFF2E3440.toInt(),
                    surfaceVariant = 0xFF3B4252.toInt(),
                    onSurface = 0xFFECEFF4.toInt(),
                    onSurfaceVariant = 0xFFA5B1C4.toInt(),
                    primary = 0xFF88C0D0.toInt(),
                    onPrimary = 0xFF242933.toInt(),
                    primaryContainer = 0xFF434C5E.toInt(),
                    onPrimaryContainer = 0xFFECEFF4.toInt(),
                    secondary = 0xFFA3BE8C.toInt(),
                    tertiary = 0xFF81A1C1.toInt(),
                    error = 0xFFBF616A.toInt(),
                    outline = 0xFF5E6A82.toInt(),
                    outlineVariant = 0xFF434C5E.toInt(),
                ),
            syntax =
                JavaScriptSyntaxColors(
                    comment = Color(0xFF6E7A94),
                    string = Color(0xFFA3BE8C),
                    literal = Color(0xFFB48EAD),
                    api = Color(0xFF88C0D0),
                    keyword = Color(0xFF81A1C1),
                    identifier = Color(0xFFEBCB8B),
                ),
        )

    val solarizedDark =
        EditorTheme(
            id = "solarized_dark",
            name = "Solarized Dark",
            colors =
                EditorThemeColors(
                    background = 0xFF00212B.toInt(),
                    canvasBackground = 0xFF001E27.toInt(),
                    surface = 0xFF002B36.toInt(),
                    surfaceVariant = 0xFF073642.toInt(),
                    onSurface = 0xFFEEE8D5.toInt(),
                    onSurfaceVariant = 0xFF93A1A1.toInt(),
                    primary = 0xFF2AA198.toInt(),
                    onPrimary = 0xFF00212B.toInt(),
                    primaryContainer = 0xFF0A4958.toInt(),
                    onPrimaryContainer = 0xFFFDF6E3.toInt(),
                    secondary = 0xFF859900.toInt(),
                    tertiary = 0xFF268BD2.toInt(),
                    error = 0xFFDC322F.toInt(),
                    outline = 0xFF586E75.toInt(),
                    outlineVariant = 0xFF0E4956.toInt(),
                ),
            syntax =
                JavaScriptSyntaxColors(
                    comment = Color(0xFF586E75),
                    string = Color(0xFF2AA198),
                    literal = Color(0xFF6C71C4),
                    api = Color(0xFF268BD2),
                    keyword = Color(0xFF859900),
                    identifier = Color(0xFFB58900),
                ),
        )

    val solarizedLight =
        EditorTheme(
            id = "solarized_light",
            name = "Solarized Light",
            colors =
                EditorThemeColors(
                    background = 0xFFEEE8D5.toInt(),
                    canvasBackground = 0xFFE5DEC9.toInt(),
                    surface = 0xFFFDF6E3.toInt(),
                    surfaceVariant = 0xFFEDE6D3.toInt(),
                    onSurface = 0xFF073642.toInt(),
                    onSurfaceVariant = 0xFF586E75.toInt(),
                    primary = 0xFF268BD2.toInt(),
                    onPrimary = 0xFFFDF6E3.toInt(),
                    primaryContainer = 0xFFD4E4EC.toInt(),
                    onPrimaryContainer = 0xFF073642.toInt(),
                    secondary = 0xFF859900.toInt(),
                    tertiary = 0xFF2AA198.toInt(),
                    error = 0xFFDC322F.toInt(),
                    outline = 0xFF93A1A1.toInt(),
                    outlineVariant = 0xFFD8D0BC.toInt(),
                ),
            syntax =
                JavaScriptSyntaxColors(
                    comment = Color(0xFF93A1A1),
                    string = Color(0xFF2AA198),
                    literal = Color(0xFF6C71C4),
                    api = Color(0xFF268BD2),
                    keyword = Color(0xFF859900),
                    identifier = Color(0xFFB58900),
                ),
        )

    val tokyoNight =
        EditorTheme(
            id = "tokyo_night",
            name = "Tokyo Night",
            colors =
                EditorThemeColors(
                    background = 0xFF16161E.toInt(),
                    canvasBackground = 0xFF13141B.toInt(),
                    surface = 0xFF1A1B26.toInt(),
                    surfaceVariant = 0xFF292E42.toInt(),
                    onSurface = 0xFFC0CAF5.toInt(),
                    onSurfaceVariant = 0xFF8C96BD.toInt(),
                    primary = 0xFF7AA2F7.toInt(),
                    onPrimary = 0xFF16161E.toInt(),
                    primaryContainer = 0xFF343B58.toInt(),
                    onPrimaryContainer = 0xFFE0E8FF.toInt(),
                    secondary = 0xFF9ECE6A.toInt(),
                    tertiary = 0xFF7DCFFF.toInt(),
                    error = 0xFFF7768E.toInt(),
                    outline = 0xFF565F89.toInt(),
                    outlineVariant = 0xFF3B4261.toInt(),
                ),
            syntax =
                JavaScriptSyntaxColors(
                    comment = Color(0xFF565F89),
                    string = Color(0xFF9ECE6A),
                    literal = Color(0xFFFF9E64),
                    api = Color(0xFF7DCFFF),
                    keyword = Color(0xFFBB9AF7),
                    identifier = Color(0xFF7AA2F7),
                ),
        )

    val catppuccinMocha =
        EditorTheme(
            id = "catppuccin_mocha",
            name = "Catppuccin Mocha",
            colors =
                EditorThemeColors(
                    background = 0xFF181825.toInt(),
                    canvasBackground = 0xFF11111B.toInt(),
                    surface = 0xFF1E1E2E.toInt(),
                    surfaceVariant = 0xFF313244.toInt(),
                    onSurface = 0xFFCDD6F4.toInt(),
                    onSurfaceVariant = 0xFFA6ADC8.toInt(),
                    primary = 0xFFCBA6F7.toInt(),
                    onPrimary = 0xFF1E1E2E.toInt(),
                    primaryContainer = 0xFF45475A.toInt(),
                    onPrimaryContainer = 0xFFF5E0DC.toInt(),
                    secondary = 0xFFA6E3A1.toInt(),
                    tertiary = 0xFF89B4FA.toInt(),
                    error = 0xFFF38BA8.toInt(),
                    outline = 0xFF6C7086.toInt(),
                    outlineVariant = 0xFF45475A.toInt(),
                ),
            syntax =
                JavaScriptSyntaxColors(
                    comment = Color(0xFF6C7086),
                    string = Color(0xFFA6E3A1),
                    literal = Color(0xFFFAB387),
                    api = Color(0xFF89B4FA),
                    keyword = Color(0xFFCBA6F7),
                    identifier = Color(0xFFF9E2AF),
                ),
        )

    val gruvboxLight =
        EditorTheme(
            id = "gruvbox_light",
            name = "Gruvbox Light",
            colors =
                EditorThemeColors(
                    background = 0xFFF2E5BC.toInt(),
                    canvasBackground = 0xFFEBDAB0.toInt(),
                    surface = 0xFFFBF1C7.toInt(),
                    surfaceVariant = 0xFFEBDBB2.toInt(),
                    onSurface = 0xFF3C3836.toInt(),
                    onSurfaceVariant = 0xFF665C54.toInt(),
                    primary = 0xFFB57614.toInt(),
                    onPrimary = 0xFFFBF1C7.toInt(),
                    primaryContainer = 0xFFD5C4A1.toInt(),
                    onPrimaryContainer = 0xFF282828.toInt(),
                    secondary = 0xFF79740E.toInt(),
                    tertiary = 0xFF427B58.toInt(),
                    error = 0xFF9D0006.toInt(),
                    outline = 0xFF928374.toInt(),
                    outlineVariant = 0xFFD5C4A1.toInt(),
                ),
            syntax =
                JavaScriptSyntaxColors(
                    comment = Color(0xFF928374),
                    string = Color(0xFF79740E),
                    literal = Color(0xFF8F3F71),
                    api = Color(0xFF076678),
                    keyword = Color(0xFF9D0006),
                    identifier = Color(0xFFB57614),
                ),
        )

    val builtInPresets: List<EditorTheme> =
        listOf(
            gruvboxDark,
            inkLike,
            inked,
            monokai,
            dracula,
            nord,
            solarizedDark,
            solarizedLight,
            tokyoNight,
            catppuccinMocha,
            gruvboxLight,
        )

    fun customTheme(colors: EditorThemeColors): EditorTheme =
        EditorTheme(
            id = CUSTOM_ID,
            name = "Personalizado",
            colors = colors,
            syntax =
                JavaScriptSyntaxColors(
                    comment = Color(colors.onSurfaceVariant),
                    string = Color(colors.secondary),
                    literal = Color(colors.tertiary),
                    api = Color(colors.primary),
                    keyword = Color(colors.error),
                    identifier = lerp(Color(colors.primary), Color(colors.onSurface), 0.25f),
                ),
            isBuiltIn = false,
        )

    fun resolve(themeId: String, customColors: EditorThemeColors): EditorTheme =
        if (themeId == CUSTOM_ID) customTheme(customColors)
        else builtInPresets.firstOrNull { it.id == themeId } ?: gruvboxDark
}

object ActiveEditorThemeState {
    @Volatile
    var current: EditorTheme = EditorThemes.gruvboxDark
}

@Stable
class EditorThemeController(
    private val preferences: SharedPreferences,
) {
    constructor(context: Context) :
        this(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))

    var selectedThemeId by mutableStateOf(loadThemeId())
        private set

    var customColors by mutableStateOf(loadCustomColors())
        private set

    var previewColors by mutableStateOf<EditorThemeColors?>(null)
        private set

    val activeTheme: EditorTheme
        get() = previewColors?.let { EditorThemes.customTheme(it) }
            ?: EditorThemes.resolve(selectedThemeId, customColors)

    fun setPreview(colors: EditorThemeColors?) {
        previewColors = colors
    }

    fun selectTheme(themeId: String) {
        val normalized =
            if (themeId == EditorThemes.CUSTOM_ID || EditorThemes.builtInPresets.any { it.id == themeId }) {
                themeId
            } else {
                EditorThemes.GRUVBOX_DARK_ID
            }
        previewColors = null
        selectedThemeId = normalized
        preferences.edit().putString(KEY_THEME_ID, normalized).apply()
    }

    fun updateCustomColors(colors: EditorThemeColors, activate: Boolean = true) {
        previewColors = null
        customColors = colors
        if (activate) {
            selectedThemeId = EditorThemes.CUSTOM_ID
        }
        preferences.edit()
            .putString(KEY_CUSTOM_COLORS, colors.toJson().toString())
            .apply {
                if (activate) putString(KEY_THEME_ID, EditorThemes.CUSTOM_ID)
            }
            .apply()
    }

    fun updateCustomColor(role: ThemeColorRole, argb: Int, activate: Boolean = true) {
        updateCustomColors(customColors.withColor(role, argb), activate = activate)
    }

    fun copyPresetToCustom(preset: EditorTheme, activate: Boolean = true) {
        updateCustomColors(preset.colors, activate = activate)
    }

    private fun loadThemeId(): String {
        val raw = runCatching { preferences.getString(KEY_THEME_ID, EditorThemes.GRUVBOX_DARK_ID) }.getOrNull()
        val stored = if (raw == "ink") "ink-like" else raw
        return if (stored == EditorThemes.CUSTOM_ID || EditorThemes.builtInPresets.any { it.id == stored }) {
            stored!!
        } else {
            EditorThemes.GRUVBOX_DARK_ID
        }
    }

    private fun loadCustomColors(): EditorThemeColors {
        val raw = runCatching { preferences.getString(KEY_CUSTOM_COLORS, null) }.getOrNull()
            ?: return EditorThemes.gruvboxDark.colors
        return runCatching {
            EditorThemeColors.fromJson(JSONObject(raw), EditorThemes.gruvboxDark.colors)
        }.getOrElse { EditorThemes.gruvboxDark.colors }
    }

    companion object {
        const val PREFS_NAME = "esenho_workspace"
        const val KEY_THEME_ID = "theme_id"
        const val KEY_CUSTOM_COLORS = "custom_theme_colors"
    }
}

val LocalEditorTheme = staticCompositionLocalOf { EditorThemes.gruvboxDark }
val LocalEditorThemeController = staticCompositionLocalOf<EditorThemeController?> { null }

internal fun isGrayscaleArgb(argb: Int): Boolean {
    val r = (argb ushr 16) and 0xFF
    val g = (argb ushr 8) and 0xFF
    val b = argb and 0xFF
    return r == g && g == b
}

internal fun formatHexColor(argb: Int): String = "#%06X".format(argb and 0xFFFFFF)

internal fun parseHexColor(text: String): Int? {
    val clean = text.trim().removePrefix("#")
    if (clean.length != 6) return null
    val rgb = clean.toIntOrNull(16) ?: return null
    return rgb or 0xFF000000.toInt()
}

internal fun contrastRatio(foregroundArgb: Int, backgroundArgb: Int): Float {
    val l1 = Color(foregroundArgb).luminance()
    val l2 = Color(backgroundArgb).luminance()
    val hi = max(l1, l2)
    val lo = min(l1, l2)
    return (hi + 0.05f) / (lo + 0.05f)
}

internal fun bestContrastColor(backgroundArgb: Int, firstCandidate: Int, secondCandidate: Int): Int =
    if (contrastRatio(firstCandidate, backgroundArgb) >= contrastRatio(secondCandidate, backgroundArgb)) {
        firstCandidate
    } else {
        secondCandidate
    }
