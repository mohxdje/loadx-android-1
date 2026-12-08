package com.example.ui.screens.customer

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.model.AuthenticatedSession
import com.example.core.model.CargoOffer
import com.example.core.model.CargoRequestDraft
import com.example.core.model.Conversation
import com.example.core.model.ConversationContextType
import com.example.core.model.ConversationStatus
import com.example.core.model.CustomerSection
import com.example.core.model.DriverNotificationItem
import com.example.core.model.DriverSearchFilter
import com.example.core.model.NotificationDeepLink
import com.example.core.model.NotificationPreferencesDoc
import com.example.core.model.NotificationTargetType
import com.example.core.model.OfferDirection
import com.example.core.model.OfferStatus
import com.example.core.model.Operation
import com.example.core.model.PendingOutgoingMessage
import com.example.core.model.RouteCalculationResult
import com.example.core.model.Vehicle
import com.example.data.CustomerRepository
import com.example.data.RoutesRepository
import com.example.data.StreamResult
import com.example.domain.CustomerFinanceCalculator
import com.example.domain.MessagingLogic
import com.example.domain.NotificationLogic
import com.example.domain.ReturnCargoMatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CustomerDashboardViewModel(
    private val session: AuthenticatedSession.StandardUser,
    private val repository: CustomerRepository,
    appContext: Context? = null,
    private val routesRepository: RoutesRepository = RoutesRepository(appContext)
) : ViewModel() {

    private val _uiState = MutableStateFlow(CustomerDashboardUiState(currentUserUid = session.uid))
    val uiState: StateFlow<CustomerDashboardUiState> = _uiState.asStateFlow()

    private var messagesJob: Job? = null
    private var routeJob: Job? = null

    private val customerDisplayName: String
        get() = session.profile?.fullName?.takeIf { it.isNotBlank() } ?: session.email

    private val currentBillingMonth: String
        get() = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())

    init {
        val uid = session.uid
        viewModelScope.launch {
            repository.observeCustomerOperations(uid).collect { result ->
                _uiState.update { recomputeDerived(it.copy(customerOperations = result)) }
            }
        }
        viewModelScope.launch {
            repository.observeCustomerOffers(uid).collect { result ->
                _uiState.update { recomputeDerived(it.copy(cargoOffers = result)) }
            }
        }
        viewModelScope.launch {
            repository.observeApprovedVehicles().collect { result ->
                _uiState.update { recomputeDerived(it.copy(approvedVehicles = result)) }
            }
        }
        viewModelScope.launch {
            repository.observePublishedTrips().collect { result ->
                _uiState.update { recomputeDerived(it.copy(publishedTrips = result)) }
            }
        }
        viewModelScope.launch {
            repository.observeDriverProfiles().collect { result ->
                _uiState.update { recomputeDerived(it.copy(driverProfiles = result)) }
            }
        }
        viewModelScope.launch {
            repository.observeAllDriverReviews().collect { result ->
                _uiState.update { it.copy(allReviews = result) }
            }
        }
        viewModelScope.launch {
            repository.observeCustomerNotifications(uid, NotificationLogic.NOTIFICATIONS_PAGE_SIZE).collect { result ->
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
            repository.observeCustomerConversations(uid).collect { result ->
                _uiState.update { it.copy(conversations = result) }
                if (result is StreamResult.Data) {
                    markActiveConversationAsReadIfNeeded()
                }
            }
        }
    }

    private fun recomputeDerived(state: CustomerDashboardUiState): CustomerDashboardUiState {
        val operations = (state.customerOperations as? StreamResult.Data)?.items.orEmpty()
        val offers = (state.cargoOffers as? StreamResult.Data)?.items.orEmpty()
        val pendingIncomingCount = offers.count {
            it.resolvedDirection() == OfferDirection.DRIVER_TO_CARGO &&
                it.resolvedStatus() == OfferStatus.PENDING
        }
        val vehicles = (state.approvedVehicles as? StreamResult.Data)?.items.orEmpty()
        val trips = (state.publishedTrips as? StreamResult.Data)?.items.orEmpty()
        val driverProfiles = (state.driverProfiles as? StreamResult.Data)?.items.orEmpty()

        val selectedCargo = operations.firstOrNull { it.id == state.searchFilter.selectedCargoId }
        val matches = ReturnCargoMatcher.matchDriversAndTripsForCargo(
            driverProfiles = driverProfiles,
            approvedVehicles = vehicles,
            publishedTrips = trips,
            filter = state.searchFilter,
            selectedCargo = selectedCargo
        )
        val (financeSummary, monthlySpending) = CustomerFinanceCalculator.summarize(
            customerOperations = operations,
            pendingOffersCount = pendingIncomingCount,
            currentBillingMonth = currentBillingMonth
        )
        return state.copy(
            driverSearchMatches = matches,
            financeSummary = financeSummary,
            monthlySpending = monthlySpending
        )
    }

    fun selectSection(section: CustomerSection) {
        if (section != CustomerSection.MESSAGES) {
            messagesJob?.cancel()
            messagesJob = null
            _uiState.update {
                it.copy(
                    selectedSection = section,
                    previousSectionBeforeMessages = null,
                    previousSectionBeforeNotifications = if (section == CustomerSection.NOTIFICATIONS) {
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
        val prev = if (current.selectedSection != CustomerSection.NOTIFICATIONS) {
            current.selectedSection
        } else {
            current.previousSectionBeforeNotifications
        }
        messagesJob?.cancel()
        messagesJob = null
        _uiState.update {
            it.copy(
                selectedSection = CustomerSection.NOTIFICATIONS,
                previousSectionBeforeNotifications = prev,
                previousSectionBeforeMessages = null,
                activeConversationId = null,
                activeMessages = StreamResult.Data(emptyList())
            )
        }
    }

    fun returnFromNotifications() {
        val target = _uiState.value.previousSectionBeforeNotifications ?: CustomerSection.HOME
        selectSection(target)
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun postMessage(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun updateSearchFilter(transform: (DriverSearchFilter) -> DriverSearchFilter) {
        _uiState.update { state ->
            recomputeDerived(state.copy(searchFilter = transform(state.searchFilter)))
        }
    }

    fun resetSearchFilter() {
        _uiState.update { state ->
            recomputeDerived(state.copy(searchFilter = DriverSearchFilter()))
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

    fun uploadPackageImage(uri: Uri, onUploaded: (String) -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isUploadingFile = true) }
            repository.uploadImageToStorage(session, uri, folder = "requests")
                .onSuccess { url ->
                    _uiState.update { it.copy(isUploadingFile = false) }
                    onUploaded(url)
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isUploadingFile = false,
                            snackbarMessage = error.localizedMessage ?: "Upload failed"
                        )
                    }
                }
        }
    }

    fun updateCustomerProfile(
        fullName: String,
        phoneNumber: String,
        photoUri: Uri?,
        currentPhotoUrl: String,
        successMessage: String
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, isUploadingFile = photoUri != null) }
            val resolvedPhotoUrl = if (photoUri != null) {
                val upload = repository.uploadImageToStorage(session, photoUri, folder = "profile")
                if (upload.isFailure) {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            isUploadingFile = false,
                            snackbarMessage = upload.exceptionOrNull()?.localizedMessage ?: "Upload failed"
                        )
                    }
                    return@launch
                }
                upload.getOrNull()
            } else {
                currentPhotoUrl.takeIf { it.isNotBlank() }
            }

            repository.updateCustomerProfile(
                session = session,
                fullName = fullName,
                phoneNumber = phoneNumber,
                photoUrl = resolvedPhotoUrl
            ).onSuccess {
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        isUploadingFile = false,
                        snackbarMessage = successMessage
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        isUploadingFile = false,
                        snackbarMessage = error.localizedMessage ?: "Update failed"
                    )
                }
            }
        }
    }

    fun saveTransportRequest(
        editingOperationId: String?,
        draft: CargoRequestDraft,
        successMessage: String
    ) {
        executeMutation(successMessage) {
            if (editingOperationId == null) {
                repository.createTransportRequest(session, customerDisplayName, draft).map { }
            } else {
                repository.updateTransportRequest(session, editingOperationId, draft)
            }
        }
    }

    fun cancelTransportRequest(operationId: String, reason: String, successMessage: String) {
        executeMutation(successMessage) {
            repository.cancelTransportRequest(session, operationId, reason)
        }
    }

    fun deleteTransportRequest(operationId: String, successMessage: String) {
        executeMutation(successMessage) {
            repository.deleteTransportRequest(session, operationId)
        }
    }

    fun sendBookingRequest(
        driverUid: String,
        driverName: String,
        vehicle: Vehicle,
        requestOp: Operation,
        proposedPriceDzd: Double,
        isReturnMatch: Boolean,
        message: String,
        successMessage: String
    ) {
        executeMutation(successMessage) {
            repository.sendBookingRequest(
                session = session,
                customerName = customerDisplayName,
                driverUid = driverUid,
                driverName = driverName,
                vehicle = vehicle,
                requestOp = requestOp,
                proposedPriceDzd = proposedPriceDzd,
                isReturnMatch = isReturnMatch,
                message = message
            ).map { }
        }
    }

    fun acceptDriverOffer(offer: CargoOffer, successMessage: String) {
        executeMutation(successMessage) {
            repository.acceptDriverOffer(
                session = session,
                customerName = customerDisplayName,
                offer = offer,
                competingPendingOffers = _uiState.value.pendingIncomingOffers
            ).map { }
        }
    }

    fun rejectDriverOffer(offer: CargoOffer, successMessage: String) {
        executeMutation(successMessage) {
            repository.rejectDriverOffer(session, offer)
        }
    }

    fun confirmDeliveryCompletion(shipment: Operation, successMessage: String) {
        executeMutation(successMessage) {
            repository.confirmDeliveryCompletion(session, shipment)
        }
    }

    fun reportDeliveryProblem(shipment: Operation, note: String, successMessage: String) {
        executeMutation(successMessage) {
            repository.reportDeliveryProblem(session, shipment, note)
        }
    }

    fun cancelAcceptedDelivery(shipment: Operation, reason: String, successMessage: String) {
        executeMutation(successMessage) {
            repository.cancelAcceptedDelivery(session, shipment, reason)
        }
    }

    fun submitDriverReview(
        shipment: Operation,
        rating: Int,
        comment: String,
        successMessage: String
    ) {
        executeMutation(successMessage) {
            repository.submitDriverReview(
                session = session,
                customerName = customerDisplayName,
                shipment = shipment,
                rating = rating,
                comment = comment
            ).map { }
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
                    selectSection(CustomerSection.MESSAGES)
                }
            }
            NotificationTargetType.DRIVER_DETAILS -> selectSection(CustomerSection.DRIVERS)
            NotificationTargetType.CARGO_DETAILS -> selectSection(CustomerSection.REQUESTS)
            NotificationTargetType.BOOKING_DETAILS,
            NotificationTargetType.OFFER_DETAILS -> selectSection(CustomerSection.OFFERS)
            NotificationTargetType.SHIPMENT_TRACKING -> selectSection(CustomerSection.TRACKING)
            NotificationTargetType.FINANCE -> selectSection(CustomerSection.FINANCE)
            NotificationTargetType.REVIEWS,
            NotificationTargetType.PROFILE,
            NotificationTargetType.VEHICLE_MANAGEMENT -> selectSection(CustomerSection.PROFILE)
            NotificationTargetType.HOME -> selectSection(CustomerSection.HOME)
        }
    }

    fun openConversation(
        conversationId: String,
        rememberPreviousSection: Boolean = false
    ) {
        messagesJob?.cancel()
        val current = _uiState.value
        val savedPrev = when {
            rememberPreviousSection && current.selectedSection != CustomerSection.MESSAGES ->
                current.selectedSection
            current.selectedSection == CustomerSection.MESSAGES -> current.previousSectionBeforeMessages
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
                selectedSection = CustomerSection.MESSAGES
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

    fun startConversationWithDriver(
        driverUid: String,
        driverName: String,
        operationId: String,
        routeSummary: String,
        contextType: ConversationContextType? = null,
        contextTitle: String = ""
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true) }
            repository.openOrCreateConversation(
                session = session,
                customerName = customerDisplayName,
                driverUid = driverUid,
                driverName = driverName,
                operationId = operationId,
                routeSummary = routeSummary,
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
        val target = _uiState.value.previousSectionBeforeMessages ?: CustomerSection.HOME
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
            senderName = customerDisplayName,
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
                senderName = customerDisplayName,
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

class CustomerDashboardViewModelFactory(
    private val session: AuthenticatedSession.StandardUser,
    private val repository: CustomerRepository,
    private val appContext: Context? = null
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(CustomerDashboardViewModel::class.java)) {
            return CustomerDashboardViewModel(session, repository, appContext) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
