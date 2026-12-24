package com.example.convoy.viewmodel

import androidx.lifecycle.ViewModel
import com.example.convoy.repository.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.example.convoy.repository.CommunicationRepository

class VoiceViewModel : ViewModel() {
    private val _isMuted = MutableStateFlow(true)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _isPttPressed = MutableStateFlow(false)
    val isPttPressed: StateFlow<Boolean> = _isPttPressed.asStateFlow()

    private val _activeSpeaker = MutableStateFlow<String?>(null)
    val activeSpeaker: StateFlow<String?> = _activeSpeaker.asStateFlow()

    fun toggleMute() {
        _isMuted.value = !_isMuted.value
        if (!_isMuted.value) {
            _activeSpeaker.value = AuthRepository.currentUser.value?.username ?: "Me"
        } else {
            _activeSpeaker.value = null
        }
    }

    fun setPttPressed(pressed: Boolean) {
        _isPttPressed.value = pressed
        val convoyId = com.example.convoy.repository.ConvoyRepository.activeConvoy.value?.convoyId
        val user = AuthRepository.currentUser.value
        if (convoyId != null && user != null) {
            CommunicationRepository.setPttStatus(convoyId, user.userId, user.username, pressed)
        }
        if (pressed) {
            _activeSpeaker.value = "${AuthRepository.currentUser.value?.username ?: "Me"} (PTT)"
        } else {
            _activeSpeaker.value = null
        }
    }
}
