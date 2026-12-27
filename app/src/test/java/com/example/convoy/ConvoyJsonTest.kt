package com.example.convoy

import com.example.convoy.model.Convoy
import com.example.convoy.model.ConvoyMember
import com.example.convoy.model.ConvoyRole
import com.example.convoy.model.Destination
import com.example.convoy.model.DestinationStop
import com.example.convoy.model.MemberLocation
import com.example.convoy.repository.convoyFromJson
import com.example.convoy.repository.convoyToJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ConvoyJsonTest {

    private val sampleConvoy = Convoy(
        convoyId = "convoy_abc12345",
        name = "Roadtrip to Coast",
        leaderId = "uid_leader",
        invitationCode = "AB12CD",
        createdAt = 1_700_000_000_000L,
        destination = Destination(
            latitude = 30.0444,
            longitude = 31.2357,
            name = "Cairo Tower",
            address = "Zamalek, Cairo",
            updatedBy = "uid_leader",
            stops = listOf(
                DestinationStop(
                    stopId = "stop-1",
                    name = "Fuel stop",
                    address = "Ring Road",
                    latitude = 30.1,
                    longitude = 31.3
                )
            )
        ),
        members = mapOf(
            "uid_leader" to ConvoyMember(
                userId = "uid_leader",
                username = "Seif",
                role = ConvoyRole.LEADER,
                vehicleInfo = "Red SUV",
                joinedAt = 1_700_000_000_100L,
                isOnline = true,
                location = MemberLocation(
                    latitude = 30.05,
                    longitude = 31.24,
                    heading = 180f,
                    speed = 12.5f,
                    accuracy = 5f,
                    updatedAt = 1_700_000_000_200L
                )
            ),
            "uid_member" to ConvoyMember(
                userId = "uid_member",
                username = "Omar",
                role = ConvoyRole.MEMBER,
                vehicleInfo = "White Sedan"
            )
        )
    )

    @Test
    fun roundTripPreservesAllFields() {
        val json = convoyToJson(sampleConvoy)
        val restored = convoyFromJson(json)
        assertEquals(sampleConvoy, restored)
    }

    @Test
    fun malformedJsonReturnsNull() {
        assertNull(convoyFromJson("not-json"))
        assertNull(convoyFromJson(""))
        assertNull(convoyFromJson("{broken"))
    }

    @Test
    fun handlesConvoyWithoutDestinationOrLocation() {
        val minimal = Convoy(
            convoyId = "convoy_x",
            name = "Minimal",
            leaderId = "u1",
            invitationCode = "ZZZZ22",
            members = mapOf("u1" to ConvoyMember(userId = "u1", username = "A", role = ConvoyRole.LEADER))
        )
        val restored = convoyFromJson(convoyToJson(minimal))
        assertNotNull(restored)
        assertEquals(minimal.copy(createdAt = restored!!.createdAt), restored)
        assertNull(restored.destination)
        assertNull(restored.members["u1"]?.location)
    }
}
