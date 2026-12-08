package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.ChangeRequestStatus
import com.example.core.model.Vehicle
import com.example.core.model.VehicleChangeRequest
import com.example.core.model.VehicleStatus
import com.example.ui.theme.LocalLoadxColors

private sealed interface PendingVehicleAction {
    data class ReviewRequest(
        val request: VehicleChangeRequest,
        val approve: Boolean,
        val title: String
    ) : PendingVehicleAction

    data class UpdateVehicleStatus(
        val vehicle: Vehicle,
        val newStatus: VehicleStatus,
        val title: String
    ) : PendingVehicleAction
}

@Composable
fun AdminVehiclesSection(
    uiState: AdminDashboardUiState,
    onReviewChangeRequest: (VehicleChangeRequest, Boolean, String, String, String) -> Unit,
    onReviewVehicleStatus: (Vehicle, VehicleStatus, String, String, String) -> Unit
) {
    val loadxColors = LocalLoadxColors.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var pendingAction by remember { mutableStateOf<PendingVehicleAction?>(null) }

    if (pendingAction != null) {
        val action = pendingAction!!
        when (action) {
            is PendingVehicleAction.ReviewRequest -> {
                val notifTitle = action.title
                AdminReasonConfirmationDialog(
                    title = action.title,
                    subtitle = "${action.request.driverName} • ${action.request.requestedPlateNumber}",
                    confirmLabel = stringResource(R.string.admin_action_confirm),
                    confirmDestructive = !action.approve,
                    isRunning = uiState.isActionRunning,
                    onDismiss = { pendingAction = null },
                    onConfirm = { reason ->
                        onReviewChangeRequest(
                            action.request,
                            action.approve,
                            reason,
                            notifTitle,
                            "${action.request.requestedPlateNumber}: $reason"
                        )
                        pendingAction = null
                    }
                )
            }

            is PendingVehicleAction.UpdateVehicleStatus -> {
                val notifTitle = action.title
                AdminReasonConfirmationDialog(
                    title = action.title,
                    subtitle = "${action.vehicle.driverName} • ${action.vehicle.plateNumber}",
                    confirmLabel = stringResource(R.string.admin_action_confirm),
                    confirmDestructive = action.newStatus != VehicleStatus.APPROVED,
                    isRunning = uiState.isActionRunning,
                    onDismiss = { pendingAction = null },
                    onConfirm = { reason ->
                        onReviewVehicleStatus(
                            action.vehicle,
                            action.newStatus,
                            reason,
                            notifTitle,
                            "${action.vehicle.plateNumber}: $reason"
                        )
                        pendingAction = null
                    }
                )
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_vehicles_section"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text(stringResource(R.string.vehicles_tab_fleet)) }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text(stringResource(R.string.vehicles_tab_requests)) }
            )
        }

        if (selectedTab == 0) {
            AdminStreamStateContainer(stream = uiState.vehiclesStream) { vehicles ->
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    vehicles.forEach { vehicle ->
                        val status = vehicle.resolvedStatus()
                        val color = when (status) {
                            VehicleStatus.APPROVED -> loadxColors.success
                            VehicleStatus.PENDING -> loadxColors.accentOrange
                            VehicleStatus.REJECTED, VehicleStatus.SUSPENDED -> MaterialTheme.colorScheme.error
                        }
                        val statusLabel = when (status) {
                            VehicleStatus.PENDING -> stringResource(R.string.vehicle_status_pending)
                            VehicleStatus.APPROVED -> stringResource(R.string.vehicle_status_approved)
                            VehicleStatus.REJECTED -> stringResource(R.string.vehicle_status_rejected)
                            VehicleStatus.SUSPENDED -> stringResource(R.string.vehicle_status_suspended)
                        }
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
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
                                            imageVector = Icons.Rounded.DirectionsCar,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Column {
                                            Text(
                                                text = "${vehicle.brandModel} (${vehicle.vehicleType})",
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontWeight = FontWeight.Bold
                                                )
                                            )
                                            Text(
                                                text = vehicle.driverName.ifBlank { vehicle.driverUid },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    AdminStatusChip(label = statusLabel, color = color)
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    Text(
                                        text = stringResource(R.string.vehicle_plate_label, vehicle.plateNumber),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        text = stringResource(R.string.vehicle_capacity_label, vehicle.capacityKg),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }

                                AdminImageGalleryRow(
                                    imageUrls = vehicle.imageUrls,
                                    contentDescription = vehicle.brandModel
                                )

                                if (vehicle.rejectionReason.isNotBlank()) {
                                    Text(
                                        text = "${stringResource(R.string.admin_reason_label)}: ${vehicle.rejectionReason}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }

                                val approveLabel = stringResource(R.string.vehicle_approve)
                                val rejectLabel = stringResource(R.string.vehicle_reject)
                                val suspendLabel = stringResource(R.string.vehicle_suspend)

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (status != VehicleStatus.APPROVED) {
                                        Button(
                                            onClick = {
                                                pendingAction = PendingVehicleAction.UpdateVehicleStatus(
                                                    vehicle = vehicle,
                                                    newStatus = VehicleStatus.APPROVED,
                                                    title = approveLabel
                                                )
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Text(" $approveLabel")
                                        }
                                    }
                                    if (status == VehicleStatus.PENDING) {
                                        OutlinedButton(
                                            onClick = {
                                                pendingAction = PendingVehicleAction.UpdateVehicleStatus(
                                                    vehicle = vehicle,
                                                    newStatus = VehicleStatus.REJECTED,
                                                    title = rejectLabel
                                                )
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Text(" $rejectLabel")
                                        }
                                    } else if (status == VehicleStatus.APPROVED) {
                                        OutlinedButton(
                                            onClick = {
                                                pendingAction = PendingVehicleAction.UpdateVehicleStatus(
                                                    vehicle = vehicle,
                                                    newStatus = VehicleStatus.SUSPENDED,
                                                    title = suspendLabel
                                                )
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(suspendLabel)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            AdminStreamStateContainer(stream = uiState.vehicleChangeRequestsStream) { requests ->
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    requests.forEach { req ->
                        val status = req.resolvedStatus()
                        val color = when (status) {
                            ChangeRequestStatus.APPROVED -> loadxColors.success
                            ChangeRequestStatus.PENDING -> loadxColors.accentOrange
                            ChangeRequestStatus.REJECTED -> MaterialTheme.colorScheme.error
                        }
                        val statusLabel = when (status) {
                            ChangeRequestStatus.PENDING -> stringResource(R.string.vehicle_status_pending)
                            ChangeRequestStatus.APPROVED -> stringResource(R.string.vehicle_status_approved)
                            ChangeRequestStatus.REJECTED -> stringResource(R.string.vehicle_status_rejected)
                        }
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${req.requestedBrandModel} • ${req.requestedVehicleType}",
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontWeight = FontWeight.Bold
                                            )
                                        )
                                        Text(
                                            text = req.driverName.ifBlank { req.driverUid },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    AdminStatusChip(label = statusLabel, color = color)
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    Text(
                                        text = stringResource(R.string.vehicle_plate_label, req.requestedPlateNumber),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        text = stringResource(R.string.vehicle_capacity_label, req.requestedCapacityKg),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                if (req.changeSummary.isNotBlank()) {
                                    Text(
                                        text = req.changeSummary,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }

                                AdminImageGalleryRow(
                                    imageUrls = req.requestedImageUrls,
                                    contentDescription = req.requestedBrandModel
                                )

                                if (req.rejectionReason.isNotBlank()) {
                                    Text(
                                        text = "${stringResource(R.string.admin_reason_label)}: ${req.rejectionReason}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }

                                if (status == ChangeRequestStatus.PENDING) {
                                    val approveLabel = stringResource(R.string.vehicle_approve)
                                    val rejectLabel = stringResource(R.string.vehicle_reject)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                pendingAction = PendingVehicleAction.ReviewRequest(
                                                    request = req,
                                                    approve = true,
                                                    title = approveLabel
                                                )
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Text(" $approveLabel")
                                        }
                                        Button(
                                            onClick = {
                                                pendingAction = PendingVehicleAction.ReviewRequest(
                                                    request = req,
                                                    approve = false,
                                                    title = rejectLabel
                                                )
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.error,
                                                contentColor = MaterialTheme.colorScheme.onError
                                            ),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Text(" $rejectLabel")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
