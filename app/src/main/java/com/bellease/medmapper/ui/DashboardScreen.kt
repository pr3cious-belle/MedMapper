package com.bellease.medmapper.ui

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
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.bellease.medmapper.FacilitySummary
import com.bellease.medmapper.MainViewModel
import com.bellease.medmapper.R
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(viewModel: MainViewModel) {
    val user by viewModel.user.collectAsState()
    val facilities by viewModel.facilities.collectAsState()
    val nearbyFacilities by viewModel.nearbyFacilities.collectAsState()
    val loading by viewModel.facilitiesLoading.collectAsState()
    var showProfileDialog by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableIntStateOf(0) }

    // Stable, randomized pastel avatar color for this session.
    val profileColor = remember { pastelColor() }

    // Core features inferred from the data models: browse facilities (Home),
    // search services (Search), locate nearby on a Map, and saved Favorites.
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
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Logo and App Name Row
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
                    onClick = { showProfileDialog = true },
                )
            }
        },
        bottomBar = {
            NavigationBar {
                navItems.forEachIndexed { index, (label, icon) ->
                    NavigationBarItem(
                        icon = { Icon(icon, contentDescription = label) },
                        label = { Text(label) },
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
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
                0 -> HomeContent(loading, facilities, nearbyFacilities, viewModel::toggleFavorite)
                1 -> SearchContent(searchQuery, onQueryChange = { searchQuery = it }, loading, facilities, viewModel::toggleFavorite)
                2 -> MapContent(facilities)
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
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Avatar(color = color, size = 36.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "View profile",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                )
            }
            Icon(
                Icons.Default.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            )
        }
    }
}

/** Mock profile image: a person glyph over a pastel circle. */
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
    val filteredFacilities = remember(query, facilities) {
        if (query.isBlank()) facilities
        else facilities.filter {
            it.facility.name.contains(query, ignoreCase = true) ||
            it.facility.type.contains(query, ignoreCase = true) ||
            it.facility.address.contains(query, ignoreCase = true) ||
            it.serviceNames.any { service -> service.contains(query, ignoreCase = true) }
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
            singleLine = true
        )

        if (loading) {
            LazyColumn {
                items(3) {
                    SkeletonCard()
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        } else if (filteredFacilities.isEmpty()) {
            PlaceholderScreen(Icons.Default.Search, "No facilities found matching \"$query\"")
        } else {
            LazyColumn {
                items(filteredFacilities, key = { it.facility.id }) { summary ->
                    FacilityCard(summary, onToggleFavorite)
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun MapContent(facilities: List<FacilitySummary>) {
    val manila = LatLng(14.5995, 120.9842)
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(manila, 12f)
    }

    GoogleMap(
        modifier = Modifier.fillMaxSize(),
        cameraPositionState = cameraPositionState
    ) {
        facilities.forEach { summary ->
            val lat = summary.facility.latitude
            val lng = summary.facility.longitude
            if (lat != null && lng != null) {
                Marker(
                    state = MarkerState(position = LatLng(lat, lng)),
                    title = summary.facility.name,
                    snippet = summary.facility.type
                )
            }
        }
    }
}

@Composable
private fun FavoritesContent(
    loading: Boolean,
    facilities: List<FacilitySummary>,
    onToggleFavorite: (String) -> Unit
) {
    val favoriteFacilities = remember(facilities) {
        facilities.filter { it.isFavorite }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = "Your Favorites",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(vertical = 16.dp)
        )

        if (loading) {
            LazyColumn {
                items(2) {
                    SkeletonCard()
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        } else if (favoriteFacilities.isEmpty()) {
            PlaceholderScreen(Icons.Default.FavoriteBorder, "You haven't marked any favorites yet")
        } else {
            LazyColumn {
                items(favoriteFacilities, key = { it.facility.id }) { summary ->
                    FacilityCard(summary, onToggleFavorite)
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun HomeContent(
    loading: Boolean,
    facilities: List<FacilitySummary>,
    nearbyFacilities: List<FacilitySummary>,
    onToggleFavorite: (String) -> Unit,
) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            Column(modifier = Modifier.padding(vertical = 16.dp)) {
                Text(text = "Nearby facilities", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = "Your fastest route to healthcare.",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                )
            }
        }

        if (loading) {
            items(4) {
                SkeletonCard()
                Spacer(modifier = Modifier.height(16.dp))
            }
        } else if (nearbyFacilities.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillParentMaxHeight(0.7f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Default.Info,
                            contentDescription = null,
                            modifier = Modifier.size(64.dp),
                            tint = Color.LightGray
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "No Facilities Nearby",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                }
            }
        } else {
            items(nearbyFacilities, key = { it.facility.id }) { summary ->
                FacilityCard(summary, onToggleFavorite)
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
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = facility.name,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (facility.isVerified) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Verified",
                        tint = Color(0xFF2196F3), // Blue check icon
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(onClick = { onToggleFavorite(facility.id) }, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = if (summary.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Favorite",
                        tint = if (summary.isFavorite) Color(0xFFE53935) else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = facility.type, color = MaterialTheme.colorScheme.primary, fontSize = 14.sp)
                if (summary.reviewCount > 0) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFFFC107), modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                        text = String.format(Locale.US, "%.1f (%d)", summary.avgRating, summary.reviewCount),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            InfoRow(Icons.Default.Place, facility.address)
            Spacer(modifier = Modifier.height(4.dp))
            InfoRow(Icons.Default.Call, facility.contactNumber ?: "N/A")

            // Relationship summary: services & doctors attached to this facility.
            if (summary.serviceCount > 0 || summary.doctorCount > 0) {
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
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = text,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            fontSize = 14.sp,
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

/** Animated loading placeholder shaped like a [FacilityCard]. */
@Composable
private fun SkeletonCard() {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val alpha by transition.animateFloat(
        initialValue = 0.3f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
        label = "alpha",
    )
    val bar = Color.Gray.copy(alpha = alpha * 0.4f)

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

    Dialog(onDismissRequest = onDismiss) {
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
                    text = user?.email ?: "no-email@medmapper.com",
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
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
                    Icon(Icons.Default.ExitToApp, contentDescription = null, tint = Color(0xFFE53935))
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
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** A soft, randomized pastel color (high lightness, moderate saturation). */
private fun pastelColor(): Color {
    val hue = (0 until 360).random().toFloat()
    return Color.hsl(hue = hue, saturation = 0.55f, lightness = 0.78f)
}
