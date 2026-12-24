package com.example.convoy.repository

import com.example.convoy.model.MemberLocation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object LocationRepository {
    private val _lastKnownLocation = MutableStateFlow<MemberLocation?>(null)
    val lastKnownLocation: StateFlow<MemberLocation?> = _lastKnownLocation.asStateFlow()

    fun updateLocation(lat: Double, lng: Double, heading: Float = 0f, speed: Float = 0f, accuracy: Float = 0f) {
        val location = MemberLocation(
            latitude = lat,
            longitude = lng,
            heading = heading,
            speed = speed,
            accuracy = accuracy,
            updatedAt = System.currentTimeMillis()
        )
        _lastKnownLocation.value = location
    }

    /**
     * Calculates distance between two GPS coordinates in meters using Haversine formula.
     */
    fun calculateDistanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0 // Earth's radius in meters
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return r * c
    }

    fun clear() {
        _lastKnownLocation.value = null
    }

    fun isMemberSeparated(leaderLoc: MemberLocation?, memberLoc: MemberLocation?, thresholdMeters: Double = 1500.0): Boolean {
        if (leaderLoc == null || memberLoc == null) return false
        val dist = calculateDistanceMeters(leaderLoc.latitude, leaderLoc.longitude, memberLoc.latitude, memberLoc.longitude)
        return dist > thresholdMeters
    }
}
