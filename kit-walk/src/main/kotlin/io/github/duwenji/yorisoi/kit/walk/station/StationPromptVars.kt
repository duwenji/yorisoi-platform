package io.github.duwenji.yorisoi.kit.walk.station

import io.github.duwenji.yorisoi.core.format.NarratorStyle
import io.github.duwenji.yorisoi.core.format.TalkEventKind
import io.github.duwenji.yorisoi.core.walk.prompts.WalkPromptPack
import io.github.duwenji.yorisoi.core.walk.prompts.WalkPrompts
import io.github.duwenji.yorisoi.kit.channel.Station

/** Variables for the app's [pack]'s `guide/system`, with the user's [style] where this channel allows it (platform REQ-NARRATOR-STYLE D-3・F-9). */
fun Station.guideSystemVars(pack: WalkPromptPack, style: NarratorStyle = NarratorStyle.DEFAULT): Map<String, Any?> =
    pack.guideSystemVars(::slot, guideLength, manifest.styleFor(style))

/** Variables for the app's [pack]'s `companion/system`, with the user's [style] where this channel allows it. */
fun Station.companionSystemVars(pack: WalkPromptPack, style: NarratorStyle = NarratorStyle.DEFAULT): Map<String, Any?> =
    pack.companionSystemVars(::slot, manifest.styleFor(style))

/** This channel's extra instructions for [kind], appended after the event's own prompt; null if none. */
fun Station.eventInstructions(kind: TalkEventKind): String? = WalkPrompts.eventInstructions(::slot, kind)
