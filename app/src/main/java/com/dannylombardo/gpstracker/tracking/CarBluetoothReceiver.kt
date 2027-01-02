package com.dannylombardo.gpstracker.tracking

import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * Starts checking for a drive the moment the phone connects to a car's Bluetooth (car
 * stereo or hands-free kit). GPS still confirms the car is actually moving before a drive
 * is saved, so sitting in the driveway with the radio on doesn't count.
 *
 * Disconnecting is only a hint that we may have left the car: it also happens when a
 * passenger's phone takes the car's Bluetooth over. The drive only ends if GPS agrees the
 * car stopped (see [DriveExit]). Can be turned off in Settings, and needs "Nearby devices"
 * access on Android 12 and later.
 */
class CarBluetoothReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (!TrackingPrefs.isAutoTrackEnabled(context)) return
        if (!TrackingPrefs.isCarBluetoothEnabled(context)) return
        if (!Permissions.hasBluetooth(context)) return
        val device = intent.device() ?: return
        val picked = CarBluetoothDevices.picked(context)
        // Only the cars picked in Settings, or any car stereo if none were picked.
        if (!CarBluetoothDevices.counts(device.address, isCarAudio(device), picked)) return

        when (intent.action) {
            BluetoothDevice.ACTION_ACL_CONNECTED -> {
                TrackingPrefs.setCarBluetoothConnected(context, true)
                DriveTrackingService.vehicleEntered(
                    context,
                    DriveTrigger.BLUETOOTH,
                    carId = CarBluetoothDevices.carFor(device.address, picked),
                )
            }
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                TrackingPrefs.setCarBluetoothConnected(context, false)
                if (DriveState.isServiceRunning) DriveTrackingService.vehicleExited(context, fromBluetooth = true)
            }
        }
    }

    private fun Intent.device(): BluetoothDevice? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }

    private fun isCarAudio(device: BluetoothDevice): Boolean =
        try {
            isCarDeviceClass(device.bluetoothClass?.deviceClass)
        } catch (e: SecurityException) {
            false
        }

    companion object {
        fun isCarDeviceClass(deviceClass: Int?): Boolean =
            deviceClass == BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO ||
                deviceClass == BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE
    }
}
