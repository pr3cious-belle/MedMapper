package com.bellease.medmapper

import android.annotation.SuppressLint
import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bellease.medmapper.models.*
import com.bellease.medmapper.network.RetrofitClient
import com.bellease.medmapper.network.SignInRequest
import com.bellease.medmapper.network.SignUpRequest
import com.bellease.medmapper.services.DatabaseService
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.*

/**
 * A health facility enriched with the related records and real-time distance.
 */
data class FacilitySummary(
    val facility: HealthFacility,
    val serviceCount: Int,
    val doctorCount: Int,
    val reviewCount: Int,
    val avgRating: Double,
    val serviceNames: List<String>,
    val topServices: List<String>,
    val isFavorite: Boolean,
    val distanceKm: Double? = null,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    companion object {
        const val NEARBY_RADIUS_KM = 50.0
    }

    private val db = DatabaseService(application)
    private val api = RetrofitClient.instance
    private val fusedLocationClient = LocationServices.getFusedLocationProviderClient(application)

    private val _user = MutableStateFlow<User?>(null)
    val user = _user.asStateFlow()

    private val _settings = MutableStateFlow(db.getSettings())
    val settings = _settings.asStateFlow()

    private val _facilities = MutableStateFlow<List<FacilitySummary>>(emptyList())
    val facilities = _facilities.asStateFlow()

    private val _nearbyFacilities = MutableStateFlow<List<FacilitySummary>>(emptyList())
    val nearbyFacilities = _nearbyFacilities.asStateFlow()

    // Current user location
    private val _userLocation = MutableStateFlow<Pair<Double, Double>?>(null)
    val userLocation = _userLocation.asStateFlow()

    private val _facilitiesLoading = MutableStateFlow(value = true)
    val facilitiesLoading = _facilitiesLoading.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError = _authError.asStateFlow()

    private val _isLoading = MutableStateFlow(value = false)
    val isLoading = _isLoading.asStateFlow()

    init {
        checkSession()
        fetchRealLocation()
        loadFacilities()
    }

    @SuppressLint("MissingPermission")
    fun fetchRealLocation() {
        viewModelScope.launch {
            _facilitiesLoading.value = true
            try {
                fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                    .addOnSuccessListener { location ->
                        if (location != null) {
                            _userLocation.value = Pair(location.latitude, location.longitude)
                            fetchNearbyFromApi(location.latitude, location.longitude)
                        } else {
                            // If location is null, use fallback
                            useFallbackLocation()
                        }
                    }
                    .addOnFailureListener {
                        useFallbackLocation()
                    }
            } catch (_: Exception) {
                useFallbackLocation()
            }
        }
    }

    private fun useFallbackLocation() {
        if (_userLocation.value == null) {
            val fallbackLat = 14.5995
            val fallbackLng = 120.9842
            _userLocation.value = Pair(fallbackLat, fallbackLng)
            fetchNearbyFromApi(fallbackLat, fallbackLng)
        }
    }

    private fun fetchNearbyFromApi(lat: Double, lng: Double) {
        viewModelScope.launch {
            _facilitiesLoading.value = true
            val radiusMeters = (NEARBY_RADIUS_KM * 1000).toInt()
            val url = "${RetrofitClient.baseUrl}nearby?lat=$lat&lng=$lng&radius=$radiusMeters"
            Log.d("MedMapper", ">>> fetchNearbyFromApi START: lat=$lat, lng=$lng, radius=$radiusMeters")
            Log.d("MedMapper", ">>> Full URL: $url")
            
            try {
                val response = api.getNearby(lat, lng, radiusMeters)
                
                Log.d("MedMapper", "<<< Response Code: ${response.code()}, Message: ${response.message()}")
                Log.d("MedMapper", "<<< Headers: ${response.headers()}")
                
                if (response.isSuccessful) {
                    val body = response.body()
                    Log.d("MedMapper", "<<< Response Body success=${body?.success}, facilities count=${body?.facilities?.size ?: "null"}")
                    
                    if (body?.success == 1) {
                        val rawList = body.facilities ?: emptyList()
                        Log.d("MedMapper", "<<< Facilities in response: ${rawList.size}")
                        
                        _nearbyFacilities.value = emptyList()
                        _facilities.value = emptyList()
                        
                        if (rawList.isEmpty()) {
                            Log.d("MedMapper", "<<< API returned 0 facilities")
                            _facilitiesLoading.value = false
                        }
                        
                        rawList.forEachIndexed { index, map ->
                            Log.d("MedMapper", "<<< Raw facility [$index] keys: ${map.keys}")
                            val facility = HealthFacility.fromMap(map)
                            Log.d("MedMapper", "<<< Parsed facility [$index]: ${facility.name} at ${facility.latitude},${facility.longitude}")
                            
                            withContext(Dispatchers.IO) {
                                db.saveHealthFacility(facility)
                            }

                            val distanceVal = map["distance_m"]?.toString()?.toDoubleOrNull()
                            val summary = FacilitySummary(
                                facility = facility,
                                serviceCount = 0,
                                doctorCount = 0,
                                reviewCount = 0,
                                avgRating = 0.0,
                                serviceNames = emptyList(),
                                topServices = emptyList(),
                                isFavorite = db.isFavorite(facility.id, ownerId()),
                                distanceKm = distanceVal?.let { it / 1000.0 } ?: 0.0,
                            )
                            
                            _nearbyFacilities.value = _nearbyFacilities.value + summary
                            _facilities.value = _facilities.value + summary
                            
                            if (index == 0) {
                                _facilitiesLoading.value = false
                            }
                        }
                        
                        Log.d("MedMapper", "<<< Final _nearbyFacilities size: ${_nearbyFacilities.value.size}, _facilities size: ${_facilities.value.size}")
                        
                        updateSummariesFromDb()
                        _facilitiesLoading.value = false
                    } else {
                        Log.e("MedMapper", "<<< API reported failure: success=${body?.success}")
                        _facilitiesLoading.value = false
                        applyNearbyFilter()
                    }
                } else {
                    val errorStr = response.errorBody()?.string()
                    Log.e("MedMapper", "<<< API Error: code=${response.code()}, body=$errorStr")
                    _facilitiesLoading.value = false
                    applyNearbyFilter()
                }
            } catch (e: Exception) {
                Log.e("MedMapper", "<<< Network Exception: ${e::class.simpleName}: ${e.message}", e)
                _facilitiesLoading.value = false
                applyNearbyFilter()
            }
        }
    }

    /**
     * Updates the existing facilities with extra data from DB (services, doctors, etc.)
     * without clearing the list or re-filtering aggressively.
     */
    private suspend fun updateSummariesFromDb() {
        val currentAll = _facilities.value
        if (currentAll.isEmpty()) {
            refreshSummaries()
            return
        }

        val updated = withContext(Dispatchers.IO) {
            val owner = ownerId()
            currentAll.map { summary ->
                val fId = summary.facility.id
                summary.copy(
                    serviceCount = db.countServicesForFacility(fId),
                    doctorCount = db.countDoctorsForFacility(fId),
                    reviewCount = db.getReviewsForFacility(fId).size,
                    avgRating = db.averageRatingForFacility(fId),
                    isFavorite = db.isFavorite(fId, owner)
                )
            }
        }
        _facilities.value = updated
        applyNearbyFilter()
    }

    private fun ownerId(): String = _user.value?.id ?: "system"

    fun loadFacilities() {
        viewModelScope.launch {
            // Only show initial loading if we don't have data yet
            if (_facilities.value.isEmpty()) {
                _facilitiesLoading.value = true
                kotlinx.coroutines.delay(5000)
            }

            val summaries = withContext(Dispatchers.IO) { buildSummaries() }
            
            // Only load from DB if the API hasn't already populated fresh data.
            // Previously this always overwrote when summaries.isNotEmpty(), which
            // clobbered the live API results with stale DB rows.
            if (_facilities.value.isEmpty()) {
                Log.d("MedMapper", "loadFacilities: _facilities empty, loading ${summaries.size} from DB")
                _facilities.value = summaries
                applyNearbyFilter()
            } else {
                Log.d("MedMapper", "loadFacilities: _facilities already has ${_facilities.value.size} items from API, skipping DB overwrite")
            }
            
            _facilitiesLoading.value = false
        }
    }

    private fun applyNearbyFilter() {
        val location = _userLocation.value
        val all = _facilities.value
        Log.d("MedMapper", "applyNearbyFilter: current location=$location, total facilities=${all.size}")

        if (location == null) {
            // No location yet — show nothing nearby
            _nearbyFacilities.value = emptyList()
            return
        }

        // Calculate distance for each facility and keep only those within radius
        _nearbyFacilities.value = all.mapNotNull { summary ->
            if (summary.facility.latitude == null || summary.facility.longitude == null) return@mapNotNull null
            val dist = calculateDistance(location.first, location.second, summary.facility.latitude!!, summary.facility.longitude!!)
            if (dist <= NEARBY_RADIUS_KM) summary.copy(distanceKm = dist) else null
        }.sortedBy { it.distanceKm ?: Double.MAX_VALUE }
    }

    private fun calculateDistance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371 // km
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = (sin(dLat / 2) * sin(dLat / 2)) +
                (cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2) * sin(dLon / 2))
        return r * (2 * atan2(sqrt(a), sqrt(1 - a)))
    }

    private suspend fun refreshSummaries() {
        val summaries = withContext(Dispatchers.IO) { buildSummaries() }
        _facilities.value = summaries
        applyNearbyFilter()
    }

    private fun buildSummaries(): List<FacilitySummary> {
        val owner = ownerId()
        val location = _userLocation.value
        
        return db.getHealthFacilities().map { facility ->
            val serviceNames = db.getServicesForFacility(facility.id).map { it.name }
            
            val dist = if (location != null && facility.latitude != null && facility.longitude != null) {
                calculateDistance(location.first, location.second, facility.latitude!!, facility.longitude!!)
            } else null
            
            FacilitySummary(
                facility = facility,
                serviceCount = serviceNames.size,
                doctorCount = db.countDoctorsForFacility(facility.id),
                reviewCount = db.getReviewsForFacility(facility.id).size,
                avgRating = db.averageRatingForFacility(facility.id),
                serviceNames = serviceNames,
                topServices = serviceNames.take(3),
                isFavorite = db.isFavorite(facility.id, owner),
                distanceKm = dist
            )
        }
    }

    fun toggleFavorite(facilityId: String) {
        val owner = _user.value?.id ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val favId = "fav_${owner}_$facilityId"
                if (db.isFavorite(facilityId, owner)) {
                    db.deleteFavorite(favId)
                } else {
                    db.saveFavorite(
                        Favorite(
                            id = favId,
                            healthFacilityId = facilityId,
                            ownerId = owner,
                            createdAt = System.currentTimeMillis().toString(),
                        )
                    )
                }
            }
            refreshSummaries()
        }
    }

    private fun checkSession() {
        viewModelScope.launch {
            val session = withContext(Dispatchers.IO) { db.getActiveSession() }
            if (session != null) {
                val userRecord = withContext(Dispatchers.IO) { db.getUserByEmail(session["email"] ?: "") }
                if (userRecord != null) {
                    _user.value = userRecord
                } else {
                    withContext(Dispatchers.IO) { db.clearSession() }
                }
            }
        }
    }

    fun signIn(email: String, pword: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _isLoading.value = true
            _authError.value = null
            Log.d("MedMapper", ">>> signIn START: email=$email")
            try {
                val response = api.signIn(SignInRequest(email, pword))
                val body = response.body()
                Log.d("MedMapper", "<<< signIn Response: code=${response.code()}, success=${body?.success}")
                
                if ((response.isSuccessful) && (body?.success == 1)) {
                    val newUser = User(
                        id = email,
                        email = email,
                        fullName = body.fullName ?: "User",
                        role = body.userLevel?.toString() ?: "0",
                        lastLoginAt = System.currentTimeMillis().toString(),
                        createdAt = System.currentTimeMillis().toString(),
                    )
                    withContext(Dispatchers.IO) {
                        db.saveUser(newUser)
                        db.createSession(email, body.accessToken ?: "")
                    }
                    _user.value = newUser
                    refreshSummaries()
                    onSuccess()
                } else {
                    val msg = body?.message?.takeIf { it.isNotBlank() } ?: "Sign in failed."
                    _authError.value = msg
                    Log.w("MedMapper", "<<< signIn Failed: $msg")
                    
                    // Only fallback to local if the error isn't a specific Auth error (like unconfirmed email)
                    if (!msg.contains("email", ignoreCase = true) && !msg.contains("confirm", ignoreCase = true)) {
                        handleLocalSignInFallback(email, onSuccess)
                    }
                }
            } catch (e: Exception) {
                _authError.value = "Network error: ${e.localizedMessage}"
                Log.e("MedMapper", "<<< signIn Exception: ${e.message}. Falling back to local.", e)
                //handleLocalSignInFallback(email, onSuccess)
            } finally {
                _isLoading.value = false
            }
        }
    }

    private suspend fun handleLocalSignInFallback(email: String, onSuccess: () -> Unit) {
        val userRecord = withContext(Dispatchers.IO) { db.getUserByEmail(email) }
        if (userRecord != null) {
            Log.d("MedMapper", "handleLocalSignInFallback: Found local user, creating offline session.")
            withContext(Dispatchers.IO) { db.createSession(email, "offline_token") }
            _user.value = userRecord
            refreshSummaries()
            onSuccess()
        } else {
            Log.w("MedMapper", "handleLocalSignInFallback: No local user found for $email")
        }
    }

    fun signUp(fullName: String, email: String, pword: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _isLoading.value = true
            _authError.value = null
            Log.d("MedMapper", ">>> signUp START: email=$email, fullName=$fullName")
            try {
                val response = api.signUp(SignUpRequest(fullName, email, pword))
                val body = response.body()
                Log.d("MedMapper", "<<< signUp Response: code=${response.code()}, success=${body?.success}")
                
                if ((response.isSuccessful) && (body?.success == 1)) {
                    // Auto-sign-in after successful registration
                    Log.d("MedMapper", "<<< signUp Success, attempting auto-sign-in...")
                    val signInResp = api.signIn(SignInRequest(email, pword))
                    val signInBody = signInResp.body()
                    val token = if (signInResp.isSuccessful) signInBody?.accessToken ?: "" else ""
                    val signInOk = signInResp.isSuccessful && !token.isNullOrBlank()

                    if (!signInOk) {
                        val msg = signInBody?.message ?: "Sign up succeeded but auto sign-in failed."
                        
                        // If it's an email confirmation error, show a friendly "Sent" message
                        if (msg.contains("email", ignoreCase = true) || msg.contains("confirm", ignoreCase = true)) {
                            _authError.value = "Email confirmation sent. Please check your inbox."
                        } else {
                            _authError.value = msg
                            handleLocalSignUpFallback(fullName, email, onSuccess)
                        }
                        return@launch
                    }

                    val newUser = User(
                        id = email,
                        email = email,
                        fullName = fullName,
                        role = signInBody?.userLevel?.toString() ?: "0",
                        lastLoginAt = System.currentTimeMillis().toString(),
                        createdAt = System.currentTimeMillis().toString(),
                    )
                    withContext(Dispatchers.IO) {
                        db.saveUser(newUser)
                        db.createSession(email, token)
                    }
                    _user.value = newUser
                    refreshSummaries()
                    onSuccess()
                } else {
                    val msg = body?.message ?: "Sign up failed."
                    _authError.value = msg
                    Log.w("MedMapper", "<<< signUp Failed: $msg")
                    
                    if (!msg.contains("email", ignoreCase = true)) {
                        handleLocalSignUpFallback(fullName, email, onSuccess)
                    }
                }
            } catch (e: Exception) {
                _authError.value = "Network error: ${e.localizedMessage}"
                Log.e("MedMapper", "<<< signUp Exception: ${e.message}. Falling back to local.", e)
                //handleLocalSignUpFallback(fullName, email, onSuccess)
            } finally {
                _isLoading.value = false
            }
        }
    }

    private suspend fun handleLocalSignUpFallback(fullName: String, email: String, onSuccess: () -> Unit) {
        Log.d("MedMapper", "handleLocalSignUpFallback: Creating local user and offline session.")
        val newUser = User(
            id = email,
            email = email,
            fullName = fullName,
            role = "0",
            lastLoginAt = System.currentTimeMillis().toString(),
            createdAt = System.currentTimeMillis().toString(),
        )
        withContext(Dispatchers.IO) {
            db.saveUser(newUser)
            db.createSession(email, "offline_token")
        }
        _user.value = newUser
        refreshSummaries()
        onSuccess()
    }

    fun clearAuthError() {
        _authError.value = null
    }

    fun signOut() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { db.clearSession() }
            _user.value = null
            refreshSummaries()
        }
    }

    fun updateLargeText(enabled: Boolean) {
        val newSettings = _settings.value.copy(useLargeText = enabled)
        viewModelScope.launch { withContext(Dispatchers.IO) { db.saveSettings(newSettings) } }
        _settings.value = newSettings
    }

    fun updateAlwaysOn(enabled: Boolean) {
        val newSettings = _settings.value.copy(keepScreenOn = enabled)
        viewModelScope.launch { withContext(Dispatchers.IO) { db.saveSettings(newSettings) } }
        _settings.value = newSettings
    }
}
