package com.dannylombardo.gpstracker.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * The app's single design: Material 3 components in a calm, minimal One UI / GNOME style.
 * Neutral surfaces, one accent, rounded cards, the phone's font, light and dark following
 * the phone. There are no theme, font or layout options.
 */

/** Whether the app is drawing in dark mode, which can differ from the phone's setting. */
val LocalDarkTheme = staticCompositionLocalOf { false }

/**
 * The fixed accent colours the app uses beyond the Material roles (chart series, stat
 * icons, status dots), plus the surface roles under their older names. The surface
 * entries come from the colour scheme.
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

val LocalAppleColors = staticCompositionLocalOf { accents(false, AppLight) }

/** Shorthand for the extra colours: `MaterialTheme.apple.green`. */
val MaterialTheme.apple: AppleColors
    @Composable get() = LocalAppleColors.current

/*
 * One neutral palette, light and dark, with a single blue accent: white cards on a soft grey
 * page in light mode, charcoal cards on near-black in dark mode, the way One UI and GNOME
 * lay out their apps. Nothing else in the app picks colours.
 */
private val AppLight = lightColorScheme(
    primary = Color(0xFF2563EB),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDDE7FF),
    onPrimaryContainer = Color(0xFF0B2A6B),
    secondary = Color(0xFF5B5F68),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE7E9EF),
    onSecondaryContainer = Color(0xFF191B20),
    tertiary = Color(0xFF9A5B00),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFE3BF),
    onTertiaryContainer = Color(0xFF3A2200),
    error = Color(0xFFD7263D),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDADC),
    onErrorContainer = Color(0xFF5C0010),
    background = Color(0xFFF3F4F6),
    onBackground = Color(0xFF111215),
    surface = Color(0xFFF3F4F6),
    onSurface = Color(0xFF111215),
    surfaceVariant = Color(0xFFE6E7EB),
    onSurfaceVariant = Color(0xFF60636B),
    outline = Color(0xFF8E9199),
    outlineVariant = Color(0xFFE1E2E6),
    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFF2A2B2F),
    inverseOnSurface = Color(0xFFF1F2F4),
    inversePrimary = Color(0xFF9DBBFF),
    surfaceTint = Color(0xFFF3F4F6),
    surfaceDim = Color(0xFFE4E5E8),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFF8F8FA),
    surfaceContainerHighest = Color(0xFFEBECEF),
)

private val AppDark = darkColorScheme(
    primary = Color(0xFF8EB2FF),
    onPrimary = Color(0xFF062A6E),
    primaryContainer = Color(0xFF1E3D85),
    onPrimaryContainer = Color(0xFFDDE7FF),
    secondary = Color(0xFFC3C6CF),
    onSecondary = Color(0xFF2B2E34),
    secondaryContainer = Color(0xFF30333A),
    onSecondaryContainer = Color(0xFFE7E9EF),
    tertiary = Color(0xFFFFB868),
    onTertiary = Color(0xFF3A2200),
    tertiaryContainer = Color(0xFF5A3600),
    onTertiaryContainer = Color(0xFFFFE3BF),
    error = Color(0xFFFF8A94),
    onError = Color(0xFF5C0010),
    errorContainer = Color(0xFF8C0A22),
    onErrorContainer = Color(0xFFFFDADC),
    background = Color(0xFF0C0D0F),
    onBackground = Color(0xFFECEDF0),
    surface = Color(0xFF0C0D0F),
    onSurface = Color(0xFFECEDF0),
    surfaceVariant = Color(0xFF2A2C31),
    onSurfaceVariant = Color(0xFFA4A7AF),
    outline = Color(0xFF73767E),
    outlineVariant = Color(0xFF2C2E33),
    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFFECEDF0),
    inverseOnSurface = Color(0xFF2A2B2F),
    inversePrimary = Color(0xFF2563EB),
    surfaceTint = Color(0xFF0C0D0F),
    surfaceDim = Color(0xFF0C0D0F),
    surfaceBright = Color(0xFF2C2E33),
    surfaceContainerLowest = Color(0xFF08090A),
    surfaceContainerLow = Color(0xFF17181B),
    surfaceContainer = Color(0xFF1A1B1E),
    surfaceContainerHigh = Color(0xFF222326),
    surfaceContainerHighest = Color(0xFF2C2E32),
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

/**
 * What used to be the coloured headline cards. Headline cards are plain cards now, so these
 * are just the accent for each kind of card, and [content] is the normal text colour.
 */
object HeroColors {
    val drive: List<Color> @Composable get() = MaterialTheme.colorScheme.primary.let { listOf(it, it) }
    val fuel: List<Color> @Composable get() = MaterialTheme.apple.amber.let { listOf(it, it) }
    val live: List<Color> @Composable get() = MaterialTheme.apple.green.let { listOf(it, it) }
    val carbon: List<Color> @Composable get() = MaterialTheme.colorScheme.onSurface.let { listOf(it, it) }
    val content: Color @Composable get() = MaterialTheme.colorScheme.onSurface
}

/*
 * The phone's own font on the Material 3 type scale, with headings set semi-bold and big
 * numbers light, the way One UI and GNOME set their titles.
 */
private val AppTypography = Typography().let { base ->
    base.copy(
        displayLarge = base.displayLarge.copy(fontWeight = FontWeight.Normal, letterSpacing = (-1).sp),
        displayMedium = base.displayMedium.copy(fontWeight = FontWeight.Normal, letterSpacing = (-0.5).sp),
        displaySmall = base.displaySmall.copy(fontWeight = FontWeight.Normal),
        headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.SemiBold),
        headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
        headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        titleSmall = base.titleSmall.copy(fontWeight = FontWeight.SemiBold),
    )
}

/** Rounder corners than stock Material, like One UI's cards. */
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/** Same-width digits, so numbers don't jiggle as they change and line up in lists. */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

/** The app's one look. Light or dark follows the phone. */
@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val scheme = if (dark) AppDark else AppLight
    CompositionLocalProvider(
        LocalDarkTheme provides dark,
        LocalAppleColors provides accents(dark, scheme),
    ) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography, shapes = AppShapes) {
            // The pages are drawn on plain boxes rather than Material surfaces, so set the
            // default text and icon colour here; otherwise it stays black, even in dark mode.
            CompositionLocalProvider(LocalContentColor provides scheme.onSurface, content = content)
        }
    }
}
