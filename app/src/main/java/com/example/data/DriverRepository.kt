package com.example.data

import android.content.Context
import android.net.Uri
import com.example.R
import com.example.core.firebase.OperationType
import com.example.core.firebase.handleFirestoreError
import com.example.core.model.AccountType
import com.example.core.model.AuthenticatedSession
import com.example.core.model.CargoOffer
import com.example.core.model.ChatMessage
import com.example.core.model.CommissionRecord
import com.example.core.model.Conversation
import com.example.core.model.ConversationContextType
import com.example.core.model.ConversationStatus
import com.example.core.model.DeviceTokenRecord
import com.example.core.model.DriverAvailabilityStatus
import com.example.core.model.DriverNotificationItem
import com.example.core.model.DriverReview
import com.example.core.model.NotificationPreferencesDoc
import com.example.core.model.OfferDirection
import com.example.core.model.OfferStatus
import com.example.core.model.Operation
import com.example.core.model.OperationStatus
import com.example.core.model.OperationTypeCategory
import com.example.core.model.SavedCargoMatch
import com.example.core.model.SmartCargoMatch
import com.example.core.model.Vehicle
import com.example.core.model.VehicleAvailabilityStatus
import com.example.core.model.VehicleCategory
import com.example.core.model.VehicleStatus
import com.example.domain.MessagingLogic
import com.example.domain.NotificationLogic
import com.example.domain.SmartMatchingEngine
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

class DriverRepository(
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

    private fun requireVerifiedDriverUid(session: AuthenticatedSession.StandardUser): String {
        val currentUser = auth.currentUser
            ?: throw IllegalStateException("Authenticated Firebase session missing.")
        if (currentUser.uid.isBlank() || currentUser.uid != session.uid || !currentUser.isEmailVerified) {
            throw IllegalStateException("Driver verification check failed.")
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

    fun observeDriverVehicles(driverUid: String): Flow<StreamResult<Vehicle>> =
        observeQuery(
            query = db.collection(COLLECTION_VEHICLES).whereEqualTo("driverUid", driverUid),
            pathLabel = COLLECTION_VEHICLES,
            clazz = Vehicle::class.java,
            sorter = { list -> list.sortedByDescending { it.createdAt?.seconds ?: 0L } }
        )

    fun observeDriverOperations(driverUid: String): Flow<StreamResult<Operation>> =
        observeQuery(
            query = db.collection(COLLECTION_OPERATIONS).whereEqualTo("driverUid", driverUid),
            pathLabel = COLLECTION_OPERATIONS,
            clazz = Operation::class.java,
            sorter = { list -> list.sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L } }
        )

    fun observeOpenCargoRequests(): Flow<StreamResult<Operation>> =
        observeQuery(
            query = db.collection(COLLECTION_OPERATIONS)
                .whereEqualTo("type", OperationTypeCategory.TRANSPORT_REQUEST.firestoreValue)
                .whereEqualTo("status", OperationStatus.REQUESTED.firestoreValue),
            pathLabel = "$COLLECTION_OPERATIONS/open_cargo",
            clazz = Operation::class.java,
            sorter = { list -> list.sortedByDescending { it.createdAt?.seconds ?: 0L } }
        )

    fun observeDriverOffers(driverUid: String): Flow<StreamResult<CargoOffer>> =
        observeQuery(
            query = db.collection(COLLECTION_CARGO_OFFERS).whereEqualTo("driverUid", driverUid),
            pathLabel = COLLECTION_CARGO_OFFERS,
            clazz = CargoOffer::class.java,
            sorter = { list -> list.sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L } }
        )

    fun observeDriverCommissions(driverUid: String): Flow<StreamResult<CommissionRecord>> =
        observeQuery(
            query = db.collection(COLLECTION_COMMISSION_RECORDS).whereEqualTo("payerUid", driverUid),
            pathLabel = COLLECTION_COMMISSION_RECORDS,
            clazz = CommissionRecord::class.java,
            sorter = { list -> list.sortedByDescending { it.createdAt?.seconds ?: 0L } }
        )

    fun observeDriverReviews(driverUid: String): Flow<StreamResult<DriverReview>> =
        observeQuery(
            query = db.collection(COLLECTION_REVIEWS).whereEqualTo("targetUid", driverUid),
            pathLabel = COLLECTION_REVIEWS,
            clazz = DriverReview::class.java,
            sorter = { list -> list.sortedByDescending { it.createdAt?.seconds ?: 0L } }
        )

    fun observeDriverNotifications(
        driverUid: String,
        limit: Int = NotificationLogic.NOTIFICATIONS_PAGE_SIZE
    ): Flow<StreamResult<DriverNotificationItem>> =
        NotificationRepositorySupport.observeNotifications(
            db = db,
            uid = driverUid,
            limit = limit,
            onError = ::handleFirestoreError
        )

    suspend fun loadOlderNotifications(
        session: AuthenticatedSession.StandardUser,
        beforeTimestamp: Timestamp,
        limit: Int = NotificationLogic.NOTIFICATIONS_PAGE_SIZE
    ): Result<List<DriverNotificationItem>> {
        val uid = runCatching { requireVerifiedDriverUid(session) }
            .getOrElse { return Result.failure(it) }
        return NotificationRepositorySupport.loadOlderNotifications(
            db = db,
            uid = uid,
            beforeTimestamp = beforeTimestamp,
            limit = limit,
            onError = ::handleFirestoreError
        )
    }

    fun observeNotificationPreferences(driverUid: String): Flow<NotificationPreferencesDoc> =
        NotificationRepositorySupport.observeNotificationPreferences(
            db = db,
            uid = driverUid,
            onError = ::handleFirestoreError
        )

    suspend fun saveNotificationPreferences(
        session: AuthenticatedSession.StandardUser,
        prefs: NotificationPreferencesDoc
    ): Result<Unit> {
        val uid = runCatching { requireVerifiedDriverUid(session) }
            .getOrElse { return Result.failure(it) }
        return NotificationRepositorySupport.saveNotificationPreferences(
            db = db,
            uid = uid,
            prefs = prefs,
            onError = ::handleFirestoreError
        )
    }

    fun observeDeviceTokens(driverUid: String): Flow<StreamResult<DeviceTokenRecord>> =
        NotificationRepositorySupport.observeDeviceTokens(
            db = db,
            uid = driverUid,
            onError = ::handleFirestoreError
        )

    suspend fun syncCurrentDeviceToken(
        session: AuthenticatedSession.StandardUser,
        languageCode: String
    ): Result<String> {
        val uid = runCatching { requireVerifiedDriverUid(session) }
            .getOrElse { return Result.failure(it) }
        return NotificationRepositorySupport.syncCurrentFcmToken(
            db = db,
            context = appContext,
            uid = uid,
            languageCode = languageCode,
            onError = ::handleFirestoreError
        )
    }

    fun observeDriverConversations(driverUid: String): Flow<StreamResult<Conversation>> =
        MessagingRepositorySupport.observeUserConversations(
            db = db,
            uid = driverUid,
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

    fun observeSavedMatches(driverUid: String): Flow<StreamResult<SavedCargoMatch>> =
        observeQuery(
            query = db.collection(COLLECTION_USERS)
                .document(driverUid)
                .collection(SUBCOLLECTION_SAVED_MATCHES)
                .orderBy("savedAt", Query.Direction.DESCENDING),
            pathLabel = "$COLLECTION_USERS/$driverUid/$SUBCOLLECTION_SAVED_MATCHES",
            clazz = SavedCargoMatch::class.java
        )

    suspend fun uploadImageToStorage(
        session: AuthenticatedSession.StandardUser,
        imageUri: Uri,
        folder: String
    ): Result<String> = runCatching {
        val uid = requireVerifiedDriverUid(session)
        val mimeType = appContext.contentResolver.getType(imageUri) ?: "image/jpeg"
        val bytes = withContext(Dispatchers.IO) {
            appContext.contentResolver.openInputStream(imageUri)?.use { stream ->
                stream.readBytes()
            } ?: throw IllegalStateException("Unable to read selected image.")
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
            .child("drivers")
            .child(uid)
            .child(folder)
            .child("${UUID.randomUUID()}.$extension")
        val metadata = StorageMetadata.Builder()
            .setContentType(mimeType)
            .build()
        ref.putBytes(bytes, metadata).await()
        ref.downloadUrl.await().toString()
    }

    suspend fun syncDriverPublicProfile(
        session: AuthenticatedSession.StandardUser,
        fullNameOverride: String? = null,
        photoUrlOverride: String? = null,
        availabilityOverride: DriverAvailabilityStatus? = null
    ): Result<Unit> = runCatching {
        val uid = requireVerifiedDriverUid(session)
        val profile = session.profile
        val resolvedName = fullNameOverride?.trim()?.takeIf { it.length >= 2 }
            ?: profile?.fullName?.trim()?.takeIf { it.length >= 2 }
            ?: session.email.substringBefore("@").ifBlank { "Driver" }
        val resolvedPhoto = photoUrlOverride?.trim() ?: profile?.photoUrl.orEmpty()
        val resolvedAvailability = availabilityOverride
            ?: profile?.resolvedAvailabilityStatus()
            ?: DriverAvailabilityStatus.AVAILABLE
        val isVerified = (session.emailVerified || profile?.emailVerified == true) &&
            profile?.resolvedAccountStatus() == com.example.core.model.AccountStatus.ACTIVE

        val docRef = db.collection(COLLECTION_DRIVER_PROFILES).document(uid)
        val snap = docRef.get().await()
        if (!snap.exists()) {
            docRef.set(
                mapOf(
                    "driverUid" to uid,
                    "fullName" to resolvedName,
                    "photoUrl" to resolvedPhoto,
                    "availabilityStatus" to resolvedAvailability.firestoreValue,
                    "verified" to isVerified,
                    "rating" to 0.0,
                    "ratingsCount" to 0,
                    "completedOperationsCount" to 0,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            docRef.update(
                mapOf(
                    "fullName" to resolvedName,
                    "photoUrl" to resolvedPhoto,
                    "availabilityStatus" to resolvedAvailability.firestoreValue,
                    "verified" to isVerified,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        Unit
    }.onFailure {
        handleFirestoreError(it, OperationType.WRITE, "$COLLECTION_DRIVER_PROFILES/${session.uid}")
    }

    suspend fun updateDriverAvailability(
        session: AuthenticatedSession.StandardUser,
        status: DriverAvailabilityStatus
    ): Result<Unit> = runCatching {
        val uid = requireVerifiedDriverUid(session)
        db.collection(COLLECTION_USERS).document(uid)
            .update(
                mapOf(
                    "availabilityStatus" to status.firestoreValue,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        syncDriverPublicProfile(session = session, availabilityOverride = status)
        Unit
    }.onFailure {
        handleFirestoreError(it, OperationType.UPDATE, "$COLLECTION_USERS/${session.uid}")
    }

    suspend fun updateDriverLocation(
        session: AuthenticatedSession.StandardUser,
        latitude: Double?,
        longitude: Double?,
        locationLabel: String,
        sharingEnabled: Boolean
    ): Result<Unit> = runCatching {
        val uid = requireVerifiedDriverUid(session)
        val hasCoords = sharingEnabled &&
            latitude != null && longitude != null &&
            com.example.core.model.CoordinateValidator.isValidCoordinate(latitude, longitude)

        val userUpdates = hashMapOf<String, Any>(
            "locationSharingEnabled" to sharingEnabled,
            "currentLocationLabel" to if (sharingEnabled) locationLabel.trim().take(140) else "",
            "locationUpdatedAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (hasCoords) {
            userUpdates["currentLatitude"] = latitude!!
            userUpdates["currentLongitude"] = longitude!!
        } else if (!sharingEnabled) {
            userUpdates["currentLatitude"] = FieldValue.delete()
            userUpdates["currentLongitude"] = FieldValue.delete()
        }
        db.collection(COLLECTION_USERS).document(uid).update(userUpdates).await()

        val profileRef = db.collection(COLLECTION_DRIVER_PROFILES).document(uid)
        val profileSnap = profileRef.get().await()
        if (!profileSnap.exists()) {
            syncDriverPublicProfile(session)
        }
        val publicUpdates = hashMapOf<String, Any>(
            "locationSharingEnabled" to sharingEnabled,
            "currentLocationLabel" to if (sharingEnabled) locationLabel.trim().take(140) else "",
            "locationUpdatedAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (hasCoords) {
            publicUpdates["currentLatitude"] = latitude!!
            publicUpdates["currentLongitude"] = longitude!!
        } else if (!sharingEnabled) {
            publicUpdates["currentLatitude"] = FieldValue.delete()
            publicUpdates["currentLongitude"] = FieldValue.delete()
        }
        profileRef.update(publicUpdates).await()
        Unit
    }.onFailure {
        handleFirestoreError(it, OperationType.UPDATE, "$COLLECTION_DRIVER_PROFILES/${session.uid}")
    }

    suspend fun updateDriverProfile(
        session: AuthenticatedSession.StandardUser,
        fullName: String,
        phoneNumber: String,
        photoUrl: String?
    ): Result<Unit> = runCatching {
        val uid = requireVerifiedDriverUid(session)
        val updates = mutableMapOf<String, Any>(
            "fullName" to fullName.trim(),
            "phoneNumber" to phoneNumber.trim(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (!photoUrl.isNullOrBlank()) {
            updates["photoUrl"] = photoUrl.trim()
        }
        db.collection(COLLECTION_USERS).document(uid).update(updates).await()
        syncDriverPublicProfile(
            session = session,
            fullNameOverride = fullName,
            photoUrlOverride = photoUrl
        )
        Unit
    }.onFailure {
        handleFirestoreError(it, OperationType.UPDATE, "$COLLECTION_USERS/${session.uid}")
    }

    suspend fun addVehicle(
        session: AuthenticatedSession.StandardUser,
        driverName: String,
        category: VehicleCategory,
        brandModel: String,
        plateNumber: String,
        registrationInfo: String,
        year: Int,
        maxCapacityKg: Double,
        availableCapacityKg: Double,
        availabilityStatus: VehicleAvailabilityStatus,
        imageUrls: List<String>
    ): Result<String> = runCatching {
        val uid = requireVerifiedDriverUid(session)
        val docRef = db.collection(COLLECTION_VEHICLES).document()
        val payload = mapOf(
            "driverUid" to uid,
            "driverName" to driverName.ifBlank { session.email },
            "plateNumber" to plateNumber.trim().uppercase(),
            "registrationInfo" to registrationInfo.trim(),
            "vehicleCategory" to category.firestoreValue,
            "vehicleType" to category.firestoreValue,
            "brandModel" to brandModel.trim(),
            "year" to year.coerceIn(1980, 2100),
            "capacityKg" to maxCapacityKg,
            "maxCapacityKg" to maxCapacityKg,
            "availableCapacityKg" to availableCapacityKg.coerceIn(0.0, maxCapacityKg),
            "availabilityStatus" to availabilityStatus.firestoreValue,
            "imageUrls" to imageUrls.take(10),
            "status" to VehicleStatus.PENDING.firestoreValue,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        docRef.set(payload).await()
        docRef.id
    }.onFailure {
        handleFirestoreError(it, OperationType.CREATE, COLLECTION_VEHICLES)
    }

    suspend fun updateVehicleSpecs(
        session: AuthenticatedSession.StandardUser,
        vehicleId: String,
        category: VehicleCategory,
        brandModel: String,
        plateNumber: String,
        registrationInfo: String,
        year: Int,
        maxCapacityKg: Double,
        availableCapacityKg: Double,
        availabilityStatus: VehicleAvailabilityStatus,
        imageUrls: List<String>
    ): Result<Unit> = runCatching {
        requireVerifiedDriverUid(session)
        val updates = mapOf(
            "plateNumber" to plateNumber.trim().uppercase(),
            "registrationInfo" to registrationInfo.trim(),
            "vehicleCategory" to category.firestoreValue,
            "vehicleType" to category.firestoreValue,
            "brandModel" to brandModel.trim(),
            "year" to year.coerceIn(1980, 2100),
            "capacityKg" to maxCapacityKg,
            "maxCapacityKg" to maxCapacityKg,
            "availableCapacityKg" to availableCapacityKg.coerceIn(0.0, maxCapacityKg),
            "availabilityStatus" to availabilityStatus.firestoreValue,
            "imageUrls" to imageUrls.take(10),
            "status" to VehicleStatus.PENDING.firestoreValue,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection(COLLECTION_VEHICLES).document(vehicleId).update(updates).await()
        Unit
    }.onFailure {
        handleFirestoreError(it, OperationType.UPDATE, "$COLLECTION_VEHICLES/$vehicleId")
    }

    suspend fun updateVehicleOperationalStatus(
        session: AuthenticatedSession.StandardUser,
        vehicle: Vehicle,
        availableCapacityKg: Double,
        availabilityStatus: VehicleAvailabilityStatus
    ): Result<Unit> = runCatching {
        requireVerifiedDriverUid(session)
        val clampedCapacity = availableCapacityKg.coerceIn(0.0, vehicle.resolvedMaxCapacityKg())
        db.collection(COLLECTION_VEHICLES).document(vehicle.id)
            .update(
                mapOf(
                    "availableCapacityKg" to clampedCapacity,
                    "availabilityStatus" to availabilityStatus.firestoreValue,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        Unit
    }.onFailure {
        handleFirestoreError(it, OperationType.UPDATE, "$COLLECTION_VEHICLES/${vehicle.id}")
    }

    suspend fun deleteVehicle(
        session: AuthenticatedSession.StandardUser,
        vehicleId: String
    ): Result<Unit> = runCatching {
        requireVerifiedDriverUid(session)
        db.collection(COLLECTION_VEHICLES).document(vehicleId).delete().await()
        Unit
    }.onFailure {
        handleFirestoreError(it, OperationType.DELETE, "$COLLECTION_VEHICLES/$vehicleId")
    }

    suspend fun publishTrip(
        session: AuthenticatedSession.StandardUser,
        driverName: String,
        vehicle: Vehicle,
        originWilaya: String,
        destinationWilaya: String,
        departureDateMillis: Long,
        returnDateMillis: Long?,
        availableCapacityKg: Double,
        notes: String,
        originCity: String = "",
        pickupAddress: String = "",
        pickupLatitude: Double? = null,
        pickupLongitude: Double? = null,
        destinationCity: String = "",
        deliveryAddress: String = "",
        destinationLatitude: Double? = null,
        destinationLongitude: Double? = null,
        estimatedDistanceKm: Double? = null,
        estimatedDurationMinutes: Int? = null,
        encodedPolyline: String = ""
    ): Result<String> = runCatching {
        val uid = requireVerifiedDriverUid(session)
        val docRef = db.collection(COLLECTION_OPERATIONS).document()
        val payload = hashMapOf<String, Any>(
            "type" to OperationTypeCategory.PUBLISHED_TRIP.firestoreValue,
            "status" to OperationStatus.PUBLISHED.firestoreValue,
            "driverUid" to uid,
            "driverName" to driverName.ifBlank { session.email },
            "vehicleId" to vehicle.id,
            "vehicleCategory" to vehicle.resolvedCategory().firestoreValue,
            "vehiclePlate" to vehicle.plateNumber,
            "originWilaya" to originWilaya.trim(),
            "originCity" to originCity.trim(),
            "pickupAddress" to pickupAddress.trim(),
            "destinationWilaya" to destinationWilaya.trim(),
            "destinationCity" to destinationCity.trim(),
            "deliveryAddress" to deliveryAddress.trim(),
            "departureDateMillis" to departureDateMillis,
            "availableCapacityKg" to availableCapacityKg.coerceIn(0.0, vehicle.resolvedMaxCapacityKg()),
            "notes" to notes.trim(),
            "agreedCashAmountDzd" to 0.0,
            "driverConfirmedCompletion" to false,
            "counterpartyConfirmedCompletion" to false,
            "commissionStatus" to "NOT_APPLICABLE",
            "hasProblemReport" to false,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (returnDateMillis != null && returnDateMillis >= departureDateMillis) {
            payload["returnDateMillis"] = returnDateMillis
        }
        if (pickupLatitude != null && pickupLongitude != null) {
            payload["pickupLatitude"] = pickupLatitude
            payload["pickupLongitude"] = pickupLongitude
        }
        if (destinationLatitude != null && destinationLongitude != null) {
            payload["destinationLatitude"] = destinationLatitude
            payload["destinationLongitude"] = destinationLongitude
        }
        if (estimatedDistanceKm != null && estimatedDistanceKm >= 0.0) {
            payload["estimatedDistanceKm"] = estimatedDistanceKm
        }
        if (estimatedDurationMinutes != null && estimatedDurationMinutes >= 0) {
            payload["estimatedDurationMinutes"] = estimatedDurationMinutes
        }
        if (encodedPolyline.isNotBlank()) {
            payload["encodedPolyline"] = encodedPolyline.take(12000)
        }
        docRef.set(payload).await()
        docRef.id
    }.onFailure {
        handleFirestoreError(it, OperationType.CREATE, COLLECTION_OPERATIONS)
    }

    suspend fun updateTrip(
        session: AuthenticatedSession.StandardUser,
        tripId: String,
        vehicle: Vehicle,
        originWilaya: String,
        destinationWilaya: String,
        departureDateMillis: Long,
        returnDateMillis: Long?,
        availableCapacityKg: Double,
        notes: String,
        newStatus: OperationStatus,
        originCity: String = "",
        pickupAddress: String = "",
        pickupLatitude: Double? = null,
        pickupLongitude: Double? = null,
        destinationCity: String = "",
        deliveryAddress: String = "",
        destinationLatitude: Double? = null,
        destinationLongitude: Double? = null,
        estimatedDistanceKm: Double? = null,
        estimatedDurationMinutes: Int? = null,
        encodedPolyline: String = ""
    ): Result<Unit> = runCatching {
        requireVerifiedDriverUid(session)
        val updates = hashMapOf<String, Any>(
            "vehicleId" to vehicle.id,
            "vehicleCategory" to vehicle.resolvedCategory().firestoreValue,
            "vehiclePlate" to vehicle.plateNumber,
            "originWilaya" to originWilaya.trim(),
            "originCity" to originCity.trim(),
            "pickupAddress" to pickupAddress.trim(),
            "destinationWilaya" to destinationWilaya.trim(),
            "destinationCity" to destinationCity.trim(),
            "deliveryAddress" to deliveryAddress.trim(),
            "departureDateMillis" to departureDateMillis,
            "availableCapacityKg" to availableCapacityKg.coerceIn(0.0, vehicle.resolvedMaxCapacityKg()),
            "notes" to notes.trim(),
            "status" to newStatus.firestoreValue,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (returnDateMillis != null && returnDateMillis >= departureDateMillis) {
            updates["returnDateMillis"] = returnDateMillis
        }
        if (pickupLatitude != null && pickupLongitude != null) {
            updates["pickupLatitude"] = pickupLatitude
            updates["pickupLongitude"] = pickupLongitude
        }
        if (destinationLatitude != null && destinationLongitude != null) {
            updates["destinationLatitude"] = destinationLatitude
            updates["destinationLongitude"] = destinationLongitude
        }
        if (estimatedDistanceKm != null && estimatedDistanceKm >= 0.0) {
            updates["estimatedDistanceKm"] = estimatedDistanceKm
        } else {
            updates["estimatedDistanceKm"] = FieldValue.delete()
        }
        if (estimatedDurationMinutes != null && estimatedDurationMinutes >= 0) {
            updates["estimatedDurationMinutes"] = estimatedDurationMinutes
        } else {
            updates["estimatedDurationMinutes"] = FieldValue.delete()
        }
        if (encodedPolyline.isNotBlank()) {
            updates["encodedPolyline"] = encodedPolyline.take(12000)
        } else {
            updates["encodedPolyline"] = FieldValue.delete()
        }
        if (newStatus == OperationStatus.COMPLETED) {
            updates["completedAt"] = FieldValue.serverTimestamp()
        }
        db.collection(COLLECTION_OPERATIONS).document(tripId).update(updates).await()
        Unit
    }.onFailure {
        handleFirestoreError(it, OperationType.UPDATE, "$COLLECTION_OPERATIONS/$tripId")
    }

    suspend fun cancelTrip(
        session: AuthenticatedSession.StandardUser,
        tripId: String,
        reason: String
    ): Result<Unit> = runCatching {
        requireVerifiedDriverUid(session)
        db.collection(COLLECTION_OPERATIONS).document(tripId)
            .update(
                mapOf(
                    "status" to OperationStatus.CANCELLED.firestoreValue,
                    "cancellationReason" to reason.trim(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        Unit
    }.onFailure {
        handleFirestoreError(it, OperationType.UPDATE, "$COLLECTION_OPERATIONS/$tripId")
    }

    suspend fun advanceShipment(
        session: AuthenticatedSession.StandardUser,
        operation: Operation,
        nextStatus: OperationStatus,
        confirmCompletion: Boolean,
        problemReportNote: String? = null
    ): Result<Unit> = runCatching {
        requireVerifiedDriverUid(session)
        val updates = hashMapOf<String, Any>(
            "status" to nextStatus.firestoreValue,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (confirmCompletion) {
            updates["driverConfirmedCompletion"] = true
        }
        if (nextStatus == OperationStatus.COMPLETED) {
            updates["completedAt"] = FieldValue.serverTimestamp()
        }
        if (!problemReportNote.isNullOrBlank()) {
            updates["hasProblemReport"] = true
            updates["problemReportNote"] = problemReportNote.trim()
        }
        db.collection(COLLECTION_OPERATIONS).document(operation.id).update(updates).await()
        Unit
    }.onFailure {
        handleFirestoreError(it, OperationType.UPDATE, "$COLLECTION_OPERATIONS/${operation.id}")
    }

    suspend fun submitCargoOffer(
        session: AuthenticatedSession.StandardUser,
        driverName: String,
        cargo: Operation,
        vehicle: Vehicle,
        proposedPriceDzd: Double,
        isReturnMatch: Boolean,
        message: String
    ): Result<String> = runCatching {
        val uid = requireVerifiedDriverUid(session)
        val ownerUid = cargo.counterpartyUid()
        if (ownerUid.isBlank()) {
            throw IllegalStateException("Cargo owner identifier is missing.")
        }
        val offerId = "${cargo.id}_$uid"
        val offerRef = db.collection(COLLECTION_CARGO_OFFERS).document(offerId)
        val existing = offerRef.get().await()
        if (existing.exists() && existing.getString("status") != OfferStatus.WITHDRAWN.firestoreValue) {
            throw IllegalStateException("Offer already submitted for this cargo.")
        }

        val payload = mapOf(
            "operationId" to cargo.id,
            "driverUid" to uid,
            "driverName" to driverName.ifBlank { session.email },
            "ownerUid" to ownerUid,
            "ownerName" to cargo.counterpartyName(),
            "ownerRole" to cargo.counterpartyRole().firestoreValue,
            "vehicleId" to vehicle.id,
            "vehicleSummary" to "${vehicle.brandModel} (${vehicle.plateNumber})",
            "originWilaya" to cargo.originWilaya,
            "destinationWilaya" to cargo.destinationWilaya,
            "cargoDescription" to cargo.cargoDescription,
            "proposedPriceDzd" to proposedPriceDzd,
            "offerDirection" to OfferDirection.DRIVER_TO_CARGO.firestoreValue,
            "status" to OfferStatus.PENDING.firestoreValue,
            "isReturnMatch" to isReturnMatch,
            "message" to message.trim(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        offerRef.set(payload).await()

        val notifRef = db.collection(COLLECTION_USERS)
            .document(ownerUid)
            .collection(SUBCOLLECTION_NOTIFICATIONS)
            .document()
        notifRef.set(
            mapOf(
                "userId" to ownerUid,
                "title" to "New Driver Offer • ${cargo.originWilaya} -> ${cargo.destinationWilaya}",
                "titleEn" to "New Driver Offer • ${cargo.originWilaya} -> ${cargo.destinationWilaya}",
                "titleAr" to "عرض نقل جديد • ${cargo.originWilaya} -> ${cargo.destinationWilaya}",
                "message" to "$driverName offered ${proposedPriceDzd.toLong()} DZD",
                "messageEn" to "$driverName offered ${proposedPriceDzd.toLong()} DZD",
                "messageAr" to "قدّم السائق $driverName عرضاً بقيمة ${proposedPriceDzd.toLong()} دج",
                "category" to "OFFER_UPDATE",
                "targetType" to "OFFER_DETAILS",
                "targetId" to offerId,
                "relatedId" to offerId,
                "sourceType" to "COUNTERPARTY",
                "read" to false,
                "createdByUid" to uid,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()

        offerId
    }.onFailure {
        handleFirestoreError(it, OperationType.CREATE, COLLECTION_CARGO_OFFERS)
    }

    suspend fun toggleSavedMatch(
        session: AuthenticatedSession.StandardUser,
        match: SmartCargoMatch,
        save: Boolean
    ): Result<Unit> = runCatching {
        val uid = requireVerifiedDriverUid(session)
        val docRef = db.collection(COLLECTION_USERS)
            .document(uid)
            .collection(SUBCOLLECTION_SAVED_MATCHES)
            .document(match.operation.id)
        if (save) {
            docRef.set(
                mapOf(
                    "operationId" to match.operation.id,
                    "driverUid" to uid,
                    "cargoTitle" to match.operation.cargoTitle.take(140),
                    "originWilaya" to match.operation.originWilaya,
                    "destinationWilaya" to match.operation.destinationWilaya,
                    "matchScore" to match.matchScore,
                    "routeType" to match.routeType.firestoreValue,
                    "agreedCashAmountDzd" to match.operation.agreedCashAmountDzd,
                    "weightKg" to match.operation.weightKg,
                    "savedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            docRef.delete().await()
        }
        Unit
    }.onFailure {
        handleFirestoreError(it, OperationType.WRITE, "$COLLECTION_USERS/${session.uid}/$SUBCOLLECTION_SAVED_MATCHES")
    }

    suspend fun acceptOpenCargoOpportunity(
        session: AuthenticatedSession.StandardUser,
        driverName: String,
        cargo: Operation,
        vehicle: Vehicle,
        isReturnMatch: Boolean
    ): Result<String> = runCatching {
        val uid = requireVerifiedDriverUid(session)
        val ownerUid = cargo.counterpartyUid()
        if (ownerUid.isBlank()) {
            throw IllegalStateException("Cargo owner identifier is missing.")
        }
        if (vehicle.resolvedStatus() != VehicleStatus.APPROVED ||
            vehicle.resolvedAvailability() != VehicleAvailabilityStatus.AVAILABLE
        ) {
            throw IllegalStateException("Selected vehicle is not approved and available.")
        }
        if (!SmartMatchingEngine.dimensionsFitVehicle(cargo, vehicle.resolvedCategory())) {
            throw IllegalStateException("Cargo dimensions exceed the selected vehicle capacity.")
        }
        val requiredCat = cargo.requiredVehicleCategory.takeIf { it.isNotBlank() }
            ?.let { VehicleCategory.fromFirestoreOrType(it) }
        if (requiredCat != null && vehicle.resolvedCategory() != requiredCat) {
            throw IllegalStateException("Selected vehicle category does not match cargo requirement.")
        }

        val offerId = "${cargo.id}_$uid"
        val cargoRef = db.collection(COLLECTION_OPERATIONS).document(cargo.id)
        val offerRef = db.collection(COLLECTION_CARGO_OFFERS).document(offerId)
        val vehicleRef = db.collection(COLLECTION_VEHICLES).document(vehicle.id)
        val shipmentRef = db.collection(COLLECTION_OPERATIONS).document()
        val resolvedDriverName = driverName.ifBlank { session.email }

        db.runTransaction { tx ->
            val cargoSnap = tx.get(cargoRef)
            val vehicleSnap = tx.get(vehicleRef)
            val offerSnap = tx.get(offerRef)

            if (!cargoSnap.exists()) {
                throw IllegalStateException("Cargo request no longer exists.")
            }
            val currentStatus = cargoSnap.getString("status")
            val acceptedOffer = cargoSnap.getString("acceptedOfferId").orEmpty()
            if (cargoSnap.getString("type") != OperationTypeCategory.TRANSPORT_REQUEST.firestoreValue ||
                currentStatus != OperationStatus.REQUESTED.firestoreValue ||
                acceptedOffer.isNotBlank()
            ) {
                throw IllegalStateException("This cargo opportunity has already been assigned.")
            }
            val listedPrice = cargoSnap.getDouble("agreedCashAmountDzd") ?: 0.0
            if (listedPrice <= 0.0) {
                throw IllegalStateException("Cargo opportunity has no listed cash rate.")
            }
            val cargoWeight = cargoSnap.getDouble("weightKg") ?: 0.0

            if (!vehicleSnap.exists() || vehicleSnap.getString("driverUid") != uid) {
                throw IllegalStateException("Selected vehicle not found.")
            }
            if (vehicleSnap.getString("status") != VehicleStatus.APPROVED.firestoreValue ||
                (vehicleSnap.getString("availabilityStatus") ?: VehicleAvailabilityStatus.AVAILABLE.firestoreValue) !=
                VehicleAvailabilityStatus.AVAILABLE.firestoreValue
            ) {
                throw IllegalStateException("Vehicle must be approved and available.")
            }
            val maxCap = vehicleSnap.getDouble("maxCapacityKg") ?: vehicleSnap.getDouble("capacityKg") ?: 0.0
            val curAvailCap = vehicleSnap.getDouble("availableCapacityKg") ?: maxCap
            if (cargoWeight > 0.0 && curAvailCap < cargoWeight) {
                throw IllegalStateException("Insufficient remaining vehicle capacity.")
            }
            if (offerSnap.exists() &&
                offerSnap.getString("status") !in listOf(null, OfferStatus.WITHDRAWN.firestoreValue)
            ) {
                throw IllegalStateException("An active offer already exists for this opportunity.")
            }

            tx.set(
                offerRef,
                mapOf(
                    "operationId" to cargo.id,
                    "driverUid" to uid,
                    "driverName" to resolvedDriverName,
                    "ownerUid" to ownerUid,
                    "ownerName" to cargo.counterpartyName(),
                    "ownerRole" to cargo.counterpartyRole().firestoreValue,
                    "vehicleId" to vehicle.id,
                    "vehicleSummary" to "${vehicle.brandModel} (${vehicle.plateNumber})",
                    "originWilaya" to (cargoSnap.getString("originWilaya") ?: cargo.originWilaya),
                    "destinationWilaya" to (cargoSnap.getString("destinationWilaya") ?: cargo.destinationWilaya),
                    "cargoDescription" to (cargoSnap.getString("cargoTitle")?.ifBlank { null }
                        ?: cargoSnap.getString("cargoDescription") ?: cargo.cargoDescription),
                    "proposedPriceDzd" to listedPrice,
                    "offerDirection" to OfferDirection.DRIVER_TO_CARGO.firestoreValue,
                    "status" to OfferStatus.ACCEPTED.firestoreValue,
                    "isReturnMatch" to isReturnMatch,
                    "message" to "Direct Smart Match Acceptance",
                    "createdAt" to (offerSnap.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            tx.update(
                cargoRef,
                mapOf(
                    "status" to OperationStatus.ACCEPTED.firestoreValue,
                    "acceptedOfferId" to offerId,
                    "driverUid" to uid,
                    "driverName" to resolvedDriverName,
                    "vehicleId" to vehicle.id,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val shipmentPayload = hashMapOf<String, Any>(
                "type" to OperationTypeCategory.SHIPMENT.firestoreValue,
                "status" to OperationStatus.ACCEPTED.firestoreValue,
                "driverUid" to uid,
                "driverName" to resolvedDriverName,
                "vehicleId" to vehicle.id,
                "vehicleCategory" to vehicle.resolvedCategory().firestoreValue,
                "vehiclePlate" to vehicle.plateNumber,
                "originWilaya" to (cargoSnap.getString("originWilaya") ?: cargo.originWilaya),
                "originCity" to cargoSnap.getString("originCity").orEmpty(),
                "pickupAddress" to cargoSnap.getString("pickupAddress").orEmpty(),
                "destinationWilaya" to (cargoSnap.getString("destinationWilaya") ?: cargo.destinationWilaya),
                "destinationCity" to cargoSnap.getString("destinationCity").orEmpty(),
                "deliveryAddress" to cargoSnap.getString("deliveryAddress").orEmpty(),
                "cargoTitle" to cargoSnap.getString("cargoTitle").orEmpty(),
                "cargoCategory" to cargoSnap.getString("cargoCategory").orEmpty(),
                "cargoDescription" to (cargoSnap.getString("cargoDescription") ?: cargo.cargoDescription),
                "weightKg" to cargoWeight,
                "agreedCashAmountDzd" to listedPrice,
                "acceptedOfferId" to offerId,
                "driverConfirmedCompletion" to false,
                "counterpartyConfirmedCompletion" to false,
                "commissionStatus" to "NOT_APPLICABLE",
                "hasProblemReport" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cargo.counterpartyRole().firestoreValue == "MERCHANT") {
                shipmentPayload["merchantUid"] = ownerUid
                shipmentPayload["merchantName"] = cargo.counterpartyName()
            } else {
                shipmentPayload["customerUid"] = ownerUid
                shipmentPayload["customerName"] = cargo.counterpartyName()
            }
            cargoSnap.getLong("preferredDateMillis")?.let { shipmentPayload["preferredDateMillis"] = it }
            cargoSnap.getLong("deliveryDeadlineMillis")?.let { shipmentPayload["deliveryDeadlineMillis"] = it }
            cargoSnap.getDouble("pickupLatitude")?.let { shipmentPayload["pickupLatitude"] = it }
            cargoSnap.getDouble("pickupLongitude")?.let { shipmentPayload["pickupLongitude"] = it }
            cargoSnap.getDouble("destinationLatitude")?.let { shipmentPayload["destinationLatitude"] = it }
            cargoSnap.getDouble("destinationLongitude")?.let { shipmentPayload["destinationLongitude"] = it }
            cargoSnap.getDouble("estimatedDistanceKm")?.let { shipmentPayload["estimatedDistanceKm"] = it }
            cargoSnap.getLong("estimatedDurationMinutes")?.toInt()?.let { shipmentPayload["estimatedDurationMinutes"] = it }
            cargoSnap.getString("encodedPolyline")?.takeIf { it.isNotBlank() }?.let { shipmentPayload["encodedPolyline"] = it }

            tx.set(shipmentRef, shipmentPayload)

            if (cargoWeight > 0.0) {
                tx.update(
                    vehicleRef,
                    mapOf(
                        "availableCapacityKg" to (curAvailCap - cargoWeight).coerceAtLeast(0.0),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }.await()

        runCatching {
            db.collection(COLLECTION_USERS)
                .document(ownerUid)
                .collection(SUBCOLLECTION_NOTIFICATIONS)
                .document()
                .set(
                    mapOf(
                        "userId" to ownerUid,
                        "title" to "Cargo Accepted • ${cargo.originWilaya} -> ${cargo.destinationWilaya}",
                        "titleEn" to "Cargo Accepted • ${cargo.originWilaya} -> ${cargo.destinationWilaya}",
                        "titleAr" to "تم قبول الشحنة • ${cargo.originWilaya} -> ${cargo.destinationWilaya}",
                        "message" to "$resolvedDriverName accepted your cargo request (${cargo.agreedCashAmountDzd.toLong()} DZD).",
                        "messageEn" to "$resolvedDriverName accepted your cargo request (${cargo.agreedCashAmountDzd.toLong()} DZD).",
                        "messageAr" to "وافق السائق $resolvedDriverName على طلب الشحن (${cargo.agreedCashAmountDzd.toLong()} دج).",
                        "category" to "OFFER_UPDATE",
                        "targetType" to "SHIPMENT_TRACKING",
                        "targetId" to shipmentRef.id,
                        "relatedId" to shipmentRef.id,
                        "sourceType" to "COUNTERPARTY",
                        "read" to false,
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
        }

        shipmentRef.id
    }.onFailure {
        handleFirestoreError(it, OperationType.WRITE, "$COLLECTION_OPERATIONS/${cargo.id}")
    }

    suspend fun withdrawCargoOffer(
        session: AuthenticatedSession.StandardUser,
        offerId: String
    ): Result<Unit> = runCatching {
        requireVerifiedDriverUid(session)
        db.collection(COLLECTION_CARGO_OFFERS).document(offerId)
            .update(
                mapOf(
                    "status" to OfferStatus.WITHDRAWN.firestoreValue,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        Unit
    }.onFailure {
        handleFirestoreError(it, OperationType.UPDATE, "$COLLECTION_CARGO_OFFERS/$offerId")
    }

    suspend fun acceptBookingRequest(
        session: AuthenticatedSession.StandardUser,
        driverName: String,
        offer: CargoOffer
    ): Result<String> = runCatching {
        val uid = requireVerifiedDriverUid(session)
        val offerRef = db.collection(COLLECTION_CARGO_OFFERS).document(offer.id)
        offerRef.update(
            mapOf(
                "status" to OfferStatus.ACCEPTED.firestoreValue,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        val sourceOpSnap = if (offer.operationId.isNotBlank()) {
            runCatching {
                db.collection(COLLECTION_OPERATIONS).document(offer.operationId).get().await()
            }.getOrNull()
        } else null

        val shipmentRef = db.collection(COLLECTION_OPERATIONS).document()
        val shipmentPayload = hashMapOf<String, Any>(
            "type" to OperationTypeCategory.SHIPMENT.firestoreValue,
            "status" to OperationStatus.ACCEPTED.firestoreValue,
            "driverUid" to uid,
            "driverName" to driverName.ifBlank { session.email },
            "vehicleId" to offer.vehicleId,
            "originWilaya" to offer.originWilaya,
            "destinationWilaya" to offer.destinationWilaya,
            "cargoDescription" to offer.cargoDescription,
            "agreedCashAmountDzd" to offer.proposedPriceDzd,
            "acceptedOfferId" to offer.id,
            "driverConfirmedCompletion" to false,
            "counterpartyConfirmedCompletion" to false,
            "commissionStatus" to "NOT_APPLICABLE",
            "hasProblemReport" to false,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        sourceOpSnap?.let { snap ->
            snap.getString("originCity")?.takeIf { it.isNotBlank() }?.let { shipmentPayload["originCity"] = it }
            snap.getString("pickupAddress")?.takeIf { it.isNotBlank() }?.let { shipmentPayload["pickupAddress"] = it }
            snap.getDouble("pickupLatitude")?.let { shipmentPayload["pickupLatitude"] = it }
            snap.getDouble("pickupLongitude")?.let { shipmentPayload["pickupLongitude"] = it }
            snap.getString("destinationCity")?.takeIf { it.isNotBlank() }?.let { shipmentPayload["destinationCity"] = it }
            snap.getString("deliveryAddress")?.takeIf { it.isNotBlank() }?.let { shipmentPayload["deliveryAddress"] = it }
            snap.getDouble("destinationLatitude")?.let { shipmentPayload["destinationLatitude"] = it }
            snap.getDouble("destinationLongitude")?.let { shipmentPayload["destinationLongitude"] = it }
            snap.getDouble("estimatedDistanceKm")?.let { shipmentPayload["estimatedDistanceKm"] = it }
            snap.getLong("estimatedDurationMinutes")?.toInt()?.let { shipmentPayload["estimatedDurationMinutes"] = it }
            snap.getString("encodedPolyline")?.takeIf { it.isNotBlank() }?.let { shipmentPayload["encodedPolyline"] = it }
        }
        if (offer.ownerRole == "MERCHANT") {
            shipmentPayload["merchantUid"] = offer.ownerUid
            shipmentPayload["merchantName"] = offer.ownerName
        } else {
            shipmentPayload["customerUid"] = offer.ownerUid
            shipmentPayload["customerName"] = offer.ownerName
        }
        shipmentRef.set(shipmentPayload).await()

        if (offer.ownerUid.isNotBlank()) {
            db.collection(COLLECTION_USERS)
                .document(offer.ownerUid)
                .collection(SUBCOLLECTION_NOTIFICATIONS)
                .document()
                .set(
                    mapOf(
                        "userId" to offer.ownerUid,
                        "title" to "Booking Accepted • ${offer.originWilaya} -> ${offer.destinationWilaya}",
                        "titleEn" to "Booking Accepted • ${offer.originWilaya} -> ${offer.destinationWilaya}",
                        "titleAr" to "تم قبول الحجز • ${offer.originWilaya} -> ${offer.destinationWilaya}",
                        "message" to "$driverName accepted your booking request.",
                        "messageEn" to "$driverName accepted your booking request.",
                        "messageAr" to "وافق السائق $driverName على طلب الحجز الخاص بك.",
                        "category" to "BOOKING_REQUEST",
                        "targetType" to "SHIPMENT_TRACKING",
                        "targetId" to shipmentRef.id,
                        "relatedId" to shipmentRef.id,
                        "sourceType" to "COUNTERPARTY",
                        "read" to false,
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
        }

        shipmentRef.id
    }.onFailure {
        handleFirestoreError(it, OperationType.UPDATE, "$COLLECTION_CARGO_OFFERS/${offer.id}")
    }

    suspend fun rejectBookingRequest(
        session: AuthenticatedSession.StandardUser,
        offer: CargoOffer
    ): Result<Unit> = runCatching {
        val uid = requireVerifiedDriverUid(session)
        db.collection(COLLECTION_CARGO_OFFERS).document(offer.id)
            .update(
                mapOf(
                    "status" to OfferStatus.REJECTED.firestoreValue,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()

        if (offer.ownerUid.isNotBlank()) {
            db.collection(COLLECTION_USERS)
                .document(offer.ownerUid)
                .collection(SUBCOLLECTION_NOTIFICATIONS)
                .document()
                .set(
                    mapOf(
                        "userId" to offer.ownerUid,
                        "title" to "Booking Declined • ${offer.originWilaya} -> ${offer.destinationWilaya}",
                        "titleEn" to "Booking Declined • ${offer.originWilaya} -> ${offer.destinationWilaya}",
                        "titleAr" to "تم رفض الحجز • ${offer.originWilaya} -> ${offer.destinationWilaya}",
                        "message" to "Driver declined the booking request.",
                        "messageEn" to "Driver declined the booking request.",
                        "messageAr" to "رفض السائق طلب الحجز.",
                        "category" to "BOOKING_REQUEST",
                        "targetType" to "BOOKING_DETAILS",
                        "targetId" to offer.id,
                        "relatedId" to offer.id,
                        "sourceType" to "COUNTERPARTY",
                        "read" to false,
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
        }
        Unit
    }.onFailure {
        handleFirestoreError(it, OperationType.UPDATE, "$COLLECTION_CARGO_OFFERS/${offer.id}")
    }

    suspend fun markNotificationRead(
        session: AuthenticatedSession.StandardUser,
        notificationId: String
    ): Result<Unit> {
        val uid = runCatching { requireVerifiedDriverUid(session) }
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
        val uid = runCatching { requireVerifiedDriverUid(session) }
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
        val uid = runCatching { requireVerifiedDriverUid(session) }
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
        driverName: String,
        ownerUid: String,
        ownerName: String,
        operationId: String,
        routeSummary: String,
        ownerRole: AccountType = AccountType.MERCHANT,
        contextType: ConversationContextType? = null,
        contextTitle: String = ""
    ): Result<String> {
        val uid = runCatching { requireVerifiedDriverUid(session) }
            .getOrElse { return Result.failure(it) }
        if (ownerUid.isBlank() || ownerUid == uid) {
            return Result.failure(IllegalStateException("Valid cargo owner is required to message."))
        }
        return MessagingRepositorySupport.openOrCreateConversation(
            db = db,
            creatorUid = uid,
            driverUid = uid,
            driverName = driverName.ifBlank { session.email },
            ownerUid = ownerUid,
            ownerName = ownerName,
            ownerRole = ownerRole,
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
        val uid = runCatching { requireVerifiedDriverUid(session) }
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
        val uid = runCatching { requireVerifiedDriverUid(session) }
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
        runCatching { requireVerifiedDriverUid(session) }
            .getOrElse { return Result.failure(it) }
        return MessagingRepositorySupport.updateConversationStatus(
            db = db,
            conversationId = conversationId,
            newStatus = newStatus,
            onError = ::handleFirestoreError
        )
    }

    companion object {
        private const val MAX_IMAGE_BYTES = 5 * 1024 * 1024
        const val COLLECTION_USERS = "users"
        const val SUBCOLLECTION_NOTIFICATIONS = "notifications"
        const val SUBCOLLECTION_SAVED_MATCHES = "savedMatches"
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
