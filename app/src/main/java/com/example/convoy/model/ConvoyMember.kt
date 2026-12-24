package com.example.convoy.model

enum class ConvoyRole {
    LEADER,
    MEMBER
}

data class ConvoyMember(
    val userId: String = "",
    val username: String = "",
    val role: ConvoyRole = ConvoyRole.MEMBER,
    val vehicleInfo: String = "",
    val joinedAt: Long = System.currentTimeMillis(),
    val isOnline: Boolean = true,
    val location: MemberLocation? = null
)
