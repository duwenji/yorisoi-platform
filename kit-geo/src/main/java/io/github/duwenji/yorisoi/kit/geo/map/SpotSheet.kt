package io.github.duwenji.yorisoi.kit.geo.map

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import io.github.duwenji.yorisoi.core.text.localized

/**
 * The sheet of kit-ui's MainFrame: the nearby spots, nearest first, under the [actions] to start or end. Its top and
 * the first [peekRows] show below the map ([onPeek] hears how tall that is); pulled up, the list can be narrowed to one
 * [SpotGroup], which the map follows. [spots] null: there is no list now, and [title] and [note] say what there is.
 */
@Composable
fun SpotSheet(
    spots: List<SpotItem>?,
    group: SpotGroup?,
    onGroup: (SpotGroup?) -> Unit,
    onPick: (SpotItem) -> Unit,
    pulledUp: Boolean,
    onPeek: (Int) -> Unit,
    peekRows: Int = 0,
    title: String = localized("近くの見どころ", "Spots nearby", "附近的景点", "근처의 볼거리"),
    note: String? = null,
    actions: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val navigationBar = WindowInsets.navigationBars.getBottom(density)
    val shown = spots.orEmpty().filter { group == null || SpotGroup.of(it.poi.category) == group }
    val rows = minOf(shown.size, peekRows)
    Column(Modifier.fillMaxWidth().then(if (spots != null) Modifier.fillMaxHeight(SHEET_MAX_FRACTION) else Modifier)) {
        Column(Modifier.onSizeChanged { onPeek(it.height + navigationBar + with(density) { (SPOT_ROW_HEIGHT * rows).roundToPx() }) }) {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 10.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                val line = note ?: spots?.let {
                    listOfNotNull(
                        group?.let { g -> localized("${g.label}のみ", "${g.label} only", "仅${g.label}", "${g.label}만") },
                        localized("${shown.size} 件・近い順", "${shown.size} · nearest first", "${shown.size} 个・由近到远", "${shown.size}곳・가까운 순"),
                        localized("引き上げて一覧", "pull up for the list", "上拉查看列表", "끌어올려 목록 보기").takeIf { !pulledUp && rows == 0 },
                    ).joinToString(localized("・", " · ", "・", "・"))
                }
                line?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            actions()
        }
        if (spots == null) return@Column
        if (pulledUp || group != null) GroupFilter(spots, group, onGroup)
        // Sorted by distance: when the nearest spot changes, show it again instead of staying at a row that has drifted
        // down. Another group is another list, read from its top.
        val list = remember(group) { LazyListState() }
        LaunchedEffect(shown.firstOrNull()?.poi?.id) { list.scrollToItem(0) }
        LazyColumn(
            state = list, modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 16.dp + with(density) { navigationBar.toDp() }),
        ) {
            items(shown, key = { it.poi.id }) { item -> SpotRow(item, onClick = { onPick(item) }) }
        }
    }
}

/** Pulled up, the list leaves the top of the map in view. */
private const val SHEET_MAX_FRACTION = 0.72f
