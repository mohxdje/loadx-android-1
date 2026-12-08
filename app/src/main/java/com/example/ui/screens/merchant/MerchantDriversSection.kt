package com.example.ui.screens.merchant

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import com.example.core.model.AppLanguage
import com.example.core.model.DriverSearchFilter
import com.example.core.model.DriverSearchMatch
import com.example.core.model.Operation
import com.example.core.model.SmartMatchRouteType
import com.example.core.model.Vehicle
import com.example.core.model.VehicleCategory
import com.example.domain.SmartMatchingEngine
import com.example.ui.components.CompareCompatibleDriversDialog
import com.example.ui.components.MatchCriteriaBreakdownRow
import com.example.ui.components.SmartMatchScoreBadge
import com.example.ui.components.badgeColors
import com.example.ui.components.localizedLabel
import com.example.ui.components.localizedMessage
import com.example.ui.screens.driver.DriverEmptyCard
import com.example.ui.screens.driver.DriverStatusBadge
import com.example.ui.screens.driver.DriverVerifiedChip
import com.example.ui.screens.driver.WilayaDropdownField
import com.example.ui.screens.driver.formatDateShort
import com.example.ui.screens.driver.formatDzd
import com.example.ui.screens.driver.localizedLabel
import com.example.ui.theme.LoadxAccentOrange

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MerchantDriversSection(
    uiState: MerchantDashboardUiState,
    language: AppLanguage,
    onUpdateFilter: ((DriverSearchFilter) -> DriverSearchFilter) -> Unit,
    onResetFilter: () -> Unit,
    onSendBooking: (String, String, Vehicle, Operation, Double, Boolean, String) -> Unit,
    onContactDriver: (String, String, String, String) -> Unit
) {
    val filter = uiState.searchFilter
    val openCargos = uiState.openCargoRequests
    var cargoMenuExpanded by remember { mutableStateOf(false) }
    var bookingMatch by remember { mutableStateOf<DriverSearchMatch?>(null) }
    var reviewsDriver by remember { mutableStateOf<DriverSearchMatch?>(null) }
    var showCompareDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("merchant_drivers_section"),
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
                    text = stringResource(R.string.merchant_drivers_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (uiState.driverSearchMatches.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { showCompareDialog = true },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("merchant_compare_drivers_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.CompareArrows, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(stringResource(R.string.smart_match_compare_drivers_btn))
                    }
                }
            }
        }

        item {
            ElevatedCard(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val selectedCargo = openCargos.firstOrNull { it.id == filter.selectedCargoId }
                    Box {
                        OutlinedButton(
                            onClick = { cargoMenuExpanded = true },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text(
                                text = selectedCargo?.let {
                                    "${it.cargoTitle.ifBlank { it.originWilaya }} (${it.originWilaya} -> ${it.destinationWilaya})"
                                } ?: stringResource(R.string.merchant_filter_cargo_link)
                            )
                        }
                        DropdownMenu(
                            expanded = cargoMenuExpanded,
                            onDismissRequest = { cargoMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.merchant_filter_none)) },
                                onClick = {
                                    onUpdateFilter { it.copy(selectedCargoId = "") }
                                    cargoMenuExpanded = false
                                }
                            )
                            openCargos.forEach { cargo ->
                                DropdownMenuItem(
                                    text = { Text("${cargo.cargoTitle.ifBlank { cargo.cargoDescription }} • ${cargo.originWilaya} -> ${cargo.destinationWilaya}") },
                                    onClick = {
                                        onUpdateFilter { it.copy(selectedCargoId = cargo.id) }
                                        cargoMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WilayaDropdownField(
                            label = stringResource(R.string.merchant_filter_dep_wilaya),
                            selectedWilaya = filter.departureWilaya,
                            language = language,
                            onSelect = { w -> onUpdateFilter { it.copy(departureWilaya = w) } },
                            modifier = Modifier.weight(1f)
                        )
                        WilayaDropdownField(
                            label = stringResource(R.string.merchant_filter_dest_wilaya),
                            selectedWilaya = filter.destinationWilaya,
                            language = language,
                            onSelect = { w -> onUpdateFilter { it.copy(destinationWilaya = w) } },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = if (filter.minCapacityKg > 0) filter.minCapacityKg.toInt().toString() else "",
                        onValueChange = { raw ->
                            onUpdateFilter { it.copy(minCapacityKg = raw.toDoubleOrNull() ?: 0.0) }
                        },
                        label = { Text(stringResource(R.string.merchant_filter_min_cap)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilterChip(
                            selected = filter.availabilityOnly,
                            onClick = { onUpdateFilter { it.copy(availabilityOnly = !it.availabilityOnly) } },
                            label = { Text(stringResource(R.string.merchant_filter_avail_only)) }
                        )
                        FilterChip(
                            selected = filter.verifiedOnly,
                            onClick = { onUpdateFilter { it.copy(verifiedOnly = !it.verifiedOnly) } },
                            label = { Text(stringResource(R.string.merchant_filter_verified_only)) }
                        )
                        FilterChip(
                            selected = filter.minRating >= 4.0,
                            onClick = { onUpdateFilter { it.copy(minRating = if (it.minRating >= 4.0) 0.0 else 4.0) } },
                            label = { Text(stringResource(R.string.merchant_filter_min_rating_4)) }
                        )
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        VehicleCategory.entries.forEach { vCat ->
                            FilterChip(
                                selected = filter.vehicleCategory == vCat,
                                onClick = {
                                    onUpdateFilter {
                                        it.copy(vehicleCategory = if (it.vehicleCategory == vCat) null else vCat)
                                    }
                                },
                                label = { Text(vCat.localizedLabel()) }
                            )
                        }
                    }

                    TextButton(onClick = onResetFilter, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.merchant_filter_reset))
                    }
                }
            }
        }

        if (uiState.driverSearchMatches.isEmpty()) {
            item { DriverEmptyCard(stringResource(R.string.merchant_drivers_empty)) }
        } else {
            items(uiState.driverSearchMatches, key = { it.driverUid }) { match ->
                DriverMatchCard(
                    match = match,
                    onRequestBooking = { bookingMatch = match },
                    onViewReviews = { reviewsDriver = match },
                    onContact = {
                        onContactDriver(
                            match.driverUid,
                            match.driverName,
                            match.returnMatchDetail?.matchedTripId.orEmpty(),
                            match.returnMatchDetail?.matchedTripRoute.orEmpty()
                        )
                    }
                )
            }
        }
    }

    bookingMatch?.let { match ->
        SendBookingDialog(
            match = match,
            openCargos = openCargos,
            defaultCargoId = filter.selectedCargoId,
            onDismiss = { bookingMatch = null },
            onSend = { vehicle, cargo, price, message ->
                onSendBooking(
                    match.driverUid,
                    match.driverName,
                    vehicle,
                    cargo,
                    price,
                    match.isReturnMatch,
                    message
                )
                bookingMatch = null
            }
        )
    }

    reviewsDriver?.let { match ->
        val driverReviews = uiState.allReviewsList.filter { it.targetUid == match.driverUid }
        AlertDialog(
            onDismissRequest = { reviewsDriver = null },
            title = { Text("${match.driverName} • ★ ${String.format("%.1f", match.rating)}") },
            text = {
                if (driverReviews.isEmpty()) {
                    Text(stringResource(R.string.driver_reviews_empty))
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(driverReviews, key = { it.id }) { rev ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("${rev.authorName} • ${rev.rating}/5", fontWeight = FontWeight.Bold)
                                if (rev.comment.isNotBlank()) {
                                    Text(rev.comment, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { reviewsDriver = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.action_close))
                }
            }
        )
    }

    if (showCompareDialog) {
        CompareCompatibleDriversDialog(
            matches = uiState.driverSearchMatches,
            onDismiss = { showCompareDialog = false },
            onBookDriver = { selected ->
                showCompareDialog = false
                bookingMatch = selected
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DriverMatchCard(
    match: DriverSearchMatch,
    onRequestBooking: () -> Unit,
    onViewReviews: () -> Unit,
    onContact: () -> Unit
) {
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
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(match.driverName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (match.verified) {
                        DriverVerifiedChip()
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Icon(Icons.Rounded.Star, contentDescription = null, tint = LoadxAccentOrange, modifier = Modifier.size(16.dp))
                    Text("${String.format("%.1f", match.rating)} (${match.ratingsCount})", style = MaterialTheme.typography.labelMedium)
                }
            }

            val (routeBg, routeFg) = match.routeType.badgeColors()
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SmartMatchScoreBadge(
                    score = match.matchScore,
                    isCompatible = match.isCompatible
                )
                DriverStatusBadge(
                    label = match.routeType.localizedLabel(),
                    containerColor = routeBg,
                    contentColor = routeFg
                )
                DriverStatusBadge(
                    label = match.availabilityStatus.localizedLabel(),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.primary
                )
                if (match.isReturnMatch && match.routeType != SmartMatchRouteType.EXACT_RETURN) {
                    DriverStatusBadge(
                        label = stringResource(R.string.merchant_return_driver_badge),
                        containerColor = Color(0xFF10B981).copy(alpha = 0.16f),
                        contentColor = Color(0xFF047857)
                    )
                }
            }

            MatchCriteriaBreakdownRow(breakdown = match.scoreBreakdown)

            match.returnMatchDetail?.let { detail ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Autorenew, contentDescription = null, tint = Color(0xFF047857), modifier = Modifier.size(16.dp))
                    Text(detail.matchedTripRoute, style = MaterialTheme.typography.bodySmall, color = Color(0xFF047857), fontWeight = FontWeight.SemiBold)
                }
            }

            match.bestVehicle?.let { veh ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.LocalShipping, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    Text(
                        "${veh.brandModel} (${veh.resolvedCategory().localizedLabel()}) • ${
                            stringResource(
                                R.string.smart_match_capacity_rem_format,
                                formatDzd(veh.resolvedAvailableCapacityKg()),
                                formatDzd(veh.resolvedMaxCapacityKg())
                            )
                        }",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            match.activeTrips.firstOrNull()?.let { trip ->
                Text(
                    "${trip.originWilaya} -> ${trip.destinationWilaya} (${formatDateShort(trip.departureDateMillis)})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(onClick = onRequestBooking, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.merchant_send_booking_request))
                }
                OutlinedButton(onClick = onContact, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = stringResource(R.string.merchant_contact_driver), modifier = Modifier.size(18.dp))
                }
                TextButton(onClick = onViewReviews, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.merchant_view_driver_reviews))
                }
            }
        }
    }
}

@Composable
internal fun SendBookingDialog(
    match: DriverSearchMatch,
    openCargos: List<Operation>,
    defaultCargoId: String,
    onDismiss: () -> Unit,
    onSend: (Vehicle, Operation, Double, String) -> Unit
) {
    var selectedCargo by remember {
        mutableStateOf(openCargos.firstOrNull { it.id == defaultCargoId } ?: openCargos.firstOrNull())
    }
    var selectedVehicle by remember { mutableStateOf(match.bestVehicle) }
    var priceText by remember {
        mutableStateOf(selectedCargo?.agreedCashAmountDzd?.takeIf { it > 0 }?.toInt()?.toString().orEmpty())
    }
    var message by remember { mutableStateOf("") }
    var cargoMenu by remember { mutableStateOf(false) }

    val compatibilityEval = remember(selectedCargo, selectedVehicle, match.activeTrips, match.availabilityStatus) {
        val cargo = selectedCargo
        val veh = selectedVehicle
        if (cargo == null || veh == null) {
            null
        } else {
            SmartMatchingEngine.evaluateSingleCargoForDriver(
                cargo = cargo,
                activeTrips = match.activeTrips,
                driverVehicles = listOf(veh),
                driverAvailability = match.availabilityStatus
            )
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${stringResource(R.string.merchant_send_booking_request)} • ${match.driverName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (openCargos.isEmpty() || selectedVehicle == null) {
                    Text(stringResource(R.string.merchant_no_open_cargo_for_booking))
                } else {
                    Box {
                        OutlinedButton(onClick = { cargoMenu = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Text(selectedCargo?.let { "${it.cargoTitle.ifBlank { it.originWilaya }} (${formatDzd(it.agreedCashAmountDzd)})" } ?: stringResource(R.string.merchant_select_cargo_for_booking))
                        }
                        DropdownMenu(expanded = cargoMenu, onDismissRequest = { cargoMenu = false }) {
                            openCargos.forEach { cargo ->
                                DropdownMenuItem(
                                    text = { Text("${cargo.cargoTitle.ifBlank { cargo.cargoDescription }} (${cargo.originWilaya} -> ${cargo.destinationWilaya})") },
                                    onClick = {
                                        selectedCargo = cargo
                                        priceText = cargo.agreedCashAmountDzd.toInt().toString()
                                        cargoMenu = false
                                    }
                                )
                            }
                        }
                    }
                    compatibilityEval?.let { eval ->
                        if (eval.isCompatible) {
                            SmartMatchScoreBadge(score = eval.matchScore)
                        } else {
                            eval.incompatibilityReasons.firstOrNull()?.let { reason ->
                                Text(
                                    text = reason.localizedMessage(),
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it },
                        label = { Text(stringResource(R.string.driver_offer_price_dzd)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = message,
                        onValueChange = { message = it },
                        label = { Text(stringResource(R.string.driver_offer_message)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            val cargo = selectedCargo
            val veh = selectedVehicle
            val price = priceText.toDoubleOrNull() ?: 0.0
            val compatible = compatibilityEval?.isCompatible == true
            Button(
                onClick = {
                    if (cargo != null && veh != null && price > 0.0 && compatible) {
                        onSend(veh, cargo, price, message)
                    }
                },
                enabled = cargo != null && veh != null && price > 0.0 && compatible,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.driver_send_message))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.admin_action_cancel))
            }
        }
    )
}
