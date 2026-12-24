package com.example.convoy.model

data class RoutePoint(
    val latitude: Double,
    val longitude: Double
)

data class RouteInfo(
    val points: List<RoutePoint> = emptyList(),
    val distanceMeters: Double = 0.0,
    val durationSeconds: Double = 0.0
) {
    val distanceKmString: String
        get() = String.format("%.1f km", distanceMeters / 1000.0)

    val durationMinString: String
        get() = "${(durationSeconds / 60.0).toInt()} min"
}
