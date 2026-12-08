package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.example.core.model.AccountType
import com.example.core.model.CommissionPaymentStatus
import com.example.core.model.CommissionRecord
import com.example.ui.theme.LocalLoadxColors

@Composable
fun AdminFinanceSection(
    uiState: AdminDashboardUiState,
    onMarkCommissionCollected: (CommissionRecord, String) -> Unit
) {
    val loadxColors = LocalLoadxColors.current
    val metrics = uiState.metrics
    val monthlyReports = uiState.monthlyFinancialReports
    val confirmedRecords = remember(uiState.commissions) {
        uiState.commissions.filter { it.confirmedByBothParties }
    }
    val driverCommissionsTotal = remember(confirmedRecords) {
        confirmedRecords.filter { it.resolvedPayerRole() == AccountType.DRIVER }.sumOf { it.commissionAmountDzd }
    }
    val merchantCommissionsTotal = remember(confirmedRecords) {
        confirmedRecords.filter { it.resolvedPayerRole() == AccountType.MERCHANT }.sumOf { it.commissionAmountDzd }
    }

    var recordToCollect by remember { mutableStateOf<CommissionRecord?>(null) }

    if (recordToCollect != null) {
        val target = recordToCollect!!
        AdminReasonConfirmationDialog(
            title = stringResource(R.string.finance_mark_collected),
            subtitle = "${target.payerName} • ${stringResource(R.string.currency_dzd_format, target.commissionAmountDzd)}",
            confirmLabel = stringResource(R.string.admin_action_confirm),
            isRunning = uiState.isActionRunning,
            onDismiss = { recordToCollect = null },
            onConfirm = { reason ->
                onMarkCommissionCollected(target, reason)
                recordToCollect = null
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_finance_section"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Cash-settlement & Dual-Confirmation Business Policy Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Payments,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.finance_cash_rule_title),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }
                Text(
                    text = stringResource(R.string.finance_cash_rule_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Commission Summary KPIs
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AdminKpiCard(
                title = stringResource(R.string.finance_driver_rate),
                value = stringResource(R.string.currency_dzd_format, driverCommissionsTotal),
                icon = Icons.Rounded.AccountBalance,
                accentColor = loadxColors.accentOrange,
                modifier = Modifier.weight(1f)
            )
            AdminKpiCard(
                title = stringResource(R.string.finance_merchant_rate),
                value = stringResource(R.string.currency_dzd_format, merchantCommissionsTotal),
                icon = Icons.Rounded.ReceiptLong,
                accentColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AdminKpiCard(
                title = stringResource(R.string.kpi_collected_commissions),
                value = stringResource(R.string.currency_dzd_format, metrics.collectedCommissionsDzd),
                icon = Icons.Rounded.Payments,
                accentColor = loadxColors.success,
                modifier = Modifier.weight(1f)
            )
            AdminKpiCard(
                title = stringResource(R.string.kpi_outstanding_commissions),
                value = stringResource(R.string.currency_dzd_format, metrics.outstandingCommissionsDzd),
                icon = Icons.Rounded.Payments,
                accentColor = loadxColors.accentOrange,
                modifier = Modifier.weight(1f)
            )
        }

        // Monthly Financial Reports
        Text(
            text = stringResource(R.string.finance_monthly_reports),
            style = MaterialTheme.typography.titleMedium
        )
        if (monthlyReports.isEmpty()) {
            AdminEmptyStateCard()
        } else {
            monthlyReports.forEach { report ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = report.billingMonth,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = stringResource(R.string.currency_dzd_format, report.totalCommissionsDzd),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        HorizontalDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${stringResource(R.string.finance_driver_rate)}: ${stringResource(R.string.currency_dzd_format, report.driverCommissionsDzd)}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "${stringResource(R.string.finance_merchant_rate)}: ${stringResource(R.string.currency_dzd_format, report.merchantCommissionsDzd)}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${stringResource(R.string.finance_status_collected)}: ${stringResource(R.string.currency_dzd_format, report.collectedDzd)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = loadxColors.success
                            )
                            Text(
                                text = "${stringResource(R.string.finance_status_outstanding)}: ${stringResource(R.string.currency_dzd_format, report.outstandingDzd)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = loadxColors.accentOrange
                            )
                        }
                    }
                }
            }
        }

        // Individual Dual-Confirmed Commission Records
        Text(
            text = stringResource(R.string.finance_ledger_title),
            style = MaterialTheme.typography.titleMedium
        )
        AdminStreamStateContainer(
            stream = uiState.commissionsStream,
            filteredEmpty = confirmedRecords.isEmpty()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                confirmedRecords.forEach { rec ->
                    val status = rec.resolvedPaymentStatus()
                    val statusColor = if (status == CommissionPaymentStatus.COLLECTED) {
                        loadxColors.success
                    } else {
                        loadxColors.accentOrange
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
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
                                Column {
                                    Text(
                                        text = "${rec.payerName.ifBlank { rec.payerUid }} (${rec.payerRole})",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        text = "${rec.billingMonth} • ${(rec.commissionRate * 100).toInt()}%",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                AdminStatusChip(
                                    label = stringResource(
                                        if (status == CommissionPaymentStatus.COLLECTED) {
                                            R.string.finance_status_collected
                                        } else {
                                            R.string.finance_status_outstanding
                                        }
                                    ),
                                    color = statusColor
                                )
                            }
                            Text(
                                text = stringResource(R.string.currency_dzd_format, rec.commissionAmountDzd),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (status == CommissionPaymentStatus.OUTSTANDING) {
                                Button(
                                    onClick = { recordToCollect = rec },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(stringResource(R.string.finance_mark_collected))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
