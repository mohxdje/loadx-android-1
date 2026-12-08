package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.BackupRecord
import com.example.ui.theme.LocalLoadxColors

private sealed interface PendingBackupDialog {
    data object CreateBackup : PendingBackupDialog
    data class RestoreBackup(val backup: BackupRecord) : PendingBackupDialog
}

@Composable
fun AdminBackupsSection(
    uiState: AdminDashboardUiState,
    onRequestBackupCreation: (String) -> Unit,
    onRequestBackupRestore: (BackupRecord, String) -> Unit
) {
    val loadxColors = LocalLoadxColors.current
    var pendingDialog by remember { mutableStateOf<PendingBackupDialog?>(null) }

    if (pendingDialog != null) {
        when (val dialog = pendingDialog!!) {
            PendingBackupDialog.CreateBackup -> {
                AdminReasonConfirmationDialog(
                    title = stringResource(R.string.backup_request_create),
                    subtitle = stringResource(R.string.backup_policy_desc),
                    confirmLabel = stringResource(R.string.admin_action_confirm),
                    isRunning = uiState.isActionRunning,
                    onDismiss = { pendingDialog = null },
                    onConfirm = { reason ->
                        onRequestBackupCreation(reason)
                        pendingDialog = null
                    }
                )
            }

            is PendingBackupDialog.RestoreBackup -> {
                AdminReasonConfirmationDialog(
                    title = stringResource(R.string.backup_request_restore),
                    subtitle = "${dialog.backup.id} • ${formatTimestamp(dialog.backup.createdAt)}",
                    confirmLabel = stringResource(R.string.admin_action_confirm),
                    confirmDestructive = true,
                    isRunning = uiState.isActionRunning,
                    onDismiss = { pendingDialog = null },
                    onConfirm = { reason ->
                        onRequestBackupRestore(dialog.backup, reason)
                        pendingDialog = null
                    }
                )
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_backups_section"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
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
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Backup,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.backup_policy_title),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }
                Text(
                    text = stringResource(R.string.backup_policy_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = { pendingDialog = PendingBackupDialog.CreateBackup },
                    enabled = !uiState.isActionRunning,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("backup_create_job_button")
                ) {
                    Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.backup_request_create))
                }
            }
        }

        Text(
            text = stringResource(R.string.backup_available_title),
            style = MaterialTheme.typography.titleMedium
        )
        AdminStreamStateContainer(stream = uiState.backupsStream) { backups ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                backups.forEach { backup ->
                    val statusColor = when (backup.status) {
                        "COMPLETED" -> loadxColors.success
                        "FAILED" -> MaterialTheme.colorScheme.error
                        else -> loadxColors.accentOrange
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
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${backup.schedule} • ${backup.id}",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        text = formatTimestamp(backup.createdAt),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                AdminStatusChip(label = backup.status, color = statusColor)
                            }
                            Text(
                                text = stringResource(R.string.backup_retention_format, backup.retentionDays),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (backup.errorMessage.isNotBlank()) {
                                Text(
                                    text = backup.errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            if (backup.status == "COMPLETED") {
                                OutlinedButton(
                                    onClick = { pendingDialog = PendingBackupDialog.RestoreBackup(backup) },
                                    enabled = !uiState.isActionRunning,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.backup_request_restore))
                                }
                            }
                        }
                    }
                }
            }
        }

        Text(
            text = stringResource(R.string.backup_jobs_title),
            style = MaterialTheme.typography.titleMedium
        )
        AdminStreamStateContainer(stream = uiState.backupJobsStream) { jobs ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                jobs.forEach { job ->
                    val statusColor = when (job.status) {
                        "COMPLETED" -> loadxColors.success
                        "FAILED" -> MaterialTheme.colorScheme.error
                        else -> loadxColors.accentOrange
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = job.jobType,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                AdminStatusChip(label = job.status, color = statusColor)
                            }
                            Text(
                                text = "${job.schedule} • ${stringResource(R.string.backup_retention_format, job.retentionDays)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (job.reason.isNotBlank()) {
                                Text(text = job.reason, style = MaterialTheme.typography.bodySmall)
                            }
                            if (job.errorMessage.isNotBlank()) {
                                Text(
                                    text = job.errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            Text(
                                text = formatTimestamp(job.createdAt),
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
