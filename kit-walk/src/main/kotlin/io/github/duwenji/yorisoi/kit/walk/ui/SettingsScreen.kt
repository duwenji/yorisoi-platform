package io.github.duwenji.yorisoi.kit.walk.ui

import androidx.annotation.StringRes
import io.github.duwenji.yorisoi.core.format.NarratorStyle
import io.github.duwenji.yorisoi.kit.llm.AiConnection
import io.github.duwenji.yorisoi.kit.walk.R
import androidx.compose.ui.res.stringResource
import io.github.duwenji.yorisoi.kit.ui.LanguageChoice
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.duwenji.yorisoi.kit.billing.PlusState
import io.github.duwenji.yorisoi.kit.llm.RelayPlan
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.duwenji.yorisoi.kit.ui.ScreenBar
import io.github.duwenji.yorisoi.kit.llm.Provider
import io.github.duwenji.yorisoi.kit.geo.map.MapStyle
import io.github.duwenji.yorisoi.kit.llm.AiRoute
import io.github.duwenji.yorisoi.kit.walk.settings.GuideSettings
import io.github.duwenji.yorisoi.kit.walk.settings.TalkLevel
import io.github.duwenji.yorisoi.kit.walk.settings.Threshold
import io.github.duwenji.yorisoi.kit.walk.settings.Thresholds
import io.github.duwenji.yorisoi.kit.channel.Station
import io.github.duwenji.yorisoi.kit.walk.station.StationLabels
import io.github.duwenji.yorisoi.core.format.GuideLength
import io.github.duwenji.yorisoi.core.format.SoundChoice
import io.github.duwenji.yorisoi.core.format.SpotKind
import io.github.duwenji.yorisoi.core.format.TalkEventKind
import kotlin.math.roundToInt
import io.github.duwenji.yorisoi.kit.songs.SongShelf
import io.github.duwenji.yorisoi.kit.local.ui.StudioSettingsPart
import io.github.duwenji.yorisoi.kit.local.ui.NotesSettingsPart

/**
 * The app's settings, edited as a draft and saved from the top bar. Leaving with changes asks first.
 * Sections: the AI, the channel, the safety and amenity remarks, screen and sound, the map, what stays
 * on the device, and the app itself.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: SettingsViewModel, onClose: () -> Unit, onOpenChannels: () -> Unit) {
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    LaunchedEffect(draft.aiRoute) { if (draft.aiRoute == AiRoute.OPERATOR) viewModel.refreshQuota() }

    val thresholdsValid = draft.thresholds.values.all { (t, v) -> t.isValid(v) }
    val conflicts = draft.thresholds.conflicts()
    val canSave = thresholdsValid && conflicts.isEmpty()
    fun save() {
        viewModel.save()
        onClose()
    }

    var askLeave by rememberSaveable { mutableStateOf(false) }
    fun leave() {
        if (viewModel.hasChanges()) askLeave = true else onClose()
    }
    BackHandler(onBack = ::leave)
    if (askLeave) {
        AlertDialog(
            onDismissRequest = { askLeave = false },
            title = { Text(stringResource(R.string.set_save_ask)) },
            text = {
                Text(
                    if (canSave) stringResource(R.string.set_leave_note)
                    else stringResource(R.string.set_leave_invalid),
                )
            },
            confirmButton = {
                if (canSave) TextButton(onClick = ::save) { Text(stringResource(R.string.set_save_back)) }
                else TextButton(onClick = { askLeave = false }) { Text(stringResource(R.string.set_fix_input)) }
            },
            dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.set_back_unsaved)) } },
        )
    }

    Scaffold(
        topBar = {
            ScreenBar(
                stringResource(R.string.settings), onBack = ::leave,
                actions = { TextButton(onClick = ::save, enabled = canSave) { Text(stringResource(R.string.save)) } },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val station = viewModel.draftStation(draft)
            LanguageSection(viewModel)
            AiSection(draft, viewModel)
            ChannelSection(station, draft.narratorStyle, viewModel, onOpenChannels)
            RemarksSection(draft.thresholds, thresholdsValid, conflicts, viewModel)
            ScreenAndSoundSection(draft, station, viewModel)
            MapSection(draft, viewModel)
            DeviceDataSection(draft, viewModel)
            Section(stringResource(R.string.set_studio)) { StudioSettingsPart(viewModel()) }
            Section(stringResource(R.string.set_notes)) { NotesSettingsPart(viewModel()) }
            AboutSection(viewModel)
        }
    }
}

/**
 * The app's language (platform REQ-LANGUAGES F-2・F-3), first so it is found in a language one can't read; saved
 * at once, and the screens come back in it.
 */
@Composable
private fun LanguageSection(viewModel: SettingsViewModel) {
    val activity = LocalActivity.current
    Section(stringResource(R.string.settings_language), first = true) {
        LanguageChoice(viewModel.chosenLanguage, onChoose = { chosen ->
            if (chosen != viewModel.chosenLanguage) {
                viewModel.chooseLanguage(chosen)
                activity?.recreate()
            }
        })
    }
}

/** Which AI is used and how to reach it, what is sent to it, and a test of the connection. */
@Composable
private fun AiSection(draft: GuideSettings, viewModel: SettingsViewModel) {
    val test by viewModel.test.collectAsStateWithLifecycle()
    Section("AI") {
        Note(stringResource(AI_MAY_BE_WRONG))
        AiRouteChoice(draft.aiRoute, viewModel)
        if (draft.aiRoute == AiRoute.OPERATOR) PlusPlanPart(viewModel)
        if (draft.aiRoute == AiRoute.OWN_KEY) OwnKeySettings(draft, viewModel)
        OutlinedButton(onClick = viewModel::runTest, enabled = test != TestState.Running) { Text(stringResource(R.string.set_test)) }
        TestResult(test)
        SwitchRow(
            stringResource(R.string.set_share_location),
            stringResource(R.string.set_share_location_note),
            draft.shareLocationWithAi, viewModel::setShareLocationWithAi,
        )
        Note(
            if (draft.aiRoute == AiRoute.OPERATOR) {
                stringResource(R.string.set_relay_note)
            } else {
                stringResource(R.string.set_own_key_note)
            },
        )
    }
}

/**
 * How the AI is reached (platform API-AI-RELAY R-1, R-11): the operator's AI or the user's own key.
 * A build without a relay shows nothing: only the own key, as before.
 */
@Composable
private fun AiRouteChoice(route: AiRoute, viewModel: SettingsViewModel) {
    if (!viewModel.operatorAiAvailable) return
    val quota by viewModel.relayQuota.collectAsStateWithLifecycle()
    Column(Modifier.selectableGroup()) {
        RouteOption(
            selected = route == AiRoute.OPERATOR,
            title = AiConnection.operatorAiName + stringResource(R.string.set_no_setup),
            detail = listOfNotNull(
                stringResource(R.string.set_operator_note),
                quota?.let { stringResource(R.string.set_operator_left, it.remaining, it.limit) },
                stringResource(R.string.set_operator_used_up),
            ).joinToString(stringResource(R.string.sentence_sep)),
            onClick = { viewModel.selectRoute(AiRoute.OPERATOR) },
        )
        RouteOption(
            selected = route == AiRoute.OWN_KEY,
            title = stringResource(R.string.set_own_key),
            detail = stringResource(R.string.set_own_key_detail),
            onClick = { viewModel.selectRoute(AiRoute.OWN_KEY) },
        )
    }
}

/**
 * たっぷりプラン (platform API-AI-RELAY R-15〜R-21): bought on Google Play, checked by the relay, and shown
 * as the relay counts it (`quota.plan`). Nothing shows while Google Play has no offer.
 */
@Composable
private fun PlusPlanPart(viewModel: SettingsViewModel) {
    val quota by viewModel.relayQuota.collectAsStateWithLifecycle()
    val offers by viewModel.plusOffers.collectAsStateWithLifecycle()
    val state by viewModel.plusState.collectAsStateWithLifecycle()
    val uri = LocalUriHandler.current
    val activity = LocalActivity.current
    val active = quota?.plan == RelayPlan.PLUS
    if (!active && offers.isEmpty()) return
    Label(stringResource(R.string.plus_plan))
    if (active) {
        Note(stringResource(R.string.plus_active, quota?.limit ?: 0))
        TextButton(onClick = { uri.openUri(viewModel.plusManageUrl()) }) { Text(stringResource(R.string.plus_manage)) }
        return
    }
    Note(
        stringResource(R.string.plus_offer, quota?.limit ?: 0),
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        offers.forEach { offer ->
            OutlinedButton(
                onClick = { activity?.let { viewModel.buyPlus(it, offer) } },
                enabled = state != PlusState.Checking,
            ) { Text(if (offer.basePlanId == "yearly") stringResource(R.string.plus_yearly, offer.price) else stringResource(R.string.plus_monthly, offer.price)) }
        }
    }
    when (val s = state) {
        PlusState.Checking -> Note(stringResource(R.string.plus_checking))
        is PlusState.Failed -> Note(s.message)
        else -> {}
    }
}

@Composable
private fun RouteOption(selected: Boolean, title: String, detail: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** The service, key, model and daily limit for the user's own key (platform AI-ROLES H-9). */
@Composable
private fun OwnKeySettings(draft: GuideSettings, viewModel: SettingsViewModel) {
    val provider = draft.provider
    Label(stringResource(R.string.set_ai_service))
    Column(Modifier.selectableGroup()) {
        Provider.entries.forEach { p ->
            Row(
                Modifier.fillMaxWidth()
                    .selectable(p == provider, role = Role.RadioButton) { viewModel.selectProvider(p) }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = p == provider, onClick = null)
                Spacer(Modifier.width(12.dp))
                Text(p.label, modifier = Modifier.weight(1f))
                if (draft.apiKey(p).isNotBlank()) {
                    Text(stringResource(R.string.set_key_saved), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }

    Label(stringResource(R.string.set_api_key))
    ApiKeyField(value = draft.apiKey(), onValueChange = viewModel::setApiKey)
    if (provider.keyPageUrl.isNotEmpty()) {
        val uriHandler = LocalUriHandler.current
        TextButton(onClick = { uriHandler.openUri(provider.keyPageUrl) }) { Text(stringResource(R.string.set_get_key, provider.label)) }
    }

    if (provider == Provider.CUSTOM) {
        Label(stringResource(R.string.set_base_url))
        OutlinedTextField(
            value = draft.customBaseUrl,
            onValueChange = viewModel::setCustomBaseUrl,
            placeholder = { Text("https://example.com/v1") },
            supportingText = { Text(stringResource(R.string.set_base_url_note)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
        )
    }

    Label(stringResource(R.string.set_model))
    if (provider == Provider.CLAUDE) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Provider.CLAUDE_MODELS.forEach { m ->
                FilterChip(selected = draft.model() == m, onClick = { viewModel.setModel(m) }, label = { Text(m) })
            }
        }
    } else {
        OutlinedTextField(
            value = draft.models[provider].orEmpty(),
            onValueChange = viewModel::setModel,
            placeholder = { Text(provider.defaultModel.ifEmpty { stringResource(R.string.set_model_name) }) },
            supportingText = if (provider.defaultModel.isNotEmpty()) {
                { Text(stringResource(R.string.set_model_default, provider.defaultModel)) }
            } else null,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    // The preparer may run on a faster or a smarter model than the talk (platform AGENT A-46).
    Label(stringResource(R.string.set_agent_model))
    if (provider == Provider.CLAUDE) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = draft.agentModel.isBlank(), onClick = { viewModel.setAgentModel("") }, label = { Text(stringResource(R.string.set_agent_same)) })
            Provider.CLAUDE_MODELS.forEach { m ->
                FilterChip(selected = draft.agentModel == m, onClick = { viewModel.setAgentModel(m) }, label = { Text(m) })
            }
        }
    } else {
        OutlinedTextField(
            value = draft.agentModel,
            onValueChange = viewModel::setAgentModel,
            placeholder = { Text(stringResource(R.string.set_agent_blank)) },
            supportingText = { Text(stringResource(R.string.set_agent_note)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    Label(stringResource(R.string.set_daily_limit))
    val callsToday by viewModel.aiCallsToday.collectAsStateWithLifecycle()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GuideSettings.DAILY_AI_LIMITS.forEach { limit ->
            FilterChip(
                selected = draft.dailyAiLimit == limit,
                onClick = { viewModel.setDailyAiLimit(limit) },
                label = { Text(limit?.let { stringResource(R.string.times, it) } ?: stringResource(R.string.set_no_limit)) },
            )
        }
    }
    Note(
        stringResource(R.string.set_used_today, callsToday),
    )
}

@Composable
private fun TestResult(test: TestState) {
    when (test) {
        TestState.Idle -> Unit
        TestState.Running -> Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.set_testing))
        }
        is TestState.Success -> Text(stringResource(R.string.set_test_ok, test.reply), color = MaterialTheme.colorScheme.primary)
        is TestState.Failed -> Text(test.message, color = MaterialTheme.colorScheme.error)
    }
}

/** The channel in use and, for a built-in one, the user's changes to it (docs/design/channels.md「散策者のカスタマイズ」). */
@Composable
private fun ChannelSection(station: Station, style: NarratorStyle, viewModel: SettingsViewModel, onOpenChannels: () -> Unit) {
    val stations by viewModel.stations.collectAsStateWithLifecycle()
    val developerMode by viewModel.developerMode.collectAsStateWithLifecycle()
    Section(stringResource(R.string.channel)) {
        Note(
            stringResource(R.string.set_channel_note),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            stations.forEach { s ->
                FilterChip(selected = station.id == s.id, onClick = { viewModel.selectStation(s.id) }, label = { Text(s.displayName) })
            }
        }
        Note(station.description)
        station.source?.let { source ->
            Note(stringResource(R.string.set_channel_publisher, source.publisherName, source.providerName))
        }
        // The lists for everyone (the built-in one first); test tickets only in developer mode (API-CHANNEL-LIST 設定画面のリスト).
        OutlinedButton(onClick = onOpenChannels) {
            Text(stringResource(if (developerMode) R.string.set_channel_lists else R.string.set_channel_lists_plain))
        }
        NarratorStyleSettings(style, station, viewModel)
        // A third party's channel is as its publisher made it (CHANNELS): nothing to adjust here.
        if (station.isBuiltIn) StationSettings(station, viewModel)
    }
}

/**
 * The narrator's style (platform REQ-NARRATOR-STYLE F-5〜F-7): the user's, for every channel; one the channel
 * in use doesn't allow can still be chosen, and is used on a channel that does.
 */
@Composable
private fun NarratorStyleSettings(chosen: NarratorStyle, station: Station, viewModel: SettingsViewModel) {
    Label(stringResource(R.string.set_narrator_style))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NarratorStyle.entries.forEach { s ->
            FilterChip(selected = chosen == s, onClick = { viewModel.setNarratorStyle(s) }, label = { Text(stringResource(styleLabel(s))) })
        }
    }
    Note(stringResource(styleNote(chosen)))
    if (!station.manifest.allows(chosen)) Note(stringResource(R.string.set_narrator_style_unavailable))
    // The styles this channel allows, when not all (F-7).
    station.manifest.narratorStyles?.let { allowed ->
        val names = NarratorStyle.entries.filter { it in allowed }.map { stringResource(styleLabel(it)) }
        Note(if (names.isEmpty()) stringResource(R.string.set_narrator_styles_none) else stringResource(R.string.set_narrator_styles_of_channel, names.joinToString(" / ")))
    }
}

@StringRes
private fun styleLabel(style: NarratorStyle): Int = when (style) {
    NarratorStyle.DEFAULT -> R.string.style_default
    NarratorStyle.HUMOR -> R.string.style_humor
    NarratorStyle.SCHOLAR -> R.string.style_scholar
    NarratorStyle.GENTLE -> R.string.style_gentle
}

/** A line on what [style] does, with a short example (F-5). */
@StringRes
private fun styleNote(style: NarratorStyle): Int = when (style) {
    NarratorStyle.DEFAULT -> R.string.style_default_note
    NarratorStyle.HUMOR -> R.string.style_humor_note
    NarratorStyle.SCHOLAR -> R.string.style_scholar_note
    NarratorStyle.GENTLE -> R.string.style_gentle_note
}

/** The chosen built-in channel's own settings, saved per channel. Its voice and topics can't be changed. */
@Composable
private fun StationSettings(station: Station, viewModel: SettingsViewModel) {
    Label(stringResource(R.string.set_talk_level, station.name))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TalkLevel.entries.forEach { level ->
            FilterChip(selected = station.talkLevel == level.level, onClick = { viewModel.setTalkLevel(level) }, label = { Text(level.label) })
        }
    }
    Note(stringResource(R.string.set_talk_level_note))

    Label(stringResource(R.string.set_talk_events))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TalkEventKind.entries.forEach { kind ->
            FilterChip(
                selected = station.talksOn(kind),
                onClick = { viewModel.setEvent(kind, !station.talksOn(kind)) },
                label = { Text(StationLabels.of(kind)) },
            )
        }
    }

    Label(stringResource(R.string.set_guide_length))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GuideLength.entries.forEach { length ->
            FilterChip(
                selected = station.guideLength == length,
                onClick = { viewModel.setGuideLength(length) },
                label = { Text(StationLabels.of(length)) },
            )
        }
    }

    Label(stringResource(R.string.set_prefer))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SpotKind.entries.forEach { kind ->
            val on = kind in station.prefer
            FilterChip(selected = on, onClick = { viewModel.setPrefer(kind, !on) }, label = { Text(kind.label.text) })
        }
    }
    Note(
        stringResource(R.string.set_prefer_note),
    )

    SwitchRow(
        stringResource(R.string.set_mood_tone), stringResource(R.string.set_mood_tone_note),
        station.moodTone, viewModel::setMoodTone,
    )

    TextButton(onClick = viewModel::resetStation, enabled = !station.overrides.isEmpty) {
        Text(stringResource(R.string.set_channel_reset, station.name))
    }
}

/** When the weather, sunset and amenity remarks come, which no channel can turn off. */
@Composable
private fun RemarksSection(thresholds: Thresholds, valid: Boolean, conflicts: List<String>, viewModel: SettingsViewModel) {
    Section(stringResource(R.string.set_remarks)) {
        Note(
            stringResource(R.string.set_remarks_note),
        )
        ThresholdFields(thresholds, onChange = viewModel::setThreshold)
        if (!valid) Text(stringResource(R.string.set_out_of_range), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        conflicts.forEach { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        TextButton(onClick = viewModel::resetThresholds, enabled = thresholds.values.isNotEmpty()) {
            Text(stringResource(R.string.set_defaults))
        }
    }
}

/** One number field per [Threshold], under its group's heading. */
@Composable
private fun ThresholdFields(thresholds: Thresholds, onChange: (Threshold, Int?) -> Unit) {
    Threshold.entries.groupBy { it.group }.forEach { (group, items) ->
        Label(group)
        items.forEach { t ->
            val value = thresholds.values[t] ?: t.default
            val valid = t.isValid(value)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(t.label, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        stringResource(R.string.set_default_value, t.default, t.unit, t.min, t.max),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (valid) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                    )
                }
                Spacer(Modifier.width(12.dp))
                ThresholdField(t, value, valid, onChange = { onChange(t, it) })
            }
        }
    }
}

@Composable
private fun ThresholdField(t: Threshold, value: Int, valid: Boolean, onChange: (Int?) -> Unit) {
    fun textOf(v: Int) = if (v == SettingsViewModel.INVALID) "" else v.toString()
    // The field keeps its own text: rewriting "08" to "8" under the cursor made it jump.
    var text by remember(t) { mutableStateOf(textOf(value)) }
    // Follow changes from outside the field (reset to defaults), not the field's own edits.
    LaunchedEffect(value) {
        if ((text.toIntOrNull() ?: SettingsViewModel.INVALID) != value) text = textOf(value)
    }
    OutlinedTextField(
        value = text,
        onValueChange = { input ->
            text = input.filter(Char::isDigit).take(4)
            onChange(text.toIntOrNull())
        },
        suffix = { Text(t.unit) },
        isError = !valid,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.width(120.dp),
    )
}

/** The screen's mood, the background sound (its kind is the built-in channel's), and spot photos. */
@Composable
private fun ScreenAndSoundSection(draft: GuideSettings, station: Station, viewModel: SettingsViewModel) {
    Section(stringResource(R.string.set_screen_sound)) {
        SwitchRow(
            stringResource(R.string.set_mood_screen), stringResource(R.string.set_mood_screen_note),
            draft.moodEnabled, viewModel::setMoodEnabled,
        )
        SwitchRow(
            stringResource(R.string.set_ambient),
            stringResource(R.string.set_ambient_note),
            draft.ambientEnabled, viewModel::setAmbientEnabled,
        )
        SwitchRow(
            stringResource(R.string.set_research),
            stringResource(R.string.set_research_note),
            draft.researchTalk, viewModel::setResearchTalk,
        )
        if (draft.researchTalk) {
            SwitchRow(
                stringResource(R.string.set_research_web),
                stringResource(R.string.set_research_web_note),
                draft.researchWeb, viewModel::setResearchWeb,
            )
        }
        SwitchRow(
            stringResource(R.string.set_regional),
            stringResource(R.string.set_regional_note),
            draft.regionalNotices, viewModel::setRegionalNotices,
        )
        SwitchRow(
            stringResource(R.string.set_songs),
            stringResource(R.string.set_songs_note),
            draft.playSongs, viewModel::setPlaySongs,
        )
        val songsKept by viewModel.songsKept.collectAsStateWithLifecycle()
        if (draft.playSongs) {
            Note(SongShelf.line(songsKept, draft.songsMobileData))
            SwitchRow(
                stringResource(R.string.set_songs_mobile),
                stringResource(R.string.set_songs_mobile_note),
                draft.songsMobileData, viewModel::setSongsMobileData,
            )
            SwitchRow(
                stringResource(R.string.set_songs_pause),
                stringResource(R.string.set_songs_pause_note),
                draft.songsPauseOthers, viewModel::setSongsPauseOthers,
            )
        }
        if (draft.ambientEnabled) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.set_volume), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(48.dp))
                Slider(
                    value = draft.ambientVolume.toFloat(),
                    onValueChange = { viewModel.setAmbientVolume(it.roundToInt()) },
                    valueRange = 0f..100f,
                    modifier = Modifier.weight(1f),
                )
                Text("${draft.ambientVolume}%", modifier = Modifier.width(48.dp), textAlign = TextAlign.End)
            }
            SwitchRow(
                stringResource(R.string.set_earphones_only), stringResource(R.string.set_earphones_only_note),
                draft.ambientEarphonesOnly, viewModel::setAmbientEarphonesOnly,
            )
            if (station.isBuiltIn) {
                Label(stringResource(R.string.set_ambient_kind, station.name))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SoundChoice.entries.forEach { sound ->
                        FilterChip(
                            selected = station.sound == sound,
                            onClick = { viewModel.setSound(sound) },
                            label = { Text(StationLabels.of(sound)) },
                        )
                    }
                }
                Note(stringResource(R.string.set_ambient_kind_note))
            }
            Text(
                stringResource(R.string.set_ambient_safety),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        SwitchRow(
            stringResource(R.string.set_photos), stringResource(R.string.set_photos_note),
            draft.spotPhotos, viewModel::setSpotPhotos,
        )
        if (draft.spotPhotos) {
            SwitchRow(
                stringResource(R.string.set_photos_mobile), stringResource(R.string.set_photos_mobile_note),
                draft.photosOnMobileData, viewModel::setPhotosOnMobileData,
            )
        }
    }
}

@Composable
private fun MapSection(draft: GuideSettings, viewModel: SettingsViewModel) {
    Section(stringResource(R.string.set_map)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MapStyle.entries.forEach { style ->
                FilterChip(selected = draft.mapStyle == style, onClick = { viewModel.setMapStyle(style) }, label = { Text(style.label) })
            }
        }
        Note(draft.mapStyle.description)
        if (draft.mapStyle == MapStyle.OSM_STANDARD) {
            Note(
                stringResource(R.string.set_osm_note) +
                    stringResource(R.string.set_osm_no_offline),
            )
        }
        if (draft.mapStyle.needsGoogleKey) {
            Label(stringResource(R.string.set_google_key))
            ApiKeyField(value = draft.googleMapsApiKey, onValueChange = viewModel::setGoogleMapsApiKey)
            Note(
                stringResource(R.string.set_google_key_note),
            )
            val uriHandler = LocalUriHandler.current
            TextButton(onClick = { uriHandler.openUri(MAP_TILES_API_URL) }) { Text(stringResource(R.string.set_google_enable)) }
            if (draft.googleMapsApiKey.isBlank()) {
                Text(
                    stringResource(R.string.set_google_key_missing),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        Note(stringResource(R.string.set_route_note))
    }
}

private const val MAP_TILES_API_URL = "https://console.cloud.google.com/apis/library/tile.googleapis.com"

/** What the app keeps on the device: the spot searches (kit-geo SpotCache) and the walks. */
@Composable
private fun DeviceDataSection(draft: GuideSettings, viewModel: SettingsViewModel) {
    Section(stringResource(R.string.set_device_data)) {
        SwitchRow(
            stringResource(R.string.set_spot_cache),
            stringResource(R.string.set_spot_cache_note) +
                stringResource(R.string.set_spot_cache_note2),
            draft.spotCacheEnabled, viewModel::setSpotCacheEnabled,
        )
        if (draft.spotCacheEnabled) {
            Label(stringResource(R.string.set_spot_cache_days))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GuideSettings.SPOT_CACHE_FRESH_DAYS.forEach { days ->
                    FilterChip(
                        selected = draft.spotCacheFreshDays == days,
                        onClick = { viewModel.setSpotCacheFreshDays(days) },
                        label = { Text(stringResource(R.string.days, days)) },
                    )
                }
            }
            Note(stringResource(R.string.set_spot_cache_days_note))
        }
        val spotCacheCleared by viewModel.spotCacheCleared.collectAsStateWithLifecycle()
        TextButton(onClick = viewModel::clearSpotCache, enabled = !spotCacheCleared) {
            Text(if (spotCacheCleared) stringResource(R.string.set_spot_cache_cleared) else stringResource(R.string.set_spot_cache_clear))
        }
        if (viewModel.profile.frequentWays) {
            SwitchRow(
                stringResource(R.string.set_find_ways),
                stringResource(R.string.set_find_ways_note),
                draft.findWays, viewModel::setFindWays,
            )
        }
        Note(
            stringResource(R.string.set_device_data_note),
        )
    }
}

/**
 * The sources and the version; tapping the version seven times turns developer mode on (as Android's
 * own), for publishers trying their channel from a test ticket before review (API-CHANNEL-LIST 試用チケット).
 */
@Composable
private fun AboutSection(viewModel: SettingsViewModel) {
    val developerMode by viewModel.developerMode.collectAsStateWithLifecycle()
    var taps by remember { mutableIntStateOf(0) }
    Section(stringResource(R.string.set_about)) {
        Note(
            stringResource(R.string.set_credits) +
                stringResource(R.string.set_credits_photos),
        )
        // platform REQ-LOCAL-EVENTS F-34: the events' sources, listed in the tiles' LICENSE.txt.
        Note(
            stringResource(R.string.set_credits_events),
        )
        // platform REQ-SPOT-REFERENCES F-23: the 参考の文章's sources.
        Note(stringResource(R.string.set_credits_refs))
        // platform AGENT A-28: the season's observations the preparer reads, and who edited them.
        Note(stringResource(R.string.set_credits_jma))
        val uriHandler = LocalUriHandler.current
        TextButton(onClick = { uriHandler.openUri(viewModel.profile.urls.spotTiles + "LICENSE.txt") }) { Text(stringResource(R.string.set_credits_link)) }
        viewModel.songCredits?.let { Note(stringResource(R.string.set_credits_songs, it)) }
        Text(
            stringResource(R.string.set_version, viewModel.profile.versionName) + when {
                developerMode -> stringResource(R.string.set_developer_on)
                taps in 3..6 -> stringResource(R.string.set_developer_taps, 7 - taps)
                else -> ""
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().clickable(enabled = !developerMode) {
                taps += 1
                if (taps >= 7) viewModel.setDeveloperMode(true)
            }.padding(vertical = 8.dp),
        )
        if (developerMode) {
            SwitchRow(
                stringResource(R.string.set_developer),
                stringResource(R.string.set_developer_note),
                true,
            ) { on ->
                if (!on) {
                    taps = 0
                    viewModel.setDeveloperMode(false)
                }
            }
            ReviewRoundsRow(viewModel)
        }
    }
}

/** The most rewrites after a review, for the developer to compare (platform TALK-QUALITY C-12). */
@Composable
private fun ReviewRoundsRow(viewModel: SettingsViewModel) {
    val rounds by viewModel.reviewRounds.collectAsStateWithLifecycle()
    Text(stringResource(R.string.set_review_rounds), style = MaterialTheme.typography.bodyMedium)
    Text(stringResource(R.string.set_review_rounds_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = rounds == null, onClick = { viewModel.setReviewRounds(null) }, label = { Text(stringResource(R.string.set_review_rounds_relay)) })
        for (n in 0..REVIEW_ROUNDS_MAX) {
            FilterChip(selected = rounds == n, onClick = { viewModel.setReviewRounds(n) }, label = { Text(n.toString()) })
        }
    }
}

/** As many as the relay's `review-max-rounds` can be (console API-AI-RELAY). */
private const val REVIEW_ROUNDS_MAX = 5

@Composable
private fun ApiKeyField(value: String, onValueChange: (String) -> Unit) {
    var visible by rememberSaveable { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(stringResource(R.string.set_paste_key)) },
        singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = if (visible) stringResource(R.string.set_hide_key) else stringResource(R.string.set_show_key),
                )
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun SwitchRow(title: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** A section of the screen under its title, set off from the one above by a line. */
@Composable
private fun Section(title: String, first: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    if (!first) HorizontalDivider(Modifier.padding(top = 8.dp))
    Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

/** The heading of one setting within a section. */
@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp))
}

@Composable
private fun Note(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
