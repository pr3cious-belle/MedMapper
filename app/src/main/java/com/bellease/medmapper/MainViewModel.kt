package com.bellease.medmapper

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bellease.medmapper.models.AppSettings
import com.bellease.medmapper.models.User
import com.bellease.medmapper.network.RetrofitClient
import com.bellease.medmapper.network.SignInRequest
import com.bellease.medmapper.network.SignUpRequest
import com.bellease.medmapper.services.DatabaseService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val db = DatabaseService(application)
    private val api = RetrofitClient.instance

    private val _user = MutableStateFlow<User?>(null)
    val user = _user.asStateFlow()

    private val _settings = MutableStateFlow(db.getSettings())
    val settings = _settings.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading = _isLoading.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError = _authError.asStateFlow()

    init {
        checkSession()
    }

    private fun checkSession() {
        viewModelScope.launch {
            val session = db.getActiveSession()
            if (session != null) {
                val userRecord = db.getUserByEmail(session["email"] ?: "")
                if (userRecord != null) {
                    _user.value = userRecord
                } else {
                    // This shouldn't happen if DB is consistent, but handle anyway
                    db.clearSession()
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
                if (response.isSuccessful && response.body()?.success == 1) {
                    val body = response.body()!!
                    val newUser = User(
                        id = email, // Using email as ID for now since API doesn't return one
                        email = email,
                        fullName = body.fullName ?: "User",
                        role = body.userLevel?.toString() ?: "0",
                        createdAt = "" // Not returned by signin
                    )
                    db.saveUser(newUser)
                    db.createSession(email, body.accessToken ?: "")
                    _user.value = newUser
                    onSuccess()
                } else {
                    _authError.value = response.body()?.message ?: "Sign in failed"
                }
            } catch (e: Exception) {
                _authError.value = "Network error: ${e.localizedMessage}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun signUp(fullName: String, email: String, pword: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _isLoading.value = true
            _authError.value = null
            try {
                val response = api.signUp(SignUpRequest(fullName, email, pword))
                if (response.isSuccessful && response.body()?.success == 1) {
                    onSuccess()
                } else {
                    _authError.value = response.body()?.message ?: "Sign up failed"
                }
            } catch (e: Exception) {
                _authError.value = "Network error: ${e.localizedMessage}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun signOut() {
        db.clearSession()
        _user.value = null
    }

    fun updateLargeText(enabled: Boolean) {
        val newSettings = _settings.value.copy(useLargeText = enabled)
        db.saveSettings(newSettings)
        _settings.value = newSettings
    }

    fun updateAlwaysOn(enabled: Boolean) {
        val newSettings = _settings.value.copy(keepScreenOn = enabled)
        db.saveSettings(newSettings)
        _settings.value = newSettings
    }
}
