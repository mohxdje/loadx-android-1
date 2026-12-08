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

class CustomerRepository(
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

    private fun requireVerifiedCustomerUid(session: AuthenticatedSession.StandardUser): String {
        val currentUser = auth.currentUser
            ?: throw IllegalStateException("Authenticated Firebase session missing.")
        if (currentUser.uid.isBlank() || currentUser.uid != session.uid || !currentUser.isEmailVerified) {
            throw IllegalStateException("Customer email verification check failed.")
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

    fun observeCustomerOperations(customerUid: String): Flow<StreamResult<Operation>> =
        observeQuery(
            query = db.collection(COLLECTION_OPERATIONS).whereEqualTo("customerUid", customerUid),
            pathLabel = COLLECTION_OPERATIONS,
            clazz = Operation::class.java,
            sorter = { list -> list.sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L } }
        )

    fun observeCustomerOffers(customerUid: String): Flow<StreamResult<CargoOffer>> =
        observeQuery(
            query = db.collection(COLLECTION_CARGO_OFFERS).whereEqualTo("ownerUid", customerUid),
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

    fun observeCustomerNotifications(
        customerUid: String,
        limit: Int = NotificationLogic.NOTIFICATIONS_PAGE_SIZE
    ): Flow<StreamResult<DriverNotificationItem>> =
        NotificationRepositorySupport.observeNotifications(
            db = db,
            uid = customerUid,
            limit = limit,
            onError = ::handleFirestoreError
        )

    suspend fun loadOlderNotifications(
        session: AuthenticatedSession.StandardUser,
        beforeTimestamp: Timestamp,
        limit: Int = NotificationLogic.NOTIFICATIONS_PAGE_SIZE
    ): Result<List<DriverNotificationItem>> {
        val uid = runCatching { requireVerifiedCustomerUid(session) }
            .getOrElse { return Result.failure(it) }
        return NotificationRepositorySupport.loadOlderNotifications(
            db = db,
            uid = uid,
            beforeTimestamp = beforeTimestamp,
            limit = limit,
            onError = ::handleFirestoreError
        )
    }

    fun observeNotificationPreferences(customerUid: String): Flow<NotificationPreferencesDoc> =
        NotificationRepositorySupport.observeNotificationPreferences(
            db = db,
            uid = customerUid,
            onError = ::handleFirestoreError
        )

    suspend fun saveNotificationPreferences(
        session: AuthenticatedSession.StandardUser,
        prefs: NotificationPreferencesDoc
    ): Result<Unit> {
        val uid = runCatching { requireVerifiedCustomerUid(session) }
            .getOrElse { return Result.failure(it) }
        return NotificationRepositorySupport.saveNotificationPreferences(
            db = db,
            uid = uid,
            prefs = prefs,
            onError = ::handleFirestoreError
        )
    }

    fun observeDeviceTokens(customerUid: String): Flow<StreamResult<DeviceTokenRecord>> =
        NotificationRepositorySupport.observeDeviceTokens(
            db = db,
            uid = customerUid,
            onError = ::handleFirestoreError
        )

    suspend fun syncCurrentDeviceToken(
        session: AuthenticatedSession.StandardUser,
        languageCode: String
    ): Result<String> {
        val uid = runCatching { requireVerifiedCustomerUid(session) }
            .getOrElse { return Result.failure(it) }
        return NotificationRepositorySupport.syncCurrentFcmToken(
            db = db,
            context = appContext,
            uid = uid,
            languageCode = languageCode,
            onError = ::handleFirestoreError
        )
    }

    fun observeCustomerConversations(customerUid: String): Flow<StreamResult<Conversation>> =
        MessagingRepositorySupport.observeUserConversations(
            db = db,
            uid = customerUid,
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

    suspend fun uploadImageToStorage(
        session: AuthenticatedSession.StandardUser,
        imageUri: Uri,
        folder: String
    ): Result<String> = runCatching {
        val uid = requireVerifiedCustomerUid(session)
        val mimeType = appContext.contentResolver.getType(imageUri) ?: "image/jpeg"
        val bytes = withContext(Dispatchers.IO) {
            appContext.contentResolver.openInputStream(imageUri)?.use { it.readBytes() }
                ?: throw IllegalStateException("Unable to read selected image.")
        }
        if (bytes.isEmpty()) {
            throw IllegalStateException("Selected image file is empty.")
        }
        if (bytes.size > MAX_IMAGE_BYTES) {
            throw IllegalStateException("Image exceeds 5 MB limit.")
        }
        val extension = when {
            mimeType.contains("png") -> "png"
            mimeType.contains("webp") -> "webp"
            else -> "jpg"
        }
        val ref = storage.reference
            .child("customers")
            .child(uid)
            .child(folder)
            .child("${UUID.randomUUID()}.$extension")
        val metadata = StorageMetadata.Builder()
            .setContentType(mimeType)
            .build()
        ref.putBytes(bytes, metadata).await()
        ref.downloadUrl.await().toString()
    }

    suspend fun updateCustomerProfile(
        session: AuthenticatedSession.StandardUser,
        fullName: String,
        phoneNumber: String,
        photoUrl: String?
    ): Result<Unit> = runCatching {
        val uid = requireVerifiedCustomerUid(session)
        val trimmedName = fullName.trim()
        val trimmedPhone = phoneNumber.trim()
        if (trimmedName.length < 2 || trimmedPhone.length < 6) {
            throw IllegalArgumentException("Valid full name and phone number are required.")
        }
        val updates = hashMapOf<String, Any>(
            "fullName" to trimmedName,
            "phoneNumber" to trimmedPhone,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (!photoUrl.isNullOrBlank()) {
            updates["photoUrl"] = photoUrl.trim()
        }
        db.collection(COLLECTION_USERS).document(uid).update(updates).await()
        Unit
    }.onFailure {
        handleFirestoreError(it, OperationType.UPDATE, "$COLLECTION_USERS/${session.uid}")
    }

    suspend fun createTransportRequest(
        session: AuthenticatedSession.StandardUser,
        customerName: String,
        draft: CargoRequestDraft
    ): Result<String> = runCatching {
        val uid = requireVerifiedCustomerUid(session)
        val docRef = db.collection(COLLECTION_OPERATIONS).document()
        val payload = hashMapOf<String, Any>(
            "type" to OperationTypeCategory.TRANSPORT_REQUEST.firestoreValue,
            "status" to OperationStatus.REQUESTED.firestoreValue,
            "customerUid" to uid,
            "customerName" to customerName.ifBlank { session.email },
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

    suspend fun updateTransportRequest(
        session: AuthenticatedSession.StandardUser,
        operationId: String,
        draft: CargoRequestDraft
    ): Result<Unit> = runCatching {
        requireVerifiedCustomerUid(session)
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

    suspend fun cancelTransportRequest(
        session: AuthenticatedSession.StandardUser,
        operationId: String,
        reason: String
    ): Result<Unit> = runCatching {
        requireVerifiedCustomerUid(session)
        db.collection(COLLECTION_OPERATIONS).document(operationId)
            .update(
                mapOf(
                    "status" to OperationStatus.CANCELLED.firestoreValue,
                    "cancellationReason" to reason.trim().ifBlank { "Cancelled by customer" },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        Unit
    }.onFailure {
        handleFirestoreError(it, OperationType.UPDATE, "$COLLECTION_OPERATIONS/$operationId")
    }

    suspend fun deleteTransportRequest(
        session: AuthenticatedSession.StandardUser,
        operationId: String
    ): Result<Unit> = runCatching {
        requireVerifiedCustomerUid(session)
        db.collection(COLLECTION_OPERATIONS).document(operationId).delete().await()
        Unit
    }.onFailure {
        handleFirestoreError(it, OperationType.DELETE, "$COLLECTION_OPERATIONS/$operationId")
    }

    suspend fun sendBookingRequest(
        session: AuthenticatedSession.StandardUser,
        customerName: String,
        driverUid: String,
        driverName: String,
        vehicle: Vehicle,
        requestOp: Operation,
        proposedPriceDzd: Double,
        isReturnMatch: Boolean,
        message: String
    ): Result<String> = runCatching {
        val uid = requireVerifiedCustomerUid(session)
        if (requestOp.resolvedType() != OperationTypeCategory.TRANSPORT_REQUEST ||
            requestOp.resolvedStatus() != OperationStatus.REQUESTED ||
            requestOp.acceptedOfferId.isNotBlank()
        ) {
            throw IllegalStateException("This transport request is no longer open for booking.")
        }
        if (vehicle.resolvedStatus() != com.example.core.model.VehicleStatus.APPROVED ||
            vehicle.resolvedAvailability() != com.example.core.model.VehicleAvailabilityStatus.AVAILABLE
        ) {
            throw IllegalStateException("Selected vehicle is not approved and available.")
        }
        if (requestOp.weightKg > 0.0 && vehicle.resolvedAvailableCapacityKg() < requestOp.weightKg) {
            throw IllegalStateException("Selected vehicle does not have sufficient remaining capacity.")
        }
        val requiredCat = requestOp.requiredVehicleCategory.takeIf { it.isNotBlank() }
            ?.let { com.example.core.model.VehicleCategory.fromFirestoreOrType(it) }
        if (requiredCat != null && vehicle.resolvedCategory() != requiredCat) {
            throw IllegalStateException("Selected vehicle category does not match the request requirement.")
        }
        if (!com.example.domain.SmartMatchingEngine.dimensionsFitVehicle(requestOp, vehicle.resolvedCategory())) {
            throw IllegalStateException("Cargo dimensions exceed this vehicle category bay limits.")
        }

        val offerId = "${requestOp.id}_book_$driverUid"
        val offerRef = db.collection(COLLECTION_CARGO_OFFERS).document(offerId)
        val existing = offerRef.get().await()
        if (existing.exists() &&
            existing.getString("status") in listOf(OfferStatus.PENDING.firestoreValue, OfferStatus.ACCEPTED.firestoreValue)
        ) {
            throw IllegalStateException("A booking request is already pending or accepted with this driver.")
        }
        val payload = mapOf(
            "operationId" to requestOp.id,
            "driverUid" to driverUid,
            "driverName" to driverName,
            "ownerUid" to uid,
            "ownerName" to customerName.ifBlank { session.email },
            "ownerRole" to AccountType.CUSTOMER.firestoreValue,
            "vehicleId" to vehicle.id,
            "vehicleSummary" to "${vehicle.brandModel} (${vehicle.plateNumber})",
            "originWilaya" to requestOp.originWilaya,
            "destinationWilaya" to requestOp.destinationWilaya,
            "cargoDescription" to requestOp.cargoTitle.ifBlank { requestOp.cargoDescription },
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
            title = "New Customer Booking • ${requestOp.originWilaya} -> ${requestOp.destinationWilaya}",
            message = "$customerName sent a booking request (${proposedPriceDzd.toLong()} DZD).",
            category = "BOOKING_REQUEST",
            relatedId = offerRef.id
        )
        offerRef.id
    }.onFailure {
        handleFirestoreError(it, OperationType.CREATE, COLLECTION_CARGO_OFFERS)
    }

    suspend fun acceptDriverOffer(
        session: AuthenticatedSession.StandardUser,
        customerName: String,
        offer: CargoOffer,
        competingPendingOffers: List<CargoOffer>
    ): Result<String> = runCatching {
        val uid = requireVerifiedCustomerUid(session)
        if (offer.resolvedDirection() != OfferDirection.DRIVER_TO_CARGO ||
            offer.resolvedStatus() != OfferStatus.PENDING
        ) {
            throw IllegalStateException("Offer is no longer pending.")
        }
        val requestRef = db.collection(COLLECTION_OPERATIONS).document(offer.operationId)
        val offerRef = db.collection(COLLECTION_CARGO_OFFERS).document(offer.id)
        val shipmentRef = db.collection(COLLECTION_OPERATIONS).document()

        db.runTransaction { tx ->
            val requestSnap = tx.get(requestRef)
            val offerSnap = tx.get(offerRef)
            if (!requestSnap.exists()) {
                throw IllegalStateException("Transport request no longer exists.")
            }
            val currentStatus = requestSnap.getString("status")
            val existingAcceptedId = requestSnap.getString("acceptedOfferId").orEmpty()
            if (currentStatus != OperationStatus.REQUESTED.firestoreValue || existingAcceptedId.isNotBlank()) {
                throw IllegalStateException("Transport request already has an accepted driver.")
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
                requestRef,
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
                "customerUid" to uid,
                "customerName" to customerName.ifBlank { session.email },
                "driverUid" to offer.driverUid,
                "driverName" to offer.driverName,
                "vehicleId" to offer.vehicleId,
                "originWilaya" to (requestSnap.getString("originWilaya") ?: offer.originWilaya),
                "originCity" to requestSnap.getString("originCity").orEmpty(),
                "pickupAddress" to requestSnap.getString("pickupAddress").orEmpty(),
                "destinationWilaya" to (requestSnap.getString("destinationWilaya") ?: offer.destinationWilaya),
                "destinationCity" to requestSnap.getString("destinationCity").orEmpty(),
                "deliveryAddress" to requestSnap.getString("deliveryAddress").orEmpty(),
                "cargoTitle" to requestSnap.getString("cargoTitle").orEmpty(),
                "cargoCategory" to requestSnap.getString("cargoCategory").orEmpty(),
                "cargoDescription" to (requestSnap.getString("cargoDescription") ?: offer.cargoDescription),
                "weightKg" to (requestSnap.getDouble("weightKg") ?: 0.0),
                "agreedCashAmountDzd" to offer.proposedPriceDzd,
                "acceptedOfferId" to offer.id,
                "driverConfirmedCompletion" to false,
                "counterpartyConfirmedCompletion" to false,
                "commissionStatus" to "NOT_APPLICABLE",
                "hasProblemReport" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            requestSnap.getLong("preferredDateMillis")?.let { shipmentPayload["preferredDateMillis"] = it }
            requestSnap.getLong("deliveryDeadlineMillis")?.let { shipmentPayload["deliveryDeadlineMillis"] = it }
            requestSnap.getDouble("pickupLatitude")?.let { shipmentPayload["pickupLatitude"] = it }
            requestSnap.getDouble("pickupLongitude")?.let { shipmentPayload["pickupLongitude"] = it }
            requestSnap.getDouble("destinationLatitude")?.let { shipmentPayload["destinationLatitude"] = it }
            requestSnap.getDouble("destinationLongitude")?.let { shipmentPayload["destinationLongitude"] = it }
            requestSnap.getDouble("estimatedDistanceKm")?.let { shipmentPayload["estimatedDistanceKm"] = it }
            requestSnap.getLong("estimatedDurationMinutes")?.toInt()?.let { shipmentPayload["estimatedDurationMinutes"] = it }
            requestSnap.getString("encodedPolyline")?.takeIf { it.isNotBlank() }?.let { shipmentPayload["encodedPolyline"] = it }
            tx.set(shipmentRef, shipmentPayload)
        }.await()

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
                        message = "The customer assigned this delivery to another driver.",
                        category = "OFFER_UPDATE",
                        relatedId = other.id
                    )
                }
            }

        sendUserNotification(
            targetUid = offer.driverUid,
            senderUid = uid,
            title = "Offer Accepted • ${offer.originWilaya} -> ${offer.destinationWilaya}",
            message = "$customerName accepted your offer (${offer.proposedPriceDzd.toLong()} DZD).",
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
        val uid = requireVerifiedCustomerUid(session)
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
            message = "Customer declined your offer.",
            category = "OFFER_UPDATE",
            relatedId = offer.id
        )
        Unit
    }.onFailure {
        handleFirestoreError(it, OperationType.UPDATE, "$COLLECTION_CARGO_OFFERS/${offer.id}")
    }

    suspend fun confirmDeliveryCompletion(
        session: AuthenticatedSession.StandardUser,
        shipment: Operation
    ): Result<Unit> = runCatching {
        requireVerifiedCustomerUid(session)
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

    suspend fun reportDeliveryProblem(
        session: AuthenticatedSession.StandardUser,
        shipment: Operation,
        problemNote: String
    ): Result<Unit> = runCatching {
        requireVerifiedCustomerUid(session)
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

    suspend fun cancelAcceptedDelivery(
        session: AuthenticatedSession.StandardUser,
        shipment: Operation,
        reason: String
    ): Result<Unit> = runCatching {
        val uid = requireVerifiedCustomerUid(session)
        if (shipment.resolvedStatus() != OperationStatus.ACCEPTED) {
            throw IllegalStateException("Only accepted deliveries before start can be cancelled.")
        }
        db.collection(COLLECTION_OPERATIONS).document(shipment.id)
            .update(
                mapOf(
                    "status" to OperationStatus.CANCELLED.firestoreValue,
                    "cancellationReason" to reason.trim().ifBlank { "Cancelled by customer" },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        if (shipment.driverUid.isNotBlank()) {
            sendUserNotification(
                targetUid = shipment.driverUid,
                senderUid = uid,
                title = "Delivery Cancelled • ${shipment.originWilaya} -> ${shipment.destinationWilaya}",
                message = reason.trim().ifBlank { "The customer cancelled this accepted delivery." },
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
        customerName: String,
        shipment: Operation,
        rating: Int,
        comment: String
    ): Result<String> = runCatching {
        val uid = requireVerifiedCustomerUid(session)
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
                "authorName" to customerName.ifBlank { session.email },
                "authorRole" to AccountType.CUSTOMER.firestoreValue,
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
        val uid = runCatching { requireVerifiedCustomerUid(session) }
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
        val uid = runCatching { requireVerifiedCustomerUid(session) }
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
        val uid = runCatching { requireVerifiedCustomerUid(session) }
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
        customerName: String,
        driverUid: String,
        driverName: String,
        operationId: String,
        routeSummary: String,
        contextType: ConversationContextType? = null,
        contextTitle: String = ""
    ): Result<String> {
        val uid = runCatching { requireVerifiedCustomerUid(session) }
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
            ownerName = customerName.ifBlank { session.email },
            ownerRole = AccountType.CUSTOMER,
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
        val uid = runCatching { requireVerifiedCustomerUid(session) }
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
        val uid = runCatching { requireVerifiedCustomerUid(session) }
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
        runCatching { requireVerifiedCustomerUid(session) }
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
        private const val MAX_IMAGE_BYTES = 5 * 1024 * 1024
        const val COLLECTION_USERS = "users"
        const val SUBCOLLECTION_NOTIFICATIONS = "notifications"
        const val COLLECTION_VEHICLES = "vehicles"
        const val COLLECTION_OPERATIONS = "operations"
        const val COLLECTION_CARGO_OFFERS = "cargoOffers"
        const val COLLECTION_REVIEWS = "reviews"
        const val COLLECTION_CONVERSATIONS = "conversations"
        const val SUBCOLLECTION_MESSAGES = "messages"
        const val COLLECTION_DRIVER_PROFILES = "driverProfiles"
    }
}
