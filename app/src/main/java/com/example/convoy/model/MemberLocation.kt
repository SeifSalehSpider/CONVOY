package com.example.convoy.model

data class MemberLocation(
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val heading: Float = 0f,
    val speed: Float = 0f, // in m/s or km/h
    val accuracy: Float = 0f,
    val updatedAt: Long = System.currentTimeMillis()
)
