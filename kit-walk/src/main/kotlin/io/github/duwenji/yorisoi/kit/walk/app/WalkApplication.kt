package io.github.duwenji.yorisoi.kit.walk.app


import io.github.duwenji.yorisoi.kit.walk.R

import io.github.duwenji.yorisoi.core.prompt.CommonPrompts
import android.content.Context
import java.util.concurrent.ConcurrentHashMap
import io.github.duwenji.yorisoi.kit.ui.AppLocales
import io.github.duwenji.yorisoi.kit.ui.AppLanguageSetting
import io.github.duwenji.yorisoi.core.text.Languages
import io.github.duwenji.yorisoi.core.text.AppLanguage
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.StateFlow
import io.github.duwenji.yorisoi.kit.channel.remote.RegionalNotices
import io.github.duwenji.yorisoi.kit.channel.remote.RegionalNoticeStore
import io.github.duwenji.yorisoi.kit.channel.remote.RegionalChannels
import io.github.duwenji.yorisoi.kit.channel.remote.RegionalChannel
import io.github.duwenji.yorisoi.kit.channel.remote.ChannelPlace
import io.github.duwenji.yorisoi.kit.billing.PlusPlan
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.net.ConnectivityManager
import android.util.Log
import io.github.duwenji.yorisoi.core.format.CueEvent
import io.github.duwenji.yorisoi.core.format.Slot
import io.github.duwenji.yorisoi.core.format.material.Regions
import io.github.duwenji.yorisoi.core.prompt.PromptTemplates
import io.github.duwenji.yorisoi.kit.agent.Trigger
import io.github.duwenji.yorisoi.kit.agent.tools.ResearchPolicy
import io.github.duwenji.yorisoi.kit.calendar.Koyomi
import io.github.duwenji.yorisoi.kit.channel.Station
import io.github.duwenji.yorisoi.kit.channel.StationRepository
import io.github.duwenji.yorisoi.kit.channel.material.CueFinder
import io.github.duwenji.yorisoi.kit.channel.material.CuePresenter
import io.github.duwenji.yorisoi.kit.channel.material.FileCueMemory
import io.github.duwenji.yorisoi.kit.channel.material.MaterialContext
import io.github.duwenji.yorisoi.kit.channel.material.Producers
import io.github.duwenji.yorisoi.kit.channel.material.Subject
import io.github.duwenji.yorisoi.kit.channel.remote.ChannelSync
import io.github.duwenji.yorisoi.kit.channel.remote.OkHttpProviderHttp
import io.github.duwenji.yorisoi.kit.channel.remote.BuiltInList
import io.github.duwenji.yorisoi.kit.channel.remote.ThirdPartyChannels
import io.github.duwenji.yorisoi.kit.channel.remote.TinkEd25519
import io.github.duwenji.yorisoi.kit.companion.SessionRecorder
import io.github.duwenji.yorisoi.kit.geo.FrequentWay
import io.github.duwenji.yorisoi.kit.geo.FrequentWayFinder
import io.github.duwenji.yorisoi.kit.geo.FrequentWayStore
import io.github.duwenji.yorisoi.kit.geo.LatLon
import io.github.duwenji.yorisoi.kit.geo.OverpassClient
import io.github.duwenji.yorisoi.kit.geo.RequestDesk
import io.github.duwenji.yorisoi.kit.geo.SpotReferences
import io.github.duwenji.yorisoi.kit.requests.Mover
import io.github.duwenji.yorisoi.kit.geo.map.DestinationEvent
import io.github.duwenji.yorisoi.kit.geo.map.DestinationFocus
import io.github.duwenji.yorisoi.kit.geo.map.RouteToSpot
import io.github.duwenji.yorisoi.kit.geo.map.DestinationSubject
import io.github.duwenji.yorisoi.kit.geo.map.DestinationTalk
import io.github.duwenji.yorisoi.kit.requests.DestinationFacts
import io.github.duwenji.yorisoi.kit.geo.RequestState
import io.github.duwenji.yorisoi.kit.requests.RequestKind
import io.github.duwenji.yorisoi.kit.calendar.KoyomiKind
import io.github.duwenji.yorisoi.kit.geo.Poi
import io.github.duwenji.yorisoi.kit.geo.RouteClient
import io.github.duwenji.yorisoi.kit.geo.RouteGeometry
import io.github.duwenji.yorisoi.kit.geo.SpotCache
import io.github.duwenji.yorisoi.kit.geo.SpotFacts
import io.github.duwenji.yorisoi.kit.geo.SpotGrounds
import io.github.duwenji.yorisoi.kit.geo.SpotPhotos
import io.github.duwenji.yorisoi.kit.geo.SpotRepository
import io.github.duwenji.yorisoi.kit.geo.SpotTiles
import io.github.duwenji.yorisoi.kit.geo.spotTilesHttp
import io.github.duwenji.yorisoi.kit.geo.Trip
import io.github.duwenji.yorisoi.kit.geo.map.GoogleMapTiles
import io.github.duwenji.yorisoi.kit.geo.map.OsmTiles
import io.github.duwenji.yorisoi.kit.geo.map.WayTalk
import io.github.duwenji.yorisoi.kit.geo.weather.WeatherClient
import io.github.duwenji.yorisoi.kit.llm.AiUsage
import io.github.duwenji.yorisoi.kit.llm.OperatorAi
import io.github.duwenji.yorisoi.kit.llm.RelayClient
import io.github.duwenji.yorisoi.kit.local.NoteProducer
import io.github.duwenji.yorisoi.kit.local.StudioProducer
import io.github.duwenji.yorisoi.kit.mood.MoodSource
import io.github.duwenji.yorisoi.kit.songs.SongLibrary
import io.github.duwenji.yorisoi.kit.songs.SongPlayer
import io.github.duwenji.yorisoi.kit.voice.Readings
import io.github.duwenji.yorisoi.kit.voice.Speaker
import io.github.duwenji.yorisoi.kit.walk.companion.CompanionFeed
import io.github.duwenji.yorisoi.kit.walk.companion.Utterance
import io.github.duwenji.yorisoi.kit.walk.companion.Surroundings
import io.github.duwenji.yorisoi.kit.walk.companion.WalkCompanion
import io.github.duwenji.yorisoi.kit.walk.diagnostics.DiagnosticFields
import io.github.duwenji.yorisoi.kit.walk.diagnostics.TimingInterceptor
import io.github.duwenji.yorisoi.kit.walk.guide.GuideRepository
import io.github.duwenji.yorisoi.kit.walk.guide.PrefsAskedToday
import io.github.duwenji.yorisoi.kit.walk.guide.References
import io.github.duwenji.yorisoi.kit.walk.history.HistoryStore
import io.github.duwenji.yorisoi.kit.walk.history.WalkRecord
import io.github.duwenji.yorisoi.kit.walk.history.WalkTrack
import io.github.duwenji.yorisoi.kit.walk.history.WalkWay
import io.github.duwenji.yorisoi.kit.walk.material.AiCompanionProducer
import io.github.duwenji.yorisoi.kit.walk.material.AiGuideProducer
import io.github.duwenji.yorisoi.kit.walk.material.AmbientProducer
import io.github.duwenji.yorisoi.kit.walk.material.CommonsPhotoProducer
import io.github.duwenji.yorisoi.kit.walk.material.CueLayout
import io.github.duwenji.yorisoi.kit.walk.material.FallbackTextProducer
import io.github.duwenji.yorisoi.kit.walk.material.MoodSceneProducer
import io.github.duwenji.yorisoi.kit.walk.material.Narration
import io.github.duwenji.yorisoi.kit.walk.material.walkContext
import io.github.duwenji.yorisoi.kit.walk.settings.SettingsRepository
import io.github.duwenji.yorisoi.kit.walk.settings.GuideSettings
import io.github.duwenji.yorisoi.kit.walk.service.ActiveWalkPlanStore
import io.github.duwenji.yorisoi.kit.walk.service.CueShow
import io.github.duwenji.yorisoi.kit.walk.service.WalkService
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import org.osmdroid.config.Configuration
import io.github.duwenji.yorisoi.kit.geo.WayPrefetchHost
import io.github.duwenji.yorisoi.kit.songs.SongHost
import io.github.duwenji.yorisoi.kit.geo.WayPrefetchWorker
import io.github.duwenji.yorisoi.kit.geo.AreaTalks
import io.github.duwenji.yorisoi.kit.songs.SongFetchWorker
import io.github.duwenji.yorisoi.kit.songs.SongShelf
import io.github.duwenji.yorisoi.kit.mood.Skies
import io.github.duwenji.yorisoi.kit.local.ui.LocalHost
import io.github.duwenji.yorisoi.kit.local.LocalHub
import io.github.duwenji.yorisoi.kit.app.Research
import io.github.duwenji.yorisoi.kit.app.AgentHub
import io.github.duwenji.yorisoi.core.walk.prompts.WalkPrompts
import io.github.duwenji.yorisoi.kit.walk.station.talkable
import io.github.duwenji.yorisoi.kit.channel.material.SpotPlace

/**
 * What a walking app puts together at its start and keeps while it runs (yorisoi-tabiguide docs/design/architecture.md
 * W-1): the spots, the weather, the AI, the channels, the songs, the preparer and the walk's companion. The app is
 * `class XxxApp : WalkApplication()` and gives its [profile]; [WalkService] and the screens take the parts from here.
 */
abstract class WalkApplication : Application(), SongHost, WayPrefetchHost, LocalHost {
    /** What this app is, where the walking apps differ; read from [onCreate] on. */
    abstract val profile: WalkProfile

    /** For work that must outlive a screen or the walk service, such as the end-of-walk summary. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    lateinit var prompts: PromptTemplates
        private set
    lateinit var settings: SettingsRepository
        private set
    override lateinit var spots: SpotRepository

    /** Spot searches kept on the device; they tell where the user walked, so cleared with the history. */
    lateinit var spotCache: SpotCache
        private set

    /** The user's requests (platform REQ-REQUESTS): the screen asks, the map shows the candidates. */
    lateinit var requests: RequestDesk
        private set

    /**
     * A request's lines waiting for their turn on a walk (D-10, D-18), oldest first; WalkService says them. A newer
     * candidates' line replaces the one waiting; the lines on the way to the place picked (段 3) wait in their order.
     */
    private val requestLines = ArrayDeque<Pair<Boolean, String>>()

    /**
     * Says a request's line: on a walk, in its turn after the safety lines (WalkService [takeRequestLine]); otherwise
     * at once, shown with the lines. [onTheWay] for the lines on the way to the place picked (段 3).
     */
    private fun sayRequestLine(text: String, onTheWay: Boolean = false) {
        if (WalkService.walking.value) {
            synchronized(requestLines) {
                if (!onTheWay) requestLines.removeAll { !it.first }
                requestLines.addLast(onTheWay to text)
            }
        } else {
            feed.add(Utterance(System.currentTimeMillis(), text))
            speaker.speak(text)
        }
    }

    /** Whether a request's line waits for its turn on the walk. */
    fun hasRequestLine(): Boolean = synchronized(requestLines) { requestLines.isNotEmpty() }

    /** The request's line waiting longest, taken to be said. */
    fun takeRequestLine(): String? = synchronized(requestLines) { requestLines.removeFirstOrNull()?.second }

    /** Drops the request's lines not said yet: the candidates are gone, or the walk is over. */
    fun dropRequestLines() = synchronized(requestLines) { requestLines.clear() }

    /**
     * Says how the way to the place the user picked goes (platform REQ-REQUESTS 段 3, F-29〜F-35), with the place's
     * introduction (F-27・F-28・F-30) and what helps there (F-32), and records it (F-40).
     */
    fun onDestination(event: DestinationEvent) {
        if (event is DestinationEvent.Ended) {
            synchronized(requestLines) { requestLines.removeAll { it.first } }
        }
        destinationFocus.on(event)
        destinationTalk.on(event)
    }

    /** The way on the map now, set by the screen that keeps it (MainViewModel); null while there is none. */
    @Volatile
    var destinationRoute: (() -> RouteToSpot?)? = null

    /** What the walk's talk keeps to on the way to a place picked and after reaching it (platform REQ-REQUESTS D-19・D-20). */
    val destinationFocus = DestinationFocus { destinationRoute?.invoke() }

    private val destinationTalk by lazy {
        DestinationTalk(
            CoroutineScope(appScope.coroutineContext + Dispatchers.Default),
            Mover.WALK,
            placeOf = { target ->
                (requests.state.value as? RequestState.Found)?.candidates?.firstOrNull { it.place.id == target.id }?.place
            },
            introByAi = ::introduce,
            say = { sayRequestLine(it, onTheWay = true) },
            record = diagnostics::event,
            wikidataOf = { spots.wikidataOf(it) },
            holiday = { day -> koyomi.on(day).any { it.kind == KoyomiKind.HOLIDAY && it.date == day } },
        )
    }

    /**
     * Has the walk's preparer look the place up (platform AGENT A-41), as for a spot ahead; null when it doesn't.
     * WalkService sets it while a walk is on.
     */
    @Volatile
    var researchDestination: (suspend (Poi) -> Job?)? = null

    /**
     * The AI's introduction of the place being headed for (F-28): the preparer looks it up first when it can (F-27),
     * then, when there is more to tell than its name and kind, the AI introduces it (`common/destination_intro`). Null
     * when there isn't or the AI can't be used: the map's line is said instead.
     */
    private suspend fun introduce(subject: DestinationSubject): String? {
        if (!settings.settings.value.isConfigured || guides.limitReached()) return null
        researchDestination?.invoke(subject.poi)?.let { job -> withTimeoutOrNull(RESEARCH_WAIT_MS) { job.join() } }
        val station = stations.current.value
        val poi = subject.poi
        val refs = if (station.manifest.guideRefs) references.forGuide(poi) else emptyList()
        val hint = agent.spotHint(poi.id)
        // Nothing beyond the name and the kind: no AI, the map's line instead (TALK-QUALITY P-1, REQ-REQUESTS F-28).
        val wikidata = poi.wikidata?.let { SpotFacts.of(emptyMap(), it).details.isNotEmpty() } == true
        // Where the introduction's facts came from, and how many (F-40).
        diagnostics.event("destination_grounds", "tags" to DestinationFacts.hasGrounds(poi.tags), "wikidata" to wikidata, "refs" to refs.size, "hint" to (hint != null))
        if (!DestinationFacts.hasGrounds(poi.tags) && !wikidata && refs.isEmpty() && hint == null) return null
        return try {
            guides.introFor(poi, station, refs, hint)
        } catch (e: IllegalStateException) {
            null
        }
    }

    /** The nearest town, river or road within its reach of a point with something to tell, with that text (platform TALK-QUALITY P-15). */
    private suspend fun landAt(lat: Double, lon: Double): io.github.duwenji.yorisoi.kit.geo.AreaRef? =
        SpotGrounds.landAt(references.around(LatLon(lat, lon)).areas, lat, lon)

    /** The preparer and the operator's files it reads (platform AGENT). */
    lateinit var agent: AgentHub
        private set
    lateinit var stations: StationRepository
        private set
    /** Third parties' channels from the providers the user added. */
    lateinit var channels: ThirdPartyChannels
        private set

    /** The regional channels where the device is (platform REQ-REGIONAL-CHANNELS F-1), found on the device from the lists. */
    lateinit var regional: StateFlow<List<RegionalChannel>>
        private set

    /**
     * Where each listed channel stands from the device, as `providerId/channelId` (platform REQ-REGIONAL-CHANNELS
     * F-17・F-22): for the sections and marks of the channel choice and the list.
     */
    lateinit var places: StateFlow<Map<String, ChannelPlace>>
        private set

    /** Once a day a channel, kept with the other preferences (platform REQ-REGIONAL-CHANNELS F-10). */
    val regionalNotices: RegionalNotices by lazy {
        val prefs = getSharedPreferences("regional_notices", MODE_PRIVATE)
        RegionalNotices(object : RegionalNoticeStore {
            override fun lastNoticed(key: String): String? = prefs.getString(key, null)
            override fun noticed(key: String, day: String) = prefs.edit().putString(key, day).apply()
        })
    }
    /** Today's AI calls against the user's limit (platform AI-ROLES H-9). */
    lateinit var aiUsage: AiUsage
        private set
    /** The operator's AI (platform API-AI-RELAY); null in a build without a relay. */
    var relay: RelayClient? = null
    /** たっぷりプラン on Google Play (platform API-AI-RELAY R-15〜R-21); null in a build without a relay. */
    var plusPlan: PlusPlan? = null
        private set
    lateinit var guides: GuideRepository
        private set
    lateinit var speaker: Speaker
        private set

    /** The season's songs kept on the device, and their player (platform API-SONGS). */
    /** The calendar's facts for a day (platform kit-calendar; REQ-KOYOMI). One day is kept. */
    val koyomi = Koyomi()

    final override lateinit var songs: SongLibrary
        private set

    /** The season's songs on the device now, for the settings' line (REQ-KOYOMI F-41); counted again after each fetch. */
    val songsKept = MutableStateFlow(0)

    override fun countSongs() {
        songsKept.value = SongShelf.keptNow(songs, System.currentTimeMillis())
    }

    override fun songsKeptNow(): Int = songsKept.value

    override fun songsWanted(): Boolean = settings.settings.value.playSongs

    override fun songsNamed(): Set<String> = stations.current.value.materials?.media?.songs.orEmpty()

    override fun outingOn(): Boolean = WalkService.walking.value

    override fun hereForNote(): Pair<Double, Double>? = spots.location.value?.let { it.latitude to it.longitude }

    override fun noteSpotName(): String? = feed.guiding.value?.name
    lateinit var songPlayer: SongPlayer
        private set
    /** The studios and notes near the walk (platform kit-local-materials). */
    final override lateinit var local: LocalHub
        private set
    lateinit var history: HistoryStore
        private set

    /** The ways walked again and again, and the ones the user made (platform REQ-FREQUENT-WAYS). */
    final override lateinit var ways: FrequentWayStore
        private set

    /** The 参考の文章 around (platform REQ-SPOT-REFERENCES F-14). */
    lateinit var references: References
        private set

    /** What was said of the towns, rivers and roads around (platform REQ-RICH-TALK F-16). */
    lateinit var areaTalks: AreaTalks
        private set

    /** The spots around that the AI is told of (platform REQ-NEARBY-TALK F-6〜F-9), with their 一言 (REQ-RICH-TALK F-14). */
    lateinit var surroundings: Surroundings
        private set
    lateinit var activeWalkPlan: ActiveWalkPlanStore
        private set

    /** What was chosen before the last walk, for the next to begin with: kept whether or not the walk's record is. */
    lateinit var lastWalkPlan: ActiveWalkPlanStore
        private set
    lateinit var companion: WalkCompanion
        private set
    /** The material the walk and the screens use, from the producers (MATERIALS). */
    lateinit var narration: Narration
        private set

    /** A third party's cues: which fire now, and what they show. */
    lateinit var cueFinder: CueFinder
        private set
    lateinit var cues: CuePresenter
        private set
    /** Shows what a cue came to: speech, cards, notifications, and what opens by a tap. */
    lateinit var cueShow: CueShow
        private set
    lateinit var mood: MoodSource

    /** The sky and the weather where the user is, for the AI (platform REQ-ENVIRONMENT F-8). */
    lateinit var skies: Skies
        private set
    /** The developer's detailed record of each walk taken in developer mode. */
    lateinit var diagnostics: SessionRecorder
        private set
    lateinit var photos: SpotPhotos
        private set
    val weather = WeatherClient()
    val routes = RouteClient()
    val googleTiles = GoogleMapTiles()
    val osmTiles = OsmTiles()
    val feed = CompanionFeed()

    /** The language chosen in the settings, or the device's (platform REQ-LANGUAGES F-1〜F-3). */
    val language: AppLanguageSetting by lazy { AppLanguageSetting(this) }

    private val textsByLanguage = ConcurrentHashMap<AppLanguage, Context>()

    /**
     * Resources in the app's language now, for text made outside a screen (notifications, fixed lines): a
     * change in the settings applies from the next line, mid-walk too (REQ-LANGUAGES F-2).
     */
    override val texts: Context get() = textsByLanguage.getOrPut(Languages.current) { AppLocales.wrap(this, Languages.current) }

    /** The language the app speaks in now; a walk drops what it made in another (REQ-LANGUAGES F-2). */
    val spokenLanguage: StateFlow<AppLanguage> get() = _spokenLanguage
    private val _spokenLanguage = MutableStateFlow(Languages.current)

    /** Makes [chosen] the app's language (null: the device's), for the voice too; the caller recreates its screens. */
    fun changeLanguage(chosen: AppLanguage?) {
        language.chosen = chosen
        speaker.use(AppLocales.voiceLocale(Languages.current))
        _spokenLanguage.value = Languages.current
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        // Following the device, its language may have changed (F-3).
        language.apply()
        if (::speaker.isInitialized) speaker.use(AppLocales.voiceLocale(Languages.current))
        _spokenLanguage.value = Languages.current
    }

    override fun onCreate() {
        super.onCreate()
        // Before anything makes text: the platform's parts read it (REQ-LANGUAGES D-4).
        language.apply()
        _spokenLanguage.value = Languages.current
        GuideSettings.operatorAiAvailable = profile.urls.aiRelay.isNotEmpty()
        Configuration.getInstance().userAgentValue = "${profile.userAgent} (Android)"

        // A built-in channel's own events read back a change saved before an event existed (REQ-KOYOMI F-44).
        val builtIn = profile.channels.load()
        settings = SettingsRepository(this) { id -> builtIn.firstOrNull { it.id == id }?.manifest?.events }
        // platform kit-companion; the event types are what the export's analysis reads.
        diagnostics = SessionRecorder(File(filesDir, "diagnostics"), startType = "walk_start", endType = "walk_end") {
            Log.w("SessionRecorder", "Could not write a diagnostics line", it)
        }
        // The channel decides which shops to search for; read when searching, after start-up.
        spotCache = SpotCache(File(cacheDir, "spots"))
        spots = SpotRepository(
            OverpassClient(overpassHttp()),
            shops = { stations.current.value.searchedKinds },
            cache = spotCache,
            useCache = { settings.settings.value.spotCacheEnabled },
            freshMs = { TimeUnit.DAYS.toMillis(settings.settings.value.spotCacheFreshDays.toLong()) },
            tiles = SpotTiles(profile.urls.spotTiles, profile.userAgent, tilesHttp()),
            facilityKinds = profile.facilities,
        )
        requests = RequestDesk(
            appScope,
            // The tiles are read off the main thread: an errand layer holds a couple of thousand places.
            search = { request, from -> withContext(Dispatchers.Default) { spots.placesFor(request, from) } },
            here = { spots.location.value?.let { LatLon(it.latitude, it.longitude) } },
            mover = Mover.WALK,
            say = ::sayRequestLine,
            isHoliday = { day -> koyomi.on(day).any { it.kind == KoyomiKind.HOLIDAY && it.date == day } },
            record = diagnostics::event,
            // The words asked in go to the AI (段 2); [guides] is made below, before any can be asked.
            read = { words -> guides.gateway.readRequest(words) },
            inWords = RequestKind.inWords(profile.requestKinds),
        )
        references = References(
            { spots.references(it) },
            onRead = { diagnostics.event("refs", "spots" to it.spots.size, "areas" to it.areas.size) },
            onError = { Log.w("References", "Reference texts fetch failed", it) },
            // A spot with no Wikipedia text is asked of the relay (platform REQ-SPOT-REFERENCES F-29); [relay] is made below.
            ask = if (profile.urls.aiRelay.isEmpty()) null else { tile, spot ->
                val texts = relay?.refs(tile, spot)?.let(SpotReferences::entries).orEmpty()
                diagnostics.event("refs_ask", "spot" to spot, "texts" to texts.size)
                texts
            },
            asked = PrefsAskedToday(getSharedPreferences("refs_asked", MODE_PRIVATE)),
        )
        prompts = profile.prompts.fromResources()
        val developerMode = settings.settings.map { it.developerMode }.stateIn(appScope, SharingStarted.Eagerly, settings.settings.value.developerMode)
        // Only the coarse region (3-letter geohashes, about 150km) leaves the location (API-MATERIALS P-6).
        val connectivity = getSystemService(ConnectivityManager::class.java)
        channels = ThirdPartyChannels(
            dir = File(filesDir, "channels"),
            http = OkHttpProviderHttp(profile.userAgent),
            verifier = TinkEd25519,
            profile = profile.app,
            allowLocalHttp = profile.debug,
            unmetered = { connectivity?.isActiveNetworkMetered == false },
            standard = profile.channels.standard(),
            scope = appScope,
            developerMode = developerMode,
            region = { spots.location.value?.let { Regions.around(it.latitude, it.longitude) } },
            builtIn = BuiltInList(profile.urls.channelList, profile.urls.channelListId),
        )
        regional = combine(channels.providers, spots.location) { providers, here ->
            here?.let { RegionalChannels.near(it.latitude, it.longitude, providers) }.orEmpty()
        }.stateIn(appScope, SharingStarted.Eagerly, emptyList())
        places = combine(channels.providers, spots.location) { providers, here ->
            RegionalChannels.places(providers, RegionalChannels.here(here?.latitude, here?.longitude))
        }.distinctUntilChanged().stateIn(appScope, SharingStarted.Eagerly, emptyMap())
        val choice = settings.settings.map { it.channelChoice }.stateIn(appScope, SharingStarted.Eagerly, settings.settings.value.channelChoice)
        stations = StationRepository(builtIn, profile.channels.standardId, choice, appScope, channels.stations)
        // Each line remembers the channel it was said on, for a report (platform AI-ROLES H-11).
        feed.channel = { profile.report.target(stations.current.value) }
        channels.refreshIfDue()
        appScope.launch {
            // A switch to or from a channel that prefers shops shows them, or clears them, right away.
            stations.current.map { it.searchedKinds }.distinctUntilChanged().drop(1).collect {
                try {
                    spots.onShopsChanged()
                } catch (e: Exception) {
                    Log.w(TAG, "Spot search after a channel switch failed", e)
                }
            }
        }
        aiUsage = AiUsage.of(this)
        plusPlan = if (profile.urls.aiRelay.isEmpty()) null else PlusPlan(this, appScope)
        relay = OperatorAi.create(this, profile.urls.aiRelay, profile.urls.playCloudProject, plusPlan)
        plusPlan?.relay = relay
        guides = GuideRepository(settings, profile.prompts, prompts, aiUsage, relay, where = { spots.location.value?.let { it.latitude to it.longitude } })
        // The developer's most rewrites after a review, in developer mode only (platform TALK-QUALITY C-12).
        appScope.launch {
            combine(settings.settings.map { it.developerMode }, settings.reviewRounds) { on, rounds -> rounds?.takeIf { on } }
                .distinctUntilChanged().collect { guides.gateway.reviewRoundsOverride = it }
        }
        // What 参考の文章 a narration was given and how many mores it made (platform REQ-RICH-TALK F-29).
        guides.onRefs = { poi, refs, more ->
            diagnostics.event("guide_refs", "poi" to poi, "more" to more, "refs" to refs.joinToString(",") { "${it.source.json}:${it.part.json}:${it.text.length}" })
        }
        guides.onGuide = { poi, sky, cached, otherSky ->
            diagnostics.event("guide_cache", "poi" to poi, "sky" to sky.removePrefix("/sky:"), "cached" to cached, "otherSky" to otherSky)
        }
        // Each narration reviewed before it is said, for the developer's record (platform TALK-QUALITY C-11).
        guides.onReviewed = { r ->
            diagnostics.event(
                "reviewed", "kind" to r.purpose.kind, "reviewed" to r.reviewed, "rewrites" to r.drafts.size - 1, "ms" to r.ms,
                "found" to r.issues.joinToString(",") { it.size.toString() },
                "issues" to r.issues.flatten().joinToString(" / ") { "${it.kind}: ${it.text}（${it.why}）" },
                "removed" to r.removed.joinToString(" / "),
                "drafts" to r.drafts.joinToString("\n----\n"),
            )
        }
        guides.onCall = { call ->
            diagnostics.event(
                "ai", "kind" to call.kind, "model" to call.model, "ms" to call.ms,
                "system" to call.system, "user" to call.user, "reply" to call.reply,
                "error" to call.error, "violation" to call.violation,
                // The narrator's style it was given (platform REQ-NARRATOR-STYLE F-13).
                "style" to CommonPrompts.styleOf(call.system),
            )
        }
        agent = AgentHub(
            // Not the cache directory: the system empties it when storage runs low, and the threads and the delivered
            // files' last versions must last (platform AGENT A-26・A-34). The stores keep their own size limits.
            File(noBackupFilesDir, "agent"), profile.urls.spotTiles, profile.userAgent, guides.gateway,
            getSharedPreferences("agent", MODE_PRIVATE),
            // The relay counts the operator's AI; its day is the default limit's (platform API-AI-RELAY R-2).
            dailyLimit = { settings.settings.value.connection.dailyLimit ?: OPERATOR_DAILY_CALLS },
        ) { r ->
            diagnostics.event(
                "prep", "trigger" to r.trigger.name, "municipality" to r.key.municipality, "outcome" to r.outcome, "calls" to r.calls,
                "tools" to r.toolCalls.joinToString(","), "refused" to r.refused.joinToString(" / "), "dropped" to r.dropped.joinToString(" / "),
                "threads" to r.threads, "budgetCuts" to r.budgetCuts, "ms" to r.ms,
            )
        }
        // Opening the screen prepares the day's threads before the walk starts (platform AGENT A-32 ⓪).
        appScope.launch {
            spots.location.filterNotNull().collect { loc -> if (!WalkService.walking.value) prepareAhead(loc) }
        }
        speaker = Speaker(this, AppLocales.voiceLocale(Languages.current))
        // The names around read as the people there read them (platform PLACE-READINGS P-1〜P-6),
        // and what was read otherwise kept in the developer mode's record (P-12).
        appScope.launch {
            spots.readings.collect { names ->
                speaker.readings = Readings(names.mapValues { (_, r) -> Readings.Entry(r.reading, if (r.fromSpot) "spot" else "town") })
                // The same readings go to the AI when it answers in English or Korean (REQ-LANGUAGES D-15).
                guides.gateway.readings = names.mapValues { it.value.reading }
            }
        }
        speaker.onReplaced = { replaced ->
            if (diagnostics.recording) diagnostics.event("readings", "replaced" to replaced.joinToString(" / ") { "${it.name}=${it.reading}(${it.from})" })
        }
        // The engine not answering, and back: why a walk was without the voice (REQ-LANGUAGES F-35).
        speaker.onTrouble = { diagnostics.event("voice", "engine" to it) }
        songs = SongLibrary(File(filesDir, "songs"), profile.urls.spotTiles, profile.userAgent)
        songPlayer = SongPlayer(this)
        // The songs once a day, and at once while none of the season is on the device (REQ-KOYOMI F-40),
        // on the network the settings allow (REQ-NEARBY-TALK F-33): at start and when those settings change,
        // or the songs the channel in use names in its cues (F-42).
        countSongs()
        appScope.launch {
            combine(settings.settings, stations.current) { s, _ -> Triple(s.playSongs, s.songsMobileData, songsNamed()) }.distinctUntilChanged().collect { (on, mobileData, named) ->
                if (on) SongFetchWorker.schedule(this@WalkApplication, songsKept.value, mobileData, songs.lacks(named))
            }
        }
        // Opened from its card, a studio's audio takes the place of a song, as the companion's lines do.
        val playAgain = { audio: File ->
            appScope.launch(Dispatchers.Main) {
                songPlayer.stop()
                speaker.play(audio)
            }
            Unit
        }
        local = LocalHub(this, relay, profile.urls.localMaterials, playAgain, ads = profile.studioAds)
        photos = SpotPhotos(this)
        history = HistoryStore(this)
        ways = FrequentWayStore(File(filesDir, "ways.json"), WAY_FINDER) { Log.w("FrequentWayStore", "Could not keep the ways", it) }
        areaTalks = AreaTalks(File(filesDir, "area-talks.json"))
        if (profile.frequentWays) WayPrefetchWorker.scheduleDaily(this)
        activeWalkPlan = ActiveWalkPlanStore(File(filesDir, "active_walk_plan.json"))
        lastWalkPlan = ActiveWalkPlanStore(File(filesDir, "last_walk_plan.json"))
        mood = MoodSource(spots, feed.weather, appScope)
        skies = Skies(
            where = { spots.location.value?.let { it.latitude to it.longitude } },
            onSun = { diagnostics.event("sun", DiagnosticFields.sun(it)) },
            onTurn = { diagnostics.event("time_of_day", "timeOfDay" to it.time.name, "daylight" to it.daylight.name) },
        )
        surroundings = Surroundings({ stations.current.value.talkable(spots.spots.value) }, { spots.location.value }, { feed.talkedAbout.value }, { stations.current.value }, { references.current }, { feed.named })
        companion = WalkCompanion(
            guides, history, profile.prompts, prompts,
            mood = { mood.mood.value.takeIf { stations.current.value.moodTone } },
            shareLocation = { settings.settings.value.shareLocationWithAi },
            nearby = { surroundings.untold() },
            skies = skies,
            style = { settings.settings.value.narratorStyle },
        )
        val producers = Producers(
            listOf(
                AiGuideProducer(guides, settings, surroundings, previewed = { it in feed.previewed.value }, riding = { feed.riding.value }, bicycle = { feed.bicycle.value }, researched = { agent.spotHint(it) }, sky = { skies.at(feed.weather.value) },
                    // The spot's 参考の文章 (platform REQ-SPOT-REFERENCES F-16・F-19).
                    references = { poi, station -> if (station.manifest.guideRefs) references.forGuide(poi) else emptyList() },
                    // The town, river or road around a spot with nothing of its own to go on (platform TALK-QUALITY P-15).
                    land = { poi, station -> if (station.manifest.guideRefs) landAt(poi.lat, poi.lon) else null },
                    onUngrounded = { poi, station ->
                        val why = SpotGrounds.lack(poi, references.current, station.manifest.guideRefs)
                        diagnostics.event("guide_fixed", "spot" to poi.name, *why.toList().toTypedArray())
                    },
                ),
                AiCompanionProducer(companion, settings),
                FallbackTextProducer(prompts, companion),
                CommonsPhotoProducer(photos, settings),
                AmbientProducer(),
                MoodSceneProducer(),
                // The studios and notes of the walk in progress (platform API-MATERIALS「組み込みの素材提供者」).
                StudioProducer { local.feed.value },
                NoteProducer { local.feed.value },
            ),
            log = { message, e ->
                Log.w("Producers", message, e)
                diagnostics.event("producer", "message" to message, "error" to e?.toString())
            },
        )
        narration = Narration(producers, station = { stations.current.value }, mood = { mood.mood.value })
        cueFinder = CueFinder(FileCueMemory(java.io.File(filesDir, "cues.json")), { osm ->
            spots.spots.value.firstOrNull { it.id == osm }?.let { SpotPlace(it.lat, it.lon) }
        })
        cues = CuePresenter(producers, ChannelSync.MEDIA_STAGE, log = { message, e -> Log.w("CuePresenter", message, e) })
        cueShow = CueShow(this, feed, speaker, profile)
        appScope.launch {
            // A channel the user chooses outside a walk shows its cues for being chosen (API-CHANNEL-PACKAGE
            // `event: select`); mid-walk, the walk shows them after the channel's greeting.
            settings.settings.map { it.stationId }.distinctUntilChanged().drop(1).collect { id ->
                if (WalkService.walking.value) return@collect
                val station = withTimeoutOrNull(STATION_WAIT_MS) { stations.current.first { it.id == id } } ?: return@collect
                showEventCues(station, CueEvent.SELECT, Subject.None, mutableSetOf(), walkContext(station, mood = mood.mood.value))
            }
        }
        appScope.launch { history.load() }

        getSystemService(NotificationManager::class.java).apply {
            createNotificationChannel(
                NotificationChannel(CHANNEL_CUE, texts.getString(R.string.notif_channel_cue), NotificationManager.IMPORTANCE_HIGH).apply {
                    description = texts.getString(R.string.notif_channel_cue_note)
                }
            )
            createNotificationChannel(
                NotificationChannel(CHANNEL_WALK, texts.getString(R.string.notif_channel_walk), NotificationManager.IMPORTANCE_LOW)
            )
            createNotificationChannel(
                NotificationChannel(CHANNEL_SPOT, texts.getString(R.string.notif_channel_spot), NotificationManager.IMPORTANCE_HIGH)
            )
            // High importance keeps the default sound and vibration.
            createNotificationChannel(
                NotificationChannel(CHANNEL_ALERT, texts.getString(R.string.notif_thunder), NotificationManager.IMPORTANCE_HIGH).apply {
                    description = texts.getString(R.string.notif_channel_alert_note)
                }
            )
        }
    }

    /**
     * Shows the cues of [station] for [event], each after the other (API-CHANNEL-PACKAGE `event`), outside
     * the walk's own speech: at the end of a walk, or when a channel is chosen outside one.
     */
    suspend fun showEventCues(station: Station, event: CueEvent, subject: Subject, shownThisWalk: MutableSet<String>, context: MaterialContext) {
        val media = station.materials?.media ?: return
        for (fire in cueFinder.events(station.id, media, event, subject, shownThisWalk, System.currentTimeMillis())) {
            val now = System.currentTimeMillis()
            cueFinder.record(fire, shownThisWalk, now)
            cueShow.show(CueLayout.of("${fire.key}@$now", cues.present(fire, station, context)), station.name, spotName = null)
        }
    }

    /**
     * Overpass's own settings (kit-geo's `OverpassClient` defaults) plus a record of each server
     * tried, so a walk's record shows how often the public servers give up, where each query
     * searched and how much came back.
     */
    private fun overpassHttp(): OkHttpClient = OkHttpClient.Builder()
        .callTimeout(40, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .addInterceptor(
            TimingInterceptor({ request, status, error, ms, body ->
                diagnostics.event(
                    "overpass",
                    listOf("host" to request.url.host, "status" to status, "error" to error, "ms" to ms) +
                        DiagnosticFields.overpassQuery(request) +
                        (body?.let(DiagnosticFields::overpassAnswer) ?: emptyList()),
                )
            }),
        )
        .build()

    /** The operator's tiles' settings (kit-geo `SpotTiles` defaults) plus a record of each tile asked for. */
    private fun tilesHttp(): OkHttpClient = spotTilesHttp()
        .addInterceptor(
            TimingInterceptor({ request, status, error, ms, body ->
                diagnostics.event(
                    "tiles",
                    "tile" to request.url.encodedPath.removePrefix("/v1/").removeSuffix(".json"), "status" to status,
                    "error" to error, "ms" to ms, "bytes" to body?.encodeToByteArray()?.size,
                )
            }),
        )
        .build()

    /**
     * The walk that ended, with the frequent ways it went along or made (platform REQ-FREQUENT-WAYS
     * F-3, F-4, F-12), among the walks of the last 60 days. Named after a spot visited along the way.
     */
    suspend fun withWays(walk: WalkRecord): WalkRecord = if (!profile.frequentWays) walk else withContext(Dispatchers.IO) {
        val earlier = history.walks.value.filter { it.id != walk.id && it.endedAt >= walk.endedAt - FrequentWayStore.WINDOW_MS }
        val visited = walk.visits.map { Poi(it.poiId, it.name, it.lat, it.lon, it.category, emptyMap()) }
        val passed = ways.afterTrip(trip(walk), earlier.map(::trip), find = settings.settings.value.findWays) { points ->
            FrequentWayFinder.nameFrom(points, visited)
        }
        walk.copy(ways = passed.map { WalkWay(it.way.id, it.way.name, it.passes, it.new) })
    }

    /** What was said along [way] on the walks kept: the last visit to each spot near it (F-13). */
    fun talksOn(way: FrequentWay): List<WayTalk> = history.walks.value
        .flatMap { it.visits }
        .filter { RouteGeometry.distanceToLineM(LatLon(it.lat, it.lon), way.points) <= SPOT_NEAR_WAY_M }
        .sortedByDescending { it.at }
        .distinctBy { it.name }
        .map { WayTalk(it.name, it.at, it.remark.orEmpty()) }

    /** The channel and day prepared ahead, so the screen's location doesn't prepare again (A-32 ⓪). */
    private var preparedAhead: String? = null

    /**
     * Prepares the day's threads where the user is, before a walk (platform AGENT A-32 ⓪): once a day per channel,
     * when the channel and the settings let it. The threads are kept, and the walk's start takes them.
     */
    private fun prepareAhead(location: android.location.Location) {
        val station = stations.current.value
        val s = settings.settings.value
        val policy = ResearchPolicy.of(station, s.researchTalk, s.researchWeb) ?: return
        if (!s.isConfigured) return
        val now = Instant.now()
        val today = now.atOffset(ZoneOffset.ofHours(9)).toLocalDate()
        val mark = "${station.key}|$today"
        if (preparedAhead == mark) return
        preparedAhead = mark
        appScope.launch(Dispatchers.Default) {
            val municipality = agent.municipalityAt(location.latitude, location.longitude) ?: run { preparedAhead = null; return@launch }
            val research = Research(agent, prompts.render(WalkPrompts.Agent.SYSTEM))
            val facts = Research.Facts(
                station = station, policy = policy, municipality = municipality, today = today, timeOfDay = research.timeOfDay(now, skies.sun(now)),
                situation = "これから散歩を始めるところ", talked = emptyList(), channelTopics = station.slot(Slot.COMPANION_TOPICS),
                koyomi = koyomi.on(today), weather = null, events = emptyList(),
                outsideRegion = station.outsideRegion(location.latitude, location.longitude),
            )
            try {
                research.prepare(Trigger.SCREEN_OPENED, facts)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Preparing ahead failed", e)
            }
        }
    }

    companion object {
        /** The relay's day of calls for one install (platform API-AI-RELAY R-2), when the user sets none. */
        const val OPERATOR_DAILY_CALLS = 100

        /** A walker's ways (platform REQ-FREQUENT-WAYS D-8). */
        val WAY_FINDER = FrequentWayFinder(minLengthM = 300.0)

        /** A spot this near a way was talked about on it. */
        private const val SPOT_NEAR_WAY_M = 100.0

        /**
         * The walk as a trip for the frequent ways: its longest part walked, without the parts gone by
         * vehicle (platform RIDING R-5). A walk counts once, so the other parts are left out.
         */
        private fun trip(walk: WalkRecord) = Trip(walk.endedAt, walkedParts(walk).maxByOrNull { it.size }.orEmpty())

        /** [walk]'s route cut at the parts gone by vehicle; each part keeps its ends. */
        fun walkedParts(walk: WalkRecord): List<List<LatLon>> = WalkTrack.of(walk.route, walk.rides).walked

        // A chosen channel becomes the current one at once, unless its package is still being read.
        private const val STATION_WAIT_MS = 10_000L

        /** How long the place's introduction waits for the preparer's look-up (F-27): the way is minutes long. */
        private const val RESEARCH_WAIT_MS = 30_000L
        private const val TAG = "WalkApplication"

        /** The extra of the intent a cue's notification opens the main screen with: the cue's detail to show. */
        const val EXTRA_CUE = "cue"
        const val CHANNEL_CUE = "cue"
        const val CHANNEL_WALK = "walk"
        const val CHANNEL_SPOT = "spot"
        const val CHANNEL_ALERT = "weather_alert"
    }
}
