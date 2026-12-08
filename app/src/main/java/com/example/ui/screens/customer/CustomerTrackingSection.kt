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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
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
import com.example.ui.screens.driver.DriverVerifiedChip
import com.example.ui.screens.driver.badgeColors
import com.example.ui.screens.driver.formatDateShort
import com.example.ui.screens.driver.formatDzd
import com.example.ui.screens.driver.formatTimestampShort
import com.example.ui.screens.driver.localizedLabel
import com.example.ui.theme.LoadxAccentOrange

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomerTrackingSection(
    currentCustomerUid: String,
    uiState: CustomerDashboardUiState,
    onConfirmCompletion: (Operation) -> Unit,
    onReportProblem: (Operation, String) -> Unit,
    onCancelAcceptedDelivery: (Operation, String) -> Unit,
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
    val vehiclesById = remember(uiState.approvedVehicles) {
        uiState.approvedVehiclesList.associateBy { it.id }
    }
    val requestsByAcceptedOffer = remember(uiState.transportRequests) {
        uiState.transportRequests
            .filter { it.acceptedOfferId.isNotBlank() }
            .associateBy { it.acceptedOfferId }
    }

    val reviewedOperationIds = remember(uiState.allReviewsList, currentCustomerUid) {
        uiState.allReviewsList
            .filter { it.authorUid == currentCustomerUid }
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
            .testTag("customer_tracking_section"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.customer_tracking_title),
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

        when (val result = uiState.customerOperations) {
            StreamResult.Loading -> item { DriverLoadingCard() }
            is StreamResult.Error -> item { DriverErrorCard(result.message) }
            is StreamResult.Data -> {
                if (filteredShipments.isEmpty()) {
                    item { DriverEmptyCard(stringResource(R.string.customer_tracking_empty)) }
                } else {
                    items(filteredShipments, key = { it.id }) { shipment ->
                        val status = shipment.resolvedStatus()
                        val (bg, fg) = status.badgeColors()
                        val alreadyRated = reviewedOperationIds.contains(shipment.id)
                        val driverProfile = driverProfilesByUid[shipment.driverUid]
                        val vehicle = vehiclesById[shipment.vehicleId]
                        val linkedReq = requestsByAcceptedOffer[shipment.acceptedOfferId]

                        val pickupCity = shipment.originCity.ifBlank { linkedReq?.originCity.orEmpty() }
                        val destCity = shipment.destinationCity.ifBlank { linkedReq?.destinationCity.orEmpty() }
                        val pickupAddr = shipment.pickupAddress.ifBlank { linkedReq?.pickupAddress.orEmpty() }
                        val deliveryAddr = shipment.deliveryAddress.ifBlank { linkedReq?.deliveryAddress.orEmpty() }
                        val scheduledMillis = shipment.preferredDateMillis
                            ?: shipment.departureDateMillis
                            ?: linkedReq?.preferredDateMillis
                        val deadlineMillis = shipment.deliveryDeadlineMillis ?: linkedReq?.deliveryDeadlineMillis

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
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (driverProfile != null && driverProfile.photoUrl.isNotBlank()) {
                                            AsyncImage(
                                                model = driverProfile.photoUrl,
                                                contentDescription = stringResource(R.string.cd_profile_avatar),
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(CircleShape)
                                            )
                                        } else {
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.primaryContainer,
                                                modifier = Modifier.size(40.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Person,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.padding(8.dp)
                                                )
                                            }
                                        }
                                        Column {
                                            Text(
                                                text = shipment.cargoTitle.ifBlank { "${shipment.originWilaya} -> ${shipment.destinationWilaya}" },
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = shipment.driverName.ifBlank { shipment.driverUid },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                if (driverProfile?.verified == true) {
                                                    DriverVerifiedChip()
                                                }
                                            }
                                        }
                                    }
                                    DriverStatusBadge(label = status.firestoreValue, containerColor = bg, contentColor = fg)
                                }

                                DeliveryStatusTimeline(status = status)

                                val originLabel = listOf(shipment.originWilaya, pickupCity, pickupAddr)
                                    .filter { it.isNotBlank() }.joinToString(", ")
                                val destLabel = listOf(shipment.destinationWilaya, destCity, deliveryAddr)
                                    .filter { it.isNotBlank() }.joinToString(", ")
                                Text(
                                    text = "$originLabel -> $destLabel",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                if (vehicle != null) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Rounded.LocalShipping, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                        Text(
                                            text = "${vehicle.brandModel} (${vehicle.resolvedCategory().localizedLabel()}) • ${vehicle.plateNumber}",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    if (vehicle.imageUrls.isNotEmpty()) {
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            items(vehicle.imageUrls.take(4)) { url ->
                                                AsyncImage(
                                                    model = url,
                                                    contentDescription = stringResource(R.string.customer_vehicle_photos),
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .size(64.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                )
                                            }
                                        }
                                    }
                                }

                                if (scheduledMillis != null || deadlineMillis != null) {
                                    Text(
                                        text = "${stringResource(R.string.customer_tracking_scheduled)}: ${formatDateShort(scheduledMillis)} • ${stringResource(R.string.customer_tracking_deadline)}: ${formatDateShort(deadlineMillis)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Text(
                                    text = stringResource(
                                        R.string.customer_tracking_last_update,
                                        formatTimestampShort(shipment.updatedAt ?: shipment.createdAt)
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                Text(
                                    text = stringResource(R.string.driver_price_format, formatDzd(shipment.agreedCashAmountDzd)),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = LoadxAccentOrange
                                )

                                val driverCoord = if (driverProfile?.hasSharedLocation() == true) {
                                    GeoPointCoord(driverProfile.currentLatitude!!, driverProfile.currentLongitude!!)
                                } else null
                                val displayOp = if (shipment.hasExplicitCoordinates()) {
                                    shipment
                                } else {
                                    shipment.copy(
                                        pickupLatitude = linkedReq?.pickupLatitude,
                                        pickupLongitude = linkedReq?.pickupLongitude,
                                        destinationLatitude = linkedReq?.destinationLatitude,
                                        destinationLongitude = linkedReq?.destinationLongitude,
                                        estimatedDistanceKm = shipment.estimatedDistanceKm ?: linkedReq?.estimatedDistanceKm,
                                        estimatedDurationMinutes = shipment.estimatedDurationMinutes ?: linkedReq?.estimatedDurationMinutes,
                                        encodedPolyline = shipment.encodedPolyline.ifBlank { linkedReq?.encodedPolyline.orEmpty() }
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
                                        shipment.driverConfirmedCompletion -> stringResource(R.string.customer_waiting_customer_confirm)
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

                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (status in setOf(OperationStatus.ACTIVE, OperationStatus.COMPLETED) &&
                                        !shipment.counterpartyConfirmedCompletion
                                    ) {
                                        Button(
                                            onClick = { onConfirmCompletion(shipment) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.size(4.dp))
                                            Text(stringResource(R.string.customer_confirm_delivery))
                                        }
                                    }
                                    if (status == OperationStatus.COMPLETED && shipment.isDualConfirmed()) {
                                        OutlinedButton(
                                            onClick = { if (!alreadyRated) ratingShipment = shipment },
                                            enabled = !alreadyRated,
                                            modifier = Modifier.heightIn(min = 48.dp)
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
                                            Text(stringResource(R.string.customer_cancel_delivery))
                                        }
                                    }
                                    if (status in setOf(OperationStatus.ACCEPTED, OperationStatus.ACTIVE, OperationStatus.COMPLETED) &&
                                        !shipment.hasProblemReport
                                    ) {
                                        TextButton(
                                            onClick = { problemShipment = shipment },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.ReportProblem,
                                                contentDescription = stringResource(R.string.merchant_report_problem),
                                                tint = MaterialTheme.colorScheme.error
                                            )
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
                                            Icon(
                                                Icons.Rounded.ChatBubbleOutline,
                                                contentDescription = stringResource(R.string.merchant_contact_driver),
                                                modifier = Modifier.size(18.dp)
                                            )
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
            title = { Text(stringResource(R.string.customer_cancel_delivery)) },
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
                        onCancelAcceptedDelivery(ship, reason)
                        cancelShipment = null
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.customer_cancel_delivery))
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

@Composable
private fun DeliveryStatusTimeline(status: OperationStatus) {
    if (status == OperationStatus.CANCELLED) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.Cancel, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                Text(
                    text = OperationStatus.CANCELLED.firestoreValue,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        return
    }

    val activeStep = when (status) {
        OperationStatus.COMPLETED -> 3
        OperationStatus.ACTIVE -> 2
        else -> 1
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        TimelineNode(
            label = stringResource(R.string.customer_tracking_step_accepted),
            reached = activeStep >= 1
        )
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = if (activeStep >= 2) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
        TimelineNode(
            label = stringResource(R.string.customer_tracking_step_active),
            reached = activeStep >= 2
        )
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = if (activeStep >= 3) Color(0xFF047857) else MaterialTheme.colorScheme.outlineVariant
        )
        TimelineNode(
            label = stringResource(R.string.customer_tracking_step_completed),
            reached = activeStep >= 3,
            completedColor = Color(0xFF047857)
        )
    }
}

@Composable
private fun TimelineNode(
    label: String,
    reached: Boolean,
    completedColor: Color? = null
) {
    val tint = when {
        completedColor != null && reached -> completedColor
        reached -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = if (reached) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonChecked,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (reached) FontWeight.Bold else FontWeight.Normal,
            color = if (reached) tint else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
