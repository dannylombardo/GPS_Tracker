package com.dannylombardo.gpstracker.tracking

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import androidx.core.content.edit

/** A Bluetooth device paired with the phone, as shown in "Pick your cars". */
data class PairedDevice(val address: String, val name: String, val isCarStereo: Boolean)

/**
 * The car Bluetooth devices the user picked, each linked to a car profile (or none, meaning
 * the car picked for new drives).
 *
 * With nothing picked, any car stereo or hands-free kit counts, as before. Once at least one
 * is picked, only those devices start or end drives, so a friend's car or a rental is ignored,
 * and a drive started by a picked device goes to its car.
 */
object CarBluetoothDevices {
    private const val FILE = "tracking"
    private const val KEY = "car_bt_devices"
    private const val NO_CAR = -1L

    fun picked(context: Context): Map<String, Long?> =
        decode(context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getStringSet(KEY, emptySet()).orEmpty())

    fun setPicked(context: Context, picked: Map<String, Long?>) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putStringSet(KEY, encode(picked)) }
    }

    /** Whether a device connecting or disconnecting should count as getting into or out of the car. */
    fun counts(address: String, isCarStereo: Boolean, picked: Map<String, Long?>): Boolean =
        if (picked.isEmpty()) isCarStereo else address in picked

    /** The car a drive started by this device goes to, or null for the car picked for new drives. */
    fun carFor(address: String, picked: Map<String, Long?>): Long? = picked[address]

    fun encode(picked: Map<String, Long?>): Set<String> =
        picked.map { (address, carId) -> "$address|${carId ?: NO_CAR}" }.toSet()

    fun decode(stored: Set<String>): Map<String, Long?> =
        stored.mapNotNull { entry ->
            val address = entry.substringBefore('|').takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val carId = entry.substringAfter('|', "").toLongOrNull()?.takeIf { it != NO_CAR }
            address to carId
        }.toMap()

    /** Devices paired with the phone, car stereos first. Empty without "Nearby devices" access. */
    @SuppressLint("MissingPermission")
    fun paired(context: Context): List<PairedDevice> {
        if (!Permissions.hasBluetooth(context)) return emptyList()
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return emptyList()
        return try {
            adapter.bondedDevices.orEmpty().map { device ->
                PairedDevice(
                    address = device.address,
                    name = device.name?.takeIf { it.isNotBlank() } ?: device.address,
                    isCarStereo = CarBluetoothReceiver.isCarDeviceClass(device.bluetoothClass?.deviceClass),
                )
            }.sortedWith(compareByDescending<PairedDevice> { it.isCarStereo }.thenBy { it.name.lowercase() })
        } catch (e: SecurityException) {
            emptyList()
        }
    }
}
