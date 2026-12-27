package com.example.convoy.repository

import android.content.Context
import android.location.Geocoder
import com.example.convoy.model.PlaceSearchResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

@Suppress("DEPRECATION")
object PlaceSearchRepository {
    suspend fun search(context: Context, query: String): Result<List<PlaceSearchResult>> =
        withContext(Dispatchers.IO) {
            try {
                val cleanQuery = query.trim()
                require(cleanQuery.isNotBlank()) { "Enter a place name to search" }
                check(Geocoder.isPresent()) { "Place search is unavailable on this device" }
                val results = Geocoder(context.applicationContext, Locale.getDefault())
                    .getFromLocationName(cleanQuery, 8)
                    ?: throw IllegalStateException("Place search returned no response")
                Result.success(
                    results.mapNotNull { address ->
                        if (!address.hasLatitude() || !address.hasLongitude()) return@mapNotNull null
                        val addressLine = address.getAddressLine(0).orEmpty()
                        PlaceSearchResult(
                            name = address.featureName?.takeIf { it.isNotBlank() } ?: cleanQuery,
                            address = addressLine,
                            latitude = address.latitude,
                            longitude = address.longitude
                        )
                    }
                )
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Result.failure(e)
            }
        }
}
