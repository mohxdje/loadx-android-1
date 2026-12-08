package com.example.data

import com.example.core.firebase.OperationType
import com.example.core.model.AccountType
import com.example.core.model.ChatMessage
import com.example.core.model.ChatMessageDeliveryStatus
import com.example.core.model.Conversation
import com.example.core.model.ConversationContextType
import com.example.core.model.ConversationStatus
import com.example.domain.MessagingLogic
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.tasks.await

internal object MessagingRepositorySupport {

    private const val COLLECTION_CONVERSATIONS = "conversations"
    private const val SUBCOLLECTION_MESSAGES = "messages"

    fun observeUserConversations(
        db: FirebaseFirestore,
        uid: String,
        onError: (Throwable, OperationType, String) -> Unit
    ): Flow<StreamResult<Conversation>> {
        val query = db.collection(COLLECTION_CONVERSATIONS)
            .whereArrayContains("participantUids", uid)
        return observeMappedQuery(
            query = query,
            pathLabel = COLLECTION_CONVERSATIONS,
            clazz = Conversation::class.java,
            onError = onError,
            transform = { list ->
                list.sortedByDescending { it.resolvedLastTimestamp()?.seconds ?: 0L }
            }
        )
    }

    fun observeRecentMessages(
        db: FirebaseFirestore,
        conversationId: String,
        limit: Int = MessagingLogic.MESSAGES_PAGE_SIZE,
        onError: (Throwable, OperationType, String) -> Unit
    ): Flow<StreamResult<ChatMessage>> {
        val query = db.collection(COLLECTION_CONVERSATIONS)
            .document(conversationId)
            .collection(SUBCOLLECTION_MESSAGES)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(limit.toLong())
        val path = "$COLLECTION_CONVERSATIONS/$conversationId/$SUBCOLLECTION_MESSAGES"
        return observeMappedQuery(
            query = query,
            pathLabel = path,
            clazz = ChatMessage::class.java,
            onError = onError,
            transform = { descItems ->
                descItems.sortedWith(
                    compareBy<ChatMessage>(
                        { it.createdAt?.seconds ?: Long.MAX_VALUE },
                        { it.createdAt?.nanoseconds ?: Int.MAX_VALUE },
                        { it.id }
                    )
                )
            }
        )
    }

    suspend fun loadOlderMessages(
        db: FirebaseFirestore,
        conversationId: String,
        beforeTimestamp: Timestamp,
        limit: Int = MessagingLogic.MESSAGES_PAGE_SIZE,
        onError: (Throwable, OperationType, String) -> Unit
    ): Result<List<ChatMessage>> = runCatching {
        val snap = db.collection(COLLECTION_CONVERSATIONS)
            .document(conversationId)
            .collection(SUBCOLLECTION_MESSAGES)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .startAfter(beforeTimestamp)
            .limit(limit.toLong())
            .get()
            .await()
        snap.documents
            .mapNotNull { doc ->
                doc.toObject(ChatMessage::class.java)?.let {
                    if (it.id.isBlank()) it.copy(id = doc.id) else it
                }
            }
            .sortedWith(
                compareBy<ChatMessage>(
                    { it.createdAt?.seconds ?: Long.MAX_VALUE },
                    { it.createdAt?.nanoseconds ?: Int.MAX_VALUE },
                    { it.id }
                )
            )
    }.onFailure { error ->
        if (error is CancellationException) throw error
        onError(error, OperationType.LIST, "$COLLECTION_CONVERSATIONS/$conversationId/$SUBCOLLECTION_MESSAGES")
    }

    suspend fun openOrCreateConversation(
        db: FirebaseFirestore,
        creatorUid: String,
        driverUid: String,
        driverName: String,
        ownerUid: String,
        ownerName: String,
        ownerRole: AccountType,
        operationId: String,
        routeSummary: String,
        contextType: ConversationContextType? = null,
        contextTitle: String = "",
        onError: (Throwable, OperationType, String) -> Unit
    ): Result<String> = runCatching {
        val cleanOpId = operationId.trim()
        val resolvedContext = MessagingLogic.inferContextType(cleanOpId, contextType)
        val conversationId = MessagingLogic.buildConversationId(
            driverUid = driverUid,
            ownerUid = ownerUid,
            operationId = cleanOpId
        )
        val docRef = db.collection(COLLECTION_CONVERSATIONS).document(conversationId)
        val existing = docRef.get().await()
        if (!existing.exists()) {
            docRef.set(
                mapOf(
                    "participantUids" to listOf(driverUid, ownerUid),
                    "driverUid" to driverUid,
                    "driverName" to driverName.take(100),
                    "ownerUid" to ownerUid,
                    "ownerName" to ownerName.take(100),
                    "ownerRole" to ownerRole.firestoreValue,
                    "operationId" to cleanOpId.take(128),
                    "routeSummary" to routeSummary.take(160),
                    "contextType" to resolvedContext.firestoreValue,
                    "contextTitle" to contextTitle.trim().take(160),
                    "status" to ConversationStatus.OPEN.firestoreValue,
                    "lastMessageText" to "",
                    "lastMessageId" to "",
                    "lastSenderUid" to creatorUid,
                    "unreadCounts" to mapOf(driverUid to 0, ownerUid to 0),
                    "participantLastReadAt" to emptyMap<String, Any>(),
                    "lastMessageAt" to null,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            val currentConv = existing.toObject(Conversation::class.java)
            if (currentConv != null) {
                val updates = mutableMapOf<String, Any>()
                if (currentConv.resolvedStatus() == ConversationStatus.ARCHIVED) {
                    updates["status"] = ConversationStatus.OPEN.firestoreValue
                }
                if (currentConv.contextTitle.isBlank() && contextTitle.isNotBlank()) {
                    updates["contextTitle"] = contextTitle.trim().take(160)
                }
                if (currentConv.routeSummary.isBlank() && routeSummary.isNotBlank()) {
                    updates["routeSummary"] = routeSummary.take(160)
                }
                if (updates.isNotEmpty()) {
                    updates["updatedAt"] = FieldValue.serverTimestamp()
                    docRef.update(updates).await()
                }
            }
        }
        conversationId
    }.onFailure { error ->
        if (error is CancellationException) throw error
        onError(error, OperationType.CREATE, COLLECTION_CONVERSATIONS)
    }

    suspend fun sendMessage(
        db: FirebaseFirestore,
        conversation: Conversation,
        senderUid: String,
        senderName: String,
        text: String,
        clientMessageId: String,
        onError: (Throwable, OperationType, String) -> Unit
    ): Result<Unit> = runCatching {
        val validText = MessagingLogic.validateMessageText(text).getOrThrow()
        if (senderUid !in conversation.participantUids) {
            throw IllegalStateException("Only conversation participants can send messages.")
        }
        val recipientUid = conversation.otherParticipantUid(senderUid)
        if (recipientUid.isBlank()) {
            throw IllegalStateException("Recipient missing in conversation.")
        }
        val safeMessageId = clientMessageId.ifBlank { MessagingLogic.buildClientMessageId() }
        val convRef = db.collection(COLLECTION_CONVERSATIONS).document(conversation.id)
        val msgRef = convRef.collection(SUBCOLLECTION_MESSAGES).document(safeMessageId)

        db.runTransaction { tx ->
            val convSnap = tx.get(convRef)
            if (!convSnap.exists()) {
                throw IllegalStateException("Conversation not found.")
            }
            val msgSnap = tx.get(msgRef)
            if (msgSnap.exists()) {
                // Idempotent retry protection: already persisted on server
                return@runTransaction
            }
            tx.set(
                msgRef,
                mapOf(
                    "senderUid" to senderUid,
                    "senderName" to senderName.take(100),
                    "text" to validText,
                    "clientMessageId" to safeMessageId,
                    "status" to ChatMessageDeliveryStatus.SENT.firestoreValue,
                    "readBy" to listOf(senderUid),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            tx.update(
                convRef,
                mapOf(
                    "lastMessageText" to validText,
                    "lastMessageId" to safeMessageId,
                    "lastSenderUid" to senderUid,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "status" to ConversationStatus.OPEN.firestoreValue,
                    "unreadCounts.$senderUid" to 0,
                    "unreadCounts.$recipientUid" to FieldValue.increment(1),
                    "participantLastReadAt.$senderUid" to FieldValue.serverTimestamp()
                )
            )
        }.await()
        Unit
    }.onFailure { error ->
        if (error is CancellationException) throw error
        onError(error, OperationType.CREATE, "$COLLECTION_CONVERSATIONS/${conversation.id}/$SUBCOLLECTION_MESSAGES")
    }

    suspend fun markConversationAsRead(
        db: FirebaseFirestore,
        currentUid: String,
        conversation: Conversation,
        visibleMessages: List<ChatMessage>,
        onError: (Throwable, OperationType, String) -> Unit
    ): Result<Unit> = runCatching {
        if (conversation.id.isBlank() || currentUid !in conversation.participantUids) {
            return@runCatching
        }
        val unreadPartnerMessages = visibleMessages
            .filter { msg ->
                msg.id.isNotBlank() &&
                    msg.senderUid.isNotBlank() &&
                    msg.senderUid != currentUid &&
                    currentUid !in msg.readBy &&
                    ChatMessageDeliveryStatus.fromFirestore(msg.status) != ChatMessageDeliveryStatus.READ
            }
            .takeLast(15)

        val needsConvReadReset = conversation.unreadCountFor(currentUid) > 0 ||
            conversation.participantLastReadAt[currentUid] == null

        if (!needsConvReadReset && unreadPartnerMessages.isEmpty()) {
            return@runCatching
        }

        val convRef = db.collection(COLLECTION_CONVERSATIONS).document(conversation.id)
        val batch = db.batch()
        if (needsConvReadReset) {
            batch.update(
                convRef,
                mapOf(
                    "unreadCounts.$currentUid" to 0,
                    "participantLastReadAt.$currentUid" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
        unreadPartnerMessages.forEach { msg ->
            val msgRef = convRef.collection(SUBCOLLECTION_MESSAGES).document(msg.id)
            batch.update(
                msgRef,
                mapOf(
                    "readBy" to FieldValue.arrayUnion(currentUid),
                    "status" to ChatMessageDeliveryStatus.READ.firestoreValue
                )
            )
        }
        batch.commit().await()
        Unit
    }.onFailure { error ->
        if (error is CancellationException) throw error
        onError(error, OperationType.UPDATE, "$COLLECTION_CONVERSATIONS/${conversation.id}")
    }

    suspend fun updateConversationStatus(
        db: FirebaseFirestore,
        conversationId: String,
        newStatus: ConversationStatus,
        onError: (Throwable, OperationType, String) -> Unit
    ): Result<Unit> = runCatching {
        db.collection(COLLECTION_CONVERSATIONS)
            .document(conversationId)
            .update(
                mapOf(
                    "status" to newStatus.firestoreValue,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        Unit
    }.onFailure { error ->
        if (error is CancellationException) throw error
        onError(error, OperationType.UPDATE, "$COLLECTION_CONVERSATIONS/$conversationId")
    }

    private fun <T> observeMappedQuery(
        query: Query,
        pathLabel: String,
        clazz: Class<T>,
        onError: (Throwable, OperationType, String) -> Unit,
        transform: (List<T>) -> List<T>
    ): Flow<StreamResult<T>> = callbackFlow {
        val registration = query.addSnapshotListener { snapshot, error ->
            if (error != null) {
                onError(error, OperationType.LIST, pathLabel)
                trySend(StreamResult.Error(error.localizedMessage ?: "Firestore listener error"))
                return@addSnapshotListener
            }
            val raw = snapshot?.documents.orEmpty().mapNotNull { it.toObject(clazz) }
            trySend(StreamResult.Data(transform(raw)))
        }
        awaitClose { registration.remove() }
    }.catch { error ->
        val causes = generateSequence(error) { it.cause }
        val firestoreEx = causes.firstOrNull { it is FirebaseFirestoreException }
        if (error is CancellationException && firestoreEx == null) {
            throw error
        }
        onError(error, OperationType.LIST, pathLabel)
        emit(
            StreamResult.Error(
                firestoreEx?.localizedMessage ?: error.localizedMessage ?: "Firestore read error"
            )
        )
    }
}
