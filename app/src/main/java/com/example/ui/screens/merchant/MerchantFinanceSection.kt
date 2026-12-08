package com.example.ui.screens.merchant

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.CommissionPaymentStatus
import com.example.data.StreamResult
import com.example.ui.screens.driver.DriverEmptyCard
import com.example.ui.screens.driver.DriverErrorCard
import com.example.ui.screens.driver.DriverLoadingCard
import com.example.ui.screens.driver.DriverStatusBadge
import com.example.ui.screens.driver.formatDzd
import com.example.ui.theme.LoadxAccentOrange

@Composable
fun MerchantFinanceSection(
    uiState: MerchantDashboardUiState
) {
    val summary = uiState.spendingSummary
    val monthly = uiState.monthlyCommissions
    val commissions = (uiState.commissionRecords as? StreamResult.Data)?.items.orEmpty()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("merchant_finance_section"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.merchant_finance_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }

        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccountBalanceWallet,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.merchant_cash_policy_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.merchant_cash_policy_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MerchantFinanceCard(
                        title = stringResource(R.string.merchant_total_transport_spending),
                        value = stringResource(R.string.driver_price_format, formatDzd(summary.totalCashSpentDzd)),
                        subtitle = "${stringResource(R.string.merchant_stat_monthly_spending)}: ${formatDzd(summary.currentMonthSpendingDzd)}",
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    MerchantFinanceCard(
                        title = stringResource(R.string.merchant_completed_costs),
                        value = stringResource(R.string.driver_price_format, formatDzd(summary.completedCostsDzd)),
                        subtitle = "${summary.completedShipmentsCount} ${stringResource(R.string.merchant_stat_completed_shipments)}",
                        accent = Color(0xFF10B981),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MerchantFinanceCard(
                        title = stringResource(R.string.merchant_pending_transactions),
                        value = stringResource(R.string.driver_price_format, formatDzd(summary.pendingTransactionsDzd)),
                        subtitle = "${summary.activeShipmentsCount} ${stringResource(R.string.merchant_stat_active_shipments)}",
                        accent = LoadxAccentOrange,
                        modifier = Modifier.weight(1f)
                    )
                    MerchantFinanceCard(
                        title = stringResource(R.string.merchant_commission_10_label),
                        value = stringResource(R.string.driver_price_format, formatDzd(summary.totalCommissionAccruedDzd)),
                        subtitle = "${stringResource(R.string.driver_commission_collected)}: ${formatDzd(summary.totalCommissionCollectedDzd)} • ${stringResource(R.string.driver_commission_outstanding)}: ${formatDzd(summary.outstandingCommissionDzd)}",
                        accent = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item {
            Text(
                text = stringResource(R.string.driver_monthly_commission_summary),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (monthly.isEmpty()) {
            item { DriverEmptyCard(stringResource(R.string.merchant_finance_empty)) }
        } else {
            items(monthly, key = { "month_${it.billingMonth}" }) { item ->
                ElevatedCard(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = item.billingMonth,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${stringResource(R.string.merchant_completed_costs)}: ${formatDzd(item.grossCashSpentDzd)} • ${item.shipmentsCount}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = stringResource(R.string.driver_price_format, formatDzd(item.commissionDzd)),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (item.outstandingDzd > 0.0) {
                                    "${stringResource(R.string.driver_commission_outstanding)}: ${formatDzd(item.outstandingDzd)}"
                                } else {
                                    stringResource(R.string.driver_commission_collected)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (item.outstandingDzd > 0.0) LoadxAccentOrange else Color(0xFF047857)
                            )
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = stringResource(R.string.driver_transaction_history),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        when (val result = uiState.commissionRecords) {
            StreamResult.Loading -> item { DriverLoadingCard() }
            is StreamResult.Error -> item { DriverErrorCard(result.message) }
            is StreamResult.Data -> {
                if (commissions.isEmpty()) {
                    item { DriverEmptyCard(stringResource(R.string.merchant_finance_empty)) }
                } else {
                    items(commissions, key = { it.id }) { record ->
                        val collected = record.resolvedPaymentStatus() == CommissionPaymentStatus.COLLECTED
                        ElevatedCard(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = "${record.billingMonth} • #${record.operationId.take(8)}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${formatDzd(record.grossCashAmountDzd)} -> ${formatDzd(record.commissionAmountDzd)} (10%)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                DriverStatusBadge(
                                    label = record.resolvedPaymentStatus().name,
                                    containerColor = if (collected) Color(0xFF10B981).copy(alpha = 0.16f) else LoadxAccentOrange.copy(alpha = 0.16f),
                                    contentColor = if (collected) Color(0xFF047857) else LoadxAccentOrange
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MerchantFinanceCard(
    title: String,
    value: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = accent
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
