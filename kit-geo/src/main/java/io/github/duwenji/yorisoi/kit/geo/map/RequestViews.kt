package io.github.duwenji.yorisoi.kit.geo.map

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import io.github.duwenji.yorisoi.core.text.localized
import io.github.duwenji.yorisoi.kit.geo.RequestDesk
import io.github.duwenji.yorisoi.kit.geo.RequestState
import io.github.duwenji.yorisoi.kit.requests.RequestKind
import io.github.duwenji.yorisoi.kit.ui.OVER_MAP_ALPHA
import kotlinx.coroutines.launch

// The views of the user's requests (platform REQ-REQUESTS), the same in the three apps.

/** Whether the user's own words can be asked (段 2, F-16, D-11). */
enum class WordsEntry {
    /** No AI to read them (none set up, or no network): only the buttons. */
    HIDDEN,

    /** The words can be typed, and said where the device writes out speech itself (F-12). */
    OPEN,

    /** Today's AI calls are used up: said so, and only the buttons (D-11). */
    USED_UP,
}

/** What came of listening once (D-8, F-15): the words, nothing understood, or the app's language not heard on this device. */
sealed interface Heard {
    data class Said(val words: String) : Heard

    data object Unheard : Heard

    /** The device is fetching what it needs to hear the language; asking again later may work. */
    data object Preparing : Heard

    /** The device can't hear the language on the device itself (D-8): words are typed instead. */
    data object NoLanguage : Heard
}

/** The button that opens the kinds of request (F-2). */
@Composable
fun RequestButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    SmallFloatingActionButton(
        onClick = onClick,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.primary,
        modifier = modifier,
    ) {
        Icon(Icons.Filled.Search, contentDescription = localized("要望", "Find nearby", "找附近", "주변 찾기"))
    }
}

/**
 * The words to ask in (段 2, F-12) above the kinds of request, one tap each (F-2, AC-6). [onWords] takes the words and
 * how they came ([RequestDesk.ENTRY_TEXT] or [RequestDesk.ENTRY_VOICE]); [listen] writes out what the user says on the
 * device (kit-local-materials `NoteRecognizer`), null where the device can't (D-8). [misread] says the last words
 * couldn't be taken (F-13).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RequestSheet(
    kinds: List<RequestKind>,
    onPick: (RequestKind) -> Unit,
    words: WordsEntry = WordsEntry.HIDDEN,
    onWords: (String, String) -> Unit = { _, _ -> },
    listen: (suspend () -> Heard)? = null,
    misread: RequestState.Misread? = null,
) {
    Text(
        localized("近くで探す", "Find nearby", "在附近找", "주변에서 찾기"),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
    misread?.let { m ->
        Text(
            if (m.usedUp) {
                localized("AI が使えないため受け取れませんでした。種類から選んでください。", "The AI can't be used now. Please pick what to look for.", "目前无法使用 AI。请从种类中选择。", "지금은 AI를 쓸 수 없습니다. 종류에서 골라 주세요.")
            } else {
                localized("うまく受け取れませんでした。種類から選んでください。", "I couldn't take that in. Please pick what to look for.", "没能理解您的要求。请从种类中选择。", "요청을 제대로 받지 못했습니다. 종류에서 골라 주세요.")
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp),
        )
    }
    when (words) {
        WordsEntry.HIDDEN -> Unit
        WordsEntry.USED_UP -> Text(
            localized("今日は AI を使い切りました。種類から選べます。", "Today's AI is used up. You can still pick what to look for.", "今天的 AI 次数已用完。仍可从种类中选择。", "오늘 AI를 다 썼습니다. 종류에서는 고를 수 있습니다."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
        )
        WordsEntry.OPEN -> WordsField(onWords, listen)
    }
    FlowRow(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // The kinds' names are words for a sentence (「meals」); a button's starts with a capital.
        kinds.forEach { kind -> SuggestionChip(onClick = { onPick(kind) }, label = { Text(kind.label.replaceFirstChar(Char::uppercaseChar)) }) }
    }
}

@Composable
private fun WordsField(onWords: (String, String) -> Unit, listen: (suspend () -> Heard)?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var listening by remember { mutableStateOf(false) }
    var heard by remember { mutableStateOf<Heard?>(null) }
    fun hear() {
        val l = listen ?: return
        listening = true
        heard = null
        scope.launch {
            val h = try {
                l()
            } finally {
                listening = false
            }
            if (h is Heard.Said) onWords(h.words, RequestDesk.ENTRY_VOICE) else heard = h
        }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) hear() }
    fun send() {
        val w = text.trim()
        if (w.isNotEmpty()) onWords(w, RequestDesk.ENTRY_TEXT)
    }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = text,
            onValueChange = { if (it.length <= MAX_WORDS) text = it },
            placeholder = {
                Text(
                    if (listening) {
                        localized("聞いています…", "Listening…", "正在听…", "듣는 중…")
                    } else {
                        localized("例: ラーメン食べたい", "e.g. I want ramen", "例：想吃拉面", "예: 라멘 먹고 싶어")
                    },
                )
            },
            singleLine = true,
            enabled = !listening,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { send() }),
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = ::send, enabled = !listening && text.isNotBlank()) {
            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = localized("送る", "Send", "发送", "보내기"))
        }
        // Once the device says it can't hear the language, the mic goes (F-12): typing still works.
        if (listen != null && heard != Heard.NoLanguage) {
            IconButton(
                onClick = {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        hear()
                    } else {
                        ask.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                enabled = !listening,
            ) {
                if (listening) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Filled.Mic, contentDescription = localized("話して頼む", "Say it", "说出来", "말로 하기"))
                }
            }
        }
    }
    val note = when (heard) {
        Heard.Unheard -> localized("聞き取れませんでした。", "I didn't catch that.", "没有听清。", "잘 듣지 못했습니다.")
        Heard.Preparing -> localized(
            "この言語の聞き取りを端末に用意しています。少し待ってから、もう一度押してください。",
            "The phone is getting ready to hear this language. Please try again in a little while.",
            "手机正在准备识别这种语言。请稍后再试。",
            "휴대폰이 이 언어를 알아들을 준비를 하고 있습니다. 잠시 후 다시 눌러 주세요.",
        )
        Heard.NoLanguage -> localized(
            "この端末では、この言語の声を聞き取れません。文字で書いてください。",
            "This phone can't hear this language. Please type instead.",
            "这部手机无法识别这种语言的语音。请改用文字输入。",
            "이 휴대폰에서는 이 언어의 음성을 알아들을 수 없습니다. 글자로 입력해 주세요.",
        )
        else -> null
    }
    if (note != null) {
        Text(
            note,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
}

/**
 * Where the request stands over the map, with a way to take the candidates off (F-10). Nothing when idle. It ends short
 * of the column of map buttons on the right ([CLEAR_OF_BUTTONS]), so its ✕ never sits on the request button.
 */
@Composable
fun RequestPill(state: RequestState, onClear: () -> Unit, modifier: Modifier = Modifier) {
    val text = when (state) {
        RequestState.Idle -> return
        is RequestState.Reading ->
            localized("「${state.words}」を受け取っています", "Taking in \"${state.words}\"", "正在理解「${state.words}」", "'${state.words}' 확인 중")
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
        // What can be asked for is said and on the card; the pill stays one line, clear of the buttons on the right.
        is RequestState.NotAKind -> localized("地図では探せない頼みでした", "Not something I can find on the map", "这不是地图上能找到的", "지도에서 찾을 수 없는 요청입니다")
        is RequestState.Misread -> localized("うまく受け取れませんでした", "Couldn't take that in", "没能理解", "요청을 받지 못했습니다")
    }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = OVER_MAP_ALPHA),
        shadowElevation = 2.dp,
        modifier = modifier.padding(end = CLEAR_OF_BUTTONS),
    ) {
        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (state is RequestState.Searching || state is RequestState.Reading) {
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

/** The width of the map buttons (small floating buttons, 40 dp) and a gap, kept free beside the pill. */
private val CLEAR_OF_BUTTONS = 48.dp

/** The most characters typed (API-AI-RELAY: `request` takes 500). */
private const val MAX_WORDS = 500
