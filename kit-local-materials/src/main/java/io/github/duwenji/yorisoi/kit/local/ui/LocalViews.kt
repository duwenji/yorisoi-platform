package io.github.duwenji.yorisoi.kit.local.ui

import io.github.duwenji.yorisoi.kit.local.R
import androidx.compose.ui.res.stringResource
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.duwenji.yorisoi.kit.local.NoteTtl
import io.github.duwenji.yorisoi.kit.local.Reading
import io.github.duwenji.yorisoi.kit.local.ReportReason
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// The studio on the apps' screens (platform kit-studio README「画面」). CycleGuide shows them only while stopped.

/** What a line of the studio is, above its text: not the companion's own words (MATERIALS D-38). */
@Composable
fun StudioLabel(reading: Reading) {
    Text(
        when (reading) {
            is Reading.OfNote -> stringResource(R.string.local_note_label)
            is Reading.OfStudio -> stringResource(if (reading.studio.ad) R.string.local_studio_ad_label else R.string.local_studio_label, reading.studio.providerName)
        },
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.tertiary,
    )
}

private val REASONS = listOf(
    ReportReason.DANGER to R.string.report_danger,
    ReportReason.HARASSMENT to R.string.report_harassment,
    ReportReason.AD to R.string.report_ad,
    ReportReason.RIGHTS to R.string.report_rights,
    ReportReason.INAPPROPRIATE to R.string.report_inappropriate,
    ReportReason.OTHER to R.string.report_other,
)

/** What the user can do with a line of the studio: like, report and block a note; open and report a studio. */
@Composable
fun StudioLineActions(reading: Reading, viewModel: LocalViewModel) {
    var reporting by remember { mutableStateOf(false) }
    var blocking by remember { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        when (reading) {
            is Reading.OfNote -> {
                var liked by remember(reading) { mutableStateOf(viewModel.liked(reading)) }
                TextButton(onClick = { viewModel.like(reading); liked = true }, enabled = !liked) { Text(if (liked) stringResource(R.string.local_liked) else stringResource(R.string.local_like)) }
                TextButton(onClick = { blocking = true }) { Text(stringResource(R.string.local_block)) }
            }
            is Reading.OfStudio -> TextButton(onClick = { viewModel.open(reading) }) { Text(if (reading.audio != null) stringResource(R.string.local_listen_audio) else stringResource(R.string.local_opened)) }
        }
        TextButton(onClick = { reporting = true }) { Text(stringResource(R.string.local_report)) }
    }
    if (reporting) {
        var reason by remember { mutableStateOf<ReportReason?>(null) }
        AlertDialog(
            onDismissRequest = { reporting = false },
            title = { Text(stringResource(R.string.local_report_title)) },
            text = {
                Column {
                    REASONS.forEach { (r, label) ->
                        Row(
                            Modifier.fillMaxWidth().selectable(reason == r, role = Role.RadioButton) { reason = r },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = reason == r, onClick = null)
                            Text(stringResource(label), Modifier.padding(start = 8.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { reason?.let { viewModel.report(reading, it) }; reporting = false }, enabled = reason != null) { Text(stringResource(R.string.local_report_send)) }
            },
            dismissButton = { TextButton(onClick = { reporting = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (blocking && reading is Reading.OfNote) {
        AlertDialog(
            onDismissRequest = { blocking = false },
            title = { Text(stringResource(R.string.local_block_ask)) },
            text = { Text(stringResource(R.string.local_block_note)) },
            confirmButton = { TextButton(onClick = { viewModel.block(reading); blocking = false }) { Text(stringResource(R.string.local_block_do)) } },
            dismissButton = { TextButton(onClick = { blocking = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** The button that places a note, during a walk or ride, where the device can write speech out (REQ-NOTES F-1, F-2). */
@Composable
fun NoteMicButton(viewModel: LocalViewModel, modifier: Modifier = Modifier) {
    if (!viewModel.canPlace) return
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) viewModel.startNote() }
    SmallFloatingActionButton(
        onClick = {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) viewModel.startNote()
            else ask.launch(Manifest.permission.RECORD_AUDIO)
        },
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.primary,
        modifier = modifier,
    ) {
        Icon(Icons.Filled.Mic, contentDescription = stringResource(R.string.local_place))
    }
}

/** The dialogs of placing a note: the terms, listening, and checking what was heard (sent after 3 s untouched). */
@Composable
fun NoteFlow(viewModel: LocalViewModel) {
    val step by viewModel.step.collectAsStateWithLifecycle()
    val uri = LocalUriHandler.current
    when (val s = step) {
        NoteStep.Idle -> Unit
        is NoteStep.Terms -> AlertDialog(
            onDismissRequest = viewModel::cancelNote,
            title = { Text(stringResource(R.string.local_terms)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.local_terms_note))
                    TextButton(onClick = { uri.openUri(s.terms.url) }) { Text(stringResource(R.string.local_terms_read, s.terms.version)) }
                }
            },
            confirmButton = { TextButton(onClick = { viewModel.acceptTerms(s.terms) }) { Text(stringResource(R.string.local_terms_agree)) } },
            dismissButton = { TextButton(onClick = viewModel::cancelNote) { Text(stringResource(R.string.cancel)) } },
        )
        NoteStep.Listening -> AlertDialog(
            onDismissRequest = viewModel::cancelNote,
            title = { Text(stringResource(R.string.local_speak_now)) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                    Text(stringResource(R.string.local_speak_note))
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = viewModel::cancelNote) { Text(stringResource(R.string.cancel)) } },
        )
        is NoteStep.Confirm -> ConfirmNote(s, viewModel)
        NoteStep.Sending -> AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.local_checking)) },
            text = { CircularProgressIndicator(Modifier.size(24.dp)) },
            confirmButton = {},
        )
    }
}

@Composable
private fun ConfirmNote(step: NoteStep.Confirm, viewModel: LocalViewModel) {
    var text by remember(step) { mutableStateOf(step.text) }
    var ttl by remember(step) { mutableStateOf(NoteTtl.DAY) }
    var withSpot by remember(step) { mutableStateOf(step.spotName != null) }
    var touched by remember(step) { mutableStateOf(false) }
    var left by remember(step) { mutableIntStateOf(3) }
    val send = { viewModel.send(text, step.spotName?.takeIf { withSpot }, ttl) }
    LaunchedEffect(step, touched) {
        if (touched) return@LaunchedEffect
        while (left > 0) {
            delay(1000)
            left--
        }
        send()
    }
    AlertDialog(
        onDismissRequest = viewModel::cancelNote,
        title = { Text(stringResource(R.string.local_place_this)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { touched = true; text = it.replace("\n", " ").take(60) },
                    supportingText = { Text("${text.length}/60") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(NoteTtl.HOUR to stringResource(R.string.ttl_hour), NoteTtl.DAY to stringResource(R.string.ttl_day), NoteTtl.WEEK to stringResource(R.string.ttl_week)).forEach { (t, label) ->
                        FilterChip(selected = ttl == t, onClick = { touched = true; ttl = t }, label = { Text(label) })
                    }
                }
                step.spotName?.let { name ->
                    Row(
                        Modifier.fillMaxWidth().toggleable(withSpot, role = Role.Switch) { touched = true; withSpot = it },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.local_name_spot, name), Modifier.weight(1f))
                        Switch(checked = withSpot, onCheckedChange = null)
                    }
                }
                if (!touched) Text(stringResource(R.string.local_placing_in, left), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = { send() }, enabled = text.isNotBlank()) { Text(stringResource(R.string.local_place_do)) } },
        dismissButton = { TextButton(onClick = viewModel::cancelNote) { Text(stringResource(R.string.cancel)) } },
    )
}

/**
 * The studio's part of the settings (REQ-STUDIO D-12): whether shops' and places' announcements are
 * read out. Applied at once, not with the screen's save.
 */
@Composable
fun StudioSettingsPart(viewModel: LocalViewModel) {
    if (!viewModel.available) {
        Text(stringResource(R.string.local_no_relay), style = MaterialTheme.typography.bodySmall)
        return
    }
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    Text(
        stringResource(R.string.studio_note),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    ListenSwitch(
        stringResource(R.string.studio_listen), stringResource(R.string.studio_listen_note), settings.listenStudios, viewModel::setListenStudios,
        stringResource(R.string.studio_terms),
        stringResource(R.string.studio_terms_note),
    )
}

/**
 * The notes' part of the settings (REQ-NOTES D-12, F-5, F-23): whether notes are read out, the
 * user's own notes and blocks. Applied at once, not with the screen's save.
 */
@Composable
fun NotesSettingsPart(viewModel: LocalViewModel) {
    if (!viewModel.available) {
        Text(stringResource(R.string.local_no_relay), style = MaterialTheme.typography.bodySmall)
        return
    }
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val mine by viewModel.mine.collectAsStateWithLifecycle()
    val blocks by viewModel.blocks.collectAsStateWithLifecycle()
    val uri = LocalUriHandler.current
    Text(
        stringResource(R.string.notes_note),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    ListenSwitch(
        stringResource(R.string.notes_listen), stringResource(R.string.notes_listen_note), settings.listenNotes, viewModel::setListenNotes,
        stringResource(R.string.notes_terms),
        stringResource(R.string.notes_terms_note),
    )

    val format = remember { SimpleDateFormat("M/d H:mm", Locale.JAPAN) }
    Text(stringResource(R.string.notes_mine), style = MaterialTheme.typography.labelLarge)
    if (mine == null) {
        TextButton(onClick = { viewModel.loadMine() }) { Text(stringResource(R.string.notes_mine_show)) }
    } else {
        val (notes, left) = mine!!
        Text(stringResource(R.string.notes_left_today, left), style = MaterialTheme.typography.bodySmall)
        if (notes.isEmpty()) Text(stringResource(R.string.notes_none), style = MaterialTheme.typography.bodySmall)
        notes.forEach { n ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(n.text, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        listOfNotNull(
                            stringResource(R.string.notes_until, format.format(Date.from(n.expiresAt))),
                            if (n.state == "hidden") stringResource(R.string.notes_hidden) else null,
                            n.heard?.let { stringResource(R.string.notes_heard_at_least, it.atLeast) } ?: stringResource(R.string.notes_heard_few),
                            n.likes?.let { stringResource(R.string.notes_likes_at_least, it.atLeast) } ?: stringResource(R.string.notes_likes_few),
                        ).joinToString(stringResource(R.string.sep)),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = { viewModel.deleteNote(n.id) }) { Text(stringResource(R.string.delete)) }
            }
        }
    }
    Text(stringResource(R.string.blocked), style = MaterialTheme.typography.labelLarge)
    if (blocks == null) {
        TextButton(onClick = { viewModel.loadBlocks() }) { Text(stringResource(R.string.blocked_show)) }
    } else {
        if (blocks!!.isEmpty()) Text(stringResource(R.string.blocked_none), style = MaterialTheme.typography.bodySmall)
        blocks!!.forEach { (block, label) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label?.let { stringResource(R.string.blocked_one, it) } ?: stringResource(R.string.blocked), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { viewModel.unblock(block.id) }) { Text(stringResource(R.string.unblock)) }
            }
        }
    }
    TextButton(onClick = { uri.openUri(LocalViewModel.TERMS_URL) }) { Text(stringResource(R.string.local_terms)) }
}

/**
 * A switch for listening to one kind. Turning it on first says what will be read out (REQ-STUDIO
 * and REQ-NOTES D-12): each time, as each kind has its own words.
 */
@Composable
private fun ListenSwitch(title: String, description: String, checked: Boolean, set: (Boolean) -> Unit, explainTitle: String, explainText: String) {
    var explaining by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = { on -> if (on) explaining = true else set(false) }),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
    if (explaining) {
        AlertDialog(
            onDismissRequest = { explaining = false },
            title = { Text(explainTitle) },
            text = { Text(explainText) },
            confirmButton = { TextButton(onClick = { set(true); explaining = false }) { Text(stringResource(R.string.listen)) } },
            dismissButton = { TextButton(onClick = { explaining = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
