package com.example.convoy.network

import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Query

interface OverpassApiService {
    @GET("api/interpreter")
    suspend fun getGasStations(
        @Query("data", encoded = true) overpassQuery: String
    ): Response<OverpassResponse>
}
