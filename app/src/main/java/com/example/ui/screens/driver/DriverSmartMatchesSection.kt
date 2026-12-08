package com.example.ui.screens.driver

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import com.example.core.model.AlgerianWilayas
import com.example.core.model.AppLanguage
import com.example.core.model.CargoCategory
import com.example.core.model.DriverSmartMatchFilter
import com.example.core.model.Operation
import com.example.core.model.SmartCargoMatch
import com.example.core.model.SmartMatchRouteType
import com.example.core.model.Vehicle
import com.example.data.StreamResult
import com.example.ui.components.MatchCriteriaBreakdownRow
import com.example.ui.components.OperationRouteDetailsSection
import com.example.ui.components.SearchableWilayaPickerDialog
import com.example.ui.components.SmartMatchScoreBadge
import com.example.ui.components.badgeColors
import com.example.ui.components.localizedLabel
import com.example.ui.components.localizedMessage
import com.example.ui.theme.LoadxAccentOrange

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DriverSmartMatchesSection(
    uiState: DriverDashboardUiState,
    language: AppLanguage,
    onUpdateFilter: (DriverSmartMatchFilter) -> Unit,
    onToggleSaveMatch: (SmartCargoMatch, Boolean) -> Unit,
    onDirectAccept: (SmartCargoMatch, Vehicle) -> Unit,
    onSubmitOffer: (cargo: Operation, vehicle: Vehicle, priceDzd: Double, isReturnMatch: Boolean, message: String) -> Unit,
    onMessageOwner: (ownerUid: String, ownerName: String, operationId: String, routeSummary: String) -> Unit
) {
    val filter = uiState.smartMatchFilter
    var showWilayaPicker by remember { mutableStateOf(false) }
    var offerDialogTarget by remember { mutableStateOf<SmartCargoMatch?>(null) }
    var directAcceptTarget by remember { mutableStateOf<SmartCargoMatch?>(null) }

    val filteredMatches = remember(uiState.smartMatches, filter) {
        uiState.smartMatches.filter { match ->
            if (filter.compatibleOnly && !match.isCompatible) return@filter false
            if (filter.savedOnly && !match.isSaved) return@filter false
            if (filter.routeType != null && match.routeType != filter.routeType) return@filter false
            if (match.matchScore < filter.minScore) return@filter false
            if (filter.cargoCategory != null &&
                CargoCategory.fromFirestore(match.operation.cargoCategory) != filter.cargoCategory
            ) {
                return@filter false
            }
            if (filter.wilayaQuery.isNotBlank()) {
                val target = AlgerianWilayas.normalize(filter.wilayaQuery)
                val originMatch = AlgerianWilayas.normalize(match.operation.originWilaya).equals(target, ignoreCase = true)
                val destMatch = AlgerianWilayas.normalize(match.operation.destinationWilaya).equals(target, ignoreCase = true)
                if (!originMatch && !destMatch) return@filter false
            }
            true
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("driver_smart_matches_section"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ElevatedCard(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = stringResource(R.string.smart_match_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = stringResource(R.string.smart_match_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = filter.routeType == null && !filter.savedOnly,
                        onClick = { onUpdateFilter(filter.copy(routeType = null, savedOnly = false)) },
                        label = { Text(stringResource(R.string.smart_match_filter_all)) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
                item {
                    FilterChip(
                        selected = filter.routeType == SmartMatchRouteType.EXACT_RETURN,
                        onClick = {
                            onUpdateFilter(
                                filter.copy(
                                    routeType = if (filter.routeType == SmartMatchRouteType.EXACT_RETURN) null else SmartMatchRouteType.EXACT_RETURN
                                )
                            )
                        },
                        label = { Text(stringResource(R.string.smart_match_route_exact_return)) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
                item {
                    FilterChip(
                        selected = filter.routeType == SmartMatchRouteType.PARTIAL_ROUTE,
                        onClick = {
                            onUpdateFilter(
                                filter.copy(
                                    routeType = if (filter.routeType == SmartMatchRouteType.PARTIAL_ROUTE) null else SmartMatchRouteType.PARTIAL_ROUTE
                                )
                            )
                        },
                        label = { Text(stringResource(R.string.smart_match_route_partial)) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
                item {
                    FilterChip(
                        selected = filter.routeType == SmartMatchRouteType.EXACT_DIRECT,
                        onClick = {
                            onUpdateFilter(
                                filter.copy(
                                    routeType = if (filter.routeType == SmartMatchRouteType.EXACT_DIRECT) null else SmartMatchRouteType.EXACT_DIRECT
                                )
                            )
                        },
                        label = { Text(stringResource(R.string.smart_match_route_exact_direct)) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
                item {
                    FilterChip(
                        selected = filter.savedOnly,
                        onClick = { onUpdateFilter(filter.copy(savedOnly = !filter.savedOnly)) },
                        leadingIcon = { Icon(Icons.Rounded.Bookmark, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("${stringResource(R.string.smart_match_filter_saved)} (${uiState.savedMatchIds.size})") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
        }

        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = filter.minScore >= 70,
                    onClick = {
                        onUpdateFilter(filter.copy(minScore = if (filter.minScore >= 70) 0 else 70))
                    },
                    label = { Text(stringResource(R.string.smart_match_filter_min_score_format, 70)) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                FilterChip(
                    selected = filter.compatibleOnly,
                    onClick = { onUpdateFilter(filter.copy(compatibleOnly = !filter.compatibleOnly)) },
                    label = { Text(stringResource(R.string.smart_match_filter_compatible_only)) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                OutlinedButton(
                    onClick = { showWilayaPicker = true },
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        if (filter.wilayaQuery.isBlank()) {
                            stringResource(R.string.smart_match_filter_wilaya)
                        } else {
                            filter.wilayaQuery
                        }
                    )
                }
                if (filter.wilayaQuery.isNotBlank() || filter.cargoCategory != null || filter.minScore > 0 || filter.routeType != null || filter.savedOnly) {
                    TextButton(
                        onClick = { onUpdateFilter(DriverSmartMatchFilter()) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.merchant_filter_reset))
                    }
                }
            }
        }

        when (val cargoStream = uiState.openCargoRequests) {
            StreamResult.Loading -> item { DriverLoadingCard() }
            is StreamResult.Error -> item { DriverErrorCard(cargoStream.message) }
            is StreamResult.Data -> {
                if (filteredMatches.isEmpty()) {
                    item { DriverEmptyCard(stringResource(R.string.smart_match_empty)) }
                } else {
                    items(filteredMatches, key = { "smart_${it.operation.id}" }) { match ->
                        SmartCargoMatchCard(
                            match = match,
                            isSubmitting = uiState.isSubmitting,
                            onToggleSave = { onToggleSaveMatch(match, !match.isSaved) },
                            onViewAndOffer = { offerDialogTarget = match },
                            onDirectAccept = { directAcceptTarget = match },
                            onMessageOwner = {
                                val op = match.operation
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

    if (showWilayaPicker) {
        SearchableWilayaPickerDialog(
            title = stringResource(R.string.smart_match_filter_wilaya),
            selectedWilayaName = filter.wilayaQuery,
            language = language,
            onDismiss = { showWilayaPicker = false },
            onSelect = { wilaya ->
                onUpdateFilter(filter.copy(wilayaQuery = wilaya.englishName))
                showWilayaPicker = false
            }
        )
    }

    offerDialogTarget?.let { match ->
        SmartMatchOfferDialog(
            match = match,
            onDismiss = { offerDialogTarget = null },
            onSubmit = { vehicle, price, msg ->
                onSubmitOffer(
                    match.operation,
                    vehicle,
                    price,
                    match.isReturnMatch,
                    msg
                )
                offerDialogTarget = null
            }
        )
    }

    directAcceptTarget?.let { match ->
        val recVehicle = match.recommendedVehicle
        if (recVehicle != null) {
            AlertDialog(
                onDismissRequest = { directAcceptTarget = null },
                title = { Text(stringResource(R.string.smart_match_accept_confirm_title)) },
                text = {
                    Text(
                        stringResource(
                            R.string.smart_match_accept_confirm_msg,
                            match.operation.cargoTitle.ifBlank { "${match.operation.originWilaya} -> ${match.operation.destinationWilaya}" },
                            formatDzd(match.operation.agreedCashAmountDzd),
                            "${recVehicle.brandModel} (${recVehicle.plateNumber})"
                        )
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onDirectAccept(match, recVehicle)
                            directAcceptTarget = null
                        },
                        enabled = !uiState.isSubmitting,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("confirm_direct_accept_btn")
                    ) {
                        Text(stringResource(R.string.smart_match_accept_direct_btn))
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { directAcceptTarget = null },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.admin_action_cancel))
                    }
                }
            )
        }
    }
}

@Composable
private fun SmartCargoMatchCard(
    match: SmartCargoMatch,
    isSubmitting: Boolean,
    onToggleSave: () -> Unit,
    onViewAndOffer: () -> Unit,
    onDirectAccept: () -> Unit,
    onMessageOwner: () -> Unit
) {
    var detailsExpanded by remember { mutableStateOf(false) }
    val op = match.operation
    val (routeBg, routeFg) = match.routeType.badgeColors()

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("smart_match_card_${op.id}"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${op.originWilaya} -> ${op.destinationWilaya}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (op.cargoTitle.isNotBlank()) {
                        Text(
                            text = op.cargoTitle,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                IconButton(
                    onClick = onToggleSave,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("smart_match_save_${op.id}")
                ) {
                    Icon(
                        imageVector = if (match.isSaved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = stringResource(
                            if (match.isSaved) R.string.smart_match_saved_btn else R.string.smart_match_save_btn
                        ),
                        tint = if (match.isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SmartMatchScoreBadge(score = match.matchScore, isCompatible = match.isCompatible)
                DriverStatusBadge(
                    label = match.routeType.localizedLabel(),
                    containerColor = routeBg,
                    contentColor = routeFg
                )
            }

            match.matchedTrip?.let { trip ->
                Text(
                    text = stringResource(
                        R.string.smart_match_matched_trip_format,
                        "${trip.originWilaya} -> ${trip.destinationWilaya}"
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF047857),
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (op.cargoDescription.isNotBlank()) {
                Text(
                    text = op.cargoDescription,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${op.weightKg.toLong()} kg • ${op.counterpartyName()}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = op.estimatedDistanceKm?.takeIf { it > 0.0 }?.let {
                        stringResource(R.string.route_distance_km_format, it)
                    } ?: stringResource(R.string.smart_match_distance_unavailable),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.smart_match_offered_price_format, formatDzd(op.agreedCashAmountDzd)),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = LoadxAccentOrange
                )
                Text(
                    text = stringResource(R.string.smart_match_request_date_format, formatDateShort(op.preferredDateMillis)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            match.recommendedVehicle?.let { veh ->
                Text(
                    text = stringResource(R.string.smart_match_recommended_vehicle_format, veh.brandModel, veh.plateNumber),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (match.isCompatible) {
                MatchCriteriaBreakdownRow(breakdown = match.scoreBreakdown)
            } else if (match.incompatibilityReasons.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        match.incompatibilityReasons.forEach { reason ->
                            Text(
                                text = "• ${reason.localizedMessage()}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = { detailsExpanded = !detailsExpanded },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    imageVector = if (detailsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    stringResource(
                        if (detailsExpanded) R.string.smart_match_hide_details else R.string.smart_match_view_details
                    )
                )
            }

            if (detailsExpanded) {
                HorizontalDivider()
                OperationRouteDetailsSection(
                    operation = op,
                    allowMapToggle = true,
                    initiallyExpanded = false
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (match.canSendOffer) {
                    OutlinedButton(
                        onClick = onViewAndOffer,
                        enabled = !isSubmitting,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("smart_match_offer_${op.id}")
                    ) {
                        Icon(Icons.Rounded.LocalOffer, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.driver_submit_offer))
                    }
                }
                if (match.canDirectAccept) {
                    Button(
                        onClick = onDirectAccept,
                        enabled = !isSubmitting,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF047857)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("smart_match_direct_accept_${op.id}")
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.smart_match_accept_direct_btn))
                    }
                }
                IconButton(
                    onClick = onMessageOwner,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("smart_match_msg_${op.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChatBubbleOutline,
                        contentDescription = stringResource(R.string.driver_message_owner)
                    )
                }
            }
        }
    }
}

@Composable
private fun SmartMatchOfferDialog(
    match: SmartCargoMatch,
    onDismiss: () -> Unit,
    onSubmit: (Vehicle, Double, String) -> Unit
) {
    val vehicles = match.compatibleVehicles
    var selectedVehicle by remember { mutableStateOf(match.recommendedVehicle ?: vehicles.firstOrNull()) }
    var vehicleMenuOpen by remember { mutableStateOf(false) }
    var priceText by remember {
        mutableStateOf(
            match.operation.agreedCashAmountDzd.takeIf { it > 0 }?.toLong()?.toString().orEmpty()
        )
    }
    var message by remember { mutableStateOf("") }

    val price = priceText.toDoubleOrNull() ?: 0.0
    val chosenVehicle = selectedVehicle
    val isValid = chosenVehicle != null && price > 0.0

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
                Text(
                    text = "${match.operation.originWilaya} -> ${match.operation.destinationWilaya}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Box {
                    OutlinedButton(
                        onClick = { vehicleMenuOpen = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = chosenVehicle?.let { "${it.brandModel} (${it.plateNumber})" }
                                ?: stringResource(R.string.driver_trip_select_vehicle),
                            modifier = Modifier.weight(1f)
                        )
                        Icon(Icons.Rounded.ArrowDropDown, contentDescription = null)
                    }
                    DropdownMenu(
                        expanded = vehicleMenuOpen,
                        onDismissRequest = { vehicleMenuOpen = false }
                    ) {
                        vehicles.forEach { v ->
                            DropdownMenuItem(
                                text = {
                                    Text("${v.brandModel} (${v.plateNumber}) • ${v.resolvedAvailableCapacityKg().toLong()} kg")
                                },
                                onClick = {
                                    selectedVehicle = v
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
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (chosenVehicle != null) {
                        onSubmit(chosenVehicle, price, message)
                    }
                },
                enabled = isValid,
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
