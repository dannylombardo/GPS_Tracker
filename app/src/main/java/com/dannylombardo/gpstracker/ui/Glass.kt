package com.dannylombardo.gpstracker.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dannylombardo.gpstracker.ui.theme.apple
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.dannylombardo.gpstracker.ui.theme.CardStyle
import com.dannylombardo.gpstracker.ui.theme.HeaderStyle
import com.dannylombardo.gpstracker.ui.theme.LocalLayoutStyle
import com.dannylombardo.gpstracker.ui.theme.NavStyle

/*
 * The app's building blocks, in plain Material 3: top app bars, a navigation bar, filled
 * cards on tonal surfaces, Material buttons, switches and segmented buttons. The names
 * still say "glass" from the earlier look so the screens didn't all need renaming.
 */

/** Height of a page's top bar, below the status bar. */
internal val TopBarHeight = 64.dp

/** True inside a top app bar, where icon and text buttons draw flat, as Material bars do. */
private val LocalInTopBar = compositionLocalOf { false }

/** The fill of a card: Material's tonal surface container. */
@Composable
internal fun glassFill(): Color = MaterialTheme.colorScheme.surfaceContainer

/** Kept for callers that outline a surface; Material cards rely on tone, so this is a faint outline. */
@Composable
internal fun glassEdge(strong: Boolean = false): BorderStroke =
    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (strong) 0.8f else 0.5f))

/**
 * A card, drawn the way the picked layout says: filled (the default), outlined, raised,
 * tinted, or flat with a line under it. Always opaque, so a swipe's red background never
 * shows through. Clickable when [onClick] is given, with a ripple.
 */
@Composable
internal fun GlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    shape: Shape = MaterialTheme.shapes.medium,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    // Tappable cards sink a touch under your finger, so a tap feels like it landed.
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed && onClick != null) 0.98f else 1f,
        animationSpec = androidx.compose.animation.core.spring(stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow),
        label = "press",
    )
    Column(
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .fillMaxWidth()
            .cardSurface(shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = androidx.compose.foundation.LocalIndication.current,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            )
            .padding(contentPadding),
        content = content,
    )
}

/** The card background and edge for the current layout's card style. */
@Composable
internal fun Modifier.cardSurface(shape: Shape): Modifier {
    val scheme = MaterialTheme.colorScheme
    return when (LocalLayoutStyle.current.cards) {
        CardStyle.Tonal -> clip(shape).background(scheme.surfaceContainer)
        CardStyle.Outlined -> clip(shape).background(scheme.surface).border(1.dp, scheme.outlineVariant, shape)
        CardStyle.Elevated -> shadow(4.dp, shape, clip = false).clip(shape).background(scheme.surfaceContainerLow)
        CardStyle.Tinted -> clip(shape).background(scheme.primaryContainer.copy(alpha = 0.42f).compositeOver(scheme.surface))
        CardStyle.Flat -> {
            val line = scheme.outlineVariant
            background(scheme.surface).drawBehind {
                val y = size.height - 0.5.dp.toPx()
                drawLine(line, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
            }
        }
    }
}

/** A bold coloured card for each screen's headline numbers. */
@Composable
internal fun HeroCard(
    colors: List<Color>,
    modifier: Modifier = Modifier,
    watermark: ImageVector? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = MaterialTheme.shapes.large
    Box(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(colors)),
    ) {
        if (watermark != null) {
            // A big faint symbol tucked into the corner, for a bit of character.
            Icon(
                watermark,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.08f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 36.dp, y = 36.dp)
                    .size(190.dp),
            )
        }
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp), content = content)
    }
}

/** The page background: Material's surface colour. */
@Composable
internal fun AppBackground(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface))
}

/** True once a list has scrolled past its first few pixels. */
@Composable
internal fun LazyListState.scrolledState(thresholdPx: Int = 8): State<Boolean> =
    remember(this) { derivedStateOf { firstVisibleItemIndex > 0 || firstVisibleItemScrollOffset > thresholdPx } }

/** True once a list has scrolled its large title up under the bar. */
@Composable
internal fun LazyListState.largeTitleGoneState(): State<Boolean> {
    val threshold = with(LocalDensity.current) { 44.dp.roundToPx() }
    return remember(this) { derivedStateOf { firstVisibleItemIndex > 0 || firstVisibleItemScrollOffset > threshold } }
}

/**
 * A page with a Material top app bar. The bar matches the page until the content scrolls
 * under it ([scrolled]), then takes the raised tone, as Material bars do. [showTitle] puts
 * the title in the bar (tab pages hide it while their large title is still on screen).
 * [content] gets the padding that keeps it clear of the bars. [bottomBar] sits at the bottom.
 */
@Composable
internal fun PageScaffold(
    title: String,
    scrolled: Boolean,
    modifier: Modifier = Modifier,
    showTitle: Boolean = true,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottomSpace: Dp = 0.dp,
    bottomBar: (@Composable BoxScope.() -> Unit)? = null,
    topTabs: (@Composable () -> Unit)? = null,
    subBar: (@Composable () -> Unit)? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    val status = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val tabsHeight = (if (topTabs != null) TopTabsHeight else 0.dp) + (if (subBar != null) SubBarHeight else 0.dp)
    val padding = PaddingValues(top = status + TopBarHeight + tabsHeight, bottom = nav + bottomSpace)
    val header = LocalLayoutStyle.current.header
    Box(modifier.fillMaxSize()) {
        AppBackground()
        content(padding)
        Column(Modifier.align(Alignment.TopCenter)) {
            AppTopBar(
                title = title,
                // The title always lives in the bar now, so content starts right under it.
                // Main tabs get a bigger title in the Large header style.
                showTitle = true,
                large = header == HeaderStyle.Large && onBack == null,
                centered = header == HeaderStyle.Centered,
                raised = scrolled,
                onBack = onBack,
                actions = actions,
            )
            topTabs?.invoke()
            subBar?.invoke()
        }
        bottomBar?.invoke(this)
    }
}

/** Height of the tab row under the top bar, in the Top tabs layout. */
internal val TopTabsHeight = 48.dp

/** Height of a page's own switch row pinned under the top bar (e.g. the Garage tab's My car / Stats). */
internal val SubBarHeight = 52.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppTopBar(
    title: String,
    showTitle: Boolean,
    large: Boolean,
    centered: Boolean,
    raised: Boolean,
    onBack: (() -> Unit)?,
    actions: @Composable RowScope.() -> Unit,
    modifier: Modifier = Modifier,
) {
    val container by animateColorAsState(
        if (raised) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surface,
        label = "bar",
    )
    val titleAlpha by animateFloatAsState(if (showTitle) 1f else 0f, label = "title")
    val titleContent: @Composable () -> Unit = {
        Text(
            title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = if (large) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
            modifier = Modifier.alpha(titleAlpha),
        )
    }
    val navigationIcon: @Composable () -> Unit = {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
        }
    }
    val colors = TopAppBarDefaults.topAppBarColors(
        containerColor = container,
        scrolledContainerColor = container,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
        actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    CompositionLocalProvider(LocalInTopBar provides true) {
        if (centered) {
            CenterAlignedTopAppBar(
                title = titleContent,
                navigationIcon = navigationIcon,
                actions = actions,
                colors = colors,
                modifier = modifier,
            )
        } else {
            TopAppBar(
                title = titleContent,
                navigationIcon = navigationIcon,
                actions = actions,
                colors = colors,
                modifier = modifier,
            )
        }
    }
}

/**
 * An icon button. In a top bar it's a standard flat Material icon button; elsewhere (over
 * maps and cards) it sits on a small raised tonal circle so it stays readable.
 */
@Composable
internal fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    size: Dp = 40.dp,
    iconSize: Dp = 24.dp,
    enabled: Boolean = true,
    badge: Int = 0,
) {
    val iconContent: @Composable () -> Unit = {
        BadgedBox(
            badge = {
                if (badge > 0) Badge { Text(badge.toString()) }
            },
        ) {
            Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(iconSize.coerceAtMost(24.dp)))
        }
    }
    val colors = IconButtonDefaults.iconButtonColors(
        contentColor = tint,
        disabledContentColor = tint.copy(alpha = 0.38f),
    )
    if (LocalInTopBar.current) {
        IconButton(onClick = onClick, modifier = modifier, enabled = enabled, colors = colors, content = iconContent)
    } else {
        Surface(
            onClick = onClick,
            enabled = enabled,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = if (enabled) tint else tint.copy(alpha = 0.38f),
            shadowElevation = 3.dp,
            modifier = modifier.size(size),
        ) {
            Box(contentAlignment = Alignment.Center) { iconContent() }
        }
    }
}

/** A text action, like "Restore" or "Save", for top bars. */
@Composable
internal fun GlassTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    TextButton(onClick = onClick, modifier = modifier, colors = ButtonDefaults.textButtonColors(contentColor = color)) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

/**
 * A screen's big title, like a Material large top app bar, with an optional line under it.
 * Layouts that keep the title in the top bar show only the line under it.
 */
@Composable
internal fun LargeTitle(title: String, subtitle: String? = null) {
    // The title itself is in the top bar; only the line under it shows here.
    if (subtitle == null) return
    Column(Modifier.padding(start = 4.dp, bottom = 4.dp)) {
        run {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

/** One of the navigation bar's destinations. */
internal class TabItem(val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

/** Room the bottom tab bar takes in the current layout (none for the side rail and top tabs). */
@Composable
internal fun tabBarSpace(): Dp = when (LocalLayoutStyle.current.nav) {
    NavStyle.Bar -> 80.dp
    NavStyle.IconsOnly -> 64.dp
    NavStyle.Floating -> 84.dp
    NavStyle.Rail, NavStyle.Top -> 0.dp
}

/**
 * The bottom tab bar in the current layout's style: the Material navigation bar, a slim
 * icons-only bar, or a floating pill. (The side rail and top tabs are [AppNavigationRail]
 * and [AppTopTabs].)
 */
@Composable
internal fun AppNavigationBar(
    items: List<TabItem>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (LocalLayoutStyle.current.nav) {
        NavStyle.Floating -> FloatingTabBar(items, selected, onSelect, modifier)
        NavStyle.IconsOnly -> SlimTabBar(items, selected, onSelect, modifier)
        else -> NavigationBar(modifier = modifier, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
            items.forEachIndexed { index, item ->
                val isSelected = index == selected
                NavigationBarItem(
                    selected = isSelected,
                    onClick = { onSelect(index) },
                    icon = { Icon(if (isSelected) item.selectedIcon else item.icon, contentDescription = null) },
                    label = { Text(item.label) },
                )
            }
        }
    }
}

/** A short bar of icons; the current tab gets a pill with its name. */
@Composable
private fun SlimTabBar(items: List<TabItem>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier.fillMaxWidth()) {
        Row(
            Modifier
                .navigationBarsPadding()
                .height(64.dp)
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { index, item ->
                PillTab(item, index == selected, onClick = { onSelect(index) })
            }
        }
    }
}

/** A rounded tab bar floating over the page with a shadow. */
@Composable
private fun FloatingTabBar(items: List<TabItem>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier) {
    Box(modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 8.dp,
            tonalElevation = 3.dp,
            modifier = Modifier.fillMaxWidth().height(64.dp),
        ) {
            Row(
                Modifier.padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items.forEachIndexed { index, item ->
                    PillTab(item, index == selected, onClick = { onSelect(index) })
                }
            }
        }
    }
}

/** An icon that grows a coloured pill with its label when it's the current tab. */
@Composable
private fun PillTab(item: TabItem, selected: Boolean, onClick: () -> Unit) {
    val container by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        label = "pill",
    )
    val tint = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier
            .clip(CircleShape)
            .background(container)
            .clickable(onClick = onClick)
            .semantics { contentDescription = item.label }
            .animateContentSize()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (selected) item.selectedIcon else item.icon, contentDescription = null, tint = tint)
        if (selected) {
            Spacer(Modifier.width(8.dp))
            Text(item.label, style = MaterialTheme.typography.labelLarge, color = tint, maxLines = 1)
        }
    }
}

/** Tabs down the left edge, Material's navigation rail, with Settings at the bottom. */
@Composable
internal fun AppNavigationRail(
    items: List<TabItem>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    footer: @Composable () -> Unit = {},
) {
    NavigationRail(
        modifier = modifier.fillMaxHeight(),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        windowInsets = WindowInsets.systemBars,
    ) {
        Spacer(Modifier.weight(1f))
        items.forEachIndexed { index, item ->
            val isSelected = index == selected
            NavigationRailItem(
                selected = isSelected,
                onClick = { onSelect(index) },
                icon = { Icon(if (isSelected) item.selectedIcon else item.icon, contentDescription = null) },
                label = { Text(item.label, maxLines = 1) },
            )
            Spacer(Modifier.height(4.dp))
        }
        Spacer(Modifier.weight(1f))
        footer()
    }
}

/** Tabs in a row under the top bar. */
@Composable
internal fun AppTopTabs(items: List<TabItem>, selected: Int, onSelect: (Int) -> Unit, raised: Boolean) {
    val container by animateColorAsState(
        if (raised) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surface,
        label = "tabs",
    )
    ScrollableTabRow(
        selectedTabIndex = selected,
        containerColor = container,
        edgePadding = 8.dp,
        modifier = Modifier.fillMaxWidth().height(TopTabsHeight),
    ) {
        items.forEachIndexed { index, item ->
            val isSelected = index == selected
            Tab(
                selected = isSelected,
                onClick = { onSelect(index) },
                text = { Text(item.label, maxLines = 1) },
                icon = null,
                selectedContentColor = MaterialTheme.colorScheme.primary,
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** A filled Material button, the main action on a card or page. */
@Composable
internal fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    container: Color = MaterialTheme.colorScheme.primary,
    content: Color = MaterialTheme.colorScheme.onPrimary,
) {
    AppButton(text, onClick, modifier, icon, enabled, container, content)
}

/** A tonal Material button, for second-tier actions. */
@Composable
internal fun TintedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    val tonal = color == MaterialTheme.colorScheme.primary
    AppButton(
        text,
        onClick,
        modifier,
        icon,
        enabled,
        container = if (tonal) MaterialTheme.colorScheme.secondaryContainer else color.copy(alpha = 0.14f),
        content = if (tonal) MaterialTheme.colorScheme.onSecondaryContainer else color,
    )
}

@Composable
private fun AppButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier,
    icon: ImageVector?,
    enabled: Boolean,
    container: Color,
    content: Color,
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 40.dp),
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = content),
        contentPadding = if (icon != null) ButtonDefaults.ButtonWithIconContentPadding else ButtonDefaults.ContentPadding,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        }
        Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A Material 3 switch, with a tick on the thumb when it's on. */
@Composable
internal fun AppSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        thumbContent = if (checked) {
            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(SwitchDefaults.IconSize)) }
        } else {
            null
        },
    )
}

/** Material segmented buttons: one choice from a few, with a tick on the picked one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SegmentedControl(
    options: List<String>,
    selected: Int?,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    icons: List<ImageVector>? = null,
) {
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        options.forEachIndexed { index, label ->
            val picked = index == selected
            SegmentedButton(
                selected = picked,
                onClick = { onSelect(index) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                icon = {
                    val own = icons?.getOrNull(index)
                    SegmentedButtonDefaults.Icon(
                        active = picked,
                        inactiveContent = own?.let { { Icon(it, contentDescription = null, modifier = Modifier.size(18.dp)) } },
                    )
                },
            ) {
                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** A section title in a list, with an optional "See all" style action on the right. */
@Composable
internal fun SectionTitle(
    text: String,
    modifier: Modifier = Modifier,
    trailing: String? = null,
    action: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().padding(start = 4.dp, top = 12.dp).heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) {
            Text(
                trailing,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 4.dp),
            )
        }
        if (action != null && onAction != null) {
            TextButton(onClick = onAction) { Text(action) }
        }
    }
}

/** A settings-style group: a small accent header, rows on one rounded card, a footnote. */
@Composable
internal fun GroupedSection(
    header: String? = null,
    footer: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        if (header != null) {
            Text(
                header,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 16.dp, bottom = 8.dp),
            )
        }
        GlassCard(contentPadding = PaddingValues(vertical = 4.dp), shape = MaterialTheme.shapes.large, content = content)
        if (footer != null) {
            Text(
                footer,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
            )
        }
    }
}

/** One row of a grouped section: an icon in a tinted circle, a title and detail, and a switch or value on the right. */
@Composable
internal fun GroupedRow(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconColor: Color = MaterialTheme.colorScheme.primary,
    subtitle: String? = null,
    value: String? = null,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    showChevron: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(
                Modifier.size(40.dp).background(iconColor.copy(alpha = 0.16f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = titleColor)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (value != null) {
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        trailing?.let {
            Spacer(Modifier.width(8.dp))
            it()
        }
    }
}

/** The thin line between grouped rows, inset past the icon. */
@Composable
internal fun RowDivider(inset: Dp = 72.dp) {
    HorizontalDivider(
        modifier = Modifier.padding(start = inset, end = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
    )
}
