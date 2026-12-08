package com.example.ui.screens.merchant

import com.example.core.model.CargoOffer
import com.example.core.model.ChatMessage
import com.example.core.model.CommissionRecord
import com.example.core.model.Conversation
import com.example.core.model.DeviceTokenRecord
import com.example.core.model.DriverNotificationItem
import com.example.core.model.DriverPublicProfile
import com.example.core.model.DriverReview
import com.example.core.model.DriverSearchFilter
import com.example.core.model.DriverSearchMatch
import com.example.core.model.MerchantSection
import com.example.core.model.MerchantSpendingSummary
import com.example.core.model.MonthlyMerchantCommissionSummary
import com.example.core.model.NotificationPreferencesDoc
import com.example.core.model.OfferDirection
import com.example.core.model.OfferStatus
import com.example.core.model.Operation
import com.example.core.model.OperationStatus
import com.example.core.model.OperationTypeCategory
import com.example.core.model.PendingOutgoingMessage
import com.example.core.model.ResolvedChatMessageItem
import com.example.core.model.RouteCalculationResult
import com.example.core.model.Vehicle
import com.example.data.StreamResult
import com.example.domain.MessagingLogic
import com.example.domain.NotificationLogic

data class MerchantDashboardUiState(
    val currentUserUid: String = "",
    val selectedSection: MerchantSection = MerchantSection.HOME,
    val previousSectionBeforeMessages: MerchantSection? = null,
    val previousSectionBeforeNotifications: MerchantSection? = null,
    val merchantOperations: StreamResult<Operation> = StreamResult.Loading,
    val cargoOffers: StreamResult<CargoOffer> = StreamResult.Loading,
    val approvedVehicles: StreamResult<Vehicle> = StreamResult.Loading,
    val publishedTrips: StreamResult<Operation> = StreamResult.Loading,
    val driverProfiles: StreamResult<DriverPublicProfile> = StreamResult.Loading,
    val allReviews: StreamResult<DriverReview> = StreamResult.Loading,
    val commissionRecords: StreamResult<CommissionRecord> = StreamResult.Loading,
    val notifications: StreamResult<DriverNotificationItem> = StreamResult.Loading,
    val olderNotifications: List<DriverNotificationItem> = emptyList(),
    val hasMoreOlderNotifications: Boolean = false,
    val isLoadingOlderNotifications: Boolean = false,
    val notificationPreferences: NotificationPreferencesDoc = NotificationPreferencesDoc(),
    val deviceTokens: StreamResult<DeviceTokenRecord> = StreamResult.Data(emptyList()),
    val conversations: StreamResult<Conversation> = StreamResult.Loading,
    val activeConversationId: String? = null,
    val activeMessages: StreamResult<ChatMessage> = StreamResult.Data(emptyList()),
    val olderMessages: List<ChatMessage> = emptyList(),
    val hasMoreOlderMessages: Boolean = false,
    val isLoadingOlderMessages: Boolean = false,
    val pendingMessages: List<PendingOutgoingMessage> = emptyList(),
    val searchFilter: DriverSearchFilter = DriverSearchFilter(),
    val driverSearchMatches: List<DriverSearchMatch> = emptyList(),
    val spendingSummary: MerchantSpendingSummary = MerchantSpendingSummary(),
    val monthlyCommissions: List<MonthlyMerchantCommissionSummary> = emptyList(),
    val routeCalculation: RouteCalculationResult = RouteCalculationResult.Idle,
    val isSubmitting: Boolean = false,
    val isUploadingFile: Boolean = false,
    val snackbarMessage: String? = null
) {
    val allOperations: List<Operation>
        get() = (merchantOperations as? StreamResult.Data)?.items.orEmpty()

    val cargoRequests: List<Operation>
        get() = allOperations.filter { it.resolvedType() == OperationTypeCategory.TRANSPORT_REQUEST }

    val openCargoRequests: List<Operation>
        get() = cargoRequests.filter { it.resolvedStatus() == OperationStatus.REQUESTED }

    val shipments: List<Operation>
        get() = allOperations.filter { it.resolvedType() == OperationTypeCategory.SHIPMENT }

    val allOffers: List<CargoOffer>
        get() = (cargoOffers as? StreamResult.Data)?.items.orEmpty()

    val incomingDriverOffers: List<CargoOffer>
        get() = allOffers.filter { it.resolvedDirection() == OfferDirection.DRIVER_TO_CARGO }

    val pendingIncomingOffers: List<CargoOffer>
        get() = incomingDriverOffers.filter { it.resolvedStatus() == OfferStatus.PENDING }

    val sentBookingRequests: List<CargoOffer>
        get() = allOffers.filter { it.resolvedDirection() == OfferDirection.OWNER_BOOKING_REQUEST }

    val allCommissions: List<CommissionRecord>
        get() = (commissionRecords as? StreamResult.Data)?.items.orEmpty()

    val allReviewsList: List<DriverReview>
        get() = (allReviews as? StreamResult.Data)?.items.orEmpty()

    val allNotifications: List<DriverNotificationItem>
        get() = NotificationLogic.mergePaginatedNotifications(
            liveTail = (notifications as? StreamResult.Data)?.items.orEmpty(),
            olderItems = olderNotifications
        )

    val activeDevicesCount: Int
        get() = (deviceTokens as? StreamResult.Data)?.items?.size ?: 0

    val unreadNotificationsCount: Int
        get() = allNotifications.count { !it.read }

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

    val approvedVehiclesList: List<Vehicle>
        get() = (approvedVehicles as? StreamResult.Data)?.items.orEmpty()

    val publishedTripsList: List<Operation>
        get() = (publishedTrips as? StreamResult.Data)?.items.orEmpty()

    val driverProfilesList: List<DriverPublicProfile>
        get() = (driverProfiles as? StreamResult.Data)?.items.orEmpty()
}
