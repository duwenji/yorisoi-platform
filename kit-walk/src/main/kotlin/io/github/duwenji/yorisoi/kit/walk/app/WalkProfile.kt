package io.github.duwenji.yorisoi.kit.walk.app

import io.github.duwenji.yorisoi.kit.ui.DataSent
import android.app.Activity
import androidx.annotation.DrawableRes
import io.github.duwenji.yorisoi.core.format.AppProfile
import io.github.duwenji.yorisoi.core.walk.prompts.WalkPromptPack
import io.github.duwenji.yorisoi.kit.channel.ResourceChannels
import io.github.duwenji.yorisoi.kit.channel.report.Report
import io.github.duwenji.yorisoi.kit.geo.FacilityKind
import io.github.duwenji.yorisoi.kit.requests.RequestKind

/**
 * What one walking app is, where the two differ (yorisoi-tabiguide docs/design/architecture.md W-3): the app
 * gives it to [WalkApplication], and the parts read it from there.
 */
class WalkProfile(
    /** The app's name for the servers it calls, e.g. `SanpoGuide`. */
    val name: String,
    val versionName: String,
    /** The build for development: it may read a provider over plain HTTP on the developer's network. */
    val debug: Boolean,
    /** The app as the ecosystem sees it: its id, activity, features and version code (ECOSYSTEM E-6 ①). */
    val app: AppProfile,
    /** The app's prompt pack (core-walk-prompts). */
    val prompts: WalkPromptPack,
    /** The channels that ship with the app, in the order it lists them. */
    val channels: ResourceChannels,
    /** Where the build's services are. */
    val urls: WalkUrls,
    /** The screen a notification opens. */
    val mainActivity: Class<out Activity>,
    /** The notifications' small icon. */
    @DrawableRes val notificationIcon: Int,
    /** Where the app's reports go (kit-channel). */
    val report: Report,
    /** The app's privacy policy, on the web. */
    val privacyPolicy: String,
    /** The facilities searched, shown on the map and told of. */
    val facilities: Set<FacilityKind> = FacilityKind.WALK,
    /**
     * Whether the frequent ways are found, kept and searched ahead along (platform REQ-FREQUENT-WAYS); without,
     * neither the settings nor the walks kept show them.
     */
    val frequentWays: Boolean = true,
    /**
     * Whether the well-known spots come first (yorisoi-tabiguide REQ-TABIGUIDE F-2): a spot marked an attraction or
     * historic ranks with the documented ones, and a small one waits while such a spot not yet talked of is near.
     */
    val landmarksFirst: Boolean = false,
    /**
     * Whether the plan offers how the user goes about the walk: on foot, by bicycle, or with trains and buses (platform
     * RIDING R-11). Without, every walk is on foot.
     */
    val transports: Boolean = false,
    /**
     * Whether the app takes paid studios (platform REQ-STUDIO D-29). Turned on with the version that declares ads on
     * Google Play (D-36).
     */
    val studioAds: Boolean = false,
    /**
     * The kinds of request the screen offers, in this order (platform REQ-REQUESTS F-2): a traveler's when the app
     * searches a traveler's facilities (TabiGuide), else a walker's.
     */
    val requestKinds: List<RequestKind> = if (FacilityKind.TOURIST_INFO in facilities) RequestKind.TRAVEL else RequestKind.WALK,
) {
    /** What the app sends from the device, and where (platform REQ-STUDIO F-31): everything, but the ways it doesn't keep. */
    val dataSent: Set<DataSent> get() = DataSent.entries.filterTo(mutableSetOf()) { it != DataSent.FREQUENT_WAYS || frequentWays }

    /** The name and version the app gives the servers it calls. */
    val userAgent: String get() = "$name/$versionName"
}

/** The services one build calls: the development or the production ones. An empty URL is a service the build has not. */
data class WalkUrls(
    /** The operator's AI relay (platform API-AI-RELAY); empty: the build has no relay, and no たっぷりプラン. */
    val aiRelay: String,
    /** The Google Cloud project Play Integrity answers for; 0 in a build that doesn't ask. */
    val playCloudProject: Long,
    val spotTiles: String,
    val localMaterials: String,
    val channelList: String,
    val channelListId: String,
)
