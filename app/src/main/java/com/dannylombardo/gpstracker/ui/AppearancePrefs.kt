package com.dannylombardo.gpstracker.ui

import android.content.Context
import androidx.core.content.edit
import com.dannylombardo.gpstracker.ui.theme.ThemeMode

/** Whether the app follows the phone's light or dark setting, or sticks to one. */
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
}
