package io.github.duwenji.yorisoi.kit.walk.material

import io.github.duwenji.yorisoi.kit.geo.Poi
import io.github.duwenji.yorisoi.kit.channel.Station
import io.github.duwenji.yorisoi.kit.geo.SpotLine
import io.github.duwenji.yorisoi.kit.geo.SpotRef

import io.github.duwenji.yorisoi.core.text.Languages
import io.github.duwenji.yorisoi.kit.mood.Environment
import io.github.duwenji.yorisoi.kit.llm.AiConnection
import io.github.duwenji.yorisoi.core.text.localized
import io.github.duwenji.yorisoi.kit.walk.companion.Surroundings
import io.github.duwenji.yorisoi.kit.channel.material.MaterialRequest
import io.github.duwenji.yorisoi.kit.channel.material.Content
import io.github.duwenji.yorisoi.kit.channel.material.Credit
import io.github.duwenji.yorisoi.kit.channel.material.Material
import io.github.duwenji.yorisoi.kit.channel.material.MaterialResult
import io.github.duwenji.yorisoi.kit.channel.material.Producer
import io.github.duwenji.yorisoi.kit.channel.material.Subject
import io.github.duwenji.yorisoi.core.format.SpotKind
import android.util.Log
import io.github.duwenji.yorisoi.kit.walk.companion.WalkCompanion
import io.github.duwenji.yorisoi.kit.geo.SpotPhotos
import io.github.duwenji.yorisoi.kit.walk.guide.GuidePrompt
import io.github.duwenji.yorisoi.kit.walk.guide.GuideRepository
import io.github.duwenji.yorisoi.kit.channel.material.MaterialResult.Reason
import io.github.duwenji.yorisoi.core.format.material.BuiltInProducers
import io.github.duwenji.yorisoi.core.format.material.MaterialType
import io.github.duwenji.yorisoi.core.prompt.PromptTemplates
import io.github.duwenji.yorisoi.kit.llm.AiRoute
import io.github.duwenji.yorisoi.kit.walk.settings.GuideSettings
import io.github.duwenji.yorisoi.kit.walk.settings.SettingsRepository
import io.github.duwenji.yorisoi.kit.mood.SoundscapeChoice
import kotlin.coroutines.cancellation.CancellationException
import io.github.duwenji.yorisoi.kit.app.SpotHint
import io.github.duwenji.yorisoi.core.walk.prompts.WalkPrompts

// The producers built into the app (API-MATERIALS「組み込みの素材提供者」). Each wraps the code that made
// this material before producers existed, so what the user sees and hears stays the same.

private fun ready(type: MaterialType, content: Content, producer: String, credit: Credit? = null) =
    MaterialResult.Ready(Material(type, content, producer, credit))

/** The AI names itself as the author of what it writes (API-MATERIALS P-3). */
/** Who wrote it: the operator's AI, or the AI service and model of the user's own key. */
private fun aiCredit(s: GuideSettings) =
    Credit(author = if (s.aiRoute == AiRoute.OPERATOR) AiConnection.operatorAiName else localized("AI（${s.model()}）", "AI (${s.model()})", "AI（${s.model()}）", "AI(${s.model()})"), license = "generated")

/** Runs [block], turning a failure into [Reason.FAILED] (cancellation still propagates). */
private inline fun failing(tag: String, block: () -> MaterialResult): MaterialResult = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Log.w(tag, "Production failed", e)
    MaterialResult.Unavailable(Reason.FAILED, e.message)
}

/** Spot narration by the AI, told of the spots around ([surroundings]). */
class AiGuideProducer(
    private val guides: GuideRepository,
    private val settings: SettingsRepository,
    private val surroundings: Surroundings? = null,
    /** Whether a spot was told of ahead on this walk (platform REQ-NEARBY-TALK F-11). */
    private val previewed: (String) -> Boolean = { false },
    /** Whether the user is riding a vehicle now (platform RIDING R-3). */
    private val riding: () -> Boolean = { false },
    /** Whether this walk is by bicycle (platform RIDING R-14). */
    private val bicycle: () -> Boolean = { false },
    /** What the preparer looked up of a spot, by its id (platform AGENT A-41). */
    private val researched: (String) -> SpotHint? = { null },
    /** The sky and the weather now (platform REQ-ENVIRONMENT F-10). */
    private val sky: () -> Environment? = { null },
    /** A spot's 参考の文章 for its narration (platform REQ-SPOT-REFERENCES F-16), as the channel allows (F-19). */
    private val references: suspend (Poi, Station) -> List<SpotRef> = { _, _ -> emptyList() },
    /** The town, river or road a spot is in, for one with nothing of its own to go on (platform TALK-QUALITY P-15). */
    private val land: suspend (Poi, Station) -> io.github.duwenji.yorisoi.kit.geo.AreaRef? = { _, _ -> null },
    /** Hears of a spot with nothing to tell of it, so the AI wasn't asked (platform TALK-QUALITY P-4). */
    private val onUngrounded: (Poi, Station) -> Unit = { _, _ -> },
) : Producer {
    override val descriptor = BuiltInProducers.AI_GUIDE

    override suspend fun produce(request: MaterialRequest): MaterialResult {
        val spot = request.subject.let { it as? PoiSubject ?: (it as? Subject.Point)?.let(::pointSpot) } ?: return MaterialResult.None
        val s = settings.settings.value
        if (!s.isConfigured) return MaterialResult.Unavailable(Reason.NO_KEY)
        return failing(TAG) {
            val station = request.context.station
            val hint = researched(spot.poi.id)
            val refs = references(spot.poi, station)
            val landRef = land(spot.poi, station)
            if (!GuidePrompt.grounded(spot.poi, request.grounding, hint?.facts, refs, landRef)) {
                // Texts that come later are for a narration made on the spot, not ahead.
                guides.dropAhead(spot.poi.id)
                onUngrounded(spot.poi, station)
                return MaterialResult.Unavailable(Reason.UNGROUNDED)
            }
            // Over the limit, a narration made before still comes from the cache; a new one doesn't.
            val text = try {
                guides.guideFor(
                    spot.poi, spot.distanceM, station, request.grounding,
                    sky(), station.moodTone,
                    surroundings?.now(except = spot.poi.id).orEmpty(),
                    previewed(spot.poi.id),
                    riding(),
                    hint,
                    refs,
                    bicycle = bicycle(),
                    land = landRef,
                )
            } catch (e: IllegalStateException) {
                if (guides.limitReached()) return MaterialResult.Unavailable(Reason.LIMIT) else throw e
            }
            val basedOn = request.grounding.map { it.producerName }.distinct()
            MaterialResult.Ready(
                Material(MaterialType.TEXT, Content.Text(text), descriptor.id, aiCredit(s), basedOn = basedOn, more = guides.moreAbout(spot.poi.id)),
            )
        }
    }

    private companion object {
        const val TAG = "AiGuideProducer"

        /**
         * A point the cue names, told of as a spot of that name (REQ-CHANNEL-CONTROLS D-10・D-11): no OSM element and
         * no tags, so nothing but its name, the material about it ([MaterialRequest.grounding]) and the spots around.
         * A point without a name has nothing for the AI to tell of.
         */
        fun pointSpot(point: Subject.Point): PoiSubject? = point.name?.let { name ->
            PoiSubject(Poi("point/${point.lat},${point.lon}", name, point.lat, point.lon, SpotKind.OTHER, emptyMap()), distanceM = null)
        }
    }
}

/** The walking companion's lines by the AI. */
class AiCompanionProducer(private val companion: WalkCompanion, private val settings: SettingsRepository) : Producer {
    override val descriptor = BuiltInProducers.AI_COMPANION

    override suspend fun produce(request: MaterialRequest): MaterialResult {
        val event = (request.subject as? EventSubject)?.event ?: return MaterialResult.None
        val c = request.context
        return failing(TAG) {
            val line = companion.aiLine(event, c.walk?.session, c.walk?.weather, c.station)
            when {
                line == null -> MaterialResult.Unavailable(if (settings.settings.value.isConfigured) Reason.LIMIT else Reason.NO_KEY)
                line.isBlank() -> MaterialResult.Unavailable(Reason.FAILED, "empty reply")
                else -> ready(MaterialType.TEXT, Content.Text(line), descriptor.id, aiCredit(settings.settings.value))
            }
        }
    }

    private companion object {
        const val TAG = "AiCompanionProducer"
    }
}

/**
 * The fixed lines used without the AI. For a spot, the summary from the map tags when there is no
 * AI set up, a short "nearby" line when the AI failed (the walk shouldn't wait on a retry), and its name
 * alone when there is nothing to tell of it ([ungroundedLine]).
 */
class FallbackTextProducer(private val prompts: PromptTemplates, private val companion: WalkCompanion) : Producer {
    override val descriptor = BuiltInProducers.FALLBACK_TEXT

    override suspend fun produce(request: MaterialRequest): MaterialResult {
        val text = ungroundedLine(request.subject, request.context.after) ?: when (val subject = request.subject) {
            is PoiSubject -> if (request.context.after?.reason == Reason.FAILED) {
                prompts.render(WalkPrompts.Fallback.of(WalkPrompts.Fallback.NEARBY, Languages.current), mapOf("name" to subject.poi.name, "category" to subject.poi.category))
            } else {
                prompts.render(WalkPrompts.Fallback.of(WalkPrompts.Fallback.GUIDE, Languages.current), GuidePrompt.fallbackVars(subject.poi))
            }
            is EventSubject -> companion.fallbackLine(subject.event, request.context.walk?.session)
            else -> return MaterialResult.None
        }
        return ready(MaterialType.TEXT, Content.Text(text), descriptor.id)
    }
}

/**
 * The fixed line of a spot, or of a point the cue names, when the AI had nothing to go on ([after], platform
 * TALK-QUALITY P-4); null otherwise.
 */
internal fun ungroundedLine(subject: Subject, after: MaterialResult.Unavailable?): String? = when {
    after?.reason != Reason.UNGROUNDED -> null
    subject is PoiSubject -> SpotLine.plain(subject.poi.name, subject.poi.category)
    subject is Subject.Point -> subject.name?.let { SpotLine.plain(it, SpotKind.OTHER) }
    else -> null
}

/** Spot photos from Wikimedia Commons, as the user's photo settings allow. */
class CommonsPhotoProducer(private val photos: SpotPhotos, private val settings: SettingsRepository) : Producer {
    override val descriptor = BuiltInProducers.COMMONS_PHOTO

    override fun peek(request: MaterialRequest): MaterialResult? {
        val spot = request.subject as? PoiSubject ?: return MaterialResult.None
        val s = settings.settings.value
        return when {
            !s.spotPhotos || !photos.hasPhotoHint(spot.poi) -> MaterialResult.None
            photos.isMetered() && !s.photosOnMobileData -> MaterialResult.Unavailable(Reason.METERED)
            else -> null
        }
    }

    override suspend fun produce(request: MaterialRequest): MaterialResult {
        peek(request)?.let { return it }
        val spot = request.subject as PoiSubject
        val photo = photos.photoFor(spot.poi) ?: return MaterialResult.None
        return ready(
            MaterialType.IMAGE, BitmapContent(photo.bitmap), descriptor.id,
            Credit(photo.author, photo.license, source = photo.pageUrl, via = "Wikimedia Commons"),
        )
    }
}

/** Background sounds synthesized on the phone; the channel's `mood.sound` picks one, or the mood does. */
class AmbientProducer : Producer {
    override val descriptor = BuiltInProducers.AMBIENT

    override suspend fun produce(request: MaterialRequest): MaterialResult {
        val mood = request.context.walk?.mood ?: return MaterialResult.None
        val sound = SoundscapeChoice.of(request.context.station.sound, mood)
        return ready(MaterialType.AUDIO, AmbientContent(sound), descriptor.id)
    }
}

/** The mood picture, drawn by the app from the current mood. */
class MoodSceneProducer : Producer {
    override val descriptor = BuiltInProducers.MOOD_SCENE

    override suspend fun produce(request: MaterialRequest): MaterialResult {
        val mood = request.context.walk?.mood ?: return MaterialResult.None
        return ready(MaterialType.IMAGE, SceneContent(mood), descriptor.id)
    }
}
