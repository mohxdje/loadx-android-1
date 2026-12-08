package com.example.ui.screens.admin

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.core.model.AdminSection
import com.example.core.model.AppLanguage
import com.example.core.model.AuthenticatedSession
import com.example.core.model.ChangeRequestStatus
import com.example.core.model.ComplaintStatus
import com.example.core.model.SupportTicketStatus
import com.example.core.model.ThemeMode
import com.example.ui.components.LoadxBrandMark
import com.example.ui.theme.LoadxAccentOrange
import com.example.ui.theme.LocalLoadxColors
import kotlinx.coroutines.launch

private data class NavItemSpec(
    val section: AdminSection,
    @StringRes val labelRes: Int,
    val icon: ImageVector,
    val badgeCount: Int = 0
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardShell(
    adminSession: AuthenticatedSession.ExecutiveAdmin,
    viewModel: AdminDashboardViewModel,
    themeMode: ThemeMode,
    language: AppLanguage,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSignOut: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var showNotificationsSheet by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.feedbackMessageRes, uiState.feedbackErrorDetail) {
        val msgRes = uiState.feedbackMessageRes ?: return@LaunchedEffect
        val text = if (uiState.feedbackErrorDetail != null && msgRes == R.string.admin_action_error) {
            context.getString(msgRes, uiState.feedbackErrorDetail)
        } else {
            context.getString(msgRes)
        }
        snackbarHostState.showSnackbar(text)
        viewModel.clearFeedback()
    }

    if (showNotificationsSheet) {
        AdminNotificationsSheet(
            uiState = uiState,
            onDismiss = { showNotificationsSheet = false },
            onNavigateSection = { section ->
                viewModel.selectSection(section)
                showNotificationsSheet = false
            },
            onMarkRead = viewModel::markNotificationRead
        )
    }

    val pendingVehicles = uiState.vehicleChangeRequests.count { it.resolvedStatus() == ChangeRequestStatus.PENDING }
    val pendingComplaints = uiState.complaints.count { it.resolvedStatus() == ComplaintStatus.NEW }
    val pendingSupport = uiState.supportTickets.count { it.resolvedStatus() == SupportTicketStatus.OPEN }

    val coreItems = listOf(
        NavItemSpec(AdminSection.DASHBOARD, R.string.exec_nav_dashboard, Icons.Rounded.Dashboard),
        NavItemSpec(AdminSection.USERS, R.string.exec_nav_users, Icons.Rounded.Group),
        NavItemSpec(AdminSection.VEHICLES, R.string.exec_nav_vehicles, Icons.Rounded.DirectionsCar, pendingVehicles)
    )
    val governanceItems = listOf(
        NavItemSpec(AdminSection.OPERATIONS, R.string.exec_nav_operations, Icons.Rounded.LocalShipping),
        NavItemSpec(AdminSection.FINANCE, R.string.exec_nav_finance, Icons.Rounded.AccountBalanceWallet),
        NavItemSpec(AdminSection.COMPLAINTS, R.string.exec_nav_complaints, Icons.Rounded.ReportProblem, pendingComplaints),
        NavItemSpec(AdminSection.SUPPORT, R.string.exec_nav_support, Icons.Rounded.SupportAgent, pendingSupport)
    )
    val infraItems = listOf(
        NavItemSpec(AdminSection.ACTIVITY_LOG, R.string.exec_nav_activity_log, Icons.Rounded.History),
        NavItemSpec(AdminSection.SYSTEM_HEALTH, R.string.exec_nav_system_health, Icons.Rounded.MonitorHeart),
        NavItemSpec(AdminSection.BACKUPS, R.string.exec_nav_backups, Icons.Rounded.Backup),
        NavItemSpec(AdminSection.SETTINGS, R.string.exec_nav_settings, Icons.Rounded.Settings)
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_dashboard_shell")
    ) {
        val isExpanded = maxWidth >= 840.dp

        BackHandler(enabled = !isExpanded && drawerState.isOpen) {
            scope.launch { drawerState.close() }
        }
        BackHandler(enabled = uiState.currentSection != AdminSection.DASHBOARD && (!drawerState.isOpen || isExpanded)) {
            viewModel.selectSection(AdminSection.DASHBOARD)
        }

        val drawerMenuContent: @Composable () -> Unit = {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Brand & Executive Header
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LoadxBrandMark(iconSize = 36.dp)
                    Text(
                        text = stringResource(R.string.app_slogan),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.exec_drawer_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                DrawerGroupHeader(stringResource(R.string.exec_nav_group_core))
                coreItems.forEach { item ->
                    AdminDrawerNavItem(
                        spec = item,
                        selected = uiState.currentSection == item.section,
                        onClick = {
                            viewModel.selectSection(item.section)
                            if (!isExpanded) scope.launch { drawerState.close() }
                        }
                    )
                }

                DrawerGroupHeader(stringResource(R.string.exec_nav_group_governance))
                governanceItems.forEach { item ->
                    AdminDrawerNavItem(
                        spec = item,
                        selected = uiState.currentSection == item.section,
                        onClick = {
                            viewModel.selectSection(item.section)
                            if (!isExpanded) scope.launch { drawerState.close() }
                        }
                    )
                }

                DrawerGroupHeader(stringResource(R.string.exec_nav_group_infra))
                infraItems.forEach { item ->
                    AdminDrawerNavItem(
                        spec = item,
                        selected = uiState.currentSection == item.section,
                        onClick = {
                            viewModel.selectSection(item.section)
                            if (!isExpanded) scope.launch { drawerState.close() }
                        }
                    )
                }
            }
        }

        val scaffoldBody: @Composable () -> Unit = {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    TopAppBar(
                        navigationIcon = {
                            if (!isExpanded) {
                                IconButton(
                                    onClick = { scope.launch { drawerState.open() } },
                                    modifier = Modifier.testTag("admin_open_drawer_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Menu,
                                        contentDescription = stringResource(R.string.cd_open_drawer)
                                    )
                                }
                            }
                        },
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                LoadxBrandMark(iconSize = 30.dp, showWordmark = false)
                                if (adminSession.photoUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = adminSession.photoUrl,
                                        contentDescription = stringResource(R.string.cd_profile_avatar),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                    )
                                } else {
                                    Surface(
                                        modifier = Modifier.size(32.dp),
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Person,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(6.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f, fill = false)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = adminSession.fullName,
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontWeight = FontWeight.Bold
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Surface(
                                            shape = CircleShape,
                                            color = LoadxAccentOrange.copy(alpha = 0.18f),
                                            border = BorderStroke(1.dp, LoadxAccentOrange.copy(alpha = 0.6f))
                                        ) {
                                            Text(
                                                text = adminSession.role.name,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.ExtraBold
                                                ),
                                                color = LoadxAccentOrange,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = stringResource(sectionTitleRes(uiState.currentSection)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = { showNotificationsSheet = true },
                                modifier = Modifier.testTag("admin_notifications_button")
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (uiState.unreadNotificationsCount > 0) {
                                            Badge {
                                                Text(uiState.unreadNotificationsCount.coerceAtMost(99).toString())
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Notifications,
                                        contentDescription = stringResource(R.string.cd_notifications_button)
                                    )
                                }
                            }
                            IconButton(
                                onClick = { viewModel.selectSection(AdminSection.SETTINGS) },
                                modifier = Modifier.testTag("admin_top_settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Settings,
                                    contentDescription = stringResource(R.string.cd_settings_button)
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        )
                    )
                }
            ) { innerPadding ->
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    item {
                        Box(
                            modifier = Modifier
                                .widthIn(max = 960.dp)
                                .fillMaxWidth()
                        ) {
                            when (uiState.currentSection) {
                                AdminSection.DASHBOARD -> AdminOverviewSection(
                                    admin = adminSession,
                                    uiState = uiState,
                                    onNavigateSection = viewModel::selectSection
                                )

                                AdminSection.USERS -> AdminUsersSection(
                                    uiState = uiState,
                                    onSearchChanged = viewModel::onUserSearchChanged,
                                    onFilterSelected = viewModel::onUserAccountTypeFilterSelected,
                                    onExecuteStatusChange = viewModel::updateUserStatus
                                )

                                AdminSection.VEHICLES -> AdminVehiclesSection(
                                    uiState = uiState,
                                    onReviewChangeRequest = viewModel::reviewVehicleChangeRequest,
                                    onReviewVehicleStatus = viewModel::reviewVehicleStatus
                                )

                                AdminSection.OPERATIONS -> AdminOperationsSection(
                                    uiState = uiState,
                                    onTabSelected = viewModel::onOperationTabSelected,
                                    onInvestigateOperation = viewModel::updateOperationInvestigation
                                )

                                AdminSection.FINANCE -> AdminFinanceSection(
                                    uiState = uiState,
                                    onMarkCommissionCollected = viewModel::markCommissionCollected
                                )

                                AdminSection.COMPLAINTS -> AdminComplaintsSection(
                                    uiState = uiState,
                                    onFilterSelected = viewModel::onComplaintFilterSelected,
                                    onUpdateComplaint = viewModel::updateComplaintDecision
                                )

                                AdminSection.SUPPORT -> AdminSupportSection(
                                    uiState = uiState,
                                    onFilterSelected = viewModel::onSupportFilterSelected,
                                    onUpdateTicket = viewModel::updateSupportTicket
                                )

                                AdminSection.ACTIVITY_LOG -> AdminActivityLogSection(uiState = uiState)

                                AdminSection.SYSTEM_HEALTH -> AdminSystemHealthSection(
                                    uiState = uiState,
                                    onRefreshHealth = viewModel::refreshSystemHealth
                                )

                                AdminSection.BACKUPS -> AdminBackupsSection(
                                    uiState = uiState,
                                    onRequestBackupCreation = viewModel::requestBackupCreation,
                                    onRequestBackupRestore = viewModel::requestBackupRestore
                                )

                                AdminSection.SETTINGS -> AdminSettingsSection(
                                    admin = adminSession,
                                    themeMode = themeMode,
                                    language = language,
                                    onSelectTheme = onSelectTheme,
                                    onSelectLanguage = onSelectLanguage,
                                    onSignOut = onSignOut
                                )
                            }
                        }
                    }
                    item {
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }
            }
        }

        if (isExpanded) {
            PermanentNavigationDrawer(
                drawerContent = {
                    PermanentDrawerSheet(modifier = Modifier.width(280.dp)) {
                        drawerMenuContent()
                    }
                },
                content = scaffoldBody
            )
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(modifier = Modifier.width(300.dp)) {
                        drawerMenuContent()
                    }
                },
                content = scaffoldBody
            )
        }
    }
}

@Composable
private fun DrawerGroupHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
    )
}

@Composable
private fun AdminDrawerNavItem(
    spec: NavItemSpec,
    selected: Boolean,
    onClick: () -> Unit
) {
    NavigationDrawerItem(
        label = { Text(stringResource(spec.labelRes)) },
        icon = { Icon(spec.icon, contentDescription = null) },
        badge = if (spec.badgeCount > 0) {
            {
                Badge(containerColor = LoadxAccentOrange, contentColor = Color.White) {
                    Text(spec.badgeCount.toString())
                }
            }
        } else {
            null
        },
        selected = selected,
        onClick = onClick,
        modifier = Modifier
            .padding(NavigationDrawerItemDefaults.ItemPadding)
            .testTag("admin_drawer_item_${spec.section.name}")
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminNotificationsSheet(
    uiState: AdminDashboardUiState,
    onDismiss: () -> Unit,
    onNavigateSection: (AdminSection) -> Unit,
    onMarkRead: (String) -> Unit
) {
    val loadxColors = LocalLoadxColors.current
    val pendingVehicles = uiState.vehicleChangeRequests.count { it.resolvedStatus() == ChangeRequestStatus.PENDING }
    val newComplaints = uiState.complaints.count { it.resolvedStatus() == ComplaintStatus.NEW }
    val openTickets = uiState.supportTickets.count { it.resolvedStatus() == SupportTicketStatus.OPEN }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.exec_notifications_title),
                style = MaterialTheme.typography.titleLarge
            )

            // Live Pending Queue Shortcuts
            if (pendingVehicles > 0) {
                NotificationShortcutCard(
                    title = stringResource(R.string.exec_pending_vehicle_reqs),
                    count = pendingVehicles,
                    color = loadxColors.accentOrange,
                    onClick = { onNavigateSection(AdminSection.VEHICLES) }
                )
            }
            if (newComplaints > 0) {
                NotificationShortcutCard(
                    title = stringResource(R.string.exec_pending_complaints),
                    count = newComplaints,
                    color = MaterialTheme.colorScheme.error,
                    onClick = { onNavigateSection(AdminSection.COMPLAINTS) }
                )
            }
            if (openTickets > 0) {
                NotificationShortcutCard(
                    title = stringResource(R.string.exec_pending_tickets),
                    count = openTickets,
                    color = MaterialTheme.colorScheme.primary,
                    onClick = { onNavigateSection(AdminSection.SUPPORT) }
                )
            }

            if (uiState.notifications.isEmpty() && pendingVehicles == 0 && newComplaints == 0 && openTickets == 0) {
                Text(
                    text = stringResource(R.string.exec_notifications_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                uiState.notifications.take(10).forEach { notif ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { if (!notif.read) onMarkRead(notif.id) },
                        colors = CardDefaults.cardColors(
                            containerColor = if (notif.read) {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            } else {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                            }
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = notif.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(text = notif.message, style = MaterialTheme.typography.bodySmall)
                            Text(
                                text = formatTimestamp(notif.createdAt),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun NotificationShortcutCard(
    title: String,
    count: Int,
    color: Color,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            AdminStatusChip(label = count.toString(), color = color)
        }
    }
}

@StringRes
private fun sectionTitleRes(section: AdminSection): Int = when (section) {
    AdminSection.DASHBOARD -> R.string.exec_nav_dashboard
    AdminSection.USERS -> R.string.exec_nav_users
    AdminSection.VEHICLES -> R.string.exec_nav_vehicles
    AdminSection.OPERATIONS -> R.string.exec_nav_operations
    AdminSection.FINANCE -> R.string.exec_nav_finance
    AdminSection.COMPLAINTS -> R.string.exec_nav_complaints
    AdminSection.SUPPORT -> R.string.exec_nav_support
    AdminSection.ACTIVITY_LOG -> R.string.exec_nav_activity_log
    AdminSection.SYSTEM_HEALTH -> R.string.exec_nav_system_health
    AdminSection.BACKUPS -> R.string.exec_nav_backups
    AdminSection.SETTINGS -> R.string.exec_nav_settings
}
