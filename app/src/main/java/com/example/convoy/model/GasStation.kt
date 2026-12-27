package com.example.convoy.model

data class GasStation(
    val id: String = "",
    val name: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val brand: String = "",
    val operator: String = ""
)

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
