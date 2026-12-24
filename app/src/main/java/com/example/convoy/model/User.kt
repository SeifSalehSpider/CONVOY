package com.example.convoy.model

data class User(
    val userId: String = "",
    val username: String = "",
    val profileImage: String = "",
    val vehicleInfo: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    /** True while the account is still an anonymous guest (not linked to a social provider). */
    val isAnonymous: Boolean = true,
    /** Firebase provider ids linked to this UID, e.g. "facebook.com". */
    val linkedProviders: List<String> = emptyList(),
    val email: String = ""
) {
    val hasFacebookLinked: Boolean
        get() = linkedProviders.any { it.equals("facebook.com", ignoreCase = true) }
}
