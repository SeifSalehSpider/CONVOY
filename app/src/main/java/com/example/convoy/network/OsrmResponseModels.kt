package com.example.convoy.network

import com.google.gson.annotations.SerializedName

data class OsrmRouteResponse(
    @SerializedName("code") val code: String = "",
    @SerializedName("routes") val routes: List<OsrmRoute> = emptyList()
)

data class OsrmRoute(
    @SerializedName("geometry") val geometry: String = "",
    @SerializedName("duration") val duration: Double = 0.0,
    @SerializedName("distance") val distance: Double = 0.0,
    @SerializedName("legs") val legs: List<OsrmLeg> = emptyList()
)

data class OsrmLeg(
    @SerializedName("steps") val steps: List<OsrmStep> = emptyList()
)

data class OsrmStep(
    @SerializedName("distance") val distance: Double = 0.0,
    @SerializedName("duration") val duration: Double = 0.0,
    @SerializedName("name") val name: String = "",
    @SerializedName("maneuver") val maneuver: OsrmManeuver = OsrmManeuver()
)

data class OsrmManeuver(
    @SerializedName("type") val type: String = "",
    @SerializedName("modifier") val modifier: String = "",
    @SerializedName("location") val location: List<Double> = emptyList()
)
