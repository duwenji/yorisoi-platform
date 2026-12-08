package io.github.duwenji.yorisoi.core.walk.prompts

import io.github.duwenji.yorisoi.core.format.GuideLength
import io.github.duwenji.yorisoi.core.format.Slot
import io.github.duwenji.yorisoi.core.format.TalkEventKind
import io.github.duwenji.yorisoi.core.prompt.CommonPrompts
import io.github.duwenji.yorisoi.core.prompt.PromptTemplates
import io.github.duwenji.yorisoi.core.text.AppLanguage

/**
 * The names of a walking app's prompt files, the same in every walking app's pack ([WalkPromptPack]), and how a
 * channel's slots go into them (API-CHANNEL-PACKAGE "組み立て方"). The apps and the channel management system's
 * review tools both build prompts through here, so a reviewer sees what the app would send.
 */
object WalkPrompts {
    object Guide {
        const val SYSTEM = "guide/system"
        const val USER = "guide/user"
    }

    object Talk {
        const val SYSTEM = "companion/system"
        const val SITUATION = "companion/situation"
        /** The channel's extra instructions for an event, appended after the event's prompt (the shared frame's). */
        const val STATION_EVENT = CommonPrompts.STATION_EVENT
    }

    /**
     * One file per walk event, in `companion/events/` and `fallback/companion/`.
     *
     * @param stationEvent the event as a channel names it, for the events a channel may add
     *   instructions to; null for the ones that always speak as the app words them
     */
    enum class Event(val file: String, val stationEvent: TalkEventKind?) {
        START("start", TalkEventKind.START),
        REVISIT("revisit", TalkEventKind.REVISIT),
        MILESTONE("milestone", TalkEventKind.MILESTONE),
        REST("rest", TalkEventKind.REST),
        SUNSET("sunset", null),
        WEATHER_CHANGE("weather_change", null),
        FACILITY("facility", null),
        FINISH("finish", TalkEventKind.FINISH),
        PREVIEW("preview", TalkEventKind.PREVIEW),

        /** A local event's venue a little ahead (platform REQ-LOCAL-EVENTS F-27); how it is told is the app's alone (F-29). */
        EVENT_PREVIEW("event_preview", null),
        CHAT("chat", TalkEventKind.CHAT),
    }

    fun event(e: Event) = "companion/events/${e.file}"

    object Fallback {
        const val GUIDE = "fallback/guide"
        const val NEARBY = "fallback/nearby"

        /** Before a season's song, without the AI (platform REQ-NEARBY-TALK F-24). */
        const val SONG = "fallback/song"
        fun companion(e: Event) = "fallback/companion/${e.file}"

        /**
         * [path] (one of the above) in [language] (platform REQ-LANGUAGES F-11): the Japanese files are the
         * originals, the others under `fallback/<tag>/` with the same variables.
         */
        fun of(path: String, language: AppLanguage): String =
            if (language == AppLanguage.JA) path else path.replaceFirst("fallback/", "fallback/${language.tag}/")
    }

    /**
     * The preparer's fixed instructions (platform AGENT A-42): the same headings as CycleGuide's, with
     * `shared/guard` last, which core-agent's PromptCheck checks. No channel slot goes in.
     */
    object Agent {
        const val SYSTEM = "agent/system"
    }

    object ConnectionTest {
        const val SYSTEM = "connection_test/system"
        const val USER = "connection_test/user"
    }

    /** The longest part of a bundle of chats (platform REQ-NEARBY-TALK F-16, TALK-QUALITY S-2). */
    const val PART_CHARS = 120

    /** Wording for the guide's length, as the standard prompt has always put it for [GuideLength.NORMAL]. */
    fun lengthText(length: GuideLength): String = when (length) {
        GuideLength.SHORT -> "100〜150字程度、1〜2段落"
        GuideLength.NORMAL -> "200〜300字程度、2〜3段落"
        GuideLength.LONG -> "300〜450字程度、3〜4段落"
    }

    /** The most of [lengthText]: on a break, how long one part of a talk may be (platform REQ-RICH-TALK F-26). */
    fun lengthMaxChars(length: GuideLength): Int = when (length) {
        GuideLength.SHORT -> 150
        GuideLength.NORMAL -> 300
        GuideLength.LONG -> 450
    }

    /** The channel's extra instructions for [kind], appended after the event's own prompt; null if none. */
    fun eventInstructions(slot: (Slot) -> String?, kind: TalkEventKind): String? = Slot.forEvent(kind)?.let(slot)

    /**
     * The user prompt for a companion event: the situation, the event's own prompt and, if the
     * channel has any for this event, its extra instructions.
     */
    fun companionUser(
        prompts: PromptTemplates,
        situationVars: Map<String, Any?>,
        event: Event,
        eventVars: Map<String, Any?>,
        instructions: String?,
    ): String {
        val extra = instructions?.let { "\n\n" + prompts.render(Talk.STATION_EVENT, mapOf("text" to it)) }.orEmpty()
        return prompts.render(Talk.SITUATION, situationVars) + "\n\n" + prompts.render(event(event), eventVars) + extra
    }
}
