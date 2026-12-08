package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AssignmentLate
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.PendingActions
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material.icons.rounded.Wallet
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.AdminSection
import com.example.core.model.AuthenticatedSession
import com.example.core.model.ChangeRequestStatus
import com.example.core.model.ComplaintStatus
import com.example.core.model.SupportTicketStatus
import com.example.ui.theme.LoadxAccentOrange
import com.example.ui.theme.LoadxDarkPrimary
import com.example.ui.theme.LoadxLightPrimary
import com.example.ui.theme.LocalLoadxColors

private data class KpiSpec(
    val title: String,
    val value: String,
    val icon: ImageVector,
    val accent: Color
)

@Composable
fun AdminOverviewSection(
    admin: AuthenticatedSession.ExecutiveAdmin,
    uiState: AdminDashboardUiState,
    onNavigateSection: (AdminSection) -> Unit
) {
    val loadxColors = LocalLoadxColors.current
    val metrics = uiState.metrics

    val pendingVehicleReqs = uiState.vehicleChangeRequests.count {
        it.resolvedStatus() == ChangeRequestStatus.PENDING
    }
    val newComplaints = uiState.complaints.count {
        it.resolvedStatus() == ComplaintStatus.NEW
    }
    val openTickets = uiState.supportTickets.count {
        it.resolvedStatus() == SupportTicketStatus.OPEN
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_overview_section"),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Executive Welcome Hero Banner
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = loadxColors.brandNavy,
            shadowElevation = 4.dp
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                loadxColors.brandNavy,
                                loadxColors.brandNavyElevated,
                                LoadxLightPrimary.copy(alpha = 0.42f)
                            )
                        )
                    )
                    .padding(22.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = LoadxAccentOrange.copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, LoadxAccentOrange.copy(alpha = 0.7f))
                        ) {
                            Text(
                                text = admin.role.name,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = Color(0xFFFDBA74),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                        Text(
                            text = stringResource(R.string.app_slogan),
                            style = MaterialTheme.typography.labelLarge,
                            color = LoadxDarkPrimary
                        )
                    }

                    Text(
                        text = stringResource(R.string.exec_welcome_title, admin.fullName),
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White
                    )
                    Text(
                        text = stringResource(R.string.exec_welcome_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFCBD5E1)
                    )
                }
            }
        }

        // Urgent Review Queues
        Text(
            text = stringResource(R.string.exec_pending_queues_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PendingQueueRow(
                label = stringResource(R.string.exec_pending_vehicle_reqs),
                count = pendingVehicleReqs,
                icon = Icons.Rounded.DirectionsCar,
                accent = loadxColors.accentOrange,
                onClick = { onNavigateSection(AdminSection.VEHICLES) }
            )
            PendingQueueRow(
                label = stringResource(R.string.exec_pending_complaints),
                count = newComplaints,
                icon = Icons.Rounded.ReportProblem,
                accent = MaterialTheme.colorScheme.error,
                onClick = { onNavigateSection(AdminSection.COMPLAINTS) }
            )
            PendingQueueRow(
                label = stringResource(R.string.exec_pending_tickets),
                count = openTickets,
                icon = Icons.Rounded.SupportAgent,
                accent = MaterialTheme.colorScheme.primary,
                onClick = { onNavigateSection(AdminSection.SUPPORT) }
            )
        }

        // All 12 Live Platform Statistics from Real Firestore Data
        Text(
            text = stringResource(R.string.exec_live_stats_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground
        )

        val kpiList = listOf(
            KpiSpec(
                title = stringResource(R.string.kpi_total_users),
                value = metrics.totalUsers.toString(),
                icon = Icons.Rounded.Group,
                accent = MaterialTheme.colorScheme.primary
            ),
            KpiSpec(
                title = stringResource(R.string.kpi_total_drivers),
                value = metrics.totalDrivers.toString(),
                icon = Icons.Rounded.LocalShipping,
                accent = loadxColors.accentOrange
            ),
            KpiSpec(
                title = stringResource(R.string.kpi_total_merchants),
                value = metrics.totalMerchants.toString(),
                icon = Icons.Rounded.Storefront,
                accent = MaterialTheme.colorScheme.primary
            ),
            KpiSpec(
                title = stringResource(R.string.kpi_total_customers),
                value = metrics.totalCustomers.toString(),
                icon = Icons.Rounded.Person,
                accent = loadxColors.success
            ),
            KpiSpec(
                title = stringResource(R.string.kpi_total_vehicles),
                value = metrics.totalVehicles.toString(),
                icon = Icons.Rounded.DirectionsCar,
                accent = MaterialTheme.colorScheme.primary
            ),
            KpiSpec(
                title = stringResource(R.string.kpi_active_requests),
                value = metrics.activeTransportRequests.toString(),
                icon = Icons.Rounded.PendingActions,
                accent = loadxColors.accentOrange
            ),
            KpiSpec(
                title = stringResource(R.string.kpi_active_trips),
                value = metrics.activeTrips.toString(),
                icon = Icons.Rounded.Route,
                accent = MaterialTheme.colorScheme.primary
            ),
            KpiSpec(
                title = stringResource(R.string.kpi_completed_trips),
                value = metrics.completedTrips.toString(),
                icon = Icons.Rounded.CheckCircle,
                accent = loadxColors.success
            ),
            KpiSpec(
                title = stringResource(R.string.kpi_cancelled_ops),
                value = metrics.cancelledOperations.toString(),
                icon = Icons.Rounded.Cancel,
                accent = MaterialTheme.colorScheme.error
            ),
            KpiSpec(
                title = stringResource(R.string.kpi_total_commissions),
                value = stringResource(R.string.currency_dzd_format, metrics.totalPlatformCommissionsDzd),
                icon = Icons.Rounded.AccountBalanceWallet,
                accent = MaterialTheme.colorScheme.primary
            ),
            KpiSpec(
                title = stringResource(R.string.kpi_collected_commissions),
                value = stringResource(R.string.currency_dzd_format, metrics.collectedCommissionsDzd),
                icon = Icons.Rounded.Savings,
                accent = loadxColors.success
            ),
            KpiSpec(
                title = stringResource(R.string.kpi_outstanding_commissions),
                value = stringResource(R.string.currency_dzd_format, metrics.outstandingCommissionsDzd),
                icon = Icons.Rounded.Wallet,
                accent = loadxColors.accentOrange
            )
        )

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val columns = if (maxWidth >= 720.dp) 3 else 2
            val rows = kpiList.chunked(columns)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                rows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        rowItems.forEach { spec ->
                            AdminKpiCard(
                                title = spec.title,
                                value = spec.value,
                                icon = spec.icon,
                                accentColor = spec.accent,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(columns - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun PendingQueueRow(
    label: String,
    count: Int,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            AdminStatusChip(
                label = count.toString(),
                color = if (count > 0) accent else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
