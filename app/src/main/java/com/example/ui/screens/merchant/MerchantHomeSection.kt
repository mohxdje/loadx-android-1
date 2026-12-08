package com.example.ui.screens.merchant

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AddBox
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.NotificationsActive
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
import com.example.core.model.CompanyVerificationStatus
import com.example.core.model.MerchantSection
import com.example.ui.screens.driver.DriverEmptyCard
import com.example.ui.screens.driver.DriverStatusBadge
import com.example.ui.screens.driver.DriverVerifiedChip
import com.example.ui.screens.driver.formatDzd
import com.example.ui.theme.LoadxAccentOrange
import com.example.ui.theme.LoadxVerifiedBlue

@Composable
fun MerchantHomeSection(
    session: AuthenticatedSession.StandardUser,
    uiState: MerchantDashboardUiState,
    onNavigateSection: (MerchantSection) -> Unit,
    onMarkNotificationRead: (String) -> Unit
) {
    val profile = session.profile
    val displayName = profile?.companyName?.takeIf { it.isNotBlank() }
        ?: profile?.fullName?.takeIf { it.isNotBlank() }
        ?: session.email
    val companyVerification = profile?.resolvedCompanyVerificationStatus()
        ?: CompanyVerificationStatus.UNSUBMITTED
    val (verifBg, verifFg) = companyVerification.badgeColors()
    val stats = uiState.spendingSummary

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("merchant_home_section"),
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
                                    .size(54.dp)
                                    .clip(CircleShape)
                            )
                        } else {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(54.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Business,
                                    contentDescription = stringResource(R.string.cd_profile_avatar),
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.merchant_welcome_format, displayName),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.merchant_home_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (session.emailVerified) {
                            DriverVerifiedChip()
                        }
                        DriverStatusBadge(
                            label = stringResource(R.string.merchant_role_badge),
                            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            contentColor = MaterialTheme.colorScheme.primary
                        )
                        DriverStatusBadge(
                            label = companyVerification.localizedLabel(),
                            containerColor = verifBg,
                            contentColor = verifFg
                        )
                    }

                    val activityText = profile?.businessActivity.orEmpty()
                    val addressText = profile?.businessAddress.orEmpty()
                    if (activityText.isNotBlank() || addressText.isNotBlank()) {
                        Text(
                            text = listOf(activityText, addressText)
                                .filter { it.isNotBlank() }
                                .joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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
                    onClick = { onNavigateSection(MerchantSection.CARGO) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("merchant_quick_new_cargo_btn"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.AddBox, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(stringResource(R.string.merchant_quick_new_cargo))
                }
                OutlinedButton(
                    onClick = { onNavigateSection(MerchantSection.DRIVERS) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("merchant_quick_find_drivers_btn"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(stringResource(R.string.merchant_quick_find_drivers))
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MerchantMetricTile(
                        title = stringResource(R.string.merchant_stat_published),
                        value = stats.publishedRequestsCount.toString(),
                        icon = Icons.Rounded.Inventory2,
                        accent = MaterialTheme.colorScheme.primary,
                        onClick = { onNavigateSection(MerchantSection.CARGO) },
                        modifier = Modifier.weight(1f)
                    )
                    MerchantMetricTile(
                        title = stringResource(R.string.merchant_stat_pending_offers),
                        value = stats.pendingOffersCount.toString(),
                        icon = Icons.Rounded.LocalOffer,
                        accent = LoadxAccentOrange,
                        onClick = { onNavigateSection(MerchantSection.OFFERS) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MerchantMetricTile(
                        title = stringResource(R.string.merchant_stat_active_shipments),
                        value = stats.activeShipmentsCount.toString(),
                        icon = Icons.Rounded.LocalShipping,
                        accent = LoadxVerifiedBlue,
                        onClick = { onNavigateSection(MerchantSection.SHIPMENTS) },
                        modifier = Modifier.weight(1f)
                    )
                    MerchantMetricTile(
                        title = stringResource(R.string.merchant_stat_completed_shipments),
                        value = stats.completedShipmentsCount.toString(),
                        icon = Icons.Rounded.CheckCircle,
                        accent = Color(0xFF10B981),
                        onClick = { onNavigateSection(MerchantSection.SHIPMENTS) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MerchantMetricTile(
                        title = stringResource(R.string.merchant_stat_cancelled_requests),
                        value = stats.cancelledRequestsCount.toString(),
                        icon = Icons.Rounded.Cancel,
                        accent = MaterialTheme.colorScheme.error,
                        onClick = { onNavigateSection(MerchantSection.CARGO) },
                        modifier = Modifier.weight(1f)
                    )
                    MerchantMetricTile(
                        title = stringResource(R.string.merchant_stat_monthly_spending),
                        value = formatDzd(stats.currentMonthSpendingDzd),
                        icon = Icons.Rounded.AccountBalanceWallet,
                        accent = MaterialTheme.colorScheme.primary,
                        onClick = { onNavigateSection(MerchantSection.FINANCE) },
                        modifier = Modifier.weight(1f)
                    )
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
            items(uiState.allNotifications.take(4), key = { "merch_notif_${it.id}" }) { notif ->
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
private fun MerchantMetricTile(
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
