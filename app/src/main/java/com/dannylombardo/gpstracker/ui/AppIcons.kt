package com.dannylombardo.gpstracker.ui

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import com.dannylombardo.gpstracker.R

/**
 * The launcher entries. Each one is an `<activity-alias>` in the manifest with its own icon.
 * The icon picker is gone (the app has one look), but the aliases stay so a phone that had
 * picked another icon keeps a working launcher entry. Only [Default] is enabled on new installs.
 */
enum class AppIcon(
    val alias: String,
    val label: String,
    @DrawableRes val background: Int,
    @DrawableRes val foreground: Int,
) {
    Sunset("LauncherSunset", "Sunset", R.drawable.ic_launcher_background, R.drawable.ic_launcher_foreground),
    Night("LauncherNight", "Night", R.drawable.ic_launcher_night_background, R.drawable.ic_launcher_foreground),
    Day("LauncherDay", "Daytime", R.drawable.ic_launcher_day_background, R.drawable.ic_launcher_foreground),
    Classic("LauncherClassic", "Classic", R.drawable.ic_launcher_classic_background, R.drawable.ic_launcher_classic_foreground);

    private fun component(context: Context) = ComponentName(context.packageName, "${context.packageName}.$alias")

    companion object {
        /** Sunset is the manifest default; the others start disabled. */
        val Default = Sunset

        fun current(context: Context): AppIcon {
            val pm = context.packageManager
            return entries.firstOrNull { icon ->
                when (pm.getComponentEnabledSetting(icon.component(context))) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                    PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> icon == Default
                    else -> false
                }
            } ?: Default
        }

        /** Turns the chosen alias on first, then the rest off, so the app never drops off the launcher. */
        fun apply(context: Context, choice: AppIcon) {
            val pm = context.packageManager
            pm.setComponentEnabledSetting(
                choice.component(context),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
            entries.filter { it != choice }.forEach {
                pm.setComponentEnabledSetting(
                    it.component(context),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
    }
}
