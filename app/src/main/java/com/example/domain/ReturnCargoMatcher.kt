package com.example.domain

import com.example.core.model.AlgerianWilayas
import com.example.core.model.CargoOffer
import com.example.core.model.CargoOpportunityItem
import com.example.core.model.CommissionPaymentStatus
import com.example.core.model.CommissionRecord
import com.example.core.model.DriverEarningsSummary
import com.example.core.model.MonthlyDriverCommissionSummary
import com.example.core.model.OfferDirection
import com.example.core.model.OfferIncompatibilityReason
import com.example.core.model.OfferStatus
import com.example.core.model.Operation
import com.example.core.model.OperationStatus
import com.example.core.model.OperationTypeCategory
import com.example.core.model.ReturnCargoMatchDetail
import com.example.core.model.Vehicle
import com.example.core.model.VehicleAvailabilityStatus
import com.example.core.model.VehicleCategory
import com.example.core.model.VehicleStatus
import kotlin.math.roundToLong

object ReturnCargoMatcher {

    private const val DAY_MILLIS = 86_400_000L

    /**
     * Evaluates open cargo requests against the driver's real published/active trips and vehicles.
     * Clearly separates deterministic return-corridor matches from standard cargo opportunities
     * and enforces duplicate-offer and vehicle-compatibility guards.
     */
    fun classifyOpportunities(
        openCargoRequests: List<Operation>,
        driverTrips: List<Operation>,
        driverVehicles: List<Vehicle>,
        driverOffers: List<CargoOffer>
    ): List<CargoOpportunityItem> {
        val activeTrips = driverTrips.filter { trip ->
            trip.resolvedType() == OperationTypeCategory.PUBLISHED_TRIP &&
                trip.resolvedStatus() in setOf(OperationStatus.PUBLISHED, OperationStatus.ACTIVE)
        }
        val usableVehicles = driverVehicles.filter { vehicle ->
            vehicle.resolvedStatus() != VehicleStatus.SUSPENDED &&
                vehicle.resolvedStatus() != VehicleStatus.REJECTED &&
                vehicle.resolvedAvailability() != VehicleAvailabilityStatus.MAINTENANCE &&
                vehicle.resolvedAvailability() != VehicleAvailabilityStatus.UNAVAILABLE
        }
        val offersByOpId = driverOffers
            .filter {
                it.resolvedDirection() == OfferDirection.DRIVER_TO_CARGO &&
                    it.resolvedStatus() != OfferStatus.WITHDRAWN
            }
            .associateBy { it.operationId }

        return openCargoRequests
            .filter {
                it.resolvedType() == OperationTypeCategory.TRANSPORT_REQUEST &&
                    it.resolvedStatus() == OperationStatus.REQUESTED
            }
            .map { cargo ->
                val requiredWeight = cargo.weightKg.coerceAtLeast(0.0)
                val requiredCategory = cargo.requiredVehicleCategory.takeIf { it.isNotBlank() }
                    ?.let { VehicleCategory.fromFirestoreOrType(it) }

                val categoryMatches = if (requiredCategory == null) {
                    usableVehicles
                } else {
                    usableVehicles.filter { it.resolvedCategory() == requiredCategory }
                }

                val compatibleVehicles = categoryMatches.filter { vehicle ->
                    requiredWeight <= 0.0 || vehicle.resolvedAvailableCapacityKg() >= requiredWeight
                }

                val matchDetail = findBestReturnMatch(
                    cargo = cargo,
                    activeTrips = activeTrips,
                    driverVehicles = usableVehicles,
                    requiredWeight = requiredWeight,
                    requiredCategory = requiredCategory
                )

                val existingOffer = offersByOpId[cargo.id]
                val incompatibility = when {
                    existingOffer != null -> OfferIncompatibilityReason.DUPLICATE_OFFER_EXISTS
                    usableVehicles.isEmpty() -> OfferIncompatibilityReason.NO_ELIGIBLE_VEHICLE
                    categoryMatches.isEmpty() -> OfferIncompatibilityReason.INCOMPATIBLE_CATEGORY
                    compatibleVehicles.isEmpty() -> OfferIncompatibilityReason.INSUFFICIENT_CAPACITY
                    else -> null
                }

                CargoOpportunityItem(
                    operation = cargo,
                    isReturnMatch = matchDetail != null,
                    matchDetail = matchDetail,
                    existingDriverOffer = existingOffer,
                    compatibleVehicles = compatibleVehicles,
                    incompatibilityReason = incompatibility
                )
            }
            .sortedWith(
                compareByDescending<CargoOpportunityItem> { it.isReturnMatch }
                    .thenByDescending { it.matchDetail?.score ?: 0 }
                    .thenByDescending { it.canSubmitOffer }
                    .thenByDescending { it.operation.agreedCashAmountDzd }
            )
    }

    fun validateOfferSubmission(
        cargo: Operation,
        vehicle: Vehicle,
        proposedPriceDzd: Double,
        existingOffers: List<CargoOffer>
    ): OfferIncompatibilityReason? {
        if (cargo.resolvedType() != OperationTypeCategory.TRANSPORT_REQUEST ||
            cargo.resolvedStatus() != OperationStatus.REQUESTED
        ) {
            return OfferIncompatibilityReason.CARGO_NO_LONGER_OPEN
        }
        val duplicateExists = existingOffers.any { offer ->
            offer.operationId == cargo.id &&
                offer.resolvedDirection() == OfferDirection.DRIVER_TO_CARGO &&
                offer.resolvedStatus() != OfferStatus.WITHDRAWN
        }
        if (duplicateExists) {
            return OfferIncompatibilityReason.DUPLICATE_OFFER_EXISTS
        }
        if (vehicle.resolvedStatus() == VehicleStatus.SUSPENDED ||
            vehicle.resolvedStatus() == VehicleStatus.REJECTED ||
            vehicle.resolvedAvailability() == VehicleAvailabilityStatus.MAINTENANCE ||
            vehicle.resolvedAvailability() == VehicleAvailabilityStatus.UNAVAILABLE
        ) {
            return OfferIncompatibilityReason.NO_ELIGIBLE_VEHICLE
        }
        val requiredCatRaw = cargo.requiredVehicleCategory
        if (requiredCatRaw.isNotBlank()) {
            val requiredCat = VehicleCategory.fromFirestoreOrType(requiredCatRaw)
            if (vehicle.resolvedCategory() != requiredCat) {
                return OfferIncompatibilityReason.INCOMPATIBLE_CATEGORY
            }
        }
        if (cargo.weightKg > 0.0 && vehicle.resolvedAvailableCapacityKg() < cargo.weightKg) {
            return OfferIncompatibilityReason.INSUFFICIENT_CAPACITY
        }
        if (proposedPriceDzd <= 0.0) {
            return OfferIncompatibilityReason.CARGO_NO_LONGER_OPEN
        }
        return null
    }

    private fun findBestReturnMatch(
        cargo: Operation,
        activeTrips: List<Operation>,
        driverVehicles: List<Vehicle>,
        requiredWeight: Double,
        requiredCategory: VehicleCategory?
    ): ReturnCargoMatchDetail? {
        val cargoOrigin = AlgerianWilayas.normalize(cargo.originWilaya)
        val cargoDest = AlgerianWilayas.normalize(cargo.destinationWilaya)
        if (cargoOrigin.isBlank() || cargoDest.isBlank()) return null

        val vehiclesById = driverVehicles.associateBy { it.id }

        val candidates = activeTrips.mapNotNull { trip ->
            val tripOrigin = AlgerianWilayas.normalize(trip.originWilaya)
            val tripDest = AlgerianWilayas.normalize(trip.destinationWilaya)
            if (tripOrigin.isBlank() || tripDest.isBlank()) return@mapNotNull null

            // Return cargo means picking up near the trip's destination and heading back toward the trip's origin
            val returnOriginAligned = tripDest.equals(cargoOrigin, ignoreCase = true)
            val returnDestAligned = tripOrigin.equals(cargoDest, ignoreCase = true)
            if (!returnOriginAligned) return@mapNotNull null

            val vehicle = vehiclesById[trip.vehicleId]
            val tripCapacity = trip.availableCapacityKg
                ?: vehicle?.resolvedAvailableCapacityKg()
                ?: 0.0
            val capacityOk = requiredWeight <= 0.0 || tripCapacity >= requiredWeight

            val vehicleCat = trip.vehicleCategory
                .takeIf { it.isNotBlank() }
                ?.let { VehicleCategory.fromFirestoreOrType(it) }
                ?: vehicle?.resolvedCategory()

            val categoryOk = requiredCategory == null || vehicleCat == requiredCategory

            val cargoDate = cargo.preferredDateMillis
            val tripDep = trip.departureDateMillis
            val tripRet = trip.returnDateMillis
            val dateOk = when {
                cargoDate == null || tripRet == null -> true
                tripDep != null -> cargoDate in (tripDep - DAY_MILLIS)..(tripRet + DAY_MILLIS * 2)
                else -> cargoDate <= (tripRet + DAY_MILLIS * 2)
            }

            if (!capacityOk || !categoryOk || !dateOk) return@mapNotNull null

            var score = 50
            if (returnDestAligned) score += 35
            if (cargoDate != null && tripRet != null) score += 10
            if (vehicle?.resolvedStatus() == VehicleStatus.APPROVED) score += 5

            ReturnCargoMatchDetail(
                matchedTripId = trip.id,
                matchedTripRoute = "${trip.originWilaya} -> ${trip.destinationWilaya}",
                matchedVehicleId = trip.vehicleId,
                matchedVehicleLabel = trip.vehiclePlate.ifBlank { vehicle?.plateNumber ?: trip.vehicleCategory },
                routeReversedExact = returnDestAligned,
                dateCompatible = dateOk,
                capacityCompatible = capacityOk,
                vehicleCategoryCompatible = categoryOk,
                score = score
            )
        }

        return candidates.maxByOrNull { it.score }
    }

    /**
     * Reuses the same deterministic Phase 4 return-corridor logic for Merchant driver search:
     * when a cargo request (or departure/destination filter) is provided, drivers with active
     * return-direction trips (trip.destination == cargo.origin, prioritizing trip.origin == cargo.destination)
     * are scored and ranked ahead of standard available drivers and approved vehicles.
     */
    fun matchDriversAndTripsForCargo(
        driverProfiles: List<com.example.core.model.DriverPublicProfile>,
        approvedVehicles: List<Vehicle>,
        publishedTrips: List<Operation>,
        filter: com.example.core.model.DriverSearchFilter,
        selectedCargo: Operation?
    ): List<com.example.core.model.DriverSearchMatch> =
        SmartMatchingEngine.evaluateCompatibleDriversForCargo(
            driverProfiles = driverProfiles,
            allVehicles = approvedVehicles,
            publishedTrips = publishedTrips,
            filter = filter,
            selectedCargo = selectedCargo,
            includeIncompatible = false
        )
}

object DriverFinanceCalculator {
    const val DRIVER_COMMISSION_RATE = 0.15

    fun calculateDriverCommission(grossCashDzd: Double): Double {
        if (grossCashDzd <= 0.0) return 0.0
        return ((grossCashDzd * DRIVER_COMMISSION_RATE) * 100.0).roundToLong() / 100.0
    }

    fun summarize(
        driverOperations: List<Operation>,
        commissionRecords: List<CommissionRecord>
    ): Pair<DriverEarningsSummary, List<MonthlyDriverCommissionSummary>> {
        val driverJobs = driverOperations.filter {
            it.resolvedType() == OperationTypeCategory.SHIPMENT &&
                it.resolvedStatus() != OperationStatus.CANCELLED
        }
        val completedJobs = driverJobs.filter { it.resolvedStatus() == OperationStatus.COMPLETED }
        val pendingJobs = driverJobs.filter {
            it.resolvedStatus() in setOf(OperationStatus.ACCEPTED, OperationStatus.ACTIVE)
        }

        val totalCash = completedJobs.sumOf { it.agreedCashAmountDzd.coerceAtLeast(0.0) }
        val pendingCash = pendingJobs.sumOf { it.agreedCashAmountDzd.coerceAtLeast(0.0) }

        val driverRecords = commissionRecords.filter { it.commissionRate > 0.0 }
        val totalAccrued = if (driverRecords.isNotEmpty()) {
            driverRecords.sumOf { it.commissionAmountDzd.coerceAtLeast(0.0) }
        } else {
            completedJobs
                .filter { it.isDualConfirmed() }
                .sumOf {
                    if (it.commissionAmountDzd > 0.0) it.commissionAmountDzd
                    else calculateDriverCommission(it.agreedCashAmountDzd)
                }
        }
        val collected = driverRecords
            .filter { it.resolvedPaymentStatus() == CommissionPaymentStatus.COLLECTED }
            .sumOf { it.commissionAmountDzd.coerceAtLeast(0.0) }
        val outstanding = (totalAccrued - collected).coerceAtLeast(0.0)

        val monthly = driverRecords
            .groupBy { it.billingMonth.ifBlank { "—" } }
            .entries
            .sortedByDescending { it.key }
            .map { (month, records) ->
                val gross = records.sumOf { it.grossCashAmountDzd.coerceAtLeast(0.0) }
                val totalComm = records.sumOf { it.commissionAmountDzd.coerceAtLeast(0.0) }
                val monthCollected = records
                    .filter { it.resolvedPaymentStatus() == CommissionPaymentStatus.COLLECTED }
                    .sumOf { it.commissionAmountDzd.coerceAtLeast(0.0) }
                MonthlyDriverCommissionSummary(
                    billingMonth = month,
                    jobsCount = records.size,
                    grossCashDzd = gross,
                    commissionRate = DRIVER_COMMISSION_RATE,
                    commissionDzd = totalComm,
                    collectedDzd = monthCollected,
                    outstandingDzd = (totalComm - monthCollected).coerceAtLeast(0.0)
                )
            }

        val summary = DriverEarningsSummary(
            completedJobsCount = completedJobs.size,
            pendingJobsCount = pendingJobs.size,
            totalCashEarningsDzd = totalCash,
            pendingCashEarningsDzd = pendingCash,
            totalCommissionAccruedDzd = totalAccrued,
            totalCommissionCollectedDzd = collected,
            outstandingCommissionDzd = outstanding,
            netDriverTakeHomeDzd = (totalCash - totalAccrued).coerceAtLeast(0.0)
        )
        return summary to monthly
    }
}

object MerchantFinanceCalculator {
    const val MERCHANT_COMMISSION_RATE = 0.10

    fun calculateMerchantCommission(grossCashDzd: Double): Double {
        if (grossCashDzd <= 0.0) return 0.0
        return ((grossCashDzd * MERCHANT_COMMISSION_RATE) * 100.0).roundToLong() / 100.0
    }

    fun summarize(
        merchantOperations: List<Operation>,
        pendingOffersCount: Int,
        commissionRecords: List<CommissionRecord>,
        currentBillingMonth: String
    ): Pair<com.example.core.model.MerchantSpendingSummary, List<com.example.core.model.MonthlyMerchantCommissionSummary>> {
        val requests = merchantOperations.filter { it.resolvedType() == OperationTypeCategory.TRANSPORT_REQUEST }
        val shipments = merchantOperations.filter { it.resolvedType() == OperationTypeCategory.SHIPMENT }

        val publishedRequests = requests.count { it.resolvedStatus() == OperationStatus.REQUESTED }
        val activeShipments = shipments.filter {
            it.resolvedStatus() in setOf(OperationStatus.ACCEPTED, OperationStatus.ACTIVE)
        }
        val completedShipments = shipments.filter { it.resolvedStatus() == OperationStatus.COMPLETED }
        val cancelledOps = merchantOperations.count { it.resolvedStatus() == OperationStatus.CANCELLED }

        val completedCosts = completedShipments.sumOf { it.agreedCashAmountDzd.coerceAtLeast(0.0) }
        val pendingTx = activeShipments.sumOf { it.agreedCashAmountDzd.coerceAtLeast(0.0) }

        val currentMonthGross = completedShipments
            .filter {
                val month = it.billingMonth.ifBlank {
                    it.completedAt?.toDate()?.let { date ->
                        java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US).format(date)
                    }.orEmpty()
                }
                month == currentBillingMonth
            }
            .sumOf { it.agreedCashAmountDzd.coerceAtLeast(0.0) }

        val merchantRecords = commissionRecords.filter {
            it.resolvedPayerRole() == com.example.core.model.AccountType.MERCHANT &&
                it.commissionRate > 0.0 &&
                it.confirmedByBothParties
        }

        val totalAccrued = if (merchantRecords.isNotEmpty()) {
            merchantRecords.sumOf { it.commissionAmountDzd.coerceAtLeast(0.0) }
        } else {
            completedShipments
                .filter { it.isDualConfirmed() }
                .sumOf { calculateMerchantCommission(it.agreedCashAmountDzd) }
        }

        // Never fabricate collected commission amounts when no authoritative COLLECTED CommissionRecord exists
        val collected = merchantRecords
            .filter { it.resolvedPaymentStatus() == CommissionPaymentStatus.COLLECTED }
            .sumOf { it.commissionAmountDzd.coerceAtLeast(0.0) }
        val outstanding = (totalAccrued - collected).coerceAtLeast(0.0)

        val monthly = if (merchantRecords.isNotEmpty()) {
            merchantRecords
                .groupBy { it.billingMonth.ifBlank { currentBillingMonth } }
                .entries
                .sortedByDescending { it.key }
                .map { (month, records) ->
                    val gross = records.sumOf { it.grossCashAmountDzd.coerceAtLeast(0.0) }
                    val comm = records.sumOf { it.commissionAmountDzd.coerceAtLeast(0.0) }
                    val monthCollected = records
                        .filter { it.resolvedPaymentStatus() == CommissionPaymentStatus.COLLECTED }
                        .sumOf { it.commissionAmountDzd.coerceAtLeast(0.0) }
                    com.example.core.model.MonthlyMerchantCommissionSummary(
                        billingMonth = month,
                        shipmentsCount = records.size,
                        grossCashSpentDzd = gross,
                        commissionRate = MERCHANT_COMMISSION_RATE,
                        commissionDzd = comm,
                        collectedDzd = monthCollected,
                        outstandingDzd = (comm - monthCollected).coerceAtLeast(0.0)
                    )
                }
        } else {
            completedShipments
                .filter { it.isDualConfirmed() }
                .groupBy {
                    it.billingMonth.ifBlank {
                        it.completedAt?.toDate()?.let { date ->
                            java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US).format(date)
                        } ?: currentBillingMonth
                    }
                }
                .entries
                .sortedByDescending { it.key }
                .map { (month, ops) ->
                    val gross = ops.sumOf { it.agreedCashAmountDzd.coerceAtLeast(0.0) }
                    val comm = ops.sumOf { calculateMerchantCommission(it.agreedCashAmountDzd) }
                    com.example.core.model.MonthlyMerchantCommissionSummary(
                        billingMonth = month,
                        shipmentsCount = ops.size,
                        grossCashSpentDzd = gross,
                        commissionRate = MERCHANT_COMMISSION_RATE,
                        commissionDzd = comm,
                        collectedDzd = 0.0,
                        outstandingDzd = comm
                    )
                }
        }

        val currentMonthCommission = monthly
            .firstOrNull { it.billingMonth == currentBillingMonth }
            ?.commissionDzd ?: 0.0
        val currentMonthSpending = currentMonthGross + currentMonthCommission

        val summary = com.example.core.model.MerchantSpendingSummary(
            publishedRequestsCount = publishedRequests,
            pendingOffersCount = pendingOffersCount,
            activeShipmentsCount = activeShipments.size,
            completedShipmentsCount = completedShipments.size,
            cancelledRequestsCount = cancelledOps,
            totalCashSpentDzd = completedCosts + totalAccrued,
            completedCostsDzd = completedCosts,
            pendingTransactionsDzd = pendingTx,
            totalCommissionAccruedDzd = totalAccrued,
            totalCommissionCollectedDzd = collected,
            outstandingCommissionDzd = outstanding,
            currentMonthSpendingDzd = currentMonthSpending
        )
        return summary to monthly
    }
}

object CustomerFinanceCalculator {

    fun summarize(
        customerOperations: List<Operation>,
        pendingOffersCount: Int,
        currentBillingMonth: String
    ): Pair<com.example.core.model.CustomerFinanceSummary, List<com.example.core.model.MonthlyCustomerSpendingSummary>> {
        val requests = customerOperations.filter { it.resolvedType() == OperationTypeCategory.TRANSPORT_REQUEST }
        val shipments = customerOperations.filter { it.resolvedType() == OperationTypeCategory.SHIPMENT }

        val activeRequestsCount = requests.count { it.resolvedStatus() == OperationStatus.REQUESTED }
        val acceptedShipments = shipments.filter { it.resolvedStatus() == OperationStatus.ACCEPTED }
        val activeShipments = shipments.filter { it.resolvedStatus() == OperationStatus.ACTIVE }
        val pendingShipments = acceptedShipments + activeShipments
        val completedDeliveries = shipments.filter { it.resolvedStatus() == OperationStatus.COMPLETED }
        val cancelledRequestsCount = customerOperations.count { it.resolvedStatus() == OperationStatus.CANCELLED }

        val completedDeliveryCosts = completedDeliveries.sumOf { it.agreedCashAmountDzd.coerceAtLeast(0.0) }
        val pendingDeliveryCosts = pendingShipments.sumOf { it.agreedCashAmountDzd.coerceAtLeast(0.0) }

        val monthly = completedDeliveries
            .groupBy { op ->
                op.billingMonth.ifBlank {
                    (op.completedAt ?: op.updatedAt ?: op.createdAt)?.toDate()?.let { date ->
                        java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US).format(date)
                    } ?: currentBillingMonth
                }
            }
            .entries
            .sortedByDescending { it.key }
            .map { (month, ops) ->
                com.example.core.model.MonthlyCustomerSpendingSummary(
                    billingMonth = month,
                    deliveriesCount = ops.size,
                    totalCashSpentDzd = ops.sumOf { it.agreedCashAmountDzd.coerceAtLeast(0.0) }
                )
            }

        val currentMonthSpending = monthly
            .firstOrNull { it.billingMonth == currentBillingMonth }
            ?.totalCashSpentDzd ?: 0.0

        val summary = com.example.core.model.CustomerFinanceSummary(
            activeRequestsCount = activeRequestsCount,
            pendingOffersCount = pendingOffersCount,
            acceptedShipmentsCount = acceptedShipments.size,
            activeShipmentsCount = activeShipments.size,
            completedDeliveriesCount = completedDeliveries.size,
            cancelledRequestsCount = cancelledRequestsCount,
            totalTransportationSpendingDzd = completedDeliveryCosts,
            completedDeliveryCostsDzd = completedDeliveryCosts,
            pendingDeliveryCostsDzd = pendingDeliveryCosts,
            currentMonthSpendingDzd = currentMonthSpending
        )
        return summary to monthly
    }
}

