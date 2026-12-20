package io.github.duwenji.yorisoi.kit.walk.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.duwenji.yorisoi.core.text.localized
import io.github.duwenji.yorisoi.kit.geo.RequestState
import io.github.duwenji.yorisoi.kit.requests.RequestKind
import io.github.duwenji.yorisoi.kit.ui.OVER_MAP_ALPHA

/** The button that opens the kinds of request (platform REQ-REQUESTS F-2). */
@Composable
internal fun RequestButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    SmallFloatingActionButton(
        onClick = onClick,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.primary,
        modifier = modifier,
    ) {
        Icon(Icons.Filled.Search, contentDescription = localized("要望", "Find nearby", "找附近", "주변 찾기"))
    }
}

/** The kinds of request, one tap each (F-2, AC-6). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RequestKindsSheet(kinds: List<RequestKind>, onPick: (RequestKind) -> Unit) {
    Text(
        localized("近くで探す", "Find nearby", "在附近找", "주변에서 찾기"),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
    FlowRow(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // The kinds' names are words for a sentence (「meals」); a button's starts with a capital.
        kinds.forEach { kind -> SuggestionChip(onClick = { onPick(kind) }, label = { Text(kind.label.replaceFirstChar(Char::uppercaseChar)) }) }
    }
}

/** Where the request stands over the map, with a way to take the candidates off (F-10). Nothing when idle. */
@Composable
internal fun RequestPill(state: RequestState, onClear: () -> Unit, modifier: Modifier = Modifier) {
    val text = when (state) {
        RequestState.Idle -> return
        is RequestState.Searching ->
            localized("${state.kind.label}を探しています", "Looking for ${state.kind.label}", "正在找${state.kind.label}", "${state.kind.label} 찾는 중")
        is RequestState.Found -> {
            val k = state.request.kind.label
            val n = state.candidates.size
            localized("${k}の候補 $n 件・番号を押すと道を出します", "${k.replaceFirstChar(Char::uppercaseChar)}: $n found · tap a number for the way", "${k}：$n 个候选，点编号显示路线", "$k 후보 ${n}곳 · 번호를 누르면 길 안내")
        }
        is RequestState.None -> {
            val k = state.request.kind.label
            localized("近くに${k}は見つかりませんでした", "No $k nearby", "附近没有找到$k", "주변에 $k 없음")
        }
        is RequestState.Failed -> {
            val k = state.request.kind.label
            localized("${k}を探せませんでした", "Couldn't look for $k", "无法查找$k", "$k 을(를) 찾지 못했습니다")
        }
    }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = OVER_MAP_ALPHA),
        shadowElevation = 2.dp,
        modifier = modifier,
    ) {
        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (state is RequestState.Searching) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            IconButton(onClick = onClear, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Filled.Close, contentDescription = localized("消す", "Clear", "清除", "지우기"), Modifier.size(18.dp))
            }
        }
    }
}
