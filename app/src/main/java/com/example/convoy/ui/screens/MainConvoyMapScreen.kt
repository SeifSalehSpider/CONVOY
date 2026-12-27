package com.example.convoy.ui.screens

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.net.Uri
import android.preference.PreferenceManager
import android.speech.tts.TextToSpeech
import android.animation.ValueAnimator
import android.view.animation.DecelerateInterpolator
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PinDrop
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.convoy.model.ConvoyRole
import com.example.convoy.model.NearbyCategory
import com.example.convoy.model.hasCoordinates
import com.example.convoy.ui.components.ConvoySettingsDialog
import com.example.convoy.ui.components.VoiceCommunicationSheet
import com.example.convoy.viewmodel.ConvoyMapViewModel
import com.example.convoy.viewmodel.VoiceViewModel
import kotlinx.coroutines.launch
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.MapTileProviderBasic
import org.osmdroid.config.Configuration
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.BoundingBox
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.ScaleBarOverlay
import org.osmdroid.views.overlay.TilesOverlay
import org.osmdroid.views.overlay.compass.CompassOverlay
import org.osmdroid.views.overlay.compass.InternalCompassOrientationProvider
import com.example.convoy.repository.LocationRepository
import com.example.convoy.util.bearingDegrees
import com.example.convoy.util.cardinalDirection
import java.util.Locale

/** User-Agent واضح ومميز للتطبيق كما تشترط سياسات استخدام سيرفرات الخرائط. */
const val MAP_USER_AGENT = "CONVOY/1.0 (Android; com.example.convoy; contact: seifa2149@gmail.com)"

// ألوان ثيم الخريطة الداكن/النيون
private val MAP_BG_COLOR = AndroidColor.parseColor("#05060F")
private val NEON_ROUTE_GLOW = AndroidColor.parseColor("#557C3AED")
private val NEON_ROUTE_MID = AndroidColor.parseColor("#99A855F7")
private val NEON_ROUTE_CORE = AndroidColor.parseColor("#FFF5F3FF")
private const val VOICE_GUIDANCE_DISTANCE_METERS = 500.0
private const val ARRIVAL_VOICE_DISTANCE_METERS = 35.0

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainConvoyMapScreen(
    mapViewModel: ConvoyMapViewModel,
    voiceViewModel: VoiceViewModel,
    onLeaveConvoy: () -> Unit
) {
    val context = LocalContext.current
    val activeConvoy by mapViewModel.activeConvoy.collectAsState()
    val userLocation by mapViewModel.currentUserLocation.collectAsState()
    val currentRoute by mapViewModel.currentRoute.collectAsState()
    val routeAlternatives by mapViewModel.routeAlternatives.collectAsState()
    val selectedRouteIndex by mapViewModel.selectedRouteIndex.collectAsState()
    val routeError by mapViewModel.routeError.collectAsState()
    val destinationUpdateError by mapViewModel.destinationUpdateError.collectAsState()
    val isUpdatingDestination by mapViewModel.isUpdatingDestination.collectAsState()
    val upcomingInstruction by mapViewModel.upcomingInstruction.collectAsState()
    val distanceToNextTurn by mapViewModel.distanceToNextTurn.collectAsState()
    val remainingDistanceMeters by mapViewModel.remainingDistanceMeters.collectAsState()
    val remainingDurationSeconds by mapViewModel.remainingDurationSeconds.collectAsState()
    val isOffRoute by mapViewModel.isOffRoute.collectAsState()
    val hasArrived by mapViewModel.hasArrived.collectAsState()
    val isNavigationActive by mapViewModel.isNavigationActive.collectAsState()
    val isCalculatingRoute by mapViewModel.isCalculatingRoute.collectAsState()
    val placeResults by mapViewModel.placeResults.collectAsState()
    val placeSearchError by mapViewModel.placeSearchError.collectAsState()
    val isSearchingPlaces by mapViewModel.isSearchingPlaces.collectAsState()
    val nearbyPlaces by mapViewModel.nearbyPlaces.collectAsState()
    val nearbyCategory by mapViewModel.nearbyCategory.collectAsState()
    val isLoadingNearbyPlaces by mapViewModel.isLoadingNearbyPlaces.collectAsState()
    val nearbyPlacesError by mapViewModel.nearbyPlacesError.collectAsState()
    val separationWarning by mapViewModel.separationWarning.collectAsState()

    var showSetDestinationDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showVoiceSheet by remember { mutableStateOf(false) }
    var showNearbyServices by remember { mutableStateOf(false) }
    var isChoosingDestination by remember { mutableStateOf(false) }
    var selectedDestinationPoint by remember { mutableStateOf<GeoPoint?>(null) }
    var destName by remember { mutableStateOf("") }
    var destAddress by remember { mutableStateOf("") }
    var placeSearchQuery by remember { mutableStateOf("") }
    var destinationError by remember { mutableStateOf<String?>(null) }
    var nearbyActionError by remember { mutableStateOf<String?>(null) }
    var lastSpokenInstructionKey by remember { mutableStateOf<String?>(null) }
    var mapViewRef by remember { mutableStateOf<MapView?>(null) }
    val dynamicOverlays = remember { mutableListOf<Overlay>() }
    val memberMarkers = remember { mutableMapOf<String, Marker>() }
    val memberAnimations = remember { mutableMapOf<String, ValueAnimator>() }
    val memberTargets = remember { mutableMapOf<String, GeoPoint>() }
    val memberIcons = remember { mutableMapOf<Pair<Int, Boolean>, android.graphics.drawable.Drawable>() }
    var fittedConvoyId by remember { mutableStateOf<String?>(null) }
    var hasCenteredOnUserLocation by remember { mutableStateOf(false) }
    val uiScope = rememberCoroutineScope()
    var ttsInitialized by remember { mutableStateOf(false) }
    var ttsReady by remember { mutableStateOf(false) }
    var voiceGuidanceError by remember { mutableStateOf<String?>(null) }
    val textToSpeech = remember(context) {
        TextToSpeech(context) { status ->
            ttsInitialized = status == TextToSpeech.SUCCESS
            if (status != TextToSpeech.SUCCESS) {
                voiceGuidanceError = "Voice guidance could not be initialized"
            }
        }
    }

    DisposableEffect(textToSpeech) {
        onDispose {
            textToSpeech.stop()
            textToSpeech.shutdown()
        }
    }

    LaunchedEffect(ttsInitialized) {
        if (ttsInitialized) {
            val languageStatus = textToSpeech.setLanguage(Locale.ENGLISH)
            ttsReady = languageStatus != TextToSpeech.LANG_MISSING_DATA &&
                languageStatus != TextToSpeech.LANG_NOT_SUPPORTED
            voiceGuidanceError = if (ttsReady) null else "English voice data is unavailable on this device"
        }
    }

    LaunchedEffect(currentRoute) {
        // A new route (reroute or another alternative) should announce its maneuvers again,
        // even if a maneuver keeps the same wording as before.
        lastSpokenInstructionKey = null
    }

    LaunchedEffect(isNavigationActive, upcomingInstruction, distanceToNextTurn, ttsReady) {
        if (!isNavigationActive) {
            lastSpokenInstructionKey = null
            return@LaunchedEffect
        }
        val instruction = upcomingInstruction ?: return@LaunchedEffect
        val distance = distanceToNextTurn ?: return@LaunchedEffect
        val voiceThreshold = if (instruction.maneuverType == "arrive") {
            ARRIVAL_VOICE_DISTANCE_METERS
        } else {
            VOICE_GUIDANCE_DISTANCE_METERS
        }
        // Key by maneuver identity (position + wording), not by text alone: successive
        // unnamed turns can share the same text but must each be announced.
        val instructionKey = listOf(
            instruction.maneuverType,
            instruction.modifier,
            instruction.latitude.toString(),
            instruction.longitude.toString(),
            instruction.text
        ).joinToString("|")
        if (ttsReady &&
            distance <= voiceThreshold &&
            instructionKey != lastSpokenInstructionKey
        ) {
            textToSpeech.speak(instruction.text, TextToSpeech.QUEUE_FLUSH, null, "convoy-turn")
            lastSpokenInstructionKey = instructionKey
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, mapViewRef) {
        val map = mapViewRef
        if (map == null) {
            onDispose { }
        } else {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> map.onResume()
                    Lifecycle.Event.ON_PAUSE -> map.onPause()
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            map.onResume()
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
                memberAnimations.values.forEach(ValueAnimator::cancel)
                memberAnimations.clear()
                map.onPause()
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                Configuration.getInstance().apply {
                    load(ctx, PreferenceManager.getDefaultSharedPreferences(ctx))
                    userAgentValue = MAP_USER_AGENT
                }
                val cameraPreferences = PreferenceManager.getDefaultSharedPreferences(ctx)
                MapView(ctx).apply {
                    setTileSource(CONVOY_MAP_TILES.base)
                    setUseDataConnection(true)
                    setMultiTouchControls(true)
                    setBuiltInZoomControls(true)
                    setTilesScaledToDpi(true)
                    setBackgroundColor(MAP_BG_COLOR)
                    // لون خلفية الـ tiles وهي لسه بتتحمل (بدل الأبيض)
                    overlayManager.tilesOverlay.apply {
                        loadingBackgroundColor = MAP_BG_COLOR
                        loadingLineColor = AndroidColor.TRANSPARENT
                    }
                    // Optional label layer above the dark basemap and below route/markers.
                    CONVOY_MAP_TILES.labels?.let { labelTiles ->
                        overlays.add(
                            TilesOverlay(MapTileProviderBasic(ctx, labelTiles), ctx).apply {
                                loadingBackgroundColor = AndroidColor.TRANSPARENT
                                loadingLineColor = AndroidColor.TRANSPARENT
                            }
                        )
                    }
                    val savedLatitude = cameraPreferences.getString("map_last_latitude", null)?.toDoubleOrNull()
                    val savedLongitude = cameraPreferences.getString("map_last_longitude", null)?.toDoubleOrNull()
                    val savedZoom = cameraPreferences.getFloat("map_last_zoom", -1f)
                    if (savedLatitude != null && savedLongitude != null && savedZoom >= 5f) {
                        controller.setCenter(GeoPoint(savedLatitude, savedLongitude))
                        controller.setZoom(savedZoom.toDouble())
                    } else {
                        if (userLocation == null) {
                            controller.setCenter(GeoPoint(30.0444, 31.2357))
                            controller.setZoom(10.0)
                        } else {
                            controller.setCenter(GeoPoint(userLocation!!.latitude, userLocation!!.longitude))
                            controller.setZoom(16.0)
                        }
                    }

                    overlays.add(ScaleBarOverlay(this).apply {
                        setCentred(false)
                        setAlignRight(true)
                        getBarPaint().color = AndroidColor.WHITE
                        getTextPaint().color = AndroidColor.WHITE
                    })
                    overlays.add(
                        CompassOverlay(
                            ctx,
                            InternalCompassOrientationProvider(ctx),
                            this
                        ).apply {
                            enableCompass()
                        }
                    )
                    overlays.add(MapEventsOverlay(object : MapEventsReceiver {
                        override fun singleTapConfirmedHelper(point: GeoPoint): Boolean = false

                        override fun longPressHelper(point: GeoPoint): Boolean {
                            if (!isChoosingDestination || !mapViewModel.isLeader()) return false
                            selectedDestinationPoint = point
                            isChoosingDestination = false
                            showSetDestinationDialog = true
                            return true
                        }
                    }))
                    addMapListener(object : MapListener {
                        private fun saveViewport() {
                            val center = mapCenter as? GeoPoint ?: return
                            cameraPreferences.edit()
                                .putString("map_last_latitude", center.latitude.toString())
                                .putString("map_last_longitude", center.longitude.toString())
                                .putFloat("map_last_zoom", zoomLevelDouble.toFloat())
                                .apply()
                        }

                        override fun onScroll(event: ScrollEvent?): Boolean {
                            saveViewport()
                            return false
                        }

                        override fun onZoom(event: ZoomEvent?): Boolean {
                            saveViewport()
                            return false
                        }
                    })
                    mapViewRef = this
                }
            },
            update = { mapView ->
                // osmdroid markers initialize their default info window from
                // MapViewRepository. AndroidView.update may run before the view is
                // attached, while that repository is still null.
                if (!mapView.isAttachedToWindow) {
                    mapView.post { mapView.invalidate() }
                    return@AndroidView
                }

                if (userLocation != null &&
                    !hasCenteredOnUserLocation &&
                    (userLocation!!.latitude != 0.0 || userLocation!!.longitude != 0.0)
                ) {
                    hasCenteredOnUserLocation = true
                    mapView.post {
                        val point = GeoPoint(userLocation!!.latitude, userLocation!!.longitude)
                        mapView.controller.animateTo(point)
                        mapView.controller.setZoom(16.5)
                        mapView.invalidate()
                    }
                }

                dynamicOverlays.forEach(mapView.overlays::remove)
                dynamicOverlays.clear()

                currentRoute?.takeIf { it.points.isNotEmpty() }?.let { route ->
                    val routePoints = route.points.map { GeoPoint(it.latitude, it.longitude) }
                    val glowScale = context.resources.displayMetrics.density
                    // 3 طبقات فوق بعض: توهج عريض شفاف -> خط بنفسجي -> قلب فاتح = شكل نيون
                    listOf(
                        Triple(NEON_ROUTE_GLOW, 26f * glowScale, 90f),
                        Triple(NEON_ROUTE_MID, 13f * glowScale, 140f),
                        Triple(NEON_ROUTE_CORE, 4.5f * glowScale, 255f)
                    ).forEach { (color, width, _) ->
                        val polyline = Polyline(mapView).apply {
                            outlinePaint.color = color
                            outlinePaint.strokeWidth = width
                            outlinePaint.strokeCap = Paint.Cap.ROUND
                            outlinePaint.strokeJoin = Paint.Join.ROUND
                            setPoints(routePoints)
                        }
                        dynamicOverlays.add(polyline)
                        mapView.overlays.add(polyline)
                    }
                }

                activeConvoy?.destination?.takeIf { it.hasCoordinates() }?.let { destination ->
                    val marker = Marker(mapView).apply {
                        position = GeoPoint(destination.latitude, destination.longitude)
                        title = "DESTINATION: ${destination.name}"
                        snippet = destination.address
                        icon = createDestinationFlag(context)
                        setAnchor(0.5f, 0.84f)
                    }
                    dynamicOverlays.add(marker)
                    mapView.overlays.add(marker)
                }

                activeConvoy?.destination?.stops?.forEachIndexed { index, stop ->
                    val marker = Marker(mapView).apply {
                        position = GeoPoint(stop.latitude, stop.longitude)
                        title = "STOP ${index + 1}: ${stop.name}"
                        snippet = stop.address
                        icon = createCheckpointMarker(context, "${index + 1}")
                        setAnchor(0.5f, 0.5f)
                    }
                    dynamicOverlays.add(marker)
                    mapView.overlays.add(marker)
                }

                nearbyPlaces.forEach { place ->
                    val marker = Marker(mapView).apply {
                        position = GeoPoint(place.latitude, place.longitude)
                        title = place.name
                        snippet = place.category.label
                        icon = createNearbyServiceMarker(context, place.category)
                        setAnchor(0.5f, 0.5f)
                    }
                    dynamicOverlays.add(marker)
                    mapView.overlays.add(marker)
                }

                val locatedMembers = activeConvoy?.members?.values
                    ?.mapNotNull { member -> member.location?.let { member to it } }
                    .orEmpty()
                val visibleMemberIds = locatedMembers.mapTo(mutableSetOf()) { it.first.userId }
                (memberMarkers.keys - visibleMemberIds).forEach { userId ->
                    memberAnimations.remove(userId)?.cancel()
                    memberTargets.remove(userId)
                    memberMarkers.remove(userId)?.let(mapView.overlays::remove)
                }

                locatedMembers.forEach { (member, location) ->
                    val userId = member.userId
                    val isLeader = member.role == ConvoyRole.LEADER
                    val speedKmh = (location.speed * 3.6f).toInt()
                    val markerColor = memberColorFor(userId.ifBlank { member.username })
                    val target = GeoPoint(location.latitude, location.longitude)
                    val marker = memberMarkers[userId] ?: Marker(mapView).also { newMarker ->
                        newMarker.position = target
                        newMarker.title = member.username
                        newMarker.setAnchor(0.5f, 0.5f)
                        memberMarkers[userId] = newMarker
                        mapView.overlays.add(newMarker)
                    }
                    marker.title = "${member.username}${if (isLeader) " • LEADER" else ""}"
                    marker.snippet = "${member.vehicleInfo} • $speedKmh km/h"
                    marker.icon = memberIcons.getOrPut(markerColor to isLeader) {
                        createCarMarker(context, markerColor, isLeader)
                    }
                    val rotationDelta = (location.heading - marker.rotation + 540f) % 360f - 180f
                    marker.rotation = (marker.rotation + rotationDelta * 0.4f + 360f) % 360f

                    val previousTarget = memberTargets[userId]
                    if (previousTarget == null ||
                        LocationRepository.calculateDistanceMeters(
                            previousTarget.latitude,
                            previousTarget.longitude,
                            target.latitude,
                            target.longitude
                        ) > 1.0
                    ) {
                        memberAnimations.remove(userId)?.cancel()
                        val start = marker.position as? GeoPoint ?: target
                        memberTargets[userId] = target
                        if (LocationRepository.calculateDistanceMeters(
                                start.latitude, start.longitude, target.latitude, target.longitude
                            ) > 1.0
                        ) {
                            memberAnimations[userId] = ValueAnimator.ofFloat(0f, 1f).apply {
                                duration = 700L
                                interpolator = DecelerateInterpolator()
                                addUpdateListener { animation ->
                                    val fraction = animation.animatedValue as Float
                                    marker.position = GeoPoint(
                                        start.latitude + (target.latitude - start.latitude) * fraction,
                                        start.longitude + (target.longitude - start.longitude) * fraction
                                    )
                                    mapView.invalidate()
                                }
                                start()
                            }
                        } else {
                            marker.position = target
                        }
                    }
                }

                if (activeConvoy == null) fittedConvoyId = null
                val convoyId = activeConvoy?.convoyId
                val fitPoints = locatedMembers.map { (_, location) ->
                    GeoPoint(location.latitude, location.longitude)
                } + listOfNotNull(
                    activeConvoy?.destination?.takeIf { it.hasCoordinates() }?.let {
                        GeoPoint(it.latitude, it.longitude)
                    }
                ) + activeConvoy?.destination?.stops.orEmpty().map {
                    GeoPoint(it.latitude, it.longitude)
                }
                if (convoyId != null && convoyId != fittedConvoyId && fitPoints.isNotEmpty()) {
                    fittedConvoyId = convoyId
                    mapView.post {
                        val distinctPoints = fitPoints.distinctBy { "${it.latitude}:${it.longitude}" }
                        if (distinctPoints.size == 1) {
                            mapView.controller.setCenter(distinctPoints.first())
                            mapView.controller.setZoom(15.5)
                        } else {
                            mapView.zoomToBoundingBox(
                                BoundingBox.fromGeoPoints(distinctPoints),
                                true,
                                (48 * context.resources.displayMetrics.density).toInt()
                            )
                        }
                    }
                }
                mapView.invalidate()
            }
        )

        // Top HUD Bar: Group & Route Stats
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .align(Alignment.TopCenter),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF0B1020).copy(alpha = 0.92f)),
            shape = RoundedCornerShape(16.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = activeConvoy?.name ?: "Convoy Map",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                color = Color(0xFF7C3AED),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = activeConvoy?.invitationCode ?: "",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        val speedKmh = ((userLocation?.speed ?: 0f) * 3.6f).toInt()
                        Text(
                            text = "Speed: $speedKmh km/h • ${activeConvoy?.members?.size ?: 0} Active Drivers",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF94A3B8)
                        )
                    }

                    IconButton(onClick = { showSettingsDialog = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "Convoy Settings", tint = Color.White)
                    }
                }

                // Shared Destination Info Header if set
                activeConvoy?.destination?.let { dest ->
                    if (dest.name.isNotBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Divider(color = Color(0xFF334155))
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.PinDrop, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Column {
                                    Text(dest.name, fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp)
                                    currentRoute?.let { r ->
                                        val distance = remainingDistanceMeters ?: r.distanceMeters
                                        val duration = remainingDurationSeconds ?: r.durationSeconds
                                        Text(
                                            "${formatDistance(distance)} · ${formatDuration(duration)} remaining",
                                            color = Color(0xFFC4B5FD),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (routeAlternatives.size > 1) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(routeAlternatives.indices.toList()) { index ->
                            val route = routeAlternatives[index]
                            AssistChip(
                                onClick = { mapViewModel.selectRoute(index) },
                                label = {
                                    Text(
                                        "Route ${index + 1} · ${route.distanceKmString} · ${route.durationMinString}",
                                        fontSize = 11.sp
                                    )
                                },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = if (index == selectedRouteIndex) Color(0xFF5B21B6) else Color(0xFF151A33),
                                    labelColor = Color.White
                                )
                            )
                        }
                    }
                }

                if (isCalculatingRoute) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        color = Color(0xFFA855F7),
                        trackColor = Color(0xFF334155)
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = routeError != null || destinationUpdateError != null ||
                (isNavigationActive && voiceGuidanceError != null) ||
                isOffRoute || hasArrived ||
                (isNavigationActive && upcomingInstruction != null),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 155.dp, start = 16.dp, end = 16.dp)
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0B1020).copy(alpha = 0.96f)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    routeError?.let {
                        Text(it, color = Color(0xFFFCA5A5), fontSize = 12.sp)
                    }
                    destinationUpdateError?.let {
                        Text(it, color = Color(0xFFFCA5A5), fontSize = 12.sp)
                    }
                    if (isNavigationActive) voiceGuidanceError?.let {
                        Text(it, color = Color(0xFFFBBF24), fontSize = 12.sp)
                    }
                    if (isOffRoute) {
                        Text("Off route · recalculating", color = Color(0xFFFBBF24), fontWeight = FontWeight.Bold)
                    } else if (hasArrived) {
                        Text("You have arrived", color = Color(0xFF86EFAC), fontWeight = FontWeight.Bold)
                        if (mapViewModel.isLeader()) {
                            TextButton(onClick = {
                                mapViewModel.clearDestination { result ->
                                    result.onSuccess { mapViewModel.stopNavigation() }
                                }
                            }, enabled = !isUpdatingDestination) {
                                Text(
                                    if (isUpdatingDestination) "Ending trip…" else "End convoy trip",
                                    color = Color(0xFFC4B5FD)
                                )
                            }
                        }
                    } else if (isNavigationActive && upcomingInstruction != null) {
                        Text(upcomingInstruction!!.text, color = Color.White, fontWeight = FontWeight.Bold)
                        distanceToNextTurn?.let {
                            Text(formatDistance(it) + " to next turn", color = Color(0xFFCBD5E1), fontSize = 12.sp)
                        }
                    } else if (isNavigationActive) {
                        Text("No turn instructions available for this route", color = Color(0xFFFBBF24))
                    }
                }
            }
        }

        // Red Separation Warning Banner
        AnimatedVisibility(
            visible = separationWarning != null,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 130.dp, start = 16.dp, end = 16.dp)
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFDC2626)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = separationWarning ?: "",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = isChoosingDestination,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 130.dp, start = 16.dp, end = 16.dp)
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF7C3AED)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = "Long-press the map to pin the convoy destination",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        // Side Control Buttons (Recenter, Destination, Voice Toggle)
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FloatingActionButton(
                onClick = {
                    val points = activeConvoy?.members?.values
                        ?.mapNotNull { it.location?.let { loc -> GeoPoint(loc.latitude, loc.longitude) } }
                        .orEmpty() + listOfNotNull(
                        activeConvoy?.destination?.takeIf { it.hasCoordinates() }?.let {
                            GeoPoint(it.latitude, it.longitude)
                        }
                    )
                    val map = mapViewRef
                    if (map != null && points.isNotEmpty()) {
                        if (points.size == 1) {
                            map.controller.animateTo(points.first())
                            map.controller.setZoom(15.5)
                        } else {
                            map.zoomToBoundingBox(
                                BoundingBox.fromGeoPoints(points),
                                true,
                                (48 * context.resources.displayMetrics.density).toInt()
                            )
                        }
                    }
                },
                containerColor = Color(0xFF151A33),
                contentColor = Color(0xFFC4B5FD)
            ) {
                Icon(Icons.Default.ZoomOutMap, contentDescription = "Show whole convoy")
            }

            // Recenter Button
            FloatingActionButton(
                onClick = {
                    userLocation?.let { loc ->
                        mapViewRef?.controller?.animateTo(GeoPoint(loc.latitude, loc.longitude))
                        mapViewRef?.controller?.setZoom(16.5)
                    }
                },
                containerColor = Color(0xFF151A33),
                contentColor = Color(0xFFC4B5FD)
            ) {
                Icon(Icons.Default.MyLocation, contentDescription = "Recenter Map")
            }

            // Set Destination Button (Leader Only or viewable)
            if (mapViewModel.isLeader()) {
                FloatingActionButton(
                    onClick = {
                        selectedDestinationPoint = null
                        destName = ""
                        destAddress = ""
                        placeSearchQuery = ""
                        destinationError = null
                        mapViewModel.clearDestinationUpdateError()
                        mapViewModel.clearPlaceSearch()
                        showSetDestinationDialog = true
                    },
                    containerColor = Color(0xFF7C3AED),
                    contentColor = Color.White
                ) {
                    Icon(Icons.Default.Directions, contentDescription = "Set Convoy Destination")
                }
            }

            if (activeConvoy?.destination != null) {
                FloatingActionButton(
                    onClick = {
                        if (isNavigationActive) mapViewModel.stopNavigation()
                        else mapViewModel.startNavigation()
                    },
                    containerColor = if (isNavigationActive) Color(0xFF15803D) else Color(0xFF312E81),
                    contentColor = Color.White
                ) {
                    Icon(
                        Icons.Default.DirectionsCar,
                        contentDescription = if (isNavigationActive) "Stop navigation" else "Start turn-by-turn navigation"
                    )
                }
            }

            FloatingActionButton(
                onClick = {
                    nearbyActionError = null
                    showNearbyServices = true
                    mapViewModel.searchNearbyServices(NearbyCategory.FUEL)
                },
                containerColor = Color(0xFF0F3B4A),
                contentColor = Color(0xFF67E8F9)
            ) {
                Icon(Icons.Default.PinDrop, contentDescription = "Find nearby services")
            }

            // PTT / Voice Channel Toggle Button
            FloatingActionButton(
                onClick = { showVoiceSheet = !showVoiceSheet },
                containerColor = if (showVoiceSheet) Color(0xFF15803D) else Color(0xFF221F45),
                contentColor = Color.White
            ) {
                Icon(Icons.Default.Mic, contentDescription = "Voice Channel")
            }
        }

        // Driving Bottom Panel: Convoy Members Quick Strip
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(bottom = if (showVoiceSheet) 240.dp else 16.dp, start = 16.dp, end = 16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF0B1020).copy(alpha = 0.95f)),
            shape = RoundedCornerShape(20.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("Convoy Members", color = Color(0xFF94A3B8), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(activeConvoy?.members?.values?.toList() ?: emptyList()) { member ->
                        Surface(
                            color = Color(0xFF151A33),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(if (member.isOnline) Color(0xFF22C55E) else Color(0xFF64748B))
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(member.username, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        if (member.role == ConvoyRole.LEADER) {
                                            Spacer(modifier = Modifier.width(2.dp))
                                            Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(12.dp))
                                        }
                                    }
                                    val spd = ((member.location?.speed ?: 0f) * 3.6f).toInt()
                                    Text("$spd km/h", color = Color(0xFF94A3B8), fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }

                // Attribution once, outside the members list (required by the map provider).
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = CONVOY_MAP_TILES.attribution,
                    color = Color(0xFFC4B5FD),
                    fontSize = 10.sp,
                    modifier = Modifier
                        .align(Alignment.End)
                        .clickable {
                            context.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse(CONVOY_MAP_TILES.attributionUrl)
                                )
                            )
                        }
                )
            }
        }

        // Voice Communication Sheet Overlay
        AnimatedVisibility(
            visible = showVoiceSheet,
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            VoiceCommunicationSheet(viewModel = voiceViewModel)
        }
    }

    // Leader Destination Selection Dialog
    if (showSetDestinationDialog) {
        AlertDialog(
            onDismissRequest = {
                showSetDestinationDialog = false
                isChoosingDestination = false
            },
            title = { Text("Set Shared Convoy Destination", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 480.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = selectedDestinationPoint?.let {
                            "Pinned at %.5f, %.5f".format(it.latitude, it.longitude)
                        } ?: "Search by name or long-press the map to choose a location.",
                        color = Color(0xFF94A3B8),
                        fontSize = 13.sp
                    )

                    val currentLocation = userLocation
                    if (currentLocation != null) {
                        TextButton(
                            onClick = {
                                selectedDestinationPoint = GeoPoint(currentLocation.latitude, currentLocation.longitude)
                                if (destName.isBlank()) destName = "My current location"
                                if (destAddress.isBlank()) {
                                    destAddress = "%.5f, %.5f".format(
                                        currentLocation.latitude,
                                        currentLocation.longitude
                                    )
                                }
                                destinationError = null
                            },
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text("Use my current location", color = Color(0xFFC4B5FD))
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = placeSearchQuery,
                            onValueChange = { placeSearchQuery = it },
                            label = { Text("Search a place") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFFC4B5FD),
                                unfocusedBorderColor = Color(0xFF64748B),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            )
                        )
                        IconButton(
                            onClick = { mapViewModel.searchPlaces(context, placeSearchQuery) },
                            enabled = !isSearchingPlaces
                        ) {
                            if (isSearchingPlaces) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    color = Color(0xFFC4B5FD),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Default.Search, contentDescription = "Search places", tint = Color.White)
                            }
                        }
                    }

                    placeSearchError?.let {
                        Text(it, color = Color(0xFFFCA5A5), fontSize = 12.sp)
                    }
                    destinationUpdateError?.let {
                        Text(it, color = Color(0xFFFCA5A5), fontSize = 12.sp)
                    }
                    if (!isSearchingPlaces && placeResults.isEmpty() &&
                        placeSearchQuery.isNotBlank() && placeSearchError == null
                    ) {
                        Text("No matching places found.", color = Color(0xFF94A3B8), fontSize = 12.sp)
                    }
                    placeResults.forEach { result ->
                        TextButton(
                            onClick = {
                                selectedDestinationPoint = GeoPoint(result.latitude, result.longitude)
                                destName = result.name
                                destAddress = result.address
                                destinationError = null
                                mapViewModel.clearPlaceSearch()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(result.name, color = Color.White, fontWeight = FontWeight.Bold)
                                if (result.address.isNotBlank()) {
                                    Text(result.address, color = Color(0xFF94A3B8), fontSize = 11.sp)
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = destName,
                        onValueChange = { destName = it },
                        label = { Text("Destination Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFFC4B5FD),
                            unfocusedBorderColor = Color(0xFF64748B),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        )
                    )

                    OutlinedTextField(
                        value = destAddress,
                        onValueChange = { destAddress = it },
                        label = { Text("Address / Details") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFFC4B5FD),
                            unfocusedBorderColor = Color(0xFF64748B),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        )
                    )
                    destinationError?.let {
                        Text(it, color = Color(0xFFFCA5A5), fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(
                        onClick = {
                            showSetDestinationDialog = false
                            isChoosingDestination = true
                        }
                    ) {
                        Text("Choose on map", color = Color(0xFFC4B5FD))
                    }
                    Button(
                        onClick = {
                            val point = selectedDestinationPoint
                            if (point == null) {
                                destinationError = "Choose a location on the map or search for a place first."
                            } else {
                                mapViewModel.setDestination(
                                    destName.ifBlank { "Group Destination" },
                                    destAddress,
                                    point.latitude,
                                    point.longitude
                                ) { result ->
                                    result.onSuccess {
                                        showSetDestinationDialog = false
                                        isChoosingDestination = false
                                    }.onFailure {
                                        destinationError = it.message ?: "Could not set the shared destination"
                                    }
                                }
                            }
                        },
                        enabled = !isUpdatingDestination,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED))
                    ) {
                        Text(
                            if (isUpdatingDestination) "Sharing…" else "Set & Broadcast",
                            color = Color.White
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showSetDestinationDialog = false
                    isChoosingDestination = false
                }) {
                    Text("Cancel", color = Color(0xFF94A3B8))
                }
            },
            containerColor = Color(0xFF0B1020)
        )
    }

    if (showNearbyServices) {
        ModalBottomSheet(
            onDismissRequest = {
                showNearbyServices = false
                nearbyActionError = null
            },
            containerColor = Color(0xFF0B1020),
            contentColor = Color.White
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 620.dp)
                    .padding(horizontal = 16.dp)
            ) {
                Text("Nearby services", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                Spacer(Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(NearbyCategory.values().toList()) { category ->
                        FilterChip(
                            selected = nearbyCategory == category,
                            onClick = {
                                nearbyActionError = null
                                mapViewModel.searchNearbyServices(category)
                            },
                            label = { Text(category.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF5B21B6),
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (isLoadingNearbyPlaces) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = Color(0xFF67E8F9),
                        trackColor = Color(0xFF334155)
                    )
                }
                nearbyPlacesError?.let {
                    Text(it, color = Color(0xFFFCA5A5), fontSize = 12.sp)
                }
                nearbyActionError?.let {
                    Text(it, color = Color(0xFFFCA5A5), fontSize = 12.sp)
                }
                if (nearbyPlaces.isEmpty() && !isLoadingNearbyPlaces && nearbyPlacesError == null) {
                    Text(
                        "No ${nearbyCategory.label.lowercase()} found nearby.",
                        color = Color(0xFF94A3B8),
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }
                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(nearbyPlaces, key = { "${it.category}:${it.id}" }) { place ->
                        val location = userLocation
                        val distance = location?.let {
                            LocationRepository.calculateDistanceMeters(
                                it.latitude, it.longitude, place.latitude, place.longitude
                            )
                        }
                        val direction = location?.let {
                            cardinalDirection(
                                bearingDegrees(it.latitude, it.longitude, place.latitude, place.longitude)
                            )
                        }
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF151A33)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                Text(place.name, fontWeight = FontWeight.Bold)
                                Text(
                                    listOfNotNull(
                                        distance?.let(::formatDistance),
                                        direction
                                    ).joinToString(" · "),
                                    color = Color(0xFF67E8F9),
                                    fontSize = 12.sp
                                )
                                if (place.openingHours.isNotBlank()) {
                                    Text(
                                        "Hours: ${place.openingHours}",
                                        color = Color(0xFF94A3B8),
                                        fontSize = 11.sp
                                    )
                                }
                                if (place.address.isNotBlank()) {
                                    Text(place.address, color = Color(0xFF94A3B8), fontSize = 11.sp)
                                }
                                if (mapViewModel.isLeader()) {
                                    TextButton(
                                        onClick = {
                                            nearbyActionError = null
                                            uiScope.launch {
                                                mapViewModel.addNearbyPlaceAsStop(
                                                    place.name,
                                                    place.address,
                                                    place.latitude,
                                                    place.longitude
                                                ).onSuccess {
                                                    showNearbyServices = false
                                                }.onFailure {
                                                    nearbyActionError = it.message ?: "Could not add this stop"
                                                }
                                            }
                                        },
                                        enabled = !isUpdatingDestination,
                                        contentPadding = PaddingValues(horizontal = 0.dp)
                                    ) {
                                        Text(
                                            if (isUpdatingDestination) "Sharing…" else "Add as convoy stop",
                                            color = Color(0xFFC4B5FD)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Convoy Settings Dialog
    if (showSettingsDialog && activeConvoy != null) {
        ConvoySettingsDialog(
            convoy = activeConvoy!!,
            isLeader = mapViewModel.isLeader(),
            onDismiss = { showSettingsDialog = false },
            onTransferLeadership = { newLeaderId ->
                mapViewModel.transferLeadership(newLeaderId)
            },
            onLeaveConvoy = {
                showSettingsDialog = false
                mapViewModel.leaveConvoy(onLeaveConvoy)
            }
        )
    }
}

private fun formatDistance(meters: Double): String =
    if (meters < 1_000.0) {
        "${meters.toInt()} m"
    } else {
        "%.1f km".format(meters / 1_000.0)
    }

private fun formatDuration(seconds: Double): String {
    val minutes = (seconds / 60.0).toInt().coerceAtLeast(0)
    return if (minutes < 60) {
        "$minutes min"
    } else {
        "${minutes / 60} h ${minutes % 60} min"
    }
}
