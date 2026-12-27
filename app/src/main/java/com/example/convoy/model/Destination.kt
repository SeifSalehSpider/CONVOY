package com.example.convoy.model

data class Destination(
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val name: String = "",
    val address: String = "",
    val updatedBy: String = "",
    val stops: List<DestinationStop> = emptyList()
)

fun Destination.hasCoordinates(): Boolean =
    latitude.isFinite() && longitude.isFinite() &&
        latitude in -90.0..90.0 && longitude in -180.0..180.0 &&
        (latitude != 0.0 || longitude != 0.0)

data class DestinationStop(
    val stopId: String = "",
    val name: String = "",
    val address: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0
)
