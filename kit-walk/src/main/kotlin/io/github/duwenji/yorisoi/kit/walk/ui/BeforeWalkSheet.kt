package io.github.duwenji.yorisoi.kit.walk.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.duwenji.yorisoi.core.format.SpotKind
import io.github.duwenji.yorisoi.kit.geo.map.SpotItem
import io.github.duwenji.yorisoi.kit.geo.map.SpotRow
import io.github.duwenji.yorisoi.kit.ui.BeforeSheet
import io.github.duwenji.yorisoi.kit.ui.ChoiceRow
import io.github.duwenji.yorisoi.kit.ui.MoreRow
import io.github.duwenji.yorisoi.kit.walk.R
import io.github.duwenji.yorisoi.kit.walk.companion.PlannedStop
import io.github.duwenji.yorisoi.kit.walk.companion.Transport

/**
 * What to choose before a walk: how to get about (where the app offers it, platform RIDING R-11; else the theme) and
 * the time in view, and the rest opened when wanted. It opens as chosen for the last walk; the stops and the memo are
 * each walk's own.
 */
@Composable
internal fun BeforeWalkSheet(viewModel: MainViewModel, startError: String?, onClose: () -> Unit, onStart: () -> Unit) {
    val plan by viewModel.planDraft.collectAsStateWithLifecycle()
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val spots by viewModel.spots.collectAsStateWithLifecycle()
    val loading by viewModel.loading.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val locationOff by viewModel.locationOff.collectAsStateWithLifecycle()
    var more by rememberSaveable { mutableStateOf(false) }
    val any = stringResource(R.string.plan_any)

    val theme = @Composable {
        ChoiceRow(
            stringResource(R.string.plan_theme),
            // The one kept from the last walk is there even with no such spot around here.
            listOf(null) + (spots.map { it.poi.category } + listOfNotNull(plan.themeCategory)).distinct().sorted(),
            plan.themeCategory, onSelect = { category -> viewModel.updatePlan { it.copy(themeCategory = category) } },
            label = { it?.let(SpotKind::labelOf) ?: any },
        )
    }
    BeforeSheet(stringResource(R.string.walk_start), Icons.AutoMirrored.Filled.DirectionsWalk, onStart, onClose, error = startError) {
        item {
            if (viewModel.transports) {
                ChoiceRow(
                    stringResource(R.string.plan_transport), Transport.entries, plan.transport,
                    onSelect = { transport -> viewModel.updatePlan { it.copy(transport = transport) } },
                    label = {
                        stringResource(
                            when (it) {
                                Transport.WALK -> R.string.plan_transport_walk
                                Transport.BICYCLE -> R.string.plan_transport_bicycle
                                Transport.TRANSIT -> R.string.plan_transport_transit
                            },
                        )
                    },
                )
            } else {
                theme()
            }
        }
        item {
            ChoiceRow(
                stringResource(R.string.plan_time), listOf(null, 30, 60, 90), plan.durationMinutes,
                onSelect = { minutes -> viewModel.updatePlan { it.copy(durationMinutes = minutes) } },
                label = { minutes -> minutes?.let { stringResource(R.string.minutes, it) } ?: any },
            )
        }
        item {
            MoreRow(
                stringResource(if (viewModel.transports) R.string.plan_more_theme else R.string.plan_more), more, onClick = { more = !more },
                chosen = listOfNotNull(
                    plan.themeCategory?.takeIf { viewModel.transports }?.let(SpotKind::labelOf),
                    plan.distanceKm?.let { "${it}km" },
                    plan.stops.takeIf { it.isNotEmpty() }?.joinToString(" → ") { it.name },
                    plan.note,
                ).joinToString(" / "),
            )
        }
        if (!more) return@BeforeSheet
        if (viewModel.transports) item { theme() }
        item {
            ChoiceRow(
                stringResource(R.string.plan_distance), listOf(null, 1, 3, 5), plan.distanceKm,
                onSelect = { km -> viewModel.updatePlan { it.copy(distanceKm = km) } },
                label = { km -> km?.let { "${it}km" } ?: any },
            )
        }
        item {
            OutlinedTextField(
                value = plan.note.orEmpty(),
                onValueChange = { note -> viewModel.updatePlan { it.copy(note = note.takeUnless(String::isBlank)) } },
                label = { Text(stringResource(R.string.plan_memo)) },
                supportingText = { Text(stringResource(R.string.plan_memo_note)) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                maxLines = 4,
            )
        }
        item {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.plan_candidates), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.plan_candidates_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                when {
                    loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    error != null -> Text(error!!, color = MaterialTheme.colorScheme.error)
                    locationOff -> Text(stringResource(R.string.plan_location_off))
                    spots.isEmpty() -> Text(stringResource(R.string.plan_no_candidates))
                    else -> {
                        // The stops chosen first, in their order, then the suggested ones.
                        val offered = suggestions.mapNotNull { s -> spots.firstOrNull { it.poi.id == s.poi.id }?.toPlannedStop() }
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            (plan.stops + offered).distinctBy { it.poiId }.forEach { stop ->
                                FilterChip(
                                    selected = plan.stops.any { it.poiId == stop.poiId },
                                    onClick = { viewModel.updatePlan { it.toggleStop(stop) } },
                                    label = { Text(stop.name) },
                                )
                            }
                        }
                    }
                }
            }
        }
        items(spots, key = { it.poi.id }) { item ->
            SpotRow(item, onClick = { viewModel.updatePlan { it.toggleStop(item.toPlannedStop()) } }, chosen = plan.stops.any { it.poiId == item.poi.id })
        }
    }
}

private fun SpotItem.toPlannedStop() = PlannedStop(
    poiId = poi.id,
    name = poi.name,
    category = poi.category,
    lat = poi.lat,
    lon = poi.lon,
)
