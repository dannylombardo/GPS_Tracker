package com.dannylombardo.gpstracker.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import java.util.Locale
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dannylombardo.gpstracker.ui.theme.LocalDesigns
import com.dannylombardo.gpstracker.ui.theme.StatDesign
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import com.dannylombardo.gpstracker.ui.theme.tabular

/** A screen's big title, with an optional line under it. */
@Composable
internal fun ScreenHeader(title: String, subtitle: String? = null) {
    LargeTitle(title, subtitle)
}

/** A small accent-coloured heading over a group of rows, as in Android's settings lists. */
@Composable
internal fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 16.dp, top = 12.dp),
    )
}

/** An icon in a tinted circle. */
@Composable
internal fun IconBadge(
    icon: ImageVector,
    container: Color,
    content: Color,
    size: Dp = 40.dp,
) {
    Box(
        Modifier.size(size).background(container, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(size * 0.55f))
    }
}

/** A big number with its unit set smaller beside it, like "123.4 km". */
@Composable
internal fun BigNumber(
    value: String,
    unit: String,
    color: Color = MaterialTheme.colorScheme.onSurface,
    style: TextStyle = MaterialTheme.typography.displayMedium,
    modifier: Modifier = Modifier,
) {
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        Text(value, style = style.tabular(), color = color)
        Text(
            unit,
            style = MaterialTheme.typography.titleLarge,
            color = color.copy(alpha = 0.75f),
            modifier = Modifier.padding(start = 6.dp, bottom = 6.dp),
        )
    }
}

/** One figure in a grid of stats: icon, value, and what it is. */
@Composable
internal fun StatTile(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary,
) {
    GlassCard(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                Modifier.size(30.dp).background(accent.copy(alpha = 0.14f), RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            }
            Text(value, style = MaterialTheme.typography.titleLarge.tabular())
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** A row of equally wide stat tiles; give each one Modifier.weight(1f). */
@Composable
internal fun StatRow(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

/** A small value and label on a coloured hero card, in the picked stat design. */
@Composable
internal fun HeroStat(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    val design = LocalDesigns.current.stats
    val pill = RoundedCornerShape(20.dp)
    val box = RoundedCornerShape(14.dp)
    Column(
        when (design) {
            StatDesign.Boxed -> modifier
                .background(color.copy(alpha = 0.14f), box)
                .border(0.5.dp, color.copy(alpha = 0.18f), box)
                .padding(horizontal = 10.dp, vertical = 8.dp)
            StatDesign.Pills -> modifier
                .background(color.copy(alpha = 0.18f), pill)
                .padding(horizontal = 6.dp, vertical = 8.dp)
            StatDesign.Plain -> modifier.padding(vertical = 2.dp)
            StatDesign.Divided -> modifier
                .drawBehind {
                    drawLine(color.copy(alpha = 0.35f), Offset(0f, 2.dp.toPx()), Offset(0f, size.height - 2.dp.toPx()), 1.5.dp.toPx())
                }
                .padding(start = 10.dp, top = 2.dp, bottom = 2.dp)
        },
        horizontalAlignment = if (design == StatDesign.Pills) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        Text(
            value,
            style = (if (design == StatDesign.Plain) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium).tabular(),
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = color.copy(alpha = 0.8f),
            // Centred pills are narrower, so their labels may take two lines rather than be cut off.
            maxLines = if (design == StatDesign.Pills) 2 else 1,
            textAlign = if (design == StatDesign.Pills) TextAlign.Center else TextAlign.Start,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Whether kilometre totals count up from zero (Settings > Count up kilometres). */
internal val LocalCountUp = staticCompositionLocalOf { true }

/**
 * Which one-time count-ups have already played since the app was opened. Kept for the
 * life of the app's process, so the main page counts up when you open the app but not
 * every time you come back to it from a drive, a day or another tab.
 */
internal object CountUpOnce {
    val played: MutableSet<String> = mutableSetOf()
}

/**
 * Kilometres in big type that count up to their value, like a fitness app's rings.
 * With [once] set, it counts up from zero only the first time it shows after the app
 * opens; after that it starts at its value and only rolls to a new one when it changes
 * (another week, another car). With count-up turned off in Settings it never animates.
 */
@Composable
internal fun CountingKm(
    meters: Double,
    color: Color = MaterialTheme.colorScheme.onSurface,
    style: TextStyle = MaterialTheme.typography.displayLarge,
    modifier: Modifier = Modifier,
    once: String? = null,
) {
    val enabled = LocalCountUp.current
    val target = (meters / 1000).toFloat()
    val shown = remember {
        val intro = enabled && (once == null || once !in CountUpOnce.played)
        Animatable(if (intro) 0f else target)
    }
    LaunchedEffect(target, enabled) {
        if (!enabled) {
            shown.snapTo(target)
            return@LaunchedEffect
        }
        // Marked as it starts, so leaving mid-count doesn't replay it next time.
        if (once != null && target > 0f) CountUpOnce.played += once
        shown.animateTo(target, tween(durationMillis = 900, easing = FastOutSlowInEasing))
    }
    BigNumber(String.format(Locale.getDefault(), "%.1f", shown.value), "km", color = color, style = style, modifier = modifier)
}

/** A round frosted arrow button for the coloured headline cards. */
@Composable
internal fun HeroArrow(icon: ImageVector, contentDescription: String, enabled: Boolean, onClick: () -> Unit) {
    // A 48dp touch area (Android's minimum) around the 36dp circle you see.
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .background(Color.White.copy(alpha = if (enabled) 0.2f else 0.08f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = contentDescription,
                tint = Color.White.copy(alpha = if (enabled) 1f else 0.35f),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/** "Home → Work" names for drives by trip id, from the places the app has learned. Empty until it knows any. */
internal val LocalDriveLabels = androidx.compose.runtime.staticCompositionLocalOf<Map<Long, String>> { emptyMap() }
