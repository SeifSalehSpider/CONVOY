package com.example.convoy.network

import com.google.gson.annotations.SerializedName

data class OsrmRouteResponse(
    @SerializedName("code") val code: String = "",
    @SerializedName("routes") val routes: List<OsrmRoute> = emptyList()
)

data class OsrmRoute(
    @SerializedName("geometry") val geometry: String = "",
    @SerializedName("duration") val duration: Double = 0.0,
    @SerializedName("distance") val distance: Double = 0.0
)
