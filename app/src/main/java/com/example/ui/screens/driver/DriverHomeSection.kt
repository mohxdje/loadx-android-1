package com.example.ui.screens.driver

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AddRoad
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.R
import com.example.core.model.AuthenticatedSession
import com.example.core.model.CoordinateValidator
import com.example.core.model.DriverAvailabilityStatus
import com.example.core.model.DriverSection
import com.example.location.DeviceLocationResult
import com.example.ui.theme.LoadxAccentOrange
import com.example.ui.theme.LoadxVerifiedBlue
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DriverHomeSection(
    session: AuthenticatedSession.StandardUser,
    uiState: DriverDashboardUiState,
    onAvailabilitySelected: (DriverAvailabilityStatus) -> Unit,
    onRefreshGpsLocation: () -> Unit,
    onToggleLocationSharing: (Boolean) -> Unit,
    onNavigateSection: (DriverSection) -> Unit,
    onMarkNotificationRead: (String) -> Unit
) {
    val profile = session.profile
    val driverName = profile?.fullName?.takeIf { it.isNotBlank() } ?: session.email
    val currentAvailability = profile?.resolvedAvailabilityStatus() ?: DriverAvailabilityStatus.AVAILABLE

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("driver_home_section"),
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
                        if (!profile?.photoUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = profile?.photoUrl,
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
                                    imageVector = Icons.Rounded.LocalShipping,
                                    contentDescription = stringResource(R.string.cd_profile_avatar),
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.driver_welcome_format, driverName),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.driver_home_subtitle),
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
                            label = stringResource(R.string.driver_role_badge),
                            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            contentColor = MaterialTheme.colorScheme.primary
                        )
                    }

                    Text(
                        text = stringResource(R.string.driver_availability_title),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DriverAvailabilityStatus.entries.forEach { status ->
                            FilterChip(
                                selected = currentAvailability == status,
                                onClick = { onAvailabilitySelected(status) },
                                label = { Text(status.localizedLabel()) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("driver_avail_chip_${status.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        }

        item {
            DriverForegroundGpsCard(
                uiState = uiState,
                onRefreshGpsLocation = onRefreshGpsLocation,
                onToggleLocationSharing = onToggleLocationSharing
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { onNavigateSection(DriverSection.TRIPS) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("driver_quick_publish_trip_btn"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.AddRoad, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(stringResource(R.string.driver_quick_publish_trip))
                }
                OutlinedButton(
                    onClick = { onNavigateSection(DriverSection.SMART_MATCHES) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("driver_quick_smart_matches_btn"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(stringResource(R.string.driver_home_smart_matches_btn))
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DriverMetricTile(
                        title = stringResource(R.string.driver_stat_vehicles),
                        value = uiState.allVehicles.size.toString(),
                        icon = Icons.Rounded.DirectionsCar,
                        accent = MaterialTheme.colorScheme.primary,
                        onClick = { onNavigateSection(DriverSection.VEHICLES) },
                        modifier = Modifier.weight(1f)
                    )
                    DriverMetricTile(
                        title = stringResource(R.string.driver_stat_active_trips),
                        value = uiState.activeTripsAndShipments.size.toString(),
                        icon = Icons.Rounded.Route,
                        accent = LoadxAccentOrange,
                        onClick = { onNavigateSection(DriverSection.TRIPS) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DriverMetricTile(
                        title = stringResource(R.string.driver_stat_smart_matches),
                        value = uiState.compatibleSmartMatches.size.toString(),
                        icon = Icons.Rounded.AutoAwesome,
                        accent = Color(0xFF10B981),
                        onClick = { onNavigateSection(DriverSection.SMART_MATCHES) },
                        modifier = Modifier.weight(1f)
                    )
                    DriverMetricTile(
                        title = stringResource(R.string.driver_stat_open_cargo),
                        value = uiState.normalCargoOpportunities.size.toString(),
                        icon = Icons.Rounded.LocalShipping,
                        accent = LoadxVerifiedBlue,
                        onClick = { onNavigateSection(DriverSection.CARGO) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DriverMetricTile(
                        title = stringResource(R.string.driver_stat_completed_jobs),
                        value = uiState.earningsSummary.completedJobsCount.toString(),
                        icon = Icons.Rounded.CheckCircle,
                        accent = Color(0xFF10B981),
                        onClick = { onNavigateSection(DriverSection.FINANCE) },
                        modifier = Modifier.weight(1f)
                    )
                    DriverMetricTile(
                        title = stringResource(R.string.driver_stat_net_earnings),
                        value = formatDzd(uiState.earningsSummary.netDriverTakeHomeDzd),
                        icon = Icons.Rounded.AccountBalanceWallet,
                        accent = MaterialTheme.colorScheme.primary,
                        onClick = { onNavigateSection(DriverSection.FINANCE) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (uiState.returnCargoMatches.isNotEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.driver_return_matches_highlight),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            items(uiState.returnCargoMatches.take(3), key = { "home_match_${it.operation.id}" }) { match ->
                ElevatedCard(
                    onClick = { onNavigateSection(DriverSection.CARGO) },
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${match.operation.originWilaya} -> ${match.operation.destinationWilaya}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            DriverStatusBadge(
                                label = stringResource(R.string.driver_return_match_badge),
                                containerColor = Color(0xFF10B981).copy(alpha = 0.16f),
                                contentColor = Color(0xFF047857)
                            )
                        }
                        if (match.matchDetail != null) {
                            Text(
                                text = stringResource(
                                    R.string.driver_matched_trip_format,
                                    match.matchDetail.matchedTripRoute
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            text = stringResource(
                                R.string.driver_price_format,
                                formatDzd(match.operation.agreedCashAmountDzd)
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = LoadxAccentOrange
                        )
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
            items(uiState.allNotifications.take(4), key = { "home_notif_${it.id}" }) { notif ->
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
private fun DriverMetricTile(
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

@Composable
fun DriverForegroundGpsCard(
    uiState: DriverDashboardUiState,
    onRefreshGpsLocation: () -> Unit,
    onToggleLocationSharing: (Boolean) -> Unit
) {
    val context = LocalContext.current
    var permissionDeniedOnce by remember { mutableStateOf(false) }

    fun hasForegroundLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        return fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        permissionDeniedOnce = !granted
        if (granted) {
            onRefreshGpsLocation()
        }
    }

    fun requestOrRefresh() {
        if (hasForegroundLocationPermission()) {
            permissionDeniedOnce = false
            onRefreshGpsLocation()
        } else {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    ElevatedCard(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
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
                    imageVector = Icons.Rounded.MyLocation,
                    contentDescription = stringResource(R.string.driver_gps_card_title),
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(R.string.driver_gps_card_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.driver_gps_share_toggle),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = uiState.locationSharingEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled && !hasForegroundLocationPermission()) {
                            requestOrRefresh()
                        } else {
                            onToggleLocationSharing(enabled)
                        }
                    },
                    enabled = !uiState.isUpdatingLocation,
                    modifier = Modifier.testTag("driver_gps_share_switch")
                )
            }

            if (CoordinateValidator.isValidCoordinate(uiState.currentLatitude, uiState.currentLongitude)) {
                Text(
                    text = stringResource(
                        R.string.driver_gps_current_label_format,
                        uiState.currentLocationLabel.ifBlank { "Algeria" },
                        uiState.currentLatitude ?: 0.0,
                        uiState.currentLongitude ?: 0.0
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                if (!CoordinateValidator.isWithinAlgeriaBounds(uiState.currentLatitude, uiState.currentLongitude)) {
                    Text(
                        text = stringResource(R.string.driver_gps_outside_algeria),
                        style = MaterialTheme.typography.labelSmall,
                        color = LoadxAccentOrange
                    )
                }
            }

            uiState.locationUpdatedAtMillis?.let { millis ->
                val formatted = remember(millis) {
                    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(millis))
                }
                Text(
                    text = stringResource(R.string.driver_gps_last_updated_format, formatted),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (permissionDeniedOnce) {
                Text(
                    text = stringResource(R.string.driver_gps_permission_denied),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            when (val locRes = uiState.driverLocationResult) {
                DeviceLocationResult.PermissionMissing -> Text(
                    text = stringResource(R.string.driver_gps_permission_needed),
                    style = MaterialTheme.typography.bodySmall,
                    color = LoadxAccentOrange
                )
                DeviceLocationResult.GpsDisabled -> Text(
                    text = stringResource(R.string.driver_gps_disabled),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                is DeviceLocationResult.Failed -> Text(
                    text = locRes.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                else -> Unit
            }

            OutlinedButton(
                onClick = { requestOrRefresh() },
                enabled = !uiState.isUpdatingLocation,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("driver_gps_refresh_btn")
            ) {
                if (uiState.isUpdatingLocation) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.size(8.dp))
                } else {
                    Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                }
                Text(stringResource(R.string.driver_gps_update_btn))
            }
        }
    }
}
