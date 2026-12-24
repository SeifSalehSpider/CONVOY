package com.example.convoy.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AccountCleanupTest {

    @Test
    fun `last member leaves - convoy is disbanded`() {
        assertNull(nextLeaderAfterRemoval("u1", "u1", emptyList()))
    }

    @Test
    fun `leader leaves - leadership transfers to the next remaining member`() {
        assertEquals("u2", nextLeaderAfterRemoval("u1", "u1", listOf("u2", "u3")))
    }

    @Test
    fun `non-leader leaves - leader stays`() {
        assertEquals("u1", nextLeaderAfterRemoval("u1", "u2", listOf("u1", "u3")))
    }

    @Test
    fun `stale leader id - falls back to a remaining member`() {
        assertEquals("u2", nextLeaderAfterRemoval("ghost", "u3", listOf("u2", "u3")))
    }
}
