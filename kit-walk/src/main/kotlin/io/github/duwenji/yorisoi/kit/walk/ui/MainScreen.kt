package io.github.duwenji.yorisoi.kit.walk.ui

import androidx.compose.ui.res.stringResource
import io.github.duwenji.yorisoi.kit.llm.AiRoute
import io.github.duwenji.yorisoi.kit.geo.map.RequestPill
import io.github.duwenji.yorisoi.kit.geo.map.RequestSheet
import io.github.duwenji.yorisoi.kit.geo.RequestState
import io.github.duwenji.yorisoi.kit.geo.map.MapTiles
import io.github.duwenji.yorisoi.kit.geo.map.SpotGroup
import io.github.duwenji.yorisoi.kit.geo.map.SpotItem
import io.github.duwenji.yorisoi.kit.geo.map.SpotMap
import io.github.duwenji.yorisoi.kit.geo.map.SpotFactsView
import io.github.duwenji.yorisoi.kit.geo.map.summaryLine
import io.github.duwenji.yorisoi.kit.geo.SpotFacts
import io.github.duwenji.yorisoi.core.text.AppLanguage
import io.github.duwenji.yorisoi.core.text.Languages
import io.github.duwenji.yorisoi.kit.geo.map.rememberHeading
import io.github.duwenji.yorisoi.kit.walk.R
import io.github.duwenji.yorisoi.kit.geo.map.FacilityBar
import io.github.duwenji.yorisoi.kit.geo.map.spotDistance
import io.github.duwenji.yorisoi.kit.geo.map.MapUpButton
import io.github.duwenji.yorisoi.kit.geo.map.RouteLabel
import io.github.duwenji.yorisoi.kit.geo.map.rememberMapUp
import io.github.duwenji.yorisoi.kit.ui.BackToLocationButton
import io.github.duwenji.yorisoi.kit.ui.BarMenuItem
import io.github.duwenji.yorisoi.kit.ui.MainBar
import io.github.duwenji.yorisoi.kit.ui.MainFrame
import io.github.duwenji.yorisoi.kit.ui.MapNotice
import io.github.duwenji.yorisoi.kit.ui.MapNotices
import io.github.duwenji.yorisoi.kit.ui.SheetActions
import io.github.duwenji.yorisoi.kit.ui.Voice
import io.github.duwenji.yorisoi.kit.geo.map.SpotSheet
import io.github.duwenji.yorisoi.kit.geo.Poi
import io.github.duwenji.yorisoi.kit.geo.map.GoogleMapType
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import io.github.duwenji.yorisoi.kit.channel.material.Material
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.duwenji.yorisoi.kit.local.ui.StudioLineActions
import io.github.duwenji.yorisoi.kit.local.ui.NoteMicButton
import io.github.duwenji.yorisoi.kit.local.ui.NoteFlow
import io.github.duwenji.yorisoi.kit.local.ui.LocalViewModel

/**
 * The map fills the screen; the companion, the nearest facilities and one notice float over its
 * top, and the nearby spots are in a sheet below it. Picking a spot, on the map or in the list,
 * turns the sheet into that spot's card.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: MainViewModel,
    hasLocationPermission: Boolean,
    onRequestPermission: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    onOpenVoiceSettings: () -> Unit,
    onToggleWalk: (walking: Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenChannels: () -> Unit,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val liveWalk by viewModel.liveWalk.collectAsStateWithLifecycle()
    val lines by viewModel.companionLines.collectAsStateWithLifecycle()
    val studio: LocalViewModel = viewModel()
    NoteFlow(studio)
    val location by viewModel.location.collectAsStateWithLifecycle()
    val spots by viewModel.spots.collectAsStateWithLifecycle()
    val loading by viewModel.loading.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val locationOff by viewModel.locationOff.collectAsStateWithLifecycle()
    val voiceMissing by viewModel.voiceMissing.collectAsStateWithLifecycle()
    val walking by viewModel.walking.collectAsStateWithLifecycle()
    val selected by viewModel.selected.collectAsStateWithLifecycle()
    val guideOpen by viewModel.guideOpen.collectAsStateWithLifecycle()
    val speaking by viewModel.speaking.collectAsStateWithLifecycle()
    val facilities by viewModel.facilities.collectAsStateWithLifecycle()
    val nearestFacilities by viewModel.nearestFacilities.collectAsStateWithLifecycle()
    val focus by viewModel.focus.collectAsStateWithLifecycle()
    val route by viewModel.route.collectAsStateWithLifecycle()
    val track by viewModel.track.collectAsStateWithLifecycle()
    val map by viewModel.map.collectAsStateWithLifecycle()
    val googleCopyright by viewModel.googleCopyright.collectAsStateWithLifecycle()
    val mood by viewModel.mood.collectAsStateWithLifecycle()
    val station by viewModel.station.collectAsStateWithLifecycle()
    val stations by viewModel.stations.collectAsStateWithLifecycle()
    val regional by viewModel.regional.collectAsStateWithLifecycle()
    val places by viewModel.places.collectAsStateWithLifecycle()
    // Taking a regional channel in asks first what it costs, as in the list (platform REQ-REGIONAL-CHANNELS F-5).
    val channelsModel: ChannelsViewModel = viewModel()
    val pendingUse by channelsModel.pendingUse.collectAsStateWithLifecycle()
    pendingUse?.let { CostDialog(it.cost, onUse = channelsModel::confirmUse, onCancel = channelsModel::cancelUse) }
    val channelNotices by viewModel.channelNotices.collectAsStateWithLifecycle()
    val relayQuota by viewModel.relayQuota.collectAsStateWithLifecycle()
    val request by viewModel.request.collectAsStateWithLifecycle()
    val candidates by viewModel.candidates.collectAsStateWithLifecycle()

    val topBar = @Composable {
        MainBar(
            title = {
                StationPicker(station, stations, viewModel::chooseStation, regional = regional, onUseRegional = { channelsModel.use(it.providerId, it.channel.id) }, places = places)
            },
            historyLabel = stringResource(R.string.walk_history),
            onHistory = onOpenHistory,
            onSettings = onOpenSettings,
            // Refreshing the search, seldom needed, waits in the menu.
            menu = listOf(BarMenuItem(stringResource(R.string.search_again), enabled = hasLocationPermission && !loading, onClick = viewModel::refresh)),
        )
    }
    if (!hasLocationPermission) {
        Scaffold(topBar = topBar) { padding ->
            Box(Modifier.padding(padding)) { PermissionPrompt(onRequestPermission) }
        }
        return
    }

    // Most pressing first: only the first is shown, the rest behind "ほか n 件".
    val notices = buildList {
        error?.let { add(MapNotice(it, null)) }
        if (locationOff) add(MapNotice(stringResource(R.string.notice_location_off), onOpenLocationSettings))
        if (voiceMissing) add(MapNotice(stringResource(R.string.notice_voice_missing), onOpenVoiceSettings))
        if (!settings.isConfigured) {
            val text = if (settings.aiRoute == AiRoute.OPERATOR) {
                stringResource(R.string.notice_operator_ai_missing)
            } else {
                stringResource(R.string.notice_key_missing)
            }
            add(MapNotice(text, onOpenSettings))
        } else if (settings.aiRoute == AiRoute.OPERATOR && relayQuota?.exhausted() == true) {
            add(MapNotice(stringResource(R.string.notice_quota_used_up), onOpenSettings))
        }
        map.notice?.let { add(MapNotice(it, onOpenSettings)) }
        channelNotices.lastOrNull()?.let { add(MapNotice(stringResource(R.string.notice_channel, it.text), onOpenChannels)) }
    }
    var askOpen by remember { mutableStateOf(false) }

    var group by rememberSaveable { mutableStateOf<SpotGroup?>(null) }
    val shown = group?.let { g -> spots.filter { SpotGroup.of(it.poi.category) == g } } ?: spots
    var recenter by remember { mutableIntStateOf(0) }

    val picked = selected
    MainFrame(
        topBar = topBar,
        cardKey = picked?.item?.poi?.id,
        onCloseCard = viewModel::dismiss,
        card = {
            if (picked != null) {
                SpotCard(
                    // The distance moves on as the user walks.
                    spots.firstOrNull { it.poi.id == picked.item.poi.id } ?: picked.item,
                    picked.guide, speaking,
                    onListen = viewModel::listen,
                    onStop = viewModel::stopSpeaking,
                    onRead = viewModel::readGuide,
                    onClose = viewModel::dismiss,
                )
            }
        },
        sheet = { pulledUp, onPeek ->
            SpotSheet(
                spots, group, onGroup = { group = it }, onPick = viewModel::select,
                pulledUp = pulledUp, onPeek = onPeek, peekRows = if (walking) 0 else PEEK_ROWS,
            ) {
                SheetActions(
                    stringResource(if (walking) R.string.walk_end else R.string.walk_start),
                    if (walking) Icons.Filled.Stop else Icons.AutoMirrored.Filled.DirectionsWalk,
                    onClick = { onToggleWalk(walking) },
                    onFind = { askOpen = true }.takeIf { viewModel.requestKinds.isNotEmpty() },
                )
            }
        },
        map = { coveredTop ->
            val heading = rememberHeading(location)
            SpotMap(
                tiles = map.tiles,
                location = location,
                heading = heading,
                spots = shown,
                facilities = facilities,
                walked = track.route,
                route = route,
                focus = focus,
                onSpotClick = viewModel::select,
                onViewportChanged = viewModel::onMapViewport,
                modifier = Modifier.fillMaxSize(),
                selected = selected?.item?.poi,
                recenterRequests = recenter,
                up = rememberMapUp(settings.mapHeadingUp, heading),
                onTilesFailed = viewModel::onMapTilesFailed,
                onFacilityClick = viewModel::routeTo,
                walkedParts = track.walked,
                rode = track.rode,
                candidates = candidates,
                onCandidateClick = viewModel::routeTo,
                coveredTop = coveredTop,
            )
            Box(Modifier.fillMaxSize()) {
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
                (map.tiles as? MapTiles.Google)?.let { tiles ->
                    GoogleAttribution(tiles, googleCopyright, Modifier.align(Alignment.BottomStart).fillMaxWidth())
                }
            }
        },
        corner = { route?.let { RouteLabel(it, onClear = viewModel::clearRoute) } },
        buttons = {
            if (walking) NoteMicButton(studio)
            MapUpButton(
                headingUp = settings.mapHeadingUp,
                up = rememberMapUp(settings.mapHeadingUp, rememberHeading(location)),
                onClick = { viewModel.setMapHeadingUp(!settings.mapHeadingUp) },
            )
            BackToLocationButton(onClick = { recenter++ })
        },
        overMap = {
            if (walking || lines.isNotEmpty()) {
                // The scene is part of walk mode, not something to look at while walking.
                CompanionCard(
                    liveWalk, lines,
                    scene = mood.takeIf { settings.moodEnabled && walking },
                    onOpen = viewModel::openCue,
                    onReplay = viewModel::replay,
                    onDismiss = viewModel::dismissReview.takeIf { !walking },
                    studioActions = { StudioLineActions(it, studio) },
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
            if (nearestFacilities.isNotEmpty()) {
                FacilityBar(nearestFacilities, onClick = { viewModel.focus(it.facility); viewModel.routeTo(it.facility) })
            }
            RequestPill(request, onClear = viewModel::clearRequest, modifier = Modifier.padding(horizontal = 12.dp))
            MapNotices(notices, Modifier.padding(horizontal = 12.dp))
        },
    )

    // Words that couldn't be taken in bring the kinds' buttons back (F-13).
    LaunchedEffect(request) { if (request is RequestState.Misread) askOpen = true }
    if (askOpen) {
        val words = remember { viewModel.wordsEntry() }
        ModalBottomSheet(onDismissRequest = { askOpen = false }) {
            RequestSheet(
                viewModel.requestKinds,
                onPick = { askOpen = false; viewModel.ask(it) },
                words = words,
                onWords = { w, entry -> askOpen = false; viewModel.askWords(w, entry) },
                listen = viewModel.listen,
                misread = request as? RequestState.Misread,
            )
        }
    }

    val openedCue by viewModel.openedCue.collectAsStateWithLifecycle()
    var fullscreen by remember { mutableStateOf<Material?>(null) }
    if (openedCue != null || fullscreen != null) {
        // Watched only while open: it keeps the location coming.
        val moving by viewModel.moving.collectAsStateWithLifecycle()
        openedCue?.let { detail ->
            ModalBottomSheet(onDismissRequest = viewModel::closeCue) {
                CueSheet(detail, moving, onFullscreen = { fullscreen = it })
            }
        }
        fullscreen?.let { m -> FullscreenImage(m, moving, onClose = { fullscreen = null }) }
    }

    selected?.takeIf { guideOpen }?.let { spot ->
        ModalBottomSheet(onDismissRequest = viewModel::closeGuide) {
            GuideSheet(
                spot = spot,
                onSpeak = { text -> viewModel.speak(spot.item.poi, text) },
                onStop = viewModel::stopSpeaking,
            )
        }
    }
}

/**
 * The picked spot: what its map data says in a line (kit-geo SpotFacts), then hear or read its
 * guide (written only now), or go back to the list.
 */
@Composable
private fun SpotCard(
    item: SpotItem,
    guide: GuideState,
    speaking: Boolean,
    onListen: () -> Unit,
    onStop: () -> Unit,
    onRead: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val poi = item.poi
    val facts = remember(poi.id, Languages.current) { SpotFacts.of(poi, language = Languages.current) }
    Column(modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 8.dp, bottom = 20.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                Modifier.padding(top = 8.dp, end = 12.dp).size(12.dp)
                    .background(SpotGroup.of(poi.category).color, CircleShape),
            )
            Column(Modifier.weight(1f)) {
                Text(poi.name, style = Voice.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                spotSubName(poi, facts)?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                Text(
                    listOfNotNull(poi.categoryLabel, item.distanceM?.let { spotDistance(poi, it) }).joinToString(stringResource(R.string.sep)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                facts.summaryLine()?.let { Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                if (item.visitCount > 0) {
                    Text(
                        stringResource(R.string.visited_times, item.visitCount), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.back_to_list))
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.padding(end = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val writing = guide == GuideState.Loading
            if (speaking) {
                Button(onClick = onStop, modifier = Modifier.weight(1f).height(48.dp)) {
                    Icon(Icons.Filled.Stop, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.stop))
                }
            } else {
                Button(onClick = onListen, enabled = !writing, modifier = Modifier.weight(1f).height(48.dp)) {
                    if (writing) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.preparing))
                    } else {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.guide_listen))
                    }
                }
            }
            OutlinedButton(onClick = onRead, modifier = Modifier.weight(1f).height(48.dp)) {
                Text(stringResource(R.string.guide_read))
            }
        }
        if (guide is GuideState.Failed) {
            Text(
                guide.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 8.dp, end = 12.dp),
            )
        }
    }
}

/**
 * Required while Google tiles are shown (Map Tiles API policies): the Google Maps logo,
 * unmodified, 16–19dp tall with clear space around it, and the attribution for the area in full.
 * The outlined logo is the one for busy backgrounds like a map; light outline on the road map,
 * dark on photos.
 */
@Composable
internal fun GoogleAttribution(tiles: MapTiles.Google, copyright: String?, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        Image(
            painterResource(
                if (tiles.type == GoogleMapType.SATELLITE) R.drawable.google_maps_logo_dark_outline
                else R.drawable.google_maps_logo_light_outline,
            ),
            contentDescription = stringResource(R.string.google_maps),
            modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 5.dp).height(18.dp),
        )
        Spacer(Modifier.weight(1f))
        copyright?.takeIf { it.isNotBlank() }?.let {
            Text(
                it,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF202124),
                modifier = Modifier
                    .padding(start = 8.dp)
                    .background(Color.White.copy(alpha = 0.75f))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            )
        }
    }
}

@Composable
private fun GuideSheet(spot: SelectedSpot, onSpeak: (String) -> Unit, onStop: () -> Unit) {
    val poi = spot.item.poi
    val facts = remember(poi.id, Languages.current) { SpotFacts.of(poi, language = Languages.current) }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 32.dp)
            .verticalScroll(rememberScrollState())
    ) {
        SpotPhotoView(spot.photo)
        Text(poi.name, style = Voice.name)
        spotSubName(poi, facts)?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Text(
            listOfNotNull(poi.categoryLabel, spot.item.distanceM?.let { spotDistance(poi, it) }).joinToString(stringResource(R.string.sep_wide)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // The map data's facts, there whether or not the AI's guide can be had.
        if (facts.details.isNotEmpty() || facts.links.isNotEmpty()) {
            SpotFactsView(facts, Modifier.padding(top = 16.dp))
            HorizontalDivider(Modifier.padding(top = 16.dp))
        }
        Spacer(Modifier.height(16.dp))
        when (val guide = spot.guide) {
            GuideState.NotAsked, GuideState.Loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.guide_preparing))
            }
            is GuideState.Failed -> Text(guide.message, color = MaterialTheme.colorScheme.error)
            is GuideState.Ready -> {
                Text(guide.text, style = Voice.story)
                guide.credit?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                if (guide.byAi) {
                    Text(
                        stringResource(AI_MAY_BE_WRONG), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { onSpeak(guide.text) }) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.read_aloud))
                    }
                    OutlinedButton(onClick = onStop) { Text(stringResource(R.string.stop_reading)) }
                }
            }
        }
    }
}

/**
 * The line under a spot's name: in Japanese its reading, in another language its name in that language from the map
 * (REQ-LANGUAGES D-11・F-26); null when there's none.
 */
private fun spotSubName(poi: Poi, facts: SpotFacts): String? =
    if (Languages.current == AppLanguage.JA) facts.reading else poi.localName()

/** The spot's photo with its credit line (the license requires it); nothing when there's none. */
@Composable
private fun SpotPhotoView(state: PhotoState) {
    when (state) {
        PhotoState.None -> Unit
        PhotoState.Loading -> Text(
            stringResource(R.string.photo_loading), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp),
        )
        PhotoState.WaitingForWifi -> Text(
            stringResource(R.string.photo_wifi_only), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp),
        )
        is PhotoState.Ready -> {
            val credit = state.credit
            val uriHandler = LocalUriHandler.current
            Image(
                state.image.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(12.dp)),
            )
            Text(
                listOfNotNull(stringResource(R.string.photo_by, credit?.author ?: stringResource(R.string.author_unknown)), credit?.license, credit?.via).joinToString(" / "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().clickable { credit?.source?.let(uriHandler::openUri) }.padding(top = 4.dp, bottom = 12.dp),
            )
        }
    }
}

@Composable
private fun PermissionPrompt(onRequest: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.permission_location_needed))
            Spacer(Modifier.height(16.dp))
            Button(onClick = onRequest) { Text(stringResource(R.string.permission_location_allow)) }
        }
    }
}

/** Spots shown below the map outside a walk, before the list is pulled up. */
private const val PEEK_ROWS = 2
