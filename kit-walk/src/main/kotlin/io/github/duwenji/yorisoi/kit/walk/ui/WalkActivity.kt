package io.github.duwenji.yorisoi.kit.walk.ui

import io.github.duwenji.yorisoi.kit.geo.map.TripTiles
import io.github.duwenji.yorisoi.kit.geo.map.MapTiles
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxWidth
import io.github.duwenji.yorisoi.kit.walk.R
import android.content.Context
import io.github.duwenji.yorisoi.kit.ui.AppLanguageSetting
import io.github.duwenji.yorisoi.kit.geo.map.FrequentWaysScreen
import io.github.duwenji.yorisoi.kit.geo.map.WayActions
import io.github.duwenji.yorisoi.kit.geo.map.WayWords
import io.github.duwenji.yorisoi.kit.mood.MoodTheme
import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.duwenji.yorisoi.kit.voice.Speaker
import io.github.duwenji.yorisoi.kit.walk.companion.WalkPlan
import io.github.duwenji.yorisoi.kit.walk.service.WalkService
import io.github.duwenji.yorisoi.kit.walk.app.WalkApplication
import java.io.IOException

/**
 * The walking app's one screen (yorisoi-tabiguide docs/design/architecture.md ②): the main screen, the plan, the
 * settings, the walks kept, the frequent ways and the channels. The app's launcher activity is
 * `class MainActivity : WalkActivity()`, declared in the app's manifest.
 */
abstract class WalkActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()
    private val settingsViewModel: SettingsViewModel by viewModels()
    private val historyViewModel: HistoryViewModel by viewModels()
    private val channelsViewModel: ChannelsViewModel by viewModels()

    private enum class Screen { MAIN, SETTINGS, HISTORY, CHANNELS, WAYS }
    private var hasLocationPermission by mutableStateOf(false)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        hasLocationPermission = granted[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            granted[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (hasLocationPermission) viewModel.refresh()
    }

    // The screens in the app's language whatever the device's (platform REQ-LANGUAGES F-4).
    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(AppLanguageSetting.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        hasLocationPermission = isGranted(Manifest.permission.ACCESS_FINE_LOCATION) ||
            isGranted(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (hasLocationPermission) {
            if (savedInstanceState == null) viewModel.refresh()
        } else {
            requestPermissions()
        }
        if (savedInstanceState == null) openCue(intent)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val mood by viewModel.mood.collectAsStateWithLifecycle()
            MoodTheme(mood.takeIf { settings.moodEnabled }, systemDark = isSystemInDarkTheme()) {
                var screen by rememberSaveable { mutableStateOf(Screen.MAIN) }
                // The channels screen opens from the main screen or the settings, and goes back there.
                var channelsFrom by rememberSaveable { mutableStateOf(Screen.MAIN) }
                // What to choose before a walk is open over the main screen.
                var planning by rememberSaveable { mutableStateOf(false) }
                var plannerStartError by rememberSaveable { mutableStateOf<String?>(null) }
                fun openChannels(from: Screen) {
                    channelsViewModel.clearMessage()
                    channelsFrom = from
                    screen = Screen.CHANNELS
                }
                fun closeChannels() {
                    if (channelsFrom == Screen.SETTINGS) settingsViewModel.takeSavedStation()
                    screen = channelsFrom
                }
                fun startWalk(plan: WalkPlan) {
                    plannerStartError = null
                    try {
                        WalkService.start(this, plan)
                        viewModel.planStarted()
                        planning = false
                    } catch (e: IOException) {
                        plannerStartError = getString(R.string.plan_save_failed, e.message ?: getString(R.string.plan_check_storage))
                    } catch (e: IllegalStateException) {
                        plannerStartError = getString(R.string.walk_start_failed, e.message ?: getString(R.string.try_again))
                    } catch (e: SecurityException) {
                        plannerStartError = getString(R.string.walk_start_no_permission)
                    }
                }
                if (screen == Screen.CHANNELS) {
                    BackHandler { closeChannels() }
                } else if (screen == Screen.WAYS) {
                    BackHandler { screen = Screen.HISTORY }
                } else if (screen != Screen.MAIN) {
                    BackHandler { screen = Screen.MAIN }
                }
                if (planning && screen == Screen.MAIN) {
                    BeforeWalkSheet(viewModel, plannerStartError, onClose = { planning = false }, onStart = { startWalk(viewModel.planDraft.value) })
                }
                when (screen) {
                    Screen.SETTINGS -> SettingsScreen(
                        settingsViewModel, onClose = { screen = Screen.MAIN },
                        onOpenChannels = { openChannels(Screen.SETTINGS) },
                    )
                    Screen.CHANNELS -> ChannelsScreen(channelsViewModel, onClose = ::closeChannels)
                    Screen.HISTORY -> {
                        val map by viewModel.map.collectAsStateWithLifecycle()
                        val copyright by viewModel.googleCopyright.collectAsStateWithLifecycle()
                        HistoryScreen(
                            historyViewModel,
                            TripTiles(map.tiles, map.notice, onFailed = viewModel::onMapTilesFailed, onViewportChanged = viewModel::onMapViewport) {
                                (map.tiles as? MapTiles.Google)?.let { GoogleAttribution(it, copyright, Modifier.align(Alignment.BottomStart).fillMaxWidth()) }
                            },
                            onClose = { screen = Screen.MAIN }, onOpenWays = { screen = Screen.WAYS },
                        )
                    }
                    Screen.WAYS -> {
                        val app = application as WalkApplication
                        val ways by app.ways.ways.collectAsStateWithLifecycle()
                        FrequentWaysScreen(
                            ways,
                            WayActions(rename = app.ways::rename, save = app.ways::save, delete = app.ways::delete, talksOn = app::talksOn),
                            WayWords.WALK,
                            onClose = { screen = Screen.HISTORY },
                        )
                    }
                    Screen.MAIN -> MainScreen(
                        viewModel = viewModel,
                        hasLocationPermission = hasLocationPermission,
                        onRequestPermission = ::requestPermissions,
                        onOpenLocationSettings = {
                            startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                        },
                        onOpenVoiceSettings = ::openVoiceSettings,
                        onToggleWalk = { walking ->
                            if (walking) {
                                WalkService.stop(this)
                            } else {
                                plannerStartError = null
                                planning = true
                            }
                        },
                        onOpenSettings = {
                            settingsViewModel.reset()
                            screen = Screen.SETTINGS
                        },
                        onOpenHistory = { screen = Screen.HISTORY },
                        onOpenChannels = { openChannels(Screen.MAIN) },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openCue(intent)
    }

    /** A channel's notification opens what its cue holds. */
    private fun openCue(intent: Intent?) {
        intent?.getStringExtra(EXTRA_CUE)?.let(viewModel::openCue)
    }

    override fun onResume() {
        super.onResume()
        if (hasLocationPermission) viewModel.recheckLocationSetting()
        viewModel.recheckVoice()
    }

    /** The engine's screen for adding voice data, or the text-to-speech settings when it has none. */
    private fun openVoiceSettings() {
        try {
            startActivity(Speaker.installVoiceDataIntent())
        } catch (e: ActivityNotFoundException) {
            try {
                startActivity(Intent(TTS_SETTINGS))
            } catch (e: ActivityNotFoundException) {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            }
        }
    }

    private fun requestPermissions() {
        val permissions = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        permissionLauncher.launch(permissions.toTypedArray())
    }

    private fun isGranted(permission: String) =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    companion object {
        /** The id of the cue detail a notification opens. */
        const val EXTRA_CUE = WalkApplication.EXTRA_CUE

        /** Android's text-to-speech settings; not in [Settings], and a few phones lack it. */
        private const val TTS_SETTINGS = "com.android.settings.TTS_SETTINGS"
    }
}
