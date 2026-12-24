package com.example.convoy

import com.example.convoy.repository.LocationRepository
import org.junit.Test

import org.junit.Assert.*

/**
 * Example local unit test, which will execute on the development machine (host).
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
class ExampleUnitTest {
    @Test
    fun knownCoordinatesDistanceIsCorrect() {
        val cairoToGiza = LocationRepository.calculateDistanceMeters(
            30.0444, 31.2357,
            30.0131, 31.2089
        )
        assertTrue(cairoToGiza in 4_000.0..5_000.0)
    }

    @Test
    fun separationThresholdIsEnforced() {
        val leader = com.example.convoy.model.MemberLocation(30.0444, 31.2357)
        val close = com.example.convoy.model.MemberLocation(30.0445, 31.2358)
        val far = com.example.convoy.model.MemberLocation(29.5, 31.0)

        assertFalse(LocationRepository.isMemberSeparated(leader, close, 150.0))
        assertTrue(LocationRepository.isMemberSeparated(leader, far, 150.0))
    }
}