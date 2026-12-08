package com.example.ui.screens.merchant

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.CargoOffer
import com.example.core.model.OfferStatus
import com.example.data.StreamResult
import com.example.ui.screens.driver.DriverEmptyCard
import com.example.ui.screens.driver.DriverErrorCard
import com.example.ui.screens.driver.DriverLoadingCard
import com.example.ui.screens.driver.DriverStatusBadge
import com.example.ui.screens.driver.DriverVerifiedChip
import com.example.ui.screens.driver.badgeColors
import com.example.ui.screens.driver.formatDzd
import com.example.ui.theme.LoadxAccentOrange

@Composable
fun MerchantOffersSection(
    uiState: MerchantDashboardUiState,
    onAcceptOffer: (CargoOffer) -> Unit,
    onRejectOffer: (CargoOffer) -> Unit,
    onContactDriver: (String, String, String, String) -> Unit
) {
    var showPendingOnly by remember { mutableStateOf(true) }
    val driverProfilesByUid = remember(uiState.driverProfiles) {
        (uiState.driverProfiles as? StreamResult.Data)?.items.orEmpty().associateBy { it.resolvedUid() }
    }
    val cargoById = remember(uiState.merchantOperations) {
        uiState.cargoRequests.associateBy { it.id }
    }

    val offersToShow = if (showPendingOnly) {
        uiState.pendingIncomingOffers
    } else {
        uiState.allOffers
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("merchant_offers_section"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.merchant_offers_title),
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
                        val cargo = cargoById[offer.operationId]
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
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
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

                                if (offer.isReturnMatch) {
                                    DriverStatusBadge(
                                        label = stringResource(R.string.merchant_return_driver_badge),
                                        containerColor = Color(0xFF10B981).copy(alpha = 0.16f),
                                        contentColor = Color(0xFF047857)
                                    )
                                }

                                val budget = cargo?.agreedCashAmountDzd ?: offer.proposedPriceDzd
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

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (offer.resolvedStatus() == OfferStatus.PENDING &&
                                        offer.resolvedDirection() == com.example.core.model.OfferDirection.DRIVER_TO_CARGO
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
}
