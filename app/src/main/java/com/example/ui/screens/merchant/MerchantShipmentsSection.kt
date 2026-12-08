package com.example.ui.screens.merchant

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.GeoPointCoord
import com.example.core.model.Operation
import com.example.core.model.OperationStatus
import com.example.data.StreamResult
import com.example.ui.components.OperationRouteDetailsSection
import com.example.ui.screens.driver.DriverEmptyCard
import com.example.ui.screens.driver.DriverErrorCard
import com.example.ui.screens.driver.DriverLoadingCard
import com.example.ui.screens.driver.DriverStatusBadge
import com.example.ui.screens.driver.badgeColors
import com.example.ui.screens.driver.formatDzd
import com.example.ui.theme.LoadxAccentOrange

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MerchantShipmentsSection(
    currentMerchantUid: String,
    uiState: MerchantDashboardUiState,
    onConfirmCompletion: (Operation) -> Unit,
    onReportProblem: (Operation, String) -> Unit,
    onCancelAcceptedShipment: (Operation, String) -> Unit,
    onRateDriver: (Operation, Int, String) -> Unit,
    onContactDriver: (String, String, String, String) -> Unit
) {
    var selectedFilter by remember { mutableStateOf<OperationStatus?>(null) }
    var problemShipment by remember { mutableStateOf<Operation?>(null) }
    var cancelShipment by remember { mutableStateOf<Operation?>(null) }
    var ratingShipment by remember { mutableStateOf<Operation?>(null) }

    val driverProfilesByUid = remember(uiState.driverProfiles) {
        (uiState.driverProfiles as? StreamResult.Data)?.items.orEmpty().associateBy { it.resolvedUid() }
    }
    val cargoByAcceptedOffer = remember(uiState.cargoRequests) {
        uiState.cargoRequests
            .filter { it.acceptedOfferId.isNotBlank() }
            .associateBy { it.acceptedOfferId }
    }

    val reviewedOperationIds = remember(uiState.allReviewsList, currentMerchantUid) {
        uiState.allReviewsList
            .filter { it.authorUid == currentMerchantUid }
            .map { it.operationId }
            .toSet()
    }

    val filteredShipments = remember(uiState.shipments, selectedFilter) {
        if (selectedFilter == null) uiState.shipments
        else uiState.shipments.filter { it.resolvedStatus() == selectedFilter }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("merchant_shipments_section"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.merchant_shipments_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }

        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilterChip(
                    selected = selectedFilter == null,
                    onClick = { selectedFilter = null },
                    label = { Text(stringResource(R.string.merchant_shipments_filter_all)) }
                )
                listOf(
                    OperationStatus.ACCEPTED to R.string.merchant_shipments_filter_accepted,
                    OperationStatus.ACTIVE to R.string.merchant_shipments_filter_active,
                    OperationStatus.COMPLETED to R.string.merchant_shipments_filter_completed,
                    OperationStatus.CANCELLED to R.string.merchant_shipments_filter_cancelled
                ).forEach { (st, labelRes) ->
                    FilterChip(
                        selected = selectedFilter == st,
                        onClick = { selectedFilter = st },
                        label = { Text(stringResource(labelRes)) }
                    )
                }
            }
        }

        when (val result = uiState.merchantOperations) {
            StreamResult.Loading -> item { DriverLoadingCard() }
            is StreamResult.Error -> item { DriverErrorCard(result.message) }
            is StreamResult.Data -> {
                if (filteredShipments.isEmpty()) {
                    item { DriverEmptyCard(stringResource(R.string.merchant_shipments_empty)) }
                } else {
                    items(filteredShipments, key = { it.id }) { shipment ->
                        val status = shipment.resolvedStatus()
                        val (bg, fg) = status.badgeColors()
                        val alreadyRated = reviewedOperationIds.contains(shipment.id)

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
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = shipment.cargoTitle.ifBlank { "${shipment.originWilaya} -> ${shipment.destinationWilaya}" },
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${shipment.originWilaya} -> ${shipment.destinationWilaya} • ${shipment.driverName}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    DriverStatusBadge(label = status.firestoreValue, containerColor = bg, contentColor = fg)
                                }

                                Text(
                                    text = stringResource(R.string.driver_price_format, formatDzd(shipment.agreedCashAmountDzd)),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = LoadxAccentOrange
                                )

                                val driverProfile = driverProfilesByUid[shipment.driverUid]
                                val driverCoord = if (driverProfile?.hasSharedLocation() == true) {
                                    GeoPointCoord(driverProfile.currentLatitude!!, driverProfile.currentLongitude!!)
                                } else null
                                val linkedCargo = cargoByAcceptedOffer[shipment.acceptedOfferId]
                                val displayOp = if (shipment.hasExplicitCoordinates()) {
                                    shipment
                                } else {
                                    shipment.copy(
                                        pickupLatitude = linkedCargo?.pickupLatitude,
                                        pickupLongitude = linkedCargo?.pickupLongitude,
                                        destinationLatitude = linkedCargo?.destinationLatitude,
                                        destinationLongitude = linkedCargo?.destinationLongitude,
                                        estimatedDistanceKm = shipment.estimatedDistanceKm ?: linkedCargo?.estimatedDistanceKm,
                                        estimatedDurationMinutes = shipment.estimatedDurationMinutes ?: linkedCargo?.estimatedDurationMinutes,
                                        encodedPolyline = shipment.encodedPolyline.ifBlank { linkedCargo?.encodedPolyline.orEmpty() }
                                    )
                                }
                                OperationRouteDetailsSection(
                                    operation = displayOp,
                                    driverCoord = driverCoord,
                                    driverLocationLabel = driverProfile?.currentLocationLabel.orEmpty(),
                                    allowMapToggle = true,
                                    initiallyExpanded = false
                                )

                                if (status == OperationStatus.ACTIVE || status == OperationStatus.COMPLETED) {
                                    val hint = when {
                                        shipment.isDualConfirmed() -> stringResource(R.string.ops_dual_confirmed)
                                        shipment.counterpartyConfirmedCompletion -> stringResource(R.string.merchant_awaiting_driver_confirm)
                                        shipment.driverConfirmedCompletion -> stringResource(R.string.merchant_waiting_merchant_confirm)
                                        else -> ""
                                    }
                                    if (hint.isNotBlank()) {
                                        Text(
                                            text = hint,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (shipment.isDualConfirmed()) Color(0xFF047857) else LoadxAccentOrange
                                        )
                                    }
                                }

                                if (shipment.hasProblemReport && shipment.problemReportNote.isNotBlank()) {
                                    Text(
                                        text = "${stringResource(R.string.merchant_report_problem)}: ${shipment.problemReportNote}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (status in setOf(OperationStatus.ACTIVE, OperationStatus.COMPLETED) &&
                                        !shipment.counterpartyConfirmedCompletion
                                    ) {
                                        Button(
                                            onClick = { onConfirmCompletion(shipment) },
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.size(4.dp))
                                            Text(stringResource(R.string.merchant_confirm_delivery))
                                        }
                                    }
                                    if (status == OperationStatus.COMPLETED && shipment.isDualConfirmed()) {
                                        OutlinedButton(
                                            onClick = { if (!alreadyRated) ratingShipment = shipment },
                                            enabled = !alreadyRated,
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Rounded.Star, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.size(4.dp))
                                            Text(
                                                stringResource(
                                                    if (alreadyRated) R.string.merchant_already_rated else R.string.merchant_rate_driver
                                                )
                                            )
                                        }
                                    }
                                    if (status == OperationStatus.ACCEPTED) {
                                        OutlinedButton(
                                            onClick = { cancelShipment = shipment },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Rounded.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.size(4.dp))
                                            Text(stringResource(R.string.merchant_cancel_shipment))
                                        }
                                    }
                                    if (status in setOf(OperationStatus.ACCEPTED, OperationStatus.ACTIVE, OperationStatus.COMPLETED) &&
                                        !shipment.hasProblemReport
                                    ) {
                                        TextButton(
                                            onClick = { problemShipment = shipment },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Rounded.ReportProblem, contentDescription = stringResource(R.string.merchant_report_problem), tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                    if (shipment.driverUid.isNotBlank()) {
                                        OutlinedButton(
                                            onClick = {
                                                onContactDriver(
                                                    shipment.driverUid,
                                                    shipment.driverName,
                                                    shipment.id,
                                                    "${shipment.originWilaya} -> ${shipment.destinationWilaya}"
                                                )
                                            },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = stringResource(R.string.merchant_contact_driver), modifier = Modifier.size(18.dp))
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

    problemShipment?.let { ship ->
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { problemShipment = null },
            title = { Text(stringResource(R.string.merchant_report_problem)) },
            text = {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(stringResource(R.string.driver_problem_note_hint)) },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onReportProblem(ship, note)
                        problemShipment = null
                    },
                    enabled = note.trim().length >= 3,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.driver_send_message))
                }
            },
            dismissButton = {
                TextButton(onClick = { problemShipment = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.admin_action_cancel))
                }
            }
        )
    }

    cancelShipment?.let { ship ->
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { cancelShipment = null },
            title = { Text(stringResource(R.string.merchant_cancel_shipment)) },
            text = {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text(stringResource(R.string.driver_cancel_reason)) },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCancelAcceptedShipment(ship, reason)
                        cancelShipment = null
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.merchant_cancel_shipment))
                }
            },
            dismissButton = {
                TextButton(onClick = { cancelShipment = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.admin_action_cancel))
                }
            }
        )
    }

    ratingShipment?.let { ship ->
        var stars by remember { mutableIntStateOf(5) }
        var comment by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { ratingShipment = null },
            title = { Text("${stringResource(R.string.merchant_rate_driver)} • ${ship.driverName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        (1..5).forEach { value ->
                            IconButton(
                                onClick = { stars = value },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Star,
                                    contentDescription = "$value",
                                    tint = if (value <= stars) LoadxAccentOrange else MaterialTheme.colorScheme.outlineVariant
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = comment,
                        onValueChange = { comment = it },
                        label = { Text(stringResource(R.string.merchant_review_comment)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRateDriver(ship, stars, comment)
                        ratingShipment = null
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { ratingShipment = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.admin_action_cancel))
                }
            }
        )
    }
}
