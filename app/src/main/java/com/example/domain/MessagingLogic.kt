package com.example.domain

import com.example.core.model.ChatMessage
import com.example.core.model.ChatMessageDeliveryStatus
import com.example.core.model.Conversation
import com.example.core.model.ConversationContextType
import com.example.core.model.ConversationListFilter
import com.example.core.model.ConversationStatus
import com.example.core.model.PendingOutgoingMessage
import com.example.core.model.ResolvedChatMessageItem
import com.google.firebase.Timestamp
import java.security.MessageDigest
import java.util.Date
import java.util.UUID

object MessagingLogic {

    const val MESSAGES_PAGE_SIZE = 25
    const val MAX_MESSAGE_LENGTH = 1000
    const val MAX_CONVERSATION_ID_LENGTH = 128

    private val VALID_ID_REGEX = Regex("^[a-zA-Z0-9_-]{1,128}$")

    /**
     * Generates a deterministic, rules-valid conversation ID scoped by participants and business context.
     * - When [operationId] is blank (general inquiry from driver search/profile), keeps `${driverUid}_${ownerUid}`
     *   for seamless backward compatibility when valid and <= 128 chars.
     * - When [operationId] is provided, scopes the thread to `${driverUid}_${ownerUid}_${operationId}` so
     *   separate cargo requests, bookings, or shipments stay isolated without creating duplicate threads for the
     *   same participants & business context.
     * - Falls back to a deterministic `conv_<sha256>` hash if length > 128 or illegal characters appear.
     */
    fun buildConversationId(
        driverUid: String,
        ownerUid: String,
        operationId: String
    ): String {
        val cleanDriver = driverUid.trim()
        val cleanOwner = ownerUid.trim()
        val cleanOp = operationId.trim()
        require(cleanDriver.isNotBlank() && cleanOwner.isNotBlank()) {
            "Both participants are required for a conversation."
        }
        require(cleanDriver != cleanOwner) {
            "A user cannot start a conversation with themselves."
        }
        val rawCandidate = if (cleanOp.isBlank()) {
            "${cleanDriver}_$cleanOwner"
        } else {
            "${cleanDriver}_${cleanOwner}_$cleanOp"
        }
        if (VALID_ID_REGEX.matches(rawCandidate)) {
            return rawCandidate
        }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rawCandidate.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString(separator = "") { "%02x".format(it) }
        return "conv_${hex.take(40)}"
    }

    fun inferContextType(
        operationId: String,
        explicitContext: ConversationContextType?
    ): ConversationContextType {
        if (explicitContext != null && explicitContext != ConversationContextType.GENERAL) {
            return explicitContext
        }
        return if (operationId.trim().isNotBlank()) {
            ConversationContextType.CARGO_REQUEST
        } else {
            explicitContext ?: ConversationContextType.GENERAL
        }
    }

    fun buildClientMessageId(
        nowMillis: Long = System.currentTimeMillis(),
        entropy: String = UUID.randomUUID().toString().replace("-", "").take(12)
    ): String {
        val safeEntropy = entropy.filter { it.isLetterOrDigit() || it == '_' || it == '-' }.ifBlank { "msg" }
        return "m_${nowMillis}_$safeEntropy".take(MAX_CONVERSATION_ID_LENGTH)
    }

    fun validateMessageText(raw: String): Result<String> {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) {
            return Result.failure(IllegalArgumentException("Message cannot be empty."))
        }
        if (trimmed.length > MAX_MESSAGE_LENGTH) {
            return Result.failure(
                IllegalArgumentException("Message cannot exceed $MAX_MESSAGE_LENGTH characters.")
            )
        }
        return Result.success(trimmed)
    }

    fun resolveMessageDeliveryStatus(
        message: ChatMessage,
        currentUid: String,
        otherUid: String,
        otherLastReadAt: Timestamp?
    ): ChatMessageDeliveryStatus {
        if (message.senderUid != currentUid) {
            return ChatMessageDeliveryStatus.READ
        }
        if (otherUid.isNotBlank() && otherUid in message.readBy) {
            return ChatMessageDeliveryStatus.READ
        }
        if (ChatMessageDeliveryStatus.fromFirestore(message.status) == ChatMessageDeliveryStatus.READ) {
            return ChatMessageDeliveryStatus.READ
        }
        val msgSeconds = message.createdAt?.seconds
        val otherReadSeconds = otherLastReadAt?.seconds
        if (msgSeconds != null && otherReadSeconds != null && otherReadSeconds >= msgSeconds) {
            return ChatMessageDeliveryStatus.READ
        }
        return ChatMessageDeliveryStatus.SENT
    }

    /**
     * Merges paginated older messages, live real-time tail messages, and pending/failed outbound
     * local messages into a single de-duplicated, strictly chronological list.
     */
    fun mergeAndResolveMessages(
        conversation: Conversation?,
        currentUid: String,
        olderMessages: List<ChatMessage>,
        liveTailMessages: List<ChatMessage>,
        pendingMessages: List<PendingOutgoingMessage>
    ): List<ResolvedChatMessageItem> {
        val otherUid = conversation?.otherParticipantUid(currentUid).orEmpty()
        val otherLastReadAt = if (otherUid.isNotBlank()) {
            conversation?.participantLastReadAt?.get(otherUid)
        } else {
            null
        }

        val confirmedByKey = linkedMapOf<String, ChatMessage>()
        val confirmedClientIds = hashSetOf<String>()

        fun putConfirmed(msg: ChatMessage) {
            val key = msg.id.ifBlank { msg.clientMessageId }.ifBlank { return }
            confirmedByKey[key] = msg
            if (msg.clientMessageId.isNotBlank()) {
                confirmedClientIds.add(msg.clientMessageId)
            }
            if (msg.id.isNotBlank()) {
                confirmedClientIds.add(msg.id)
            }
        }

        olderMessages.forEach(::putConfirmed)
        liveTailMessages.forEach(::putConfirmed)

        val resolved = mutableListOf<ResolvedChatMessageItem>()
        confirmedByKey.values.forEach { msg ->
            resolved.add(
                ResolvedChatMessageItem(
                    message = msg,
                    deliveryStatus = resolveMessageDeliveryStatus(
                        message = msg,
                        currentUid = currentUid,
                        otherUid = otherUid,
                        otherLastReadAt = otherLastReadAt
                    ),
                    isFailed = false
                )
            )
        }

        val activeConvId = conversation?.id.orEmpty()
        pendingMessages
            .asSequence()
            .filter { pending ->
                (activeConvId.isBlank() || pending.conversationId == activeConvId) &&
                    pending.clientMessageId !in confirmedClientIds
            }
            .forEach { pending ->
                resolved.add(
                    ResolvedChatMessageItem(
                        message = ChatMessage(
                            id = pending.clientMessageId,
                            senderUid = pending.senderUid,
                            senderName = pending.senderName,
                            text = pending.text,
                            clientMessageId = pending.clientMessageId,
                            status = if (pending.isFailed) {
                                ChatMessageDeliveryStatus.FAILED.firestoreValue
                            } else {
                                ChatMessageDeliveryStatus.SENDING.firestoreValue
                            },
                            createdAt = Timestamp(Date(pending.createdAtMillis))
                        ),
                        deliveryStatus = if (pending.isFailed) {
                            ChatMessageDeliveryStatus.FAILED
                        } else {
                            ChatMessageDeliveryStatus.SENDING
                        },
                        isFailed = pending.isFailed,
                        failureReason = pending.errorMessage
                    )
                )
            }

        return resolved.sortedWith(
            compareBy<ResolvedChatMessageItem>(
                { it.message.createdAt?.seconds ?: Long.MAX_VALUE },
                { it.message.createdAt?.nanoseconds ?: Int.MAX_VALUE },
                { it.stableKey }
            )
        )
    }

    fun computeTotalUnreadCount(
        conversations: List<Conversation>,
        currentUid: String
    ): Int {
        if (currentUid.isBlank()) return 0
        return conversations
            .filter { it.resolvedStatus() != ConversationStatus.ARCHIVED }
            .sumOf { it.unreadCountFor(currentUid) }
    }

    fun filterConversations(
        conversations: List<Conversation>,
        currentUid: String,
        query: String,
        filter: ConversationListFilter
    ): List<Conversation> {
        val cleanedQuery = query.trim().lowercase()
        return conversations.filter { conv ->
            val matchesFilter = when (filter) {
                ConversationListFilter.ALL -> conv.resolvedStatus() != ConversationStatus.ARCHIVED
                ConversationListFilter.UNREAD -> conv.unreadCountFor(currentUid) > 0 &&
                    conv.resolvedStatus() != ConversationStatus.ARCHIVED
                ConversationListFilter.ARCHIVED -> conv.resolvedStatus() == ConversationStatus.ARCHIVED
            }
            if (!matchesFilter) return@filter false
            if (cleanedQuery.isBlank()) return@filter true
            val haystacks = listOf(
                conv.otherParticipantName(currentUid),
                conv.routeSummary,
                conv.contextTitle,
                conv.lastMessageText,
                conv.operationId
            )
            haystacks.any { it.lowercase().contains(cleanedQuery) }
        }
    }
}
