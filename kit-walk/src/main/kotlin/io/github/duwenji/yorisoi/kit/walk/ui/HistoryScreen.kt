package io.github.duwenji.yorisoi.kit.walk.ui

import android.app.Application
import android.content.res.Resources
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.duwenji.yorisoi.kit.companion.SessionRecorder
import io.github.duwenji.yorisoi.kit.geo.LatLon
import io.github.duwenji.yorisoi.kit.geo.Poi
import io.github.duwenji.yorisoi.kit.geo.map.TripDetail
import io.github.duwenji.yorisoi.kit.geo.map.TripListScreen
import io.github.duwenji.yorisoi.kit.geo.map.TripRow
import io.github.duwenji.yorisoi.kit.geo.map.TripScreen
import io.github.duwenji.yorisoi.kit.geo.map.TripTalk
import io.github.duwenji.yorisoi.kit.geo.map.TripTiles
import io.github.duwenji.yorisoi.kit.geo.map.TripVoice
import io.github.duwenji.yorisoi.kit.geo.map.TripWords
import io.github.duwenji.yorisoi.kit.walk.R
import io.github.duwenji.yorisoi.kit.walk.app.WalkApplication
import io.github.duwenji.yorisoi.kit.walk.diagnostics.WalkExport
import io.github.duwenji.yorisoi.kit.walk.history.WalkRecord
import io.github.duwenji.yorisoi.kit.walk.history.WalkTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class HistoryViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as WalkApplication
    private val history = app.history
    private val stations = app.stations
    val walks = history.walks

    /** Whether this app keeps the frequent ways (`WalkProfile.frequentWays`). */
    val frequentWays: Boolean get() = app.profile.frequentWays

    /** The export is for the developer, to review walks afterwards; it shows only in developer mode. */
    val developerMode = app.settings.settings.map { it.developerMode }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), app.settings.settings.value.developerMode)

    fun exportFileName(): String = WalkExport.fileName(app.profile.app.id, SimpleDateFormat("yyyyMMdd-HHmm", Locale.JAPAN).format(Date()))

    /** Writes every walk, with its detailed record if it has one, to [uri]; [done] hears how it went. */
    fun export(uri: Uri, done: (String) -> Unit) {
        viewModelScope.launch {
            val message = try {
                val count = withContext(Dispatchers.IO) {
                    val walks = history.walks.value
                    val json = WalkExport.toJson(app.profile.app.id, walks, app.diagnostics::read, app.profile.versionName, System.currentTimeMillis())
                    val out = app.contentResolver.openOutputStream(uri) ?: error("Could not open $uri")
                    out.use { it.write(json.toString().toByteArray(Charsets.UTF_8)) }
                    walks.size
                }
                app.texts.getString(R.string.hist_exported, count.toString())
            } catch (e: Exception) {
                app.texts.getString(R.string.hist_export_failed, e.message)
            }
            done(message)
        }
    }

    fun stationsOf(walk: WalkRecord): String = stations.namesOf(walk.stations.map { it.station })

    /** A frequent way made from part of [walk] (platform REQ-FREQUENT-WAYS F-16). */
    fun saveWay(walk: WalkRecord, name: String, points: List<LatLon>) {
        app.ways.add(name, points, passedAt = walk.endedAt)
    }

    /** Hearing again what was said at a spot. */
    val speaking = app.speaker.speaking

    fun speak(text: String) {
        app.speaker.stop()
        app.speaker.speak(text)
    }

    fun stopSpeaking() = app.speaker.stop()

    fun clearAll() {
        viewModelScope.launch {
            history.clear()
            // The ways found in the walks go with them; the ones saved stay (F-2).
            app.ways.clearFound()
            withContext(Dispatchers.IO) {
                app.diagnostics.clear()
                app.spotCache.clear()
                // The researched threads go with the history (platform AGENT A-48).
                app.agent.clear()
            }
        }
    }
}

/** The walks finished: the list, and one of them with its map (kit-geo TripScreens). [tiles] is the main map's. */
@Composable
fun HistoryScreen(viewModel: HistoryViewModel, tiles: TripTiles, onClose: () -> Unit, onOpenWays: () -> Unit) {
    val walks by viewModel.walks.collectAsStateWithLifecycle()
    val developerMode by viewModel.developerMode.collectAsStateWithLifecycle()
    val speaking by viewModel.speaking.collectAsStateWithLifecycle()
    var open by rememberSaveable { mutableStateOf<Long?>(null) }
    val context = LocalContext.current
    val res = context.resources
    val words = TripWords(
        history = stringResource(R.string.walk_history),
        soFar = stringResource(R.string.hist_so_far),
        empty = stringResource(R.string.hist_empty),
        kept = if (developerMode) stringResource(R.string.hist_kept_note_dev, SessionRecorder.MAX_SESSIONS) else stringResource(R.string.hist_kept_note),
        deleteNote = stringResource(R.string.hist_delete_note),
        makeWay = stringResource(R.string.hist_make_way),
    )
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { viewModel.export(it) { message -> Toast.makeText(context, message, Toast.LENGTH_LONG).show() } }
    }
    walks.find { it.id == open }?.let { walk ->
        TripScreen(
            words, remember(walk, res) { walk.detail(res, viewModel.stationsOf(walk)) }, tiles,
            TripVoice(speaking, viewModel::speak, viewModel::stopSpeaking),
            onClose = { open = null },
            onMakeWay = if (viewModel.frequentWays) { name, points -> viewModel.saveWay(walk, name, points) } else null,
        )
        return
    }
    TripListScreen(
        words, remember(walks, res) { walks.map { it.row(res) } }, onOpen = { open = it }, onClose = onClose, onDeleteAll = viewModel::clearAll,
        onOpenWays = onOpenWays.takeIf { viewModel.frequentWays },
        onExport = { exporter.launch(viewModel.exportFileName()) }.takeIf { developerMode },
        favorites = remember(walks, res) { favorites(walks, res) },
    )
}

private fun WalkRecord.row(res: Resources) = TripRow(
    id, startedAt, durationMs, distanceM,
    visits.map { it.name }.distinct().takeIf { it.isNotEmpty() }?.joinToString(res.getString(R.string.list_sep)),
)

private fun WalkRecord.detail(res: Resources, stations: String): TripDetail {
    val track = WalkTrack.of(route, rides)
    val sep = res.getString(R.string.list_sep)
    val talks = visits.map { TripTalk(Poi(it.poiId, it.name, it.lat, it.lon, it.category, emptyMap()), it.at, it.remark?.takeIf(String::isNotBlank)) }
    val facts = buildList {
        add(res.getString(R.string.hist_channel, stations))
        plan.themeCategory?.takeIf { it.isNotBlank() }?.let { add(res.getString(R.string.hist_theme, it)) }
        plan.durationMinutes?.let { add(res.getString(R.string.hist_plan_minutes, it.toString())) }
        plan.distanceKm?.let { add(res.getString(R.string.hist_plan_km, it.toString())) }
        plan.stops.takeIf { it.isNotEmpty() }?.let { stops -> add(res.getString(R.string.hist_stops, stops.joinToString(sep) { it.name })) }
        plan.note?.takeIf { it.isNotBlank() }?.let { add(res.getString(R.string.hist_memo, it)) }
        // The frequent ways gone along, and those this walk made (platform REQ-FREQUENT-WAYS F-12, D-12).
        ways.filter { it.new }.forEach { add(res.getString(R.string.hist_way_new, it.name)) }
        ways.filter { !it.new }.takeIf { it.isNotEmpty() }
            ?.let { gone -> add(res.getString(R.string.hist_ways) + gone.joinToString(sep) { res.getString(R.string.hist_way_pass, it.name, it.passes.toString()) }) }
    }
    return TripDetail(row(res), route, track.walked, track.rode, talks.map { it.spot }, talks, facts)
}

/** The spots come to on two walks or more, the most visited first. */
private fun favorites(walks: List<WalkRecord>, res: Resources): String? =
    walks.flatMap { w -> w.visits.map { it.name }.distinct() }.groupingBy { it }.eachCount().entries
        .filter { it.value >= 2 }.sortedByDescending { it.value }.take(3).takeIf { it.isNotEmpty() }
        ?.let { top -> res.getString(R.string.hist_favorites) + top.joinToString(res.getString(R.string.list_sep)) { res.getString(R.string.hist_favorite, it.key, it.value.toString()) } }
