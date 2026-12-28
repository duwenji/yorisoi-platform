package io.github.duwenji.yorisoi.kit.companion

/**
 * What a word between the other lines is about (platform REQ-NEARBY-TALK F-15), chosen by the app
 * in turn, so that the AI doesn't talk of the weather every time. [label] goes in the prompt.
 */
enum class ChatTopic(private val fixedLabel: String?) {
    SEASON_WEATHER("季節と天気"),
    TIME_OF_DAY("時間帯"),

    /**
     * A step of a thread the preparer researched (platform AGENT A-39), in its turn just before the calendar's,
     * while a step is left; the calendar facts and local events a thread tells are left out of their own turns (A-40).
     */
    RESEARCHED("調べた話"),

    /** A fact of the day's calendar, chosen by the app (platform REQ-KOYOMI F-9). */
    CALENDAR("暦"),
    /** The way come and its length; its label is the app's (walked or ridden, [label]). */
    ROUTE(null),
    /** A spot around with a 一言 from its 参考の文章 (platform REQ-RICH-TALK F-14); none without one. */
    NEARBY("周りの見どころ"),

    /** A town, river or road around with 参考の文章, not talked of on this walk or ride (platform REQ-RICH-TALK F-15・F-16). */
    PLACE("地名と土地の話"),
    BODY("体のこと（水分・休憩）"),
    CHANNEL("このチャンネルらしい話題"),

    /** A season's song, played after a word (platform REQ-NEARBY-TALK F-23). */
    SONG("季節の歌"),

    /** A local event held today nearby, from the municipality's open data (platform REQ-LOCAL-EVENTS F-26). */
    LOCAL_EVENT("近くの催し"),
    ;

    /** The topic as the prompt takes it; [route] is the app's for [ROUTE] (SanpoGuide「歩いてきた道と距離」, CycleGuide「走ってきた道と距離」). */
    fun label(route: String): String = fixedLabel ?: route

    companion object {
        /** The body comes up after this long, not at the start. */
        const val BODY_AFTER_MS = 30 * 60_000L

        /** None of the last this many again. */
        const val NOT_AGAIN = 2

        /**
         * The topics whose chats are made a few at a time and kept for later (platform REQ-NEARBY-TALK D-22・F-36); the rest are made when said:
         * the [ROUTE]'s minutes and distance would be old by the time a kept one is said.
         */
        val KEPT: Set<ChatTopic> = setOf(SEASON_WEATHER, TIME_OF_DAY, NEARBY, PLACE, BODY, CHANNEL)

        /** How many chats are made at a time. */
        const val KEPT_COUNT = 3

        /**
         * The topics with something to tell (a researched step, a calendar fact, a place's 参考の文章, a spot's 一言): one is chosen before
         * the others in turn, in this order (platform REQ-RICH-TALK F-17). The spots around go in turn: first, they would
         * come every third chat, about the same few spots.
         */
        val RICH: List<ChatTopic> = listOf(RESEARCHED, CALENDAR, PLACE)

        /** Kept topics told from 参考の文章: said first while standing still or stopped (platform REQ-RICH-TALK F-25). */
        val STOPPED_FIRST: Set<ChatTopic> = setOf(PLACE)

        /** The topics with little to tell, said at most once in [CAPPED_GAP_MS] each (platform REQ-RICH-TALK F-17). */
        val CAPPED: Set<ChatTopic> = setOf(SEASON_WEATHER, TIME_OF_DAY)
        const val CAPPED_GAP_MS = 20 * 60_000L

        /**
         * The next [count] topics to make chats on ahead, in turn after [recent] as [next] picks them,
         * starting with [first] when it is one of [KEPT]; only [KEPT] ones, each once, and a [CAPPED] one only
         * when it wasn't said in the last [CAPPED_GAP_MS] ([saidAgoMs]: how long ago each topic was last said).
         */
        fun batch(
            first: ChatTopic?, recent: List<ChatTopic>, elapsedMs: Long, nearbyKnown: Boolean, count: Int = KEPT_COUNT,
            saidAgoMs: Map<ChatTopic, Long> = emptyMap(), placeKnown: Boolean = false,
        ): List<ChatTopic> {
            val out = mutableListOf<ChatTopic>()
            first?.takeIf { it in KEPT && !capped(it, saidAgoMs) }?.let(out::add)
            while (out.size < count) {
                val usable = usable(recent + out, elapsedMs, nearbyKnown, saidAgoMs = saidAgoMs, placeKnown = placeKnown).filter { it in KEPT && it !in out }
                out += RICH.firstOrNull { it in usable } ?: inTurn(usable, recent + out) ?: break
            }
            return out
        }

        /**
         * The next topic after [recent] (oldest first), in the order above: not one of the last
         * [NOT_AGAIN] (only not the very last when that leaves none: better than falling silent), nor one there is nothing for ([nearbyKnown]: spots around; the body before
         * [BODY_AFTER_MS]; a song unless [songReady]; the calendar unless [calendarKnown], REQ-KOYOMI F-10). Null when none is left. The walk's or ride's first song
         * ([songFirst]) doesn't wait its turn (platform REQ-KOYOMI F-42). A local event not yet talked of ([localEventKnown]) comes
         * before any other topic; each is talked of once a walk or ride, and the turn then goes on from the topic before it (platform REQ-LOCAL-EVENTS F-26).
         * A [RICH] one comes before the others in turn, and a [CAPPED] one not within [CAPPED_GAP_MS] of its last ([saidAgoMs]; platform REQ-RICH-TALK F-17).
         */
        fun next(
            recent: List<ChatTopic>, elapsedMs: Long, nearbyKnown: Boolean, songReady: Boolean = false, songFirst: Boolean = false,
            calendarKnown: Boolean = false, localEventKnown: Boolean = false, researchedKnown: Boolean = false,
            saidAgoMs: Map<ChatTopic, Long> = emptyMap(), placeKnown: Boolean = false,
        ): ChatTopic? {
            if (localEventKnown) return LOCAL_EVENT
            if (songFirst && songReady && SONG !in recent.takeLast(NOT_AGAIN)) return SONG
            fun usable(notAgain: Int) = usable(recent, elapsedMs, nearbyKnown, songReady, calendarKnown, researchedKnown, saidAgoMs, placeKnown, notAgain)
            val usable = usable(NOT_AGAIN).ifEmpty { usable(1) }
            return RICH.firstOrNull { it in usable } ?: inTurn(usable, recent)
        }

        private fun capped(topic: ChatTopic, saidAgoMs: Map<ChatTopic, Long>): Boolean =
            topic in CAPPED && (saidAgoMs[topic] ?: Long.MAX_VALUE) < CAPPED_GAP_MS

        private fun usable(
            recent: List<ChatTopic>, elapsedMs: Long, nearbyKnown: Boolean, songReady: Boolean = false,
            calendarKnown: Boolean = false, researchedKnown: Boolean = false, saidAgoMs: Map<ChatTopic, Long> = emptyMap(),
            placeKnown: Boolean = false, notAgain: Int = NOT_AGAIN,
        ): List<ChatTopic> = entries.filter {
            (it != NEARBY || nearbyKnown) && (it != PLACE || placeKnown) && (it != BODY || elapsedMs >= BODY_AFTER_MS) && (it != SONG || songReady) && (it != CALENDAR || calendarKnown) && it != LOCAL_EVENT && (it != RESEARCHED || researchedKnown) &&
                it !in recent.takeLast(notAgain) && !capped(it, saidAgoMs)
        }

        /** The first of [usable] after the last of [recent] in the order above, round again from the start. */
        private fun inTurn(usable: List<ChatTopic>, recent: List<ChatTopic>): ChatTopic? {
            val after = recent.lastOrNull { it != LOCAL_EVENT }?.ordinal ?: -1
            return usable.firstOrNull { it.ordinal > after } ?: usable.firstOrNull()
        }
    }
}
