package com.example.core.model

import androidx.annotation.Keep

enum class ConversationStatus(val firestoreValue: String) {
    OPEN("OPEN"),
    ARCHIVED("ARCHIVED");

    companion object {
        fun fromFirestore(value: String?): ConversationStatus =
            entries.firstOrNull { it.firestoreValue == value?.trim()?.uppercase() } ?: OPEN
    }
}

enum class ConversationContextType(val firestoreValue: String) {
    CARGO_REQUEST("CARGO_REQUEST"),
    BOOKING("BOOKING"),
    OFFER("OFFER"),
    SHIPMENT("SHIPMENT"),
    GENERAL("GENERAL");

    companion object {
        fun fromFirestore(value: String?): ConversationContextType =
            entries.firstOrNull { it.firestoreValue == value?.trim()?.uppercase() } ?: GENERAL
    }
}

enum class ChatMessageDeliveryStatus(val firestoreValue: String) {
    SENDING("SENDING"),
    SENT("SENT"),
    READ("READ"),
    FAILED("FAILED");

    companion object {
        fun fromFirestore(value: String?): ChatMessageDeliveryStatus =
            entries.firstOrNull { it.firestoreValue == value?.trim()?.uppercase() } ?: SENT
    }
}

enum class ConversationListFilter {
    ALL,
    UNREAD,
    ARCHIVED
}

@Keep
data class PendingOutgoingMessage(
    val clientMessageId: String,
    val conversationId: String,
    val senderUid: String,
    val senderName: String,
    val text: String,
    val createdAtMillis: Long,
    val isFailed: Boolean = false,
    val errorMessage: String? = null
)

data class ResolvedChatMessageItem(
    val message: ChatMessage,
    val deliveryStatus: ChatMessageDeliveryStatus,
    val isFailed: Boolean = false,
    val failureReason: String? = null
) {
    val stableKey: String
        get() = message.id.ifBlank { message.clientMessageId }
}
