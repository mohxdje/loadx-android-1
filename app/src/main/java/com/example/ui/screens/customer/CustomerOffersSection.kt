package com.example.ui.screens.customer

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.model.CargoOffer
import com.example.core.model.DriverPublicProfile
import com.example.core.model.OfferDirection
import com.example.core.model.OfferStatus
import com.example.core.model.Vehicle
import com.example.data.StreamResult
import com.example.ui.screens.driver.DriverEmptyCard
import com.example.ui.screens.driver.DriverErrorCard
import com.example.ui.screens.driver.DriverLoadingCard
import com.example.ui.screens.driver.DriverStatusBadge
import com.example.ui.screens.driver.DriverVerifiedChip
import com.example.ui.screens.driver.badgeColors
import com.example.ui.screens.driver.formatDzd
import com.example.ui.screens.driver.localizedLabel
import com.example.ui.theme.LoadxAccentOrange
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomerOffersSection(
    uiState: CustomerDashboardUiState,
    onAcceptOffer: (CargoOffer) -> Unit,
    onRejectOffer: (CargoOffer) -> Unit,
    onContactDriver: (String, String, String, String) -> Unit
) {
    var showPendingOnly by remember { mutableStateOf(true) }
    var inspectingOffer by remember { mutableStateOf<CargoOffer?>(null) }

    val driverProfilesByUid = remember(uiState.driverProfiles) {
        (uiState.driverProfiles as? StreamResult.Data)?.items.orEmpty().associateBy { it.resolvedUid() }
    }
    val vehiclesById = remember(uiState.approvedVehicles) {
        uiState.approvedVehiclesList.associateBy { it.id }
    }
    val vehiclesByDriver = remember(uiState.approvedVehicles) {
        uiState.approvedVehiclesList.groupBy { it.driverUid }
    }
    val requestsById = remember(uiState.customerOperations) {
        uiState.transportRequests.associateBy { it.id }
    }

    val offersToShow = if (showPendingOnly) {
        uiState.pendingIncomingOffers
    } else {
        uiState.allOffers
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("customer_offers_section"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.customer_offers_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = showPendingOnly,
                    onClick = { showPendingOnly = true },
                    label = { Text("${stringResource(R.string.merchant_offers_pending_tab)} (${uiState.pendingIncomingOffers.size})") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                FilterChip(
                    selected = !showPendingOnly,
                    onClick = { showPendingOnly = false },
                    label = { Text("${stringResource(R.string.merchant_offers_history_tab)} (${uiState.allOffers.size})") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }

        when (val result = uiState.cargoOffers) {
            StreamResult.Loading -> item { DriverLoadingCard() }
            is StreamResult.Error -> item { DriverErrorCard(result.message) }
            is StreamResult.Data -> {
                if (offersToShow.isEmpty()) {
                    item { DriverEmptyCard(stringResource(R.string.merchant_offers_empty)) }
                } else {
                    items(offersToShow, key = { it.id }) { offer ->
                        val profile = driverProfilesByUid[offer.driverUid]
                        val requestOp = requestsById[offer.operationId]
                        val (bg, fg) = offer.resolvedStatus().badgeColors()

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
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (profile != null && profile.photoUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = profile.photoUrl,
                                            contentDescription = stringResource(R.string.cd_profile_avatar),
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(42.dp)
                                                .clip(CircleShape)
                                        )
                                    } else {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            modifier = Modifier.size(42.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Person,
                                                contentDescription = stringResource(R.string.cd_profile_avatar),
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(9.dp)
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = offer.driverName.ifBlank { offer.driverUid },
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (profile?.verified == true) {
                                                DriverVerifiedChip()
                                            }
                                        }
                                        if (profile != null) {
                                            Text(
                                                text = "★ ${String.format(Locale.US, "%.1f", profile.rating)} (${profile.ratingsCount}) • ${stringResource(R.string.customer_driver_completed_format, profile.completedOperationsCount)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    DriverStatusBadge(
                                        label = offer.resolvedStatus().firestoreValue,
                                        containerColor = bg,
                                        contentColor = fg
                                    )
                                }

                                Text(
                                    text = "${offer.originWilaya} -> ${offer.destinationWilaya} • ${offer.vehicleSummary}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )

                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (offer.isReturnMatch) {
                                        DriverStatusBadge(
                                            label = stringResource(R.string.merchant_return_driver_badge),
                                            containerColor = Color(0xFF10B981).copy(alpha = 0.16f),
                                            contentColor = Color(0xFF047857)
                                        )
                                    }
                                    if (requestOp != null) {
                                        val diff = offer.proposedPriceDzd - requestOp.agreedCashAmountDzd
                                        val (diffLabel, diffBg, diffFg) = when {
                                            diff < -1.0 -> Triple(
                                                stringResource(R.string.customer_offer_diff_lower, formatDzd(abs(diff))),
                                                Color(0xFF10B981).copy(alpha = 0.16f),
                                                Color(0xFF047857)
                                            )
                                            diff > 1.0 -> Triple(
                                                stringResource(R.string.customer_offer_diff_higher, formatDzd(abs(diff))),
                                                LoadxAccentOrange.copy(alpha = 0.16f),
                                                LoadxAccentOrange
                                            )
                                            else -> Triple(
                                                stringResource(R.string.customer_offer_diff_exact),
                                                MaterialTheme.colorScheme.primaryContainer,
                                                MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        DriverStatusBadge(label = diffLabel, containerColor = diffBg, contentColor = diffFg)
                                    }
                                }

                                val budget = requestOp?.agreedCashAmountDzd ?: offer.proposedPriceDzd
                                Text(
                                    text = stringResource(
                                        R.string.merchant_offer_proposed_vs_budget,
                                        formatDzd(offer.proposedPriceDzd),
                                        formatDzd(budget)
                                    ),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = LoadxAccentOrange
                                )

                                if (offer.message.isNotBlank()) {
                                    Text(
                                        text = offer.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                TextButton(
                                    onClick = { inspectingOffer = offer },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text(stringResource(R.string.customer_offer_inspect))
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (offer.resolvedStatus() == OfferStatus.PENDING &&
                                        offer.resolvedDirection() == OfferDirection.DRIVER_TO_CARGO
                                    ) {
                                        Button(
                                            onClick = { onAcceptOffer(offer) },
                                            enabled = !uiState.isSubmitting,
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.size(4.dp))
                                            Text(stringResource(R.string.merchant_accept_offer))
                                        }
                                        OutlinedButton(
                                            onClick = { onRejectOffer(offer) },
                                            enabled = !uiState.isSubmitting,
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.size(4.dp))
                                            Text(stringResource(R.string.merchant_reject_offer))
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            onContactDriver(
                                                offer.driverUid,
                                                offer.driverName,
                                                offer.operationId,
                                                "${offer.originWilaya} -> ${offer.destinationWilaya}"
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

    inspectingOffer?.let { offer ->
        val profile: DriverPublicProfile? = driverProfilesByUid[offer.driverUid]
        val matchedVehicle: Vehicle? = vehiclesById[offer.vehicleId]
            ?: vehiclesByDriver[offer.driverUid]?.firstOrNull()
        AlertDialog(
            onDismissRequest = { inspectingOffer = null },
            title = { Text(stringResource(R.string.customer_offer_inspect)) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (profile != null && profile.photoUrl.isNotBlank()) {
                            AsyncImage(
                                model = profile.photoUrl,
                                contentDescription = stringResource(R.string.cd_profile_avatar),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                            )
                        }
                        Column {
                            Text(
                                text = offer.driverName.ifBlank { offer.driverUid },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            if (profile != null) {
                                Text(
                                    text = "★ ${String.format(Locale.US, "%.1f", profile.rating)} (${profile.ratingsCount}) • ${stringResource(R.string.customer_driver_completed_format, profile.completedOperationsCount)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                    if (profile?.verified == true) {
                        DriverVerifiedChip()
                    }
                    if (matchedVehicle != null) {
                        Text(
                            text = "${matchedVehicle.brandModel} (${matchedVehicle.resolvedCategory().localizedLabel()})",
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${matchedVehicle.plateNumber} • ${matchedVehicle.resolvedAvailableCapacityKg().toInt()} / ${matchedVehicle.resolvedMaxCapacityKg().toInt()} kg",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (matchedVehicle.imageUrls.isNotEmpty()) {
                            Text(stringResource(R.string.customer_vehicle_photos), style = MaterialTheme.typography.labelMedium)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(matchedVehicle.imageUrls) { url ->
                                    AsyncImage(
                                        model = url,
                                        contentDescription = stringResource(R.string.customer_vehicle_photos),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(84.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                    )
                                }
                            }
                        }
                    } else if (offer.vehicleSummary.isNotBlank()) {
                        Text(offer.vehicleSummary, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectingOffer = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.action_close))
                }
            },
            dismissButton = if (offer.driverUid.isNotBlank()) {
                {
                    OutlinedButton(
                        onClick = {
                            onContactDriver(
                                offer.driverUid,
                                offer.driverName,
                                offer.operationId,
                                "${offer.originWilaya} -> ${offer.destinationWilaya}"
                            )
                            inspectingOffer = null
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(stringResource(R.string.merchant_contact_driver))
                    }
                }
            } else {
                null
            }
        )
    }
}
