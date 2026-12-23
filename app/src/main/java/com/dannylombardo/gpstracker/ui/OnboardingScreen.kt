package com.dannylombardo.gpstracker.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannylombardo.gpstracker.tracking.Permissions
import com.dannylombardo.gpstracker.ui.theme.apple

/**
 * The first thing a new install shows: what the app does, the permissions it needs and why,
 * naming your car, and (optionally) picking its Bluetooth. Skippable; the Drives tab keeps a
 * setup card until tracking can run.
 */
@Composable
internal fun OnboardingScreen(viewModel: MainViewModel) {
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val cars by viewModel.cars.collectAsStateWithLifecycle()
    val activeCar by viewModel.activeCar.collectAsStateWithLifecycle()
    val pairedDevices by viewModel.pairedDevices.collectAsStateWithLifecycle()
    val pickedCarDevices by viewModel.pickedCarDevices.collectAsStateWithLifecycle()
    var step by rememberSaveable { mutableIntStateOf(0) }
    val car = activeCar ?: cars.firstOrNull()
    var carName by rememberSaveable(car?.id) { mutableStateOf(car?.name.orEmpty()) }
    val haptics = LocalHapticFeedback.current
    val lastStep = 3

    val next: () -> Unit = {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (step == 2 && car != null && carName.isNotBlank() && carName.trim() != car.name) {
            viewModel.renameCar(car.id, carName.trim())
        }
        if (step < lastStep) step++ else viewModel.finishOnboarding()
    }
    BackHandler(enabled = step > 0) { step-- }

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .systemBarsPadding()
            .imePadding(),
    ) {
        Column(Modifier.fillMaxSize()) {
            // Progress dots, with a skip on the right.
            Row(
                Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp, top = 8.dp).height(48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(lastStep + 1) { index ->
                        val width by animateDpAsState(if (index == step) 24.dp else 8.dp, label = "dot")
                        val color by animateColorAsState(
                            if (index <= step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                            label = "dotColor",
                        )
                        Box(Modifier.width(width).height(8.dp).background(color, CircleShape))
                    }
                }
                if (step < lastStep) GlassTextButton("Skip", onClick = viewModel::finishOnboarding)
            }

            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    val forward = targetState > initialState
                    val motion = tween<androidx.compose.ui.unit.IntOffset>(320)
                    (slideInHorizontally(motion) { if (forward) it / 3 else -it / 3 } + fadeIn(tween(320))) togetherWith
                        (slideOutHorizontally(motion) { if (forward) -it / 3 else it / 3 } + fadeOut(tween(160)))
                },
                label = "onboarding",
                modifier = Modifier.weight(1f),
            ) { shown ->
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    when (shown) {
                        0 -> WelcomeStep()
                        1 -> PermissionsStep(permissions, onChanged = viewModel::refresh)
                        2 -> CarStep(carName, onName = { carName = it })
                        else -> BluetoothStep(
                            permissions = permissions,
                            onChanged = viewModel::refresh,
                            content = {
                                PickYourCarsSection(
                                    devices = pairedDevices,
                                    picked = pickedCarDevices,
                                    cars = cars,
                                    activeCar = activeCar,
                                    onPick = viewModel::setCarDevicePicked,
                                    onCarFor = viewModel::setCarDeviceCar,
                                )
                            },
                        )
                    }
                }
            }

            val label = when (step) {
                0 -> "Get started"
                1 -> if (permissions.canAutoTrack) "Continue" else "Continue without"
                lastStep -> "Start driving"
                else -> "Continue"
            }
            PrimaryButton(
                label,
                onClick = next,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp).height(52.dp),
            )
        }
    }
}

@Composable
private fun StepHeader(icon: ImageVector, title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        IconBadge(
            icon,
            container = MaterialTheme.colorScheme.primaryContainer,
            content = MaterialTheme.colorScheme.onPrimaryContainer,
            size = 64.dp,
        )
        Text(title, style = MaterialTheme.typography.headlineMedium)
        Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun WelcomeStep() {
    StepHeader(
        Icons.Rounded.DirectionsCar,
        "Welcome to Driven",
        "Your drives, kilometres and fuel, logged by themselves.",
    )
    Spacer(Modifier.height(8.dp))
    Feature(Icons.Rounded.Timeline, MaterialTheme.apple.red, "Every drive, automatically", "Starts and stops on its own, with a route map and speeds.")
    Feature(Icons.Rounded.LocalGasStation, MaterialTheme.apple.orange, "Real fuel economy", "Log fill-ups and see your true L/100km and cost per km.")
    Feature(Icons.Rounded.Lock, MaterialTheme.apple.green, "Stays on your phone", "No account and no server. Your data never leaves the device.")
}

@Composable
private fun Feature(icon: ImageVector, color: Color, title: String, body: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.size(40.dp).background(color.copy(alpha = 0.16f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PermissionsStep(permissions: PermissionState, onChanged: () -> Unit) {
    val requestMany = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onChanged() }
    val requestOne = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onChanged() }
    var showDisclosure by remember { mutableStateOf(false) }
    StepHeader(
        Icons.Rounded.LocationOn,
        "Let it track drives",
        "Three permissions let drives record by themselves. GPS only runs while you're in a car, to save battery.",
    )
    GroupedSection {
        PermissionRow(
            icon = Icons.Rounded.LocationOn,
            title = "Location",
            body = "Measures each drive's route and distance.",
            granted = permissions.location,
            onAllow = {
                requestMany.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            },
        )
        RowDivider()
        PermissionRow(
            icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
            title = "Physical activity",
            body = "Notices when you get in a car, so GPS can stay off otherwise.",
            granted = permissions.activityRecognition,
            onAllow = {
                val wanted = buildList {
                    add(Manifest.permission.ACTIVITY_RECOGNITION)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
                }
                requestMany.launch(wanted.toTypedArray())
            },
        )
        RowDivider()
        PermissionRow(
            icon = Icons.Rounded.MyLocation,
            title = "Location all the time",
            body = if (permissions.location) "Pick \"Allow all the time\" so drives start while the app is closed."
            else "Allow Location first.",
            granted = permissions.backgroundLocation,
            enabled = permissions.location,
            onAllow = { showDisclosure = true },
        )
    }
    if (showDisclosure) {
        BackgroundLocationDisclosure(
            onContinue = {
                showDisclosure = false
                requestOne.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            },
            onDismiss = { showDisclosure = false },
        )
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    body: String,
    granted: Boolean,
    onAllow: () -> Unit,
    enabled: Boolean = true,
) {
    GroupedRow(
        title,
        icon = icon,
        iconColor = if (granted) MaterialTheme.apple.green else MaterialTheme.colorScheme.primary,
        subtitle = body,
        trailing = {
            if (granted) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = "Allowed", tint = MaterialTheme.apple.green)
            } else {
                TintedButton("Allow", onClick = onAllow, enabled = enabled)
            }
        },
    )
}

@Composable
private fun CarStep(name: String, onName: (String) -> Unit) {
    StepHeader(
        Icons.Rounded.DirectionsCar,
        "What do you drive?",
        "Give your car a name. You can add more cars later and switch between them at the top of the screen.",
    )
    OutlinedTextField(
        value = name,
        onValueChange = onName,
        label = { Text("Car name") },
        placeholder = { Text("Golf GTI") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun BluetoothStep(permissions: PermissionState, onChanged: () -> Unit, content: @Composable () -> Unit) {
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onChanged() }
    StepHeader(
        Icons.Rounded.Bluetooth,
        "Connect to your car",
        "Optional: if your car has Bluetooth, drives can start the moment your phone connects to it.",
    )
    if (permissions.bluetooth) {
        LaunchedEffect(Unit) { onChanged() }
        content()
    } else {
        TintedButton(
            "Allow Nearby devices",
            onClick = { request.launch(Permissions.bluetoothPermissions) },
            icon = Icons.Rounded.Bluetooth,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            "You can skip this and turn it on later in Settings.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Start,
        )
    }
}
