package io.github.duwenji.yorisoi.kit.walk.station

import io.github.duwenji.yorisoi.core.format.NarratorStyle
import io.github.duwenji.yorisoi.core.format.TalkEventKind
import io.github.duwenji.yorisoi.core.walk.prompts.WalkPromptPack
import io.github.duwenji.yorisoi.core.walk.prompts.WalkPrompts
import io.github.duwenji.yorisoi.kit.channel.Station
import io.github.duwenji.yorisoi.kit.channel.material.SpotLocator
import io.github.duwenji.yorisoi.kit.channel.material.SpotPlace
import io.github.duwenji.yorisoi.kit.geo.Poi

/** Variables for the app's [pack]'s `guide/system`, with the user's [style] where this channel allows it (platform REQ-NARRATOR-STYLE D-3・F-9). */
fun Station.guideSystemVars(pack: WalkPromptPack, style: NarratorStyle = NarratorStyle.DEFAULT, outsideRegion: Boolean = false): Map<String, Any?> =
    pack.guideSystemVars(::slot, guideLength, manifest.styleFor(style), outsideRegion)

/** Variables for the app's [pack]'s `companion/system`, with the user's [style] where this channel allows it. */
fun Station.companionSystemVars(pack: WalkPromptPack, style: NarratorStyle = NarratorStyle.DEFAULT, outsideRegion: Boolean = false): Map<String, Any?> =
    pack.companionSystemVars(::slot, manifest.styleFor(style), outsideRegion)

/**
 * [spots] without those the channel leaves out by themselves (REQ-CHANNEL-CONTROLS D-4): what the companion, the guide
 * and the preparer are given. The map takes the spots as they are.
 */
fun Station.talkable(spots: List<Poi>): List<Poi> {
    if (manifest.skipSpots.isEmpty()) return spots
    val locate = spots.locator()
    return spots.filterNot { leavesOut(it.id, it.name, it.lat, it.lon, locate) }
}

/** Where each of these spots is, by its OSM id: what a cue's or a `spots.skip` entry's name is matched near. */
fun List<Poi>.locator(): SpotLocator = SpotLocator.of(this, { it.id }) { SpotPlace(it.lat, it.lon) }

/** This channel's extra instructions for [kind], appended after the event's own prompt; null if none. */
fun Station.eventInstructions(kind: TalkEventKind): String? = WalkPrompts.eventInstructions(::slot, kind)
