package com.example.core.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class MerchantSection {
    HOME,
    CARGO,
    DRIVERS,
    OFFERS,
    SHIPMENTS,
    FINANCE,
    MESSAGES,
    NOTIFICATIONS,
    PROFILE
}

enum class CargoCategory(val firestoreValue: String) {
    FOOD_BEVERAGE("FOOD_BEVERAGE"),
    CONSTRUCTION("CONSTRUCTION"),
    RETAIL_TEXTILE("RETAIL_TEXTILE"),
    ELECTRONICS("ELECTRONICS"),
    AGRICULTURE("AGRICULTURE"),
    PHARMACEUTICAL("PHARMACEUTICAL"),
    INDUSTRIAL("INDUSTRIAL"),
    FURNITURE("FURNITURE"),
    OTHER("OTHER");

    companion object {
        fun fromFirestore(value: String?): CargoCategory =
            entries.firstOrNull { it.firestoreValue == value?.trim()?.uppercase() } ?: OTHER
    }
}

@Keep
@IgnoreExtraProperties
data class DriverPublicProfile(
    @DocumentId val id: String = "",
    val driverUid: String = "",
    val fullName: String = "",
    val photoUrl: String = "",
    val availabilityStatus: String = DriverAvailabilityStatus.AVAILABLE.firestoreValue,
    val verified: Boolean = false,
    val rating: Double = 0.0,
    val ratingsCount: Int = 0,
    val completedOperationsCount: Int = 0,
    val currentLatitude: Double? = null,
    val currentLongitude: Double? = null,
    val currentLocationLabel: String = "",
    val locationSharingEnabled: Boolean = false,
    @ServerTimestamp val locationUpdatedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedUid(): String = driverUid.ifBlank { id }
    fun resolvedAvailability(): DriverAvailabilityStatus =
        DriverAvailabilityStatus.fromFirestore(availabilityStatus)

    fun hasSharedLocation(): Boolean =
        locationSharingEnabled && CoordinateValidator.isValidCoordinate(currentLatitude, currentLongitude)
}

data class DriverSearchFilter(
    val departureWilaya: String = "",
    val destinationWilaya: String = "",
    val targetDateMillis: Long? = null,
    val vehicleCategory: VehicleCategory? = null,
    val minCapacityKg: Double = 0.0,
    val availabilityOnly: Boolean = false,
    val verifiedOnly: Boolean = false,
    val minRating: Double = 0.0,
    val selectedCargoId: String = ""
)

data class DriverSearchMatch(
    val driverUid: String,
    val driverName: String,
    val photoUrl: String,
    val availabilityStatus: DriverAvailabilityStatus,
    val verified: Boolean,
    val rating: Double,
    val ratingsCount: Int,
    val completedOperationsCount: Int,
    val vehicles: List<Vehicle>,
    val activeTrips: List<Operation>,
    val returnMatchDetail: ReturnCargoMatchDetail?,
    val isReturnMatch: Boolean,
    val matchScore: Int,
    val routeType: SmartMatchRouteType = SmartMatchRouteType.GENERAL_COMPATIBLE,
    val scoreBreakdown: MatchScoreBreakdown = MatchScoreBreakdown(),
    val isCompatible: Boolean = true,
    val incompatibilityReasons: List<MatchIncompatibilityReason> = emptyList(),
    val matchedTrip: Operation? = null
) {
    val bestVehicle: Vehicle?
        get() = vehicles.maxByOrNull { it.resolvedAvailableCapacityKg() }
}

data class MerchantSpendingSummary(
    val publishedRequestsCount: Int = 0,
    val pendingOffersCount: Int = 0,
    val activeShipmentsCount: Int = 0,
    val completedShipmentsCount: Int = 0,
    val cancelledRequestsCount: Int = 0,
    val totalCashSpentDzd: Double = 0.0,
    val completedCostsDzd: Double = 0.0,
    val pendingTransactionsDzd: Double = 0.0,
    val totalCommissionAccruedDzd: Double = 0.0,
    val totalCommissionCollectedDzd: Double = 0.0,
    val outstandingCommissionDzd: Double = 0.0,
    val currentMonthSpendingDzd: Double = 0.0
)

data class MonthlyMerchantCommissionSummary(
    val billingMonth: String,
    val shipmentsCount: Int,
    val grossCashSpentDzd: Double,
    val commissionRate: Double,
    val commissionDzd: Double,
    val collectedDzd: Double,
    val outstandingDzd: Double
)

data class CargoRequestDraft(
    val cargoTitle: String = "",
    val cargoDescription: String = "",
    val cargoCategory: CargoCategory = CargoCategory.OTHER,
    val originWilaya: String = "",
    val originCity: String = "",
    val pickupAddress: String = "",
    val destinationWilaya: String = "",
    val destinationCity: String = "",
    val deliveryAddress: String = "",
    val weightKg: Double = 0.0,
    val lengthCm: Double = 0.0,
    val widthCm: Double = 0.0,
    val heightCm: Double = 0.0,
    val packageCount: Int = 0,
    val requiredVehicleCategory: VehicleCategory = VehicleCategory.VAN,
    val preferredDateMillis: Long? = null,
    val deliveryDeadlineMillis: Long? = null,
    val agreedCashAmountDzd: Double = 0.0,
    val specialInstructions: String = "",
    val cargoImageUrls: List<String> = emptyList(),
    val pickupLatitude: Double? = null,
    val pickupLongitude: Double? = null,
    val destinationLatitude: Double? = null,
    val destinationLongitude: Double? = null,
    val estimatedDistanceKm: Double? = null,
    val estimatedDurationMinutes: Int? = null,
    val encodedPolyline: String = ""
)

enum class CargoValidationError {
    TITLE_REQUIRED,
    DESCRIPTION_REQUIRED,
    ORIGIN_WILAYA_REQUIRED,
    ORIGIN_CITY_REQUIRED,
    PICKUP_ADDRESS_REQUIRED,
    DESTINATION_WILAYA_REQUIRED,
    DESTINATION_CITY_REQUIRED,
    DELIVERY_ADDRESS_REQUIRED,
    INVALID_WEIGHT,
    INVALID_DIMENSIONS,
    INVALID_PACKAGE_COUNT,
    PREFERRED_DATE_REQUIRED,
    DELIVERY_DEADLINE_REQUIRED,
    DEADLINE_BEFORE_PREFERRED,
    INVALID_PRICE
}

object CargoRequestValidator {
    fun validate(draft: CargoRequestDraft): CargoValidationError? {
        if (draft.cargoTitle.trim().length < 2) return CargoValidationError.TITLE_REQUIRED
        if (draft.cargoDescription.trim().length < 3) return CargoValidationError.DESCRIPTION_REQUIRED
        if (draft.originWilaya.trim().length < 2) return CargoValidationError.ORIGIN_WILAYA_REQUIRED
        if (draft.originCity.trim().length < 2) return CargoValidationError.ORIGIN_CITY_REQUIRED
        if (draft.pickupAddress.trim().length < 3) return CargoValidationError.PICKUP_ADDRESS_REQUIRED
        if (draft.destinationWilaya.trim().length < 2) return CargoValidationError.DESTINATION_WILAYA_REQUIRED
        if (draft.destinationCity.trim().length < 2) return CargoValidationError.DESTINATION_CITY_REQUIRED
        if (draft.deliveryAddress.trim().length < 3) return CargoValidationError.DELIVERY_ADDRESS_REQUIRED
        if (draft.weightKg <= 0.0) return CargoValidationError.INVALID_WEIGHT
        if (draft.lengthCm <= 0.0 || draft.widthCm <= 0.0 || draft.heightCm <= 0.0) {
            return CargoValidationError.INVALID_DIMENSIONS
        }
        if (draft.packageCount <= 0) return CargoValidationError.INVALID_PACKAGE_COUNT
        val preferred = draft.preferredDateMillis ?: return CargoValidationError.PREFERRED_DATE_REQUIRED
        val deadline = draft.deliveryDeadlineMillis ?: return CargoValidationError.DELIVERY_DEADLINE_REQUIRED
        if (deadline < preferred) return CargoValidationError.DEADLINE_BEFORE_PREFERRED
        if (draft.agreedCashAmountDzd <= 0.0) return CargoValidationError.INVALID_PRICE
        return null
    }
}
