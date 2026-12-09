package com.dannylombardo.gpstracker.ui.theme

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

/** How you move between tabs. */
enum class NavStyle(val label: String, val detail: String) {
    Bar("Bottom bar", "Material navigation bar with labels"),
    IconsOnly("Icons only", "Slim bottom bar, label on the current tab"),
    Floating("Floating pill", "A rounded bar hovering over the page"),
    Rail("Side rail", "Tabs down the left edge"),
    Top("Top tabs", "Tabs under the title, nothing at the bottom"),
}

/** How cards are drawn. */
enum class CardStyle(val label: String, val detail: String) {
    Tonal("Filled", "Soft tinted cards"),
    Outlined("Outlined", "Thin outline, page colour inside"),
    Elevated("Raised", "Cards cast a shadow"),
    Tinted("Tinted", "Cards washed in the theme colour"),
    Flat("Flat", "No card backgrounds, just lines"),
}

/** Corner shape for cards, sheets and buttons. */
enum class CornerStyle(val label: String) {
    Rounded("Rounded"),
    Soft("Extra round"),
    Sharp("Sharp"),
    Cut("Cut (chamfered)"),
}

/** How much fits on screen. Scales every size in the app. */
enum class Spacing(val label: String, val scale: Float) {
    Compact("Compact", 0.88f),
    Comfortable("Standard", 1f),
    Spacious("Big", 1.12f),
}

/** How a page's title is shown. */
enum class HeaderStyle(val label: String, val detail: String) {
    Large("Large title", "Big title at the top of the page"),
    Compact("Bar title", "Title stays in the top bar"),
    Centered("Centred", "Title centred in the top bar"),
}

/** Text size on top of the phone's own font size. */
enum class TextSize(val label: String, val scale: Float) {
    Small("Small", 0.9f),
    Default("Default", 1f),
    Large("Large", 1.12f),
    Huge("Huge", 1.25f),
}

/** The layout choices that shape the whole app. */
@Immutable
data class LayoutStyle(
    val nav: NavStyle = NavStyle.Bar,
    val cards: CardStyle = CardStyle.Tonal,
    val corners: CornerStyle = CornerStyle.Rounded,
    val spacing: Spacing = Spacing.Comfortable,
    val header: HeaderStyle = HeaderStyle.Large,
)

/** Ready-made layouts. [Classic] is the app as it was before layouts existed. */
enum class LayoutPreset(val label: String, val detail: String, val style: LayoutStyle) {
    Classic("Classic", "The standard look", LayoutStyle()),
    Floating(
        "Floating",
        "Pill tab bar, raised cards, extra-round corners",
        LayoutStyle(NavStyle.Floating, CardStyle.Elevated, CornerStyle.Soft, Spacing.Comfortable, HeaderStyle.Large),
    ),
    Cockpit(
        "Cockpit",
        "Side rail, outlined panels, cut corners, packed in",
        LayoutStyle(NavStyle.Rail, CardStyle.Outlined, CornerStyle.Cut, Spacing.Compact, HeaderStyle.Centered),
    ),
    PitWall(
        "Pit wall",
        "Tabs on top, sharp outlined panels",
        LayoutStyle(NavStyle.Top, CardStyle.Outlined, CornerStyle.Sharp, Spacing.Compact, HeaderStyle.Compact),
    ),
    Minimal(
        "Minimal",
        "No card boxes, icon-only tabs, quiet titles",
        LayoutStyle(NavStyle.IconsOnly, CardStyle.Flat, CornerStyle.Sharp, Spacing.Comfortable, HeaderStyle.Compact),
    ),
    Bubbly(
        "Bubbly",
        "Colour-washed round cards, floating tabs, roomy",
        LayoutStyle(NavStyle.Floating, CardStyle.Tinted, CornerStyle.Soft, Spacing.Spacious, HeaderStyle.Centered),
    ),
    Compact(
        "Compact",
        "More on screen: slim bar, smaller everything",
        LayoutStyle(NavStyle.IconsOnly, CardStyle.Tonal, CornerStyle.Rounded, Spacing.Compact, HeaderStyle.Compact),
    ),
    Glance(
        "Glance",
        "Big and bold, easy to read at a glance",
        LayoutStyle(NavStyle.Bar, CardStyle.Elevated, CornerStyle.Rounded, Spacing.Spacious, HeaderStyle.Large),
    ),
    ;

    companion object {
        fun matching(style: LayoutStyle): LayoutPreset? = entries.firstOrNull { it.style == style }
    }
}

/** Everything picked on the Theme & layout page. The defaults are the app's original look. */
@Immutable
data class Appearance(
    val colors: ColorTheme = ColorTheme.Racing,
    val pureBlack: Boolean = false,
    val headingFont: AppFont = AppFont.System,
    val bodyFont: AppFont = AppFont.System,
    val textSize: TextSize = TextSize.Default,
    val layout: LayoutStyle = LayoutStyle(),
)

/** The current layout choices, for the shared building blocks in Glass.kt and the tab bar. */
val LocalLayoutStyle = staticCompositionLocalOf { LayoutStyle() }

/** Material's shape scale for a corner style. */
internal fun shapesFor(corners: CornerStyle): Shapes {
    fun s(dp: Int): CornerBasedShape = when (corners) {
        CornerStyle.Cut -> CutCornerShape((dp * 0.6f).dp)
        else -> RoundedCornerShape(dp.dp)
    }
    return when (corners) {
        CornerStyle.Rounded -> Shapes(
            extraSmall = RoundedCornerShape(4.dp),
            small = RoundedCornerShape(8.dp),
            medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(24.dp),
            extraLarge = RoundedCornerShape(28.dp),
        )
        CornerStyle.Soft -> Shapes(
            extraSmall = RoundedCornerShape(8.dp),
            small = RoundedCornerShape(14.dp),
            medium = RoundedCornerShape(26.dp),
            large = RoundedCornerShape(34.dp),
            extraLarge = RoundedCornerShape(40.dp),
        )
        CornerStyle.Sharp -> Shapes(
            extraSmall = RoundedCornerShape(2.dp),
            small = RoundedCornerShape(3.dp),
            medium = RoundedCornerShape(4.dp),
            large = RoundedCornerShape(6.dp),
            extraLarge = RoundedCornerShape(8.dp),
        )
        CornerStyle.Cut -> Shapes(
            extraSmall = s(4),
            small = s(8),
            medium = s(16),
            large = s(24),
            extraLarge = s(28),
        )
    }
}
