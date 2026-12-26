package io.github.duwenji.yorisoi.kit.channel.material

import io.github.duwenji.yorisoi.core.text.Languages
import io.github.duwenji.yorisoi.core.format.material.About
import io.github.duwenji.yorisoi.core.format.material.Exposure
import io.github.duwenji.yorisoi.core.format.material.Fetch
import io.github.duwenji.yorisoi.core.format.material.MaterialType
import io.github.duwenji.yorisoi.core.format.material.ProducerDescriptor
import io.github.duwenji.yorisoi.core.format.material.Resource
import io.github.duwenji.yorisoi.core.format.material.Resources
import io.github.duwenji.yorisoi.core.format.material.SubjectKind
import io.github.duwenji.yorisoi.core.format.material.Trust
import kotlin.math.cos
import kotlin.math.hypot

/**
 * Material a third party made ahead: a channel's own resources (`self`) or a collection it
 * declares (by its alias). Everything was fetched and checked when the channel was chosen, so
 * producing only reads the device and tells no one the subject (API-MATERIALS P-1).
 *
 * @param stage the app stage (API-CHANNEL-PACKAGE M-1): resources of a later one are passed over.
 * @param producerName shown beside the credit (API-CHANNEL-LIST `collections[].producerName`); null for the channel's own.
 */
class ResourceProducer(
    id: String,
    private val resources: Resources,
    private val text: (Resource) -> String?,
    private val bytes: (Resource) -> ByteArray?,
    trial: Boolean,
    private val stage: Int,
    private val producerName: String? = null,
) : Producer {
    override val descriptor = ProducerDescriptor(
        id, 1, MaterialType.entries.toSet(), setOf(SubjectKind.SPOT, SubjectKind.POINT),
        if (trial) Trust.TRIAL else Trust.REVIEWED, Fetch.PREFETCH, Exposure.NONE, generated = false,
    )

    override suspend fun produce(request: MaterialRequest): MaterialResult {
        val id = request.id
        val candidates = if (id != null) {
            listOfNotNull(resources[id])
        } else {
            resources.items.filter { r -> r.about?.let { SubjectMatch.matches(it, request.subject) } == true }
        }
        var missing = false
        for (r in candidates) {
            when (val read = readResource(r, request, stage, text, bytes, descriptor.id, producerName)) {
                is ResourceRead.Ok -> return MaterialResult.Ready(read.material)
                ResourceRead.Missing -> missing = true
                ResourceRead.No -> Unit
            }
        }
        // Not fetched yet (no space, or a failure): the next refresh brings it.
        return if (missing) MaterialResult.Unavailable(MaterialResult.Reason.NOT_PREPARED) else MaterialResult.None
    }
}

/** A resource read for a request: its material, not fetched yet, or not something this request can show. */
internal sealed interface ResourceRead {
    data class Ok(val material: Material) : ResourceRead
    data object Missing : ResourceRead
    data object No : ResourceRead
}

/**
 * Reads [r] as material for [request]: of a type it accepts and the app's [stage] shows, a text
 * within its length. [producerName] is shown beside the credit (a collection's producer).
 */
internal fun readResource(
    r: Resource, request: MaterialRequest, stage: Int, text: (Resource) -> String?, bytes: (Resource) -> ByteArray?,
    producerId: String, producerName: String?,
): ResourceRead {
    if (r.type !in request.accepts || stageOf(r.type) > stage) return ResourceRead.No
    val content = when (r.type) {
        // The limit is in Japanese characters: as long to read in the app's language (REQ-LANGUAGES D-6).
        MaterialType.TEXT -> text(r)?.takeIf { t ->
            request.maxTextChars?.let { t.codePointCount(0, t.length) <= Languages.current.fromJapanese(it) } ?: true
        }?.let(Content::Text)
        MaterialType.IMAGE -> bytes(r)?.let(Content::EncodedImage) ?: return ResourceRead.Missing
        // Audio and video come with later app stages.
        else -> null
    } ?: return ResourceRead.No
    // A collection's text often has no credit of its own; whose it is is still shown.
    val credit = r.credit?.let { Credit(it.author, it.license, it.source, via = producerName) }
        ?: producerName?.let { Credit(null, null, via = it) }
    return ResourceRead.Ok(Material(r.type, content, producerId, credit, alt = r.alt(Languages.current.tag)))
}

private fun stageOf(type: MaterialType) = when (type) {
    MaterialType.VIDEO -> 3
    MaterialType.AUDIO -> 2
    else -> 1
}

/** Where a spot is: what matching by name measures from (API-CHANNEL-PACKAGE「きっかけ」`spot.name`). */
data class SpotPlace(val lat: Double, val lon: Double)

/**
 * Where the spots the app has found are, by their OSM id. A cue or a `spots.skip` entry names a spot by its id and,
 * optionally, its name; a spot of that name counts as the one meant only within [SubjectMatch.SAME_NAME_WITHIN_M]
 * of the spot of that id, so the app has to know where that one is.
 */
fun interface SpotLocator {
    /** Where the spot [osm] is, or null when the app hasn't found it. */
    fun locate(osm: String): SpotPlace?

    companion object {
        /** A locator of [spots], given by their id and position. */
        fun <T> of(spots: Collection<T>, id: (T) -> String, place: (T) -> SpotPlace): SpotLocator {
            val byId by lazy { spots.associateBy(id) }
            return SpotLocator { osm -> byId[osm]?.let(place) }
        }
    }
}

/**
 * Whether material is about a cue's subject (API-MATERIALS `about`, matched as API-CHANNEL-PACKAGE matches cues).
 * A spot is the same by its OSM id, or by its name: the spot is already within reach of the user,
 * so a spot of that name there is the one meant (the area and the node of one place have
 * different ids). A point holds what lies within its radius; material about a point is about the point
 * only, not the spots within it (REQ-CHANNEL-CONTROLS D-9). Material about an area is matched by [AreaGrounding] instead.
 */
object SubjectMatch {
    fun matches(about: About, subject: Subject): Boolean = when (subject) {
        is Subject.Spot -> when (about) {
            is About.Spot -> about.osm == subject.id || (about.name != null && about.name == subject.name &&
                distance(about.lat, about.lon, subject.lat, subject.lon) <= SAME_NAME_WITHIN_M)
            is About.Point -> false
            is About.Area -> false
        }
        is Subject.Point -> when (about) {
            is About.Spot -> distance(about.lat, about.lon, subject.lat, subject.lon) <= subject.radiusM
            is About.Point -> distance(about.lat, about.lon, subject.lat, subject.lon) <= maxOf(about.radiusM, subject.radiusM)
            // Material about a town, river or road grounds the talk of places only (REQ-AREA-MATERIALS D-3).
            is About.Area -> false
        }
        else -> false
    }

    /**
     * Whether the spot [id] named [spotName] at [lat], [lon] is the one a cue or a `spots.skip` entry names by [osm] and
     * [name] (API-CHANNEL-PACKAGE「きっかけ」`spot`): by its id, or by the name within [SAME_NAME_WITHIN_M] of the
     * spot [osm] (the area and the node of one place have different ids). A spot of that name elsewhere is another
     * place (a station named after a temple, a shrine of a common name), and so is one when [locate] doesn't know
     * where the spot [osm] is.
     */
    fun names(osm: String, name: String?, id: String, spotName: String?, lat: Double, lon: Double, locate: SpotLocator): Boolean {
        if (osm == id) return true
        if (name == null || name != spotName) return false
        val at = locate.locate(osm) ?: return false
        return distance(at.lat, at.lon, lat, lon) <= SAME_NAME_WITHIN_M
    }

    /** [names] for a spot within reach. */
    fun names(osm: String, name: String?, spot: Subject.Spot, locate: SpotLocator): Boolean =
        names(osm, name, spot.id, spot.name, spot.lat, spot.lon, locate)

    /** Meters on a plane, as kit-geo `RouteGeometry.distanceM`: good to a few meters within reach. */
    fun distance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dx = Math.toRadians(lon2 - lon1) * cos(Math.toRadians(lat1)) * EARTH_RADIUS_M
        val dy = Math.toRadians(lat2 - lat1) * EARTH_RADIUS_M
        return hypot(dx, dy)
    }

    /** How near the spot of a cue's id a spot of its name has to be (API-CHANNEL-PACKAGE「きっかけ」`spot.name`), as for a revisit. */
    const val SAME_NAME_WITHIN_M = 200.0

    private const val EARTH_RADIUS_M = 6_371_000.0
}
