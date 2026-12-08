package com.example.domain

import com.example.core.model.AppLanguage
import com.example.core.model.DriverNotificationItem
import com.example.core.model.NotificationCategory
import com.example.core.model.NotificationDeepLink
import com.example.core.model.NotificationFilterCategory
import com.example.core.model.NotificationPreferencesDoc
import com.example.core.model.NotificationTargetType
import java.security.MessageDigest

object NotificationLogic {

    const val NOTIFICATIONS_PAGE_SIZE = 25

    fun buildTokenDocId(rawToken: String): String {
        val cleaned = rawToken.trim()
        require(cleaned.isNotEmpty()) { "FCM device token cannot be blank." }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(cleaned.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString(separator = "") { "%02x".format(it) }
        return "fcm_${hex.take(40)}"
    }

    fun buildEventIdempotencyKey(
        eventType: String,
        entityId: String,
        recipientUid: String
    ): String {
        val cleanType = eventType.trim().uppercase()
        val cleanEntity = entityId.trim()
        val cleanRecipient = recipientUid.trim()
        require(cleanType.isNotEmpty() && cleanEntity.isNotEmpty() && cleanRecipient.isNotEmpty()) {
            "Event type, entity ID, and recipient UID are required."
        }
        val raw = "${cleanType}__${cleanEntity}__${cleanRecipient}"
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString(separator = "") { "%02x".format(it) }
        return "evt_${hex.take(44)}"
    }

    fun resolveTitle(
        item: DriverNotificationItem,
        language: AppLanguage
    ): String = when (language) {
        AppLanguage.ARABIC -> item.titleAr.ifBlank { item.title.ifBlank { item.titleEn } }
        AppLanguage.ENGLISH -> item.titleEn.ifBlank { item.title.ifBlank { item.titleAr } }
    }

    fun resolveMessage(
        item: DriverNotificationItem,
        language: AppLanguage
    ): String = when (language) {
        AppLanguage.ARABIC -> item.messageAr.ifBlank { item.message.ifBlank { item.messageEn } }
        AppLanguage.ENGLISH -> item.messageEn.ifBlank { item.message.ifBlank { item.messageAr } }
    }

    fun canDeleteNotification(item: DriverNotificationItem): Boolean =
        !item.resolvedCategory().isProtectedFromDeletion

    fun isCategoryEnabledByPolicy(
        category: NotificationCategory,
        prefs: NotificationPreferencesDoc
    ): Boolean {
        if (category.isCriticalSecurity) {
            // Documented policy: Account status & vehicle verification security notifications
            // are always enabled and cannot be muted by category toggles.
            return true
        }
        return when (category) {
            NotificationCategory.MESSAGE -> prefs.messagesEnabled
            NotificationCategory.CARGO_OPPORTUNITY -> prefs.cargoOpportunitiesEnabled
            NotificationCategory.RETURN_CARGO_MATCH -> prefs.returnMatchesEnabled
            NotificationCategory.DRIVER_MATCH -> prefs.cargoOpportunitiesEnabled
            NotificationCategory.BOOKING_REQUEST,
            NotificationCategory.OFFER_UPDATE -> prefs.bookingsEnabled
            NotificationCategory.SHIPMENT_UPDATE,
            NotificationCategory.TRIP_UPDATE,
            NotificationCategory.DELIVERY_COMPLETED -> prefs.shipmentsEnabled
            NotificationCategory.FINANCE_UPDATE -> prefs.financialUpdatesEnabled
            NotificationCategory.REVIEW_RECEIVED -> prefs.reviewsEnabled
            NotificationCategory.COMPLAINT_UPDATE,
            NotificationCategory.SUPPORT_UPDATE,
            NotificationCategory.GENERAL -> prefs.systemAnnouncementsEnabled
            NotificationCategory.ACCOUNT_STATUS,
            NotificationCategory.VEHICLE_REVIEW -> true
        }
    }

    fun filterNotifications(
        items: List<DriverNotificationItem>,
        filter: NotificationFilterCategory
    ): List<DriverNotificationItem> = when (filter) {
        NotificationFilterCategory.ALL -> items
        NotificationFilterCategory.UNREAD -> items.filter { !it.read }
        NotificationFilterCategory.MESSAGES -> items.filter {
            it.resolvedCategory() == NotificationCategory.MESSAGE
        }
        NotificationFilterCategory.CARGO_AND_MATCHES -> items.filter {
            it.resolvedCategory() in setOf(
                NotificationCategory.CARGO_OPPORTUNITY,
                NotificationCategory.RETURN_CARGO_MATCH,
                NotificationCategory.DRIVER_MATCH
            )
        }
        NotificationFilterCategory.BOOKINGS_AND_OFFERS -> items.filter {
            it.resolvedCategory() in setOf(
                NotificationCategory.BOOKING_REQUEST,
                NotificationCategory.OFFER_UPDATE
            )
        }
        NotificationFilterCategory.SHIPMENTS -> items.filter {
            it.resolvedCategory() in setOf(
                NotificationCategory.SHIPMENT_UPDATE,
                NotificationCategory.TRIP_UPDATE,
                NotificationCategory.DELIVERY_COMPLETED
            )
        }
        NotificationFilterCategory.FINANCE_AND_REVIEWS -> items.filter {
            it.resolvedCategory() in setOf(
                NotificationCategory.FINANCE_UPDATE,
                NotificationCategory.REVIEW_RECEIVED
            )
        }
        NotificationFilterCategory.ACCOUNT_AND_SUPPORT -> items.filter {
            it.resolvedCategory() in setOf(
                NotificationCategory.ACCOUNT_STATUS,
                NotificationCategory.VEHICLE_REVIEW,
                NotificationCategory.COMPLAINT_UPDATE,
                NotificationCategory.SUPPORT_UPDATE,
                NotificationCategory.GENERAL
            )
        }
    }

    fun resolveDeepLink(item: DriverNotificationItem): NotificationDeepLink {
        val explicitType = NotificationTargetType.fromFirestore(item.targetType)
        val resolvedId = item.targetId.ifBlank { item.relatedId }.trim()
        val inferredType = explicitType ?: when (item.resolvedCategory()) {
            NotificationCategory.MESSAGE -> NotificationTargetType.CONVERSATION
            NotificationCategory.CARGO_OPPORTUNITY,
            NotificationCategory.RETURN_CARGO_MATCH -> NotificationTargetType.CARGO_DETAILS
            NotificationCategory.DRIVER_MATCH -> NotificationTargetType.DRIVER_DETAILS
            NotificationCategory.BOOKING_REQUEST -> NotificationTargetType.BOOKING_DETAILS
            NotificationCategory.OFFER_UPDATE -> NotificationTargetType.OFFER_DETAILS
            NotificationCategory.TRIP_UPDATE,
            NotificationCategory.SHIPMENT_UPDATE,
            NotificationCategory.DELIVERY_COMPLETED -> NotificationTargetType.SHIPMENT_TRACKING
            NotificationCategory.VEHICLE_REVIEW -> NotificationTargetType.VEHICLE_MANAGEMENT
            NotificationCategory.FINANCE_UPDATE -> NotificationTargetType.FINANCE
            NotificationCategory.REVIEW_RECEIVED -> NotificationTargetType.REVIEWS
            NotificationCategory.ACCOUNT_STATUS,
            NotificationCategory.COMPLAINT_UPDATE,
            NotificationCategory.SUPPORT_UPDATE -> NotificationTargetType.PROFILE
            NotificationCategory.GENERAL -> NotificationTargetType.HOME
        }
        return NotificationDeepLink(
            targetType = inferredType,
            targetId = resolvedId,
            notificationId = item.id
        )
    }

    fun mergePaginatedNotifications(
        liveTail: List<DriverNotificationItem>,
        olderItems: List<DriverNotificationItem>
    ): List<DriverNotificationItem> {
        val byId = linkedMapOf<String, DriverNotificationItem>()
        liveTail.forEach { if (it.id.isNotBlank()) byId[it.id] = it }
        olderItems.forEach { if (it.id.isNotBlank() && it.id !in byId) byId[it.id] = it }
        return byId.values.sortedWith(
            compareByDescending<DriverNotificationItem> { it.createdAt?.seconds ?: Long.MAX_VALUE }
                .thenByDescending { it.createdAt?.nanoseconds ?: Int.MAX_VALUE }
                .thenByDescending { it.id }
        )
    }
}
