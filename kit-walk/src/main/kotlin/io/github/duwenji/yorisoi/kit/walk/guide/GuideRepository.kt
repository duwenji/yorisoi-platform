package io.github.duwenji.yorisoi.kit.walk.guide

import io.github.duwenji.yorisoi.core.format.NarratorStyle
import io.github.duwenji.yorisoi.core.text.Languages
import io.github.duwenji.yorisoi.kit.llm.AiCall
import io.github.duwenji.yorisoi.kit.llm.AiGateway
import io.github.duwenji.yorisoi.kit.llm.LlmClient
import io.github.duwenji.yorisoi.kit.llm.OutputCheck
import io.github.duwenji.yorisoi.kit.llm.Purpose
import io.github.duwenji.yorisoi.kit.llm.RelayClient
import io.github.duwenji.yorisoi.kit.geo.NearbyHighlight
import io.github.duwenji.yorisoi.kit.geo.Poi
import io.github.duwenji.yorisoi.kit.mood.Environment
import io.github.duwenji.yorisoi.core.prompt.PromptTemplates
import io.github.duwenji.yorisoi.kit.channel.material.Ground
import io.github.duwenji.yorisoi.kit.companion.TalkLines
import io.github.duwenji.yorisoi.kit.llm.ContentReview
import io.github.duwenji.yorisoi.kit.llm.GroundingCheck
import io.github.duwenji.yorisoi.kit.llm.ReviewRecord
import kotlinx.coroutines.CompletableDeferred
import io.github.duwenji.yorisoi.kit.llm.AiRoute
import io.github.duwenji.yorisoi.kit.llm.AiUsage
import io.github.duwenji.yorisoi.kit.walk.settings.GuideSettings
import io.github.duwenji.yorisoi.kit.walk.settings.SettingsRepository
import io.github.duwenji.yorisoi.kit.channel.Station
import java.util.concurrent.ConcurrentHashMap
import io.github.duwenji.yorisoi.kit.walk.station.guideSystemVars
import io.github.duwenji.yorisoi.core.walk.prompts.WalkPromptPack
import io.github.duwenji.yorisoi.kit.app.SpotHint
import io.github.duwenji.yorisoi.core.walk.prompts.WalkPrompts

/**
 * The AI service: narrations for spots, cached so each spot is generated (and billed) once, and
 * free-form lines for the companion. The producers in `material/` decide what stands in without it.
 * The operator's AI goes through [relay] (null in a build without one; platform API-AI-RELAY).
 */
class GuideRepository(
    private val settingsRepo: SettingsRepository,
    /** The app's prompt pack, whose `guide/system` [prompts] renders. */
    private val pack: WalkPromptPack,
    private val prompts: PromptTemplates,
    usage: AiUsage,
    relay: RelayClient?,
    /** Where the user is now, for whether they're outside the channel's regions (REQ-CHANNEL-CONTROLS D-1); null when unknown. */
    private val where: () -> Pair<Double, Double>? = { null },
) {
    /** Whether the user is outside [channel]'s regions now. */
    fun outsideRegion(channel: Station): Boolean = where()?.let { (lat, lon) -> channel.outsideRegion(lat, lon) } == true

    /** Reaching the AI, within the day's limit, is platform kit-llm's. */
    val gateway = AiGateway({ settingsRepo.settings.value.connection }, usage, relay)

    /**
     * Whether today's calls reached the limit: the user's on their own key (platform AI-ROLES H-9), the
     * relay's on the operator's AI (API-AI-RELAY R-2); cached narrations still come.
     */
    fun limitReached(): Boolean = gateway.limitReached()

    private val cache = ConcurrentHashMap<String, String>()

    /**
     * The maker and the reviewer (platform TALK-QUALITY 第 2 部): narrations made ahead and bundles of chats are
     * reviewed and rewritten before they are said (C-5 ①〜③); a narration made as the user comes to the spot is
     * reviewed once and not rewritten (C-5 ④); other talk made on the spot gets the machine's check only (C-6・C-7).
     */
    val review = ContentReview(gateway)

    /** Hears of every narration reviewed, for the developer's record (C-11). */
    var onReviewed: (ReviewRecord) -> Unit
        get() = review.onReviewed
        set(value) {
            review.onReviewed = value
        }

    /** What the app reads out of a reply: lines it may say (platform AI-ROLES H-6 ③). */
    val lines = TalkLines { OutputCheck.violation(it, Languages.current) == null }

    /** The spots whose narration is to be made ahead and reviewed (C-5 ③), by id. */
    private val ahead = ConcurrentHashMap.newKeySet<String>()

    /** Narrations being made ahead, by cache key: one asked for meanwhile waits for it. */
    private val making = ConcurrentHashMap<String, CompletableDeferred<String>>()

    /** [poiId]'s next narration is made ahead, while the user comes to it, and reviewed (C-5 ③). */
    fun makeAhead(poiId: String) {
        ahead += poiId
    }

    /** [poiId]'s narration isn't made ahead after all: the next one is made on the spot. */
    fun dropAhead(poiId: String) {
        ahead -= poiId
    }

    /** The lines to say a little after each spot's narration, by spot, as of its latest narration (platform REQ-NEARBY-TALK D-23・F-38). */
    private val more = ConcurrentHashMap<String, List<String>>()

    /** The lines to say a little after [poiId]'s narration; empty when it has none. */
    fun moreAbout(poiId: String): List<String> = more[moreKey(poiId)].orEmpty()

    private fun moreKey(poiId: String) = "${Languages.current.tag}/$poiId"

    /**
     * Hears of each narration asked for, for the developer's record (platform REQ-ENVIRONMENT R-a): the spot,
     * the sky's part of the key, whether it came from the cache, and, when not, whether only the sky kept
     * a narration made before from being used.
     */
    var onGuide: (poiId: String, sky: String, cached: Boolean, otherSky: Boolean) -> Unit = { _, _, _, _ -> }

    /** A narration was made: the 参考の文章 it was given and how many mores it has, for the record (platform REQ-RICH-TALK F-29). */
    var onRefs: (poiId: String, refs: List<io.github.duwenji.yorisoi.kit.geo.SpotRef>, more: Int) -> Unit = { _, _, _ -> }

    /** Hears of every call made, for the developer's record of a walk. */
    var onCall: (AiCall) -> Unit
        get() = gateway.onCall
        set(value) {
            gateway.onCall = value
        }

    /**
     * The AI's narration of [poi] on [channel], whose slots and guide length shape it, written from
     * [grounds] when there are any (API-MATERIALS「AI の根拠」), under the [sky] (platform REQ-ENVIRONMENT F-10), in its mood when [moodTone]. Needs
     * an AI set up. [nearby] are the spots around (platform REQ-NEARBY-TALK F-8); they
     * don't make it again: the guide says only how it is linked to them, not where they are.
     */
    suspend fun guideFor(
        poi: Poi,
        distanceM: Int?,
        channel: Station,
        grounds: List<Ground> = emptyList(),
        sky: Environment? = null,
        moodTone: Boolean = false,
        nearby: List<NearbyHighlight> = emptyList(),
        previewed: Boolean = false,
        riding: Boolean = false,
        researched: SpotHint? = null,
        refs: List<io.github.duwenji.yorisoi.kit.geo.SpotRef> = emptyList(),
        bicycle: Boolean = false,
        land: io.github.duwenji.yorisoi.kit.geo.AreaRef? = null,
    ): String {
        val settings = settingsRepo.settings.value
        // The town, river or road goes only to a spot with nothing of its own to go on (platform TALK-QUALITY P-15),
        // and such a spot is told without more (P-4): what would follow has nothing to stand on.
        val thin = GuidePrompt.thin(poi, grounds, researched?.facts, refs)
        val landRef = land?.takeIf { thin }
        check(settings.isConfigured) { "No AI service is set up" }
        val share = settings.shareLocationWithAi
        val style = channel.manifest.styleFor(settings.narratorStyle)
        val outside = outsideRegion(channel)
        // Each channel narrates in its own way, so a narration made for one isn't reused by another;
        // nor is one written before a collection's new version gave other grounds. Nor is one made under
        // another season, light or kind of sky (platform REQ-ENVIRONMENT F-11): only those few go in, so
        // it is still used again while they hold. The tone follows them, so it adds nothing to the key.
        val from = grounds.joinToString(",") { "${it.collection}@${it.version}#${it.resource}" }
        val ai = if (settings.aiRoute == AiRoute.OPERATOR) "operator" else "${settings.provider}/${settings.model()}"
        // A guide that follows a heads-up opens otherwise (platform REQ-NEARBY-TALK F-11): kept apart.
        // So does one for a spot passed by vehicle (platform RIDING R-6).
        // In the app's language: one made before the language changed isn't used (platform REQ-LANGUAGES F-2).
        val cacheKey = "${Languages.current.tag}/$ai/${channel.key}/${channel.guideLength}/${poi.id}/$share/$from" + (if (previewed) "/previewed" else "") + (if (riding) "/riding" else "") +
            // A walk by bicycle is told without walking words (platform RIDING R-14).
            (if (bicycle) "/bicycle" else "") +
            // A narration with researched hints is kept apart from one without, and by the hints (platform AGENT A-41).
            (researched?.let { "/researched:${it.key}" } ?: "") +
            // So is one given 参考の文章, by them (platform REQ-SPOT-REFERENCES F-16).
            (refs.takeIf { it.isNotEmpty() }?.let { r -> "/refs:" + r.joinToString("|") { it.text }.hashCode().toString(16) } ?: "") +
            GuidePrompt.skyKey(sky) +
            // A narration in a narrator's style is kept apart, by it (platform REQ-NARRATOR-STYLE F-8).
            style.takeIf { it != NarratorStyle.DEFAULT }?.let { "/style:${it.json}" }.orEmpty() +
            // Outside the channel's regions the guard says so (REQ-CHANNEL-CONTROLS D-1).
            (if (outside) "/outside" else "") +
            // A narration told with the land's story is kept apart, by it (platform TALK-QUALITY P-15).
            (landRef?.let { "/land:${it.key}" } ?: "")
        val cached = cache[cacheKey]
        onGuide(poi.id, GuidePrompt.skyKey(sky), cached != null, cached == null && GuidePrompt.otherSky(cache.keys, cacheKey, sky))
        // Kept whole, its more with it: a narration from the cache brings its more too (platform REQ-NEARBY-TALK D-23・F-38).
        val reply = cached ?: making[cacheKey]?.await() ?: run {
            val system = prompts.render(WalkPrompts.Guide.SYSTEM, channel.guideSystemVars(pack, settings.narratorStyle, outside))
            val madeAhead = ahead.remove(poi.id)
            // Made ahead, it names no distance: the user will be nearer when it is said.
            val user = prompts.render(
                WalkPrompts.Guide.USER,
                GuidePrompt.spotVars(poi, distanceM.takeUnless { madeAhead }, share, grounds, sky, moodTone, nearby, previewed, riding, researched?.facts, refs, bicycle, landRef),
            )
            if (madeAhead) {
                // Made ahead and reviewed (TALK-QUALITY C-5 ③); asked for again meanwhile, it is waited for.
                val made = CompletableDeferred<String>()
                making[cacheKey] = made
                try {
                    review.make(Purpose.GUIDE, system, user).text.also(made::complete)
                } catch (e: Throwable) {
                    made.completeExceptionally(e)
                    throw e
                } finally {
                    making.remove(cacheKey)
                }
            } else {
                // Made on the spot: reviewed once, what is found taken out, not rewritten (C-5 ④).
                review.make(Purpose.GUIDE, system, user, rewrite = false).text
            }
        }
        val guide = lines.guide(reply)
        OutputCheck.violation(guide.text, Languages.current)?.let { error("The narration has $it") }
        if (cached == null) onRefs(poi.id, refs, guide.more.size)
        cache[cacheKey] = reply
        more[moreKey(poi.id)] = if (thin) emptyList() else guide.more
        return guide.text
    }

    /**
     * The introduction of the place the user picked and heads for (platform REQ-REQUESTS F-28): what [poi]'s tags (those
     * said on arriving left out), [refs] and [researched] say, in [channel]'s voice, 2 or 3 sentences. Made before
     * arriving, so it is reviewed and rewritten (TALK-QUALITY C-5). Kept by place and channel; needs an AI set up.
     */
    suspend fun introFor(poi: Poi, channel: Station, refs: List<io.github.duwenji.yorisoi.kit.geo.SpotRef> = emptyList(), researched: SpotHint? = null): String {
        val settings = settingsRepo.settings.value
        check(settings.isConfigured) { "No AI service is set up" }
        val outside = outsideRegion(channel)
        val key = "${Languages.current.tag}/intro/${channel.key}/${poi.id}" + (researched?.let { "/researched:${it.key}" } ?: "") +
            (refs.takeIf { it.isNotEmpty() }?.let { r -> "/refs:" + r.joinToString("|") { it.text }.hashCode().toString(16) } ?: "")
        cache[key]?.let { return it }
        val system = prompts.render(WalkPrompts.Guide.SYSTEM, channel.guideSystemVars(pack, settings.narratorStyle, outside))
        val user = prompts.render(
            io.github.duwenji.yorisoi.core.prompt.CommonPrompts.DESTINATION_INTRO,
            GuidePrompt.spotVars(poi, null, researched = researched?.facts, refs = refs),
        )
        val text = lines.guide(review.make(Purpose.GUIDE, system, user).text).text
        OutputCheck.violation(text, Languages.current)?.let { error("The introduction has $it") }
        cache[key] = text
        return text
    }

    /**
     * Free-form generation with the configured service; null when no AI is configured or today's
     * limit is reached, and empty when the reply can't be read out (platform AI-ROLES H-6 ③).
     */
    suspend fun chat(system: String, user: String): String? {
        val text = try {
            // Said at once, so only the machine looks (platform TALK-QUALITY C-6・C-7).
            GroundingCheck.withoutUngrounded(gateway.generate(Purpose.CHAT, system, user), user).first
        } catch (e: IllegalStateException) {
            return null
        }
        return if (OutputCheck.violation(text, Languages.current) != null) "" else text
    }

    /**
     * A bundle of chats made ahead (platform TALK-QUALITY S-2・S-7), reviewed and rewritten before it is kept
     * (C-5 ①); null when no AI is configured or today's limit is reached. Each line is checked when read out of it.
     */
    suspend fun chatsReviewed(system: String, user: String): String? = try {
        review.make(Purpose.CHAT, system, user).text
    } catch (e: IllegalStateException) {
        null
    }

    companion object {
        /** A client for the user's own key ([AiRoute.OWN_KEY]). */
        fun createClient(settings: GuideSettings): LlmClient = AiGateway.createClient(settings.connection)
    }
}
