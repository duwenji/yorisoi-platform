package io.github.duwenji.yorisoi.kit.geo.map

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.duwenji.yorisoi.core.text.AppLanguage
import io.github.duwenji.yorisoi.core.text.Languages
import io.github.duwenji.yorisoi.core.text.localized
import io.github.duwenji.yorisoi.kit.geo.SpotFacts
import io.github.duwenji.yorisoi.kit.ui.SHEET_BUTTON_HEIGHT
import io.github.duwenji.yorisoi.kit.ui.Voice

/** What can be heard of a spot now. */
enum class SpotListening {
    /** Nothing to say of it. */
    NONE,
    READY,

    /** Being written. */
    PREPARING,
    SPEAKING,
}

/**
 * The picked spot, the same in every yorisoi app: its name, kind and distance, what the map's data says in a line
 * ([SpotFacts]), then to hear it ([onListen], what depends on the app) or to read it in full ([onRead], a
 * [SpotReading]). [note] tells what there is to hear, or why there is nothing; [error] what went wrong.
 */
@Composable
fun SpotCard(
    item: SpotItem,
    listening: SpotListening,
    onListen: () -> Unit,
    onStop: () -> Unit,
    onRead: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    note: String? = null,
    error: String? = null,
) {
    Column(modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, bottom = 16.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            // The map marker's color.
            Box(Modifier.padding(top = 10.dp, end = 12.dp).size(12.dp).background(SpotGroup.of(item.poi.category).color, CircleShape))
            Column(Modifier.weight(1f)) {
                val facts = SpotTitle(item, maxLines = 2)
                facts.summaryLine()?.let { Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                if (item.visitCount > 0) {
                    val n = item.visitCount
                    Text(
                        localized("これまでに $n 回立ち寄りました", "You've stopped by $n times", "已经来过 $n 次", "지금까지 ${n}번 들렀습니다"),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                    )
                }
                note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, contentDescription = localized("閉じる", "Close", "关闭", "닫기"))
            }
        }
        Row(Modifier.padding(top = 14.dp, end = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val size = Modifier.weight(1f).heightIn(min = SHEET_BUTTON_HEIGHT)
            when (listening) {
                SpotListening.SPEAKING -> Button(onClick = onStop, modifier = size) {
                    Icon(Icons.Filled.Stop, contentDescription = null)
                    ButtonText(localized("止める", "Stop", "停止", "멈추기"))
                }
                SpotListening.PREPARING -> Button(onClick = {}, enabled = false, modifier = size) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    ButtonText(localized("準備しています", "Preparing", "正在准备", "준비 중"))
                }
                SpotListening.READY, SpotListening.NONE -> Button(onClick = onListen, enabled = listening == SpotListening.READY, modifier = size) {
                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null)
                    ButtonText(localized("聞く", "Listen", "收听", "듣기"))
                }
            }
            FilledTonalButton(onClick = onRead, modifier = size) {
                Text(localized("読む", "Read", "阅读", "읽기"), style = MaterialTheme.typography.titleSmall)
            }
        }
        error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp, end = 12.dp)) }
    }
}

/**
 * A spot read in full, over the screen: its title, all the map's data says of it, there whatever the app has to tell,
 * and then the app's own [content]. [above] is its photo.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpotReading(item: SpotItem, onClose: () -> Unit, above: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
            above()
            val facts = SpotTitle(item)
            if (facts.details.isNotEmpty() || facts.links.isNotEmpty()) {
                SpotFactsView(facts, Modifier.padding(top = 16.dp))
                HorizontalDivider(Modifier.padding(top = 16.dp))
            }
            Column(Modifier.padding(top = 16.dp), content = content)
        }
    }
}

/**
 * A spot's name, the line under it (in Japanese its reading, in another language its name in that language from the
 * map: REQ-LANGUAGES D-11・F-26), its kind and how far it is. Returns its facts, for what comes next.
 */
@Composable
private fun SpotTitle(item: SpotItem, maxLines: Int = Int.MAX_VALUE): SpotFacts {
    val poi = item.poi
    val language = Languages.current
    val facts = remember(poi.id, language) { SpotFacts.of(poi, language = language) }
    Text(poi.name, style = Voice.name, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
    (if (language == AppLanguage.JA) facts.reading else poi.localName())?.let {
        Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Text(
        listOfNotNull(poi.categoryLabel, item.distanceM?.let { spotDistance(poi, it) }).joinToString(localized("・", " · ", "・", " · ")),
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    return facts
}

@Composable
private fun ButtonText(text: String) {
    Spacer(Modifier.width(8.dp))
    Text(text, style = MaterialTheme.typography.titleSmall)
}
