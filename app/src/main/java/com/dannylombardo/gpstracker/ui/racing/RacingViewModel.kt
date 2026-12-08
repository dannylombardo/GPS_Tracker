package com.dannylombardo.gpstracker.ui.racing

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dannylombardo.gpstracker.racing.LapRecord
import com.dannylombardo.gpstracker.racing.LapSession
import com.dannylombardo.gpstracker.racing.Metric
import com.dannylombardo.gpstracker.racing.Metrics
import com.dannylombardo.gpstracker.racing.RaceRun
import com.dannylombardo.gpstracker.racing.RaceTrack
import com.dannylombardo.gpstracker.racing.RacingCodec
import com.dannylombardo.gpstracker.racing.RacingDatabase
import com.dannylombardo.gpstracker.racing.RacingLive
import com.dannylombardo.gpstracker.racing.RacingMode
import com.dannylombardo.gpstracker.racing.RacingPrefs
import com.dannylombardo.gpstracker.racing.RacingService
import com.dannylombardo.gpstracker.racing.RacingState
import com.dannylombardo.gpstracker.tracking.Permissions
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The racing screens over the app: the live timer, one run, one track session. */
sealed interface RacingPage {
    data object Live : RacingPage
    data class Run(val id: Long) : RacingPage
    data class Session(val id: Long) : RacingPage
}

/** A saved run with its figures unpacked. */
data class SavedRun(val run: RaceRun, val metrics: List<Metric>) {
    fun metric(id: String) = metrics.firstOrNull { it.id == id }
}

/** The best time for one figure, and which run it came from. */
data class PersonalBest(val id: String, val label: String, val metric: Metric, val runId: Long, val at: Long)

data class SessionSummary(val session: LapSession, val track: RaceTrack?, val laps: List<LapRecord>) {
    val best: LapRecord? get() = laps.minByOrNull { it.time }
}

data class TrackSummary(val track: RaceTrack, val laps: Int, val sessions: Int)

class RacingViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application
    private val dao = RacingDatabase.get(application).dao()

    val live: StateFlow<RacingState?> = RacingLive.state

    val runs: StateFlow<List<SavedRun>> = dao.observeRuns()
        .map { list -> list.map { SavedRun(it, RacingCodec.metrics(it.metrics)) } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Best of each figure across every run, in the catalogue's order. */
    val bests: StateFlow<List<PersonalBest>> = runs.map { list ->
        Metrics.all.mapNotNull { def ->
            list.mapNotNull { r -> r.metric(def.id)?.let { m -> PersonalBest(def.id, def.label, m, r.run.id, r.run.startedAt) } }
                .minByOrNull { it.metric.seconds }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val tracks: StateFlow<List<RaceTrack>> = dao.observeTracks().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val laps = dao.observeLaps().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val sessions: StateFlow<List<SessionSummary>> = combine(dao.observeSessions(), tracks, laps) { sessions, tracks, laps ->
        val byTrack = tracks.associateBy { it.id }
        val bySession = laps.groupBy { it.sessionId }
        sessions.map { SessionSummary(it, byTrack[it.trackId], bySession[it.id].orEmpty()) }
            // An empty session that's over is just noise.
            .filter { it.laps.isNotEmpty() || it.session.endedAt == null }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val trackSummaries: StateFlow<List<TrackSummary>> = combine(tracks, laps, dao.observeSessions()) { tracks, laps, sessions ->
        tracks.map { t ->
            TrackSummary(t, laps.count { it.trackId == t.id }, sessions.count { s -> s.trackId == t.id && laps.any { it.sessionId == s.id } })
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _page = MutableStateFlow<RacingPage?>(null)
    val page: StateFlow<RacingPage?> = _page.asStateFlow()

    private val _messages = Channel<String>(Channel.CONFLATED)
    val messages = _messages.receiveAsFlow()

    private val _rollout = MutableStateFlow(RacingPrefs.rollout(app))
    val rollout: StateFlow<Boolean> = _rollout.asStateFlow()
    private val _mph = MutableStateFlow(RacingPrefs.mph(app))
    val mph: StateFlow<Boolean> = _mph.asStateFlow()
    private val _rollOn = MutableStateFlow(RacingPrefs.rollOn(app))
    val rollOn: StateFlow<String> = _rollOn.asStateFlow()
    private val _sounds = MutableStateFlow(RacingPrefs.sounds(app))
    val sounds: StateFlow<Boolean> = _sounds.asStateFlow()

    fun setRollout(on: Boolean) {
        RacingPrefs.setRollout(app, on)
        _rollout.value = on
    }

    fun setMph(on: Boolean) {
        RacingPrefs.setMph(app, on)
        _mph.value = on
    }

    fun setRollOn(id: String) {
        RacingPrefs.setRollOn(app, id)
        _rollOn.value = id
    }

    fun setSounds(on: Boolean) {
        RacingPrefs.setSounds(app, on)
        _sounds.value = on
    }

    fun open(page: RacingPage) {
        _page.value = page
    }

    fun close() {
        _page.value = null
    }

    /** Called when the app is opened from the racing notification. */
    fun handleOpen(open: Boolean) {
        if (open && RacingLive.state.value != null) _page.value = RacingPage.Live
    }

    fun start(mode: RacingMode, trackId: Long? = null) {
        if (!Permissions.hasLocation(app)) {
            _messages.trySend("Racing needs location access. Turn it on in the setup card on the Drives tab.")
            return
        }
        RacingService.start(app, mode, trackId)
        _page.value = RacingPage.Live
    }

    fun stop() {
        RacingService.stop(app)
        _page.value = null
    }

    fun setStartLine() = RacingService.setStartLine(app)
    fun addSplit() = RacingService.addSplit(app)

    fun deleteRun(id: Long) {
        _page.value = null
        viewModelScope.launch { dao.deleteRun(id) }
    }

    fun deleteSession(id: Long) {
        _page.value = null
        viewModelScope.launch {
            dao.deleteSessionLaps(id)
            dao.deleteSession(id)
        }
    }

    fun renameTrack(track: RaceTrack, name: String) {
        val clean = name.trim().ifEmpty { return }
        viewModelScope.launch { dao.updateTrack(track.copy(name = clean)) }
    }

    fun deleteTrack(track: RaceTrack) {
        viewModelScope.launch {
            dao.deleteTrackLaps(track.id)
            dao.deleteTrackSessions(track.id)
            dao.deleteTrack(track.id)
        }
    }

    fun traceOf(run: RaceRun) = RacingCodec.trace(run.trace)
}
