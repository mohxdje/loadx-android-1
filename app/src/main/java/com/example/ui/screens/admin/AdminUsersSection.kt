package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.model.AccountStatus
import com.example.core.model.AccountType
import com.example.core.model.UserProfile
import com.example.ui.screens.auth.BlueVerifiedBadge
import com.example.ui.screens.auth.labelStringRes
import com.example.ui.theme.LocalLoadxColors

private data class PendingUserAction(
    val user: UserProfile,
    val targetStatus: AccountStatus,
    val title: String,
    val destructive: Boolean
)

@Composable
fun AdminUsersSection(
    uiState: AdminDashboardUiState,
    onSearchChanged: (String) -> Unit,
    onFilterSelected: (AccountType?) -> Unit,
    onExecuteStatusChange: (UserProfile, AccountStatus, String, String, String) -> Unit
) {
    val loadxColors = LocalLoadxColors.current
    var inspectedUser by remember { mutableStateOf<UserProfile?>(null) }
    var pendingAction by remember { mutableStateOf<PendingUserAction?>(null) }

    val filteredUsers = remember(
        uiState.users,
        uiState.userSearchQuery,
        uiState.userAccountTypeFilter
    ) {
        AdminMetricsCalculator.filterUsers(
            users = uiState.users,
            query = uiState.userSearchQuery,
            accountTypeFilter = uiState.userAccountTypeFilter
        )
    }

    if (inspectedUser != null) {
        val currentUser = uiState.users.firstOrNull { it.uid == inspectedUser?.uid } ?: inspectedUser!!
        UserInspectionDialog(
            user = currentUser,
            isActionRunning = uiState.isActionRunning,
            onDismiss = { inspectedUser = null },
            onRequestAction = { targetStatus, title, destructive ->
                pendingAction = PendingUserAction(
                    user = currentUser,
                    targetStatus = targetStatus,
                    title = title,
                    destructive = destructive
                )
            }
        )
    }

    if (pendingAction != null) {
        val action = pendingAction!!
        val notifTitle = action.title
        val notifBodyTemplate = stringResource(action.targetStatus.labelStringRes())
        AdminReasonConfirmationDialog(
            title = action.title,
            subtitle = "${action.user.fullName} (${action.user.email})",
            confirmLabel = stringResource(R.string.admin_action_confirm),
            confirmDestructive = action.destructive,
            isRunning = uiState.isActionRunning,
            onDismiss = { pendingAction = null },
            onConfirm = { reason ->
                onExecuteStatusChange(
                    action.user,
                    action.targetStatus,
                    reason,
                    notifTitle,
                    "$notifBodyTemplate — $reason"
                )
                pendingAction = null
                inspectedUser = null
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_users_section"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        OutlinedTextField(
            value = uiState.userSearchQuery,
            onValueChange = onSearchChanged,
            leadingIcon = {
                Icon(imageVector = Icons.Rounded.Search, contentDescription = null)
            },
            placeholder = { Text(stringResource(R.string.users_search_hint)) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_users_search_input")
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = uiState.userAccountTypeFilter == null,
                onClick = { onFilterSelected(null) },
                label = { Text(stringResource(R.string.users_filter_all)) }
            )
            AccountType.entries.forEach { type ->
                FilterChip(
                    selected = uiState.userAccountTypeFilter == type,
                    onClick = { onFilterSelected(type) },
                    label = { Text(stringResource(type.labelStringRes())) }
                )
            }
        }

        AdminStreamStateContainer(
            stream = uiState.usersStream,
            filteredEmpty = filteredUsers.isEmpty()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                filteredUsers.forEach { user ->
                    val status = user.resolvedAccountStatus()
                    val statusColor = when (status) {
                        AccountStatus.ACTIVE -> loadxColors.success
                        AccountStatus.PENDING_VERIFICATION -> loadxColors.accentOrange
                        AccountStatus.SUSPENDED -> loadxColors.accentOrange
                        AccountStatus.BANNED -> MaterialTheme.colorScheme.error
                    }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clip(MaterialTheme.shapes.large)
                            .clickable { inspectedUser = user }
                            .testTag("admin_user_card_${user.uid}"),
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
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (user.photoUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = user.photoUrl,
                                            contentDescription = stringResource(R.string.cd_profile_avatar),
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                        )
                                    } else {
                                        Surface(
                                            modifier = Modifier.size(40.dp),
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primaryContainer
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Person,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(8.dp)
                                            )
                                        }
                                    }
                                    Column {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = user.fullName.ifBlank { user.email },
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontWeight = FontWeight.Bold
                                                )
                                            )
                                            if (user.emailVerified) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Verified,
                                                    contentDescription = stringResource(R.string.cd_verified_badge),
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = "${user.email} • ${user.phoneNumber}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                AdminStatusChip(
                                    label = stringResource(status.labelStringRes()),
                                    color = statusColor
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val roleLabel = user.resolvedAccountType()
                                    ?.let { stringResource(it.labelStringRes()) }
                                    ?: user.accountType
                                AdminStatusChip(
                                    label = roleLabel,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = stringResource(R.string.users_completed_ops, user.completedOperationsCount),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = stringResource(R.string.users_rating_format, user.rating, user.ratingsCount),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
private fun UserInspectionDialog(
    user: UserProfile,
    isActionRunning: Boolean,
    onDismiss: () -> Unit,
    onRequestAction: (AccountStatus, String, Boolean) -> Unit
) {
    val status = user.resolvedAccountStatus()
    val activateLabel = stringResource(R.string.user_action_activate)
    val suspendLabel = stringResource(R.string.user_action_suspend)
    val banLabel = stringResource(R.string.user_action_ban)
    val restoreLabel = stringResource(R.string.user_action_restore)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.user_inspect_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = user.fullName,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                if (user.emailVerified) {
                    BlueVerifiedBadge()
                } else {
                    AdminStatusChip(
                        label = stringResource(R.string.verify_status_pending),
                        color = LocalLoadxColors.current.accentOrange
                    )
                }
                HorizontalDivider()
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(user.email, style = MaterialTheme.typography.bodySmall)
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Phone, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(user.phoneNumber, style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    text = "${stringResource(R.string.profile_reg_date_label)}: ${formatTimestamp(user.registrationDate)}",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = stringResource(R.string.users_completed_ops, user.completedOperationsCount),
                    style = MaterialTheme.typography.bodySmall
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Star,
                        contentDescription = null,
                        tint = LocalLoadxColors.current.accentOrange,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.users_rating_format, user.rating, user.ratingsCount),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (user.statusReason.isNotBlank()) {
                    Text(
                        text = "${stringResource(R.string.admin_reason_label)}: ${user.statusReason}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                if (status != AccountStatus.ACTIVE) {
                    val label = if (status == AccountStatus.SUSPENDED || status == AccountStatus.BANNED) {
                        restoreLabel
                    } else {
                        activateLabel
                    }
                    Button(
                        onClick = { onRequestAction(AccountStatus.ACTIVE, label, false) },
                        enabled = !isActionRunning,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("user_action_activate_restore")
                    ) {
                        Icon(
                            imageVector = if (status == AccountStatus.PENDING_VERIFICATION) {
                                Icons.Rounded.CheckCircle
                            } else {
                                Icons.Rounded.Restore
                            },
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text("  $label")
                    }
                }

                if (status != AccountStatus.SUSPENDED && status != AccountStatus.BANNED) {
                    OutlinedButton(
                        onClick = { onRequestAction(AccountStatus.SUSPENDED, suspendLabel, false) },
                        enabled = !isActionRunning,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("user_action_suspend")
                    ) {
                        Icon(Icons.Rounded.PauseCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("  $suspendLabel")
                    }
                }

                if (status != AccountStatus.BANNED) {
                    Button(
                        onClick = { onRequestAction(AccountStatus.BANNED, banLabel, true) },
                        enabled = !isActionRunning,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("user_action_ban")
                    ) {
                        Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("  $banLabel")
                    }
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
