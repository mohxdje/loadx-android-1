package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.SupportTicket
import com.example.core.model.SupportTicketStatus
import com.example.core.model.TicketPriority
import com.example.ui.theme.LocalLoadxColors

@Composable
fun AdminSupportSection(
    uiState: AdminDashboardUiState,
    onFilterSelected: (SupportTicketStatus?) -> Unit,
    onUpdateTicket: (SupportTicket, SupportTicketStatus, String, String, String) -> Unit
) {
    val loadxColors = LocalLoadxColors.current
    var selectedTicket by remember { mutableStateOf<SupportTicket?>(null) }

    val filteredTickets = remember(uiState.supportTickets, uiState.supportFilter) {
        val filter = uiState.supportFilter
        if (filter == null) uiState.supportTickets else uiState.supportTickets.filter { it.resolvedStatus() == filter }
    }

    if (selectedTicket != null) {
        val ticket = selectedTicket!!
        SupportTicketDialog(
            ticket = ticket,
            isActionRunning = uiState.isActionRunning,
            onDismiss = { selectedTicket = null },
            onSubmit = { newStatus, reply, reason, notifTitle ->
                onUpdateTicket(ticket, newStatus, reply, reason, notifTitle)
                selectedTicket = null
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_support_section"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = uiState.supportFilter == null,
                onClick = { onFilterSelected(null) },
                label = { Text(stringResource(R.string.users_filter_all)) }
            )
            listOf(
                SupportTicketStatus.OPEN to R.string.support_status_open,
                SupportTicketStatus.IN_PROGRESS to R.string.support_status_progress,
                SupportTicketStatus.RESOLVED to R.string.support_status_resolved,
                SupportTicketStatus.CLOSED to R.string.support_status_closed
            ).forEach { (status, labelRes) ->
                FilterChip(
                    selected = uiState.supportFilter == status,
                    onClick = { onFilterSelected(status) },
                    label = { Text(stringResource(labelRes)) }
                )
            }
        }

        AdminStreamStateContainer(
            stream = uiState.supportTicketsStream,
            filteredEmpty = filteredTickets.isEmpty()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                filteredTickets.forEach { ticket ->
                    val status = ticket.resolvedStatus()
                    val priority = ticket.resolvedPriority()
                    val statusColor = when (status) {
                        SupportTicketStatus.OPEN -> MaterialTheme.colorScheme.error
                        SupportTicketStatus.IN_PROGRESS -> loadxColors.accentOrange
                        SupportTicketStatus.RESOLVED -> loadxColors.success
                        SupportTicketStatus.CLOSED -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val priorityColor = when (priority) {
                        TicketPriority.URGENT, TicketPriority.HIGH -> MaterialTheme.colorScheme.error
                        TicketPriority.MEDIUM -> loadxColors.accentOrange
                        TicketPriority.LOW -> MaterialTheme.colorScheme.primary
                    }
                    val statusLabel = when (status) {
                        SupportTicketStatus.OPEN -> stringResource(R.string.support_status_open)
                        SupportTicketStatus.IN_PROGRESS -> stringResource(R.string.support_status_progress)
                        SupportTicketStatus.RESOLVED -> stringResource(R.string.support_status_resolved)
                        SupportTicketStatus.CLOSED -> stringResource(R.string.support_status_closed)
                    }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clip(MaterialTheme.shapes.large)
                            .clickable { selectedTicket = ticket }
                            .testTag("admin_support_card_${ticket.id}"),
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
                                Text(
                                    text = ticket.subject,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier.weight(1f)
                                )
                                AdminStatusChip(label = statusLabel, color = statusColor)
                            }
                            Text(
                                text = ticket.message,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 2
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${ticket.userName.ifBlank { ticket.userEmail }} (${ticket.category.ifBlank { ticket.userRole }})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                AdminStatusChip(label = priority.firestoreValue, color = priorityColor)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SupportTicketDialog(
    ticket: SupportTicket,
    isActionRunning: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (SupportTicketStatus, String, String, String) -> Unit
) {
    var reply by remember(ticket.id) { mutableStateOf(ticket.adminReply) }
    var reason by remember { mutableStateOf("") }
    var showError by remember { mutableStateOf(false) }

    val progressLabel = stringResource(R.string.support_status_progress)
    val resolveLabel = stringResource(R.string.support_status_resolved)
    val closeLabel = stringResource(R.string.support_status_closed)

    AlertDialog(
        onDismissRequest = { if (!isActionRunning) onDismiss() },
        title = { Text(ticket.subject) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(ticket.message, style = MaterialTheme.typography.bodyMedium)
                HorizontalDivider()
                Text(
                    text = "${ticket.userName.ifBlank { ticket.userUid }} • ${ticket.userEmail}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${ticket.resolvedPriority().firestoreValue} • ${formatTimestamp(ticket.createdAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AdminImageGalleryRow(
                    imageUrls = ticket.attachmentUrls,
                    contentDescription = ticket.subject
                )
                OutlinedTextField(
                    value = reply,
                    onValueChange = { reply = it },
                    label = { Text(stringResource(R.string.support_reply_label)) },
                    minLines = 2,
                    maxLines = 4,
                    enabled = !isActionRunning,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("support_reply_input")
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = {
                        reason = it
                        showError = false
                    },
                    label = { Text(stringResource(R.string.admin_reason_label)) },
                    isError = showError,
                    supportingText = if (showError) {
                        { Text(stringResource(R.string.admin_reason_error)) }
                    } else null,
                    enabled = !isActionRunning,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("support_reason_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (reason.trim().length < 3) {
                                showError = true
                            } else {
                                onSubmit(SupportTicketStatus.IN_PROGRESS, reply, reason, progressLabel)
                            }
                        },
                        enabled = !isActionRunning,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(progressLabel)
                    }
                    Button(
                        onClick = {
                            if (reason.trim().length < 3) {
                                showError = true
                            } else {
                                onSubmit(SupportTicketStatus.RESOLVED, reply, reason, resolveLabel)
                            }
                        },
                        enabled = !isActionRunning,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(resolveLabel)
                    }
                }
                OutlinedButton(
                    onClick = {
                        if (reason.trim().length < 3) {
                            showError = true
                        } else {
                            onSubmit(SupportTicketStatus.CLOSED, reply, reason, closeLabel)
                        }
                    },
                    enabled = !isActionRunning,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(closeLabel)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, enabled = !isActionRunning) {
                Text(stringResource(R.string.action_close))
            }
        }
    )
}
