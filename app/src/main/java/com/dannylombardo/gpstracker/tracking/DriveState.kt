package com.dannylombardo.gpstracker.tracking

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** In-process view of whether a drive is being recorded right now. */
object DriveState {
    private val _activeTripId = MutableStateFlow<Long?>(null)
    val activeTripId: StateFlow<Long?> = _activeTripId.asStateFlow()

    private val _live = MutableStateFlow<LiveDrive?>(null)

    /** Speed, distance and time of the drive being recorded, or null between drives. */
    val live: StateFlow<LiveDrive?> = _live.asStateFlow()

    internal fun setLive(live: LiveDrive?) {
        _live.value = live
    }

    private val _dashViewers = MutableStateFlow(0)

    /**
     * How many live dashes are on screen. While one is, the tracking service asks GPS
     * for a reading every second (instead of every few) so the speedometer keeps up;
     * the battery cost only lasts while someone is looking.
     */
    val dashViewers: StateFlow<Int> = _dashViewers.asStateFlow()

    fun dashShown() {
        _dashViewers.value += 1
    }

    fun dashHidden() {
        _dashViewers.value = (_dashViewers.value - 1).coerceAtLeast(0)
    }

    /** True from the moment the tracking service starts a drive until it ends. */
    @Volatile
    var isServiceRunning: Boolean = false
        internal set

    internal fun setActiveTrip(tripId: Long?) {
        _activeTripId.value = tripId
    }
}
