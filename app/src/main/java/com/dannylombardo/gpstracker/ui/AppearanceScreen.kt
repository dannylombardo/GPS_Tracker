package com.dannylombardo.gpstracker.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannylombardo.gpstracker.ui.theme.AppFont
import com.dannylombardo.gpstracker.ui.theme.Appearance
import com.dannylombardo.gpstracker.ui.theme.CardStyle
import com.dannylombardo.gpstracker.ui.theme.ColorTheme
import com.dannylombardo.gpstracker.ui.theme.CornerStyle
import com.dannylombardo.gpstracker.ui.theme.HeaderStyle
import com.dannylombardo.gpstracker.ui.theme.HeroColors
import com.dannylombardo.gpstracker.ui.theme.LayoutPreset
import com.dannylombardo.gpstracker.ui.theme.LayoutStyle
import com.dannylombardo.gpstracker.ui.theme.NavStyle
import com.dannylombardo.gpstracker.ui.theme.Spacing
import com.dannylombardo.gpstracker.ui.theme.TextSize
import com.dannylombardo.gpstracker.ui.theme.ThemeGroup
import com.dannylombardo.gpstracker.ui.theme.apple
import com.dannylombardo.gpstracker.ui.theme.dynamicColorSupported
import com.dannylombardo.gpstracker.ui.theme.shapesFor
import com.dannylombardo.gpstracker.ui.theme.tabular

/** What a Theme & layout section is called, for Settings rows. */
internal val AppearanceSections = listOf("Colours", "Fonts", "Layout")

/**
 * Colour themes, fonts and layouts. Everything applies to the whole app the moment it's
 * tapped, and the preview card pinned at the top shows the headline card and a list card
 * in the current pick while you scroll through the options.
 */
@Composable
internal fun AppearanceScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val appearance by viewModel.appearance.collectAsStateWithLifecycle()
    val wallpaperColors by viewModel.wallpaperColors.collectAsStateWithLifecycle()
    val section by viewModel.appearanceSection.collectAsStateWithLifecycle()
    val scroll = rememberScrollState()

    PageScaffold(
        title = "Theme & layout",
        scrolled = scroll.value > 0,
        onBack = onBack,
        actions = {
            if (appearance != Appearance() || wallpaperColors) {
                GlassTextButton("Reset", onClick = {
                    viewModel.updateAppearance { Appearance() }
                    viewModel.setWallpaperColors(false)
                })
            }
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding()),
        ) {
            Column(
                Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                LivePreview()
                SegmentedControl(
                    options = AppearanceSections,
                    selected = section,
                    onSelect = viewModel::showAppearanceSection,
                    icons = listOf(Icons.Rounded.Palette, Icons.Rounded.FontDownload, Icons.Rounded.DashboardCustomize),
                )
            }
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(scroll)
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = padding.calculateBottomPadding() + 32.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                when (section) {
                    0 -> ColourOptions(
                        appearance = appearance,
                        wallpaperColors = wallpaperColors,
                        onWallpaper = viewModel::setWallpaperColors,
                        onPick = { theme ->
                            viewModel.setWallpaperColors(false)
                            viewModel.updateAppearance { it.copy(colors = theme) }
                        },
                        onPureBlack = { on -> viewModel.updateAppearance { it.copy(pureBlack = on) } },
                    )
                    1 -> FontOptions(appearance, onChange = viewModel::updateAppearance)
                    else -> LayoutOptions(appearance.layout, onChange = { layout ->
                        viewModel.updateAppearance { it.copy(layout = layout) }
                    })
                }
            }
        }
    }
}

/** A small slice of the app in the current colours, fonts and shapes. */
@Composable
private fun LivePreview() {
    val onHero = HeroColors.content
    HeroCard(HeroColors.drive, watermark = Icons.Rounded.DirectionsCar) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text("This week", style = MaterialTheme.typography.titleSmall, color = onHero.copy(alpha = 0.85f))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("248.6", style = MaterialTheme.typography.displaySmall.tabular(), color = onHero)
                    Text(
                        " km",
                        style = MaterialTheme.typography.titleMedium,
                        color = onHero.copy(alpha = 0.85f),
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }
                Text("12 drives · 4 h 32 min", style = MaterialTheme.typography.bodyMedium, color = onHero.copy(alpha = 0.85f))
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Top", style = MaterialTheme.typography.labelMedium, color = onHero.copy(alpha = 0.8f))
                Text("128 km/h", style = MaterialTheme.typography.titleLarge.tabular(), color = onHero)
            }
        }
    }
    Spacer(Modifier.height(0.dp))
    GlassCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(
                Icons.Rounded.LocalGasStation,
                container = MaterialTheme.apple.amber.copy(alpha = 0.18f),
                content = MaterialTheme.apple.amber,
                size = 36.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Fill-up · 45.2 L", style = MaterialTheme.typography.titleMedium)
                Text("7.4 L/100 km · \$0.11/km", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TintedButton("Open", onClick = {}, modifier = Modifier.height(36.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColourOptions(
    appearance: Appearance,
    wallpaperColors: Boolean,
    onWallpaper: (Boolean) -> Unit,
    onPick: (ColorTheme) -> Unit,
    onPureBlack: (Boolean) -> Unit,
) {
    GroupedSection(footer = "Pure black turns dark mode's grey page black, which saves battery on OLED screens.") {
        if (dynamicColorSupported) {
            GroupedRow(
                "Wallpaper colours",
                icon = Icons.Rounded.Palette,
                iconColor = MaterialTheme.colorScheme.primary,
                subtitle = "Material You colours from your wallpaper",
                onClick = { onWallpaper(!wallpaperColors) },
                trailing = { AppSwitch(checked = wallpaperColors, onCheckedChange = onWallpaper) },
            )
            RowDivider()
        }
        GroupedRow(
            "Pure black in dark mode",
            icon = Icons.Rounded.Contrast,
            iconColor = MaterialTheme.apple.secondaryLabel,
            onClick = { onPureBlack(!appearance.pureBlack) },
            trailing = { AppSwitch(checked = appearance.pureBlack, onCheckedChange = onPureBlack) },
        )
    }
    ThemeGroup.entries.forEach { group ->
        Column {
            SectionHeader(group.label, Modifier.padding(bottom = 12.dp))
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ColorTheme.entries.filter { it.group == group }.forEach { theme ->
                    Swatch(theme, selected = !wallpaperColors && appearance.colors == theme, onClick = { onPick(theme) })
                }
            }
        }
    }
}

/** A round swatch, the theme colour with its accent as a slice, and the name under it. */
@Composable
private fun Swatch(theme: ColorTheme, selected: Boolean, onClick: () -> Unit) {
    val ring = MaterialTheme.colorScheme.onSurface
    Column(
        Modifier
            .width(76.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(52.dp)) {
                drawCircle(theme.seedColor)
                drawArc(theme.swatchAccent, startAngle = -30f, sweepAngle = 120f, useCenter = true)
                if (selected) drawCircle(ring, radius = size.minDimension / 2 - 1.5.dp.toPx(), style = Stroke(3.dp.toPx()))
            }
            if (selected) {
                Box(
                    Modifier.size(24.dp).background(Color.White, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = Color.Black, modifier = Modifier.size(18.dp))
                }
            }
        }
        Text(
            theme.label,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun FontOptions(appearance: Appearance, onChange: ((Appearance) -> Appearance) -> Unit) {
    // Which text a font tap changes: both, the big numbers and titles, or the rest.
    var target by remember { mutableIntStateOf(0) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeader("Text size", Modifier.padding(start = 0.dp))
        SegmentedControl(
            options = TextSize.entries.map { it.label },
            selected = appearance.textSize.ordinal,
            onSelect = { i -> onChange { it.copy(textSize = TextSize.entries[i]) } },
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeader("Use a font for", Modifier.padding(start = 0.dp))
        SegmentedControl(
            options = listOf("Everything", "Numbers & titles", "Body text"),
            selected = target,
            onSelect = { target = it },
        )
        Text(
            "Numbers & titles: ${appearance.headingFont.label}  ·  Body: ${appearance.bodyFont.label}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
    AppFont.categories.forEach { category ->
        GroupedSection(header = category) {
            val fonts = AppFont.entries.filter { it.category == category }
            fonts.forEachIndexed { index, font ->
                val selected = when (target) {
                    0 -> appearance.headingFont == font && appearance.bodyFont == font
                    1 -> appearance.headingFont == font
                    else -> appearance.bodyFont == font
                }
                FontRow(font, selected) {
                    onChange {
                        when (target) {
                            0 -> it.copy(headingFont = font, bodyFont = font)
                            1 -> it.copy(headingFont = font)
                            else -> it.copy(bodyFont = font)
                        }
                    }
                }
                if (index < fonts.lastIndex) RowDivider(inset = 16.dp)
            }
        }
    }
}

/** A font's name and a sample, both drawn in that font. */
@Composable
private fun FontRow(font: AppFont, selected: Boolean, onClick: () -> Unit) {
    val family = font.family
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                font.label,
                style = TextStyle(fontFamily = family, fontSize = 18.sp),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                "248.6 km · 128 km/h · Fill-up \$62.40",
                style = TextStyle(fontFamily = family, fontSize = 13.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (selected) {
            Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LayoutOptions(layout: LayoutStyle, onChange: (LayoutStyle) -> Unit) {
    val current = LayoutPreset.matching(layout)
    Column {
        SectionHeader(
            if (current == null) "Layouts (yours is custom)" else "Layouts",
            Modifier.padding(start = 0.dp, bottom = 12.dp),
        )
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            maxItemsInEachRow = 2,
        ) {
            LayoutPreset.entries.forEach { preset ->
                PresetCard(preset, selected = preset == current, onClick = { onChange(preset.style) }, modifier = Modifier.weight(1f))
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        SectionHeader("Mix your own", Modifier.padding(start = 0.dp))
        ChoiceGroup("Tabs", NavStyle.entries, layout.nav, { it.label }) { onChange(layout.copy(nav = it)) }
        ChoiceGroup("Cards", CardStyle.entries, layout.cards, { it.label }) { onChange(layout.copy(cards = it)) }
        ChoiceGroup("Corners", CornerStyle.entries, layout.corners, { it.label }) { onChange(layout.copy(corners = it)) }
        ChoiceGroup("Spacing", Spacing.entries, layout.spacing, { it.label }) { onChange(layout.copy(spacing = it)) }
        ChoiceGroup("Page titles", HeaderStyle.entries, layout.header, { it.label }) { onChange(layout.copy(header = it)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChoiceGroup(title: String, options: List<T>, selected: T, label: (T) -> String, onPick: (T) -> Unit) {
    Column {
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { option ->
                FilterChip(
                    selected = option == selected,
                    onClick = { onPick(option) },
                    label = { Text(label(option)) },
                    leadingIcon = if (option == selected) {
                        { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    } else {
                        null
                    },
                )
            }
        }
    }
}

/** A layout as a tiny phone drawing, with its name and what it's like. */
@Composable
private fun PresetCard(preset: LayoutPreset, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val edge = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Column(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .border(if (selected) 2.dp else 1.dp, edge, MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(12.dp),
    ) {
        LayoutSketch(preset.style, Modifier.fillMaxWidth().aspectRatio(0.8f))
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(preset.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (selected) Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        }
        Text(
            preset.detail,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            minLines = 2,
        )
    }
}

/** Draws a layout's tab bar, title and cards in the current colours, like a thumbnail of a phone screen. */
@Composable
private fun LayoutSketch(style: LayoutStyle, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val hero = HeroColors.drive.first()
    val shapes = remember(style.corners) { shapesFor(style.corners) }
    Canvas(modifier.clip(MaterialTheme.shapes.small).background(scheme.surface).border(1.dp, scheme.outlineVariant, MaterialTheme.shapes.small)) {
        val w = size.width
        val h = size.height
        val pad = w * 0.06f
        val gap = w * 0.04f
        val rail = if (style.nav == NavStyle.Rail) w * 0.2f else 0f
        var top = h * 0.05f
        val left = rail + pad
        val right = w - pad
        // Side rail.
        if (rail > 0f) {
            drawRect(scheme.surfaceContainer, size = Size(rail, h))
            repeat(4) { i ->
                val cy = h * 0.3f + i * h * 0.13f
                drawCircle(if (i == 0) scheme.primary else scheme.outline, radius = rail * 0.16f, center = Offset(rail / 2, cy))
            }
        }
        // Title.
        val titleW = (right - left) * 0.42f
        val titleH = h * if (style.header == HeaderStyle.Large) 0.06f else 0.035f
        val titleX = if (style.header == HeaderStyle.Centered) left + (right - left - titleW) / 2 else left
        drawRect(scheme.onSurface.copy(alpha = 0.7f), Offset(titleX, top), Size(titleW, titleH))
        top += titleH + gap
        // Top tabs.
        if (style.nav == NavStyle.Top) {
            repeat(4) { i ->
                val tw = (right - left) / 4
                drawRect(
                    if (i == 0) scheme.primary else scheme.outlineVariant,
                    Offset(left + i * tw + tw * 0.15f, top + h * 0.03f),
                    Size(tw * 0.7f, h * (if (i == 0) 0.012f else 0.006f)),
                )
            }
            top += h * 0.06f
        }
        val scale = style.spacing.scale
        // Headline card.
        val heroH = h * 0.22f * scale
        drawShape(shapes.large, hero, Offset(left, top), Size(right - left, heroH))
        top += heroH + gap * scale
        // List cards.
        val bottomBar = when (style.nav) {
            NavStyle.Bar -> h * 0.12f
            NavStyle.IconsOnly -> h * 0.09f
            NavStyle.Floating -> h * 0.14f
            else -> 0f
        }
        val cardH = h * 0.11f * scale
        while (top + cardH < h - bottomBar - pad * 0.5f) {
            val o = Offset(left, top)
            val s = Size(right - left, cardH)
            when (style.cards) {
                CardStyle.Tonal -> drawShape(shapes.medium, scheme.surfaceContainerHighest, o, s)
                CardStyle.Outlined -> drawShape(shapes.medium, scheme.outline, o, s, stroke = true)
                CardStyle.Elevated -> {
                    drawShape(shapes.medium, Color.Black.copy(alpha = 0.18f), o + Offset(0f, 2.5f), s)
                    drawShape(shapes.medium, scheme.surfaceContainerLow, o, s)
                }
                CardStyle.Tinted -> drawShape(shapes.medium, scheme.primaryContainer, o, s)
                CardStyle.Flat -> drawRect(scheme.outlineVariant, Offset(left, top + cardH - 1.5f), Size(right - left, 1.5f))
            }
            drawRect(scheme.onSurface.copy(alpha = 0.35f), o + Offset(s.width * 0.08f, s.height * 0.38f), Size(s.width * 0.5f, s.height * 0.14f))
            top += cardH + gap * scale
        }
        // Bottom tab bars.
        when (style.nav) {
            NavStyle.Bar -> {
                drawRect(scheme.surfaceContainer, Offset(0f, h - bottomBar), Size(w, bottomBar))
                dots(scheme.primary, scheme.outline, 0f, w, h - bottomBar / 2, bottomBar * 0.14f)
            }
            NavStyle.IconsOnly -> {
                drawRect(scheme.surfaceContainer, Offset(0f, h - bottomBar), Size(w, bottomBar))
                dots(scheme.primary, scheme.outline, 0f, w, h - bottomBar / 2, bottomBar * 0.14f)
            }
            NavStyle.Floating -> {
                val bh = bottomBar * 0.6f
                val y = h - bottomBar * 0.85f
                drawRoundRect(Color.Black.copy(alpha = 0.18f), Offset(pad, y + 2.5f), Size(w - 2 * pad, bh), androidx.compose.ui.geometry.CornerRadius(bh / 2))
                drawRoundRect(scheme.surfaceContainerHighest, Offset(pad, y), Size(w - 2 * pad, bh), androidx.compose.ui.geometry.CornerRadius(bh / 2))
                dots(scheme.primary, scheme.outline, pad, w - pad, y + bh / 2, bh * 0.2f)
            }
            else -> Unit
        }
    }
}

private fun DrawScope.dots(on: Color, off: Color, from: Float, to: Float, cy: Float, r: Float) {
    val step = (to - from) / 5
    repeat(5) { i -> drawCircle(if (i == 0) on else off, radius = r, center = Offset(from + step * (i + 0.5f), cy)) }
}

private fun DrawScope.drawShape(shape: Shape, color: Color, at: Offset, size: Size, stroke: Boolean = false) {
    // Corners are sized for a real phone, so shrink them to suit the thumbnail.
    val outline = shape.createOutline(size, layoutDirection, androidx.compose.ui.unit.Density(density * 0.35f))
    translate(at.x, at.y) {
        if (stroke) drawOutline(outline, color, style = Stroke(1.5f)) else drawOutline(outline, color)
    }
}
