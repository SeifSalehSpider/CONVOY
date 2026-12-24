package com.example.convoy.viewmodel

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.convoy.FacebookAuthManager
import com.example.convoy.model.User
import com.example.convoy.repository.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AuthViewModel : ViewModel() {
    val currentUser: StateFlow<User?> = AuthRepository.currentUser

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _isError = MutableStateFlow(false)
    val isError: StateFlow<Boolean> = _isError.asStateFlow()

    val facebookAvailable: Boolean get() = FacebookAuthManager.isConfigured

    fun clearMessage() {
        _message.value = null
        _isError.value = false
    }

    private fun reportError(text: String) {
        _isError.value = true
        _message.value = text
    }

    private fun reportInfo(text: String) {
        _isError.value = false
        _message.value = text
    }

    // ------------------------------------------------------------------
    // Guest sign-in
    // ------------------------------------------------------------------

    fun signInAsGuest(username: String, vehicleInfo: String, onSuccess: () -> Unit) {
        if (_isLoading.value) return
        viewModelScope.launch {
            _isLoading.value = true
            clearMessage()
            try {
                AuthRepository.signInGuest(username, vehicleInfo)
                onSuccess()
            } catch (e: Exception) {
                reportError(e.message ?: "Could not start a guest session")
            } finally {
                _isLoading.value = false
            }
        }
    }

    // ------------------------------------------------------------------
    // Profile
    // ------------------------------------------------------------------

    /** Updates the profile. The error is exposed through [message]; returns true on success. */
    fun updateProfile(username: String, vehicleInfo: String): Boolean {
        val error = AuthRepository.updateProfile(username, vehicleInfo)
        if (error != null) {
            reportError(error)
            return false
        }
        reportInfo("Profile saved")
        return true
    }

    // ------------------------------------------------------------------
    // Facebook (sign-in for recovery on a new device, or linking to a guest)
    // ------------------------------------------------------------------

    fun signInWithFacebook(activity: Activity, onSuccess: () -> Unit) {
        if (!FacebookAuthManager.isConfigured) {
            reportError("Facebook login is not configured in this build")
            return
        }
        if (_isLoading.value) return
        clearMessage()
        _isLoading.value = true
        FacebookAuthManager.login(activity) { result ->
            result.onFailure { error ->
                _isLoading.value = false
                reportError(error.message ?: "Facebook login failed")
            }.onSuccess { token ->
                viewModelScope.launch {
                    val res = AuthRepository.signInWithFacebook(token)
                    _isLoading.value = false
                    res.onSuccess { onSuccess() }
                        .onFailure { reportError(it.message ?: "Facebook sign-in failed") }
                }
            }
        }
    }

    fun linkWithFacebook(activity: Activity) {
        if (!FacebookAuthManager.isConfigured) {
            reportError("Facebook linking is not configured in this build")
            return
        }
        if (_isLoading.value) return
        clearMessage()
        _isLoading.value = true
        FacebookAuthManager.login(activity) { result ->
            result.onFailure { error ->
                _isLoading.value = false
                reportError(error.message ?: "Facebook login failed")
            }.onSuccess { token ->
                viewModelScope.launch {
                    val res = AuthRepository.linkWithFacebook(token)
                    _isLoading.value = false
                    res.onSuccess { reportInfo("Facebook linked. Your convoys and data stay on the same account.") }
                        .onFailure { reportError(it.message ?: "Could not link Facebook") }
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Sign out / delete account
    // ------------------------------------------------------------------

    fun signOut(onSignOut: () -> Unit) {
        AuthRepository.signOut()
        clearMessage()
        onSignOut()
    }

    fun deleteAccount(onDeleted: () -> Unit) {
        if (_isLoading.value) return
        viewModelScope.launch {
            _isLoading.value = true
            clearMessage()
            val result = AuthRepository.deleteAccount()
            _isLoading.value = false
            result.onSuccess { onDeleted() }
                .onFailure { reportError(it.message ?: "Could not delete account") }
        }
    }
}
