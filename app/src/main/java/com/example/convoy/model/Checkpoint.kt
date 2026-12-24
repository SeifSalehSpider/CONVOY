package com.example.convoy.model

data class Checkpoint(
    val checkpointId: String = "",
    val name: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val createdBy: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
