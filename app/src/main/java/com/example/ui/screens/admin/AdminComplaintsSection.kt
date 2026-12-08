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
import androidx.compose.material3.ButtonDefaults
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
import com.example.core.model.Complaint
import com.example.core.model.ComplaintStatus
import com.example.ui.theme.LocalLoadxColors

@Composable
fun AdminComplaintsSection(
    uiState: AdminDashboardUiState,
    onFilterSelected: (ComplaintStatus?) -> Unit,
    onUpdateComplaint: (Complaint, ComplaintStatus, String, String, String) -> Unit
) {
    val loadxColors = LocalLoadxColors.current
    var selectedComplaint by remember { mutableStateOf<Complaint?>(null) }

    val filteredComplaints = remember(uiState.complaints, uiState.complaintFilter) {
        val filter = uiState.complaintFilter
        if (filter == null) uiState.complaints else uiState.complaints.filter { it.resolvedStatus() == filter }
    }

    if (selectedComplaint != null) {
        val complaint = selectedComplaint!!
        ComplaintDetailDialog(
            complaint = complaint,
            isActionRunning = uiState.isActionRunning,
            onDismiss = { selectedComplaint = null },
            onSubmitDecision = { status, response, decision, notifTitle ->
                onUpdateComplaint(complaint, status, response, decision, notifTitle)
                selectedComplaint = null
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_complaints_section"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = uiState.complaintFilter == null,
                onClick = { onFilterSelected(null) },
                label = { Text(stringResource(R.string.users_filter_all)) }
            )
            listOf(
                ComplaintStatus.NEW to R.string.complaint_filter_new,
                ComplaintStatus.UNDER_REVIEW to R.string.complaint_filter_review,
                ComplaintStatus.RESOLVED to R.string.complaint_filter_resolved,
                ComplaintStatus.REJECTED to R.string.complaint_filter_rejected
            ).forEach { (status, labelRes) ->
                FilterChip(
                    selected = uiState.complaintFilter == status,
                    onClick = { onFilterSelected(status) },
                    label = { Text(stringResource(labelRes)) }
                )
            }
        }

        AdminStreamStateContainer(
            stream = uiState.complaintsStream,
            filteredEmpty = filteredComplaints.isEmpty()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                filteredComplaints.forEach { complaint ->
                    val status = complaint.resolvedStatus()
                    val statusColor = when (status) {
                        ComplaintStatus.NEW -> MaterialTheme.colorScheme.error
                        ComplaintStatus.UNDER_REVIEW -> loadxColors.accentOrange
                        ComplaintStatus.RESOLVED -> loadxColors.success
                        ComplaintStatus.REJECTED -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clip(MaterialTheme.shapes.large)
                            .clickable { selectedComplaint = complaint },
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
                                    text = complaint.subject,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier.weight(1f)
                                )
                                AdminStatusChip(label = status.firestoreValue, color = statusColor)
                            }
                            Text(
                                text = complaint.description,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 2
                            )
                            Text(
                                text = "${complaint.reporterName.ifBlank { complaint.reporterUid }} → ${complaint.againstName.ifBlank { complaint.againstUid }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComplaintDetailDialog(
    complaint: Complaint,
    isActionRunning: Boolean,
    onDismiss: () -> Unit,
    onSubmitDecision: (ComplaintStatus, String, String, String) -> Unit
) {
    var response by remember(complaint.id) { mutableStateOf(complaint.adminResponse) }
    var decision by remember(complaint.id) { mutableStateOf(complaint.decisionNote) }
    var showError by remember { mutableStateOf(false) }

    val reviewTitle = stringResource(R.string.complaint_mark_review)
    val resolveTitle = stringResource(R.string.complaint_resolve)
    val rejectTitle = stringResource(R.string.complaint_reject)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(complaint.subject) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(complaint.description, style = MaterialTheme.typography.bodyMedium)
                HorizontalDivider()
                Text(
                    text = "${stringResource(R.string.complaint_involved_accounts)}: ${complaint.reporterName} (${complaint.reporterRole}) / ${complaint.againstName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AdminImageGalleryRow(
                    imageUrls = complaint.attachmentUrls,
                    contentDescription = complaint.subject
                )
                OutlinedTextField(
                    value = response,
                    onValueChange = { response = it },
                    label = { Text(stringResource(R.string.complaint_response_label)) },
                    minLines = 2,
                    maxLines = 4,
                    enabled = !isActionRunning,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = decision,
                    onValueChange = {
                        decision = it
                        showError = false
                    },
                    label = { Text(stringResource(R.string.complaint_decision_label)) },
                    isError = showError,
                    supportingText = if (showError) {
                        { Text(stringResource(R.string.admin_reason_error)) }
                    } else null,
                    enabled = !isActionRunning,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (decision.trim().length < 3) {
                                showError = true
                            } else {
                                onSubmitDecision(ComplaintStatus.UNDER_REVIEW, response, decision, reviewTitle)
                            }
                        },
                        enabled = !isActionRunning,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(reviewTitle)
                    }
                    Button(
                        onClick = {
                            if (decision.trim().length < 3) {
                                showError = true
                            } else {
                                onSubmitDecision(ComplaintStatus.RESOLVED, response, decision, resolveTitle)
                            }
                        },
                        enabled = !isActionRunning,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(resolveTitle)
                    }
                }
                Button(
                    onClick = {
                        if (decision.trim().length < 3) {
                            showError = true
                        } else {
                            onSubmitDecision(ComplaintStatus.REJECTED, response, decision, rejectTitle)
                        }
                    },
                    enabled = !isActionRunning,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(rejectTitle)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        }
    )
}
