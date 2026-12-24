package com.example.convoy.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.convoy.model.Convoy
import com.example.convoy.model.User
import com.example.convoy.repository.AuthRepository
import com.example.convoy.repository.ConvoyRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class HomeViewModel : ViewModel() {
    val currentUser: StateFlow<User?> = AuthRepository.currentUser
    val activeConvoy: StateFlow<Convoy?> = ConvoyRepository.activeConvoy

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    fun createConvoy(name: String, onSuccess: () -> Unit) {
        val user = currentUser.value ?: return
        if (name.isBlank()) {
            _errorMessage.value = "Please enter a convoy name"
            return
        }
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            ConvoyRepository.createConvoy(name, user)
            _isLoading.value = false
            onSuccess()
        }
    }

    fun joinConvoy(code: String, onSuccess: () -> Unit) {
        val user = currentUser.value ?: return
        if (code.isBlank() || code.length < 4) {
            _errorMessage.value = "Please enter a valid invitation code"
            return
        }
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            val result = ConvoyRepository.joinConvoyByCode(code, user)
            _isLoading.value = false
            if (result.isSuccess) {
                onSuccess()
            } else {
                _errorMessage.value = result.exceptionOrNull()?.message ?: "Failed to join convoy"
            }
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun signOut(onSignOut: () -> Unit) {
        AuthRepository.signOut()
        onSignOut()
    }
}
