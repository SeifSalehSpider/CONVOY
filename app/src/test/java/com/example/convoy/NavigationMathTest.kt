package com.example.convoy

import com.example.convoy.model.MemberLocation
import com.example.convoy.model.DestinationStop
import com.example.convoy.model.NavigationInstruction
import com.example.convoy.model.RouteInfo
import com.example.convoy.model.RoutePoint
import com.example.convoy.network.OsrmManeuver
import com.example.convoy.network.OsrmRoute
import com.example.convoy.network.OsrmLeg
import com.example.convoy.network.OsrmStep
import com.example.convoy.repository.formatManeuverInstruction
import com.example.convoy.repository.buildOsrmCoordinates
import com.example.convoy.repository.toRouteInfo
import com.example.convoy.util.distanceAlongRouteToInstruction
import com.example.convoy.util.distanceToRouteMeters
import com.example.convoy.util.routeProgressFraction
import com.example.convoy.util.bearingDegrees
import com.example.convoy.util.cardinalDirection
import com.example.convoy.util.upcomingInstruction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationMathTest {
    private val route = RouteInfo(
        points = listOf(
            RoutePoint(30.0, 31.0),
            RoutePoint(30.01, 31.0),
            RoutePoint(30.02, 31.0)
        ),
        instructions = listOf(
            NavigationInstruction(
                text = "Turn right",
                maneuverType = "turn",
                latitude = 30.01,
                longitude = 31.0
            ),
            NavigationInstruction(
                text = "Arrive",
                maneuverType = "arrive",
                latitude = 30.02,
                longitude = 31.0
            )
        )
    )

    @Test
    fun `distance to route is zero for a point on route`() {
        assertEquals(0.0, distanceToRouteMeters(30.005, 31.0, route), 0.01)
    }

    @Test
    fun `distance to route grows for a point away from route`() {
        assertTrue(distanceToRouteMeters(30.005, 31.01, route) > 900.0)
    }

    @Test
    fun `upcoming instruction selects the next maneuver ahead`() {
        val next = upcomingInstruction(route, MemberLocation(30.005, 31.0))
        assertEquals("Turn right", next?.text)
    }

    @Test
    fun `instruction progress reaches arrival when near route end`() {
        val next = upcomingInstruction(route, MemberLocation(30.019, 31.0))
        assertEquals("Arrive", next?.text)
    }

    @Test
    fun `route progress uses the projected position between geometry points`() {
        assertEquals(0.5, routeProgressFraction(MemberLocation(30.01, 31.0), route), 0.01)
    }

    @Test
    fun `distance to next turn follows route geometry`() {
        val turn = route.instructions.first()
        val distance = distanceAlongRouteToInstruction(MemberLocation(30.005, 31.0), route, turn)
        assertTrue(distance in 540.0..570.0)
    }

    @Test
    fun `OSRM maneuver details become readable turn instructions`() {
        assertEquals(
            "Turn right onto Cairo Road",
            formatManeuverInstruction("turn", "right", "Cairo Road")
        )
        assertEquals("You have arrived", formatManeuverInstruction("arrive", "", ""))
    }

    @Test
    fun `OSRM route conversion preserves maneuver metadata`() {
        val converted = OsrmRoute(
            geometry = "????",
            distance = 250.0,
            duration = 40.0,
            legs = listOf(
                OsrmLeg(
                    steps = listOf(
                        OsrmStep(
                            distance = 100.0,
                            duration = 20.0,
                            name = "Cairo Road",
                            maneuver = OsrmManeuver(
                                type = "turn",
                                modifier = "right",
                                location = listOf(0.0, 0.0)
                            )
                        )
                    )
                )
            )
        ).toRouteInfo()

        assertEquals(250.0, converted.distanceMeters, 0.0)
        assertEquals(1, converted.instructions.size)
        assertEquals("Turn right onto Cairo Road", converted.instructions.single().text)
    }

    @Test
    fun `waypoints are sent to OSRM in trip order`() {
        val coordinates = buildOsrmCoordinates(
            origin = MemberLocation(30.0, 31.0),
            stops = listOf(DestinationStop(latitude = 30.5, longitude = 31.5)),
            destinationLatitude = 31.0,
            destinationLongitude = 32.0
        )
        assertEquals("31.0,30.0;31.5,30.5;32.0,31.0", coordinates)
    }

    @Test
    fun `nearby bearing is converted to a compass direction`() {
        val bearing = bearingDegrees(30.0, 31.0, 30.0, 32.0)
        assertEquals("E", cardinalDirection(bearing))
        assertEquals("N", cardinalDirection(359.0))
    }
}
