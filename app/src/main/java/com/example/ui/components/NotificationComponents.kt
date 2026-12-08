package com.example.ui.components

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PhonelinkSetup
import androidx.compose.material.icons.rounded.RateReview
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.R
import com.example.core.model.AppLanguage
import com.example.core.model.DriverNotificationItem
import com.example.core.model.NotificationCategory
import com.example.core.model.NotificationFilterCategory
import com.example.core.model.NotificationPreferencesDoc
import com.example.data.StreamResult
import com.example.domain.NotificationLogic
import com.example.notifications.LoadxNotificationManager
import com.example.ui.screens.driver.DriverEmptyCard
import com.example.ui.screens.driver.DriverErrorCard
import com.example.ui.screens.driver.DriverLoadingCard
import com.example.ui.screens.driver.formatTimestampShort

@Composable
fun NotificationCenterScreen(
    notificationsStream: StreamResult<DriverNotificationItem>,
    mergedNotifications: List<DriverNotificationItem>,
    unreadCount: Int,
    hasMoreOlder: Boolean,
    isLoadingOlder: Boolean,
    isSubmitting: Boolean,
    language: AppLanguage,
    onMarkRead: (String) -> Unit,
    onMarkAllRead: () -> Unit,
    onDeleteNotification: (DriverNotificationItem) -> Unit,
    onOpenNotification: (DriverNotificationItem) -> Unit,
    onLoadOlder: () -> Unit
) {
    val context = LocalContext.current
    var selectedFilter by remember { mutableStateOf(NotificationFilterCategory.ALL) }
    var hasPermission by remember {
        mutableStateOf(LoadxNotificationManager.hasNotificationPermission(context))
    }

    LifecycleResumeEffect(Unit) {
        hasPermission = LoadxNotificationManager.hasNotificationPermission(context)
        onPauseOrDispose {}
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted || LoadxNotificationManager.hasNotificationPermission(context)
    }

    val filteredNotifications = remember(mergedNotifications, selectedFilter) {
        NotificationLogic.filterNotifications(mergedNotifications, selectedFilter)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("notification_center_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.notif_center_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.notif_center_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (unreadCount > 0) {
                    TextButton(
                        onClick = onMarkAllRead,
                        enabled = !isSubmitting,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("notif_mark_all_read_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DoneAll,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.notif_mark_all_read))
                    }
                }
            }
        }

        if (!hasPermission) {
            item {
                NotificationPermissionBanner(
                    onRequestPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            openNotificationSystemSettings(context)
                        }
                    },
                    onOpenSystemSettings = { openNotificationSystemSettings(context) }
                )
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NotificationFilterCategory.entries.forEach { filter ->
                    val label = when (filter) {
                        NotificationFilterCategory.ALL ->
                            stringResource(R.string.notif_filter_all, mergedNotifications.size)
                        NotificationFilterCategory.UNREAD ->
                            stringResource(R.string.notif_filter_unread, unreadCount)
                        NotificationFilterCategory.MESSAGES ->
                            stringResource(R.string.notif_filter_messages)
                        NotificationFilterCategory.CARGO_AND_MATCHES ->
                            stringResource(R.string.notif_filter_cargo)
                        NotificationFilterCategory.BOOKINGS_AND_OFFERS ->
                            stringResource(R.string.notif_filter_bookings)
                        NotificationFilterCategory.SHIPMENTS ->
                            stringResource(R.string.notif_filter_shipments)
                        NotificationFilterCategory.FINANCE_AND_REVIEWS ->
                            stringResource(R.string.notif_filter_finance)
                        NotificationFilterCategory.ACCOUNT_AND_SUPPORT ->
                            stringResource(R.string.notif_filter_security)
                    }
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { Text(label) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("notif_filter_${filter.name.lowercase()}")
                    )
                }
            }
        }

        when (notificationsStream) {
            StreamResult.Loading -> {
                if (mergedNotifications.isEmpty()) {
                    item { DriverLoadingCard() }
                }
            }
            is StreamResult.Error -> {
                item { DriverErrorCard(notificationsStream.message) }
            }
            is StreamResult.Data -> Unit
        }

        if (notificationsStream !is StreamResult.Loading && filteredNotifications.isEmpty()) {
            item {
                val emptyText = if (mergedNotifications.isEmpty()) {
                    stringResource(R.string.driver_notifications_empty)
                } else {
                    stringResource(R.string.notif_empty_filtered)
                }
                DriverEmptyCard(emptyText)
            }
        } else {
            items(filteredNotifications, key = { it.id }) { notif ->
                NotificationListCard(
                    item = notif,
                    language = language,
                    isSubmitting = isSubmitting,
                    onClick = {
                        if (!notif.read) {
                            onMarkRead(notif.id)
                        }
                        onOpenNotification(notif)
                    },
                    onMarkRead = { onMarkRead(notif.id) },
                    onDelete = { onDeleteNotification(notif) }
                )
            }

            if (hasMoreOlder) {
                item {
                    OutlinedButton(
                        onClick = onLoadOlder,
                        enabled = !isLoadingOlder,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("notif_load_older_btn"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (isLoadingOlder) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.notif_loading_older))
                        } else {
                            Text(stringResource(R.string.notif_load_older))
                        }
                    }
                }
            } else if (mergedNotifications.isNotEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.notif_end_of_list),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationPermissionBanner(
    onRequestPermission: () -> Unit,
    onOpenSystemSettings: () -> Unit
) {
    ElevatedCard(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("notif_permission_banner")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(R.string.notif_perm_banner_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = stringResource(R.string.notif_perm_banner_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onRequestPermission,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("notif_enable_perm_btn"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(stringResource(R.string.notif_perm_enable_btn))
                }
                OutlinedButton(
                    onClick = onOpenSystemSettings,
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(stringResource(R.string.notif_perm_settings_btn))
                }
            }
        }
    }
}

@Composable
private fun NotificationListCard(
    item: DriverNotificationItem,
    language: AppLanguage,
    isSubmitting: Boolean,
    onClick: () -> Unit,
    onMarkRead: () -> Unit,
    onDelete: () -> Unit
) {
    val category = item.resolvedCategory()
    val title = NotificationLogic.resolveTitle(item, language)
    val message = NotificationLogic.resolveMessage(item, language)
    val canDelete = NotificationLogic.canDeleteNotification(item)
    val containerColor = if (item.read) {
        MaterialTheme.colorScheme.surface
    } else {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
    }

    ElevatedCard(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = containerColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("notif_card_${item.id}")
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (category.isCriticalSecurity) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = iconForCategory(category),
                            contentDescription = null,
                            tint = if (category.isCriticalSecurity) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = localizedCategoryLabel(category),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!item.read) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primary
                            ) {
                                Text(
                                    text = stringResource(R.string.notif_unread_badge_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = title.ifBlank { localizedCategoryLabel(category) },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (item.read) FontWeight.SemiBold else FontWeight.Bold
                    )
                }

                if (!item.read) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }

            if (message.isNotBlank()) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!item.reason.isNullOrBlank()) {
                Text(
                    text = item.reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = formatTimestampShort(item.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!canDelete) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = stringResource(R.string.notif_protected_security_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!item.read) {
                        TextButton(
                            onClick = onMarkRead,
                            enabled = !isSubmitting,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(stringResource(R.string.driver_mark_read))
                        }
                    }
                    if (canDelete) {
                        IconButton(
                            onClick = onDelete,
                            enabled = !isSubmitting,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("notif_delete_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(R.string.notif_delete_cd),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = stringResource(R.string.notif_open_target),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun NotificationSettingsCard(
    preferences: NotificationPreferencesDoc,
    activeDeviceCount: Int,
    isSubmitting: Boolean,
    onUpdatePreferences: (NotificationPreferencesDoc) -> Unit,
    onSyncDeviceToken: () -> Unit
) {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(LoadxNotificationManager.hasNotificationPermission(context))
    }

    LifecycleResumeEffect(Unit) {
        hasPermission = LoadxNotificationManager.hasNotificationPermission(context)
        onPauseOrDispose {}
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted || LoadxNotificationManager.hasNotificationPermission(context)
        if (hasPermission) {
            onSyncDeviceToken()
        }
    }

    ElevatedCard(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("notification_settings_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.notif_settings_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(R.string.notif_settings_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (hasPermission) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (hasPermission) {
                                Icons.Rounded.CheckCircle
                            } else {
                                Icons.Rounded.NotificationsOff
                            },
                            contentDescription = null,
                            tint = if (hasPermission) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                        )
                        Column {
                            Text(
                                text = if (hasPermission) {
                                    stringResource(R.string.notif_perm_granted_label)
                                } else {
                                    stringResource(R.string.notif_perm_denied_label)
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.notif_devices_registered_format, activeDeviceCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (!hasPermission) {
                        TextButton(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    openNotificationSystemSettings(context)
                                }
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(stringResource(R.string.notif_perm_enable_btn))
                        }
                    } else {
                        IconButton(
                            onClick = onSyncDeviceToken,
                            enabled = !isSubmitting,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("sync_fcm_token_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.notif_refresh_token_btn),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            if (hasPermission) {
                OutlinedButton(
                    onClick = onSyncDeviceToken,
                    enabled = !isSubmitting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("notif_sync_token_outline_btn"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.PhonelinkSetup, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.notif_refresh_token_btn))
                }
            }

            HorizontalDivider()

            NotificationToggleRow(
                label = stringResource(R.string.notif_pref_messages),
                checked = preferences.messagesEnabled,
                enabled = !isSubmitting,
                testTag = "notif_pref_messages_switch",
                onCheckedChange = { checked ->
                    onUpdatePreferences(preferences.copy(messagesEnabled = checked))
                }
            )
            NotificationToggleRow(
                label = stringResource(R.string.notif_pref_cargo_opportunities),
                checked = preferences.cargoOpportunitiesEnabled,
                enabled = !isSubmitting,
                testTag = "notif_pref_cargo_switch",
                onCheckedChange = { checked ->
                    onUpdatePreferences(preferences.copy(cargoOpportunitiesEnabled = checked))
                }
            )
            NotificationToggleRow(
                label = stringResource(R.string.notif_pref_return_matches),
                checked = preferences.returnMatchesEnabled,
                enabled = !isSubmitting,
                testTag = "notif_pref_return_switch",
                onCheckedChange = { checked ->
                    onUpdatePreferences(preferences.copy(returnMatchesEnabled = checked))
                }
            )
            NotificationToggleRow(
                label = stringResource(R.string.notif_pref_bookings),
                checked = preferences.bookingsEnabled,
                enabled = !isSubmitting,
                testTag = "notif_pref_bookings_switch",
                onCheckedChange = { checked ->
                    onUpdatePreferences(preferences.copy(bookingsEnabled = checked))
                }
            )
            NotificationToggleRow(
                label = stringResource(R.string.notif_pref_shipments),
                checked = preferences.shipmentsEnabled,
                enabled = !isSubmitting,
                testTag = "notif_pref_shipments_switch",
                onCheckedChange = { checked ->
                    onUpdatePreferences(preferences.copy(shipmentsEnabled = checked))
                }
            )
            NotificationToggleRow(
                label = stringResource(R.string.notif_pref_financial),
                checked = preferences.financialUpdatesEnabled,
                enabled = !isSubmitting,
                testTag = "notif_pref_financial_switch",
                onCheckedChange = { checked ->
                    onUpdatePreferences(preferences.copy(financialUpdatesEnabled = checked))
                }
            )
            NotificationToggleRow(
                label = stringResource(R.string.notif_pref_reviews),
                checked = preferences.reviewsEnabled,
                enabled = !isSubmitting,
                testTag = "notif_pref_reviews_switch",
                onCheckedChange = { checked ->
                    onUpdatePreferences(preferences.copy(reviewsEnabled = checked))
                }
            )
            NotificationToggleRow(
                label = stringResource(R.string.notif_pref_system),
                checked = preferences.systemAnnouncementsEnabled,
                enabled = !isSubmitting,
                testTag = "notif_pref_system_switch",
                onCheckedChange = { checked ->
                    onUpdatePreferences(preferences.copy(systemAnnouncementsEnabled = checked))
                }
            )

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.notif_pref_security_policy_title),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.notif_pref_security_policy_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = true,
                        onCheckedChange = {},
                        enabled = false
                    )
                }
            }
        }
    }
}

@Composable
private fun NotificationToggleRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = Modifier.testTag(testTag)
        )
    }
}

private fun iconForCategory(category: NotificationCategory): ImageVector = when (category) {
    NotificationCategory.MESSAGE -> Icons.AutoMirrored.Rounded.Chat
    NotificationCategory.CARGO_OPPORTUNITY,
    NotificationCategory.RETURN_CARGO_MATCH,
    NotificationCategory.DRIVER_MATCH -> Icons.Rounded.AutoAwesome
    NotificationCategory.BOOKING_REQUEST,
    NotificationCategory.OFFER_UPDATE -> Icons.Rounded.LocalOffer
    NotificationCategory.TRIP_UPDATE,
    NotificationCategory.SHIPMENT_UPDATE,
    NotificationCategory.DELIVERY_COMPLETED -> Icons.Rounded.LocalShipping
    NotificationCategory.FINANCE_UPDATE -> Icons.Rounded.AccountBalanceWallet
    NotificationCategory.REVIEW_RECEIVED -> Icons.Rounded.RateReview
    NotificationCategory.VEHICLE_REVIEW,
    NotificationCategory.ACCOUNT_STATUS -> Icons.Rounded.Security
    NotificationCategory.COMPLAINT_UPDATE,
    NotificationCategory.SUPPORT_UPDATE -> Icons.Rounded.SupportAgent
    NotificationCategory.GENERAL -> Icons.Rounded.Notifications
}

@Composable
private fun localizedCategoryLabel(category: NotificationCategory): String = when (category) {
    NotificationCategory.CARGO_OPPORTUNITY -> stringResource(R.string.notif_cat_cargo_opportunity)
    NotificationCategory.RETURN_CARGO_MATCH -> stringResource(R.string.notif_cat_return_match)
    NotificationCategory.DRIVER_MATCH -> stringResource(R.string.notif_cat_driver_match)
    NotificationCategory.BOOKING_REQUEST -> stringResource(R.string.notif_cat_booking_request)
    NotificationCategory.OFFER_UPDATE -> stringResource(R.string.notif_cat_offer_update)
    NotificationCategory.TRIP_UPDATE,
    NotificationCategory.SHIPMENT_UPDATE -> stringResource(R.string.notif_cat_shipment_update)
    NotificationCategory.DELIVERY_COMPLETED -> stringResource(R.string.notif_cat_delivery_completed)
    NotificationCategory.MESSAGE -> stringResource(R.string.notif_cat_message)
    NotificationCategory.FINANCE_UPDATE -> stringResource(R.string.notif_cat_finance_update)
    NotificationCategory.REVIEW_RECEIVED -> stringResource(R.string.notif_cat_review_received)
    NotificationCategory.VEHICLE_REVIEW -> stringResource(R.string.notif_cat_vehicle_review)
    NotificationCategory.COMPLAINT_UPDATE -> stringResource(R.string.notif_cat_complaint_update)
    NotificationCategory.SUPPORT_UPDATE -> stringResource(R.string.notif_cat_support_update)
    NotificationCategory.ACCOUNT_STATUS -> stringResource(R.string.notif_cat_account_status)
    NotificationCategory.GENERAL -> stringResource(R.string.notif_cat_general)
}

private fun openNotificationSystemSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
    } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
    }
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}
