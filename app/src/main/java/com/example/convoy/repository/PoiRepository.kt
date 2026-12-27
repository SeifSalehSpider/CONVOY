package com.example.convoy.repository

import com.example.convoy.model.NearbyCategory
import com.example.convoy.model.NearbyPlace
import com.example.convoy.network.OverpassApiService
import kotlinx.coroutines.CancellationException
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object PoiRepository {
    private val api: OverpassApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://overpass-api.de/")
            .client(
                OkHttpClient.Builder()
                    .addInterceptor { chain ->
                        chain.proceed(
                            chain.request().newBuilder()
                                .header("User-Agent", "CONVOY/1.0 (Android; com.example.convoy)")
                                .build()
                        )
                    }
                    .connectTimeout(15, TimeUnit.SECONDS)
                    .readTimeout(25, TimeUnit.SECONDS)
                    .build()
            )
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(OverpassApiService::class.java)
    }

    suspend fun findNearbyServices(
        latitude: Double,
        longitude: Double,
        category: NearbyCategory,
        radiusMeters: Int = 5_000
    ): Result<List<NearbyPlace>> = try {
        require(latitude in -90.0..90.0 && longitude in -180.0..180.0) {
            "Location is outside valid coordinate bounds"
        }
        require(radiusMeters in 100..50_000) { "Search radius must be between 100 m and 50 km" }
        val query = buildQuery(latitude, longitude, category, radiusMeters)
        val response = api.getGasStations(query)
        if (!response.isSuccessful) {
            throw IllegalStateException("Nearby services returned HTTP ${response.code()}")
        }
        val elements = response.body()?.elements
            ?: throw IllegalStateException("Nearby services returned an empty response")
        val places = elements.mapNotNull { element ->
            val lat = element.lat ?: element.center?.lat
            val lon = element.lon ?: element.center?.lon
            if (lat == null || lon == null) return@mapNotNull null
            NearbyPlace(
                id = "${element.type}:${element.id}",
                name = element.tags?.get("name")
                    ?: element.tags?.get("brand")
                    ?: category.label,
                address = listOfNotNull(
                    element.tags?.get("addr:street"),
                    element.tags?.get("addr:housenumber"),
                    element.tags?.get("addr:city")
                ).joinToString(", "),
                category = category,
                latitude = lat,
                longitude = lon,
                openingHours = element.tags?.get("opening_hours").orEmpty()
            )
        }
        Result.success(
            places.sortedBy { place ->
                LocationRepository.calculateDistanceMeters(
                    latitude, longitude, place.latitude, place.longitude
                )
            }
        )
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        Result.failure(e)
    }

    private fun buildQuery(
        latitude: Double,
        longitude: Double,
        category: NearbyCategory,
        radiusMeters: Int
    ): String {
        val around = "(around:$radiusMeters,$latitude,$longitude)"
        val filters = when (category) {
            NearbyCategory.FUEL ->
                """nwr["amenity"="fuel"]$around;"""
            NearbyCategory.RESTAURANT ->
                """nwr["amenity"~"^(restaurant|fast_food|cafe)$"]$around;"""
            NearbyCategory.CAR_SERVICE ->
                """nwr["shop"~"^(car_repair|car_parts|tyres)$"]$around;nwr["amenity"="car_wash"]$around;"""
            NearbyCategory.HOSPITAL ->
                """nwr["amenity"~"^(hospital|clinic|doctors)$"]$around;"""
        }
        return "[out:json][timeout:20];($filters);out center tags 80;"
    }
}
