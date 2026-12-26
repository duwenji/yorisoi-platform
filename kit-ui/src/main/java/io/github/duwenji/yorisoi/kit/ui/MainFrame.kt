package io.github.duwenji.yorisoi.kit.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.duwenji.yorisoi.core.text.localized
import kotlinx.coroutines.launch

/**
 * The main screen every yorisoi app lays out alike: the [map] fills it, what was said and what is near float over its
 * top ([overMap]), the map's [buttons] are at its bottom right and the way being shown at its bottom left ([corner]),
 * and a sheet below holds the nearby spots with the button to start or end ([sheet]).
 *
 * A picked spot ([cardKey] not null) turns the sheet into its [card]; going back closes it ([onCloseCard]). The sheet
 * is given whether it is pulled up and where to say how tall its always-visible top is, in pixels with the navigation
 * bar; not [pullable] (while riding, or with nothing to list), it stays down. The map is given how much of its top is
 * covered.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainFrame(
    topBar: @Composable () -> Unit,
    map: @Composable (coveredTop: Dp) -> Unit,
    sheet: @Composable (pulledUp: Boolean, onPeek: (Int) -> Unit) -> Unit,
    cardKey: Any?,
    onCloseCard: () -> Unit,
    card: @Composable () -> Unit,
    pullable: Boolean = true,
    corner: @Composable () -> Unit = {},
    buttons: @Composable ColumnScope.() -> Unit = {},
    overMap: @Composable ColumnScope.() -> Unit = {},
) {
    val scaffold = rememberBottomSheetScaffoldState()
    val state = scaffold.bottomSheetState
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val pulledUp = state.targetValue == SheetValue.Expanded
    var peek by remember { mutableIntStateOf(0) }
    var covered by remember { mutableIntStateOf(0) }

    // A spot picked from the pulled-up list: back to the map, where it is now highlighted.
    LaunchedEffect(cardKey, pullable) { if (cardKey != null || !pullable) state.partialExpand() }
    BackHandler(enabled = cardKey != null, onBack = onCloseCard)
    BackHandler(enabled = cardKey == null && pulledUp) { scope.launch { state.partialExpand() } }

    BottomSheetScaffold(
        scaffoldState = scaffold,
        topBar = topBar,
        sheetPeekHeight = SHEET_HANDLE_HEIGHT + with(density) { peek.toDp() },
        sheetShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        sheetDragHandle = { SheetHandle() },
        // The card isn't a list to pull up.
        sheetSwipeEnabled = cardKey == null && pullable,
        sheetContent = {
            if (cardKey != null) Box(Modifier.onSizeChanged { peek = it.height }.navigationBarsPadding()) { card() } else sheet(pulledUp) { peek = it }
        },
    ) { padding ->
        // The padding ends where the sheet begins: so does the map, keeping its center and its attribution in view.
        Box(Modifier.padding(padding).fillMaxSize()) {
            Box(Modifier.fillMaxSize().clipToBounds()) {
                map(with(density) { covered.toDp() })
                // Above the map's attribution.
                Box(Modifier.align(Alignment.BottomStart).padding(bottom = 28.dp)) { corner() }
                Column(
                    Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.End, content = buttons,
                )
            }
            Column(
                Modifier.fillMaxWidth().padding(vertical = 8.dp).onSizeChanged { covered = it.height },
                verticalArrangement = Arrangement.spacedBy(8.dp), content = overMap,
            )
        }
    }
}

/** The bar of the main screen: the channel as the [title], the kept trips, the settings, and what is seldom needed in [menu]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainBar(title: @Composable () -> Unit, historyLabel: String, onHistory: (() -> Unit)?, onSettings: () -> Unit, menu: List<BarMenuItem>) {
    var open by remember { mutableStateOf(false) }
    TopAppBar(
        title = title,
        actions = {
            onHistory?.let { IconButton(onClick = it) { Icon(Icons.Filled.History, contentDescription = historyLabel) } }
            IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, contentDescription = localized("設定", "Settings", "设置", "설정")) }
            Box {
                IconButton(onClick = { open = true }) { Icon(Icons.Filled.MoreVert, contentDescription = localized("その他", "More", "更多", "더 보기")) }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    menu.forEach { DropdownMenuItem(text = { Text(it.label) }, enabled = it.enabled, onClick = { open = false; it.onClick() }) }
                }
            }
        },
    )
}

class BarMenuItem(val label: String, val enabled: Boolean = true, val onClick: () -> Unit)

/** The map's button that brings it back to the user. */
@Composable
fun BackToLocationButton(onClick: () -> Unit) {
    SmallFloatingActionButton(
        onClick = onClick,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.primary,
    ) {
        Icon(Icons.Filled.MyLocation, contentDescription = localized("現在地に戻る", "Back to where you are", "回到当前位置", "현재 위치로 돌아가기"))
    }
}

/**
 * The sheet's buttons, tall enough for a gloved hand: to start or end the trip, and beside it, where a place can be
 * asked for now, to find one ([onFind]; platform REQ-REQUESTS F-2).
 */
@Composable
fun SheetActions(label: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, onFind: (() -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        onFind?.let {
            FilledTonalButton(onClick = it, modifier = Modifier.heightIn(min = SHEET_BUTTON_HEIGHT)) {
                Icon(Icons.Filled.Search, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(localized("さがす", "Find", "查找", "찾기"), style = MaterialTheme.typography.titleSmall)
            }
        }
        Button(onClick = onClick, enabled = enabled, modifier = Modifier.weight(1f).heightIn(min = SHEET_BUTTON_HEIGHT)) {
            Icon(icon, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
        }
    }
}

val SHEET_BUTTON_HEIGHT = 56.dp

/** Something the user should know, and what a tap on it opens ([onClick] null: nothing). */
class MapNotice(val text: String, val onClick: (() -> Unit)?)

/** The first of [notices], most pressing first, over the map; with more, a tap opens them all. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapNotices(notices: List<MapNotice>, modifier: Modifier = Modifier) {
    var all by remember { mutableStateOf(false) }
    val first = notices.firstOrNull()
    if (first != null) {
        NoticePill(first.text, more = notices.size - 1, onClick = if (notices.size > 1) ({ all = true }) else first.onClick, modifier = modifier)
    }
    if (all && notices.isNotEmpty()) {
        ModalBottomSheet(onDismissRequest = { all = false }) {
            Column(Modifier.padding(bottom = 24.dp)) {
                Text(localized("お知らせ", "Notices", "通知", "알림"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                notices.forEach { notice ->
                    val onClick = notice.onClick
                    ListItem(
                        headlineContent = { Text(notice.text, style = MaterialTheme.typography.bodyMedium) },
                        modifier = if (onClick != null) Modifier.clickable { all = false; onClick() } else Modifier,
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}
