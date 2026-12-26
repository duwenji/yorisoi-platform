package io.github.duwenji.yorisoi.kit.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import io.github.duwenji.yorisoi.core.text.localized

/**
 * What to choose before setting off, over the main screen, with one button to start. [choices] holds at most two
 * [ChoiceRow]s in view and the rest behind a [MoreRow]; it opens as chosen the last time, so pressing twice sets off.
 * [error] says why the start failed. Going back or pulling the sheet down closes it ([onClose]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BeforeSheet(startLabel: String, icon: ImageVector, onStart: () -> Unit, onClose: () -> Unit, error: String? = null, choices: LazyListScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.imePadding()) {
            Text(
                localized("出発の前に", "Before you set off", "出发之前", "출발하기 전에"),
                style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 20.dp),
            )
            LazyColumn(Modifier.weight(1f, fill = false), contentPadding = PaddingValues(vertical = 12.dp), content = choices)
            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 8.dp))
            }
            SheetActions(startLabel, icon, onClick = onStart)
        }
    }
}

/** One thing to choose, a tap each; [note] says what the choice does. */
@Composable
fun <T> ChoiceRow(title: String, options: List<T>, selected: T, onSelect: (T) -> Unit, label: @Composable (T) -> String, note: String? = null) {
    Column(Modifier.padding(bottom = 8.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { option -> FilterChip(selected = option == selected, onClick = { onSelect(option) }, label = { Text(label(option)) }) }
        }
        note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp)) }
    }
}

/** Opens what is seldom chosen; [chosen] says what is, so nothing kept from the last time goes unseen while closed. */
@Composable
fun MoreRow(label: String, open: Boolean, onClick: () -> Unit, chosen: String? = null) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            chosen?.takeIf { !open && it.isNotEmpty() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    }
}
