package com.example.domain

import com.example.core.model.AlgerianWilayas
import com.example.core.model.CargoCategory
import com.example.core.model.CargoOffer
import com.example.core.model.CargoRequestDraft
import com.example.core.model.DriverAvailabilityStatus
import com.example.core.model.DriverPublicProfile
import com.example.core.model.DriverSearchFilter
import com.example.core.model.DriverSearchMatch
import com.example.core.model.GeoPointCoord
import com.example.core.model.MatchIncompatibilityReason
import com.example.core.model.MatchScoreBreakdown
import com.example.core.model.MatchingWeights
import com.example.core.model.OfferDirection
import com.example.core.model.OfferStatus
import com.example.core.model.Operation
import com.example.core.model.OperationStatus
import com.example.core.model.OperationTypeCategory
import com.example.core.model.ReturnCargoMatchDetail
import com.example.core.model.SmartCargoMatch
import com.example.core.model.SmartMatchRouteType
import com.example.core.model.Vehicle
import com.example.core.model.VehicleAvailabilityStatus
import com.example.core.model.VehicleCategory
import com.example.core.model.VehicleStatus
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Deterministic Phase 8 Smart Matching Engine.
 *
 * Enforces hard compatibility gates (approval, availability, capacity, interior dimensions,
 * vehicle category, and schedule compatibility) before ranking opportunities and drivers using
 * configurable weighted criteria totaling 0-100 points.
 *
 * Note on geometry: Wilaya/coordinate projection is used strictly for corridor classification
 * (EXACT_RETURN / PARTIAL_ROUTE / EXACT_DIRECT) and NEVER reported as driving road distance or ETA.
 */
object SmartMatchingEngine {

    private const val DAY_MILLIS = 86_400_000L
    private const val CORRIDOR_MAX_OFFSET_KM = 85.0
    private const val KM_PER_DEGREE_LAT = 111.32

    data class CargoBayDimensionsCm(
        val lengthCm: Double,
        val widthCm: Double,
        val heightCm: Double
    )

    private data class CorridorEvaluation(
        val routeType: SmartMatchRouteType,
        val routeRatio: Double,
        val dateCompatible: Boolean,
        val dateRatio: Double,
        val isReturnLeg: Boolean
    )

    private data class CandidateEvaluation(
        val vehicle: Vehicle,
        val trip: Operation?,
        val routeType: SmartMatchRouteType,
        val breakdown: MatchScoreBreakdown,
        val isCompatible: Boolean,
        val reasons: List<MatchIncompatibilityReason>,
        val isReturnLeg: Boolean
    )

    fun cargoBayLimitFor(category: VehicleCategory): CargoBayDimensionsCm = when (category) {
        VehicleCategory.PICKUP_TRUCK -> CargoBayDimensionsCm(220.0, 150.0, 140.0)
        VehicleCategory.VAN -> CargoBayDimensionsCm(260.0, 165.0, 155.0)
        VehicleCategory.RENAULT_MASTER -> CargoBayDimensionsCm(370.0, 176.0, 189.0)
        VehicleCategory.REFRIGERATED_TRUCK -> CargoBayDimensionsCm(450.0, 210.0, 210.0)
        VehicleCategory.MEDIUM_TRUCK -> CargoBayDimensionsCm(550.0, 225.0, 225.0)
        VehicleCategory.LARGE_TRUCK -> CargoBayDimensionsCm(1360.0, 245.0, 270.0)
        VehicleCategory.OTHER_COMMERCIAL -> CargoBayDimensionsCm(400.0, 190.0, 190.0)
    }

    fun dimensionsFitVehicle(cargo: Operation, category: VehicleCategory): Boolean {
        val l = cargo.cargoLengthCm?.takeIf { it > 0.0 } ?: return true
        val w = cargo.cargoWidthCm?.takeIf { it > 0.0 } ?: 0.0
        val h = cargo.cargoHeightCm?.takeIf { it > 0.0 } ?: 0.0
        val limit = cargoBayLimitFor(category)
        val floorLong = maxOf(l, w)
        val floorShort = minOf(l, w)
        val bayLong = maxOf(limit.lengthCm, limit.widthCm)
        val bayShort = minOf(limit.lengthCm, limit.widthCm)
        return floorLong <= bayLong && floorShort <= bayShort && h <= limit.heightCm
    }

    fun evaluateDriverOpportunities(
        openCargoRequests: List<Operation>,
        driverTrips: List<Operation>,
        driverVehicles: List<Vehicle>,
        driverOffers: List<CargoOffer>,
        savedOperationIds: Set<String> = emptySet(),
        weights: MatchingWeights = MatchingWeights(),
        driverAvailability: DriverAvailabilityStatus = DriverAvailabilityStatus.AVAILABLE
    ): List<SmartCargoMatch> {
        val activeTrips = driverTrips.filter { trip ->
            trip.resolvedType() == OperationTypeCategory.PUBLISHED_TRIP &&
                trip.resolvedStatus() in setOf(OperationStatus.PUBLISHED, OperationStatus.ACTIVE)
        }
        val offersByOpId = driverOffers
            .filter {
                it.resolvedDirection() == OfferDirection.DRIVER_TO_CARGO &&
                    it.resolvedStatus() != OfferStatus.WITHDRAWN
            }
            .associateBy { it.operationId }

        return openCargoRequests
            .map { cargo ->
                val existingOffer = offersByOpId[cargo.id]
                evaluateSingleCargoForDriver(
                    cargo = cargo,
                    activeTrips = activeTrips,
                    driverVehicles = driverVehicles,
                    existingOffer = existingOffer,
                    isSaved = cargo.id in savedOperationIds,
                    weights = weights,
                    driverAvailability = driverAvailability
                )
            }
            .sortedWith(
                compareByDescending<SmartCargoMatch> { it.isCompatible }
                    .thenByDescending { it.routeType == SmartMatchRouteType.EXACT_RETURN }
                    .thenByDescending { it.routeType == SmartMatchRouteType.PARTIAL_ROUTE }
                    .thenByDescending { it.matchScore }
                    .thenByDescending { it.operation.agreedCashAmountDzd }
            )
    }

    fun evaluateSingleCargoForDriver(
        cargo: Operation,
        activeTrips: List<Operation>,
        driverVehicles: List<Vehicle>,
        existingOffer: CargoOffer? = null,
        isSaved: Boolean = false,
        weights: MatchingWeights = MatchingWeights(),
        driverAvailability: DriverAvailabilityStatus = DriverAvailabilityStatus.AVAILABLE
    ): SmartCargoMatch {
        val baseFailures = mutableListOf<MatchIncompatibilityReason>()
        if (cargo.resolvedType() != OperationTypeCategory.TRANSPORT_REQUEST ||
            cargo.resolvedStatus() != OperationStatus.REQUESTED ||
            cargo.acceptedOfferId.isNotBlank()
        ) {
            baseFailures += MatchIncompatibilityReason.REQUEST_NOT_OPEN
        }
        if (driverAvailability == DriverAvailabilityStatus.UNAVAILABLE) {
            baseFailures += MatchIncompatibilityReason.DRIVER_UNAVAILABLE
        }
        if (existingOffer != null) {
            baseFailures += MatchIncompatibilityReason.DUPLICATE_OFFER_EXISTS
        }

        if (driverVehicles.isEmpty()) {
            val reasons = (baseFailures + MatchIncompatibilityReason.NO_COMPATIBLE_VEHICLE).distinct()
            return SmartCargoMatch(
                operation = cargo,
                matchScore = 0,
                routeType = SmartMatchRouteType.GENERAL_COMPATIBLE,
                scoreBreakdown = MatchScoreBreakdown(totalScore = 0),
                matchedTrip = null,
                compatibleVehicles = emptyList(),
                recommendedVehicle = null,
                existingDriverOffer = existingOffer,
                isCompatible = false,
                incompatibilityReasons = reasons,
                isSaved = isSaved
            )
        }

        val evaluations = mutableListOf<CandidateEvaluation>()
        val tripsByVehicle = activeTrips.groupBy { it.vehicleId }

        driverVehicles.forEach { vehicle ->
            val vehicleTrips = tripsByVehicle[vehicle.id].orEmpty()
            if (vehicleTrips.isNotEmpty()) {
                vehicleTrips.forEach { trip ->
                    evaluations += evaluateVehicleTripPair(
                        cargo = cargo,
                        vehicle = vehicle,
                        trip = trip,
                        weights = weights,
                        baseFailures = baseFailures
                    )
                }
            }
            // Always also evaluate the standalone available vehicle option when no trip constrains it
            evaluations += evaluateVehicleTripPair(
                cargo = cargo,
                vehicle = vehicle,
                trip = null,
                weights = weights,
                baseFailures = baseFailures
            )
        }

        val compatibleEvals = evaluations.filter { it.isCompatible }
        val compatibleVehicles = compatibleEvals.map { it.vehicle }.distinctBy { it.id }

        val bestEval = compatibleEvals.maxWithOrNull(
            compareBy<CandidateEvaluation> { it.trip != null && it.routeType != SmartMatchRouteType.GENERAL_COMPATIBLE }
                .thenBy { it.routeType == SmartMatchRouteType.EXACT_RETURN }
                .thenBy { it.routeType == SmartMatchRouteType.PARTIAL_ROUTE }
                .thenBy { it.breakdown.totalScore }
                .thenBy { it.vehicle.resolvedAvailableCapacityKg() }
        ) ?: evaluations.minWithOrNull(
            compareBy<CandidateEvaluation> { it.reasons.size }
                .thenByDescending { it.breakdown.totalScore }
        )!!

        val finalScore = if (bestEval.isCompatible) bestEval.breakdown.totalScore else 0
        val finalBreakdown = if (bestEval.isCompatible) {
            bestEval.breakdown
        } else {
            bestEval.breakdown.copy(totalScore = 0)
        }

        return SmartCargoMatch(
            operation = cargo,
            matchScore = finalScore,
            routeType = bestEval.routeType,
            scoreBreakdown = finalBreakdown,
            matchedTrip = bestEval.trip?.takeIf {
                bestEval.routeType != SmartMatchRouteType.GENERAL_COMPATIBLE
            },
            compatibleVehicles = compatibleVehicles,
            recommendedVehicle = if (compatibleVehicles.isNotEmpty()) bestEval.vehicle else null,
            existingDriverOffer = existingOffer,
            isCompatible = bestEval.isCompatible,
            incompatibilityReasons = bestEval.reasons,
            isSaved = isSaved
        )
    }

    fun evaluateDraftDrivers(
        draft: CargoRequestDraft,
        driverProfiles: List<DriverPublicProfile>,
        approvedVehicles: List<Vehicle>,
        publishedTrips: List<Operation>,
        weights: MatchingWeights = MatchingWeights()
    ): List<DriverSearchMatch> {
        val probe = Operation(
            id = "__draft_preview__",
            type = OperationTypeCategory.TRANSPORT_REQUEST.firestoreValue,
            status = OperationStatus.REQUESTED.firestoreValue,
            originWilaya = draft.originWilaya,
            originCity = draft.originCity,
            destinationWilaya = draft.destinationWilaya,
            destinationCity = draft.destinationCity,
            pickupLatitude = draft.pickupLatitude,
            pickupLongitude = draft.pickupLongitude,
            destinationLatitude = draft.destinationLatitude,
            destinationLongitude = draft.destinationLongitude,
            cargoCategory = draft.cargoCategory.firestoreValue,
            weightKg = draft.weightKg,
            cargoLengthCm = draft.lengthCm.takeIf { it > 0.0 },
            cargoWidthCm = draft.widthCm.takeIf { it > 0.0 },
            cargoHeightCm = draft.heightCm.takeIf { it > 0.0 },
            requiredVehicleCategory = draft.requiredVehicleCategory.firestoreValue,
            preferredDateMillis = draft.preferredDateMillis,
            deliveryDeadlineMillis = draft.deliveryDeadlineMillis,
            agreedCashAmountDzd = draft.agreedCashAmountDzd
        )
        return evaluateCompatibleDriversForCargo(
            driverProfiles = driverProfiles,
            allVehicles = approvedVehicles,
            publishedTrips = publishedTrips,
            filter = DriverSearchFilter(),
            selectedCargo = probe,
            includeIncompatible = false,
            weights = weights
        )
    }

    fun evaluateCompatibleDriversForCargo(
        driverProfiles: List<DriverPublicProfile>,
        allVehicles: List<Vehicle>,
        publishedTrips: List<Operation>,
        filter: DriverSearchFilter,
        selectedCargo: Operation?,
        includeIncompatible: Boolean = false,
        weights: MatchingWeights = MatchingWeights()
    ): List<DriverSearchMatch> {
        val activeTrips = publishedTrips.filter { trip ->
            trip.resolvedType() == OperationTypeCategory.PUBLISHED_TRIP &&
                trip.resolvedStatus() in setOf(OperationStatus.PUBLISHED, OperationStatus.ACTIVE) &&
                trip.driverUid.isNotBlank()
        }
        val approvedVehicles = allVehicles.filter {
            it.resolvedStatus() == VehicleStatus.APPROVED && it.driverUid.isNotBlank()
        }
        val vehiclesByDriver = (if (includeIncompatible) allVehicles else approvedVehicles)
            .filter { it.driverUid.isNotBlank() }
            .groupBy { it.driverUid }
        val tripsByDriver = activeTrips.groupBy { it.driverUid }
        val profileByDriver = driverProfiles.associateBy { it.resolvedUid() }

        val effectiveOrigin = selectedCargo?.originWilaya?.takeIf { it.isNotBlank() }
            ?: filter.departureWilaya
        val effectiveDest = selectedCargo?.destinationWilaya?.takeIf { it.isNotBlank() }
            ?: filter.destinationWilaya
        val effectiveWeight = when {
            filter.minCapacityKg > 0.0 -> filter.minCapacityKg
            selectedCargo != null && selectedCargo.weightKg > 0.0 -> selectedCargo.weightKg
            else -> 0.0
        }
        val effectiveCategory = filter.vehicleCategory
            ?: selectedCargo?.requiredVehicleCategory?.takeIf { it.isNotBlank() }
                ?.let { VehicleCategory.fromFirestoreOrType(it) }
        val effectiveDate = filter.targetDateMillis ?: selectedCargo?.preferredDateMillis

        val probeCargo = Operation(
            id = selectedCargo?.id ?: "__search_probe__",
            type = OperationTypeCategory.TRANSPORT_REQUEST.firestoreValue,
            status = selectedCargo?.status ?: OperationStatus.REQUESTED.firestoreValue,
            originWilaya = effectiveOrigin,
            destinationWilaya = effectiveDest,
            pickupLatitude = selectedCargo?.pickupLatitude,
            pickupLongitude = selectedCargo?.pickupLongitude,
            destinationLatitude = selectedCargo?.destinationLatitude,
            destinationLongitude = selectedCargo?.destinationLongitude,
            cargoCategory = selectedCargo?.cargoCategory.orEmpty(),
            weightKg = effectiveWeight,
            cargoLengthCm = selectedCargo?.cargoLengthCm,
            cargoWidthCm = selectedCargo?.cargoWidthCm,
            cargoHeightCm = selectedCargo?.cargoHeightCm,
            requiredVehicleCategory = effectiveCategory?.firestoreValue.orEmpty(),
            preferredDateMillis = effectiveDate,
            deliveryDeadlineMillis = selectedCargo?.deliveryDeadlineMillis,
            agreedCashAmountDzd = selectedCargo?.agreedCashAmountDzd ?: 0.0
        )

        val allDriverUids = (vehiclesByDriver.keys + tripsByDriver.keys + profileByDriver.keys)
            .filter { it.isNotBlank() }
            .distinct()

        return allDriverUids.mapNotNull { driverUid ->
            val profile = profileByDriver[driverUid]
            val vehicles = vehiclesByDriver[driverUid].orEmpty()
            val trips = tripsByDriver[driverUid].orEmpty()
            if (vehicles.isEmpty()) return@mapNotNull null

            val availability = profile?.resolvedAvailability() ?: DriverAvailabilityStatus.AVAILABLE
            val isVerified = profile?.verified ?: vehicles.any { it.resolvedStatus() == VehicleStatus.APPROVED }
            val rating = profile?.rating ?: 0.0

            if (filter.verifiedOnly && !isVerified) return@mapNotNull null
            if (filter.minRating > 0.0 && rating < filter.minRating) return@mapNotNull null
            if (filter.availabilityOnly &&
                availability != DriverAvailabilityStatus.AVAILABLE &&
                vehicles.none { it.resolvedAvailability() == VehicleAvailabilityStatus.AVAILABLE }
            ) {
                return@mapNotNull null
            }

            val smartEval = evaluateSingleCargoForDriver(
                cargo = probeCargo,
                activeTrips = trips,
                driverVehicles = vehicles,
                weights = weights,
                driverAvailability = availability
            )

            if (!includeIncompatible && !smartEval.isCompatible) {
                return@mapNotNull null
            }

            val normDep = AlgerianWilayas.normalize(filter.departureWilaya)
            val normDest = AlgerianWilayas.normalize(filter.destinationWilaya)
            if (selectedCargo == null &&
                (normDep.isNotBlank() || normDest.isNotBlank()) &&
                smartEval.routeType == SmartMatchRouteType.GENERAL_COMPATIBLE &&
                trips.isNotEmpty()
            ) {
                // If searching by trip route specifically, allow drivers without conflicting trips or with matching vehicles
                val hasMatchingRouteTrip = trips.any { trip ->
                    val tDep = AlgerianWilayas.normalize(trip.originWilaya)
                    val tDest = AlgerianWilayas.normalize(trip.destinationWilaya)
                    (normDep.isBlank() || tDep.equals(normDep, ignoreCase = true) || tDest.equals(normDep, ignoreCase = true)) &&
                        (normDest.isBlank() || tDest.equals(normDest, ignoreCase = true) || tDep.equals(normDest, ignoreCase = true))
                }
                if (!hasMatchingRouteTrip &&
                    smartEval.compatibleVehicles.none { it.resolvedAvailability() == VehicleAvailabilityStatus.AVAILABLE }
                ) {
                    return@mapNotNull null
                }
            }

            val driverName = profile?.fullName?.takeIf { it.isNotBlank() }
                ?: vehicles.firstOrNull()?.driverName?.takeIf { it.isNotBlank() }
                ?: trips.firstOrNull()?.driverName?.takeIf { it.isNotBlank() }
                ?: driverUid

            val matchedTrip = smartEval.matchedTrip
            val returnDetail = if (matchedTrip != null &&
                (smartEval.routeType == SmartMatchRouteType.EXACT_RETURN ||
                    (smartEval.routeType == SmartMatchRouteType.PARTIAL_ROUTE &&
                        AlgerianWilayas.normalize(matchedTrip.destinationWilaya)
                            .equals(AlgerianWilayas.normalize(probeCargo.originWilaya), ignoreCase = true)))
            ) {
                ReturnCargoMatchDetail(
                    matchedTripId = matchedTrip.id,
                    matchedTripRoute = "${matchedTrip.originWilaya} -> ${matchedTrip.destinationWilaya}",
                    matchedVehicleId = matchedTrip.vehicleId,
                    matchedVehicleLabel = matchedTrip.vehiclePlate.ifBlank {
                        smartEval.recommendedVehicle?.plateNumber ?: matchedTrip.vehicleCategory
                    },
                    routeReversedExact = smartEval.routeType == SmartMatchRouteType.EXACT_RETURN,
                    dateCompatible = MatchIncompatibilityReason.DATE_MISMATCH !in smartEval.incompatibilityReasons,
                    capacityCompatible = MatchIncompatibilityReason.INSUFFICIENT_CAPACITY !in smartEval.incompatibilityReasons,
                    vehicleCategoryCompatible = MatchIncompatibilityReason.INCOMPATIBLE_VEHICLE_CATEGORY !in smartEval.incompatibilityReasons,
                    score = smartEval.matchScore
                )
            } else {
                null
            }

            DriverSearchMatch(
                driverUid = driverUid,
                driverName = driverName,
                photoUrl = profile?.photoUrl.orEmpty(),
                availabilityStatus = availability,
                verified = isVerified,
                rating = rating,
                ratingsCount = profile?.ratingsCount ?: 0,
                completedOperationsCount = profile?.completedOperationsCount ?: 0,
                vehicles = smartEval.compatibleVehicles.ifEmpty { vehicles },
                activeTrips = trips,
                returnMatchDetail = returnDetail,
                isReturnMatch = smartEval.isReturnMatch,
                matchScore = smartEval.matchScore,
                routeType = smartEval.routeType,
                scoreBreakdown = smartEval.scoreBreakdown,
                isCompatible = smartEval.isCompatible,
                incompatibilityReasons = smartEval.incompatibilityReasons,
                matchedTrip = matchedTrip
            )
        }.sortedWith(
            compareByDescending<DriverSearchMatch> { it.isCompatible }
                .thenByDescending { it.routeType == SmartMatchRouteType.EXACT_RETURN }
                .thenByDescending { it.routeType == SmartMatchRouteType.PARTIAL_ROUTE }
                .thenByDescending { it.matchScore }
                .thenByDescending { it.verified }
                .thenByDescending { it.rating }
        )
    }

    private fun evaluateVehicleTripPair(
        cargo: Operation,
        vehicle: Vehicle,
        trip: Operation?,
        weights: MatchingWeights,
        baseFailures: List<MatchIncompatibilityReason>
    ): CandidateEvaluation {
        val reasons = baseFailures.toMutableList()

        if (vehicle.resolvedStatus() != VehicleStatus.APPROVED) {
            reasons += MatchIncompatibilityReason.VEHICLE_NOT_APPROVED
        }
        if (vehicle.resolvedAvailability() != VehicleAvailabilityStatus.AVAILABLE) {
            reasons += MatchIncompatibilityReason.VEHICLE_UNAVAILABLE
        }

        val requiredCategory = cargo.requiredVehicleCategory.takeIf { it.isNotBlank() }
            ?.let { VehicleCategory.fromFirestoreOrType(it) }
        val vehicleCat = vehicle.resolvedCategory()
        val categoryMatch = requiredCategory == null || vehicleCat == requiredCategory
        if (!categoryMatch) {
            reasons += MatchIncompatibilityReason.INCOMPATIBLE_VEHICLE_CATEGORY
        }

        if (!dimensionsFitVehicle(cargo, vehicleCat)) {
            reasons += MatchIncompatibilityReason.DIMENSIONS_EXCEED_VEHICLE
        }

        val vehicleCap = vehicle.resolvedAvailableCapacityKg()
        val effectiveCapacity = if (trip?.availableCapacityKg != null) {
            minOf(vehicleCap, trip.availableCapacityKg.coerceAtLeast(0.0))
        } else {
            vehicleCap
        }
        val cargoWeight = cargo.weightKg.coerceAtLeast(0.0)
        val capacityCompatible = cargoWeight <= 0.0 || effectiveCapacity >= cargoWeight
        if (!capacityCompatible) {
            reasons += MatchIncompatibilityReason.INSUFFICIENT_CAPACITY
        }

        val corridor = evaluateCorridorAndSchedule(cargo = cargo, trip = trip)
        if (!corridor.dateCompatible) {
            reasons += MatchIncompatibilityReason.DATE_MISMATCH
        }

        val vehicleCatRatio = when {
            requiredCategory != null && vehicleCat == requiredCategory -> 1.0
            requiredCategory == null -> 0.85
            else -> 0.0
        }

        val capacityRatio = when {
            !capacityCompatible || effectiveCapacity <= 0.0 -> 0.0
            cargoWeight <= 0.0 -> 0.85
            else -> {
                val util = (cargoWeight / effectiveCapacity).coerceIn(0.0, 1.0)
                0.50 + 0.50 * util
            }
        }

        val cargoCategoryRatio = cargoCategoryAffinity(
            cargoCategory = CargoCategory.fromFirestore(cargo.cargoCategory),
            vehicleCategory = vehicleCat
        )

        val breakdown = computeScoreBreakdown(
            weights = weights,
            routeRatio = corridor.routeRatio,
            vehicleCategoryRatio = vehicleCatRatio,
            capacityRatio = capacityRatio,
            dateRatio = corridor.dateRatio,
            cargoCategoryRatio = cargoCategoryRatio
        )

        val uniqueReasons = reasons.distinct()
        return CandidateEvaluation(
            vehicle = vehicle,
            trip = trip,
            routeType = corridor.routeType,
            breakdown = breakdown,
            isCompatible = uniqueReasons.isEmpty(),
            reasons = uniqueReasons,
            isReturnLeg = corridor.isReturnLeg
        )
    }

    private fun evaluateCorridorAndSchedule(
        cargo: Operation,
        trip: Operation?
    ): CorridorEvaluation {
        val cargoOrigin = AlgerianWilayas.normalize(cargo.originWilaya)
        val cargoDest = AlgerianWilayas.normalize(cargo.destinationWilaya)

        if (trip == null || cargoOrigin.isBlank() || cargoDest.isBlank()) {
            // Standalone available vehicle without a constraining trip
            val hasDates = cargo.preferredDateMillis != null
            return CorridorEvaluation(
                routeType = SmartMatchRouteType.GENERAL_COMPATIBLE,
                routeRatio = if (cargoOrigin.isBlank() && cargoDest.isBlank()) 0.50 else 0.45,
                dateCompatible = true,
                dateRatio = if (hasDates) 0.75 else 0.70,
                isReturnLeg = false
            )
        }

        val tripOrigin = AlgerianWilayas.normalize(trip.originWilaya)
        val tripDest = AlgerianWilayas.normalize(trip.destinationWilaya)
        if (tripOrigin.isBlank() || tripDest.isBlank()) {
            return CorridorEvaluation(
                routeType = SmartMatchRouteType.GENERAL_COMPATIBLE,
                routeRatio = 0.40,
                dateCompatible = true,
                dateRatio = 0.70,
                isReturnLeg = false
            )
        }

        val exactReturn = tripDest.equals(cargoOrigin, ignoreCase = true) &&
            tripOrigin.equals(cargoDest, ignoreCase = true)
        if (exactReturn) {
            val (dateOk, dateScore) = evaluateScheduleForTrip(cargo, trip, isReturnLeg = true)
            return CorridorEvaluation(
                routeType = SmartMatchRouteType.EXACT_RETURN,
                routeRatio = 1.0,
                dateCompatible = dateOk,
                dateRatio = dateScore,
                isReturnLeg = true
            )
        }

        val exactDirect = tripOrigin.equals(cargoOrigin, ignoreCase = true) &&
            tripDest.equals(cargoDest, ignoreCase = true)
        if (exactDirect) {
            val (dateOk, dateScore) = evaluateScheduleForTrip(cargo, trip, isReturnLeg = false)
            return CorridorEvaluation(
                routeType = SmartMatchRouteType.EXACT_DIRECT,
                routeRatio = 0.95,
                dateCompatible = dateOk,
                dateRatio = dateScore,
                isReturnLeg = false
            )
        }

        val cargoOriginCoord = cargo.resolvedPickupCoord()
        val cargoDestCoord = cargo.resolvedDestinationCoord()
        val tripOriginCoord = trip.resolvedPickupCoord()
        val tripDestCoord = trip.resolvedDestinationCoord()

        val returnStartMatch = tripDest.equals(cargoOrigin, ignoreCase = true)
        val outboundStartMatch = tripOrigin.equals(cargoOrigin, ignoreCase = true)

        val returnCorridor = if (tripOriginCoord != null && tripDestCoord != null &&
            cargoOriginCoord != null && cargoDestCoord != null
        ) {
            isPointPairAlongCorridor(
                legStart = tripDestCoord,
                legEnd = tripOriginCoord,
                pickup = cargoOriginCoord,
                dropoff = cargoDestCoord
            )
        } else false

        val outboundCorridor = if (tripOriginCoord != null && tripDestCoord != null &&
            cargoOriginCoord != null && cargoDestCoord != null
        ) {
            isPointPairAlongCorridor(
                legStart = tripOriginCoord,
                legEnd = tripDestCoord,
                pickup = cargoOriginCoord,
                dropoff = cargoDestCoord
            )
        } else false

        if (returnCorridor || returnStartMatch) {
            val (dateOk, dateScore) = evaluateScheduleForTrip(cargo, trip, isReturnLeg = true)
            val ratio = if (returnCorridor && returnStartMatch) 0.85 else if (returnCorridor) 0.78 else 0.70
            return CorridorEvaluation(
                routeType = SmartMatchRouteType.PARTIAL_ROUTE,
                routeRatio = ratio,
                dateCompatible = dateOk,
                dateRatio = dateScore,
                isReturnLeg = true
            )
        }

        if (outboundCorridor || outboundStartMatch) {
            val (dateOk, dateScore) = evaluateScheduleForTrip(cargo, trip, isReturnLeg = false)
            val ratio = if (outboundCorridor) 0.75 else 0.65
            return CorridorEvaluation(
                routeType = SmartMatchRouteType.PARTIAL_ROUTE,
                routeRatio = ratio,
                dateCompatible = dateOk,
                dateRatio = dateScore,
                isReturnLeg = false
            )
        }

        val (dateOk, dateScore) = evaluateScheduleForTrip(cargo, trip, isReturnLeg = false)
        return CorridorEvaluation(
            routeType = SmartMatchRouteType.GENERAL_COMPATIBLE,
            routeRatio = 0.20,
            dateCompatible = dateOk,
            dateRatio = dateScore,
            isReturnLeg = false
        )
    }

    /**
     * Checks whether (pickup -> dropoff) advances in the same direction along the corridor
     * segment (legStart -> legEnd) within [CORRIDOR_MAX_OFFSET_KM] lateral deviation.
     * Used strictly for route classification and never reported as road km or ETA.
     */
    internal fun isPointPairAlongCorridor(
        legStart: GeoPointCoord,
        legEnd: GeoPointCoord,
        pickup: GeoPointCoord,
        dropoff: GeoPointCoord
    ): Boolean {
        val midLatRad = ((legStart.latitude + legEnd.latitude) * 0.5) * (PI / 180.0)
        val kmPerDegLon = (KM_PER_DEGREE_LAT * cos(midLatRad)).coerceAtLeast(10.0)

        fun toLocalKm(pt: GeoPointCoord): Pair<Double, Double> =
            ((pt.longitude - legStart.longitude) * kmPerDegLon) to
                ((pt.latitude - legStart.latitude) * KM_PER_DEGREE_LAT)

        val (bx, by) = toLocalKm(legEnd)
        val segLenSq = bx * bx + by * by
        if (segLenSq < 900.0) return false // Require > 30 km corridor span
        val segLen = hypot(bx, by)

        val (px, py) = toLocalKm(pickup)
        val (dx, dy) = toLocalKm(dropoff)

        val tPickup = (px * bx + py * by) / segLenSq
        val tDropoff = (dx * bx + dy * by) / segLenSq

        val perpPickup = abs(px * by - py * bx) / segLen
        val perpDropoff = abs(dx * by - dy * bx) / segLen

        return tPickup in -0.10..0.90 &&
            tDropoff in 0.10..1.10 &&
            tDropoff > tPickup + 0.08 &&
            perpPickup <= CORRIDOR_MAX_OFFSET_KM &&
            perpDropoff <= CORRIDOR_MAX_OFFSET_KM
    }

    private fun evaluateScheduleForTrip(
        cargo: Operation,
        trip: Operation,
        isReturnLeg: Boolean
    ): Pair<Boolean, Double> {
        val cargoStart = cargo.preferredDateMillis
        val cargoEnd = cargo.deliveryDeadlineMillis ?: cargoStart
        val tripDep = trip.departureDateMillis
        val tripRet = trip.returnDateMillis

        if (cargoStart == null) {
            return true to 0.70
        }

        val anchorMillis = if (isReturnLeg) {
            tripRet ?: tripDep?.plus(DAY_MILLIS)
        } else {
            tripDep
        } ?: return true to 0.70

        val windowStart = anchorMillis - DAY_MILLIS
        val windowEnd = (if (isReturnLeg) anchorMillis + DAY_MILLIS * 2 else anchorMillis + DAY_MILLIS * 2)

        val inWindow = if (cargoEnd != null && cargoEnd >= cargoStart) {
            anchorMillis in (cargoStart - DAY_MILLIS * 2)..(cargoEnd + DAY_MILLIS * 2) ||
                cargoStart in windowStart..windowEnd
        } else {
            cargoStart in windowStart..windowEnd
        }

        if (!inWindow) {
            return false to 0.0
        }

        val diffDays = abs(cargoStart - anchorMillis).toDouble() / DAY_MILLIS.toDouble()
        val ratio = (1.0 - (diffDays / 4.0)).coerceIn(0.45, 1.0)
        return true to ratio
    }

    private fun cargoCategoryAffinity(
        cargoCategory: CargoCategory,
        vehicleCategory: VehicleCategory
    ): Double = when (cargoCategory) {
        CargoCategory.PHARMACEUTICAL -> when (vehicleCategory) {
            VehicleCategory.REFRIGERATED_TRUCK -> 1.0
            VehicleCategory.VAN -> 0.65
            VehicleCategory.RENAULT_MASTER -> 0.60
            else -> 0.30
        }
        CargoCategory.FOOD_BEVERAGE -> when (vehicleCategory) {
            VehicleCategory.REFRIGERATED_TRUCK -> 1.0
            VehicleCategory.VAN, VehicleCategory.RENAULT_MASTER -> 0.85
            VehicleCategory.MEDIUM_TRUCK -> 0.75
            else -> 0.50
        }
        CargoCategory.CONSTRUCTION, CargoCategory.INDUSTRIAL, CargoCategory.AGRICULTURE -> when (vehicleCategory) {
            VehicleCategory.MEDIUM_TRUCK, VehicleCategory.LARGE_TRUCK, VehicleCategory.PICKUP_TRUCK -> 1.0
            VehicleCategory.RENAULT_MASTER -> 0.75
            VehicleCategory.OTHER_COMMERCIAL -> 0.70
            else -> 0.50
        }
        CargoCategory.FURNITURE, CargoCategory.RETAIL_TEXTILE, CargoCategory.ELECTRONICS -> when (vehicleCategory) {
            VehicleCategory.RENAULT_MASTER, VehicleCategory.VAN, VehicleCategory.MEDIUM_TRUCK -> 1.0
            VehicleCategory.LARGE_TRUCK -> 0.85
            VehicleCategory.PICKUP_TRUCK -> 0.75
            else -> 0.65
        }
        CargoCategory.OTHER -> 0.85
    }

    fun computeScoreBreakdown(
        weights: MatchingWeights,
        routeRatio: Double,
        vehicleCategoryRatio: Double,
        capacityRatio: Double,
        dateRatio: Double,
        cargoCategoryRatio: Double
    ): MatchScoreBreakdown {
        val w = weights.normalized()
        val maxRoute = (w.routeWeight * 100.0).roundToInt()
        val maxVeh = (w.vehicleCategoryWeight * 100.0).roundToInt()
        val maxCap = (w.capacityWeight * 100.0).roundToInt()
        val maxDate = (w.dateWeight * 100.0).roundToInt()
        val maxCargo = (100 - maxRoute - maxVeh - maxCap - maxDate).coerceAtLeast(0)

        val routePts = (routeRatio.coerceIn(0.0, 1.0) * maxRoute).roundToInt()
        val vehPts = (vehicleCategoryRatio.coerceIn(0.0, 1.0) * maxVeh).roundToInt()
        val capPts = (capacityRatio.coerceIn(0.0, 1.0) * maxCap).roundToInt()
        val datePts = (dateRatio.coerceIn(0.0, 1.0) * maxDate).roundToInt()
        val cargoPts = (cargoCategoryRatio.coerceIn(0.0, 1.0) * maxCargo).roundToInt()
        val total = (routePts + vehPts + capPts + datePts + cargoPts).coerceIn(0, 100)

        return MatchScoreBreakdown(
            totalScore = total,
            routePoints = routePts,
            maxRoutePoints = maxRoute,
            vehicleCategoryPoints = vehPts,
            maxVehicleCategoryPoints = maxVeh,
            capacityPoints = capPts,
            maxCapacityPoints = maxCap,
            datePoints = datePts,
            maxDatePoints = maxDate,
            cargoCategoryPoints = cargoPts,
            maxCargoCategoryPoints = maxCargo
        )
    }
}
