package io.github.duwenji.yorisoi.kit.geo.map

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.paddingFromBaseline
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.duwenji.yorisoi.core.text.Languages
import io.github.duwenji.yorisoi.core.text.localized
import io.github.duwenji.yorisoi.kit.geo.LatLon
import io.github.duwenji.yorisoi.kit.geo.Poi
import io.github.duwenji.yorisoi.kit.ui.AppLocales
import io.github.duwenji.yorisoi.kit.ui.ScreenBar
import io.github.duwenji.yorisoi.kit.ui.Voice
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// The screens of the trips kept on the device (walks, city walks, rides), the same in every yorisoi app.

/** One trip in the list; [places] names what was talked of. */
class TripRow(val id: Long, val startedAt: Long, val durationMs: Long, val distanceM: Double, val places: String?)

/** What was said at a spot on a trip; [text] null when only passing it was kept. */
class TripTalk(val spot: Poi, val at: Long, val text: String?)

/**
 * One trip in full. [facts] are its other lines, as the app words them (the channel, the plan, the frequent ways);
 * [recap] is the look back said at its end. [parts] and [rode] are the [route] gone the app's own way, and by vehicle.
 */
class TripDetail(
    val row: TripRow,
    val route: List<LatLon>,
    val parts: List<List<LatLon>>,
    val rode: List<List<LatLon>>,
    val spots: List<Poi>,
    val talks: List<TripTalk>,
    val facts: List<String> = emptyList(),
    val recap: String? = null,
)

/** What a trip is called in an app, for the screens: 「街歩きの記録」「これまでの街歩き」…. */
class TripWords(val history: String, val soFar: String, val empty: String, val kept: String, val deleteNote: String, val makeWay: String)

/** To hear what was said again: the app's voice. */
class TripVoice(val speaking: Boolean, val speak: (String) -> Unit, val stop: () -> Unit)

/** The map's tiles and what the app shows over them; [notice] says why another map is shown than was chosen. */
class TripTiles(
    val tiles: MapTiles,
    val notice: String? = null,
    val onFailed: () -> Unit = {},
    val onViewportChanged: (Int, Double, Double, Double, Double) -> Unit = { _, _, _, _, _ -> },
    val attribution: @Composable BoxScope.() -> Unit = {},
)

/**
 * The trips so far: how many, how far and how long in all, then each, newest first. [onExport] is the developer's;
 * [onOpenWays] opens the frequent ways. Everything is deleted from the bar, asked first.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TripListScreen(
    words: TripWords,
    trips: List<TripRow>,
    onOpen: (Long) -> Unit,
    onClose: () -> Unit,
    onDeleteAll: () -> Unit,
    onOpenWays: (() -> Unit)? = null,
    onExport: (() -> Unit)? = null,
    favorites: String? = null,
) {
    var asking by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        topBar = {
            ScreenBar(words.history, onBack = onClose) {
                if (trips.isNotEmpty()) {
                    onExport?.let {
                        IconButton(onClick = it) {
                            Icon(Icons.Filled.FileDownload, contentDescription = localized("記録を書き出す（開発者向け）", "Export the record (for developers)", "导出记录（面向开发者）", "기록 내보내기(개발자용)"))
                        }
                    }
                    IconButton(onClick = { asking = true }) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = localized("記録をすべて削除", "Delete all records", "删除全部记录", "기록 모두 삭제"))
                    }
                }
            }
        },
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (trips.isEmpty()) {
                item { Text(words.empty, Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) }
            } else {
                item {
                    Surface(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(words.soFar, style = MaterialTheme.typography.titleSmall)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(28.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                val n = trips.size
                                Total(localized("回数", "Times", "次数", "횟수"), localized("${n}回", "$n", "${n}次", "${n}회"))
                                Total(localized("距離", "Distance", "距离", "거리"), tripKm(trips.sumOf { it.distanceM }))
                                Total(localized("時間", "Time", "时间", "시간"), tripDuration(trips.sumOf { it.durationMs }))
                            }
                            favorites?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
            }
            onOpenWays?.let {
                item {
                    TextButton(onClick = it, modifier = Modifier.padding(horizontal = 8.dp)) { Text(localized("よく通る道", "Frequent ways", "常走的路", "자주 다니는 길")) }
                }
            }
            items(trips, key = { it.id }) { trip ->
                Row(Modifier.fillMaxWidth().clickable { onOpen(trip.id) }.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tripDate(trip.startedAt), style = MaterialTheme.typography.titleSmall)
                        Text(tripFigures(trip), style = MaterialTheme.typography.bodyMedium)
                        trip.places?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HorizontalDivider(Modifier.padding(horizontal = 20.dp))
            }
            item { Text(words.kept, Modifier.padding(horizontal = 20.dp, vertical = 16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(localized("記録をすべて削除しますか？", "Delete all records?", "要删除全部记录吗？", "기록을 모두 삭제할까요?")) },
            text = { Text(words.deleteNote) },
            confirmButton = { TextButton(onClick = { asking = false; onDeleteAll() }) { Text(localized("削除", "Delete", "删除", "삭제")) } },
            dismissButton = { TextButton(onClick = { asking = false }) { Text(localized("キャンセル", "Cancel", "取消", "취소")) } },
        )
    }
}

/**
 * One trip: its whole way and the spots talked of on a map, and under it the look back and what was said, each of
 * which leads to its spot. [onMakeWay] makes a frequent way of part of it (platform REQ-FREQUENT-WAYS F-16): its name
 * and its points. [trip] is null until read.
 */
@Composable
fun TripScreen(words: TripWords, trip: TripDetail?, tiles: TripTiles, voice: TripVoice, onClose: () -> Unit, onMakeWay: ((String, List<LatLon>) -> Unit)? = null) {
    var picked by remember(trip?.row?.id) { mutableStateOf<Poi?>(null) }
    var making by rememberSaveable(trip?.row?.id) { mutableStateOf(false) }
    var made by rememberSaveable(trip?.row?.id) { mutableStateOf<String?>(null) }
    BackHandler { if (making) making = false else if (picked != null) picked = null else onClose() }
    Scaffold(topBar = { ScreenBar(trip?.let { tripDate(it.row.startedAt) }.orEmpty(), onBack = onClose) }) { padding ->
        if (trip == null) return@Scaffold
        if (making && onMakeWay != null) {
            Column(Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)) {
                NewWayFromTrip(
                    trip.route,
                    onSave = { name, points ->
                        onMakeWay(name, points)
                        making = false
                        made = name
                    },
                    onCancel = { making = false },
                )
            }
            return@Scaffold
        }
        Column(Modifier.padding(padding).fillMaxSize()) {
            // Apart from the list, so moving the map doesn't scroll it.
            TripMap(trip, tiles, voice, picked, onPick = { picked = it }, Modifier.fillMaxWidth().weight(1f))
            LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item { Text(tripFigures(trip.row), style = MaterialTheme.typography.titleMedium) }
                items(trip.facts) { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                trip.recap?.let { item { Text(it, style = Voice.line, modifier = Modifier.padding(vertical = 6.dp)) } }
                if (trip.talks.isNotEmpty()) {
                    item { Text(localized("見どころ", "Spots", "景点", "볼거리"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp)) }
                }
                items(trip.talks) { talk ->
                    Column(Modifier.fillMaxWidth().clickable { picked = talk.spot }.padding(vertical = 6.dp)) {
                        Text("${tripClock(talk.at)}　${talk.spot.name}", style = MaterialTheme.typography.titleSmall)
                        talk.text?.let { Text(it, style = Voice.line) }
                    }
                }
                if (onMakeWay != null && trip.route.size >= 2) {
                    item {
                        Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            made?.let { Text(localized("「$it」をよく通る道にしました", "“$it” is now a frequent way", "已将“$it”设为常走的路", "“$it”을(를) 자주 다니는 길로 만들었습니다"), style = MaterialTheme.typography.bodySmall) }
                            OutlinedButton(onClick = { making = true }, modifier = Modifier.fillMaxWidth()) { Text(words.makeWay) }
                        }
                    }
                }
            }
        }
    }
}

/** A finished trip's whole way and the spots talked of, with no position; under it, the spot [picked] with what was said there. */
@Composable
fun TripMap(trip: TripDetail, tiles: TripTiles, voice: TripVoice, picked: Poi?, onPick: (Poi?) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier) {
        tiles.notice?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
        Box(Modifier.fillMaxWidth().weight(1f).clipToBounds()) {
            SpotMap(
                tiles = tiles.tiles, location = null, heading = null,
                spots = remember(trip) { trip.spots.distinctBy { it.id }.map { SpotItem(it, distanceM = null, visitCount = 0) } },
                facilities = emptyList(), walked = trip.route, route = null, focus = null,
                onSpotClick = { onPick(it.poi) }, onViewportChanged = tiles.onViewportChanged,
                modifier = Modifier.fillMaxSize(), selected = picked, fitWalked = true, onTilesFailed = tiles.onFailed,
                walkedParts = trip.parts, rode = trip.rode,
            )
            tiles.attribution(this)
        }
        picked?.let { spot ->
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
                SaidSpotCard(
                    SpotItem(spot, distanceM = null, visitCount = 0), trip.talks.filter { it.spot.id == spot.id }, voice,
                    nothing = localized("ここでは話していません", "Nothing was said here", "在这里没有讲过话", "여기에서는 이야기하지 않았습니다"),
                    onClose = { onPick(null) }, modifier = Modifier.padding(top = 12.dp),
                )
            }
        }
    }
}

/** The card of a spot already talked of: hearing it says that again, nothing new is written. [nothing] tells there is none. */
@Composable
fun SaidSpotCard(item: SpotItem, talks: List<TripTalk>, voice: TripVoice, nothing: String, onClose: () -> Unit, modifier: Modifier = Modifier) {
    var reading by remember(item.poi.id) { mutableStateOf(false) }
    // What this card began to read stops with it; the companion's own talk goes on.
    var began by remember(item.poi.id) { mutableStateOf(false) }
    LaunchedEffect(voice.speaking) { if (!voice.speaking) began = false }
    val stop by rememberUpdatedState(voice.stop)
    DisposableEffect(item.poi.id) { onDispose { if (began) stop() } }
    val said = talks.filter { it.text != null }
    SpotCard(
        item,
        when {
            voice.speaking -> SpotListening.SPEAKING
            said.isEmpty() -> SpotListening.NONE
            else -> SpotListening.READY
        },
        onListen = {
            began = true
            voice.speak(said.joinToString("\n") { it.text.orEmpty() })
        },
        onStop = voice.stop, onRead = { reading = true }, onClose = onClose, modifier = modifier,
        note = nothing.takeIf { said.isEmpty() },
    )
    if (reading) {
        SpotReading(item, onClose = { reading = false }) {
            if (said.isEmpty()) Text(nothing, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            said.forEach { talk ->
                Text(tripClock(talk.at), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(talk.text.orEmpty(), style = Voice.story, modifier = Modifier.padding(bottom = 12.dp))
            }
        }
    }
}

@Composable
private fun Total(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        // On one line whichever font each figure falls back to.
        Text(value, Modifier.paddingFromBaseline(top = 26.sp), style = MaterialTheme.typography.titleLarge)
    }
}

private fun tripFigures(trip: TripRow): String = tripKm(trip.distanceM) + localized("・", " · ", "・", " · ") + tripDuration(trip.durationMs)

/** 「12月26日(土) 10:02」, in the app's language. */
fun tripDate(at: Long): String {
    val locale = AppLocales.locale(Languages.current)
    return SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, "MMMdEEEHm"), locale).format(Date(at))
}

private fun tripClock(at: Long): String = SimpleDateFormat("H:mm", Locale.ROOT).format(Date(at))

/** 「3.3km」. */
fun tripKm(m: Double): String = "%.1fkm".format(Locale.ROOT, m / 1000)

/** 「16分」「1時間5分」, in the app's language. */
fun tripDuration(ms: Long): String {
    val minutes = (ms / 60_000).toInt()
    val h = minutes / 60
    val min = minutes % 60
    return if (h == 0) {
        localized("${min}分", "$min min", "${min}分钟", "${min}분")
    } else {
        localized("${h}時間${min}分", "$h h $min min", "${h}小时${min}分钟", "${h}시간 ${min}분")
    }
}
