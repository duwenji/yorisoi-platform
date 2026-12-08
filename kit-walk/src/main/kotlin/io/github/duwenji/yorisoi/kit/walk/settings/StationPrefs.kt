package io.github.duwenji.yorisoi.kit.walk.settings

import io.github.duwenji.yorisoi.core.format.GuideLength
import io.github.duwenji.yorisoi.core.format.SoundChoice
import io.github.duwenji.yorisoi.core.format.SpotKind
import io.github.duwenji.yorisoi.core.format.TalkEventKind
import io.github.duwenji.yorisoi.kit.channel.StationOverrides

/**
 * The user's changes to the built-in channels as preferences: `station_{id}_{field}`, values in their
 * `channel.json` spelling ([OverrideCodec]). Apart from [SettingsRepository] so that what is stored,
 * and how a change saved by an earlier version reads back, can be checked without Android.
 */
object StationPrefs {
    /** Every key this object writes starts so. */
    const val PREFIX = "station_"

    private const val TALK_LEVEL = "talk_level"
    private const val MOOD_TONE = "mood_tone"
    private const val EVENTS = "events"

    /** The events this version knew when a change of [EVENTS] was saved (REQ-KOYOMI F-44). */
    private const val EVENTS_KNOWN = "events_known"
    private const val GUIDE_LENGTH = "guide_length"
    private const val SOUND = "sound"
    private const val PREFER = "prefer"
    private val FIELDS = listOf(TALK_LEVEL, MOOD_TONE, EVENTS, EVENTS_KNOWN, GUIDE_LENGTH, SOUND, PREFER)

    /** The preferences for [overrides] (by channel id): strings, and a boolean for the mood's tone. */
    fun entries(overrides: Map<String, StationOverrides>): Map<String, Any> = buildMap {
        overrides.forEach { (id, o) ->
            o.talkLevel?.let { put(key(id, TALK_LEVEL), it.name) }
            o.moodTone?.let { put(key(id, MOOD_TONE), it) }
            o.events?.let {
                put(key(id, EVENTS), OverrideCodec.encode(it))
                put(key(id, EVENTS_KNOWN), OverrideCodec.encode(TalkEventKind.entries.toSet()))
            }
            o.guideLength?.let { put(key(id, GUIDE_LENGTH), it.json) }
            o.sound?.let { put(key(id, SOUND), it.json) }
            o.prefer?.let { put(key(id, PREFER), OverrideCodec.encode(it)) }
        }
    }

    /**
     * The changes in [all] (every preference), by channel id. An event added after a change was saved
     * gets the channel's own value ([channelEvents]; null for a channel the app doesn't have).
     */
    fun read(all: Map<String, *>, channelEvents: (String) -> Set<TalkEventKind>?): Map<String, StationOverrides> {
        val ids = all.keys.filter { it.startsWith(PREFIX) }
            .mapNotNull { k -> FIELDS.firstOrNull { k.endsWith("_$it") }?.let { k.removePrefix(PREFIX).removeSuffix("_$it") } }
            .toSet()
        return ids.associateWith { id ->
            StationOverrides(
                talkLevel = (all[key(id, TALK_LEVEL)] as? String)
                    ?.let { name -> TalkLevel.entries.firstOrNull { it.name == name }?.level },
                moodTone = all[key(id, MOOD_TONE)] as? Boolean,
                events = OverrideCodec.decodeSet<TalkEventKind>(all[key(id, EVENTS)] as? String)?.let { saved ->
                    val known = OverrideCodec.decodeSet<TalkEventKind>(all[key(id, EVENTS_KNOWN)] as? String)
                        ?: EventOverrides.BEFORE_KNOWN
                    channelEvents(id)?.let { EventOverrides.resolve(saved, known, it) } ?: saved
                },
                guideLength = OverrideCodec.decode<GuideLength>(all[key(id, GUIDE_LENGTH)] as? String),
                sound = OverrideCodec.decode<SoundChoice>(all[key(id, SOUND)] as? String),
                prefer = OverrideCodec.decodeSet<SpotKind>(all[key(id, PREFER)] as? String),
            )
        }.filterValues { !it.isEmpty }
    }

    private fun key(id: String, field: String) = "$PREFIX${id}_$field"
}
