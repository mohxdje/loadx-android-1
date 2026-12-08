package com.example.data

import android.content.Context
import android.os.Build
import com.example.core.firebase.OperationType
import com.example.core.model.DriverNotificationItem
import com.example.core.model.DeviceTokenRecord
import com.example.core.model.NotificationPreferencesDoc
import com.example.domain.NotificationLogic
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.tasks.await

internal object NotificationRepositorySupport {

    const val COLLECTION_USERS = "users"
    const val SUBCOLLECTION_NOTIFICATIONS = "notifications"
    const val SUBCOLLECTION_DEVICE_TOKENS = "deviceTokens"
    const val SUBCOLLECTION_NOTIFICATION_PREFS = "notificationPreferences"
    const val PREFS_DOC_ID = "default"

    fun observeNotifications(
        db: FirebaseFirestore,
        uid: String,
        limit: Int = NotificationLogic.NOTIFICATIONS_PAGE_SIZE,
        onError: (Throwable, OperationType, String) -> Unit
    ): Flow<StreamResult<DriverNotificationItem>> {
        val path = "$COLLECTION_USERS/$uid/$SUBCOLLECTION_NOTIFICATIONS"
        val query = db.collection(COLLECTION_USERS)
            .document(uid)
            .collection(SUBCOLLECTION_NOTIFICATIONS)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(limit.toLong())
        return observeMappedQuery(
            query = query,
            pathLabel = path,
            clazz = DriverNotificationItem::class.java,
            onError = onError
        )
    }

    suspend fun loadOlderNotifications(
        db: FirebaseFirestore,
        uid: String,
        beforeTimestamp: Timestamp,
        limit: Int = NotificationLogic.NOTIFICATIONS_PAGE_SIZE,
        onError: (Throwable, OperationType, String) -> Unit
    ): Result<List<DriverNotificationItem>> = runCatching {
        val snap = db.collection(COLLECTION_USERS)
            .document(uid)
            .collection(SUBCOLLECTION_NOTIFICATIONS)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .startAfter(beforeTimestamp)
            .limit(limit.toLong())
            .get()
            .await()
        snap.documents.mapNotNull { doc ->
            doc.toObject(DriverNotificationItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
    }.onFailure { error ->
        if (error is CancellationException) throw error
        onError(error, OperationType.LIST, "$COLLECTION_USERS/$uid/$SUBCOLLECTION_NOTIFICATIONS")
    }

    suspend fun markNotificationRead(
        db: FirebaseFirestore,
        uid: String,
        notificationId: String,
        onError: (Throwable, OperationType, String) -> Unit
    ): Result<Unit> = runCatching {
        db.collection(COLLECTION_USERS)
            .document(uid)
            .collection(SUBCOLLECTION_NOTIFICATIONS)
            .document(notificationId)
            .update(
                mapOf(
                    "read" to true,
                    "readAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        Unit
    }.onFailure { error ->
        if (error is CancellationException) throw error
        onError(error, OperationType.UPDATE, "$COLLECTION_USERS/$uid/$SUBCOLLECTION_NOTIFICATIONS/$notificationId")
    }

    suspend fun markAllNotificationsRead(
        db: FirebaseFirestore,
        uid: String,
        unreadNotificationIds: List<String>,
        onError: (Throwable, OperationType, String) -> Unit
    ): Result<Unit> = runCatching {
        val cleanIds = unreadNotificationIds.filter { it.isNotBlank() }.distinct()
        if (cleanIds.isEmpty()) return@runCatching
        val colRef = db.collection(COLLECTION_USERS)
            .document(uid)
            .collection(SUBCOLLECTION_NOTIFICATIONS)
        cleanIds.chunked(450).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { notifId ->
                batch.update(
                    colRef.document(notifId),
                    mapOf(
                        "read" to true,
                        "readAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
        }
        Unit
    }.onFailure { error ->
        if (error is CancellationException) throw error
        onError(error, OperationType.UPDATE, "$COLLECTION_USERS/$uid/$SUBCOLLECTION_NOTIFICATIONS")
    }

    suspend fun deleteNotification(
        db: FirebaseFirestore,
        uid: String,
        notification: DriverNotificationItem,
        onError: (Throwable, OperationType, String) -> Unit
    ): Result<Unit> = runCatching {
        require(NotificationLogic.canDeleteNotification(notification)) {
            "Protected security or financial notifications cannot be deleted."
        }
        db.collection(COLLECTION_USERS)
            .document(uid)
            .collection(SUBCOLLECTION_NOTIFICATIONS)
            .document(notification.id)
            .delete()
            .await()
        Unit
    }.onFailure { error ->
        if (error is CancellationException) throw error
        onError(error, OperationType.DELETE, "$COLLECTION_USERS/$uid/$SUBCOLLECTION_NOTIFICATIONS/${notification.id}")
    }

    fun observeNotificationPreferences(
        db: FirebaseFirestore,
        uid: String,
        onError: (Throwable, OperationType, String) -> Unit
    ): Flow<NotificationPreferencesDoc> = callbackFlow {
        val path = "$COLLECTION_USERS/$uid/$SUBCOLLECTION_NOTIFICATION_PREFS/$PREFS_DOC_ID"
        val registration = db.collection(COLLECTION_USERS)
            .document(uid)
            .collection(SUBCOLLECTION_NOTIFICATION_PREFS)
            .document(PREFS_DOC_ID)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    onError(error, OperationType.GET, path)
                    return@addSnapshotListener
                }
                val parsed = snapshot?.toObject(
                    NotificationPreferencesDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: NotificationPreferencesDoc()
                trySend(parsed)
            }
        awaitClose { registration.remove() }
    }.catch { error ->
        if (error is CancellationException) throw error
        onError(error, OperationType.GET, "$COLLECTION_USERS/$uid/$SUBCOLLECTION_NOTIFICATION_PREFS/$PREFS_DOC_ID")
    }

    suspend fun saveNotificationPreferences(
        db: FirebaseFirestore,
        uid: String,
        prefs: NotificationPreferencesDoc,
        onError: (Throwable, OperationType, String) -> Unit
    ): Result<Unit> = runCatching {
        val safeLocale = if (prefs.preferredLanguage == "en") "en" else "ar"
        db.collection(COLLECTION_USERS)
            .document(uid)
            .collection(SUBCOLLECTION_NOTIFICATION_PREFS)
            .document(PREFS_DOC_ID)
            .set(
                mapOf(
                    "messagesEnabled" to prefs.messagesEnabled,
                    "cargoOpportunitiesEnabled" to prefs.cargoOpportunitiesEnabled,
                    "returnMatchesEnabled" to prefs.returnMatchesEnabled,
                    "bookingsEnabled" to prefs.bookingsEnabled,
                    "shipmentsEnabled" to prefs.shipmentsEnabled,
                    "financialUpdatesEnabled" to prefs.financialUpdatesEnabled,
                    "reviewsEnabled" to prefs.reviewsEnabled,
                    "systemAnnouncementsEnabled" to prefs.systemAnnouncementsEnabled,
                    "securityAlertsPolicyNote" to NotificationPreferencesDoc.SECURITY_POLICY_ALWAYS_ON,
                    "preferredLanguage" to safeLocale,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        Unit
    }.onFailure { error ->
        if (error is CancellationException) throw error
        onError(error, OperationType.UPDATE, "$COLLECTION_USERS/$uid/$SUBCOLLECTION_NOTIFICATION_PREFS/$PREFS_DOC_ID")
    }

    fun observeDeviceTokens(
        db: FirebaseFirestore,
        uid: String,
        onError: (Throwable, OperationType, String) -> Unit
    ): Flow<StreamResult<DeviceTokenRecord>> {
        val path = "$COLLECTION_USERS/$uid/$SUBCOLLECTION_DEVICE_TOKENS"
        val query = db.collection(COLLECTION_USERS)
            .document(uid)
            .collection(SUBCOLLECTION_DEVICE_TOKENS)
            .whereEqualTo("active", true)
        return observeMappedQuery(
            query = query,
            pathLabel = path,
            clazz = DeviceTokenRecord::class.java,
            onError = onError
        )
    }

    suspend fun syncCurrentFcmToken(
        db: FirebaseFirestore,
        context: Context,
        uid: String,
        languageCode: String,
        onError: (Throwable, OperationType, String) -> Unit = { _, _, _ -> }
    ): Result<String> = runCatching {
        val token = FirebaseMessaging.getInstance().token.await().trim()
        require(token.isNotBlank()) { "FCM token returned empty." }
        registerOrRefreshDeviceToken(
            db = db,
            context = context,
            uid = uid,
            token = token,
            languageCode = languageCode,
            onError = onError
        ).getOrThrow()
        token
    }.onFailure { error ->
        if (error is CancellationException) throw error
        onError(error, OperationType.UPDATE, "$COLLECTION_USERS/$uid/$SUBCOLLECTION_DEVICE_TOKENS")
    }

    suspend fun registerOrRefreshDeviceToken(
        db: FirebaseFirestore,
        context: Context,
        uid: String,
        token: String,
        languageCode: String,
        onError: (Throwable, OperationType, String) -> Unit = { _, _, _ -> }
    ): Result<Unit> = runCatching {
        val cleanToken = token.trim()
        val tokenId = NotificationLogic.buildTokenDocId(cleanToken)
        val docRef = db.collection(COLLECTION_USERS)
            .document(uid)
            .collection(SUBCOLLECTION_DEVICE_TOKENS)
            .document(tokenId)
        val appVersion = runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.versionName ?: "1.0"
        }.getOrDefault("1.0")
        val deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(100)
        val safeLocale = if (languageCode == "en") "en" else "ar"

        val existing = runCatching { docRef.get().await() }.getOrNull()
        if (existing != null && existing.exists()) {
            docRef.update(
                mapOf(
                    "token" to cleanToken.take(512),
                    "platform" to "ANDROID",
                    "deviceName" to deviceName,
                    "appVersion" to appVersion.take(40),
                    "locale" to safeLocale,
                    "active" to true,
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "lastSeenAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "tokenId" to tokenId,
                    "token" to cleanToken.take(512),
                    "platform" to "ANDROID",
                    "deviceName" to deviceName,
                    "appVersion" to appVersion.take(40),
                    "locale" to safeLocale,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "lastSeenAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        Unit
    }.onFailure { error ->
        if (error is CancellationException) throw error
        onError(error, OperationType.CREATE, "$COLLECTION_USERS/$uid/$SUBCOLLECTION_DEVICE_TOKENS")
    }

    suspend fun deactivateCurrentDeviceToken(
        db: FirebaseFirestore,
        uid: String
    ) {
        if (uid.isBlank()) return
        runCatching {
            val token = FirebaseMessaging.getInstance().token.await().trim()
            if (token.isBlank()) return
            val tokenId = NotificationLogic.buildTokenDocId(token)
            db.collection(COLLECTION_USERS)
                .document(uid)
                .collection(SUBCOLLECTION_DEVICE_TOKENS)
                .document(tokenId)
                .delete()
                .await()
        }
    }

    private fun <T : Any> observeMappedQuery(
        query: Query,
        pathLabel: String,
        clazz: Class<T>,
        onError: (Throwable, OperationType, String) -> Unit
    ): Flow<StreamResult<T>> = callbackFlow {
        val registration = query.addSnapshotListener { snapshot, error ->
            if (error != null) {
                onError(error, OperationType.LIST, pathLabel)
                trySend(StreamResult.Error(error.localizedMessage ?: "Firestore listener error"))
                return@addSnapshotListener
            }
            val raw = snapshot?.documents.orEmpty().mapNotNull { doc ->
                doc.toObject(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            trySend(StreamResult.Data(raw))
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
