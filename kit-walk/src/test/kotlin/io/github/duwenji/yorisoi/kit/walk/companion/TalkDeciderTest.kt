package io.github.duwenji.yorisoi.kit.walk.companion

import java.time.Instant
import io.github.duwenji.yorisoi.kit.channel.remote.RegionalNotice
import io.github.duwenji.yorisoi.kit.channel.remote.RegionalChannel
import io.github.duwenji.yorisoi.core.format.PackageRef
import io.github.duwenji.yorisoi.core.format.ListedChannel
import io.github.duwenji.yorisoi.core.format.FileRef
import io.github.duwenji.yorisoi.core.format.Cue
import io.github.duwenji.yorisoi.core.format.Repeat
import io.github.duwenji.yorisoi.core.format.TalkEventKind
import io.github.duwenji.yorisoi.core.format.Trigger
import io.github.duwenji.yorisoi.kit.geo.Facility
import io.github.duwenji.yorisoi.kit.geo.FacilityKind
import io.github.duwenji.yorisoi.kit.geo.Poi
import io.github.duwenji.yorisoi.kit.geo.LatLon
import io.github.duwenji.yorisoi.kit.geo.map.DestinationMode
import io.github.duwenji.yorisoi.kit.geo.weather.ForecastSlot
import io.github.duwenji.yorisoi.kit.geo.weather.Weather
import io.github.duwenji.yorisoi.kit.channel.material.CueFire
import io.github.duwenji.yorisoi.kit.channel.material.Subject
import io.github.duwenji.yorisoi.kit.walk.settings.TalkLevel
import io.github.duwenji.yorisoi.kit.walk.settings.Thresholds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import io.github.duwenji.yorisoi.kit.geo.weather.WeatherChangeKind
import io.github.duwenji.yorisoi.kit.companion.ChatTopic
import io.github.duwenji.yorisoi.kit.mood.SongBlock
import io.github.duwenji.yorisoi.kit.mood.SongMoment

/**
 * Scenes of a walk and what the companion says in each: every check of the decision
 * (architecture.md 図 2), once where it speaks and once where it holds back, and the clashes
 * between them. The decision's order is the contract here, not how it is written.
 */
class TalkDeciderTest {
    @Test
    fun `a request's line goes after the safety turns and before the rest`() {
        val thunder = io.github.duwenji.yorisoi.kit.geo.weather.WeatherChange(WeatherChangeKind.THUNDER, 20, "雷")
        assertFalse(TalkDecider.requestFirst(TalkDecision.WeatherTurn(thunder)))
        assertFalse(TalkDecider.requestFirst(TalkDecision.Sunset(15)))
        assertTrue(TalkDecider.requestFirst(TalkDecision.Spot(poi("寺"), 50)))
        assertTrue(TalkDecider.requestFirst(TalkDecision.Nothing))
    }

    private val now = 10_000_000_000L
    private val minute = 60_000L

    private val allEvents = TalkEventKind.entries.toSet()

    /** A walk of 10 minutes where nothing is due: just spoken a while ago, nothing around. */
    private val calm = TalkSituation(
        now = now, weather = null, limits = Thresholds(),
        level = TalkLevel.NORMAL, events = allEvents, preferredCategories = emptySet(), skippedCategories = emptySet(),
        spots = emptyList(), facilities = emptyList(), pointCue = null,
        elapsedMs = 10 * minute, distanceM = 300.0, restMinutes = 0, restRemarked = false,
        lastSpokeAt = now - 10 * minute, silentMs = 10 * minute, lastSpotTalkAt = 0, lastMilestoneAt = now - 10 * minute, lastMilestoneDistanceM = 0.0,
        sunsetWarned = false, weatherWarnedAt = emptyMap(), mentionedFacilities = emptySet(), facilityMentionAt = emptyMap(),
        pendingGreeting = null, pendingSelect = false, justSwitched = false,
    )

    private fun poi(name: String, category: String = "神社") = Poi(name, name, 35.0, 139.0, category, emptyMap())
    private fun spot(
        name: String,
        distanceM: Float,
        category: String = "神社",
        visitedBefore: Boolean = false,
        already: Boolean = false,
        cue: CueFire? = null,
        planned: Boolean = false,
        visitedRecently: Boolean = false,
        cueReachedAt: Long? = null,
        previewed: Boolean = false,
    ) = NearbySpot(poi(name, category), distanceM, already, visitedBefore, cue, planned, visitedRecently, cueReachedAt, previewed)
    private fun cue(key: String) = CueFire(Cue(key, Trigger.Point(35.0, 139.0, 50), null, Repeat.ONCE_PER_WALK, emptyList()), Subject.None, key)

    /** Clear now, a thunderstorm within the next quarter hour. */
    private val thunderComing = Weather("晴れ", 20.0, 0.0, code = 0, forecast = listOf(ForecastSlot(now + 15 * minute, 95, 0.0)))
    private fun sunsetIn(minutes: Int) = Weather("晴れ", 20.0, 0.0, sunsetAt = now + minutes * minute, code = 0)
    private val toilet = Facility("t1", FacilityKind.TOILETS, 35.0, 139.0, null) to 40f

    private fun decide(s: TalkSituation) = TalkDecider.decide(s)

    @Test
    fun `where the well-known come first, a small spot waits while one is near`() {
        // A plain park nearby, a well-known temple 200 m off (yorisoi-tabiguide REQ-TABIGUIDE F-2).
        val small = calm.copy(spots = listOf(spot("小公園", 20f, category = "公園")))
        assertEquals(TalkDecision.Spot(poi("小公園", "公園"), 20), decide(small))
        assertEquals(TalkDecision.Spot(poi("小公園", "公園"), 20), decide(small.copy(landmarkNear = true)))
        assertFalse(decide(small.copy(landmarksFirst = true, landmarkNear = true)) is TalkDecision.Spot)
        assertEquals(TalkDecision.Spot(poi("小公園", "公園"), 20), decide(small.copy(landmarksFirst = true)))
    }

    @Test
    fun `nothing due, nothing said`() {
        assertEquals(TalkDecision.Nothing, decide(calm))
    }

    // ---- ① a turn in the weather ----

    @Test
    fun `a coming thunderstorm comes first, whatever else is due`() {
        val busy = calm.copy(
            weather = thunderComing, lastSpokeAt = now, silentMs = null, justSwitched = true, pendingGreeting = "こんにちは",
            spots = listOf(spot("八幡宮", 20f)),
        )
        val decision = decide(busy)
        assertEquals(WeatherChangeKind.THUNDER, (decision as TalkDecision.WeatherTurn).change.kind)
    }

    @Test
    fun `the same warning waits out its repeat gap`() {
        val warned = calm.copy(weather = thunderComing, weatherWarnedAt = mapOf(WeatherChangeKind.THUNDER to now - 30 * minute))
        assertEquals(TalkDecision.Nothing, decide(warned))
        val longAgo = warned.copy(weatherWarnedAt = mapOf(WeatherChangeKind.THUNDER to now - 60 * minute))
        assertEquals(TalkDecision.WeatherTurn::class, decide(longAgo)::class)
    }

    // ---- on a vehicle (platform RIDING R-3) ----

    @Test
    fun `on a vehicle the talk goes on, but no rest or facility`() {
        val riding = calm.copy(riding = true, aiReady = true, facilities = listOf(toilet), restMinutes = TalkDecider.REST_MINUTES)
        // A stop of the bus isn't a rest: a chat instead.
        assertEquals(TalkDecision.Chat::class, decide(riding)::class)
        assertEquals(TalkDecision.Rest::class, decide(riding.copy(riding = false))::class)
        assertEquals(TalkDecision.Spot::class, decide(riding.copy(restMinutes = 0, spots = listOf(spot("八幡宮", 20f))))::class)
    }

    @Test
    fun `on a vehicle a milestone due is only saved`() {
        val due = calm.copy(riding = true, distanceM = 10_000.0, lastMilestoneDistanceM = 0.0)
        assertEquals(TalkDecision.Checkpoint, decide(due))
        assertEquals(TalkDecision.Milestone, decide(due.copy(riding = false)))
    }

    // ---- ② a new channel's greeting ----

    @Test
    fun `a new channel says hello before any spot`() {
        val switched = calm.copy(pendingGreeting = "ここからは歴史の話を", pendingSelect = true, justSwitched = true, spots = listOf(spot("八幡宮", 20f)))
        assertEquals(TalkDecision.Greeting("ここからは歴史の話を", select = true), decide(switched))
    }

    @Test
    fun `a regional channel is told of after a new channel's greeting and before any spot (REQ-REGIONAL-CHANNELS D-10)`() {
        val listed = ListedChannel(
            id = "asakusa-guide", version = 1, publisher = "sg1test", publisherName = "提供者", publisherChange = null,
            name = "浅草界隈ガイド", summary = "", description = null, lang = listOf("ja"), tags = emptyList(), regions = listOf("xn77h"),
            icon = FileRef("https://example.com/i.png", "0"), pkg = PackageRef("https://example.com/p.zip", "0", 1, 1),
            approvedAt = Instant.EPOCH, media = emptyList(), resourcesSize = 0, activities = listOf("walk"),
            genres = emptyList(), requires = emptyList(), minAppVersions = emptyMap(),
        )
        val notice = RegionalNotice(RegionalChannel("p", listed, "xn77h", installed = false), others = 0)
        val here = calm.copy(regionalNotice = notice, spots = listOf(spot("八幡宮", 20f)))
        assertEquals(TalkDecision.Regional(notice), decide(here))
        assertEquals(TalkDecision.Greeting("ここからは歴史の話を", select = true), decide(here.copy(pendingGreeting = "ここからは歴史の話を", pendingSelect = true)))
    }

    // ---- ③ spots within reach ----

    @Test
    fun `a spot within reach is introduced`() {
        assertEquals(TalkDecision.Spot(poi("八幡宮"), 30), decide(calm.copy(spots = listOf(spot("八幡宮", 30.5f)))))
    }

    @Test
    fun `no spot talk out of reach, twice on one walk, while standing, right after a switch or too soon`() {
        val within = calm.copy(spots = listOf(spot("八幡宮", 30f)))
        assertEquals(TalkDecision.Nothing, decide(calm.copy(spots = listOf(spot("八幡宮", 61f)))))
        assertEquals(TalkDecision.Nothing, decide(calm.copy(spots = listOf(spot("八幡宮", 30f, already = true)))))
        assertEquals(TalkDecision.Nothing, decide(within.copy(restMinutes = TalkDecider.STATIONARY_MINUTES)))
        assertEquals(TalkDecision.Nothing, decide(within.copy(justSwitched = true)))
        // NORMAL keeps two minutes between spot talks.
        assertEquals(TalkDecision.Nothing, decide(within.copy(lastSpotTalkAt = now - minute)))
        assertEquals(TalkDecision.Spot::class, decide(within.copy(lastSpotTalkAt = now - 2 * minute))::class)
    }

    @Test
    fun `a spot visited on a walk less than a day ago is passed over, unless a cue or the plan points at it (platform REQ-FREQUENT-WAYS F-10)`() {
        assertEquals(TalkDecision.Nothing, decide(calm.copy(spots = listOf(spot("八幡宮", 30f, visitedBefore = true, visitedRecently = true)))))
        val next = decide(calm.copy(spots = listOf(spot("八幡宮", 30f, visitedBefore = true, visitedRecently = true), spot("円覚寺", 40f))))
        assertEquals(TalkDecision.Spot(poi("円覚寺"), 40), next)
        val planned = decide(calm.copy(spots = listOf(spot("八幡宮", 30f, visitedBefore = true, visitedRecently = true, planned = true))))
        assertEquals(TalkDecision.Spot(poi("八幡宮"), 30), planned)
    }

    @Test
    fun `a spot talk ignores the small-talk gap`() {
        assertEquals(TalkDecision.Spot::class, decide(calm.copy(lastSpokeAt = now, silentMs = 0, spots = listOf(spot("八幡宮", 30f))))::class)
    }

    @Test
    fun `the channel decides which spots are talked about`() {
        val newSpot = calm.copy(spots = listOf(spot("八幡宮", 30f)))
        assertEquals(TalkDecision.Nothing, decide(newSpot.copy(events = allEvents - TalkEventKind.SPOT)))
        assertEquals(TalkDecision.Nothing, decide(newSpot.copy(skippedCategories = setOf("神社"))))
        val revisit = calm.copy(spots = listOf(spot("八幡宮", 30f, visitedBefore = true)), events = allEvents - TalkEventKind.SPOT)
        assertEquals(TalkDecision.Spot::class, decide(revisit)::class)
        assertEquals(TalkDecision.Nothing, decide(revisit.copy(events = allEvents - TalkEventKind.SPOT - TalkEventKind.REVISIT)))
    }

    @Test
    fun `a spot with the channel's cue comes first, the nearest cued one, even of a kind it skips`() {
        val far = cue("far")
        val near = cue("near")
        val s = calm.copy(
            spots = listOf(spot("石碑", 10f, "史跡"), spot("寺", 50f, cue = far), spot("祠", 40f, cue = near)),
            skippedCategories = setOf("神社"), events = allEvents - TalkEventKind.SPOT,
        )
        assertEquals(TalkDecision.SpotCue(poi("祠"), 40, near), decide(s))
        // Still not while standing still, nor right after a switch.
        assertEquals(TalkDecision.Nothing, decide(s.copy(restMinutes = TalkDecider.STATIONARY_MINUTES)))
    }

    /** REQ-CHANNEL-CONTROLS F-7・F-9 (D-7・D-8): not held back by the spot gap, only by the silence after any talk. */
    @Test
    fun `a spot with the channel's cue doesn't wait for the spot gap, only for the silence`() {
        val fire = cue("kaminarimon")
        val justTalked = calm.copy(lastSpotTalkAt = now - minute, spots = listOf(spot("雷門", 30f, "史跡", cue = fire)))
        assertEquals(TalkDecision.SpotCue(poi("雷門", "史跡"), 30, fire), decide(justTalked))
        // A spot no cue names waits for the gap.
        assertEquals(TalkDecision.Nothing, decide(justTalked.copy(spots = listOf(spot("仲見世", 30f, "史跡")))))
        // Still the silence after the last talk, and nothing on air.
        assertEquals(TalkDecision.Nothing, decide(justTalked.copy(silentMs = 5_000)))
        assertEquals(TalkDecision.Nothing, decide(justTalked.copy(silentMs = null)))
        // While it waits for the silence, a spot no cue names doesn't take its time, nor a point cue.
        val waiting = calm.copy(silentMs = 5_000, spots = listOf(spot("仲見世", 10f, "史跡"), spot("雷門", 30f, "史跡", cue = fire)))
        assertEquals(TalkDecision.Nothing, decide(waiting))
        assertEquals(TalkDecision.Nothing, decide(waiting.copy(pointCue = cue("point"))))
        // The safety notices come first (N-3).
        assertEquals(TalkDecision.Sunset::class, decide(justTalked.copy(weather = sunsetIn(20)))::class)
    }

    /**
     * REQ-CHANNEL-CONTROLS F-9a (AC-4): 雷門 came within reach while 浅草寺's talk was on air; by the time the silence after
     * it has passed, the user is past it. It is still said, for a while and not too far behind.
     */
    @Test
    fun `a spot with the channel's cue reached during a talk is still said after it`() {
        val fire = cue("kaminarimon")
        val passed = calm.copy(lastSpotTalkAt = now - minute, spots = listOf(spot("雷門", 120f, "史跡", cue = fire, cueReachedAt = now - 2 * minute)))
        assertEquals(TalkDecision.SpotCue(poi("雷門", "史跡"), 120, fire), decide(passed))
        // Still the silence after the talk.
        assertEquals(TalkDecision.Nothing, decide(passed.copy(silentMs = null)))
        // And it holds back a spot no cue names meanwhile.
        val waiting = passed.copy(silentMs = 5_000, spots = passed.spots + spot("仲見世", 10f, "史跡"))
        assertEquals(TalkDecision.Nothing, decide(waiting))
        // Not too long after, nor too far behind, nor never reached.
        val late = passed.copy(spots = listOf(spot("雷門", 120f, "史跡", cue = fire, cueReachedAt = now - TalkDecider.CUE_KEEP_MS - 1)))
        assertEquals(TalkDecision.Nothing, decide(late))
        val far = passed.copy(spots = listOf(spot("雷門", TalkDecider.CUE_KEEP_RADIUS_M + 1, "史跡", cue = fire, cueReachedAt = now - minute)))
        assertEquals(TalkDecision.Nothing, decide(far))
        assertEquals(TalkDecision.Nothing, decide(passed.copy(spots = listOf(spot("雷門", 120f, "史跡", cue = fire)))))
    }

    /**
     * REQ-CHANNEL-CONTROLS F-9a (AC-7): the user stops at 花の碑 while 隅田公園 around it is talked of. The monument's cue
     * is still said after it, though the user has stood there for minutes; the other spots within reach aren't.
     */
    @Test
    fun `a cue's spot reached a short while ago is said while standing there`() {
        val fire = cue("hananohi")
        val standing = calm.copy(
            restMinutes = TalkDecider.STATIONARY_MINUTES,
            spots = listOf(spot("花の碑", 5f, "史跡", cue = fire, cueReachedAt = now - 3 * minute), spot("言問橋", 20f, "橋")),
        )
        assertEquals(TalkDecision.SpotCue(poi("花の碑", "史跡"), 5, fire), decide(standing))
        // Still the silence after the talk.
        assertEquals(TalkDecision.Nothing, decide(standing.copy(silentMs = 5_000)))
        // Staying on, no more; nor a spot no cue names. Walking again, it is within reach as before.
        val stayed = standing.copy(spots = listOf(spot("花の碑", 5f, "史跡", cue = fire, cueReachedAt = now - TalkDecider.CUE_KEEP_MS - 1), spot("言問橋", 20f, "橋")))
        assertEquals(TalkDecision.Nothing, decide(stayed))
        assertEquals(TalkDecision.SpotCue(poi("花の碑", "史跡"), 5, fire), decide(stayed.copy(restMinutes = 0)))
        // One said already isn't said again.
        assertEquals(TalkDecision.Nothing, decide(standing.copy(spots = standing.spots.map { it.copy(alreadyThisWalk = true) })))
    }

    @Test
    fun `a cue's point come into a short while ago is said while standing there`() {
        val point = cue("point")
        val standing = calm.copy(restMinutes = TalkDecider.STATIONARY_MINUTES, pointCue = point, pointCueReachedAt = now - 3 * minute)
        assertEquals(TalkDecision.PointCue(point), decide(standing))
        assertEquals(TalkDecision.Nothing, decide(standing.copy(pointCueReachedAt = now - TalkDecider.CUE_KEEP_MS - 1)))
        // A cue's spot the user has stood by for long doesn't hold it back.
        val byOldSpot = standing.copy(spots = listOf(spot("雷門", 30f, "史跡", cue = cue("kaminarimon"), cueReachedAt = now - TalkDecider.CUE_KEEP_MS - 1)))
        assertEquals(TalkDecision.PointCue(point), decide(byOldSpot))
    }

    /**
     * REQ-CHANNEL-CONTROLS F-9a: 浅草寺 and 仲見世 are wide (distance 0 inside them); 雷門, reached before 仲見世, is
     * said before it, not put off by every wide spot entered after it.
     */
    @Test
    fun `spots with the channel's cue are said in the order reached, then by distance`() {
        val gate = cue("kaminarimon")
        val street = cue("nakamise")
        val s = calm.copy(spots = listOf(
            spot("雷門", 90f, "史跡", cue = gate, cueReachedAt = now - 2 * minute),
            spot("仲見世", 0f, "史跡", cue = street, cueReachedAt = now - minute),
        ))
        assertEquals(TalkDecision.SpotCue(poi("雷門", "史跡"), 90, gate), decide(s))
        // Without a time reached (as in a scene written by hand), the nearest.
        val unreached = calm.copy(spots = listOf(spot("雷門", 40f, "史跡", cue = gate), spot("仲見世", 0f, "史跡", cue = street)))
        assertEquals(TalkDecision.SpotCue(poi("仲見世", "史跡"), 0, street), decide(unreached))
    }

    /** REQ-CHANNEL-CONTROLS F-8: a spot a cue names a little ahead holds back the others and the previews, until passed. */
    @Test
    fun `a spot with the channel's cue a little ahead holds back the others`() {
        val coming = calm.copy(cuedAhead = true, spots = listOf(spot("仲見世", 30f, "史跡")), ahead = listOf(ahead(notable("浅草寺"), 200f)))
        assertEquals(TalkDecision.Nothing, decide(coming))
        assertEquals(TalkDecision.Spot(poi("仲見世", "史跡"), 30), decide(coming.copy(cuedAhead = false, ahead = emptyList())))
        assertEquals(TalkDecision.Preview::class, decide(coming.copy(cuedAhead = false, spots = emptyList()))::class)
        // Chats aren't held back: on foot, the spot is minutes away.
        assertEquals(TalkDecision.Chat::class, decide(coming.copy(spots = emptyList(), ahead = emptyList(), aiReady = true, nearbyKnown = true))::class)
    }

    @Test
    fun `planned spots do not outrank weather or channel cues and remain subject to skips`() {
        val planned = spot("予定した公園", 20f, category = "公園", planned = true)
        val warning = decide(calm.copy(weather = thunderComing, spots = listOf(planned)))
        assertEquals(WeatherChangeKind.THUNDER, (warning as TalkDecision.WeatherTurn).change.kind)

        val fire = cue("temple")
        val withCue = calm.copy(spots = listOf(planned, spot("寺", 50f, cue = fire)))
        assertEquals(TalkDecision.SpotCue(poi("寺"), 50, fire), decide(withCue))

        val skipped = calm.copy(spots = listOf(planned), skippedCategories = setOf("公園"))
        assertEquals(TalkDecision.Nothing, decide(skipped))
    }

    @Test
    fun `an active point cue is not delayed by a planned stop`() {
        val point = cue("point")
        val planned = spot("予定した公園", 20f, category = "公園", planned = true)

        assertEquals(TalkDecision.PointCue(point), decide(calm.copy(pointCue = point, spots = listOf(planned))))
    }

    // ---- ④ a point the channel put a cue on ----

    @Test
    fun `a point cue fires when nothing nearer is due, but not while standing or right after a switch`() {
        val point = cue("point")
        assertEquals(TalkDecision.PointCue(point), decide(calm.copy(pointCue = point)))
        assertEquals(TalkDecision.Spot::class, decide(calm.copy(pointCue = point, spots = listOf(spot("八幡宮", 30f))))::class)
        assertEquals(TalkDecision.Nothing, decide(calm.copy(pointCue = point, restMinutes = TalkDecider.STATIONARY_MINUTES)))
        assertEquals(TalkDecision.Nothing, decide(calm.copy(pointCue = point, justSwitched = true)))
    }

    // ---- ⑤ sunset ----

    @Test
    fun `sunset is announced in its window, regardless of the small-talk gap`() {
        assertEquals(TalkDecision.Sunset(20), decide(calm.copy(weather = sunsetIn(20), lastSpokeAt = now, silentMs = 0)))
        assertEquals(TalkDecision.Nothing, decide(calm.copy(weather = sunsetIn(40))))
        assertEquals(TalkDecision.Nothing, decide(calm.copy(weather = sunsetIn(3))))
        assertEquals(TalkDecision.Nothing, decide(calm.copy(weather = sunsetIn(20), sunsetWarned = true)))
        // A point cue still comes first.
        assertEquals(TalkDecision.PointCue::class, decide(calm.copy(weather = sunsetIn(20), pointCue = cue("p")))::class)
    }

    // ---- the small-talk gap ----

    @Test
    fun `below this line the small-talk gap holds`() {
        val due = calm.copy(elapsedMs = 25 * minute, facilities = listOf(toilet), restMinutes = 5, distanceM = 2000.0)
        // NORMAL stays quiet 30 seconds after the air goes free (platform REQ-NEARBY-TALK D-7), however long ago the last line began.
        assertEquals(TalkDecision.Nothing, decide(due.copy(lastSpokeAt = now - 3 * minute, silentMs = 29_000)))
        assertEquals(TalkDecision.NearFacility::class, decide(due.copy(lastSpokeAt = now - 50_000, silentMs = 30_000))::class)
        // Nothing comes between while something is on air.
        assertEquals(TalkDecision.Nothing, decide(due.copy(silentMs = null)))
    }

    // ---- ⑥ facilities ----

    @Test
    fun `a facility is mentioned when it fits, even right after a switch`() {
        val due = calm.copy(elapsedMs = 25 * minute, facilities = listOf(toilet))
        assertEquals(TalkDecision.NearFacility::class, decide(due)::class)
        assertEquals(TalkDecision.NearFacility::class, decide(due.copy(justSwitched = true))::class)
        // Toilets only after twenty minutes of walking.
        assertEquals(TalkDecision.Nothing, decide(due.copy(elapsedMs = 15 * minute)))
        assertEquals(TalkDecision.Nothing, decide(due.copy(mentionedFacilities = setOf("t1"))))
    }

    // ---- ⑦ rest ----

    @Test
    fun `a rest remark after standing a while, if the channel and the level want one`() {
        val resting = calm.copy(restMinutes = TalkDecider.REST_MINUTES)
        assertEquals(TalkDecision.Rest(TalkDecider.REST_MINUTES), decide(resting))
        assertEquals(TalkDecision.Nothing, decide(resting.copy(restMinutes = TalkDecider.REST_MINUTES - 1)))
        assertEquals(TalkDecision.Nothing, decide(resting.copy(restRemarked = true)))
        assertEquals(TalkDecision.Nothing, decide(resting.copy(level = TalkLevel.QUIET)))
        assertEquals(TalkDecision.Nothing, decide(resting.copy(events = allEvents - TalkEventKind.REST)))
        assertEquals(TalkDecision.Nothing, decide(resting.copy(justSwitched = true)))
        // A facility that fits comes first.
        assertEquals(TalkDecision.NearFacility::class, decide(resting.copy(elapsedMs = 25 * minute, facilities = listOf(toilet)))::class)
    }

    // ---- ⑧ milestones ----

    @Test
    fun `a milestone by distance or by time`() {
        assertEquals(TalkDecision.Milestone, decide(calm.copy(distanceM = 1000.0)))
        assertEquals(TalkDecision.Milestone, decide(calm.copy(lastMilestoneAt = now - 15 * minute, distanceM = 150.0)))
        // Time alone isn't enough without having moved.
        assertEquals(TalkDecision.Nothing, decide(calm.copy(lastMilestoneAt = now - 15 * minute, distanceM = 50.0)))
        assertEquals(TalkDecision.Nothing, decide(calm.copy(distanceM = 1000.0, justSwitched = true)))
        // A rest remark comes first.
        assertEquals(TalkDecision.Rest::class, decide(calm.copy(distanceM = 1000.0, restMinutes = 5))::class)
    }

    @Test
    fun `a channel that keeps quiet on milestones still saves a checkpoint`() {
        assertEquals(TalkDecision.Checkpoint, decide(calm.copy(distanceM = 1000.0, events = allEvents - TalkEventKind.MILESTONE)))
    }

    @Test
    fun `a channel can't silence the weather, sunset or facilities (channels_md V-08)`() {
        val silent = calm.copy(events = emptySet())
        assertEquals(TalkDecision.WeatherTurn::class, decide(silent.copy(weather = thunderComing))::class)
        assertEquals(TalkDecision.Sunset(20), decide(silent.copy(weather = sunsetIn(20))))
        assertEquals(TalkDecision.NearFacility::class, decide(silent.copy(elapsedMs = 25 * minute, facilities = listOf(toilet)))::class)
        // ...while what it can switch off stays off.
        assertEquals(TalkDecision.Nothing, decide(silent.copy(spots = listOf(spot("八幡宮", 30f)), restMinutes = 1)))
        assertEquals(TalkDecision.Checkpoint, decide(silent.copy(distanceM = 1000.0)))
    }

    @Test
    fun `a spot told of ahead is said on coming to it, though the preview started the spot gap again (REQ-NEARBY-TALK F-11)`() {
        // Previewed a minute ago at a bicycle's speed: the gap between spot talks (2 min) isn't over yet.
        val justPreviewed = calm.copy(lastSpotTalkAt = now - minute)
        assertEquals(TalkDecision.Nothing, decide(justPreviewed.copy(spots = listOf(spot("八幡宮", 40f)))))
        assertEquals(TalkDecision.Spot(poi("八幡宮"), 40), decide(justPreviewed.copy(spots = listOf(spot("八幡宮", 40f, previewed = true)))))
        // A little wider than a spot's reach, as the way can pass it at a side; not farther.
        assertEquals(TalkDecision.Spot(poi("八幡宮"), 90), decide(justPreviewed.copy(spots = listOf(spot("八幡宮", 90f, previewed = true)))))
        assertEquals(TalkDecision.Nothing, decide(justPreviewed.copy(spots = listOf(spot("八幡宮", 120f, previewed = true)))))
        // Once, and not where the channel doesn't say the spots.
        assertEquals(TalkDecision.Nothing, decide(justPreviewed.copy(spots = listOf(spot("八幡宮", 40f, previewed = true, already = true)))))
        assertEquals(
            TalkDecision.Nothing,
            decide(justPreviewed.copy(events = allEvents - TalkEventKind.SPOT, spots = listOf(spot("八幡宮", 40f, previewed = true)))),
        )
        // Riding a vehicle too (platform RIDING R-3).
        assertEquals(TalkDecision.Spot(poi("八幡宮"), 40), decide(justPreviewed.copy(riding = true, spots = listOf(spot("八幡宮", 40f, previewed = true)))))
    }

    @Test
    fun `on a train or a bus only a spot seen from the window is said, and nothing is told of ahead (platform RIDING R-13)`() {
        val small = spot("小さな祠", 30f)
        val notable = NearbySpot(Poi("浅草寺", "浅草寺", 35.0, 139.0, "寺院", mapOf("wikipedia" to "ja:浅草寺")), 40f, false, false)
        val onTrain = calm.copy(transit = true, riding = true)
        assertEquals(TalkDecision.Nothing, decide(onTrain.copy(spots = listOf(small))))
        assertEquals(TalkDecision.Spot(notable.poi, 40), decide(onTrain.copy(spots = listOf(small, notable))))
        val ahead = AheadSpot(Poi("雷門", "雷門", 35.0, 139.0, "史跡", mapOf("wikipedia" to "ja:雷門")), 250f, "前方")
        assertEquals(TalkDecision.Nothing, decide(onTrain.copy(ahead = listOf(ahead))))
        // Off the train, on foot, all as before; and a walk on foot that rides now and then keeps them (R-3).
        assertEquals(TalkDecision.Spot(small.poi, 30), decide(onTrain.copy(riding = false, spots = listOf(small))))
        assertEquals(TalkDecision.Spot(small.poi, 30), decide(calm.copy(riding = true, spots = listOf(small))))
        assertTrue(decide(calm.copy(riding = true, ahead = listOf(ahead))) is TalkDecision.Preview)
    }

    @Test
    fun `a spot ahead is told of only if the way passes near enough to say it on coming (REQ-NEARBY-TALK F-10・D-26)`() {
        // 250 m ahead, 30° to a side: the way passes it 125 m off, beyond where a told-of spot is said (100 m).
        val shrine = Poi("宝町稲荷神社", "宝町稲荷神社", 35.0, 139.0, "神社", mapOf("wikipedia" to "ja:宝町稲荷神社"))
        val offside = calm.copy(ahead = listOf(AheadSpot(shrine, 250f, "前方", passM = 125f)))
        assertEquals(TalkDecision.Nothing, decide(offside))
        assertTrue(decide(offside.copy(ahead = listOf(AheadSpot(shrine, 250f, "前方", passM = 80f)))) is TalkDecision.Preview)
    }

    @Test
    fun `the walk's rules, in order, and those a channel can't switch off`() {
        assertEquals(
            listOf("weather", "greeting", "regional", "previewed spot", "spot", "point", "preview", "sunset", "facility", "cued spot", "rest", "milestone", "chat"),
            TalkDecider.rules.map { it.name },
        )
        // ECOSYSTEM E-6: what the profile lists as events a channel can't stop (channel-package-format.md F-4).
        assertEquals(setOf("weather", "sunset", "facility"), TalkDecider.rules.filter { it.safety }.map { it.name }.toSet())
    }

    @Test
    fun `the talk level sets the spacing`() {
        // QUIET: two kilometres between milestones, five minutes between spot talks.
        assertEquals(TalkDecision.Nothing, decide(calm.copy(level = TalkLevel.QUIET, distanceM = 1000.0)))
        assertEquals(TalkDecision.Milestone, decide(calm.copy(level = TalkLevel.CHATTY, distanceM = 500.0)))
        val spotSoon = calm.copy(spots = listOf(spot("八幡宮", 30f)), lastSpotTalkAt = now - 3 * minute)
        assertEquals(TalkDecision.Nothing, decide(spotSoon.copy(level = TalkLevel.QUIET)))
        assertEquals(TalkDecision.Spot::class, decide(spotSoon)::class)
    }

    // ---- a notable spot a little ahead (platform REQ-NEARBY-TALK F-10〜F-13) ----

    private fun notable(name: String, category: String = "寺院") = Poi(name, name, 35.0, 139.0, category, mapOf("wikipedia" to "ja:$name"))
    private fun ahead(poi: Poi, distanceM: Float) = AheadSpot(poi, distanceM, "前方")

    @Test
    fun `a notable spot a little ahead is told of, to 50m`() {
        val decision = decide(calm.copy(ahead = listOf(ahead(notable("宝戒寺"), 238f))))
        assertEquals(TalkDecision.Preview(notable("宝戒寺"), 250, "前方"), decision)
    }

    @Test
    fun `only notable spots, past the spots within reach and not too far, are told of ahead`() {
        assertEquals(TalkDecision.Nothing, decide(calm.copy(ahead = listOf(ahead(poi("祠"), 200f)))))
        assertEquals(TalkDecision.Nothing, decide(calm.copy(ahead = listOf(ahead(notable("宝戒寺"), 40f)))))
        assertEquals(TalkDecision.Nothing, decide(calm.copy(ahead = listOf(ahead(notable("宝戒寺"), 350f)))))
        assertEquals(TalkDecision.Nothing, decide(calm.copy(ahead = listOf(ahead(notable("宝戒寺"), 200f)), skippedCategories = setOf("寺院"))))
    }

    @Test
    fun `a spot within reach comes before one ahead, and the spot gap holds`() {
        val withSpot = calm.copy(spots = listOf(spot("八幡宮", 30f)), ahead = listOf(ahead(notable("宝戒寺"), 200f)))
        assertTrue(decide(withSpot) is TalkDecision.Spot)
        assertEquals(TalkDecision.Nothing, decide(calm.copy(ahead = listOf(ahead(notable("宝戒寺"), 200f)), lastSpotTalkAt = now - 30_000, lastSpokeAt = now - 30_000, silentMs = 20_000)))
    }

    @Test
    fun `nothing is told of ahead on a quiet level, a channel that turns it off, or standing still`() {
        val ahead = listOf(ahead(notable("宝戒寺"), 200f))
        assertTrue(decide(calm.copy(ahead = ahead, level = TalkLevel.QUIET)) !is TalkDecision.Preview)
        assertTrue(decide(calm.copy(ahead = ahead, events = allEvents - TalkEventKind.PREVIEW)) !is TalkDecision.Preview)
        assertTrue(decide(calm.copy(ahead = ahead, restMinutes = TalkDecider.STATIONARY_MINUTES)) !is TalkDecision.Preview)
    }

    @Test
    fun `of several ahead, the channel's kind, then the most notable, then the nearest`() {
        val shrine = Poi("八坂", "八坂", 35.0, 139.0, "神社", mapOf("wikipedia" to "ja:八坂"))
        val temple = notable("宝戒寺")
        val far = AheadSpot(shrine, 280f, "前方")
        val near = AheadSpot(temple, 150f, "前方")
        // Both as notable (a link, a major kind): the nearer.
        assertEquals(temple, (decide(calm.copy(ahead = listOf(far, near))) as TalkDecision.Preview).poi)
        assertEquals(shrine, (decide(calm.copy(ahead = listOf(far, near), preferredCategories = setOf("神社"))) as TalkDecision.Preview).poi)
    }

    // ---- a word between the other lines (platform REQ-NEARBY-TALK F-14〜F-18) ----

    /** Walking 20 minutes, the last line 5 minutes ago, nothing else due; the AI can be asked. */
    private val quietStretch = calm.copy(
        aiReady = true, elapsedMs = 20 * minute, lastSpokeAt = now - 5 * minute, silentMs = 5 * minute - 10_000, lastMilestoneAt = now - 5 * minute, distanceM = 300.0,
    )

    @Test
    fun `after the small-talk gap with nothing to say, a chat on the first topic`() {
        assertEquals(TalkDecision.Chat(ChatTopic.SEASON_WEATHER), decide(quietStretch))
        // Not before the silence (30 seconds on the normal level), nor while something is on air.
        assertEquals(TalkDecision.Nothing, decide(quietStretch.copy(lastSpokeAt = now - minute, silentMs = 29_000)))
        assertEquals(TalkDecision.Nothing, decide(quietStretch.copy(silentMs = null)))
    }

    @Test
    fun `no chat without the AI, on a quiet level, or a channel that turns it off`() {
        assertEquals(TalkDecision.Nothing, decide(quietStretch.copy(aiReady = false)))
        assertTrue(decide(quietStretch.copy(level = TalkLevel.QUIET)) !is TalkDecision.Chat)
        assertEquals(TalkDecision.Nothing, decide(quietStretch.copy(events = allEvents - TalkEventKind.CHAT)))
    }

    @Test
    fun `standing still, a chat comes after the rest remark (REQ-NEARBY-TALK D-20, F-18)`() {
        val standing = quietStretch.copy(restMinutes = TalkDecider.REST_MINUTES)
        assertEquals(TalkDecision.Rest::class, decide(standing)::class)
        assertEquals(TalkDecision.Chat(ChatTopic.SEASON_WEATHER), decide(standing.copy(restRemarked = true)))
        assertEquals(TalkDecision.Chat(ChatTopic.SEASON_WEATHER), decide(quietStretch.copy(restMinutes = TalkDecider.STATIONARY_MINUTES)))
    }

    @Test
    fun `a chat the AI didn't answer isn't tried again at once`() {
        assertEquals(TalkDecision.Nothing, decide(quietStretch.copy(lastChatAt = now - 29_000)))
    }

    @Test
    fun `a milestone due comes before a chat`() {
        assertEquals(TalkDecision.Milestone, decide(quietStretch.copy(distanceM = 1500.0)))
    }

    @Test
    fun `topics go in turn, never one of the last two, and only those there is something for`() {
        assertEquals(ChatTopic.TIME_OF_DAY, ChatTopic.next(listOf(ChatTopic.SEASON_WEATHER), 0, nearbyKnown = true))
        assertEquals(ChatTopic.NEARBY, ChatTopic.next(listOf(ChatTopic.TIME_OF_DAY, ChatTopic.ROUTE), 0, nearbyKnown = true))
        // No spots around, too early for the body: on to the channel's topic.
        assertEquals(ChatTopic.CHANNEL, ChatTopic.next(listOf(ChatTopic.TIME_OF_DAY, ChatTopic.ROUTE), 0, nearbyKnown = false))
        assertEquals(ChatTopic.BODY, ChatTopic.next(listOf(ChatTopic.ROUTE, ChatTopic.NEARBY), ChatTopic.BODY_AFTER_MS, nearbyKnown = true))
        // Round again after the last.
        assertEquals(ChatTopic.SEASON_WEATHER, ChatTopic.next(listOf(ChatTopic.BODY, ChatTopic.CHANNEL), ChatTopic.BODY_AFTER_MS, nearbyKnown = true))
    }

    @Test
    fun `the calendar comes after the time of day, only when there is a fact to tell (REQ-KOYOMI F-9, F-10)`() {
        assertEquals(ChatTopic.CALENDAR, ChatTopic.next(listOf(ChatTopic.TIME_OF_DAY), 0, nearbyKnown = true, calendarKnown = true))
        assertEquals(ChatTopic.ROUTE, ChatTopic.next(listOf(ChatTopic.TIME_OF_DAY), 0, nearbyKnown = true, calendarKnown = false))
        assertEquals(TalkDecision.Chat(ChatTopic.CALENDAR), decide(quietStretch.copy(chatTopics = listOf(ChatTopic.SEASON_WEATHER, ChatTopic.TIME_OF_DAY), calendarKnown = true)))
    }

    @Test
    fun `no calendar without the AI or without chat, as the other chats (REQ-KOYOMI D-11, F-20)`() {
        assertEquals(TalkDecision.Nothing, decide(quietStretch.copy(aiReady = false, calendarKnown = true)))
        assertEquals(TalkDecision.Nothing, decide(quietStretch.copy(calendarKnown = true, events = allEvents - TalkEventKind.CHAT)))
    }

    // ---- a local event (platform REQ-LOCAL-EVENTS F-26, F-27) ----

    private val marketDay = io.github.duwenji.yorisoi.kit.geo.LocalEvent(
        "142042:1", "朝市", java.time.LocalDate.of(2026, 11, 21), java.time.LocalDate.of(2026, 11, 21), null, null, "広場",
        35.0, 139.0, io.github.duwenji.yorisoi.kit.geo.EventPrecision.POINT, null, null, null, null,
        io.github.duwenji.yorisoi.kit.geo.EventSource("神奈川県鎌倉市", "https://example.jp/d/1", "CC-BY-4.0"),
    )
    private val market = io.github.duwenji.yorisoi.kit.geo.NearbyLocalEvent(marketDay, 250, "北", "前方")

    @Test
    fun `a local event nearby comes before any other chat topic (REQ-LOCAL-EVENTS F-26)`() {
        assertEquals(ChatTopic.LOCAL_EVENT, ChatTopic.next(listOf(ChatTopic.LOCAL_EVENT), 0, nearbyKnown = true, songReady = true, songFirst = true, localEventKnown = true))
        assertEquals(TalkDecision.Chat(ChatTopic.LOCAL_EVENT), decide(quietStretch.copy(localEventKnown = true, calendarKnown = true)))
        // Not a turn of its own when there is none.
        assertTrue(ChatTopic.entries.none { ChatTopic.next(listOf(it), 0, nearbyKnown = true, calendarKnown = true) == ChatTopic.LOCAL_EVENT })
        // After it, the turn goes on from the topic before it.
        assertEquals(ChatTopic.ROUTE, ChatTopic.next(listOf(ChatTopic.CALENDAR, ChatTopic.LOCAL_EVENT), 0, nearbyKnown = true, calendarKnown = true))
        // No chat without the AI or without chat, as the other topics.
        assertEquals(TalkDecision.Nothing, decide(quietStretch.copy(aiReady = false, localEventKnown = true)))
    }

    @Test
    fun `a local event's venue ahead is told of before a spot ahead, as a preview is (REQ-LOCAL-EVENTS F-27)`() {
        val both = calm.copy(eventAhead = market, ahead = listOf(ahead(notable("宝戒寺"), 200f)))
        assertEquals(TalkDecision.EventPreview(market), decide(both))
        assertTrue(decide(both.copy(level = TalkLevel.QUIET)) !is TalkDecision.EventPreview)
        assertTrue(decide(both.copy(events = allEvents - TalkEventKind.PREVIEW)) !is TalkDecision.EventPreview)
        assertTrue(decide(both.copy(lastSpotTalkAt = now - 30_000, lastSpokeAt = now - 30_000, silentMs = 20_000)) !is TalkDecision.EventPreview)
        // A spot within reach still comes first.
        assertTrue(decide(both.copy(spots = listOf(spot("八幡宮", 30f)))) is TalkDecision.Spot)
    }

    // ---- a season's song (platform REQ-NEARBY-TALK F-23) ----

    @Test
    fun `a song is one of the chat's topics, only when one can be played`() {
        // The topics in turn: a local event isn't one of them (REQ-LOCAL-EVENTS F-26).
        val all = ChatTopic.entries.filter { it != ChatTopic.SONG && it != ChatTopic.LOCAL_EVENT }
        assertEquals(ChatTopic.SONG, ChatTopic.next(all.takeLast(2), ChatTopic.BODY_AFTER_MS, nearbyKnown = true, songReady = true))
        assertEquals(ChatTopic.SEASON_WEATHER, ChatTopic.next(all.takeLast(2), ChatTopic.BODY_AFTER_MS, nearbyKnown = true, songReady = false))
        assertEquals(
            TalkDecision.Chat(ChatTopic.SONG),
            decide(quietStretch.copy(chatTopics = all.takeLast(2), elapsedMs = 40 * minute, songReady = true)),
        )
    }

    @Test
    fun `without the AI, no chat but the season's song, after its fixed word (REQ-KOYOMI F-43)`() {
        // aiReady is false both with no AI set up and with the hour's limit reached (WalkService).
        assertEquals(TalkDecision.Chat(ChatTopic.SONG), decide(quietStretch.copy(aiReady = false, songReady = true)))
        // No song to play: nothing at all.
        assertEquals(TalkDecision.Nothing, decide(quietStretch.copy(aiReady = false, songReady = false)))
        // Not again right after a song was tried (played or not): the small-talk gap holds it back.
        assertEquals(TalkDecision.Nothing, decide(quietStretch.copy(aiReady = false, songReady = true, chatTopics = listOf(ChatTopic.SONG), lastChatAt = now - 29_000)))
        // The second song, or a try again after one that couldn't be played, once the gap has passed (F-23).
        assertEquals(TalkDecision.Chat(ChatTopic.SONG), decide(quietStretch.copy(aiReady = false, songReady = true, chatTopics = listOf(ChatTopic.SONG))))
        // Still not on a quiet level or a channel without chat.
        assertTrue(decide(quietStretch.copy(aiReady = false, songReady = true, level = TalkLevel.QUIET)) !is TalkDecision.Chat)
        assertEquals(TalkDecision.Nothing, decide(quietStretch.copy(aiReady = false, songReady = true, events = allEvents - TalkEventKind.CHAT)))
    }

    @Test
    fun `the walk's first song comes before the other topics (REQ-KOYOMI F-42)`() {
        assertEquals(TalkDecision.Chat(ChatTopic.SONG), decide(quietStretch.copy(songReady = true, songFirst = true)))
        assertEquals(TalkDecision.Chat(ChatTopic.SEASON_WEATHER), decide(quietStretch.copy(songReady = true, songFirst = false)))
    }

    @Test
    fun `the walk's first song doesn't wait its turn (REQ-KOYOMI F-42)`() {
        assertEquals(ChatTopic.SONG, ChatTopic.next(listOf(ChatTopic.SEASON_WEATHER), 0, nearbyKnown = true, songReady = true, songFirst = true))
        // No song on the device yet: the usual turn.
        assertEquals(ChatTopic.TIME_OF_DAY, ChatTopic.next(listOf(ChatTopic.SEASON_WEATHER), 0, nearbyKnown = true, songReady = false, songFirst = true))
        // A song was just tried and couldn't be played: not again at once.
        assertEquals(ChatTopic.TIME_OF_DAY, ChatTopic.next(listOf(ChatTopic.SEASON_WEATHER, ChatTopic.SONG), 0, nearbyKnown = true, songReady = true, songFirst = true))
        // After the first, songs take their turn.
        assertEquals(ChatTopic.TIME_OF_DAY, ChatTopic.next(listOf(ChatTopic.SEASON_WEATHER), 0, nearbyKnown = true, songReady = true, songFirst = false))
    }

    @Test
    fun `from the start of a walk, at most two a walk, twenty minutes apart (F-23, REQ-KOYOMI F-42)`() {
        assertEquals(null, SongMoment.block(0, 0, now))
        assertEquals(SongBlock.GAP, SongMoment.block(1, now - 19 * minute, now))
        assertEquals(null, SongMoment.block(1, now - 20 * minute, now))
        assertEquals(SongBlock.COUNT, SongMoment.block(2, now - 60 * minute, now))
    }

    @Test
    fun `a song at its place counts among the two, without waiting for the gap (F-42)`() {
        assertEquals(null, SongMoment.blockAtPlace(0))
        assertEquals(null, SongMoment.blockAtPlace(1))
        assertEquals(SongBlock.COUNT, SongMoment.blockAtPlace(2))
    }

    @Test
    fun `the catalog's words for now`() {
        assertEquals("clear", SongMoment.weather(Weather("晴れ", 20.0, 0.0, code = 0)))
        assertEquals("rain", SongMoment.weather(Weather("雨", 20.0, 1.0, code = 61)))
        assertEquals("snow", SongMoment.weather(Weather("雪", 0.0, 1.0, code = 73)))
        assertEquals("cloudy", SongMoment.weather(Weather("くもり", 20.0, 0.0, code = 3)))
        assertEquals(null, SongMoment.weather(null))
    }

    /** platform TALK-QUALITY C-5 ③: a narration is made ahead only if it can be said on arrival. */
    @Test
    fun `a spot's narration is made ahead only when the gap between spot talks will have passed by then`() {
        val now = 10_000_000L
        val gap = 3 * 60_000L
        // A minute since the last; 240 m at 1.2 m/s is 200 seconds more: the gap has passed by then.
        assertTrue(TalkDecider.spotGapOpenOnArrival(now, now - 60_000, gap, 240f, 1.2f))
        // Just now: not by then.
        assertFalse(TalkDecider.spotGapOpenOnArrival(now, now, gap, 120f, 1.2f))
    }

    // ---- on the way to a place picked, and at it (platform REQ-REQUESTS D-19・D-20, F-38・F-39) ----

    private val onTheWay = DestinationMode.OnTheWay(listOf(LatLon(35.0, 139.0), LatLon(35.01, 139.0)))

    @Test
    fun `on the way no new topic of small talk starts, but a spot along it is said`() {
        assertEquals(TalkDecision.Chat(ChatTopic.SEASON_WEATHER), decide(quietStretch))
        assertEquals(TalkDecision.Nothing, decide(quietStretch.copy(destination = onTheWay)))
        assertEquals(TalkDecision.Spot(poi("寺"), 40), decide(calm.copy(destination = onTheWay, spots = listOf(spot("寺", 40f)))))
    }

    @Test
    fun `at the place reached only the safety turns are said`() {
        val there = calm.copy(destination = DestinationMode.Stayed)
        assertEquals(TalkDecision.Nothing, decide(there.copy(spots = listOf(spot("寺", 40f)))))
        assertEquals(TalkDecision.Nothing, decide(quietStretch.copy(destination = DestinationMode.Stayed)))
        assertEquals(TalkDecision.Nothing, decide(there.copy(facilities = listOf(toilet), elapsedMs = 90 * minute)))
        assertEquals(TalkDecision.Sunset(20), decide(there.copy(weather = sunsetIn(20))))
        assertEquals(TalkDecision.WeatherTurn::class, decide(there.copy(weather = thunderComing))::class)
    }
}
