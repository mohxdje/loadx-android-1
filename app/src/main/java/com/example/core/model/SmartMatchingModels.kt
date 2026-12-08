package com.example.core.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class SmartMatchRouteType(val firestoreValue: String) {
    EXACT_RETURN("EXACT_RETURN"),
    PARTIAL_ROUTE("PARTIAL_ROUTE"),
    EXACT_DIRECT("EXACT_DIRECT"),
    GENERAL_COMPATIBLE("GENERAL_COMPATIBLE");

    companion object {
        fun fromFirestore(value: String?): SmartMatchRouteType =
            entries.firstOrNull { it.firestoreValue == value?.trim()?.uppercase() } ?: GENERAL_COMPATIBLE
    }
}

enum class MatchIncompatibilityReason {
    VEHICLE_NOT_APPROVED,
    VEHICLE_UNAVAILABLE,
    DRIVER_UNAVAILABLE,
    NO_COMPATIBLE_VEHICLE,
    INSUFFICIENT_CAPACITY,
    INCOMPATIBLE_VEHICLE_CATEGORY,
    DIMENSIONS_EXCEED_VEHICLE,
    DATE_MISMATCH,
    REQUEST_NOT_OPEN,
    DUPLICATE_OFFER_EXISTS
}

data class MatchingWeights(
    val routeWeight: Double = 0.35,
    val vehicleCategoryWeight: Double = 0.20,
    val capacityWeight: Double = 0.20,
    val dateWeight: Double = 0.15,
    val cargoCategoryWeight: Double = 0.10
) {
    fun normalized(): MatchingWeights {
        val r = routeWeight.coerceAtLeast(0.0)
        val v = vehicleCategoryWeight.coerceAtLeast(0.0)
        val c = capacityWeight.coerceAtLeast(0.0)
        val d = dateWeight.coerceAtLeast(0.0)
        val g = cargoCategoryWeight.coerceAtLeast(0.0)
        val sum = r + v + c + d + g
        if (sum <= 0.0) return MatchingWeights()
        return MatchingWeights(
            routeWeight = r / sum,
            vehicleCategoryWeight = v / sum,
            capacityWeight = c / sum,
            dateWeight = d / sum,
            cargoCategoryWeight = g / sum
        )
    }
}

data class MatchScoreBreakdown(
    val totalScore: Int = 0,
    val routePoints: Int = 0,
    val maxRoutePoints: Int = 35,
    val vehicleCategoryPoints: Int = 0,
    val maxVehicleCategoryPoints: Int = 20,
    val capacityPoints: Int = 0,
    val maxCapacityPoints: Int = 20,
    val datePoints: Int = 0,
    val maxDatePoints: Int = 15,
    val cargoCategoryPoints: Int = 0,
    val maxCargoCategoryPoints: Int = 10
)

data class SmartCargoMatch(
    val operation: Operation,
    val matchScore: Int,
    val routeType: SmartMatchRouteType,
    val scoreBreakdown: MatchScoreBreakdown,
    val matchedTrip: Operation?,
    val compatibleVehicles: List<Vehicle>,
    val recommendedVehicle: Vehicle?,
    val existingDriverOffer: CargoOffer?,
    val isCompatible: Boolean,
    val incompatibilityReasons: List<MatchIncompatibilityReason>,
    val isSaved: Boolean
) {
    val isReturnMatch: Boolean
        get() = routeType == SmartMatchRouteType.EXACT_RETURN ||
            (routeType == SmartMatchRouteType.PARTIAL_ROUTE && matchedTrip != null)

    val canSendOffer: Boolean
        get() = isCompatible &&
            existingDriverOffer == null &&
            recommendedVehicle != null &&
            operation.resolvedType() == OperationTypeCategory.TRANSPORT_REQUEST &&
            operation.resolvedStatus() == OperationStatus.REQUESTED

    val canDirectAccept: Boolean
        get() = canSendOffer &&
            operation.agreedCashAmountDzd > 0.0 &&
            operation.acceptedOfferId.isBlank()
}

data class DriverSmartMatchFilter(
    val routeType: SmartMatchRouteType? = null,
    val wilayaQuery: String = "",
    val cargoCategory: CargoCategory? = null,
    val minScore: Int = 0,
    val savedOnly: Boolean = false,
    val compatibleOnly: Boolean = true
)

@Keep
@IgnoreExtraProperties
data class SavedCargoMatch(
    @DocumentId val id: String = "",
    val operationId: String = "",
    val driverUid: String = "",
    val cargoTitle: String = "",
    val originWilaya: String = "",
    val destinationWilaya: String = "",
    val matchScore: Int = 0,
    val routeType: String = SmartMatchRouteType.GENERAL_COMPATIBLE.firestoreValue,
    val agreedCashAmountDzd: Double = 0.0,
    val weightKg: Double = 0.0,
    @ServerTimestamp val savedAt: Timestamp? = null
) {
    fun resolvedRouteType(): SmartMatchRouteType = SmartMatchRouteType.fromFirestore(routeType)
}
