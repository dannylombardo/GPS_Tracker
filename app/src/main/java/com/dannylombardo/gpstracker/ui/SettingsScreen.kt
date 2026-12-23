package com.dannylombardo.gpstracker.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.DirectionsCar
import com.dannylombardo.gpstracker.tracking.Permissions
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Garage
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.Palette
import com.dannylombardo.gpstracker.ui.theme.LayoutPreset
import com.dannylombardo.gpstracker.ui.theme.DesignSet
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannylombardo.gpstracker.data.DriveBin
import com.dannylombardo.gpstracker.ui.theme.ThemeMode
import com.dannylombardo.gpstracker.ui.theme.dynamicColorSupported
import com.dannylombardo.gpstracker.ui.theme.apple

/** Appearance, gas station spotting, cars and Recently deleted, in Android settings-style groups. */
@Composable
internal fun SettingsScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val wallpaperColors by viewModel.wallpaperColors.collectAsStateWithLifecycle()
    val appearance by viewModel.appearance.collectAsStateWithLifecycle()
    val countUp by viewModel.countUp.collectAsStateWithLifecycle()
    val stationSpotting by viewModel.stationSpotting.collectAsStateWithLifecycle()
    val carBluetooth by viewModel.carBluetooth.collectAsStateWithLifecycle()
    val autoTrack by viewModel.autoTrack.collectAsStateWithLifecycle()
    val pairedDevices by viewModel.pairedDevices.collectAsStateWithLifecycle()
    val pickedCarDevices by viewModel.pickedCarDevices.collectAsStateWithLifecycle()
    val activeCar by viewModel.activeCar.collectAsStateWithLifecycle()
    val cars by viewModel.cars.collectAsStateWithLifecycle()
    val binnedTrips by viewModel.binnedTrips.collectAsStateWithLifecycle()
    val binnedFuelUps by viewModel.binnedFuelUps.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val askBluetooth = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        viewModel.refresh()
    }
    val scroll = rememberScrollState()
    val context = LocalContext.current
    val version = remember(context) {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
    }

    PageScaffold(title = "Settings", scrolled = scroll.value > 0, showTitle = scroll.value > 120, onBack = onBack) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(padding)
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            LargeTitle("Settings")

            GroupedSection(
                header = "Appearance",
                footer = when (themeMode) {
                    ThemeMode.System -> "Matches your phone's light or dark setting."
                    ThemeMode.Light -> "Always light."
                    ThemeMode.Dark -> "Always dark."
                },
            ) {
                Column(Modifier.padding(12.dp)) {
                    SegmentedControl(
                        options = listOf("Automatic", "Light", "Dark"),
                        selected = themeMode.ordinal,
                        onSelect = { viewModel.setThemeMode(ThemeMode.entries[it]) },
                        icons = listOf(Icons.Rounded.BrightnessAuto, Icons.Rounded.LightMode, Icons.Rounded.DarkMode),
                    )
                }
                RowDivider(inset = 16.dp)
                GroupedRow(
                    "Look & feel",
                    icon = Icons.Rounded.Palette,
                    iconColor = MaterialTheme.colorScheme.primary,
                    subtitle = listOf(
                        if (wallpaperColors && dynamicColorSupported) "Wallpaper colours" else appearance.colors.label,
                        LayoutPreset.matching(appearance.layout)?.label ?: "Custom layout",
                        DesignSet.matching(appearance.designs)?.label?.let { "$it designs" } ?: "Mixed designs",
                    ).joinToString(" · "),
                    showChevron = true,
                    onClick = { viewModel.openAppearance(0) },
                )
                RowDivider(inset = 16.dp)
                GroupedRow(
                    "Count up kilometres",
                    icon = Icons.Rounded.Speed,
                    iconColor = MaterialTheme.apple.orange,
                    subtitle = if (countUp) "Counts up once when you open the app" else "Totals show straight away",
                    onClick = { viewModel.setCountUp(!countUp) },
                    trailing = { AppSwitch(checked = countUp, onCheckedChange = viewModel::setCountUp) },
                )
            }

            var appIcon by remember(context) { mutableStateOf(AppIcon.current(context)) }
            GroupedSection(
                header = "App icon",
                footer = "Your home screen can take a few seconds to show the new icon. " +
                    "Some launchers take the app off the home screen when it changes; add it back from the app drawer.",
            ) {
                AppIconPicker(
                    selected = appIcon,
                    onSelect = {
                        AppIcon.apply(context, it)
                        appIcon = it
                    },
                )
            }

            GroupedSection(
                header = "Tracking",
                footer = when {
                    !carBluetooth -> "Drives start when the phone notices you're driving."
                    !permissions.bluetooth -> "Allow Nearby devices so drives start the moment your car connects."
                    else -> "Drives start when your car connects. A drive only ends once GPS shows the car stopped."
                },
            ) {
                val autoOn = autoTrack && permissions.canAutoTrack
                GroupedRow(
                    "Auto-detect drives",
                    onClick = if (!permissions.canAutoTrack) viewModel::openOnboarding else null,
                    icon = Icons.Rounded.DirectionsCar,
                    iconColor = MaterialTheme.apple.green,
                    subtitle = when {
                        !permissions.canAutoTrack -> "Tap to finish setup"
                        autoOn -> "Drives record by themselves"
                        else -> "Off: start drives yourself"
                    },
                    trailing = {
                        AppSwitch(
                            checked = autoOn,
                            enabled = permissions.canAutoTrack,
                            onCheckedChange = viewModel::setAutoTrack,
                        )
                    },
                )
                RowDivider()
                GroupedRow(
                    "Car Bluetooth",
                    icon = Icons.Rounded.Bluetooth,
                    iconColor = MaterialTheme.apple.blue,
                    subtitle = when {
                        !carBluetooth -> "Not used for drives"
                        permissions.bluetooth -> "Starts drives when your car connects"
                        else -> "Nearby devices not allowed"
                    },
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (carBluetooth && !permissions.bluetooth) {
                                TintedButton(
                                    "Allow",
                                    onClick = { askBluetooth.launch(Permissions.bluetoothPermissions) },
                                    modifier = Modifier.height(36.dp),
                                )
                            }
                            AppSwitch(checked = carBluetooth, onCheckedChange = viewModel::setCarBluetooth)
                        }
                    },
                )
            }

            if (carBluetooth && permissions.bluetooth) {
                PickYourCarsSection(
                    devices = pairedDevices,
                    picked = pickedCarDevices,
                    cars = cars,
                    activeCar = activeCar,
                    onPick = viewModel::setCarDevicePicked,
                    onCarFor = viewModel::setCarDeviceCar,
                )
            }

            GroupedSection(
                header = "Fuel",
                footer = "Offers to log a fill-up when you stop at a gas station. Uses OpenStreetMap; only stop locations are sent.",
            ) {
                GroupedRow(
                    "Spot gas station stops",
                    icon = Icons.Rounded.NearMe,
                    iconColor = MaterialTheme.apple.teal,
                    trailing = { AppSwitch(checked = stationSpotting, onCheckedChange = viewModel::setStationSpotting) },
                )
            }

            GroupedSection(
                header = "Your data",
                footer = "Deleted drives and fill-ups wait in Recently deleted for ${DriveBin.KEEP_DAYS} days.",
            ) {
                GroupedRow(
                    "Your cars",
                    icon = Icons.Rounded.Garage,
                    iconColor = MaterialTheme.apple.blue,
                    value = cars.size.toString(),
                    showChevron = true,
                    onClick = viewModel::openCars,
                )
                RowDivider()
                GroupedRow(
                    "Recently deleted",
                    icon = Icons.Outlined.Delete,
                    iconColor = MaterialTheme.apple.red,
                    value = (binnedTrips.size + binnedFuelUps.size).takeIf { it > 0 }?.toString(),
                    showChevron = true,
                    onClick = viewModel::openBin,
                )
                RowDivider()
                val garage: com.dannylombardo.gpstracker.ui.garage.GarageViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
                GroupedRow(
                    "Export & backup",
                    icon = Icons.Rounded.Backup,
                    iconColor = MaterialTheme.apple.indigo,
                    subtitle = "CSV, PDF report, backup and restore",
                    showChevron = true,
                    onClick = { garage.open(com.dannylombardo.gpstracker.ui.garage.GaragePage.Data) },
                )
            }

            GroupedSection(header = "About") {
                val uriHandler = LocalUriHandler.current
                GroupedRow(
                    "Privacy policy",
                    icon = Icons.Rounded.Lock,
                    iconColor = MaterialTheme.apple.green,
                    subtitle = "Your drives stay on this phone, with no account. Map lookups send only the spot being looked up.",
                    showChevron = true,
                    onClick = { uriHandler.openUri(PRIVACY_POLICY_URL) },
                )
                RowDivider()
                GroupedRow(
                    "Version",
                    icon = Icons.Rounded.Info,
                    iconColor = MaterialTheme.apple.secondaryLabel,
                    value = version ?: "–",
                )
            }
        }
    }
}

/** The public privacy policy (PRIVACY.md in the repo), also linked from the Play listing. */
internal const val PRIVACY_POLICY_URL = "https://github.com/dannylombardo/GPS_Tracker/blob/main/PRIVACY.md"
