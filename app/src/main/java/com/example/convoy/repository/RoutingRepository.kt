package com.example.convoy.repository

import com.example.convoy.model.MemberLocation
import com.example.convoy.model.RouteInfo
import com.example.convoy.model.RoutePoint
import com.example.convoy.network.OsrmApiService
import com.example.convoy.util.PolylineDecoder
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object RoutingRepository {
    private val apiService: OsrmApiService

    init {
        val okHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .addInterceptor(HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
            })
            .build()

        val retrofit = Retrofit.Builder()
            .baseUrl("https://router.project-osrm.org/")
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()

        apiService = retrofit.create(OsrmApiService::class.java)
    }

    suspend fun calculateRoute(origin: MemberLocation, destLat: Double, destLng: Double): RouteInfo {
        val coordsStr = "${origin.longitude},${origin.latitude};$destLng,$destLat"
        return try {
            val response = apiService.getRoute(coordsStr)
            if (response.isSuccessful && response.body() != null) {
                val route = response.body()?.routes?.firstOrNull()
                if (route != null) {
                    val points = PolylineDecoder.decode(route.geometry)
                    RouteInfo(
                        points = points,
                        distanceMeters = route.distance,
                        durationSeconds = route.duration
                    )
                } else {
                    fallbackStraightLine(origin, destLat, destLng)
                }
            } else {
                fallbackStraightLine(origin, destLat, destLng)
            }
        } catch (e: Exception) {
            fallbackStraightLine(origin, destLat, destLng)
        }
    }

    private fun fallbackStraightLine(origin: MemberLocation, destLat: Double, destLng: Double): RouteInfo {
        val distance = LocationRepository.calculateDistanceMeters(origin.latitude, origin.longitude, destLat, destLng)
        val estimatedSpeedMps = 13.88 // ~50 km/h
        val duration = distance / estimatedSpeedMps
        val points = listOf(
            RoutePoint(origin.latitude, origin.longitude),
            RoutePoint((origin.latitude + destLat) / 2.0, (origin.longitude + destLng) / 2.0),
            RoutePoint(destLat, destLng)
        )
        return RouteInfo(
            points = points,
            distanceMeters = distance,
            durationSeconds = duration
        )
    }
}
