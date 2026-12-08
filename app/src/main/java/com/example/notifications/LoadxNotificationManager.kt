package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.core.model.AppLanguage
import com.example.core.model.DriverNotificationItem
import com.example.core.model.NotificationCategory
import com.example.core.model.NotificationDeepLink
import com.example.core.model.NotificationTargetType
import com.example.domain.NotificationLogic

object LoadxNotificationManager {

    const val EXTRA_TARGET_TYPE = "loadx_target_type"
    const val EXTRA_TARGET_ID = "loadx_target_id"
    const val EXTRA_NOTIFICATION_ID = "loadx_notification_id"
    const val EXTRA_CATEGORY = "loadx_category"

    private const val CHANNEL_GENERAL = "loadx_general"
    private const val CHANNEL_MESSAGES = "loadx_messages"
    private const val CHANNEL_MATCHES = "loadx_matches"
    private const val CHANNEL_OFFERS = "loadx_offers"
    private const val CHANNEL_SHIPMENTS = "loadx_shipments"
    private const val CHANNEL_FINANCE = "loadx_finance"
    private const val CHANNEL_SECURITY = "loadx_security"

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun ensureNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channels = listOf(
            NotificationChannel(
                CHANNEL_GENERAL,
                context.getString(R.string.notif_channel_general_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notif_channel_general_desc)
            },
            NotificationChannel(
                CHANNEL_MESSAGES,
                context.getString(R.string.notif_channel_messages_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notif_channel_messages_desc)
            },
            NotificationChannel(
                CHANNEL_MATCHES,
                context.getString(R.string.notif_channel_matches_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notif_channel_matches_desc)
            },
            NotificationChannel(
                CHANNEL_OFFERS,
                context.getString(R.string.notif_channel_offers_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notif_channel_offers_desc)
            },
            NotificationChannel(
                CHANNEL_SHIPMENTS,
                context.getString(R.string.notif_channel_shipments_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notif_channel_shipments_desc)
            },
            NotificationChannel(
                CHANNEL_FINANCE,
                context.getString(R.string.notif_channel_finance_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notif_channel_finance_desc)
            },
            NotificationChannel(
                CHANNEL_SECURITY,
                context.getString(R.string.notif_channel_security_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notif_channel_security_desc)
            }
        )
        manager.createNotificationChannels(channels)
    }

    fun channelIdFor(category: NotificationCategory): String = when (category) {
        NotificationCategory.MESSAGE -> CHANNEL_MESSAGES
        NotificationCategory.CARGO_OPPORTUNITY,
        NotificationCategory.RETURN_CARGO_MATCH,
        NotificationCategory.DRIVER_MATCH -> CHANNEL_MATCHES
        NotificationCategory.BOOKING_REQUEST,
        NotificationCategory.OFFER_UPDATE -> CHANNEL_OFFERS
        NotificationCategory.TRIP_UPDATE,
        NotificationCategory.SHIPMENT_UPDATE,
        NotificationCategory.DELIVERY_COMPLETED -> CHANNEL_SHIPMENTS
        NotificationCategory.FINANCE_UPDATE,
        NotificationCategory.REVIEW_RECEIVED -> CHANNEL_FINANCE
        NotificationCategory.ACCOUNT_STATUS,
        NotificationCategory.VEHICLE_REVIEW,
        NotificationCategory.COMPLAINT_UPDATE,
        NotificationCategory.SUPPORT_UPDATE -> CHANNEL_SECURITY
        NotificationCategory.GENERAL -> CHANNEL_GENERAL
    }

    fun showLocalPushNotification(
        context: Context,
        title: String,
        body: String,
        category: NotificationCategory,
        targetType: String,
        targetId: String,
        notificationId: String
    ) {
        if (!hasNotificationPermission(context)) return
        ensureNotificationChannels(context)

        val resolvedDeepLink = NotificationLogic.resolveDeepLink(
            DriverNotificationItem(
                id = notificationId,
                category = category.firestoreValue,
                targetType = targetType,
                targetId = targetId,
                relatedId = targetId
            )
        )

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TARGET_TYPE, resolvedDeepLink.targetType.firestoreValue)
            putExtra(EXTRA_TARGET_ID, resolvedDeepLink.targetId)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(EXTRA_CATEGORY, category.firestoreValue)
        }

        val requestCode = (notificationId.ifBlank { "${category.firestoreValue}:$targetId" }).hashCode()
        val pendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val channelId = channelIdFor(category)
        val priority = if (category.isCriticalSecurity || category == NotificationCategory.MESSAGE ||
            category == NotificationCategory.BOOKING_REQUEST
        ) {
            NotificationCompat.PRIORITY_HIGH
        } else {
            NotificationCompat.PRIORITY_DEFAULT
        }

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_loadx_mark_1796488236372)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setPriority(priority)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(requestCode, notification)
        }
    }

    fun parseDeepLinkFromIntent(intent: Intent?): NotificationDeepLink? {
        if (intent == null) return null
        val targetTypeRaw = intent.getStringExtra(EXTRA_TARGET_TYPE)
        val categoryRaw = intent.getStringExtra(EXTRA_CATEGORY)
        val targetId = intent.getStringExtra(EXTRA_TARGET_ID).orEmpty()
        val notificationId = intent.getStringExtra(EXTRA_NOTIFICATION_ID).orEmpty()
        if (targetTypeRaw.isNullOrBlank() && categoryRaw.isNullOrBlank() && targetId.isBlank()) {
            return null
        }
        val parsedTargetType = NotificationTargetType.fromFirestore(targetTypeRaw)
        return if (parsedTargetType != null) {
            NotificationDeepLink(
                targetType = parsedTargetType,
                targetId = targetId,
                notificationId = notificationId
            )
        } else {
            NotificationLogic.resolveDeepLink(
                DriverNotificationItem(
                    id = notificationId,
                    category = categoryRaw.orEmpty(),
                    targetType = targetTypeRaw.orEmpty(),
                    targetId = targetId,
                    relatedId = targetId
                )
            )
        }
    }

    fun clearDeepLinkExtras(intent: Intent?) {
        intent?.removeExtra(EXTRA_TARGET_TYPE)
        intent?.removeExtra(EXTRA_TARGET_ID)
        intent?.removeExtra(EXTRA_NOTIFICATION_ID)
        intent?.removeExtra(EXTRA_CATEGORY)
    }

    fun resolveLocalizedRemoteFields(
        data: Map<String, String>,
        fallbackTitle: String?,
        fallbackBody: String?,
        language: AppLanguage
    ): Pair<String, String> {
        val title = when (language) {
            AppLanguage.ARABIC -> data["titleAr"]?.takeIf { it.isNotBlank() }
                ?: fallbackTitle?.takeIf { it.isNotBlank() }
                ?: data["titleEn"]?.takeIf { it.isNotBlank() }
                ?: data["title"].orEmpty()
            AppLanguage.ENGLISH -> data["titleEn"]?.takeIf { it.isNotBlank() }
                ?: fallbackTitle?.takeIf { it.isNotBlank() }
                ?: data["titleAr"]?.takeIf { it.isNotBlank() }
                ?: data["title"].orEmpty()
        }
        val body = when (language) {
            AppLanguage.ARABIC -> data["messageAr"]?.takeIf { it.isNotBlank() }
                ?: data["bodyAr"]?.takeIf { it.isNotBlank() }
                ?: fallbackBody?.takeIf { it.isNotBlank() }
                ?: data["messageEn"]?.takeIf { it.isNotBlank() }
                ?: data["bodyEn"]?.takeIf { it.isNotBlank() }
                ?: data["message"].orEmpty()
            AppLanguage.ENGLISH -> data["messageEn"]?.takeIf { it.isNotBlank() }
                ?: data["bodyEn"]?.takeIf { it.isNotBlank() }
                ?: fallbackBody?.takeIf { it.isNotBlank() }
                ?: data["messageAr"]?.takeIf { it.isNotBlank() }
                ?: data["bodyAr"]?.takeIf { it.isNotBlank() }
                ?: data["message"].orEmpty()
        }
        return title.ifBlank { "LOADX" } to body
    }
}
