package io.github.duwenji.yorisoi.kit.app

import io.github.duwenji.yorisoi.core.format.material.AreaKind
import io.github.duwenji.yorisoi.kit.channel.material.AreaSubject
import io.github.duwenji.yorisoi.kit.geo.AreaRef

/** The tiles' town, river or road as kit-channel matches the channel's material to it (platform REQ-AREA-MATERIALS D-2). */
fun AreaRef.materialSubject(): AreaSubject = AreaSubject(
    when (kind) {
        AreaRef.Kind.TOWN -> AreaKind.TOWN
        AreaRef.Kind.RIVER -> AreaKind.RIVER
        AreaRef.Kind.ROAD -> AreaKind.ROAD
    },
    name, ids, points.map { it.lat to it.lon },
)
