package com.example.convoy.repository

import com.example.convoy.model.MemberLocation
import com.example.convoy.model.NavigationInstruction
import com.example.convoy.model.DestinationStop
import com.example.convoy.model.RouteInfo
import com.example.convoy.BuildConfig
import com.example.convoy.network.OsrmApiService
import com.example.convoy.network.OsrmRoute
import com.example.convoy.util.PolylineDecoder
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

object RoutingRepository {
    private val apiService: OsrmApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BuildConfig.OSRM_BASE_URL)
            .client(
                OkHttpClient.Builder()
                    .addInterceptor { chain ->
                        chain.proceed(
                            chain.request().newBuilder()
                                .header("User-Agent", "CONVOY/1.0 (Android; com.example.convoy)")
                                .build()
                        )
                    }
                    .connectTimeout(10, TimeUnit.SECONDS)
                    .readTimeout(15, TimeUnit.SECONDS)
                    .build()
            )
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(OsrmApiService::class.java)
    }

    suspend fun calculateRoutes(
        origin: MemberLocation,
        destLat: Double,
        destLng: Double,
        stops: List<DestinationStop> = emptyList()
    ): Result<List<RouteInfo>> {
        val coordsStr = buildOsrmCoordinates(origin, stops, destLat, destLng)
        return try {
            val response = apiService.getRoute(coordsStr)
            if (!response.isSuccessful) {
                throw IllegalStateException("Routing service returned HTTP ${response.code()}")
            }
            val body = response.body()
                ?: throw IllegalStateException("Routing service returned an empty response")
            if (body.code != "Ok") {
                throw IllegalStateException("Routing service could not find a route (${body.code})")
            }
            val routes = body.routes.map { it.toRouteInfo() }
            if (routes.isEmpty()) throw IllegalStateException("Routing service returned no routes")
            Result.success(routes)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(e)
        }
    }
}

internal fun OsrmRoute.toRouteInfo(): RouteInfo {
    require(geometry.isNotBlank()) { "Routing service returned a route without geometry" }
    val points = PolylineDecoder.decode(geometry)
    require(points.size >= 2) { "Routing service returned incomplete route geometry" }
    val instructions = legs.flatMap { leg ->
        leg.steps.mapNotNull { step ->
            val location = step.maneuver.location
            if (location.size < 2) return@mapNotNull null
            NavigationInstruction(
                text = formatManeuverInstruction(
                    type = step.maneuver.type,
                    modifier = step.maneuver.modifier,
                    roadName = step.name
                ),
                maneuverType = step.maneuver.type,
                modifier = step.maneuver.modifier,
                roadName = step.name,
                latitude = location[1],
                longitude = location[0],
                distanceMeters = step.distance,
                durationSeconds = step.duration
            )
        }
    }
    return RouteInfo(
        points = points,
        distanceMeters = distance,
        durationSeconds = duration,
        instructions = instructions
    )
}

internal fun buildOsrmCoordinates(
    origin: MemberLocation,
    stops: List<DestinationStop>,
    destinationLatitude: Double,
    destinationLongitude: Double
): String = buildList {
    add("${origin.longitude},${origin.latitude}")
    stops.forEach { add("${it.longitude},${it.latitude}") }
    add("$destinationLongitude,$destinationLatitude")
}.joinToString(";")

internal fun formatManeuverInstruction(type: String, modifier: String, roadName: String): String {
    val road = roadName.takeIf { it.isNotBlank() }?.let { " onto $it" }.orEmpty()
    return when (type.lowercase()) {
        "depart" -> "Head out$road"
        "arrive" -> "You have arrived"
        "turn", "end of road", "fork", "on ramp", "off ramp", "merge" ->
            "Turn ${modifier.ifBlank { "ahead" }}$road"
        "roundabout", "rotary", "roundabout turn" -> "Enter the roundabout$road"
        "exit roundabout", "exit rotary" -> "Exit the roundabout$road"
        "continue", "new name", "notification" -> "Continue$road"
        else -> "Continue$road"
    }
}
