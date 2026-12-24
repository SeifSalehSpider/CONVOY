package com.example.convoy.repository

/** Pure validation / normalisation rules for profile fields (unit-tested). */
object ProfileRules {
    const val MIN_NAME_LENGTH = 2
    const val MAX_NAME_LENGTH = 24
    const val MAX_VEHICLE_LENGTH = 40

    /** Collapses repeated whitespace and trims. */
    fun normalize(input: String): String = input.trim().replace(Regex("\\s+"), " ")

    /**
     * Returns a human readable error, or null when valid.
     * Vehicle info is optional.
     */
    fun validate(username: String, vehicleInfo: String): String? {
        val name = normalize(username)
        return when {
            name.isBlank() -> "Please enter your driver name"
            name.length < MIN_NAME_LENGTH -> "Name must be at least $MIN_NAME_LENGTH characters"
            name.length > MAX_NAME_LENGTH -> "Name must be at most $MAX_NAME_LENGTH characters"
            vehicleInfo.trim().length > MAX_VEHICLE_LENGTH -> "Vehicle info must be at most $MAX_VEHICLE_LENGTH characters"
            else -> null
        }
    }

    fun providerLabel(providerId: String): String = when (providerId) {
        "facebook.com" -> "Facebook"
        "google.com" -> "Google"
        "password" -> "Email"
        "phone" -> "Phone"
        else -> providerId
    }
}
