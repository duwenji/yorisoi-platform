package io.github.duwenji.yorisoi.kit.walk.ui

import io.github.duwenji.yorisoi.kit.walk.app.WalkProfile
import io.github.duwenji.yorisoi.kit.walk.R
import io.github.duwenji.yorisoi.kit.channel.remote.RegionalChannel
import io.github.duwenji.yorisoi.kit.channel.remote.ChannelPlace
import io.github.duwenji.yorisoi.kit.walk.material.BitmapContent
import io.github.duwenji.yorisoi.kit.llm.RelayQuota
import io.github.duwenji.yorisoi.kit.geo.map.FacilityItem
import io.github.duwenji.yorisoi.kit.geo.map.MapTiles
import io.github.duwenji.yorisoi.kit.geo.map.RouteKeeper
import io.github.duwenji.yorisoi.kit.geo.map.RouteTarget
import io.github.duwenji.yorisoi.kit.geo.map.CandidateMark
import io.github.duwenji.yorisoi.kit.geo.RequestState
import io.github.duwenji.yorisoi.kit.geo.map.WordsEntry
import io.github.duwenji.yorisoi.kit.geo.map.Heard
import io.github.duwenji.yorisoi.core.text.Languages
import io.github.duwenji.yorisoi.kit.ui.AppLocales
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import io.github.duwenji.yorisoi.kit.requests.RequestKind
import io.github.duwenji.yorisoi.kit.geo.map.RouteToSpot
import io.github.duwenji.yorisoi.kit.geo.map.SpotItem
import android.annotation.SuppressLint
import android.app.Application
import android.graphics.Bitmap
import android.location.Location
import android.location.LocationManager
import android.util.Log
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.duwenji.yorisoi.kit.walk.app.WalkApplication
import io.github.duwenji.yorisoi.kit.walk.companion.LiveWalk
import io.github.duwenji.yorisoi.kit.walk.companion.PlanSuggestions
import io.github.duwenji.yorisoi.kit.walk.companion.SpotCandidate
import io.github.duwenji.yorisoi.kit.walk.companion.Transport
import io.github.duwenji.yorisoi.kit.walk.companion.Utterance
import io.github.duwenji.yorisoi.kit.walk.companion.WalkPlan
import io.github.duwenji.yorisoi.kit.geo.Facility
import io.github.duwenji.yorisoi.kit.geo.map.GoogleMapsException
import io.github.duwenji.yorisoi.kit.geo.map.OsmTilesException
import io.github.duwenji.yorisoi.kit.geo.FacilityKind
import io.github.duwenji.yorisoi.kit.geo.Poi
import io.github.duwenji.yorisoi.kit.geo.LatLon
import io.github.duwenji.yorisoi.kit.walk.history.WalkTrack
import io.github.duwenji.yorisoi.core.format.material.BuiltInProducers
import io.github.duwenji.yorisoi.kit.channel.material.Content
import io.github.duwenji.yorisoi.kit.channel.material.Credit
import io.github.duwenji.yorisoi.kit.walk.material.CueDetail
import io.github.duwenji.yorisoi.kit.walk.material.Pace
import io.github.duwenji.yorisoi.kit.channel.material.MaterialResult
import io.github.duwenji.yorisoi.kit.walk.material.creditLine
import io.github.duwenji.yorisoi.kit.mood.Mood
import io.github.duwenji.yorisoi.kit.walk.settings.GuideSettings
import io.github.duwenji.yorisoi.kit.geo.map.MapStyle
import io.github.duwenji.yorisoi.kit.channel.Station
import io.github.duwenji.yorisoi.kit.channel.remote.ChannelNotice
import io.github.duwenji.yorisoi.kit.walk.service.WalkService
import android.os.Looper
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

sealed interface GuideState {
    /** Not written yet: only when the user asks to hear or read it, since it may cost an AI call. */
    data object NotAsked : GuideState
    data object Loading : GuideState
    /**
     * [credit]: who wrote it, and whose texts the AI wrote it from when it used any (API-MATERIALS `basedOn`).
     * [byAi]: the AI wrote it, so the user is told it may be wrong (platform AI-ROLES H-15).
     */
    data class Ready(val text: String, val credit: String? = null, val byAi: Boolean = false) : GuideState
    data class Failed(val message: String) : GuideState
}

sealed interface PhotoState {
    /** No photo for this spot, or photos are turned off. */
    data object None : PhotoState
    data object Loading : PhotoState
    /** There is one, but the user only downloads photos on Wi-Fi. */
    data object WaitingForWifi : PhotoState
    /** [image] with the credit its license asks to be shown next to it. */
    data class Ready(val image: Bitmap, val credit: Credit?) : PhotoState
}

/** What the map shows; [notice] says why it fell back to the GSI map, if it did. */
data class MapState(val tiles: MapTiles, val notice: String? = null)

data class SelectedSpot(val item: SpotItem, val guide: GuideState, val photo: PhotoState = PhotoState.None)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as WalkApplication

    val location: StateFlow<Location?> = app.spots.location
    val walking: StateFlow<Boolean> = WalkService.walking
    val settings: StateFlow<GuideSettings> = app.settings.settings
    /** The operator's AI: today's calls as the relay last reported them (API-AI-RELAY R-11). */
    val relayQuota: StateFlow<RelayQuota?> = app.relay?.quota ?: MutableStateFlow(null)

    val mood: StateFlow<Mood> = app.mood.mood

    val station: StateFlow<Station> = app.stations.current
    val stations: StateFlow<List<Station>> = app.stations.list

    /** Things to tell the user about third-party channels (withdrawn, publisher's key moved, list expired). */
    val channelNotices: StateFlow<List<ChannelNotice>> = app.channels.notices

    /** Saved at once: mid-walk, the walk service picks the switch up and the new channel says hello. */
    /** The regional channels where the user is (platform REQ-REGIONAL-CHANNELS F-4). */
    val regional: StateFlow<List<RegionalChannel>> = app.regional

    /** Where each listed channel stands from the user (platform REQ-REGIONAL-CHANNELS F-17). */
    val places: StateFlow<Map<String, ChannelPlace>> = app.places

    fun chooseStation(id: String) = app.settings.save(app.settings.settings.value.copy(stationId = id))

    /** The map's north-up / heading-up button; kept for the next time the app opens. */
    fun setMapHeadingUp(on: Boolean) = app.settings.setMapHeadingUp(on)

    val liveWalk: StateFlow<LiveWalk?> = app.feed.live
    val companionLines: StateFlow<List<Utterance>> = app.feed.lines
    val track: StateFlow<WalkTrack> = app.feed.track

    /** What a channel's cue holds, opened by a tap on its card or notification; null when closed. */
    val openedCue: StateFlow<CueDetail?> = app.feed.opened
    fun openCue(detail: CueDetail) = app.feed.open(detail)
    fun openCue(id: String) = app.feed.open(id)
    fun closeCue() = app.feed.close()

    /**
     * Whether the user is walking now: the full screen isn't shown then (API-CHANNEL-PACKAGE「見せ方」).
     * Outside a walk the location is looked up only once, so while this is watched (a cue's
     * sheet or full screen is open) it asks for its own updates.
     */
    @SuppressLint("MissingPermission") // The sheet opens only after the permission is granted.
    val moving: StateFlow<Boolean> = combine(locationUpdates(), ticker(MOVING_CHECK_MS)) { l, _ ->
        // Checked again now and then: a location that stops coming says nothing of walking.
        l != null && Pace.walking(l.speed.takeIf { l.hasSpeed() }, System.currentTimeMillis() - l.time)
    }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val spots: StateFlow<List<SpotItem>> = combine(
        app.spots.spots, app.spots.location, app.history.walks,
    ) { spots, loc, walks ->
        spots.map { poi ->
            SpotItem(
                poi,
                loc?.let { l -> poi.distanceFrom(l).toInt() },
                visitCount = walks.count { w -> w.visits.any { it.matches(poi) } },
            )
        }
            .sortedBy { it.distanceM ?: Int.MAX_VALUE }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _planDraft = MutableStateFlow(WalkPlan())
    val planDraft: StateFlow<WalkPlan> = _planDraft.asStateFlow()

    /** Whether anything was chosen for a walk since the app opened: then the last walk's choices no longer count. */
    private var planTouched = false

    init {
        // Chosen as before the last walk, to begin with (platform RIDING R-11).
        viewModelScope.launch {
            val last = withContext(Dispatchers.IO) { runCatching { app.lastWalkPlan.load() }.getOrNull() }
            if (last != null) {
                beginWith(last)
            } else {
                // Before any was kept: as the last walk's record says; the history is read after the app opens.
                app.history.walks.collect { walks -> walks.firstOrNull()?.let { beginWith(it.plan) } }
            }
        }
    }

    private fun beginWith(last: WalkPlan) {
        if (!planTouched) _planDraft.value = last.forNext().let { if (app.profile.transports) it else it.copy(transport = Transport.WALK) }
    }

    val suggestions: StateFlow<List<SpotCandidate>> = combine(spots, planDraft) { nearby, plan ->
        PlanSuggestions.recommend(
            nearby.mapNotNull { item ->
                item.distanceM?.let { SpotCandidate(item.poi, it.toFloat(), visitedBefore = false) }
            },
            plan.themeCategory,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Whether the plan offers how the user goes about the walk (platform RIDING R-11). */
    val transports: Boolean get() = app.profile.transports

    val profile: WalkProfile get() = app.profile

    fun updatePlan(transform: (WalkPlan) -> WalkPlan) {
        planTouched = true
        _planDraft.update(transform)
    }

    /** A walk started with the draft: the next begins with the same choices. */
    fun planStarted() {
        updatePlan(WalkPlan::forNext)
        val next = _planDraft.value
        // Not kept, only the next walk's choices start over.
        app.appScope.launch(Dispatchers.IO) { runCatching { app.lastWalkPlan.save(next) }.onFailure { Log.w(TAG, "Could not keep the walk's choices", it) } }
    }

    val facilities: StateFlow<List<FacilityItem>> = combine(app.spots.facilities, app.spots.location) { list, loc ->
        list.map { FacilityItem(it, loc?.let { l -> it.distanceFrom(l).toInt() }) }
            .sortedBy { it.distanceM ?: Int.MAX_VALUE }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The closest of each kind, in [FacilityKind] order. */
    val nearestFacilities: StateFlow<List<FacilityItem>> = facilities.map { list ->
        FacilityKind.entries.mapNotNull { kind -> list.firstOrNull { it.facility.kind == kind } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** A facility the user picked from the nearest list; the map pans to it. */
    private val _focus = MutableStateFlow<Facility?>(null)
    val focus: StateFlow<Facility?> = _focus.asStateFlow()

    fun focus(facility: Facility) {
        _focus.value = facility
    }

    /** Bumped by [refresh], so a Google or OpenStreetMap map that failed to connect is tried again. */
    private val mapRetry = MutableStateFlow(0)
    /** OpenStreetMap tiles kept failing on the map; cleared by [refresh]. */
    private val osmFailed = MutableStateFlow(false)

    // Declared before [map]: its eager collection runs resolveMap() during construction.
    private val _googleCopyright = MutableStateFlow<String?>(null)
    /** Google's attribution for the area on screen; must be shown while Google tiles are. */
    val googleCopyright: StateFlow<String?> = _googleCopyright.asStateFlow()
    private var copyrightJob: Job? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    val map: StateFlow<MapState> = combine(settings, mapRetry, osmFailed) { s, _, failed -> Triple(s.mapStyle, s.googleMapsApiKey.trim(), failed) }
        .mapLatest { (style, key, failed) -> resolveMap(style, key, failed) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, MapState(MapTiles.Gsi(MapStyle.GSI_PALE)))

    private suspend fun resolveMap(style: MapStyle, apiKey: String, osmFailed: Boolean): MapState {
        _googleCopyright.value = null
        val fallback = MapTiles.Gsi(MapStyle.GSI_PALE)
        if (style == MapStyle.OSM_STANDARD) return resolveOsm(fallback, osmFailed)
        val type = style.google ?: return MapState(MapTiles.Gsi(style))
        if (apiKey.isEmpty()) return MapState(fallback, app.texts.getString(R.string.map_google_no_key))
        return try {
            MapState(MapTiles.Google(style, type, apiKey, app.googleTiles.session(apiKey, type)))
        } catch (e: CancellationException) {
            throw e
        } catch (e: GoogleMapsException) {
            MapState(fallback, app.texts.getString(R.string.map_google_error, e.message))
        } catch (e: Exception) {
            Log.w(TAG, "Map Tiles API session failed", e)
            MapState(fallback, app.texts.getString(R.string.map_google_offline))
        }
    }

    /** OpenStreetMap's server may refuse or drop the app at any time (no SLA); the GSI map stands in. */
    private suspend fun resolveOsm(fallback: MapTiles, failed: Boolean): MapState {
        if (failed) return MapState(fallback, app.texts.getString(R.string.map_osm_lost, app.texts.getString(R.string.map_osm_retry)))
        return try {
            app.osmTiles.check()
            MapState(MapTiles.Osm)
        } catch (e: CancellationException) {
            throw e
        } catch (e: OsmTilesException) {
            MapState(fallback, app.texts.getString(R.string.map_osm_error, e.message, app.texts.getString(R.string.map_osm_retry)))
        } catch (e: Exception) {
            Log.w(TAG, "OpenStreetMap tile check failed", e)
            MapState(fallback, app.texts.getString(R.string.map_osm_offline, app.texts.getString(R.string.map_osm_retry)))
        }
    }

    /** The map's OpenStreetMap tiles keep failing to download; switches to the GSI map. */
    fun onMapTilesFailed() {
        if (map.value.tiles == MapTiles.Osm) osmFailed.value = true
    }

    /** The map settled on a new area; fetches the attribution for it when Google tiles are shown. */
    fun onMapViewport(zoom: Int, north: Double, south: Double, east: Double, west: Double) {
        val tiles = map.value.tiles as? MapTiles.Google ?: return
        copyrightJob?.cancel()
        copyrightJob = viewModelScope.launch {
            try {
                val text = app.googleTiles.copyright(tiles.apiKey, tiles.session, zoom, north, south, east, west)
                if (map.value.tiles == tiles) _googleCopyright.value = text
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Map Tiles API viewport info failed", e)
            }
        }
    }

    /**
     * The way on the map: to the spot the walk introduced last or the one the user tapped, or to
     * a facility the user tapped, which stays until cleared or reached.
     */
    private val routes = RouteKeeper(
        viewModelScope,
        app.spots.location.map { loc -> loc?.let { LatLon(it.latitude, it.longitude) } },
        lookup = app.routes::walk,
        onLookupFailed = { Log.w(TAG, "Route lookup failed; drawing a straight line", it) },
        // The way to a place picked is said as it goes (platform REQ-REQUESTS 段 3, D-13).
        onDestination = app::onDestination,
    )
    val route: StateFlow<RouteToSpot?> = routes.route

    /** The way on the map, for the walk's talk to keep to (platform REQ-REQUESTS F-38). */
    private val routeNow: () -> RouteToSpot? = { routes.route.value }

    override fun onCleared() {
        if (app.destinationRoute === routeNow) app.destinationRoute = null
        super.onCleared()
    }

    init {
        app.destinationRoute = routeNow
        viewModelScope.launch {
            app.feed.guiding.filterNotNull().distinctUntilChanged().collect { routes.suggest(RouteTarget.of(it)) }
        }
    }

    fun clearRoute() {
        routes.clear()
    }

    /** The way to a facility tapped on the map or in the nearest list. */
    fun routeTo(facility: Facility) {
        routes.show(RouteTarget.of(facility))
    }

    /** The kinds of request the screen offers (platform REQ-REQUESTS F-2). */
    val requestKinds: List<RequestKind> = app.profile.requestKinds

    /** Where the user's request stands (F-10). */
    val request: StateFlow<RequestState> = app.requests.state

    /** The candidates of the request, numbered on the map (F-9). */
    val candidates: StateFlow<List<CandidateMark>> = app.requests.state.map { state ->
        val found = state as? RequestState.Found ?: return@map emptyList()
        found.candidates.map { c ->
            CandidateMark(c.place.id, c.number, c.place.lat, c.place.lon, c.place.name ?: c.place.label?.text ?: found.request.kind.label)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Asks for places of [kind] with a button (F-2). */
    fun ask(kind: RequestKind) {
        app.requests.ask(kind)
    }

    /**
     * Whether the user's own words can be asked now (段 2, F-16, D-11), read when the kinds are opened: not without an
     * AI or a network, and said to be used up once today's calls are.
     */
    fun wordsEntry(): WordsEntry {
        val gateway = app.guides.gateway
        if (!app.requests.takesWords || !gateway.isConfigured || !online()) return WordsEntry.HIDDEN
        return if (gateway.limitReached()) WordsEntry.USED_UP else WordsEntry.OPEN
    }

    /** Asks in the user's own words, typed or said (F-12, F-13). */
    fun askWords(words: String, entry: String) {
        app.requests.askWords(words, entry)
    }

    /** What the user says, written out on the device in the app's language (D-8, F-15); null where the device can't. */
    val listen: (suspend () -> Heard)? = app.local.recognizer.takeIf { it.available }?.let { r ->
        { r.hear(AppLocales.voiceLocale(Languages.current)) }
    }

    private fun online(): Boolean {
        val cm = app.getSystemService(ConnectivityManager::class.java) ?: return true
        return cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }

    /** The way to the candidate tapped on the map, kept until reached or cleared (F-19, F-20). */
    fun routeTo(mark: CandidateMark) {
        val found = app.requests.state.value as? RequestState.Found ?: return
        found.candidates.firstOrNull { it.place.id == mark.id }?.let(app.requests::chose)
        routes.show(RouteTarget(mark.id, mark.title, mark.lat, mark.lon, picked = true))
    }

    /** Takes the candidates off the map (F-10). */
    fun clearRequest() {
        // The way to a candidate goes with the candidates (F-20); one to a facility stays.
        val led = route.value?.target
        val shown = (app.requests.state.value as? RequestState.Found)?.candidates.orEmpty()
        if (led != null && led.picked && led.facility == null && shown.any { it.place.id == led.id }) routes.clear()
        app.requests.clear()
        // Its lines, not said yet on the walk, aren't said after the candidates are gone.
        app.dropRequestLines()
    }

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /** The spot the user picked on the map or in the list: shown on a card, highlighted on the map. */
    private val _selected = MutableStateFlow<SelectedSpot?>(null)
    val selected: StateFlow<SelectedSpot?> = _selected.asStateFlow()

    /** Whether the selected spot's guide is open in full. */
    private val _guideOpen = MutableStateFlow(false)
    val guideOpen: StateFlow<Boolean> = _guideOpen.asStateFlow()

    /** The guide being written for the selected spot, by its id; kept so asking twice asks once. */
    private var guide: Pair<String, Deferred<GuideState>>? = null

    /** The device's location setting is off, so no position can be had even with the permission. */
    private val _locationOff = MutableStateFlow(false)
    val locationOff: StateFlow<Boolean> = _locationOff.asStateFlow()

    private fun isLocationEnabled(): Boolean =
        app.getSystemService(LocationManager::class.java)?.let(LocationManagerCompat::isLocationEnabled) ?: false

    /** Searches again if the user has just turned the location setting on (e.g. back from Settings). */
    fun recheckLocationSetting() {
        if (_locationOff.value && isLocationEnabled()) refresh()
    }

    @SuppressLint("MissingPermission") // Called only after the permission is granted.
    fun refresh() {
        if (map.value.notice != null) {
            osmFailed.value = false
            mapRetry.update { it + 1 }
        }
        if (_loading.value) return
        _locationOff.value = !isLocationEnabled()
        if (_locationOff.value) {
            _error.value = null
            return
        }
        viewModelScope.launch {
            _loading.value = true
            _error.value = null
            try {
                val fused = LocationServices.getFusedLocationProviderClient(app)
                val loc = fused.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).await()
                    ?: fused.lastLocation.await()
                if (loc == null) {
                    _error.value = app.texts.getString(R.string.no_location)
                } else {
                    app.spots.onLocation(loc, forceRefresh = true)
                    if (app.spots.spots.value.isEmpty()) _error.value = app.texts.getString(R.string.no_spots)
                }
            } catch (e: Exception) {
                _error.value = app.texts.getString(R.string.spot_search_failed, e.message)
            } finally {
                _loading.value = false
            }
        }
    }

    fun select(item: SpotItem) {
        routes.show(RouteTarget.of(item.poi))
        // The same spot again keeps the guide already written for it.
        if (_selected.value?.item?.poi?.id == item.poi.id) return
        _guideOpen.value = false
        guide = null
        _selected.value = SelectedSpot(item, GuideState.NotAsked)
    }

    /** Reads the selected spot's guide aloud, writing it first if need be. */
    fun listen() {
        val item = _selected.value?.item ?: return
        viewModelScope.launch {
            val state = guideFor(item).await()
            if (state is GuideState.Ready && _selected.value?.item?.poi?.id == item.poi.id) speak(item.poi, state.text)
        }
    }

    /**
     * Opens the selected spot's guide in full, writing it first if need be. The photo is looked
     * up here, not on the card: its license asks for the credit beside it, which the sheet has room for.
     */
    fun readGuide() {
        val spot = _selected.value ?: return
        val item = spot.item
        guideFor(item)
        _guideOpen.value = true
        if (spot.photo != PhotoState.None) return
        val photo = initialPhotoState(item.poi)
        updateSelected(item) { it.copy(photo = photo) }
        if (photo == PhotoState.Loading) {
            viewModelScope.launch {
                val found = app.narration.sheetPhoto(item.poi)
                updateSelected(item) { it.copy(photo = photoState(found) ?: PhotoState.None) }
            }
        }
    }

    fun closeGuide() {
        _guideOpen.value = false
        app.speaker.stop()
    }

    /** Written once per selection; asked again after it failed. */
    private fun guideFor(item: SpotItem): Deferred<GuideState> {
        guide?.takeIf { it.first == item.poi.id && _selected.value?.guide !is GuideState.Failed }?.let { return it.second }
        updateSelected(item) { it.copy(guide = GuideState.Loading) }
        val job = viewModelScope.async {
            val state = when (val result = app.narration.sheetGuide(item.poi, item.distanceM)) {
                is MaterialResult.Ready -> GuideState.Ready(
                    (result.material.content as Content.Text).text,
                    creditLine(result.material),
                    byAi = result.material.producer == BuiltInProducers.AI_GUIDE.id,
                )
                is MaterialResult.Unavailable -> GuideState.Failed(app.texts.getString(R.string.guide_failed_detail, result.detail))
                MaterialResult.None -> GuideState.Failed(app.texts.getString(R.string.guide_failed))
            }
            updateSelected(item) { it.copy(guide = state) }
            state
        }
        guide = item.poi.id to job
        return job
    }

    /** Known without fetching: no photo, or waiting for Wi-Fi; otherwise it's worth loading. */
    private fun initialPhotoState(poi: Poi): PhotoState =
        app.narration.peekSheetPhoto(poi)?.let(::photoState) ?: PhotoState.Loading

    private fun photoState(result: MaterialResult): PhotoState? = when (result) {
        is MaterialResult.Ready -> (result.material.content as? BitmapContent)?.let { PhotoState.Ready(it.bitmap, result.material.credit) }
        is MaterialResult.Unavailable -> if (result.reason == MaterialResult.Reason.METERED) PhotoState.WaitingForWifi else PhotoState.None
        MaterialResult.None -> PhotoState.None
    }

    /** Ignores results for a spot the user has already moved on from. */
    private fun updateSelected(item: SpotItem, change: (SelectedSpot) -> SelectedSpot) =
        _selected.update { current -> if (current?.item?.poi?.id == item.poi.id) change(current) else current }

    fun dismiss() {
        _selected.value = null
        _guideOpen.value = false
        guide = null
        app.speaker.stop()
    }

    /** Whether something is being read aloud: the companion, a guide or a replay. */
    val speaking: StateFlow<Boolean> = app.speaker.speaking

    /** Closes the look back on the last walk; the next walk starts its own lines anyway. */
    fun dismissReview() = app.feed.clearLines()

    /** Reads one of the companion's lines again. */
    fun replay(line: Utterance) {
        app.speaker.stop()
        app.speaker.speak(line.text)
    }

    fun speak(poi: Poi, text: String) {
        app.speaker.stop()
        app.speaker.speak("${poi.name}。$text")
    }

    fun stopSpeaking() = app.speaker.stop()

    /** The phone cannot read Japanese aloud, so it would read the guide in another language. */
    val voiceMissing: StateFlow<Boolean> = app.speaker.voiceMissing

    /** The phone's voice doesn't answer; [recheckVoice] tries it once more (platform REQ-LANGUAGES F-35). */
    val voiceStuck: StateFlow<Boolean> = app.speaker.voiceStuck

    /** Back from the voice settings, the Japanese voice may be there now. */
    fun recheckVoice() = app.speaker.recheck()

    @SuppressLint("MissingPermission")
    private fun locationUpdates() = callbackFlow<Location?> {
        trySend(null)
        val fused = LocationServices.getFusedLocationProviderClient(app)
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let { trySend(it) }
            }
        }
        try {
            fused.requestLocationUpdates(LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, MOVING_CHECK_MS / 5).build(), callback, Looper.getMainLooper())
        } catch (e: SecurityException) {
            Log.w(TAG, "No location for the walking check", e)
        }
        awaitClose { fused.removeLocationUpdates(callback) }
    }

    private companion object {
        const val TAG = "MainViewModel"
        const val MOVING_CHECK_MS = 10_000L

        fun ticker(periodMs: Long) = flow {
            while (true) {
                emit(Unit)
                delay(periodMs)
            }
        }
    }
}
