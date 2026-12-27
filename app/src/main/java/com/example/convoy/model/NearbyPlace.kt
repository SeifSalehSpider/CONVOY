package com.example.convoy.model

enum class NearbyCategory(val label: String) {
    FUEL("Gas stations"),
    RESTAURANT("Restaurants"),
    CAR_SERVICE("Car services"),
    HOSPITAL("Hospitals")
}

data class NearbyPlace(
    val id: String = "",
    val name: String = "",
    val address: String = "",
    val category: NearbyCategory = NearbyCategory.FUEL,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val openingHours: String = ""
)
