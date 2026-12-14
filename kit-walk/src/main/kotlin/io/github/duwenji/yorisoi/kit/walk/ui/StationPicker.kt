package io.github.duwenji.yorisoi.kit.walk.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.duwenji.yorisoi.core.text.Languages
import io.github.duwenji.yorisoi.kit.channel.Station
import io.github.duwenji.yorisoi.kit.channel.remote.ChannelPlace
import io.github.duwenji.yorisoi.kit.channel.remote.RegionalChannel
import io.github.duwenji.yorisoi.kit.ui.ChannelChoice
import io.github.duwenji.yorisoi.kit.ui.ChannelPicker

/**
 * The channel in use, as the main screen's title (platform kit-ui ChannelPicker); tapping it
 * lists the others. Choosing one mid-walk switches right away, and the companion introduces the
 * new channel. Those for other areas ([places]) are folded until tapped, as this is where a walk
 * is about to start (platform REQ-REGIONAL-CHANNELS D-16・F-20).
 */
@Composable
fun StationPicker(
    current: Station,
    stations: List<Station>,
    onChoose: (String) -> Unit,
    modifier: Modifier = Modifier,
    regional: List<RegionalChannel> = emptyList(),
    onUseRegional: (RegionalChannel) -> Unit = {},
    places: Map<String, ChannelPlace> = emptyMap(),
) {
    val tag = Languages.current.tag
    val regionalById = regional.associateBy { "${it.providerId}/${it.channel.id}" }
    ChannelPicker(
        currentId = current.id,
        currentName = current.displayName,
        channels = stations.map {
            val place = places[it.id] ?: ChannelPlace.ANYWHERE
            ChannelChoice(it.id, it.displayName, it.description, inAppLanguage = tag in it.manifest.langs, limited = place.limited, outside = place.outside)
        },
        onChoose = onChoose,
        modifier = modifier,
        regional = regionalById.map { (id, r) ->
            ChannelChoice(id, r.channel.name(tag), r.channel.summary(tag), inAppLanguage = r.channel.offers(tag), installed = r.installed, limited = true)
        },
        onUseRegional = { id -> regionalById[id]?.let(onUseRegional) },
        collapseElsewhere = true,
    )
}
