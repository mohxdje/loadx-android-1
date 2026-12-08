package com.example.core.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class NotificationCategory(val firestoreValue: String) {
    CARGO_OPPORTUNITY("CARGO_OPPORTUNITY"),
    RETURN_CARGO_MATCH("RETURN_CARGO_MATCH"),
    DRIVER_MATCH("DRIVER_MATCH"),
    BOOKING_REQUEST("BOOKING_REQUEST"),
    OFFER_UPDATE("OFFER_UPDATE"),
    TRIP_UPDATE("TRIP_UPDATE"),
    SHIPMENT_UPDATE("SHIPMENT_UPDATE"),
    DELIVERY_COMPLETED("DELIVERY_COMPLETED"),
    MESSAGE("MESSAGE"),
    FINANCE_UPDATE("FINANCE_UPDATE"),
    REVIEW_RECEIVED("REVIEW_RECEIVED"),
    VEHICLE_REVIEW("VEHICLE_REVIEW"),
    COMPLAINT_UPDATE("COMPLAINT_UPDATE"),
    SUPPORT_UPDATE("SUPPORT_UPDATE"),
    ACCOUNT_STATUS("ACCOUNT_STATUS"),
    GENERAL("GENERAL");

    val isCriticalSecurity: Boolean
        get() = this == ACCOUNT_STATUS || this == VEHICLE_REVIEW

    val isProtectedFromDeletion: Boolean
        get() = this == ACCOUNT_STATUS || this == VEHICLE_REVIEW || this == FINANCE_UPDATE

    companion object {
        fun fromFirestore(value: String?): NotificationCategory =
            entries.firstOrNull { it.firestoreValue == value?.trim()?.uppercase() } ?: GENERAL
    }
}

enum class NotificationFilterCategory {
    ALL,
    UNREAD,
    MESSAGES,
    CARGO_AND_MATCHES,
    BOOKINGS_AND_OFFERS,
    SHIPMENTS,
    FINANCE_AND_REVIEWS,
    ACCOUNT_AND_SUPPORT
}

enum class NotificationTargetType(val firestoreValue: String) {
    CARGO_DETAILS("CARGO_DETAILS"),
    DRIVER_DETAILS("DRIVER_DETAILS"),
    OFFER_DETAILS("OFFER_DETAILS"),
    BOOKING_DETAILS("BOOKING_DETAILS"),
    SHIPMENT_TRACKING("SHIPMENT_TRACKING"),
    CONVERSATION("CONVERSATION"),
    VEHICLE_MANAGEMENT("VEHICLE_MANAGEMENT"),
    FINANCE("FINANCE"),
    REVIEWS("REVIEWS"),
    PROFILE("PROFILE"),
    HOME("HOME");

    companion object {
        fun fromFirestore(value: String?): NotificationTargetType? =
            entries.firstOrNull { it.firestoreValue == value?.trim()?.uppercase() }
    }
}

data class NotificationDeepLink(
    val targetType: NotificationTargetType = NotificationTargetType.HOME,
    val targetId: String = "",
    val notificationId: String = ""
)

@Keep
@IgnoreExtraProperties
data class DeviceTokenRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val tokenId: String = "",
    val token: String = "",
    val platform: String = "ANDROID",
    val deviceName: String = "",
    val appVersion: String = "",
    val locale: String = "ar",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    @ServerTimestamp val lastSeenAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class NotificationPreferencesDoc(
    @DocumentId val id: String = "default",
    val messagesEnabled: Boolean = true,
    val cargoOpportunitiesEnabled: Boolean = true,
    val returnMatchesEnabled: Boolean = true,
    val bookingsEnabled: Boolean = true,
    val shipmentsEnabled: Boolean = true,
    val financialUpdatesEnabled: Boolean = true,
    val reviewsEnabled: Boolean = true,
    val systemAnnouncementsEnabled: Boolean = true,
    val securityAlertsPolicyNote: String = SECURITY_POLICY_ALWAYS_ON,
    val preferredLanguage: String = "ar",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    companion object {
        const val SECURITY_POLICY_ALWAYS_ON = "CRITICAL_SECURITY_ALWAYS_ON"
    }
}
