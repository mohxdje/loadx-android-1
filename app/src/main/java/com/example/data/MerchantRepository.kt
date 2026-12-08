package com.example.data

import android.content.Context
import android.net.Uri
import com.example.R
import com.example.core.firebase.OperationType
import com.example.core.firebase.handleFirestoreError
import com.example.core.model.AccountType
import com.example.core.model.AuthenticatedSession
import com.example.core.model.CargoOffer
import com.example.core.model.CargoRequestDraft
import com.example.core.model.ChatMessage
import com.example.core.model.CommissionRecord
import com.example.core.model.CompanyVerificationStatus
import com.example.core.model.Conversation
import com.example.core.model.ConversationContextType
import com.example.core.model.ConversationStatus
import com.example.core.model.DeviceTokenRecord
import com.example.core.model.DriverNotificationItem
import com.example.core.model.DriverPublicProfile
import com.example.core.model.DriverReview
import com.example.core.model.NotificationPreferencesDoc
import com.example.core.model.OfferDirection
import com.example.core.model.OfferStatus
import com.example.core.model.Operation
import com.example.core.model.OperationStatus
import com.example.core.model.OperationTypeCategory
import com.example.core.model.Vehicle
import com.example.core.model.VehicleStatus
import com.example.domain.MessagingLogic
import com.example.domain.NotificationLogic
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import com.google.firebase.storage.storage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.UUID

class MerchantRepository(
    private val appContext: Context,
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val storage: FirebaseStorage = Firebase.storage
) {
    constructor(context: Context) : this(
        appContext = context.applicationContext,
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireVerifiedMerchantUid(session: AuthenticatedSession.StandardUser): String {
        val currentUser = auth.currentUser
            ?: throw IllegalStateException("Authenticated Firebase session missing.")
        if (currentUser.uid.isBlank() || currentUser.uid != session.uid || !currentUser.isEmailVerified) {
            throw IllegalStateException("Merchant email verification check failed.")
        }
        return currentUser.uid
    }

    private fun <T : Any> observeQuery(
        query: Query,
        pathLabel: String,
        clazz: Class<T>,
        sorter: ((List<T>) -> List<T>)? = null
    ): Flow<StreamResult<T>> {
        return query.snapshots()
            .map<_, StreamResult<T>> { snapshot ->
                val raw = snapshot.documents.mapNotNull { doc ->
                    doc.toObject(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                StreamResult.Data(sorter?.invoke(raw) ?: raw)
            }
            .catch { error ->
                val causes = generateSequence(error) { it.cause }
                val firestoreEx = causes.firstOrNull { it is FirebaseFirestoreException }
                if (error is CancellationException && firestoreEx == null) {
                    throw error
                }
                handleFirestoreError(error, OperationType.LIST, pathLabel)
                emit(
                    StreamResult.Error(
                        firestoreEx?.localizedMessage ?: error.localizedMessage ?: "Firestore read error"
                    )
                )
            }
    }

    fun observeMerchantOperations(merchantUid: String): Flow<StreamResult<Operation>> =
        observeQuery(
            query = db.collection(COLLECTION_OPERATIONS).whereEqualTo("merchantUid", merchantUid),
            pathLabel = COLLECTION_OPERATIONS,
            clazz = Operation::class.java,
            sorter = { list -> list.sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L } }
        )

    fun observeMerchantOffers(merchantUid: String): Flow<StreamResult<CargoOffer>> =
        observeQuery(
            query = db.collection(COLLECTION_CARGO_OFFERS).whereEqualTo("ownerUid", merchantUid),
            pathLabel = COLLECTION_CARGO_OFFERS,
            clazz = CargoOffer::class.java,
            sorter = { list -> list.sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L } }
        )

    fun observeApprovedVehicles(): Flow<StreamResult<Vehicle>> =
        observeQuery(
            query = db.collection(COLLECTION_VEHICLES).whereEqualTo("status", VehicleStatus.APPROVED.firestoreValue),
            pathLabel = "$COLLECTION_VEHICLES/approved",
            clazz = Vehicle::class.java
        )

    fun observePublishedTrips(): Flow<StreamResult<Operation>> =
        observeQuery(
            query = db.collection(COLLECTION_OPERATIONS)
                .whereEqualTo("type", OperationTypeCategory.PUBLISHED_TRIP.firestoreValue)
                .whereIn("status", listOf(OperationStatus.PUBLISHED.firestoreValue, OperationStatus.ACTIVE.firestoreValue)),
            pathLabel = "$COLLECTION_OPERATIONS/published_trips",
            clazz = Operation::class.java,
            sorter = { list -> list.sortedBy { it.departureDateMillis ?: Long.MAX_VALUE } }
        )

    fun observeDriverProfiles(): Flow<StreamResult<DriverPublicProfile>> =
        observeQuery(
            query = db.collection(COLLECTION_DRIVER_PROFILES),
            pathLabel = COLLECTION_DRIVER_PROFILES,
            clazz = DriverPublicProfile::class.java,
            sorter = { list -> list.sortedByDescending { it.rating } }
        )

    fun observeAllDriverReviews(): Flow<StreamResult<DriverReview>> =
        observeQuery(
            query = db.collection(COLLECTION_REVIEWS),
            pathLabel = COLLECTION_REVIEWS,
            clazz = DriverReview::class.java,
            sorter = { list -> list.sortedByDescending { it.createdAt?.seconds ?: 0L } }
        )

    fun observeMerchantCommissions(merchantUid: String): Flow<StreamResult<CommissionRecord>> =
        observeQuery(
            query = db.collection(COLLECTION_COMMISSION_RECORDS).whereEqualTo("payerUid", merchantUid),
            pathLabel = COLLECTION_COMMISSION_RECORDS,
            clazz = CommissionRecord::class.java,
            sorter = { list -> list.sortedByDescending { it.createdAt?.seconds ?: 0L } }
        )

    fun observeMerchantNotifications(
        merchantUid: String,
        limit: Int = NotificationLogic.NOTIFICATIONS_PAGE_SIZE
    ): Flow<StreamResult<DriverNotificationItem>> =
        NotificationRepositorySupport.observeNotifications(
            db = db,
            uid = merchantUid,
            limit = limit,
            onError = ::handleFirestoreError
        )

    suspend fun loadOlderNotifications(
        session: AuthenticatedSession.StandardUser,
        beforeTimestamp: Timestamp,
        limit: Int = NotificationLogic.NOTIFICATIONS_PAGE_SIZE
    ): Result<List<DriverNotificationItem>> {
        val uid = runCatching { requireVerifiedMerchantUid(session) }
            .getOrElse { return Result.failure(it) }
        return NotificationRepositorySupport.loadOlderNotifications(
            db = db,
            uid = uid,
            beforeTimestamp = beforeTimestamp,
            limit = limit,
            onError = ::handleFirestoreError
        )
    }

    fun observeNotificationPreferences(merchantUid: String): Flow<NotificationPreferencesDoc> =
        NotificationRepositorySupport.observeNotificationPreferences(
            db = db,
            uid = merchantUid,
            onError = ::handleFirestoreError
        )

    suspend fun saveNotificationPreferences(
        session: AuthenticatedSession.StandardUser,
        prefs: NotificationPreferencesDoc
    ): Result<Unit> {
        val uid = runCatching { requireVerifiedMerchantUid(session) }
            .getOrElse { return Result.failure(it) }
        return NotificationRepositorySupport.saveNotificationPreferences(
            db = db,
            uid = uid,
            prefs = prefs,
            onError = ::handleFirestoreError
        )
    }

    fun observeDeviceTokens(merchantUid: String): Flow<StreamResult<DeviceTokenRecord>> =
        NotificationRepositorySupport.observeDeviceTokens(
            db = db,
            uid = merchantUid,
            onError = ::handleFirestoreError
        )

    suspend fun syncCurrentDeviceToken(
        session: AuthenticatedSession.StandardUser,
        languageCode: String
    ): Result<String> {
        val uid = runCatching { requireVerifiedMerchantUid(session) }
            .getOrElse { return Result.failure(it) }
        return NotificationRepositorySupport.syncCurrentFcmToken(
            db = db,
            context = appContext,
            uid = uid,
            languageCode = languageCode,
            onError = ::handleFirestoreError
        )
    }

    fun observeMerchantConversations(merchantUid: String): Flow<StreamResult<Conversation>> =
        MessagingRepositorySupport.observeUserConversations(
            db = db,
            uid = merchantUid,
            onError = ::handleFirestoreError
        )

    fun observeConversationMessages(
        conversationId: String,
        limit: Int = MessagingLogic.MESSAGES_PAGE_SIZE
    ): Flow<StreamResult<ChatMessage>> =
        MessagingRepositorySupport.observeRecentMessages(
            db = db,
            conversationId = conversationId,
            limit = limit,
            onError = ::handleFirestoreError
        )

    suspend fun loadOlderMessages(
        conversationId: String,
        beforeTimestamp: Timestamp,
        limit: Int = MessagingLogic.MESSAGES_PAGE_SIZE
    ): Result<List<ChatMessage>> =
        MessagingRepositorySupport.loadOlderMessages(
            db = db,
            conversationId = conversationId,
            beforeTimestamp = beforeTimestamp,
            limit = limit,
            onError = ::handleFirestoreError
        )

    suspend fun uploadFileToStorage(
        session: AuthenticatedSession.StandardUser,
        uri: Uri,
        folder: String,
        maxBytes: Int = MAX_DOCUMENT_BYTES
    ): Result<String> = runCatching {
        val uid = requireVerifiedMerchantUid(session)
        val mimeType = appContext.contentResolver.getType(uri) ?: "application/octet-stream"
        val bytes = withContext(Dispatchers.IO) {
            appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IllegalStateException("Unable to read selected file.")
        }
        if (bytes.isEmpty()) {
            throw IllegalStateException("Selected file is empty.")
        }
        if (bytes.size > maxBytes) {
            throw IllegalStateException("File exceeds maximum allowed size.")
        }
        val extension = when {
            mimeType.contains("pdf") -> "pdf"
            mimeType.contains("png") -> "png"
            mimeType.contains("webp") -> "webp"
            mimeType.contains("jpeg") || mimeType.contains("jpg") -> "jpg"
            else -> "bin"
        }
        val ref = storage.reference
            .child("merchants")
            .child(uid)
            .child(folder)
            .child("${UUID.randomUUID()}.$extension")
        val metadata = StorageMetadata.Builder()
            .setContentType(mimeType)
            .build()
        ref.putBytes(bytes, metadata).await()
        ref.downloadUrl.await().toString()
    }

    suspend fun updateMerchantProfile(
        session: AuthenticatedSession.StandardUser,
        fullName: String,
        phoneNumber: String,
        companyName: String,
        businessActivity: String,
        businessAddress: String,
        photoUrl: String?,
        companyDocumentUrls: List<String>,
        submitForVerification: Boolean
    ): Result<Unit> = runCatching {
        val uid = requireVerifiedMerchantUid(session)
        val updates = hashMapOf<String, Any>(
            "fullName" to fullName.trim(),
            "phoneNumber" to phoneNumber.trim(),
            "companyName" to companyName.trim(),
            "businessActivity" to businessActivity.trim(),
            "businessAddress" to businessAddress.trim(),
            "companyDocumentUrls" to companyDocumentUrls.take(10),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (!photoUrl.isNullOrBlank()) {
            updates["photoUrl"] = photoUrl.trim()
        }
        val currentStatus = session.profile?.resolvedCompanyVerificationStatus()
            ?: CompanyVerificationStatus.UNSUBMITTED
        if (submitForVerification && companyDocumentUrls.isNotEmpty() &&
            currentStatus != CompanyVerificationStatus.VERIFIED
        ) {
            updates["companyVerificationStatus"] = CompanyVerificationStatus.PENDING.firestoreValue
        }
        db.collection(COLLECTION_USERS).document(uid).update(updates).await()
        Unit
    }.onFailure {
        handleFirestoreError(it, OperationType.UPDATE, "$COLLECTION_USERS/${session.uid}")
    }

    suspend fun createCargoRequest(
        session: AuthenticatedSession.StandardUser,
        merchantName: String,
        draft: CargoRequestDraft
    ): Result<String> = runCatching {
        val uid = requireVerifiedMerchantUid(session)
        val docRef = db.collection(COLLECTION_OPERATIONS).document()
        val payload = hashMapOf<String, Any>(
            "type" to OperationTypeCategory.TRANSPORT_REQUEST.firestoreValue,
            "status" to OperationStatus.REQUESTED.firestoreValue,
            "merchantUid" to uid,
            "merchantName" to merchantName,
            "cargoTitle" to draft.cargoTitle.trim(),
            "cargoDescription" to draft.cargoDescription.trim(),
            "cargoCategory" to draft.cargoCategory.firestoreValue,
            "originWilaya" to draft.originWilaya.trim(),
            "originCity" to draft.originCity.trim(),
            "pickupAddress" to draft.pickupAddress.trim(),
            "destinationWilaya" to draft.destinationWilaya.trim(),
            "destinationCity" to draft.destinationCity.trim(),
            "deliveryAddress" to draft.deliveryAddress.trim(),
            "weightKg" to draft.weightKg,
            "cargoLengthCm" to draft.lengthCm,
            "cargoWidthCm" to draft.widthCm,
            "cargoHeightCm" to draft.heightCm,
            "packageCount" to draft.packageCount,
            "requiredVehicleCategory" to draft.requiredVehicleCategory.firestoreValue,
            "agreedCashAmountDzd" to draft.agreedCashAmountDzd,
            "specialInstructions" to draft.specialInstructions.trim(),
            "notes" to draft.specialInstructions.trim(),
            "cargoImageUrls" to draft.cargoImageUrls.take(10),
            "driverConfirmedCompletion" to false,
            "counterpartyConfirmedCompletion" to false,
            "commissionStatus" to "NOT_APPLICABLE",
            "hasProblemReport" to false,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        draft.preferredDateMillis?.let { payload["preferredDateMillis"] = it }
        draft.deliveryDeadlineMillis?.let { payload["deliveryDeadlineMillis"] = it }
        if (draft.pickupLatitude != null && draft.pickupLongitude != null) {
            payload["pickupLatitude"] = draft.pickupLatitude
            payload["pickupLongitude"] = draft.pickupLongitude
        }
        if (draft.destinationLatitude != null && draft.destinationLongitude != null) {
            payload["destinationLatitude"] = draft.destinationLatitude
            payload["destinationLongitude"] = draft.destinationLongitude
        }
        if (draft.estimatedDistanceKm != null && draft.estimatedDistanceKm >= 0.0) {
            payload["estimatedDistanceKm"] = draft.estimatedDistanceKm
        }
        if (draft.estimatedDurationMinutes != null && draft.estimatedDurationMinutes >= 0) {
            payload["estimatedDurationMinutes"] = draft.estimatedDurationMinutes
        }
        if (draft.encodedPolyline.isNotBlank()) {
            payload["encodedPolyline"] = draft.encodedPolyline.take(12000)
        }
        docRef.set(payload).await()
        docRef.id
    }.onFailure {
        handleFirestoreError(it, OperationType.CREATE, COLLECTION_OPERATIONS)
    }

    suspend fun updateCargoRequest(
        session: AuthenticatedSession.StandardUser,
        operationId: String,
        draft: CargoRequestDraft
    ): Result<Unit> = runCatching {
        requireVerifiedMerchantUid(session)
        val updates = hashMapOf<String, Any>(
            "cargoTitle" to draft.cargoTitle.trim(),
            "cargoDescription" to draft.cargoDescription.trim(),
            "cargoCategory" to draft.cargoCategory.firestoreValue,
            "originWilaya" to draft.originWilaya.trim(),
            "originCity" to draft.originCity.trim(),
            "pickupAddress" to draft.pickupAddress.trim(),
            "destinationWilaya" to draft.destinationWilaya.trim(),
            "destinationCity" to draft.destinationCity.trim(),
            "deliveryAddress" to draft.deliveryAddress.trim(),
            "weightKg" to draft.weightKg,
            "cargoLengthCm" to draft.lengthCm,
            "cargoWidthCm" to draft.widthCm,
            "cargoHeightCm" to draft.heightCm,
            "packageCount" to draft.packageCount,
            "requiredVehicleCategory" to draft.requiredVehicleCategory.firestoreValue,
            "agreedCashAmountDzd" to draft.agreedCashAmountDzd,
            "specialInstructions" to draft.specialInstructions.trim(),
            "notes" to draft.specialInstructions.trim(),
            "cargoImageUrls" to draft.cargoImageUrls.take(10),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        draft.preferredDateMillis?.let { updates["preferredDateMillis"] = it }
        draft.deliveryDeadlineMillis?.let { updates["deliveryDeadlineMillis"] = it }
        if (draft.pickupLatitude != null && draft.pickupLongitude != null) {
            updates["pickupLatitude"] = draft.pickupLatitude
            updates["pickupLongitude"] = draft.pickupLongitude
        }
        if (draft.destinationLatitude != null && draft.destinationLongitude != null) {
            updates["destinationLatitude"] = draft.destinationLatitude
            updates["destinationLongitude"] = draft.destinationLongitude
        }
        if (draft.estimatedDistanceKm != null && draft.estimatedDistanceKm >= 0.0) {
            updates["estimatedDistanceKm"] = draft.estimatedDistanceKm
        } else {
            updates["estimatedDistanceKm"] = FieldValue.delete()
        }
        if (draft.estimatedDurationMinutes != null && draft.estimatedDurationMinutes >= 0) {
            updates["estimatedDurationMinutes"] = draft.estimatedDurationMinutes
        } else {
            updates["estimatedDurationMinutes"] = FieldValue.delete()
        }
        if (draft.encodedPolyline.isNotBlank()) {
            updates["encodedPolyline"] = draft.encodedPolyline.take(12000)
        } else {
            updates["encodedPolyline"] = FieldValue.delete()
        }
        db.collection(COLLECTION_OPERATIONS).document(operationId).update(updates).await()
        Unit
    }.onFailure {
        handleFirestoreError(it, OperationType.UPDATE, "$COLLECTION_OPERATIONS/$operationId")
    }

    suspend fun cancelCargoRequest(
        session: AuthenticatedSession.StandardUser,
        operationId: String,
        reason: String
    ): Result<Unit> = runCatching {
        requireVerifiedMerchantUid(session)
        db.collection(COLLECTION_OPERATIONS).document(operationId)
            .update(
                mapOf(
                    "status" to OperationStatus.CANCELLED.firestoreValue,
                    "cancellationReason" to reason.trim().ifBlank { "Cancelled by merchant" },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        Unit
    }.onFailure {
        handleFirestoreError(it, OperationType.UPDATE, "$COLLECTION_OPERATIONS/$operationId")
    }

    suspend fun deleteCargoRequest(
        session: AuthenticatedSession.StandardUser,
        operationId: String
    ): Result<Unit> = runCatching {
        requireVerifiedMerchantUid(session)
        db.collection(COLLECTION_OPERATIONS).document(operationId).delete().await()
        Unit
    }.onFailure {
        handleFirestoreError(it, OperationType.DELETE, "$COLLECTION_OPERATIONS/$operationId")
    }

    suspend fun sendBookingRequest(
        session: AuthenticatedSession.StandardUser,
        merchantName: String,
        driverUid: String,
        driverName: String,
        vehicle: Vehicle,
        cargo: Operation,
        proposedPriceDzd: Double,
        isReturnMatch: Boolean,
        message: String
    ): Result<String> = runCatching {
        val uid = requireVerifiedMerchantUid(session)
        if (cargo.resolvedType() != OperationTypeCategory.TRANSPORT_REQUEST ||
            cargo.resolvedStatus() != OperationStatus.REQUESTED ||
            cargo.acceptedOfferId.isNotBlank()
        ) {
            throw IllegalStateException("This cargo request is no longer open for booking.")
        }
        if (vehicle.resolvedStatus() != com.example.core.model.VehicleStatus.APPROVED ||
            vehicle.resolvedAvailability() != com.example.core.model.VehicleAvailabilityStatus.AVAILABLE
        ) {
            throw IllegalStateException("Selected vehicle is not approved and available.")
        }
        if (cargo.weightKg > 0.0 && vehicle.resolvedAvailableCapacityKg() < cargo.weightKg) {
            throw IllegalStateException("Selected vehicle does not have sufficient remaining capacity.")
        }
        val requiredCat = cargo.requiredVehicleCategory.takeIf { it.isNotBlank() }
            ?.let { com.example.core.model.VehicleCategory.fromFirestoreOrType(it) }
        if (requiredCat != null && vehicle.resolvedCategory() != requiredCat) {
            throw IllegalStateException("Selected vehicle category does not match the cargo requirement.")
        }
        if (!com.example.domain.SmartMatchingEngine.dimensionsFitVehicle(cargo, vehicle.resolvedCategory())) {
            throw IllegalStateException("Cargo dimensions exceed this vehicle category bay limits.")
        }

        val offerId = "${cargo.id}_book_$driverUid"
        val offerRef = db.collection(COLLECTION_CARGO_OFFERS).document(offerId)
        val existing = offerRef.get().await()
        if (existing.exists() &&
            existing.getString("status") in listOf(OfferStatus.PENDING.firestoreValue, OfferStatus.ACCEPTED.firestoreValue)
        ) {
            throw IllegalStateException("A booking request is already pending or accepted with this driver.")
        }
        val payload = mapOf(
            "operationId" to cargo.id,
            "driverUid" to driverUid,
            "driverName" to driverName,
            "ownerUid" to uid,
            "ownerName" to merchantName,
            "ownerRole" to AccountType.MERCHANT.firestoreValue,
            "vehicleId" to vehicle.id,
            "vehicleSummary" to "${vehicle.brandModel} (${vehicle.plateNumber})",
            "originWilaya" to cargo.originWilaya,
            "destinationWilaya" to cargo.destinationWilaya,
            "cargoDescription" to cargo.cargoTitle.ifBlank { cargo.cargoDescription },
            "proposedPriceDzd" to proposedPriceDzd,
            "offerDirection" to OfferDirection.OWNER_BOOKING_REQUEST.firestoreValue,
            "status" to OfferStatus.PENDING.firestoreValue,
            "isReturnMatch" to isReturnMatch,
            "message" to message.trim(),
            "createdAt" to (existing.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        offerRef.set(payload).await()

        sendUserNotification(
            targetUid = driverUid,
            senderUid = uid,
            title = "New Booking Request • ${cargo.originWilaya} -> ${cargo.destinationWilaya}",
            message = "$merchantName sent a booking request (${proposedPriceDzd.toLong()} DZD).",
            category = "BOOKING_REQUEST",
            relatedId = offerRef.id
        )
        offerRef.id
    }.onFailure {
        handleFirestoreError(it, OperationType.CREATE, COLLECTION_CARGO_OFFERS)
    }

    /**
     * Atomically accepts one DRIVER_TO_CARGO offer and creates the linked SHIPMENT while ensuring
     * no competing offer on the same TRANSPORT_REQUEST can also be accepted.
     */
    suspend fun acceptDriverOffer(
        session: AuthenticatedSession.StandardUser,
        merchantName: String,
        offer: CargoOffer,
        competingPendingOffers: List<CargoOffer>
    ): Result<String> = runCatching {
        val uid = requireVerifiedMerchantUid(session)
        if (offer.resolvedDirection() != OfferDirection.DRIVER_TO_CARGO ||
            offer.resolvedStatus() != OfferStatus.PENDING
        ) {
            throw IllegalStateException("Offer is no longer pending.")
        }
        val cargoRef = db.collection(COLLECTION_OPERATIONS).document(offer.operationId)
        val offerRef = db.collection(COLLECTION_CARGO_OFFERS).document(offer.id)
        val shipmentRef = db.collection(COLLECTION_OPERATIONS).document()

        db.runTransaction { tx ->
            val cargoSnap = tx.get(cargoRef)
            val offerSnap = tx.get(offerRef)
            if (!cargoSnap.exists()) {
                throw IllegalStateException("Cargo request no longer exists.")
            }
            val currentCargoStatus = cargoSnap.getString("status")
            val existingAcceptedId = cargoSnap.getString("acceptedOfferId").orEmpty()
            if (currentCargoStatus != OperationStatus.REQUESTED.firestoreValue || existingAcceptedId.isNotBlank()) {
                throw IllegalStateException("Cargo request already has an accepted driver.")
            }
            if (!offerSnap.exists() || offerSnap.getString("status") != OfferStatus.PENDING.firestoreValue) {
                throw IllegalStateException("Offer is no longer available.")
            }

            tx.update(
                offerRef,
                mapOf(
                    "status" to OfferStatus.ACCEPTED.firestoreValue,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            tx.update(
                cargoRef,
                mapOf(
                    "status" to OperationStatus.ACCEPTED.firestoreValue,
                    "acceptedOfferId" to offer.id,
                    "driverUid" to offer.driverUid,
                    "driverName" to offer.driverName,
                    "vehicleId" to offer.vehicleId,
                    "agreedCashAmountDzd" to offer.proposedPriceDzd,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val shipmentPayload = hashMapOf<String, Any>(
                "type" to OperationTypeCategory.SHIPMENT.firestoreValue,
                "status" to OperationStatus.ACCEPTED.firestoreValue,
                "merchantUid" to uid,
                "merchantName" to merchantName,
                "driverUid" to offer.driverUid,
                "driverName" to offer.driverName,
                "vehicleId" to offer.vehicleId,
                "originWilaya" to (cargoSnap.getString("originWilaya") ?: offer.originWilaya),
                "originCity" to cargoSnap.getString("originCity").orEmpty(),
                "pickupAddress" to cargoSnap.getString("pickupAddress").orEmpty(),
                "destinationWilaya" to (cargoSnap.getString("destinationWilaya") ?: offer.destinationWilaya),
                "destinationCity" to cargoSnap.getString("destinationCity").orEmpty(),
                "deliveryAddress" to cargoSnap.getString("deliveryAddress").orEmpty(),
                "cargoTitle" to cargoSnap.getString("cargoTitle").orEmpty(),
                "cargoCategory" to cargoSnap.getString("cargoCategory").orEmpty(),
                "cargoDescription" to (cargoSnap.getString("cargoDescription") ?: offer.cargoDescription),
                "weightKg" to (cargoSnap.getDouble("weightKg") ?: 0.0),
                "agreedCashAmountDzd" to offer.proposedPriceDzd,
                "acceptedOfferId" to offer.id,
                "driverConfirmedCompletion" to false,
                "counterpartyConfirmedCompletion" to false,
                "commissionStatus" to "NOT_APPLICABLE",
                "hasProblemReport" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            cargoSnap.getDouble("pickupLatitude")?.let { shipmentPayload["pickupLatitude"] = it }
            cargoSnap.getDouble("pickupLongitude")?.let { shipmentPayload["pickupLongitude"] = it }
            cargoSnap.getDouble("destinationLatitude")?.let { shipmentPayload["destinationLatitude"] = it }
            cargoSnap.getDouble("destinationLongitude")?.let { shipmentPayload["destinationLongitude"] = it }
            cargoSnap.getDouble("estimatedDistanceKm")?.let { shipmentPayload["estimatedDistanceKm"] = it }
            cargoSnap.getLong("estimatedDurationMinutes")?.toInt()?.let { shipmentPayload["estimatedDurationMinutes"] = it }
            cargoSnap.getString("encodedPolyline")?.takeIf { it.isNotBlank() }?.let { shipmentPayload["encodedPolyline"] = it }
            tx.set(shipmentRef, shipmentPayload)
        }.await()

        // Mark competing pending offers on this cargo request as REJECTED and notify drivers
        competingPendingOffers
            .filter {
                it.id != offer.id &&
                    it.operationId == offer.operationId &&
                    it.resolvedDirection() == OfferDirection.DRIVER_TO_CARGO &&
                    it.resolvedStatus() == OfferStatus.PENDING
            }
            .forEach { other ->
                runCatching {
                    db.collection(COLLECTION_CARGO_OFFERS).document(other.id)
                        .update(
                            mapOf(
                                "status" to OfferStatus.REJECTED.firestoreValue,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        .await()
                    sendUserNotification(
                        targetUid = other.driverUid,
                        senderUid = uid,
                        title = "Offer Closed • ${other.originWilaya} -> ${other.destinationWilaya}",
                        message = "The merchant assigned this cargo to another driver.",
                        category = "OFFER_UPDATE",
                        relatedId = other.id
                    )
                }
            }

        sendUserNotification(
            targetUid = offer.driverUid,
            senderUid = uid,
            title = "Offer Accepted • ${offer.originWilaya} -> ${offer.destinationWilaya}",
            message = "$merchantName accepted your offer (${offer.proposedPriceDzd.toLong()} DZD).",
            category = "OFFER_UPDATE",
            relatedId = shipmentRef.id
        )

        shipmentRef.id
    }.onFailure {
        handleFirestoreError(it, OperationType.WRITE, "$COLLECTION_CARGO_OFFERS/${offer.id}")
    }

    suspend fun rejectDriverOffer(
        session: AuthenticatedSession.StandardUser,
        offer: CargoOffer
    ): Result<Unit> = runCatching {
        val uid = requireVerifiedMerchantUid(session)
        db.collection(COLLECTION_CARGO_OFFERS).document(offer.id)
            .update(
                mapOf(
                    "status" to OfferStatus.REJECTED.firestoreValue,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()

        sendUserNotification(
            targetUid = offer.driverUid,
            senderUid = uid,
            title = "Offer Declined • ${offer.originWilaya} -> ${offer.destinationWilaya}",
            message = "Merchant declined your offer.",
            category = "OFFER_UPDATE",
            relatedId = offer.id
        )
        Unit
    }.onFailure {
        handleFirestoreError(it, OperationType.UPDATE, "$COLLECTION_CARGO_OFFERS/${offer.id}")
    }

    suspend fun confirmShipmentCompletion(
        session: AuthenticatedSession.StandardUser,
        shipment: Operation
    ): Result<Unit> = runCatching {
        requireVerifiedMerchantUid(session)
        val updates = hashMapOf<String, Any>(
            "counterpartyConfirmedCompletion" to true,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (shipment.driverConfirmedCompletion && shipment.resolvedStatus() == OperationStatus.ACTIVE) {
            updates["status"] = OperationStatus.COMPLETED.firestoreValue
            updates["completedAt"] = FieldValue.serverTimestamp()
        }
        db.collection(COLLECTION_OPERATIONS).document(shipment.id).update(updates).await()
        Unit
    }.onFailure {
        handleFirestoreError(it, OperationType.UPDATE, "$COLLECTION_OPERATIONS/${shipment.id}")
    }

    suspend fun reportShipmentProblem(
        session: AuthenticatedSession.StandardUser,
        shipment: Operation,
        problemNote: String
    ): Result<Unit> = runCatching {
        requireVerifiedMerchantUid(session)
        val trimmed = problemNote.trim()
        if (trimmed.length < 3) {
            throw IllegalArgumentException("Please enter at least 3 characters describing the problem.")
        }
        db.collection(COLLECTION_OPERATIONS).document(shipment.id)
            .update(
                mapOf(
                    "hasProblemReport" to true,
                    "problemReportNote" to trimmed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        Unit
    }.onFailure {
        handleFirestoreError(it, OperationType.UPDATE, "$COLLECTION_OPERATIONS/${shipment.id}")
    }

    suspend fun cancelAcceptedShipment(
        session: AuthenticatedSession.StandardUser,
        shipment: Operation,
        reason: String
    ): Result<Unit> = runCatching {
        val uid = requireVerifiedMerchantUid(session)
        if (shipment.resolvedStatus() != OperationStatus.ACCEPTED) {
            throw IllegalStateException("Only accepted shipments before start can be cancelled.")
        }
        db.collection(COLLECTION_OPERATIONS).document(shipment.id)
            .update(
                mapOf(
                    "status" to OperationStatus.CANCELLED.firestoreValue,
                    "cancellationReason" to reason.trim().ifBlank { "Cancelled by merchant" },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        if (shipment.driverUid.isNotBlank()) {
            sendUserNotification(
                targetUid = shipment.driverUid,
                senderUid = uid,
                title = "Shipment Cancelled • ${shipment.originWilaya} -> ${shipment.destinationWilaya}",
                message = reason.trim().ifBlank { "The merchant cancelled this accepted shipment." },
                category = "TRIP_UPDATE",
                relatedId = shipment.id
            )
        }
        Unit
    }.onFailure {
        handleFirestoreError(it, OperationType.UPDATE, "$COLLECTION_OPERATIONS/${shipment.id}")
    }

    suspend fun submitDriverReview(
        session: AuthenticatedSession.StandardUser,
        merchantName: String,
        shipment: Operation,
        rating: Int,
        comment: String
    ): Result<String> = runCatching {
        val uid = requireVerifiedMerchantUid(session)
        if (shipment.resolvedStatus() != OperationStatus.COMPLETED || !shipment.isDualConfirmed()) {
            throw IllegalStateException("Reviews are only allowed after dual-confirmed completion.")
        }
        if (rating !in 1..5) {
            throw IllegalArgumentException("Rating must be between 1 and 5.")
        }
        val reviewId = "${shipment.id}_$uid"
        val reviewRef = db.collection(COLLECTION_REVIEWS).document(reviewId)
        reviewRef.set(
            mapOf(
                "operationId" to shipment.id,
                "targetUid" to shipment.driverUid,
                "authorUid" to uid,
                "authorName" to merchantName,
                "authorRole" to AccountType.MERCHANT.firestoreValue,
                "rating" to rating,
                "comment" to comment.trim(),
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
        reviewId
    }.onFailure {
        handleFirestoreError(it, OperationType.CREATE, COLLECTION_REVIEWS)
    }

    suspend fun markNotificationRead(
        session: AuthenticatedSession.StandardUser,
        notificationId: String
    ): Result<Unit> {
        val uid = runCatching { requireVerifiedMerchantUid(session) }
            .getOrElse { return Result.failure(it) }
        return NotificationRepositorySupport.markNotificationRead(
            db = db,
            uid = uid,
            notificationId = notificationId,
            onError = ::handleFirestoreError
        )
    }

    suspend fun markAllNotificationsRead(
        session: AuthenticatedSession.StandardUser,
        unreadNotificationIds: List<String>
    ): Result<Unit> {
        val uid = runCatching { requireVerifiedMerchantUid(session) }
            .getOrElse { return Result.failure(it) }
        return NotificationRepositorySupport.markAllNotificationsRead(
            db = db,
            uid = uid,
            unreadNotificationIds = unreadNotificationIds,
            onError = ::handleFirestoreError
        )
    }

    suspend fun deleteNotification(
        session: AuthenticatedSession.StandardUser,
        notification: DriverNotificationItem
    ): Result<Unit> {
        val uid = runCatching { requireVerifiedMerchantUid(session) }
            .getOrElse { return Result.failure(it) }
        return NotificationRepositorySupport.deleteNotification(
            db = db,
            uid = uid,
            notification = notification,
            onError = ::handleFirestoreError
        )
    }

    suspend fun openOrCreateConversation(
        session: AuthenticatedSession.StandardUser,
        merchantName: String,
        driverUid: String,
        driverName: String,
        operationId: String,
        routeSummary: String,
        contextType: ConversationContextType? = null,
        contextTitle: String = ""
    ): Result<String> {
        val uid = runCatching { requireVerifiedMerchantUid(session) }
            .getOrElse { return Result.failure(it) }
        if (driverUid.isBlank() || driverUid == uid) {
            return Result.failure(IllegalStateException("Valid driver is required to open chat."))
        }
        return MessagingRepositorySupport.openOrCreateConversation(
            db = db,
            creatorUid = uid,
            driverUid = driverUid,
            driverName = driverName,
            ownerUid = uid,
            ownerName = merchantName.ifBlank { session.email },
            ownerRole = AccountType.MERCHANT,
            operationId = operationId,
            routeSummary = routeSummary,
            contextType = contextType,
            contextTitle = contextTitle,
            onError = ::handleFirestoreError
        )
    }

    suspend fun sendMessage(
        session: AuthenticatedSession.StandardUser,
        conversation: Conversation,
        senderName: String,
        text: String,
        clientMessageId: String = MessagingLogic.buildClientMessageId()
    ): Result<Unit> {
        val uid = runCatching { requireVerifiedMerchantUid(session) }
            .getOrElse { return Result.failure(it) }
        return MessagingRepositorySupport.sendMessage(
            db = db,
            conversation = conversation,
            senderUid = uid,
            senderName = senderName.ifBlank { session.email },
            text = text,
            clientMessageId = clientMessageId,
            onError = ::handleFirestoreError
        )
    }

    suspend fun markConversationAsRead(
        session: AuthenticatedSession.StandardUser,
        conversation: Conversation,
        visibleMessages: List<ChatMessage>
    ): Result<Unit> {
        val uid = runCatching { requireVerifiedMerchantUid(session) }
            .getOrElse { return Result.failure(it) }
        return MessagingRepositorySupport.markConversationAsRead(
            db = db,
            currentUid = uid,
            conversation = conversation,
            visibleMessages = visibleMessages,
            onError = ::handleFirestoreError
        )
    }

    suspend fun updateConversationStatus(
        session: AuthenticatedSession.StandardUser,
        conversationId: String,
        newStatus: ConversationStatus
    ): Result<Unit> {
        runCatching { requireVerifiedMerchantUid(session) }
            .getOrElse { return Result.failure(it) }
        return MessagingRepositorySupport.updateConversationStatus(
            db = db,
            conversationId = conversationId,
            newStatus = newStatus,
            onError = ::handleFirestoreError
        )
    }

    private suspend fun sendUserNotification(
        targetUid: String,
        senderUid: String,
        title: String,
        message: String,
        category: String,
        relatedId: String
    ) {
        if (targetUid.isBlank() || targetUid == senderUid) return
        val targetType = when (category) {
            "BOOKING_REQUEST" -> "BOOKING_DETAILS"
            "TRIP_UPDATE", "SHIPMENT_UPDATE" -> "SHIPMENT_TRACKING"
            else -> "OFFER_DETAILS"
        }
        runCatching {
            db.collection(COLLECTION_USERS)
                .document(targetUid)
                .collection(SUBCOLLECTION_NOTIFICATIONS)
                .document()
                .set(
                    mapOf(
                        "userId" to targetUid,
                        "title" to title.take(140),
                        "titleEn" to title.take(140),
                        "message" to message.take(1000),
                        "messageEn" to message.take(1000),
                        "category" to category,
                        "targetType" to targetType,
                        "targetId" to relatedId,
                        "relatedId" to relatedId,
                        "sourceType" to "COUNTERPARTY",
                        "read" to false,
                        "createdByUid" to senderUid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
        }
    }

    companion object {
        private const val MAX_DOCUMENT_BYTES = 8 * 1024 * 1024
        const val COLLECTION_USERS = "users"
        const val SUBCOLLECTION_NOTIFICATIONS = "notifications"
        const val COLLECTION_VEHICLES = "vehicles"
        const val COLLECTION_OPERATIONS = "operations"
        const val COLLECTION_CARGO_OFFERS = "cargoOffers"
        const val COLLECTION_COMMISSION_RECORDS = "commissionRecords"
        const val COLLECTION_REVIEWS = "reviews"
        const val COLLECTION_CONVERSATIONS = "conversations"
        const val SUBCOLLECTION_MESSAGES = "messages"
        const val COLLECTION_DRIVER_PROFILES = "driverProfiles"
    }
}
