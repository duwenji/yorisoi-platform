package io.github.duwenji.yorisoi.kit.geo.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.location.Location
import android.view.MotionEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import io.github.duwenji.yorisoi.kit.geo.Facility
import io.github.duwenji.yorisoi.kit.geo.FacilityKind
import io.github.duwenji.yorisoi.kit.geo.LatLon
import io.github.duwenji.yorisoi.kit.geo.Poi
import io.github.duwenji.yorisoi.kit.geo.R
import org.osmdroid.config.Configuration
import org.osmdroid.events.DelayedMapListener
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.MapTileProviderBasic
import org.osmdroid.tileprovider.modules.IFilesystemCache
import org.osmdroid.tileprovider.modules.INetworkAvailablityCheck
import org.osmdroid.tileprovider.modules.MapTileDownloader
import org.osmdroid.tileprovider.modules.TileDownloader
import org.osmdroid.tileprovider.tilesource.ITileSource
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.TileSystem
import org.osmdroid.util.TileSystemWebMercator
import org.osmdroid.views.MapView
import org.osmdroid.views.Projection
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.Polyline
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Marker for each facility kind; the colors double as the legend in the nearest-facilities bar. */
fun facilityDot(kind: FacilityKind) = when (kind) {
    FacilityKind.TOILETS -> R.drawable.facility_toilet_dot
    FacilityKind.DRINKING_WATER -> R.drawable.facility_water_dot
    FacilityKind.VENDING_MACHINE -> R.drawable.facility_vending_dot
    FacilityKind.SHELTER -> R.drawable.facility_shelter_dot
    FacilityKind.BENCH -> R.drawable.facility_bench_dot
    FacilityKind.BICYCLE_PARKING -> R.drawable.facility_bicycle_parking_dot
    FacilityKind.CONVENIENCE_STORE -> R.drawable.facility_convenience_dot
    FacilityKind.BICYCLE_SHOP -> R.drawable.facility_bicycle_shop_dot
    FacilityKind.BICYCLE_PUMP -> R.drawable.facility_bicycle_pump_dot
    FacilityKind.TOURIST_INFO -> R.drawable.facility_tourist_info_dot
    FacilityKind.LUGGAGE_LOCKER -> R.drawable.facility_luggage_locker_dot
}

/**
 * The fill of each [facilityDot], for Compose: painterResource can't load `<shape>` drawables.
 * Keep the two in step.
 */
fun facilityColor(kind: FacilityKind) = when (kind) {
    FacilityKind.TOILETS -> Color(0xFF1565C0)
    FacilityKind.DRINKING_WATER -> Color(0xFF00838F)
    FacilityKind.VENDING_MACHINE -> Color(0xFFEF6C00)
    FacilityKind.SHELTER -> Color(0xFF6A1B9A)
    FacilityKind.BENCH -> Color(0xFF8D6E63)
    FacilityKind.BICYCLE_PARKING -> Color(0xFF455A64)
    FacilityKind.CONVENIENCE_STORE -> Color(0xFF2E7D32)
    FacilityKind.BICYCLE_SHOP -> Color(0xFFC62828)
    FacilityKind.BICYCLE_PUMP -> Color(0xFFAD1457)
    FacilityKind.TOURIST_INFO -> Color(0xFF283593)
    FacilityKind.LUGGAGE_LOCKER -> Color(0xFF5D4037)
}

/**
 * Map showing the user's position (with the way they face, [heading]), nearby spots in their
 * [SpotGroup] colors and amenities, the way already [walked] on this walk, and the [route] to a
 * spot or a facility. Pans to [focus] when it changes.
 * [onViewportChanged] reports the area on screen (zoom, north, south, east, west) once the
 * map settles, for attributions that depend on it.
 * The [selected] spot is drawn larger and on top, the others faded, and the map pans to it when
 * it changes. Each change of [recenterRequests] pans back to the user's position.
 * [walked] is the whole way; it is drawn as [walkedParts], solid, and [rode], the ways gone by
 * vehicle, dashed (platform RIDING R-9). Without them, all of [walked] is drawn solid.
 * With [fitWalked], the map shows the whole way, [rode] too, each time [walked] changes, as when
 * looking back on a walk with no [location]; again when the map's size changes, until it is touched.
 * With [up], the map turns so that bearing (degrees clockwise from north) is at the top, and a
 * small arrow shows north; null keeps north up.
 * [onTilesFailed] is called when OpenStreetMap tiles keep failing to download, so the screen
 * can switch to other tiles.
 * [candidates] (a request's) are fitted with the user below [coveredTop], the height of the cards over the top of
 * the map, so none is hidden under them; the user, [focus] and [selected] are panned to in the middle of what is
 * left below it, and stay there as the cards grow or the map turns, until the user pans away.
 * [onFacilityClick] is called when an amenity is tapped (to show the way to it); without it, the
 * tap shows the amenity's name in a bubble.
 */
@Composable
fun SpotMap(
    tiles: MapTiles,
    location: Location?,
    heading: Float?,
    spots: List<SpotItem>,
    facilities: List<FacilityItem>,
    walked: List<LatLon>,
    route: RouteToSpot?,
    focus: Facility?,
    onSpotClick: (SpotItem) -> Unit,
    onViewportChanged: (zoom: Int, north: Double, south: Double, east: Double, west: Double) -> Unit,
    modifier: Modifier = Modifier,
    selected: Poi? = null,
    recenterRequests: Int = 0,
    fitWalked: Boolean = false,
    up: Float? = null,
    onTilesFailed: () -> Unit = {},
    onFacilityClick: ((Facility) -> Unit)? = null,
    walkedParts: List<List<LatLon>> = listOf(walked),
    rode: List<List<LatLon>> = emptyList(),
    candidates: List<CandidateMark> = emptyList(),
    onCandidateClick: ((CandidateMark) -> Unit)? = null,
    coveredTop: Dp = 0.dp,
) {
    val context = LocalContext.current
    val density = context.resources.displayMetrics.density
    val meIcon = remember { ContextCompat.getDrawable(context, R.drawable.me_dot) }
    val facilityIcons = remember { FacilityKind.entries.associateWith { ContextCompat.getDrawable(context, facilityDot(it)) } }
    val reportViewport by rememberUpdatedState(onViewportChanged)
    val tilesFailed by rememberUpdatedState(onTilesFailed)
    val mapView = remember {
        // MapView settles the tile cache's folder before making its own provider; this one needs it too.
        Configuration.getInstance().getOsmdroidTileCache(context)
        val provider = WatchedTileProvider(context.applicationContext)
        MapView(context, provider).apply {
            provider.onOsmFailing { post { tilesFailed() } }
            setMultiTouchControls(true)
            controller.setZoom(17.0)
            // Starts where the user is, not at 0°N 0°E, which a first animateTo would fly from.
            location?.let { controller.setCenter(GeoPoint(it.latitude, it.longitude)) }
            addMapListener(DelayedMapListener(object : MapListener {
                override fun onScroll(event: ScrollEvent?): Boolean {
                    reportViewportOf(this@apply, reportViewport)
                    return false
                }

                override fun onZoom(event: ZoomEvent?): Boolean {
                    reportViewportOf(this@apply, reportViewport)
                    return false
                }
            }, VIEWPORT_SETTLE_MS))
        }
    }
    val copyright = remember { CopyrightOverlay(context) }
    val north = remember { NorthArrowOverlay(density) }
    val markers = remember { MapMarkers() }
    // Recenter only when the user has moved noticeably, so panning isn't constantly undone.
    val centeredAt = remember { arrayOfNulls<Location>(1) }
    val focusedOn = remember { arrayOfNulls<Facility>(1) }

    DisposableEffect(mapView) {
        mapView.onResume()
        onDispose { mapView.onPause(); mapView.onDetach() }
    }

    AndroidView(factory = { mapView }, modifier = modifier) { map ->
        // osmdroid turns the map counterclockwise by its orientation.
        val orientation = up?.let { -it } ?: 0f
        if (orientation != map.mapOrientation) map.mapOrientation = orientation
        if (tiles != markers.tiles) {
            map.setTileSource(tiles.tileSource())
            markers.tiles = tiles
            // The new tiles may need an attribution for the area already on screen.
            map.post { reportViewportOf(map, reportViewport) }
        }
        // Distances change with every location update; the markers only when the places do,
        // so a bubble the user opened stays open while they walk.
        // Sets: the lists are sorted by distance, so walking reorders them without changing them.
        val facilityIds = facilities.map { it.facility.id }.toSet()
        if (facilityIds != markers.facilityIds) {
            markers.facilities.forEach { it.closeInfoWindow() }
            markers.facilities = facilities.map { item ->
                val f = item.facility
                Marker(map).apply {
                    position = GeoPoint(f.lat, f.lon)
                    icon = facilityIcons[f.kind]
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    title = f.title
                    setOnMarkerClickListener { m, _ ->
                        val click = markers.onFacilityClick
                        if (click != null) {
                            click(f)
                        } else {
                            // osmdroid's own reaction to a tap, when the screen has none.
                            m.showInfoWindow()
                            map.controller.animateTo(m.position)
                        }
                        true
                    }
                }
            }
            markers.facilityIds = facilityIds
        }
        markers.onFacilityClick = onFacilityClick
        markers.spotsById = spots.associateBy { it.poi.id }
        markers.onSpotClick = onSpotClick
        val spotIds = spots.map { it.poi.id }.toSet()
        if (spotIds != markers.spotIds) {
            markers.spots = spots.map { item ->
                val id = item.poi.id
                Marker(map).apply {
                    this.id = id
                    position = GeoPoint(item.poi.lat, item.poi.lon)
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    // Looked up on tap, so the sheet gets the current distance and visit count.
                    setOnMarkerClickListener { _, _ -> markers.spotsById[id]?.let(markers.onSpotClick); true }
                }
            }
            markers.spotIds = spotIds
        }
        // Colors and the highlight change without the places changing.
        val selectedId = selected?.id
        markers.spots.forEach { marker ->
            val item = markers.spotsById[marker.id] ?: return@forEach
            marker.icon = markers.spotIcon(context, SpotGroup.of(item.poi.category), marker.id == selectedId)
            marker.alpha = if (selectedId == null || marker.id == selectedId) 1f else FADED_ALPHA
        }

        map.overlays.clear()
        // Under the spots, so a bench in a park doesn't cover the park.
        map.overlays += markers.facilities
        // A single point is only where the walk began; the position dot already shows it.
        // The lists are replaced only when the walk has grown, so this skips most updates.
        if (!sameParts(walkedParts, markers.walkedParts)) {
            markers.walked = wayLines(map, walkedParts, density, dashed = false)
            markers.walkedParts = walkedParts
        }
        if (!sameParts(rode, markers.rodeParts)) {
            markers.rode = wayLines(map, rode, density, dashed = true)
            markers.rodeParts = rode
        }
        // Under the way ahead, which matters more while walking.
        map.overlays += markers.rode
        map.overlays += markers.walked
        if (fitWalked && walked.size >= 2 && walked !== markers.fittedTo) {
            markers.fitBox = BoundingBox.fromGeoPointsSafe((walked + rode.flatten()).map { GeoPoint(it.lat, it.lon) })
            markers.fitHeld = false
            markers.fitTopPx = 0
            markers.fittedTo = walked
            fitTo(map, markers, density)
        }
        if (route != null) {
            val line = markers.route ?: Polyline(map).apply {
                outlinePaint.color = ROUTE_COLOR
                outlinePaint.strokeWidth = 5 * density
                outlinePaint.strokeCap = Paint.Cap.ROUND
                outlinePaint.strokeJoin = Paint.Join.ROUND
                infoWindow = null
            }.also { markers.route = it }
            // Dashed when it's only the direction, not a way along paths.
            line.outlinePaint.pathEffect = if (route.route.onPaths) null else DashPathEffect(floatArrayOf(12 * density, 8 * density), 0f)
            line.setPoints(route.route.points.map { GeoPoint(it.lat, it.lon) })
            map.overlays += line
        }
        // The selected spot last, so no other marker covers it.
        map.overlays += markers.spots.sortedBy { it.id == selectedId }
        // A request's candidates over the spots, numbered as the fixed line says them (REQ-REQUESTS F-10, F-21).
        markers.onCandidateClick = onCandidateClick
        val covered = (coveredTop.value * density).roundToInt()
        // While a request's candidates are fitted, the fit has the say.
        if (markers.fitBox == null || markers.fitHeld) markers.keepPlaced(map, covered)
        // The cards over the map grew or shrank (the line came, the status changed): fitted again below them.
        if (candidates.isNotEmpty() && candidates == markers.candidateMarks && covered != markers.fitTopPx && !markers.fitHeld) {
            markers.fitTopPx = covered
            fitTo(map, markers, density)
        }
        if (candidates != markers.candidateMarks) {
            markers.candidates.forEach { it.closeInfoWindow() }
            markers.candidates = candidates.map { c ->
                Marker(map).apply {
                    position = GeoPoint(c.lat, c.lon)
                    icon = drawNumberIcon(context, c.number)
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    title = c.title
                    setOnMarkerClickListener { m, _ ->
                        m.showInfoWindow()
                        markers.onCandidateClick?.invoke(c)
                        true
                    }
                }
            }
            markers.candidateMarks = candidates
            // Fitted to the candidates and the user, until the user touches the map.
            markers.fitBox = if (candidates.isEmpty()) {
                null
            } else {
                BoundingBox.fromGeoPointsSafe(candidates.map { GeoPoint(it.lat, it.lon) } + listOfNotNull(location?.let { GeoPoint(it.latitude, it.longitude) }))
            }
            markers.fitHeld = false
            markers.fitTopPx = covered
            if (markers.fitBox != null) fitTo(map, markers, density)
        }
        map.overlays += markers.candidates
        if (location != null) {
            val me = markers.me ?: Marker(map).apply {
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                setInfoWindow(null)
                // Turns with the map, so the beam drawn from north still points the way faced.
                isFlat = true
            }.also { markers.me = it }
            me.icon = heading?.let { markers.headingIcon(context, it) } ?: meIcon
            me.position = GeoPoint(location.latitude, location.longitude)
            map.overlays += me
            val last = centeredAt[0]
            val asked = recenterRequests != markers.recenterRequests
            markers.recenterRequests = recenterRequests
            if (last == null) {
                // The first fix is jumped to: a glide from wherever the map starts sweeps tiles across the screen.
                markers.place(map, GeoPoint(location.latitude, location.longitude), covered, glide = false)
                centeredAt[0] = location
            } else if (asked || last.distanceTo(location) > 150f) {
                markers.place(map, GeoPoint(location.latitude, location.longitude), covered)
                centeredAt[0] = location
            }
        }
        if (focus != null && focus != focusedOn[0]) {
            markers.place(map, GeoPoint(focus.lat, focus.lon), covered)
            focusedOn[0] = focus
        }
        if (selectedId != markers.selectedId) {
            selected?.let { markers.place(map, GeoPoint(it.lat, it.lon), covered) }
            markers.selectedId = selectedId
        }
        // Google's attribution changes with the area and comes with its logo; the screen draws both.
        if (tiles !is MapTiles.Google) map.overlays += copyright
        if (up != null) map.overlays += north
        // Last, so it sees each touch first; it lets every touch through.
        if (markers.fitBox != null) map.overlays += markers.touchWatch
        map.invalidate()
    }
}

/** osmdroid's tile provider, with the downloads of OpenStreetMap tiles watched for a run of failures. */
private class WatchedTileProvider(context: Context) : MapTileProviderBasic(context) {
    // Set while the superclass constructor runs; having no initializer, it isn't reset afterwards.
    private lateinit var downloader: MapTileDownloader

    override fun createDownloaderProvider(check: INetworkAvailablityCheck?, source: ITileSource?): MapTileDownloader =
        super.createDownloaderProvider(check, source).also { downloader = it }

    /** [report] runs on a download thread. Offline, osmdroid doesn't try, so nothing is counted. */
    fun onOsmFailing(report: () -> Unit) {
        val streak = FailureStreak()
        downloader.setTileDownloader(object : TileDownloader() {
            override fun downloadTile(index: Long, cache: IFilesystemCache?, source: OnlineTileSourceBase?): Drawable? {
                val tile = super.downloadTile(index, cache, source)
                if (source === TileSourceFactory.MAPNIK && streak.record(tile != null)) report()
                return tile
            }
        })
    }
}

/** An arrow at the top right pointing north, for a map turned away from north up. */
private class NorthArrowOverlay(private val density: Float) : Overlay() {
    private val disc = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xD9FFFFFF.toInt() }
    // So the disc stands out on pale tiles.
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF9E9E9E.toInt()
        style = Paint.Style.STROKE
        strokeWidth = density
    }
    private val tip = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFC62828.toInt() }
    private val tail = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF9E9E9E.toInt() }

    override fun draw(canvas: Canvas, projection: Projection) {
        val r = 16 * density
        val cx = projection.width - 8 * density - r
        val cy = 8 * density + r
        // Undo the map's turn, to draw on the screen as it is.
        projection.save(canvas, false, false)
        canvas.save()
        canvas.rotate(projection.orientation, cx, cy)
        canvas.drawCircle(cx, cy, r, disc)
        canvas.drawCircle(cx, cy, r, rim)
        val w = r * 0.36f
        canvas.drawPath(Path().apply { moveTo(cx, cy - r * 0.7f); lineTo(cx + w, cy); lineTo(cx - w, cy); close() }, tip)
        canvas.drawPath(Path().apply { moveTo(cx, cy + r * 0.7f); lineTo(cx + w, cy); lineTo(cx - w, cy); close() }, tail)
        canvas.restore()
        projection.restore(canvas, false)
    }
}

/** Markers kept across map updates; rebuilt only when the set of places changes. */
private class MapMarkers {
    var facilityIds: Set<String>? = null
    var facilities: List<Marker> = emptyList()
    var onFacilityClick: ((Facility) -> Unit)? = null
    var spotIds: Set<String>? = null
    var spots: List<Marker> = emptyList()
    var spotsById: Map<String, SpotItem> = emptyMap()
    var candidateMarks: List<CandidateMark> = emptyList()
    var candidates: List<Marker> = emptyList()
    var onCandidateClick: ((CandidateMark) -> Unit)? = null
    var onSpotClick: (SpotItem) -> Unit = {}
    var me: Marker? = null
    var route: Polyline? = null
    var walked: List<Polyline> = emptyList()
    var walkedParts: List<List<LatLon>>? = null
    var rode: List<Polyline> = emptyList()
    var rodeParts: List<List<LatLon>>? = null
    var fittedTo: List<LatLon>? = null
    /** The area [fitTo] shows, and whether the user has touched the map since, which ends the fitting. */
    var fitBox: BoundingBox? = null
    var fitHeld = false
    var fitWatched = false

    /** The height at the top of the map covered by cards, kept clear of [fitBox] when it is fitted. */
    var fitTopPx = 0
    val touchWatch = object : Overlay() {
        override fun onTouchEvent(event: MotionEvent, mapView: MapView): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_DOWN) fitHeld = true
            return false
        }
    }
    var tiles: MapTiles? = null
    var selectedId: String? = null
    var recenterRequests = 0

    /** The place last panned to, and the map's center that shows it below the cards ([placedTopPx] tall). */
    private var placed: GeoPoint? = null
    private var placedCenter: GeoPoint? = null
    private var placedTopPx = 0
    private var placedOrientation = 0f

    /** Pans to [point], shown in the middle of the map left below the [covered] top. */
    fun place(map: MapView, point: GeoPoint, covered: Int, glide: Boolean = true) {
        val center = centerBelowCovered(point, TileSystem.MapSize(map.zoomLevelDouble), map.mapOrientation, covered)
        placed = point
        placedCenter = center
        placedTopPx = covered
        placedOrientation = map.mapOrientation
        if (glide) map.controller.animateTo(center) else map.controller.setCenter(center)
    }

    /** Keeps the place panned to where it was shown when the cards' height or the map's turn changes, unless the user has panned away. */
    fun keepPlaced(map: MapView, covered: Int) {
        val point = placed ?: return
        if (covered == placedTopPx && map.mapOrientation == placedOrientation) return
        val gliding = map.isAnimating
        if (gliding || !map.isLayoutOccurred || isAt(map, placedCenter)) place(map, point, covered, glide = gliding) else placed = null
    }

    private fun isAt(map: MapView, center: GeoPoint?): Boolean {
        val world = TileSystem.MapSize(map.zoomLevelDouble)
        val tiles = MapView.getTileSystem()
        val now = map.mapCenter
        return center != null &&
            abs(tiles.getX01FromLongitude(now.longitude, true) - tiles.getX01FromLongitude(center.longitude, true)) * world < PANNED_PX &&
            abs(tiles.getY01FromLatitude(now.latitude, true) - tiles.getY01FromLatitude(center.latitude, true)) * world < PANNED_PX
    }

    private val headingIcons = HashMap<Int, Drawable>()
    private val spotIcons = HashMap<Pair<SpotGroup, Boolean>, Drawable>()

    /** A spot's dot in its group's color; made on first use. */
    fun spotIcon(context: Context, group: SpotGroup, selected: Boolean): Drawable =
        spotIcons.getOrPut(group to selected) { drawSpotIcon(context, group.color.toArgb(), selected) }

    /** The position dot with a beam toward [degrees]; one per [HEADING_STEP] degrees, made on first use. */
    fun headingIcon(context: Context, degrees: Float): Drawable {
        val step = ((degrees / HEADING_STEP).roundToInt() * HEADING_STEP) % 360
        return headingIcons.getOrPut(step) { drawHeadingIcon(context, step.toFloat()) }
    }
}

private const val HEADING_STEP = 5
/** The other spots while one is selected: still there to tap, but behind it. */
private const val FADED_ALPHA = 0.45f
/** Wait until panning or zooming pauses before asking for the attribution of the new area. */
private const val VIEWPORT_SETTLE_MS = 600L

/** Whether [parts] are the very lists [drawn] was made of. */
private fun sameParts(parts: List<List<LatLon>>, drawn: List<List<LatLon>>?): Boolean =
    drawn != null && parts.size == drawn.size && parts.indices.all { parts[it] === drawn[it] }

/**
 * The way gone, [parts], for the map: two lines side by side, as the companion and the user went, or one
 * dashed line for the parts by vehicle (platform RIDING R-9). Each is painted over a white edge, which keeps
 * it apart from the roads of the map. One layer of all the parts after another, so they meet cleanly.
 */
private fun wayLines(map: MapView, parts: List<List<LatLon>>, density: Float, dashed: Boolean): List<Polyline> {
    val points = parts.filter { it.size >= 2 }.map { part -> part.map { GeoPoint(it.lat, it.lon) } }
    fun layer(color: Int, widthDp: Float, dash: Boolean = false) = points.map { part ->
        Polyline(map).apply {
            outlinePaint.color = color
            outlinePaint.strokeWidth = widthDp * density
            outlinePaint.strokeCap = if (dash) Paint.Cap.BUTT else Paint.Cap.ROUND
            outlinePaint.strokeJoin = Paint.Join.ROUND
            if (dash) outlinePaint.pathEffect = DashPathEffect(floatArrayOf(8 * density, 6 * density), 0f)
            infoWindow = null
            setPoints(part)
        }
    }
    return if (dashed) layer(WAY_EDGE_COLOR, 5f) + layer(WAY_COLOR, 3f, dash = true)
    else layer(WAY_EDGE_COLOR, 9f) + layer(WAY_COLOR, 7f) + layer(WAY_GAP_COLOR, 2f)
}

/**
 * Zooms [map] to show [MapMarkers.fitBox], now if it has a size, and again each time its size
 * changes until the user touches it: the size settles after the first layout, as when a sheet
 * below the map is measured, and a fit to the first size leaves the way cut off.
 */
private fun fitTo(map: MapView, markers: MapMarkers, density: Float) {
    if (!markers.fitWatched) {
        markers.fitWatched = true
        map.addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
            if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) {
                // After the layout, not in the middle of it.
                map.post { if (!markers.fitHeld) markers.fitBox?.let { fitNow(map, it, density, markers.fitTopPx) } }
            }
        }
    }
    if (map.isLayoutOccurred) markers.fitBox?.let { fitNow(map, it, density, markers.fitTopPx) }
}

/**
 * Zooms [map] to show [box], no closer than its tiles go: osmdroid's own limit is far past them
 * (it draws them enlarged), so a short way would be shown blurred. A way that never moved is shown
 * at [POINT_ZOOM].
 */
private fun fitNow(map: MapView, box: BoundingBox, density: Float, coveredTop: Int = 0) {
    if (map.width == 0 || map.height == 0) return
    val tilesMax = map.tileProvider.tileSource.maximumZoomLevel.toDouble()
    if (box.latitudeSpan == 0.0 && box.longitudeSpanWithDateLine == 0.0) {
        map.controller.setZoom(min(POINT_ZOOM, tilesMax))
        map.controller.setCenter(box.centerWithDateLine)
        return
    }
    // On a small map, less room around the way, so there is room left to fit it in.
    val border = min((FIT_BORDER_DP * density).roundToInt(), min(map.width, map.height) / 4)
    map.zoomToBoundingBox(belowCovered(box, map.height - 2 * border, coveredTop), false, border, tilesMax, null)
}

/**
 * [box] stretched north so that, fitted into [height] pixels, it lies in the part below the [covered] top; at most
 * half the height is given up, so a tall cover doesn't shrink the box to nothing.
 */
internal fun belowCovered(box: BoundingBox, height: Int, covered: Int): BoundingBox {
    if (covered <= 0 || height <= 0) return box
    val visible = max(height - covered, height / 2)
    val north = box.latSouth + box.latitudeSpan * height / visible
    return BoundingBox(min(north, MAX_LATITUDE), box.lonEast, box.latSouth, box.lonWest)
}

/**
 * The center of a map [world] pixels around and turned by [orientation] degrees (osmdroid's, clockwise on the screen) that
 * shows [point] in the middle of the part below the [covered] top: half of it below the map's own middle.
 */
internal fun centerBelowCovered(point: GeoPoint, world: Double, orientation: Float, covered: Int): GeoPoint {
    if (covered <= 0) return point
    val tiles = TileSystemWebMercator()
    val down = covered / 2.0 / world
    val turn = Math.toRadians(orientation.toDouble())
    return GeoPoint(
        tiles.getLatitudeFromY01(tiles.getY01FromLatitude(point.latitude, true) - down * cos(turn), true),
        tiles.getLongitudeFromX01(tiles.getX01FromLongitude(point.longitude, true) - down * sin(turn), true),
    )
}

/** The map's center moves this little by rounding alone; farther, the user has panned. */
private const val PANNED_PX = 4

private const val MAX_LATITUDE = 85.0

/** A way that never moved: a few streets around it. */
private const val POINT_ZOOM = 17.0

/** Room around the way when the map fits it, so its ends aren't on the edge. */
private const val FIT_BORDER_DP = 32

private fun reportViewportOf(
    map: MapView, report: (zoom: Int, north: Double, south: Double, east: Double, west: Double) -> Unit,
) {
    if (map.width == 0 || map.height == 0) return
    val box = map.boundingBox
    report(map.zoomLevelDouble.toInt(), box.latNorth, box.latSouth, box.lonEast, box.lonWest)
}
private const val ROUTE_COLOR = 0xCC1E88E5.toInt()
/** The way gone: yorisoi's green, apart from the blue of the way ahead and the position dot. */
private const val WAY_COLOR = 0xFF2E7D32.toInt()
private const val WAY_GAP_COLOR = 0xFFFFFFFF.toInt()
private const val WAY_EDGE_COLOR = 0xD9FFFFFF.toInt()

/** A filled circle with a white rim: 16dp, or 26dp with a thicker rim when [selected]. */
private fun drawSpotIcon(context: Context, color: Int, selected: Boolean): Drawable {
    val d = context.resources.displayMetrics.density
    val size = ((if (selected) 26 else 16) * d).roundToInt()
    val rim = (if (selected) 3 else 2) * d
    val c = size / 2f
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawCircle(c, c, c, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = android.graphics.Color.WHITE })
    canvas.drawCircle(c, c, c - rim, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
    return BitmapDrawable(context.resources, bitmap)
}

/** A candidate's number in a dark green disc with a white rim, 28dp (REQ-REQUESTS F-10). */
private fun drawNumberIcon(context: Context, number: Int): Drawable {
    val d = context.resources.displayMetrics.density
    val size = (28 * d).roundToInt()
    val c = size / 2f
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawCircle(c, c, c, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE })
    canvas.drawCircle(c, c, c - 2 * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = CANDIDATE_COLOR })
    val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 15 * d
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    canvas.drawText(number.toString(), c, c - (text.descent() + text.ascent()) / 2, text)
    return BitmapDrawable(context.resources, bitmap)
}

private const val CANDIDATE_COLOR = 0xFF2E7D32.toInt()

/** Same dot as `me_dot`, with a fading beam behind it. Canvas rotation is clockwise, like compass degrees. */
private fun drawHeadingIcon(context: Context, degrees: Float): Drawable {
    val d = context.resources.displayMetrics.density
    val size = (56 * d).roundToInt()
    val c = size / 2f
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.save()
    canvas.rotate(degrees, c, c)
    val beam = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(c, c, c, 0x991E88E5.toInt(), 0x001E88E5, Shader.TileMode.CLAMP)
    }
    canvas.drawArc(RectF(0f, 0f, size.toFloat(), size.toFloat()), -90f - 30f, 60f, true, beam)
    canvas.restore()
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1E88E5.toInt() }
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 3 * d
    }
    val r = 10 * d - stroke.strokeWidth / 2
    canvas.drawCircle(c, c, r, fill)
    canvas.drawCircle(c, c, r, stroke)
    return BitmapDrawable(context.resources, bitmap)
}
