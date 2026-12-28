package io.github.duwenji.yorisoi.kit.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import io.github.duwenji.yorisoi.core.text.localized

/**
 * The link to what the app sends and where ([DataSent]), opened over the screen it is on, which stays as it was. It
 * goes on the first screen of an app, or on one easily reached from there (platform REQ-STUDIO F-31): over the map
 * with [overMap], else as a text button. [entries] are the ones the app uses, [policyUrl] its privacy policy.
 */
@Composable
fun DataSentLink(entries: Set<DataSent>, policyUrl: String, modifier: Modifier = Modifier, overMap: Boolean = false) {
    var open by rememberSaveable { mutableStateOf(false) }
    val title = localized("送る情報と送り先", "What is sent, and where", "发送的信息和接收方", "보내는 정보와 보내는 곳")
    if (overMap) {
        Surface(
            onClick = { open = true },
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = OVER_MAP_ALPHA),
            modifier = modifier.padding(horizontal = 8.dp),
        ) {
            Text(title, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
        }
    } else {
        TextButton(onClick = { open = true }, modifier = modifier) { Text(title) }
    }
    if (open) {
        Dialog(onDismissRequest = { open = false }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            DialogBarIcons()
            DataSentScreen(title, entries, policyUrl, onClose = { open = false })
        }
    }
}

/** The icons in the system bars, dark over a light page: the dialog's window has its own. */
@Composable
private fun DialogBarIcons() {
    val view = LocalView.current
    val light = MaterialTheme.colorScheme.background.luminance() > 0.5f
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).run {
            isAppearanceLightStatusBars = light
            isAppearanceLightNavigationBars = light
        }
    }
}

@Composable
private fun DataSentScreen(title: String, entries: Set<DataSent>, policyUrl: String, onClose: () -> Unit) {
    val links = LocalUriHandler.current
    val (operator, others) = entries.sortedBy { it.ordinal }.partition { it.byOperator }
    Scaffold(topBar = { ScreenBar(title, onBack = onClose) }, modifier = Modifier.fillMaxSize()) { padding ->
        LazyColumn(
            Modifier.padding(padding).fillMaxSize().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    localized(
                        "このアプリが端末から送る情報と、受け取る相手、その目的です。名前・メールアドレスと、広告 ID など端末そのものの番号は送りません。運営者のサーバーには、このアプリが作るランダムな ID を使います（アプリを入れ直すと変わります）。どの相手にも、通信のしくみのうえで IP アドレスが伝わります。",
                        "What this app sends from your device, who receives it, and what for. It never sends your name, your email address, or a number of the device itself such as the advertising ID. With the operator's servers it uses a random ID made by this app, which changes if you reinstall it. Every receiver sees your IP address, as any connection shows it.",
                        "以下是本应用从设备发送的信息、接收方及其目的。不发送姓名、电子邮件地址，也不发送广告 ID 等设备本身的编号。与运营者的服务器通信时，使用本应用生成的随机 ID（重新安装应用后会改变）。由于通信机制，各接收方都会获知您的 IP 地址。",
                        "이 앱이 기기에서 보내는 정보와 받는 곳, 그 목적입니다. 이름·이메일 주소와 광고 ID 등 기기 자체의 번호는 보내지 않습니다. 운영자의 서버에는 이 앱이 만드는 임의의 ID를 씁니다(앱을 다시 설치하면 바뀝니다). 통신의 원리상 모든 받는 곳에 IP 주소가 전달됩니다.",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            item { GroupTitle(localized("このアプリの運営者に送るもの", "To this app's operator", "发送给本应用运营者的内容", "이 앱의 운영자에게 보내는 것")) }
            items(operator) { Entry(it, links::openUri) }
            item { GroupTitle(localized("ほかの相手に送るもの", "To others", "发送给其他方的内容", "다른 곳에 보내는 것")) }
            items(others) { Entry(it, links::openUri) }
            item {
                TextButton(onClick = { links.openUri(policyUrl) }, modifier = Modifier.padding(bottom = 24.dp)) {
                    Text(localized("くわしくはプライバシーポリシーへ", "More in the privacy policy (in Japanese)", "详情请见隐私政策（日语）", "자세한 내용은 개인정보 처리방침으로(일본어)"))
                }
            }
        }
    }
}

@Composable
private fun GroupTitle(text: String) {
    Text(
        text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp).semantics { heading() },
    )
}

@Composable
private fun Entry(entry: DataSent, open: (String) -> Unit) {
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(entry.service.text, style = MaterialTheme.typography.titleSmall)
            Line(localized("受け取る相手", "Received by", "接收方", "받는 곳"), entry.receiver.text)
            Line(localized("いつ", "When", "何时", "언제"), entry.whenSent.text)
            Line(localized("送る情報", "What is sent", "发送的信息", "보내는 정보"), entry.sent.text)
            Line(localized("目的", "What for", "目的", "목적"), entry.purpose.text)
            entry.policy?.let { url ->
                TextButton(onClick = { open(url) }) { Text(localized("受け取る相手の説明を開く", "Open the receiver's own page", "打开接收方的说明", "받는 곳의 설명 열기")) }
            }
        }
    }
}

@Composable
private fun Line(label: String, text: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
