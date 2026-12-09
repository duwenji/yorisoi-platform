package io.github.duwenji.yorisoi.kit.walk.ui

import androidx.compose.runtime.remember
import io.github.duwenji.yorisoi.kit.walk.R
import androidx.compose.ui.res.stringResource
import io.github.duwenji.yorisoi.kit.ui.AppLocales
import io.github.duwenji.yorisoi.core.text.Languages
import android.text.format.DateFormat
import android.app.Application
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.duwenji.yorisoi.kit.walk.app.WalkApplication
import io.github.duwenji.yorisoi.kit.walk.companion.WalkCompanion
import io.github.duwenji.yorisoi.kit.ui.ScreenBar
import io.github.duwenji.yorisoi.kit.companion.SessionRecorder
import io.github.duwenji.yorisoi.kit.walk.diagnostics.WalkExport
import io.github.duwenji.yorisoi.kit.walk.history.WalkRecord
import io.github.duwenji.yorisoi.kit.geo.LatLon
import io.github.duwenji.yorisoi.kit.geo.map.NewWayFromTrip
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(viewModel: HistoryViewModel, onClose: () -> Unit, onOpenWays: () -> Unit) {
    val walks by viewModel.walks.collectAsStateWithLifecycle()
    val developerMode by viewModel.developerMode.collectAsStateWithLifecycle()
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    var makingWay by rememberSaveable { mutableStateOf<Long?>(null) }
    val context = LocalContext.current
    walks.find { it.id == makingWay }?.let { walk ->
        BackHandler { makingWay = null }
        Scaffold { padding ->
            Column(Modifier.padding(padding).padding(16.dp)) {
                NewWayFromTrip(
                    walk.route,
                    onSave = { name, points ->
                        viewModel.saveWay(walk, name, points)
                        makingWay = null
                        Toast.makeText(context, context.getString(R.string.hist_way_made, name), Toast.LENGTH_SHORT).show()
                    },
                    onCancel = { makingWay = null },
                )
            }
        }
        return
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { viewModel.export(it) { message -> Toast.makeText(context, message, Toast.LENGTH_LONG).show() } }
    }

    Scaffold(
        topBar = {
            ScreenBar(
                stringResource(R.string.walk_history), onBack = onClose,
                actions = {
                    if (viewModel.frequentWays) TextButton(onClick = onOpenWays) { Text(stringResource(R.string.frequent_ways)) }
                    if (walks.isNotEmpty() && developerMode) {
                        IconButton(onClick = { exporter.launch(viewModel.exportFileName()) }) {
                            Icon(Icons.Filled.FileDownload, contentDescription = stringResource(R.string.hist_export))
                        }
                    }
                    if (walks.isNotEmpty()) {
                        IconButton(onClick = { confirmClear = true }) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = stringResource(R.string.hist_delete_all))
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (walks.isEmpty()) {
            Text(
                stringResource(R.string.hist_empty),
                modifier = Modifier.padding(padding).padding(24.dp),
            )
            return@Scaffold
        }
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item { Summary(walks) }
            items(walks, key = { it.id }) { walk ->
                WalkRow(walk, viewModel.stationsOf(walk))
                if (viewModel.frequentWays && walk.route.size >= 2) {
                    TextButton(onClick = { makingWay = walk.id }, modifier = Modifier.padding(start = 8.dp)) {
                        Text(stringResource(R.string.hist_make_way))
                    }
                }
                HorizontalDivider()
            }
            item {
                Text(
                    if (developerMode) {
                        stringResource(R.string.hist_kept_note_dev, SessionRecorder.MAX_SESSIONS)
                    } else {
                        stringResource(R.string.hist_kept_note)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.hist_delete_ask)) },
            text = { Text(stringResource(R.string.hist_delete_note)) },
            confirmButton = {
                TextButton(onClick = { viewModel.clearAll(); confirmClear = false }) { Text(stringResource(R.string.remove)) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.dismiss)) } },
        )
    }
}

@Composable
private fun Summary(walks: List<WalkRecord>) {
    val totalKm = WalkCompanion.km(walks.sumOf { it.distanceM })
    val totalMin = WalkCompanion.minutes(walks.sumOf { it.durationMs })
    val favorites = walks.flatMap { w -> w.visits.distinctBy { it.name } }
        .groupBy { it.name }
        .map { (_, v) -> v.first().name to v.size }
        .filter { it.second >= 2 }
        .sortedByDescending { it.second }
        .take(3)

    val res = LocalContext.current.resources
    Card(Modifier.fillMaxWidth().padding(16.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.hist_so_far), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Stat(stringResource(R.string.hist_count), stringResource(R.string.hist_count_value, walks.size))
                Stat(stringResource(R.string.hist_distance), "${totalKm}km")
                Stat(stringResource(R.string.hist_time), formatDuration(totalMin))
            }
            if (favorites.isNotEmpty()) {
                Text(
                    stringResource(R.string.hist_favorites) + favorites.joinToString(stringResource(R.string.list_sep)) { (name, n) -> res.getString(R.string.hist_favorite, name, n.toString()) },
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun WalkRow(walk: WalkRecord, stations: String) {
    val res = LocalContext.current.resources
    val date = remember(walk.startedAt) {
        val locale = AppLocales.locale(Languages.current)
        SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, "MMMdEEEHm"), locale).format(Date(walk.startedAt))
    }
    ListItem(
        headlineContent = { Text(date) },
        supportingContent = {
            val details = buildList {
                add(stringResource(R.string.hist_walk_line, WalkCompanion.km(walk.distanceM), formatDuration(WalkCompanion.minutes(walk.durationMs))))
                add(stringResource(R.string.hist_channel, stations))
                if (walk.visits.isNotEmpty()) add(walk.visits.joinToString(stringResource(R.string.list_sep)) { it.name })
                walk.plan.themeCategory?.takeIf { it.isNotBlank() }?.let { add(stringResource(R.string.hist_theme, it)) }
                walk.plan.durationMinutes?.let { add(stringResource(R.string.hist_plan_minutes, it)) }
                walk.plan.distanceKm?.let { add(stringResource(R.string.hist_plan_km, it)) }
                walk.plan.stops.takeIf { it.isNotEmpty() }
                    ?.let { stops -> add(stringResource(R.string.hist_stops, stops.joinToString(stringResource(R.string.list_sep)) { it.name })) }
                walk.plan.note?.takeIf { it.isNotBlank() }?.let { add(stringResource(R.string.hist_memo, it)) }
                // The frequent ways gone along, and those this walk made (platform REQ-FREQUENT-WAYS F-12, D-12).
                walk.ways.filter { it.new }.forEach { add(stringResource(R.string.hist_way_new, it.name)) }
                walk.ways.filter { !it.new }.takeIf { it.isNotEmpty() }
                    ?.let { ways -> add(stringResource(R.string.hist_ways) + ways.joinToString(stringResource(R.string.list_sep)) { res.getString(R.string.hist_way_pass, it.name, it.passes.toString()) }) }
            }.joinToString("\n")
            Text(details)
        },
    )
}

@Composable
private fun formatDuration(minutes: Int): String =
    if (minutes < 60) stringResource(R.string.minutes, minutes) else stringResource(R.string.hours_minutes, minutes / 60, minutes % 60)
