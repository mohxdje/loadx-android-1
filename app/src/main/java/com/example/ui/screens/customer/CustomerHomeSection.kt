package com.example.ui.screens.customer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddBox
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.model.AuthenticatedSession
import com.example.core.model.CustomerSection
import com.example.ui.screens.driver.DriverEmptyCard
import com.example.ui.screens.driver.DriverStatusBadge
import com.example.ui.screens.driver.DriverVerifiedChip
import com.example.ui.screens.driver.badgeColors
import com.example.ui.screens.driver.formatDzd
import com.example.ui.screens.driver.formatTimestampShort
import com.example.ui.theme.LoadxAccentOrange
import com.example.ui.theme.LoadxVerifiedBlue

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomerHomeSection(
    session: AuthenticatedSession.StandardUser,
    uiState: CustomerDashboardUiState,
    onNavigateSection: (CustomerSection) -> Unit,
    onMarkNotificationRead: (String) -> Unit
) {
    val profile = session.profile
    val displayName = profile?.fullName?.takeIf { it.isNotBlank() } ?: session.email
    val stats = uiState.financeSummary
    val recentOps = uiState.allOperations.take(5)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("customer_home_section"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            ElevatedCard(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (profile != null && profile.photoUrl.isNotBlank()) {
                            AsyncImage(
                                model = profile.photoUrl,
                                contentDescription = stringResource(R.string.cd_profile_avatar),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                            )
                        } else {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(56.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Person,
                                    contentDescription = stringResource(R.string.cd_profile_avatar),
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.customer_welcome_format, displayName),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.customer_home_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (session.emailVerified) {
                            DriverVerifiedChip()
                        }
                        DriverStatusBadge(
                            label = stringResource(R.string.customer_role_badge),
                            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            contentColor = MaterialTheme.colorScheme.primary
                        )
                        profile?.phoneNumber?.takeIf { it.isNotBlank() }?.let { phone ->
                            DriverStatusBadge(
                                label = phone,
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { onNavigateSection(CustomerSection.REQUESTS) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("customer_quick_new_request_btn"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.AddBox, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(stringResource(R.string.customer_quick_new_request))
                }
                OutlinedButton(
                    onClick = { onNavigateSection(CustomerSection.DRIVERS) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("customer_quick_find_drivers_btn"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(stringResource(R.string.customer_quick_find_drivers))
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CustomerMetricTile(
                        title = stringResource(R.string.customer_stat_active_requests),
                        value = stats.activeRequestsCount.toString(),
                        icon = Icons.Rounded.Inventory2,
                        accent = MaterialTheme.colorScheme.primary,
                        onClick = { onNavigateSection(CustomerSection.REQUESTS) },
                        modifier = Modifier.weight(1f)
                    )
                    CustomerMetricTile(
                        title = stringResource(R.string.customer_stat_pending_offers),
                        value = stats.pendingOffersCount.toString(),
                        icon = Icons.Rounded.LocalOffer,
                        accent = LoadxAccentOrange,
                        onClick = { onNavigateSection(CustomerSection.OFFERS) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CustomerMetricTile(
                        title = stringResource(R.string.customer_stat_accepted),
                        value = stats.acceptedShipmentsCount.toString(),
                        icon = Icons.Rounded.Schedule,
                        accent = LoadxVerifiedBlue,
                        onClick = { onNavigateSection(CustomerSection.TRACKING) },
                        modifier = Modifier.weight(1f)
                    )
                    CustomerMetricTile(
                        title = stringResource(R.string.customer_stat_active_deliveries),
                        value = stats.activeShipmentsCount.toString(),
                        icon = Icons.Rounded.LocalShipping,
                        accent = LoadxAccentOrange,
                        onClick = { onNavigateSection(CustomerSection.TRACKING) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CustomerMetricTile(
                        title = stringResource(R.string.customer_stat_completed),
                        value = stats.completedDeliveriesCount.toString(),
                        icon = Icons.Rounded.CheckCircle,
                        accent = Color(0xFF10B981),
                        onClick = { onNavigateSection(CustomerSection.TRACKING) },
                        modifier = Modifier.weight(1f)
                    )
                    CustomerMetricTile(
                        title = stringResource(R.string.customer_stat_cancelled),
                        value = stats.cancelledRequestsCount.toString(),
                        icon = Icons.Rounded.Cancel,
                        accent = MaterialTheme.colorScheme.error,
                        onClick = { onNavigateSection(CustomerSection.REQUESTS) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item {
            Text(
                text = stringResource(R.string.customer_recent_activity),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (recentOps.isEmpty()) {
            item {
                DriverEmptyCard(stringResource(R.string.customer_recent_activity_empty))
            }
        } else {
            items(recentOps, key = { "cust_act_${it.id}" }) { op ->
                val status = op.resolvedStatus()
                val (bg, fg) = status.badgeColors()
                ElevatedCard(
                    onClick = {
                        onNavigateSection(
                            if (op.resolvedType().name == "SHIPMENT") CustomerSection.TRACKING
                            else CustomerSection.REQUESTS
                        )
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = op.cargoTitle.ifBlank { "${op.originWilaya} -> ${op.destinationWilaya}" },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${op.originWilaya} -> ${op.destinationWilaya} • ${formatTimestampShort(op.updatedAt ?: op.createdAt)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            DriverStatusBadge(
                                label = status.firestoreValue,
                                containerColor = bg,
                                contentColor = fg
                            )
                            Text(
                                text = stringResource(R.string.driver_price_format, formatDzd(op.agreedCashAmountDzd)),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = LoadxAccentOrange
                            )
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = stringResource(R.string.driver_recent_notifications),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (uiState.allNotifications.isEmpty()) {
            item {
                DriverEmptyCard(stringResource(R.string.driver_notifications_empty))
            }
        } else {
            items(uiState.allNotifications.take(4), key = { "cust_notif_${it.id}" }) { notif ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (notif.read) {
                        MaterialTheme.colorScheme.surface
                    } else {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                    },
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = if (notif.read) MaterialTheme.colorScheme.onSurfaceVariant else LoadxAccentOrange
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = notif.title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = notif.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!notif.read) {
                            TextButton(
                                onClick = { onMarkNotificationRead(notif.id) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(stringResource(R.string.driver_mark_read))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomerMetricTile(
    title: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = accent.copy(alpha = 0.14f),
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.padding(8.dp)
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
