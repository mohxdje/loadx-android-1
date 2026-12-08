package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.FirebaseServiceKey
import com.example.core.model.ServiceStatus
import com.example.ui.theme.LocalLoadxColors

@Composable
fun AdminSystemHealthSection(
    uiState: AdminDashboardUiState,
    onRefreshHealth: () -> Unit
) {
    val loadxColors = LocalLoadxColors.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_system_health_section"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Button(
            onClick = onRefreshHealth,
            enabled = !uiState.isProbingHealth,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("health_refresh_button")
        ) {
            if (uiState.isProbingHealth) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            } else {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.health_refresh))
        }

        uiState.serviceHealthList.forEach { item ->
            val key = item.resolvedKey()
            val status = item.resolvedStatus()
            val serviceName = when (key) {
                FirebaseServiceKey.AUTH -> stringResource(R.string.health_service_auth)
                FirebaseServiceKey.FIRESTORE -> stringResource(R.string.health_service_firestore)
                FirebaseServiceKey.STORAGE -> stringResource(R.string.health_service_storage)
                FirebaseServiceKey.FCM -> stringResource(R.string.health_service_fcm)
            }
            val serviceIcon = when (key) {
                FirebaseServiceKey.AUTH -> Icons.Rounded.Security
                FirebaseServiceKey.FIRESTORE -> Icons.Rounded.CloudDone
                FirebaseServiceKey.STORAGE -> Icons.Rounded.Storage
                FirebaseServiceKey.FCM -> Icons.Rounded.NotificationsActive
            }
            val statusLabel = when (status) {
                ServiceStatus.OPERATIONAL -> stringResource(R.string.health_status_operational)
                ServiceStatus.DEGRADED -> stringResource(R.string.health_status_degraded)
                ServiceStatus.OUTAGE -> stringResource(R.string.health_status_outage)
                ServiceStatus.UNVERIFIED -> stringResource(R.string.health_status_unverified)
            }
            val statusColor = when (status) {
                ServiceStatus.OPERATIONAL -> loadxColors.success
                ServiceStatus.DEGRADED -> loadxColors.accentOrange
                ServiceStatus.OUTAGE -> MaterialTheme.colorScheme.error
                ServiceStatus.UNVERIFIED -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            val statusBadgeIcon = when (status) {
                ServiceStatus.OPERATIONAL -> Icons.Rounded.CloudDone
                ServiceStatus.DEGRADED -> Icons.Rounded.WarningAmber
                ServiceStatus.OUTAGE -> Icons.Rounded.ErrorOutline
                ServiceStatus.UNVERIFIED -> Icons.Rounded.HelpOutline
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("health_card_${key.firestoreValue}"),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = serviceIcon,
                                contentDescription = null,
                                tint = statusColor
                            )
                            Text(
                                text = serviceName,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = statusBadgeIcon,
                                contentDescription = null,
                                tint = statusColor,
                                modifier = Modifier.size(16.dp)
                            )
                            AdminStatusChip(label = statusLabel, color = statusColor)
                        }
                    }

                    item.latencyMs?.let { latency ->
                        Text(
                            text = stringResource(R.string.health_latency_format, latency),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (item.lastError.isNotBlank()) {
                        Text(
                            text = item.lastError,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (status == ServiceStatus.OUTAGE) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    if (item.diagnosticNote.isNotBlank()) {
                        Text(
                            text = item.diagnosticNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (item.checkedAt != null) {
                        Text(
                            text = formatTimestamp(item.checkedAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Text(
            text = stringResource(R.string.health_events_title),
            style = MaterialTheme.typography.titleMedium
        )
        AdminStreamStateContainer(stream = uiState.systemEventsStream) { events ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                events.forEach { ev ->
                    val evColor = when (ev.severity) {
                        "ERROR", "CRITICAL" -> MaterialTheme.colorScheme.error
                        "WARN", "WARNING" -> loadxColors.accentOrange
                        else -> MaterialTheme.colorScheme.primary
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = ev.serviceKey.ifBlank { "SYSTEM" },
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                )
                                AdminStatusChip(label = ev.severity, color = evColor)
                            }
                            Text(text = ev.message, style = MaterialTheme.typography.bodySmall)
                            if (ev.detail.isNotBlank()) {
                                Text(
                                    text = ev.detail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = formatTimestamp(ev.createdAt),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
