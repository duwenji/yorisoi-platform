package io.github.duwenji.yorisoi.kit.walk.station

import io.github.duwenji.yorisoi.core.text.Languages
import io.github.duwenji.yorisoi.kit.walk.settings.TalkLevel
import io.github.duwenji.yorisoi.kit.channel.Station

/**
 * What a channel asks of the AI, shown before it is used (platform AI-ROLES H-9, stakeholders.md W-3):
 * how much it talks and how long its narrations are, the most AI calls an hour's walk may take, and
 * whether that is more than the standard channel.
 */
data class AiCost(
    val name: String,
    val talk: TalkLevel,
    val guideLabel: String,
    val maxCallsPerHour: Int,
    val moreThanStandard: Boolean,
    /** Whether the operator's AI pays for the calls (API-AI-RELAY R-2) rather than the user's own key. */
    val operatorAi: Boolean,
    /** The daily limit that applies: the relay's on the operator's AI (null until it reports one), else the user's (null for none). */
    val dailyLimit: Int?,
    /** The channel doesn't offer the app's language: its lines read as written aren't read (platform REQ-LANGUAGES D-8・F-23). */
    val notInAppLanguage: Boolean = false,
) {
    companion object {
        private const val HOUR_MS = 60 * 60_000L

        /** One topic's talk, about: three parts of a short line each and the gaps between them (platform TALK-QUALITY S-2・S-3). */
        private const val TOPIC_MS = 58_000L

        /** The topics one call makes (platform REQ-NEARBY-TALK D-22・F-36, TALK-QUALITY S-2). */
        private const val TOPICS_A_CALL = 3

        /**
         * At most (platform REQ-NEARBY-TALK N-2, TALK-QUALITY S-6): one call per three topics, a topic per
         * [TalkLevel.silenceMs] plus its talk, and a spot's narration per [TalkLevel.spotGapMs]. Reviews and rewrites
         * aren't counted (C-10); topics made ahead and thrown away aren't taken off.
         */
        fun maxCallsPerHour(talk: TalkLevel): Int {
            val topics = (HOUR_MS / (talk.silenceMs + TOPIC_MS)).toInt()
            return (topics + TOPICS_A_CALL - 1) / TOPICS_A_CALL + (HOUR_MS / talk.spotGapMs).toInt()
        }

        fun of(channel: Station, standard: Station, operatorAi: Boolean, dailyLimit: Int?): AiCost = AiCost(
            name = channel.name,
            talk = TalkLevel.of(channel.talkLevel),
            guideLabel = StationLabels.of(channel.guideLength),
            maxCallsPerHour = maxCallsPerHour(TalkLevel.of(channel.talkLevel)),
            moreThanStandard = channel.talkLevel > standard.talkLevel || channel.guideLength > standard.guideLength,
            operatorAi = operatorAi,
            dailyLimit = dailyLimit,
            notInAppLanguage = Languages.current.tag !in channel.manifest.langs,
        )
    }
}
