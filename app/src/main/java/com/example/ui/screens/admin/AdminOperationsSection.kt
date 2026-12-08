package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.core.model.Operation
import com.example.core.model.OperationStatus
import com.example.core.model.OperationTypeCategory
import com.example.ui.components.OperationRouteDetailsSection
import com.example.ui.theme.LocalLoadxColors

@Composable
fun AdminOperationsSection(
    uiState: AdminDashboardUiState,
    onTabSelected: (Int) -> Unit,
    onInvestigateOperation: (Operation, String, OperationStatus?, String) -> Unit
) {
    val loadxColors = LocalLoadxColors.current
    var inspectedOperation by remember { mutableStateOf<Operation?>(null) }

    val tabLabels = listOf(
        stringResource(R.string.ops_tab_requests),
        stringResource(R.string.ops_tab_trips),
        stringResource(R.string.ops_tab_shipments),
        stringResource(R.string.ops_tab_active),
        stringResource(R.string.ops_tab_completed),
        stringResource(R.string.ops_tab_cancelled)
    )

    val filteredOperations = remember(uiState.operations, uiState.operationTabIndex) {
        uiState.operations.filter { op ->
            when (uiState.operationTabIndex) {
                0 -> op.resolvedType() == OperationTypeCategory.TRANSPORT_REQUEST &&
                    op.resolvedStatus() == OperationStatus.REQUESTED
                1 -> op.resolvedType() == OperationTypeCategory.PUBLISHED_TRIP &&
                    op.resolvedStatus() == OperationStatus.PUBLISHED
                2 -> op.resolvedType() == OperationTypeCategory.SHIPMENT &&
                    op.resolvedStatus() == OperationStatus.ACCEPTED
                3 -> op.resolvedStatus() == OperationStatus.ACTIVE
                4 -> op.resolvedStatus() == OperationStatus.COMPLETED
                5 -> op.resolvedStatus() == OperationStatus.CANCELLED
                else -> true
            }
        }
    }

    if (inspectedOperation != null) {
        val op = inspectedOperation!!
        OperationInvestigationDialog(
            operation = op,
            isActionRunning = uiState.isActionRunning,
            onDismiss = { inspectedOperation = null },
            onSaveInvestigation = { notes, newStatus, reason ->
                onInvestigateOperation(op, notes, newStatus, reason)
                inspectedOperation = null
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_operations_section"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            tabLabels.forEachIndexed { index, label ->
                FilterChip(
                    selected = uiState.operationTabIndex == index,
                    onClick = { onTabSelected(index) },
                    label = { Text(label) }
                )
            }
        }

        AdminStreamStateContainer(
            stream = uiState.operationsStream,
            filteredEmpty = filteredOperations.isEmpty()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                filteredOperations.forEach { op ->
                    val status = op.resolvedStatus()
                    val statusColor = when (status) {
                        OperationStatus.COMPLETED -> loadxColors.success
                        OperationStatus.CANCELLED -> MaterialTheme.colorScheme.error
                        OperationStatus.ACTIVE, OperationStatus.ACCEPTED -> MaterialTheme.colorScheme.primary
                        OperationStatus.REQUESTED, OperationStatus.PUBLISHED -> loadxColors.accentOrange
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ),
                        border = BorderStroke(
                            width = if (op.hasProblemReport) 1.5.dp else 1.dp,
                            color = if (op.hasProblemReport) {
                                MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        )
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
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Route,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "${op.originWilaya} → ${op.destinationWilaya}",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Bold
                                        )
                                    )
                                }
                                AdminStatusChip(label = status.firestoreValue, color = statusColor)
                            }

                            if (op.cargoDescription.isNotBlank()) {
                                Text(
                                    text = op.cargoDescription,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.currency_dzd_format, op.agreedCashAmountDzd),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                AdminStatusChip(
                                    label = if (op.isDualConfirmed()) {
                                        stringResource(R.string.ops_dual_confirmed)
                                    } else {
                                        stringResource(R.string.ops_awaiting_dual_confirm)
                                    },
                                    color = if (op.isDualConfirmed()) {
                                        loadxColors.success
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }

                            if (op.hasProblemReport) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ReportProblem,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "${stringResource(R.string.ops_problem_reported)}: ${op.problemReportNote}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = { inspectedOperation = op },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(stringResource(R.string.ops_investigate_button))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OperationInvestigationDialog(
    operation: Operation,
    isActionRunning: Boolean,
    onDismiss: () -> Unit,
    onSaveInvestigation: (String, OperationStatus?, String) -> Unit
) {
    var notes by remember(operation.id) { mutableStateOf(operation.adminInvestigationNotes) }
    var reason by remember { mutableStateOf("") }
    var cancelOp by remember { mutableStateOf(false) }
    var showError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${operation.originWilaya} → ${operation.destinationWilaya}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "${operation.type} • ${operation.status}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                val originLine = listOf(operation.originWilaya, operation.originCity, operation.pickupAddress)
                    .filter { it.isNotBlank() }
                    .joinToString(" • ")
                val destLine = listOf(operation.destinationWilaya, operation.destinationCity, operation.deliveryAddress)
                    .filter { it.isNotBlank() }
                    .joinToString(" • ")
                if (originLine.isNotBlank()) {
                    Text(
                        text = "${stringResource(R.string.loc_pickup_pin)}: $originLine",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (destLine.isNotBlank()) {
                    Text(
                        text = "${stringResource(R.string.loc_dest_pin)}: $destLine",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (operation.driverName.isNotBlank()) {
                    Text("Driver: ${operation.driverName}", style = MaterialTheme.typography.bodySmall)
                }
                if (operation.merchantName.isNotBlank()) {
                    Text("Merchant: ${operation.merchantName}", style = MaterialTheme.typography.bodySmall)
                }
                if (operation.customerName.isNotBlank()) {
                    Text("Customer: ${operation.customerName}", style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    text = "${stringResource(R.string.currency_dzd_format, operation.agreedCashAmountDzd)} • ${formatTimestamp(operation.createdAt)}",
                    style = MaterialTheme.typography.bodySmall
                )
                if (operation.problemReportNote.isNotBlank()) {
                    Text(
                        text = operation.problemReportNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                OperationRouteDetailsSection(
                    operation = operation,
                    allowMapToggle = true,
                    initiallyExpanded = false
                )
                HorizontalDivider()
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.ops_notes_label)) },
                    minLines = 2,
                    maxLines = 4,
                    enabled = !isActionRunning,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = {
                        reason = it
                        showError = false
                    },
                    label = { Text(stringResource(R.string.admin_reason_label)) },
                    isError = showError,
                    supportingText = if (showError) {
                        { Text(stringResource(R.string.admin_reason_error)) }
                    } else null,
                    enabled = !isActionRunning,
                    modifier = Modifier.fillMaxWidth()
                )
                if (operation.resolvedStatus() != OperationStatus.CANCELLED &&
                    operation.resolvedStatus() != OperationStatus.COMPLETED
                ) {
                    OutlinedButton(
                        onClick = { cancelOp = !cancelOp },
                        colors = if (cancelOp) {
                            ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        } else {
                            ButtonDefaults.outlinedButtonColors()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (cancelOp) {
                                "✓ ${stringResource(R.string.ops_cancel_operation)}"
                            } else {
                                stringResource(R.string.ops_cancel_operation)
                            }
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isActionRunning) {
                Text(stringResource(R.string.admin_action_cancel))
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (reason.trim().length < 3) {
                        showError = true
                    } else {
                        onSaveInvestigation(
                            notes,
                            if (cancelOp) OperationStatus.CANCELLED else null,
                            reason.trim()
                        )
                    }
                },
                enabled = !isActionRunning
            ) {
                Text(stringResource(R.string.admin_action_confirm))
            }
        }
    )
}
