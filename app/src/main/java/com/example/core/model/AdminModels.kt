package com.example.core.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AdminSection {
    DASHBOARD,
    USERS,
    VEHICLES,
    OPERATIONS,
    FINANCE,
    COMPLAINTS,
    SUPPORT,
    ACTIVITY_LOG,
    SYSTEM_HEALTH,
    BACKUPS,
    SETTINGS
}

enum class VehicleStatus(val firestoreValue: String) {
    PENDING("PENDING"),
    APPROVED("APPROVED"),
    REJECTED("REJECTED"),
    SUSPENDED("SUSPENDED");

    companion object {
        fun fromFirestore(value: String?): VehicleStatus =
            entries.firstOrNull { it.firestoreValue == value } ?: PENDING
    }
}

enum class ChangeRequestStatus(val firestoreValue: String) {
    PENDING("PENDING"),
    APPROVED("APPROVED"),
    REJECTED("REJECTED");

    companion object {
        fun fromFirestore(value: String?): ChangeRequestStatus =
            entries.firstOrNull { it.firestoreValue == value } ?: PENDING
    }
}

enum class OperationTypeCategory(val firestoreValue: String) {
    TRANSPORT_REQUEST("TRANSPORT_REQUEST"),
    PUBLISHED_TRIP("PUBLISHED_TRIP"),
    SHIPMENT("SHIPMENT");

    companion object {
        fun fromFirestore(value: String?): OperationTypeCategory =
            entries.firstOrNull { it.firestoreValue == value } ?: TRANSPORT_REQUEST
    }
}

enum class OperationStatus(val firestoreValue: String) {
    REQUESTED("REQUESTED"),
    PUBLISHED("PUBLISHED"),
    ACCEPTED("ACCEPTED"),
    ACTIVE("ACTIVE"),
    COMPLETED("COMPLETED"),
    CANCELLED("CANCELLED");

    companion object {
        fun fromFirestore(value: String?): OperationStatus =
            entries.firstOrNull { it.firestoreValue == value } ?: REQUESTED
    }
}

enum class CommissionPaymentStatus(val firestoreValue: String) {
    OUTSTANDING("OUTSTANDING"),
    COLLECTED("COLLECTED");

    companion object {
        fun fromFirestore(value: String?): CommissionPaymentStatus =
            entries.firstOrNull { it.firestoreValue == value } ?: OUTSTANDING
    }
}

enum class ComplaintStatus(val firestoreValue: String) {
    NEW("NEW"),
    UNDER_REVIEW("UNDER_REVIEW"),
    RESOLVED("RESOLVED"),
    REJECTED("REJECTED");

    companion object {
        fun fromFirestore(value: String?): ComplaintStatus =
            entries.firstOrNull { it.firestoreValue == value } ?: NEW
    }
}

enum class SupportTicketStatus(val firestoreValue: String) {
    OPEN("OPEN"),
    IN_PROGRESS("IN_PROGRESS"),
    RESOLVED("RESOLVED"),
    CLOSED("CLOSED");

    companion object {
        fun fromFirestore(value: String?): SupportTicketStatus =
            entries.firstOrNull { it.firestoreValue == value } ?: OPEN
    }
}

enum class TicketPriority(val firestoreValue: String) {
    LOW("LOW"),
    MEDIUM("MEDIUM"),
    HIGH("HIGH"),
    URGENT("URGENT");

    companion object {
        fun fromFirestore(value: String?): TicketPriority =
            entries.firstOrNull { it.firestoreValue == value } ?: MEDIUM
    }
}

enum class ServiceStatus(val firestoreValue: String) {
    OPERATIONAL("OPERATIONAL"),
    DEGRADED("DEGRADED"),
    OUTAGE("OUTAGE"),
    UNVERIFIED("UNVERIFIED");

    companion object {
        fun fromFirestore(value: String?): ServiceStatus =
            entries.firstOrNull { it.firestoreValue == value } ?: UNVERIFIED
    }
}

enum class FirebaseServiceKey(val firestoreValue: String) {
    AUTH("AUTH"),
    FIRESTORE("FIRESTORE"),
    STORAGE("STORAGE"),
    FCM("FCM");

    companion object {
        fun fromFirestore(value: String?): FirebaseServiceKey =
            entries.firstOrNull { it.firestoreValue == value } ?: FIRESTORE
    }
}

@Keep
@IgnoreExtraProperties
data class Vehicle(
    @DocumentId val id: String = "",
    val driverUid: String = "",
    val driverName: String = "",
    val plateNumber: String = "",
    val registrationInfo: String = "",
    val vehicleCategory: String = "",
    val vehicleType: String = "",
    val brandModel: String = "",
    val year: Int = 0,
    val capacityKg: Double = 0.0,
    val maxCapacityKg: Double? = null,
    val availableCapacityKg: Double? = null,
    val availabilityStatus: String = "AVAILABLE",
    val imageUrls: List<String> = emptyList(),
    val status: String = VehicleStatus.PENDING.firestoreValue,
    val rejectionReason: String = "",
    val reviewedByUid: String = "",
    @ServerTimestamp val reviewedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedStatus(): VehicleStatus = VehicleStatus.fromFirestore(status)
    fun resolvedMaxCapacityKg(): Double = maxCapacityKg ?: capacityKg
    fun resolvedAvailableCapacityKg(): Double {
        val maxCap = resolvedMaxCapacityKg().takeIf { it > 0.0 } ?: (availableCapacityKg ?: 0.0)
        return (availableCapacityKg ?: maxCap).coerceIn(0.0, maxCap)
    }
    fun resolvedCategory(): VehicleCategory =
        VehicleCategory.fromFirestoreOrType(vehicleCategory.ifBlank { vehicleType })
    fun resolvedAvailability(): VehicleAvailabilityStatus =
        VehicleAvailabilityStatus.fromFirestore(availabilityStatus)
}

@Keep
@IgnoreExtraProperties
data class VehicleChangeRequest(
    @DocumentId val id: String = "",
    val vehicleId: String = "",
    val driverUid: String = "",
    val driverName: String = "",
    val requestedPlateNumber: String = "",
    val requestedVehicleType: String = "",
    val requestedBrandModel: String = "",
    val requestedCapacityKg: Double = 0.0,
    val requestedImageUrls: List<String> = emptyList(),
    val changeSummary: String = "",
    val status: String = ChangeRequestStatus.PENDING.firestoreValue,
    val rejectionReason: String = "",
    val reviewedByUid: String = "",
    val reviewedByRole: String = "",
    @ServerTimestamp val reviewedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedStatus(): ChangeRequestStatus = ChangeRequestStatus.fromFirestore(status)
}

@Keep
@IgnoreExtraProperties
data class Operation(
    @DocumentId val id: String = "",
    val type: String = OperationTypeCategory.TRANSPORT_REQUEST.firestoreValue,
    val status: String = OperationStatus.REQUESTED.firestoreValue,
    val customerUid: String = "",
    val customerName: String = "",
    val merchantUid: String = "",
    val merchantName: String = "",
    val driverUid: String = "",
    val driverName: String = "",
    val vehicleId: String = "",
    val vehicleCategory: String = "",
    val vehiclePlate: String = "",
    val originWilaya: String = "",
    val originCity: String = "",
    val pickupAddress: String = "",
    val pickupLatitude: Double? = null,
    val pickupLongitude: Double? = null,
    val destinationWilaya: String = "",
    val destinationCity: String = "",
    val deliveryAddress: String = "",
    val destinationLatitude: Double? = null,
    val destinationLongitude: Double? = null,
    val estimatedDistanceKm: Double? = null,
    val estimatedDurationMinutes: Int? = null,
    val encodedPolyline: String = "",
    val departureDateMillis: Long? = null,
    val returnDateMillis: Long? = null,
    val availableCapacityKg: Double? = null,
    val cargoTitle: String = "",
    val cargoCategory: String = "",
    val cargoDescription: String = "",
    val weightKg: Double = 0.0,
    val cargoLengthCm: Double? = null,
    val cargoWidthCm: Double? = null,
    val cargoHeightCm: Double? = null,
    val packageCount: Int? = null,
    val cargoImageUrls: List<String> = emptyList(),
    val requiredVehicleCategory: String = "",
    val preferredDateMillis: Long? = null,
    val deliveryDeadlineMillis: Long? = null,
    val acceptedOfferId: String = "",
    val specialInstructions: String = "",
    val notes: String = "",
    val agreedCashAmountDzd: Double = 0.0,
    val driverConfirmedCompletion: Boolean = false,
    val counterpartyConfirmedCompletion: Boolean = false,
    val payerRole: String = "",
    val commissionRate: Double = 0.0,
    val commissionAmountDzd: Double = 0.0,
    val commissionStatus: String = "NOT_APPLICABLE",
    val billingMonth: String = "",
    val hasProblemReport: Boolean = false,
    val problemReportNote: String = "",
    val adminInvestigationNotes: String = "",
    val cancellationReason: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    @ServerTimestamp val completedAt: Timestamp? = null
) {
    fun resolvedType(): OperationTypeCategory = OperationTypeCategory.fromFirestore(type)
    fun resolvedStatus(): OperationStatus = OperationStatus.fromFirestore(status)
    fun isDualConfirmed(): Boolean = driverConfirmedCompletion && counterpartyConfirmedCompletion
    fun counterpartyUid(): String = merchantUid.ifBlank { customerUid }
    fun counterpartyName(): String = merchantName.ifBlank { customerName }
    fun counterpartyRole(): AccountType =
        if (merchantUid.isNotBlank()) AccountType.MERCHANT else AccountType.CUSTOMER

    fun resolvedPickupCoord(): GeoPointCoord? =
        if (CoordinateValidator.isValidCoordinate(pickupLatitude, pickupLongitude)) {
            GeoPointCoord(pickupLatitude!!, pickupLongitude!!)
        } else {
            AlgerianWilayas.coordinatesFor(originWilaya)
        }

    fun resolvedDestinationCoord(): GeoPointCoord? =
        if (CoordinateValidator.isValidCoordinate(destinationLatitude, destinationLongitude)) {
            GeoPointCoord(destinationLatitude!!, destinationLongitude!!)
        } else {
            AlgerianWilayas.coordinatesFor(destinationWilaya)
        }

    fun hasExplicitCoordinates(): Boolean =
        CoordinateValidator.isValidCoordinate(pickupLatitude, pickupLongitude) &&
            CoordinateValidator.isValidCoordinate(destinationLatitude, destinationLongitude)

    fun hasRouteMetrics(): Boolean =
        (estimatedDistanceKm ?: 0.0) > 0.0 || (estimatedDurationMinutes ?: 0) > 0
}

@Keep
@IgnoreExtraProperties
data class CommissionRecord(
    @DocumentId val id: String = "",
    val operationId: String = "",
    val payerUid: String = "",
    val payerName: String = "",
    val payerRole: String = AccountType.DRIVER.firestoreValue,
    val billingMonth: String = "",
    val grossCashAmountDzd: Double = 0.0,
    val commissionRate: Double = 0.15,
    val commissionAmountDzd: Double = 0.0,
    val paymentStatus: String = CommissionPaymentStatus.OUTSTANDING.firestoreValue,
    val confirmedByBothParties: Boolean = false,
    @ServerTimestamp val collectedAt: Timestamp? = null,
    val recordedByAdminUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedPaymentStatus(): CommissionPaymentStatus =
        CommissionPaymentStatus.fromFirestore(paymentStatus)
    fun resolvedPayerRole(): AccountType =
        AccountType.fromFirestore(payerRole) ?: AccountType.DRIVER
}

@Keep
@IgnoreExtraProperties
data class Complaint(
    @DocumentId val id: String = "",
    val reporterUid: String = "",
    val reporterName: String = "",
    val reporterRole: String = "",
    val againstUid: String = "",
    val againstName: String = "",
    val operationId: String = "",
    val subject: String = "",
    val description: String = "",
    val attachmentUrls: List<String> = emptyList(),
    val status: String = ComplaintStatus.NEW.firestoreValue,
    val adminResponse: String = "",
    val decisionNote: String = "",
    val handledByUid: String = "",
    val handledByRole: String = "",
    @ServerTimestamp val handledAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedStatus(): ComplaintStatus = ComplaintStatus.fromFirestore(status)
}

@Keep
@IgnoreExtraProperties
data class SupportTicket(
    @DocumentId val id: String = "",
    val userUid: String = "",
    val userName: String = "",
    val userEmail: String = "",
    val userRole: String = "",
    val category: String = "",
    val priority: String = TicketPriority.MEDIUM.firestoreValue,
    val subject: String = "",
    val message: String = "",
    val attachmentUrls: List<String> = emptyList(),
    val status: String = SupportTicketStatus.OPEN.firestoreValue,
    val adminReply: String = "",
    val assignedAdminUid: String = "",
    val assignedAdminRole: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedStatus(): SupportTicketStatus = SupportTicketStatus.fromFirestore(status)
    fun resolvedPriority(): TicketPriority = TicketPriority.fromFirestore(priority)
}

@Keep
@IgnoreExtraProperties
data class AdminActivityLog(
    @DocumentId val id: String = "",
    val adminUid: String = "",
    val adminName: String = "",
    val adminRole: String = "",
    val actionPerformed: String = "",
    val targetCollection: String = "",
    val targetDocumentId: String = "",
    val targetLabel: String = "",
    val reason: String = "",
    val result: String = "SUCCESS",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SystemServiceHealth(
    @DocumentId val id: String = "",
    val serviceKey: String = FirebaseServiceKey.FIRESTORE.firestoreValue,
    val status: String = ServiceStatus.UNVERIFIED.firestoreValue,
    val latencyMs: Long? = null,
    val lastError: String = "",
    val diagnosticNote: String = "",
    @ServerTimestamp val checkedAt: Timestamp? = null
) {
    fun resolvedKey(): FirebaseServiceKey = FirebaseServiceKey.fromFirestore(serviceKey)
    fun resolvedStatus(): ServiceStatus = ServiceStatus.fromFirestore(status)
}

@Keep
@IgnoreExtraProperties
data class SystemEvent(
    @DocumentId val id: String = "",
    val serviceKey: String = "",
    val severity: String = "INFO",
    val message: String = "",
    val detail: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BackupRecord(
    @DocumentId val id: String = "",
    val schedule: String = "WEEKLY",
    val retentionDays: Int = 365,
    val status: String = "COMPLETED",
    val storageUri: String = "",
    val documentCount: Int = 0,
    val errorMessage: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val expiresAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BackupJob(
    @DocumentId val id: String = "",
    val jobType: String = "CREATE_BACKUP",
    val targetBackupId: String = "",
    val schedule: String = "WEEKLY",
    val retentionDays: Int = 365,
    val status: String = "PENDING_BACKEND_EXECUTION",
    val reason: String = "",
    val requestedByUid: String = "",
    val requestedByRole: String = "",
    val errorMessage: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminNotification(
    @DocumentId val id: String = "",
    val title: String = "",
    val message: String = "",
    val category: String = "",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class DashboardMetrics(
    val totalUsers: Int = 0,
    val totalDrivers: Int = 0,
    val totalMerchants: Int = 0,
    val totalCustomers: Int = 0,
    val totalVehicles: Int = 0,
    val activeTransportRequests: Int = 0,
    val activeTrips: Int = 0,
    val completedTrips: Int = 0,
    val cancelledOperations: Int = 0,
    val totalPlatformCommissionsDzd: Double = 0.0,
    val collectedCommissionsDzd: Double = 0.0,
    val outstandingCommissionsDzd: Double = 0.0
)

data class MonthlyFinancialReport(
    val billingMonth: String,
    val driverCommissionsDzd: Double,
    val merchantCommissionsDzd: Double,
    val totalCommissionsDzd: Double,
    val collectedDzd: Double,
    val outstandingDzd: Double,
    val confirmedOperationsCount: Int
)
