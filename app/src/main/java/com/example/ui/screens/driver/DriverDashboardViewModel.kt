package com.example.ui.screens.driver

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.model.AccountType
import com.example.core.model.AuthenticatedSession
import com.example.core.model.CargoOffer
import com.example.core.model.ChatMessage
import com.example.core.model.Conversation
import com.example.core.model.ConversationContextType
import com.example.core.model.ConversationStatus
import com.example.core.model.DriverAvailabilityStatus
import com.example.core.model.DriverNotificationItem
import com.example.core.model.DriverSection
import com.example.core.model.DriverSmartMatchFilter
import com.example.core.model.NotificationDeepLink
import com.example.core.model.NotificationPreferencesDoc
import com.example.core.model.NotificationTargetType
import com.example.core.model.Operation
import com.example.core.model.OperationStatus
import com.example.core.model.PendingOutgoingMessage
import com.example.core.model.RouteCalculationResult
import com.example.core.model.SmartCargoMatch
import com.example.core.model.Vehicle
import com.example.core.model.VehicleAvailabilityStatus
import com.example.core.model.VehicleCategory
import com.example.data.DriverRepository
import com.example.data.RoutesRepository
import com.example.data.StreamResult
import com.example.domain.DriverFinanceCalculator
import com.example.domain.MessagingLogic
import com.example.domain.NotificationLogic
import com.example.domain.ReturnCargoMatcher
import com.example.domain.SmartMatchingEngine
import com.example.location.DeviceLocationProvider
import com.example.location.DeviceLocationResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class DriverDashboardViewModel(
    private val session: AuthenticatedSession.StandardUser,
    private val repository: DriverRepository,
    appContext: Context? = null,
    private val routesRepository: RoutesRepository = RoutesRepository(appContext),
    private val locationProvider: DeviceLocationProvider? = appContext?.let { DeviceLocationProvider(it) }
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        DriverDashboardUiState(
            currentUserUid = session.uid,
            locationSharingEnabled = session.profile?.locationSharingEnabled == true,
            currentLatitude = session.profile?.currentLatitude,
            currentLongitude = session.profile?.currentLongitude,
            currentLocationLabel = session.profile?.currentLocationLabel.orEmpty(),
            locationUpdatedAtMillis = session.profile?.locationUpdatedAt?.toDate()?.time
        )
    )
    val uiState: StateFlow<DriverDashboardUiState> = _uiState.asStateFlow()

    private var messagesJob: Job? = null
    private var routeJob: Job? = null

    private val driverDisplayName: String
        get() = session.profile?.fullName?.takeIf { it.isNotBlank() } ?: session.email

    init {
        val uid = session.uid
        viewModelScope.launch {
            repository.observeDriverVehicles(uid).collect { result ->
                _uiState.update { state ->
                    recomputeDerived(state.copy(vehicles = result))
                }
            }
        }
        viewModelScope.launch {
            repository.observeDriverOperations(uid).collect { result ->
                _uiState.update { state ->
                    recomputeDerived(state.copy(driverOperations = result))
                }
            }
        }
        viewModelScope.launch {
            repository.observeOpenCargoRequests().collect { result ->
                _uiState.update { state ->
                    recomputeDerived(state.copy(openCargoRequests = result))
                }
            }
        }
        viewModelScope.launch {
            repository.observeDriverOffers(uid).collect { result ->
                _uiState.update { state ->
                    recomputeDerived(state.copy(cargoOffers = result))
                }
            }
        }
        viewModelScope.launch {
            repository.observeDriverCommissions(uid).collect { result ->
                _uiState.update { state ->
                    recomputeDerived(state.copy(commissionRecords = result))
                }
            }
        }
        viewModelScope.launch {
            repository.observeDriverReviews(uid).collect { result ->
                _uiState.update { it.copy(reviews = result) }
            }
        }
        viewModelScope.launch {
            repository.observeDriverNotifications(uid, NotificationLogic.NOTIFICATIONS_PAGE_SIZE).collect { result ->
                _uiState.update { state ->
                    val canLoadMore = if (result is StreamResult.Data) {
                        if (state.olderNotifications.isNotEmpty()) {
                            state.hasMoreOlderNotifications
                        } else {
                            result.items.size >= NotificationLogic.NOTIFICATIONS_PAGE_SIZE
                        }
                    } else {
                        state.hasMoreOlderNotifications
                    }
                    state.copy(
                        notifications = result,
                        hasMoreOlderNotifications = canLoadMore
                    )
                }
            }
        }
        viewModelScope.launch {
            repository.observeNotificationPreferences(uid).collect { prefs ->
                _uiState.update { it.copy(notificationPreferences = prefs) }
            }
        }
        viewModelScope.launch {
            repository.observeDeviceTokens(uid).collect { result ->
                _uiState.update { it.copy(deviceTokens = result) }
            }
        }
        viewModelScope.launch {
            repository.observeDriverConversations(uid).collect { result ->
                _uiState.update { it.copy(conversations = result) }
                if (result is StreamResult.Data) {
                    markActiveConversationAsReadIfNeeded()
                }
            }
        }
        viewModelScope.launch {
            repository.observeSavedMatches(uid).collect { result ->
                _uiState.update { state ->
                    recomputeDerived(state.copy(savedMatches = result))
                }
            }
        }
        viewModelScope.launch {
            repository.syncDriverPublicProfile(session)
        }
    }

    private fun recomputeDerived(state: DriverDashboardUiState): DriverDashboardUiState {
        val openCargo = (state.openCargoRequests as? StreamResult.Data)?.items.orEmpty()
        val ops = (state.driverOperations as? StreamResult.Data)?.items.orEmpty()
        val vehicles = (state.vehicles as? StreamResult.Data)?.items.orEmpty()
        val offers = (state.cargoOffers as? StreamResult.Data)?.items.orEmpty()
        val commissions = (state.commissionRecords as? StreamResult.Data)?.items.orEmpty()
        val savedIds = state.savedMatchIds
        val driverAvail = session.profile?.resolvedAvailabilityStatus() ?: DriverAvailabilityStatus.AVAILABLE

        val classified = ReturnCargoMatcher.classifyOpportunities(
            openCargoRequests = openCargo,
            driverTrips = ops,
            driverVehicles = vehicles,
            driverOffers = offers
        )
        val smartMatches = SmartMatchingEngine.evaluateDriverOpportunities(
            openCargoRequests = openCargo,
            driverTrips = ops,
            driverVehicles = vehicles,
            driverOffers = offers,
            savedOperationIds = savedIds,
            driverAvailability = driverAvail
        )
        val (earningsSummary, monthlyCommissions) = DriverFinanceCalculator.summarize(
            driverOperations = ops,
            commissionRecords = commissions
        )
        return state.copy(
            opportunities = classified,
            smartMatches = smartMatches,
            earningsSummary = earningsSummary,
            monthlyCommissions = monthlyCommissions
        )
    }

    fun updateSmartMatchFilter(filter: DriverSmartMatchFilter) {
        _uiState.update { it.copy(smartMatchFilter = filter) }
    }

    fun toggleSavedMatch(
        match: SmartCargoMatch,
        save: Boolean,
        savedMessage: String,
        removedMessage: String
    ) {
        executeMutation(if (save) savedMessage else removedMessage) {
            repository.toggleSavedMatch(session, match, save)
        }
    }

    fun acceptOpenCargoOpportunity(
        match: SmartCargoMatch,
        vehicle: Vehicle,
        successMessage: String
    ) {
        executeMutation(successMessage) {
            repository.acceptOpenCargoOpportunity(
                session = session,
                driverName = driverDisplayName,
                cargo = match.operation,
                vehicle = vehicle,
                isReturnMatch = match.isReturnMatch
            ).map { }
        }
    }

    fun selectSection(section: DriverSection) {
        if (section != DriverSection.MESSAGES) {
            messagesJob?.cancel()
            messagesJob = null
            _uiState.update {
                it.copy(
                    selectedSection = section,
                    previousSectionBeforeMessages = null,
                    previousSectionBeforeNotifications = if (section == DriverSection.NOTIFICATIONS) {
                        it.previousSectionBeforeNotifications
                    } else {
                        null
                    },
                    activeConversationId = null,
                    activeMessages = StreamResult.Data(emptyList()),
                    olderMessages = emptyList(),
                    hasMoreOlderMessages = false,
                    isLoadingOlderMessages = false
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    selectedSection = section,
                    previousSectionBeforeNotifications = null
                )
            }
        }
    }

    fun openNotificationsSection() {
        val current = _uiState.value
        val prev = if (current.selectedSection != DriverSection.NOTIFICATIONS) {
            current.selectedSection
        } else {
            current.previousSectionBeforeNotifications
        }
        messagesJob?.cancel()
        messagesJob = null
        _uiState.update {
            it.copy(
                selectedSection = DriverSection.NOTIFICATIONS,
                previousSectionBeforeNotifications = prev,
                previousSectionBeforeMessages = null,
                activeConversationId = null,
                activeMessages = StreamResult.Data(emptyList())
            )
        }
    }

    fun returnFromNotifications() {
        val target = _uiState.value.previousSectionBeforeNotifications ?: DriverSection.HOME
        selectSection(target)
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun postMessage(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun setDriverAvailability(status: DriverAvailabilityStatus, successMessage: String) {
        executeMutation(successMessage) {
            repository.updateDriverAvailability(session, status)
        }
    }

    fun refreshDriverLocation(enableSharing: Boolean = true, successMessage: String = "") {
        val provider = locationProvider
        if (provider == null) {
            _uiState.update {
                it.copy(
                    driverLocationResult = DeviceLocationResult.Failed("Location service unavailable."),
                    isUpdatingLocation = false
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isUpdatingLocation = true) }
            when (val res = provider.fetchCurrentLocation()) {
                is DeviceLocationResult.Success -> {
                    val label = res.nearestWilaya.englishName
                    repository.updateDriverLocation(
                        session = session,
                        latitude = res.latitude,
                        longitude = res.longitude,
                        locationLabel = label,
                        sharingEnabled = enableSharing
                    ).onSuccess {
                        _uiState.update { state ->
                            state.copy(
                                isUpdatingLocation = false,
                                driverLocationResult = res,
                                locationSharingEnabled = enableSharing,
                                currentLatitude = res.latitude,
                                currentLongitude = res.longitude,
                                currentLocationLabel = label,
                                locationUpdatedAtMillis = System.currentTimeMillis(),
                                snackbarMessage = successMessage.ifBlank { null }
                            )
                        }
                    }.onFailure { error ->
                        _uiState.update { state ->
                            state.copy(
                                isUpdatingLocation = false,
                                driverLocationResult = res,
                                snackbarMessage = error.localizedMessage ?: "Location sync failed"
                            )
                        }
                    }
                }
                else -> {
                    _uiState.update {
                        it.copy(
                            isUpdatingLocation = false,
                            driverLocationResult = res
                        )
                    }
                }
            }
        }
    }

    fun setLocationSharingEnabled(enabled: Boolean, successMessage: String = "") {
        val lat = _uiState.value.currentLatitude
        val lng = _uiState.value.currentLongitude
        val label = _uiState.value.currentLocationLabel
        if (enabled && (lat == null || lng == null) && locationProvider != null) {
            refreshDriverLocation(enableSharing = true, successMessage = successMessage)
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isUpdatingLocation = true) }
            repository.updateDriverLocation(
                session = session,
                latitude = lat,
                longitude = lng,
                locationLabel = label,
                sharingEnabled = enabled
            ).onSuccess {
                _uiState.update { state ->
                    state.copy(
                        isUpdatingLocation = false,
                        locationSharingEnabled = enabled,
                        currentLatitude = if (enabled) state.currentLatitude else null,
                        currentLongitude = if (enabled) state.currentLongitude else null,
                        currentLocationLabel = if (enabled) state.currentLocationLabel else "",
                        locationUpdatedAtMillis = if (enabled) System.currentTimeMillis() else state.locationUpdatedAtMillis,
                        snackbarMessage = successMessage.ifBlank { null }
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isUpdatingLocation = false,
                        snackbarMessage = error.localizedMessage ?: "Location update failed"
                    )
                }
            }
        }
    }

    fun computeRoute(
        originLat: Double?,
        originLng: Double?,
        destLat: Double?,
        destLng: Double?,
        languageCode: String = "en-US"
    ) {
        routeJob?.cancel()
        routeJob = viewModelScope.launch {
            _uiState.update { it.copy(routeCalculation = RouteCalculationResult.Loading) }
            val res = routesRepository.computeDrivingRoute(
                originLat = originLat,
                originLng = originLng,
                destLat = destLat,
                destLng = destLng,
                languageCode = languageCode
            )
            _uiState.update { it.copy(routeCalculation = res) }
        }
    }

    fun resetRouteCalculation() {
        routeJob?.cancel()
        _uiState.update { it.copy(routeCalculation = RouteCalculationResult.Idle) }
    }

    fun uploadVehiclePhoto(uri: Uri, onUploaded: (String) -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isUploadingPhoto = true) }
            repository.uploadImageToStorage(session, uri, folder = "vehicles")
                .onSuccess { url ->
                    _uiState.update { it.copy(isUploadingPhoto = false) }
                    onUploaded(url)
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isUploadingPhoto = false,
                            snackbarMessage = error.localizedMessage ?: "Upload failed"
                        )
                    }
                }
        }
    }

    fun updateDriverProfile(
        fullName: String,
        phoneNumber: String,
        photoUri: Uri?,
        currentPhotoUrl: String,
        successMessage: String
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, isUploadingPhoto = photoUri != null) }
            val resolvedPhotoUrl = if (photoUri != null) {
                val upload = repository.uploadImageToStorage(session, photoUri, folder = "profile")
                if (upload.isFailure) {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            isUploadingPhoto = false,
                            snackbarMessage = upload.exceptionOrNull()?.localizedMessage ?: "Upload failed"
                        )
                    }
                    return@launch
                }
                upload.getOrNull()
            } else {
                currentPhotoUrl.takeIf { it.isNotBlank() }
            }

            repository.updateDriverProfile(
                session = session,
                fullName = fullName,
                phoneNumber = phoneNumber,
                photoUrl = resolvedPhotoUrl
            ).onSuccess {
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        isUploadingPhoto = false,
                        snackbarMessage = successMessage
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        isUploadingPhoto = false,
                        snackbarMessage = error.localizedMessage ?: "Update failed"
                    )
                }
            }
        }
    }

    fun saveVehicle(
        editingVehicleId: String?,
        category: VehicleCategory,
        brandModel: String,
        plateNumber: String,
        registrationInfo: String,
        year: Int,
        maxCapacityKg: Double,
        availableCapacityKg: Double,
        availabilityStatus: VehicleAvailabilityStatus,
        imageUrls: List<String>,
        successMessage: String
    ) {
        executeMutation(successMessage) {
            if (editingVehicleId == null) {
                repository.addVehicle(
                    session = session,
                    driverName = driverDisplayName,
                    category = category,
                    brandModel = brandModel,
                    plateNumber = plateNumber,
                    registrationInfo = registrationInfo,
                    year = year,
                    maxCapacityKg = maxCapacityKg,
                    availableCapacityKg = availableCapacityKg,
                    availabilityStatus = availabilityStatus,
                    imageUrls = imageUrls
                ).map { }
            } else {
                repository.updateVehicleSpecs(
                    session = session,
                    vehicleId = editingVehicleId,
                    category = category,
                    brandModel = brandModel,
                    plateNumber = plateNumber,
                    registrationInfo = registrationInfo,
                    year = year,
                    maxCapacityKg = maxCapacityKg,
                    availableCapacityKg = availableCapacityKg,
                    availabilityStatus = availabilityStatus,
                    imageUrls = imageUrls
                )
            }
        }
    }

    fun updateVehicleOperationalStatus(
        vehicle: Vehicle,
        availableCapacityKg: Double,
        availabilityStatus: VehicleAvailabilityStatus,
        successMessage: String
    ) {
        executeMutation(successMessage) {
            repository.updateVehicleOperationalStatus(
                session = session,
                vehicle = vehicle,
                availableCapacityKg = availableCapacityKg,
                availabilityStatus = availabilityStatus
            )
        }
    }

    fun deleteVehicle(vehicleId: String, successMessage: String) {
        executeMutation(successMessage) {
            repository.deleteVehicle(session, vehicleId)
        }
    }

    fun publishOrUpdateTrip(
        editingTripId: String?,
        vehicle: Vehicle,
        originWilaya: String,
        destinationWilaya: String,
        departureDateMillis: Long,
        returnDateMillis: Long?,
        availableCapacityKg: Double,
        notes: String,
        status: OperationStatus,
        successMessage: String,
        originCity: String = "",
        pickupAddress: String = "",
        pickupLatitude: Double? = null,
        pickupLongitude: Double? = null,
        destinationCity: String = "",
        deliveryAddress: String = "",
        destinationLatitude: Double? = null,
        destinationLongitude: Double? = null,
        estimatedDistanceKm: Double? = null,
        estimatedDurationMinutes: Int? = null,
        encodedPolyline: String = ""
    ) {
        executeMutation(successMessage) {
            if (editingTripId == null) {
                repository.publishTrip(
                    session = session,
                    driverName = driverDisplayName,
                    vehicle = vehicle,
                    originWilaya = originWilaya,
                    destinationWilaya = destinationWilaya,
                    departureDateMillis = departureDateMillis,
                    returnDateMillis = returnDateMillis,
                    availableCapacityKg = availableCapacityKg,
                    notes = notes,
                    originCity = originCity,
                    pickupAddress = pickupAddress,
                    pickupLatitude = pickupLatitude,
                    pickupLongitude = pickupLongitude,
                    destinationCity = destinationCity,
                    deliveryAddress = deliveryAddress,
                    destinationLatitude = destinationLatitude,
                    destinationLongitude = destinationLongitude,
                    estimatedDistanceKm = estimatedDistanceKm,
                    estimatedDurationMinutes = estimatedDurationMinutes,
                    encodedPolyline = encodedPolyline
                ).map { }
            } else {
                repository.updateTrip(
                    session = session,
                    tripId = editingTripId,
                    vehicle = vehicle,
                    originWilaya = originWilaya,
                    destinationWilaya = destinationWilaya,
                    departureDateMillis = departureDateMillis,
                    returnDateMillis = returnDateMillis,
                    availableCapacityKg = availableCapacityKg,
                    notes = notes,
                    newStatus = status,
                    originCity = originCity,
                    pickupAddress = pickupAddress,
                    pickupLatitude = pickupLatitude,
                    pickupLongitude = pickupLongitude,
                    destinationCity = destinationCity,
                    deliveryAddress = deliveryAddress,
                    destinationLatitude = destinationLatitude,
                    destinationLongitude = destinationLongitude,
                    estimatedDistanceKm = estimatedDistanceKm,
                    estimatedDurationMinutes = estimatedDurationMinutes,
                    encodedPolyline = encodedPolyline
                )
            }
        }
    }

    fun cancelTrip(tripId: String, reason: String, successMessage: String) {
        executeMutation(successMessage) {
            repository.cancelTrip(session, tripId, reason)
        }
    }

    fun advanceShipment(
        operation: Operation,
        nextStatus: OperationStatus,
        confirmCompletion: Boolean,
        problemNote: String? = null,
        successMessage: String
    ) {
        executeMutation(successMessage) {
            repository.advanceShipment(
                session = session,
                operation = operation,
                nextStatus = nextStatus,
                confirmCompletion = confirmCompletion,
                problemReportNote = problemNote
            )
        }
    }

    fun submitCargoOffer(
        cargo: Operation,
        vehicle: Vehicle,
        proposedPriceDzd: Double,
        isReturnMatch: Boolean,
        message: String,
        duplicateOrInvalidMessage: String,
        successMessage: String
    ) {
        val validationError = ReturnCargoMatcher.validateOfferSubmission(
            cargo = cargo,
            vehicle = vehicle,
            proposedPriceDzd = proposedPriceDzd,
            existingOffers = _uiState.value.allOffers
        )
        if (validationError != null) {
            _uiState.update { it.copy(snackbarMessage = duplicateOrInvalidMessage) }
            return
        }
        executeMutation(successMessage) {
            repository.submitCargoOffer(
                session = session,
                driverName = driverDisplayName,
                cargo = cargo,
                vehicle = vehicle,
                proposedPriceDzd = proposedPriceDzd,
                isReturnMatch = isReturnMatch,
                message = message
            ).map { }
        }
    }

    fun withdrawCargoOffer(offerId: String, successMessage: String) {
        executeMutation(successMessage) {
            repository.withdrawCargoOffer(session, offerId)
        }
    }

    fun acceptBookingRequest(offer: CargoOffer, successMessage: String) {
        executeMutation(successMessage) {
            repository.acceptBookingRequest(session, driverDisplayName, offer).map { }
        }
    }

    fun rejectBookingRequest(offer: CargoOffer, successMessage: String) {
        executeMutation(successMessage) {
            repository.rejectBookingRequest(session, offer)
        }
    }

    fun markNotificationRead(notificationId: String) {
        if (notificationId.isBlank()) return
        viewModelScope.launch {
            repository.markNotificationRead(session, notificationId)
        }
    }

    fun markAllNotificationsRead(successMessage: String) {
        val unreadIds = _uiState.value.allNotifications.filter { !it.read }.map { it.id }
        if (unreadIds.isEmpty()) return
        executeMutation(successMessage) {
            repository.markAllNotificationsRead(session, unreadIds)
        }
    }

    fun deleteNotification(notification: DriverNotificationItem, successMessage: String) {
        executeMutation(successMessage) {
            repository.deleteNotification(session, notification).onSuccess {
                _uiState.update { state ->
                    state.copy(olderNotifications = state.olderNotifications.filterNot { it.id == notification.id })
                }
            }
        }
    }

    fun loadOlderNotifications() {
        val current = _uiState.value
        if (current.isLoadingOlderNotifications || !current.hasMoreOlderNotifications) return
        val cursor = current.allNotifications
            .mapNotNull { it.createdAt }
            .minByOrNull { it.seconds } ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingOlderNotifications = true) }
            repository.loadOlderNotifications(
                session = session,
                beforeTimestamp = cursor,
                limit = NotificationLogic.NOTIFICATIONS_PAGE_SIZE
            ).onSuccess { loaded ->
                _uiState.update { state ->
                    state.copy(
                        olderNotifications = NotificationLogic.mergePaginatedNotifications(
                            liveTail = state.olderNotifications,
                            olderItems = loaded
                        ),
                        hasMoreOlderNotifications = loaded.size >= NotificationLogic.NOTIFICATIONS_PAGE_SIZE,
                        isLoadingOlderNotifications = false
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isLoadingOlderNotifications = false,
                        snackbarMessage = error.localizedMessage ?: "Failed to load notifications"
                    )
                }
            }
        }
    }

    fun updateNotificationPreferences(
        prefs: NotificationPreferencesDoc,
        successMessage: String
    ) {
        _uiState.update { it.copy(notificationPreferences = prefs) }
        executeMutation(successMessage) {
            repository.saveNotificationPreferences(session, prefs)
        }
    }

    fun refreshDeviceToken(
        languageCode: String,
        successMessage: String,
        failureMessage: String
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true) }
            repository.syncCurrentDeviceToken(session, languageCode)
                .onSuccess {
                    _uiState.update { it.copy(isSubmitting = false, snackbarMessage = successMessage) }
                }
                .onFailure {
                    _uiState.update { it.copy(isSubmitting = false, snackbarMessage = failureMessage) }
                }
        }
    }

    fun handleNotificationDeepLink(deepLink: NotificationDeepLink) {
        if (deepLink.notificationId.isNotBlank()) {
            markNotificationRead(deepLink.notificationId)
        }
        when (deepLink.targetType) {
            NotificationTargetType.CONVERSATION -> {
                if (deepLink.targetId.isNotBlank()) {
                    openConversation(deepLink.targetId, rememberPreviousSection = false)
                } else {
                    selectSection(DriverSection.MESSAGES)
                }
            }
            NotificationTargetType.CARGO_DETAILS -> selectSection(DriverSection.SMART_MATCHES)
            NotificationTargetType.BOOKING_DETAILS,
            NotificationTargetType.OFFER_DETAILS -> selectSection(DriverSection.CARGO)
            NotificationTargetType.SHIPMENT_TRACKING -> selectSection(DriverSection.TRIPS)
            NotificationTargetType.VEHICLE_MANAGEMENT -> selectSection(DriverSection.VEHICLES)
            NotificationTargetType.FINANCE -> selectSection(DriverSection.FINANCE)
            NotificationTargetType.REVIEWS,
            NotificationTargetType.PROFILE -> selectSection(DriverSection.PROFILE)
            NotificationTargetType.DRIVER_DETAILS,
            NotificationTargetType.HOME -> selectSection(DriverSection.HOME)
        }
    }

    fun openConversation(
        conversationId: String,
        rememberPreviousSection: Boolean = false
    ) {
        messagesJob?.cancel()
        val current = _uiState.value
        val savedPrev = when {
            rememberPreviousSection && current.selectedSection != DriverSection.MESSAGES ->
                current.selectedSection
            current.selectedSection == DriverSection.MESSAGES -> current.previousSectionBeforeMessages
            else -> null
        }
        _uiState.update {
            it.copy(
                activeConversationId = conversationId,
                activeMessages = StreamResult.Loading,
                olderMessages = emptyList(),
                hasMoreOlderMessages = false,
                isLoadingOlderMessages = false,
                previousSectionBeforeMessages = savedPrev,
                selectedSection = DriverSection.MESSAGES
            )
        }
        messagesJob = viewModelScope.launch {
            repository.observeConversationMessages(
                conversationId = conversationId,
                limit = MessagingLogic.MESSAGES_PAGE_SIZE
            ).collect { result ->
                _uiState.update { state ->
                    val confirmedIds = if (result is StreamResult.Data) {
                        result.items.flatMap { msg ->
                            listOfNotNull(msg.id.takeIf { it.isNotBlank() }, msg.clientMessageId.takeIf { it.isNotBlank() })
                        }.toSet()
                    } else {
                        emptySet()
                    }
                    val remainingPending = if (confirmedIds.isEmpty()) {
                        state.pendingMessages
                    } else {
                        state.pendingMessages.filterNot { it.clientMessageId in confirmedIds }
                    }
                    val canLoadMore = if (result is StreamResult.Data) {
                        if (state.olderMessages.isNotEmpty()) {
                            state.hasMoreOlderMessages
                        } else {
                            result.items.size >= MessagingLogic.MESSAGES_PAGE_SIZE
                        }
                    } else {
                        state.hasMoreOlderMessages
                    }
                    state.copy(
                        activeMessages = result,
                        pendingMessages = remainingPending,
                        hasMoreOlderMessages = canLoadMore
                    )
                }
                if (result is StreamResult.Data) {
                    markActiveConversationAsReadIfNeeded()
                }
            }
        }
    }

    fun startConversationWithOwner(
        ownerUid: String,
        ownerName: String,
        operationId: String,
        routeSummary: String,
        ownerRole: AccountType = AccountType.MERCHANT,
        contextType: ConversationContextType? = null,
        contextTitle: String = ""
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true) }
            val resolvedRole = resolveOwnerRole(ownerUid, operationId, ownerRole)
            repository.openOrCreateConversation(
                session = session,
                driverName = driverDisplayName,
                ownerUid = ownerUid,
                ownerName = ownerName,
                operationId = operationId,
                routeSummary = routeSummary,
                ownerRole = resolvedRole,
                contextType = contextType,
                contextTitle = contextTitle
            ).onSuccess { convId ->
                _uiState.update { it.copy(isSubmitting = false) }
                openConversation(convId, rememberPreviousSection = true)
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        snackbarMessage = error.localizedMessage ?: "Unable to open conversation"
                    )
                }
            }
        }
    }

    private fun resolveOwnerRole(
        ownerUid: String,
        operationId: String,
        fallback: AccountType
    ): AccountType {
        val opMatch = _uiState.value.allOperations.firstOrNull { it.id == operationId }
            ?: (_uiState.value.openCargoRequests as? StreamResult.Data)?.items?.firstOrNull { it.id == operationId }
        if (opMatch?.customerUid == ownerUid) return AccountType.CUSTOMER
        if (opMatch?.merchantUid == ownerUid) return AccountType.MERCHANT
        val offerMatch = _uiState.value.allOffers.firstOrNull {
            it.ownerUid == ownerUid && (operationId.isBlank() || it.operationId == operationId)
        }
        return when (offerMatch?.ownerRole?.uppercase()) {
            AccountType.CUSTOMER.firestoreValue -> AccountType.CUSTOMER
            AccountType.MERCHANT.firestoreValue -> AccountType.MERCHANT
            else -> fallback
        }
    }

    fun closeConversationDetail() {
        messagesJob?.cancel()
        messagesJob = null
        _uiState.update {
            it.copy(
                activeConversationId = null,
                activeMessages = StreamResult.Data(emptyList()),
                olderMessages = emptyList(),
                hasMoreOlderMessages = false,
                isLoadingOlderMessages = false
            )
        }
    }

    fun returnToPreviousSection() {
        val target = _uiState.value.previousSectionBeforeMessages ?: DriverSection.HOME
        selectSection(target)
    }

    fun loadOlderMessages(conversation: Conversation) {
        val current = _uiState.value
        if (current.isLoadingOlderMessages || !current.hasMoreOlderMessages) return
        val oldestMessage = current.resolvedActiveMessages
            .map { it.message }
            .filter { it.createdAt != null }
            .minByOrNull { it.createdAt?.seconds ?: Long.MAX_VALUE }
            ?: return
        val cursor = oldestMessage.createdAt ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingOlderMessages = true) }
            repository.loadOlderMessages(
                conversationId = conversation.id,
                beforeTimestamp = cursor,
                limit = MessagingLogic.MESSAGES_PAGE_SIZE
            ).onSuccess { loaded ->
                _uiState.update { state ->
                    val mergedOlder = (loaded + state.olderMessages)
                        .distinctBy { it.id.ifBlank { it.clientMessageId } }
                    state.copy(
                        olderMessages = mergedOlder,
                        hasMoreOlderMessages = loaded.size >= MessagingLogic.MESSAGES_PAGE_SIZE,
                        isLoadingOlderMessages = false
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isLoadingOlderMessages = false,
                        snackbarMessage = error.localizedMessage ?: "Failed to load older messages"
                    )
                }
            }
        }
    }

    fun sendChatMessage(conversation: Conversation, text: String) {
        val validText = MessagingLogic.validateMessageText(text).getOrElse { err ->
            _uiState.update { it.copy(snackbarMessage = err.localizedMessage ?: "Invalid message") }
            return
        }
        val clientMessageId = MessagingLogic.buildClientMessageId()
        val pending = PendingOutgoingMessage(
            clientMessageId = clientMessageId,
            conversationId = conversation.id,
            senderUid = session.uid,
            senderName = driverDisplayName,
            text = validText,
            createdAtMillis = System.currentTimeMillis(),
            isFailed = false
        )
        _uiState.update { state ->
            state.copy(pendingMessages = state.pendingMessages + pending)
        }
        dispatchOutgoingMessage(conversation, pending)
    }

    fun retryChatMessage(conversation: Conversation, clientMessageId: String) {
        val target = _uiState.value.pendingMessages.firstOrNull {
            it.clientMessageId == clientMessageId && it.conversationId == conversation.id
        } ?: return
        if (!target.isFailed) return
        val retrying = target.copy(isFailed = false, errorMessage = null)
        _uiState.update { state ->
            state.copy(
                pendingMessages = state.pendingMessages.map {
                    if (it.clientMessageId == clientMessageId) retrying else it
                }
            )
        }
        dispatchOutgoingMessage(conversation, retrying)
    }

    fun discardFailedMessage(clientMessageId: String) {
        _uiState.update { state ->
            state.copy(pendingMessages = state.pendingMessages.filterNot { it.clientMessageId == clientMessageId })
        }
    }

    private fun dispatchOutgoingMessage(
        conversation: Conversation,
        pending: PendingOutgoingMessage
    ) {
        viewModelScope.launch {
            repository.sendMessage(
                session = session,
                conversation = conversation,
                senderName = driverDisplayName,
                text = pending.text,
                clientMessageId = pending.clientMessageId
            ).onFailure { error ->
                _uiState.update { state ->
                    state.copy(
                        pendingMessages = state.pendingMessages.map { item ->
                            if (item.clientMessageId == pending.clientMessageId) {
                                item.copy(
                                    isFailed = true,
                                    errorMessage = error.localizedMessage ?: "Failed to send message"
                                )
                            } else {
                                item
                            }
                        },
                        snackbarMessage = error.localizedMessage ?: "Failed to send message"
                    )
                }
            }
        }
    }

    fun toggleConversationStatus(
        conversation: Conversation,
        nextStatus: ConversationStatus,
        feedbackMessage: String
    ) {
        executeMutation(feedbackMessage) {
            repository.updateConversationStatus(session, conversation.id, nextStatus)
        }
    }

    private fun markActiveConversationAsReadIfNeeded() {
        val state = _uiState.value
        val activeId = state.activeConversationId ?: return
        val conv = state.allConversations.firstOrNull { it.id == activeId } ?: return
        val liveTail = (state.activeMessages as? StreamResult.Data)?.items.orEmpty()
        viewModelScope.launch {
            repository.markConversationAsRead(session, conv, liveTail)
        }
    }

    override fun onCleared() {
        messagesJob?.cancel()
        routeJob?.cancel()
        super.onCleared()
    }

    private fun executeMutation(
        successMessage: String,
        block: suspend () -> Result<Unit>
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true) }
            block()
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            snackbarMessage = successMessage
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            snackbarMessage = error.localizedMessage ?: "Operation failed"
                        )
                    }
                }
        }
    }
}

class DriverDashboardViewModelFactory(
    private val session: AuthenticatedSession.StandardUser,
    private val repository: DriverRepository,
    private val appContext: Context? = null
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(DriverDashboardViewModel::class.java)) {
            return DriverDashboardViewModel(session, repository, appContext) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
