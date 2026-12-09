package com.dannylombardo.gpstracker.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.dannylombardo.gpstracker.R

/*
 * The fonts you can pick in Settings. All are from Google Fonts under the SIL Open Font
 * Licence (third_party/fonts), cut down to Latin letters and stored in res/font in three
 * weights (regular, medium, bold) where the design has them; Android draws the rest.
 */
enum class AppFont(
    val label: String,
    val category: String,
    private val regular: Int?,
    private val medium: Int?,
    private val bold: Int?,
) {
    System("Phone default", "Sans", null, null, null),
    Inter("Inter", "Clean sans", R.font.inter_regular, R.font.inter_medium, R.font.inter_bold),
    Poppins("Poppins", "Clean sans", R.font.poppins_regular, R.font.poppins_medium, R.font.poppins_bold),
    Montserrat("Montserrat", "Clean sans", R.font.montserrat_regular, R.font.montserrat_medium, R.font.montserrat_bold),
    DmSans("DM Sans", "Clean sans", R.font.dm_sans_regular, R.font.dm_sans_medium, R.font.dm_sans_bold),
    Manrope("Manrope", "Clean sans", R.font.manrope_regular, R.font.manrope_medium, R.font.manrope_bold),
    Jakarta("Plus Jakarta Sans", "Clean sans", R.font.jakarta_regular, R.font.jakarta_medium, R.font.jakarta_bold),
    Outfit("Outfit", "Clean sans", R.font.outfit_regular, R.font.outfit_medium, R.font.outfit_bold),
    Lexend("Lexend", "Clean sans", R.font.lexend_regular, R.font.lexend_medium, R.font.lexend_bold),
    Nunito("Nunito", "Clean sans", R.font.nunito_regular, R.font.nunito_medium, R.font.nunito_bold),
    SpaceGrotesk("Space Grotesk", "Clean sans", R.font.space_grotesk_regular, R.font.space_grotesk_medium, R.font.space_grotesk_bold),
    Orbitron("Orbitron", "Racing & tech", R.font.orbitron_regular, R.font.orbitron_medium, R.font.orbitron_bold),
    Michroma("Michroma", "Racing & tech", R.font.michroma_regular, null, null),
    Rajdhani("Rajdhani", "Racing & tech", R.font.rajdhani_regular, R.font.rajdhani_medium, R.font.rajdhani_bold),
    Exo2("Exo 2", "Racing & tech", R.font.exo2_regular, R.font.exo2_medium, R.font.exo2_bold),
    Titillium("Titillium Web", "Racing & tech", R.font.titillium_regular, R.font.titillium_medium, R.font.titillium_bold),
    Saira("Saira", "Racing & tech", R.font.saira_regular, R.font.saira_medium, R.font.saira_bold),
    SairaCondensed("Saira Condensed", "Racing & tech", R.font.saira_condensed_regular, R.font.saira_condensed_medium, R.font.saira_condensed_bold),
    Oxanium("Oxanium", "Racing & tech", R.font.oxanium_regular, R.font.oxanium_medium, R.font.oxanium_bold),
    ChakraPetch("Chakra Petch", "Racing & tech", R.font.chakra_petch_regular, R.font.chakra_petch_medium, R.font.chakra_petch_bold),
    Audiowide("Audiowide", "Racing & tech", R.font.audiowide_regular, null, null),
    RussoOne("Russo One", "Racing & tech", R.font.russo_one_regular, null, null),
    Oswald("Oswald", "Condensed", R.font.oswald_regular, R.font.oswald_medium, R.font.oswald_bold),
    BarlowCondensed("Barlow Condensed", "Condensed", R.font.barlow_condensed_regular, R.font.barlow_condensed_medium, R.font.barlow_condensed_bold),
    BebasNeue("Bebas Neue", "Condensed", R.font.bebas_neue_regular, null, null),
    Playfair("Playfair Display", "Serif", R.font.playfair_regular, R.font.playfair_medium, R.font.playfair_bold),
    Bitter("Bitter", "Serif", R.font.bitter_regular, R.font.bitter_medium, R.font.bitter_bold),
    Lora("Lora", "Serif", R.font.lora_regular, R.font.lora_medium, R.font.lora_bold),
    JetBrainsMono("JetBrains Mono", "Mono", R.font.jetbrains_mono_regular, R.font.jetbrains_mono_medium, R.font.jetbrains_mono_bold),
    SpaceMono("Space Mono", "Mono", R.font.space_mono_regular, null, R.font.space_mono_bold),
    Comfortaa("Comfortaa", "Fun", R.font.comfortaa_regular, R.font.comfortaa_medium, R.font.comfortaa_bold),
    Fredoka("Fredoka", "Fun", R.font.fredoka_regular, R.font.fredoka_medium, R.font.fredoka_bold),
    Righteous("Righteous", "Fun", R.font.righteous_regular, null, null),
    Bungee("Bungee", "Fun", R.font.bungee_regular, null, null),
    PressStart("Press Start 2P", "Fun", R.font.press_start_regular, null, null),
    ;

    /** The Compose font family, or null for the phone's own font. */
    val family: FontFamily? by lazy {
        val r = regular ?: return@lazy null
        val list = buildList {
            // Only the weights the design really has; Android thickens the rest itself.
            add(Font(r, FontWeight.Normal))
            medium?.let { add(Font(it, FontWeight.Medium)) }
            bold?.let { add(Font(it, FontWeight.Bold)) }
        }
        FontFamily(list)
    }

    companion object {
        val categories: List<String> get() = entries.map { it.category }.distinct()
    }
}

/**
 * The type scale with [heading] on the big numbers and titles (display, headline and
 * title large) and [body] on everything else. Both default to the phone's font.
 */
internal fun typographyFor(base: Typography, heading: AppFont, body: AppFont): Typography {
    val h = heading.family
    val b = body.family
    if (h == null && b == null) return base
    fun TextStyle.with(f: FontFamily?) = if (f == null) this else copy(fontFamily = f)
    return base.copy(
        displayLarge = base.displayLarge.with(h),
        displayMedium = base.displayMedium.with(h),
        displaySmall = base.displaySmall.with(h),
        headlineLarge = base.headlineLarge.with(h),
        headlineMedium = base.headlineMedium.with(h),
        headlineSmall = base.headlineSmall.with(h),
        titleLarge = base.titleLarge.with(h),
        titleMedium = base.titleMedium.with(b),
        titleSmall = base.titleSmall.with(b),
        bodyLarge = base.bodyLarge.with(b),
        bodyMedium = base.bodyMedium.with(b),
        bodySmall = base.bodySmall.with(b),
        labelLarge = base.labelLarge.with(b),
        labelMedium = base.labelMedium.with(b),
        labelSmall = base.labelSmall.with(b),
    )
}
