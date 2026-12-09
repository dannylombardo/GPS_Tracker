package com.dannylombardo.gpstracker.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.runtime.State
import androidx.compose.runtime.snapshotFlow
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Garage
import androidx.compose.material.icons.rounded.Garage
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.rounded.EmojiEvents
import com.dannylombardo.gpstracker.ui.garage.StatsScreen
import com.dannylombardo.gpstracker.ui.garage.GarageOverlay
import com.dannylombardo.gpstracker.ui.garage.GarageScreen
import com.dannylombardo.gpstracker.ui.garage.GarageViewModel
import com.dannylombardo.gpstracker.ui.racing.RacingOverlay
import com.dannylombardo.gpstracker.ui.racing.RacingScreen
import com.dannylombardo.gpstracker.ui.racing.RacingViewModel
import androidx.compose.material.icons.outlined.SportsScore
import androidx.compose.material.icons.rounded.SportsScore
import androidx.compose.material.icons.outlined.LocalGasStation
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannylombardo.gpstracker.ui.theme.apple
import com.dannylombardo.gpstracker.ui.theme.LocalLayoutStyle
import com.dannylombardo.gpstracker.ui.theme.NavStyle
import androidx.compose.foundation.layout.Row
import java.time.LocalDate
import java.time.YearMonth

private enum class Tab(val label: String, val selectedIcon: ImageVector, val icon: ImageVector) {
    Drives("Drives", Icons.Rounded.DirectionsCar, Icons.Outlined.DirectionsCar),
    Fuel("Fuel", Icons.Rounded.LocalGasStation, Icons.Outlined.LocalGasStation),
    Garage("Garage", Icons.Rounded.Garage, Icons.Outlined.Garage),
    Stats("Stats", Icons.Rounded.EmojiEvents, Icons.Outlined.EmojiEvents),
    Racing("Racing", Icons.Rounded.SportsScore, Icons.Outlined.SportsScore),
}

/** What fills the screen, deepest last: the tabs, a day, All drives, All fill-ups or Settings, the cars page or Recently deleted, a drive's page. */
private sealed interface Page {
    val depth: Int

    data object Tabs : Page {
        override val depth = 0
    }

    data object AllDrives : Page {
        override val depth = 1
    }

    data object AllFillUps : Page {
        override val depth = 1
    }

    data object Day : Page {
        override val depth = 1
    }

    data object Settings : Page {
        override val depth = 1
    }

    data object Cars : Page {
        override val depth = 2
    }

    data object Appearance : Page {
        override val depth = 2
    }

    data object Bin : Page {
        override val depth = 2
    }

    data class Drive(val tripId: Long) : Page {
        override val depth = 3
    }
}

/** The tabs, with the other pages sliding in over them when opened. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun AppRoot(viewModel: MainViewModel, garage: GarageViewModel, racing: RacingViewModel) {
    val openTripId by viewModel.openTripId.collectAsStateWithLifecycle()
    val carsOpen by viewModel.carsOpen.collectAsStateWithLifecycle()
    val historyOpen by viewModel.historyOpen.collectAsStateWithLifecycle()
    val fuelHistoryOpen by viewModel.fuelHistoryOpen.collectAsStateWithLifecycle()
    val binOpen by viewModel.binOpen.collectAsStateWithLifecycle()
    val dayOpen by viewModel.openDay.collectAsStateWithLifecycle()
    val settingsOpen by viewModel.settingsOpen.collectAsStateWithLifecycle()
    val cars by viewModel.cars.collectAsStateWithLifecycle()
    val fuelDraft by viewModel.fuelDraft.collectAsStateWithLifecycle()
    val fuelUpStats by viewModel.fuelUpStats.collectAsStateWithLifecycle()
    val tripDraft by viewModel.tripDraft.collectAsStateWithLifecycle()
    val suggestedPlaces by viewModel.suggestedPlaces.collectAsStateWithLifecycle()
    val countUp by viewModel.countUp.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.Drives) }
    // Kept out here so each tab is scrolled where you left it after visiting a drive.
    val drivesList = rememberLazyListState()
    val fuelList = rememberLazyListState()
    val garageList = rememberLazyListState()
    val statsList = rememberLazyListState()
    val racingList = rememberLazyListState()
    val historyList = rememberLazyListState()
    val openedWeeks = remember { mutableStateMapOf<LocalDate, Boolean>() }
    val fuelHistoryList = rememberLazyListState()
    val openedMonths = remember { mutableStateMapOf<YearMonth, Boolean>() }
    val snackbar = remember { SnackbarHostState() }
    val barSpace = tabBarSpace()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    LaunchedEffect(Unit) {
        garage.tabRequests.collect {
            viewModel.closeTrip()
            tab = Tab.Garage
        }
    }
    LaunchedEffect(Unit) {
        racing.messages.collect { snackbar.showSnackbar(it, withDismissAction = true) }
    }
    LaunchedEffect(Unit) {
        viewModel.binnedEvents.collect { binned ->
            val result = snackbar.showSnackbar(
                message = when (binned) {
                    is Binned.Drive -> "Drive moved to Recently deleted"
                    is Binned.FillUp -> "Fill-up moved to Recently deleted"
                },
                actionLabel = "Undo",
                withDismissAction = true,
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.undo(binned)
        }
    }

    val appearanceOpen by viewModel.appearanceOpen.collectAsStateWithLifecycle()
    val page = openTripId?.let { Page.Drive(it) } ?: when {
        appearanceOpen -> Page.Appearance
        binOpen -> Page.Bin
        carsOpen -> Page.Cars
        dayOpen != null -> Page.Day
        historyOpen -> Page.AllDrives
        fuelHistoryOpen -> Page.AllFillUps
        settingsOpen -> Page.Settings
        else -> Page.Tabs
    }

    // The fill-up and trip sheets handle Back themselves while they're open.
    BackHandler(enabled = page != Page.Tabs && fuelDraft == null && tripDraft == null) {
        when (page) {
            is Page.Drive -> viewModel.closeTrip()
            Page.Bin -> viewModel.closeBin()
            Page.Cars -> viewModel.closeCars()
            Page.Appearance -> viewModel.closeAppearance()
            Page.Day -> viewModel.closeDay()
            Page.AllDrives -> viewModel.closeHistory()
            Page.AllFillUps -> viewModel.closeFuelHistory()
            Page.Settings -> viewModel.closeSettings()
            Page.Tabs -> Unit
        }
    }

    CompositionLocalProvider(LocalCountUp provides countUp) {
    Box(Modifier.fillMaxSize()) {
        // Lets a drive's route thumbnail grow into its map when the drive opens, and shrink back.
        SharedTransitionLayout {
        CompositionLocalProvider(LocalSharedTransitions provides this) {
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                val opening = targetState.depth > initialState.depth
                val motion = tween<IntOffset>(380)
                if (opening) {
                    (slideInHorizontally(motion) { it } + fadeIn()) togetherWith
                        (slideOutHorizontally(motion) { -it / 4 } + fadeOut())
                } else {
                    (slideInHorizontally(motion) { -it / 4 } + fadeIn()) togetherWith
                        (slideOutHorizontally(motion) { it } + fadeOut())
                }
            },
            label = "page",
        ) { shownPage ->
            CompositionLocalProvider(LocalPageVisibility provides this) {
            when (shownPage) {
                is Page.Drive -> DriveDetailScreen(tripId = shownPage.tripId, viewModel = viewModel, onBack = viewModel::closeTrip)
                Page.Cars -> CarsScreen(viewModel = viewModel, onBack = viewModel::closeCars)
                Page.Appearance -> AppearanceScreen(viewModel, onBack = viewModel::closeAppearance)
                Page.Day -> DayScreen(viewModel, onBack = viewModel::closeDay)
                Page.AllDrives -> AllDrivesScreen(viewModel, historyList, openedWeeks, onBack = viewModel::closeHistory)
                Page.AllFillUps -> AllFillUpsScreen(viewModel, fuelHistoryList, openedMonths, onBack = viewModel::closeFuelHistory)
                Page.Bin -> RecentlyDeletedScreen(viewModel, onBack = viewModel::closeBin)
                Page.Settings -> SettingsScreen(viewModel, onBack = viewModel::closeSettings)
                Page.Tabs -> TabsPage(
                    tab = tab,
                    onTab = { tab = it },
                    viewModel = viewModel,
                    drivesList = drivesList,
                    fuelList = fuelList,
                    garageList = garageList,
                    statsList = statsList,
                    garage = garage,
                    racingList = racingList,
                    racing = racing,
                )
            }
        }
            }
        }
        }

        // The fill-up form slides up as a sheet over whatever page is showing.
        FuelUpSheet(
            draft = fuelDraft,
            stats = fuelDraft?.let { fuelUpStats[it.id] },
            cars = cars,
            onSave = viewModel::saveFuelUp,
            onDelete = { fuelDraft?.let { viewModel.moveFuelUpToBin(it.id) } },
            onDismiss = viewModel::closeFuelUp,
        )

        // A trip typed in by hand slides up the same way.
        ManualTripSheet(
            draft = tripDraft,
            cars = cars,
            viewModel = viewModel,
            suggestions = suggestedPlaces,
            onDelete = {
                tripDraft?.let { trip ->
                    viewModel.closeManualTrip()
                    viewModel.moveToBin(trip.id)
                }
            },
        )

        // The Garage's own pages (live dash, upkeep, recaps...) slide in over everything.
        GarageOverlay(garage, onOpenTrip = viewModel::openTrip)

        // Racing's live timer and run/session pages, the same way.
        RacingOverlay(racing)

        SnackbarHost(
            snackbar,
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                // Clear of the navigation bar when it's showing.
                .padding(bottom = if (page == Page.Tabs) barSpace + 80.dp else 8.dp),
        ) { data ->
            Snackbar(
                data,
                modifier = Modifier.padding(horizontal = 4.dp),
                containerColor = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                actionColor = MaterialTheme.colorScheme.inversePrimary,
                dismissActionContentColor = MaterialTheme.colorScheme.inverseOnSurface,
            )
        }
    }
    }
}

/** The tabs under one top app bar, with the navigation bar at the bottom. */
@Composable
private fun TabsPage(
    tab: Tab,
    onTab: (Tab) -> Unit,
    viewModel: MainViewModel,
    drivesList: LazyListState,
    fuelList: LazyListState,
    garageList: LazyListState,
    statsList: LazyListState,
    garage: GarageViewModel,
    racingList: LazyListState,
    racing: RacingViewModel,
) {
    val list = when (tab) {
        Tab.Drives -> drivesList
        Tab.Fuel -> fuelList
        Tab.Garage -> garageList
        Tab.Stats -> statsList
        Tab.Racing -> racingList
    }
    val scrolled by list.scrolledState()
    val titleGone by list.largeTitleGoneState()
    val items = remember { Tab.entries.map { TabItem(it.label, it.icon, it.selectedIcon) } }
    val nav = LocalLayoutStyle.current.nav
    val barSpace = tabBarSpace()
    Row(Modifier.fillMaxSize()) {
    if (nav == NavStyle.Rail) {
        AppNavigationRail(items = items, selected = tab.ordinal, onSelect = { onTab(Tab.entries[it]) })
    }
    PageScaffold(
        title = tab.label,
        scrolled = scrolled,
        showTitle = titleGone,
        modifier = Modifier.weight(1f),
        bottomSpace = if (tab == Tab.Garage || tab == Tab.Stats || tab == Tab.Racing) barSpace else barSpace + 72.dp,
        topTabs = if (nav == NavStyle.Top) {
            { AppTopTabs(items, tab.ordinal, onSelect = { onTab(Tab.entries[it]) }, raised = scrolled) }
        } else {
            null
        },
        actions = {
            GlassIconButton(Icons.Rounded.Settings, contentDescription = "Settings", onClick = viewModel::openSettings)
        },
        bottomBar = {
            // The tab's main action, as a Material floating action button above the navigation bar.
            // It shows its label at the top of the list and shrinks to the icon once you scroll.
            val fab: Pair<String, () -> Unit>? = when (tab) {
                Tab.Drives -> "Add trip" to { viewModel.openManualTrip() }
                Tab.Fuel -> "Add fill-up" to { viewModel.openFuelUp() }
                Tab.Garage, Tab.Stats, Tab.Racing -> null
            }
            if (fab != null) {
                // Tucks away while you scroll down so it never sits on top of what you're reading,
                // and comes back as soon as you scroll up or reach the top.
                HidingFab(
                    label = fab.first,
                    onClick = fab.second,
                    shown = list.showWhileScrollingUp().value,
                    expanded = !scrolled,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(end = 16.dp, bottom = barSpace + 16.dp),
                )
            }
            if (nav != NavStyle.Rail && nav != NavStyle.Top) {
                AppNavigationBar(
                    items = items,
                    selected = tab.ordinal,
                    onSelect = { onTab(Tab.entries[it]) },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        },
    ) { padding ->
        Crossfade(targetState = tab, label = "tab") { shown ->
            when (shown) {
                Tab.Drives -> DrivesScreen(viewModel, drivesList, padding)
                Tab.Fuel -> FuelScreen(viewModel, fuelList, padding)
                Tab.Garage -> GarageScreen(garage, garageList, padding)
                Tab.Stats -> StatsScreen(garage, statsList, padding)
                Tab.Racing -> RacingScreen(racing, racingList, padding)
            }
        }
    }
    }
}

/** True at the top of the list and while scrolling up; false once you scroll down. */
@Composable
private fun LazyListState.showWhileScrollingUp(): State<Boolean> {
    val shown = remember(this) { mutableStateOf(true) }
    LaunchedEffect(this) {
        var last = firstVisibleItemIndex to firstVisibleItemScrollOffset
        snapshotFlow { firstVisibleItemIndex to firstVisibleItemScrollOffset }.collect { now ->
            val atTop = now.first == 0 && now.second < 8
            val down = now.first > last.first || (now.first == last.first && now.second > last.second)
            if (now != last) shown.value = atTop || !down
            last = now
        }
    }
    return shown
}

/** The tab's floating add button, which scales away while hidden. Kept outside any Row so the plain AnimatedVisibility is used. */
@Composable
private fun HidingFab(label: String, onClick: () -> Unit, shown: Boolean, expanded: Boolean, modifier: Modifier) {
    androidx.compose.animation.AnimatedVisibility(
        visible = shown,
        enter = scaleIn() + fadeIn(),
        exit = scaleOut() + fadeOut(),
        modifier = modifier,
    ) {
        ExtendedFloatingActionButton(
            text = { Text(label) },
            icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
            onClick = onClick,
            expanded = expanded,
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}
