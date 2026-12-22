package io.github.duwenji.yorisoi.core.prompt

/**
 * The prompt frame both apps share (platform TALK-QUALITY P-6・P-10): the spot talk's and the companion's
 * system prompts, their parts, the reviewer's prompts (C-2・C-3), how a bundle of chats is asked for (S-2) and
 * how a request is read (REQ-REQUESTS F-13).
 * They are resources of this library under `yorisoi/prompts/common/`, named `common/...` in a prompt file
 * (`{{> common/speech}}`), so an app's pack includes them by name and the channel management system renders
 * the very same text.
 *
 * The frame names no way of moving (P-11): what differs between the apps comes in as [Frame]'s values.
 */
object CommonPrompts {
    const val RESOURCE_DIR = "yorisoi/prompts"

    /** The prefix of the frame's files in a prompt name. */
    const val PREFIX = "common/"

    const val GUIDE_SYSTEM = "common/guide_system"
    const val COMPANION_SYSTEM = "common/companion_system"
    const val ENVIRONMENT = "common/environment"
    const val LOCAL_EVENT = "common/local_event"
    const val STATION_EVENT = "common/station_event"
    const val CHAT_BUNDLE = "common/chat_bundle"

    /** How the place the user picked and heads for is introduced (platform REQ-REQUESTS F-28): the request, under the channel's guide system. */
    const val DESTINATION_INTRO = "common/destination_intro"

    object Review {
        const val SYSTEM = "common/review/system"
        const val USER = "common/review/user"
        const val REWRITE = "common/review/rewrite"
    }

    /**
     * The system prompt that turns what the user said or wrote into a request (platform REQ-REQUESTS F-13・F-14). Not
     * part of the talk's frame ([FILES]): it names the kinds of every app, cycling's among them.
     */
    object Request {
        const val SYSTEM = "common/request/system"
    }

    /**
     * The narrator's styles with words of their own (platform REQ-NARRATOR-STYLE F-1・F-2), spelled as
     * core-format's `NarratorStyle`; `default` has none. Each is `common/styles/{id}`.
     */
    val STYLES = listOf("humor", "scholar", "gentle")

    /** Every file of the frame, for the tests and the validator's samples. */
    val FILES = listOf(
        GUIDE_SYSTEM, COMPANION_SYSTEM, "common/purpose", "common/speech", "common/caution_cycle", "common/facts",
        "common/guard", "common/narrator_style", ENVIRONMENT, LOCAL_EVENT, STATION_EVENT, CHAT_BUNDLE, DESTINATION_INTRO,
        Review.SYSTEM, Review.USER, Review.REWRITE,
    ) + STYLES.map { "common/styles/$it" }

    /** The one part that may name a way of moving: [Frame.cycle]'s caution (P-8 ②). */
    const val CYCLE_CAUTION = "common/caution_cycle"

    /** The text of a frame file, [name] without `.md`. */
    fun read(name: String): String {
        val path = "$RESOURCE_DIR/$name.md"
        val stream = CommonPrompts::class.java.classLoader.getResourceAsStream(path)
            ?: throw IllegalArgumentException("No prompt file $path")
        return stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    /**
     * The narrator's style a rendered system prompt was given, or null for none (platform REQ-NARRATOR-STYLE
     * F-13): for the developer's record of each call, which keeps the prompts but not the settings.
     */
    fun styleOf(system: String): String? = STYLES.firstOrNull { s ->
        val first = read("common/styles/$s").replace(COMMENT, "").lineSequence().map { it.trim() }.first { it.isNotEmpty() }
        system.contains(first)
    }

    private val COMMENT = Regex("\\{\\{![\\s\\S]*?\\}\\}")

    /** [appLoad] for an app's own files, with the `common/` names read from this library. */
    fun templates(appLoad: (String) -> String) = PromptTemplates { name ->
        if (name.startsWith(PREFIX)) read(name) else appLoad(name)
    }

    /** How the user is moving (P-7). */
    enum class Mode { WALK, CYCLE }

    /**
     * An app's values for the frame (P-7).
     *
     * @param listening how the user hears, one clause (e.g. "イヤホンで、歩きながら聞いている")
     * @param companionRole who the speaker is to the user (e.g. "散歩の連れ")
     * @param placeWord what a spot is called (e.g. "スポット", "見どころ")
     * @param maxChars the longest line, in characters: a chat's line, a continuation, one part of a bundle
     * @param guideLength how long a spot talk's body is, as words (a channel's `guide.length`, or "120字以内")
     * @param style the narrator's style (platform REQ-NARRATOR-STYLE F-1), one of [STYLES], or null for none
     *   (おまかせ, or a talk that takes no style: a safety notice, the closing review, F-11)
     */
    data class Frame(
        val mode: Mode,
        val listening: String,
        val companionRole: String,
        val placeWord: String,
        val maxChars: Int,
        val guideLength: String,
        val style: String? = null,
        /** Whether the user is outside the regions of the channel in use (REQ-CHANNEL-CONTROLS D-1): the guard then says so. */
        val outsideRegion: Boolean = false,
    ) {
        init {
            require(style == null || style in STYLES) { "Unknown narrator style $style" }
        }

        /** This frame with [style], or without any. */
        fun withStyle(style: String?): Frame = copy(style = style?.takeIf { it in STYLES })

        /** The values the frame's files use, to merge with a prompt's own. */
        fun vars(): Map<String, Any?> = mapOf(
            "style" to style?.let { s -> STYLES.associateWith { it == s } },
            "mode" to mode.name.lowercase(),
            "cycle" to (mode == Mode.CYCLE),
            "outside_region" to outsideRegion,
            "listening" to listening,
            "companion_role" to companionRole,
            "place_word" to placeWord,
            "max_chars" to maxChars,
            "guide_length" to guideLength,
        )
    }
}
