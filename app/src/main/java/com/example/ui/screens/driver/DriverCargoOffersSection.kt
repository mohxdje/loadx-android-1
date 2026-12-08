package com.example.ui.screens.driver

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.LocalShipping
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.CargoOffer
import com.example.core.model.CargoOpportunityItem
import com.example.core.model.OfferDirection
import com.example.core.model.OfferStatus
import com.example.core.model.Operation
import com.example.core.model.Vehicle
import com.example.data.StreamResult
import com.example.ui.components.OperationRouteDetailsSection
import com.example.ui.theme.LoadxAccentOrange

private enum class CargoSubTab { RETURN_MATCHES, ALL_AVAILABLE, OFFERS_AND_BOOKINGS }

@Composable
fun DriverCargoOffersSection(
    uiState: DriverDashboardUiState,
    onSubmitOffer: (cargo: Operation, vehicle: Vehicle, priceDzd: Double, isReturnMatch: Boolean, message: String) -> Unit,
    onWithdrawOffer: (offerId: String) -> Unit,
    onAcceptBooking: (CargoOffer) -> Unit,
    onRejectBooking: (CargoOffer) -> Unit,
    onMessageOwner: (ownerUid: String, ownerName: String, operationId: String, routeSummary: String) -> Unit
) {
    var selectedTab by remember { mutableStateOf(CargoSubTab.RETURN_MATCHES) }
    var offerDialogTarget by remember { mutableStateOf<CargoOpportunityItem?>(null) }

    val returnMatches = uiState.returnCargoMatches
    val normalCargo = uiState.normalCargoOpportunities
    val offers = uiState.allOffers

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("driver_cargo_section"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.driver_cargo_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedTab == CargoSubTab.RETURN_MATCHES,
                    onClick = { selectedTab = CargoSubTab.RETURN_MATCHES },
                    leadingIcon = { Icon(Icons.Rounded.Autorenew, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("${stringResource(R.string.driver_cargo_tab_return)} (${returnMatches.size})") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                FilterChip(
                    selected = selectedTab == CargoSubTab.ALL_AVAILABLE,
                    onClick = { selectedTab = CargoSubTab.ALL_AVAILABLE },
                    label = { Text("${stringResource(R.string.driver_cargo_tab_all)} (${normalCargo.size})") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                FilterChip(
                    selected = selectedTab == CargoSubTab.OFFERS_AND_BOOKINGS,
                    onClick = { selectedTab = CargoSubTab.OFFERS_AND_BOOKINGS },
                    label = { Text("${stringResource(R.string.driver_cargo_tab_offers)} (${offers.size})") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }

        when (selectedTab) {
            CargoSubTab.RETURN_MATCHES,
            CargoSubTab.ALL_AVAILABLE -> {
                when (val cargoStream = uiState.openCargoRequests) {
                    StreamResult.Loading -> item { DriverLoadingCard() }
                    is StreamResult.Error -> item { DriverErrorCard(cargoStream.message) }
                    is StreamResult.Data -> {
                        val list = if (selectedTab == CargoSubTab.RETURN_MATCHES) returnMatches else normalCargo
                        if (list.isEmpty()) {
                            item {
                                DriverEmptyCard(
                                    stringResource(
                                        if (selectedTab == CargoSubTab.RETURN_MATCHES) {
                                            R.string.driver_cargo_empty_return
                                        } else {
                                            R.string.driver_cargo_empty_all
                                        }
                                    )
                                )
                            }
                        } else {
                            items(list, key = { it.operation.id }) { item ->
                                CargoOpportunityCard(
                                    item = item,
                                    onOpenOfferDialog = { offerDialogTarget = item },
                                    onMessageOwner = {
                                        val op = item.operation
                                        onMessageOwner(
                                            op.counterpartyUid(),
                                            op.counterpartyName(),
                                            op.id,
                                            "${op.originWilaya} -> ${op.destinationWilaya}"
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }

            CargoSubTab.OFFERS_AND_BOOKINGS -> {
                when (val offersStream = uiState.cargoOffers) {
                    StreamResult.Loading -> item { DriverLoadingCard() }
                    is StreamResult.Error -> item { DriverErrorCard(offersStream.message) }
                    is StreamResult.Data -> {
                        if (offers.isEmpty()) {
                            item { DriverEmptyCard(stringResource(R.string.driver_offers_empty)) }
                        } else {
                            items(offers, key = { it.id }) { offer ->
                                OfferCard(
                                    offer = offer,
                                    onWithdraw = { onWithdrawOffer(offer.id) },
                                    onAcceptBooking = { onAcceptBooking(offer) },
                                    onRejectBooking = { onRejectBooking(offer) },
                                    onMessageOwner = {
                                        onMessageOwner(
                                            offer.ownerUid,
                                            offer.ownerName,
                                            offer.operationId,
                                            "${offer.originWilaya} -> ${offer.destinationWilaya}"
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    offerDialogTarget?.let { target ->
        if (target.compatibleVehicles.isNotEmpty()) {
            SubmitOfferDialog(
                item = target,
                onDismiss = { offerDialogTarget = null },
                onSubmit = { vehicle, price, msg ->
                    onSubmitOffer(target.operation, vehicle, price, target.isReturnMatch, msg)
                    offerDialogTarget = null
                }
            )
        }
    }
}

@Composable
private fun CargoOpportunityCard(
    item: CargoOpportunityItem,
    onOpenOfferDialog: () -> Unit,
    onMessageOwner: () -> Unit
) {
    val op = item.operation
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (item.isReturnMatch) Icons.Rounded.Autorenew else Icons.Rounded.LocalShipping,
                        contentDescription = null,
                        tint = if (item.isReturnMatch) Color(0xFF047857) else MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${op.originWilaya} -> ${op.destinationWilaya}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (item.isReturnMatch) {
                    DriverStatusBadge(
                        label = stringResource(R.string.driver_return_match_badge),
                        containerColor = Color(0xFF10B981).copy(alpha = 0.16f),
                        contentColor = Color(0xFF047857)
                    )
                } else {
                    DriverStatusBadge(
                        label = stringResource(R.string.driver_normal_cargo_badge),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (item.matchDetail != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF10B981).copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.35f))
                ) {
                    Text(
                        text = stringResource(
                            R.string.driver_matched_trip_format,
                            item.matchDetail.matchedTripRoute
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF047857),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            if (op.cargoDescription.isNotBlank()) {
                Text(op.cargoDescription, style = MaterialTheme.typography.bodyMedium)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (op.weightKg > 0.0) {
                    Text(
                        text = stringResource(R.string.driver_weight_format, formatDzd(op.weightKg)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (op.agreedCashAmountDzd > 0.0) {
                    Text(
                        text = stringResource(R.string.driver_price_format, formatDzd(op.agreedCashAmountDzd)),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = LoadxAccentOrange
                    )
                }
            }

            if (op.cargoLengthCm != null && op.cargoWidthCm != null && op.cargoHeightCm != null) {
                Text(
                    text = stringResource(
                        R.string.driver_dimensions_format,
                        op.cargoLengthCm.toInt().toString(),
                        op.cargoWidthCm.toInt().toString(),
                        op.cargoHeightCm.toInt().toString()
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OperationRouteDetailsSection(
                operation = op,
                allowMapToggle = true,
                initiallyExpanded = false
            )

            if (item.incompatibilityReason != null) {
                Text(
                    text = item.incompatibilityReason.localizedMessage(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                if (op.counterpartyUid().isNotBlank()) {
                    TextButton(
                        onClick = onMessageOwner,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.driver_message_owner))
                    }
                }
                Button(
                    onClick = onOpenOfferDialog,
                    enabled = item.canSubmitOffer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.LocalOffer, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.driver_submit_offer))
                }
            }
        }
    }
}

@Composable
private fun OfferCard(
    offer: CargoOffer,
    onWithdraw: () -> Unit,
    onAcceptBooking: () -> Unit,
    onRejectBooking: () -> Unit,
    onMessageOwner: () -> Unit
) {
    val (bg, fg) = offer.resolvedStatus().badgeColors()
    val isBookingRequest = offer.resolvedDirection() == OfferDirection.OWNER_BOOKING_REQUEST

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
                    text = "${offer.originWilaya} -> ${offer.destinationWilaya}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                DriverStatusBadge(
                    label = offer.resolvedStatus().name,
                    containerColor = bg,
                    contentColor = fg
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DriverStatusBadge(
                    label = stringResource(
                        if (isBookingRequest) R.string.driver_incoming_booking_badge else R.string.driver_outgoing_offer_badge
                    ),
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
                if (offer.isReturnMatch) {
                    DriverStatusBadge(
                        label = stringResource(R.string.driver_return_match_badge),
                        containerColor = Color(0xFF10B981).copy(alpha = 0.16f),
                        contentColor = Color(0xFF047857)
                    )
                }
            }

            if (offer.ownerName.isNotBlank()) {
                Text(offer.ownerName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (offer.vehicleSummary.isNotBlank()) {
                Text(offer.vehicleSummary, style = MaterialTheme.typography.bodySmall)
            }
            if (offer.message.isNotBlank()) {
                Text(offer.message, style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                text = stringResource(R.string.driver_price_format, formatDzd(offer.proposedPriceDzd)),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = LoadxAccentOrange
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                if (offer.ownerUid.isNotBlank()) {
                    TextButton(onClick = onMessageOwner, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.driver_message_owner))
                    }
                }
                if (offer.resolvedStatus() == OfferStatus.PENDING) {
                    if (isBookingRequest) {
                        TextButton(
                            onClick = onRejectBooking,
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.driver_reject_booking))
                        }
                        Button(
                            onClick = onAcceptBooking,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.driver_accept_booking))
                        }
                    } else {
                        OutlinedButton(
                            onClick = onWithdraw,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(stringResource(R.string.driver_withdraw_offer))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SubmitOfferDialog(
    item: CargoOpportunityItem,
    onDismiss: () -> Unit,
    onSubmit: (Vehicle, Double, String) -> Unit
) {
    val op = item.operation
    var selectedVehicle by remember {
        mutableStateOf(
            item.compatibleVehicles.firstOrNull { it.id == item.matchDetail?.matchedVehicleId }
                ?: item.compatibleVehicles.first()
        )
    }
    var vehicleMenuOpen by remember { mutableStateOf(false) }
    var priceText by remember {
        mutableStateOf(
            (op.agreedCashAmountDzd.takeIf { it > 0 } ?: 15000.0).toLong().toString()
        )
    }
    var message by remember { mutableStateOf("") }
    val priceDzd = priceText.toDoubleOrNull() ?: 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.driver_submit_offer)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("${op.originWilaya} -> ${op.destinationWilaya}", fontWeight = FontWeight.Bold)
                Box {
                    OutlinedButton(
                        onClick = { vehicleMenuOpen = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.driver_trip_select_vehicle),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text("${selectedVehicle.brandModel} (${selectedVehicle.plateNumber})")
                        }
                        Icon(Icons.Rounded.ArrowDropDown, contentDescription = null)
                    }
                    DropdownMenu(
                        expanded = vehicleMenuOpen,
                        onDismissRequest = { vehicleMenuOpen = false }
                    ) {
                        item.compatibleVehicles.forEach { vehicle ->
                            DropdownMenuItem(
                                text = { Text("${vehicle.brandModel} • ${vehicle.plateNumber} (${formatDzd(vehicle.resolvedAvailableCapacityKg())} kg)") },
                                onClick = {
                                    selectedVehicle = vehicle
                                    vehicleMenuOpen = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it.filter { ch -> ch.isDigit() }.take(8) },
                    label = { Text(stringResource(R.string.driver_offer_price_dzd)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    label = { Text(stringResource(R.string.driver_offer_message)) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(selectedVehicle, priceDzd, message) },
                enabled = priceDzd > 0.0,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.driver_submit_offer))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.admin_action_cancel))
            }
        }
    )
}
