package io.github.duwenji.yorisoi.kit.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.duwenji.yorisoi.core.text.localized

/**
 * A channel to choose in [ChannelPicker]: its [id], [name] and [summary] in the app's language, and
 * whether it offers that language ([inAppLanguage], platform REQ-LANGUAGES F-23). A regional
 * channel not yet taken in is [installed] false: choosing it takes it in first. A channel with a
 * region is [limited]; [outside] when the user is outside it (platform REQ-REGIONAL-CHANNELS D-15).
 */
data class ChannelChoice(
    val id: String,
    val name: String,
    val summary: String,
    val inAppLanguage: Boolean = true,
    val installed: Boolean = true,
    val limited: Boolean = false,
    val outside: Boolean = false,
)

/**
 * The channel in use, as the main screen's title; tapping it lists the others, the [regional]
 * ones where the user is first (platform REQ-REGIONAL-CHANNELS F-4〜F-6), then those usable
 * anywhere, then those for other areas (D-14). With [collapseElsewhere] the last are folded
 * until tapped, but the channel in use is never folded away (D-16・F-20). [onChoose] gets the id
 * of an installed channel, [onUseRegional] one to take in.
 */
@Composable
fun ChannelPicker(
    currentId: String,
    currentName: String,
    channels: List<ChannelChoice>,
    onChoose: (String) -> Unit,
    modifier: Modifier = Modifier,
    regional: List<ChannelChoice> = emptyList(),
    onUseRegional: (String) -> Unit = {},
    collapseElsewhere: Boolean = false,
) {
    var open by remember { mutableStateOf(false) }
    var elsewhereOpen by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val selected = localized("選択中", "Selected", "已选择", "선택됨")
    Box(modifier) {
        Row(
            Modifier.clip(RoundedCornerShape(12.dp))
                .clickable(onClickLabel = localized("チャンネルを選ぶ", "Choose a channel", "选择频道", "채널 선택"), role = Role.Button) { open = true }
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier.size(36.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Radio, contentDescription = null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Column {
                Text(localized("チャンネル", "Channel", "频道", "채널"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        currentName, style = MaterialTheme.typography.titleMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                    )
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                }
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false; elsewhereOpen = false }) {
            val sections = pickerSections(channels, regional, currentId, collapseElsewhere)
            val anywhere = sections.anywhere
            val shownCurrent = sections.currentElsewhere
            val folded = sections.folded
            fun choose(c: ChannelChoice) {
                open = false
                elsewhereOpen = false
                if (c.id != currentId) {
                    // F-23: switching to a channel without the app's language says so.
                    if (!c.inAppLanguage) Toast.makeText(context, LANGUAGE_NOTE, Toast.LENGTH_LONG).show()
                    // REQ-REGIONAL-CHANNELS F-21: outside its area, a word, and the switch goes ahead.
                    if (c.outside) Toast.makeText(context, OUTSIDE_NOTE, Toast.LENGTH_LONG).show()
                    onChoose(c.id)
                }
            }
            @Composable
            fun item(c: ChannelChoice) = DropdownMenuItem(
                text = { ChoiceText(c, c.summary) },
                leadingIcon = { if (c.id == currentId) Icon(Icons.Filled.Check, contentDescription = selected) },
                onClick = { choose(c) },
            )
            if (regional.isNotEmpty()) {
                SectionTitle(HERE_TITLE)
                regional.forEach { r ->
                    DropdownMenuItem(
                        text = {
                            ChoiceText(
                                r,
                                if (r.installed) r.summary
                                else localized("取り込んで使う・${r.summary}", "Take in to use · ${r.summary}", "获取后使用・${r.summary}", "가져와서 사용・${r.summary}"),
                            )
                        },
                        leadingIcon = {
                            if (r.id == currentId) Icon(Icons.Filled.Check, contentDescription = selected) else Icon(Icons.Filled.Place, contentDescription = null)
                        },
                        onClick = {
                            open = false
                            when {
                                r.id == currentId -> Unit
                                r.installed -> onChoose(r.id)
                                else -> onUseRegional(r.id)
                            }
                        },
                    )
                }
                HorizontalDivider()
            }
            // The section titles only when there is more than one kind (D-14).
            if (anywhere.isNotEmpty()) {
                if (regional.isNotEmpty() || sections.hasElsewhere) SectionTitle(ANYWHERE_TITLE)
                anywhere.forEach { item(it) }
            }
            // The one in use, outside its area, under the title for other areas and never folded (D-16).
            if (shownCurrent.isNotEmpty()) {
                if (regional.isNotEmpty() || anywhere.isNotEmpty()) HorizontalDivider()
                SectionTitle(ELSEWHERE_TITLE)
                shownCurrent.forEach { item(it) }
            }
            if (folded.isNotEmpty()) {
                if (shownCurrent.isEmpty()) HorizontalDivider()
                if (collapseElsewhere) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                if (shownCurrent.isEmpty()) localized("$ELSEWHERE_TITLE（${folded.size}）", "$ELSEWHERE_TITLE (${folded.size})", "$ELSEWHERE_TITLE（${folded.size}）", "$ELSEWHERE_TITLE (${folded.size})")
                                else localized("ほかに ${folded.size} 件", "${folded.size} more", "另外 ${folded.size} 个", "그 밖에 ${folded.size}개"), style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        },
                        trailingIcon = { Icon(if (elsewhereOpen) Icons.Filled.ArrowDropUp else Icons.Filled.ArrowDropDown, contentDescription = null) },
                        onClick = { elsewhereOpen = !elsewhereOpen },
                    )
                } else {
                    SectionTitle(ELSEWHERE_TITLE)
                }
                if (!collapseElsewhere || elsewhereOpen) folded.forEach { item(it) }
            }
        }
    }
}

/**
 * How [ChannelPicker] lays out the installed channels (platform REQ-REGIONAL-CHANNELS D-14・D-16).
 *
 * @param anywhere usable anywhere (and, while the place isn't known, the regional ones too: F-22)
 * @param currentElsewhere the one in use when it is outside its area and the others for other areas are
 *   folded: shown unfolded under the title for other areas, never under the one for anywhere
 * @param folded the others for other areas
 */
data class PickerSections(
    val anywhere: List<ChannelChoice>,
    val currentElsewhere: List<ChannelChoice>,
    val folded: List<ChannelChoice>,
) {
    /** Whether any channel is for another area, in use or not. */
    val hasElsewhere: Boolean get() = currentElsewhere.isNotEmpty() || folded.isNotEmpty()
}

/** Splits [channels] into [PickerSections]; a [regional] one here is in the first section only (D-14). */
fun pickerSections(
    channels: List<ChannelChoice>,
    regional: List<ChannelChoice>,
    currentId: String,
    collapseElsewhere: Boolean,
): PickerSections {
    val rest = channels.filter { c -> regional.none { it.id == c.id } }
    val (elsewhere, anywhere) = rest.partition { it.outside }
    val current = if (collapseElsewhere) elsewhere.filter { it.id == currentId } else emptyList()
    return PickerSections(anywhere, current, elsewhere - current.toSet())
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
    )
}

@Composable
private fun ChoiceText(choice: ChannelChoice, summary: String) {
    Column(Modifier.padding(vertical = 4.dp)) {
        Text(choice.name, style = MaterialTheme.typography.bodyLarge)
        RegionMark(choice.limited, choice.outside)
        if (!choice.inAppLanguage) LanguageMark()
        Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** That a channel doesn't offer the app's language (platform REQ-LANGUAGES D-8・F-23). */
@Composable
fun LanguageMark() {
    Text(
        localized("日本語に未対応", "Not in English", "不支持中文", "한국어 미지원"),
        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary,
    )
}

/**
 * That a channel has a region (「地域限定」), and that the user is outside it (「範囲の外」), when it does
 * (platform REQ-REGIONAL-CHANNELS D-15・F-19). Nothing for a channel usable anywhere.
 */
@Composable
fun RegionMark(limited: Boolean, outside: Boolean) {
    if (!limited) return
    Text(
        if (outside) localized("地域限定・範囲の外", "Local · Outside its area", "限定地区・不在范围内", "지역 한정・범위 밖")
        else localized("地域限定", "Local", "限定地区", "지역 한정"),
        style = MaterialTheme.typography.labelSmall,
        color = if (outside) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
    )
}

/** The section of the regional channels where the user is (platform REQ-REGIONAL-CHANNELS F-4). */
val HERE_TITLE: String get() = localized("この地域のチャンネル", "Channels for this area", "这一带的频道", "이 지역의 채널")

/** The section of channels usable wherever the user is (platform REQ-REGIONAL-CHANNELS D-14). */
val ANYWHERE_TITLE: String get() = localized("どこでも使えるチャンネル", "Channels for anywhere", "随处可用的频道", "어디서나 쓸 수 있는 채널")

/** The section of channels for other areas (platform REQ-REGIONAL-CHANNELS D-14). */
val ELSEWHERE_TITLE: String get() = localized("ほかの地域のチャンネル", "Channels for other areas", "其他地区的频道", "다른 지역의 채널")

/** What choosing a channel outside its area means (platform REQ-REGIONAL-CHANNELS F-21). */
val OUTSIDE_NOTE: String get() = localized(
    "案内の範囲の外にいます。範囲に入ると案内が増えます。",
    "You're outside its area. It guides more once you're in it.",
    "你不在导览范围内。进入范围后讲解会更多。",
    "안내 범위 밖에 있습니다. 범위에 들어가면 안내가 늘어납니다.",
)

/** What choosing a channel without the app's language means (platform REQ-LANGUAGES F-23). */
val LANGUAGE_NOTE: String get() = localized(
    "このチャンネルは日本語に対応していません。AI の語りは日本語で話しますが、そのまま読む一部の文は流れません。",
    "This channel isn't in English. The AI still talks in English, but some lines that are read as written won't be read.",
    "这个频道不支持中文。AI 的讲述仍然用中文，但部分原样朗读的语句不会播放。",
    "이 채널은 한국어를 지원하지 않습니다. AI의 이야기는 한국어로 하지만, 그대로 읽는 일부 문장은 나오지 않습니다.",
)
