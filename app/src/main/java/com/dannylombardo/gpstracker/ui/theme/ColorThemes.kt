package com.dannylombardo.gpstracker.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/** Which group a colour theme is listed under in the picker. */
enum class ThemeGroup(val label: String) {
    Classic("Motorsport"),
    Warm("Warm"),
    Cool("Cool"),
    Nature("Nature"),
    TwoTone("Two-tone liveries"),
    Moody("Moody"),
}

/**
 * The app's colour themes. Each is a seed colour (and for the two-tone liveries a second
 * colour for the tertiary role and fuel cards); [Tones] turns that into full light and
 * dark Material schemes. [Racing] is the original hand-made racing-red scheme and the default.
 */
enum class ColorTheme(
    val label: String,
    val seed: Long,
    val group: ThemeGroup,
    val accent: Long? = null,
    val mono: Boolean = false,
    val neutralChroma: Double = 4.0,
) {
    Racing("Racing red", 0xFFE10600, ThemeGroup.Classic),
    Rosso("Rosso", 0xFFC8102E, ThemeGroup.Classic),
    Papaya("Papaya", 0xFFFF8000, ThemeGroup.Classic),
    Verde("Verde mantis", 0xFF6BBE1E, ThemeGroup.Classic),
    RacingGreen("British racing green", 0xFF0B4F2E, ThemeGroup.Classic, neutralChroma = 6.0),
    MiamiBlue("Miami blue", 0xFF00A5D9, ThemeGroup.Classic),
    FrenchBlue("French racing blue", 0xFF0055A4, ThemeGroup.Classic),
    GialloModena("Giallo", 0xFFF6C700, ThemeGroup.Classic),

    Sunset("Sunset", 0xFFFF5E3A, ThemeGroup.Warm),
    Copper("Copper", 0xFFB87333, ThemeGroup.Warm),
    Sand("Desert sand", 0xFFC2A36B, ThemeGroup.Warm),
    Rose("Rose", 0xFFE8457A, ThemeGroup.Warm),
    HotPink("Hot pink", 0xFFFF1F8E, ThemeGroup.Warm),
    Burgundy("Burgundy", 0xFF7A1F3D, ThemeGroup.Warm),

    Ocean("Ocean", 0xFF0077B6, ThemeGroup.Cool),
    Ice("Ice", 0xFF7FC8F8, ThemeGroup.Cool),
    Cobalt("Cobalt", 0xFF2244CC, ThemeGroup.Cool),
    Violet("Violet", 0xFF7B3FE4, ThemeGroup.Cool),
    Lavender("Lavender", 0xFFA48BE0, ThemeGroup.Cool),
    Teal("Teal", 0xFF00897B, ThemeGroup.Cool),

    Forest("Forest", 0xFF2E7D32, ThemeGroup.Nature),
    Lime("Lime", 0xFF9ACD32, ThemeGroup.Nature),
    Olive("Olive drab", 0xFF6B6B2A, ThemeGroup.Nature),
    Mint("Mint", 0xFF3EB489, ThemeGroup.Nature),
    Autumn("Autumn", 0xFFC0571F, ThemeGroup.Nature),

    PetrolOrange("Petrol blue & orange", 0xFF6CB4E4, ThemeGroup.TwoTone, accent = 0xFFF47B20),
    NavyRed("Navy & red stripe", 0xFF1B2A6B, ThemeGroup.TwoTone, accent = 0xFFE4002B),
    BlackGold("Black & gold", 0xFF2B2B2B, ThemeGroup.TwoTone, accent = 0xFFC9A227, neutralChroma = 2.0),
    TealPurple("Teal & purple", 0xFF00A19B, ThemeGroup.TwoTone, accent = 0xFF7C3AED),
    RedYellow("Red & yellow", 0xFFD7141A, ThemeGroup.TwoTone, accent = 0xFFFFCC00),
    GreenYellow("Green & yellow", 0xFF00594F, ThemeGroup.TwoTone, accent = 0xFFFFD200),

    Graphite("Graphite", 0xFF5F6368, ThemeGroup.Moody, mono = true),
    Midnight("Midnight", 0xFF1A237E, ThemeGroup.Moody, neutralChroma = 8.0),
    Gunmetal("Gunmetal", 0xFF53606B, ThemeGroup.Moody),
    Plum("Plum", 0xFF5E2750, ThemeGroup.Moody, neutralChroma = 6.0),
    Espresso("Espresso", 0xFF6F4E37, ThemeGroup.Moody),
    ;

    val seedColor: Color get() = Color(seed)

    /** Second colour shown on the picker's swatch. */
    val swatchAccent: Color get() = accent?.let(::Color) ?: Color(palettes.tertiary.tone(60))

    internal val palettes: ThemePalettes by lazy {
        ThemePalettes.from(seed.toInt(), accent?.toInt(), neutralChroma, mono)
    }
}

private fun c(argb: Int) = Color(argb)

/** The Material light scheme for a theme, with standard Material 3 tone choices. */
internal fun lightSchemeFor(theme: ColorTheme): ColorScheme {
    val p = theme.palettes
    return lightColorScheme(
        primary = c(p.primary.tone(40)),
        onPrimary = c(p.primary.tone(100)),
        primaryContainer = c(p.primary.tone(90)),
        onPrimaryContainer = c(p.primary.tone(10)),
        secondary = c(p.secondary.tone(40)),
        onSecondary = c(p.secondary.tone(100)),
        secondaryContainer = c(p.secondary.tone(90)),
        onSecondaryContainer = c(p.secondary.tone(10)),
        tertiary = c(p.tertiary.tone(40)),
        onTertiary = c(p.tertiary.tone(100)),
        tertiaryContainer = c(p.tertiary.tone(90)),
        onTertiaryContainer = c(p.tertiary.tone(10)),
        background = c(p.neutral.tone(98)),
        onBackground = c(p.neutral.tone(10)),
        surface = c(p.neutral.tone(98)),
        onSurface = c(p.neutral.tone(10)),
        surfaceVariant = c(p.neutralVariant.tone(90)),
        onSurfaceVariant = c(p.neutralVariant.tone(30)),
        outline = c(p.neutralVariant.tone(50)),
        outlineVariant = c(p.neutralVariant.tone(80)),
        inverseSurface = c(p.neutral.tone(20)),
        inverseOnSurface = c(p.neutral.tone(95)),
        inversePrimary = c(p.primary.tone(80)),
        surfaceTint = c(p.primary.tone(40)),
        surfaceDim = c(p.neutral.tone(87)),
        surfaceBright = c(p.neutral.tone(98)),
        surfaceContainerLowest = c(p.neutral.tone(100)),
        surfaceContainerLow = c(p.neutral.tone(96)),
        surfaceContainer = c(p.neutral.tone(94)),
        surfaceContainerHigh = c(p.neutral.tone(92)),
        surfaceContainerHighest = c(p.neutral.tone(90)),
    )
}

/** The Material dark scheme for a theme. */
internal fun darkSchemeFor(theme: ColorTheme): ColorScheme {
    val p = theme.palettes
    return darkColorScheme(
        primary = c(p.primary.tone(80)),
        onPrimary = c(p.primary.tone(20)),
        primaryContainer = c(p.primary.tone(30)),
        onPrimaryContainer = c(p.primary.tone(90)),
        secondary = c(p.secondary.tone(80)),
        onSecondary = c(p.secondary.tone(20)),
        secondaryContainer = c(p.secondary.tone(30)),
        onSecondaryContainer = c(p.secondary.tone(90)),
        tertiary = c(p.tertiary.tone(80)),
        onTertiary = c(p.tertiary.tone(20)),
        tertiaryContainer = c(p.tertiary.tone(30)),
        onTertiaryContainer = c(p.tertiary.tone(90)),
        background = c(p.neutral.tone(6)),
        onBackground = c(p.neutral.tone(90)),
        surface = c(p.neutral.tone(6)),
        onSurface = c(p.neutral.tone(90)),
        surfaceVariant = c(p.neutralVariant.tone(30)),
        onSurfaceVariant = c(p.neutralVariant.tone(80)),
        outline = c(p.neutralVariant.tone(60)),
        outlineVariant = c(p.neutralVariant.tone(30)),
        inverseSurface = c(p.neutral.tone(90)),
        inverseOnSurface = c(p.neutral.tone(20)),
        inversePrimary = c(p.primary.tone(40)),
        surfaceTint = c(p.primary.tone(80)),
        surfaceDim = c(p.neutral.tone(6)),
        surfaceBright = c(p.neutral.tone(24)),
        surfaceContainerLowest = c(p.neutral.tone(4)),
        surfaceContainerLow = c(p.neutral.tone(10)),
        surfaceContainer = c(p.neutral.tone(12)),
        surfaceContainerHigh = c(p.neutral.tone(17)),
        surfaceContainerHighest = c(p.neutral.tone(22)),
    )
}

/** Dark mode on true black, for OLED screens: the page is black and cards sit just above it. */
internal fun ColorScheme.pureBlack(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0B0B0B),
    surfaceContainer = Color(0xFF121212),
    surfaceContainerHigh = Color(0xFF1A1A1A),
    surfaceContainerHighest = Color(0xFF242424),
)

/** The headline-card gradients for a theme: driving in the theme's colour, fuel in its accent (or amber). */
internal data class HeroPalette(
    val drive: List<Color>,
    val fuel: List<Color>,
    val live: List<Color>,
    val carbon: List<Color>,
)

internal val DefaultHero = HeroPalette(
    drive = listOf(Color(0xFFD32F2F), Color(0xFFB71C1C), Color(0xFF8E0E12)),
    fuel = listOf(Color(0xFFF57C00), Color(0xFFE65100), Color(0xFFBF360C)),
    live = listOf(Color(0xFF2E9D57), Color(0xFF1B7A3F), Color(0xFF0F5A2C)),
    carbon = listOf(Color(0xFF34343A), Color(0xFF232327), Color(0xFF17171A)),
)

internal fun heroFor(theme: ColorTheme): HeroPalette {
    if (theme == ColorTheme.Racing) return DefaultHero
    val p = theme.palettes
    // Dark enough for white text, but a dark seed keeps its own depth.
    val base = minOf(p.seedTone, 50.0).toInt().coerceAtLeast(22)
    val drive = listOf(c(p.vivid.tone(base)), c(p.vivid.tone(base - 9)), c(p.vivid.tone(base - 18)))
    val fuel = if (theme.accent != null) {
        val a = TonalPalette.of(theme.accent.toInt())
        val t = minOf(Tones.lch(theme.accent.toInt()).l, 56.0).toInt()
        listOf(c(a.tone(t)), c(a.tone(t - 9)), c(a.tone(t - 18)))
    } else {
        DefaultHero.fuel
    }
    return DefaultHero.copy(drive = drive, fuel = fuel)
}

/** The accent for gauge needles and route lines: the theme's colour at full strength. */
internal fun racingAccentFor(theme: ColorTheme, dark: Boolean): Color? {
    if (theme == ColorTheme.Racing) return null
    return c(theme.palettes.vivid.tone(if (dark) 70 else 48))
}
