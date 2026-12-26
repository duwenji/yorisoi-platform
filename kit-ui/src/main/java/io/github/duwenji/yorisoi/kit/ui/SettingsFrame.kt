package io.github.duwenji.yorisoi.kit.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.duwenji.yorisoi.core.text.localized

/**
 * The settings screen of every yorisoi app: a draft, saved from the top bar. Going back with changes
 * ([hasChanges], asked then) asks first; with [canSave] false they can only be corrected or dropped.
 * [content] is a column of [SettingsSection]s.
 */
@Composable
fun SettingsFrame(canSave: Boolean, hasChanges: () -> Boolean, onSave: () -> Unit, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    var askLeave by rememberSaveable { mutableStateOf(false) }
    fun save() {
        onSave()
        onClose()
    }
    fun leave() {
        if (hasChanges()) askLeave = true else onClose()
    }
    BackHandler(onBack = ::leave)
    if (askLeave) {
        AlertDialog(
            onDismissRequest = { askLeave = false },
            title = { Text(localized("変更を保存しますか", "Save the changes?", "要保存更改吗？", "변경 사항을 저장할까요?")) },
            text = {
                val dropped = localized(
                    "保存しないで戻ると、この画面で変えた内容は元に戻ります。",
                    "Going back without saving undoes what you changed on this screen.",
                    "不保存就返回，在此画面所做的更改将会恢复原状。",
                    "저장하지 않고 돌아가면 이 화면에서 바꾼 내용은 원래대로 돌아갑니다.",
                )
                val invalid = localized(
                    "入力に誤りがあるため、保存できません。",
                    "Something entered is wrong, so it can't be saved. ",
                    "输入有误，无法保存。",
                    "입력에 오류가 있어 저장할 수 없습니다. ",
                )
                Text(if (canSave) dropped else invalid + dropped)
            },
            confirmButton = {
                if (canSave) TextButton(onClick = ::save) { Text(localized("保存して戻る", "Save and go back", "保存并返回", "저장하고 돌아가기")) }
                else TextButton(onClick = { askLeave = false }) { Text(localized("入力を直す", "Correct it", "修改输入", "입력 고치기")) }
            },
            dismissButton = { TextButton(onClick = onClose) { Text(localized("保存しないで戻る", "Go back without saving", "不保存返回", "저장하지 않고 돌아가기")) } },
        )
    }
    Scaffold(
        topBar = {
            ScreenBar(
                localized("設定", "Settings", "设置", "설정"), onBack = ::leave,
                actions = { TextButton(onClick = ::save, enabled = canSave) { Text(localized("保存", "Save", "保存", "저장")) } },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

/** A section of the settings under its title, set off from the one above by a line. */
@Composable
fun SettingsSection(title: String, first: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    if (!first) HorizontalDivider(Modifier.padding(top = 8.dp))
    Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

/** The heading of one setting within a section. */
@Composable
fun SettingsLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp))
}

/** What a setting does, under it. */
@Composable
fun SettingsNote(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** A setting turned on or off by pressing anywhere on its row. */
@Composable
fun SettingsSwitch(title: String, description: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            description?.let { SettingsNote(it) }
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}
