package com.dannylombardo.gpstracker.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dannylombardo.gpstracker.data.Car
import com.dannylombardo.gpstracker.data.CarRepository
import com.dannylombardo.gpstracker.data.CarStats
import com.dannylombardo.gpstracker.data.DailySummary
import com.dannylombardo.gpstracker.data.DriveHistory
import com.dannylombardo.gpstracker.data.Driver
import com.dannylombardo.gpstracker.data.FuelEconomy
import com.dannylombardo.gpstracker.data.FuelUp
import com.dannylombardo.gpstracker.data.FuelHistory
import com.dannylombardo.gpstracker.data.FuelUpRepository
import com.dannylombardo.gpstracker.data.RoutePoint
import com.dannylombardo.gpstracker.data.RouteProfile
import com.dannylombardo.gpstracker.data.RouteSmoother
import com.dannylombardo.gpstracker.data.Trip
import com.dannylombardo.gpstracker.data.TripRepository
import com.dannylombardo.gpstracker.data.WeeklySummary
import com.dannylombardo.gpstracker.tracking.CarBluetoothDevices
import com.dannylombardo.gpstracker.tracking.DriveDetection
import com.dannylombardo.gpstracker.tracking.PairedDevice
import com.dannylombardo.gpstracker.tracking.DriveState
import com.dannylombardo.gpstracker.tracking.DriveTrackingService
import com.dannylombardo.gpstracker.tracking.DriverCheck
import com.dannylombardo.gpstracker.tracking.Permissions
import com.dannylombardo.gpstracker.tracking.TrackingPrefs
import com.dannylombardo.gpstracker.garage.GarageRepository
import com.dannylombardo.gpstracker.garage.PlaceKind
import com.dannylombardo.gpstracker.trips.ManualTrips
import com.dannylombardo.gpstracker.trips.Place
import com.dannylombardo.gpstracker.trips.PlaceSearch
import com.dannylombardo.gpstracker.trips.PlannedRoute
import com.dannylombardo.gpstracker.trips.Polyline
import com.dannylombardo.gpstracker.trips.Routing
import com.dannylombardo.gpstracker.prices.GasPriceRepository
import com.dannylombardo.gpstracker.prices.GasPricesState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import com.dannylombardo.gpstracker.ui.theme.Appearance
import com.dannylombardo.gpstracker.ui.theme.ThemeMode
import com.dannylombardo.gpstracker.data.EveryoneWeek
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap

data class PermissionState(
    val location: Boolean = false,
    val backgroundLocation: Boolean = false,
    val activityRecognition: Boolean = false,
    val notifications: Boolean = false,
    /** Car Bluetooth can start drives. Optional. */
    val bluetooth: Boolean = false,
) {
    val canAutoTrack get() = location && backgroundLocation && activityRecognition
}

/** One car's all-time numbers for the cars page. */
data class CarOverview(
    val car: Car,
    val totals: CarStats.Totals,
    val litresPer100Km: Double?,
)

/** Something just moved to Recently deleted, for the "Undo" message. */
sealed interface Binned {
    data class Drive(val tripId: Long) : Binned

    data class FillUp(val fuelUpId: Long) : Binned
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application
    private val repository = TripRepository.get(application)

    private val fuelRepository = FuelUpRepository.get(application)

    private val carRepository = CarRepository.get(application)

    private val _weekStart = MutableStateFlow(currentWeekStart())

    /** Every car, oldest first. */
    val cars: StateFlow<List<Car>> = carRepository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _activeCarPick = MutableStateFlow(TrackingPrefs.activeCarId(application))

    /** The car new drives go to: the one picked, or the first car if that one is gone. */
    val activeCar: StateFlow<Car?> = combine(cars, _activeCarPick) { cars, picked ->
        cars.firstOrNull { it.id == picked } ?: cars.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _viewedCarPick = MutableStateFlow(TrackingPrefs.viewedCarId(application))

    /**
     * The car the screens show, or null for all cars together. With only one car,
     * or if the picked car was deleted, that's all cars.
     */
    val viewedCarId: StateFlow<Long?> = combine(cars, _viewedCarPick) { cars, picked ->
        picked?.takeIf { id -> cars.size > 1 && cars.any { it.id == id } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val finishedTrips = repository.observeFinishedTrips()

    private val everyFuelUp = fuelRepository.observeAll()

    val week: StateFlow<WeeklySummary> = combine(
        finishedTrips,
        everyFuelUp,
        _weekStart,
        viewedCarId,
    ) { trips, fuelUps, start, carId ->
        WeeklySummary.of(
            CarStats.tripsFor(trips, carId),
            start,
            ZoneId.systemDefault(),
            CarStats.fuelUpsFor(fuelUps, carId),
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        WeeklySummary.of(emptyList(), _weekStart.value, ZoneId.systemDefault()),
    )

    /** The day whose summary page is open, if any. */
    private val _openDay = MutableStateFlow<LocalDate?>(null)
    val openDay: StateFlow<LocalDate?> = _openDay.asStateFlow()

    /** The open day's drives and fill-ups for the shown car, or null while no day is open. */
    val day: StateFlow<DailySummary?> = combine(finishedTrips, everyFuelUp, _openDay, viewedCarId) { trips, fuelUps, date, carId ->
        date?.let {
            DailySummary.of(CarStats.tripsFor(trips, carId), it, ZoneId.systemDefault(), CarStats.fuelUpsFor(fuelUps, carId))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The shown car's drives, or everyone's, newest first. */
    val trips: StateFlow<List<Trip>> = combine(finishedTrips, viewedCarId) { trips, carId ->
        CarStats.tripsFor(trips, carId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Every past drive of the shown car, a summary per week, newest week first. */
    val history: StateFlow<List<WeeklySummary>> = trips
        .map { DriveHistory.byWeek(it, ZoneId.systemDefault()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Drives in Recently deleted, most recently deleted first. */
    val binnedTrips: StateFlow<List<Trip>> = repository.observeBinnedTrips()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Fill-ups in Recently deleted, most recently deleted first. */
    val binnedFuelUps: StateFlow<List<FuelUp>> = fuelRepository.observeBinned()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _binnedEvents = Channel<Binned>(Channel.BUFFERED)
    val binnedEvents: Flow<Binned> = _binnedEvents.receiveAsFlow()

    /** How the shown week's kilometres split between cars, for the all-cars view. */
    val weekByCar: StateFlow<List<Pair<Car, Double>>> = combine(finishedTrips, cars, _weekStart) { trips, cars, start ->
        CarStats.distanceByCar(cars, WeeklySummary.of(trips, start, ZoneId.systemDefault()).trips)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The shown week's driving by everyone, yours and someone else's, across every car. */
    val everyoneWeek: StateFlow<EveryoneWeek?> = combine(finishedTrips, cars, _weekStart) { trips, cars, start ->
        val zone = ZoneId.systemDefault()
        EveryoneWeek.of(WeeklySummary.of(trips, start, zone), cars, zone)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Each car's fuel economy, from only its own fill-ups and drives. */
    val economyByCar: StateFlow<Map<Long, FuelEconomy.Summary>> =
        combine(cars, everyFuelUp, finishedTrips) { cars, fuelUps, trips ->
            CarStats.economyByCar(cars, fuelUps, trips)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Each fill-up's own numbers (km since the last one, L/100km, cost per km), by fill-up id, across all cars. */
    val fuelUpStats: StateFlow<Map<Long, FuelEconomy.FuelUpStats>> = economyByCar
        .map { byCar -> byCar.values.flatMap { it.stats.entries }.associate { it.key to it.value } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** The shown car's fill-ups, or everyone's for all cars, newest first. */
    val fuelUps: StateFlow<List<FuelUp>> = combine(everyFuelUp, viewedCarId) { fuelUps, carId ->
        CarStats.fuelUpsFor(fuelUps, carId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The shown car's fill-ups by month, newest month first. */
    val fuelHistory: StateFlow<List<FuelHistory.Month>> = fuelUps
        .map { FuelHistory.byMonth(it, ZoneId.systemDefault()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** All-time numbers per car, plus every car together (first, with a null car). */
    val carOverviews: StateFlow<Pair<CarStats.Totals, List<CarOverview>>?> =
        combine(cars, everyFuelUp, finishedTrips, economyByCar) { cars, fuelUps, trips, economy ->
            CarStats.totals(trips, fuelUps) to cars.map { car ->
                CarOverview(
                    car = car,
                    totals = CarStats.totals(CarStats.tripsFor(trips, car.id), CarStats.fuelUpsFor(fuelUps, car.id)),
                    litresPer100Km = economy[car.id]?.averageLitresPer100Km,
                )
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Whether the All drives page is open. */
    private val _historyOpen = MutableStateFlow(false)
    val historyOpen: StateFlow<Boolean> = _historyOpen.asStateFlow()

    /** Whether the All fill-ups page is open. */
    private val _fuelHistoryOpen = MutableStateFlow(false)
    val fuelHistoryOpen: StateFlow<Boolean> = _fuelHistoryOpen.asStateFlow()

    /** Whether Recently deleted is open. */
    private val _binOpen = MutableStateFlow(false)
    val binOpen: StateFlow<Boolean> = _binOpen.asStateFlow()

    /** Whether the cars page is open. */
    private val _carsOpen = MutableStateFlow(false)
    val carsOpen: StateFlow<Boolean> = _carsOpen.asStateFlow()

    /** The drive whose page is open, if any. */
    private val _openTripId = MutableStateFlow<Long?>(null)
    val openTripId: StateFlow<Long?> = _openTripId.asStateFlow()

    /** Route outlines for the drive list, kept so scrolling back doesn't reload them. */
    private val routePreviews = ConcurrentHashMap<Long, List<LatLon>>()

    /** The fill-up being added or edited in the fill-up form, if it's open. */
    private val _fuelDraft = MutableStateFlow<FuelUp?>(null)
    val fuelDraft: StateFlow<FuelUp?> = _fuelDraft.asStateFlow()

    /** The trip being typed in by hand in the "Add trip" sheet, if it's open. */
    private val _tripDraft = MutableStateFlow<Trip?>(null)
    val tripDraft: StateFlow<Trip?> = _tripDraft.asStateFlow()

    /** Places to pick from before typing anything: the Garage's saved places, then places from earlier hand-typed trips. */
    val suggestedPlaces: StateFlow<List<Pair<Place, PlaceKind?>>> = combine(
        GarageRepository.get(application).places,
        finishedTrips,
    ) { saved, trips ->
        val fromGarage = saved.sortedBy { PlaceKind.entries.indexOf(runCatching { PlaceKind.valueOf(it.kind) }.getOrDefault(PlaceKind.OTHER)) }
            .map { Place(it.name, null, it.latitude, it.longitude) to runCatching { PlaceKind.valueOf(it.kind) }.getOrNull() }
        val recent = trips.asSequence()
            .filter { it.isManual }
            .flatMap { ManualTrips.endpoints(it).toList() }
            .filterNotNull()
            .map { Pair<Place, PlaceKind?>(it, null) }
        (fromGarage + recent).distinctBy { it.first.name.lowercase() }.take(8)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Where the last recorded drive ended, so place search can prefer results nearby. */
    private var searchBias: Place? = null

    /** Whether the Settings page is open. */
    private val onboardingPrefs = application.getSharedPreferences("onboarding", android.content.Context.MODE_PRIVATE)

    // The welcome steps show on a fresh install (no location access yet), once.
    private val _onboardingOpen = MutableStateFlow(
        !onboardingPrefs.getBoolean("done", false) && !Permissions.hasLocation(application),
    )
    val onboardingOpen: StateFlow<Boolean> = _onboardingOpen.asStateFlow()

    fun openOnboarding() {
        _onboardingOpen.value = true
    }

    fun finishOnboarding() {
        onboardingPrefs.edit().putBoolean("done", true).apply()
        _onboardingOpen.value = false
        refresh()
    }

    private val _settingsOpen = MutableStateFlow(false)
    val settingsOpen: StateFlow<Boolean> = _settingsOpen.asStateFlow()

    /** Light, dark, or following the phone. */
    private val _themeMode = MutableStateFlow(AppearancePrefs.themeMode(application))
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _wallpaperColors = MutableStateFlow(AppearancePrefs.wallpaperColors(application))
    val wallpaperColors: StateFlow<Boolean> = _wallpaperColors.asStateFlow()

    /** Whether kilometre totals count up from zero (the main page only on opening the app). */
    /** Colour theme, fonts and layout, picked on the Theme & layout page. */
    private val _appearance = MutableStateFlow(AppearancePrefs.appearance(application))
    val appearance: StateFlow<Appearance> = _appearance.asStateFlow()

    /** Whether the Theme & layout page is open, and which of its sections to show. */
    private val _appearanceOpen = MutableStateFlow(false)
    val appearanceOpen: StateFlow<Boolean> = _appearanceOpen.asStateFlow()
    private val _appearanceSection = MutableStateFlow(0)
    val appearanceSection: StateFlow<Int> = _appearanceSection.asStateFlow()

    private val _countUp = MutableStateFlow(AppearancePrefs.countUp(application))
    val countUp: StateFlow<Boolean> = _countUp.asStateFlow()

    private val _stationSpotting = MutableStateFlow(TrackingPrefs.isStationSpottingEnabled(application))
    val stationSpotting: StateFlow<Boolean> = _stationSpotting.asStateFlow()

    private val _carBluetooth = MutableStateFlow(TrackingPrefs.isCarBluetoothEnabled(application))
    val carBluetooth: StateFlow<Boolean> = _carBluetooth.asStateFlow()

    private val _pairedDevices = MutableStateFlow<List<PairedDevice>>(emptyList())

    /** Bluetooth devices paired with the phone, car stereos first, for "Pick your cars". */
    val pairedDevices: StateFlow<List<PairedDevice>> = _pairedDevices.asStateFlow()

    private val _pickedCarDevices = MutableStateFlow(CarBluetoothDevices.picked(application))

    /** Picked car Bluetooth devices by address, each with its car (null = the car for new drives). */
    val pickedCarDevices: StateFlow<Map<String, Long?>> = _pickedCarDevices.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeTrip: StateFlow<Trip?> = DriveState.activeTripId
        .flatMapLatest { id -> if (id == null) flowOf(null) else repository.observeTrip(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _permissions = MutableStateFlow(PermissionState())
    val permissions: StateFlow<PermissionState> = _permissions.asStateFlow()

    private val _autoTrack = MutableStateFlow(TrackingPrefs.isAutoTrackEnabled(application))
    val autoTrack: StateFlow<Boolean> = _autoTrack.asStateFlow()

    init {
        purgeBin()
        // Tidy up trips left open if the app was killed mid-drive while not tracking now.
        if (!DriveState.isServiceRunning) {
            viewModelScope.launch {
                repository.closeAbandonedTrips(
                    exceptTripId = null,
                    minDistanceMeters = DriveTrackingService.MIN_TRIP_METERS,
                )
            }
        }
    }

    /** Called whenever the screen resumes, since permissions can change in system settings. */
    fun refresh() {
        val state = PermissionState(
            location = Permissions.hasLocation(app),
            backgroundLocation = Permissions.hasBackgroundLocation(app),
            activityRecognition = Permissions.hasActivityRecognition(app),
            notifications = Permissions.hasNotifications(app),
            bluetooth = Permissions.hasBluetooth(app),
        )
        _permissions.value = state
        loadPairedDevices()
        if (_autoTrack.value && state.canAutoTrack) {
            // Cheap and idempotent; makes sure detection is registered after reinstalls etc.
            viewModelScope.launch { DriveDetection.start(app) }
        }
    }

    fun setAutoTrack(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled) {
                if (!DriveDetection.start(app)) return@launch
            } else {
                DriveDetection.stop(app)
            }
            TrackingPrefs.setAutoTrackEnabled(app, enabled)
            _autoTrack.value = enabled
        }
    }

    fun previousWeek() {
        _weekStart.value = _weekStart.value.minusWeeks(1)
    }

    fun nextWeek() {
        if (_weekStart.value < currentWeekStart()) _weekStart.value = _weekStart.value.plusWeeks(1)
    }

    fun isCurrentWeek(start: LocalDate) = start >= currentWeekStart()

    fun setDriver(tripId: Long, driver: Driver) {
        DriverCheck.dismiss(app, tripId)
        viewModelScope.launch { repository.setDriver(tripId, driver) }
    }

    fun openTrip(tripId: Long) {
        _openTripId.value = tripId
    }

    fun closeTrip() {
        _openTripId.value = null
    }

    fun observeTrip(tripId: Long): Flow<Trip?> = repository.observeTrip(tripId)

    suspend fun routePoints(tripId: Long): List<RoutePoint> = repository.routePoints(tripId)

    suspend fun routePreview(trip: Trip): List<LatLon> =
        routePreviews[trip.id] ?: run {
            if (trip.isManual) {
                trip.plannedRoute?.let(Polyline::decode).orEmpty()
            } else {
                RouteProfile.thin(RouteSmoother.smooth(repository.routePoints(trip.id)), maxPoints = 160)
                    .map { LatLon(it.latitude, it.longitude) }
            }
        }.also { routePreviews[trip.id] = it }

    /**
     * Opens the "Add trip" sheet: blank, or [trip] to edit one typed in earlier. A new one
     * goes to the shown car, else the active one, and starts as someone else's drive since
     * that's when the phone misses one.
     */
    fun openManualTrip(trip: Trip? = null) {
        if (trip != null) {
            _tripDraft.value = trip
            return
        }
        viewModelScope.launch {
            val carId = viewedCarId.value ?: carRepository.activeCarId()
            _tripDraft.value = Trip(
                startTime = System.currentTimeMillis() - 60 * 60_000L,
                isMine = false,
                carId = carId,
                isManual = true,
            )
        }
    }

    fun closeManualTrip() {
        _tripDraft.value = null
    }

    fun saveManualTrip(form: ManualTrips.Form) {
        val existing = _tripDraft.value?.takeIf { it.id != 0L }
        _tripDraft.value = null
        val trip = ManualTrips.toTrip(form, existing)
        routePreviews.remove(trip.id)
        viewModelScope.launch { repository.saveManualTrip(trip) }
    }

    /** Places matching what's typed, nearest the last drive first; null when the search couldn't be done. */
    suspend fun searchPlaces(query: String): List<Place>? {
        if (searchBias == null) {
            searchBias = finishedTrips.first().firstOrNull { !it.isManual }?.let { last ->
                repository.lastPoint(last.id)?.let { Place("", null, it.latitude, it.longitude) }
            }
        }
        return PlaceSearch.search(query, near = searchBias)
    }

    suspend fun planRoute(from: Place, to: Place): PlannedRoute? = Routing.route(from, to)

    /** Fill-ups the app spotted on this drive's stops. */
    fun fuelUpsForTrip(tripId: Long): Flow<List<FuelUp>> =
        fuelRepository.observeAll().map { all -> all.filter { it.tripId == tripId } }

    /** Moves a drive to Recently deleted, e.g. one recorded on a bus. It can be brought back for 30 days. */
    fun moveToBin(tripId: Long) {
        DriverCheck.dismiss(app, tripId)
        if (_openTripId.value == tripId) _openTripId.value = null
        viewModelScope.launch {
            repository.moveToBin(tripId, System.currentTimeMillis())
            _binnedEvents.send(Binned.Drive(tripId))
        }
    }

    fun restoreTrip(tripId: Long) {
        viewModelScope.launch { repository.restore(tripId) }
    }

    /** Removes a drive and its route for good. */
    fun deleteTripForever(tripId: Long) {
        routePreviews.remove(tripId)
        viewModelScope.launch { repository.deleteTrip(tripId) }
    }

    /** Moves a fill-up to Recently deleted. It can be brought back for 30 days. */
    fun moveFuelUpToBin(id: Long) {
        if (_fuelDraft.value?.id == id) _fuelDraft.value = null
        viewModelScope.launch {
            fuelRepository.moveToBin(id, System.currentTimeMillis())
            _binnedEvents.send(Binned.FillUp(id))
        }
    }

    fun restoreFuelUp(id: Long) {
        viewModelScope.launch { fuelRepository.restore(id) }
    }

    /** Removes a fill-up for good. */
    fun deleteFuelUpForever(id: Long) {
        viewModelScope.launch { fuelRepository.delete(id) }
    }

    /** Brings back whatever the "Undo" message was about. */
    fun undo(binned: Binned) = when (binned) {
        is Binned.Drive -> restoreTrip(binned.tripId)
        is Binned.FillUp -> restoreFuelUp(binned.fuelUpId)
    }

    /** Deletes every drive and fill-up in Recently deleted for good. */
    fun emptyBin() {
        binnedTrips.value.forEach { routePreviews.remove(it.id) }
        viewModelScope.launch {
            repository.emptyBin()
            fuelRepository.emptyBin()
        }
    }

    private fun purgeBin() {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            repository.purgeExpired(now)
            fuelRepository.purgeExpired(now)
        }
    }

    fun openDay(date: LocalDate) {
        _openDay.value = date
    }

    /** Steps the open day back or forward, never past today. */
    fun shiftDay(days: Long) {
        val date = _openDay.value ?: return
        _openDay.value = date.plusDays(days).coerceAtMost(LocalDate.now())
    }

    fun closeDay() {
        _openDay.value = null
    }

    fun openFuelHistory() {
        _fuelHistoryOpen.value = true
    }

    /** Live pump prices from the Régie de l'énergie, refreshed each time the app comes to the front. */
    private val gasPriceRepository = GasPriceRepository.get(application)
    val gasPrices: StateFlow<GasPricesState> = gasPriceRepository.state

    fun refreshGasPrices(force: Boolean = false) {
        viewModelScope.launch { gasPriceRepository.refresh(force) }
    }

    private val _gasPricesOpen = MutableStateFlow(false)
    val gasPricesOpen: StateFlow<Boolean> = _gasPricesOpen.asStateFlow()

    /** Whether the gas prices page opens on its map rather than its list. */
    private val _gasPricesOnMap = MutableStateFlow(false)
    val gasPricesOnMap: StateFlow<Boolean> = _gasPricesOnMap.asStateFlow()

    fun openGasPrices(onMap: Boolean = false) {
        _gasPricesOnMap.value = onMap
        _gasPricesOpen.value = true
    }

    fun showGasPricesOnMap(onMap: Boolean) {
        _gasPricesOnMap.value = onMap
    }

    fun closeGasPrices() {
        _gasPricesOpen.value = false
    }

    fun closeFuelHistory() {
        _fuelHistoryOpen.value = false
    }

    fun openHistory() {
        _historyOpen.value = true
    }

    fun closeHistory() {
        _historyOpen.value = false
    }

    fun openBin() {
        purgeBin()
        _binOpen.value = true
    }

    fun closeBin() {
        _binOpen.value = false
    }

    /**
     * Opens the fill-up form: blank for now, or [draft] from a gas station notification or an existing fill-up.
     * A new fill-up goes to the drive's car when it came from a drive, else the shown car, else the active one.
     */
    fun openFuelUp(draft: FuelUp? = null) {
        val base = draft ?: FuelUp(time = System.currentTimeMillis(), litres = 0.0, pricePerLitre = 0.0)
        if (base.carId != null) {
            _fuelDraft.value = base
            return
        }
        viewModelScope.launch {
            val carId = base.tripId?.let { repository.trip(it)?.carId }
                ?: viewedCarId.value
                ?: carRepository.activeCarId()
            _fuelDraft.value = base.copy(carId = carId)
        }
    }

    fun closeFuelUp() {
        _fuelDraft.value = null
    }

    fun saveFuelUp(fuelUp: FuelUp) {
        _fuelDraft.value = null
        viewModelScope.launch { fuelRepository.save(fuelUp) }
    }

    /** Shows one car on the drives and fuel screens, or all cars together when [carId] is null. */
    fun viewCar(carId: Long?) {
        TrackingPrefs.setViewedCarId(app, carId)
        _viewedCarPick.value = carId
    }

    /** Picks the car new drives go to. A drive being recorded right now moves to it too. */
    fun setActiveCar(carId: Long) {
        TrackingPrefs.setActiveCarId(app, carId)
        _activeCarPick.value = carId
        DriveState.activeTripId.value?.let { tripId -> viewModelScope.launch { repository.setCar(tripId, carId) } }
    }

    fun setTripCar(tripId: Long, carId: Long) {
        viewModelScope.launch { repository.setCar(tripId, carId) }
    }

    fun addCar(name: String) {
        viewModelScope.launch { carRepository.add(name.trim()) }
    }

    fun renameCar(carId: Long, name: String) {
        viewModelScope.launch { carRepository.rename(carId, name.trim()) }
    }

    /** Deletes a car, moving its drives and fill-ups to [moveToCarId], or deleting them too when null. */
    fun deleteCar(carId: Long, moveToCarId: Long?) {
        viewModelScope.launch {
            carRepository.delete(carId, moveToCarId)
            _activeCarPick.value = TrackingPrefs.activeCarId(app)
        }
    }

    fun openCars() {
        _carsOpen.value = true
    }

    fun closeCars() {
        _carsOpen.value = false
    }

    fun openSettings() {
        _settingsOpen.value = true
    }

    fun closeSettings() {
        _settingsOpen.value = false
    }

    fun setThemeMode(mode: ThemeMode) {
        AppearancePrefs.setThemeMode(app, mode)
        _themeMode.value = mode
    }

    fun setWallpaperColors(on: Boolean) {
        AppearancePrefs.setWallpaperColors(app, on)
        _wallpaperColors.value = on
    }

    fun openAppearance(section: Int = 0) {
        _appearanceSection.value = section
        _appearanceOpen.value = true
    }

    fun showAppearanceSection(section: Int) {
        _appearanceSection.value = section
    }

    fun closeAppearance() {
        _appearanceOpen.value = false
    }

    fun updateAppearance(change: (Appearance) -> Appearance) {
        val next = change(_appearance.value)
        _appearance.value = next
        AppearancePrefs.setAppearance(app, next)
    }

    fun setCountUp(on: Boolean) {
        AppearancePrefs.setCountUp(app, on)
        _countUp.value = on
    }

    fun setStationSpotting(enabled: Boolean) {
        TrackingPrefs.setStationSpottingEnabled(app, enabled)
        _stationSpotting.value = enabled
    }

    fun loadPairedDevices() {
        _pairedDevices.value = CarBluetoothDevices.paired(app)
    }

    /** Picks or unpicks a car's Bluetooth. A newly picked one goes to the car new drives go to. */
    fun setCarDevicePicked(address: String, picked: Boolean) {
        val now = _pickedCarDevices.value.toMutableMap()
        if (picked) now[address] = now[address] ?: activeCar.value?.id else now.remove(address)
        savePickedCarDevices(now)
    }

    fun setCarDeviceCar(address: String, carId: Long) {
        if (address !in _pickedCarDevices.value) return
        savePickedCarDevices(_pickedCarDevices.value + (address to carId))
    }

    private fun savePickedCarDevices(picked: Map<String, Long?>) {
        CarBluetoothDevices.setPicked(app, picked)
        _pickedCarDevices.value = picked
    }

    fun setCarBluetooth(enabled: Boolean) {
        TrackingPrefs.setCarBluetoothEnabled(app, enabled)
        _carBluetooth.value = enabled
    }

    private fun currentWeekStart() = WeeklySummary.weekStartOf(LocalDate.now())

    fun startDrive() = DriveTrackingService.startManually(app)

    fun endDrive() = DriveTrackingService.stopManually(app)
}
