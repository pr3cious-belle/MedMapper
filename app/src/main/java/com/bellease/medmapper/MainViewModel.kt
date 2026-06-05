package com.bellease.medmapper

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bellease.medmapper.models.Doctor
import com.bellease.medmapper.models.Favorite
import com.bellease.medmapper.models.HealthFacility
import com.bellease.medmapper.models.Review
import com.bellease.medmapper.models.Service
import com.bellease.medmapper.models.User
import com.bellease.medmapper.network.RetrofitClient
import com.bellease.medmapper.network.SignInRequest
import com.bellease.medmapper.network.SignUpRequest
import com.bellease.medmapper.services.DatabaseService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.*

/**
 * A health facility enriched with the related records inferred from the data-model
 * relationships (services, doctors, reviews, favorites). Drives the dashboard cards.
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
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val db = DatabaseService(application)
    private val api = RetrofitClient.instance

    private val _user = MutableStateFlow<User?>(null)
    val user = _user.asStateFlow()

    private val _settings = MutableStateFlow(db.getSettings())
    val settings = _settings.asStateFlow()

    private val _facilities = MutableStateFlow<List<FacilitySummary>>(emptyList())
    val facilities = _facilities.asStateFlow()

    private val _nearbyFacilities = MutableStateFlow<List<FacilitySummary>>(emptyList())
    val nearbyFacilities = _nearbyFacilities.asStateFlow()

    // Default user location (e.g., Manila) until real GPS is connected
    private val _userLocation = MutableStateFlow<Pair<Double, Double>?>(Pair(14.5995, 120.9842))
    val userLocation = _userLocation.asStateFlow()

    private val _facilitiesLoading = MutableStateFlow(true)
    val facilitiesLoading = _facilitiesLoading.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading = _isLoading.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError = _authError.asStateFlow()

    init {
        checkSession()
        loadFacilities()
    }

    private fun ownerId(): String = _user.value?.id ?: "system"

    private fun loadFacilities() {
        viewModelScope.launch {
            _facilitiesLoading.value = true
            val summaries = withContext(Dispatchers.IO) {
                // Mock data seeding removed for release.
                buildSummaries()
            }
            _facilities.value = summaries
            applyNearbyFilter()
            _facilitiesLoading.value = false
        }
    }

    private fun applyNearbyFilter() {
        val location = _userLocation.value
        val all = _facilities.value
        if (location == null) {
            _nearbyFacilities.value = all
        } else {
            // Filter: within 50km
            _nearbyFacilities.value = all.filter {
                val dist = calculateDistance(
                    location.first, location.second,
                    it.facility.latitude ?: 0.0, it.facility.longitude ?: 0.0
                )
                dist <= 50.0
            }
        }
    }

    private fun calculateDistance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371 // Earth radius in km
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return r * c
    }

    /** Re-reads facilities + their relationships from the local DB off the main thread. */
    private suspend fun refreshSummaries() {
        val summaries = withContext(Dispatchers.IO) { buildSummaries() }
        _facilities.value = summaries
    }

    private fun buildSummaries(): List<FacilitySummary> {
        val owner = ownerId()
        return db.getHealthFacilities().map { facility ->
            val serviceNames = db.getServicesForFacility(facility.id).map { it.name }
            FacilitySummary(
                facility = facility,
                serviceCount = serviceNames.size,
                doctorCount = db.countDoctorsForFacility(facility.id),
                reviewCount = db.getReviewsForFacility(facility.id).size,
                avgRating = db.averageRatingForFacility(facility.id),
                serviceNames = serviceNames,
                topServices = serviceNames.take(3),
                isFavorite = db.isFavorite(facility.id, owner),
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
                    // Session points at a user that is no longer cached; drop it.
                    withContext(Dispatchers.IO) { db.clearSession() }
                }
            }
        }
    }

    fun signIn(email: String, pword: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _isLoading.value = true
            _authError.value = null
            try {
                val response = api.signIn(SignInRequest(email, pword))
                val body = response.body()
                if (response.isSuccessful && body?.success == 1) {
                    val newUser = User(
                        id = email, // API does not return an id; email is the stable key.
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
                    refreshSummaries() // favorites are per-user; re-evaluate for the new owner
                    onSuccess()
                } else {
                    _authError.value = body?.message?.takeIf { it.isNotBlank() } ?: "Sign in failed."
                    // Fallback for testing if account exists locally
                    handleLocalSignInFallback(email, onSuccess)
                }
            } catch (e: Exception) {
                _authError.value = "Network error: ${e.localizedMessage}"
                // Fallback for testing so user isn't blocked by IP changes
                handleLocalSignInFallback(email, onSuccess)
            } finally {
                _isLoading.value = false
            }
        }
    }

    private suspend fun handleLocalSignInFallback(email: String, onSuccess: () -> Unit) {
        val userRecord = withContext(Dispatchers.IO) { db.getUserByEmail(email) }
        if (userRecord != null) {
            withContext(Dispatchers.IO) { db.createSession(email, "offline_token") }
            _user.value = userRecord
            refreshSummaries()
            onSuccess()
        }
    }

    fun signUp(fullName: String, email: String, pword: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _isLoading.value = true
            _authError.value = null
            try {
                // Attempt network sign up
                val response = api.signUp(SignUpRequest(fullName, email, pword))
                val body = response.body()
                
                if (response.isSuccessful && body?.success == 1) {
                    // Success! Now auto-login locally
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
                        db.createSession(email, "local_session_token")
                    }
                    _user.value = newUser
                    refreshSummaries()
                    onSuccess()
                } else {
                    val msg = body?.message ?: "Sign up failed."
                    _authError.value = msg
                    // Optional: Fallback to local-only sign up for testing if server is down
                    handleLocalSignUpFallback(fullName, email, onSuccess)
                }
            } catch (e: Exception) {
                _authError.value = "Network error: ${e.localizedMessage}"
                // Fallback to local-only sign up so the user can continue testing
                handleLocalSignUpFallback(fullName, email, onSuccess)
            } finally {
                _isLoading.value = false
            }
        }
    }

    private suspend fun handleLocalSignUpFallback(fullName: String, email: String, onSuccess: () -> Unit) {
        // This allows the user to "Sign Up" and use the app even if their backend is offline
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

    /** Seeds illustrative facilities and their related services/doctors/reviews on first launch. */
    private fun seedMockData() {
        val createdAt = "2024-01-01"
        val facilities = listOf(
            HealthFacility("1", "system", "City General Hospital", "Public Hospital", "123 Healthcare Ave", 14.5995, 120.9842, "555-0101", "info@citygen.com", "Leading public healthcare provider.", "Open 24/7", true, createdAt),
            HealthFacility("2", "system", "St. Luke's Medical Center", "Private Hospital", "32nd St, BGC", 14.5547, 121.0483, "555-0202", "contact@stlukes.com.ph", "World-class private medical facility.", "Open 24/7", true, createdAt),
            HealthFacility("3", "system", "MediCare Clinic", "Clinic", "Mall of Asia Complex", 14.5350, 120.9820, "555-0303", "hello@medicare.ph", "Quick and affordable outpatient services.", "8AM - 8PM", false, createdAt),
        )
        facilities.forEach { db.saveHealthFacility(it) }

        val services = listOf(
            Service("s1", "1", "system", "Emergency Care", "24/7 emergency room", 0.0, 0.0, true, false, createdAt),
            Service("s2", "1", "system", "General Surgery", null, 15000.0, 80000.0, true, false, createdAt),
            Service("s3", "1", "system", "Pediatrics", null, 500.0, 1500.0, true, false, createdAt),
            Service("s4", "2", "system", "Cardiology", null, 1000.0, 5000.0, true, false, createdAt),
            Service("s5", "2", "system", "Oncology", null, 2000.0, 20000.0, true, false, createdAt),
            Service("s6", "2", "system", "MRI Imaging", null, 6000.0, 12000.0, true, false, createdAt),
            Service("s7", "3", "system", "Consultation", "Walk-in consult", 300.0, 700.0, true, false, createdAt),
            Service("s8", "3", "system", "Vaccination", null, 200.0, 2500.0, true, false, createdAt),
        )
        services.forEach { db.saveService(it) }

        val doctors = listOf(
            Doctor("d1", "1", "system", "Dr. Ana Reyes", "Cardiology", "LIC-1001", "Mon-Fri 9AM-5PM", true, createdAt),
            Doctor("d2", "1", "system", "Dr. Mark Santos", "Pediatrics", "LIC-1002", "Mon-Sat 8AM-4PM", true, createdAt),
            Doctor("d3", "2", "system", "Dr. Liza Tan", "Oncology", "LIC-2001", "Tue-Sat 10AM-6PM", true, createdAt),
            Doctor("d4", "3", "system", "Dr. Paolo Cruz", "General Medicine", "LIC-3001", "Daily 8AM-8PM", true, createdAt),
        )
        doctors.forEach { db.saveDoctor(it) }

        val reviews = listOf(
            Review("r1", "1", "system", 5, "Fast and caring staff.", false, createdAt),
            Review("r2", "1", "system", 4, "Clean facilities.", false, createdAt),
            Review("r3", "2", "system", 5, "Excellent specialists.", false, createdAt),
            Review("r4", "2", "system", 5, "Worth it.", false, createdAt),
            Review("r5", "2", "system", 4, "A bit pricey.", false, createdAt),
            Review("r6", "3", "system", 4, "Convenient location.", false, createdAt),
            Review("r7", "3", "system", 3, "Long wait time.", false, createdAt),
        )
        reviews.forEach { db.saveReview(it) }
    }
}
