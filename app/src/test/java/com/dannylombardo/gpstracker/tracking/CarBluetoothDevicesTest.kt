package com.dannylombardo.gpstracker.tracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CarBluetoothDevicesTest {

    private val mine = "AA:BB:CC:00:00:01"
    private val friends = "AA:BB:CC:00:00:02"

    @Test
    fun withNothingPickedAnyCarStereoCounts() {
        assertTrue(CarBluetoothDevices.counts(friends, isCarStereo = true, picked = emptyMap()))
        assertFalse(CarBluetoothDevices.counts(friends, isCarStereo = false, picked = emptyMap()))
    }

    @Test
    fun oncePickedOnlyPickedDevicesCount() {
        val picked = mapOf(mine to 3L)
        assertTrue(CarBluetoothDevices.counts(mine, isCarStereo = true, picked = picked))
        assertFalse(CarBluetoothDevices.counts(friends, isCarStereo = true, picked = picked))
        // A picked car that reports an odd device type still counts.
        assertTrue(CarBluetoothDevices.counts(mine, isCarStereo = false, picked = picked))
    }

    @Test
    fun pickedDeviceSendsDrivesToItsCar() {
        val picked = mapOf(mine to 3L, friends to null)
        assertEquals(3L, CarBluetoothDevices.carFor(mine, picked))
        assertNull(CarBluetoothDevices.carFor(friends, picked))
    }

    @Test
    fun savedPicksRoundTrip() {
        val picked = mapOf(mine to 3L, friends to null)
        assertEquals(picked, CarBluetoothDevices.decode(CarBluetoothDevices.encode(picked)))
        assertEquals(emptyMap<String, Long?>(), CarBluetoothDevices.decode(setOf("", "|5")))
    }
}
