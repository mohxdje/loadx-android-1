package com.example.ui.screens.driver

import com.example.core.model.CargoOffer
import com.example.core.model.CargoOpportunityItem
import com.example.core.model.ChatMessage
import com.example.core.model.CommissionRecord
import com.example.core.model.Conversation
import com.example.core.model.DeviceTokenRecord
import com.example.core.model.DriverEarningsSummary
import com.example.core.model.DriverNotificationItem
import com.example.core.model.DriverReview
import com.example.core.model.DriverSection
import com.example.core.model.DriverSmartMatchFilter
import com.example.core.model.MonthlyDriverCommissionSummary
import com.example.core.model.NotificationPreferencesDoc
import com.example.core.model.Operation
import com.example.core.model.OperationStatus
import com.example.core.model.OperationTypeCategory
import com.example.core.model.PendingOutgoingMessage
import com.example.core.model.ResolvedChatMessageItem
import com.example.core.model.RouteCalculationResult
import com.example.core.model.SavedCargoMatch
import com.example.core.model.SmartCargoMatch
import com.example.core.model.Vehicle
import com.example.data.StreamResult
import com.example.domain.MessagingLogic
import com.example.domain.NotificationLogic
import com.example.location.DeviceLocationResult

data class DriverDashboardUiState(
    val currentUserUid: String = "",
    val selectedSection: DriverSection = DriverSection.HOME,
    val previousSectionBeforeMessages: DriverSection? = null,
    val previousSectionBeforeNotifications: DriverSection? = null,
    val vehicles: StreamResult<Vehicle> = StreamResult.Loading,
    val driverOperations: StreamResult<Operation> = StreamResult.Loading,
    val openCargoRequests: StreamResult<Operation> = StreamResult.Loading,
    val cargoOffers: StreamResult<CargoOffer> = StreamResult.Loading,
    val commissionRecords: StreamResult<CommissionRecord> = StreamResult.Loading,
    val reviews: StreamResult<DriverReview> = StreamResult.Loading,
    val notifications: StreamResult<DriverNotificationItem> = StreamResult.Loading,
    val olderNotifications: List<DriverNotificationItem> = emptyList(),
    val hasMoreOlderNotifications: Boolean = false,
    val isLoadingOlderNotifications: Boolean = false,
    val notificationPreferences: NotificationPreferencesDoc = NotificationPreferencesDoc(),
    val deviceTokens: StreamResult<DeviceTokenRecord> = StreamResult.Data(emptyList()),
    val conversations: StreamResult<Conversation> = StreamResult.Loading,
    val savedMatches: StreamResult<SavedCargoMatch> = StreamResult.Data(emptyList()),
    val activeConversationId: String? = null,
    val activeMessages: StreamResult<ChatMessage> = StreamResult.Data(emptyList()),
    val olderMessages: List<ChatMessage> = emptyList(),
    val hasMoreOlderMessages: Boolean = false,
    val isLoadingOlderMessages: Boolean = false,
    val pendingMessages: List<PendingOutgoingMessage> = emptyList(),
    val opportunities: List<CargoOpportunityItem> = emptyList(),
    val smartMatches: List<SmartCargoMatch> = emptyList(),
    val smartMatchFilter: DriverSmartMatchFilter = DriverSmartMatchFilter(),
    val earningsSummary: DriverEarningsSummary = DriverEarningsSummary(),
    val monthlyCommissions: List<MonthlyDriverCommissionSummary> = emptyList(),
    val routeCalculation: RouteCalculationResult = RouteCalculationResult.Idle,
    val driverLocationResult: DeviceLocationResult? = null,
    val isUpdatingLocation: Boolean = false,
    val locationSharingEnabled: Boolean = false,
    val currentLatitude: Double? = null,
    val currentLongitude: Double? = null,
    val currentLocationLabel: String = "",
    val locationUpdatedAtMillis: Long? = null,
    val isSubmitting: Boolean = false,
    val isUploadingPhoto: Boolean = false,
    val snackbarMessage: String? = null
) {
    val allVehicles: List<Vehicle>
        get() = (vehicles as? StreamResult.Data)?.items.orEmpty()

    val allOperations: List<Operation>
        get() = (driverOperations as? StreamResult.Data)?.items.orEmpty()

    val publishedTrips: List<Operation>
        get() = allOperations.filter { it.resolvedType() == OperationTypeCategory.PUBLISHED_TRIP }

    val shipments: List<Operation>
        get() = allOperations.filter { it.resolvedType() == OperationTypeCategory.SHIPMENT }

    val activeTripsAndShipments: List<Operation>
        get() = allOperations.filter {
            it.resolvedStatus() in setOf(
                OperationStatus.PUBLISHED,
                OperationStatus.ACCEPTED,
                OperationStatus.ACTIVE
            )
        }

    val allOffers: List<CargoOffer>
        get() = (cargoOffers as? StreamResult.Data)?.items.orEmpty()

    val returnCargoMatches: List<CargoOpportunityItem>
        get() = opportunities.filter { it.isReturnMatch }

    val normalCargoOpportunities: List<CargoOpportunityItem>
        get() = opportunities.filter { !it.isReturnMatch }

    val savedMatchIds: Set<String>
        get() = (savedMatches as? StreamResult.Data)?.items?.mapTo(mutableSetOf()) { it.operationId }
            ?: emptySet()

    val compatibleSmartMatches: List<SmartCargoMatch>
        get() = smartMatches.filter { it.isCompatible }

    val allNotifications: List<DriverNotificationItem>
        get() = NotificationLogic.mergePaginatedNotifications(
            liveTail = (notifications as? StreamResult.Data)?.items.orEmpty(),
            olderItems = olderNotifications
        )

    val activeDevicesCount: Int
        get() = (deviceTokens as? StreamResult.Data)?.items?.size ?: 0

    val unreadNotificationsCount: Int
        get() = allNotifications.count { !it.read }

    val allReviews: List<DriverReview>
        get() = (reviews as? StreamResult.Data)?.items.orEmpty()

    val allConversations: List<Conversation>
        get() = (conversations as? StreamResult.Data)?.items.orEmpty()

    val totalUnreadMessagesCount: Int
        get() = MessagingLogic.computeTotalUnreadCount(allConversations, currentUserUid)

    val resolvedActiveMessages: List<ResolvedChatMessageItem>
        get() {
            val activeConv = allConversations.firstOrNull { it.id == activeConversationId }
            val liveTail = (activeMessages as? StreamResult.Data)?.items.orEmpty()
            return MessagingLogic.mergeAndResolveMessages(
                conversation = activeConv,
                currentUid = currentUserUid,
                olderMessages = olderMessages,
                liveTailMessages = liveTail,
                pendingMessages = pendingMessages
            )
        }
}
