package io.github.duwenji.yorisoi.kit.walk.ui

import io.github.duwenji.yorisoi.core.text.Languages
import io.github.duwenji.yorisoi.kit.walk.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.duwenji.yorisoi.kit.walk.station.AiCost
import io.github.duwenji.yorisoi.kit.ui.ScreenBar
import io.github.duwenji.yorisoi.kit.ui.ANYWHERE_TITLE
import io.github.duwenji.yorisoi.kit.ui.ELSEWHERE_TITLE
import io.github.duwenji.yorisoi.kit.ui.HERE_TITLE
import io.github.duwenji.yorisoi.kit.ui.OUTSIDE_NOTE
import io.github.duwenji.yorisoi.kit.ui.RegionMark
import io.github.duwenji.yorisoi.kit.channel.remote.ChannelArea
import io.github.duwenji.yorisoi.kit.channel.remote.ChannelPlace
import io.github.duwenji.yorisoi.kit.channel.remote.ListedStatus
import io.github.duwenji.yorisoi.kit.channel.remote.ListedView
import io.github.duwenji.yorisoi.kit.channel.remote.ProviderView
import io.github.duwenji.yorisoi.kit.channel.remote.TrialChannel
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val TIME = DateTimeFormatter.ofPattern("M/d HH:mm").withZone(ZoneId.systemDefault())

/** The channel providers and what they deliver (API-CHANNEL-LIST 設定画面のリスト). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelsScreen(viewModel: ChannelsViewModel, onClose: () -> Unit) {
    val providers by viewModel.providers.collectAsStateWithLifecycle()
    val notices by viewModel.notices.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val walking by viewModel.walking.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val developerMode by viewModel.developerMode.collectAsStateWithLifecycle()
    val trials by viewModel.trials.collectAsStateWithLifecycle()
    val pendingUse by viewModel.pendingUse.collectAsStateWithLifecycle()
    val places by viewModel.places.collectAsStateWithLifecycle()
    var adding by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            ScreenBar(stringResource(R.string.ch_title), onBack = onClose)
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
            if (notices.isNotEmpty()) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(R.string.notices), style = MaterialTheme.typography.titleSmall)
                        notices.forEach { Text("${TIME.format(it.at)}  ${it.text}", style = MaterialTheme.typography.bodySmall) }
                        TextButton(onClick = viewModel::dismissNotices) { Text(stringResource(R.string.ch_seen)) }
                    }
                }
            }
            Text(
                stringResource(R.string.ch_lists_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (providers.isEmpty()) {
                Text(stringResource(R.string.ch_no_lists), style = MaterialTheme.typography.bodyMedium)
            }
            providers.forEach { ProviderCard(it, viewModel, enabled = !busy, places) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { adding = true }, enabled = !busy) { Text(stringResource(R.string.ch_add_list)) }
                // Never during a walk (API-CHANNEL-LIST 取得の時期).
                OutlinedButton(onClick = viewModel::refresh, enabled = !busy && !walking && providers.isNotEmpty()) { Text(stringResource(R.string.ch_check_now)) }
            }
            if (developerMode) TrialSection(trials, viewModel, enabled = !busy)
        }
    }
    if (adding) AddProviderDialog(onDismiss = { adding = false }, onAdd = { url, id -> viewModel.addProvider(url, id) { adding = false } })
    pendingUse?.let { CostDialog(it.cost, onUse = viewModel::confirmUse, onCancel = viewModel::cancelUse, outside = it.outside) }
}

/** That a channel doesn't offer the app's language (platform REQ-LANGUAGES D-8・F-23). */
@Composable
internal fun LanguageMark() {
    Text(stringResource(R.string.lang_not_offered), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
}

/** What the channel asks of the AI, before it is used (platform AI-ROLES H-9). */
@Composable
internal fun CostDialog(cost: AiCost, onUse: () -> Unit, onCancel: () -> Unit, outside: Boolean = false) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.ch_use_ask, cost.name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.ch_cost, cost.talk.label, cost.guideLabel, cost.maxCallsPerHour))
                // F-23: a channel without the app's language says so before it is used.
                if (cost.notInAppLanguage) Text(stringResource(R.string.lang_not_offered_note), color = MaterialTheme.colorScheme.error)
                // platform REQ-REGIONAL-CHANNELS F-21: outside its area, said here, and it can still be used.
                if (outside) Text(OUTSIDE_NOTE, color = MaterialTheme.colorScheme.error)
                if (cost.moreThanStandard) {
                    Text(
                        if (cost.operatorAi) stringResource(R.string.ch_cost_more_operator)
                        else stringResource(R.string.ch_cost_more_own),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Text(
                    when {
                        cost.operatorAi -> cost.dailyLimit?.let { stringResource(R.string.ch_operator_limit, it) } ?: stringResource(R.string.ch_operator_limit_unknown)
                        else -> cost.dailyLimit?.let { stringResource(R.string.ch_own_limit, it) } ?: stringResource(R.string.ch_own_no_limit)
                    } + if (cost.operatorAi || cost.dailyLimit != null) stringResource(R.string.ch_at_limit) else "",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = { TextButton(onClick = onUse) { Text(stringResource(R.string.use)) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.dont_use)) } },
    )
}

@Composable
private fun ProviderCard(view: ProviderView, viewModel: ChannelsViewModel, enabled: Boolean, places: Map<String, ChannelPlace>) {
    var confirmRemove by rememberSaveable { mutableStateOf(false) }
    val p = view.record
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(view.name, style = MaterialTheme.typography.titleMedium)
                    if (p.builtIn) Text(stringResource(R.string.ch_builtin), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Text(p.id, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = p.enabled, onCheckedChange = { viewModel.setEnabled(p.id, it) }, enabled = enabled)
            }
            Text(
                buildString {
                    append(p.fetchedAt?.let { stringResource(R.string.ch_checked_at, TIME.format(it)) } ?: stringResource(R.string.ch_not_checked))
                    view.expiresAt?.let { append(stringResource(R.string.ch_list_expires, TIME.format(it))) }
                },
                style = MaterialTheme.typography.bodySmall,
            )
            if (!view.listValid && p.list != null) Text(stringResource(R.string.ch_list_expired), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            p.error?.let { Text(stringResource(R.string.ch_check_failed, it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            // This area's, then anywhere's, then other areas' (platform REQ-REGIONAL-CHANNELS D-14), each in the app's
            // language first (platform REQ-LANGUAGES D-8). The titles only when there is more than one kind.
            val byArea = view.channels.groupBy { (places["${p.id}/${it.channel.id}"] ?: ChannelPlace.ANYWHERE).area }
            ChannelArea.entries.forEach { area ->
                val rows = byArea[area].orEmpty()
                if (rows.isEmpty()) return@forEach
                if (byArea.size > 1) Text(areaTitle(area), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 6.dp))
                rows.sortedBy { !it.channel.offers(Languages.current.tag) }.forEach {
                    ChannelRow(p.id, it, viewModel, enabled, places["${p.id}/${it.channel.id}"] ?: ChannelPlace.ANYWHERE)
                }
            }
            view.gone.forEach { c ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.ch_gone, c.id), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { viewModel.remove(p.id, c.id) }, enabled = enabled) { Text(stringResource(R.string.remove)) }
                }
            }
            // The built-in list can be turned off but not removed (API-CHANNEL-LIST 内蔵のリスト).
            if (!p.builtIn) TextButton(onClick = { confirmRemove = true }, enabled = enabled) { Text(stringResource(R.string.ch_remove_list)) }
        }
    }
    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text(stringResource(R.string.ch_remove_ask)) },
            text = { Text(stringResource(R.string.ch_remove_note)) },
            confirmButton = { TextButton(onClick = { confirmRemove = false; viewModel.removeProvider(p.id) }) { Text(stringResource(R.string.ch_remove)) } },
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun ChannelRow(providerId: String, view: ListedView, viewModel: ChannelsViewModel, enabled: Boolean, place: ChannelPlace) {
    val c = view.channel
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        val tag = Languages.current.tag
        Text(c.name(tag), style = MaterialTheme.typography.bodyLarge)
        RegionMark(place.limited, place.outside)
        if (!c.offers(tag)) LanguageMark()
        Text(stringResource(R.string.ch_row, c.summary(tag), c.publisherName, c.version), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        c.publisherChange?.let { Text(stringResource(R.string.ch_key_moved, it.reason), style = MaterialTheme.typography.bodySmall) }
        // MATERIALS D-59: a large channel says how much it fetches, as it comes on mobile data too.
        if (view.showsSize && view.status == ListedStatus.AVAILABLE) {
            Text(stringResource(R.string.ch_size, ((view.downloadBytes + 999_999) / 1_000_000).toInt()), style = MaterialTheme.typography.bodySmall)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when (view.status) {
                ListedStatus.AVAILABLE -> Button(onClick = { viewModel.use(providerId, c.id) }, enabled = enabled) { Text(stringResource(R.string.ch_take_in)) }
                ListedStatus.INSTALLED -> Text(stringResource(R.string.ch_taken_in), style = MaterialTheme.typography.labelMedium)
                ListedStatus.UPDATE_PENDING -> OutlinedButton(onClick = { viewModel.update(providerId, c.id) }, enabled = enabled) { Text(stringResource(R.string.ch_take_update)) }
                ListedStatus.BLOCKED -> Text(stringResource(R.string.ch_publisher_changed), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                ListedStatus.NEEDS_APP_UPDATE -> Text(stringResource(R.string.ch_needs_update), style = MaterialTheme.typography.bodySmall)
                ListedStatus.UNSUPPORTED -> Text(stringResource(R.string.ch_bad_format), style = MaterialTheme.typography.bodySmall)
            }
            if (view.installed != null) TextButton(onClick = { viewModel.remove(providerId, c.id) }, enabled = enabled) { Text(stringResource(R.string.remove)) }
            if (view.installed != null) viewModel.reportTarget(providerId, c.id)?.let { ReportLink(it, null, stringResource(R.string.ch_report)) }
        }
    }
}

/** The title of the channels of [area] in a list (platform REQ-REGIONAL-CHANNELS D-14). */
internal fun areaTitle(area: ChannelArea): String = when (area) {
    ChannelArea.HERE -> HERE_TITLE
    ChannelArea.ANYWHERE -> ANYWHERE_TITLE
    ChannelArea.ELSEWHERE -> ELSEWHERE_TITLE
}

/** Developer mode: a publisher's own channel before review, from a test ticket's QR code (API-CHANNEL-LIST 試用チケット). */
@Composable
private fun TrialSection(trials: List<TrialChannel>, viewModel: ChannelsViewModel, enabled: Boolean) {
    val context = LocalContext.current
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.ch_trial), style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(R.string.ch_trial_note),
                style = MaterialTheme.typography.bodySmall,
            )
            Button(
                enabled = enabled,
                onClick = {
                    val options = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
                    GmsBarcodeScanning.getClient(context, options).startScan()
                        .addOnSuccessListener { code -> code.rawValue?.let(viewModel::loadTicket) }
                        .addOnFailureListener { viewModel.showMessage(context.getString(R.string.ch_qr_failed, it.message.orEmpty())) }
                },
            ) { Text(stringResource(R.string.ch_qr_load)) }
            trials.forEach { t ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.ch_trial_row, t.name, t.version, TIME.format(t.expiresAt)), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { viewModel.removeTrial(t.provider, t.id) }, enabled = enabled) { Text(stringResource(R.string.remove)) }
                }
            }
        }
    }
}

@Composable
private fun AddProviderDialog(onDismiss: () -> Unit, onAdd: (String, String) -> Unit) {
    var url by rememberSaveable { mutableStateOf("https://") }
    var id by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ch_add)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.ch_add_note),
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(url, { url = it }, label = { Text("URL") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                OutlinedTextField(id, { id = it.trim() }, label = { Text(stringResource(R.string.ch_list_id)) }, singleLine = true)
            }
        },
        confirmButton = { TextButton(onClick = { onAdd(url, id) }, enabled = url.length > 8 && id.isNotEmpty()) { Text(stringResource(R.string.ch_add_do)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
