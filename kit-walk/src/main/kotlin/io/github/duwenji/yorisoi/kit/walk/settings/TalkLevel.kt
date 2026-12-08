package io.github.duwenji.yorisoi.kit.walk.settings

import io.github.duwenji.yorisoi.core.format.TalkLevel as ChannelTalkLevel
import io.github.duwenji.yorisoi.core.text.Words

/**
 * How chatty the walking companion is, for spot talks and small talk alike: the walking values of
 * a channel's talk level ([level], the channel format's and the settings' word for it).
 */
enum class TalkLevel(
    private val words: Words,
    /** Minimum gap between two spot talks, so dense streets don't turn into a lecture. */
    val spotGapMs: Long,
    /**
     * How long the companion stays quiet after the air goes free before it says anything unprompted
     * other than a spot (platform REQ-NEARBY-TALK D-7): small talk, a channel's tick cue, a rest, a milestone, a facility.
     */
    val silenceMs: Long,
    /** Say something after walking this far since the last milestone... */
    val milestoneDistanceM: Double,
    /** ...or after this long, whichever comes first. */
    val milestoneIntervalMs: Long,
    /** Whether to comment when the user stops for a while. */
    val remarkOnRest: Boolean,
) {
    QUIET(Words("控えめ", "Quiet", "少说", "조용히"), 5 * MINUTE, 4 * MINUTE, 2000.0, 30 * MINUTE, remarkOnRest = false),
    NORMAL(Words("ふつう", "Normal", "普通", "보통"), 2 * MINUTE, 30 * SECOND, 1000.0, 15 * MINUTE, remarkOnRest = true),
    CHATTY(Words("おしゃべり", "Chatty", "多说", "수다스럽게"), 1 * MINUTE, 15 * SECOND, 500.0, 8 * MINUTE, remarkOnRest = true),
    ;

    /** The level's name, in the app's language (platform REQ-LANGUAGES F-4). */
    val label: String get() = words.text

    val level: ChannelTalkLevel get() = ChannelTalkLevel.valueOf(name)

    companion object {
        fun of(level: ChannelTalkLevel): TalkLevel = valueOf(level.name)
    }
}

private const val SECOND = 1_000L
private const val MINUTE = 60_000L
