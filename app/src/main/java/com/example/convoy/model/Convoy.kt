package com.example.convoy.model

data class Convoy(
    val convoyId: String = "",
    val name: String = "",
    val leaderId: String = "",
    val invitationCode: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val destination: Destination? = null,
    val members: Map<String, ConvoyMember> = emptyMap()
)
