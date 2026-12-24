package com.example.convoy

import com.example.convoy.repository.ProfileRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ProfileRulesTest {

    @Test
    fun normalizesWhitespace() {
        assertEquals("Seif Ahmed", ProfileRules.normalize("  Seif   Ahmed  "))
    }

    @Test
    fun acceptsValidProfileAndOptionalVehicle() {
        assertNull(ProfileRules.validate("Seif", ""))
        assertNull(ProfileRules.validate("Seif", "Red SUV"))
        assertNull(ProfileRules.validate("  Seif  ", "White Toyota Corolla 2020"))
    }

    @Test
    fun rejectsBlankAndTooShortNames() {
        assertNotNull(ProfileRules.validate("", "Red SUV"))
        assertNotNull(ProfileRules.validate("   ", "Red SUV"))
        assertNotNull(ProfileRules.validate("A", ""))
    }

    @Test
    fun rejectsTooLongNameAndVehicle() {
        assertNotNull(ProfileRules.validate("A".repeat(ProfileRules.MAX_NAME_LENGTH + 1), ""))
        assertNotNull(ProfileRules.validate("Seif", "X".repeat(ProfileRules.MAX_VEHICLE_LENGTH + 1)))
        assertNull(ProfileRules.validate("A".repeat(ProfileRules.MAX_NAME_LENGTH), "X".repeat(ProfileRules.MAX_VEHICLE_LENGTH)))
    }

    @Test
    fun providerLabelsAreHumanReadable() {
        assertEquals("Facebook", ProfileRules.providerLabel("facebook.com"))
        assertEquals("Google", ProfileRules.providerLabel("google.com"))
        assertEquals("custom", ProfileRules.providerLabel("custom"))
    }
}
