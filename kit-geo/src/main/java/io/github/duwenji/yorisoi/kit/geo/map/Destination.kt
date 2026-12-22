package io.github.duwenji.yorisoi.kit.geo.map

import io.github.duwenji.yorisoi.kit.geo.LatLon
import io.github.duwenji.yorisoi.kit.geo.RouteGeometry
import io.github.duwenji.yorisoi.kit.geo.WalkRoute

/**
 * What happened on the way to a place the user picked (platform REQ-REQUESTS 段 3, F-25): the app says it (F-29〜F-34).
 * [leftM] is what is left along the way (straight when the way couldn't be found); [bearingDeg] is the straight
 * direction to the place.
 */
sealed interface DestinationEvent {
    val target: RouteTarget

    data class Started(override val target: RouteTarget, val leftM: Double, val bearingDeg: Double, val onPaths: Boolean) : DestinationEvent

    /** Less than half is left of a way of [DestinationTracker.HALFWAY_FROM_M] or more: the place is introduced here (F-30). */
    data class Halfway(override val target: RouteTarget, val leftM: Double, val bearingDeg: Double) : DestinationEvent

    data class Near(override val target: RouteTarget, val leftM: Double, val bearingDeg: Double) : DestinationEvent

    data class Arrived(override val target: RouteTarget, val tookMs: Long) : DestinationEvent

    /** The user strayed and the way was looked up again (F-33). */
    data class Rerouted(override val target: RouteTarget, val distanceM: Double, val bearingDeg: Double) : DestinationEvent

    /** The user went the other way, and the way was taken off (F-34). */
    data class Left(override val target: RouteTarget, val leftM: Double) : DestinationEvent

    /** The user took the way off or picked another place: nothing is said (F-35). */
    data class Ended(override val target: RouteTarget, val reason: EndReason) : DestinationEvent

    enum class EndReason { CLEARED, OTHER }
}

/**
 * Keeps track of the way to the place the user picked (D-12), for [RouteKeeper]: the four turns of the way are each
 * given once (D-14) — started, halfway, near, arrived — and a new look-up after straying at most every
 * [REROUTE_EVERY_MS]. [nearM] is how close counts as near: 100 m on foot, more by bike (F-31).
 */
class DestinationTracker(
    private val nearM: () -> Double = { NEAR_ON_FOOT_M },
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private class Way(val target: RouteTarget, val startM: Double, val since: Long) {
        var halfway = false
        var near = false
        var reroutedAt = Long.MIN_VALUE / 2
    }

    private var way: Way? = null

    /** The target being headed for, if any. */
    val target: RouteTarget? @Synchronized get() = way?.target

    /** The way to [target] was found (or drawn straight) for the first time: a new way starts, ending any other. */
    @Synchronized
    fun found(target: RouteTarget, route: WalkRoute, here: LatLon): List<DestinationEvent> {
        if (!target.picked) return emptyList()
        if (way?.target == target) return emptyList()
        val events = mutableListOf<DestinationEvent>()
        way?.let { events += DestinationEvent.Ended(it.target, DestinationEvent.EndReason.OTHER) }
        val left = leftM(route, here, target.at)
        way = Way(target, left, clock())
        events += DestinationEvent.Started(target, left, RouteGeometry.bearingDeg(here, target.at), route.onPaths)
        return events
    }

    /** The user is at [here] on the way: halfway, near, or going the other way (F-28, F-31, F-34). */
    @Synchronized
    fun moved(route: WalkRoute, here: LatLon): List<DestinationEvent> {
        val w = way ?: return emptyList()
        val left = leftM(route, here, w.target.at)
        val bearing = RouteGeometry.bearingDeg(here, w.target.at)
        if (left > w.startM + LEFT_AFTER_M) {
            way = null
            return listOf(DestinationEvent.Left(w.target, left))
        }
        val events = mutableListOf<DestinationEvent>()
        if (!w.halfway && w.startM >= HALFWAY_FROM_M && left < w.startM / 2) {
            w.halfway = true
            events += DestinationEvent.Halfway(w.target, left, bearing)
        }
        val near = nearM()
        if (!w.near && w.startM > near && left < near) {
            w.near = true
            events += DestinationEvent.Near(w.target, left, bearing)
        }
        return events
    }

    /**
     * The way was looked up again after the user strayed from it (F-33): said at most every [REROUTE_EVERY_MS]. Going
     * the other way is seen here too, since each step away strays from the way found the step before (F-34).
     */
    @Synchronized
    fun rerouted(target: RouteTarget, route: WalkRoute, here: LatLon): DestinationEvent? {
        val w = way?.takeIf { it.target == target } ?: return null
        val left = leftM(route, here, target.at)
        if (left > w.startM + LEFT_AFTER_M) {
            way = null
            return DestinationEvent.Left(target, left)
        }
        val now = clock()
        if (now - w.reroutedAt < REROUTE_EVERY_MS) return null
        w.reroutedAt = now
        return DestinationEvent.Rerouted(target, RouteGeometry.distanceM(here, target.at), RouteGeometry.bearingDeg(here, target.at))
    }

    @Synchronized
    fun arrived(target: RouteTarget): DestinationEvent? {
        val w = way?.takeIf { it.target == target } ?: return null
        way = null
        return DestinationEvent.Arrived(target, clock() - w.since)
    }

    @Synchronized
    fun ended(reason: DestinationEvent.EndReason): DestinationEvent? {
        val w = way ?: return null
        way = null
        return DestinationEvent.Ended(w.target, reason)
    }

    private fun leftM(route: WalkRoute, here: LatLon, to: LatLon): Double =
        if (route.onPaths) RouteGeometry.remainingM(here, route.points) else RouteGeometry.distanceM(here, to)

    companion object {
        const val NEAR_ON_FOOT_M = 100.0
        const val NEAR_BY_BIKE_M = 200.0
        const val NEAR_RIDING_M = 500.0

        /** A way shorter than this has no halfway turn: the place is introduced as soon as it can be (F-30). */
        const val HALFWAY_FROM_M = 400.0

        /** How much farther than at the start the user may go before the way is taken off (F-34). */
        const val LEFT_AFTER_M = 300.0

        const val REROUTE_EVERY_MS = 2 * 60_000L
    }
}

/** What the developer's record keeps of a [DestinationEvent] (platform REQ-REQUESTS F-40): no name, only the kind. */
object DestinationRecord {
    fun fields(event: DestinationEvent): Array<Pair<String, Any?>> {
        val kind = event.target.facility?.name?.lowercase() ?: "candidate"
        val step = when (event) {
            is DestinationEvent.Started -> "started"
            is DestinationEvent.Halfway -> "halfway"
            is DestinationEvent.Near -> "near"
            is DestinationEvent.Arrived -> "arrived"
            is DestinationEvent.Rerouted -> "rerouted"
            is DestinationEvent.Left -> "left"
            is DestinationEvent.Ended -> event.reason.name.lowercase()
        }
        val detail: List<Pair<String, Any?>> = when (event) {
            is DestinationEvent.Started -> listOf("leftM" to event.leftM.toInt(), "onPaths" to event.onPaths)
            is DestinationEvent.Halfway -> listOf("leftM" to event.leftM.toInt())
            is DestinationEvent.Near -> listOf("leftM" to event.leftM.toInt())
            is DestinationEvent.Arrived -> listOf("tookS" to event.tookMs / 1000)
            is DestinationEvent.Rerouted -> listOf("distanceM" to event.distanceM.toInt())
            is DestinationEvent.Left -> listOf("leftM" to event.leftM.toInt())
            is DestinationEvent.Ended -> emptyList()
        }
        return (listOf("step" to step, "kind" to kind) + detail).toTypedArray()
    }
}

/** How the talk keeps to a place the user picked (platform REQ-REQUESTS D-19・D-20). */
sealed interface DestinationMode {
    /** No place picked, or the user has left the one reached: the talk goes as it always does. */
    data object Free : DestinationMode

    /**
     * On the way to the place along [points] (the way found, or a straight line): only spots along it are talked of,
     * and no new topic is started (F-38).
     */
    data class OnTheWay(val points: List<LatLon>) : DestinationMode {
        fun along(p: LatLon): Boolean = RouteGeometry.distanceToLineM(p, points) <= DestinationFocus.ALONG_M
    }

    /** At the place reached, until [DestinationFocus.LEAVE_M] from it: no new topic, the safety turns aside (F-39). */
    data object Stayed : DestinationMode
}

/**
 * What the talk keeps to on the way to a place the user picked and after reaching it (platform REQ-REQUESTS D-19・D-20,
 * F-38・F-39), from [DestinationTracker]'s events ([on]). [route] is the way on the map now (RouteKeeper.route), for
 * the spots along it; while it isn't there, the straight line to the place.
 */
class DestinationFocus(private val route: () -> RouteToSpot? = { null }) {
    private var heading: RouteTarget? = null
    private var stayedAt: LatLon? = null

    @Synchronized
    fun on(event: DestinationEvent) {
        when (event) {
            is DestinationEvent.Started -> {
                heading = event.target
                stayedAt = null
            }
            is DestinationEvent.Arrived -> {
                heading = null
                stayedAt = event.target.at
            }
            is DestinationEvent.Left, is DestinationEvent.Ended -> if (heading == event.target) heading = null
            else -> {}
        }
    }

    /** The mode at [here]: leaving the place reached by [LEAVE_M] makes the talk free again. */
    @Synchronized
    fun mode(here: LatLon): DestinationMode {
        stayedAt?.let { at ->
            if (RouteGeometry.distanceM(here, at) <= LEAVE_M) return DestinationMode.Stayed
            stayedAt = null
        }
        val target = heading ?: return DestinationMode.Free
        val points = route()?.takeIf { it.target == target }?.route?.points?.takeIf { it.size >= 2 }
        return DestinationMode.OnTheWay(points ?: listOf(here, target.at))
    }

    companion object {
        /** How far from the way a spot may be to be talked of on the way (F-38). */
        const val ALONG_M = 50.0

        /** How far from the place reached the user goes before the talk is as always again (D-20). */
        const val LEAVE_M = 50.0
    }
}

/** What the developer's record keeps of the talk keeping to the way (F-39): its start and end, as the quiet spans. */
object DestinationModeRecord {
    /** The `why` of a `quiet_start` for [mode]; null when the talk is free. */
    fun why(mode: DestinationMode): String? = when (mode) {
        DestinationMode.Free -> null
        is DestinationMode.OnTheWay -> "on_the_way"
        DestinationMode.Stayed -> "stayed"
    }
}
