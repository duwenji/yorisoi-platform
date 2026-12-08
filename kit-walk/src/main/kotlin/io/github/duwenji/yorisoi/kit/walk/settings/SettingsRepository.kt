package io.github.duwenji.yorisoi.kit.walk.settings

import io.github.duwenji.yorisoi.core.format.NarratorStyle
import io.github.duwenji.yorisoi.kit.geo.map.MapStyle
import io.github.duwenji.yorisoi.kit.llm.AiConnection
import io.github.duwenji.yorisoi.kit.llm.AiRoute
import io.github.duwenji.yorisoi.kit.llm.KeyCipher
import android.content.Context
import androidx.core.content.edit
import io.github.duwenji.yorisoi.kit.llm.Provider
import io.github.duwenji.yorisoi.kit.channel.ChannelChoice
import io.github.duwenji.yorisoi.kit.channel.StationOverrides
import io.github.duwenji.yorisoi.core.format.GuideLength
import io.github.duwenji.yorisoi.core.format.SoundChoice
import io.github.duwenji.yorisoi.core.format.SpotKind
import io.github.duwenji.yorisoi.core.format.TalkEventKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * How the AI is reached and, for the user's own key, which AI service to use, with per-provider
 * keys and models so switching back keeps them,
 * plus how often the walking companion speaks up and the limits for its safety and amenity remarks.
 */
data class GuideSettings(
    val aiRoute: AiRoute = AiRoute.OPERATOR,
    val provider: Provider = Provider.CLAUDE,
    val apiKeys: Map<Provider, String> = emptyMap(),
    val models: Map<Provider, String> = emptyMap(),
    val customBaseUrl: String = "",
    /** The channel in use (docs/design/channels.md); how chatty the companion is comes with it. */
    val stationId: String = "standard",
    /** The user's changes to built-in channels, by channel id. */
    val stationOverrides: Map<String, StationOverrides> = emptyMap(),
    val thresholds: Thresholds = Thresholds(),
    /** Screen colors and the header picture follow the mood. The companion's tone is the channel's. */
    val moodEnabled: Boolean = true,
    /** Background sound during walk mode; off unless the user asks for it. */
    val ambientEnabled: Boolean = false,
    /** Percent. */
    val ambientVolume: Int = 40,
    /** Play only through earphones, never out loud from the phone's speaker. */
    val ambientEarphonesOnly: Boolean = true,
    /** Wikimedia Commons photos of spots in the guide sheet. */
    val spotPhotos: Boolean = true,
    /** Download photos on mobile data too, not only on Wi-Fi. */
    val photosOnMobileData: Boolean = false,
    /**
     * Send coordinates (the spot's, the user's and the route walked) to the AI service.
     * Off by default: without it the AI gets names, distances and figures only.
     */
    val shareLocationWithAi: Boolean = false,
    /** Keep spot searches on the device and use one from nearby instead of asking OpenStreetMap again (kit-geo SpotCache). */
    val spotCacheEnabled: Boolean = true,
    /** How new a kept search must be to use it without asking again; one of [SPOT_CACHE_FRESH_DAYS]. */
    val spotCacheFreshDays: Int = 7,
    /** Whether the ways walked again and again become frequent ways by themselves (platform REQ-FREQUENT-WAYS F-17). */
    val findWays: Boolean = true,
    /** Whether a season's song may be played as one of the chat's topics (platform REQ-NEARBY-TALK F-27). */
    val playSongs: Boolean = true,
    /** Whether a regional channel is told of on entering its region (platform REQ-REGIONAL-CHANNELS D-11・F-12). */
    val regionalNotices: Boolean = true,
    /**
     * The narrator's style (platform REQ-NARRATOR-STYLE F-1・F-5): a seasoning on any channel's narrator, used
     * where the channel allows it ([io.github.duwenji.yorisoi.core.format.StationManifest.styleFor]).
     */
    val narratorStyle: NarratorStyle = NarratorStyle.DEFAULT,
    /** Whether the preparer researches the day's talk on channels that use it (platform AGENT A-46). */
    val researchTalk: Boolean = true,
    /** Whether the preparer may read web pages (the ledger's and the channel's sources); narrower only (A-46). */
    val researchWeb: Boolean = true,
    /** Whether a song may pause another app's music or video, and let it go on after (platform REQ-NEARBY-TALK F-26, D-17). */
    val songsPauseOthers: Boolean = false,
    /** Whether the songs may be fetched over mobile data too, not only on Wi-Fi and the like (platform REQ-NEARBY-TALK F-33, D-18). */
    val songsMobileData: Boolean = false,
    /**
     * How many times a day the user's own key may be called; null for no limit (platform AI-ROLES H-9).
     * Channels talk within it. The operator's AI keeps the relay's limit instead (API-AI-RELAY R-2).
     */
    val dailyAiLimit: Int? = 100,
    /** The preparer's model on the user's own key; blank for the talk's own (platform AGENT A-46). */
    val agentModel: String = "",
    val mapStyle: MapStyle = MapStyle.GSI_STANDARD,
    /** The user's own Google Maps Platform key (Map Tiles API), for the Google map styles. */
    val googleMapsApiKey: String = "",
    /**
     * Whether the main map turns so the way the user faces is at the top, else north up.
     * Switched by the map's button; saved at once, not with the rest of the settings.
     */
    val mapHeadingUp: Boolean = false,
    /**
     * For publishers trying their channel before review: test tickets can be read (API-CHANNEL-LIST).
     * Turned on by tapping the version seven times; saved at once, not with the rest of the settings.
     */
    val developerMode: Boolean = false,
) {
    /** The channel in use and the changes to built-in channels, as kit-channel takes them. */
    val channelChoice: ChannelChoice get() = ChannelChoice(stationId, stationOverrides)

    fun apiKey(p: Provider = provider): String = apiKeys[p].orEmpty()
    fun model(p: Provider = provider): String = models[p]?.takeIf { it.isNotBlank() } ?: p.defaultModel
    fun baseUrl(p: Provider = provider): String = if (p == Provider.CUSTOM) customBaseUrl else p.defaultBaseUrl

    /** The AI settings as platform kit-llm's AiGateway reads them. */
    val connection: AiConnection
        get() = AiConnection(aiRoute, provider, apiKey(), model(), baseUrl(), dailyAiLimit, agentModel.trim())

    val isConfigured: Boolean get() = connection.isConfigured(operatorAiAvailable)

    /** The model named beside what the AI said: the service's own for a user's key. */
    val aiName: String get() = connection.name

    companion object {
        /** The daily limits offered on the settings screen; null is「上限なし」. */
        val DAILY_AI_LIMITS: List<Int?> = listOf(30, 60, 100, 200, null)

        /** The freshness offered for kept spot searches, in days; none past kit-geo's 90 days. */
        val SPOT_CACHE_FRESH_DAYS: List<Int> = listOf(1, 3, 7, 30)

        /** Whether this build has a relay to talk to; the app sets it from its build before reading any settings. */
        @Volatile
        var operatorAiAvailable: Boolean = false

        const val OPERATOR_AI_NAME = AiConnection.OPERATOR_AI_NAME

        /**
         * The route when none is saved (API-AI-RELAY R-4): someone who already put in a key keeps it
         * after the update; everyone else starts on the operator's AI where this build has one.
         */
        fun defaultRoute(hasOwnKey: Boolean, operatorAvailable: Boolean = operatorAiAvailable): AiRoute =
            if (hasOwnKey || !operatorAvailable) AiRoute.OWN_KEY else AiRoute.OPERATOR
    }
}

/** Persists [GuideSettings]; API keys (AI and Google Maps) are stored encrypted with [KeyCipher]. */
/**
 * @param channelEvents a built-in channel's own events, by its id, to read back a change saved
 *   before an event existed (REQ-KOYOMI F-44); null for a channel the app doesn't have
 */
class SettingsRepository(context: Context, private val channelEvents: (String) -> Set<TalkEventKind>? = { null }) {
    private val prefs = context.getSharedPreferences("guide_settings", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<GuideSettings> = _settings.asStateFlow()

    private val _reviewRounds = MutableStateFlow(prefs.getInt(KEY_REVIEW_ROUNDS, -1).takeIf { it >= 0 })

    /**
     * The most rewrites after a review the developer chose, in place of the relay's (platform TALK-QUALITY C-12);
     * null for the relay's. Saved at once; used only in developer mode.
     */
    val reviewRounds: StateFlow<Int?> = _reviewRounds.asStateFlow()

    fun setReviewRounds(rounds: Int?) {
        prefs.edit { if (rounds == null) remove(KEY_REVIEW_ROUNDS) else putInt(KEY_REVIEW_ROUNDS, rounds) }
        _reviewRounds.value = rounds
    }

    /** Saved at once, apart from [save]'s draft, which leaves it as it is. */
    fun setDeveloperMode(on: Boolean) {
        prefs.edit { putBoolean(KEY_DEVELOPER_MODE, on) }
        _settings.value = load()
    }

    /** Saved at once, apart from [save]'s draft, which leaves it as it is. */
    fun setMapHeadingUp(on: Boolean) {
        prefs.edit { putBoolean(KEY_MAP_HEADING_UP, on) }
        _settings.value = load()
    }

    fun save(settings: GuideSettings) {
        prefs.edit {
            putString(KEY_AI_ROUTE, settings.aiRoute.name)
            putString(KEY_PROVIDER, settings.provider.name)
            putString(KEY_CUSTOM_BASE_URL, settings.customBaseUrl.trim())
            putString(KEY_STATION, settings.stationId)
            prefs.all.keys.filter { it.startsWith(StationPrefs.PREFIX) }.forEach { remove(it) }
            StationPrefs.entries(settings.stationOverrides).forEach { (key, value) ->
                if (value is Boolean) putBoolean(key, value) else putString(key, value.toString())
            }
            putBoolean(KEY_MOOD, settings.moodEnabled)
            putBoolean(KEY_AMBIENT, settings.ambientEnabled)
            putInt(KEY_AMBIENT_VOLUME, settings.ambientVolume.coerceIn(0, 100))
            putBoolean(KEY_AMBIENT_EARPHONES_ONLY, settings.ambientEarphonesOnly)
            putBoolean(KEY_SPOT_PHOTOS, settings.spotPhotos)
            putBoolean(KEY_PHOTOS_ON_MOBILE, settings.photosOnMobileData)
            putBoolean(KEY_SHARE_LOCATION_WITH_AI, settings.shareLocationWithAi)
            putBoolean(KEY_SPOT_CACHE, settings.spotCacheEnabled)
            putInt(KEY_SPOT_CACHE_FRESH_DAYS, settings.spotCacheFreshDays)
            putBoolean(KEY_FIND_WAYS, settings.findWays)
            putBoolean(KEY_PLAY_SONGS, settings.playSongs)
            putBoolean(KEY_REGIONAL_NOTICES, settings.regionalNotices)
            putString(KEY_NARRATOR_STYLE, settings.narratorStyle.json)
            putBoolean(KEY_RESEARCH_TALK, settings.researchTalk)
            putBoolean(KEY_RESEARCH_WEB, settings.researchWeb)
            putBoolean(KEY_SONGS_PAUSE_OTHERS, settings.songsPauseOthers)
            putBoolean(KEY_SONGS_MOBILE_DATA, settings.songsMobileData)
            putInt(KEY_DAILY_AI_LIMIT, settings.dailyAiLimit ?: NO_LIMIT)
            putString(KEY_AGENT_MODEL, settings.agentModel)
            putString(KEY_MAP_STYLE, settings.mapStyle.name)
            val mapsKey = settings.googleMapsApiKey.trim()
            if (mapsKey.isEmpty()) remove(KEY_GOOGLE_MAPS_KEY) else putString(KEY_GOOGLE_MAPS_KEY, KeyCipher.encrypt(mapsKey))
            Provider.entries.forEach { p ->
                val key = settings.apiKeys[p]?.trim().orEmpty()
                if (key.isEmpty()) remove(apiKeyPref(p)) else putString(apiKeyPref(p), KeyCipher.encrypt(key))
                val model = settings.models[p]?.trim().orEmpty()
                if (model.isEmpty()) remove(modelPref(p)) else putString(modelPref(p), model)
            }
            // Only overrides are stored, so a changed default in a later version still applies.
            Threshold.entries.forEach { t ->
                val value = settings.thresholds.values[t]
                if (value == null || value == t.default || !t.isValid(value)) remove(thresholdPref(t))
                else putInt(thresholdPref(t), value)
            }
        }
        _settings.value = load()
    }

    private fun load(): GuideSettings {
        val provider = prefs.getString(KEY_PROVIDER, null)
            ?.let { name -> Provider.entries.firstOrNull { it.name == name } }
            ?: Provider.CLAUDE
        val apiKeys = Provider.entries.mapNotNull { p ->
            prefs.getString(apiKeyPref(p), null)?.let(KeyCipher::decrypt)?.let { p to it }
        }.toMap()
        return GuideSettings(
            aiRoute = prefs.getString(KEY_AI_ROUTE, null)
                ?.let { name -> AiRoute.entries.firstOrNull { it.name == name } }
                ?: GuideSettings.defaultRoute(hasOwnKey = apiKeys.values.any { it.isNotBlank() }),
            provider = provider,
            apiKeys = apiKeys,
            models = Provider.entries.mapNotNull { p ->
                prefs.getString(modelPref(p), null)?.let { p to it }
            }.toMap(),
            customBaseUrl = prefs.getString(KEY_CUSTOM_BASE_URL, "").orEmpty(),
            stationId = prefs.getString(KEY_STATION, null) ?: DEFAULTS.stationId,
            stationOverrides = StationPrefs.read(prefs.all, channelEvents),
            thresholds = Thresholds(
                Threshold.entries.filter { prefs.contains(thresholdPref(it)) }
                    .associateWith { prefs.getInt(thresholdPref(it), it.default) },
            ),
            moodEnabled = prefs.getBoolean(KEY_MOOD, DEFAULTS.moodEnabled),
            ambientEnabled = prefs.getBoolean(KEY_AMBIENT, DEFAULTS.ambientEnabled),
            ambientVolume = prefs.getInt(KEY_AMBIENT_VOLUME, DEFAULTS.ambientVolume),
            ambientEarphonesOnly = prefs.getBoolean(KEY_AMBIENT_EARPHONES_ONLY, DEFAULTS.ambientEarphonesOnly),
            spotPhotos = prefs.getBoolean(KEY_SPOT_PHOTOS, DEFAULTS.spotPhotos),
            photosOnMobileData = prefs.getBoolean(KEY_PHOTOS_ON_MOBILE, DEFAULTS.photosOnMobileData),
            shareLocationWithAi = prefs.getBoolean(KEY_SHARE_LOCATION_WITH_AI, DEFAULTS.shareLocationWithAi),
            spotCacheEnabled = prefs.getBoolean(KEY_SPOT_CACHE, DEFAULTS.spotCacheEnabled),
            spotCacheFreshDays = prefs.getInt(KEY_SPOT_CACHE_FRESH_DAYS, DEFAULTS.spotCacheFreshDays)
                .takeIf { it in GuideSettings.SPOT_CACHE_FRESH_DAYS } ?: DEFAULTS.spotCacheFreshDays,
            findWays = prefs.getBoolean(KEY_FIND_WAYS, DEFAULTS.findWays),
            playSongs = prefs.getBoolean(KEY_PLAY_SONGS, DEFAULTS.playSongs),
            regionalNotices = prefs.getBoolean(KEY_REGIONAL_NOTICES, DEFAULTS.regionalNotices),
            narratorStyle = NarratorStyle.of(prefs.getString(KEY_NARRATOR_STYLE, null)),
            researchTalk = prefs.getBoolean(KEY_RESEARCH_TALK, DEFAULTS.researchTalk),
            researchWeb = prefs.getBoolean(KEY_RESEARCH_WEB, DEFAULTS.researchWeb),
            songsPauseOthers = prefs.getBoolean(KEY_SONGS_PAUSE_OTHERS, DEFAULTS.songsPauseOthers),
            songsMobileData = prefs.getBoolean(KEY_SONGS_MOBILE_DATA, DEFAULTS.songsMobileData),
            agentModel = prefs.getString(KEY_AGENT_MODEL, DEFAULTS.agentModel) ?: DEFAULTS.agentModel,
            dailyAiLimit = if (prefs.contains(KEY_DAILY_AI_LIMIT)) prefs.getInt(KEY_DAILY_AI_LIMIT, NO_LIMIT).takeIf { it != NO_LIMIT } else DEFAULTS.dailyAiLimit,
            mapStyle = prefs.getString(KEY_MAP_STYLE, null)
                ?.let { name -> MapStyle.entries.firstOrNull { it.name == name } }
                ?: DEFAULTS.mapStyle,
            googleMapsApiKey = prefs.getString(KEY_GOOGLE_MAPS_KEY, null)?.let(KeyCipher::decrypt).orEmpty(),
            mapHeadingUp = prefs.getBoolean(KEY_MAP_HEADING_UP, DEFAULTS.mapHeadingUp),
            developerMode = prefs.getBoolean(KEY_DEVELOPER_MODE, DEFAULTS.developerMode),
        )
    }

    private fun apiKeyPref(p: Provider) = "api_key_${p.name}"
    private fun thresholdPref(t: Threshold) = "threshold_${t.name}"
    private fun modelPref(p: Provider) = "model_${p.name}"

    private companion object {
        const val KEY_AI_ROUTE = "ai_route"
        const val KEY_PROVIDER = "provider"
        const val KEY_CUSTOM_BASE_URL = "custom_base_url"
        const val KEY_STATION = "selected_station"
        const val STANDARD = "standard"
        const val KEY_MOOD = "mood"
        const val KEY_AMBIENT = "ambient"
        const val KEY_AMBIENT_VOLUME = "ambient_volume"
        const val KEY_AMBIENT_EARPHONES_ONLY = "ambient_earphones_only"
        const val KEY_SPOT_PHOTOS = "spot_photos"
        const val KEY_PHOTOS_ON_MOBILE = "photos_on_mobile"
        const val KEY_SHARE_LOCATION_WITH_AI = "share_location_with_ai"
        const val KEY_SPOT_CACHE = "spot_cache"
        const val KEY_FIND_WAYS = "find_ways"
        const val KEY_PLAY_SONGS = "play_songs"
        const val KEY_REGIONAL_NOTICES = "regional_notices"
        const val KEY_NARRATOR_STYLE = "narrator_style"
        const val KEY_RESEARCH_TALK = "research_talk"
        const val KEY_RESEARCH_WEB = "research_web"
        const val KEY_SONGS_PAUSE_OTHERS = "songs_pause_others"
        const val KEY_SONGS_MOBILE_DATA = "songs_mobile_data"
        const val KEY_SPOT_CACHE_FRESH_DAYS = "spot_cache_fresh_days"
        const val KEY_MAP_STYLE = "map_style"
        const val KEY_GOOGLE_MAPS_KEY = "google_maps_api_key"
        const val KEY_DEVELOPER_MODE = "developer_mode"
        const val KEY_REVIEW_ROUNDS = "review_rounds"
        const val KEY_MAP_HEADING_UP = "map_heading_up"
        const val KEY_DAILY_AI_LIMIT = "daily_ai_limit"
        const val KEY_AGENT_MODEL = "agent_model"
        private const val NO_LIMIT = -1
        val DEFAULTS = GuideSettings()
    }
}
