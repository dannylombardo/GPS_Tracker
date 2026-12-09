package com.dannylombardo.gpstracker.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight

/*
 * Material 3 / Material You. The colour scheme is the tonal palette of a racing-red seed
 * (what Material Theme Builder makes from #E10600), or the phone's wallpaper colours when
 * "Wallpaper colours" is on in Settings (Android 12 and up), or one of the other colour
 * themes in ColorThemes.kt. Type is the phone's own font on the standard Material type
 * scale unless another font is picked (Fonts.kt); layout choices live in Appearance.kt.
 */

/** Light, dark, or whatever the phone is set to. Picked in Settings. */
enum class ThemeMode { System, Light, Dark }

/** Whether the app is drawing in dark mode, which can differ from the phone's setting. */
val LocalDarkTheme = staticCompositionLocalOf { false }

/** Whether the phone can colour apps from its wallpaper (Material You, Android 12+). */
val dynamicColorSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/**
 * The fixed accent colours the app uses beyond the Material roles (chart series, stat
 * icons, status dots), plus the surface roles under their older names. The surface
 * entries come from the current colour scheme, so they follow wallpaper colours too.
 */
@Immutable
data class AppleColors(
    /** The motorsport accent: racing red. Gauge needles and route lines. */
    val racing: Color,
    /** Warm amber, like a gauge's warning light; the fuel accent. */
    val amber: Color,
    val blue: Color,
    val green: Color,
    val orange: Color,
    val red: Color,
    val teal: Color,
    val indigo: Color,
    val yellow: Color,
    /** The page background. */
    val groupedBackground: Color,
    /** Cards and grouped rows. */
    val card: Color,
    /** Fills for tracks, unselected controls and thumbnails. */
    val fill: Color,
    val separator: Color,
    val secondaryLabel: Color,
    val tertiaryLabel: Color,
)

private fun accents(dark: Boolean, scheme: ColorScheme) = if (dark) {
    AppleColors(
        racing = Color(0xFFFF4D40),
        amber = Color(0xFFFFB74D),
        blue = Color(0xFF8AB4F8),
        green = Color(0xFF81C995),
        orange = Color(0xFFFCAD70),
        red = Color(0xFFF28B82),
        teal = Color(0xFF78D9EC),
        indigo = Color(0xFFAECBFA),
        yellow = Color(0xFFFDD663),
        groupedBackground = scheme.surface,
        card = scheme.surfaceContainer,
        fill = scheme.surfaceContainerHighest,
        separator = scheme.outlineVariant,
        secondaryLabel = scheme.onSurfaceVariant,
        tertiaryLabel = scheme.outline,
    )
} else {
    AppleColors(
        racing = Color(0xFFE10600),
        amber = Color(0xFFF29900),
        blue = Color(0xFF1A73E8),
        green = Color(0xFF1E8E3E),
        orange = Color(0xFFE8710A),
        red = Color(0xFFD93025),
        teal = Color(0xFF129EAF),
        indigo = Color(0xFF4F5BD5),
        yellow = Color(0xFFF9AB00),
        groupedBackground = scheme.surface,
        card = scheme.surfaceContainer,
        fill = scheme.surfaceContainerHighest,
        separator = scheme.outlineVariant,
        secondaryLabel = scheme.onSurfaceVariant,
        tertiaryLabel = scheme.outline,
    )
}

val LocalAppleColors = staticCompositionLocalOf { accents(false, RacingLight) }

/** Shorthand for the extra colours: `MaterialTheme.apple.green`. */
val MaterialTheme.apple: AppleColors
    @Composable get() = LocalAppleColors.current

private val RacingLight = lightColorScheme(
    primary = Color(0xFFC00100),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDAD4),
    onPrimaryContainer = Color(0xFF930100),
    secondary = Color(0xFF775651),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFDAD4),
    onSecondaryContainer = Color(0xFF5D3F3B),
    tertiary = Color(0xFF705C2E),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFCDFA6),
    onTertiaryContainer = Color(0xFF574419),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF93000A),
    background = Color(0xFFFFF8F6),
    onBackground = Color(0xFF231918),
    surface = Color(0xFFFFF8F6),
    onSurface = Color(0xFF231918),
    surfaceVariant = Color(0xFFF5DDDA),
    onSurfaceVariant = Color(0xFF534341),
    outline = Color(0xFF857371),
    outlineVariant = Color(0xFFD8C2BE),
    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFF392E2C),
    inverseOnSurface = Color(0xFFFFEDEA),
    inversePrimary = Color(0xFFFFB4A8),
    surfaceTint = Color(0xFFC00100),
    surfaceDim = Color(0xFFE8D6D3),
    surfaceBright = Color(0xFFFFF8F6),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFF0EE),
    surfaceContainer = Color(0xFFFCEAE7),
    surfaceContainerHigh = Color(0xFFF7E4E1),
    surfaceContainerHighest = Color(0xFFF1DFDC),
)

private val RacingDark = darkColorScheme(
    primary = Color(0xFFFFB4A8),
    onPrimary = Color(0xFF690100),
    primaryContainer = Color(0xFF930100),
    onPrimaryContainer = Color(0xFFFFDAD4),
    secondary = Color(0xFFE7BDB6),
    onSecondary = Color(0xFF442925),
    secondaryContainer = Color(0xFF5D3F3B),
    onSecondaryContainer = Color(0xFFFFDAD4),
    tertiary = Color(0xFFDFC38C),
    onTertiary = Color(0xFF3E2E04),
    tertiaryContainer = Color(0xFF574419),
    onTertiaryContainer = Color(0xFFFCDFA6),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF1A1110),
    onBackground = Color(0xFFF1DFDC),
    surface = Color(0xFF1A1110),
    onSurface = Color(0xFFF1DFDC),
    surfaceVariant = Color(0xFF534341),
    onSurfaceVariant = Color(0xFFD8C2BE),
    outline = Color(0xFFA08C89),
    outlineVariant = Color(0xFF534341),
    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFFF1DFDC),
    inverseOnSurface = Color(0xFF392E2C),
    inversePrimary = Color(0xFFC00100),
    surfaceTint = Color(0xFFFFB4A8),
    surfaceDim = Color(0xFF1A1110),
    surfaceBright = Color(0xFF423735),
    surfaceContainerLowest = Color(0xFF140C0B),
    surfaceContainerLow = Color(0xFF231918),
    surfaceContainer = Color(0xFF271D1C),
    surfaceContainerHigh = Color(0xFF322826),
    surfaceContainerHighest = Color(0xFF3D3231),
)

/** Where a drive started and ended, on the map and in route previews. */
object RouteColors {
    val start = Color(0xFF34A853)
    val end = Color(0xFFEA4335)
}

/** Route colours on the drive map, slowest to fastest. Red under 10 km/h, yellow to 50, green to 90, purple above. */
object SpeedColors {
    val crawling = Color(0xFFE5392F)
    val slow = Color(0xFFF2B705)
    val fast = Color(0xFF26A65B)
    val fastest = Color(0xFF8E44E0)
}

/** The coloured headline cards: driving in the theme colour (racing red by default), amber for fuel, green while recording. Same in light and dark. */
object HeroColors {
    val drive: List<Color> @Composable get() = LocalHeroPalette.current.drive
    val fuel: List<Color> @Composable get() = LocalHeroPalette.current.fuel
    val live: List<Color> @Composable get() = LocalHeroPalette.current.live

    /** Graphite, for cards that should look like a dashboard. */
    val carbon: List<Color> @Composable get() = LocalHeroPalette.current.carbon
    val content = Color.White
}

internal val LocalHeroPalette = staticCompositionLocalOf { DefaultHero }

/*
 * The standard Material 3 type scale in the system font, with the big numbers and
 * headings a touch heavier so stats read at a glance.
 */
private val AppTypography = Typography().let { base ->
    base.copy(
        displayLarge = base.displayLarge.copy(fontWeight = FontWeight.Medium),
        displayMedium = base.displayMedium.copy(fontWeight = FontWeight.Medium),
        displaySmall = base.displaySmall.copy(fontWeight = FontWeight.Medium),
        headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.Medium),
        headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Medium),
        headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Medium),
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Medium),
    )
}

/** Same-width digits, so numbers don't jiggle as they change and line up in lists. */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

@Composable
fun AppTheme(
    mode: ThemeMode = ThemeMode.System,
    wallpaperColors: Boolean = false,
    appearance: Appearance = Appearance(),
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    val context = LocalContext.current
    val theme = appearance.colors
    val base = when {
        wallpaperColors && dynamicColorSupported ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        theme == ColorTheme.Racing -> if (dark) RacingDark else RacingLight
        else -> remember(theme, dark) { if (dark) darkSchemeFor(theme) else lightSchemeFor(theme) }
    }
    val scheme = if (dark && appearance.pureBlack) base.pureBlack() else base
    val usesTheme = !(wallpaperColors && dynamicColorSupported)
    val extra = accents(dark, scheme).let { a ->
        val racing = if (usesTheme) racingAccentFor(theme, dark) else null
        if (racing != null) a.copy(racing = racing) else a
    }
    val hero = if (usesTheme) remember(theme) { heroFor(theme) } else DefaultHero
    val typography = remember(appearance.headingFont, appearance.bodyFont) {
        typographyFor(AppTypography, appearance.headingFont, appearance.bodyFont)
    }
    val shapes = remember(appearance.layout.corners) { shapesFor(appearance.layout.corners) }
    // Spacing and text size scale the whole app on top of the phone's own display and font size.
    val phone = LocalDensity.current
    val sized = remember(phone, appearance.layout.spacing, appearance.textSize) {
        Density(phone.density * appearance.layout.spacing.scale, phone.fontScale * appearance.textSize.scale)
    }
    CompositionLocalProvider(
        LocalDarkTheme provides dark,
        LocalAppleColors provides extra,
        LocalHeroPalette provides hero,
        LocalLayoutStyle provides appearance.layout,
        LocalDesigns provides appearance.designs,
        LocalDensity provides sized,
    ) {
        MaterialTheme(colorScheme = scheme, typography = typography, shapes = shapes) {
            // The pages are drawn on plain boxes rather than Material surfaces, so set the
            // default text and icon colour here; otherwise it stays black, even in dark mode.
            CompositionLocalProvider(LocalContentColor provides scheme.onSurface, content = content)
        }
    }
}
