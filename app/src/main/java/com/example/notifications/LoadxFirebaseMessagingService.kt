package com.example.notifications

import android.util.Log
import com.example.R
import com.example.core.model.DriverNotificationItem
import com.example.core.model.NotificationCategory
import com.example.core.model.NotificationPreferencesDoc
import com.example.core.preferences.UserPreferencesRepository
import com.example.data.NotificationRepositorySupport
import com.example.domain.NotificationLogic
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class LoadxFirebaseMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val cleanToken = token.trim()
        if (cleanToken.isBlank()) return

        serviceScope.launch {
            val prefsRepo = UserPreferencesRepository(applicationContext)
            val userPrefs = runCatching { prefsRepo.userPreferencesFlow.first() }.getOrNull()
            val localeCode = userPrefs?.language?.code ?: "ar"

            val currentUser = Firebase.auth.currentUser
            if (currentUser != null && currentUser.isEmailVerified) {
                val db = FirebaseFirestore.getInstance(
                    applicationContext.getString(R.string.firestore_database_id)
                )
                NotificationRepositorySupport.registerOrRefreshDeviceToken(
                    db = db,
                    context = applicationContext,
                    uid = currentUser.uid,
                    token = cleanToken,
                    languageCode = localeCode
                ).onFailure { err ->
                    Log.w(TAG, "Unable to sync refreshed FCM token: ${err.localizedMessage}")
                }
            }
        }
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        val data = remoteMessage.data
        val category = NotificationCategory.fromFirestore(data["category"])

        serviceScope.launch {
            val prefsRepo = UserPreferencesRepository(applicationContext)
            val localPrefs = runCatching { prefsRepo.userPreferencesFlow.first() }.getOrNull()
            val language = localPrefs?.language ?: com.example.core.model.AppLanguage.ARABIC

            val currentUser = Firebase.auth.currentUser
            val recipientUid = data["userId"].orEmpty()
            // Ignore foreground messages targeted to a different account on this shared device
            if (recipientUid.isNotBlank() && currentUser != null && currentUser.uid != recipientUid) {
                return@launch
            }

            // Respect remote preference document if available; critical security notices always pass
            if (!category.isCriticalSecurity && currentUser != null && currentUser.isEmailVerified) {
                val db = FirebaseFirestore.getInstance(
                    applicationContext.getString(R.string.firestore_database_id)
                )
                val remotePrefs = runCatching {
                    db.collection("users")
                        .document(currentUser.uid)
                        .collection(NotificationRepositorySupport.SUBCOLLECTION_NOTIFICATION_PREFS)
                        .document(NotificationRepositorySupport.PREFS_DOC_ID)
                        .get()
                        .await()
                        .toObject(NotificationPreferencesDoc::class.java)
                }.getOrNull()

                if (remotePrefs != null && !NotificationLogic.isCategoryEnabledByPolicy(category, remotePrefs)) {
                    return@launch
                }
            }

            val (resolvedTitle, resolvedBody) = LoadxNotificationManager.resolveLocalizedRemoteFields(
                data = data,
                fallbackTitle = remoteMessage.notification?.title,
                fallbackBody = remoteMessage.notification?.body,
                language = language
            )
            if (resolvedTitle.isBlank() && resolvedBody.isBlank()) return@launch

            LoadxNotificationManager.showLocalPushNotification(
                context = applicationContext,
                title = resolvedTitle,
                body = resolvedBody,
                category = category,
                targetType = data["targetType"].orEmpty(),
                targetId = data["targetId"].orEmpty().ifBlank { data["relatedId"].orEmpty() },
                notificationId = data["notificationId"].orEmpty()
            )
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "LoadxFcmService"
    }
}
