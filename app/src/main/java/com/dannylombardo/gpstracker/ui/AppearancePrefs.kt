package com.dannylombardo.gpstracker.ui

import android.content.Context
import androidx.core.content.edit
import com.dannylombardo.gpstracker.ui.theme.AppFont
import com.dannylombardo.gpstracker.ui.theme.BarDesign
import com.dannylombardo.gpstracker.ui.theme.Designs
import com.dannylombardo.gpstracker.ui.theme.DriveRowDesign
import com.dannylombardo.gpstracker.ui.theme.FuelCardDesign
import com.dannylombardo.gpstracker.ui.theme.FuelRowDesign
import com.dannylombardo.gpstracker.ui.theme.StatDesign
import com.dannylombardo.gpstracker.ui.theme.WeekDesign
import com.dannylombardo.gpstracker.ui.theme.Appearance
import com.dannylombardo.gpstracker.ui.theme.CardStyle
import com.dannylombardo.gpstracker.ui.theme.ColorTheme
import com.dannylombardo.gpstracker.ui.theme.CornerStyle
import com.dannylombardo.gpstracker.ui.theme.HeaderStyle
import com.dannylombardo.gpstracker.ui.theme.LayoutStyle
import com.dannylombardo.gpstracker.ui.theme.NavStyle
import com.dannylombardo.gpstracker.ui.theme.Spacing
import com.dannylombardo.gpstracker.ui.theme.TextSize
import com.dannylombardo.gpstracker.ui.theme.ThemeMode

/** Light or dark, colours, fonts and layout, and the count-up animation. */
internal object AppearancePrefs {
    private const val FILE = "appearance"
    private const val KEY_THEME = "theme"
    private const val KEY_WALLPAPER = "wallpaperColors"
    private const val KEY_COUNT_UP = "countUp"

    fun themeMode(context: Context): ThemeMode {
        val saved = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY_THEME, null)
        return ThemeMode.entries.firstOrNull { it.name == saved } ?: ThemeMode.System
    }

    fun setThemeMode(context: Context, mode: ThemeMode) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putString(KEY_THEME, mode.name) }
    }

    /** Whether to colour the app from the phone's wallpaper (Material You) instead of racing red. */
    fun wallpaperColors(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_WALLPAPER, false)

    fun setWallpaperColors(context: Context, on: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putBoolean(KEY_WALLPAPER, on) }
    }

    /** Whether kilometre totals count up from zero when they appear. On unless turned off. */
    fun countUp(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_COUNT_UP, true)

    fun setCountUp(context: Context, on: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putBoolean(KEY_COUNT_UP, on) }
    }

    /** Colour theme, fonts and layout. Anything missing or unknown falls back to the original look. */
    fun appearance(context: Context): Appearance {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        fun <T : Enum<T>> read(key: String, values: Array<T>, default: T): T {
            val saved = prefs.getString(key, null)
            return values.firstOrNull { it.name == saved } ?: default
        }
        val d = Appearance()
        return Appearance(
            colors = read("colors", ColorTheme.entries.toTypedArray(), d.colors),
            pureBlack = prefs.getBoolean("pureBlack", d.pureBlack),
            headingFont = read("headingFont", AppFont.entries.toTypedArray(), d.headingFont),
            bodyFont = read("bodyFont", AppFont.entries.toTypedArray(), d.bodyFont),
            textSize = read("textSize", TextSize.entries.toTypedArray(), d.textSize),
            layout = LayoutStyle(
                nav = read("nav", NavStyle.entries.toTypedArray(), d.layout.nav),
                cards = read("cards", CardStyle.entries.toTypedArray(), d.layout.cards),
                corners = read("corners", CornerStyle.entries.toTypedArray(), d.layout.corners),
                spacing = read("spacing", Spacing.entries.toTypedArray(), d.layout.spacing),
                header = read("header", HeaderStyle.entries.toTypedArray(), d.layout.header),
            ),
            designs = Designs(
                week = read("weekDesign", WeekDesign.entries.toTypedArray(), d.designs.week),
                driveRow = read("driveRowDesign", DriveRowDesign.entries.toTypedArray(), d.designs.driveRow),
                fuelCard = read("fuelCardDesign", FuelCardDesign.entries.toTypedArray(), d.designs.fuelCard),
                fuelRow = read("fuelRowDesign", FuelRowDesign.entries.toTypedArray(), d.designs.fuelRow),
                stats = read("statDesign", StatDesign.entries.toTypedArray(), d.designs.stats),
                bars = read("barDesign", BarDesign.entries.toTypedArray(), d.designs.bars),
            ),
        )
    }

    fun setAppearance(context: Context, a: Appearance) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit {
            putString("colors", a.colors.name)
            putBoolean("pureBlack", a.pureBlack)
            putString("headingFont", a.headingFont.name)
            putString("bodyFont", a.bodyFont.name)
            putString("textSize", a.textSize.name)
            putString("nav", a.layout.nav.name)
            putString("cards", a.layout.cards.name)
            putString("corners", a.layout.corners.name)
            putString("spacing", a.layout.spacing.name)
            putString("header", a.layout.header.name)
            putString("weekDesign", a.designs.week.name)
            putString("driveRowDesign", a.designs.driveRow.name)
            putString("fuelCardDesign", a.designs.fuelCard.name)
            putString("fuelRowDesign", a.designs.fuelRow.name)
            putString("statDesign", a.designs.stats.name)
            putString("barDesign", a.designs.bars.name)
        }
    }
}
