package com.dannylombardo.gpstracker.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dannylombardo.gpstracker.data.Car
import com.dannylombardo.gpstracker.tracking.PairedDevice

/**
 * "Pick your cars": the phone's paired Bluetooth devices, each with a switch. Once any is
 * picked, only those start or end drives, and each one's drives go to the car chosen for it.
 * Car stereos are listed first; other devices (headphones, watches) are behind a row, in case
 * a car calls itself something else.
 */
@Composable
internal fun PickYourCarsSection(
    devices: List<PairedDevice>,
    picked: Map<String, Long?>,
    cars: List<Car>,
    activeCar: Car?,
    onPick: (address: String, picked: Boolean) -> Unit,
    onCarFor: (address: String, carId: Long) -> Unit,
) {
    var showOthers by remember { mutableStateOf(false) }
    val carStereos = devices.filter { it.isCarStereo || it.address in picked }
    val others = devices.filter { !it.isCarStereo && it.address !in picked }
    val shown = if (showOthers) carStereos + others else carStereos

    GroupedSection(
        header = "Pick your cars",
        footer = when {
            devices.isEmpty() -> "No paired Bluetooth devices found. Pair your car in your phone's Bluetooth settings first."
            picked.isEmpty() -> "Nothing picked, so any car's Bluetooth counts, like a friend's car or a rental. " +
                "Pick yours so only it starts and ends drives."
            else -> "Only the cars picked here start and end drives, and their drives go to the car shown."
        },
    ) {
        shown.forEachIndexed { index, device ->
            if (index > 0) RowDivider()
            val isPicked = device.address in picked
            val car = picked[device.address]?.let { id -> cars.firstOrNull { it.id == id } } ?: activeCar
            GroupedRow(
                device.name,
                icon = if (device.isCarStereo) Icons.Rounded.DirectionsCar else Icons.Rounded.Headphones,
                iconColor = if (isPicked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                subtitle = when {
                    isPicked -> null
                    device.isCarStereo -> "Car stereo"
                    else -> "Other device"
                },
                trailing = { AppSwitch(checked = isPicked, onCheckedChange = { onPick(device.address, it) }) },
            )
            if (isPicked && cars.isNotEmpty()) {
                Row(Modifier.padding(start = 64.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    ActiveCarPicker(
                        label = "Drives go to",
                        cars = cars,
                        active = car,
                        onPick = { onCarFor(device.address, it) },
                    )
                }
            }
        }
        if (others.isNotEmpty() && !showOthers) {
            if (shown.isNotEmpty()) RowDivider()
            GroupedRow(
                "Show other devices (${others.size})",
                icon = Icons.Rounded.UnfoldMore,
                iconColor = MaterialTheme.colorScheme.outline,
                onClick = { showOthers = true },
            )
        }
    }
}
