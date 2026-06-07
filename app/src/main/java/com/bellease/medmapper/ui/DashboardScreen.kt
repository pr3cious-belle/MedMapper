package com.bellease.medmapper.ui

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Paint
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.createBitmap
import com.bellease.medmapper.FacilitySummary
import com.bellease.medmapper.MainViewModel
import com.bellease.medmapper.R
import com.google.android.gms.maps.MapsInitializer
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.*
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(viewModel: MainViewModel) {
    val user by viewModel.user.collectAsState()
    val facilities by viewModel.facilities.collectAsState()
    val nearbyFacilities by viewModel.nearbyFacilities.collectAsState()
    val loading by viewModel.facilitiesLoading.collectAsState()
    val userLocation by viewModel.userLocation.collectAsState()
    
    var showProfileDialog by remember { mutableStateOf(value = false) }
    var selectedTab by remember { mutableIntStateOf(0) }
    val profileColor = remember { pastelColor() }
    val context = LocalContext.current

    // Request location permission on entry
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { permissions ->
        if (permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
            viewModel.fetchRealLocation()
        }
    }

    LaunchedEffect(Unit) {
        MapsInitializer.initialize(context)
        launcher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            ),
        )
    }

    // Core features: Home, Search, Map, Favorites
    val navItems = listOf(
        "Home" to Icons.Default.Home,
        "Search" to Icons.Default.Search,
        "Map" to Icons.Default.Place,
        "Favorites" to Icons.Default.Favorite,
    )

    var searchQuery by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            Column(
                modifier = Modifier
                    .statusBarsPadding()
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.mm_logo),
                        contentDescription = "MedMapper Logo",
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "MedMapper",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                ProfileCard(
                    name = user?.fullName ?: "Guest",
                    color = profileColor,
                ) { showProfileDialog = true }
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
            ) {
                navItems.forEachIndexed { index, (label, icon) ->
                    NavigationBarItem(
                        icon = { Icon(icon, contentDescription = label) },
                        label = { Text(label) },
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                        ),
                    )
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .padding(horizontal = 16.dp),
        ) {
            when (selectedTab) {
                0 -> HomeContent(loading, nearbyFacilities, onRefresh = { viewModel.fetchRealLocation() }, viewModel::toggleFavorite)
                1 -> SearchContent(searchQuery, { searchQuery = it }, loading, facilities, viewModel::toggleFavorite)
                2 -> MapContent(facilities, userLocation)
                3 -> FavoritesContent(loading, facilities, viewModel::toggleFavorite)
            }
        }
    }

    if (showProfileDialog) {
        ProfileDialog(
            viewModel = viewModel,
            profileColor = profileColor,
            onDismiss = { showProfileDialog = false },
        )
    }
}

@Composable
private fun ProfileCard(name: String, color: Color, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Avatar(color = color, size = 42.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "View profile",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            )
        }
    }
}

@Composable
private fun Avatar(color: Color, size: androidx.compose.ui.unit.Dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(color),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Default.Person,
            contentDescription = "Profile",
            tint = Color.White,
            modifier = Modifier.size(size * 0.6f),
        )
    }
}

@Composable
private fun SearchContent(
    query: String,
    onQueryChange: (String) -> Unit,
    loading: Boolean,
    facilities: List<FacilitySummary>,
    onToggleFavorite: (String) -> Unit
) {
    val filtered = remember(query, facilities) {
        if (query.isBlank()) facilities
        else facilities.filter {
            it.facility.name.contains(query, ignoreCase = true) ||
            it.facility.type.contains(query, ignoreCase = true) ||
            it.facility.address.contains(query, ignoreCase = true) ||
            it.serviceNames.any { s -> s.contains(query, ignoreCase = true) }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            placeholder = { Text("Search nearby facilities...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Default.Close, contentDescription = "Clear")
                    }
                }
            },
            shape = RoundedCornerShape(12.dp),
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                focusedLabelColor = MaterialTheme.colorScheme.primary,
            )
        )

        if (loading) {
            LazyColumn { items(3) { SkeletonCard(); Spacer(modifier = Modifier.height(16.dp)) } }
        } else if (filtered.isEmpty()) {
            PlaceholderScreen(Icons.Default.Search, "No facilities found matching \"$query\"")
        } else {
            LazyColumn {
                items(filtered, key = { it.facility.id }) { s ->
                    FacilityCard(s, onToggleFavorite)
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun MapContent(facilities: List<FacilitySummary>, userLocation: Pair<Double, Double>?) {
    val defaultLocation = LatLng(14.5995, 120.9842) // Manila
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(
            userLocation?.let { LatLng(it.first, it.second) } ?: defaultLocation, 
            13f
        )
    }

    // Safely create dot descriptors only when Maps SDK is ready
    var blueDot by remember { mutableStateOf<BitmapDescriptor?>(null) }
    var redDot by remember { mutableStateOf<BitmapDescriptor?>(null) }

    LaunchedEffect(Unit) {
        try {
            // Increased size for maximum persistence at high zoom levels
            blueDot = createDotMarker(Color(0xFF2196F3), 160) 
            redDot = createDotMarker(Color(0xFFE53935), 160)
        } catch (_: Exception) {
            // Fallback to default markers
        }
    }

    LaunchedEffect(userLocation) {
        userLocation?.let {
            cameraPositionState.animate(
                CameraUpdateFactory.newLatLngZoom(LatLng(it.first, it.second), 11f)
            )
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        GoogleMap(
            modifier = Modifier.fillMaxSize(),
            cameraPositionState = cameraPositionState,
            properties = MapProperties(
                isMyLocationEnabled = userLocation != null,
                mapType = MapType.NORMAL
            ),
            uiSettings = MapUiSettings(
                zoomControlsEnabled = true,
                compassEnabled = true,
                myLocationButtonEnabled = true
            )
        ) {
            userLocation?.let {
                Circle(
                    center = LatLng(it.first, it.second),
                    radius = 50000.0,
                    fillColor = Color(0x112196F3),
                    strokeColor = Color(0x332196F3),
                    strokeWidth = 2f
                )
            }

            facilities.forEach { summary ->
                val lat = summary.facility.latitude
                val lng = summary.facility.longitude
                if ((lat != null) && (lng != null)) {
                    Marker(
                        state = MarkerState(position = LatLng(lat, lng)),
                        title = summary.facility.name,
                        snippet = "${summary.facility.type} - Tap for details",
                        icon = if (summary.facility.isVerified) {
                            blueDot ?: BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)
                        } else {
                            redDot ?: BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_RED)
                        },
                        anchor = androidx.compose.ui.geometry.Offset(0.5f, 0.5f), // Center the dot
                        zIndex = 500f, // Force markers to be on top of EVERYTHING
                        flat = false // Keep them facing the screen always
                    )
                }
            }
        }
    }
}

/** Creates a small circular dot icon with a white cross for the map. */
private fun createDotMarker(color: Color, size: Int): BitmapDescriptor {
    val bitmap = createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    
    // 1. Draw a subtle dark shadow for depth (highly visible zoomed out)
    val shadowPaint = Paint().apply {
        this.color = android.graphics.Color.BLACK
        alpha = 100
        style = Paint.Style.FILL
        isAntiAlias = true
    }
    val center = size / 2f
    canvas.drawCircle(center, center + (size / 20f), size / 2.2f, shadowPaint)

    // 2. Draw the thick white outer ring
    val borderPaint = Paint().apply {
        this.color = android.graphics.Color.WHITE
        style = Paint.Style.FILL
        isAntiAlias = true
    }
    canvas.drawCircle(center, center, size / 2.3f, borderPaint)

    // 3. Draw the main colored circle
    val paint = Paint().apply {
        this.color = color.toArgb()
        style = Paint.Style.FILL
        isAntiAlias = true
    }
    val innerRadius = size / 3.2f
    canvas.drawCircle(center, center, innerRadius, paint)
    
    // 4. Draw bold white medical cross in center
    paint.color = android.graphics.Color.WHITE
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = size / 8f // Very thick for visibility
    paint.strokeCap = Paint.Cap.ROUND
    val crossSize = innerRadius / 1.6f
    canvas.drawLine(center - crossSize, center, center + crossSize, center, paint)
    canvas.drawLine(center, center - crossSize, center, center + crossSize, paint)
    
    return BitmapDescriptorFactory.fromBitmap(bitmap)
}

@Composable
private fun FavoritesContent(
    loading: Boolean,
    facilities: List<FacilitySummary>,
    onToggleFavorite: (String) -> Unit
) {
    val favs = remember(facilities) { facilities.filter { it.isFavorite } }

    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = "Your Favorites",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(vertical = 16.dp)
        )

        if (loading) {
            LazyColumn { items(2) { SkeletonCard(); Spacer(modifier = Modifier.height(16.dp)) } }
        } else if (favs.isEmpty()) {
            PlaceholderScreen(Icons.Default.FavoriteBorder, "You haven't marked any favorites yet")
        } else {
            LazyColumn {
                items(favs, key = { it.facility.id }) { s ->
                    FacilityCard(s, onToggleFavorite)
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun HomeContent(
    loading: Boolean,
    nearbyFacilities: List<FacilitySummary>,
    onRefresh: () -> Unit,
    onToggleFavorite: (String) -> Unit,
) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            Column(modifier = Modifier.padding(vertical = 16.dp)) {
                Text(text = "Nearby facilities", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = "Showing hospitals within 50km of you.",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        if (loading) {
            items(4) { SkeletonCard(); Spacer(modifier = Modifier.height(16.dp)) }
        } else if (nearbyFacilities.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 100.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Default.LocationOn,
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        tint = Color.LightGray
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "No Facilities Nearby",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "We couldn't find any hospitals within 50km of your location.",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        modifier = Modifier.padding(horizontal = 32.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(onClick = onRefresh) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Try Again")
                    }
                }
            }
        } else {
            items(nearbyFacilities, key = { it.facility.id }) { s ->
                FacilityCard(s, onToggleFavorite)
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun FacilityCard(summary: FacilitySummary, onToggleFavorite: (String) -> Unit) {
    val facility = summary.facility
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = facility.name,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 20.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (facility.isVerified) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Verified",
                        tint = Color(0xFF2196F3),
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(onClick = { onToggleFavorite(facility.id) }, modifier = Modifier.size(28.dp)) {
                    Icon(
                        if (summary.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Favorite",
                        tint = if (summary.isFavorite) Color(0xFFE53935) else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                Text(
                    text = facility.type,
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                summary.distanceKm?.let { dist ->
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = String.format(Locale.US, "%.1f km away", dist),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            
            InfoRow(Icons.Default.Place, facility.address)
            
            facility.operatingHours?.let {
                Spacer(modifier = Modifier.height(4.dp))
                InfoRow(Icons.Default.DateRange, it) // Clock/Hours icon
            }
            
            facility.contactNumber?.let {
                Spacer(modifier = Modifier.height(4.dp))
                InfoRow(Icons.Default.Call, it)
            }

            if (facility.description?.isNotBlank() == true) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = facility.description!!,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    maxLines = 2,
                    modifier = Modifier.padding(start = 2.dp)
                )
            }

            if ((summary.serviceCount > 0) || (summary.doctorCount > 0)) {
                Spacer(modifier = Modifier.height(12.dp))
                FlowChips(
                    chips = buildList {
                        if (summary.serviceCount > 0) add("${summary.serviceCount} services")
                        if (summary.doctorCount > 0) add("${summary.doctorCount} doctors")
                        addAll(summary.topServices)
                    },
                )
            }
        }
    }
}

@Composable
private fun InfoRow(icon: ImageVector, text: String) {
    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(16.dp).padding(top = 2.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            fontSize = 14.sp,
            lineHeight = 20.sp,
            modifier = Modifier.weight(1f)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowChips(chips: List<String>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        chips.forEach { label ->
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
            ) {
                Text(
                    text = label,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun PlaceholderScreen(icon: ImageVector, text: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(48.dp), tint = Color.LightGray)
            Spacer(modifier = Modifier.height(16.dp))
            Text(text = text, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
        }
    }
}

@Composable
private fun SkeletonCard() {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val alpha by transition.animateFloat(
        initialValue = 0.3f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
        label = "alpha",
    )
    val bar = Color.Gray.copy(alpha = alpha * 0.35f)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            ShimmerBar(0.6f, 16.dp, bar)
            Spacer(modifier = Modifier.height(12.dp))
            ShimmerBar(0.35f, 12.dp, bar)
            Spacer(modifier = Modifier.height(16.dp))
            ShimmerBar(1f, 10.dp, bar)
            Spacer(modifier = Modifier.height(8.dp))
            ShimmerBar(0.8f, 10.dp, bar)
            Spacer(modifier = Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ShimmerBar(0.25f, 16.dp, bar)
                ShimmerBar(0.25f, 16.dp, bar)
            }
        }
    }
}

@Composable
private fun ShimmerBar(widthFraction: Float, height: androidx.compose.ui.unit.Dp, color: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth(widthFraction)
            .height(height)
            .clip(RoundedCornerShape(4.dp))
            .background(color),
    )
}

@Composable
private fun ProfileDialog(
    viewModel: MainViewModel,
    profileColor: Color,
    onDismiss: () -> Unit,
) {
    val user by viewModel.user.collectAsState()
    val settings by viewModel.settings.collectAsState()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = true),
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Avatar(color = profileColor, size = 88.dp)
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = user?.fullName ?: "Unknown",
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = user?.email ?: "",
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                    fontSize = 14.sp,
                )

                Spacer(modifier = Modifier.height(20.dp))
                HorizontalDivider()

                SettingRow(
                    label = "Use large texts",
                    checked = settings.useLargeText,
                    onChange = viewModel::updateLargeText,
                )
                SettingRow(
                    label = "Keep screen on",
                    checked = settings.keepScreenOn,
                    onChange = viewModel::updateAlwaysOn,
                )

                HorizontalDivider()
                Spacer(modifier = Modifier.height(12.dp))

                TextButton(
                    onClick = {
                        viewModel.signOut()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, tint = Color(0xFFE53935))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Sign out", color = Color(0xFFE53935))
                }
            }
        }
    }
}

@Composable
private fun SettingRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, color = MaterialTheme.colorScheme.onSurface)
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
            ),
        )
    }
}

/** A soft, randomized pastel color (high lightness, moderate saturation). */
private fun pastelColor(): Color {
    val hue = (0 until 360).random().toFloat()
    return Color.hsl(hue = hue, saturation = 0.55f, lightness = 0.78f)
}
