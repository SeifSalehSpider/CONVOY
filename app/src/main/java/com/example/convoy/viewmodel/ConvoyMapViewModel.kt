package com.example.convoy.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.convoy.model.Convoy
import com.example.convoy.model.Destination
import com.example.convoy.model.MemberLocation
import com.example.convoy.model.RouteInfo
import com.example.convoy.repository.AuthRepository
import com.example.convoy.repository.ConvoyRepository
import com.example.convoy.repository.LocationRepository
import com.example.convoy.repository.RoutingRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ConvoyMapViewModel : ViewModel() {
    val activeConvoy: StateFlow<Convoy?> = ConvoyRepository.activeConvoy
    val currentUserLocation: StateFlow<MemberLocation?> = LocationRepository.lastKnownLocation

    private val _currentRoute = MutableStateFlow<RouteInfo?>(null)
    val currentRoute: StateFlow<RouteInfo?> = _currentRoute.asStateFlow()

    private val _separationWarning = MutableStateFlow<String?>(null)
    val separationWarning: StateFlow<String?> = _separationWarning.asStateFlow()

    private val _isCalculatingRoute = MutableStateFlow(false)
    val isCalculatingRoute: StateFlow<Boolean> = _isCalculatingRoute.asStateFlow()

    init {
        // Observe convoy and location changes to compute routes & separation warnings
        viewModelScope.launch {
            activeConvoy.collect { convoy ->
                checkSeparationAndRoute(convoy, currentUserLocation.value)
            }
        }
        viewModelScope.launch {
            currentUserLocation.collect { loc ->
                checkSeparationAndRoute(activeConvoy.value, loc)
            }
        }
    }

    private fun checkSeparationAndRoute(convoy: Convoy?, loc: MemberLocation?) {
        if (convoy == null || loc == null) return

        val leaderMember = convoy.members[convoy.leaderId]
        val currentUserId = AuthRepository.getCurrentUserId()

        // Separation check
        if (leaderMember != null && leaderMember.userId != currentUserId) {
            val isSeparated = LocationRepository.isMemberSeparated(leaderMember.location, loc, 1500.0)
            if (isSeparated) {
                _separationWarning.value = "You are separated from the Leader (${leaderMember.username}) by >1.5 km!"
            } else {
                _separationWarning.value = null
            }
        } else {
            _separationWarning.value = null
        }

        // Calculate Route if destination is set
        val dest = convoy.destination
        if (dest != null && dest.latitude != 0.0) {
            viewModelScope.launch {
                _isCalculatingRoute.value = true
                val route = RoutingRepository.calculateRoute(loc, dest.latitude, dest.longitude)
                _currentRoute.value = route
                _isCalculatingRoute.value = false
            }
        } else {
            _currentRoute.value = null
        }
    }

    fun isLeader(): Boolean {
        val currentUserId = AuthRepository.getCurrentUserId()
        return activeConvoy.value?.leaderId == currentUserId
    }

    fun setDestination(name: String, address: String, lat: Double, lng: Double) {
        val convoy = activeConvoy.value ?: return
        val currentUserId = AuthRepository.getCurrentUserId()
        val dest = Destination(
            latitude = lat,
            longitude = lng,
            name = name,
            address = address,
            updatedBy = currentUserId
        )
        ConvoyRepository.setDestination(convoy.convoyId, dest)
    }

    fun transferLeadership(newLeaderId: String) {
        val convoy = activeConvoy.value ?: return
        ConvoyRepository.transferLeadership(convoy.convoyId, newLeaderId)
    }

    fun leaveConvoy(onLeft: () -> Unit) {
        val convoy = activeConvoy.value ?: return
        val userId = AuthRepository.getCurrentUserId()
        ConvoyRepository.leaveConvoy(convoy.convoyId, userId)
        onLeft()
    }
}
