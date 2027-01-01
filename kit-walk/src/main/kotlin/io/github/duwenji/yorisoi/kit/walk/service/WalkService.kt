package io.github.duwenji.yorisoi.kit.walk.service

import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.flow.drop
import io.github.duwenji.yorisoi.core.format.material.BuiltInProducers
import io.github.duwenji.yorisoi.core.text.Languages
import io.github.duwenji.yorisoi.core.text.localized
import io.github.duwenji.yorisoi.kit.ui.AppLanguageSetting
import java.time.LocalDate
import io.github.duwenji.yorisoi.kit.channel.remote.RegionalNotice
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.media.AudioManager
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import io.github.duwenji.yorisoi.core.format.CueEvent
import io.github.duwenji.yorisoi.core.format.Slot
import io.github.duwenji.yorisoi.core.format.TalkEventKind
import io.github.duwenji.yorisoi.kit.agent.Trigger
import io.github.duwenji.yorisoi.kit.agent.tools.ResearchPolicy
import io.github.duwenji.yorisoi.kit.calendar.KoyomiFact
import io.github.duwenji.yorisoi.kit.channel.Station
import io.github.duwenji.yorisoi.kit.app.materialSubject
import io.github.duwenji.yorisoi.kit.channel.material.AreaGrounding
import io.github.duwenji.yorisoi.kit.channel.material.Content
import io.github.duwenji.yorisoi.kit.channel.material.Ground
import io.github.duwenji.yorisoi.kit.channel.material.CueFire
import io.github.duwenji.yorisoi.kit.channel.material.Material
import io.github.duwenji.yorisoi.kit.channel.material.MaterialContext
import io.github.duwenji.yorisoi.kit.channel.material.Shown
import io.github.duwenji.yorisoi.kit.channel.material.Subject
import io.github.duwenji.yorisoi.kit.channel.material.withMore
import io.github.duwenji.yorisoi.kit.companion.RidingChange
import io.github.duwenji.yorisoi.kit.geo.LatLon
import io.github.duwenji.yorisoi.kit.geo.AreaRef
import io.github.duwenji.yorisoi.kit.geo.SpotRef
import io.github.duwenji.yorisoi.kit.geo.SpotReferences
import io.github.duwenji.yorisoi.kit.app.label
import io.github.duwenji.yorisoi.kit.walk.companion.label
import io.github.duwenji.yorisoi.kit.walk.guide.GuidePrompt
import io.github.duwenji.yorisoi.kit.geo.LocalEvents
import io.github.duwenji.yorisoi.kit.geo.NearbyHighlights
import io.github.duwenji.yorisoi.kit.geo.NearbyLocalEvent
import io.github.duwenji.yorisoi.kit.geo.Poi
import io.github.duwenji.yorisoi.kit.geo.map.DestinationMode
import io.github.duwenji.yorisoi.kit.geo.map.DestinationModeRecord
import io.github.duwenji.yorisoi.kit.geo.relativeDirection
import io.github.duwenji.yorisoi.kit.geo.weather.Weather
import io.github.duwenji.yorisoi.kit.geo.weather.WeatherChangeKind
import io.github.duwenji.yorisoi.kit.local.LocalFeed
import io.github.duwenji.yorisoi.kit.local.LocalReading
import io.github.duwenji.yorisoi.kit.local.Reading
import io.github.duwenji.yorisoi.kit.songs.SongSeason
import io.github.duwenji.yorisoi.kit.voice.AmbientPlayer
import io.github.duwenji.yorisoi.kit.walk.R
import io.github.duwenji.yorisoi.kit.walk.app.WalkApplication
import io.github.duwenji.yorisoi.kit.walk.companion.AheadSpot
import io.github.duwenji.yorisoi.kit.walk.companion.Transport
import io.github.duwenji.yorisoi.kit.walk.companion.FacilityAdvice
import io.github.duwenji.yorisoi.kit.walk.companion.LineSource
import io.github.duwenji.yorisoi.kit.walk.companion.NearbySpot
import io.github.duwenji.yorisoi.kit.walk.companion.TalkDecider
import io.github.duwenji.yorisoi.kit.walk.companion.SpotChooser
import io.github.duwenji.yorisoi.kit.walk.companion.TalkDecision
import io.github.duwenji.yorisoi.kit.walk.companion.TalkEvent
import io.github.duwenji.yorisoi.kit.walk.companion.TalkSituation
import io.github.duwenji.yorisoi.kit.walk.companion.TalkTurn
import io.github.duwenji.yorisoi.kit.walk.companion.Utterance
import io.github.duwenji.yorisoi.kit.walk.companion.WalkCompanion
import io.github.duwenji.yorisoi.kit.walk.companion.WalkPlan
import io.github.duwenji.yorisoi.kit.walk.companion.WalkPlanJson
import io.github.duwenji.yorisoi.kit.walk.companion.WalkSession
import io.github.duwenji.yorisoi.kit.walk.diagnostics.DiagnosticFields
import io.github.duwenji.yorisoi.kit.walk.history.SpotVisit
import io.github.duwenji.yorisoi.kit.walk.material.CueLayout
import io.github.duwenji.yorisoi.kit.walk.material.CueWords
import io.github.duwenji.yorisoi.kit.walk.material.EventSubject
import io.github.duwenji.yorisoi.kit.walk.material.PoiSubject
import io.github.duwenji.yorisoi.kit.walk.material.creditLine
import io.github.duwenji.yorisoi.kit.walk.material.walkContext
import io.github.duwenji.yorisoi.kit.walk.settings.TalkLevel
import java.io.IOException
import java.time.Instant
import java.time.ZoneOffset
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONException
import org.json.JSONObject
import io.github.duwenji.yorisoi.kit.companion.ChatTopic
import io.github.duwenji.yorisoi.kit.calendar.CalendarChoice
import io.github.duwenji.yorisoi.kit.geo.WayPrefetchWorker
import io.github.duwenji.yorisoi.kit.mood.SongBlock
import io.github.duwenji.yorisoi.kit.mood.SongMoment
import io.github.duwenji.yorisoi.kit.app.Research
import io.github.duwenji.yorisoi.core.walk.prompts.WalkPrompts
import io.github.duwenji.yorisoi.kit.walk.station.talkable

/**
 * Walk mode: tracks the walk in the foreground and lets the companion talk — a greeting,
 * a guide or a "welcome back" at spots, occasional small talk, and a summary at the end.
 * Each walk is saved to the history.
 */
class WalkService : LifecycleService() {
    // In the app's language at the start; text made mid-walk goes by WalkApplication.texts (platform REQ-LANGUAGES F-2).
    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(AppLanguageSetting.wrap(newBase))

    private val app get() = application as WalkApplication
    private val fused by lazy { LocationServices.getFusedLocationProviderClient(this) }

    private var session: WalkSession? = null
    private var lastLocation: Location? = null

    /** The way the user last went while moving, kept while stopped: a song is chosen by what lies that way (F-23). */
    private var lastHeading: Float? = null
    private var weather: Weather? = null

    /** The preparer's work on this walk (platform AGENT A-32・A-39); null between walks. */
    private var research: Research? = null
    private var researchJob: Job? = null
    private var researchCheckedAt = 0L
    /** A channel switch to prepare for at the next location (A-32 ④). */
    private var researchSwitched = false
    private var weatherFetchedAt = 0L
    private var greeted = false
    /** The opening greeting has been said: a regional channel is told of only after it (platform REQ-REGIONAL-CHANNELS N-3). */
    @Volatile private var greetingDone = false
    private var ambient: AmbientPlayer? = null
    /** The studios and notes near this walk (platform kit-local-materials); null without the operator's relay. */
    private var local: LocalFeed? = null

    /** One line at a time; events that arrive while the companion is talking wait for the next tick. */
    private val talking = TalkTurn(onBusy = { app.diagnostics.event("talk_busy") })

    /** The last reason recorded for no song, so the record says it once until it changes (platform REQ-NEARBY-TALK F-35). */
    private var songBlockLogged: SongBlock? = null

    /** The spots within reach, the point cue and the spots ahead, kept until the location or the walk changes (N-5). */
    private var nearbyMemo: Pair<List<Any?>, Nearby>? = null

    private class Nearby(
        val spots: List<NearbySpot>, val pointCue: CueFire?, val pointCueReachedAt: Long?, val ahead: List<AheadSpot>,
        val landmarkNear: Boolean, val cuedAhead: Boolean,
    )

    private val callback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.lastLocation?.let(::onLocation)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (session == null) {
            val plan = try {
                when {
                    intent == null -> app.activeWalkPlan.load() ?: WalkPlan()
                    intent.hasExtra(EXTRA_PLAN) -> {
                        val json = intent.getStringExtra(EXTRA_PLAN)
                            ?: throw JSONException("Active walk plan extra is missing")
                        WalkPlanJson.fromJson(JSONObject(json))
                    }
                    else -> WalkPlan()
                }
            } catch (e: IOException) {
                return failToResume(startId, e)
            } catch (e: JSONException) {
                return failToResume(startId, e)
            }
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, walkingNotification(app.texts.getString(R.string.notif_walk_started)),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
            // Lists are fetched when a walk starts if a day has passed, never during it (API-CHANNEL-LIST 取得の時期).
            app.channels.refreshIfDue()
            val s = WalkSession(plan = plan)
            s.startStation(app.stations.current.value.key)
            // A channel on trial says so first (API-CHANNEL-LIST 試用チケット).
            app.stations.current.value.takeIf { it.source?.trial == true }?.let { s.pendingGreeting = greetingOf(it) }
            session = s
            // The place the user heads for is looked up as a spot ahead (platform REQ-REQUESTS F-27).
            app.researchDestination = { poi ->
                withContext(Dispatchers.Main) { session?.let { s -> lastLocation?.let { researchSpot(s, it, poi, destination = true) } } }
            }
            lastHeading = null
            if (app.settings.settings.value.developerMode) startDiagnostics(s)
            app.feed.startWalk(s)
            app.songs.startWalk()
            // The most rewrites after a review, as the relay says now (platform TALK-QUALITY C-12).
            // The relay's, and the developer's in its place if chosen (platform TALK-QUALITY C-12).
            lifecycleScope.launch {
                val relay = app.relay?.refreshReview()
                app.diagnostics.event("review_rounds", "maxRounds" to relay, "override" to app.guides.gateway.reviewRoundsOverride, "used" to app.guides.gateway.reviewMaxRounds())
            }
            // The first day's facts take a while to work out; not on the walk's decisions (REQ-KOYOMI N-3).
            lifecycleScope.launch(Dispatchers.Default) { app.koyomi.on(Instant.now().atOffset(ZoneOffset.ofHours(9)).toLocalDate()) }
            local = app.local.startOuting()?.also { feed -> lifecycleScope.launch { feed.start() } }
            research = Research(app.agent, app.prompts.render(WalkPrompts.Agent.SYSTEM))
            startLocationUpdates()
            startTicker()
            startAmbient()
            watchStations()
            watchLanguage()
            _walking.value = true
        }
        return START_STICKY
    }

    override fun onDestroy() {
        fused.removeLocationUpdates(callback)
        ambient?.release()
        ambient = null
        session?.let(::finishWalk)
        local?.let { feed -> app.appScope.launch { feed.finish() } }
        local = null
        app.local.endOuting()
        session = null
        app.researchDestination = null
        researchJob?.cancel()
        research = null
        app.agent.endOuting()
        // A request's lines not said in the walk aren't said after it; the candidates stay on the map.
        app.dropRequestLines()
        _walking.value = false
        super.onDestroy()
    }

    @SuppressLint("MissingPermission") // Checked by the app's main screen before starting the service.
    private fun startLocationUpdates() {
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 10_000L)
            .setMinUpdateDistanceMeters(10f)
            .build()
        fused.requestLocationUpdates(request, callback, Looper.getMainLooper())
    }

    /**
     * The walk's tick (platform REQ-NEARBY-TALK D-19): every [TICK_MS] the walk decides what to say, so
     * the next thing comes soon after the air is free. Location updates stop while the user stands still.
     */
    private fun startTicker() = lifecycleScope.launch {
        while (isActive) {
            delay(TICK_MS)
            lastLocation?.let { refreshWeather(it) }
            maybeTalk()
        }
    }

    /** Background sound follows the mood and the settings; the player is made on first use. */
    private fun startAmbient() = lifecycleScope.launch {
        combine(app.settings.settings, app.mood.mood, app.stations.current, ::Triple).collect { (settings, mood, station) ->
            val player = ambient ?: if (settings.ambientEnabled) {
                AmbientPlayer(this@WalkService, app.speaker.speaking).also { ambient = it }
            } else {
                return@collect
            }
            player.set(
                if (settings.ambientEnabled) app.narration.ambient(station, mood) else null,
                settings.ambientVolume, settings.ambientEarphonesOnly,
            )
        }
    }

    /** The app's language changed mid-walk: the lines kept in the one before aren't said (platform REQ-LANGUAGES F-2). */
    private fun watchLanguage() = lifecycleScope.launch {
        app.spokenLanguage.drop(1).collect { language ->
            val s = session ?: return@collect
            app.diagnostics.event("language", "language" to language.tag, "dropped" to s.dropKeptForLanguage())
        }
    }

    /**
     * A channel switch mid-walk: recorded, and the new channel introduces itself. Changing only
     * a setting of the same channel (e.g. its talk level) isn't a switch.
     */
    private fun watchStations() = lifecycleScope.launch {
        app.stations.current.collect { station ->
            val s = session ?: return@collect
            if (s.stations.lastOrNull()?.station == station.key) return@collect
            app.diagnostics.event("station", "station" to station.key, "level" to station.talkLevel.name)
            s.switchStation(station.key, greetingOf(station))
            research?.dropThreads()
            researchSwitched = true
            s.pendingSelect = true
            maybeTalk()
        }
    }

    /** Developer mode: the walk is recorded in detail, starting with how it was set up. */
    private fun startDiagnostics(s: WalkSession) {
        val settings = app.settings.settings.value
        val station = app.stations.current.value
        app.diagnostics.start(
            s.id,
            listOf(
                "app" to app.profile.versionName,
                "station" to station.key,
                "level" to station.talkLevel.name,
                "silenceMs" to TalkLevel.of(station.talkLevel).silenceMs,
                "aiConfigured" to settings.isConfigured,
                "provider" to settings.provider.name,
                "model" to settings.model(),
                "shareLocationWithAi" to settings.shareLocationWithAi,
                "dailyAiLimit" to settings.dailyAiLimit,
                // What decides whether a season's song can come (platform REQ-NEARBY-TALK F-35).
                "playSongs" to settings.playSongs,
                "channelSongs" to (TalkEventKind.SONG in station.events),
                "songsKept" to app.songsKept.value,
                "songsPauseOthers" to settings.songsPauseOthers,
                "thresholds" to DiagnosticFields.thresholds(settings.thresholds),
                "plan" to WalkPlanJson.toJson(s.plan),
            ),
        )
        // The day's sun goes in this record too, though it was worked out before (platform REQ-ENVIRONMENT F-16).
        app.skies.forget()
    }

    /**
     * What is read on switching to [station]: a trial says so, then the channel's greeting in the app's language;
     * null when there's neither (a channel without the app's language isn't read, platform REQ-LANGUAGES D-8).
     */
    private fun greetingOf(station: Station): String? = (trialNotice(station) + station.greeting.orEmpty()).ifBlank { null }

    private fun trialNotice(station: Station) = if (station.source?.trial == true) {
        localized("審査前の試用のチャンネルです。", "This is a channel on trial before review. ", "这是审核前试用的频道。", "심사 전 체험 중인 채널입니다. ")
    } else {
        ""
    }

    private fun onLocation(location: Location) {
        val s = session ?: return
        lastLocation = location
        if (location.hasBearing() && location.speed >= MIN_HEADING_SPEED) lastHeading = location.bearing
        // The greeting is made before the spot search: the spots around it must be measured from here, not from where
        // the last search was (the last walk's, when this one starts somewhere else).
        app.spots.moveTo(location)
        val riding = s.onLocation(location)
        app.diagnostics.event(
            "location",
            "lat" to location.latitude, "lon" to location.longitude,
            "accuracyM" to location.accuracy.toDouble(), "speed" to location.speed.toDouble(),
            "distanceM" to s.distanceM.toInt(),
        )
        riding?.let { onRidingChange(s, location, it) }
        app.feed.update(s)
        lifecycleScope.launch {
            if (!greeted) {
                greeted = true
                refreshWeather(location)
                talk {
                    if (app.stations.current.value.talksOn(TalkEventKind.START)) speakLine(app.narration.line(TalkEvent.Start, s, weather))
                    // The channel's own cues for the start come after the greeting (API-CHANNEL-PACKAGE `event: start`).
                    eventCues(s, CueEvent.START, EventSubject(TalkEvent.Start))
                }
                greetingDone = true
            }
            try {
                val updatesBefore = app.spots.updates
                app.spots.onLocation(location)
                // Looking up every channel's materials for each spot is for the record only.
                if (app.spots.updates != updatesBefore && app.diagnostics.recording) {
                    app.diagnostics.event(
                        "spot_search",
                        listOf(
                            "lat" to location.latitude, "lon" to location.longitude,
                            "source" to app.spots.source?.name?.lowercase(),
                        ) + DiagnosticFields.spotSearch(
                            app.spots.spots.value.map { it to it.distanceFrom(location) },
                            app.spots.facilities.value,
                            app.stations.current.value,
                            app.stations.all,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                // The walk ended while the search waited or ran; not a failed search.
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Spot search failed", e)
                // `fallback` when kept spots from nearby are shown instead.
                app.diagnostics.event("spot_search_failed", "error" to e.toString(), "source" to app.spots.source?.name?.lowercase())
            }
            refreshLocalEvents(s)
            app.references.around(LatLon(location.latitude, location.longitude))
            checkResearch(s, location)
            local?.let { feed ->
                try {
                    feed.onLocation(location.latitude, location.longitude)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Local materials fetch failed", e)
                }
            }
            maybeTalk()
        }
    }

    /**
     * How the talk keeps to a place the user picked (platform REQ-REQUESTS D-19・D-20). Its spans go in the record as
     * quiet ones (`quiet_start`・`quiet_end` with `why`), left out of the silent share like the safety ones (F-39).
     */
    private fun destinationMode(s: WalkSession, location: Location, now: Long): DestinationMode {
        val mode = app.destinationFocus.mode(LatLon(location.latitude, location.longitude))
        val why = DestinationModeRecord.why(mode)
        if (why != s.quietWhy) {
            s.quietSince?.let { since -> app.diagnostics.event("quiet_end", "why" to s.quietWhy, "ms" to now - since) }
            if (why != null) app.diagnostics.event("quiet_start", "why" to why)
            s.quietWhy = why
            s.quietSince = if (why != null) now else null
        }
        return mode
    }

    /** Says what [TalkDecider] finds worth saying right now, if anything. */
    private suspend fun maybeTalk() {
        val s = session ?: return
        // The silence counts from when the air went free (platform REQ-NEARBY-TALK D-7・F-41).
        val now = System.currentTimeMillis()
        val spokeAt = s.lastSpokeAt
        if (s.noteAir(onAir(), now)) app.diagnostics.event("air_end", "onAirMs" to now - spokeAt)
        val location = lastLocation ?: return
        app.skies.watch()
        // Let the current line finish before starting another.
        if (app.speaker.isSpeaking) return
        val station = app.stations.current.value

        val mode = destinationMode(s, location, now)
        val situation = situation(s, location, station, now, mode)
        // The nearest spot a little ahead gets its narration made and reviewed before the user comes to it, whether
        // or not it is told of ahead (platform TALK-QUALITY C-5 ③), if the gap between spot talks will have passed
        // by then: else it would be passed unsaid.
        if (TalkEventKind.SPOT in station.events && mode != DestinationMode.Stayed) {
            nearby(s, location, station, now).ahead
                .filter { it.poi.category !in station.skippedCategories }
                .filter { mode !is DestinationMode.OnTheWay || mode.along(LatLon(it.poi.lat, it.poi.lon)) }
                // On a train or a bus, only what would be said from the window (platform RIDING R-13).
                .filter { !(s.riding && s.plan.transport == Transport.TRANSIT) || TalkDecider.seenFromVehicle(it.poi) }
                .minByOrNull { it.distanceM }
                ?.takeIf { TalkDecider.spotGapOpenOnArrival(now, s.lastSpotTalkAt, situation.level.spotGapMs, it.distanceM, location.speed) }
                ?.let { makeGuideAhead(s, it.poi, it.distanceM.toInt()) }
        }
        val decision = TalkDecider.decide(situation)
        // A request's line goes before the rest but the safety turns (platform REQ-REQUESTS D-10), and a song gives
        // way to it; the parts left of a topic or a spot (sayMore) go on at the next tick.
        if (app.hasRequestLine() && TalkDecider.requestFirst(decision)) {
            talk { app.takeRequestLine()?.let { speakLine(it) } }
            return
        }
        // A season's song plays to its end (30〜60 s): the rest waits for it, but a turn in the weather (platform REQ-NEARBY-TALK F-25).
        if (app.songPlayer.isPlaying && decision !is TalkDecision.WeatherTurn) return
        if (decision != TalkDecision.Nothing) {
            app.diagnostics.event("decision", DiagnosticFields.decision(decision) + DiagnosticFields.situation(situation))
        }
        // Chats made before a spot, a facility or the weather came up are no longer of the moment (platform REQ-NEARBY-TALK D-22・F-36).
        if (decision is TalkDecision.WeatherTurn || decision is TalkDecision.SpotCue || decision is TalkDecision.Spot ||
            decision is TalkDecision.PointCue || decision is TalkDecision.Preview || decision is TalkDecision.EventPreview ||
            decision is TalkDecision.NearFacility
        ) {
            s.dropKeptChats()
        }
        // The next part of a topic or a spot's more, a short gap after the last line, before another chat (platform
        // TALK-QUALITY S-3・S-4); what comes first (a spot, the weather, a facility) still does.
        if ((decision == TalkDecision.Nothing || decision is TalkDecision.Chat) && s.hasMore && !held(s, now) &&
            (s.silentMs(now) ?: -1L) >= WalkSession.PART_GAP_MS
        ) {
            talk { sayMore(s, location, now) }
            return
        }
        when (decision) {
            is TalkDecision.WeatherTurn -> talk {
                val change = decision.change
                // A thunderstorm warning also covers the rain that comes with it.
                WeatherChangeKind.entries.filter { it >= change.kind }.forEach { s.weatherWarnedAt[it] = now }
                val line = app.narration.line(TalkEvent.WeatherTurn(change), s, weather)
                // Without earphones the spoken warning goes unheard; lightning is worth a sound.
                if (change.kind == WeatherChangeKind.THUNDER) {
                    getSystemService(NotificationManager::class.java).notify(ALERT_NOTIFICATION_ID, alertNotification(CueShow.textOf(line).orEmpty()))
                }
                speakLine(line)
            }
            is TalkDecision.Greeting -> talk {
                s.pendingGreeting = null
                speakLine(decision.line)
                // A channel chosen mid-walk shows its cues for being chosen after its greeting (API-CHANNEL-PACKAGE `event: select`).
                if (decision.select) {
                    s.pendingSelect = false
                    eventCues(s, CueEvent.SELECT, Subject.None)
                }
            }
            is TalkDecision.Regional -> talk {
                s.regionalTold = true
                app.regionalNotices.told(decision.notice, LocalDate.now().toString())
                speakLine(decision.notice.text(Languages.current))
            }
            is TalkDecision.SpotCue -> talk {
                s.lastSpotTalkAt = now
                talkAboutSpot(s, decision.poi, decision.distanceM, decision.fire)
            }
            is TalkDecision.Spot -> talk {
                s.lastSpotTalkAt = now
                talkAboutSpot(s, decision.poi, decision.distanceM)
            }
            is TalkDecision.PointCue -> talk {
                val shown = present(s, decision.fire, station)
                show(s, decision.fire, shown, spotName = null)
                if (shown.isNotEmpty()) songAfterCue(s, decision.fire, station)
                // A point's narration has its more as a spot's does (platform REQ-NEARBY-TALK F-38).
                (decision.fire.subject as? Subject.Point)?.let { keepMore(s, shown.withMore(), it.name, it.lat, it.lon) }
            }
            is TalkDecision.Preview -> talk {
                s.lastSpotTalkAt = now
                s.previewed += decision.poi.id
                app.feed.update(s)
                researchSpot(s, location, decision.poi)
                makeGuideAhead(s, decision.poi, decision.distanceM)
                // Promised a word on coming to it only where the channel says the spots (platform REQ-NEARBY-TALK F-12).
                val toldOnArrival = TalkEventKind.SPOT in station.events
                speakLine(app.narration.line(TalkEvent.Preview(decision.poi, decision.distanceM, decision.direction, toldOnArrival), s, weather))
            }
            is TalkDecision.EventPreview -> talk {
                s.lastSpotTalkAt = now
                // The AI, else the fixed line (platform REQ-LOCAL-EVENTS F-27).
                speakLine(app.narration.line(TalkEvent.EventPreview(decision.event, now), s, weather))
                told(s, decision.event, "preview", now)
            }
            is TalkDecision.Sunset -> talk {
                s.sunsetWarned = true
                speakLine(app.narration.line(TalkEvent.Sunset(decision.minutesLeft), s, weather))
            }
            is TalkDecision.NearFacility -> talk {
                val facility = decision.advice
                s.mentionedFacilities += facility.facility.id
                s.facilityMentionAt[facility.need] = now
                val direction = directionTo(location, facility)
                speakLine(app.narration.line(TalkEvent.NearFacility(facility, direction), s, weather))
            }
            is TalkDecision.Rest -> talk {
                s.markRestRemarked()
                speakLine(app.narration.line(TalkEvent.Rest(decision.minutes), s, weather))
            }
            TalkDecision.Milestone -> talk {
                s.lastMilestoneAt = now
                s.lastMilestoneDistanceM = s.distanceM
                speakLine(app.narration.line(TalkEvent.Milestone, s, weather))
                saveProgress(s)
            }
            TalkDecision.Checkpoint -> {
                s.lastMilestoneAt = now
                s.lastMilestoneDistanceM = s.distanceM
                saveProgress(s)
            }
            // While something is on air nothing comes between; else the channel's tick cues first, then a
            // chat or a season's song: a word before it, then its melody (platform REQ-NEARBY-TALK D-10, F-23, F-24).
            is TalkDecision.Chat -> if (held(s, now) || tickCues(s, station, now)) Unit else if (decision.topic == ChatTopic.SONG) talk { playSong(s, now) } else talk {
                logSongBlock(s, station, now)
                // The last spot's more first, then a chat made ahead (platform REQ-NEARBY-TALK D-23・F-38・D-22・F-36).
                if (sayMore(s, location, now)) return@talk
                // On a break, a place's story told at length, once (platform REQ-RICH-TALK F-26 ①).
                if (sayLongPlace(s, station, now)) return@talk
                if (decision.topic in ChatTopic.KEPT) {
                    sayKeptChat(s, location, decision.topic, now)
                    return@talk
                }
                s.lastChatAt = now
                s.chatSaid(decision.topic, now)
                // The same channel as the decision: a switch meanwhile mustn't leave the calendar chat without its fact.
                val fact = if (decision.topic == ChatTopic.CALENDAR) calendarFact(s, station, now) else null
                val localEvent = if (decision.topic == ChatTopic.LOCAL_EVENT) nearbyEvent(s, location, station, now) else null
                val step = if (decision.topic == ChatTopic.RESEARCHED) research?.next(now) else null
                // A story's step on a break is as long as a narration (platform REQ-RICH-TALK F-26 ②).
                val breakChars = WalkPrompts.lengthMaxChars(station.guideLength).takeIf { step?.step?.scene == STORY && s.breakSince(now) != null }
                val event = TalkEvent.Chat(decision.topic, calendar = fact, localEvent = localEvent, researched = step, at = now, maxChars = breakChars)
                val line = if (WalkCompanion.canTell(event)) app.narration.aiLine(event, s, weather) else null
                // The way come has no fact to be told once: what the AI copied from its own lines goes, and with nothing
                // else in it another chat is said instead (platform REQ-NEARBY-TALK F-16).
                val text = line?.takeIf { decision.topic == ChatTopic.ROUTE }?.let(CueShow::textOf)
                if (line != null && text != null) {
                    val unsaid = s.unsaid(text)
                    if (unsaid != text) app.diagnostics.event("repeat_dropped", "topic" to decision.topic.name, "text" to text)
                    if (unsaid.isBlank()) sayKeptChat(s, location, null, now) else speakLine(Utterance(now, unsaid, credit = creditLine(line)))
                    return@talk
                }
                if (line != null) {
                    // A researched line shows where its facts came from (platform AGENT A-31).
                    speakLine(line, step?.origins.orEmpty().map { LineSource(it.name, it.title, it.url, it.date) })
                    // Told only once the AI said it (REQ-KOYOMI F-14); recorded with the walk (F-15).
                    fact?.let { s.calendarTalked += it.id; app.diagnostics.event("calendar", "id" to it.id, "kind" to it.kind.json) }
                    // Talked of only once the AI said it (platform REQ-LOCAL-EVENTS F-26, F-32).
                    localEvent?.let { told(s, it, "chat", now) }
                    // A step is told once the AI said it (platform AGENT A-39); its sources go in the record (A-49).
                    step?.let {
                        research?.told(it, now)
                        app.diagnostics.event(
                            "researched", "thread" to it.threadIndex, "step" to it.stepIndex, "topic" to it.step.topic,
                            "sources" to it.origins.joinToString(" / ") { o -> listOfNotNull(o.name, o.title, o.url, o.date).joinToString(" ") },
                        )
                    }
                } else {
                    app.diagnostics.event("chat_unsaid", "topic" to decision.topic.name, "id" to (fact?.id ?: localEvent?.event?.id))
                }
            }
            // A channel's tick cue starts a topic: not on the way to a place picked nor at it (platform REQ-REQUESTS F-38・F-39).
            TalkDecision.Nothing -> if (mode == DestinationMode.Free) tickCues(s, station, now)
        }
    }

    /**
     * The user got on or off a vehicle (platform RIDING): recorded (R-9); on getting on, the lines
     * kept for the place left behind go (R-7). The talk goes on (R-3).
     */
    private fun onRidingChange(s: WalkSession, location: Location, change: RidingChange) {
        app.diagnostics.event(
            "riding", "riding" to change.riding, "speedKmh" to change.speedKmh,
            "lat" to location.latitude, "lon" to location.longitude,
            "distanceM" to s.distanceM.toInt(), "ridingDistanceM" to s.ridingDistanceM.toInt(),
        )
        if (!change.riding) return
        s.dropKeptChats()
        s.dropKeptMore()
    }

    /**
     * The next part kept (platform TALK-QUALITY S-3・S-4): the last spot's more if the user is still near it
     * (platform REQ-NEARBY-TALK D-23・F-38・F-39), or the next part of a chat's topic; whether one was said.
     */
    private fun sayMore(s: WalkSession, location: Location, now: Long): Boolean {
        val more = s.takeMore(now) { lat, lon -> distanceM(location, lat, lon) } ?: return false
        s.lastChatAt = now
        app.diagnostics.event("kept", "kind" to (if (more.lat != null) "more" else "part"), "spot" to more.spotName)
        speakLine(Utterance(now, more.text, more.spotName, credit = more.credit))
        return true
    }

    /**
     * The spot told of ahead gets its narration made now, after the preparer's look at it, and reviewed before the
     * user comes to it (platform TALK-QUALITY C-5 ③); coming to it meanwhile waits for it.
     */
    private fun makeGuideAhead(s: WalkSession, poi: Poi, distanceM: Int) {
        if (!aiReady() || !s.madeAhead.add(poi.id)) return
        app.guides.makeAhead(poi.id)
        val research = researchJob
        lifecycleScope.launch {
            research?.join()
            if (session !== s || poi.id in s.talkedAbout) return@launch
            try {
                // A fixed line isn't made ahead: the record has it as `guide_fixed`, or the AI's failure.
                val made = app.narration.spotGuide(poi, distanceM)
                if (made.producer == BuiltInProducers.AI_GUIDE.id) app.diagnostics.event("guide_ahead", "spot" to poi.name)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                app.diagnostics.event("guide_ahead_failed", "spot" to poi.name, "error" to e.toString())
            }
        }
    }

    /**
     * A chat made ahead, made now (and two more) if none is kept; when the last kept one is said, the
     * next ones are made while it is on air, so the next silence doesn't wait on the AI (platform REQ-NEARBY-TALK D-22・F-36).
     * No [topic]: whichever is next in turn.
     */
    private suspend fun sayKeptChat(s: WalkSession, location: Location, topic: ChatTopic?, now: Long) {
        s.lastChatAt = now
        // Standing still, a place's story comes first (platform REQ-RICH-TALK F-25).
        val stopped = s.restMinutes(now) > 0
        val kept = s.takeChat(now, stopped) ?: run {
            makeChats(s, topic, now)
            s.takeChat(now, stopped)
        }
        if (kept == null) {
            app.diagnostics.event("chat_unsaid", "topic" to topic?.name, "id" to null)
            return
        }
        s.chatSaid(kept.topic, now)
        app.diagnostics.event("kept", "kind" to "chat", "topic" to kept.topic.name, "ageMs" to now - kept.at, "left" to s.keptChatCount, "parts" to 1 + kept.rest.size)
        // A place told of is kept with what was said, for the next walk to tell it another way (platform REQ-RICH-TALK F-16).
        val area = kept.area
        if (area != null) {
            app.areaTalks.said(area.id, (listOf(kept.text) + kept.rest).joinToString(""), area.grounds, now)
            app.diagnostics.event("place", "id" to area.id, "name" to area.name, "parts" to 1 + kept.rest.size)
        }
        speakLine(Utterance(now, kept.text, credit = kept.credit, sources = area?.credits.orEmpty()))
        // The topic's next parts follow after a short gap (platform TALK-QUALITY S-3).
        s.keepRest(kept, now)
        if (s.keptChatCount == 0) lifecycleScope.launch { makeChats(s, null, System.currentTimeMillis()) }
    }

    /**
     * On a break, the first chat's turn tells a place near at the length of a narration, made now and reviewed before
     * it is said (platform REQ-RICH-TALK F-26 ①): once a break, instead of a kept chat on the same place. Dropped when
     * the user moves on meanwhile. False when none is told.
     */
    private suspend fun sayLongPlace(s: WalkSession, station: Station, now: Long): Boolean {
        val since = s.breakSince(now) ?: return false
        if (s.longPlaceBreak == since || !aiReady()) return false
        s.longPlaceBreak = since
        // A place kept short may be told at length instead.
        val area = placeFor(s, station, s.areasTalked - s.keptAreaIds()) ?: return false
        val basis = placeBasis(area, station) ?: return false
        val chars = WalkPrompts.lengthMaxChars(station.guideLength)
        val line = app.narration.aiLine(TalkEvent.Chats(listOf(ChatTopic.PLACE), now, placeVars(area, basis, long = true), partChars = chars), s, weather) ?: return false
        val parts = app.guides.lines.bundle(CueShow.textOf(line).orEmpty(), 1).firstOrNull()?.parts.orEmpty()
        val at = System.currentTimeMillis()
        if (session !== s || s.breakSince(at) != since || parts.isEmpty()) {
            app.diagnostics.event("long_place_dropped", "id" to area.id, "name" to area.name)
            return false
        }
        s.dropKeptArea(area.key)
        s.areasTalked += area.key
        s.lastChatAt = at
        s.chatSaid(ChatTopic.PLACE, at)
        app.areaTalks.said(area.key, parts.joinToString(""), basis.texts, at)
        app.diagnostics.event(
            "place", "id" to area.key, "name" to area.name, "parts" to parts.size, "maxChars" to chars, "onBreak" to true,
            "grounds" to basis.groundsLog(),
        )
        val credits = basis.credits
        val chat = WalkSession.KeptChat(parts.first(), ChatTopic.PLACE, creditLine(line), at, parts.drop(1), WalkSession.KeptArea(area.key, area.name, credits, basis.texts))
        speakLine(Utterance(at, chat.text, credit = chat.credit, sources = credits))
        s.keepRest(chat, at)
        return true
    }

    /** Asks the AI for the next chats, starting with [first], and keeps them. */
    private suspend fun makeChats(s: WalkSession, first: ChatTopic?, now: Long) {
        if (s.makingChats || session !== s) return
        val station = app.stations.current.value
        val area = placeFor(s, station)
        val topics = ChatTopic.batch(
            first, s.chatTopics, s.elapsedMs(now), app.surroundings.untold().any { it.oneLine != null }, saidAgoMs = s.chatSaidAgo(now), placeKnown = area != null,
        )
        if (topics.isEmpty()) return
        val basis = area?.takeIf { ChatTopic.PLACE in topics }?.let { placeBasis(it, station) }
        s.makingChats = true
        try {
            val place = if (area != null && basis != null) placeVars(area, basis) else null
            val line = app.narration.aiLine(TalkEvent.Chats(topics, now, place), s, weather) ?: return
            // Topics of a few parts each (platform TALK-QUALITY S-2), reviewed as a whole before they are kept (S-7).
            val made = app.guides.lines.bundle(CueShow.textOf(line).orEmpty(), topics)
            val credit = creditLine(line)
            val kept = if (area != null && basis != null) WalkSession.KeptArea(area.key, area.name, basis.credits, basis.texts) else null
            if (area != null && basis != null && basis.grounds.isNotEmpty()) app.diagnostics.event("place_grounds", "id" to area.key, "grounds" to basis.groundsLog())
            // Not chosen again on this walk while it is kept (F-15).
            if (kept != null && made.any { it.first == ChatTopic.PLACE }) s.areasTalked += kept.id
            s.keepChats(
                made.map { (topic, t) ->
                    WalkSession.KeptChat(t.parts.first(), topic, credit, now, t.parts.drop(1), area = kept?.takeIf { topic == ChatTopic.PLACE })
                },
            )
            app.diagnostics.event(
                "kept_made", "topics" to topics.joinToString(",") { it.name }, "count" to made.size,
                "parts" to made.joinToString(",") { it.second.parts.size.toString() },
            )
        } finally {
            s.makingChats = false
        }
    }

    /**
     * The town, river or road to tell of in the topic 地名と土地の話 (platform REQ-RICH-TALK F-15・F-16), or null: one the
     * channel wrote of first (REQ-AREA-MATERIALS D-5); only those when the channel takes no 参考の文章 (D-7).
     */
    private fun placeFor(s: WalkSession, station: Station, talked: Set<String> = s.areasTalked): AreaRef? {
        val texts = { a: AreaRef -> placeGrounds(a, station).map { it.text } }
        val areas = nearReferences().areas.let { all -> if (station.manifest.guideRefs) all else all.filter { texts(it).isNotEmpty() } }
        return app.areaTalks.choose(areas, talked, texts)
    }

    /** The channel's texts about [area], as they are given to the AI: a place is known to have been told from them by the same ones (F-16). */
    private fun placeGrounds(area: AreaRef, station: Station): List<Ground> =
        AreaGrounding.collect(area.materialSubject(), station, maxChars = PLACE_CHARS)

    /**
     * The 参考の文章 around, with only the towns, rivers and roads near where one is, nearest first (platform
     * REQ-RICH-TALK F-15): a tile is some 5 km across. None of those before the first fix.
     */
    private fun nearReferences(): SpotReferences {
        val refs = app.references.current
        val at = lastLocation ?: return refs.copy(areas = emptyList())
        return refs.near(at.latitude, at.longitude)
    }

    /**
     * What a place is told from (REQ-AREA-MATERIALS D-4): the channel's texts about it first, then its history, or its
     * summary when it has none (REQ-RICH-TALK F-15), all within [PLACE_CHARS]; no 参考の文章 when the channel takes none
     * (D-7). Null when there is nothing.
     */
    private fun placeBasis(area: AreaRef, station: Station): PlaceBasis? {
        val grounds = placeGrounds(area, station)
        val left = PLACE_CHARS - grounds.sumOf { it.text.length }
        val refs = if (!station.manifest.guideRefs || left < SpotReferences.MIN_TEXT) emptyList() else {
            val history = area.refs.filter { it.part == SpotRef.Part.HISTORY }
            SpotReferences.fit(history.ifEmpty { area.refs.filter { it.part == SpotRef.Part.SUMMARY } }, left)
        }
        return PlaceBasis(grounds, refs).takeIf { grounds.isNotEmpty() || refs.isNotEmpty() }
    }

    /** `place` of `companion/events/chat` (F-15・F-16): what was said of it on an earlier walk, so that it is told another way. */
    private fun placeVars(area: AreaRef, basis: PlaceBasis, long: Boolean = false): Map<String, Any?> = mapOf(
        "name" to area.name,
        "kind" to area.kind.label(),
        "grounds" to basis.grounds.map { mapOf("text" to it.text.replace('<', '＜').replace('>', '＞'), "source" to it.producerName.replace('<', '＜').replace('>', '＞')) }.ifEmpty { null },
        "items" to GuidePrompt.refItems(basis.refs)?.get("items"),
        "before" to app.areaTalks.before(area.key, basis.texts)?.replace('<', '＜')?.replace('>', '＞'),
        "long" to long,
    )

    private fun distanceM(location: Location, lat: Double, lon: Double): Double {
        val out = FloatArray(1)
        Location.distanceBetween(location.latitude, location.longitude, lat, lon, out)
        return out[0].toDouble()
    }

    /** Speech, a studio's audio (in the speaker's queue) or a season's song: nothing comes between while one plays (API-CHANNEL-PACKAGE「語りの合間のきっかけ」). */
    private fun onAir(): Boolean = app.speaker.speaking.value || app.speaker.isSpeaking || app.songPlayer.isPlaying

    /** Small talk waits: something is on air, or a card without a voice is still to be read (platform REQ-LANGUAGES D-9). */
    private fun held(s: WalkSession, now: Long): Boolean = onAir() || s.silentCardUp(now)

    /**
     * Between the companion's lines (API-CHANNEL-PACKAGE「語りの合間のきっかけ」): with nothing on air and
     * the talk level's silence since the air went free (each cue's `gapMin` on top, since the last line), the channel's tick cues in
     * turn, its shorthand ones too (a studio first, then a note; platform API-MATERIALS「省略形の展開」),
     * showing the first that comes to something.
     */
    private suspend fun tickCues(s: WalkSession, station: Station, now: Long): Boolean {
        val since = now - s.lastSpokeAt
        val silent = s.silentMs(now)
        if (held(s, now) || silent == null || silent < TalkLevel.of(station.talkLevel).silenceMs || s.justSwitched(now)) return false
        return talking.firstShown(
            fires = { app.cueFinder.events(station.id, station.cueMedia, CueEvent.TICK, Subject.None, s.shownCues, now, sinceSpokeMs = since) },
            present = { present(s, it, station) },
            // Counted even when it came to nothing, so it isn't tried (nor the AI asked) again on every tick.
            nothing = { app.cueFinder.record(it, s.shownCues, now) },
            show = { fire, shown -> show(s, fire, shown, spotName = null) },
        )
    }

    /**
     * People's own words from a cue, read out as they are with the source first, then a studio's audio (API-MATERIALS P-8).
     * Called with the turn to talk, as [show] is.
     */
    private fun speakLocal(reading: LocalReading) {
        // The walk ended while it was being chosen: no words, so no audio either.
        if (session == null) return
        val r = reading.reading
        app.diagnostics.event("local", "kind" to if (r is Reading.OfNote) "note" else "studio", "silent" to r.silent)
        // In another language than the app's: only its card, no voice (platform REQ-LANGUAGES D-9).
        if (r.silent) {
            val now = System.currentTimeMillis()
            app.feed.add(Utterance(now, reading.text, local = r))
            session?.silentCardShown(now)
            return
        }
        speakLine(Utterance(System.currentTimeMillis(), reading.text, local = r))
        // Right after its words, and before whatever is said next.
        (r as? Reading.OfStudio)?.audio?.let(app.speaker::play)
    }

    /**
     * What [TalkDecider] reads, as of [now]. Only lookups, no decisions: a channel's
     * cues and earlier visits are looked up for the spots within reach only, as they always were.
     */
    /**
     * A regional channel to tell of now, if the setting allows (platform REQ-REGIONAL-CHANNELS F-8・F-10・F-12): once a
     * day a channel and one a walk, never the one in use. The opening greeting goes first: nothing is told until it has been said.
     */
    private fun regionalNotice(s: WalkSession, station: Station): RegionalNotice? {
        if (!greetingDone || !app.settings.settings.value.regionalNotices) return null
        return app.regionalNotices.due(app.regional.value, station.id, LocalDate.now().toString(), s.regionalTold)
    }

    private fun situation(s: WalkSession, location: Location, station: Station, now: Long, mode: DestinationMode = DestinationMode.Free): TalkSituation {
        val nearby = nearby(s, location, station, now)
        // On the way to a place picked, only the spots along the way (platform REQ-REQUESTS F-38).
        val along = { poi: Poi -> mode !is DestinationMode.OnTheWay || mode.along(LatLon(poi.lat, poi.lon)) }
        val songBlock = songBlock(s, station, now)
        return TalkSituation(
            now = now,
            weather = weather,
            limits = app.settings.settings.value.thresholds,
            sunsetAt = app.skies.sun(Instant.ofEpochMilli(now))?.sunset?.toEpochMilli(),
            level = TalkLevel.of(station.talkLevel),
            events = station.events,
            preferredCategories = station.preferredCategories,
            skippedCategories = station.skippedCategories,
            landmarksFirst = app.profile.landmarksFirst,
            landmarkNear = nearby.landmarkNear,
            spots = nearby.spots.filter { along(it.poi) },
            cuedAhead = nearby.cuedAhead && mode !is DestinationMode.OnTheWay,
            facilities = app.spots.facilities.value.map { it to it.distanceFrom(location) },
            pointCue = nearby.pointCue,
            pointCueReachedAt = nearby.pointCueReachedAt,
            elapsedMs = s.elapsedMs(now),
            distanceM = s.distanceM,
            restMinutes = s.restMinutes(now),
            restRemarked = s.restRemarked,
            lastSpokeAt = s.lastSpokeAt,
            silentMs = if (onAir()) null else s.silentMs(now),
            lastSpotTalkAt = s.lastSpotTalkAt,
            lastMilestoneAt = s.lastMilestoneAt,
            lastMilestoneDistanceM = s.lastMilestoneDistanceM,
            sunsetWarned = s.sunsetWarned,
            weatherWarnedAt = s.weatherWarnedAt.toMap(),
            mentionedFacilities = s.mentionedFacilities.toSet(),
            facilityMentionAt = s.facilityMentionAt.toMap(),
            pendingGreeting = s.pendingGreeting,
            regionalNotice = regionalNotice(s, station),
            pendingSelect = s.pendingSelect,
            justSwitched = s.justSwitched(now),
            // Told of ahead: only a notable spot (platform REQ-NEARBY-TALK F-10), once.
            ahead = nearby.ahead.filter {
                TalkEventKind.PREVIEW in station.events && it.poi.notability >= TalkDecider.PREVIEW_NOTABILITY && it.poi.id !in s.previewed && along(it.poi)
            },
            aiReady = aiReady(),
            lastChatAt = s.lastChatAt,
            chatTopics = s.chatTopics.toList(),
            chatSaidAgo = s.chatSaidAgo(now),
            nearbyKnown = app.surroundings.untold().any { it.oneLine != null },
            placeKnown = placeFor(s, station) != null,
            songReady = songBlock == null,
            songFirst = s.songsPlayed == 0,
            calendarKnown = calendarFact(s, station, now) != null,
            localEventKnown = TalkEventKind.CHAT in station.events && nearbyEvent(s, location, station, now) != null,
            researchedKnown = research?.next(now) != null,
            eventAhead = eventAhead(s, location, station, now).takeIf { mode == DestinationMode.Free },
            riding = s.riding,
            transit = s.plan.transport == Transport.TRANSIT,
            destination = mode,
        )
    }

    /**
     * The spots within reach (their cues and earlier visits looked up), the point cue and the spots
     * ahead: worked out again only when the location, the spots or the walk's record of them change,
     * not on every tick (platform REQ-NEARBY-TALK N-5).
     */
    private fun nearby(s: WalkSession, location: Location, station: Station, now: Long): Nearby {
        // The location and the spot list by identity: each update is a new object, and comparing the lists would cost what the memo saves.
        val key = listOf<Any?>(
            System.identityHashCode(location), System.identityHashCode(app.spots.spots.value), station.key,
            s.talkedAbout.size, s.visits.size, s.shownCues.size, s.previewed.size, s.plan,
        )
        nearbyMemo?.let { (k, v) -> if (k == key) return v }
        val media = station.materials?.media
        val spots = station.talkable(app.spots.spots.value)
            .map { it to it.distanceFrom(location) }
            // Within reach, a spot a cue names reached a little earlier (REQ-CHANNEL-CONTROLS F-9a), or a spot told of
            // ahead a little wider (platform REQ-NEARBY-TALK F-11).
            .filter { (poi, d) ->
                d <= TalkDecider.ANNOUNCE_RADIUS_M || (poi.id in s.cueReached && d <= TalkDecider.CUE_KEEP_RADIUS_M) ||
                    (poi.id in s.previewed && d <= TalkDecider.PREVIEWED_REACH_M)
            }
            .map { (poi, d) ->
                val already = poi.id in s.talkedAbout || s.visits.any { it.matches(poi) }
                val visits = if (already) emptyList() else app.history.visitsTo(poi, excludingWalk = s.id)
                val last = visits.firstOrNull()
                val cue = if (already) null else media?.let { app.cueFinder.spot(station.id, it, PoiSubject(poi, d.toInt()), s.shownCues, now) }
                if (cue != null && d <= TalkDecider.ANNOUNCE_RADIUS_M) s.cueReached.getOrPut(poi.id) { now }
                NearbySpot(
                    poi, d, already,
                    visitedBefore = visits.any { it.told },
                    visitedRecently = last != null && now - last.at < RECENT_VISIT_MS,
                    cue = cue,
                    planned = s.plan.stops.any { it.poiId == poi.id },
                    cueReachedAt = s.cueReached[poi.id],
                    previewed = poi.id in s.previewed,
                )
            }
        val inside = media?.let { app.cueFinder.point(station.id, it, location.latitude, location.longitude, s.shownCues, now) }
        if (inside != null && s.pointsReached.none { it.first.key == inside.key }) s.pointsReached += inside to now
        val pointCue = keptPoint(s, location, now, inside) ?: inside
        val pointCueReachedAt = s.pointsReached.firstOrNull { it.first.key == pointCue?.key }?.second
        return Nearby(spots, pointCue, pointCueReachedAt, ahead(s, location, station, now), landmarkNear(s, location, station, now), cuedAhead(s, location, station, now))
            .also { nearbyMemo = key to it }
    }

    /**
     * The first point cue come into and not yet shown, while within [TalkDecider.CUE_KEEP_MS] of coming into it and
     * [TalkDecider.CUE_KEEP_RADIUS_M] of its point (REQ-CHANNEL-CONTROLS F-9a): a talk on air when the user passed it
     * doesn't lose it. The point the user is [inside] keeps the time it was come into, however long ago: standing there
     * isn't coming into it again.
     */
    private fun keptPoint(s: WalkSession, location: Location, now: Long, inside: CueFire?): CueFire? {
        s.pointsReached.removeAll { (fire, at) -> fire.key in s.shownCues || (now - at > TalkDecider.CUE_KEEP_MS && fire.key != inside?.key) }
        return s.pointsReached.firstOrNull { (fire, at) ->
            if (now - at > TalkDecider.CUE_KEEP_MS) return@firstOrNull false
            val t = fire.cue.trigger as? io.github.duwenji.yorisoi.core.format.Trigger.Point ?: return@firstOrNull false
            val d = FloatArray(1).also { Location.distanceBetween(location.latitude, location.longitude, t.lat, t.lon, it) }[0]
            d <= TalkDecider.CUE_KEEP_RADIUS_M
        }?.first
    }

    /**
     * Whether a spot a cue names, not talked of on this walk, is in front past the spots within reach and up to
     * [TalkDecider.PREVIEW_RADIUS_M] (TalkSituation.cuedAhead; REQ-CHANNEL-CONTROLS F-8). Passed or turned away from, it isn't.
     */
    private fun cuedAhead(s: WalkSession, location: Location, station: Station, now: Long): Boolean {
        val media = station.materials?.media ?: return false
        if (!location.hasBearing() || location.speed < MIN_HEADING_SPEED) return false
        return station.talkable(app.spots.spots.value).any { poi ->
            if (poi.id in s.talkedAbout || s.visits.any { it.matches(poi) }) return@any false
            val d = poi.distanceFrom(location)
            if (d <= TalkDecider.ANNOUNCE_RADIUS_M || d > TalkDecider.PREVIEW_RADIUS_M) return@any false
            val target = Location("").apply { latitude = poi.lat; longitude = poi.lon }
            relativeDirection(location.bearing, location.bearingTo(target)) == "前方" &&
                app.cueFinder.spot(station.id, media, PoiSubject(poi, null), s.shownCues, now)?.cue?.trigger is io.github.duwenji.yorisoi.core.format.Trigger.Spot
        }
    }

    /** Whether a well-known spot not yet talked of is near, where those come first (TalkSituation.landmarkNear). */
    private fun landmarkNear(s: WalkSession, location: Location, station: Station, now: Long): Boolean {
        if (!app.profile.landmarksFirst) return false
        return station.talkable(app.spots.spots.value).any { poi ->
            SpotChooser.isLandmark(poi) && poi.category !in station.skippedCategories && poi.distanceFrom(location) <= TalkDecider.LANDMARK_NEAR_M &&
                poi.id !in s.talkedAbout && s.visits.none { it.matches(poi) } &&
                app.history.visitsTo(poi, excludingWalk = s.id).firstOrNull()?.let { now - it.at < RECENT_VISIT_MS } != true
        }
    }

    /**
     * The local events around, from the operator's tiles, on a channel that talks of them in chats or
     * ahead (platform REQ-LOCAL-EVENTS F-23, F-25, API-SPOT-TILES AP-9); none can't be had is no error.
     */
    private suspend fun refreshLocalEvents(s: WalkSession) {
        val events = app.stations.current.value.events
        if (TalkEventKind.LOCAL_EVENT !in events || (TalkEventKind.CHAT !in events && TalkEventKind.PREVIEW !in events)) {
            s.localEvents = emptyList()
            return
        }
        val before = s.localEvents.map { it.id }.toSet()
        s.localEvents = try {
            app.spots.localEvents()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Local events fetch failed", e)
            return
        }
        val ids = s.localEvents.map { it.id }.toSet()
        if (ids != before) app.diagnostics.event("local_events", "count" to ids.size, "ids" to ids.sorted().joinToString(","))
    }

    /** The nearest local event held now within 1km, not talked of on this walk (platform REQ-LOCAL-EVENTS F-24, F-25). */
    private fun nearbyEvent(s: WalkSession, location: Location, station: Station, now: Long): NearbyLocalEvent? {
        if (TalkEventKind.LOCAL_EVENT !in station.events) return null
        return LocalEvents.nearby(s.localEvents, LatLon(location.latitude, location.longitude), now, heading(location), s.eventsTalked)
            .firstOrNull { research?.covers(it.event.name) != true }
    }

    /**
     * Prepares the walk's threads (platform AGENT A-32): when it starts, when the municipality changes and after
     * a channel switch, looked at once a minute at most. One preparation at a time, off the walk's decisions.
     */
    /** The spots around for a preparation (platform AGENT A-12), with the nearest ones' 一言 when the channel uses 参考の文章. */
    private fun aroundForPrep(here: LatLon, location: Location, station: Station): List<io.github.duwenji.yorisoi.kit.geo.NearbyHighlight> {
        val picked = NearbyHighlights.pick(station.talkable(app.spots.spots.value), here, heading(location), max = 20)
        return if (station.manifest.guideRefs) NearbyHighlights.withOneLines(picked, app.references.current) else picked
    }

    private fun checkResearch(s: WalkSession, location: Location) {
        val r = research ?: return
        val now = System.currentTimeMillis()
        if (researchJob?.isActive == true || (now - researchCheckedAt < RESEARCH_CHECK_MS && !researchSwitched)) return
        researchCheckedAt = now
        val station = app.stations.current.value
        val settings = app.settings.settings.value
        val policy = ResearchPolicy.of(station, settings.researchTalk, settings.researchWeb)?.takeIf { it.scenes.isNotEmpty() } ?: return
        if (!aiReady()) return
        researchJob = lifecycleScope.launch(Dispatchers.Default) {
            val municipality = app.agent.municipalityAt(location.latitude, location.longitude) ?: return@launch
            val trigger = when {
                researchSwitched -> Trigger.CHANNEL_CHANGED
                r.municipality == null -> Trigger.STARTED
                r.municipality?.code != municipality.code -> Trigger.MUNICIPALITY_CHANGED
                else -> return@launch
            }
            researchSwitched = false
            val at = Instant.ofEpochMilli(now)
            val today = at.atOffset(ZoneOffset.ofHours(9)).toLocalDate()
            val events = if (TalkEventKind.LOCAL_EVENT in station.events) {
                LocalEvents.nearby(s.localEvents, LatLon(location.latitude, location.longitude), now, heading(location), s.eventsTalked)
            } else emptyList()
            val facts = Research.Facts(
                station = station,
                policy = policy,
                municipality = municipality,
                today = today,
                timeOfDay = r.timeOfDay(at, app.skies.sun(at)),
                situation = "散歩の途中（歩き始めて${s.elapsedMs(now) / 60_000}分、${(s.distanceM / 100).toInt() * 100}m）${if (s.riding) "。今は乗り物で移動中" else ""}",
                talked = (r.topics() + s.chatTopics.takeLast(10).map { it.label }).distinct(),
                channelTopics = station.slot(Slot.COMPANION_TOPICS),
                koyomi = app.koyomi.on(today),
                weather = weather,
                sunsetAt = app.skies.sun(at)?.sunset?.toEpochMilli(),
                events = events,
                // For a thread of the land's story (platform REQ-RICH-TALK F-22): the spots around and ahead, and the areas.
                around = aroundForPrep(LatLon(location.latitude, location.longitude), location, station),
                references = nearReferences(),
                outsideRegion = station.outsideRegion(location.latitude, location.longitude),
            )
            try {
                val outcome = r.prepare(trigger, facts)
                app.diagnostics.event("prep_outcome", "trigger" to trigger.name, "municipality" to municipality.name, "outcome" to outcome.toString().take(200))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Preparing the walk's threads failed", e)
                app.diagnostics.event("prep_failed", "trigger" to trigger.name, "error" to e.toString())
            }
        }
    }

    /**
     * Prepares a spot told of ahead for its narration (platform AGENT A-32 ③・A-41), off the walk's decisions. A
     * preparation for the walk's threads runs first; a spot's waits for none and is simply not made then. The job, or
     * null when none is made; the place the user heads for is looked up the same way, its official site read whatever its
     * kind (platform REQ-REQUESTS F-27, AGENT A-59).
     */
    private fun researchSpot(s: WalkSession, location: Location, poi: Poi, destination: Boolean = false): Job? {
        val r = research ?: return null
        val station = app.stations.current.value
        val settings = app.settings.settings.value
        val policy = ResearchPolicy.of(station, settings.researchTalk, settings.researchWeb)?.takeIf { it.spot } ?: return null
        if (researchJob?.isActive == true || !aiReady() || app.agent.spotHint(poi.id) != null) return null
        val now = System.currentTimeMillis()
        // Its Wikipedia text, when the tiles have none, is asked of the relay meanwhile (platform REQ-SPOT-REFERENCES F-29).
        if (station.manifest.guideRefs) app.references.lookUp(poi)
        return lifecycleScope.launch(Dispatchers.Default) {
            val municipality = app.agent.municipalityAt(location.latitude, location.longitude) ?: return@launch
            val at = Instant.ofEpochMilli(now)
            val today = at.atOffset(ZoneOffset.ofHours(9)).toLocalDate()
            val facts = Research.Facts(
                station = station, policy = policy, municipality = municipality, today = today, timeOfDay = r.timeOfDay(at, app.skies.sun(at)),
                situation = "", talked = s.chatTopics.takeLast(10).map { it.label }, channelTopics = station.slot(Slot.COMPANION_TOPICS),
                koyomi = emptyList(), weather = null, events = emptyList(), references = nearReferences(),
                outsideRegion = station.outsideRegion(location.latitude, location.longitude),
            )
            // The spots around with their distance, direction and side, the one ahead among them (kit-geo NearbyHighlights).
            val here = LatLon(location.latitude, location.longitude)
            val around = aroundForPrep(here, location, station)
                .let { list -> if (list.any { it.poi.id == poi.id }) list else list + NearbyHighlights.pick(listOf(poi), here, heading(location), radiusM = Double.MAX_VALUE) }
                .map { if (it.poi.id == poi.id) it.copy(side = "ahead") else it }
            try {
                val outcome = r.prepareSpot(facts, poi, around, destination)
                app.diagnostics.event("prep_spot", "spot" to poi.name, "outcome" to (outcome?.toString()?.take(400) ?: "no sources"), "hint" to (app.agent.spotHint(poi.id) != null))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Preparing for a spot failed", e)
                app.diagnostics.event("prep_failed", "trigger" to "SPOT_AHEAD", "error" to e.toString())
            }
        }.also { researchJob = it }
    }

    /** A local event's venue ahead within 300m, while walking (platform REQ-LOCAL-EVENTS F-27). */
    private fun eventAhead(s: WalkSession, location: Location, station: Station, now: Long): NearbyLocalEvent? {
        val heading = heading(location) ?: return null
        if (TalkEventKind.LOCAL_EVENT !in station.events || TalkEventKind.PREVIEW !in station.events) return null
        return LocalEvents.ahead(s.localEvents, LatLon(location.latitude, location.longitude), heading, now, s.eventsTalked)
    }

    /** The way the user walks, when the location knows it. */
    private fun heading(location: Location): Double? =
        location.bearing.toDouble().takeIf { location.hasBearing() && location.speed >= MIN_HEADING_SPEED }

    /** Keeps a local event talked of with the walk and in the detailed record (platform REQ-LOCAL-EVENTS F-32). */
    private fun told(s: WalkSession, nearby: NearbyLocalEvent, how: String, now: Long) {
        val e = nearby.event
        s.tell(e, how, now)
        app.diagnostics.event(
            "local_event",
            "how" to how, "id" to e.id, "name" to e.name, "precision" to e.precision.name.lowercase(),
            "distanceM" to nearby.distanceM, "publisher" to e.source.publisher, "dataset" to e.source.dataset, "license" to e.source.license,
        )
    }

    /** The calendar fact a chat would tell now, or null (platform REQ-KOYOMI F-10〜F-12). */
    private fun calendarFact(s: WalkSession, station: Station, now: Long): KoyomiFact? {
        if (TalkEventKind.CALENDAR !in station.events) return null
        val today = Instant.ofEpochMilli(now).atOffset(ZoneOffset.ofHours(9)).toLocalDate()
        // The facts the walk's threads tell are theirs (platform AGENT A-40).
        val facts = app.koyomi.on(today).filterNot { research?.covers(it.name) == true }
        return CalendarChoice.pick(facts, station.calendarPrefer.map { it.json }.toSet(), station.calendarSkip.map { it.json }.toSet(), s.calendarTalked)
    }

    /**
     * Why a season's song can't be played now, or null when it can (platform REQ-NEARBY-TALK F-23, F-26,
     * F-27, F-34): the user and the channel allow it, the walk does (the songs so far), no call is on,
     * nor another app's music unless the user lets the song pause it, and a song of the season is kept.
     */
    private fun songBlock(s: WalkSession, station: Station, now: Long): SongBlock? {
        if (!app.settings.settings.value.playSongs) return SongBlock.OFF
        if (TalkEventKind.SONG !in station.events) return SongBlock.CHANNEL
        SongMoment.block(s.songsPlayed, s.lastSongAt, now)?.let { return it }
        if (!app.songPlayer.mayPlay(pauseOthers())) return if (inCall()) SongBlock.CALL else SongBlock.OTHER_AUDIO
        // A spot to say within the song's length would be passed while it plays (platform REQ-NEARBY-TALK F-23).
        if (spotSoon(s, station)) return SongBlock.SPOT_SOON
        val song = app.songs.pick(SongMoment.timeOfDay(app.skies.at(null, Instant.ofEpochMilli(now)).time), SongMoment.weather(weather), app.songs.recentlyPlayed())
        return if (song == null) SongBlock.NO_SONG else null
    }

    /**
     * Whether a spot not talked of on this walk is within reach, or within reach of where the user may be at the end of
     * a song (platform REQ-NEARBY-TALK F-23): it would be passed while the song plays to its end (F-25). Stopped, the
     * user may set off during the song: at least [movingSpeedMps], the way last gone, or any way before the first move.
     */
    private fun spotSoon(s: WalkSession, station: Station): Boolean {
        val location = lastLocation ?: return false
        val moving = location.hasBearing() && location.speed >= MIN_HEADING_SPEED
        val heading = if (moving) location.bearing else lastHeading
        val reach = TalkDecider.ANNOUNCE_RADIUS_M + maxOf(if (moving) location.speed else 0f, movingSpeedMps(s)) * SONG_MAX_SEC
        return station.talkable(app.spots.spots.value).any { poi ->
            if (poi.id in s.talkedAbout || poi.category in station.skippedCategories || s.visits.any { it.matches(poi) }) return@any false
            val d = poi.distanceFrom(location)
            if (d <= TalkDecider.ANNOUNCE_RADIUS_M) return@any true
            if (d > reach) return@any false
            if (heading == null) return@any true
            val target = Location("").apply { latitude = poi.lat; longitude = poi.lon }
            relativeDirection(heading, location.bearingTo(target)) == "前方"
        }
    }

    /** The speed the user goes at once moving, for what a song's length takes them past (platform REQ-NEARBY-TALK F-23). */
    private fun movingSpeedMps(s: WalkSession): Float = if (s.plan.transport == Transport.BICYCLE) CYCLING_MPS else WALKING_MPS

    /** A call is on: the phone isn't in its normal audio mode (as [io.github.duwenji.yorisoi.kit.songs.SongPlayer.mayPlay] reads it). */
    private fun inCall(): Boolean = getSystemService(AudioManager::class.java).mode != AudioManager.MODE_NORMAL

    /** Why no song came with this chat, once until the reason changes (platform REQ-NEARBY-TALK F-35). */
    private fun logSongBlock(s: WalkSession, station: Station, now: Long) {
        val block = songBlock(s, station, now)
        if (block == null || block == songBlockLogged) return
        songBlockLogged = block
        app.diagnostics.event("song_unready", "reason" to block.json)
    }

    /** Whether the AI can be asked now: set up, and within its hour's limit (platform REQ-NEARBY-TALK F-17, REQ-KOYOMI F-43). */
    private fun aiReady(): Boolean = app.settings.settings.value.isConfigured && !app.guides.limitReached()

    /**
     * A season's song: the AI's word before it (else the fixed one, F-24), then the melody once the
     * word has been read out. Played in the background, so the walk's decisions go on and can stop it.
     */
    private suspend fun playSong(s: WalkSession, now: Long) {
        s.lastChatAt = now
        s.chatSaid(ChatTopic.SONG, now)
        val timeOfDay = SongMoment.timeOfDay(app.skies.at(null, Instant.ofEpochMilli(now)).time)
        val songWeather = SongMoment.weather(weather)
        val song = app.songs.pick(timeOfDay, songWeather, app.songs.recentlyPlayed())
        val file = song?.let(app.songs::fileOf)
        if (song == null || file == null || !app.songPlayer.mayPlay(pauseOthers())) return
        s.songsPlayed++
        s.lastSongAt = now
        app.songs.played(song)
        app.diagnostics.event("song", "song" to song.id, "why" to "season", "points" to app.songs.points(song, timeOfDay, songWeather))
        // Without the AI (or past its hour's limit), the fixed word, not a call that can only fail (REQ-KOYOMI F-43).
        val intro = if (aiReady()) app.narration.aiLine(TalkEvent.Chat(ChatTopic.SONG, song.titleIn(), songNote = song.note), s, weather) else null
        if (intro != null) {
            speakLine(intro)
        } else {
            val season = when (SongSeason.now(now)) {
                "spring" -> localized("春", "spring", "春", "봄")
                "summer" -> localized("夏", "summer", "夏", "여름")
                "autumn" -> localized("秋", "autumn", "秋", "가을")
                else -> localized("冬", "winter", "冬", "겨울")
            }
            speakLine(app.prompts.render(WalkPrompts.Fallback.of(WalkPrompts.Fallback.SONG, Languages.current), mapOf("season" to season, "title" to song.titleIn())))
        }
        lifecycleScope.launch {
            app.speaker.speaking.first { !it }
            if (session === s) app.songPlayer.play(file, pauseOthers())
        }
    }

    /**
     * The operator's song a cue names, once what the cue said has been read out (platform REQ-NEARBY-TALK F-42): the
     * place is its reason, so neither the season nor the last walk's songs count, and no word goes before it. What
     * keeps it from playing is asked then, not before the talk; one that can't play isn't played later.
     */
    private fun songAfterCue(s: WalkSession, fire: CueFire, station: Station) {
        val id = fire.cue.song ?: return
        lifecycleScope.launch {
            app.speaker.speaking.first { !it }
            if (session !== s) return@launch
            val block = placeSongBlock(s, station)
            val song = app.songs.named(id)
            val file = song?.let(app.songs::fileOf)
            if (block != null || song == null || file == null) {
                app.diagnostics.event("song_unready", "reason" to (block ?: SongBlock.NO_SONG).json, "song" to id, "cue" to fire.key)
                return@launch
            }
            s.songsPlayed++
            s.lastSongAt = System.currentTimeMillis()
            app.songs.played(song)
            app.diagnostics.event("song", "song" to song.id, "why" to "cue", "cue" to fire.key)
            app.songPlayer.play(file, pauseOthers())
        }
    }

    /**
     * Why a cue's song can't play now, or null when it can: as [songBlock], without the gap, the choice of a song and
     * the spots near (F-42). In a town some spot always is, and none is lost: after the cue's talk the others wait for
     * the gap between spots anyway, longer than a song, and one with a cue is kept for a while after it is passed.
     */
    private fun placeSongBlock(s: WalkSession, station: Station): SongBlock? = when {
        !app.settings.settings.value.playSongs -> SongBlock.OFF
        TalkEventKind.SONG !in station.events || app.stations.current.value.key != station.key -> SongBlock.CHANNEL
        TalkLevel.of(station.talkLevel) == TalkLevel.QUIET -> SongBlock.QUIET
        else -> SongMoment.blockAtPlace(s.songsPlayed)
            ?: if (app.songPlayer.mayPlay(pauseOthers())) null else if (inCall()) SongBlock.CALL else SongBlock.OTHER_AUDIO
    }

    /** Whether a song may pause another app's music or video (platform REQ-NEARBY-TALK F-26, D-17). */
    private fun pauseOthers(): Boolean = app.settings.settings.value.songsPauseOthers

    /**
     * The spots a little ahead, while walking: in front, past the spots within reach and up to
     * [TalkDecider.PREVIEW_RADIUS_M], not talked about on this walk, nor visited less than a day ago. The nearest
     * gets its narration made ahead (platform TALK-QUALITY C-5 ③); the notable ones not yet told of are those the
     * decider may tell of ahead (REQ-NEARBY-TALK F-10).
     */
    private fun ahead(s: WalkSession, location: Location, station: Station, now: Long): List<AheadSpot> {
        if (!location.hasBearing() || location.speed < MIN_HEADING_SPEED) return emptyList()
        return station.talkable(app.spots.spots.value)
            .filter { it.id !in s.talkedAbout }
            .map { it to it.distanceFrom(location) }
            .filter { (_, d) -> d > TalkDecider.ANNOUNCE_RADIUS_M && d <= TalkDecider.PREVIEW_RADIUS_M }
            .mapNotNull { (poi, d) ->
                val target = Location("").apply { latitude = poi.lat; longitude = poi.lon }
                val side = relativeDirection(location.bearing, location.bearingTo(target))
                // Ahead means in front: a spot behind or to the side is passed, not come to.
                if (side != "前方") return@mapNotNull null
                if (s.visits.any { it.matches(poi) }) return@mapNotNull null
                val last = app.history.visitsTo(poi, excludingWalk = s.id).firstOrNull()
                if (last != null && now - last.at < RECENT_VISIT_MS) return@mapNotNull null
                val off = ((location.bearingTo(target) - location.bearing) % 360 + 540) % 360 - 180
                AheadSpot(poi, d, side, passM = d * abs(sin(Math.toRadians(off.toDouble()))).toFloat())
            }
    }

    /**
     * Talks about a spot: what the channel's cue shows when it has one ([fire]), else the narration.
     * A cue that comes to nothing (all its candidates failed) leaves the usual narration.
     */
    private suspend fun talkAboutSpot(s: WalkSession, poi: Poi, distanceM: Int, fire: CueFire? = null) {
        s.talkedAbout += poi.id
        val station = app.stations.current.value
        val shown = fire?.let { present(s, it, station) }.orEmpty()
        // One said with its name alone is yet to be told of (platform TALK-QUALITY P-4).
        val past = app.history.visitsTo(poi, excludingWalk = s.id).filter { it.told }
        // The AI, else a fixed line (a short "nearby" one when the AI failed), shown with its credit.
        val said = when {
            shown.isNotEmpty() -> null
            past.isEmpty() -> app.narration.spotGuide(poi, distanceM)
            else -> app.narration.line(TalkEvent.Revisit(poi, past), s, weather)
        }
        val text = (if (said == null) textOf(shown) else CueShow.textOf(said)) ?: poi.name
        // The AI's more about it, said a little later as the user walks on (platform REQ-NEARBY-TALK D-23・F-38); a new spot's replace the last's.
        keepMore(s, said ?: shown.withMore(), poi.name, poi.lat, poi.lon)
        s.visits += SpotVisit(
            poi.id, poi.name, poi.category, System.currentTimeMillis(), text, poi.lat, poi.lon,
            station = app.stations.current.value.key,
        )
        app.feed.update(s)
        app.feed.guide(poi)
        saveProgress(s)
        getSystemService(NotificationManager::class.java)
            .notify(SPOT_NOTIFICATION_ID, spotNotification(poi, text))
        when {
            fire != null && shown.isNotEmpty() -> show(s, fire, shown, poi.name)
            // A narration made with the preparer's hints shows where they came from (platform AGENT A-31・A-41).
            said != null -> speakLine(Utterance(
                System.currentTimeMillis(), text, poi.name, credit = creditLine(said),
                sources = app.agent.spotHint(poi.id)?.origins.orEmpty().map { LineSource(it.name, it.title, it.url, it.date) } + refCredits(poi),
            ))
            else -> speakLine(text, poi.name)
        }
        fire?.let { songAfterCue(s, it, station) }
    }

    /** Keeps the more of [narration] of the place at [lat], [lon]; without any, what the last place had left goes (F-39). */
    private fun keepMore(s: WalkSession, narration: Material?, name: String?, lat: Double, lon: Double) =
        s.keepMore(narration?.more.orEmpty().map { WalkSession.KeptMore(it, name, lat, lon, creditLine(narration!!)) })

    /** The credits of the 参考の文章 a narration of [poi] was given (platform REQ-SPOT-REFERENCES F-21). */
    private fun refCredits(poi: Poi): List<LineSource> =
        if (!app.stations.current.value.manifest.guideRefs) emptyList() else app.references.current.forGuide(poi).map(LineSource::of).distinct()

    // ---- a channel's cues ----

    private suspend fun present(s: WalkSession, fire: CueFire, station: Station): List<Shown> =
        app.cues.present(fire, station, walkContext(station, s, weather, app.mood.mood.value))

    /**
     * Shows what a cue came to, in its order ([CueShow]); its spoken lines go in the queue the
     * companion speaks from (API-CHANNEL-PACKAGE F-13). The cue counts as shown even when it came to
     * nothing, so it isn't tried again on every tick. Called with the turn to talk ([talk], [TalkTurn.firstShown]).
     */
    private fun show(s: WalkSession, fire: CueFire, shown: List<Shown>, spotName: String?) {
        val now = System.currentTimeMillis()
        app.diagnostics.event("cue", "cue" to fire.key, "spot" to spotName, "items" to shown.size)
        app.cueFinder.record(fire, s.shownCues, now)
        CueWords.inOrder(
            shown,
            rest = { app.cueShow.show(CueLayout.of("${fire.key}@$now", it), app.stations.current.value.name, spotName, ::speakLine) },
            words = ::speakLocal,
        )
    }

    /** The cues of the current channel for [event], each after the other. */
    private suspend fun eventCues(s: WalkSession, event: CueEvent, subject: Subject) {
        val station = app.stations.current.value
        val media = station.materials?.media ?: return
        for (fire in app.cueFinder.events(station.id, media, event, subject, s.shownCues, System.currentTimeMillis())) {
            show(s, fire, present(s, fire, station), spotName = null)
        }
    }

    /** What a cue said, for the history and the spot notification: its first text. */
    private fun textOf(shown: List<Shown>): String? =
        shown.firstNotNullOfOrNull { item -> item.items.firstNotNullOfOrNull { (it.content as? Content.Text)?.text } }

    /** "前方" etc. while the user is walking; null when standing (no reliable heading) or already there. */
    private fun directionTo(location: Location, advice: FacilityAdvice): String? {
        if (!location.hasBearing() || location.speed < MIN_HEADING_SPEED || advice.distanceM < 15) return null
        val target = Location("").apply { latitude = advice.facility.lat; longitude = advice.facility.lon }
        return relativeDirection(location.bearing, location.bearingTo(target))
    }

    private fun speakLine(text: String, spotName: String? = null) = speakLine(Utterance(System.currentTimeMillis(), text, spotName))

    /** A line from a producer, with its credit, so the AI's lines show they are the AI's (platform AI-ROLES H-15). */
    private fun speakLine(line: Material, sources: List<LineSource> = emptyList()) =
        speakLine(Utterance(System.currentTimeMillis(), CueShow.textOf(line).orEmpty(), credit = creditLine(line), sources = sources))

    private fun speakLine(line: Utterance) {
        // A line that finishes generating after the walk ended is dropped, so it can't
        // re-post the ongoing walk notification.
        val s = session ?: return
        // A song plays to its end, as the rules wait for it (maybeTalk); a turn in the weather or what the user did
        // (a channel switched) still says its line, and the song gives way to it (platform REQ-NEARBY-TALK F-25).
        if (app.songPlayer.isPlaying) lifecycleScope.launch { app.songPlayer.stop() }
        // How long it was quiet before this line (platform REQ-NEARBY-TALK F-41); null if it follows another on air.
        app.diagnostics.event("said", "text" to line.text, "spot" to line.spotName, "credit" to line.credit, "silenceMs" to s.silentMs(System.currentTimeMillis()))
        s.remember(line.text)
        // A spot named, in a chat or ahead, isn't chatted of again on this walk (platform REQ-NEARBY-TALK F-6).
        lastLocation?.let { app.feed.name(NearbyHighlights.named(line.text, app.spots.spots.value, LatLon(it.latitude, it.longitude))) }
        app.feed.add(line)
        app.speaker.speak(CueShow.spoken(line))
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, walkingNotification(line.text))
    }

    private inline fun talk(block: () -> Unit) = talking.take(block)

    private suspend fun refreshWeather(location: Location) {
        val now = System.currentTimeMillis()
        if (now - weatherFetchedAt < WEATHER_REFRESH_MS) return
        weatherFetchedAt = now
        weather = try {
            app.weather.current(location.latitude, location.longitude)
                .also { app.diagnostics.event("weather", DiagnosticFields.weather(it) + ("ms" to System.currentTimeMillis() - now)) }
        } catch (e: Exception) {
            Log.w(TAG, "Weather fetch failed", e)
            app.diagnostics.event("weather_failed", "error" to e.toString(), "ms" to System.currentTimeMillis() - now)
            weather
        }
        if (session != null) app.feed.updateWeather(weather)
    }

    /** Saves the walk so far, in the app scope so a stopping service doesn't cut the write short. */
    private fun saveProgress(s: WalkSession) {
        val record = s.toRecord()
        app.appScope.launch { app.history.save(record) }
    }

    private fun finishWalk(s: WalkSession) {
        val record = s.toRecord()
        val lastWeather = weather
        app.feed.endWalk()
        try {
            app.activeWalkPlan.clear()
        } catch (e: IOException) {
            Log.e(TAG, "Could not clear the active walk plan", e)
        }
        if (record.durationMs < MIN_SAVED_WALK_MS && record.visits.isEmpty()) {
            app.diagnostics.finish(s.id)
            return
        }
        val station = app.stations.current.value
        val summarize = station.talksOn(TalkEventKind.FINISH)
        app.appScope.launch {
            app.history.save(app.withWays(record))
            if (app.profile.frequentWays) WayPrefetchWorker.afterOuting(app)
            if (summarize) {
                val line = app.narration.line(TalkEvent.Finish(record), null, lastWeather)
                val text = CueShow.textOf(line).orEmpty()
                app.feed.add(Utterance(System.currentTimeMillis(), text, credit = creditLine(line)))
                app.diagnostics.event("said", "text" to text, "credit" to creditLine(line), "summary" to true)
                app.speaker.speak(text)
            }
            // The channel's own cues for the end come after the summary (API-CHANNEL-PACKAGE `event: finish`).
            app.showEventCues(station, CueEvent.FINISH, EventSubject(TalkEvent.Finish(record)), s.shownCues, walkContext(station, weather = lastWeather))
            app.diagnostics.finish(s.id)
        }
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this, 0, Intent(this, app.profile.mainActivity),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun walkingNotification(text: String): Notification {
        val stop = PendingIntent.getService(
            this, 1, Intent(this, WalkService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, WalkApplication.CHANNEL_WALK)
            .setSmallIcon(app.profile.notificationIcon)
            .setContentTitle(app.texts.getString(R.string.notif_walking))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openAppIntent())
            .addAction(0, app.texts.getString(R.string.notif_end), stop)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    private fun spotNotification(poi: Poi, text: String): Notification =
        NotificationCompat.Builder(this, WalkApplication.CHANNEL_SPOT)
            .setSmallIcon(app.profile.notificationIcon)
            .setContentTitle(app.texts.getString(R.string.notif_spot, poi.localName()?.let { "${poi.name} ($it)" } ?: poi.name, poi.categoryLabel))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openAppIntent())
            .setAutoCancel(true)
            .build()

    private fun alertNotification(text: String): Notification =
        NotificationCompat.Builder(this, WalkApplication.CHANNEL_ALERT)
            .setSmallIcon(app.profile.notificationIcon)
            .setContentTitle(app.texts.getString(R.string.notif_thunder))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setContentIntent(openAppIntent())
            .setAutoCancel(true)
            .build()

    private fun failToResume(startId: Int, error: Exception): Int {
        Log.e(TAG, "Could not restore the active walk plan", error)
        getSystemService(NotificationManager::class.java).notify(
            RESUME_ERROR_NOTIFICATION_ID,
            NotificationCompat.Builder(this, WalkApplication.CHANNEL_WALK)
                .setSmallIcon(app.profile.notificationIcon)
                .setContentTitle(app.texts.getString(R.string.notif_resume_failed))
                .setContentText(app.texts.getString(R.string.notif_resume_failed_text))
                .setContentIntent(openAppIntent())
                .setAutoCancel(true)
                .build(),
        )
        stopSelf(startId)
        return START_NOT_STICKY
    }

    companion object {
        /** A spot talked about on a walk less than this ago isn't talked about again (platform REQ-FREQUENT-WAYS F-10). */
        const val RECENT_VISIT_MS = 24L * 60 * 60 * 1000

        /** A place's 参考の文章 in one chat (platform REQ-RICH-TALK F-15): its history's share (N-1) and a little more. */
        /** The texts a place is told from, the channel's and the 参考の文章 together (REQ-AREA-MATERIALS D-4). */
        private const val PLACE_CHARS = SpotReferences.GUIDE_MAX

        /** The scene of a story's steps (platform AGENT A-56, REQ-RICH-TALK F-20). */
        private const val STORY = "story"

        private const val TAG = "WalkService"
        private const val NOTIFICATION_ID = 1
        // One slot for spot talks: each new spot replaces the last instead of piling up.
        private const val SPOT_NOTIFICATION_ID = 2
        private const val ALERT_NOTIFICATION_ID = 3
        private const val RESUME_ERROR_NOTIFICATION_ID = 4
        private const val ACTION_STOP = "stop"
        private const val EXTRA_PLAN = "walk_plan"
        private const val TICK_MS = 3_000L
        // Often enough that the lookahead for weather changes stays current.
        private const val WEATHER_REFRESH_MS = 15 * 60_000L
        // Below walking pace (m/s) the reported heading is noise.
        private const val MIN_HEADING_SPEED = 0.5f
        // The longest a season's song plays (platform REQ-NEARBY-TALK F-22), in seconds.
        private const val SONG_MAX_SEC = 60f
        // A walking pace (m/s), for where a user stopped may be by a song's end.
        private const val WALKING_MPS = 1.3f
        private const val CYCLING_MPS = 4.2f

        /** How often the municipality is looked at for a preparation (platform AGENT A-32 ②). */
        private const val RESEARCH_CHECK_MS = 60_000L
        private const val MIN_SAVED_WALK_MS = 60_000L
        // Measured from the user, not around each spot.
        const val ANNOUNCE_RADIUS_M = TalkDecider.ANNOUNCE_RADIUS_M

        private val _walking = MutableStateFlow(false)
        val walking: StateFlow<Boolean> = _walking.asStateFlow()

        fun start(context: Context) {
            start(context, WalkPlan())
        }

        fun start(context: Context, plan: WalkPlan) {
            val app = context.applicationContext as WalkApplication
            app.activeWalkPlan.save(plan)
            val intent = Intent(context, WalkService::class.java)
                .putExtra(EXTRA_PLAN, WalkPlanJson.toJson(plan).toString())
            try {
                context.startForegroundService(intent)
            } catch (e: RuntimeException) {
                try {
                    app.activeWalkPlan.clear()
                } catch (clearError: IOException) {
                    e.addSuppressed(clearError)
                }
                throw e
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, WalkService::class.java))
        }
    }
}

/** The channel's texts and the 参考の文章 a place is told from (platform REQ-AREA-MATERIALS D-4). */
private data class PlaceBasis(val grounds: List<Ground>, val refs: List<SpotRef>) {
    val texts: List<String> get() = grounds.map { it.text }

    /** The material's producer and author, then each 参考の文章's credit (F-8). */
    val credits: List<LineSource> get() = (grounds.map { LineSource(it.producerName, it.author, null, null) } + refs.map(LineSource::of)).distinct()

    /** For the developer's record (F-8): which of the channel's texts, and how long. */
    fun groundsLog(): String = grounds.joinToString(",") { "${it.collection}@${it.version}#${it.resource}:${it.text.length}" }
}

