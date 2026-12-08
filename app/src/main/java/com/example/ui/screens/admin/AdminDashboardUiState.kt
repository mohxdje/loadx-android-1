package com.example.ui.screens.admin

import androidx.annotation.StringRes
import com.example.core.model.AccountType
import com.example.core.model.AdminActivityLog
import com.example.core.model.AdminNotification
import com.example.core.model.AdminSection
import com.example.core.model.BackupJob
import com.example.core.model.BackupRecord
import com.example.core.model.CommissionPaymentStatus
import com.example.core.model.CommissionRecord
import com.example.core.model.Complaint
import com.example.core.model.ComplaintStatus
import com.example.core.model.DashboardMetrics
import com.example.core.model.MonthlyFinancialReport
import com.example.core.model.Operation
import com.example.core.model.OperationStatus
import com.example.core.model.OperationTypeCategory
import com.example.core.model.SupportTicket
import com.example.core.model.SupportTicketStatus
import com.example.core.model.SystemEvent
import com.example.core.model.SystemServiceHealth
import com.example.core.model.UserProfile
import com.example.core.model.Vehicle
import com.example.core.model.VehicleChangeRequest
import com.example.data.StreamResult

data class AdminDashboardUiState(
    val currentSection: AdminSection = AdminSection.DASHBOARD,
    val usersStream: StreamResult<UserProfile> = StreamResult.Loading,
    val vehiclesStream: StreamResult<Vehicle> = StreamResult.Loading,
    val vehicleChangeRequestsStream: StreamResult<VehicleChangeRequest> = StreamResult.Loading,
    val operationsStream: StreamResult<Operation> = StreamResult.Loading,
    val commissionsStream: StreamResult<CommissionRecord> = StreamResult.Loading,
    val complaintsStream: StreamResult<Complaint> = StreamResult.Loading,
    val supportTicketsStream: StreamResult<SupportTicket> = StreamResult.Loading,
    val activityLogsStream: StreamResult<AdminActivityLog> = StreamResult.Loading,
    val systemEventsStream: StreamResult<SystemEvent> = StreamResult.Loading,
    val backupsStream: StreamResult<BackupRecord> = StreamResult.Loading,
    val backupJobsStream: StreamResult<BackupJob> = StreamResult.Loading,
    val notificationsStream: StreamResult<AdminNotification> = StreamResult.Loading,
    val serviceHealthList: List<SystemServiceHealth> = emptyList(),
    val isProbingHealth: Boolean = false,
    val userSearchQuery: String = "",
    val userAccountTypeFilter: AccountType? = null,
    val operationTabIndex: Int = 0,
    val complaintFilter: ComplaintStatus? = ComplaintStatus.NEW,
    val supportFilter: SupportTicketStatus? = null,
    val isActionRunning: Boolean = false,
    @StringRes val feedbackMessageRes: Int? = null,
    val feedbackIsError: Boolean = false,
    val feedbackErrorDetail: String? = null
) {
    val users: List<UserProfile>
        get() = (usersStream as? StreamResult.Data)?.items.orEmpty()
    val vehicles: List<Vehicle>
        get() = (vehiclesStream as? StreamResult.Data)?.items.orEmpty()
    val vehicleChangeRequests: List<VehicleChangeRequest>
        get() = (vehicleChangeRequestsStream as? StreamResult.Data)?.items.orEmpty()
    val operations: List<Operation>
        get() = (operationsStream as? StreamResult.Data)?.items.orEmpty()
    val commissions: List<CommissionRecord>
        get() = (commissionsStream as? StreamResult.Data)?.items.orEmpty()
    val complaints: List<Complaint>
        get() = (complaintsStream as? StreamResult.Data)?.items.orEmpty()
    val supportTickets: List<SupportTicket>
        get() = (supportTicketsStream as? StreamResult.Data)?.items.orEmpty()
    val activityLogs: List<AdminActivityLog>
        get() = (activityLogsStream as? StreamResult.Data)?.items.orEmpty()
    val systemEvents: List<SystemEvent>
        get() = (systemEventsStream as? StreamResult.Data)?.items.orEmpty()
    val backups: List<BackupRecord>
        get() = (backupsStream as? StreamResult.Data)?.items.orEmpty()
    val backupJobs: List<BackupJob>
        get() = (backupJobsStream as? StreamResult.Data)?.items.orEmpty()
    val notifications: List<AdminNotification>
        get() = (notificationsStream as? StreamResult.Data)?.items.orEmpty()

    val unreadNotificationsCount: Int
        get() = notifications.count { !it.read } +
            vehicleChangeRequests.count { it.resolvedStatus().name == "PENDING" } +
            complaints.count { it.resolvedStatus() == ComplaintStatus.NEW } +
            supportTickets.count { it.resolvedStatus() == SupportTicketStatus.OPEN }

    val metrics: DashboardMetrics
        get() = AdminMetricsCalculator.computeDashboardMetrics(
            users = users,
            vehicles = vehicles,
            operations = operations,
            commissions = commissions
        )

    val monthlyFinancialReports: List<MonthlyFinancialReport>
        get() = AdminMetricsCalculator.computeMonthlyFinancialReports(commissions)
}

object AdminMetricsCalculator {

    fun computeDashboardMetrics(
        users: List<UserProfile>,
        vehicles: List<Vehicle>,
        operations: List<Operation>,
        commissions: List<CommissionRecord>
    ): DashboardMetrics {
        val confirmedCommissions = commissions.filter { it.confirmedByBothParties }
        val totalCommissions = confirmedCommissions.sumOf { it.commissionAmountDzd }
        val collectedCommissions = confirmedCommissions
            .filter { it.resolvedPaymentStatus() == CommissionPaymentStatus.COLLECTED }
            .sumOf { it.commissionAmountDzd }
        val outstandingCommissions = confirmedCommissions
            .filter { it.resolvedPaymentStatus() == CommissionPaymentStatus.OUTSTANDING }
            .sumOf { it.commissionAmountDzd }

        return DashboardMetrics(
            totalUsers = users.size,
            totalDrivers = users.count { it.resolvedAccountType() == AccountType.DRIVER },
            totalMerchants = users.count { it.resolvedAccountType() == AccountType.MERCHANT },
            totalCustomers = users.count { it.resolvedAccountType() == AccountType.CUSTOMER },
            totalVehicles = vehicles.size,
            activeTransportRequests = operations.count {
                it.resolvedType() == OperationTypeCategory.TRANSPORT_REQUEST &&
                    it.resolvedStatus() == OperationStatus.REQUESTED
            },
            activeTrips = operations.count {
                it.resolvedStatus() in setOf(
                    OperationStatus.PUBLISHED,
                    OperationStatus.ACCEPTED,
                    OperationStatus.ACTIVE
                )
            },
            completedTrips = operations.count { it.resolvedStatus() == OperationStatus.COMPLETED },
            cancelledOperations = operations.count { it.resolvedStatus() == OperationStatus.CANCELLED },
            totalPlatformCommissionsDzd = totalCommissions,
            collectedCommissionsDzd = collectedCommissions,
            outstandingCommissionsDzd = outstandingCommissions
        )
    }

    fun computeMonthlyFinancialReports(
        commissions: List<CommissionRecord>
    ): List<MonthlyFinancialReport> {
        return commissions
            .filter { it.confirmedByBothParties && it.billingMonth.isNotBlank() }
            .groupBy { it.billingMonth }
            .entries
            .sortedByDescending { it.key }
            .map { (month, records) ->
                val driverTotal = records
                    .filter { it.resolvedPayerRole() == AccountType.DRIVER }
                    .sumOf { it.commissionAmountDzd }
                val merchantTotal = records
                    .filter { it.resolvedPayerRole() == AccountType.MERCHANT }
                    .sumOf { it.commissionAmountDzd }
                val collected = records
                    .filter { it.resolvedPaymentStatus() == CommissionPaymentStatus.COLLECTED }
                    .sumOf { it.commissionAmountDzd }
                val outstanding = records
                    .filter { it.resolvedPaymentStatus() == CommissionPaymentStatus.OUTSTANDING }
                    .sumOf { it.commissionAmountDzd }

                MonthlyFinancialReport(
                    billingMonth = month,
                    driverCommissionsDzd = driverTotal,
                    merchantCommissionsDzd = merchantTotal,
                    totalCommissionsDzd = driverTotal + merchantTotal,
                    collectedDzd = collected,
                    outstandingDzd = outstanding,
                    confirmedOperationsCount = records.size
                )
            }
    }

    fun filterUsers(
        users: List<UserProfile>,
        query: String,
        accountTypeFilter: AccountType?
    ): List<UserProfile> {
        val cleanQuery = query.trim().lowercase()
        return users.filter { user ->
            val matchesRole = accountTypeFilter == null || user.resolvedAccountType() == accountTypeFilter
            val matchesQuery = cleanQuery.isEmpty() ||
                user.fullName.lowercase().contains(cleanQuery) ||
                user.email.lowercase().contains(cleanQuery) ||
                user.phoneNumber.lowercase().contains(cleanQuery)
            matchesRole && matchesQuery
        }
    }
}
