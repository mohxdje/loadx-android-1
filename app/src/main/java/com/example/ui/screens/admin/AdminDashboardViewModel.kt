package com.example.ui.screens.admin

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.core.model.AccountStatus
import com.example.core.model.AccountType
import com.example.core.model.AdminSection
import com.example.core.model.AuthenticatedSession
import com.example.core.model.BackupRecord
import com.example.core.model.CommissionRecord
import com.example.core.model.Complaint
import com.example.core.model.ComplaintStatus
import com.example.core.model.Operation
import com.example.core.model.OperationStatus
import com.example.core.model.SupportTicket
import com.example.core.model.SupportTicketStatus
import com.example.core.model.UserProfile
import com.example.core.model.Vehicle
import com.example.core.model.VehicleChangeRequest
import com.example.core.model.VehicleStatus
import com.example.data.AdminDashboardRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AdminDashboardViewModel(
    private val adminSession: AuthenticatedSession.ExecutiveAdmin,
    private val repository: AdminDashboardRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdminDashboardUiState())
    val uiState: StateFlow<AdminDashboardUiState> = _uiState.asStateFlow()

    init {
        startObservers()
        refreshSystemHealth()
    }

    private fun startObservers() {
        viewModelScope.launch {
            repository.observeUsers().collect { res -> _uiState.update { it.copy(usersStream = res) } }
        }
        viewModelScope.launch {
            repository.observeVehicles().collect { res -> _uiState.update { it.copy(vehiclesStream = res) } }
        }
        viewModelScope.launch {
            repository.observeVehicleChangeRequests().collect { res ->
                _uiState.update { it.copy(vehicleChangeRequestsStream = res) }
            }
        }
        viewModelScope.launch {
            repository.observeOperations().collect { res -> _uiState.update { it.copy(operationsStream = res) } }
        }
        viewModelScope.launch {
            repository.observeCommissionRecords().collect { res ->
                _uiState.update { it.copy(commissionsStream = res) }
            }
        }
        viewModelScope.launch {
            repository.observeComplaints().collect { res -> _uiState.update { it.copy(complaintsStream = res) } }
        }
        viewModelScope.launch {
            repository.observeSupportTickets().collect { res ->
                _uiState.update { it.copy(supportTicketsStream = res) }
            }
        }
        viewModelScope.launch {
            repository.observeActivityLogs().collect { res ->
                _uiState.update { it.copy(activityLogsStream = res) }
            }
        }
        viewModelScope.launch {
            repository.observeSystemEvents().collect { res ->
                _uiState.update { it.copy(systemEventsStream = res) }
            }
        }
        viewModelScope.launch {
            repository.observeBackups().collect { res -> _uiState.update { it.copy(backupsStream = res) } }
        }
        viewModelScope.launch {
            repository.observeBackupJobs().collect { res ->
                _uiState.update { it.copy(backupJobsStream = res) }
            }
        }
        viewModelScope.launch {
            repository.observeAdminNotifications().collect { res ->
                _uiState.update { it.copy(notificationsStream = res) }
            }
        }
    }

    fun selectSection(section: AdminSection) {
        _uiState.update {
            it.copy(
                currentSection = section,
                feedbackMessageRes = null,
                feedbackErrorDetail = null
            )
        }
        if (section == AdminSection.SYSTEM_HEALTH) {
            refreshSystemHealth()
        }
    }

    fun clearFeedback() {
        _uiState.update { it.copy(feedbackMessageRes = null, feedbackErrorDetail = null) }
    }

    fun onUserSearchChanged(query: String) {
        _uiState.update { it.copy(userSearchQuery = query) }
    }

    fun onUserAccountTypeFilterSelected(accountType: AccountType?) {
        _uiState.update { it.copy(userAccountTypeFilter = accountType) }
    }

    fun onOperationTabSelected(tabIndex: Int) {
        _uiState.update { it.copy(operationTabIndex = tabIndex) }
    }

    fun onComplaintFilterSelected(status: ComplaintStatus?) {
        _uiState.update { it.copy(complaintFilter = status) }
    }

    fun onSupportFilterSelected(status: SupportTicketStatus?) {
        _uiState.update { it.copy(supportFilter = status) }
    }

    fun refreshSystemHealth() {
        viewModelScope.launch {
            _uiState.update { it.copy(isProbingHealth = true) }
            val probeResults = repository.probeSystemHealth(adminSession)
            _uiState.update {
                it.copy(
                    serviceHealthList = probeResults,
                    isProbingHealth = false
                )
            }
        }
    }

    fun updateUserStatus(
        user: UserProfile,
        newStatus: AccountStatus,
        reason: String,
        notificationTitle: String,
        notificationMessage: String
    ) {
        runAction(successRes = R.string.admin_action_success_user) {
            repository.updateUserAccountStatus(
                admin = adminSession,
                user = user,
                newStatus = newStatus,
                reason = reason,
                notificationTitle = notificationTitle,
                notificationMessage = notificationMessage
            )
        }
    }

    fun reviewVehicleChangeRequest(
        request: VehicleChangeRequest,
        approve: Boolean,
        reason: String,
        notificationTitle: String,
        notificationMessage: String
    ) {
        runAction(successRes = R.string.admin_action_success_vehicle) {
            repository.reviewVehicleChangeRequest(
                admin = adminSession,
                request = request,
                approve = approve,
                reason = reason,
                notificationTitle = notificationTitle,
                notificationMessage = notificationMessage
            )
        }
    }

    fun reviewVehicleStatus(
        vehicle: Vehicle,
        newStatus: VehicleStatus,
        reason: String,
        notificationTitle: String,
        notificationMessage: String
    ) {
        runAction(successRes = R.string.admin_action_success_vehicle) {
            repository.reviewVehicleStatus(
                admin = adminSession,
                vehicle = vehicle,
                newStatus = newStatus,
                reason = reason,
                notificationTitle = notificationTitle,
                notificationMessage = notificationMessage
            )
        }
    }

    fun updateOperationInvestigation(
        operation: Operation,
        investigationNotes: String,
        newStatus: OperationStatus?,
        reason: String
    ) {
        runAction(successRes = R.string.admin_action_success_operation) {
            repository.updateOperationInvestigation(
                admin = adminSession,
                operation = operation,
                investigationNotes = investigationNotes,
                newStatus = newStatus,
                reason = reason
            )
        }
    }

    fun markCommissionCollected(record: CommissionRecord, reason: String) {
        runAction(successRes = R.string.admin_action_success_finance) {
            repository.markCommissionCollected(
                admin = adminSession,
                record = record,
                reason = reason
            )
        }
    }

    fun updateComplaintDecision(
        complaint: Complaint,
        newStatus: ComplaintStatus,
        responseMessage: String,
        decisionNote: String,
        notificationTitle: String
    ) {
        runAction(successRes = R.string.admin_action_success_complaint) {
            repository.updateComplaintDecision(
                admin = adminSession,
                complaint = complaint,
                newStatus = newStatus,
                responseMessage = responseMessage,
                decisionNote = decisionNote,
                notificationTitle = notificationTitle
            )
        }
    }

    fun updateSupportTicket(
        ticket: SupportTicket,
        newStatus: SupportTicketStatus,
        replyMessage: String,
        reason: String,
        notificationTitle: String
    ) {
        runAction(successRes = R.string.admin_action_success_support) {
            repository.updateSupportTicket(
                admin = adminSession,
                ticket = ticket,
                newStatus = newStatus,
                replyMessage = replyMessage,
                reason = reason,
                notificationTitle = notificationTitle
            )
        }
    }

    fun requestBackupCreation(reason: String) {
        runAction(successRes = R.string.admin_action_success_backup_job) {
            repository.queueBackendBackupJob(
                admin = adminSession,
                jobType = "CREATE_BACKUP",
                targetBackupId = null,
                schedule = "WEEKLY",
                reason = reason
            )
        }
    }

    fun requestBackupRestore(backup: BackupRecord, reason: String) {
        runAction(successRes = R.string.admin_action_success_backup_job) {
            repository.queueBackendBackupJob(
                admin = adminSession,
                jobType = "RESTORE_BACKUP",
                targetBackupId = backup.id,
                schedule = backup.schedule,
                reason = reason
            )
        }
    }

    fun markNotificationRead(notificationId: String) {
        viewModelScope.launch {
            repository.markAdminNotificationRead(adminSession, notificationId)
        }
    }

    private fun runAction(
        @StringRes successRes: Int,
        block: suspend () -> Result<Unit>
    ) {
        if (_uiState.value.isActionRunning) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isActionRunning = true,
                    feedbackMessageRes = null,
                    feedbackErrorDetail = null
                )
            }
            val result = block()
            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isActionRunning = false,
                            feedbackMessageRes = successRes,
                            feedbackIsError = false,
                            feedbackErrorDetail = null
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isActionRunning = false,
                            feedbackMessageRes = R.string.admin_action_error,
                            feedbackIsError = true,
                            feedbackErrorDetail = error.localizedMessage
                        )
                    }
                }
            )
        }
    }
}

class AdminDashboardViewModelFactory(
    private val adminSession: AuthenticatedSession.ExecutiveAdmin,
    private val repository: AdminDashboardRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(AdminDashboardViewModel::class.java)) {
            return AdminDashboardViewModel(adminSession, repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
