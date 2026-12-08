package com.example.ui.screens.driver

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.Alignment
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.AlgerianWilayas
import com.example.core.model.AppLanguage
import com.example.core.model.LocationPointSelection
import com.example.core.model.Operation
import com.example.core.model.OperationStatus
import com.example.core.model.RouteCalculationResult
import com.example.core.model.Vehicle
import com.example.core.model.VehicleStatus
import com.example.data.StreamResult
import com.example.ui.components.OperationRouteDetailsSection
import com.example.ui.components.RouteSummaryCard
import com.example.ui.components.SearchableLocationField
import com.example.ui.theme.LoadxAccentOrange

private enum class TripSubTab { ACTIVE_TRIPS, SHIPMENTS, HISTORY }

data class DriverTripSavePayload(
    val editingTripId: String?,
    val vehicle: Vehicle,
    val originWilaya: String,
    val destinationWilaya: String,
    val departureDateMillis: Long,
    val returnDateMillis: Long?,
    val availableCapacityKg: Double,
    val notes: String,
    val status: OperationStatus,
    val originCity: String = "",
    val pickupAddress: String = "",
    val pickupLatitude: Double? = null,
    val pickupLongitude: Double? = null,
    val destinationCity: String = "",
    val deliveryAddress: String = "",
    val destinationLatitude: Double? = null,
    val destinationLongitude: Double? = null,
    val estimatedDistanceKm: Double? = null,
    val estimatedDurationMinutes: Int? = null,
    val encodedPolyline: String = ""
)

@Composable
fun DriverTripsSection(
    uiState: DriverDashboardUiState,
    language: AppLanguage,
    onComputeRoute: (Double?, Double?, Double?, Double?) -> Unit,
    onResetRoute: () -> Unit,
    onSaveTrip: (DriverTripSavePayload) -> Unit,
    onCancelTrip: (String, String) -> Unit,
    onAdvanceShipment: (Operation, OperationStatus, Boolean, String?) -> Unit,
    onMessageCounterparty: (Operation) -> Unit,
    onShowWarning: (String) -> Unit
) {
    var selectedTab by remember { mutableStateOf(TripSubTab.ACTIVE_TRIPS) }
    var showPublishDialog by remember { mutableStateOf(false) }
    var editingTrip by remember { mutableStateOf<Operation?>(null) }
    var detailTrip by remember { mutableStateOf<Operation?>(null) }
    var cancelTarget by remember { mutableStateOf<Operation?>(null) }
    var problemTarget by remember { mutableStateOf<Operation?>(null) }

    val availableVehicles = uiState.allVehicles.filter {
        it.resolvedStatus() != VehicleStatus.SUSPENDED && it.resolvedStatus() != VehicleStatus.REJECTED
    }
    val noVehicleWarning = stringResource(R.string.driver_no_vehicle_for_trip)

    val activeTrips = uiState.publishedTrips.filter {
        it.resolvedStatus() in setOf(OperationStatus.PUBLISHED, OperationStatus.ACTIVE)
    }
    val activeShipments = uiState.shipments.filter {
        it.resolvedStatus() in setOf(OperationStatus.ACCEPTED, OperationStatus.ACTIVE)
    }
    val completedHistory = uiState.allOperations.filter {
        it.resolvedStatus() in setOf(OperationStatus.COMPLETED, OperationStatus.CANCELLED)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("driver_trips_section"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.driver_trips_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Button(
                    onClick = {
                        if (availableVehicles.isEmpty()) {
                            onShowWarning(noVehicleWarning)
                        } else {
                            editingTrip = null
                            showPublishDialog = true
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("driver_publish_trip_btn")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.driver_publish_trip))
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedTab == TripSubTab.ACTIVE_TRIPS,
                    onClick = { selectedTab = TripSubTab.ACTIVE_TRIPS },
                    label = { Text("${stringResource(R.string.driver_tab_active_trips)} (${activeTrips.size})") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                FilterChip(
                    selected = selectedTab == TripSubTab.SHIPMENTS,
                    onClick = { selectedTab = TripSubTab.SHIPMENTS },
                    label = { Text("${stringResource(R.string.driver_tab_accepted_shipments)} (${activeShipments.size})") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                FilterChip(
                    selected = selectedTab == TripSubTab.HISTORY,
                    onClick = { selectedTab = TripSubTab.HISTORY },
                    label = { Text("${stringResource(R.string.driver_tab_completed_trips)} (${completedHistory.size})") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }

        when (val result = uiState.driverOperations) {
            StreamResult.Loading -> item { DriverLoadingCard() }
            is StreamResult.Error -> item { DriverErrorCard(result.message) }
            is StreamResult.Data -> {
                val itemsToShow = when (selectedTab) {
                    TripSubTab.ACTIVE_TRIPS -> activeTrips
                    TripSubTab.SHIPMENTS -> activeShipments
                    TripSubTab.HISTORY -> completedHistory
                }
                if (itemsToShow.isEmpty()) {
                    item { DriverEmptyCard(stringResource(R.string.driver_trips_empty)) }
                } else {
                    items(itemsToShow, key = { it.id }) { op ->
                        val (bg, fg) = op.resolvedStatus().badgeColors()
                        ElevatedCard(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${op.originWilaya} -> ${op.destinationWilaya}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    DriverStatusBadge(
                                        label = op.resolvedStatus().name,
                                        containerColor = bg,
                                        contentColor = fg
                                    )
                                }

                                if (op.vehiclePlate.isNotBlank()) {
                                    Text(
                                        text = "${op.vehiclePlate} • ${formatDzd(op.availableCapacityKg ?: 0.0)} kg",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (op.departureDateMillis != null) {
                                    Text(
                                        text = "${stringResource(R.string.driver_trip_departure_date)}: ${formatDateShort(op.departureDateMillis)}  •  ${stringResource(R.string.driver_trip_return_date)}: ${formatDateShort(op.returnDateMillis)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (op.cargoDescription.isNotBlank()) {
                                    Text(op.cargoDescription, style = MaterialTheme.typography.bodyMedium)
                                }
                                if (op.agreedCashAmountDzd > 0.0) {
                                    Text(
                                        text = stringResource(R.string.driver_price_format, formatDzd(op.agreedCashAmountDzd)),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = LoadxAccentOrange
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(
                                        onClick = { detailTrip = op },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Rounded.Info, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(R.string.driver_trip_details))
                                    }
                                    if (selectedTab == TripSubTab.ACTIVE_TRIPS) {
                                        TextButton(
                                            onClick = {
                                                editingTrip = op
                                                showPublishDialog = true
                                            },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(stringResource(R.string.driver_edit_trip))
                                        }
                                        TextButton(
                                            onClick = { cancelTarget = op },
                                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Rounded.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(stringResource(R.string.driver_cancel_trip))
                                        }
                                    } else if (selectedTab == TripSubTab.SHIPMENTS) {
                                        if (op.counterpartyUid().isNotBlank()) {
                                            TextButton(
                                                onClick = { onMessageCounterparty(op) },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(stringResource(R.string.driver_message_owner))
                                            }
                                        }
                                        if (op.resolvedStatus() == OperationStatus.ACCEPTED) {
                                            Button(
                                                onClick = { onAdvanceShipment(op, OperationStatus.ACTIVE, false, null) },
                                                modifier = Modifier.heightIn(min = 48.dp),
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(stringResource(R.string.driver_start_shipment))
                                            }
                                        } else if (op.resolvedStatus() == OperationStatus.ACTIVE) {
                                            Button(
                                                onClick = { onAdvanceShipment(op, OperationStatus.COMPLETED, true, null) },
                                                modifier = Modifier.heightIn(min = 48.dp),
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(stringResource(R.string.driver_confirm_delivery))
                                            }
                                        }
                                        TextButton(
                                            onClick = { problemTarget = op },
                                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Rounded.ReportProblem, contentDescription = null, modifier = Modifier.size(16.dp))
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

    if (showPublishDialog && availableVehicles.isNotEmpty()) {
        PublishTripDialog(
            initial = editingTrip,
            vehicles = availableVehicles,
            language = language,
            routeCalculation = uiState.routeCalculation,
            onComputeRoute = onComputeRoute,
            onDismiss = {
                onResetRoute()
                showPublishDialog = false
            },
            onSave = { payload ->
                onSaveTrip(payload)
                onResetRoute()
                showPublishDialog = false
            }
        )
    }

    detailTrip?.let { trip ->
        AlertDialog(
            onDismissRequest = { detailTrip = null },
            title = { Text("${trip.originWilaya} -> ${trip.destinationWilaya}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("${trip.type} • ${trip.status}", fontWeight = FontWeight.Bold)
                    if (trip.vehiclePlate.isNotBlank()) Text("${trip.vehicleCategory} • ${trip.vehiclePlate}")
                    if (trip.pickupAddress.isNotBlank()) {
                        Text("${stringResource(R.string.merchant_cargo_pickup_address)}: ${trip.pickupAddress}")
                    }
                    if (trip.deliveryAddress.isNotBlank()) {
                        Text("${stringResource(R.string.merchant_cargo_delivery_address)}: ${trip.deliveryAddress}")
                    }
                    if (trip.departureDateMillis != null) {
                        Text("${stringResource(R.string.driver_trip_departure_date)}: ${formatDateShort(trip.departureDateMillis)}")
                    }
                    if (trip.returnDateMillis != null) {
                        Text("${stringResource(R.string.driver_trip_return_date)}: ${formatDateShort(trip.returnDateMillis)}")
                    }
                    if (trip.availableCapacityKg != null) {
                        Text("${stringResource(R.string.driver_trip_capacity_kg)}: ${formatDzd(trip.availableCapacityKg)} kg")
                    }
                    if (trip.notes.isNotBlank()) Text(trip.notes)
                    if (trip.cargoDescription.isNotBlank()) Text(trip.cargoDescription)
                    if (trip.cancellationReason.isNotBlank()) {
                        Text(trip.cancellationReason, color = MaterialTheme.colorScheme.error)
                    }
                    OperationRouteDetailsSection(
                        operation = trip,
                        allowMapToggle = true,
                        initiallyExpanded = true
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { detailTrip = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.action_close))
                }
            },
            dismissButton = if (trip.counterpartyUid().isNotBlank()) {
                {
                    OutlinedButton(
                        onClick = {
                            onMessageCounterparty(trip)
                            detailTrip = null
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.driver_message_owner))
                    }
                }
            } else {
                null
            }
        )
    }

    cancelTarget?.let { target ->
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { cancelTarget = null },
            title = { Text(stringResource(R.string.driver_cancel_trip)) },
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
                        onCancelTrip(target.id, reason)
                        cancelTarget = null
                    },
                    enabled = reason.trim().length >= 3,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.driver_cancel_trip))
                }
            },
            dismissButton = {
                TextButton(onClick = { cancelTarget = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.admin_action_cancel))
                }
            }
        )
    }

    problemTarget?.let { target ->
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { problemTarget = null },
            title = { Text(stringResource(R.string.driver_report_problem)) },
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
                        onAdvanceShipment(target, target.resolvedStatus(), false, note)
                        problemTarget = null
                    },
                    enabled = note.trim().length >= 4,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.driver_report_problem))
                }
            },
            dismissButton = {
                TextButton(onClick = { problemTarget = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.admin_action_cancel))
                }
            }
        )
    }
}

@Composable
private fun PublishTripDialog(
    initial: Operation?,
    vehicles: List<Vehicle>,
    language: AppLanguage,
    routeCalculation: RouteCalculationResult,
    onComputeRoute: (Double?, Double?, Double?, Double?) -> Unit,
    onDismiss: () -> Unit,
    onSave: (DriverTripSavePayload) -> Unit
) {
    var selectedVehicle by remember {
        mutableStateOf(
            vehicles.firstOrNull { it.id == initial?.vehicleId } ?: vehicles.first()
        )
    }
    var vehicleMenuOpen by remember { mutableStateOf(false) }

    val initOriginWilaya = initial?.originWilaya?.ifBlank { "Algiers" } ?: "Algiers"
    val initDestWilaya = initial?.destinationWilaya?.ifBlank { "Oran" } ?: "Oran"
    val initOriginCoord = initial?.resolvedPickupCoord() ?: AlgerianWilayas.coordinatesFor(initOriginWilaya)
    val initDestCoord = initial?.resolvedDestinationCoord() ?: AlgerianWilayas.coordinatesFor(initDestWilaya)

    var originSelection by remember {
        mutableStateOf(
            LocationPointSelection(
                wilaya = initOriginWilaya,
                city = initial?.originCity.orEmpty(),
                address = initial?.pickupAddress.orEmpty(),
                latitude = initOriginCoord?.latitude,
                longitude = initOriginCoord?.longitude
            )
        )
    }
    var destSelection by remember {
        mutableStateOf(
            LocationPointSelection(
                wilaya = initDestWilaya,
                city = initial?.destinationCity.orEmpty(),
                address = initial?.deliveryAddress.orEmpty(),
                latitude = initDestCoord?.latitude,
                longitude = initDestCoord?.longitude
            )
        )
    }

    var departureMillis by remember { mutableLongStateOf(initial?.departureDateMillis ?: (System.currentTimeMillis() + MILLIS_PER_DAY)) }
    var returnMillis by remember { mutableLongStateOf(initial?.returnDateMillis ?: (System.currentTimeMillis() + 3 * MILLIS_PER_DAY)) }
    var capacityText by remember {
        mutableStateOf(
            (initial?.availableCapacityKg ?: selectedVehicle.resolvedAvailableCapacityKg()).toLong().toString()
        )
    }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }

    LaunchedEffect(
        originSelection.latitude,
        originSelection.longitude,
        destSelection.latitude,
        destSelection.longitude
    ) {
        if (originSelection.hasValidCoordinates && destSelection.hasValidCoordinates) {
            onComputeRoute(
                originSelection.latitude,
                originSelection.longitude,
                destSelection.latitude,
                destSelection.longitude
            )
        }
    }

    val capKg = capacityText.toDoubleOrNull() ?: 0.0
    val isValid = originSelection.wilaya.isNotBlank() &&
        destSelection.wilaya.isNotBlank() &&
        !originSelection.wilaya.equals(destSelection.wilaya, ignoreCase = true) &&
        returnMillis >= departureMillis &&
        capKg > 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (initial == null) R.string.driver_publish_trip else R.string.driver_edit_trip
                )
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box {
                    OutlinedButton(
                        onClick = { vehicleMenuOpen = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.driver_trip_select_vehicle),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text("${selectedVehicle.brandModel} (${selectedVehicle.plateNumber})", fontWeight = FontWeight.SemiBold)
                        }
                        Icon(Icons.Rounded.ArrowDropDown, contentDescription = null)
                    }
                    DropdownMenu(
                        expanded = vehicleMenuOpen,
                        onDismissRequest = { vehicleMenuOpen = false }
                    ) {
                        vehicles.forEach { vehicle ->
                            DropdownMenuItem(
                                text = { Text("${vehicle.brandModel} • ${vehicle.plateNumber} (${formatDzd(vehicle.resolvedAvailableCapacityKg())} kg)") },
                                onClick = {
                                    selectedVehicle = vehicle
                                    capacityText = vehicle.resolvedAvailableCapacityKg().toLong().toString()
                                    vehicleMenuOpen = false
                                }
                            )
                        }
                    }
                }

                SearchableLocationField(
                    label = stringResource(R.string.driver_trip_departure_city),
                    selection = originSelection,
                    language = language,
                    isPickup = true,
                    onSelectionChanged = { originSelection = it },
                    testTagPrefix = "driver_trip_origin"
                )
                SearchableLocationField(
                    label = stringResource(R.string.driver_trip_destination_city),
                    selection = destSelection,
                    language = language,
                    isPickup = false,
                    onSelectionChanged = { destSelection = it },
                    testTagPrefix = "driver_trip_dest"
                )

                RouteSummaryCard(
                    routeResult = routeCalculation,
                    pickupCoord = originSelection.asCoordOrNull(),
                    destinationCoord = destSelection.asCoordOrNull(),
                    onRetry = {
                        onComputeRoute(
                            originSelection.latitude,
                            originSelection.longitude,
                            destSelection.latitude,
                            destSelection.longitude
                        )
                    }
                )

                DateStepperField(
                    label = stringResource(R.string.driver_trip_departure_date),
                    dateMillis = departureMillis,
                    onChange = {
                        departureMillis = it
                        if (returnMillis < departureMillis) {
                            returnMillis = departureMillis + MILLIS_PER_DAY
                        }
                    }
                )
                DateStepperField(
                    label = stringResource(R.string.driver_trip_return_date),
                    dateMillis = returnMillis,
                    onChange = { returnMillis = it.coerceAtLeast(departureMillis) }
                )
                OutlinedTextField(
                    value = capacityText,
                    onValueChange = { capacityText = it.filter { ch -> ch.isDigit() }.take(6) },
                    label = { Text(stringResource(R.string.driver_trip_capacity_kg)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.driver_trip_notes)) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val computed = routeCalculation as? RouteCalculationResult.Success
                    onSave(
                        DriverTripSavePayload(
                            editingTripId = initial?.id,
                            vehicle = selectedVehicle,
                            originWilaya = originSelection.wilaya,
                            destinationWilaya = destSelection.wilaya,
                            departureDateMillis = departureMillis,
                            returnDateMillis = returnMillis,
                            availableCapacityKg = capKg,
                            notes = notes,
                            status = initial?.resolvedStatus() ?: OperationStatus.PUBLISHED,
                            originCity = originSelection.city,
                            pickupAddress = originSelection.address,
                            pickupLatitude = originSelection.latitude,
                            pickupLongitude = originSelection.longitude,
                            destinationCity = destSelection.city,
                            deliveryAddress = destSelection.address,
                            destinationLatitude = destSelection.latitude,
                            destinationLongitude = destSelection.longitude,
                            estimatedDistanceKm = computed?.distanceKm,
                            estimatedDurationMinutes = computed?.durationMinutes,
                            encodedPolyline = computed?.encodedPolyline.orEmpty()
                        )
                    )
                },
                enabled = isValid,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(if (initial == null) R.string.driver_publish_trip else R.string.driver_edit_trip))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.admin_action_cancel))
            }
        }
    )
}
