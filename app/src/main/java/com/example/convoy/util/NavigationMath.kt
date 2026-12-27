package com.example.convoy.util

import com.example.convoy.model.MemberLocation
import com.example.convoy.model.NavigationInstruction
import com.example.convoy.model.RouteInfo
import com.example.convoy.model.RoutePoint
import com.example.convoy.repository.LocationRepository
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.sin

fun distanceToRouteMeters(latitude: Double, longitude: Double, route: RouteInfo): Double {
    if (route.points.isEmpty()) return Double.POSITIVE_INFINITY
    if (route.points.size == 1) {
        val point = route.points.single()
        return LocationRepository.calculateDistanceMeters(latitude, longitude, point.latitude, point.longitude)
    }
    val projection = projectToRoute(latitude, longitude, route) ?: return Double.POSITIVE_INFINITY
    return LocationRepository.calculateDistanceMeters(
        latitude, longitude, projection.point.latitude, projection.point.longitude
    )
}

fun bearingDegrees(fromLatitude: Double, fromLongitude: Double, toLatitude: Double, toLongitude: Double): Double {
    val startLatitude = Math.toRadians(fromLatitude)
    val endLatitude = Math.toRadians(toLatitude)
    val deltaLongitude = Math.toRadians(toLongitude - fromLongitude)
    val y = sin(deltaLongitude) * cos(endLatitude)
    val x = cos(startLatitude) * sin(endLatitude) -
        sin(startLatitude) * cos(endLatitude) * cos(deltaLongitude)
    return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
}

fun cardinalDirection(bearing: Double): String {
    val directions = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    val index = (bearing / 45.0).roundToInt() % directions.size
    return directions[index]
}

fun upcomingInstruction(route: RouteInfo, location: MemberLocation): NavigationInstruction? {
    if (route.points.isEmpty() || route.instructions.isEmpty()) return null
    val currentRouteIndex = route.points.indices.minByOrNull { index ->
        val point = route.points[index]
        LocationRepository.calculateDistanceMeters(
            location.latitude, location.longitude, point.latitude, point.longitude
        )
    } ?: return null

    val indexedInstructions = route.instructions.mapNotNull { instruction ->
        val index = route.points.indices.minByOrNull { pointIndex ->
            val point = route.points[pointIndex]
            LocationRepository.calculateDistanceMeters(
                instruction.latitude, instruction.longitude, point.latitude, point.longitude
            )
        } ?: return@mapNotNull null
        index to instruction
    }

    return indexedInstructions.firstOrNull { (index, instruction) ->
        index >= currentRouteIndex && instruction.maneuverType != "depart"
    }?.second ?: indexedInstructions.lastOrNull()?.second
}

fun distanceToInstructionMeters(location: MemberLocation, instruction: NavigationInstruction): Double =
    LocationRepository.calculateDistanceMeters(
        location.latitude,
        location.longitude,
        instruction.latitude,
        instruction.longitude
    )

fun distanceAlongRouteToInstruction(
    location: MemberLocation,
    route: RouteInfo,
    instruction: NavigationInstruction
): Double {
    val current = projectToRoute(location.latitude, location.longitude, route)
    val target = projectToRoute(instruction.latitude, instruction.longitude, route)
    if (current == null || target == null || target.progress < current.progress) {
        return distanceToInstructionMeters(location, instruction)
    }

    var distance = LocationRepository.calculateDistanceMeters(
        location.latitude,
        location.longitude,
        current.point.latitude,
        current.point.longitude
    )
    if (current.segmentIndex == target.segmentIndex) {
        val start = route.points[current.segmentIndex]
        val end = route.points[current.segmentIndex + 1]
        val segmentDistance = LocationRepository.calculateDistanceMeters(
            start.latitude, start.longitude, end.latitude, end.longitude
        )
        distance += segmentDistance * (target.fraction - current.fraction)
    } else {
        for (index in current.segmentIndex..target.segmentIndex) {
            val start = route.points[index]
            val end = route.points[index + 1]
            val segmentDistance = LocationRepository.calculateDistanceMeters(
                start.latitude, start.longitude, end.latitude, end.longitude
            )
            distance += when (index) {
                current.segmentIndex -> segmentDistance * (1.0 - current.fraction)
                target.segmentIndex -> segmentDistance * target.fraction
                else -> segmentDistance
            }
        }
    }
    distance += LocationRepository.calculateDistanceMeters(
        target.point.latitude,
        target.point.longitude,
        instruction.latitude,
        instruction.longitude
    )
    return distance
}

fun routeProgressFraction(location: MemberLocation, route: RouteInfo): Double {
    val projection = projectToRoute(location.latitude, location.longitude, route) ?: return 0.0
    var distanceBeforeProjection = 0.0
    var totalDistance = 0.0
    route.points.zipWithNext().forEachIndexed { index, (start, end) ->
        val segmentDistance = LocationRepository.calculateDistanceMeters(
            start.latitude, start.longitude, end.latitude, end.longitude
        )
        totalDistance += segmentDistance
        when {
            index < projection.segmentIndex -> distanceBeforeProjection += segmentDistance
            index == projection.segmentIndex ->
                distanceBeforeProjection += segmentDistance * projection.fraction
        }
    }
    return if (totalDistance <= 0.0) 0.0 else (distanceBeforeProjection / totalDistance).coerceIn(0.0, 1.0)
}

private data class RouteProjection(
    val segmentIndex: Int,
    val fraction: Double,
    val point: RoutePoint,
    val distanceMeters: Double
) {
    val progress: Double get() = segmentIndex + fraction
}

private fun projectToRoute(latitude: Double, longitude: Double, route: RouteInfo): RouteProjection? {
    if (route.points.size < 2) return null
    val latitudeScale = 111_320.0
    val longitudeScale = latitudeScale * cos(Math.toRadians(latitude))
    return (0 until route.points.lastIndex).map { index ->
        val start = route.points[index]
        val end = route.points[index + 1]
        val startX = (start.longitude - longitude) * longitudeScale
        val startY = (start.latitude - latitude) * latitudeScale
        val endX = (end.longitude - longitude) * longitudeScale
        val endY = (end.latitude - latitude) * latitudeScale
        val dx = endX - startX
        val dy = endY - startY
        val lengthSquared = dx * dx + dy * dy
        val fraction = if (lengthSquared == 0.0) {
            0.0
        } else {
            ((-startX * dx - startY * dy) / lengthSquared).coerceIn(0.0, 1.0)
        }
        val point = RoutePoint(
            latitude = start.latitude + (end.latitude - start.latitude) * fraction,
            longitude = start.longitude + (end.longitude - start.longitude) * fraction
        )
        RouteProjection(index, fraction, point, hypot(startX + fraction * dx, startY + fraction * dy))
    }
        .minByOrNull { it.distanceMeters }
}
