package com.example.convoy.repository

import com.example.convoy.model.GasStation
import com.example.convoy.network.OverpassApiService
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object PoiRepository {
    private val api: OverpassApiService

    init {
        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .addInterceptor(HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
            })
            .build()
        val retrofit = Retrofit.Builder()
            .baseUrl("https://overpass-api.de/")
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
        api = retrofit.create(OverpassApiService::class.java)
    }

    suspend fun findGasStations(latitude: Double, longitude: Double, radiusMeters: Int = 5_000): List<GasStation> {
        val query = "[out:json];node[\"amenity\"=\"fuel\"](around:$radiusMeters,$latitude,$longitude);out 50;"
        return try {
            val response = api.getGasStations(query)
            if (!response.isSuccessful) return emptyList()
            response.body()?.elements?.mapNotNull { element ->
                val lat = element.lat
                val lon = element.lon
                if (lat == null || lon == null) null
                else GasStation(
                    id = element.id.toString(),
                    name = element.tags?.get("name") ?: "Gas station",
                    latitude = lat,
                    longitude = lon,
                    brand = element.tags?.get("brand") ?: "",
                    operator = element.tags?.get("operator") ?: ""
                )
            }.orEmpty()
        } catch (_: Exception) {
            emptyList()
        }
    }
}
