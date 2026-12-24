package com.example.convoy.ui.screens

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.net.Uri
import android.preference.PreferenceManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PinDrop
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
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
import com.example.convoy.model.ConvoyRole
import com.example.convoy.ui.components.ConvoySettingsDialog
import com.example.convoy.ui.components.VoiceCommunicationSheet
import com.example.convoy.viewmodel.ConvoyMapViewModel
import com.example.convoy.viewmodel.VoiceViewModel
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.MapTileProviderBasic
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.ScaleBarOverlay
import org.osmdroid.views.overlay.TilesOverlay
import org.osmdroid.views.overlay.compass.CompassOverlay
import org.osmdroid.views.overlay.compass.InternalCompassOrientationProvider

/** User-Agent واضح ومميز للتطبيق كما تشترط سياسات استخدام سيرفرات الخرائط. */
const val MAP_USER_AGENT = "CONVOY/1.0 (Android; com.example.convoy; contact: support@convoy.app)"

// ألوان ثيم الخريطة الداكن/النيون
private val MAP_BG_COLOR = AndroidColor.parseColor("#05060F")
private val NEON_ROUTE_GLOW = AndroidColor.parseColor("#557C3AED")
private val NEON_ROUTE_MID = AndroidColor.parseColor("#99A855F7")
private val NEON_ROUTE_CORE = AndroidColor.parseColor("#FFF5F3FF")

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
    val separationWarning by mapViewModel.separationWarning.collectAsState()

    var showSetDestinationDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showVoiceSheet by remember { mutableStateOf(false) }
    var isChoosingDestination by remember { mutableStateOf(false) }
    var selectedDestinationPoint by remember { mutableStateOf<GeoPoint?>(null) }
    var destName by remember { mutableStateOf("") }
    var destAddress by remember { mutableStateOf("") }
    var mapViewRef by remember { mutableStateOf<MapView?>(null) }
    val dynamicOverlays = remember { mutableListOf<Overlay>() }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                Configuration.getInstance().apply {
                    load(ctx, PreferenceManager.getDefaultSharedPreferences(ctx))
                    userAgentValue = MAP_USER_AGENT
                }
                MapView(ctx).apply {
                    setTileSource(DARK_MAP_TILES)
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
                    controller.setZoom(if (userLocation == null) 2.0 else 16.0)
                    userLocation?.let { controller.setCenter(GeoPoint(it.latitude, it.longitude)) }

                    // طبقة أسماء الأماكن فوق الخلفية الداكنة وتحت الخط والماركرات
                    overlays.add(
                        TilesOverlay(MapTileProviderBasic(ctx, DARK_MAP_LABELS), ctx).apply {
                            loadingBackgroundColor = AndroidColor.TRANSPARENT
                            loadingLineColor = AndroidColor.TRANSPARENT
                        }
                    )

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
                    mapViewRef = this
                }
            },
            update = { mapView ->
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

                activeConvoy?.destination?.takeIf { it.latitude != 0.0 }?.let { destination ->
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

                activeConvoy?.members?.values?.forEach { member ->
                    member.location?.let { location ->
                        val isLeader = member.role == ConvoyRole.LEADER
                        val speedKmh = (location.speed * 3.6f).toInt()
                        val markerColor = memberColorFor(member.userId.ifBlank { member.username })
                        val marker = Marker(mapView).apply {
                            position = GeoPoint(location.latitude, location.longitude)
                            title = "${member.username} ${if (isLeader) "★ LEADER" else ""}"
                            snippet = "${member.vehicleInfo} • $speedKmh km/h"
                            icon = createMemberMarker(
                                context = context,
                                username = member.username,
                                speedKmh = speedKmh,
                                ringColor = markerColor,
                                isLeader = isLeader
                            )
                            setAnchor(0.5f, 0.36f)
                        }
                        dynamicOverlays.add(marker)
                        mapView.overlays.add(marker)
                    }
                }

                if (mapView.zoomLevelDouble < 5.0) {
                    userLocation?.let { location ->
                        mapView.controller.setCenter(GeoPoint(location.latitude, location.longitude))
                        mapView.controller.setZoom(16.0)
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
                                        Text("${r.distanceKmString} (${r.durationMinString})", color = Color(0xFFC4B5FD), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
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
                        showSetDestinationDialog = true
                    },
                    containerColor = Color(0xFF7C3AED),
                    contentColor = Color.White
                ) {
                    Icon(Icons.Default.Directions, contentDescription = "Set Convoy Destination")
                }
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

                // Attribution once, outside the members list (required by OSM).
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "© OpenStreetMap contributors",
                    color = Color(0xFFC4B5FD),
                    fontSize = 10.sp,
                    modifier = Modifier
                        .align(Alignment.End)
                        .clickable {
                            context.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://www.openstreetmap.org/copyright")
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
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = selectedDestinationPoint?.let {
                            "Pinned at %.5f, %.5f".format(it.latitude, it.longitude)
                        } ?: "Choose a point on the map or use your current location as a starting point.",
                        color = Color(0xFF94A3B8),
                        fontSize = 13.sp
                    )

                    OutlinedTextField(
                        value = destName,
                        onValueChange = { destName = it },
                        label = { Text("Destination Name (e.g. Grand Beach)") },
                        singleLine = true,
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
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFFC4B5FD),
                            unfocusedBorderColor = Color(0xFF64748B),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        )
                    )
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
                                ?: userLocation?.let {
                                    GeoPoint(it.latitude + 0.05, it.longitude + 0.05)
                                }
                                ?: GeoPoint(37.7749, -122.4194)
                            mapViewModel.setDestination(
                                destName.ifBlank { "Group Destination" },
                                destAddress,
                                point.latitude,
                                point.longitude
                            )
                            showSetDestinationDialog = false
                            isChoosingDestination = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED))
                    ) {
                        Text("Set & Broadcast", color = Color.White)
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
