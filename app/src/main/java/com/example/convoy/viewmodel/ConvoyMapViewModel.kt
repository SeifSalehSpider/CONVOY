package com.example.convoy.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.convoy.model.Convoy
import com.example.convoy.model.Destination
import com.example.convoy.model.DestinationStop
import com.example.convoy.model.hasCoordinates
import com.example.convoy.model.MemberLocation
import com.example.convoy.model.NearbyCategory
import com.example.convoy.model.NearbyPlace
import com.example.convoy.model.NavigationInstruction
import com.example.convoy.model.PlaceSearchResult
import com.example.convoy.model.RouteInfo
import com.example.convoy.repository.AuthRepository
import com.example.convoy.repository.ConvoyRepository
import com.example.convoy.repository.LocationRepository
import com.example.convoy.repository.PlaceSearchRepository
import com.example.convoy.repository.PoiRepository
import com.example.convoy.repository.RoutingRepository
import com.example.convoy.util.distanceAlongRouteToInstruction
import com.example.convoy.util.distanceToRouteMeters
import com.example.convoy.util.routeProgressFraction
import com.example.convoy.util.upcomingInstruction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

class ConvoyMapViewModel : ViewModel() {
    val activeConvoy: StateFlow<Convoy?> = ConvoyRepository.activeConvoy
    val currentUserLocation: StateFlow<MemberLocation?> = LocationRepository.lastKnownLocation

    private val _currentRoute = MutableStateFlow<RouteInfo?>(null)
    val currentRoute: StateFlow<RouteInfo?> = _currentRoute.asStateFlow()

    private val _routeAlternatives = MutableStateFlow<List<RouteInfo>>(emptyList())
    val routeAlternatives: StateFlow<List<RouteInfo>> = _routeAlternatives.asStateFlow()

    private val _selectedRouteIndex = MutableStateFlow(0)
    val selectedRouteIndex: StateFlow<Int> = _selectedRouteIndex.asStateFlow()

    private val _routeError = MutableStateFlow<String?>(null)
    val routeError: StateFlow<String?> = _routeError.asStateFlow()

    private val _destinationUpdateError = MutableStateFlow<String?>(null)
    val destinationUpdateError: StateFlow<String?> = _destinationUpdateError.asStateFlow()

    private val _isUpdatingDestination = MutableStateFlow(false)
    val isUpdatingDestination: StateFlow<Boolean> = _isUpdatingDestination.asStateFlow()

    private val _placeResults = MutableStateFlow<List<PlaceSearchResult>>(emptyList())
    val placeResults: StateFlow<List<PlaceSearchResult>> = _placeResults.asStateFlow()

    private val _isSearchingPlaces = MutableStateFlow(false)
    val isSearchingPlaces: StateFlow<Boolean> = _isSearchingPlaces.asStateFlow()

    private val _placeSearchError = MutableStateFlow<String?>(null)
    val placeSearchError: StateFlow<String?> = _placeSearchError.asStateFlow()

    private val _nearbyPlaces = MutableStateFlow<List<NearbyPlace>>(emptyList())
    val nearbyPlaces: StateFlow<List<NearbyPlace>> = _nearbyPlaces.asStateFlow()

    private val _nearbyCategory = MutableStateFlow(NearbyCategory.FUEL)
    val nearbyCategory: StateFlow<NearbyCategory> = _nearbyCategory.asStateFlow()

    private val _isLoadingNearbyPlaces = MutableStateFlow(false)
    val isLoadingNearbyPlaces: StateFlow<Boolean> = _isLoadingNearbyPlaces.asStateFlow()

    private val _nearbyPlacesError = MutableStateFlow<String?>(null)
    val nearbyPlacesError: StateFlow<String?> = _nearbyPlacesError.asStateFlow()

    private val _upcomingInstruction = MutableStateFlow<NavigationInstruction?>(null)
    val upcomingInstruction: StateFlow<NavigationInstruction?> = _upcomingInstruction.asStateFlow()

    private val _distanceToNextTurn = MutableStateFlow<Double?>(null)
    val distanceToNextTurn: StateFlow<Double?> = _distanceToNextTurn.asStateFlow()

    private val _remainingDistanceMeters = MutableStateFlow<Double?>(null)
    val remainingDistanceMeters: StateFlow<Double?> = _remainingDistanceMeters.asStateFlow()

    private val _remainingDurationSeconds = MutableStateFlow<Double?>(null)
    val remainingDurationSeconds: StateFlow<Double?> = _remainingDurationSeconds.asStateFlow()

    private val _isOffRoute = MutableStateFlow(false)
    val isOffRoute: StateFlow<Boolean> = _isOffRoute.asStateFlow()

    private val _hasArrived = MutableStateFlow(false)
    val hasArrived: StateFlow<Boolean> = _hasArrived.asStateFlow()

    private val _isNavigationActive = MutableStateFlow(false)
    val isNavigationActive: StateFlow<Boolean> = _isNavigationActive.asStateFlow()

    private val _separationWarning = MutableStateFlow<String?>(null)
    val separationWarning: StateFlow<String?> = _separationWarning.asStateFlow()

    private val _isCalculatingRoute = MutableStateFlow(false)
    val isCalculatingRoute: StateFlow<Boolean> = _isCalculatingRoute.asStateFlow()

    private var routeJob: Job? = null
    private var guidanceJob: Job? = null
    private var placeSearchJob: Job? = null
    private var nearbySearchJob: Job? = null
    private var destinationKey: String? = null
    private var lastRouteRequestAt = 0L
    private var offRouteReadings = 0
    private var routeRequestGeneration = 0
    private var placeSearchGeneration = 0
    private var nearbySearchGeneration = 0

    init {
        viewModelScope.launch {
            combine(activeConvoy, currentUserLocation) { convoy, location -> convoy to location }
                .collect { (convoy, location) -> updateGuidance(convoy, location) }
        }
    }

    private fun updateGuidance(convoy: Convoy?, location: MemberLocation?) {
        updateSeparationWarning(convoy, location)
        val destination = convoy?.destination?.takeIf { it.hasCoordinates() }
        if (destination == null) {
            routeJob?.cancel()
            routeRequestGeneration += 1
            routeJob = null
            destinationKey = null
            _currentRoute.value = null
            _routeAlternatives.value = emptyList()
            _selectedRouteIndex.value = 0
            _routeError.value = null
            _isCalculatingRoute.value = false
            guidanceJob?.cancel()
            guidanceJob = null
            _upcomingInstruction.value = null
            _distanceToNextTurn.value = null
            _remainingDistanceMeters.value = null
            _remainingDurationSeconds.value = null
            _isOffRoute.value = false
            _hasArrived.value = false
            _isNavigationActive.value = false
            offRouteReadings = 0
            return
        }
        if (location == null) return

        val key = destination.toString()
        if (destinationKey != key) {
            destinationKey = key
            offRouteReadings = 0
            _currentRoute.value = null
            _routeAlternatives.value = emptyList()
            _selectedRouteIndex.value = 0
            _upcomingInstruction.value = null
            _distanceToNextTurn.value = null
            requestRoutes(location, destination)
        }

        _hasArrived.value = LocationRepository.calculateDistanceMeters(
            location.latitude,
            location.longitude,
            destination.latitude,
            destination.longitude
        ) <= ARRIVAL_RADIUS_METERS

        val route = _currentRoute.value
        if (route != null && route.points.isNotEmpty()) {
            guidanceJob?.cancel()
            guidanceJob = viewModelScope.launch {
                val analysis = withContext(Dispatchers.Default) {
                    val next = upcomingInstruction(route, location)
                    GuidanceAnalysis(
                        distanceFromRoute = distanceToRouteMeters(location.latitude, location.longitude, route),
                        nextInstruction = next,
                        distanceToNextTurn = next?.let {
                            distanceAlongRouteToInstruction(location, route, it)
                        },
                        routeProgress = routeProgressFraction(location, route)
                    )
                }
                if (destinationKey != key || _currentRoute.value != route) return@launch
                // Require several consecutive off-route readings before showing the banner and rerouting.
                val isOffRouteReading = analysis.distanceFromRoute > OFF_ROUTE_THRESHOLD_METERS
                offRouteReadings = if (isOffRouteReading) offRouteReadings + 1 else 0
                _isOffRoute.value = offRouteReadings >= OFF_ROUTE_READINGS_REQUIRED
                _upcomingInstruction.value = analysis.nextInstruction
                _distanceToNextTurn.value = analysis.distanceToNextTurn
                _remainingDistanceMeters.value = route.distanceMeters * (1.0 - analysis.routeProgress)
                _remainingDurationSeconds.value = route.durationSeconds * (1.0 - analysis.routeProgress)

                val elapsed = System.currentTimeMillis() - lastRouteRequestAt
                if (offRouteReadings >= OFF_ROUTE_READINGS_REQUIRED &&
                    elapsed >= REROUTE_COOLDOWN_MILLIS &&
                    routeJob?.isActive != true
                ) {
                    requestRoutes(location, destination)
                }
            }
        }
    }

    private fun updateSeparationWarning(convoy: Convoy?, loc: MemberLocation?) {
        if (convoy == null || loc == null) {
            _separationWarning.value = null
            return
        }
        val leaderMember = convoy.members[convoy.leaderId]
        val currentUserId = AuthRepository.getCurrentUserId()
        if (leaderMember != null && leaderMember.userId != currentUserId) {
            val isSeparated = LocationRepository.isMemberSeparated(leaderMember.location, loc, 1500.0)
            if (isSeparated) {
                _separationWarning.value = "You are separated from the Leader (${leaderMember.username}) by >1.5 km!"
            } else {
                _separationWarning.value = null
            }
        } else {
            _separationWarning.value = null
        }
    }

    private fun requestRoutes(origin: MemberLocation, destination: Destination) {
        routeJob?.cancel()
        val requestGeneration = ++routeRequestGeneration
        lastRouteRequestAt = System.currentTimeMillis()
        routeJob = viewModelScope.launch {
            _isCalculatingRoute.value = true
            _routeError.value = null
            try {
                delay(ROUTE_REQUEST_DEBOUNCE_MILLIS)
                val result = RoutingRepository.calculateRoutes(
                    origin,
                    destination.latitude,
                    destination.longitude,
                    destination.stops
                )
                if (requestGeneration == routeRequestGeneration) {
                    result.onSuccess { routes ->
                        _routeAlternatives.value = routes
                        _selectedRouteIndex.value = 0
                        _currentRoute.value = routes.firstOrNull()
                        offRouteReadings = 0
                        _isOffRoute.value = false
                        updateGuidance(activeConvoy.value, currentUserLocation.value)
                    }.onFailure { error ->
                        _routeError.value = error.message ?: "Could not calculate a route"
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                if (requestGeneration == routeRequestGeneration) {
                    _isCalculatingRoute.value = false
                }
            }
        }
    }

    fun selectRoute(index: Int) {
        _routeAlternatives.value.getOrNull(index)?.let { route ->
            _selectedRouteIndex.value = index
            _currentRoute.value = route
            updateGuidance(activeConvoy.value, currentUserLocation.value)
        }
    }

    fun searchPlaces(context: Context, query: String) {
        placeSearchJob?.cancel()
        val generation = ++placeSearchGeneration
        placeSearchJob = viewModelScope.launch {
            _isSearchingPlaces.value = true
            _placeSearchError.value = null
            _placeResults.value = emptyList()
            try {
                val result = PlaceSearchRepository.search(context, query)
                if (generation == placeSearchGeneration) {
                    result.onSuccess { _placeResults.value = it }
                        .onFailure { error ->
                            _placeSearchError.value = error.message ?: "Place search failed"
                        }
                }
            } finally {
                if (generation == placeSearchGeneration) _isSearchingPlaces.value = false
            }
        }
    }

    fun clearPlaceSearch() {
        placeSearchJob?.cancel()
        placeSearchGeneration += 1
        _isSearchingPlaces.value = false
        _placeResults.value = emptyList()
        _placeSearchError.value = null
    }

    fun startNavigation() {
        val route = _currentRoute.value
        _isNavigationActive.value = route != null
        if (route != null && route.instructions.isEmpty()) {
            _routeError.value = "This route does not include turn instructions"
        }
    }

    fun stopNavigation() {
        _isNavigationActive.value = false
    }

    fun clearDestinationUpdateError() {
        _destinationUpdateError.value = null
    }

    fun clearDestination(onComplete: (Result<Unit>) -> Unit = {}) {
        val convoy = activeConvoy.value ?: run {
            onComplete(Result.failure(IllegalStateException("No active convoy")))
            return
        }
        if (!isLeader()) {
            onComplete(Result.failure(IllegalStateException("Only the convoy leader can end the trip")))
            return
        }
        viewModelScope.launch {
            _isUpdatingDestination.value = true
            _destinationUpdateError.value = null
            try {
                val result = ConvoyRepository.clearDestination(convoy.convoyId)
                result.onFailure { _destinationUpdateError.value = it.message ?: "Could not end the convoy trip" }
                onComplete(result)
            } finally {
                _isUpdatingDestination.value = false
            }
        }
    }

    suspend fun addNearbyPlaceAsStop(
        name: String,
        address: String,
        latitude: Double,
        longitude: Double
    ): Result<Unit> {
        val convoy = activeConvoy.value
            ?: return Result.failure(IllegalStateException("No active convoy"))
        if (!isLeader()) {
            return Result.failure(IllegalStateException("Only the convoy leader can add a shared stop"))
        }
        if (!latitude.isFinite() || !longitude.isFinite() ||
            latitude !in -90.0..90.0 || longitude !in -180.0..180.0
        ) {
            return Result.failure(IllegalArgumentException("The selected place has invalid coordinates"))
        }
        _isUpdatingDestination.value = true
        _destinationUpdateError.value = null
        return try {
            val destination = convoy.destination
            val result = if (destination == null) {
                ConvoyRepository.setDestination(
                    convoy.convoyId,
                    Destination(
                        latitude = latitude,
                        longitude = longitude,
                        name = name,
                        address = address,
                        updatedBy = AuthRepository.getCurrentUserId()
                    )
                )
            } else {
                ConvoyRepository.addDestinationStop(
                    convoy.convoyId,
                    DestinationStop(
                        stopId = UUID.randomUUID().toString(),
                        name = name,
                        address = address,
                        latitude = latitude,
                        longitude = longitude
                    )
                )
            }
            result.onFailure { _destinationUpdateError.value = it.message ?: "Could not add the shared stop" }
            result
        } finally {
            _isUpdatingDestination.value = false
        }
    }

    fun searchNearbyServices(category: NearbyCategory) {
        nearbySearchJob?.cancel()
        val generation = ++nearbySearchGeneration
        _nearbyCategory.value = category
        val location = currentUserLocation.value
        if (location == null) {
            _isLoadingNearbyPlaces.value = false
            _nearbyPlacesError.value = "Your location is not available yet"
            _nearbyPlaces.value = emptyList()
            return
        }
        nearbySearchJob = viewModelScope.launch {
            _isLoadingNearbyPlaces.value = true
            _nearbyPlacesError.value = null
            try {
                val result = PoiRepository.findNearbyServices(
                    location.latitude,
                    location.longitude,
                    category
                )
                if (generation == nearbySearchGeneration) {
                    result.onSuccess { _nearbyPlaces.value = it }
                        .onFailure { error ->
                            _nearbyPlaces.value = emptyList()
                            _nearbyPlacesError.value = error.message ?: "Nearby search failed"
                        }
                }
            } finally {
                if (generation == nearbySearchGeneration) _isLoadingNearbyPlaces.value = false
            }
        }
    }

    fun isLeader(): Boolean {
        val currentUserId = AuthRepository.getCurrentUserId()
        return activeConvoy.value?.leaderId == currentUserId
    }

    fun setDestination(
        name: String,
        address: String,
        lat: Double,
        lng: Double,
        onComplete: (Result<Unit>) -> Unit
    ) {
        val convoy = activeConvoy.value ?: run {
            onComplete(Result.failure(IllegalStateException("No active convoy")))
            return
        }
        if (!isLeader()) {
            onComplete(Result.failure(IllegalStateException("Only the convoy leader can set the destination")))
            return
        }
        if (!lat.isFinite() || !lng.isFinite() ||
            lat !in -90.0..90.0 || lng !in -180.0..180.0
        ) {
            onComplete(Result.failure(IllegalArgumentException("The selected destination has invalid coordinates")))
            return
        }
        val currentUserId = AuthRepository.getCurrentUserId()
        val dest = Destination(
            latitude = lat,
            longitude = lng,
            name = name,
            address = address,
            updatedBy = currentUserId
        )
        viewModelScope.launch {
            _isUpdatingDestination.value = true
            _destinationUpdateError.value = null
            try {
                val result = ConvoyRepository.setDestination(convoy.convoyId, dest)
                result.onFailure { _destinationUpdateError.value = it.message ?: "Could not set the shared destination" }
                onComplete(result)
            } finally {
                _isUpdatingDestination.value = false
            }
        }
    }

    fun transferLeadership(newLeaderId: String) {
        val convoy = activeConvoy.value ?: return
        ConvoyRepository.transferLeadership(convoy.convoyId, newLeaderId)
    }

    fun leaveConvoy(onLeft: () -> Unit) {
        val convoy = activeConvoy.value ?: return
        val userId = AuthRepository.getCurrentUserId()
        ConvoyRepository.leaveConvoy(convoy.convoyId, userId)
        onLeft()
    }

    private companion object {
        const val OFF_ROUTE_THRESHOLD_METERS = 65.0
        const val OFF_ROUTE_READINGS_REQUIRED = 3
        const val REROUTE_COOLDOWN_MILLIS = 15_000L
        const val ROUTE_REQUEST_DEBOUNCE_MILLIS = 400L
        const val ARRIVAL_RADIUS_METERS = 35.0
    }

    private data class GuidanceAnalysis(
        val distanceFromRoute: Double,
        val nextInstruction: NavigationInstruction?,
        val distanceToNextTurn: Double?,
        val routeProgress: Double
    )
}
