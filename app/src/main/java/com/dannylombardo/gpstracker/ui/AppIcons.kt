package com.dannylombardo.gpstracker.ui

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dannylombardo.gpstracker.R

/**
 * Home screen icon choices. Each one is an `<activity-alias>` in the manifest with its own icon;
 * exactly one alias is enabled at a time, so the launcher shows that icon. The phone remembers
 * which alias is enabled, so there is nothing to store ourselves.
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

/** A row of round icon previews; tapping one switches the home screen icon. */
@Composable
internal fun AppIconPicker(selected: AppIcon, onSelect: (AppIcon) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        AppIcon.entries.forEach { icon ->
            val isSelected = icon == selected
            Column(
                Modifier
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(role = Role.RadioButton) { if (!isSelected) onSelect(icon) }
                    .semantics { this.selected = isSelected; contentDescription = "${icon.label} icon" }
                    .padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .size(60.dp)
                        .border(
                            BorderStroke(2.5.dp, if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent),
                            CircleShape,
                        )
                        .padding(4.dp)
                        .clip(CircleShape),
                ) {
                    // Launchers show the middle 72 of the 108 dp layers, so zoom in by 1.5x to match.
                    listOf(icon.background, icon.foreground).forEach { res ->
                        Image(
                            painter = painterResource(res),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().graphicsLayer(scaleX = 1.5f, scaleY = 1.5f),
                        )
                    }
                }
                Text(
                    icon.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}
