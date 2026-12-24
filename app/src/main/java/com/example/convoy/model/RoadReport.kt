package com.example.convoy.model

data class RoadReport(
    val reportId: String = "",
    val type: String = "",
    val description: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val reportedBy: String = "",
    val reportedByName: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val expiresAt: Long = System.currentTimeMillis() + 7_200_000
)
